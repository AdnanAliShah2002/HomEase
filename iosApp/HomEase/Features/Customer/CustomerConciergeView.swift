import SwiftUI

struct CustomerConciergeView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @ObservedObject var voice: HomEaseVoiceController
    @Environment(\.dismiss) private var dismiss

    @State private var inputText: String = ""
    @State private var reviewBeforeSending: Bool = false

    init(viewModel: HomEaseViewModel) {
        self.viewModel = viewModel
        self.voice = viewModel.voiceController
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                voiceOrbHeader
                Divider()

                if let activePolicy = viewModel.activeSmartBookingPolicy, activePolicy.status.lowercased() == "active" {
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(Strings.copy(en: "Smart Booking Active", ur: "سمارٹ بکنگ فعال", viewModel.language))
                                .font(HomEaseFont.ui(12.5, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                            let minTxt = activePolicy.minRating.map { String(format: " · ≥ %.1f★", $0) } ?? ""
                            Text("Auto-book ≤ Rs \(activePolicy.maxPriceRs)\(minTxt) · \(activePolicy.maxWaitMinutes)m")
                                .font(HomEaseFont.ui(11.5, weight: .medium))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        Spacer()
                        Button(Strings.copy(en: "Stop Auto-Book", ur: "بند کریں", viewModel.language)) {
                            viewModel.stopSmartBooking(jobId: activePolicy.jobId, policyId: activePolicy.id)
                        }
                        .font(HomEaseFont.ui(11.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.madderClay)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(HomEaseColors.madderClay, lineWidth: 1))
                        .accessibilityIdentifier("concierge_stop_smart_booking_btn")
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(HomEaseColors.pineSoft.opacity(0.6))
                    Divider()
                }

                ScrollViewReader { proxy in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            if viewModel.conciergeMessages.isEmpty && viewModel.conciergeStreamingText.isEmpty {
                                welcomeSuggestions
                            }

                            ForEach(viewModel.conciergeMessages) { msg in
                                messageRow(msg)
                                    .id(msg.id)
                            }

                            if !viewModel.conciergeStreamingText.isEmpty || viewModel.isConciergeBusy {
                                streamingBubble
                                    .id("streaming")
                            }

                            if let draft = viewModel.conciergeDraft,
                               let cat = draft.categoryId, !cat.isEmpty,
                               viewModel.conciergePendingConfirmation == nil {
                                draftCard(draft)
                                    .id("draft_card")
                            }

                            if let conf = viewModel.conciergePendingConfirmation, conf.status == "pending" {
                                confirmationCard(conf)
                                    .id("confirm_\(conf.id)")
                            }
                        }
                        .padding(16)
                    }
                    .onChange(of: viewModel.conciergeMessages.count) { _, _ in
                        if let last = viewModel.conciergeMessages.last {
                            withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                        }
                    }
                }

                if !voice.partialTranscript.isEmpty || !voice.editableTranscript.isEmpty {
                    transcriptEditorPanel
                }

                if let activeErr = voice.voiceError ?? viewModel.conciergeError {
                    HStack(spacing: 8) {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .foregroundStyle(HomEaseColors.madderClay)
                        Text(activeErr)
                            .font(HomEaseFont.ui(12.5, weight: .semibold))
                            .foregroundStyle(HomEaseColors.madderClay)
                        Spacer()
                        Button(Strings.copy(en: "Manual", ur: "دستی بکنگ", viewModel.language)) {
                            dismiss()
                            viewModel.openRequestFlow(categoryId: viewModel.conciergeDraft?.categoryId)
                        }
                        .font(HomEaseFont.ui(12.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                    }
                    .padding(12)
                    .background(HomEaseColors.madderClayContainer)
                }

                Divider()
                HStack(spacing: 8) {
                    TextField(
                        Strings.copy(en: "Type or tap Speak above…", ur: "ٹائپ کریں یا مائیک استعمال کریں…", viewModel.language),
                        text: $inputText,
                        axis: .vertical
                    )
                    .lineLimit(1...4)
                    .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                    .padding(11)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .accessibilityIdentifier("concierge_chat_input")

                    let canSend = inputText.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 &&
                        !viewModel.isConciergeBusy && !viewModel.isConciergeConfirming

                    if canSend || viewModel.isConciergeBusy {
                        Button {
                            let text = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard text.count >= 2 else { return }
                            inputText = ""
                            viewModel.sendConciergeMessage(text)
                        } label: {
                            Group {
                                if viewModel.isConciergeBusy {
                                    ProgressView().tint(.white)
                                } else {
                                    Image(systemName: "arrow.up")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(.white)
                                }
                            }
                            .frame(width: 42, height: 42)
                            .background(canSend ? HomEaseColors.pine : HomEaseColors.stone)
                            .clipShape(Circle())
                        }
                        .disabled(!canSend)
                        .accessibilityIdentifier("concierge_chat_send")
                    } else {
                        Button {
                            if voice.state == .listening {
                                voice.stopListening()
                            } else {
                                voice.startListening(autoSendFinal: !reviewBeforeSending)
                            }
                        } label: {
                            Image(systemName: voice.state == .listening ? "stop.fill" : "mic.fill")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(.white)
                                .frame(width: 42, height: 42)
                                .background(voice.state == .listening ? HomEaseColors.madderClay : HomEaseColors.pine)
                                .clipShape(Circle())
                        }
                        .accessibilityIdentifier("concierge_mic_dock_btn")
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(HomEaseColors.paper)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(viewModel.conciergeStatusText ?? voiceStateSubtitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) {
                        viewModel.closeConcierge()
                    }
                    .foregroundStyle(HomEaseColors.pine)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    HStack(spacing: 12) {
                        Button {
                            voice.toggleMute()
                        } label: {
                            Image(systemName: voice.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                                .foregroundStyle(voice.isMuted ? HomEaseColors.madderClay : HomEaseColors.pine)
                        }
                        .accessibilityIdentifier("voice_mute_btn")

                        Button {
                            viewModel.resetConciergeConversation()
                        } label: {
                            Image(systemName: "arrow.counterclockwise")
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        .disabled(viewModel.isConciergeBusy)
                    }
                }
            }
            .onDisappear {
                voice.stopAll()
            }
        }
    }

    private var voiceOrbHeader: some View {
        VStack(spacing: 8) {
            HStack(spacing: 12) {
                Button {
                    HomEaseHaptics.impact(.light)
                    switch voice.state {
                    case .listening:
                        voice.stopListening()
                    case .speaking:
                        voice.interruptPlayback()
                        voice.startListening(autoSendFinal: !reviewBeforeSending)
                    default:
                        voice.startListening(autoSendFinal: !reviewBeforeSending)
                    }
                } label: {
                    ZStack {
                        Circle()
                            .fill(orbGradient)
                            .frame(width: 52, height: 52)
                            .scaleEffect(orbScale)
                            .animation(.easeOut(duration: 0.14), value: voice.rmsLevel)
                        Image(systemName: orbIcon)
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(.white)
                    }
                }
                .accessibilityIdentifier("voice_orb_btn")

                VStack(alignment: .leading, spacing: 2) {
                    Text(voiceHeadline)
                        .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Text(capabilityCaption)
                        .font(HomEaseFont.ui(11, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                        .lineLimit(1)
                    if voice.latency.lastTranscriptionMs != nil || voice.latency.lastLlmResponseMs != nil {
                        let metrics = [
                            voice.latency.lastTranscriptionMs.map { "STT \($0)ms" },
                            voice.latency.lastLlmResponseMs.map { "AI \($0)ms" },
                            voice.latency.lastTtsStartMs.map { "TTS \($0)ms" }
                        ].compactMap { $0 }.joined(separator: " · ")
                        Text(metrics)
                            .font(HomEaseFont.ui(10.5, weight: .semibold))
                            .foregroundStyle(HomEaseColors.pine)
                    }
                }

                Spacer()

                if voice.state == .speaking {
                    Button(Strings.copy(en: "Stop", ur: "روکیں", viewModel.language)) {
                        voice.interruptPlayback()
                    }
                    .font(HomEaseFont.ui(12, weight: .bold))
                    .foregroundStyle(HomEaseColors.madderClay)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(HomEaseColors.madderClayContainer)
                    .clipShape(Capsule())
                    .accessibilityIdentifier("voice_interrupt_btn")
                } else {
                    Button(voice.state == .listening
                           ? Strings.copy(en: "Done", ur: "بند کریں", viewModel.language)
                           : Strings.copy(en: "Speak", ur: "بولیں", viewModel.language)) {
                        if voice.state == .listening {
                            voice.stopListening()
                        } else {
                            voice.startListening(autoSendFinal: !reviewBeforeSending)
                        }
                    }
                    .font(HomEaseFont.ui(12.5, weight: .bold))
                    .foregroundStyle(voice.state == .listening ? .white : HomEaseColors.pine)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(voice.state == .listening ? HomEaseColors.madderClay : HomEaseColors.pineSoft)
                    .clipShape(Capsule())
                    .accessibilityIdentifier("voice_listen_toggle_btn")
                }
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(VoiceLanguageMode.allCases) { mode in
                        let selected = voice.languageMode == mode
                        Button(mode.label(viewModel.language)) {
                            voice.languageMode = mode
                        }
                        .font(HomEaseFont.ui(11, weight: .bold))
                        .foregroundStyle(selected ? HomEaseColors.pine : HomEaseColors.quiet)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(selected ? HomEaseColors.pineSoft : HomEaseColors.paper)
                        .overlay(Capsule().stroke(selected ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(Capsule())
                    }

                    Button(Strings.copy(en: "Continuous", ur: "مسلسل", viewModel.language)) {
                        voice.toggleContinuousMode()
                    }
                    .font(HomEaseFont.ui(11, weight: .bold))
                    .foregroundStyle(voice.continuousMode ? HomEaseColors.ink : HomEaseColors.quiet)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(voice.continuousMode ? HomEaseColors.peachSoft : HomEaseColors.paper)
                    .overlay(Capsule().stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(Capsule())
                    .accessibilityIdentifier("voice_continuous_chip")

                    Button(Strings.copy(en: "Review", ur: "ترمیم", viewModel.language)) {
                        reviewBeforeSending.toggle()
                    }
                    .font(HomEaseFont.ui(11, weight: .bold))
                    .foregroundStyle(reviewBeforeSending ? HomEaseColors.pine : HomEaseColors.quiet)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(reviewBeforeSending ? HomEaseColors.pineSoft : HomEaseColors.paper)
                    .overlay(Capsule().stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(Capsule())
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(HomEaseColors.card)
    }

    private var transcriptEditorPanel: some View {
        VStack(alignment: .leading, spacing: 6) {
            if !voice.partialTranscript.isEmpty && voice.state == .listening {
                HStack(spacing: 6) {
                    Image(systemName: "waveform")
                        .foregroundStyle(HomEaseColors.pine)
                    Text(voice.partialTranscript)
                        .font(HomEaseFont.ui(13.5, weight: .medium))
                        .foregroundStyle(HomEaseColors.ink)
                }
            } else if !voice.editableTranscript.isEmpty {
                TextField(Strings.copy(en: "Edit spoken request…", ur: "بولی گئی بات درست کریں…", viewModel.language), text: $voice.editableTranscript)
                    .font(HomEaseFont.ui(13.5, weight: .medium))
                    .textFieldStyle(.roundedBorder)
                HStack {
                    Spacer()
                    Button(Strings.copy(en: "Discard", ur: "ختم کریں", viewModel.language)) {
                        voice.editableTranscript = ""
                    }
                    .font(HomEaseFont.ui(12.5, weight: .semibold))
                    .foregroundStyle(HomEaseColors.quiet)
                    Button(Strings.copy(en: "Send", ur: "بھیجیں", viewModel.language)) {
                        voice.submitEditedTranscript()
                    }
                    .font(HomEaseFont.ui(12.5, weight: .bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 6)
                    .background(HomEaseColors.pine)
                    .clipShape(Capsule())
                }
            }
        }
        .padding(12)
        .background(HomEaseColors.tint)
    }

    private var orbGradient: LinearGradient {
        switch voice.state {
        case .listening:
            return LinearGradient(colors: [HomEaseColors.peach, HomEaseColors.pine], startPoint: .topLeading, endPoint: .bottomTrailing)
        case .speaking:
            return LinearGradient(colors: [HomEaseColors.pine, Color(red: 0.18, green: 0.45, blue: 0.37)], startPoint: .topLeading, endPoint: .bottomTrailing)
        case .awaitingConfirmation:
            return LinearGradient(colors: [HomEaseColors.cedarAmber, HomEaseColors.pine], startPoint: .topLeading, endPoint: .bottomTrailing)
        case .interrupted, .errorRecovery:
            return LinearGradient(colors: [HomEaseColors.madderClay, HomEaseColors.ink], startPoint: .topLeading, endPoint: .bottomTrailing)
        default:
            return LinearGradient(colors: [HomEaseColors.pine, HomEaseColors.pineDark], startPoint: .topLeading, endPoint: .bottomTrailing)
        }
    }

    private var orbScale: CGFloat {
        switch voice.state {
        case .listening: return 1.0 + (voice.rmsLevel * 0.22)
        case .speaking, .understanding, .preparingAction: return 1.07
        default: return 1.0
        }
    }

    private var orbIcon: String {
        switch voice.state {
        case .listening: return "waveform"
        case .speaking: return "speaker.wave.2.fill"
        case .errorRecovery: return "mic.slash.fill"
        default: return "mic.fill"
        }
    }

    private var voiceStateSubtitle: String {
        let ur = viewModel.language == .urdu
        switch voice.state {
        case .idle: return ur ? "ہوم ایز وائس کنسیئرج" : "HomEase Voice Concierge"
        case .listening: return ur ? "سن رہا ہے…" : "Listening (foreground)"
        case .transcribing: return ur ? "تحریر چیک کریں" : "Review transcript"
        case .understanding: return ur ? "سمجھ رہا ہے…" : "Understanding…"
        case .preparingAction: return ur ? "منصوبہ تیار ہو رہا ہے…" : "Preparing action…"
        case .speaking: return ur ? "جواب سنا رہا ہے…" : "Speaking response…"
        case .awaitingConfirmation: return ur ? "تصدیق کا انتظار" : "Awaiting confirmation"
        case .interrupted: return ur ? "آواز روک دی گئی" : "Session interrupted"
        case .errorRecovery: return ur ? "ٹیکسٹ موڈ دستیاب" : "Text fallback ready"
        }
    }

    private var voiceHeadline: String {
        let ur = viewModel.language == .urdu
        switch voice.state {
        case .idle: return ur ? "بولنے کے لیے مائیک دبائیں" : "Tap the orb to talk"
        case .listening: return ur ? "میں سن رہا ہوں…" : "Listening now…"
        case .transcribing: return ur ? "متن چیک کریں" : "Review spoken text"
        case .understanding: return ur ? "تجزیہ جاری ہے…" : "Understanding…"
        case .preparingAction: return ur ? "کارروائی تیار ہو رہی ہے…" : "Preparing action…"
        case .speaking: return ur ? "بول رہا ہے…" : "Speaking…"
        case .awaitingConfirmation: return ur ? "تصدیق یا ترمیم کریں" : "Confirm details below"
        case .interrupted: return ur ? "آواز روک دی گئی" : "Interrupted"
        case .errorRecovery: return ur ? "ٹیکسٹ یا دستی بکنگ" : "Continue in text or manual"
        }
    }

    private var capabilityCaption: String {
        var parts = [voice.capabilities.activeRecognitionLocale]
        if voice.capabilities.requiresNetworkDisclosure {
            parts.append("Network speech")
        }
        if voice.languageMode == .urduPK && !voice.capabilities.urduTtsSupported {
            parts.append("Urdu voice unavailable")
        }
        return parts.joined(separator: " · ")
    }

    private var welcomeSuggestions: some View {
        let samples = viewModel.language == .urdu
            ? [
                "میرا اے سی ٹھنڈا نہیں کر رہا، کل شام کاریگر بھیج دیں",
                "میری موجودہ بکنگز دکھائیں",
                "کچن کا نل لیک ہو رہا ہے، بجٹ 1500 ہے"
            ]
            : [
                "Mera AC cooling nahi kar raha, kal shaam technician bhej dein",
                "Show my current bookings and offers",
                "Find an electrician near me tomorrow evening"
            ]
        return VStack(alignment: .leading, spacing: 8) {
            Text(Strings.copy(en: "Speak or type about repairs, quotes, offers, or live tracking", ur: "بولیں یا لکھیں — مرمت، آفرز یا بکنگ کے بارے میں پوچھیں", viewModel.language))
                .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            ForEach(samples, id: \.self) { s in
                Button {
                    viewModel.sendConciergeMessage(s)
                } label: {
                    Text(s)
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
        }
    }

    @ViewBuilder
    private func messageRow(_ msg: ConciergeMessage) -> some View {
        let isUser = msg.role == "user"
        let ur = viewModel.language == .urdu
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
                    ForEach(cards.bookings.prefix(4)) { b in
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
                                    .foregroundStyle(HomEaseColors.pine)
                                }
                            }
                        }
                    }
                }

                if !cards.offers.isEmpty {
                    ForEach(cards.offers.prefix(4)) { o in
                        ConciergeCard(borderColor: o.isRecommended ? HomEaseColors.pine : HomEaseColors.hairline) {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    HStack(spacing: 6) {
                                        Text(o.providerName).font(HomEaseFont.ui(13.5, weight: .bold))
                                        if o.isRecommended {
                                            Text(ur ? "تجویز کردہ" : "Recommended")
                                                .font(HomEaseFont.ui(10.5, weight: .bold))
                                                .foregroundStyle(HomEaseColors.pine)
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
                                .foregroundStyle(HomEaseColors.pine)
                            }
                        }
                    }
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
                        .foregroundStyle(HomEaseColors.pine)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.pine.opacity(0.4), lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
            }
        }
    }

    private var streamingBubble: some View {
        HStack {
            HStack(spacing: 8) {
                if viewModel.conciergeStreamingText.isEmpty {
                    ProgressView().tint(HomEaseColors.pine)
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

    private func draftCard(_ draft: ConciergeDraftPlan) -> some View {
        ConciergeCard(borderColor: HomEaseColors.pine.opacity(0.4)) {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(Strings.copy(en: "Prepared Service Plan", ur: "تیار سروس منصوبہ", viewModel.language))
                        .font(HomEaseFont.ui(12.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                    Spacer()
                    Button(Strings.copy(en: "Edit / Address", ur: "ترمیم / پتہ", viewModel.language)) {
                        dismiss()
                        viewModel.openConciergeDraftInVisitPlan(draft)
                    }
                    .font(HomEaseFont.ui(12, weight: .bold))
                    .foregroundStyle(HomEaseColors.pine)
                }
                Text(draft.specificProblem ?? draft.categoryTitle ?? "Service Request")
                    .font(HomEaseFont.ui(14.5, weight: .semibold))
                let meta = [
                    draft.categoryTitle,
                    draft.preferredScheduleLabel,
                    draft.explicitBudgetRs.map { "Max Rs \($0)" },
                    draft.bookingType?.replacingOccurrences(of: "_", with: " ")
                ].compactMap { $0 }.joined(separator: " · ")
                if !meta.isEmpty {
                    Text(meta)
                        .font(HomEaseFont.ui(12, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                }
                if let safety = draft.safetyNotice, !safety.isEmpty {
                    Text(safety)
                        .font(HomEaseFont.ui(12, weight: .semibold))
                        .padding(8)
                        .background(HomEaseColors.cedarAmberContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
        }
    }

    private func confirmationCard(_ card: ConciergeConfirmationCard) -> some View {
        ConciergeCard(borderColor: HomEaseColors.pine) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Image(systemName: "checkmark.shield.fill")
                        .foregroundStyle(HomEaseColors.pine)
                    Text(card.title)
                        .font(HomEaseFont.ui(15, weight: .bold))
                    Spacer()
                    if let amt = card.primaryAmountRs {
                        Text("Rs \(amt)")
                            .font(HomEaseFont.ui(15.5, weight: .extrabold))
                            .foregroundStyle(HomEaseColors.pine)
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
