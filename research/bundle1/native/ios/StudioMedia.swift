import SwiftUI
import PhotosUI
import CoreTransferable
import UniformTypeIdentifiers
import AVKit
import ImageIO

enum MediaKind: String, Codable { case photo, video, youtube, document, audio }
struct StudioItem: Codable, Identifiable, Equatable {
    let id: UUID
    let name: String
    let kind: MediaKind
    let location: String
}
enum StudioError: LocalizedError {
    case unsupported, tooLarge, invalidLink
    var errorDescription: String? {
        switch self {
        case .unsupported: return "Choose a supported media or document file."
        case .tooLarge: return "Choose a file smaller than 250 MB."
        case .invalidLink: return "Enter a valid YouTube video link."
        }
    }
}
struct StudioImport: Transferable {
    let url: URL
    static func copy(_ file: URL) throws -> StudioImport {
        let target = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString).appendingPathExtension(file.pathExtension)
        let bytes = try file.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0
        guard bytes > 0 && bytes <= 250_000_000 else { throw StudioError.tooLarge }
        try FileManager.default.copyItem(at:file,to:target)
        return StudioImport(url:target)
    }
    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(importedContentType:.image) { try copy($0.file) }
        FileRepresentation(importedContentType:.movie) { try copy($0.file) }
    }
}
@MainActor final class StudioLibrary: ObservableObject {
    @Published private(set) var items: [StudioItem] = []
    @Published var selected: StudioItem? {didSet{UserDefaults.standard.set(selected?.id.uuidString,forKey:"skime.queue.selection")}}
    @Published private(set) var previewed: Set<UUID> = []
    private var lastVisual:(key:String,snapshot:StudioSnapshot)?
    func recordVisual(key:String,snapshot:StudioSnapshot)->StudioSnapshot?{
        if lastVisual?.key==key{return nil}
        let outgoing=lastVisual?.snapshot
        lastVisual=(key,snapshot)
        return outgoing
    }
    private var previousPreview:StudioItem?
    @Published private(set) var pendingNext:StudioItem?
    @Published private(set) var confirmedNext:StudioItem?
    @Published private(set) var presentationCursor:StudioItem?
    @Published private(set) var presentationActive=false
    @Published private(set) var automaticPreparing=false
    private var resumeAfterPreview=false
    private var shuffleVisited: Set<UUID> = []
    private var preparationGeneration=0
    private var preparationTask:Task<Void,Never>?
    @Published private(set) var sleepMinutes=0
    private var sleepTask:Task<Void,Never>?
    func setSleepTimer(_ minutes:Int){
        sleepTask?.cancel();sleepTask=nil
        let seconds=PresentationMotion.sleepSeconds(minutes)
        sleepMinutes=seconds/60
        guard seconds>0 else{return}
        sleepTask=Task{@MainActor [weak self] in
            do{try await Task.sleep(for:.seconds(seconds))}catch{return}
            guard let self=self else{return}
            self.sleepMinutes=0;self.sleepTask=nil
            self.endPresentation();self.message="Sleep timer ended playback."
        }
    }
    #if targetEnvironment(simulator)
    var auditPlaybackAdvanced=false
    var auditAudioSignal=false
    #endif
    @Published var playing=false
    @Published private(set) var projection=ProjectionSettings.decode(UserDefaults.standard.string(forKey:"skime.projection"))
    func updateProjection(_ next:ProjectionSettings){projection=next.normalized();UserDefaults.standard.set(projection.encoded(),forKey:"skime.projection")}
    @Published var restart=0
    @Published private(set) var defaults:[String:PlaybackPreferences]=[:]
    @Published private(set) var overrides:[String:PlaybackPreferences]=[:]
    @Published var message = ""
    private let folder: URL
    private var index: URL { folder.appendingPathComponent("library.json") }
    init() {
        folder = FileManager.default.urls(for:.applicationSupportDirectory,in:.userDomainMask)[0].appendingPathComponent("SkimeMedia",isDirectory:true)
        do {
            try FileManager.default.createDirectory(at:folder,withIntermediateDirectories:true)
            if FileManager.default.fileExists(atPath:index.path) {
                items=try JSONDecoder().decode([StudioItem].self,from:Data(contentsOf:index))
            }
            if !UserDefaults.standard.bool(forKey:"skime.queue.ordered.v1") {items.reverse();try persist(items);UserDefaults.standard.set(true,forKey:"skime.queue.ordered.v1")}
            defaults=(try? JSONDecoder().decode([String:PlaybackPreferences].self,from:UserDefaults.standard.data(forKey:"skime.playback.defaults") ?? Data())) ?? [:]
            overrides=(try? JSONDecoder().decode([String:PlaybackPreferences].self,from:UserDefaults.standard.data(forKey:"skime.playback.overrides") ?? Data())) ?? [:]
            selected=items.first(where:{$0.id.uuidString==UserDefaults.standard.string(forKey:"skime.queue.selection")}) ?? items.first
        } catch { message="Library could not be opened: \(error.localizedDescription)" }
    }
    func url(_ item:StudioItem) -> URL? {
        if item.kind == .youtube { return URL(string:item.location) }
        guard item.location == URL(fileURLWithPath:item.location).lastPathComponent else { return nil }
        return folder.appendingPathComponent(item.location)
    }
    private func persist(_ next:[StudioItem]) throws {
        try JSONEncoder().encode(next).write(to:index,options:.atomic)
        items=next
    }
    private func group(_ item:StudioItem)->String {
        PlaybackPolicy.queueGroup(kind:item.kind.rawValue,fileExtension:item.kind == .document ? URL(fileURLWithPath:item.location).pathExtension:"")
    }
    private func queueWith(_ item:StudioItem)->[StudioItem] {
        var next=items
        next.insert(item,at:PlaybackPolicy.insertionIndex(groups:items.map{group($0)},incoming:group(item)))
        return next
    }
    func addFile(_ source:URL,kind hint:MediaKind?=nil) throws {
        let accessed=source.startAccessingSecurityScopedResource()
        defer { if accessed { source.stopAccessingSecurityScopedResource() } }
        let values=try source.resourceValues(forKeys:[.fileSizeKey,.contentTypeKey,.isRegularFileKey])
        guard values.isRegularFile == true, let bytes=values.fileSize, bytes>0,bytes<=250_000_000 else { throw StudioError.tooLarge }
        let type=values.contentType ?? UTType(filenameExtension:source.pathExtension)
        let kind:MediaKind
        if let hint=hint, hint != .youtube { kind=hint }
        else if type?.conforms(to:.image)==true { kind = .photo }
        else if type?.conforms(to:.movie)==true || type?.conforms(to:.video)==true { kind = .video }
        else if type?.conforms(to:.audio)==true || PlaybackPolicy.audioExtensions.contains(source.pathExtension.lowercased()) {kind = .audio}
        else if DocumentPolicy.supports(source.pathExtension) { kind = .document }
        else { throw StudioError.unsupported }
        let id=UUID()
        let ext=source.pathExtension.lowercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(12)
        let name=id.uuidString+"."+(ext.isEmpty ? (kind == .photo ? "jpg":kind == .audio ? "m4a":"mov") : String(ext))
        let dest=folder.appendingPathComponent(name)
        try FileManager.default.copyItem(at:source,to:dest)
        let title=hint == nil ? String(source.lastPathComponent.prefix(120)) : (kind == .photo ? "Photo \(items.count+1)" : "Video \(items.count+1)")
        let item=StudioItem(id:id,name:title,kind:kind,location:name)
        do { try persist(queueWith(item));if selected == nil {selected=item};message="" }
        catch { try? FileManager.default.removeItem(at:dest);throw error }
    }
    func addLink(_ text:String) throws {
        guard let url=VideoLinks.youtubeURL(text) else { throw StudioError.invalidLink }
        let item=StudioItem(id:UUID(),name:"YouTube video",kind:.youtube,location:url.absoluteString)
        try persist(queueWith(item));if selected == nil {selected=item};message=""
    }
    func preferences(_ item:StudioItem)->PlaybackPreferences {overrides[item.id.uuidString] ?? defaults[item.kind.rawValue] ?? PlaybackPreferences()}
    func global(_ kind:MediaKind)->PlaybackPreferences {defaults[kind.rawValue] ?? PlaybackPreferences()}
    func save(_ value:PlaybackPreferences,kind:MediaKind,item:StudioItem?=nil){
        if let item=item{overrides[item.id.uuidString]=value}else{defaults[kind.rawValue]=value}
        savePreferences()
    }
    func reset(_ item:StudioItem){overrides.removeValue(forKey:item.id.uuidString);savePreferences()}
    private func savePreferences(){
        UserDefaults.standard.set(try? JSONEncoder().encode(defaults),forKey:"skime.playback.defaults")
        UserDefaults.standard.set(try? JSONEncoder().encode(overrides),forKey:"skime.playback.overrides")
    }
    // Preview selection does not change the scheduled presentation or the saved queue.
    func select(_ item:StudioItem){
        guard items.contains(item),!presentationActive else{return}
        if automaticPreparing{endPresentation()}
        if pendingNext == nil{previousPreview=selected}
        playing=false;shuffleVisited=[];previewed.remove(item.id);selected=item;restart+=1;pendingNext=item
    }
    func markPreviewed(_ item:StudioItem){
        guard selected?.id==item.id,items.contains(item) else{return}
        if !presentationActive || automaticPreparing{
            if !previewed.contains(item.id){previewed.insert(item.id)}
        }
        if automaticPreparing{
            preparationTask?.cancel();preparationTask=nil
            automaticPreparing=false;if presentationActive{presentationCursor=item}
            playing=resumeAfterPreview && preferences(item).automatic
            resumeAfterPreview=false
        }
    }
    func previewFailed(_ item:StudioItem){
        guard selected?.id==item.id else{return}
        previewed.remove(item.id)
        if automaticPreparing || presentationActive{endPresentation();message="Preview unavailable. Playback stopped."}
    }
    private func prepareAutomatically(_ item:StudioItem){
        playing=false;pendingNext=nil;previousPreview=nil
        // Require fresh readiness from the new player, even if previously previewed.
        automaticPreparing=true;resumeAfterPreview=true;preparationGeneration+=1
        let generation=preparationGeneration
        selected=item;restart+=1
        preparationTask?.cancel()
        preparationTask=Task{@MainActor [weak self] in
            do{try await Task.sleep(for:.seconds(30))}catch{return}
            guard let self=self,self.automaticPreparing,self.preparationGeneration==generation else{return}
            self.previewFailed(item)
        }
    }
    func isPreviewed(_ item:StudioItem)->Bool{PlaybackPolicy.canPresent(id:item.id,queued:items.map(\.id),previewed:previewed)}
    func confirmNext(){
        guard pendingNext == nil,!automaticPreparing,let item=selected,isPreviewed(item) else{return}
        confirmedNext=item;previousPreview=nil
    }
    func previewOnly(){pendingNext=nil;previousPreview=nil}
    func cancelSelection(){playing=false;selected=previousPreview.flatMap{items.contains($0) ? $0:nil} ?? presentationTarget ?? items.first;restart+=1;pendingNext=nil;previousPreview=nil}
    func cancelNext(){confirmedNext=nil}
    var presentationTarget:StudioItem?{
        guard let index=PlaybackPolicy.presentationStart(ids:items.map(\.id),confirmed:confirmedNext?.id,cursor:presentationCursor?.id) else{return nil}
        return items[index]
    }
    func beginPresentation(){
        guard pendingNext == nil,!automaticPreparing,let target=presentationTarget else{return}
        guard isPreviewed(target) else{select(target);return}
        playing=false;pendingNext=nil;confirmedNext=nil;previousPreview=nil
        shuffleVisited=[target.id];presentationCursor=target;selected=target;restart+=1;presentationActive=true
    }
    func endPresentation(){setSleepTimer(0);playing=false;automaticPreparing=false;resumeAfterPreview=false;preparationGeneration+=1;preparationTask?.cancel();preparationTask=nil;presentationActive=false}

