import Foundation
struct ProjectorGeometry {
    static let diagonalCM = 14.0 * 2.54
    static let widthCM = diagonalCM * 16 / sqrt(337)
    static let heightCM = diagonalCM * 9 / sqrt(337)
    static func horizontalFOV(_ distance: Double) -> Double {
        2 * atan(widthCM / (2 * max(5, min(50, distance)))) * 180 / .pi
    }
}
// How presented content is prepared for an external screen, a lens or a plain wall. Pure data, no hardware access.
enum ProjectionMode:String,CaseIterable {
    case screen,lens,wall
    var label:String{switch self{case .screen:return "Screen";case .lens:return "Lens";case .wall:return "Plain wall"}}
    var summary:String{switch self{
        case .screen:return "This phone or a connected screen"
        case .lens:return "Phone screen behind a magnifier lens, held 10 to 50 cm from a wall"
        case .wall:return "Bright content on a black surround for a wall or pico projector"}}
}
struct ProjectionSettings:Equatable {
    var mode:ProjectionMode = .screen
    var mirror = false
    var flip = false
    var keystoneH = 0
    var keystoneV = 0
    var margin = 0
    var dark:Bool{mode != .screen}
    var scaleX:CGFloat{mirror ? -1:1}
    var scaleY:CGFloat{flip ? -1:1}
    func normalized()->ProjectionSettings{
        var copy=self
        copy.keystoneH=min(30,max(-30,keystoneH));copy.keystoneV=min(30,max(-30,keystoneV));copy.margin=min(48,max(0,margin))
        return copy
    }
    // A single convex lens inverts the image, so the lens preset pre-rotates content by 180 degrees (mirror + flip).
    func withMode(_ next:ProjectionMode)->ProjectionSettings{
        switch next{
        case .screen:return ProjectionSettings()
        case .lens:return ProjectionSettings(mode:.lens,mirror:true,flip:true,margin:16)
        case .wall:return ProjectionSettings(mode:.wall,margin:8)
        }
    }
    func encoded()->String{[mode.rawValue,"\(mirror)","\(flip)","\(keystoneH)","\(keystoneV)","\(margin)"].joined(separator:"|")}
    static func decode(_ text:String?)->ProjectionSettings{
        guard let parts=text?.split(separator:"|",omittingEmptySubsequences:false).map(String.init),parts.count==6,let mode=ProjectionMode(rawValue:parts[0]) else{return ProjectionSettings()}
        return ProjectionSettings(mode:mode,mirror:parts[1]=="true",flip:parts[2]=="true",keystoneH:Int(parts[3]) ?? 0,keystoneV:Int(parts[4]) ?? 0,margin:Int(parts[5]) ?? 0).normalized()
    }
}
func formatElapsed(_ interval:TimeInterval)->String{
    let seconds=Int(max(0,interval))
    return seconds>=3600 ? String(format:"%d:%02d:%02d",seconds/3600,seconds%3600/60,seconds%60):String(format:"%02d:%02d",seconds/60,seconds%60)
}
enum VideoLinks {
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
}
