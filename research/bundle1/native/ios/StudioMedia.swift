import SwiftUI
import PhotosUI
import CoreTransferable
import UniformTypeIdentifiers
import AVKit
import ImageIO

enum MediaKind: String, Codable { case photo, video, youtube, document }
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
    @Published var selected: StudioItem?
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
            selected=items.first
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
        else if DocumentPolicy.supports(source.pathExtension) { kind = .document }
        else { throw StudioError.unsupported }
        let id=UUID()
        let ext=source.pathExtension.lowercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(12)
        let name=id.uuidString+"."+(ext.isEmpty ? (kind == .photo ? "jpg":"mov") : String(ext))
        let dest=folder.appendingPathComponent(name)
        try FileManager.default.copyItem(at:source,to:dest)
        let title=kind == .document ? String(source.lastPathComponent.prefix(120)) : (kind == .photo ? "Photo \(items.count+1)" : "Video \(items.count+1)")
        let item=StudioItem(id:id,name:title,kind:kind,location:name)
        do { try persist([item]+items);selected=item;message="" }
        catch { try? FileManager.default.removeItem(at:dest);throw error }
    }
    func addLink(_ text:String) throws {
        guard let url=VideoLinks.youtubeURL(text) else { throw StudioError.invalidLink }
        let item=StudioItem(id:UUID(),name:"YouTube video",kind:.youtube,location:url.absoluteString)
        try persist([item]+items);selected=item;message=""
    }
    func remove(_ item:StudioItem) {
        do {
            try persist(items.filter{$0.id != item.id})
            if selected?.id==item.id { selected=items.first }
            if item.kind != .youtube,let file=url(item) { try? FileManager.default.removeItem(at:file) }
        } catch { message=error.localizedDescription }
    }
}
private struct StudioVideo: View {
    @State private var player: AVPlayer
    @Environment(\.scenePhase) private var phase
    init(url:URL) { _player=State(initialValue:AVPlayer(url:url)) }
    var body:some View {
        VideoPlayer(player:player).frame(minHeight:200).onDisappear{player.pause()}
            .onChange(of:phase){ _,value in if value != .active {player.pause()} }
    }
}
struct StudioPreview:View {
    let item:StudioItem
    let url:URL
    var fullScreen=false
    var body:some View {
        switch item.kind {
        case .photo:
            if let source=CGImageSourceCreateWithURL(url as CFURL,nil),
               let img=CGImageSourceCreateThumbnailAtIndex(source,0,[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:1600] as CFDictionary) {
                Image(uiImage:UIImage(cgImage:img)).resizable().scaledToFit().frame(maxHeight:fullScreen ? .infinity : 300).accessibilityLabel(item.name)
            } else { Text("Photo unavailable").foregroundStyle(.secondary) }
        case .video: StudioVideo(url:url).id(item.id)
        case .document: DocumentPresentation(url:url).id(item.id)
        case .youtube:
            VStack(spacing:12) {
                Image(systemName:"play.rectangle.fill").font(.largeTitle)
                Text("YouTube video").font(.headline)
                Link("Open in YouTube",destination:url).buttonStyle(.borderedProminent)
                Text("Plays through YouTube. No video is downloaded.").font(.caption).foregroundStyle(.secondary)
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
private struct StudioPressStyle:ButtonStyle {
    @Environment(\.accessibilityReduceMotion) var reduced
    func makeBody(configuration:Configuration)->some View {
        configuration.label.scaleEffect(configuration.isPressed && !reduced ? 0.97 : 1)
            .animation(reduced ? nil:.spring(response:0.3,dampingFraction:0.7),value:configuration.isPressed)
    }
}
struct ProjectorScreen:View {
    @ObservedObject var library:StudioLibrary
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.colorScheme) private var scheme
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
    var tint:Color{scheme == .dark ? glacial:Color(red:0,green:0.39,blue:0.54)}
    var body:some View {
        ScrollView {
            VStack(alignment:.leading,spacing:16) {
                if let item=library.selected,let url=library.url(item) {
                    PrismPanel(title:"PREVIEW",subtitle:item.name){
                        StudioPreview(item:item,url:url)
                        if item.kind != .youtube{Button {presenting=true} label:{Label("Full-screen presentation",systemImage:"arrow.up.left.and.arrow.down.right").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(.borderedProminent)}
                    }
                }else{
                    HStack(spacing:14){
                        PrismGpu(enabled:!reduced && !ProcessInfo.processInfo.isLowPowerModeEnabled).frame(width:64,height:64)
                        VStack(alignment:.leading,spacing:6){Text("Your world, in view.").font(.title2.weight(.semibold));Text("Media, documents and presentations.").font(.subheadline).foregroundStyle(.secondary)}
                        Spacer(minLength:0)
                    }.padding(16).frame(maxWidth:.infinity,alignment:.leading).background(.thinMaterial,in:RoundedRectangle(cornerRadius:20))
                }
                Button {types=[.item];filePicker=true;tick+=1} label:{
                    Label("Import content",systemImage:"plus").font(.headline).frame(maxWidth:.infinity,minHeight:48)
                }.buttonStyle(.borderedProminent).disabled(busy)
                Text("Sources").font(.title3.weight(.semibold))
                VStack(spacing:8){
                    SourceRow(title:"Media",subtitle:"Photos and videos",symbol:"photo.on.rectangle",color:tint){source = .media;tick+=1}
                    Divider()
                    SourceRow(title:"Documents",subtitle:"PDF, PowerPoint, Word, Excel & more",symbol:"doc.on.doc",color:scheme == .dark ? ember:Color(red:0.48,green:0.27,blue:0.07)){source = .documents;tick+=1}
                    Divider()
                    SourceRow(title:"Online",subtitle:"YouTube video links",symbol:"globe",color:scheme == .dark ? Color(red:0.78,green:0.68,blue:0.98):Color(red:0.36,green:0.22,blue:0.66)){source = .online;tick+=1}
                }.padding(14).background(.thinMaterial,in:RoundedRectangle(cornerRadius:20)).overlay(RoundedRectangle(cornerRadius:20).strokeBorder(.primary.opacity(0.12),lineWidth:1)).disabled(busy)
                if busy {ProgressView("Importing…")}
                if !library.message.isEmpty {Text(library.message).font(.callout)}
                Text("Recent content").font(.title3.weight(.semibold))
                if library.items.isEmpty{Text("Imported content will appear here.").font(.callout).foregroundStyle(.secondary).padding(.vertical,10)}
                ForEach(Array(library.items.prefix(3))){item in
                    Button {library.selected=item} label:{Label(item.name,systemImage:item.kind == .document ? "doc":item.kind == .video ? "film":item.kind == .youtube ? "play.rectangle":"photo").frame(maxWidth:.infinity,alignment:.leading).padding(10)}.buttonStyle(.bordered)
                }
                Label("Physical projection unavailable on this device",systemImage:"info.circle").font(.footnote).foregroundStyle(.secondary).padding(.vertical,8)
            }.padding(16)
        }.tint(tint).sensoryFeedback(.selection,trigger:tick)
        .sheet(item:$source,onDismiss:{
            if pendingFiles{pendingFiles=false;filePicker=true}
            if pendingPhotos{pendingPhotos=false;photoPicker=true}
        }){group in
            VStack(alignment:.leading,spacing:20){
                HStack{Text(group.rawValue.capitalized).font(.title2.bold());Spacer();Button("Done"){source=nil}}
                if group == .media {
                    SourceRow(title:"Photo library",subtitle:"Choose a photo",symbol:"photo",color:tint){photoOnly=true;pendingPhotos=true;source=nil}
                    SourceRow(title:"Videos",subtitle:"Choose a video",symbol:"film",color:tint){photoOnly=false;pendingPhotos=true;source=nil}
                    SourceRow(title:"Browse media files",subtitle:"Device and cloud providers",symbol:"folder",color:tint){types=[.image,.movie];pendingFiles=true;source=nil}
                }else if group == .documents {
                    Text("Import PDF, Word, PowerPoint, Excel, OpenDocument or text files. Preview support depends on format and device.").foregroundStyle(.secondary)
                    Button {types=DocumentPolicy.extensions.sorted().compactMap{UTType(filenameExtension:$0)};pendingFiles=true;source=nil} label:{Label("Choose document",systemImage:"folder").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(.borderedProminent)
                }else{
                    Text("YouTube video link").font(.headline)
                    TextField("https://www.youtube.com/…",text:$link,prompt:Text("Paste video link").foregroundStyle(.secondary)).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled().padding(12).background(.regularMaterial,in:RoundedRectangle(cornerRadius:12)).overlay(RoundedRectangle(cornerRadius:12).strokeBorder(.primary.opacity(0.25)))
                    Button("Add link"){do{try library.addLink(link);link="";source=nil}catch{library.message=error.localizedDescription}}.buttonStyle(.borderedProminent).disabled(link.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                    if !library.message.isEmpty{Text(library.message).font(.callout)}
                    Text("Opens in YouTube. No downloads.").font(.caption).foregroundStyle(.secondary)
                }
                Spacer(minLength:0)
            }.padding(24).presentationDetents([.medium,.large]).presentationDragIndicator(.visible).tint(tint)
        }
        .fullScreenCover(isPresented:$presenting){
            if let item=library.selected,let url=library.url(item){
                VStack(spacing:12){
                    HStack{Text(item.name).font(.headline).lineLimit(2);Spacer();Button("Done"){presenting=false}.padding(10)}.padding(.horizontal)
                    StudioPreview(item:item,url:url,fullScreen:true).frame(maxWidth:.infinity,maxHeight:.infinity)
                }.padding(.vertical).background(scheme == .dark ? midnight:Color.white).tint(tint)
            }
        }
        .fileImporter(isPresented:$filePicker,allowedContentTypes:types,allowsMultipleSelection:false){result in
            do{if let url=try result.get().first{try library.addFile(url)}}catch{library.message=error.localizedDescription}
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
                if library.items.isEmpty {ContentUnavailableView("Your library is empty",systemImage:"photo.on.rectangle",description:Text("Import photos, videos, documents or YouTube links in Projector.")).frame(maxWidth:.infinity)}
                ForEach(library.items){item in
                    PrismPanel(title:item.kind.rawValue.uppercased(),subtitle:item.name){
                        Button("Open preview"){library.selected=item;open()}.buttonStyle(.borderedProminent)
                        Button("Remove",role:.destructive){library.remove(item)}.buttonStyle(.bordered)
                    }
                }
                if !library.message.isEmpty {Text(library.message)}
            }.padding(16)
        }
    }
}
