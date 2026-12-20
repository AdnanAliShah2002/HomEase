import SwiftUI
import CoreText
import UIKit

enum HomEaseFontWeight {
    case medium
    case semibold
    case bold
    case extrabold
}

/// Loads bundled TTF fonts directly via CoreGraphics/CoreText so weights with identical
/// upstream PostScript names (e.g. Manrope static instances) never collide under UIAppFonts.
final class HomEaseFontLoader {
    static let shared = HomEaseFontLoader()

    private var cache: [String: CGFont] = [:]

    private init() {
        let files = [
            "he_ui_500", "he_ui_600", "he_ui_700", "he_ui_800",
            "he_display_500", "he_urdu_500", "he_urdu_700"
        ]
        for name in files {
            if let url = Self.findFontURL(named: name),
               let provider = CGDataProvider(url: url as CFURL),
               let cgFont = CGFont(provider) {
                cache[name] = cgFont
            }
        }
    }

    private static func findFontURL(named name: String) -> URL? {
        Bundle.main.url(forResource: name, withExtension: "ttf", subdirectory: "Fonts")
            ?? Bundle.main.url(forResource: name, withExtension: "ttf")
    }

    func font(
        resource: String,
        size: CGFloat,
        fallbackWeight: UIFont.Weight = .regular,
        textStyle: UIFont.TextStyle = .body
    ) -> Font {
        let scaledSize = UIFontMetrics(forTextStyle: textStyle).scaledValue(for: size)
        if let cgFont = cache[resource] {
            let ctFont = CTFontCreateWithGraphicsFont(cgFont, scaledSize, nil, nil)
            return Font(ctFont)
        }
        return Font.system(size: scaledSize, weight: fallbackWeight.swiftUIWeight)
    }
}

private extension UIFont.Weight {
    var swiftUIWeight: Font.Weight {
        switch self {
        case .medium: return .medium
        case .semibold: return .semibold
        case .bold: return .bold
        case .heavy, .black: return .heavy
        default: return .regular
        }
    }
}

enum HomEaseFont {
    static func ui(
        _ size: CGFloat,
        weight: HomEaseFontWeight = .medium,
        language: AppLanguage = .english,
        textStyle: UIFont.TextStyle = .body
    ) -> Font {
        if language == .urdu {
            let file = (weight == .bold || weight == .extrabold) ? "he_urdu_700" : "he_urdu_500"
            let fallback: UIFont.Weight = (weight == .bold || weight == .extrabold) ? .bold : .medium
            return HomEaseFontLoader.shared.font(resource: file, size: size, fallbackWeight: fallback, textStyle: textStyle)
        }
        let (file, fallback): (String, UIFont.Weight) = switch weight {
        case .medium: ("he_ui_500", .medium)
        case .semibold: ("he_ui_600", .semibold)
        case .bold: ("he_ui_700", .bold)
        case .extrabold: ("he_ui_800", .heavy)
        }
        return HomEaseFontLoader.shared.font(resource: file, size: size, fallbackWeight: fallback, textStyle: textStyle)
    }

    static func display(
        _ size: CGFloat,
        weight: HomEaseFontWeight = .extrabold,
        language: AppLanguage = .english
    ) -> Font {
        ui(size, weight: weight, language: language, textStyle: .title1)
    }

    static func editorial(
        _ size: CGFloat,
        language: AppLanguage = .english
    ) -> Font {
        if language == .urdu {
            return ui(size, weight: .bold, language: .urdu, textStyle: .title1)
        }
        return HomEaseFontLoader.shared.font(
            resource: "he_display_500",
            size: size,
            fallbackWeight: .medium,
            textStyle: .title1
        )
    }
}
