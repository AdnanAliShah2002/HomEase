# HomEase — Store Submission, Privacy & Exhibition Distribution Pack

**Release Candidate Date:** December 22, 2026 (Exhibition Target: December 23, 2026)  
**Brand / Organization:** HomEase by Fyntryx  
**Package / Bundle IDs:**
- **Android:** `com.fyntryx.homease` (`versionCode: 1`, `versionName: "1.0"`, `minSdk: 24`, `targetSdk: 36`)
- **iOS:** `com.fyntryx.homease.ios` (`MARKETING_VERSION: 1.0`, `CURRENT_PROJECT_VERSION: 1`)
- **Web Portal & Public Disclosures:** `https://homease-admin-phi.vercel.app/` (`/download`, `/privacy`, `/delete-account`)

---

## 1. Store Listings (Google Play & Apple App Store)

### App Name & Subtitle
- **Title (30 chars max):** `HomEase — AI Home Services`
- **Short Description / Subtitle (Play 80 chars / App Store 30 chars):**
  - **iOS Subtitle (29 chars):** `AI Concierge & Trusted Pros`
  - **Play Short Description (78 chars):** `Describe home repairs in English or Urdu. Compare verified technicians live.`
- **Category:** House & Home / Lifestyle
- **Tags / Keywords:** `home repair, plumber, electrician, AC repair, appliance repair, Urdu, Islamabad, Pakistan`

### Full Store Description
HomEase transforms home maintenance into an intelligent, transparent marketplace. Instead of scrolling endless directories, describe what is wrong in English, Urdu, or Roman Urdu—or simply speak to HomEase Concierge.

**How HomEase Works (Understand → Resolve → Remember)**
1. **Understand:** AI-assisted intake classifies your request across Plumbing & Water, Electrical & Power, AC & Climate, or Appliance Repair, asks at most one concise clarifying question if needed, and links recurring issues to your saved household equipment in **My Home**.
2. **Resolve:** Compare transparent offers and counteroffers from nearby verified technicians ranked by price, rating, and distance—or authorize Smart Booking with an explicit budget and rating ceiling.
3. **Remember:** Track live technician milestones (`Accepted → On the way → Arrived → In progress → Completed`), approve diagnostic repair quotes before extra work begins, chat or call privately inside the app, and store repair records per appliance.

**Built for Verified Service Providers**
- Dedicated **Provider Workspace** and **Provider Copilot** in English and Urdu.
- Competitive bidding, revision versioning, diagnostic inspection quotes, and earnings overview.
- Mandatory CNIC identity verification reviewed by Operations HQ before dispatch eligibility.

---

## 2. App Icons & Visual Assets
- **Android Adaptive & Legacy Icons:** Present in `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.webp` and `mipmap-anydpi-v26/ic_launcher*.xml`.
- **Google Play 512×512 PNG Store Icon:** `docs/store-assets/play-store-icon-512.png` (exported from `AppIcon.png` via `sips`).
- **iOS Universal App Icons (1024×1024):** Verified in `iosApp/HomEase/Resources/Assets.xcassets/AppIcon.appiconset/` (`AppIcon.png`, `AppIcon-Dark.png`, `AppIcon-Tinted.png`).
- **Genuine Native Screenshots Ready for Store Frames:**
  - Android: Customer Home, Guest/Verified Profile, Activity, My Home, Bilingual Urdu Selection, WhatsApp Sign-In.
  - iOS: iPhone 17 Launch & Language Onboarding (capture additional signed-in Customer Home & Provider frames from the connected physical iPhone SE during rehearsal!).
  - Operations HQ Web: Landing & Vetting Console (`https://homease-admin-phi.vercel.app/`).

---

## 3. Privacy Disclosures, Permissions & Data Safety

