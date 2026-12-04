import Foundation
enum PlaybackPolicy {
    static let audioExtensions:Set<String> = ["mp3","wav","wave","aac","m4a","flac","ogg","oga","aiff","aif","opus","caf"]
    static let visualNames=["Liquid Prism","Aurora","Nebula","Pulse","Particle Flow","Crystal","Wavefield","Solar","Kaleidoscope","Abyss","Silk","Infinity"]
    // Media groups share a category; documents are grouped by exact, case-insensitive extension.
    static func queueGroup(kind:String, fileExtension:String)->String {
        let category=kind.lowercased()
        return category == "document" ? "document:"+fileExtension.lowercased():category
    }
    // Preserve the existing manual order. Insert immediately after the last matching item.
    static func insertionIndex(groups:[String],incoming:String)->Int {
        groups.lastIndex(of:incoming).map{$0+1} ?? groups.count
    }
    static func canPresent<ID:Hashable>(id:ID,queued:[ID],previewed:Set<ID>)->Bool {
        queued.contains(id) && previewed.contains(id)
    }
    static func presentationStart<ID:Equatable>(ids:[ID],confirmed:ID?,cursor:ID?)->Int? {
        if let confirmed=confirmed,let index=ids.firstIndex(of:confirmed){return index}
        if let cursor=cursor,let index=ids.firstIndex(of:cursor){return index}
        return ids.isEmpty ? nil:0
    }
    // Automatic progression is restricted to the current group, even after manual reordering.
    static func groupNext(groups:[String],current:Int,repeatMode:String,shuffle:Bool,visited:Set<Int> = [])->Int? {
        guard groups.indices.contains(current) else{return nil}
        if repeatMode=="One"{return current}
        let matching=groups.indices.filter{groups[$0]==groups[current]}
        let remaining=matching.filter{$0>current}
        if shuffle{
            let unplayed=matching.filter{$0 != current && !visited.contains($0)}
            if let next=unplayed.randomElement(){return next}
            return repeatMode=="All" ? (matching.filter{$0 != current}.randomElement() ?? current):nil
        }
        if let next=remaining.first{return next}
        return repeatMode=="All" ? matching.first:nil
    }
    static func nextIndex(count:Int,current:Int,direction:Int,repeatMode:String,automatic:Bool)->Int? {
        guard count>0,current>=0,current<count else{return nil}
        if automatic && repeatMode=="One"{return current}
        let next=current+(direction<0 ? -1:1)
        if (0..<count).contains(next){return next}
        return repeatMode=="All" ? (next+count)%count:nil
    }
    static func duration(_ value:Double)->Double {value.isFinite ? min(3600,max(1,value)):10}
}
struct PlaybackPreferences:Codable,Equatable {
    var automatic=false
    var duration=10.0
    var repeatMode="Off"
    var shuffle=false
    var transition="Crossfade"
    var speed=1.0
    var visual=0
    var rotateVisuals=false
    var visualIntensity=0.6
    var palette=0
    var autoHide=true
}
