import Foundation
enum PrismMotion {
    static let duration: Double = 2600
    static func phase(_ t:Double,_ start:Double,_ span:Double)->Double {
        guard t.isFinite, span>0 else { return 0 }
        let x=min(1,max(0,(t-start)/span)); return 1-pow(1-x,3)
    }
    static func blade(_ t:Double,_ i:Int)->Double { phase(t,220+Double(i)*110,950) }
    static func core(_ t:Double)->Double { phase(t,1250,500) }
    static func word(_ t:Double)->Double { phase(t,1650,650) }
}
