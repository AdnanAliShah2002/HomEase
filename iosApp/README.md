# HomEase iOS (SwiftUI)

Native SwiftUI iOS client for **HomEase** (`com.fyntryx.homease.ios`), built against the live HomEase Supabase backend (`nsqrfagylbqrwlbvnsug`) and Android Phase 5.2 specification (`bb61f1a`).

## Project Location
- Xcode Project: `iosApp/HomEase.xcodeproj`
- Scheme: `HomEase` (iOS 17.0+, `iphoneos` + `iphonesimulator`)
- Dependencies: Only `AgoraAudio_iOS` (`RtcBasic`, via Swift Package Manager) for in-app Agora RTC voice calls. Supabase REST, Auth, Storage, Edge Functions, and Phoenix Realtime WebSockets use native `URLSession`, `URLSessionWebSocketTask`, and Keychain (`HomEaseKeychainStore`) to keep SSD footprint minimal.

## Architecture
- `HomEase/App/` — `HomEaseApp`, `RootContentView`, `Info.plist` (Microphone, Location When In Use, Photo Library permissions)
- `HomEase/Core/DesignSystem/` — Warm Ivory (`#FAF9F5`), Evergreen (`#153C30`), Apricot (`#FF9368`), Deep Ink (`#192A24`), Manrope + Noto Sans Arabic CoreText font loader, vector service emblems, `ServiceLifecycleTimeline`, offline & guest banners
- `HomEase/Core/Models/` — `DomainModels`, `HomeMemoryEngine`, `OfferRanker`
- `HomEase/Core/Services/` — `HomEaseSupabaseClient`, `SupabaseRealtimeClient`, `CategoryDetectionService`, `GeoapifyService`, `LocationManager`, `LocalNotificationManager`, `AgoraVoiceManager`, `KeychainSessionStore`
- `HomEase/Core/ViewModel/` — `HomEaseViewModel` (auth/session refresh, guest mode, intake, dispatch, offers, quotes, ratings, disputes, provider presence, chat, and Agora call signaling)
- `HomEase/Features/` — `Auth`, `Customer` (`Home`, `Activity`, `My Home`, `Profile`, `LiveTrackingMapView`, `CustomerRequestFlowView`), `Provider` (`Work`, `Jobs`, `Account`), `Comms` (`JobChatView`, `InCallView`, `IncomingCallSheet`)

## Building & Running in Simulator
```bash
cd iosApp
xcodebuild -project HomEase.xcodeproj -scheme HomEase \
  -destination 'platform=iOS Simulator,name=iPhone 17' \
  -derivedDataPath /tmp/HomEaseDerivedData test
```

## Installing on a Physical iPhone (Personal Team)
1. Connect your iPhone via USB and unlock it (**Trust This Computer** if prompted).
2. Enable **Developer Mode** on the iPhone (`Settings → Privacy & Security → Developer Mode`).
3. Open `iosApp/HomEase.xcodeproj` in Xcode.
4. Select the **HomEase** target → **Signing & Capabilities**.
5. Sign in with your Apple Account (**Xcode → Settings → Accounts**), select your **Personal Team**, and ensure **Automatically manage signing** is checked (if `com.fyntryx.homease.ios` is already claimed globally, change Bundle Identifier to a unique suffix such as `com.fyntryx.homease.ios.<yourname>`).
6. Select your connected iPhone as the run destination and press **Cmd+R**.
7. On first launch on the iPhone, trust the developer profile under **Settings → General → VPN & Device Management**.

## Capabilities Requiring Paid Apple Developer Membership
- **Production Remote Push Notifications (APNs / FCM):** Excluded from entitlements so Personal Team signing works without a paid Apple Developer Program account. While active, the app delivers foreground/local `UNUserNotificationCenter` alerts backed by Supabase Realtime & polling.
- **PushKit / CallKit VoIP Background Wakeups & Associated Domains / TestFlight:** Require an enrolled Apple Developer Program team.
