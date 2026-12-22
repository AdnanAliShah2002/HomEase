import SwiftUI
import PhotosUI
import UIKit

private enum ProviderPhotoTarget: String, Identifiable {
    case profilePhoto = "profile_photo"
    case cnicFront = "cnic_front"
    case cnicBack = "cnic_back"
    case businessPhoto = "business_photo"

    var id: String { rawValue }

    func title(language: AppLanguage) -> String {
        switch self {
        case .profilePhoto: return Strings.get("profile_photo", language)
        case .cnicFront: return Strings.get("cnic_front_photo", language)
        case .cnicBack: return Strings.get("cnic_back_photo", language)
        case .businessPhoto: return Strings.copy(en: "Workshop / Tool Photo (Optional)", ur: "ورکشاپ / اوزار کی تصویر (اختیاری)", language)
        }
    }
}

private struct CameraCaptureSheet: UIViewControllerRepresentable {
    let preferredFront: Bool
    let onCaptured: (Data?) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeCoordinator() -> Coordinator { Coordinator(parent: self) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        if UIImagePickerController.isSourceTypeAvailable(.camera) {
            picker.sourceType = .camera
            picker.cameraDevice = (preferredFront && UIImagePickerController.isCameraDeviceAvailable(.front)) ? .front : .rear
        } else {
            picker.sourceType = .photoLibrary
        }
        picker.allowsEditing = false
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let parent: CameraCaptureSheet
        init(parent: CameraCaptureSheet) { self.parent = parent }

        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            let img = info[.originalImage] as? UIImage
            let data = img?.jpegData(compressionQuality: 0.82)
            parent.onCaptured(data)
            parent.dismiss()
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.dismiss()
        }
    }
}

