import Foundation

struct GeminiLiveMarketplaceUpdate {
    let conversationId: String?
    let draft: ConciergeDraftPlan?
    let pendingConfirmation: ConciergeConfirmationCard?
    let requiresAddressModal: Bool
    let addressModalMode: String?
    let staleConfirmationsInvalidated: Bool
    let offers: [ConciergeOfferSnapshot]?
    let bookings: [ConciergeBookingSnapshot]?
    let aiEnabled: Bool?
    let actionsEnabled: Bool?
    let smartBookingEnabled: Bool?
}

struct GeminiLiveProviderOnboardingUpdate {
    let conversationId: String?
    let draft: ProviderOnboardingDraft?
    let missingFields: [String]
    let requestedDocumentTarget: String?
    let requestedDocumentSourceHint: String?
    let requestLocationPin: Bool
}

/// Bidirectional streaming Gemini Live (`gemini-live-1`) WebSocket client for iOS.
/// Mints short-lived ephemeral tokens via `gemini-live-session`, streams 16kHz PCM audio in
/// and 24kHz PCM audio out, handles instant barge-in interruption, and routes marketplace tools
/// deterministically through Supabase.
@MainActor
final class GeminiLiveClient: ObservableObject {
    @Published private(set) var state: VoiceInteractionState = .idle
    @Published private(set) var isSessionConnected: Bool = false
    @Published private(set) var liveUserTranscript: String = ""
    @Published private(set) var liveAssistantTranscript: String = ""
    @Published private(set) var rmsLevel: CGFloat = 0
    @Published private(set) var isMuted: Bool = false
    @Published private(set) var liveError: String?
    @Published private(set) var fallbackModeActive: Bool = false

    var isAgoraCallActive: () -> Bool = { false }
    var isAppForeground: () -> Bool = { true }
    var onboardingStateProvider: (() -> [String: Any])?
    var onMarketplaceUpdated: ((GeminiLiveMarketplaceUpdate) -> Void)?
    var onProviderOnboardingUpdated: ((GeminiLiveProviderOnboardingUpdate) -> Void)?
    var onTurnCommitted: ((String, String) -> Void)?
    var onFallbackRequested: ((String) -> Void)?

    private let conciergeService: HomEaseConciergeService
    private let baseURL = HomEaseConfig.supabaseURL
    private let anonKey = HomEaseConfig.supabaseAnonKey
    private let session: URLSession
    private let audioEngine = GeminiLiveAudioEngine()

    private var webSocketTask: URLSessionWebSocketTask?
    private var receiveTask: Task<Void, Never>?
    private var connectTask: Task<Void, Never>?
    private var expiryTask: Task<Void, Never>?

    private var activeConversationId: String?
    private var activeAuthTokenProvider: (() -> String?)?
    private var latestCityArea: String?
    private var latestFullAddress: String?
    private var latestLat: Double?
    private var latestLng: Double?
    private var latestLanguage: String = "en"
    private var activeAssistantRole: String = "customer"
    private var setupRequired = false
    private var liveSetupJSON: [String: Any]?
    private var hasPendingConfirmation = false
    private var isPlayingOutput = false

    init(conciergeService: HomEaseConciergeService = .shared) {
        self.conciergeService = conciergeService
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 18
        self.session = URLSession(configuration: cfg)

        audioEngine.onCapturedPcm16k = { [weak self] data, rms in
            Task { @MainActor [weak self] in
                guard let self, self.isSessionConnected, !self.isMuted else { return }
                if !self.isPlayingOutput {
                    self.rmsLevel = rms
                }
                self.sendAudioChunk(data)
            }
        }
        audioEngine.onOutputRmsChanged = { [weak self] outRms, playing in
            guard let self else { return }
            self.isPlayingOutput = playing
            if playing {
                self.rmsLevel = outRms
                if self.isSessionConnected && !self.isMuted {
                    self.state = .speaking
                }
            } else if self.isSessionConnected {
                self.rmsLevel = 0
                if self.state == .speaking {
                    self.state = self.isMuted ? .idle : .listening
                }
            }
        }
        audioEngine.onAudioInterrupted = { [weak self] reason in
            Task { @MainActor [weak self] in
                self?.interruptOrPause(reason)
            }
        }
    }

