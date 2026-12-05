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
}
