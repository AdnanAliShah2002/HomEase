import SwiftUI

enum AppLanguage: String, CaseIterable, Codable, Identifiable {
    case english = "en"
    case urdu = "ur"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .english: return "English"
        case .urdu: return "Urdu"
        }
    }

    var nativeName: String {
        switch self {
        case .english: return "English"
        case .urdu: return "اردو"
        }
    }

    var layoutDirection: LayoutDirection {
        self == .urdu ? .rightToLeft : .leftToRight
    }

    var isUrdu: Bool { self == .urdu }
}
