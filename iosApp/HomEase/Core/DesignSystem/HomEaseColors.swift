import SwiftUI

enum HomEaseColors {
    // Canonical Concierge Palette (Phase 4/5 authoritative tokens)
    static let paper = Color(hex: 0xFAF9F5)
    static let card = Color(hex: 0xFFFEFA)
    static let tint = Color(hex: 0xEFEEE7)
    static let hairline = Color(hex: 0xDFDFD7)

    static let pine = Color(hex: 0x153C30)
    static let pineDark = Color(hex: 0x0E2921)
    static let pineLight = Color(hex: 0x1F5444)
    static let pineSoft = Color(hex: 0xE6EFEA)

    static let peach = Color(hex: 0xFF9368)
    static let peachDisabled = Color(hex: 0xFFD6BE)
    static let peachSoft = Color(hex: 0xFFE7DB)
    static let peachText = Color(hex: 0xA34421)

    static let ink = Color(hex: 0x192A24)
    static let quiet = Color(hex: 0x58635E)
    static let subtle = Color(hex: 0x7B8580)
    static let stone = Color(hex: 0xC8CCC4)

    // Semantic Status Accents
    static let mossJade = Color(hex: 0x1B664E)
    static let mossJadeContainer = Color(hex: 0xE5F0EB)
    static let conciergeEmerald = Color(hex: 0x10B981)
    static let conciergeEmeraldBright = Color(hex: 0x34D399)
    static let conciergeEmeraldDeep = Color(hex: 0x047857)
    static let conciergeEmeraldSoft = Color(hex: 0xD1FAE5)
    static let cedarAmber = Color(hex: 0xA34421)
    static let cedarAmberContainer = Color(hex: 0xFFF1EA)
    static let madderClay = Color(hex: 0x9E3628)
    static let madderClayContainer = Color(hex: 0xFDF0ED)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }

    init?(hexString: String) {
        let clean = hexString
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "#", with: "")
        guard clean.count == 6, let value = UInt32(clean, radix: 16) else { return nil }
        self.init(hex: value)
    }
}
