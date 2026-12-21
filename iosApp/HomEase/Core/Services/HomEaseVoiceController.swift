import Foundation
import AVFoundation
import Speech
import Combine

enum VoiceInteractionState: Equatable {
    case idle
    case listening
    case transcribing
    case understanding
    case preparingAction
    case speaking
    case awaitingConfirmation
    case interrupted
    case errorRecovery

    func label(_ language: AppLanguage) -> String {
        let ur = language == .urdu
        switch self {
        case .idle: return ur ? "ہوم ایز وائس" : "Voice & Text Ready"
        case .listening: return ur ? "سن رہا ہے…" : "Listening (foreground)"
        case .transcribing: return ur ? "تحریر چیک کریں" : "Review transcript"
        case .understanding: return ur ? "سمجھ رہا ہے…" : "Understanding…"
        case .preparingAction: return ur ? "کارروائی تیار ہو رہی ہے…" : "Preparing action…"
        case .speaking: return ur ? "جواب سنا رہا ہے…" : "Speaking response…"
        case .awaitingConfirmation: return ur ? "تصدیق کا انتظار" : "Awaiting confirmation"
        case .interrupted: return ur ? "آواز روک دی گئی" : "Session interrupted"
        case .errorRecovery: return ur ? "ٹیکسٹ موڈ دستیاب" : "Text fallback ready"
        }
    }
}

enum VoiceLanguageMode: String, CaseIterable, Identifiable {
    case auto = "auto"
    case englishPK = "en-PK"
    case urduPK = "ur-PK"

    var id: String { rawValue }

    func label(_ language: AppLanguage) -> String {
        let ur = language == .urdu
        switch self {
        case .auto: return ur ? "خودکار" : "Auto"
        case .englishPK: return ur ? "انگریزی / رومن" : "English / Roman"
        case .urduPK: return "اردو"
        }
    }
}

struct VoiceCapabilities: Equatable {
    var recognitionAvailable: Bool = false
    var onDeviceRecognitionAvailable: Bool = false
    var ttsReady: Bool = true
    var urduSttSupported: Bool = false
    var urduTtsSupported: Bool = false
    var englishSttSupported: Bool = false
    var englishTtsSupported: Bool = false
    var activeRecognitionLocale: String = "en-PK"
    var activeTtsLocale: String = "en-PK"
    var requiresNetworkDisclosure: Bool = true
}

struct VoiceLatencyMetrics: Equatable {
    var lastTranscriptionMs: Int? = nil
    var lastLlmResponseMs: Int? = nil
    var lastTtsStartMs: Int? = nil
}

enum SpokenConfirmationGateDecision: Equatable {
    case confirmed(ConciergeConfirmationCard)
    case cancelled(ConciergeConfirmationCard)
    case ambiguousFallback(String)
}