| Data / Permission | Purpose | Collection / Sharing & Retention |
| --- | --- | --- |
| **Phone Number (OTP Auth)** | WhatsApp OTP sign-in via OTP.com / Supabase Auth | Encrypted in transit (HTTPS). Not shared with advertisers or sold. Deleted upon account deletion. |
| **Name, City Area & Street Address** | Service dispatch & saved locations | Approximate city/area shown to nearby providers when bidding; full address & phone revealed **only** to the assigned technician after customer acceptance. |
| **Location (`ACCESS_FINE_LOCATION` / When In Use)** | Distance calculation, area lookup, live arrival updates | Used strictly during active service discovery and live visit tracking; no background customer surveillance. |
| **Microphone & Speech Recognition** | Optional tap-to-speak Voice Concierge & Agora in-app audio calls | Activated only on explicit user action; no raw audio recordings persisted on HomEase servers. |
| **Photos / Storage (Providers Only)** | CNIC front/back & profile photo for vetting | Stored in private bucket (`provider-documents`), viewable only via short-lived signed URLs by active `admin_users`. |
| **FCM Push Token (Android)** | Job offers, lifecycle alerts & chat notifications | Registered to authenticated device only; invalid tokens pruned automatically. |
| **Ad Tracking / IDFA** | None | HomEase contains zero third-party ad SDKs and performs zero cross-app tracking. |

- **Public Privacy URL:** `https://homease-admin-phi.vercel.app/privacy`
- **Public Account Deletion URL:** `https://homease-admin-phi.vercel.app/delete-account`
- **In-App Account Deletion:** Available directly on **Customer Profile → Delete Account Permanently** and **Provider Account → Delete Account Permanently**, backed by `prepare_account_deletion_atomic` + Edge Function `delete-account`.

---

## 4. Reviewer Access Instructions (Google Play & App Store Connect)
1. **Guest Mode Exploration:** Tap **Browse services as Guest** on the welcome screen to inspect the Concierge Home screen, My Home, Activity, and Profile without authentication.
2. **Signed-In Review Credentials (Provide Private Dedicated QA Account Upon Submission):**
   - Because live sign-in uses WhatsApp OTP delivery, supply App Review / Play Console testers with a dedicated pre-verified demo phone / reviewer bypass instruction *strictly inside the confidential App Review Information portal* (never embed demo passwords or OTP bypasses inside public binary releases!).
   - Alternatively, supply dedicated reviewer credentials via your Supabase Auth test account or temporary dedicated WhatsApp test line during the review window.
3. **Operations HQ Admin Reviewer Access:** Available at `https://homease-admin-phi.vercel.app/` (authenticated solely by active rows in `public.admin_users`).

---

## 5. Exact Device Installation Instructions (Exhibition & Internal Testing)

### Android (Physical Device via USB or APK Sideload)
1. Enable **Developer Options → USB Debugging** on the Android handset and connect over USB.
2. Install the verified build **without uninstalling** (preserves existing app data & session when keystore matches):
   - Exhibition / Firebase-matched debug build (`debug.keystore`):
     ```bash
     adb install -r app/build/outputs/apk/debug/app-debug.apk
     ```
   - Upload/Release signed APK (`app-release.apk`, signed by your release upload keystore — note: installing over a debug build with a *different* certificate requires uninstalling the debug build first):
     ```bash
     adb install -r app/build/outputs/apk/release/app-release.apk
     ```
3. Or open `https://homease-admin-phi.vercel.app/download` directly on the Android device to download the signed APK over public HTTPS (no GitHub login required):
   - Direct Release APK (151 MB): `https://e236oigzmi0sc16b.public.blob.vercel-storage.com/releases/HomEase-v1.0-release.apk`
   - Direct Exhibition Debug Upgrade APK (160 MB): `https://e236oigzmi0sc16b.public.blob.vercel-storage.com/releases/HomEase-v1.0-debug-exhibition.apk`

### iOS (Physical iPhone via Xcode / `devicectl`)
1. Connect the physical iPhone (e.g., `iPhone SE`, UDID `00008030-000E2C582E6B402E`) to the Mac via USB and tap **Trust This Computer**.
2. Build & upgrade directly onto the connected device preserving existing app container/Keychain (`com.fyntryx.homease.ios`):
   ```bash
   xcodebuild -project iosApp/HomEase.xcodeproj -scheme HomEase \
     -destination 'id=00008030-000E2C582E6B402E' \
     -allowProvisioningUpdates DEVELOPMENT_TEAM=VSK8952MH3 build
   xcrun devicectl device install app --device 00008030-000E2C582E6B402E \
     <DerivedData>/Build/Products/Debug-iphoneos/HomEase.app
   ```
3. On first Personal Team install, open iPhone **Settings → General → VPN & Device Management** and tap **Trust** for the Apple Development profile. (Personal Team signatures remain valid for 7 days.)