    func startSession(
        conversationId: String?,
        cityArea: String?,
        fullAddress: String?,
        lat: Double?,
        lng: Double?,
        language: String,
        authTokenProvider: @escaping () -> String?
    ) {
        if isAgoraCallActive() || !isAppForeground() {
            state = .interrupted
            liveError = "Finish your active call before starting Live Concierge."
            return
        }

        stopSession(keepError: false)
        activeAssistantRole = "customer"
        activeAuthTokenProvider = authTokenProvider
        activeConversationId = conversationId
        latestCityArea = cityArea
        latestFullAddress = fullAddress
        latestLat = lat
        latestLng = lng
        latestLanguage = language
        fallbackModeActive = false
        liveError = nil
        liveUserTranscript = ""
        liveAssistantTranscript = ""
        state = .understanding

        connectTask = Task { [weak self] in
            guard let self else { return }
            let granted = await self.audioEngine.requestMicrophonePermission()
            guard granted else {
                self.triggerFallback("Microphone access is required for live voice conversation.")
                return
            }

            guard let jwt = self.activeAuthTokenProvider?()?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !jwt.isEmpty, jwt != self.anonKey else {
                self.triggerFallback("Please sign in with WhatsApp to start Live Concierge.")
                return
            }

            var reqBody: [String: Any] = [
                "mode": "create_session",
                "language": language
            ]
            if let conversationId, !conversationId.isEmpty { reqBody["conversation_id"] = conversationId }
            if let cityArea, !cityArea.isEmpty { reqBody["city_area"] = cityArea }
            if let fullAddress, !fullAddress.isEmpty { reqBody["full_address"] = fullAddress }
            if let lat, !lat.isNaN { reqBody["lat"] = lat }
            if let lng, !lng.isNaN { reqBody["lng"] = lng }

            guard let (code, json) = await self.postEdgeJSON(jwt: jwt, body: reqBody),
                  (200...299).contains(code),
                  json["success"] as? Bool == true,
                  let wsUrlStr = json["ws_url"] as? String,
                  let wsUrl = URL(string: wsUrlStr) else {
                let err = "Live voice unavailable right now. Switched smoothly to text concierge."
                self.triggerFallback(err)
                return
            }

            let convObj = json["conversation"] as? [String: Any]
            let resolvedConvId = (convObj?["id"] as? String)?.isEmpty == false ? convObj?["id"] as? String : self.activeConversationId
            self.activeConversationId = resolvedConvId
            self.setupRequired = json["setup_required"] as? Bool ?? false
            self.liveSetupJSON = json["live_setup"] as? [String: Any]

            let initialDraft = (json["draft"] as? [String: Any]).flatMap { self.conciergeService.parseDraft($0) }
            let initialConfirm = (json["pending_confirmation"] as? [String: Any]).map { self.conciergeService.parseConfirmation($0) }
            self.hasPendingConfirmation = initialConfirm != nil
            let initialBookings = (json["bookings"] as? [[String: Any]]).map { self.conciergeService.parseLiveBookings($0) }

            self.onMarketplaceUpdated?(
                GeminiLiveMarketplaceUpdate(
                    conversationId: resolvedConvId,
                    draft: initialDraft,
                    pendingConfirmation: initialConfirm,
                    requiresAddressModal: false,
                    addressModalMode: nil,
                    staleConfirmationsInvalidated: false,
                    offers: nil,
                    bookings: initialBookings,
                    aiEnabled: json["ai_enabled"] as? Bool,
                    actionsEnabled: json["actions_enabled"] as? Bool,
                    smartBookingEnabled: json["smart_booking_enabled"] as? Bool
                )
            )

            self.openWebSocket(url: wsUrl)
        }
    }

