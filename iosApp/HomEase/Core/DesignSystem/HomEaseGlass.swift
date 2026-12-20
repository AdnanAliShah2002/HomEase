import SwiftUI
import UIKit

// MARK: - Concierge Motion & Haptics

enum HomEaseHaptics {
    static func selection() {
        let gen = UISelectionFeedbackGenerator()
        gen.selectionChanged()
    }

    static func impact(_ style: UIImpactFeedbackGenerator.FeedbackStyle = .light) {
        let gen = UIImpactFeedbackGenerator(style: style)
        gen.impactOccurred()
    }

    static func notify(_ type: UINotificationFeedbackGenerator.FeedbackType) {
        let gen = UINotificationFeedbackGenerator()
        gen.notificationOccurred(type)
    }
}

enum HomEaseMotion {
    static let spring = Animation.spring(response: 0.34, dampingFraction: 0.84)

    static func animateIfAllowed(_ reduceMotion: Bool, _ body: () -> Void) {
        if reduceMotion {
            body()
        } else {
            withAnimation(spring, body)
        }
    }
}

// MARK: - Legacy Navigation & Tab Chrome (Pre-iOS 26 Fallback Only)
// On iOS 26+, SwiftUI TabView and NavigationStack render genuine floating Liquid Glass natively.

enum HomEaseAppearance {
    private static var didConfigure = false

    static func configureLegacyChromeIfNeeded() {
        guard !didConfigure else { return }
        didConfigure = true

        if #unavailable(iOS 26.0) {
            let tabAppearance = UITabBarAppearance()
            tabAppearance.configureWithDefaultBackground()
            tabAppearance.backgroundEffect = UIBlurEffect(style: .systemChromeMaterialLight)
            tabAppearance.backgroundColor = UIColor(red: 250.0 / 255.0, green: 249.0 / 255.0, blue: 245.0 / 255.0, alpha: 0.90)
            tabAppearance.shadowColor = UIColor(red: 223.0 / 255.0, green: 223.0 / 255.0, blue: 215.0 / 255.0, alpha: 0.85)

            let selectedColor = UIColor(red: 21.0 / 255.0, green: 60.0 / 255.0, blue: 48.0 / 255.0, alpha: 1.0)
            let unselectedColor = UIColor(red: 88.0 / 255.0, green: 99.0 / 255.0, blue: 94.0 / 255.0, alpha: 1.0)

            for item in [tabAppearance.stackedLayoutAppearance, tabAppearance.inlineLayoutAppearance, tabAppearance.compactInlineLayoutAppearance] {
                item.selected.iconColor = selectedColor
                item.selected.titleTextAttributes = [.foregroundColor: selectedColor]
                item.normal.iconColor = unselectedColor
                item.normal.titleTextAttributes = [.foregroundColor: unselectedColor]
            }

            UITabBar.appearance().standardAppearance = tabAppearance
            UITabBar.appearance().scrollEdgeAppearance = tabAppearance

            let navAppearance = UINavigationBarAppearance()
            navAppearance.configureWithDefaultBackground()
            navAppearance.backgroundEffect = UIBlurEffect(style: .systemChromeMaterialLight)
            navAppearance.backgroundColor = UIColor(red: 250.0 / 255.0, green: 249.0 / 255.0, blue: 245.0 / 255.0, alpha: 0.92)
            navAppearance.shadowColor = UIColor(red: 223.0 / 255.0, green: 223.0 / 255.0, blue: 215.0 / 255.0, alpha: 0.65)
            UINavigationBar.appearance().standardAppearance = navAppearance
            UINavigationBar.appearance().scrollEdgeAppearance = navAppearance
        }
    }
}

// MARK: - Selective Liquid Glass Surfaces (iOS 26+ Native, Material Fallback < iOS 26)

struct ConciergeGlassContainer<Content: View>: View {
    let spacing: CGFloat
    @ViewBuilder let content: () -> Content

    init(spacing: CGFloat = 8, @ViewBuilder content: @escaping () -> Content) {
        self.spacing = spacing
        self.content = content
    }

    var body: some View {
        if #available(iOS 26.0, *) {
            GlassEffectContainer(spacing: spacing) {
                content()
            }
        } else {
            content()
        }
    }
}

private struct ConciergeGlassModifier<S: Shape>: ViewModifier {
    let shape: S
    let tint: Color?
    let interactive: Bool
    let fallbackColor: Color

    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency

    func body(content: Content) -> some View {
        if reduceTransparency {
            content
                .background(tint ?? fallbackColor, in: shape)
                .overlay(shape.stroke(HomEaseColors.hairline, lineWidth: 1))
        } else if #available(iOS 26.0, *) {
            let base: Glass = {
                var g = Glass.regular
                if let tint { g = g.tint(tint) }
                if interactive { g = g.interactive() }
                return g
            }()
            content.glassEffect(base, in: shape)
        } else {
            content
                .background {
                    if let tint {
                        shape.fill(tint)
                            .overlay(shape.fill(.ultraThinMaterial).opacity(0.28))
                    } else {
                        shape.fill(.ultraThinMaterial)
                            .overlay(shape.fill(fallbackColor.opacity(0.55)))
                    }
                }
                .overlay(shape.stroke(HomEaseColors.hairline.opacity(0.85), lineWidth: 0.8))
                .shadow(color: HomEaseColors.pineDark.opacity(0.06), radius: 6, x: 0, y: 2)
        }
    }
}

extension View {
    func conciergeGlass<S: Shape>(
        in shape: S = Capsule(),
        tint: Color? = nil,
        interactive: Bool = false,
        fallbackColor: Color = HomEaseColors.card
    ) -> some View {
        modifier(ConciergeGlassModifier(shape: shape, tint: tint, interactive: interactive, fallbackColor: fallbackColor))
    }

    @ViewBuilder
    func conciergeTabBarMinimizeIfAvailable() -> some View {
        if #available(iOS 26.0, *) {
            self.tabBarMinimizeBehavior(.onScrollDown)
        } else {
            self
        }
    }
}
