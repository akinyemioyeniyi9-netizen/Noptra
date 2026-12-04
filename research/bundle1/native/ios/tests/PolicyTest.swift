import Foundation
@main struct PolicyTest {
    static func main() {
        precondition(LabPolicy.levelAllowed(0.05) && LabPolicy.levelAllowed(0.30))
        for bad in [-1,0,0.301,Double.nan,Double.infinity] { precondition(!LabPolicy.levelAllowed(bad)) }
        precondition(!LabPolicy.expired(now:14.99,deadline:15))
        precondition(LabPolicy.expired(now:15,deadline:15))
        precondition(LabPolicy.expired(now:Double.nan,deadline:15))
        precondition(LabPolicy.duration==15 && LabPolicy.cooldown==30)
        print("Swift safety policy assertions passed")
    }
}
