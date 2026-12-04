import Foundation
enum LabPolicy {
    static let duration: Double = 15
    static let cooldown: Double = 30
    static func levelAllowed(_ value: Double) -> Bool { value.isFinite && (0.05...0.30).contains(value) }
    static func expired(now:Double, deadline:Double) -> Bool { !now.isFinite || !deadline.isFinite || now >= deadline }
}