    func startProviderOnboardingSession(
        conversationId: String?,
        seedDraft: [String: Any],
        isResubmission: Bool,
        rejectionReason: String?,
        language: String,
        authTokenProvider: @escaping () -> String?
    ) {
        if isAgoraCallActive() || !isAppForeground() {
            state = .interrupted
            liveError = "Finish your active call before starting voice onboarding."
            return
        }

        stopSession(keepError: false)
        activeAssistantRole = "provider_onboarding"
        activeAuthTokenProvider = authTokenProvider
        activeConversationId = conversationId
        latestLanguage = language
        fallbackModeActive = false
        liveError = nil
        liveUserTranscript = ""
        liveAssistantTranscript = ""
        state = .understanding

        connectTask = Task { [weak self] in
            guard let self else { return }
            let granted = await self.audioEngine.requestMicrophonePermission()
            guard granted else {
                self.triggerFallback("Microphone permission is needed for voice onboarding. You can continue filling the cards below.")
                return
            }

            guard let jwt = self.activeAuthTokenProvider?()?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !jwt.isEmpty, jwt != self.anonKey else {
                self.triggerFallback("Please sign in with WhatsApp to start voice onboarding.")
                return
            }

            var reqBody: [String: Any] = [
                "mode": "create_session",
                "assistant_role": "provider_onboarding",
                "language": language,
                "onboarding_draft": seedDraft,
                "is_resubmission": isResubmission
            ]
            if let conversationId, !conversationId.isEmpty { reqBody["conversation_id"] = conversationId }
            if let rejectionReason, !rejectionReason.isEmpty { reqBody["rejection_reason"] = rejectionReason }

            guard let (code, json) = await self.postEdgeJSON(jwt: jwt, body: reqBody),
                  (200...299).contains(code),
                  json["success"] as? Bool == true,
                  let wsUrlStr = json["ws_url"] as? String,
                  let wsUrl = URL(string: wsUrlStr) else {
                self.triggerFallback("Voice onboarding unavailable right now. Continue using the step-by-step form below.")
                return
            }

            let convObj = json["conversation"] as? [String: Any]
            let resolvedConvId = (convObj?["id"] as? String)?.isEmpty == false ? convObj?["id"] as? String : self.activeConversationId
            self.activeConversationId = resolvedConvId
            self.setupRequired = json["setup_required"] as? Bool ?? false
            self.liveSetupJSON = json["live_setup"] as? [String: Any]

            let parsedDraft = (json["onboarding_draft"] as? [String: Any]).map { ProviderOnboardingDraft.fromDictionary($0) }
            let missing = json["missing_fields"] as? [String] ?? []
            self.onProviderOnboardingUpdated?(
                GeminiLiveProviderOnboardingUpdate(
                    conversationId: resolvedConvId,
                    draft: parsedDraft,
                    missingFields: missing,
                    requestedDocumentTarget: nil,
                    requestedDocumentSourceHint: nil,
                    requestLocationPin: false
                )
            )
            self.openWebSocket(url: wsUrl)
        }
    }

    func syncOnboardingState(
        draft: [String: Any],
        archive: Bool = false,
        authToken: String?
    ) async {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey else { return }
        var body: [String: Any] = [
            "mode": "sync_onboarding_state",
            "assistant_role": "provider_onboarding",
            "onboarding_draft": draft,
            "archive": archive
        ]
        if let cid = activeConversationId, !cid.isEmpty { body["conversation_id"] = cid }
        if let (code, json) = await postEdgeJSON(jwt: jwt, body: body),
           (200...299).contains(code),
           let cid = json["conversation_id"] as? String, !cid.isEmpty {
            activeConversationId = cid
        }
    }

