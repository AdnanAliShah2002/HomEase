package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.example.data.localization.AppLanguage
import com.example.data.remote.ConciergeConfirmationCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class VoiceInteractionState {
    IDLE,
    LISTENING,
    TRANSCRIBING,
    UNDERSTANDING,
    PREPARING_ACTION,
    SPEAKING,
    AWAITING_CONFIRMATION,
    INTERRUPTED,
    ERROR_RECOVERY
}

enum class VoiceLanguageMode(val localeTag: String, val labelEn: String, val labelUr: String) {
    AUTO("auto", "Auto", "خودکار"),
    ENGLISH_PK("en-PK", "English / Roman", "انگریزی / رومن"),
    URDU_PK("ur-PK", "اردو", "اردو")
}

data class VoiceCapabilities(
    val recognitionAvailable: Boolean = false,
    val onDeviceRecognitionAvailable: Boolean = false,
    val ttsReady: Boolean = false,
    val urduSttSupported: Boolean = false,
    val urduTtsSupported: Boolean = false,
    val englishSttSupported: Boolean = false,
    val englishTtsSupported: Boolean = false,
    val activeRecognitionLocale: String = "en-PK",
    val activeTtsLocale: String = "en-PK",
    val requiresNetworkDisclosure: Boolean = true
)

data class VoiceLatencyMetrics(
    val lastTranscriptionMs: Long? = null,
    val lastLlmResponseMs: Long? = null,
    val lastTtsStartMs: Long? = null
)

sealed class ConfirmationGateDecision {
    data class Confirmed(val card: ConciergeConfirmationCard) : ConfirmationGateDecision()
    data class Cancelled(val card: ConciergeConfirmationCard) : ConfirmationGateDecision()
    data class AmbiguousFallback(val reason: String) : ConfirmationGateDecision()
}

/**
 * Deterministic speech text cleaner & readback formatter. Never speaks raw UUIDs or Markdown tokens.
 */
object SpeechTextSanitizer {
    private val uuidRegex = Regex("""\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b""")
    private val markdownRegex = Regex("""[*_`#>~]+""")

    fun formatForSpeech(rawText: String): String {
        return rawText
            .replace(uuidRegex, "")
            .replace(markdownRegex, " ")
            .replace(Regex("""\bRs\.?\s*""", RegexOption.IGNORE_CASE), "Rupees ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(480)
    }

    fun buildConfirmationReadback(card: ConciergeConfirmationCard, isUrdu: Boolean): String {
        val details = card.summaryLines.take(3).joinToString(". ") { formatForSpeech(it) }
        val amountClause = card.primaryAmountRs?.let { amt ->
            if (isUrdu) " کل رقم $amt روپے۔" else " Amount Rupees $amt."
        }.orEmpty()
        return if (isUrdu) {
            "تصدیق کے لیے تفصیلات: ${card.title}۔ $details$amountClause براہِ کرم اسکرین پر بٹن دبائیں یا واضح تصدیق کریں۔"
        } else {
            "Please review and confirm: ${card.title}. $details$amountClause Tap Confirm & Proceed, or say yes confirm."
        }
    }
}

/**
 * Deterministic guard enforcing fresh explicit user confirmation after readback completion.
 * Rejects bare "yes"/"ok"/ambiguous phrases or negated utterances so ambient speech cannot trigger mutations.
 */
object SpokenConfirmationGate {
    private val negativePatterns = listOf(
        "no", "not", "nahi", "nhi", "mat", "cancel", "stop", "wait", "ruko",
        "change", "maybe", "shayad", "galat", "later", "rethink", "نہیں", "مت", "منسوخ", "رکو"
    )
    private val explicitConfirmPatterns = listOf(
        "yes confirm", "confirm booking", "confirm request", "confirm offer",
        "confirm quote", "confirm reschedule", "confirm it", "go ahead confirm",
        "haan confirm", "jee haan confirm", "confirm karo", "confirm kar dein",
        "tasdeeq", "ہاں تصدیق", "جی ہاں تصدیق", "تصدیق کریں", "confirm"
    )

