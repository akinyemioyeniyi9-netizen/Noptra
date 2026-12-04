import Foundation
@main struct PolicyTest {
    static func main() {
        precondition(LabPolicy.levelAllowed(0.05) && LabPolicy.levelAllowed(0.30))
        for bad in [-1,0,0.301,Double.nan,Double.infinity] { precondition(!LabPolicy.levelAllowed(bad)) }
        precondition(!LabPolicy.expired(now:14.99,deadline:15))
        precondition(LabPolicy.expired(now:15,deadline:15))
        precondition(LabPolicy.expired(now:Double.nan,deadline:15))
        precondition(LabPolicy.duration==15 && LabPolicy.cooldown==30)
        precondition(PrismMotion.blade(0,0)==0)
        precondition(PrismMotion.blade(800,0)>PrismMotion.blade(800,5))
        precondition(PrismMotion.core(1000)==0 && PrismMotion.word(1500)==0)
        for j in 0..<6 { precondition(PrismMotion.blade(2600,j)==1) }
        precondition(PrismMotion.word(2600)==1 && PrismMotion.phase(.nan,0,1)==0)
        print("Swift safety and brand motion assertions passed")
    }
}