    private func openWebSocket(url: URL) {
        let ws = session.webSocketTask(with: url)
        webSocketTask = ws
        ws.resume()

        receiveTask = Task { [weak self] in
            guard let self else { return }
            if self.setupRequired, let setupPayload = self.liveSetupJSON {
                if let frame = Self.jsonString(["setup": setupPayload]) {
                    try? await ws.send(.string(frame))
                }
            } else {
                self.startHardwareAudioOrFallback()
            }

            while !Task.isCancelled {
                do {
                    let msg = try await ws.receive()
                    switch msg {
                    case .string(let txt):
                        self.handleServerJSON(raw: txt)
                    case .data(let data):
                        if let txt = String(data: data, encoding: .utf8) {
                            self.handleServerJSON(raw: txt)
                        }
                    @unknown default:
                        break
                    }
                } catch {
                    let wasConnected = self.isSessionConnected
                    self.cleanupSocketAndAudio()
                    if !Task.isCancelled {
                        if !wasConnected {
                            self.triggerFallback("Live voice could not connect. Switched cleanly to text concierge.")
                        } else {
                            self.state = .errorRecovery
                            self.liveError = "Voice connection interrupted. Tap orb to reconnect or use text."
                        }
                    }
                    break
                }
            }
        }

        expiryTask?.cancel()
        expiryTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 270_000_000_000)
            guard let self, !Task.isCancelled, self.isSessionConnected else { return }
            self.liveError = "Voice session limit reached. Tap orb to start a fresh session."
            self.stopSession(keepError: true)
        }
    }

    private func startHardwareAudioOrFallback() {
        if !audioEngine.start() {
            triggerFallback("Microphone could not initialize. Continue typing below.")
            webSocketTask?.cancel(with: .normalClosure, reason: nil)
            return
        }
        audioEngine.setSpeakerMuted(isMuted)
        audioEngine.setMicPaused(isMuted)
        isSessionConnected = true
        state = isMuted ? .idle : .listening
    }

    private func handleServerJSON(raw: String) {
        guard let data = raw.data(using: .utf8),
              let msg = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }

        if msg["setupComplete"] != nil {
            startHardwareAudioOrFallback()
            return
        }

        if let err = msg["error"] as? [String: Any] {
            let reason = (err["message"] as? String) ?? "Live voice temporarily unavailable."
            cleanupSocketAndAudio()
            triggerFallback(reason)
            return
        }

        if let tc = msg["toolCall"] as? [String: Any],
           let calls = tc["functionCalls"] as? [[String: Any]], !calls.isEmpty {
            state = .preparingAction
            executeToolCalls(calls)
        }

        if let sc = msg["serverContent"] as? [String: Any] {
            if sc["interrupted"] as? Bool == true {
                audioEngine.interruptPlayback()
                liveAssistantTranscript = ""
                if isSessionConnected && !isMuted {
                    state = .listening
                }
                return
            }

            if let inT = sc["inputTranscription"] as? [String: Any],
               let chunk = inT["text"] as? String, !chunk.isEmpty {
                let next = (liveUserTranscript + chunk).trimmingCharacters(in: .whitespacesAndNewlines)
                liveUserTranscript = sanitizeLiveText(next)
                if !isPlayingOutput { state = .listening }
            }

            if let outT = sc["outputTranscription"] as? [String: Any],
               let chunk = outT["text"] as? String, !chunk.isEmpty {
                let next = (liveAssistantTranscript + chunk).trimmingCharacters(in: .whitespacesAndNewlines)
                liveAssistantTranscript = sanitizeLiveText(next)
            }

            if let modelTurn = sc["modelTurn"] as? [String: Any],
               let parts = modelTurn["parts"] as? [[String: Any]] {
                for p in parts {
                    if let inline = p["inlineData"] as? [String: Any],
                       let mime = inline["mimeType"] as? String,
                       mime.hasPrefix("audio/pcm"),
                       let b64 = inline["data"] as? String,
                       let pcm = Data(base64Encoded: b64), !pcm.isEmpty {
                        audioEngine.enqueueOutputPcm24k(pcm)
                    } else if let txt = p["text"] as? String, !txt.isEmpty, liveAssistantTranscript.isEmpty {
                        liveAssistantTranscript = sanitizeLiveText(txt)
                    }
                }
            }

            if sc["turnComplete"] as? Bool == true {
                let u = sanitizeLiveText(liveUserTranscript.trimmingCharacters(in: .whitespacesAndNewlines))
                let a = sanitizeLiveText(liveAssistantTranscript.trimmingCharacters(in: .whitespacesAndNewlines))
                if !u.isEmpty || !a.isEmpty {
                    liveUserTranscript = ""
                    liveAssistantTranscript = ""
                    onTurnCommitted?(u, a)
                    persistTurnAsync(userText: u, assistantText: a)
                }
                if isSessionConnected {
                    if hasPendingConfirmation {
                        state = .awaitingConfirmation
                    } else {
                        state = isMuted ? .idle : .listening
                    }
                }
            }
        }
    }

    private func executeToolCalls(_ calls: [[String: Any]]) {
        Task { [weak self] in
            guard let self else { return }
            let jwt = self.activeAuthTokenProvider?()?.trimmingCharacters(in: .whitespacesAndNewlines)
            var responses: [[String: Any]] = []

            for call in calls {
                let callId = (call["id"] as? String) ?? UUID().uuidString
                let toolName = (call["name"] as? String) ?? ""
                let args = call["args"] as? [String: Any] ?? [:]

                var responsePayload: [String: Any] = ["error": "Authentication expired."]
                if let jwt, !jwt.isEmpty, jwt != self.anonKey, !toolName.isEmpty {
                    var body: [String: Any] = [
                        "mode": "execute_tool",
                        "assistant_role": self.activeAssistantRole,
                        "tool_name": toolName,
                        "arguments": args,
                        "language": self.latestLanguage
                    ]
                    if let cid = self.activeConversationId, !cid.isEmpty { body["conversation_id"] = cid }
                    if self.activeAssistantRole == "provider_onboarding" {
                        if let st = self.onboardingStateProvider?() {
                            body["onboarding_state"] = st
                        }
                    } else {
                        if let c = self.latestCityArea, !c.isEmpty { body["city_area"] = c }
                        if let f = self.latestFullAddress, !f.isEmpty { body["full_address"] = f }
                        if let lat = self.latestLat, !lat.isNaN { body["lat"] = lat }
                        if let lng = self.latestLng, !lng.isNaN { body["lng"] = lng }
                    }

                    if let (code, json) = await self.postEdgeJSON(jwt: jwt, body: body),
                       (200...299).contains(code),
                       json["success"] as? Bool == true {
                        responsePayload = (json["tool_response"] as? [String: Any]) ?? ["ok": true]
                        let cid = (json["conversation_id"] as? String)?.isEmpty == false ? json["conversation_id"] as? String : self.activeConversationId
                        self.activeConversationId = cid

                        if self.activeAssistantRole == "provider_onboarding" {
                            let onboardingDraft = (json["onboarding_draft"] as? [String: Any]).map { ProviderOnboardingDraft.fromDictionary($0) }
                            let missing = json["missing_fields"] as? [String] ?? []
                            let docTarget = json["requested_document_target"] as? String
                            let docHint = json["requested_document_source_hint"] as? String
                            let pinReq = json["request_location_pin"] as? Bool ?? false
                            self.onProviderOnboardingUpdated?(
                                GeminiLiveProviderOnboardingUpdate(
                                    conversationId: cid,
                                    draft: onboardingDraft,
                                    missingFields: missing,
                                    requestedDocumentTarget: docTarget,
                                    requestedDocumentSourceHint: docHint,
                                    requestLocationPin: pinReq
                                )
                            )
                        } else {
                            let draft = (json["draft"] as? [String: Any]).flatMap { self.conciergeService.parseDraft($0) }
                            if let draft {
                                self.syncActiveLocationFromDraft(draft)
                            }
                            let confirm = (json["pending_confirmation"] as? [String: Any]).map { self.conciergeService.parseConfirmation($0) }
                            self.hasPendingConfirmation = confirm != nil
                            let modalMode = (json["address_modal_mode"] as? String) ?? (responsePayload["address_modal_mode"] as? String)
                            let needsAddr = (json["requires_address_modal"] as? Bool == true) ||
                                ((responsePayload["missing"] as? String) == "full_address") ||
                                ((responsePayload["missing"] as? String) == "address_confirmation")
                            let staleInvalidated = (json["stale_confirmations_invalidated"] as? Bool == true) ||
                                (responsePayload["stale_confirmations_invalidated"] as? Bool == true)
                            let offers = (json["offers"] as? [[String: Any]]).map { self.conciergeService.parseLiveOffers($0) }
                            let bookings = (json["bookings"] as? [[String: Any]]).map { self.conciergeService.parseLiveBookings($0) }

                            self.onMarketplaceUpdated?(
                                GeminiLiveMarketplaceUpdate(
                                    conversationId: cid,
                                    draft: draft,
                                    pendingConfirmation: confirm,
                                    requiresAddressModal: needsAddr,
                                    addressModalMode: modalMode,
                                    staleConfirmationsInvalidated: staleInvalidated,
                                    offers: offers,
                                    bookings: bookings,
                                    aiEnabled: nil,
                                    actionsEnabled: nil,
                                    smartBookingEnabled: nil
                                )
                            )
                        }
                    } else {
                        responsePayload = ["error": "Unable to complete service lookup."]
                    }
                }

                responses.append([
                    "id": callId,
                    "name": toolName,
                    "response": ["output": responsePayload]
                ])
            }

            if let ws = self.webSocketTask,
               let frame = Self.jsonString(["toolResponse": ["functionResponses": responses]]) {
                try? await ws.send(.string(frame))
            }
        }
    }

    private func persistTurnAsync(userText: String, assistantText: String) {
        guard let convId = activeConversationId, !convId.isEmpty else { return }
        let safeUser = sanitizeLiveText(userText)
        let safeAssistant = sanitizeLiveText(assistantText)
        Task { [weak self] in
            guard let self,
                  let jwt = self.activeAuthTokenProvider?()?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !jwt.isEmpty, jwt != self.anonKey else { return }
            _ = await self.postEdgeJSON(
                jwt: jwt,
                body: [
                    "mode": "log_turn",
                    "assistant_role": self.activeAssistantRole,
                    "conversation_id": convId,
                    "user_text": safeUser,
                    "assistant_text": safeAssistant,
                    "turn_id": UUID().uuidString
                ]
            )
        }
    }

    private func syncActiveLocationFromDraft(_ draft: ConciergeDraftPlan) {
        if let f = draft.fullAddress, !f.isEmpty { latestFullAddress = f }
        if let c = draft.cityArea, !c.isEmpty { latestCityArea = c }
        latestLat = draft.lat
        latestLng = draft.lng
    }

    func saveDraftAddress(
        conversationId: String?,
        cityArea: String,
        fullAddress: String,
        lat: Double?,
        lng: Double?,
        confirmExisting: Bool = false,
        authToken: String?
    ) async -> (draft: ConciergeDraftPlan?, pendingConfirmation: ConciergeConfirmationCard?, staleInvalidated: Bool)? {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey else { return nil }
        var body: [String: Any] = [
            "mode": "set_draft_address",
            "confirm_existing": confirmExisting
        ]
        if !fullAddress.isEmpty { body["full_address"] = fullAddress }
        if let conversationId, !conversationId.isEmpty { body["conversation_id"] = conversationId }
        if !cityArea.isEmpty { body["city_area"] = cityArea }
        if let lat, !lat.isNaN { body["lat"] = lat }
        if let lng, !lng.isNaN { body["lng"] = lng }
        guard let (code, json) = await postEdgeJSON(jwt: jwt, body: body),
              (200...299).contains(code),
              json["success"] as? Bool == true else { return nil }
        if let cid = json["conversation_id"] as? String, !cid.isEmpty {
            activeConversationId = cid
        }
        let parsedDraft = (json["draft"] as? [String: Any]).flatMap { conciergeService.parseDraft($0) }
        if let parsedDraft {
            syncActiveLocationFromDraft(parsedDraft)
        }
        let pendingConf = (json["pending_confirmation"] as? [String: Any]).map { conciergeService.parseConfirmation($0) }
        self.hasPendingConfirmation = pendingConf != nil
        let invalidated = json["stale_confirmations_invalidated"] as? Bool ?? false
        return (parsedDraft, pendingConf, invalidated)
    }

    private func sendAudioChunk(_ pcmData: Data) {
        guard let ws = webSocketTask, isSessionConnected, !isMuted else { return }
        let chunk: [String: Any] = [
            "mimeType": "audio/pcm;rate=16000",
            "data": pcmData.base64EncodedString()
        ]
        guard let frame = Self.jsonString(["realtimeInput": ["mediaChunks": [chunk]]]) else { return }
        ws.send(.string(frame)) { _ in }
    }

    func sendLiveTextTurn(_ text: String) {
        let clean = sanitizeLiveText(text.trimmingCharacters(in: .whitespacesAndNewlines))
        guard let ws = webSocketTask, isSessionConnected, !clean.isEmpty else { return }
        audioEngine.interruptPlayback()
        liveUserTranscript = clean
        let turn: [String: Any] = [
            "role": "user",
            "parts": [["text": clean]]
        ]
        guard let frame = Self.jsonString([
            "clientContent": [
                "turns": [turn],
                "turnComplete": true
            ]
        ]) else { return }
        state = .understanding
        ws.send(.string(frame)) { _ in }
    }

    @discardableResult
    func toggleMute() -> Bool {
        isMuted.toggle()
        audioEngine.setMicPaused(isMuted)
        audioEngine.setSpeakerMuted(isMuted)
        if isSessionConnected {
            state = isMuted ? .idle : .listening
        }
        return isMuted
    }

    func interruptPlayback() {
        audioEngine.interruptPlayback()
        if isSessionConnected && !isMuted {
            state = .listening
        }
    }

    func interruptOrPause(_ reason: String) {
        stopSession(keepError: false)
        state = .interrupted
        liveError = reason
    }

    func stopSession(keepError: Bool = false) {
        connectTask?.cancel()
        connectTask = nil
        receiveTask?.cancel()
        receiveTask = nil
        expiryTask?.cancel()
        expiryTask = nil
        cleanupSocketAndAudio()
        state = .idle
        liveUserTranscript = ""
        liveAssistantTranscript = ""
        rmsLevel = 0
        if !keepError { liveError = nil }
    }

    private func cleanupSocketAndAudio() {
        isSessionConnected = false
        webSocketTask?.cancel(with: .normalClosure, reason: nil)
        webSocketTask = nil
        audioEngine.stopAll()
    }

    private func triggerFallback(_ reason: String) {
        fallbackModeActive = true
        liveError = reason
        state = .errorRecovery
        onFallbackRequested?(reason)
    }

    private func postEdgeJSON(jwt: String, body: [String: Any]) async -> (Int, [String: Any])? {
        guard let url = URL(string: "\(baseURL)/functions/v1/gemini-live-session") else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 18)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer \(jwt)", forHTTPHeaderField: "Authorization")
        req.httpBody = try? JSONSerialization.data(withJSONObject: body)
        do {
            let (data, resp) = try await session.data(for: req)
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 500
            let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
            return (code, json)
        } catch {
            return nil
        }
    }

    private static func jsonString(_ dict: [String: Any]) -> String? {
        guard let data = try? JSONSerialization.data(withJSONObject: dict) else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private func sanitizeLiveText(_ text: String) -> String {
        let normalized = Self.stripUnsupportedDevanagari(text)
        return activeAssistantRole == "provider_onboarding"
            ? Self.redactSensitiveOnboardingText(normalized)
            : normalized
    }

    nonisolated static func redactSensitiveOnboardingText(_ raw: String) -> String {
        guard !raw.isEmpty else { return "" }
        let patterns: [(String, String)] = [
            (#"(?i)(?<![A-Za-z0-9])PK\d{2}[A-Z0-9]{10,24}(?![A-Za-z0-9])"#, "[ACCOUNT_REDACTED]"),
            (#"(?<!\d)(?:19|20)\d{2}[-/](?:0?[1-9]|1[0-2])[-/](?:0?[1-9]|[12]\d|3[01])(?!\d)"#, "[DOB_REDACTED]"),
            (#"(?<!\d)(?:0?[1-9]|[12]\d|3[01])[-/](?:0?[1-9]|1[0-2])[-/](?:19|20)\d{2}(?!\d)"#, "[DOB_REDACTED]"),
            (#"(?i)(?<!\d)(?:0?[1-9]|[12]\d|3[01])\s+(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+(?:19|20)\d{2}(?!\d)"#, "[DOB_REDACTED]"),
            (#"(?i)(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+(?:0?[1-9]|[12]\d|3[01]),?\s+(?:19|20)\d{2}(?!\d)"#, "[DOB_REDACTED]")
        ]
        var text = raw
        for (pattern, replacement) in patterns {
            text = text.replacingOccurrences(of: pattern, with: replacement, options: .regularExpression)
        }

        func isAsciiDigit(_ c: Character) -> Bool { c >= "0" && c <= "9" }
        let chars = Array(text)
        var out = ""
        out.reserveCapacity(chars.count)
        var i = 0
        while i < chars.count {
            let ch = chars[i]
            let isPlusBeforeDigit = ch == "+" && i + 1 < chars.count && isAsciiDigit(chars[i + 1])
            if !isAsciiDigit(ch) && !isPlusBeforeDigit {
                out.append(ch)
                i += 1
                continue
            }
            var j = isPlusBeforeDigit ? i + 1 : i
            var digitCount = 0
            while j < chars.count {
                let c = chars[j]
                if isAsciiDigit(c) {
                    digitCount += 1
                    j += 1
                } else if (c == "-" || c == " ") && j + 1 < chars.count && isAsciiDigit(chars[j + 1]) {
                    j += 1
                } else {
                    break
                }
            }
            if digitCount == 13 {
                out += "[CNIC_REDACTED]"
            } else if digitCount >= 10 {
                out += "[ACCOUNT_REDACTED]"
            } else {
                out += String(chars[i..<j])
            }
            i = j
        }
        return out
    }

    private static func stripUnsupportedDevanagari(_ text: String) -> String {
        text.replacingOccurrences(of: #"[\u0900-\u097F]+"#, with: " ", options: .regularExpression)
            .replacingOccurrences(of: #"\s{2,}"#, with: " ", options: .regularExpression)
    }
}
