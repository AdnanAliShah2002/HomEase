import SwiftUI

struct CustomerConciergeView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @ObservedObject var voice: HomEaseVoiceController
    @ObservedObject var live: GeminiLiveClient
    @Environment(\.dismiss) private var dismiss

    @State private var inputText: String = ""
    @State private var keyboardExpanded: Bool = false
    @State private var reviewBeforeSending: Bool = false
    @State private var pulsePhase: Bool = false
    @State private var confirmMinimized: Bool = false
    @State private var modalArea: String = ""
    @State private var modalAddress: String = ""
    @State private var modalLat: Double? = nil
    @State private var modalLng: Double? = nil
    @State private var modalIsEditingLocation: Bool = false
    @State private var modalSaveAsDefault: Bool = false
    @State private var modalSearchQuery: String = ""
    @State private var modalPlaceSuggestions: [GeoapifyPlace] = []
    @State private var modalIsLocatingGps: Bool = false
    @State private var showModalMapPicker: Bool = false

    init(viewModel: HomEaseViewModel) {
        self.viewModel = viewModel
        self.voice = viewModel.voiceController
        self.live = viewModel.geminiLiveClient
    }

    private var effectiveState: VoiceInteractionState {
        if live.isSessionConnected || live.state != .idle {
            return live.state
        }
        return voice.state
    }

    private var effectiveRms: CGFloat {
        live.isSessionConnected ? live.rmsLevel : voice.rmsLevel
    }

    private var effectiveMuted: Bool {
        live.isSessionConnected ? live.isMuted : voice.isMuted
    }

    private var ur: Bool { viewModel.language == .urdu }

    var body: some View {
        ZStack {
            VStack(spacing: 0) {
                immersiveVoiceHeroStage

                ScrollViewReader { proxy in
                    ScrollView(showsIndicators: false) {
                        VStack(alignment: .leading, spacing: 14) {
                            if let policy = viewModel.activeSmartBookingPolicy, policy.status.lowercased() == "active" {
                                smartPolicyBanner(policy)
                            }

                            if let draft = viewModel.conciergeDraft,
                               draft.categoryId != nil || draft.specificProblem != nil || draft.explicitBudgetRs != nil || draft.preferredScheduleLabel != nil {
                                let activeBk = viewModel.conciergeLiveBookings.first(where: { $0.status.lowercased() != "cancelled" })
                                let hasConf = viewModel.conciergePendingConfirmation?.status == "pending"
                                evolvingServiceCaseCard(draft, hasPendingConfirmation: hasConf, activeBooking: activeBk)
                            }

                            if !viewModel.conciergeLiveOffers.isEmpty {
                                liveOffersSection(viewModel.conciergeLiveOffers)
                            }

                            if !viewModel.conciergeLiveBookings.isEmpty,
                               !viewModel.conciergeMessages.contains(where: { !($0.cards?.bookings.isEmpty ?? true) }) {
                                liveBookingsSection(viewModel.conciergeLiveBookings)
                            }

                            if viewModel.conciergeMessages.isEmpty && viewModel.conciergeStreamingText.isEmpty && viewModel.conciergeDraft == nil {
                                welcomeSuggestions
                            }

                            ForEach(viewModel.conciergeMessages) { msg in
                                messageRow(msg)
                                    .id(msg.id)
                            }

                            if !viewModel.conciergeStreamingText.isEmpty || viewModel.isConciergeBusy {
                                streamingBubble
                                    .id("streaming_bubble")
                            }

                            if !voice.editableTranscript.isEmpty && (voice.state == .transcribing || reviewBeforeSending) {
                                transcriptEditorPanel
                                    .id("voice_transcript_editor")
                            }

                            if let err = viewModel.conciergeError ?? live.liveError ?? voice.voiceError {
                                recoveryBanner(err)
                            }
                        }
                        .padding(.horizontal, 18)
                        .padding(.vertical, 16)
                    }
                    .background(HomEaseColors.paper)
                    .onChange(of: viewModel.conciergeMessages.count) { _, _ in
                        if let last = viewModel.conciergeMessages.last {
                            withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                        }
                    }
                }

                if let conf = viewModel.conciergePendingConfirmation, conf.status == "pending", confirmMinimized {
                    Button {
                        withAnimation(.spring(response: 0.34, dampingFraction: 0.8)) {
                            confirmMinimized = false
                        }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "checkmark.shield.fill")
                                .foregroundStyle(HomEaseColors.conciergeEmeraldBright)
                            Text(Strings.copy(en: "Action Ready · Tap to Confirm", ur: "تصدیق کے لیے یہاں دبائیں", viewModel.language))
                                .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                .foregroundStyle(.white)
                            Spacer()
                            if let amt = conf.primaryAmountRs {
                                Text("Rs \(amt)")
                                    .font(HomEaseFont.ui(13.5, weight: .extrabold))
                                    .foregroundStyle(HomEaseColors.conciergeEmeraldSoft)
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)
                        .background(HomEaseColors.pine)
                        .clipShape(Capsule())
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                }

                if keyboardExpanded || live.fallbackModeActive || !viewModel.conciergeMessages.isEmpty || live.liveError != nil {
                    composerDock
                }
            }
            .background(HomEaseColors.paper.ignoresSafeArea())

            if viewModel.conciergeRequiresAddressModal {
                addressPopupModalOverlay
                    .transition(.scale(scale: 0.90).combined(with: .opacity))
                    .zIndex(20)
            }

            if let conf = viewModel.conciergePendingConfirmation, conf.status == "pending", !confirmMinimized {
                confirmationPopupModalOverlay(conf)
                    .transition(.scale(scale: 0.90).combined(with: .opacity))
                    .zIndex(30)
            }
        }
        .animation(.spring(response: 0.34, dampingFraction: 0.82), value: viewModel.conciergePendingConfirmation?.id)
        .animation(.spring(response: 0.34, dampingFraction: 0.82), value: viewModel.conciergeRequiresAddressModal)
        .animation(.spring(response: 0.32, dampingFraction: 0.84), value: confirmMinimized)
        .accessibilityIdentifier("concierge_sheet")
        .onAppear {
            withAnimation(.easeInOut(duration: 1.5).repeatForever(autoreverses: true)) {
                pulsePhase = true
            }
            syncAddressModalDefaults()
        }
        .onChange(of: viewModel.conciergePendingConfirmation?.id) { _, newId in
            if newId != nil {
                confirmMinimized = false
                HomEaseHaptics.impact(.medium)
            }
        }
        .onChange(of: viewModel.conciergeRequiresAddressModal) { _, open in
                if open {
                    syncAddressModalDefaults()
                    HomEaseHaptics.impact(.light)
                }
            }
            .sheet(isPresented: $showModalMapPicker) {
                LocationPickerSheet(
                    language: viewModel.language,
                    initialAddress: modalAddress,
                    initialArea: modalArea,
                    initialLat: modalLat,
                    initialLng: modalLng
                ) { area, addr, lat, lng in
                    modalArea = area
                    modalAddress = addr
                    modalLat = lat
                    modalLng = lng
                    modalPlaceSuggestions = []
                    modalSearchQuery = ""
                    modalIsEditingLocation = true
                }
            }
        }

    private func syncAddressModalDefaults() {
        let draftArea = viewModel.conciergeDraft?.cityArea?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let userArea = viewModel.currentUser?.cityArea.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        modalArea = !draftArea.isEmpty ? draftArea : (!userArea.isEmpty ? userArea : "Islamabad")

        let draftAddr = viewModel.conciergeDraft?.fullAddress?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let userAddr = viewModel.currentUser?.homeAddress.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let firstSaved = viewModel.currentUser?.savedAddresses.first?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        modalAddress = !draftAddr.isEmpty ? draftAddr : (!userAddr.isEmpty ? userAddr : firstSaved)
        modalLat = viewModel.conciergeDraft?.lat ?? viewModel.currentUser?.lat
        modalLng = viewModel.conciergeDraft?.lng ?? viewModel.currentUser?.lng
        modalSaveAsDefault = false
        modalSearchQuery = ""
        modalPlaceSuggestions = []
        modalIsEditingLocation = modalAddress.isEmpty || viewModel.conciergeAddressModalMode == "missing"
    }

    private var addressPopupModalOverlay: some View {
        ZStack {
            HomEaseColors.pineDark.opacity(0.54)
                .ignoresSafeArea()
                .onTapGesture { viewModel.dismissConciergeAddressModal() }

            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    ZStack {
                        Circle()
                            .fill(HomEaseColors.conciergeEmeraldSoft)
                            .frame(width: 38, height: 38)
                        Image(systemName: "location.fill")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(modalIsEditingLocation
                             ? Strings.copy(en: "Update Service Location", ur: "سروس کا نیا پتہ منتخب کریں", viewModel.language)
                             : Strings.copy(en: "Use Your Saved Location?", ur: "کیا یہی محفوظ پتہ استعمال کریں؟", viewModel.language))
                            .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(modalIsEditingLocation
                             ? Strings.copy(en: "Pin GPS or choose an area for this booking only", ur: "اس درخواست کے لیے درست مقام اور جی پی ایس منتخب کریں", viewModel.language)
                             : Strings.copy(en: "Confirm this location for your current service request", ur: "اپنی موجودہ درخواست کے لیے اس پتے کی تصدیق کریں", viewModel.language))
                            .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                    Spacer()
                    Button {
                        viewModel.dismissConciergeAddressModal()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(HomEaseColors.quiet)
                            .frame(width: 30, height: 30)
                    }
                }

                if !modalIsEditingLocation && !modalAddress.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 6) {
                            Image(systemName: (modalLat != nil && modalLng != nil) ? "mappin.and.ellipse" : "house.fill")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                            Text((modalLat != nil && modalLng != nil)
                                 ? Strings.copy(en: "Pinned Location Ready", ur: "پن شدہ مقام تیار ہے", viewModel.language)
                                 : Strings.copy(en: "Saved Address", ur: "محفوظ پتہ", viewModel.language))
                                .font(HomEaseFont.ui(11.5, weight: .bold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                        }
                        Text(modalAddress)
                            .font(HomEaseFont.ui(14.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        if !modalArea.isEmpty {
                            Text(modalArea)
                                .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                    }
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(HomEaseColors.tint)
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(HomEaseColors.conciergeEmerald.opacity(0.3), lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 14))

                    PrimaryCTAButton(
                        title: Strings.copy(en: "Use This Location", ur: "یہی مقام استعمال کریں", viewModel.language),
                        language: viewModel.language
                    ) {
                        viewModel.confirmCurrentConciergeLocation()
                    }
                    .accessibilityIdentifier("concierge_use_saved_address_btn")

                    Button {
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                            modalIsEditingLocation = true
                        }
                    } label: {
                        Text(Strings.copy(en: "Change Location", ur: "مقام تبدیل کریں", viewModel.language))
                            .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(HomEaseColors.tint)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .accessibilityIdentifier("concierge_change_address_btn")
                } else {
                    HStack(spacing: 8) {
                        Button {
                            Task {
                                modalIsLocatingGps = true
                                defer { modalIsLocatingGps = false }
                                if let loc = await LocationManager.shared.requestCurrentLocation() {
                                    modalLat = loc.coordinate.latitude
                                    modalLng = loc.coordinate.longitude
                                    if let rev = await GeoapifyService.reverseGeocode(lat: loc.coordinate.latitude, lng: loc.coordinate.longitude) {
                                        modalArea = rev.suburb.isEmpty ? (rev.city.isEmpty ? modalArea : rev.city) : "\(rev.city) - \(rev.suburb)"
                                        modalAddress = rev.formatted
                                    }
                                    HomEaseHaptics.notify(.success)
                                }
                            }
                        } label: {
                            HStack(spacing: 6) {
                                if modalIsLocatingGps {
                                    ProgressView().scaleEffect(0.8)
                                } else {
                                    Image(systemName: "location.circle.fill")
                                }
                                Text(Strings.copy(en: "Use GPS", ur: "موجودہ جی پی ایس", viewModel.language))
                            }
                            .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(HomEaseColors.conciergeEmeraldSoft)
                            .clipShape(Capsule())
                        }
                        .disabled(modalIsLocatingGps)

                        Button {
                            showModalMapPicker = true
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "map.fill")
                                Text(Strings.copy(en: "Pin on Map", ur: "نقشے پر پن", viewModel.language))
                            }
                            .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(HomEaseColors.tint)
                            .clipShape(Capsule())
                        }
                        Spacer()
                    }

                    TextField(Strings.copy(en: "Search sector, street or landmark...", ur: "سیکٹر یا سڑک تلاش کریں...", viewModel.language), text: $modalSearchQuery)
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .padding(11)
                        .background(HomEaseColors.paper)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .onChange(of: modalSearchQuery) { _, q in
                            Task {
                                modalPlaceSuggestions = await GeoapifyService.searchAutocomplete(
                                    query: q,
                                    proximityLat: modalLat ?? 33.6844,
                                    proximityLng: modalLng ?? 73.0479,
                                    limit: 4
                                )
                            }
                        }

                    if !modalPlaceSuggestions.isEmpty {
                        VStack(spacing: 6) {
                            ForEach(modalPlaceSuggestions) { place in
                                Button {
                                    modalAddress = place.formatted
                                    modalArea = place.suburb.isEmpty ? (place.city.isEmpty ? modalArea : place.city) : "\(place.city.isEmpty ? "Islamabad" : place.city) - \(place.suburb)"
                                    modalLat = place.lat
                                    modalLng = place.lng
                                    modalPlaceSuggestions = []
                                    modalSearchQuery = ""
                                } label: {
                                    HStack(spacing: 8) {
                                        Image(systemName: "mappin").foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                                        VStack(alignment: .leading, spacing: 1) {
                                            Text(place.displayTitle).font(HomEaseFont.ui(12.5, weight: .bold)).foregroundStyle(HomEaseColors.ink).lineLimit(1)
                                            Text(place.displaySubtitle).font(HomEaseFont.ui(11, weight: .medium)).foregroundStyle(HomEaseColors.quiet).lineLimit(1)
                                        }
                                        Spacer()
                                    }
                                    .padding(9)
                                    .background(HomEaseColors.tint)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                            }
                        }
                    }

                    let saved = viewModel.currentUser?.savedAddresses ?? []
                    if !saved.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(saved.prefix(3), id: \.self) { addr in
                                    Button {
                                        modalAddress = addr
                                        modalLat = nil
                                        modalLng = nil
                                    } label: {
                                        Text(addr)
                                            .font(HomEaseFont.ui(12, weight: .semibold))
                                            .lineLimit(1)
                                            .foregroundStyle(modalAddress == addr ? HomEaseColors.conciergeEmeraldDeep : HomEaseColors.ink)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(modalAddress == addr ? HomEaseColors.conciergeEmeraldSoft : HomEaseColors.tint)
                                            .clipShape(Capsule())
                                    }
                                }
                            }
                        }
                    }

                    TextField(Strings.copy(en: "City / Area / Sector", ur: "علاقہ / سیکٹر", viewModel.language), text: $modalArea)
                        .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                        .padding(12)
                        .background(HomEaseColors.paper)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                    TextField(Strings.copy(en: "House, Street & Landmark", ur: "مکان نمبر، گلی اور قریبی نشان", viewModel.language), text: $modalAddress, axis: .vertical)
                        .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                        .lineLimit(1...3)
                        .padding(12)
                        .background(HomEaseColors.paper)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .accessibilityIdentifier("concierge_modal_address_input")
                        .onChange(of: modalAddress) { _, newVal in
                            let clean = newVal.trimmingCharacters(in: .whitespacesAndNewlines)
                            if let dAddr = viewModel.conciergeDraft?.fullAddress, clean.caseInsensitiveCompare(dAddr) != .orderedSame {
                                modalLat = nil
                                modalLng = nil
                            }
                        }

                    Toggle(isOn: $modalSaveAsDefault) {
                        Text(Strings.copy(
                            en: "Also save as my default home address",
                            ur: "اسے میرا مستقل گھریلو پتہ بھی بنائیں",
                            viewModel.language
                        ))
                        .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    }
                    .tint(HomEaseColors.pine)

                    PrimaryCTAButton(
                        title: Strings.copy(en: "Confirm Location for Request", ur: "اس درخواست کے لیے مقام کی تصدیق کریں", viewModel.language),
                        language: viewModel.language,
                        isLoading: viewModel.isGeocodingPopupAddress,
                        isDisabled: modalAddress.trimmingCharacters(in: .whitespacesAndNewlines).count < 4
                    ) {
                        viewModel.saveConciergePopupAddress(
                            cityArea: modalArea,
                            fullAddress: modalAddress,
                            lat: modalLat,
                            lng: modalLng,
                            saveAsDefault: modalSaveAsDefault
                        )
                    }
                    .accessibilityIdentifier("concierge_save_address_btn")
                }
            }
            .padding(20)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(HomEaseColors.conciergeEmerald.opacity(0.45), lineWidth: 1.2))
            .clipShape(RoundedRectangle(cornerRadius: 24))
            .shadow(color: Color.black.opacity(0.24), radius: 24, y: 12)
            .padding(.horizontal, 20)
            .accessibilityIdentifier("concierge_address_modal")
        }
    }

    private func confirmationPopupModalOverlay(_ conf: ConciergeConfirmationCard) -> some View {
        ZStack {
            HomEaseColors.pineDark.opacity(0.56)
                .ignoresSafeArea()
                .onTapGesture { confirmMinimized = true }

            VStack(alignment: .trailing, spacing: 10) {
                Button {
                    confirmMinimized = true
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 34, height: 34)
                        .background(Color.white.opacity(0.18))
                        .clipShape(Circle())
                }

                confirmationCard(conf)
                    .shadow(color: Color.black.opacity(0.26), radius: 26, y: 14)
            }
            .padding(.horizontal, 20)
        }
    }

    // MARK: - Deep Forest Green & Emerald Voice Hero Stage

    private var immersiveVoiceHeroStage: some View {
        VStack(spacing: 12) {
            HStack(spacing: 10) {
                HStack(spacing: 8) {
                    Circle()
                        .fill(
                            live.isSessionConnected
                            ? HomEaseColors.conciergeEmeraldBright
                            : (effectiveState == .errorRecovery ? Color(hex: 0xFFB4A2) : HomEaseColors.conciergeEmerald.opacity(0.65))
                        )
                        .frame(width: 9, height: 9)

                    VStack(alignment: .leading, spacing: 1) {
                        Text(Strings.copy(en: "HomEase Concierge", ur: "ہوم ایز کنسیرج", viewModel.language))
                            .font(HomEaseFont.display(18, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.paper)
                        Text(immersiveSubtitle)
                            .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldSoft.opacity(0.85))
                            .accessibilityIdentifier("voice_state_label")
                    }
                }

                Spacer()

                Button {
                    if live.isSessionConnected { live.toggleMute() } else { voice.toggleMute() }
                } label: {
                    Image(systemName: effectiveMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(effectiveMuted ? Color(hex: 0xFFB4A2) : HomEaseColors.conciergeEmeraldSoft)
                        .frame(width: 34, height: 34)
                }
                .accessibilityIdentifier("voice_mute_btn")

                Button {
                    viewModel.resetConciergeConversation()
                } label: {
                    Image(systemName: "arrow.counterclockwise")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(HomEaseColors.conciergeEmeraldSoft.opacity(0.85))
                        .frame(width: 34, height: 34)
                }
                .accessibilityIdentifier("concierge_reset_btn")

                Button {
                    viewModel.closeConcierge()
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(HomEaseColors.paper)
                        .frame(width: 34, height: 34)
                }
                .accessibilityIdentifier("concierge_close_btn")
            }

            // Emerald Orb & Luminous Ring
            ZStack {
                Circle()
                    .fill(
                        RadialGradient(
                            colors: [
                                HomEaseColors.conciergeEmerald.opacity((live.isSessionConnected || effectiveState == .speaking) ? 0.36 : 0.14),
                                Color.clear
                            ],
                            center: .center,
                            startRadius: 12,
                            endRadius: 60
                        )
                    )
                    .frame(width: 118, height: 118)
                    .scaleEffect(orbScale * (pulsePhase ? 1.04 : 0.96))

                Circle()
                    .stroke(
                        effectiveState == .speaking
                        ? HomEaseColors.conciergeEmeraldBright.opacity(0.65)
                        : HomEaseColors.conciergeEmerald.opacity(0.35),
                        lineWidth: 1.2
                    )
                    .frame(width: 92, height: 92)
                    .scaleEffect(orbScale)

                Button {
                    handleOrbTap()
                } label: {
                    ZStack {
                        Circle()
                            .fill(orbFillColor)
                            .frame(width: 72, height: 72)
                            .shadow(color: HomEaseColors.conciergeEmerald.opacity(0.35), radius: 12, y: 4)

                        if effectiveState == .understanding || effectiveState == .preparingAction {
                            ProgressView().tint(.white)
                        } else {
                            Image(systemName: orbIconName)
                                .font(.system(size: 26, weight: .bold))
                                .foregroundStyle(effectiveState == .speaking ? HomEaseColors.pineDark : .white)
                        }
                    }
                    .scaleEffect(orbScale)
                    .animation(.spring(response: 0.25, dampingFraction: 0.72), value: effectiveRms)
                }
                .accessibilityIdentifier("voice_orb_btn")
            }
            .accessibilityIdentifier("voice_orb_panel")

            if live.isSessionConnected || effectiveState == .speaking || effectiveState == .listening {
                HStack(spacing: 5) {
                    ForEach(0..<7, id: \.self) { idx in
                        let factor = 0.55 + 0.45 * abs(sin(Double(idx) * 0.8 + (pulsePhase ? 1.4 : 0.2)))
                        let barHeight = max(6, min(20, 6 + (max(0.18, effectiveRms) * 14 * factor)))
                        Capsule()
                            .fill(effectiveState == .speaking ? HomEaseColors.conciergeEmeraldBright : HomEaseColors.conciergeEmeraldSoft.opacity(0.85))
                            .frame(width: 3.5, height: barHeight)
                            .animation(.easeInOut(duration: 0.14), value: effectiveRms)
                    }
                }
                .frame(height: 20)
            }

            let userCaption = (live.liveUserTranscript.isEmpty ? voice.partialTranscript : live.liveUserTranscript).trimmingCharacters(in: .whitespacesAndNewlines)
            let assistCaption = live.liveAssistantTranscript.trimmingCharacters(in: .whitespacesAndNewlines)
            if !userCaption.isEmpty || !assistCaption.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    if !userCaption.isEmpty {
                        Text(userCaption)
                            .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldSoft)
                            .lineLimit(2)
                            .accessibilityIdentifier("voice_partial_text")
                    }
                    if !assistCaption.isEmpty {
                        Text(assistCaption)
                            .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.paper)
                            .lineLimit(3)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(Color.white.opacity(0.08))
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.conciergeEmeraldBright.opacity(0.24), lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 16))
            }

            HStack(spacing: 10) {
                Button {
                    handleOrbTap()
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: primaryPillIcon)
                            .font(.system(size: 13, weight: .bold))
                        Text(primaryPillTitle)
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    }
                    .foregroundStyle(effectiveState == .speaking ? HomEaseColors.madderClay : .white)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 9)
                    .background(primaryPillBackground)
                    .clipShape(Capsule())
                }
                .accessibilityIdentifier("voice_listen_toggle_btn")

                Button {
                    withAnimation(.easeInOut(duration: 0.2)) { keyboardExpanded.toggle() }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "keyboard")
                            .font(.system(size: 13, weight: .semibold))
                        Text(Strings.copy(en: "Type", ur: "لکھیں", viewModel.language))
                            .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                    }
                    .foregroundStyle(keyboardExpanded ? HomEaseColors.pineDark : HomEaseColors.conciergeEmeraldSoft)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(keyboardExpanded ? HomEaseColors.paper : Color.white.opacity(0.12))
                    .clipShape(Capsule())
                }
            }
        }
        .padding(.horizontal, 18)
        .padding(.top, 10)
        .padding(.bottom, 16)
        .background(
            LinearGradient(
                colors: [HomEaseColors.pineDark, HomEaseColors.pine],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea(edges: .top)
        )
    }

    private func handleOrbTap() {
        if effectiveState == .speaking {
            if live.isSessionConnected { live.interruptPlayback() } else { voice.interruptPlayback() }
        } else if live.isSessionConnected {
            viewModel.stopGeminiLiveSession()
        } else if voice.state == .listening {
            voice.stopListening()
        } else if !live.fallbackModeActive {
            viewModel.startGeminiLiveSession()
        } else {
            voice.startListening(autoSendFinal: !reviewBeforeSending)
        }
    }

    private var orbScale: CGFloat {
        switch effectiveState {
        case .listening: return 1.0 + (effectiveRms * 0.22)
        case .speaking: return 1.04 + (effectiveRms * 0.26)
        case .understanding, .preparingAction: return 1.06
        default: return 1.0
        }
    }

    private var orbFillColor: Color {
        if effectiveMuted { return HomEaseColors.pineLight }
        switch effectiveState {
        case .speaking: return HomEaseColors.conciergeEmeraldBright
        case .listening: return HomEaseColors.conciergeEmerald
        default: return live.isSessionConnected ? HomEaseColors.conciergeEmerald : HomEaseColors.pineLight
        }
    }

    private var orbIconName: String {
        if effectiveMuted { return "mic.slash.fill" }
        switch effectiveState {
        case .speaking: return "waveform"
        case .awaitingConfirmation: return "checkmark.shield.fill"
        default: return "mic.fill"
        }
    }

    private var primaryPillIcon: String {
        if effectiveState == .speaking { return "stop.fill" }
        if live.isSessionConnected || voice.state == .listening { return "mic.slash.fill" }
        return "mic.fill"
    }

    private var primaryPillTitle: String {
        if effectiveState == .speaking { return Strings.copy(en: "Interrupt", ur: "روکیں", viewModel.language) }
        if live.isSessionConnected || voice.state == .listening { return Strings.copy(en: "End Live", ur: "لائیو بند کریں", viewModel.language) }
        return Strings.copy(en: "Start Live Voice", ur: "لائیو آواز شروع کریں", viewModel.language)
    }

    private var primaryPillBackground: Color {
        if effectiveState == .speaking { return Color(hex: 0xFFE5DF) }
        if live.isSessionConnected || voice.state == .listening { return HomEaseColors.conciergeEmerald }
        return Color.white.opacity(0.14)
    }

    private var immersiveSubtitle: String {
        switch effectiveState {
        case .idle:
            return live.isSessionConnected
                ? Strings.copy(en: "Live voice ready", ur: "لائیو سیشن منسلک ہے", viewModel.language)
                : Strings.copy(en: "English · اردو · Roman Urdu", ur: "اردو · انگریزی · رومن اردو", viewModel.language)
        case .listening: return Strings.copy(en: "Listening naturally…", ur: "میں سن رہا ہوں…", viewModel.language)
        case .transcribing: return Strings.copy(en: "Review spoken text", ur: "متن چیک کریں", viewModel.language)
        case .understanding: return Strings.copy(en: "Understanding…", ur: "سمجھ رہا ہے…", viewModel.language)
        case .preparingAction: return Strings.copy(en: "Preparing service action…", ur: "مارکیٹ پلیس سے منسلک…", viewModel.language)
        case .speaking: return Strings.copy(en: "Speaking — interrupt anytime", ur: "بول رہا ہے — کسی وقت روکیں", viewModel.language)
        case .awaitingConfirmation: return Strings.copy(en: "Tap Confirm below to proceed", ur: "نیچے تصدیق کریں", viewModel.language)
        case .interrupted: return Strings.copy(en: "Paused", ur: "عارضی طور پر رکا ہوا", viewModel.language)
        case .errorRecovery: return Strings.copy(en: "Text & manual booking ready", ur: "ٹیکسٹ یا دستی بکنگ تیار ہے", viewModel.language)
        }
    }

    // MARK: - Dynamic Service Case, Live Offers & Bookings

    private func evolvingServiceCaseCard(
        _ draft: ConciergeDraftPlan,
        hasPendingConfirmation: Bool = false,
        activeBooking: ConciergeBookingSnapshot? = nil
    ) -> some View {
        let stageIdx: Int = {
            switch activeBooking?.status.lowercased() {
            case "completed": return 4
            case "accepted", "on_the_way", "arrived", "in_progress", "awaiting_confirmation": return 3
            case "searching": return 2
            default: return hasPendingConfirmation ? 1 : 0
            }
        }()
        let stageLabels = ur ? ["کیس", "تصدیق", "تلاش", "منظور"] : ["Plan", "Confirm", "Matching", "Active"]
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                HStack(spacing: 5) {
                    Image(systemName: "wrench.and.screwdriver.fill")
                        .font(.system(size: 11))
                    Text(draft.categoryTitle ?? Strings.copy(en: "Service Case", ur: "سروس کیس", viewModel.language))
                        .font(HomEaseFont.ui(11.5, weight: .bold, language: viewModel.language))
                }
                .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(HomEaseColors.mossJadeContainer)
                .clipShape(RoundedRectangle(cornerRadius: 10))

                Spacer()

                Button(Strings.copy(en: "Edit in Visit Plan", ur: "وزٹ پلان میں ترمیم", viewModel.language)) {
                    dismiss()
                    viewModel.openConciergeDraftInVisitPlan(draft)
                }
                .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)
            }

            Text(draft.specificProblem ?? draft.serviceNote ?? draft.categoryTitle ?? Strings.copy(en: "Preparing your request", ur: "نئی مرمت کی درخواست", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.ink)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    if let asset = draft.assetName, !asset.isEmpty {
                        Text(asset)
                            .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(HomEaseColors.tint)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                    if let sched = draft.preferredScheduleLabel, !sched.isEmpty {
                        HStack(spacing: 4) {
                            Image(systemName: "clock")
                                .font(.system(size: 11))
                                .foregroundStyle(HomEaseColors.quiet)
                            Text(sched)
                                .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(HomEaseColors.tint)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                    if let budget = draft.explicitBudgetRs {
                        Text("Rs \(budget)")
                            .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(HomEaseColors.conciergeEmeraldSoft)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }
            }

            Button {
                viewModel.openConciergeAddressModal()
            } label: {
                let addrEmpty = (draft.fullAddress?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true)
                HStack(spacing: 6) {
                    Image(systemName: "location.fill")
                        .font(.system(size: 11))
                        .foregroundStyle(addrEmpty ? HomEaseColors.madderClay : HomEaseColors.conciergeEmeraldDeep)
                    Text(
                        addrEmpty
                            ? Strings.copy(en: "Tap to add street address", ur: "پتہ شامل کرنے کے لیے یہاں دبائیں", viewModel.language)
                            : (draft.fullAddress ?? "")
                    )
                    .font(HomEaseFont.ui(12, weight: addrEmpty ? .semibold : .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                    .lineLimit(1)
                    Spacer()
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(addrEmpty ? HomEaseColors.cedarAmberContainer : HomEaseColors.tint)
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }

            if let safety = draft.safetyNotice, !safety.isEmpty {
                Text(safety)
                    .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                    .padding(10)
                    .background(HomEaseColors.cedarAmberContainer)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            HStack(spacing: 6) {
                ForEach(Array(stageLabels.enumerated()), id: \.offset) { idx, label in
                    let reached = idx <= stageIdx
                    VStack(alignment: .leading, spacing: 4) {
                        Capsule()
                            .fill(reached ? HomEaseColors.conciergeEmerald : HomEaseColors.hairline)
                            .frame(height: 3)
                        Text(label)
                            .font(HomEaseFont.ui(10, weight: idx == stageIdx ? .bold : .medium, language: viewModel.language))
                            .foregroundStyle(reached ? HomEaseColors.conciergeEmeraldDeep : HomEaseColors.quiet)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .padding(.top, 2)
        }
        .padding(16)
        .background(HomEaseColors.card)
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(HomEaseColors.conciergeEmerald.opacity(0.32), lineWidth: 1))
        .clipShape(RoundedRectangle(cornerRadius: 20))
    }

    private func smartPolicyBanner(_ policy: SmartBookingPolicySnapshot) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "sparkles")
                .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
            VStack(alignment: .leading, spacing: 2) {
                let heading: String = {
                    if policy.negotiationState == "counteroffer_submitted" {
                        return Strings.copy(en: "HomEase Counteroffer Submitted", ur: "ہوم ایز کاؤنٹر آفر بھیج دی گئی", viewModel.language)
                    } else if policy.negotiationState == "negotiating" {
                        return Strings.copy(en: "HomEase Negotiating Offer", ur: "ہوم ایز پیشکش پر بات چیت کر رہا ہے", viewModel.language)
                    } else if policy.autoNegotiate {
                        return Strings.copy(en: "Smart Booking · Auto-Negotiate", ur: "سمارٹ بکنگ · خودکار مذاکرات", viewModel.language)
                    } else {
                        return Strings.copy(en: "Smart Booking Active", ur: "سمارٹ بکنگ فعال ہے", viewModel.language)
                    }
                }()
                Text(heading)
                    .font(HomEaseFont.ui(13.5, weight: .bold))
                let minR = policy.minRating.map { String(format: " · ≥ %.1f★", $0) } ?? ""
                Text("Cap Rs \(policy.maxPriceRs)\(minR) · \(policy.maxWaitMinutes)m")
                    .font(HomEaseFont.ui(12, weight: .medium))
                    .foregroundStyle(HomEaseColors.quiet)
                if let reason = policy.statusReason, !reason.isEmpty {
                    Text(reason)
                        .font(HomEaseFont.ui(11.5, weight: .medium))
                        .foregroundStyle(HomEaseColors.pine)
                }
            }
            Spacer()
            Button(Strings.copy(en: "Pause", ur: "روکیں", viewModel.language)) {
                viewModel.stopSmartBooking(jobId: policy.jobId, policyId: policy.id)
            }
            .font(HomEaseFont.ui(12.5, weight: .bold))
            .foregroundStyle(HomEaseColors.madderClay)
            .accessibilityIdentifier("concierge_stop_smart_booking_btn")
        }
        .padding(14)
        .background(HomEaseColors.card)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.conciergeEmerald.opacity(0.35), lineWidth: 1))
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .accessibilityIdentifier("concierge_active_smart_policy_banner")
    }

    private func liveOffersSection(_ offers: [ConciergeOfferSnapshot]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(offers.prefix(4)) { o in
                ConciergeCard(borderColor: o.isRecommended ? HomEaseColors.conciergeEmeraldDeep : HomEaseColors.hairline) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text(o.providerName).font(HomEaseFont.ui(13.5, weight: .bold))
                                if o.isRecommended {
                                    Text(ur ? "تجویز کردہ" : "Recommended")
                                        .font(HomEaseFont.ui(10.5, weight: .bold))
                                        .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                                }
                            }
                            Text(String(format: "%.1f★ · %.1f km · Rs %d", o.providerRating, o.distanceKm, o.effectivePriceRs))
                                .font(HomEaseFont.ui(12, weight: .medium))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        Spacer()
                        Button(Strings.copy(en: "Select", ur: "منتخب", viewModel.language)) {
                            viewModel.sendConciergeMessage("Prepare accepting offer \(o.id) on job \(o.jobId)")
                        }
                        .font(HomEaseFont.ui(12, weight: .bold))
                        .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                    }
                }
            }
        }
    }

    private func liveBookingsSection(_ bookings: [ConciergeBookingSnapshot]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(bookings.prefix(4)) { b in
                ConciergeCard(background: HomEaseColors.tint) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(b.serviceTitle).font(HomEaseFont.ui(13.5, weight: .bold))
                            Text("\(b.status.replacingOccurrences(of: "_", with: " ")) · Rs \(b.agreedPriceRs > 0 ? b.agreedPriceRs : b.budgetRs)")
                                .font(HomEaseFont.ui(12, weight: .medium))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        Spacer()
                        if b.status.lowercased() == "searching" {
                            Button(Strings.copy(en: "Offers", ur: "آفرز", viewModel.language)) {
                                viewModel.sendConciergeMessage("Compare offers for booking \(b.id)")
                            }
                            .font(HomEaseFont.ui(12, weight: .bold))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                        }
                    }
                }
            }
        }
    }

    private var transcriptEditorPanel: some View {
        ConciergeCard(borderColor: HomEaseColors.conciergeEmerald.opacity(0.45)) {
            VStack(alignment: .leading, spacing: 8) {
                TextField(
                    Strings.copy(en: "Edit spoken request…", ur: "تحریر میں ترمیم کریں…", viewModel.language),
                    text: $voice.editableTranscript,
                    axis: .vertical
                )
                .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                .lineLimit(1...3)
                .padding(10)
                .background(HomEaseColors.paper)
                .clipShape(RoundedRectangle(cornerRadius: 10))
                .accessibilityIdentifier("voice_editable_field")

                HStack {
                    Spacer()
                    Button(Strings.copy(en: "Send", ur: "بھیجیں", viewModel.language)) {
                        voice.submitEditedTranscript()
                    }
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(HomEaseColors.pine)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                    .accessibilityIdentifier("voice_send_edited_btn")
                }
            }
        }
        .accessibilityIdentifier("voice_transcript_editor")
    }

    private func recoveryBanner(_ message: String) -> some View {
        HStack {
            Text(message)
                .font(HomEaseFont.ui(12.5, weight: .semibold))
                .foregroundStyle(HomEaseColors.ink)
            Spacer()
            Button(Strings.copy(en: "Manual", ur: "دستی", viewModel.language)) {
                viewModel.closeConcierge()
                dismiss()
                viewModel.openRequestFlow(categoryId: viewModel.conciergeDraft?.categoryId)
            }
            .font(HomEaseFont.ui(12.5, weight: .bold))
            .foregroundStyle(HomEaseColors.pine)
            .accessibilityIdentifier("concierge_fallback_manual_btn")
        }
        .padding(12)
        .background((live.fallbackModeActive || voice.state == .errorRecovery) ? HomEaseColors.cedarAmberContainer : HomEaseColors.madderClayContainer)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .accessibilityIdentifier("concierge_recovery_banner")
    }

    private var composerDock: some View {
        VStack(spacing: 0) {
            Divider()
            HStack(spacing: 8) {
                Button {
                    handleOrbTap()
                } label: {
                    Image(systemName: (live.isSessionConnected || voice.state == .listening) ? "waveform" : "mic.fill")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle((live.isSessionConnected || voice.state == .listening) ? .white : HomEaseColors.pine)
                        .frame(width: 40, height: 40)
                        .background((live.isSessionConnected || voice.state == .listening) ? HomEaseColors.conciergeEmerald : HomEaseColors.pineSoft)
                        .clipShape(Circle())
                }
                .accessibilityIdentifier("concierge_mic_dock_btn")

                TextField(
                    Strings.copy(en: "Message HomEase Concierge…", ur: "یہاں اپنا مسئلہ لکھیں…", viewModel.language),
                    text: $inputText,
                    axis: .vertical
                )
                .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                .lineLimit(1...3)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(HomEaseColors.paper)
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 16))
                .accessibilityIdentifier("concierge_chat_input")

                Button {
                    let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard trimmed.count >= 2, !viewModel.isConciergeBusy else { return }
                    inputText = ""
                    viewModel.sendConciergeMessage(trimmed)
                } label: {
                    Image(systemName: "arrow.up.circle.fill")
                        .font(.system(size: 34))
                        .foregroundStyle(inputText.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 ? HomEaseColors.pine : HomEaseColors.stone)
                }
                .disabled(inputText.trimmingCharacters(in: .whitespacesAndNewlines).count < 2 || viewModel.isConciergeBusy)
                .accessibilityIdentifier("concierge_chat_send")
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(HomEaseColors.card)
        }
    }

    private var welcomeSuggestions: some View {
        let samples = viewModel.language == .urdu
            ? [
                "میرا اے سی ٹھنڈا نہیں کر رہا، کل شام کاریگر بھیج دیں",
                "میری موجودہ بکنگز اور آفرز دکھائیں",
                "کچن کا نل لیک ہو رہا ہے، بجٹ 1500 روپے ہے"
            ]
            : [
                "Mera AC cooling nahi kar raha, kal shaam technician bhej dein",
                "Compare offers on my current booking",
                "Kitchen sink tap is leaking, budget is around Rs 1500"
            ]
        return VStack(alignment: .leading, spacing: 10) {
            Text(Strings.copy(en: "Tap the emerald orb to speak naturally in Urdu or English, or try:", ur: "آپ اردو یا انگریزی میں براہ راست بات کر سکتے ہیں، یا نیچے سے آغاز کریں:", viewModel.language))
                .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            ForEach(samples, id: \.self) { s in
                Button {
                    viewModel.sendConciergeMessage(s)
                } label: {
                    HStack {
                        Text(s)
                            .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                            .multilineTextAlignment(.leading)
                        Spacer()
                        Image(systemName: "arrow.forward")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 14))
                }
            }

            HStack {
                Spacer()
                Button(Strings.copy(en: "Or book manually", ur: "دستی بکنگ فارم کھولیں", viewModel.language)) {
                    viewModel.closeConcierge()
                    dismiss()
                    viewModel.openRequestFlow(categoryId: viewModel.conciergeDraft?.categoryId)
                }
                .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)
            }
        }
    }

    @ViewBuilder
    private func messageRow(_ msg: ConciergeMessage) -> some View {
        let isUser = msg.role == "user"
        VStack(alignment: isUser ? .trailing : .leading, spacing: 8) {
            HStack {
                if isUser { Spacer(minLength: 48) }
                Text(msg.content)
                    .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                    .foregroundStyle(isUser ? .white : HomEaseColors.ink)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(isUser ? HomEaseColors.pine : HomEaseColors.card)
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(isUser ? .clear : HomEaseColors.hairline, lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                if !isUser { Spacer(minLength: 48) }
            }

            if !isUser, let cards = msg.cards {
                if !cards.bookings.isEmpty {
                    liveBookingsSection(cards.bookings)
                }
                if !cards.offers.isEmpty {
                    liveOffersSection(cards.offers)
                }
                if let nav = cards.navigation {
                    Button {
                        viewModel.navigateFromConciergeHint(nav)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.up.right.square")
                                .font(.system(size: 13))
                            let navLabel: String = {
                                switch nav.destination {
                                case "tracking": return Strings.copy(en: "Open Live Tracking", ur: "لائیو ٹریکنگ کھولیں", viewModel.language)
                                case "offers": return Strings.copy(en: "Open Offers Comparison", ur: "آفرز دیکھیں", viewModel.language)
                                case "quote_review": return Strings.copy(en: "Review Repair Quote", ur: "مرمت کوٹ دیکھیں", viewModel.language)
                                case "visit_plan": return Strings.copy(en: "Open Visit Plan", ur: "وزٹ پلان کھولیں", viewModel.language)
                                default: return Strings.copy(en: "Open Booking Details", ur: "بکنگ دیکھیں", viewModel.language)
                                }
                            }()
                            Text(navLabel)
                                .font(HomEaseFont.ui(12.5, weight: .bold))
                        }
                        .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.conciergeEmeraldDeep.opacity(0.45), lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .accessibilityIdentifier("concierge_nav_hint_btn")
                }
            }
        }
    }

    private var streamingBubble: some View {
        HStack {
            HStack(spacing: 8) {
                if viewModel.conciergeStreamingText.isEmpty {
                    ProgressView().tint(HomEaseColors.conciergeEmeraldDeep)
                    Text(viewModel.conciergeStatusText ?? Strings.copy(en: "Thinking…", ur: "سوچ رہا ہے…", viewModel.language))
                        .font(HomEaseFont.ui(13.5, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                } else {
                    Text(viewModel.conciergeStreamingText)
                        .font(HomEaseFont.ui(14, weight: .medium))
                        .foregroundStyle(HomEaseColors.ink)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 16))
            Spacer(minLength: 48)
        }
    }

    private func confirmationCard(_ card: ConciergeConfirmationCard) -> some View {
        ConciergeCard(borderColor: HomEaseColors.conciergeEmeraldDeep) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Image(systemName: "checkmark.shield.fill")
                        .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                    Text(card.title)
                        .font(HomEaseFont.ui(15, weight: .bold))
                    Spacer()
                    if let amt = card.primaryAmountRs {
                        Text("Rs \(amt)")
                            .font(HomEaseFont.ui(15.5, weight: .extrabold))
                            .foregroundStyle(HomEaseColors.conciergeEmeraldDeep)
                    }
                }
                ForEach(card.summaryLines, id: \.self) { line in
                    Text(line)
                        .font(HomEaseFont.ui(13, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                }
                if !viewModel.conciergeActionsEnabled {
                    Text(Strings.copy(en: "AI action execution is temporarily paused by operations.", ur: "انتظامیہ کی جانب سے خودکار کارروائی عارضی طور پر معطل ہے۔", viewModel.language))
                        .font(HomEaseFont.ui(12, weight: .semibold))
                        .padding(8)
                        .background(HomEaseColors.cedarAmberContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
                HStack(spacing: 10) {
                    if card.actionName == "submit_service_request", let draft = viewModel.conciergeDraft {
                        SecondaryPillButton(title: Strings.copy(en: "Edit Plan", ur: "ترمیم", viewModel.language), language: viewModel.language) {
                            dismiss()
                            viewModel.openConciergeDraftInVisitPlan(draft)
                        }
                    }
                    PrimaryCTAButton(
                        title: Strings.copy(en: "Confirm & Proceed", ur: "تصدیق کریں", viewModel.language),
                        language: viewModel.language,
                        isLoading: viewModel.isConciergeConfirming,
                        isDisabled: !viewModel.conciergeActionsEnabled
                    ) {
                        viewModel.confirmConciergeAction(card)
                    }
                    .accessibilityIdentifier("concierge_confirm_action_btn")
                }
            }
        }
        .accessibilityIdentifier("concierge_confirmation_card")
    }
}

struct ProviderCopilotView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @ObservedObject var voice: HomEaseVoiceController
    @Environment(\.dismiss) private var dismiss

    @State private var inputText: String = ""
    @State private var reviewBeforeSending: Bool = false

    init(viewModel: HomEaseViewModel) {
        self.viewModel = viewModel
        self.voice = viewModel.voiceController
    }

    private var isApproved: Bool {
        viewModel.providerDashboardSummary?.isApproved == true || viewModel.currentUser?.status.isApproved == true
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(voice.state.label(viewModel.language))
                            .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                        Text(
                            isApproved
                                ? Strings.copy(en: "Speak or type to check nearby jobs, bid or update milestones", ur: "نئے کام، بولی یا اسٹیٹس کے لیے بولیں یا لکھیں", viewModel.language)
                                : Strings.copy(en: "Onboarding & verification guidance", ur: "تصدیق اور آن بورڈنگ رہنمائی", viewModel.language)
                        )
                        .font(HomEaseFont.ui(11.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                    }
                    Spacer()
                    Button {
                        if voice.state == .listening {
                            voice.stopListening()
                        } else if voice.state == .speaking {
                            voice.interruptPlayback()
                            voice.startListening(autoSendFinal: !reviewBeforeSending)
                        } else {
                            voice.startListening(autoSendFinal: !reviewBeforeSending)
                        }
                    } label: {
                        Image(systemName: voice.state == .listening ? "stop.fill" : "mic.fill")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 44, height: 44)
                            .background(voice.state == .listening ? HomEaseColors.madderClay : HomEaseColors.pine)
                            .clipShape(Circle())
                    }
                    .accessibilityIdentifier("provider_copilot_mic_orb")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(HomEaseColors.pineSoft.opacity(0.45))

                Divider()

                ScrollViewReader { proxy in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            if viewModel.providerCopilotMessages.isEmpty && viewModel.providerCopilotStreamingText.isEmpty {
                                providerPromptList
                            }

                            ForEach(viewModel.providerCopilotMessages) { msg in
                                providerMessageRow(msg)
                                    .id(msg.id)
                            }

                            if !viewModel.providerCopilotStreamingText.isEmpty || viewModel.isProviderCopilotBusy {
                                Text(viewModel.providerCopilotStreamingText.isEmpty ? (viewModel.providerCopilotStatusText ?? "Thinking…") : viewModel.providerCopilotStreamingText)
                                    .font(HomEaseFont.ui(13.5, weight: .medium))
                                    .foregroundStyle(HomEaseColors.quiet)
                                    .padding(12)
                                    .background(HomEaseColors.card)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                            }

                            if let conf = viewModel.providerCopilotPendingConfirmation, conf.status == "pending" {
                                providerConfirmationSection(conf)
                            }
                        }
                        .padding(16)
                    }
                    .onChange(of: viewModel.providerCopilotMessages.count) { _, _ in
                        if let last = viewModel.providerCopilotMessages.last {
                            withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                        }
                    }
                }

                if let err = voice.voiceError ?? viewModel.providerCopilotError {
                    Text(err)
                        .font(HomEaseFont.ui(12.5, weight: .semibold))
                        .foregroundStyle(HomEaseColors.madderClay)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.madderClayContainer)
                }

                HStack(spacing: 8) {
                    TextField(
                        isApproved
                            ? Strings.copy(en: "Ask for jobs, offer Rs 1,500, or status…", ur: "کام، پیشکش یا اسٹیٹس لکھیں…", viewModel.language)
                            : Strings.copy(en: "Ask about verification status…", ur: "تصدیق کے بارے میں پوچھیں…", viewModel.language),
                        text: $inputText
                    )
                    .padding(10)
                    .background(HomEaseColors.paper)
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .accessibilityIdentifier("provider_copilot_input")

                    Button {
                        let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard trimmed.count >= 2, !viewModel.isProviderCopilotBusy else { return }
                        inputText = ""
                        viewModel.sendProviderCopilotMessage(trimmed)
                    } label: {
                        Image(systemName: "arrow.up.circle.fill")
                            .font(.system(size: 32))
                            .foregroundStyle(HomEaseColors.pine)
                    }
                    .accessibilityIdentifier("provider_copilot_send_btn")
                }
                .padding(12)
                .background(HomEaseColors.card)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(Strings.copy(en: "Provider Copilot", ur: "پرووائیڈر کوپائلٹ", viewModel.language))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) {
                        viewModel.closeProviderCopilot()
                        dismiss()
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button(Strings.copy(en: "New", ur: "نئی", viewModel.language)) {
                        viewModel.resetProviderCopilotConversation()
                    }
                }
            }
        }
        .accessibilityIdentifier("provider_copilot_sheet")
    }

    @ViewBuilder
    private var providerPromptList: some View {
        let prompts: [String] = isApproved
            ? [
                Strings.copy(en: "Mere aas paas kaun se kaam hain?", ur: "میرے آس پاس کون سے کام دستیاب ہیں؟", viewModel.language),
                Strings.copy(en: "What work do I have today?", ur: "آج میرا کیا شیڈول ہے؟", viewModel.language),
                Strings.copy(en: "Show my pending offers", ur: "میری زیر التوا پیشکشیں دکھائیں", viewModel.language),
                Strings.copy(en: "Why am I not receiving jobs?", ur: "مجھے کام کیوں نہیں مل رہے؟", viewModel.language)
            ]
            : [
                Strings.copy(en: "Why is my application pending or what is missing?", ur: "میری درخواست کا اسٹیٹس اور کمی بتائیں", viewModel.language),
                Strings.copy(en: "Explain CNIC and payout setup steps", ur: "شناختی کارڈ اور ادائیگی کی شرائط سمجھائیں", viewModel.language)
            ]
        ForEach(prompts, id: \.self) { p in
            Button { viewModel.sendProviderCopilotMessage(p) } label: {
                HStack {
                    Text(p)
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Spacer()
                    Image(systemName: "arrow.forward.circle.fill")
                        .foregroundStyle(HomEaseColors.pine)
                }
                .padding(12)
                .background(HomEaseColors.card)
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        }
    }

    @ViewBuilder
    private func providerMessageRow(_ msg: ConciergeMessage) -> some View {
        VStack(alignment: msg.role == "user" ? .trailing : .leading, spacing: 6) {
            Text(msg.content)
                .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                .foregroundStyle(msg.role == "user" ? .white : HomEaseColors.ink)
                .padding(12)
                .background(msg.role == "user" ? HomEaseColors.pine : HomEaseColors.card)
                .clipShape(RoundedRectangle(cornerRadius: 14))
                .frame(maxWidth: .infinity, alignment: msg.role == "user" ? .trailing : .leading)

            if msg.role != "user", let opps = msg.cards?.providerOpportunities, !opps.isEmpty {
                ForEach(opps.prefix(4)) { opp in
                    ConciergeCard {
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                Text(opp.serviceTitle).font(HomEaseFont.ui(14, weight: .bold))
                                Spacer()
                                if opp.budgetRs > 0 {
                                    Text("Rs \(opp.budgetRs)")
                                        .font(HomEaseFont.ui(13.5, weight: .extrabold))
                                        .foregroundStyle(HomEaseColors.pine)
                                }
                            }
                            Text(opp.matchReason ?? opp.cityArea)
                                .font(HomEaseFont.ui(12, weight: .medium))
                                .foregroundStyle(HomEaseColors.quiet)
                            Button(Strings.copy(en: "Prepare Rs \(max(opp.budgetRs, 1000)) Offer", ur: "پیشکش تیار کریں", viewModel.language)) {
                                viewModel.sendProviderCopilotMessage("Prepare an offer of Rs \(max(opp.budgetRs, 1000)) for job \(opp.id)")
                            }
                            .font(HomEaseFont.ui(12, weight: .bold))
                            .foregroundStyle(HomEaseColors.pine)
                        }
                    }
                }
            }

            if msg.role != "user", let dash = msg.cards?.providerDashboard {
                ConciergeCard(background: HomEaseColors.mossJadeContainer) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Completed Agreed Value: Rs \(dash.earnings.completedAgreedValueRs) · Awaiting Confirm: Rs \(dash.earnings.awaitingConfirmationValueRs)")
                            .font(HomEaseFont.ui(12.5, weight: .bold))
                            .foregroundStyle(HomEaseColors.mossJade)
                        Text(Strings.copy(en: "Agreed booking values only; in-app cash settlement is not tracked.", ur: "صرف طے شدہ رقم؛ ایپ میں نقد ادائیگی کی تصدیق شامل نہیں۔", viewModel.language))
                            .font(HomEaseFont.ui(11, weight: .medium))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func providerConfirmationSection(_ conf: ConciergeConfirmationCard) -> some View {
        ConciergeCard(borderColor: HomEaseColors.pine) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(conf.title).font(HomEaseFont.ui(15, weight: .bold))
                    Spacer()
                    if let amt = conf.primaryAmountRs {
                        Text("Rs \(amt)").font(HomEaseFont.ui(15, weight: .extrabold)).foregroundStyle(HomEaseColors.pine)
                    }
                }
                ForEach(conf.summaryLines, id: \.self) { line in
                    Text(line).font(HomEaseFont.ui(13, weight: .medium)).foregroundStyle(HomEaseColors.quiet)
                }
                PrimaryCTAButton(
                    title: Strings.copy(en: "Confirm & Proceed", ur: "تصدیق کریں", viewModel.language),
                    language: viewModel.language,
                    isLoading: viewModel.isProviderCopilotConfirming,
                    isDisabled: !viewModel.providerCopilotActionsEnabled
                ) {
                    viewModel.confirmProviderCopilotAction(conf)
                }
                .accessibilityIdentifier("provider_copilot_confirm_btn")
            }
        }
    }
}
