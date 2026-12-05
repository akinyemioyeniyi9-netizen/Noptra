// Generated from design/tokens.json. Do not edit.
import SwiftUI

enum Tokens {
    static func bgBase(_ dark: Bool) -> Color { rgb(dark ? 0x05070D : 0xF4F7FB) }
    static func bgRaised(_ dark: Bool) -> Color { rgb(dark ? 0x0B1020 : 0xFFFFFF) }
    static func bgOverlay(_ dark: Bool) -> Color { rgb(dark ? 0x161C2E : 0xE9EEF6) }
    static func textPrimary(_ dark: Bool) -> Color { rgb(dark ? 0xF4F7FB : 0x0B1020) }
    static func textSecondary(_ dark: Bool) -> Color { rgb(dark ? 0xA7B1C6 : 0x4A5670) }
    static func accentPrimary(_ dark: Bool) -> Color { rgb(dark ? 0x75DFFF : 0x0A84B8) }
    static func accentPro(_ dark: Bool) -> Color { rgb(dark ? 0x8B7CFF : 0x5B4BE0) }
    static func accentWarm(_ dark: Bool) -> Color { rgb(dark ? 0xFFB86B : 0xB9650E) }
    static func statusSuccess(_ dark: Bool) -> Color { rgb(dark ? 0x3DDC97 : 0x12804F) }
    static func statusDanger(_ dark: Bool) -> Color { rgb(dark ? 0xFF5A6A : 0xC21F33) }
    static func metalTitanium(_ dark: Bool) -> Color { rgb(dark ? 0xC9CED8 : 0x7A8291) }
    private static func rgb(_ n: UInt32) -> Color { Color(red: Double((n >> 16) & 255)/255, green: Double((n >> 8) & 255)/255, blue: Double(n & 255)/255) }
    static let space4: CGFloat = 4
    static let space8: CGFloat = 8
    static let space12: CGFloat = 12
    static let space16: CGFloat = 16
    static let space20: CGFloat = 20
    static let space24: CGFloat = 24
    static let space32: CGFloat = 32
    static let space40: CGFloat = 40
    static let space56: CGFloat = 56
    static let typeDisplay: CGFloat = 40
    static let typeTitle1: CGFloat = 28
    static let typeTitle2: CGFloat = 22
    static let typeHeadline: CGFloat = 17
    static let typeBody: CGFloat = 17
    static let typeCallout: CGFloat = 15
    static let typeCaption: CGFloat = 12
    static let lineDisplay: CGFloat = 44
    static let lineTitle1: CGFloat = 34
    static let lineTitle2: CGFloat = 28
    static let lineHeadline: CGFloat = 22
    static let lineBody: CGFloat = 24
    static let lineCallout: CGFloat = 20
    static let lineCaption: CGFloat = 16
    static let radiusChip: CGFloat = 10
    static let radiusControl: CGFloat = 14
    static let radiusCard: CGFloat = 20
    static let radiusSheet: CGFloat = 28
    static let radiusPill: CGFloat = 9999
    static let phoneMargin: CGFloat = 20
    static let tabletMargin: CGFloat = 32
    static let instantMs: Int = 100
    static let quickMs: Int = 160
    static let standardMs: Int = 260
    static let heroMs: Int = 420
    static let signatureMs: Int = 900
    static let snappyResponse: Double = 0.3
    static let snappyDamping: Double = 0.86
    static let smoothResponse: Double = 0.45
    static let smoothDamping: Double = 0.9
    static let bouncyResponse: Double = 0.5
    static let bouncyDamping: Double = 0.72
    static let pressScale: Double = 0.97
    static let hapticSelection: String = "light tick"
    static let hapticPresent: String = "two-step transient"
    static let hapticConnect: String = "two-step transient"
    static let hapticStop: String = "firm single"
    static let hapticError: String = "system error"
    static let levels: Int = 3
    static let hairlinePt: Double = 0.5
    static let hairlineOpacity: Double = 0.24
    static let fontDisplay: String = "Sora"
    static let fontUi: String = "system"
    static let fontNumerals: String = "system monospaced"
}
