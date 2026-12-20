import SwiftUI

@main
struct HomEaseApp: App {
    init() {
        HomEaseAppearance.configureLegacyChromeIfNeeded()
    }

    var body: some Scene {
        WindowGroup {
            RootContentView()
                .preferredColorScheme(.light)
        }
    }
}
