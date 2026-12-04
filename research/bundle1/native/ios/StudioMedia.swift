import SwiftUI
import PhotosUI
import CoreTransferable
import UniformTypeIdentifiers
import AVKit
import ImageIO

enum MediaKind: String, Codable { case photo, video, youtube }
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
        case .unsupported: return "Choose a supported photo or video."
        case .tooLarge: return "Choose a file smaller than 250 MB."
        case .invalidLink: return "Enter a valid YouTube video link."
        }
    }
}
struct ProjectorGeometry {
    static let diagonalCM = 14.0 * 2.54
    static let widthCM = diagonalCM * 16 / sqrt(337)
    static let heightCM = diagonalCM * 9 / sqrt(337)
    static func horizontalFOV(_ distance: Double) -> Double {
        2 * atan(widthCM / (2 * max(20, min(50, distance)))) * 180 / .pi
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
        else { throw StudioError.unsupported }
        let id=UUID()
        let ext=source.pathExtension.lowercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(12)
        let name=id.uuidString+"."+(ext.isEmpty ? (kind == .photo ? "jpg":"mov") : String(ext))
        let dest=folder.appendingPathComponent(name)
        try FileManager.default.copyItem(at:source,to:dest)
        let item=StudioItem(id:id,name:kind == .photo ? "Photo \(items.count+1)" : "Video \(items.count+1)",kind:kind,location:name)
        do { try persist([item]+items);selected=item;message="" }
        catch { try? FileManager.default.removeItem(at:dest);throw error }
    }
    static func youtubeURL(_ text:String) -> URL? {
        guard let c=URLComponents(string:text.trimmingCharacters(in:.whitespacesAndNewlines)),
              c.scheme?.lowercased()=="https",c.user==nil,c.password==nil,c.port==nil,
              let host=c.host?.lowercased() else { return nil }
        let parts=c.path.split(separator:"/").map(String.init)
        let id:String?
        if host=="youtu.be",parts.count==1 { id=parts[0] }
        else if ["youtube.com","www.youtube.com","m.youtube.com"].contains(host) {
            if c.path=="/watch" { id=c.queryItems?.first(where:{$0.name=="v"})?.value }
            else if parts.count==2 && ["shorts","live"].contains(parts[0]) { id=parts[1] }
            else { id=nil }
        } else { id=nil }
        guard let id=id,id.utf8.count==11,id.utf8.allSatisfy({ (65...90).contains($0) || (97...122).contains($0) || (48...57).contains($0) || $0==45 || $0==95 }) else { return nil }
        return URL(string:"https://www.youtube.com/watch?v="+id)
    }
    func addLink(_ text:String) throws {
        guard let url=Self.youtubeURL(text) else { throw StudioError.invalidLink }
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
    var body:some View {
        switch item.kind {
        case .photo:
            if let source=CGImageSourceCreateWithURL(url as CFURL,nil),
               let img=CGImageSourceCreateThumbnailAtIndex(source,0,[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:1600] as CFDictionary) {
                Image(uiImage:UIImage(cgImage:img)).resizable().scaledToFit().frame(maxHeight:300).accessibilityLabel(item.name)
            } else { Text("Photo unavailable").foregroundStyle(.secondary) }
        case .video: StudioVideo(url:url).id(item.id)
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
struct ProjectorScreen:View {
    @ObservedObject var library:StudioLibrary
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var picker:PhotosPickerItem?
    @State private var filePicker=false
    @State private var link=""
    @State private var distance=30.0
    @State private var busy=false
    var body:some View {
        ScrollView {
            VStack(alignment:.leading,spacing:14) {
                if let item=library.selected,let url=library.url(item) {
                    PrismPanel(title:"ON-DEVICE PREVIEW",subtitle:item.name){StudioPreview(item:item,url:url)}
                } else {InstrumentHero(frozen:reduced || ProcessInfo.processInfo.isLowPowerModeEnabled)}
                PrismPanel(title:"SOURCE",subtitle:"Choose your media") {
                    PhotosPicker(selection:$picker,matching:.any(of:[.images,.videos])) {
                        Label("Photos & videos",systemImage:"photo.on.rectangle").frame(maxWidth:.infinity,minHeight:44)
                    }.buttonStyle(.borderedProminent).disabled(busy)
                    Button {filePicker=true} label:{Label("Browse files",systemImage:"folder").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(.bordered).disabled(busy)
                    TextField("YouTube video link",text:$link).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled().textFieldStyle(.roundedBorder)
                    Button("Add YouTube link"){do{try library.addLink(link);link=""}catch{library.message=error.localizedDescription}}.disabled(link.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                    if busy {ProgressView("Importing…")}
                    if !library.message.isEmpty {Text(library.message).foregroundStyle(.primary).font(.callout)}
                }
                PrismPanel(title:"PROJECTION",subtitle:"Physical output unavailable") {
                    Text("This phone has no verified image-forming light output. Media plays on this screen only.").font(.callout)
                    Text("Target: 14-inch · 16:9").font(.headline)
                    Text("Distance: \(Int(distance)) cm (target)")
                    Slider(value:$distance,in:20...50,step:1).accessibilityLabel("Target distance")
                    Text(String(format:"Required horizontal field: %.1f°",ProjectorGeometry.horizontalFOV(distance))).font(.caption).foregroundStyle(.secondary)
                    Button("Start projection"){}.buttonStyle(.borderedProminent).disabled(true).frame(maxWidth:.infinity)
                    Text("Focus, alignment and light output require supported projection hardware.").font(.caption)
                }
            }.padding(16)
        }
        .fileImporter(isPresented:$filePicker,allowedContentTypes:[.image,.movie],allowsMultipleSelection:false){result in
            do { if let url=try result.get().first { try library.addFile(url) } } catch {library.message=error.localizedDescription}
        }
        .onChange(of:picker){_,item in
            guard let item=item else {return};busy=true
            Task { @MainActor in
                defer {busy=false;picker=nil}
                do {
                    guard let file=try await item.loadTransferable(type:StudioImport.self) else {throw StudioError.unsupported}
                    defer {try? FileManager.default.removeItem(at:file.url)}
                    let kind:MediaKind=item.supportedContentTypes.contains(where:{$0.conforms(to:.movie)}) ? .video:.photo
                    try library.addFile(file.url,kind:kind)
                } catch {library.message=error.localizedDescription}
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
                if library.items.isEmpty {ContentUnavailableView("Your library is empty",systemImage:"photo.on.rectangle",description:Text("Add photos, videos or YouTube links in Projector.")).frame(maxWidth:.infinity)}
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