struct ProviderRegistrationView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @ObservedObject private var live: GeminiLiveClient

    @State private var step: Int = 0
    @State private var fullName: String = ""
    @State private var cnicNumber: String = ""
    @State private var dobDate: Date = Calendar(identifier: .gregorian).date(byAdding: .year, value: -25, to: Date()) ?? Date()
    @State private var homeAddress: String = ""
    @State private var cityArea: String = "Lahore - Gulberg"
    @State private var homeLat: Double?
    @State private var homeLng: Double?
    @State private var isShowingLocationPicker: Bool = false

    @State private var selectedCategories: Set<String> = ["plumbing"]
    @State private var yearsExperience: String = "3"
    @State private var serviceRadiusKm: Double = 10
    @State private var shopName: String = ""
    @State private var bio: String = ""

    @State private var referenceName: String = ""
    @State private var referencePhone: String = ""

    @State private var payoutMethod: String = "Cash"
    @State private var payoutAccountNumber: String = ""
    @State private var consentAgreed: Bool = false

    @State private var cnicFrontItem: PhotosPickerItem?
    @State private var cnicBackItem: PhotosPickerItem?
    @State private var profilePhotoItem: PhotosPickerItem?
    @State private var businessPhotoItem: PhotosPickerItem?
    @State private var cnicFrontData: Data?
    @State private var cnicBackData: Data?
    @State private var profilePhotoData: Data?
    @State private var businessPhotoData: Data?

    @State private var isSubmitting: Bool = false
    @State private var errorMsg: String?
    @State private var didPrefill: Bool = false
    @State private var isVoiceOnboardingMode: Bool = true
    @State private var activeFocusCard: String = "identity"
    @State private var voiceReplyInput: String = ""
    @State private var activePhotoTargetPrompt: ProviderPhotoTarget? = nil
    @State private var cameraTarget: ProviderPhotoTarget? = nil
    @State private var photoPickerTarget: ProviderPhotoTarget? = nil
    @State private var genericPickerItem: PhotosPickerItem? = nil

    init(viewModel: HomEaseViewModel) {
        self.viewModel = viewModel
        self._live = ObservedObject(wrappedValue: viewModel.geminiLiveClient)
    }

    private let areas = [
        "Lahore - Gulberg", "Lahore - DHA", "Lahore - Model Town",
        "Islamabad - F-6 / F-7", "Islamabad - G-11 / G-13",
        "Rawalpindi - Bahria Town", "Karachi - Clifton / DHA"
    ]

    private let cardOrder = ["identity", "location", "skills", "documents", "payout", "review"]

    var body: some View {
        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    if step > 0 {
                        Button { step -= 1 } label: {
                            Image(systemName: "chevron.backward")
                                .foregroundStyle(HomEaseColors.ink)
                        }
                    } else if viewModel.isAuthenticated {
                        Button {
                            viewModel.switchRole(.customer)
                        } label: {
                            Text(Strings.get("cancel", viewModel.language))
                                .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                    }
                    Spacer()
                    HomeaseHeaderLogo(language: viewModel.language)
                }

                Text(Strings.get("provider_reg_title", viewModel.language))
                    .font(HomEaseFont.display(22, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)

                HStack(spacing: 6) {
                    Button {
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                            isVoiceOnboardingMode = true
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "waveform")
                            Text(Strings.copy(en: "Voice Onboarding", ur: "وائس آن بورڈنگ", viewModel.language))
                        }
                        .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(isVoiceOnboardingMode ? .white : HomEaseColors.pine)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(isVoiceOnboardingMode ? HomEaseColors.pine : HomEaseColors.tint)
                        .clipShape(Capsule())
                    }
                    .accessibilityIdentifier("provider_mode_voice_btn")

                    Button {
                        viewModel.geminiLiveClient.stopSession()
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                            isVoiceOnboardingMode = false
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "list.bullet.clipboard")
                            Text(Strings.copy(en: "Manual 4 Steps", ur: "دستی فارم", viewModel.language))
                        }
                        .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(!isVoiceOnboardingMode ? .white : HomEaseColors.pine)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(!isVoiceOnboardingMode ? HomEaseColors.pine : HomEaseColors.tint)
                        .clipShape(Capsule())
                    }
                    .accessibilityIdentifier("provider_mode_manual_btn")
                }

                if viewModel.isProviderResubmission || viewModel.currentUser?.status == .rejected,
                   let reason = viewModel.providerRejectionReason ?? viewModel.currentUser?.rejectionReason,
                   !reason.isEmpty {
                    Text(Strings.copy(en: "Revision requested: \(reason)", ur: "درخواست میں تبدیلی: \(reason)", viewModel.language))
                        .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.madderClayContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }

                if isVoiceOnboardingMode {
                    ConciergeHorizontalProgress(
                        currentStep: cardOrder.firstIndex(of: activeFocusCard) ?? 0,
                        totalSteps: cardOrder.count
                    )
                } else {
                    ConciergeHorizontalProgress(currentStep: step, totalSteps: 4)
                }
            }
            .padding(20)

            if isVoiceOnboardingMode {
                conversationalOnboardingContent
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        Text(
                            step == 0
                                ? Strings.copy(en: "Step 1 Guide: Enter your 13-digit CNIC, date of birth, and clear photo. Identity details stay encrypted and reviewed solely by Operations.", ur: "مرحلہ 1 رہنمائی: 13 ہندسوں کا شناختی کارڈ نمبر، تاریخ پیدائش اور واضح تصویر درج کریں۔ معلومات صرف ایڈمن تصدیق کے لیے محفوظ رہتی ہیں۔", viewModel.language)
                                : step == 1
                                    ? Strings.copy(en: "Step 2 Guide: Select your genuine skills and realistic coverage radius (2-40 km) for accurate nearby requests.", ur: "مرحلہ 2 رہنمائی: اپنی اصل مہارت اور حقیقی سروس کوریج ریڈیس (2 تا 40 کلومیٹر) منتخب کریں۔", viewModel.language)
                                    : step == 2
                                        ? Strings.copy(en: "Step 3 Guide: Upload bright, uncropped front & back CNIC photos to avoid verification delays.", ur: "مرحلہ 3 رہنمائی: شناختی کارڈ کے آگے اور پیچھے کی روشن اور واضح تصاویر اپ لوڈ کریں۔", viewModel.language)
                                        : Strings.copy(en: "Step 4 Guide: Pick Cash, JazzCash, or EasyPaisa and review consent before submitting for review.", ur: "مرحلہ 4 رہنمائی: ادائیگی کا طریقہ منتخب کریں اور شرائط کی تصدیق کر کے درخواست جمع کروائیں۔", viewModel.language)
                        )
                        .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.mossJadeContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                        if step == 0 {
                            stepPersonal
                        } else if step == 1 {
                            stepProfessional
                        } else if step == 2 {
                            stepVerification
                        } else {
                            stepPayout
                        }

                        if let errorMsg {
                            Text(errorMsg)
                                .font(HomEaseFont.ui(13, weight: .semibold))
                                .foregroundStyle(HomEaseColors.madderClay)
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(HomEaseColors.madderClayContainer)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 24)
                }

                VStack {
                    if step < 3 {
                        PrimaryCTAButton(
                            title: Strings.get("continue_btn", viewModel.language),
                            language: viewModel.language,
                            isDisabled: !canAdvanceCurrentStep
                        ) {
                            errorMsg = nil
                            step += 1
                        }
                    } else {
                        PrimaryCTAButton(
                            title: Strings.get("submit_verification", viewModel.language),
                            language: viewModel.language,
                            isLoading: isSubmitting,
                            isDisabled: !canAdvanceCurrentStep || !consentAgreed
                        ) {
                            submit()
                        }
                    }
                }
                .padding(20)
                .background(HomEaseColors.card)
            }
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .onAppear {
            prefillExistingIfNeeded()
            if viewModel.providerOnboardingConversationId == nil {
                startVoiceOnboarding()
            }
        }
        .onDisappear {
            if isVoiceOnboardingMode {
                viewModel.geminiLiveClient.stopSession()
            }
        }
        .onChange(of: viewModel.providerOnboardingDraft) { _, updated in
            guard let updated else { return }
            applyOnboardingDraftFromVoice(updated)
        }
        .onChange(of: viewModel.providerOnboardingRequestedDocTarget) { _, target in
            guard let target, let parsed = ProviderPhotoTarget(rawValue: target) else { return }
            withAnimation(.spring(response: 0.32, dampingFraction: 0.84)) {
                activeFocusCard = "documents"
                activePhotoTargetPrompt = parsed
            }
            viewModel.clearProviderOnboardingRequestedTriggers()
        }
        .onChange(of: viewModel.providerOnboardingRequestedLocationPin) { _, requested in
            if requested {
                withAnimation(.spring(response: 0.32, dampingFraction: 0.84)) {
                    activeFocusCard = "location"
                }
                isShowingLocationPicker = true
                viewModel.clearProviderOnboardingRequestedTriggers()
            }
        }
        .onChange(of: cnicNumber) { _, _ in if live.isSessionConnected { syncVoiceOnboardingSnapshot() } }
        .onChange(of: dobDate) { _, _ in if live.isSessionConnected { syncVoiceOnboardingSnapshot() } }
        .onChange(of: payoutMethod) { _, _ in if live.isSessionConnected { syncVoiceOnboardingSnapshot() } }
        .onChange(of: payoutAccountNumber) { _, _ in if live.isSessionConnected { syncVoiceOnboardingSnapshot() } }
        .sheet(isPresented: $isShowingLocationPicker) {
            LocationPickerSheet(
                language: viewModel.language,
                initialAddress: homeAddress,
                initialArea: cityArea,
                initialLat: homeLat,
                initialLng: homeLng
            ) { area, address, lat, lng in
                cityArea = area
                homeAddress = address
                homeLat = lat
                homeLng = lng
                syncVoiceOnboardingSnapshot()
                if live.isSessionConnected {
                    live.sendLiveTextTurn("I pinned my location: \(address) in \(area).")
                }
            }
        }
        .sheet(item: $cameraTarget) { target in
            CameraCaptureSheet(preferredFront: target == .profilePhoto) { data in
                if let data {
                    handleCapturedPhotoData(target: target, data: data)
                }
            }
        }
        .photosPicker(
            isPresented: Binding(
                get: { photoPickerTarget != nil },
                set: { if !$0 { photoPickerTarget = nil } }
            ),
            selection: $genericPickerItem,
            matching: .images
        )
        .onChange(of: genericPickerItem) { _, item in
            let target = photoPickerTarget
            guard let item, let target else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self) {
                    await MainActor.run {
                        handleCapturedPhotoData(target: target, data: data)
                    }
                }
                await MainActor.run {
                    genericPickerItem = nil
                    photoPickerTarget = nil
                }
            }
        }
        .onChange(of: cnicFrontItem) { _, item in
            Task {
                if let d = try? await item?.loadTransferable(type: Data.self) {
                    await MainActor.run { handleCapturedPhotoData(target: .cnicFront, data: d) }
                }
            }
        }
        .onChange(of: cnicBackItem) { _, item in
            Task {
                if let d = try? await item?.loadTransferable(type: Data.self) {
                    await MainActor.run { handleCapturedPhotoData(target: .cnicBack, data: d) }
                }
            }
        }
        .onChange(of: profilePhotoItem) { _, item in
            Task {
                if let d = try? await item?.loadTransferable(type: Data.self) {
                    await MainActor.run { handleCapturedPhotoData(target: .profilePhoto, data: d) }
                }
            }
        }
        .onChange(of: businessPhotoItem) { _, item in
            Task {
                if let d = try? await item?.loadTransferable(type: Data.self) {
                    await MainActor.run { handleCapturedPhotoData(target: .businessPhoto, data: d) }
                }
            }
        }
    }

    private var allRequiredComplete: Bool {
        fullName.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 &&
        ProviderValidationRules.isValidCNIC(cnicNumber) &&
        ProviderValidationRules.isAdultDOB(dobDate) &&
        homeAddress.trimmingCharacters(in: .whitespacesAndNewlines).count >= 4 &&
        !selectedCategories.isEmpty &&
        (Int(yearsExperience.trimmingCharacters(in: .whitespacesAndNewlines)) ?? -1) >= 0 &&
        (2...40).contains(Int(serviceRadiusKm)) &&
        hasProfilePhoto && hasCnicFront && hasCnicBack &&
        ProviderValidationRules.isValidPayoutAccount(method: payoutMethod, account: payoutAccountNumber)
    }

    private func stageChipLabel(_ id: String) -> String {
        switch id {
        case "identity": return Strings.copy(en: "Identity", ur: "شناخت", viewModel.language)
        case "location": return Strings.copy(en: "Location", ur: "مقام", viewModel.language)
        case "skills": return Strings.copy(en: "Skills", ur: "مہارت", viewModel.language)
        case "documents": return Strings.copy(en: "Photos", ur: "تصاویر", viewModel.language)
        case "payout": return Strings.copy(en: "Payout", ur: "ادائیگی", viewModel.language)
        default: return Strings.copy(en: "Review", ur: "جائزہ", viewModel.language)
        }
    }

    private var conversationalOnboardingContent: some View {
        ZStack {
            VStack(spacing: 0) {
                // Emerald / Pine Voice Stage Hero
                VStack(spacing: 10) {
                    HStack(spacing: 12) {
                        Button {
                            HomEaseHaptics.impact(.light)
                            if live.isSessionConnected {
                                live.stopSession()
                            } else {
                                startVoiceOnboarding()
                            }
                        } label: {
                            ZStack {
                                Circle()
                                    .fill(HomEaseColors.conciergeEmerald.opacity(0.22))
                                    .frame(width: 58, height: 58)
                                    .scaleEffect(live.isSessionConnected ? 1.1 : 1.0)
                                Circle()
                                    .fill(live.isSessionConnected ? HomEaseColors.conciergeEmerald : HomEaseColors.pineLight)
                                    .frame(width: 46, height: 46)
                                Image(systemName: live.isSessionConnected ? "waveform" : "mic.fill")
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                        .accessibilityIdentifier("provider_onboarding_voice_orb")

                        VStack(alignment: .leading, spacing: 2) {
                            Text(live.isSessionConnected
                                 ? (live.state == .speaking
                                    ? Strings.copy(en: "HomEase Guide is speaking…", ur: "رہنما بول رہا ہے…", viewModel.language)
                                    : Strings.copy(en: "Listening in Urdu & English…", ur: "اردو یا انگریزی میں بولیں…", viewModel.language))
                                 : Strings.copy(en: "Tap mic to complete onboarding by voice", ur: "بول کر رجسٹریشن مکمل کرنے کے لیے مائیک دبائیں", viewModel.language))
                                .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                .foregroundStyle(.white)

                            let caption = !live.liveAssistantTranscript.isEmpty
                                ? live.liveAssistantTranscript
                                : (!live.liveUserTranscript.isEmpty ? live.liveUserTranscript
                                   : (viewModel.providerOnboardingTurns.last?.content ?? Strings.copy(
                                       en: "Say your name, CNIC, skills & area naturally — or fill any card below.",
                                       ur: "اپنا نام، شناختی کارڈ نمبر، مہارت اور علاقہ بتائیں۔",
                                       viewModel.language
                                   )))
                            Text(caption)
                                .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.conciergeEmeraldSoft)
                                .lineLimit(2)
                        }

                        Spacer()

                        if live.isSessionConnected {
                            Button {
                                _ = live.toggleMute()
                            } label: {
                                Image(systemName: live.isMuted ? "mic.slash.fill" : "speaker.wave.2.fill")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(.white)
                                    .frame(width: 34, height: 34)
                                    .background(Color.white.opacity(0.16))
                                    .clipShape(Circle())
                            }
                        }
                    }

                    // Interactive Stage Chips
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(cardOrder, id: \.self) { cid in
                                let active = activeFocusCard == cid
                                Button {
                                    withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
                                        activeFocusCard = cid
                                    }
                                    syncVoiceOnboardingSnapshot()
                                } label: {
                                    Text(stageChipLabel(cid))
                                        .font(HomEaseFont.ui(11.5, weight: active ? .bold : .semibold, language: viewModel.language))
                                        .foregroundStyle(active ? HomEaseColors.pineDark : .white.opacity(0.86))
                                        .padding(.horizontal, 11)
                                        .padding(.vertical, 6)
                                        .background(active ? HomEaseColors.conciergeEmeraldSoft : Color.white.opacity(0.14))
                                        .clipShape(Capsule())
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 12)
                .background(
                    LinearGradient(
                        colors: [HomEaseColors.pineDark, HomEaseColors.pine],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )

                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        if let liveErr = live.liveError, !liveErr.isEmpty {
                            Text(liveErr)
                                .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                                .padding(10)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(HomEaseColors.cedarAmberContainer)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }

                        // Contextual Input Card for Current Onboarding Stage
                        contextualOnboardingCard

                        if let errorMsg {
                            Text(errorMsg)
                                .font(HomEaseFont.ui(13, weight: .semibold))
                                .foregroundStyle(HomEaseColors.madderClay)
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(HomEaseColors.madderClayContainer)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    .padding(18)
                }

                // Bottom Voice Text Reply + Next / Submit Bar
                VStack(spacing: 8) {
                    if live.isSessionConnected {
                        HStack(spacing: 8) {
                            TextField(
                                Strings.copy(en: "Or type a reply to the voice guide…", ur: "یا یہاں لکھ کر جواب دیں…", viewModel.language),
                                text: $voiceReplyInput
                            )
                            .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(HomEaseColors.paper)
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(HomEaseColors.hairline, lineWidth: 1))
                            .clipShape(RoundedRectangle(cornerRadius: 14))

                            Button {
                                let clean = voiceReplyInput.trimmingCharacters(in: .whitespacesAndNewlines)
                                guard clean.count >= 1 else { return }
                                live.sendLiveTextTurn(clean)
                                voiceReplyInput = ""
                            } label: {
                                Image(systemName: "arrow.up.circle.fill")
                                    .font(.system(size: 30))
                                    .foregroundStyle(HomEaseColors.pine)
                            }
                        }
                    }

                    HStack(spacing: 10) {
                        let idx = cardOrder.firstIndex(of: activeFocusCard) ?? 0
                        if idx > 0 {
                            Button {
                                withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
                                    activeFocusCard = cardOrder[idx - 1]
                                }
                            } label: {
                                Text(Strings.copy(en: "Back", ur: "واپس", viewModel.language))
                                    .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.pine)
                                    .padding(.horizontal, 18)
                                    .padding(.vertical, 13)
                                    .background(HomEaseColors.tint)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                            }
                        }

                        if activeFocusCard == "review" {
                            PrimaryCTAButton(
                                title: Strings.get("submit_verification", viewModel.language),
                                language: viewModel.language,
                                isLoading: isSubmitting,
                                isDisabled: !allRequiredComplete || !consentAgreed
                            ) {
                                submit()
                            }
                        } else {
                            PrimaryCTAButton(
                                title: Strings.copy(en: "Next Step", ur: "اگلا مرحلہ", viewModel.language),
                                language: viewModel.language
                            ) {
                                withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
                                    activeFocusCard = cardOrder[min(idx + 1, cardOrder.count - 1)]
                                }
                                syncVoiceOnboardingSnapshot()
                            }
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 12)
                .background(HomEaseColors.card)
            }

            if let target = activePhotoTargetPrompt {
                ZStack {
                    HomEaseColors.pineDark.opacity(0.55)
                        .ignoresSafeArea()
                        .onTapGesture { activePhotoTargetPrompt = nil }

                    VStack(alignment: .leading, spacing: 14) {
                        HStack {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(target.title(language: viewModel.language))
                                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                Text(Strings.copy(
                                    en: "Saved securely to private verification storage for Operations review only.",
                                    ur: "تصویر صرف ایڈمن تصدیق کے لیے محفوظ سٹوریج میں اپ لوڈ کی جائے گی۔",
                                    viewModel.language
                                ))
                                .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                            }
                            Spacer()
                            Button { activePhotoTargetPrompt = nil } label: {
                                Image(systemName: "xmark")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                        }

                        PrimaryCTAButton(
                            title: Strings.copy(en: "Take Photo (Camera)", ur: "کیمرہ سے تصویر لیں", viewModel.language),
                            language: viewModel.language
                        ) {
                            let t = target
                            activePhotoTargetPrompt = nil
                            cameraTarget = t
                        }
                        .accessibilityIdentifier("onboarding_doc_camera_btn")

                        Button {
                            let t = target
                            activePhotoTargetPrompt = nil
                            photoPickerTarget = t
                        } label: {
                            Text(Strings.copy(en: "Choose from Photo Library", ur: "گیلری سے منتخب کریں", viewModel.language))
                                .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.pine)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(HomEaseColors.tint)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        .accessibilityIdentifier("onboarding_doc_library_btn")
                    }
                    .padding(20)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(HomEaseColors.conciergeEmerald.opacity(0.45), lineWidth: 1.2))
                    .clipShape(RoundedRectangle(cornerRadius: 22))
                    .padding(.horizontal, 20)
                    .transition(.scale(scale: 0.9).combined(with: .opacity))
                }
            }
        }
    }

    @ViewBuilder
    private var contextualOnboardingCard: some View {
        switch activeFocusCard {
        case "identity":
            VStack(alignment: .leading, spacing: 12) {
                Text(Strings.get("step_personal", viewModel.language))
                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.pine)
                fieldBlock(Strings.get("full_name", viewModel.language) + " *", text: $fullName, placeholder: "Muhammad Usman")
                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("cnic_number", viewModel.language) + " *")
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    TextField(Strings.get("cnic_hint", viewModel.language), text: Binding(
                        get: { cnicNumber },
                        set: { cnicNumber = ProviderValidationRules.formatCNIC($0) }
                    ))
                    .keyboardType(.numberPad)
                    .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                    .padding(13)
                    .background(HomEaseColors.paper)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("date_of_birth", viewModel.language) + " * (18+)")
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    DatePicker("", selection: $dobDate, in: ...Date(), displayedComponents: .date)
                        .labelsHidden()
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.paper)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
            .padding(16)
            .background(HomEaseColors.card)
            .clipShape(RoundedRectangle(cornerRadius: 18))

        case "location":
            VStack(alignment: .leading, spacing: 12) {
                Text(Strings.copy(en: "Work Area & Base Address", ur: "علاقہ اور پتہ", viewModel.language))
                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.pine)
                fieldBlock(Strings.get("city_area", viewModel.language) + " *", text: $cityArea, placeholder: "Islamabad - G-11")
                fieldBlock(Strings.get("home_address", viewModel.language) + " *", text: $homeAddress, placeholder: Strings.get("home_address_hint", viewModel.language))
                Button {
                    isShowingLocationPicker = true
                } label: {
                    HStack {
                        Image(systemName: "mappin.and.ellipse").foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                        Text(homeLat != nil
                             ? Strings.copy(en: "GPS Coordinates Pinned", ur: "جی پی ایس لوکیشن پن ہو گئی", viewModel.language)
                             : Strings.copy(en: "Pin Location on Map (GPS)", ur: "نقشے پر لوکیشن پن کریں", viewModel.language))
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                        Spacer()
                    }
                    .padding(12)
                    .background(HomEaseColors.conciergeEmeraldSoft)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
            .padding(16)
            .background(HomEaseColors.card)
            .clipShape(RoundedRectangle(cornerRadius: 18))

        case "skills":
            VStack(alignment: .leading, spacing: 12) {
                stepProfessional
            }
            .padding(16)
            .background(HomEaseColors.card)
            .clipShape(RoundedRectangle(cornerRadius: 18))

        case "documents":
            VStack(alignment: .leading, spacing: 12) {
                Text(Strings.copy(en: "Verification Photos (Private Upload)", ur: "تصدیقی تصاویر (محفوظ اپ لوڈ)", viewModel.language))
                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.pine)
                docPromptRow(target: .profilePhoto, hasData: hasProfilePhoto)
                docPromptRow(target: .cnicFront, hasData: hasCnicFront)
                docPromptRow(target: .cnicBack, hasData: hasCnicBack)
                docPromptRow(target: .businessPhoto, hasData: hasBusinessPhoto)
            }
            .padding(16)
            .background(HomEaseColors.card)
            .clipShape(RoundedRectangle(cornerRadius: 18))

        case "payout":
            VStack(alignment: .leading, spacing: 12) {
                Text(Strings.get("step_payout", viewModel.language))
                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.pine)
                HStack(spacing: 8) {
                    ForEach(["Cash", "JazzCash", "EasyPaisa"], id: \.self) { method in
                        let sel = payoutMethod == method
                        Button { payoutMethod = method } label: {
                            Text(method)
                                .font(HomEaseFont.ui(13.5, weight: .semibold))
                                .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 9)
                                .background(sel ? HomEaseColors.pine : HomEaseColors.paper)
                                .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                                .clipShape(Capsule())
                        }
                    }
                }
                if payoutMethod != "Cash" {
                    fieldBlock(Strings.get("payout_account_number", viewModel.language) + " *", text: $payoutAccountNumber, placeholder: Strings.get("payout_account_hint", viewModel.language))
                }
                fieldBlock(Strings.get("reference_name", viewModel.language), text: $referenceName, placeholder: Strings.get("reference_name_hint", viewModel.language))
                fieldBlock(Strings.get("reference_phone", viewModel.language), text: $referencePhone, placeholder: Strings.get("reference_phone_hint", viewModel.language))
            }
            .padding(16)
            .background(HomEaseColors.card)
            .clipShape(RoundedRectangle(cornerRadius: 18))

        default:
            VStack(alignment: .leading, spacing: 12) {
                Text(Strings.copy(en: "Ready for Operations Review", ur: "ایڈمن جائزہ کے لیے تیار", viewModel.language))
                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.pine)
                VStack(alignment: .leading, spacing: 6) {
                    Text("\(Strings.get("full_name", viewModel.language)): \(fullName.isEmpty ? "—" : fullName)")
                    Text("CNIC: \(cnicNumber.isEmpty ? "—" : cnicNumber) · \(formattedDobString)")
                    Text("\(Strings.get("city_area", viewModel.language)): \(cityArea) · \(homeAddress.isEmpty ? "—" : homeAddress)")
                    Text("\(Strings.get("service_radius_label", viewModel.language)): \(Int(serviceRadiusKm)) km · \(selectedCategories.joined(separator: ", "))")
                    Text("Photos: Profile \(hasProfilePhoto ? "✓" : "Missing") · CNIC Front \(hasCnicFront ? "✓" : "Missing") · CNIC Back \(hasCnicBack ? "✓" : "Missing")")
                    Text("Payout: \(payoutMethod) \(payoutMethod == "Cash" ? "" : payoutAccountNumber)")
                }
                .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                .foregroundStyle(HomEaseColors.ink)

                Toggle(isOn: $consentAgreed) {
                    Text(Strings.get("consent_checkbox", viewModel.language))
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                }
                .tint(HomEaseColors.pine)
                .padding(12)
                .background(HomEaseColors.paper)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
            .padding(16)
            .background(HomEaseColors.card)
            .clipShape(RoundedRectangle(cornerRadius: 18))
        }
    }

    private func docPromptRow(target: ProviderPhotoTarget, hasData: Bool) -> some View {
        Button {
            activePhotoTargetPrompt = target
        } label: {
            HStack {
                Image(systemName: hasData ? "checkmark.circle.fill" : "camera.fill")
                    .foregroundStyle(hasData ? HomEaseColors.mossJade : HomEaseColors.pine)
                Text(target.title(language: viewModel.language) + (target == .businessPhoto ? "" : " *"))
                    .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                Spacer()
                Text(hasData ? Strings.get("photo_selected", viewModel.language) : Strings.copy(en: "Capture / Upload", ur: "اپ لوڈ کریں", viewModel.language))
                    .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                    .foregroundStyle(hasData ? HomEaseColors.mossJade : HomEaseColors.peachText)
            }
            .padding(13)
            .background(HomEaseColors.paper)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(hasData ? HomEaseColors.mossJade.opacity(0.45) : HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func startVoiceOnboarding() {
        viewModel.startProviderOnboardingVoiceSession(
            seedDraft: buildOnboardingPayload(),
            isResubmission: viewModel.isProviderResubmission || viewModel.currentUser?.status == .rejected
        )
    }

    private func buildOnboardingPayload() -> [String: Any] {
        let hasPayoutAccount = payoutMethod != "Cash" &&
            ProviderValidationRules.isValidPayoutAccount(method: payoutMethod, account: payoutAccountNumber)
        var payload: [String: Any] = [
            "full_name": fullName.trimmingCharacters(in: .whitespacesAndNewlines),
            "has_cnic_number": ProviderValidationRules.isValidCNIC(cnicNumber),
            "has_date_of_birth": ProviderValidationRules.isAdultDOB(dobDate),
            "city_area": cityArea,
            "home_address": homeAddress.trimmingCharacters(in: .whitespacesAndNewlines),
            "service_categories": Array(selectedCategories),
            "service_radius_km": Int(serviceRadiusKm),
            "payout_method": payoutMethod,
            "has_payout_account_number": hasPayoutAccount,
            "has_profile_photo": hasProfilePhoto,
            "has_cnic_front": hasCnicFront,
            "has_cnic_back": hasCnicBack,
            "has_business_photo": hasBusinessPhoto,
            "focused_card": activeFocusCard
        ]
        if let exp = Int(yearsExperience.trimmingCharacters(in: .whitespacesAndNewlines)) { payload["years_of_experience"] = exp }
        if let homeLat, let homeLng { payload["lat"] = homeLat; payload["lng"] = homeLng }
        return payload
    }

    private func syncVoiceOnboardingSnapshot() {
        let hasPayoutAccount = payoutMethod != "Cash" &&
            ProviderValidationRules.isValidPayoutAccount(method: payoutMethod, account: payoutAccountNumber)
        viewModel.providerOnboardingDraft = ProviderOnboardingDraft(
            fullName: fullName,
            hasCnicNumber: ProviderValidationRules.isValidCNIC(cnicNumber),
            hasDateOfBirth: ProviderValidationRules.isAdultDOB(dobDate),
            cityArea: cityArea,
            homeAddress: homeAddress,
            lat: homeLat,
            lng: homeLng,
            serviceCategories: Array(selectedCategories),
            yearsOfExperience: Int(yearsExperience),
            serviceRadiusKm: Int(serviceRadiusKm),
            businessName: shopName,
            bio: bio,
            referenceName: referenceName,
            payoutMethod: payoutMethod,
            hasPayoutAccountNumber: hasPayoutAccount,
            focusedCard: activeFocusCard,
            hasProfilePhoto: hasProfilePhoto,
            hasCnicFront: hasCnicFront,
            hasCnicBack: hasCnicBack,
            hasBusinessPhoto: hasBusinessPhoto
        )
        viewModel.syncProviderOnboardingDraftPatch(buildOnboardingPayload())
    }

    private func applyOnboardingDraftFromVoice(_ draft: ProviderOnboardingDraft) {
        if let n = draft.fullName, !n.isEmpty { fullName = n }
        if let area = draft.cityArea, !area.isEmpty { cityArea = area }
        if let addr = draft.homeAddress, !addr.isEmpty {
            if addr.caseInsensitiveCompare(homeAddress) != .orderedSame {
                homeLat = draft.lat
                homeLng = draft.lng
            }
            homeAddress = addr
        }
        if !draft.serviceCategories.isEmpty { selectedCategories = Set(draft.serviceCategories) }
        if let exp = draft.yearsOfExperience { yearsExperience = String(exp) }
        if let rad = draft.serviceRadiusKm { serviceRadiusKm = Double(min(max(rad, 2), 40)) }
        if let b = draft.businessName, !b.isEmpty { shopName = b }
        if let bioStr = draft.bio, !bioStr.isEmpty { bio = bioStr }
        if let rn = draft.referenceName, !rn.isEmpty { referenceName = rn }
        if let pm = draft.payoutMethod, !pm.isEmpty { payoutMethod = pm }
        if cardOrder.contains(draft.focusedCard) {
            withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                activeFocusCard = draft.focusedCard
            }
        }
    }

    private func handleCapturedPhotoData(target: ProviderPhotoTarget, data: Data) {
        switch target {
        case .profilePhoto: profilePhotoData = data
        case .cnicFront: cnicFrontData = data
        case .cnicBack: cnicBackData = data
        case .businessPhoto: businessPhotoData = data
        }
        syncVoiceOnboardingSnapshot()
        if live.isSessionConnected {
            live.sendLiveTextTurn("Uploaded \(target.title(language: .english)).")
        }
    }

    private var hasProfilePhoto: Bool {
        profilePhotoData != nil || !(viewModel.currentUser?.profilePhotoURL ?? "").isEmpty
    }

    private var hasCnicFront: Bool {
        cnicFrontData != nil || !(viewModel.currentUser?.cnicFrontURL ?? "").isEmpty
    }

    private var hasCnicBack: Bool {
        cnicBackData != nil || !(viewModel.currentUser?.cnicBackURL ?? "").isEmpty
    }

    private var hasBusinessPhoto: Bool {
        businessPhotoData != nil || !(viewModel.currentUser?.businessPhotoURL ?? "").isEmpty
    }

    private var canAdvanceCurrentStep: Bool {
        switch step {
        case 0:
            return fullName.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 &&
                ProviderValidationRules.isValidCNIC(cnicNumber) &&
                ProviderValidationRules.isAdultDOB(dobDate) &&
                homeAddress.trimmingCharacters(in: .whitespacesAndNewlines).count >= 4
        case 1:
            let expNum = Int(yearsExperience.trimmingCharacters(in: .whitespacesAndNewlines))
            return !selectedCategories.isEmpty && (expNum ?? -1) >= 0 && (2...40).contains(Int(serviceRadiusKm))
        case 2:
            return hasProfilePhoto && hasCnicFront && hasCnicBack
        default:
            return ProviderValidationRules.isValidPayoutAccount(method: payoutMethod, account: payoutAccountNumber) && consentAgreed
        }
    }

    private var formattedDobString: String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: dobDate)
    }

    private func prefillExistingIfNeeded() {
        guard !didPrefill else { return }
        didPrefill = true
        guard let existing = viewModel.currentUser, viewModel.isProviderResubmission || existing.status == .rejected else { return }
        if !existing.name.isEmpty { fullName = existing.name }
        if !existing.cnicNumber.isEmpty { cnicNumber = ProviderValidationRules.formatCNIC(existing.cnicNumber) }
        if !existing.dateOfBirth.isEmpty {
            let f = DateFormatter()
            f.calendar = Calendar(identifier: .gregorian)
            f.dateFormat = "yyyy-MM-dd"
            if let parsed = f.date(from: existing.dateOfBirth) { dobDate = parsed }
        }
        if !existing.cityArea.isEmpty { cityArea = existing.cityArea }
        if !existing.homeAddress.isEmpty { homeAddress = existing.homeAddress }
        if !existing.categories.isEmpty { selectedCategories = Set(existing.categories) }
        if !existing.yearsExperience.isEmpty { yearsExperience = existing.yearsExperience }
        serviceRadiusKm = Double(min(max(existing.serviceRadiusKm, 2), 40))
        shopName = existing.shopName
        bio = existing.bio
        referenceName = existing.referenceName
        referencePhone = existing.referencePhone
        if !existing.payoutMethod.isEmpty { payoutMethod = existing.payoutMethod }
        payoutAccountNumber = existing.payoutAccountNumber
        consentAgreed = existing.consentAgreed
        homeLat = existing.lat
        homeLng = existing.lng
    }

    private var stepPersonal: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_personal", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            fieldBlock(Strings.get("full_name", viewModel.language) + " *", text: $fullName, placeholder: "Muhammad Usman")
            VStack(alignment: .leading, spacing: 6) {
                Text(Strings.get("cnic_number", viewModel.language) + " *")
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                TextField(Strings.get("cnic_hint", viewModel.language), text: Binding(
                    get: { cnicNumber },
                    set: { cnicNumber = ProviderValidationRules.formatCNIC($0) }
                ))
                .keyboardType(.numberPad)
                .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                .padding(13)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            VStack(alignment: .leading, spacing: 6) {
                Text(Strings.get("date_of_birth", viewModel.language) + " * (18+)")
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                DatePicker(
                    "",
                    selection: $dobDate,
                    in: ...Date(),
                    displayedComponents: .date
                )
                .labelsHidden()
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            VStack(alignment: .leading, spacing: 6) {
                Text(Strings.get("city_area", viewModel.language))
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                Menu {
                    ForEach(areas, id: \.self) { a in Button(a) { cityArea = a } }
                } label: {
                    HStack {
                        Text(cityArea).foregroundStyle(HomEaseColors.ink)
                        Spacer()
                        Image(systemName: "chevron.down").foregroundStyle(HomEaseColors.quiet)
                    }
                    .padding(14)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }

            fieldBlock(Strings.get("home_address", viewModel.language) + " *", text: $homeAddress, placeholder: Strings.get("home_address_hint", viewModel.language))

            Button {
                isShowingLocationPicker = true
            } label: {
                HStack {
                    Image(systemName: "mappin.and.ellipse")
                        .foregroundStyle(HomEaseColors.peachText)
                    Text(homeLat != nil
                         ? Strings.copy(en: "Home coordinates pinned", ur: "گھر کی لوکیشن پن ہو گئی", viewModel.language)
                         : Strings.copy(en: "Pin Home Address on Map (Recommended)", ur: "نقشے پر گھر کی لوکیشن پن کریں", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                    Spacer()
                }
                .padding(12)
                .background(HomEaseColors.pineSoft.opacity(0.4))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        }
    }

    private var stepProfessional: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_professional", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            Text(Strings.get("service_categories_sub", viewModel.language))
                .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                ForEach(ServiceCatalog.categories) { cat in
                    let isSel = selectedCategories.contains(cat.id)
                    Button {
                        if isSel { selectedCategories.remove(cat.id) } else { selectedCategories.insert(cat.id) }
                    } label: {
                        HStack(spacing: 8) {
                            CategoryVectorEmblem(categoryId: cat.id, size: 22)
                            Text(cat.localizedName(viewModel.language))
                                .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                                .lineLimit(1)
                            Spacer()
                        }
                        .padding(12)
                        .background(isSel ? HomEaseColors.pineSoft : HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(isSel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: isSel ? 1.5 : 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
            }

            fieldBlock(Strings.get("years_experience", viewModel.language), text: $yearsExperience, placeholder: "5")

            VStack(alignment: .leading, spacing: 6) {
                Text("\(Strings.get("service_radius_label", viewModel.language)): \(Int(serviceRadiusKm)) km")
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                Slider(value: $serviceRadiusKm, in: 2...40, step: 1)
                    .tint(HomEaseColors.pine)
            }

            fieldBlock(Strings.get("business_name", viewModel.language), text: $shopName, placeholder: Strings.get("business_name_hint", viewModel.language))
            fieldBlock(Strings.get("short_bio", viewModel.language), text: $bio, placeholder: Strings.get("bio_placeholder", viewModel.language))
        }
    }

    private var stepVerification: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_verification", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            photoPickerCard(title: Strings.get("profile_photo", viewModel.language) + " *", hasData: hasProfilePhoto, selection: $profilePhotoItem)
            photoPickerCard(title: Strings.get("cnic_front_photo", viewModel.language) + " *", hasData: hasCnicFront, selection: $cnicFrontItem)
            photoPickerCard(title: Strings.get("cnic_back_photo", viewModel.language) + " *", hasData: hasCnicBack, selection: $cnicBackItem)
            photoPickerCard(title: Strings.copy(en: "Workshop / Tool Photo (Optional)", ur: "ورکشاپ / اوزار کی تصویر (اختیاری)", viewModel.language), hasData: hasBusinessPhoto, selection: $businessPhotoItem)

            Text(Strings.get("verification_section_sub", viewModel.language))
                .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            fieldBlock(Strings.get("reference_name", viewModel.language), text: $referenceName, placeholder: Strings.get("reference_name_hint", viewModel.language))
            fieldBlock(Strings.get("reference_phone", viewModel.language), text: $referencePhone, placeholder: Strings.get("reference_phone_hint", viewModel.language))
        }
    }

    private var stepPayout: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(Strings.get("step_payout", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            HStack(spacing: 8) {
                ForEach(["Cash", "JazzCash", "EasyPaisa"], id: \.self) { method in
                    let sel = payoutMethod == method
                    Button { payoutMethod = method } label: {
                        Text(method)
                            .font(HomEaseFont.ui(13.5, weight: .semibold))
                            .foregroundStyle(sel ? .white : HomEaseColors.ink)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                            .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                            .clipShape(Capsule())
                    }
                }
            }

            if payoutMethod != "Cash" {
                fieldBlock(Strings.get("payout_account_number", viewModel.language), text: $payoutAccountNumber, placeholder: Strings.get("payout_account_hint", viewModel.language))
            }

            Toggle(isOn: $consentAgreed) {
                Text(Strings.get("consent_checkbox", viewModel.language))
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
            }
            .tint(HomEaseColors.pine)
            .padding(14)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func fieldBlock(_ label: String, text: Binding<String>, placeholder: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.ink)
            TextField(placeholder, text: text)
                .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                .padding(13)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func photoPickerCard(title: String, hasData: Bool, selection: Binding<PhotosPickerItem?>) -> some View {
        PhotosPicker(selection: selection, matching: .images) {
            HStack {
                Image(systemName: hasData ? "checkmark.circle.fill" : "photo.on.rectangle.angled")
                    .foregroundStyle(hasData ? HomEaseColors.mossJade : HomEaseColors.pine)
                Text(title)
                    .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                Spacer()
                Text(hasData ? Strings.get("photo_selected", viewModel.language) : Strings.get("upload_photo", viewModel.language))
                    .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                    .foregroundStyle(hasData ? HomEaseColors.mossJade : HomEaseColors.peachText)
            }
            .padding(14)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func submit() {
        isSubmitting = true
        errorMsg = nil
        let profile = UserProfile(
            id: HomEaseSupabaseClient.shared.getSession()?.userId ?? "",
            phone: viewModel.currentPhoneNumber,
            role: .provider,
            name: fullName.trimmingCharacters(in: .whitespacesAndNewlines),
            profilePhotoURL: viewModel.currentUser?.profilePhotoURL,
            cityArea: cityArea,
            homeAddress: homeAddress.trimmingCharacters(in: .whitespacesAndNewlines),
            categories: Array(selectedCategories),
            yearsExperience: yearsExperience.filter(\.isNumber),
            serviceRadiusKm: min(max(Int(serviceRadiusKm), 2), 40),
            cnicNumber: cnicNumber,
            cnicFrontURL: viewModel.currentUser?.cnicFrontURL,
            cnicBackURL: viewModel.currentUser?.cnicBackURL,
            dateOfBirth: formattedDobString,
            shopName: shopName,
            businessPhotoURL: viewModel.currentUser?.businessPhotoURL,
            bio: bio,
            referenceName: referenceName,
            referencePhone: referencePhone,
            payoutMethod: payoutMethod,
            payoutAccountNumber: payoutAccountNumber,
            consentAgreed: consentAgreed,
            status: .pending,
            isOnline: false,
            lat: homeLat,
            lng: homeLng
        )
        Task {
            let res = await viewModel.submitProviderRegistration(
                profile: profile,
                profilePhotoData: profilePhotoData,
                cnicFrontData: cnicFrontData,
                cnicBackData: cnicBackData,
                businessPhotoData: businessPhotoData
            )
            isSubmitting = false
            if case .failure(let err) = res {
                errorMsg = err.localizedDescription
            }
        }
    }
}