    fun evaluate(
        transcript: String,
        pendingCard: ConciergeConfirmationCard?,
        spokenReadbackCompleted: Boolean,
        ttsCurrentlySpeaking: Boolean,
        actionsEnabled: Boolean,
        elapsedSinceReadbackMs: Long
    ): ConfirmationGateDecision {
        if (pendingCard == null || pendingCard.status != "pending") {
            return ConfirmationGateDecision.AmbiguousFallback("No pending confirmation available.")
        }
        if (!actionsEnabled) {
            return ConfirmationGateDecision.AmbiguousFallback("Action execution is paused by operations.")
        }
        if (ttsCurrentlySpeaking || !spokenReadbackCompleted || elapsedSinceReadbackMs < 350L) {
            return ConfirmationGateDecision.AmbiguousFallback("Wait until readback finishes, then tap Confirm or speak clearly.")
        }
        val clean = transcript.trim().lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), " ").replace(Regex("""\s+"""), " ")
        if (clean.length < 4) {
            return ConfirmationGateDecision.AmbiguousFallback("Speech too short. Please tap Confirm & Proceed.")
        }
        val tokens = clean.split(" ")
        if (negativePatterns.any { neg ->
                if (neg.contains(" ")) clean.contains(neg) else tokens.contains(neg)
            }) {
            return if (tokens.contains("cancel") || clean.contains("nahi") || clean.contains("نہیں") || clean.contains("منسوخ")) {
                ConfirmationGateDecision.Cancelled(pendingCard)
            } else {
                ConfirmationGateDecision.AmbiguousFallback("Unclear confirmation. Tap Confirm & Proceed when ready.")
            }
        }
        val hasExplicitPhrase = explicitConfirmPatterns.any { phrase ->
            if (phrase.contains(" ")) {
                clean.contains(phrase)
            } else {
                tokens.contains(phrase) && tokens.size <= 5
            }
        }
        return if (hasExplicitPhrase) {
            ConfirmationGateDecision.Confirmed(pendingCard)
        } else {
            ConfirmationGateDecision.AmbiguousFallback("Say 'yes confirm' clearly or tap Confirm & Proceed.")
        }
    }
}

/**
 * Prevents duplicate SpeechRecognizer callbacks or rapid identical finals from re-submitting paid LLM turns.
 */
class DuplicateUtteranceGuard(private val dedupeWindowMs: Long = 1800L) {
    private var lastTranscriptNorm: String = ""
    private var lastDispatchMs: Long = 0L
    private var activeUtteranceId: String? = null

    fun beginUtterance(): String {
        val id = UUID.randomUUID().toString()
        activeUtteranceId = id
        return id
    }

    fun tryConsumeFinal(utteranceId: String?, transcript: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val norm = transcript.trim().lowercase().replace(Regex("""\s+"""), " ")
        if (norm.length < 2) return false
        if (utteranceId != null && activeUtteranceId != null && utteranceId != activeUtteranceId) {
            return false
        }
        if (norm == lastTranscriptNorm && (nowMs - lastDispatchMs) < dedupeWindowMs) {
            return false
        }
        lastTranscriptNorm = norm
        lastDispatchMs = nowMs
        activeUtteranceId = null
        return true
    }

    fun reset() {
        activeUtteranceId = null
        lastTranscriptNorm = ""
        lastDispatchMs = 0L
    }
}

/**
 * Native Android Voice Concierge controller wrapping SpeechRecognizer, TextToSpeech, AudioManager focus,
 * Agora conflict guards, echo suppression, latency measurement, and explicit interaction state.
 */
