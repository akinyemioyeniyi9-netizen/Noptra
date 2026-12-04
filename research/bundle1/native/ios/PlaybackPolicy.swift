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
    // Optional for backward-compatible decoding of earlier preferences.
    var equalizer:[Double]? = nil
    var eqGains:[Double]{AudioEqualizerPolicy.gains(equalizer ?? [])}
}

struct MotionFrame { let opacity:Double; let offset:Double; let scale:Double; let rotation:Double }
enum PresentationMotion {
    static func frame(_ style:String, _ progress:Double, reduced:Bool)->MotionFrame {
        let p = reduced ? 1.0 : min(1,max(0,progress.isFinite ? progress:1))
        let q=1-p
        switch style {
        case "Crossfade":return MotionFrame(opacity:p,offset:0,scale:1,rotation:0)
        case "Dissolve":return MotionFrame(opacity:p*p*(3-2*p),offset:0,scale:1,rotation:0)
        case "Slide":return MotionFrame(opacity:p,offset:32*q,scale:1,rotation:0)
        case "Zoom":return MotionFrame(opacity:p,offset:0,scale:0.90+0.10*p,rotation:0)
        case "3D":return MotionFrame(opacity:p,offset:0,scale:0.96+0.04*p,rotation:18*q)
        default:return MotionFrame(opacity:1,offset:0,scale:1,rotation:0)
        }
    }
    static func sleepSeconds(_ minutes:Int)->Int { min(180,max(0,minutes))*60 }
    static func dissolveThreshold(_ index:Int)->Double{Double(((index%324)*137+53)%324)/324.0}
    static func outgoingOpacity(_ style:String,_ progress:Double,reduced:Bool)->Double{
        guard !reduced,progress.isFinite,progress<1 else{return 0}
        return style=="Crossfade" || style=="Dissolve" ? 1:0
    }
}

enum AudioEqualizerPolicy{
    static let labels=["Bass","Mid","Treble"]
    static func gains(_ values:[Double])->[Double]{
        (0..<3).map{index in
            guard values.indices.contains(index),values[index].isFinite else{return 0}
            return min(6,max(-12,values[index]))
        }
    }
    static func headroom(_ values:[Double])->Double{ -gains(values).reduce(0){$0+max(0,$1)} }
}

// Smoothed sample-envelope motion. A bass rise is an onset estimate, not a certified beat clock.
struct ReactiveAudioMotion:Equatable{
    private(set) var bass=0.0,mid=0.0,high=0.0,amplitude=0.0,pulse=0.0,angle=0.0
    private var targets=[0.0,0.0,0.0,0.0]
    private var onset=0.0
    static func bounded(_ value:Double)->Double{value.isFinite ? min(1,max(0,value)):0}
    mutating func ingest(bass:Double,mid:Double,high:Double,amplitude:Double){
        let b=Self.bounded(bass)
        onset=max(onset,Self.bounded((b-targets[0]-0.06)*4))
        targets=[b,Self.bounded(mid),Self.bounded(high),Self.bounded(amplitude)]
    }
    mutating func tick(_ seconds:Double){
        let dt=seconds.isFinite ? min(0.15,max(0,seconds)):0
        let factor=1-exp(-dt*4)
        bass+=(targets[0]-bass)*factor;mid+=(targets[1]-mid)*factor
        high+=(targets[2]-high)*factor;amplitude+=(targets[3]-amplitude)*factor
        onset*=exp(-dt*3.4)
        pulse+=(onset-pulse)*factor
        angle=(angle+dt*(0.12+0.30*mid)).truncatingRemainder(dividingBy:2*Double.pi)
    }
    var energy:Double{Self.bounded(0.35*amplitude+0.45*bass+0.20*pulse)}
    var lift:Double{Self.bounded(mid)}
    var spark:Double{Self.bounded(0.65*high+0.35*pulse)}
}
