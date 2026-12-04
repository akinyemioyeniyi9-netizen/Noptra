import Foundation
struct ProjectorGeometry {
    static let diagonalCM = 14.0 * 2.54
    static let widthCM = diagonalCM * 16 / sqrt(337)
    static let heightCM = diagonalCM * 9 / sqrt(337)
    static func horizontalFOV(_ distance: Double) -> Double {
        2 * atan(widthCM / (2 * max(20, min(50, distance)))) * 180 / .pi
    }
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