enum SpeechTextSanitizer {
    static func formatForSpeech(_ rawText: String) -> String {
        var out = rawText.replacingOccurrences(
            of: #"\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b"#,
            with: "",
            options: .regularExpression
        )
        out = out.replacingOccurrences(of: #"[*_`#>~]+"#, with: " ", options: .regularExpression)
        out = out.replacingOccurrences(of: #"\bRs\.?\s*"#, with: "Rupees ", options: [.regularExpression, .caseInsensitive])
        out = out.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
        return String(out.trimmingCharacters(in: .whitespacesAndNewlines).prefix(480))
    }

    static func buildConfirmationReadback(card: ConciergeConfirmationCard, isUrdu: Bool) -> String {
        let details = card.summaryLines.prefix(3).map { formatForSpeech($0) }.joined(separator: ". ")
        let amount = card.primaryAmountRs.map { amt in
            isUrdu ? " کل رقم \(amt) روپے۔" : " Amount Rupees \(amt)."
        } ?? ""
        if isUrdu {
            return "تصدیق کے لیے تفصیلات: \(card.title)۔ \(details)\(amount) براہِ کرم اسکرین پر بٹن دبائیں یا واضح تصدیق کریں۔"
        }
        return "Please review and confirm: \(card.title). \(details)\(amount) Tap Confirm & Proceed, or say yes confirm."
    }
}

enum SpokenConfirmationGate {
    private static let negativePatterns: [String] = [
        "no", "not", "nahi", "nhi", "mat", "cancel", "stop", "wait", "ruko",
        "change", "maybe", "shayad", "galat", "later", "rethink", "نہیں", "مت", "منسوخ", "رکو"
    ]
    private static let explicitConfirmPatterns: [String] = [
        "yes confirm", "confirm booking", "confirm request", "confirm offer",
        "confirm quote", "confirm reschedule", "confirm it", "go ahead confirm",
        "haan confirm", "jee haan confirm", "confirm karo", "confirm kar dein",
        "tasdeeq", "ہاں تصدیق", "جی ہاں تصدیق", "تصدیق کریں", "confirm"
    ]

    static func evaluate(
        transcript: String,
        pendingCard: ConciergeConfirmationCard?,
        spokenReadbackCompleted: Bool,
        ttsCurrentlySpeaking: Bool,
        actionsEnabled: Bool,
        elapsedSinceReadbackMs: Int
    ) -> SpokenConfirmationGateDecision {
        guard let pendingCard, pendingCard.status == "pending" else {
            return .ambiguousFallback("No pending confirmation available.")
        }
        guard actionsEnabled else {
            return .ambiguousFallback("Action execution is paused by operations.")
        }
        guard !ttsCurrentlySpeaking, spokenReadbackCompleted, elapsedSinceReadbackMs >= 350 else {
            return .ambiguousFallback("Wait until readback finishes, then tap Confirm or speak clearly.")
        }
        let cleaned = transcript
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: #"[^\p{L}\p{N}\s]"#, with: " ", options: .regularExpression)
            .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
        guard cleaned.count >= 4 else {
            return .ambiguousFallback("Speech too short. Please tap Confirm & Proceed.")
        }
        let tokens = cleaned.split(separator: " ").map(String.init)
        if negativePatterns.contains(where: { $0.contains(" ") ? cleaned.contains($0) : tokens.contains($0) }) {
            if tokens.contains("cancel") || cleaned.contains("nahi") || cleaned.contains("نہیں") || cleaned.contains("منسوخ") {
                return .cancelled(pendingCard)
            }
            return .ambiguousFallback("Unclear confirmation. Tap Confirm & Proceed when ready.")
        }
        let hasExplicit = explicitConfirmPatterns.contains { phrase in
            if phrase.contains(" ") { return cleaned.contains(phrase) }
            return tokens.contains(phrase) && tokens.count <= 5
        }
        return hasExplicit
            ? .confirmed(pendingCard)
            : .ambiguousFallback("Say 'yes confirm' clearly or tap Confirm & Proceed.")
    }
}

final class DuplicateUtteranceGuard {
    private let dedupeWindowSec: TimeInterval
    private var lastTranscriptNorm: String = ""
    private var lastDispatchTime: TimeInterval = 0
    private var activeUtteranceId: String?

    init(dedupeWindowSec: TimeInterval = 1.8) {
        self.dedupeWindowSec = dedupeWindowSec
    }

    func beginUtterance() -> String {
        let id = UUID().uuidString
        activeUtteranceId = id
        return id
    }

    func tryConsumeFinal(utteranceId: String?, transcript: String, nowSec: TimeInterval = Date().timeIntervalSince1970) -> Bool {
        let norm = transcript.trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
        guard norm.count >= 2 else { return false }
        if let utteranceId, let activeUtteranceId, utteranceId != activeUtteranceId {
            return false
        }
        if norm == lastTranscriptNorm && (nowSec - lastDispatchTime) < dedupeWindowSec {
            return false
        }
        lastTranscriptNorm = norm
        lastDispatchTime = nowSec
        activeUtteranceId = nil
        return true
    }

    func reset() {
        activeUtteranceId = nil
        lastTranscriptNorm = ""
        lastDispatchTime = 0
    }
}

@MainActor
final class HomEaseVoiceController: NSObject, ObservableObject {
    @Published private(set) var state: VoiceInteractionState = .idle
    @Published var languageMode: VoiceLanguageMode = .auto {
        didSet { refreshCapabilities() }
    }
    @Published private(set) var capabilities = VoiceCapabilities()
    @Published private(set) var partialTranscript: String = ""
    @Published var editableTranscript: String = ""
    @Published private(set) var rmsLevel: CGFloat = 0
    @Published private(set) var continuousMode: Bool = false
    @Published private(set) var isMuted: Bool = false
    @Published var voiceError: String?
    @Published private(set) var latency = VoiceLatencyMetrics()

    var isAgoraCallActive: () -> Bool = { false }
    var isAppForeground: () -> Bool = { true }
    var onTranscriptReadyForSend: ((String) -> Void)?
    var onConfirmationSpokenAccepted: ((ConciergeConfirmationCard) -> Void)?

    private let synthesizer = AVSpeechSynthesizer()
    private var speechRecognizer: SFSpeechRecognizer?
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest?
    private var recognitionTask: SFSpeechRecognitionTask?
    private var audioEngine: AVAudioEngine?

    private var currentAppLanguage: AppLanguage = .english
    private var currentUtteranceId: String?
    private var listenStartDate: Date?
    private var llmStartDate: Date?
    private var ttsStartDate: Date?
    private var activeConfirmation: ConciergeConfirmationCard?
    private var activeActionsEnabled: Bool = true
    private var readbackCompleted: Bool = false
    private var lastReadbackFinishedDate: Date = .distantPast
    private var isForegroundSessionOpen = false
    private var delayedListenTask: Task<Void, Never>?
    private let duplicateGuard = DuplicateUtteranceGuard()
    private var observers: [NSObjectProtocol] = []

    override init() {
        super.init()
        synthesizer.delegate = self
        registerAudioSessionNotifications()
        refreshCapabilities()
    }

    deinit {
        observers.forEach { NotificationCenter.default.removeObserver($0) }
    }

    func setSessionActive(_ active: Bool, appLanguage: AppLanguage) {
        isForegroundSessionOpen = active
        currentAppLanguage = appLanguage
        if !active {
            stopAll()
        } else {
            refreshCapabilities()
        }
    }

    func toggleContinuousMode() {
        let next = !continuousMode
        continuousMode = next && !isAgoraCallActive() && isAppForeground()
        if !continuousMode && state == .listening {
            stopListening()
        }
    }

    func toggleMute() {
        isMuted.toggle()
        if isMuted {
            stopAll()
        }
    }

    func refreshCapabilities() {
        let supported = SFSpeechRecognizer.supportedLocales()
        let urIds = ["ur-PK", "ur_PK", "ur-IN", "ur"]
        let enIds = ["en-PK", "en_PK", "en-US", "en_US", "en-GB"]
        let urduStt = supported.contains { urIds.contains($0.identifier) }
        let enStt = supported.contains { enIds.contains($0.identifier) }

        let voices = AVSpeechSynthesisVoice.speechVoices()
        let urduTts = voices.contains { $0.language.lowercased().hasPrefix("ur") }
        let enTts = voices.contains { $0.language.lowercased().hasPrefix("en") }

        let targetRecId = resolveRecognitionLocaleIdentifier(supportedLocales: supported)
        let rec = SFSpeechRecognizer(locale: Locale(identifier: targetRecId))
        let recAvail = rec?.isAvailable ?? false
        let onDevice = rec?.supportsOnDeviceRecognition ?? false

        capabilities = VoiceCapabilities(
            recognitionAvailable: recAvail || urduStt || enStt,
            onDeviceRecognitionAvailable: onDevice,
            ttsReady: enTts || urduTts,
            urduSttSupported: urduStt,
            urduTtsSupported: urduTts,
            englishSttSupported: enStt,
            englishTtsSupported: enTts,
            activeRecognitionLocale: targetRecId,
            activeTtsLocale: resolveTtsLocaleIdentifier(),
            requiresNetworkDisclosure: !onDevice
        )
    }

    private func resolveRecognitionLocaleIdentifier(supportedLocales: Set<Locale> = SFSpeechRecognizer.supportedLocales()) -> String {
        let preferUrdu = languageMode == .urduPK || (languageMode == .auto && currentAppLanguage == .urdu)
        if preferUrdu {
            if supportedLocales.contains(where: { $0.identifier == "ur-PK" || $0.identifier == "ur_PK" }) {
                return "ur-PK"
            }
            if supportedLocales.contains(where: { $0.identifier.hasPrefix("ur") }) {
                return supportedLocales.first(where: { $0.identifier.hasPrefix("ur") })?.identifier ?? "ur-PK"
            }
        }
        if supportedLocales.contains(where: { $0.identifier == "en-PK" || $0.identifier == "en_PK" }) {
            return "en-PK"
        }
        return "en-US"
    }

    private func resolveTtsLocaleIdentifier() -> String {
        let preferUrdu = languageMode == .urduPK || (languageMode == .auto && currentAppLanguage == .urdu)
        let voices = AVSpeechSynthesisVoice.speechVoices()
        if preferUrdu, let ur = voices.first(where: { $0.language.lowercased().hasPrefix("ur") }) {
            return ur.language
        }
        if let enPk = voices.first(where: { $0.language.lowercased() == "en-pk" }) {
            return enPk.language
        }
        return "en-US"
    }

    func startListening(autoSendFinal: Bool = true) {
        delayedListenTask?.cancel()
        voiceError = nil

        guard isForegroundSessionOpen, isAppForeground() else { return }
        if isAgoraCallActive() {
            continuousMode = false
            voiceError = "Voice assistant is paused while an active Agora call is in progress."
            state = .interrupted
            return
        }

        // Prevent echo / self-transcription: stop TTS before requesting audio permissions & arming mic.
        stopSpeakingInternal()
        isMuted = false
        partialTranscript = ""
        editableTranscript = ""

        Task { @MainActor in
            let micGranted = await requestMicPermission()
            guard micGranted else {
                self.continuousMode = false
                self.voiceError = "Microphone permission denied. Type below or open manual booking."
                self.state = .errorRecovery
                return
            }
            let speechStatus = await requestSpeechAuthorization()
            guard speechStatus == .authorized else {
                self.continuousMode = false
                self.voiceError = "Speech recognition permission unavailable. You can still type or book manually."
                self.state = .errorRecovery
                return
            }

            try? await Task.sleep(nanoseconds: 220_000_000)
            guard self.isForegroundSessionOpen, self.isAppForeground(), !self.isAgoraCallActive() else { return }
            self.armSpeechRecognition(autoSendFinal: autoSendFinal)
        }
    }

    private func requestMicPermission() async -> Bool {
        await withCheckedContinuation { cont in
            AVAudioApplication.requestRecordPermission { granted in
                cont.resume(returning: granted)
            }
        }
    }

    private func requestSpeechAuthorization() async -> SFSpeechRecognizerAuthorizationStatus {
        await withCheckedContinuation { cont in
            SFSpeechRecognizer.requestAuthorization { status in
                cont.resume(returning: status)
            }
        }
    }

    private func armSpeechRecognition(autoSendFinal: Bool) {
        cancelRecognizerInternal()

        let localeId = resolveRecognitionLocaleIdentifier()
        guard let recognizer = SFSpeechRecognizer(locale: Locale(identifier: localeId)), recognizer.isAvailable else {
            continuousMode = false
            voiceError = "Speech recognition service is temporarily unavailable on this device. Text input remains ready."
            state = .errorRecovery
            return
        }
        speechRecognizer = recognizer

        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playAndRecord, mode: .measurement, options: [.defaultToSpeaker, .allowBluetoothHFP, .mixWithOthers])
            try session.setActive(true, options: .notifyOthersOnDeactivation)
        } catch {
            voiceError = "Unable to open audio session for voice input."
            state = .errorRecovery
            return
        }

        let engine = AVAudioEngine()
        let inputNode = engine.inputNode
        let format = inputNode.outputFormat(forBus: 0)
        guard format.channelCount > 0, format.sampleRate > 0 else {
            voiceError = "No microphone input hardware detected on this device or simulator. Use text input below."
            state = .errorRecovery
            return
        }

        let req = SFSpeechAudioBufferRecognitionRequest()
        req.shouldReportPartialResults = true
        recognitionRequest = req
        audioEngine = engine

        let uttId = duplicateGuard.beginUtterance()
        currentUtteranceId = uttId
        listenStartDate = Date()
        state = .listening
        rmsLevel = 0.08

        inputNode.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak self] buffer, _ in
            req.append(buffer)
            guard let ch = buffer.floatChannelData?[0] else { return }
            let count = Int(buffer.frameLength)
            if count > 0 {
                var sum: Float = 0
                for i in 0..<count { sum += ch[i] * ch[i] }
                let rms = sqrt(sum / Float(count))
                let level = CGFloat(min(max(rms * 14.0, 0.05), 1.0))
                Task { @MainActor [weak self] in
                    self?.rmsLevel = level
                }
            }
        }

        do {
            engine.prepare()
            try engine.start()
        } catch {
            cancelRecognizerInternal()
            voiceError = "Unable to start microphone capture. Text mode remains ready."
            state = .errorRecovery
            return
        }

        recognitionTask = recognizer.recognitionTask(with: req) { [weak self] result, err in
            Task { @MainActor [weak self] in
                guard let self else { return }
                if let result {
                    let transcript = result.bestTranscription.formattedString.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !result.isFinal {
                        self.partialTranscript = transcript
                    } else {
                        self.handleFinalRecognition(transcript, utteranceId: uttId, autoSendFinal: autoSendFinal)
                    }
                }
                if let err, self.state == .listening || self.state == .transcribing {
                    let partialFallback = self.partialTranscript.trimmingCharacters(in: .whitespacesAndNewlines)
                    self.cancelRecognizerInternal()
                    if partialFallback.count >= 2 && result == nil {
                        self.handleFinalRecognition(partialFallback, utteranceId: uttId, autoSendFinal: autoSendFinal)
                    } else if self.activeConfirmation != nil {
                        self.voiceError = err.localizedDescription
                        self.state = .awaitingConfirmation
                    } else {
                        self.continuousMode = false
                        self.voiceError = "Speech recognition paused (\(err.localizedDescription)). Type below or tap mic."
                        self.state = .errorRecovery
                    }
                }
            }
        }
    }

    private func handleFinalRecognition(_ transcript: String, utteranceId: String, autoSendFinal: Bool) {
        if let start = listenStartDate {
            latency.lastTranscriptionMs = max(0, Int(Date().timeIntervalSince(start) * 1000))
        }
        cancelRecognizerInternal()
        rmsLevel = 0
        guard transcript.count >= 2 else {
            state = activeConfirmation != nil ? .awaitingConfirmation : .errorRecovery
            voiceError = "Didn't catch that clearly. Tap mic or type below."
            return
        }

        if let pendingCard = activeConfirmation, readbackCompleted {
            let elapsedMs = Int(Date().timeIntervalSince(lastReadbackFinishedDate) * 1000)
            let decision = SpokenConfirmationGate.evaluate(
                transcript: transcript,
                pendingCard: pendingCard,
                spokenReadbackCompleted: readbackCompleted,
                ttsCurrentlySpeaking: synthesizer.isSpeaking,
                actionsEnabled: activeActionsEnabled,
                elapsedSinceReadbackMs: elapsedMs
            )
            switch decision {
            case .confirmed(let card):
                partialTranscript = ""
                editableTranscript = ""
                onConfirmationSpokenAccepted?(card)
                return
            case .cancelled:
                editableTranscript = transcript
                onTranscriptReadyForSend?("Cancel this action and keep draft open")
                return
            case .ambiguousFallback(let reason):
                editableTranscript = transcript
                voiceError = reason
                state = .awaitingConfirmation
                return
            }
        }

        guard duplicateGuard.tryConsumeFinal(utteranceId: utteranceId, transcript: transcript) else { return }
        partialTranscript = ""
        if autoSendFinal {
            editableTranscript = ""
            onTranscriptReadyForSend?(transcript)
        } else {
            editableTranscript = transcript
            state = .transcribing
        }
    }

    func stopListening() {
        delayedListenTask?.cancel()
        audioEngine?.stop()
        audioEngine?.inputNode.removeTap(onBus: 0)
        recognitionRequest?.endAudio()
        rmsLevel = 0
        if state == .listening {
            if !partialTranscript.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                editableTranscript = partialTranscript
                state = .transcribing
            } else {
                cancelRecognizerInternal()
                state = .idle
            }
        }
    }

    func submitEditedTranscript() {
        let clean = editableTranscript.trimmingCharacters(in: .whitespacesAndNewlines)
        guard clean.count >= 2 else { return }
        editableTranscript = ""
        partialTranscript = ""
        onTranscriptReadyForSend?(clean)
    }

    func onBackendRequestStarted(isVoiceTurn: Bool) {
        llmStartDate = Date()
        activeConfirmation = nil
        readbackCompleted = false
        if isVoiceTurn || state == .listening || state == .transcribing {
            state = .understanding
        }
    }

    func onBackendStatusEvent(_ status: String) {
        let lower = status.lowercased()
        if lower.contains("preparing") || lower.contains("updating") || lower.contains("comparing") || lower.contains("checking") {
            state = .preparingAction
        }
    }

    func onBackendResponseReceived(
        assistantText: String?,
        pendingConfirmation: ConciergeConfirmationCard?,
        actionsEnabled: Bool,
        wasVoiceTurn: Bool,
        fallbackError: String?
    ) {
        if let start = llmStartDate {
            latency.lastLlmResponseMs = max(0, Int(Date().timeIntervalSince(start) * 1000))
            llmStartDate = nil
        }
        activeConfirmation = pendingConfirmation
        activeActionsEnabled = actionsEnabled

        if let fallbackError, !fallbackError.isEmpty {
            continuousMode = false
            voiceError = fallbackError
            state = .errorRecovery
            return
        }

        if let conf = pendingConfirmation, conf.status == "pending" {
            let readback = SpeechTextSanitizer.buildConfirmationReadback(
                card: conf,
                isUrdu: resolveTtsLocaleIdentifier().lowercased().hasPrefix("ur")
            )
            if wasVoiceTurn && !isMuted && !isAgoraCallActive() && isAppForeground() && isForegroundSessionOpen {
                readbackCompleted = false
                speakAssistantText(readback)
            } else {
                readbackCompleted = true
                lastReadbackFinishedDate = Date()
                state = .awaitingConfirmation
            }
            return
        }

        let clean = assistantText.map { SpeechTextSanitizer.formatForSpeech($0) } ?? ""
        if wasVoiceTurn && !clean.isEmpty && !isMuted && !isAgoraCallActive() && isAppForeground() && isForegroundSessionOpen {
            speakAssistantText(clean)
        } else {
            state = .idle
        }
    }

    func speakAssistantText(_ text: String) {
        let clean = SpeechTextSanitizer.formatForSpeech(text)
        guard !clean.isEmpty, !isMuted, !isAgoraCallActive(), isAppForeground() else { return }

        // Mutual exclusion: tear down mic capture BEFORE speaking
        cancelRecognizerInternal()
        delayedListenTask?.cancel()

        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .spokenAudio, options: [.duckOthers])
        try? session.setActive(true)

        let utt = AVSpeechUtterance(string: clean)
        utt.voice = AVSpeechSynthesisVoice(language: resolveTtsLocaleIdentifier())
        utt.rate = AVSpeechUtteranceDefaultSpeechRate * 0.96
        ttsStartDate = Date()
        state = .speaking
        synthesizer.speak(utt)
    }

    func interruptPlayback() {
        let wasSpeaking = state == .speaking || synthesizer.isSpeaking
        stopSpeakingInternal()
        if wasSpeaking {
            state = .interrupted
        }
    }

    func abortInteractionToInterrupted(_ reason: String) {
        continuousMode = false
        cancelRecognizerInternal()
        stopSpeakingInternal()
        rmsLevel = 0
        voiceError = reason
        state = .interrupted
    }

    func onAppBackgrounded() {
        isForegroundSessionOpen = false
        continuousMode = false
        cancelRecognizerInternal()
        stopSpeakingInternal()
        rmsLevel = 0
        state = .idle
    }

    func clearConfirmationState() {
        activeConfirmation = nil
        readbackCompleted = false
        if state == .awaitingConfirmation {
            state = .idle
        }
    }

    func stopAll() {
        delayedListenTask?.cancel()
        continuousMode = false
        cancelRecognizerInternal()
        stopSpeakingInternal()
        duplicateGuard.reset()
        partialTranscript = ""
        editableTranscript = ""
        rmsLevel = 0
        voiceError = nil
        activeConfirmation = nil
        readbackCompleted = false
        state = .idle
    }

    private func cancelRecognizerInternal() {
        audioEngine?.stop()
        audioEngine?.inputNode.removeTap(onBus: 0)
        audioEngine = nil
        recognitionRequest?.endAudio()
        recognitionRequest = nil
        recognitionTask?.cancel()
        recognitionTask = nil
    }

    private func stopSpeakingInternal() {
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        if !isAgoraCallActive() {
            try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        }
    }

    private func registerAudioSessionNotifications() {
        let inter = NotificationCenter.default.addObserver(
            forName: AVAudioSession.interruptionNotification,
            object: nil,
            queue: .main
        ) { [weak self] note in
            guard let rawType = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: rawType) else { return }
            if type == .began {
                Task { @MainActor [weak self] in
                    self?.abortInteractionToInterrupted("Audio session interrupted by system or active call.")
                }
            }
        }
        observers.append(inter)
    }

    private func scheduleAutoListenAfterSpeech() {
        delayedListenTask?.cancel()
        delayedListenTask = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: 450_000_000)
            guard let self, self.continuousMode, self.isForegroundSessionOpen,
                  self.isAppForeground(), !self.isAgoraCallActive(), !self.isMuted else { return }
            self.startListening(autoSendFinal: true)
        }
    }
}

extension HomEaseVoiceController: AVSpeechSynthesizerDelegate {
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didStart utterance: AVSpeechUtterance) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            if let start = self.ttsStartDate {
                self.latency.lastTtsStartMs = max(0, Int(Date().timeIntervalSince(start) * 1000))
            }
            self.state = .speaking
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            if !self.isAgoraCallActive() {
                try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
            }
            if self.activeConfirmation != nil {
                self.readbackCompleted = true
                self.lastReadbackFinishedDate = Date()
                self.state = .awaitingConfirmation
            } else {
                self.state = .idle
                if self.continuousMode && self.isForegroundSessionOpen && self.isAppForeground() && !self.isAgoraCallActive() && !self.isMuted {
                    self.scheduleAutoListenAfterSpeech()
                }
            }
        }
    }
}