    func move(_ item:StudioItem,_ offset:Int){
        guard let i=items.firstIndex(of:item),items.indices.contains(i+offset) else{return}
        var next=items;next.swapAt(i,i+offset)
        do{try persist(next)}catch{message=error.localizedDescription}
    }
    func advance(_ direction:Int,automatic:Bool=false){
        if automatic && pendingNext != nil{playing=false;return}
        guard !automaticPreparing,pendingNext == nil,let item=selected,let i=items.firstIndex(of:item) else{return}
        let prefs=preferences(item)
        if automatic && (!prefs.automatic || !playing) {playing=false;return}
        let next:Int?
        if presentationActive,direction>0,let override=confirmedNext,let index=items.firstIndex(of:override){
            next=index;confirmedNext=nil
        }else if automatic{
            shuffleVisited.insert(item.id)
            let visited=Set(items.indices.filter{shuffleVisited.contains(items[$0].id)})
            next=PlaybackPolicy.groupNext(groups:items.map{group($0)},current:i,repeatMode:prefs.repeatMode,shuffle:prefs.shuffle,visited:visited)
            if prefs.shuffle,let next=next{
                if shuffleVisited.contains(items[next].id) && prefs.repeatMode=="All"{shuffleVisited=[]}
                shuffleVisited.insert(items[next].id)
            }
        }else{next=PlaybackPolicy.nextIndex(count:items.count,current:i,direction:direction,repeatMode:"Off",automatic:false)}
        guard let next=next else {playing=false;return}
        let target=items[next]
        if automatic{prepareAutomatically(target);return}
        endPresentation();select(target)
    }
    func remove(_ item:StudioItem) {
        do {
            guard let index=items.firstIndex(of:item) else{return}
            try persist(items.filter{$0.id != item.id})
            if selected?.id==item.id { endPresentation();selected=items.isEmpty ? nil:items[min(index,items.count-1)];restart+=1 }
            if pendingNext?.id==item.id{pendingNext=nil}
            if confirmedNext?.id==item.id{confirmedNext=nil}
            if presentationCursor?.id==item.id{presentationCursor=items.isEmpty ? nil:items[min(index,items.count-1)]}
            previewed.remove(item.id);lastVisual=nil
            reset(item)
            if item.kind != .youtube,let file=url(item),FileManager.default.fileExists(atPath:file.path) {try FileManager.default.removeItem(at:file)}
        } catch { message=error.localizedDescription }
    }
}
struct StudioPreview:View {
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    let url:URL
    var fullScreen=false
    // Stage: content only, for an external screen. Controls stay on the phone.
    var stage=false
    var body:some View {
        switch item.kind {
        case .photo: ImagePresentation(library:library,item:item,url:url,fullScreen:fullScreen,stage:stage)
        case .video,.audio: NativeMediaPresentation(library:library,item:item,url:url,fullScreen:fullScreen,stage:stage)
        case .document: DocumentPresentation(url:url,library:library,item:item,stage:stage)
        case .youtube where stage:
            VStack(spacing:12){
                Image(systemName:"play.rectangle.fill").font(.system(size:64)).foregroundStyle(.white)
                Text("This YouTube video opens on the phone.").font(.title3).foregroundStyle(.white.opacity(0.8))
            }
        case .youtube:
            VStack(spacing:12) {
                Image(systemName:"play.rectangle.fill").font(.largeTitle)
                Link("Open in YouTube",destination:url).buttonStyle(StudioPrimaryButtonStyle())
                Text("External player · advance manually when finished.").font(.caption).foregroundStyle(.secondary)
                PlaybackTransport(library:library,item:item,toggle:false)
            }.frame(maxWidth:.infinity).padding()
        }
    }
}
private enum SourceGroup:String,Identifiable {case media,documents,online;var id:String{rawValue}}
private struct SourceRow:View {
    let title:String
    let subtitle:String
    let symbol:String
    let color:Color
    let action:()->Void
    var body:some View {
        Button(action:action){
            HStack(spacing:12){
                Image(systemName:symbol).font(.title3.weight(.medium)).foregroundStyle(color).frame(width:46,height:46).background(color.opacity(0.12),in:RoundedRectangle(cornerRadius:13))
                VStack(alignment:.leading,spacing:4){Text(title).font(.headline).foregroundStyle(.primary);Text(subtitle).font(.caption).foregroundStyle(.secondary).fixedSize(horizontal:false,vertical:true)}
                Spacer(minLength:4)
                Image(systemName:"chevron.right").font(.caption.weight(.semibold)).foregroundStyle(.secondary)
            }.frame(minHeight:54).contentShape(Rectangle())
        }.buttonStyle(StudioPressStyle())
    }
}
struct StudioPrimaryButtonStyle:ButtonStyle{
    @Environment(\.colorScheme) private var scheme
    @Environment(\.isEnabled) private var enabled
    @Environment(\.accessibilityReduceMotion) private var reduced
    func makeBody(configuration:Configuration)->some View{
        let background=scheme == .dark ? glacial:Color(red:0,green:100.0/255,blue:138.0/255)
        configuration.label.font(.headline)
            .foregroundStyle(scheme == .dark ? midnight:Color.white)
            .padding(.horizontal,12).padding(.vertical,5)
            .frame(minHeight:44)
            .background(background,in:RoundedRectangle(cornerRadius:18))
            .opacity(enabled ? 1:0.45)
            .scaleEffect(configuration.isPressed && !reduced ? 0.97:1)
            .animation(reduced ? nil:.spring(response:0.28,dampingFraction:0.8),value:configuration.isPressed)
    }
}
private struct StudioPressStyle:ButtonStyle {
    @Environment(\.accessibilityReduceMotion) var reduced
    func makeBody(configuration:Configuration)->some View {
        configuration.label.scaleEffect(configuration.isPressed && !reduced ? SkimeTokens.motionPressScale : 1)
            .animation(reduced ? nil:.spring(response:0.3,dampingFraction:SkimeTokens.motionSpringDamping),value:configuration.isPressed)
    }
}
struct ProjectorScreen:View {
    @ObservedObject var library:StudioLibrary
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.colorScheme) private var scheme
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.dynamicTypeSize) private var textSize
    @State private var picker:PhotosPickerItem?
    @State private var filePicker=false
    @State private var photoPicker=false
    @State private var photoOnly=false
    @State private var types:[UTType]=[.item]
    @State private var source:SourceGroup?
    @State private var pendingFiles=false
    @State private var pendingPhotos=false
    @State private var link=""
    @State private var busy=false
    @State private var presenting=false
    @State private var tick=0
    @AppStorage("skime.projectorMode") private var projectorMode=true
    @State private var savedBrightness:CGFloat?
    @ObservedObject private var stage=StageLink.shared
    @ObservedObject private var presenter=StageLink.shared.presenter
    var tint:Color{scheme == .dark ? glacial:Color(red:0,green:0.39,blue:0.54)}
    private var windowScreen:UIScreen?{UIApplication.shared.connectedScenes.compactMap{$0 as? UIWindowScene}.first?.screen}
    // Projector mode: full brightness and no idle dimming while presenting; restored on exit.
    private func beginProjectorMode(){
        guard projectorMode || library.projection.dark else{return}
        UIApplication.shared.isIdleTimerDisabled=true
        if savedBrightness==nil,let screen=windowScreen{savedBrightness=screen.brightness;screen.brightness=1}
    }
    private func endProjectorMode(){
        UIApplication.shared.isIdleTimerDisabled=false
        if let saved=savedBrightness,let screen=windowScreen{screen.brightness=saved}
        savedBrightness=nil
    }
    @ViewBuilder private var workspacePreview:some View{
        if let item=library.selected,let url=library.url(item) {
            VStack(alignment:.leading,spacing:12){
                if library.pendingNext != nil || library.confirmedNext != nil {NextPresentationChoice(library:library).transition(reduced ? AnyTransition.identity:AnyTransition.opacity.combined(with:AnyTransition.move(edge:.top)))}
                if library.pendingNext==nil,let target=library.presentationTarget{
                    let layout=textSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing:8)):AnyLayout(HStackLayout(spacing:8))
                    layout{
                        if library.confirmedNext==nil{
                            Button{library.confirmNext()}label:{Text("Present next").frame(maxWidth:.infinity,minHeight:44)}
                                .buttonStyle(.bordered).disabled(!library.isPreviewed(item))
                        }
                        Button{library.beginPresentation();presenting=library.presentationActive}label:{
                            Text(library.isPreviewed(target) ? "Full screen":"Preview next item").frame(maxWidth:.infinity,minHeight:44)
                        }.buttonStyle(StudioPrimaryButtonStyle()).disabled(library.automaticPreparing)
                    }
                    if library.confirmedNext?.id != target.id{Text("Presentation target: \(target.name)").font(.caption).foregroundStyle(.secondary)}
                }
                if item.kind == .audio{
                    if !presenting{StudioPreview(library:library,item:item,url:url).id("\(item.id)-\(library.restart)")}
                }else{
                    PrismPanel(title:"PREVIEW",subtitle:item.name){
                        if !presenting{StudioPreview(library:library,item:item,url:url).id("\(item.id)-\(library.restart)")}
                    }
                }
                // Unlocked by a successful preview; a separate, explicit action that sends this item to the active projection mode.
                let previewed=library.isPreviewed(item)
                let projectReady=previewed && !library.automaticPreparing && library.presentationTarget?.id==item.id
                Button{library.beginPresentation();presenting=library.presentationActive}label:{
                    Label(stage.connected ? "Send to screen":library.projection.mode == .lens ? "Begin lens projection":"Start projection",systemImage:"dot.radiowaves.left.and.right").font(.headline).frame(maxWidth:.infinity,minHeight:48)
                }.buttonStyle(StudioPrimaryButtonStyle()).disabled(!projectReady)
                Text(!previewed ? "Preview this item first. Projection unlocks after a successful preview.":
                     !projectReady ? "Finish the next item or cancel Present next to project this item.":
                     stage.connected ? "Sends this item to your connected screen. Your phone becomes the remote.":
                     library.projection.mode == .lens ? "Lens mode: shows black and white content for a magnifier you supply. Hold the lens in front of the screen.":
                     "Shows this item full screen on this phone. Connect a screen or pico projector, or use Lens mode. The phone cannot project by itself.")
                    .font(.footnote).foregroundStyle(.secondary)
            }.id("preview").animation(reduced ? nil:.spring(response:SkimeTokens.motionBase+0.1,dampingFraction:0.85),value:library.pendingNext?.id).animation(reduced ? nil:.spring(response:SkimeTokens.motionBase+0.1,dampingFraction:0.85),value:library.confirmedNext?.id)
            .sensoryFeedback(.impact(weight:.medium),trigger:library.presentationActive)
        }else{
            let layout=textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment:.leading,spacing:12)):AnyLayout(HStackLayout(spacing:14))
            layout{
                if !textSize.isAccessibilitySize{PrismGpu(enabled:!reduced && !ProcessInfo.processInfo.isLowPowerModeEnabled).frame(width:64,height:64)}
                VStack(alignment:.leading,spacing:6){
                    Text("Up next").font(.title2.weight(.semibold))
                    Text("Media, documents and presentations.").font(.subheadline)
                        .foregroundStyle(scheme == .dark ? Color(red:183.0/255,green:200.0/255,blue:221.0/255):Color(red:64.0/255,green:85.0/255,blue:111.0/255))
                }
                if !textSize.isAccessibilitySize{Spacer(minLength:0)}
            }.padding(16).frame(maxWidth:.infinity,alignment:.leading).background(.thinMaterial,in:RoundedRectangle(cornerRadius:SkimeTokens.radiusCard))
        }
    }
    var body:some View {
        ScrollViewReader{scroll in
        ScrollView {
            VStack(alignment:.leading,spacing:16) {
                ProjectionCard(library:library)
                workspacePreview
                Button {types=[.item];filePicker=true;tick+=1} label:{
                    Label("Import content",systemImage:"plus").font(.headline).frame(maxWidth:.infinity,minHeight:48)
                }.buttonStyle(StudioPrimaryButtonStyle()).disabled(busy)
                Text("Sources").font(.title3.weight(.semibold))
                VStack(spacing:8){
                    SourceRow(title:"Media",subtitle:"Photos, videos and audio",symbol:"photo.on.rectangle",color:tint){source = .media;tick+=1}
                    Divider()
                    SourceRow(title:"Documents",subtitle:"PDF, PowerPoint, Word, Excel & more",symbol:"doc.on.doc",color:scheme == .dark ? ember:Color(red:0.48,green:0.27,blue:0.07)){source = .documents;tick+=1}
                    Divider()
                    SourceRow(title:"Online",subtitle:"YouTube video links",symbol:"globe",color:scheme == .dark ? Color(red:0.78,green:0.68,blue:0.98):Color(red:0.36,green:0.22,blue:0.66)){source = .online;tick+=1}
                }.padding(14).background(.thinMaterial,in:RoundedRectangle(cornerRadius:SkimeTokens.radiusCard)).overlay(RoundedRectangle(cornerRadius:SkimeTokens.radiusCard).strokeBorder(.primary.opacity(0.12),lineWidth:1)).disabled(busy)
                if busy {ProgressView("Importing…")}
                if !library.message.isEmpty {Text(library.message).font(.callout)}
                if library.selected != nil{Text("Up next").font(.title3.weight(.semibold))}
                if library.items.isEmpty{Text("Imported content will appear here.").font(.callout).foregroundStyle(.secondary).padding(.vertical,10)}
                QueueList(library:library,onOpen:{withAnimation(reduced ? nil:.easeInOut(duration:0.25)){scroll.scrollTo("preview",anchor:.top)}})
            }.padding(16)
        }
        .onChange(of:library.pendingNext?.id){_,id in if id != nil{withAnimation(reduced ? nil:.easeInOut(duration:0.25)){scroll.scrollTo("preview",anchor:.top)}}}
        }.onDisappear{library.playing=false}.tint(tint).sensoryFeedback(.selection,trigger:tick)
        .sheet(item:$source,onDismiss:{
            if pendingFiles{pendingFiles=false;filePicker=true}
            if pendingPhotos{pendingPhotos=false;photoPicker=true}
        }){group in
            VStack(alignment:.leading,spacing:20){
                HStack{Text(group.rawValue.capitalized).font(.title2.bold());Spacer();Button("Done"){source=nil}}
                if group == .media {
                    SourceRow(title:"Photo library",subtitle:"Choose a photo",symbol:"photo",color:tint){photoOnly=true;pendingPhotos=true;source=nil}
                    SourceRow(title:"Videos",subtitle:"Choose a video",symbol:"film",color:tint){photoOnly=false;pendingPhotos=true;source=nil}
                    SourceRow(title:"Audio",subtitle:"MP3, WAV, AAC, FLAC & more",symbol:"waveform",color:tint){types=[.audio];pendingFiles=true;source=nil}
                    SourceRow(title:"Browse media files",subtitle:"Device and cloud providers",symbol:"folder",color:tint){types=[.image,.movie,.audio];pendingFiles=true;source=nil}
                }else if group == .documents {
                    Text("Import PDF, Word, PowerPoint, Excel, OpenDocument or text files. Preview support depends on format and device.").foregroundStyle(.secondary)
                    Button {types=DocumentPolicy.extensions.sorted().compactMap{UTType(filenameExtension:$0)};pendingFiles=true;source=nil} label:{Label("Choose document",systemImage:"folder").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(StudioPrimaryButtonStyle())
                }else{
                    Text("YouTube video link").font(.headline)
                    TextField("https://www.youtube.com/…",text:$link,prompt:Text("Paste video link").foregroundStyle(.secondary)).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled().padding(12).background(.regularMaterial,in:RoundedRectangle(cornerRadius:12)).overlay(RoundedRectangle(cornerRadius:12).strokeBorder(.primary.opacity(0.25)))
                    Button("Add link"){do{try library.addLink(link);link="";source=nil}catch{library.message=error.localizedDescription}}.buttonStyle(StudioPrimaryButtonStyle()).disabled(link.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                    if !library.message.isEmpty{Text(library.message).font(.callout)}
                    Text("Opens in YouTube. No downloads.").font(.caption).foregroundStyle(.secondary)
                }
                Spacer(minLength:0)
            }.padding(24).presentationDetents([.medium,.large]).presentationDragIndicator(.visible).tint(tint)
        }
        .onChange(of:scenePhase){_,phase in if phase != .active{library.endPresentation()}}
        .onChange(of:library.presentationActive){_,active in if !active{presenting=false}}
        .onChange(of:presenting){_,value in stage.presenting=value}
        .onAppear{stage.attach(library)}
        .fullScreenCover(isPresented:$presenting,onDismiss:{library.endPresentation()}){
            if let item=library.selected,stage.connected{
                // An external screen shows the content; the phone becomes the remote.
                StageConsole(library:library,presenter:presenter,item:item,done:{library.endPresentation();presenting=false})
                    .onAppear{presenter.reset()}
            }else if let item=library.selected,let url=library.url(item){
                ZStack{
                VStack(spacing:12){
                    PresenterBar(state:presenter)
                    HStack{if item.kind != .audio{Text(item.name).font(.headline).lineLimit(2)};Spacer();Button("Done"){library.endPresentation();presenting=false}.frame(minWidth:44,minHeight:44)}.padding(.horizontal)
                    if library.automaticPreparing{ProgressView("Preparing next preview…").padding(8)}
                    Group{
                        if item.kind == .video{
                            StudioPreview(library:library,item:item,url:url,fullScreen:true).id("\(item.id)-\(library.restart)").frame(maxWidth:.infinity,maxHeight:.infinity)
                        }else{
                            ScrollView{
                                StudioPreview(library:library,item:item,url:url,fullScreen:true).id("\(item.id)-\(library.restart)").frame(maxWidth:.infinity)
                            }
                        }
                    }.padding(CGFloat(library.projection.margin)).projectionTransform(library.projection)
                }.padding(.vertical).background(library.projection.dark ? Color.black:(scheme == .dark ? midnight:Color.white)).tint(tint)
                .environment(\.colorScheme,library.projection.dark ? .dark:scheme)
                .statusBarHidden(projectorMode || library.projection.dark).persistentSystemOverlays(projectorMode ? .hidden:.automatic)
                PresenterOverlay(state:presenter)
                }
                .onAppear{presenter.reset();beginProjectorMode()}.onDisappear{endProjectorMode()}
            }
        }
        .fileImporter(isPresented:$filePicker,allowedContentTypes:types,allowsMultipleSelection:true){result in
            do{for url in try result.get(){do{try library.addFile(url)}catch{library.message=error.localizedDescription}}}catch{library.message=error.localizedDescription}
        }
        .photosPicker(isPresented:$photoPicker,selection:$picker,matching:photoOnly ? .images:.videos)
        .onChange(of:picker){_,item in
            guard let item=item else{return};busy=true
            Task{@MainActor in
                defer{busy=false;picker=nil}
                do{
                    guard let file=try await item.loadTransferable(type:StudioImport.self) else{throw StudioError.unsupported}
                    defer{try? FileManager.default.removeItem(at:file.url)}
                    let kind:MediaKind=item.supportedContentTypes.contains(where:{$0.conforms(to:.movie)}) ? .video:.photo
                    try library.addFile(file.url,kind:kind)
                }catch{library.message=error.localizedDescription}
            }
        }
    }
}
struct StudioLibraryScreen:View {
    @ObservedObject var library:StudioLibrary
    var open:()->Void
    var body:some View {
        ScrollView {
            VStack(alignment:.leading,spacing:14){
                if library.items.isEmpty {ContentUnavailableView("Your library is empty",systemImage:"photo.on.rectangle",description:Text("Import photos, videos, audio, documents or YouTube links in Projector.")).frame(maxWidth:.infinity)}
                QueueList(library:library,onOpen:open)
                if !library.message.isEmpty {Text(library.message)}
            }.padding(16)
        }
    }
}