class VoiceConciergeController(
    context: Context,
    private val isAgoraCallActive: () -> Boolean,
    private val isAppForeground: () -> Boolean = { true },
    private val onTranscriptReadyForSend: (transcript: String, utteranceId: String) -> Unit,
    private val onConfirmationSpokenAccepted: (ConciergeConfirmationCard) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(VoiceInteractionState.IDLE)
    val state: StateFlow<VoiceInteractionState> = _state.asStateFlow()

    private val _languageMode = MutableStateFlow(VoiceLanguageMode.AUTO)
    val languageMode: StateFlow<VoiceLanguageMode> = _languageMode.asStateFlow()

    private val _capabilities = MutableStateFlow(VoiceCapabilities())
    val capabilities: StateFlow<VoiceCapabilities> = _capabilities.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _finalEditableTranscript = MutableStateFlow("")
    val finalEditableTranscript: StateFlow<String> = _finalEditableTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _continuousMode = MutableStateFlow(false)
    val continuousMode: StateFlow<Boolean> = _continuousMode.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _latency = MutableStateFlow(VoiceLatencyMetrics())
    val latency: StateFlow<VoiceLatencyMetrics> = _latency.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsInitialized = false
    private var currentAppLanguage: AppLanguage = AppLanguage.ENGLISH
    private var currentUtteranceId: String? = null
    private var listenStartMs: Long = 0L
    private var llmRequestStartMs: Long = 0L
    private var ttsSpeakRequestMs: Long = 0L
    private var activeReadbackConfirmation: ConciergeConfirmationCard? = null
    private var activeActionsEnabled: Boolean = true
    private var lastReadbackFinishedMs: Long = 0L
    private var pendingConfirmReadbackCompleted = false
    private var activeFocusRequest: AudioFocusRequest? = null
    private var pendingDelayedListen: Runnable? = null
    private var isForegroundSessionOpen = false

    private val duplicateGuard = DuplicateUtteranceGuard()

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
        ) {
            mainHandler.post {
                abortInteractionToInterrupted("Audio focus shifted to another call or media stream.")
            }
        }
    }

    init {
        refreshCapabilities()
        initTextToSpeech()
    }

    fun setSessionActive(active: Boolean, appLanguage: AppLanguage) {
        isForegroundSessionOpen = active
        currentAppLanguage = appLanguage
        if (!active) {
            stopAll()
        } else {
            refreshCapabilities()
        }
    }

    fun setLanguageMode(mode: VoiceLanguageMode) {
        _languageMode.value = mode
        refreshCapabilities()
    }

    fun toggleContinuousMode(enabled: Boolean) {
        _continuousMode.value = enabled && !isAgoraCallActive() && isAppForeground()
        if (!enabled && _state.value == VoiceInteractionState.LISTENING) {
            stopListening()
        }
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        if (next) {
            stopAll()
        }
        return next
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun refreshCapabilities() {
        val sttAvail = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
        val onDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) }.getOrDefault(false)
        } else {
            false
        }
        val targetLocale = resolveRecognitionLocale()
        val urTts = checkTtsLocaleAvailable(Locale("ur", "PK"))
        val enTts = checkTtsLocaleAvailable(Locale("en", "PK")) || checkTtsLocaleAvailable(Locale.US)
        _capabilities.value = VoiceCapabilities(
            recognitionAvailable = sttAvail,
            onDeviceRecognitionAvailable = onDevice,
            ttsReady = ttsInitialized,
            urduSttSupported = sttAvail, // Verified dynamically at runtime by recognizer if language pack installed
            urduTtsSupported = urTts,
            englishSttSupported = sttAvail,
            englishTtsSupported = enTts,
            activeRecognitionLocale = targetLocale.toLanguageTag(),
            activeTtsLocale = resolveTtsLocale().toLanguageTag(),
            requiresNetworkDisclosure = !onDevice
        )
    }

    private fun initTextToSpeech() {
        runCatching {
            textToSpeech = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    ttsInitialized = (status == TextToSpeech.SUCCESS)
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            mainHandler.post {
                                if (ttsSpeakRequestMs > 0L) {
                                    _latency.value = _latency.value.copy(
                                        lastTtsStartMs = (System.currentTimeMillis() - ttsSpeakRequestMs).coerceAtLeast(0L)
                                    )
                                }
                                _state.value = VoiceInteractionState.SPEAKING
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                releaseAudioFocus()
                                val confirming = activeReadbackConfirmation != null
                                if (confirming) {
                                    pendingConfirmReadbackCompleted = true
                                    lastReadbackFinishedMs = System.currentTimeMillis()
                                    _state.value = VoiceInteractionState.AWAITING_CONFIRMATION
                                } else {
                                    _state.value = VoiceInteractionState.IDLE
                                    if (_continuousMode.value && isForegroundSessionOpen && isAppForeground() && !isAgoraCallActive() && !_isMuted.value) {
                                        scheduleAutoListenAfterSpeech()
                                    }
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                releaseAudioFocus()
                                _state.value = if (activeReadbackConfirmation != null) {
                                    VoiceInteractionState.AWAITING_CONFIRMATION
                                } else {
                                    VoiceInteractionState.IDLE
                                }
                            }
                        }
                    })
                    refreshCapabilities()
                }
            }
        }
    }

    private fun checkTtsLocaleAvailable(locale: Locale): Boolean {
        val tts = textToSpeech ?: return false
        if (!ttsInitialized) return false
        val code = runCatching { tts.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        return code >= TextToSpeech.LANG_AVAILABLE
    }

    private fun resolveRecognitionLocale(): Locale {
        return when (_languageMode.value) {
            VoiceLanguageMode.URDU_PK -> Locale("ur", "PK")
            VoiceLanguageMode.ENGLISH_PK -> Locale("en", "PK")
            VoiceLanguageMode.AUTO -> if (currentAppLanguage == AppLanguage.URDU) Locale("ur", "PK") else Locale("en", "PK")
        }
    }

    private fun resolveTtsLocale(): Locale {
        val urPreferred = _languageMode.value == VoiceLanguageMode.URDU_PK ||
            (_languageMode.value == VoiceLanguageMode.AUTO && currentAppLanguage == AppLanguage.URDU)
        if (urPreferred && checkTtsLocaleAvailable(Locale("ur", "PK"))) {
            return Locale("ur", "PK")
        }
        return if (checkTtsLocaleAvailable(Locale("en", "PK"))) Locale("en", "PK") else Locale.US
    }

    fun startListening(autoSendFinal: Boolean = true) {
        mainHandler.removeCallbacksAndMessages(null)
        pendingDelayedListen = null
        _voiceError.value = null

        if (!isForegroundSessionOpen || !isAppForeground()) {
            return
        }
        if (isAgoraCallActive()) {
            _continuousMode.value = false
            _voiceError.value = "Voice assistant is paused while an active Agora call is in progress."
            _state.value = VoiceInteractionState.INTERRUPTED
            return
        }
        if (!hasMicPermission()) {
            _continuousMode.value = false
            _voiceError.value = "Microphone access is required for voice commands. You can continue typing below."
            _state.value = VoiceInteractionState.ERROR_RECOVERY
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _continuousMode.value = false
            _voiceError.value = "Speech recognition service is unavailable on this device. Text & manual booking remain ready."
            _state.value = VoiceInteractionState.ERROR_RECOVERY
            return
        }

        // Prevent echo / self-transcription: stop TTS cleanly and wait 220ms before arming mic.
        stopSpeakingInternal()
        _isMuted.value = false
        _partialTranscript.value = ""
        _finalEditableTranscript.value = ""

        val delayRunnable = Runnable {
            if (!isForegroundSessionOpen || !isAppForeground() || isAgoraCallActive()) return@Runnable
            if (!requestAudioFocus(forRecording = true)) {
                _voiceError.value = "Audio focus unavailable while another app is using audio."
                _state.value = VoiceInteractionState.INTERRUPTED
                return@Runnable
            }
            armSpeechRecognizer(autoSendFinal)
        }
        pendingDelayedListen = delayRunnable
        mainHandler.postDelayed(delayRunnable, 220L)
    }

    private fun armSpeechRecognizer(autoSendFinal: Boolean) {
        cancelRecognizerInternal()
        val recognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }.getOrNull() ?: run {
            _voiceError.value = "Unable to start device speech recognizer. Use text input below."
            _state.value = VoiceInteractionState.ERROR_RECOVERY
            return
        }

        val uttId = duplicateGuard.beginUtterance()
        currentUtteranceId = uttId
        listenStartMs = System.currentTimeMillis()
        _state.value = VoiceInteractionState.LISTENING
        _rmsLevel.value = 0.08f

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = VoiceInteractionState.LISTENING
            }

            override fun onBeginningOfSpeech() {
                _state.value = VoiceInteractionState.LISTENING
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                _rmsLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _rmsLevel.value = 0f
                if (_state.value == VoiceInteractionState.LISTENING) {
                    _state.value = VoiceInteractionState.TRANSCRIBING
                }
            }

            override fun onError(error: Int) {
                _rmsLevel.value = 0f
                releaseAudioFocus()
                cancelRecognizerInternal()
                val msg = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap mic to try again or type below."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs network connectivity here. Type below or retry."
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording interrupted. Check if another call is active."
                    else -> "Voice recognition unavailable (code $error). You can type your request."
                }
                if (activeReadbackConfirmation != null) {
                    _voiceError.value = msg
                    _state.value = VoiceInteractionState.AWAITING_CONFIRMATION
                } else if (error == SpeechRecognizer.ERROR_CLIENT && _state.value == VoiceInteractionState.INTERRUPTED) {
                    // Explicit interruption already transitioned state
                } else {
                    _continuousMode.value = false
                    _voiceError.value = msg
                    _state.value = VoiceInteractionState.ERROR_RECOVERY
                }
            }

            override fun onResults(results: Bundle?) {
                _rmsLevel.value = 0f
                releaseAudioFocus()
                val elapsed = (System.currentTimeMillis() - listenStartMs).coerceAtLeast(0L)
                _latency.value = _latency.value.copy(lastTranscriptionMs = elapsed)

                val match = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                cancelRecognizerInternal()
                if (match.length < 2) {
                    _voiceError.value = "Didn't catch any speech. Tap mic or type below."
                    _state.value = if (activeReadbackConfirmation != null) VoiceInteractionState.AWAITING_CONFIRMATION else VoiceInteractionState.ERROR_RECOVERY
                    return
                }

                // Check deliberate confirmation gate first if awaiting confirmation
                val pendingCard = activeReadbackConfirmation
                if (pendingCard != null && _state.value == VoiceInteractionState.AWAITING_CONFIRMATION || pendingCard != null && pendingConfirmReadbackCompleted) {
                    val decision = SpokenConfirmationGate.evaluate(
                        transcript = match,
                        pendingCard = pendingCard,
                        spokenReadbackCompleted = pendingConfirmReadbackCompleted,
                        ttsCurrentlySpeaking = textToSpeech?.isSpeaking == true,
                        actionsEnabled = activeActionsEnabled,
                        elapsedSinceReadbackMs = System.currentTimeMillis() - lastReadbackFinishedMs
                    )
                    when (decision) {
                        is ConfirmationGateDecision.Confirmed -> {
                            _partialTranscript.value = match
                            _finalEditableTranscript.value = ""
                            onConfirmationSpokenAccepted(decision.card)
                            return
                        }
                        is ConfirmationGateDecision.Cancelled -> {
                            _finalEditableTranscript.value = match
                            onTranscriptReadyForSend("Cancel this action and keep draft open", uttId)
                            return
                        }
                        is ConfirmationGateDecision.AmbiguousFallback -> {
                            _finalEditableTranscript.value = match
                            _voiceError.value = decision.reason
                            _state.value = VoiceInteractionState.AWAITING_CONFIRMATION
                            return
                        }
                    }
                }

                if (!duplicateGuard.tryConsumeFinal(uttId, match)) {
                    return
                }
                _partialTranscript.value = ""
                if (autoSendFinal) {
                    _finalEditableTranscript.value = ""
                    onTranscriptReadyForSend(match, uttId)
                } else {
                    _finalEditableTranscript.value = match
                    _state.value = VoiceInteractionState.TRANSCRIBING
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer = recognizer
        val localeTag = resolveRecognitionLocale().toLanguageTag()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            cancelRecognizerInternal()
            _voiceError.value = "Could not start speech listener. Text input remains available."
            _state.value = VoiceInteractionState.ERROR_RECOVERY
        }
    }

    fun updateEditableTranscript(value: String) {
        _finalEditableTranscript.value = value.take(700)
    }

    fun submitEditedTranscript() {
        val clean = _finalEditableTranscript.value.trim()
        if (clean.length < 2) return
        val id = UUID.randomUUID().toString()
        _finalEditableTranscript.value = ""
        _partialTranscript.value = ""
        onTranscriptReadyForSend(clean, id)
    }

    fun stopListening() {
        pendingDelayedListen?.let { mainHandler.removeCallbacks(it) }
        pendingDelayedListen = null
        runCatching { speechRecognizer?.stopListening() }
        _rmsLevel.value = 0f
        if (_state.value == VoiceInteractionState.LISTENING) {
            _state.value = if (_partialTranscript.value.isNotBlank()) {
                _finalEditableTranscript.value = _partialTranscript.value
                VoiceInteractionState.TRANSCRIBING
            } else {
                VoiceInteractionState.IDLE
            }
        }
    }

    fun onBackendRequestStarted(isVoiceTurn: Boolean) {
        llmRequestStartMs = System.currentTimeMillis()
        activeReadbackConfirmation = null
        pendingConfirmReadbackCompleted = false
        if (isVoiceTurn || _state.value == VoiceInteractionState.LISTENING || _state.value == VoiceInteractionState.TRANSCRIBING) {
            _state.value = VoiceInteractionState.UNDERSTANDING
        }
    }

    fun onBackendStatusEvent(status: String) {
        if (status.contains("Preparing", ignoreCase = true) ||
            status.contains("Updating", ignoreCase = true) ||
            status.contains("Comparing", ignoreCase = true) ||
            status.contains("Checking", ignoreCase = true)
        ) {
            _state.value = VoiceInteractionState.PREPARING_ACTION
        }
    }

    fun onBackendResponseReceived(
        assistantText: String?,
        pendingConfirmation: ConciergeConfirmationCard?,
        actionsEnabled: Boolean,
        wasVoiceTurn: Boolean,
        fallbackError: String?
    ) {
        if (llmRequestStartMs > 0L) {
            _latency.value = _latency.value.copy(
                lastLlmResponseMs = (System.currentTimeMillis() - llmRequestStartMs).coerceAtLeast(0L)
            )
            llmRequestStartMs = 0L
        }
        activeReadbackConfirmation = pendingConfirmation
        activeActionsEnabled = actionsEnabled

        if (!fallbackError.isNullOrBlank()) {
            _continuousMode.value = false
            _voiceError.value = fallbackError
            _state.value = VoiceInteractionState.ERROR_RECOVERY
            return
        }

        if (pendingConfirmation != null && pendingConfirmation.status == "pending") {
            val readback = SpeechTextSanitizer.buildConfirmationReadback(
                card = pendingConfirmation,
                isUrdu = resolveTtsLocale().language == "ur"
            )
            if (wasVoiceTurn && !_isMuted.value && !isAgoraCallActive() && isAppForeground() && isForegroundSessionOpen) {
                pendingConfirmReadbackCompleted = false
                speakAssistantText(readback)
            } else {
                pendingConfirmReadbackCompleted = true
                lastReadbackFinishedMs = System.currentTimeMillis()
                _state.value = VoiceInteractionState.AWAITING_CONFIRMATION
            }
            return
        }

        val cleanText = assistantText?.let { SpeechTextSanitizer.formatForSpeech(it) }.orEmpty()
        if (wasVoiceTurn && cleanText.isNotBlank() && !_isMuted.value && !isAgoraCallActive() && isAppForeground() && isForegroundSessionOpen) {
            speakAssistantText(cleanText)
        } else {
            _state.value = VoiceInteractionState.IDLE
        }
    }

    fun speakAssistantText(text: String) {
        val clean = SpeechTextSanitizer.formatForSpeech(text)
        if (clean.isBlank() || _isMuted.value || isAgoraCallActive() || !isAppForeground()) return

        // Strict echo/self-transcription prevention: tear down STT BEFORE speaking
        cancelRecognizerInternal()
        pendingDelayedListen?.let { mainHandler.removeCallbacks(it) }
        pendingDelayedListen = null

        if (!ttsInitialized || textToSpeech == null) {
            _state.value = if (activeReadbackConfirmation != null) {
                pendingConfirmReadbackCompleted = true
                lastReadbackFinishedMs = System.currentTimeMillis()
                VoiceInteractionState.AWAITING_CONFIRMATION
            } else {
                VoiceInteractionState.IDLE
            }
            return
        }

        requestAudioFocus(forRecording = false)
        val locale = resolveTtsLocale()
        runCatching { textToSpeech?.language = locale }
        ttsSpeakRequestMs = System.currentTimeMillis()
        _state.value = VoiceInteractionState.SPEAKING
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "he_tts_${System.currentTimeMillis()}")
        }
        val code = runCatching {
            textToSpeech?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, params.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID))
        }.getOrDefault(TextToSpeech.ERROR)
        if (code != TextToSpeech.SUCCESS) {
            releaseAudioFocus()
            _state.value = VoiceInteractionState.IDLE
        }
    }

    fun interruptPlayback() {
        val wasSpeaking = _state.value == VoiceInteractionState.SPEAKING || textToSpeech?.isSpeaking == true
        stopSpeakingInternal()
        if (wasSpeaking) {
            _state.value = VoiceInteractionState.INTERRUPTED
        }
    }

    fun abortInteractionToInterrupted(reason: String) {
        _continuousMode.value = false
        cancelRecognizerInternal()
        stopSpeakingInternal()
        _rmsLevel.value = 0f
        _voiceError.value = reason
        _state.value = VoiceInteractionState.INTERRUPTED
    }

    fun onAppBackgrounded() {
        isForegroundSessionOpen = false
        _continuousMode.value = false
        cancelRecognizerInternal()
        stopSpeakingInternal()
        _rmsLevel.value = 0f
        _state.value = VoiceInteractionState.IDLE
    }

    fun clearConfirmationState() {
        activeReadbackConfirmation = null
        pendingConfirmReadbackCompleted = false
        if (_state.value == VoiceInteractionState.AWAITING_CONFIRMATION) {
            _state.value = VoiceInteractionState.IDLE
        }
    }

    fun stopAll() {
        pendingDelayedListen?.let { mainHandler.removeCallbacks(it) }
        pendingDelayedListen = null
        _continuousMode.value = false
        cancelRecognizerInternal()
        stopSpeakingInternal()
        duplicateGuard.reset()
        _partialTranscript.value = ""
        _finalEditableTranscript.value = ""
        _rmsLevel.value = 0f
        _voiceError.value = null
        activeReadbackConfirmation = null
        pendingConfirmReadbackCompleted = false
        _state.value = VoiceInteractionState.IDLE
    }

    fun destroy() {
        stopAll()
        runCatching { textToSpeech?.shutdown() }
        textToSpeech = null
        ttsInitialized = false
    }

    private fun scheduleAutoListenAfterSpeech() {
        val nextListen = Runnable {
            if (_continuousMode.value && isForegroundSessionOpen && isAppForeground() && !isAgoraCallActive() && !_isMuted.value) {
                startListening(autoSendFinal = true)
            }
        }
        pendingDelayedListen = nextListen
        mainHandler.postDelayed(nextListen, 450L)
    }

    private fun cancelRecognizerInternal() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun stopSpeakingInternal() {
        runCatching { textToSpeech?.stop() }
        releaseAudioFocus()
    }

    private fun requestAudioFocus(forRecording: Boolean): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val gain = if (forRecording) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            val req = AudioFocusRequest.Builder(gain)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            activeFocusRequest = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) ==
                AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun releaseAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeFocusRequest?.let { req ->
                runCatching { am.abandonAudioFocusRequest(req) }
            }
            activeFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(audioFocusListener) }
        }
    }
}
