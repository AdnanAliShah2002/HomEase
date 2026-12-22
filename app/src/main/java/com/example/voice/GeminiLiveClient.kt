package com.example.voice

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.ConciergeBookingSnapshot
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeDraftPlan
import com.example.data.remote.ConciergeOfferSnapshot
import com.example.data.remote.ConciergeRemoteService
import com.example.data.remote.ProviderOnboardingDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiLiveClient"

data class GeminiLiveMarketplaceUpdate(
    val conversationId: String? = null,
    val draft: ConciergeDraftPlan? = null,
    val pendingConfirmation: ConciergeConfirmationCard? = null,
    val requiresAddressModal: Boolean = false,
    val addressModalMode: String? = null,
    val staleConfirmationsInvalidated: Boolean = false,
    val offers: List<ConciergeOfferSnapshot>? = null,
    val bookings: List<ConciergeBookingSnapshot>? = null,
    val aiEnabled: Boolean? = null,
    val actionsEnabled: Boolean? = null,
    val smartBookingEnabled: Boolean? = null
)

data class GeminiLiveAddressSaveResult(
    val draft: ConciergeDraftPlan? = null,
    val pendingConfirmation: ConciergeConfirmationCard? = null,
    val staleInvalidated: Boolean = false
)

data class GeminiLiveProviderOnboardingUpdate(
    val conversationId: String? = null,
    val draft: ProviderOnboardingDraft? = null,
    val missingFields: List<String> = emptyList(),
    val requestedDocumentTarget: String? = null,
    val requestedDocumentSourceHint: String? = null,
    val requestLocationPin: Boolean = false
)

/**
 * Bidirectional streaming Gemini Live (`gemini-live-1`) WebSocket client for HomEase.
 * Connects using short-lived server-minted ephemeral tokens from `gemini-live-session`,
 * streams 16kHz PCM audio in and 24kHz PCM audio out, and executes allowlisted marketplace tools
 * deterministically on Supabase.
 */
class GeminiLiveClient(
    context: Context,
    private val conciergeService: ConciergeRemoteService,
    private val isAgoraCallActive: () -> Boolean,
    private val isAppForeground: () -> Boolean,
    private val onMarketplaceUpdated: (GeminiLiveMarketplaceUpdate) -> Unit,
    private val onTurnCommitted: (userText: String, assistantText: String) -> Unit,
    private val onFallbackRequested: (reason: String) -> Unit
) {
    private val baseUrl = CategoryDetectionRemoteService.SUPABASE_URL
    private val anonKey = CategoryDetectionRemoteService.SUPABASE_ANON_KEY
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val audioEngine = GeminiLiveAudioEngine(
        context = context,
        onCapturedPcm16k = { pcm -> sendAudioChunk(pcm) },
        onAudioFocusLost = {
            scope.launch(Dispatchers.Main) {
                interruptOrPause("Audio focus switched to another call or app.")
            }
        }
    )

    private val _state = MutableStateFlow(VoiceInteractionState.IDLE)
    val state: StateFlow<VoiceInteractionState> = _state.asStateFlow()

    private val _isSessionConnected = MutableStateFlow(false)
    val isSessionConnected: StateFlow<Boolean> = _isSessionConnected.asStateFlow()

    private val _liveUserTranscript = MutableStateFlow("")
    val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

    private val _liveAssistantTranscript = MutableStateFlow("")
    val liveAssistantTranscript: StateFlow<String> = _liveAssistantTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _liveError = MutableStateFlow<String?>(null)
    val liveError: StateFlow<String?> = _liveError.asStateFlow()

    private val _fallbackModeActive = MutableStateFlow(false)
    val fallbackModeActive: StateFlow<Boolean> = _fallbackModeActive.asStateFlow()

    private var webSocket: WebSocket? = null
    private var sessionJob: Job? = null
    private var expiryWatchJob: Job? = null

    private var activeConversationId: String? = null
    private var activeJwtProvider: (suspend () -> String?)? = null
    private var latestCityArea: String? = null
    private var latestFullAddress: String? = null
    private var latestLat: Double? = null
    private var latestLng: Double? = null
    private var latestLanguage: String = "en"
    private var activeAssistantRole: String = "customer"
    private var currentSetupRequired = false
    private var currentLiveSetupJson: JSONObject? = null
    private var hasPendingConfirmation = false

    var onProviderOnboardingUpdated: (GeminiLiveProviderOnboardingUpdate) -> Unit = {}
    var onboardingStateProvider: () -> JSONObject = { JSONObject() }

    init {
        scope.launch {
            combine(audioEngine.inputRms, audioEngine.outputRms) { inRms, outRms ->
                maxOf(inRms, outRms)
            }.collect { combined ->
                _rmsLevel.value = combined
            }
        }
    }

    fun hasMicPermission(): Boolean = audioEngine.hasRecordPermission()

    fun startLiveSession(
        conversationId: String?,
        cityArea: String?,
        fullAddress: String?,
        lat: Double?,
        lng: Double?,
        language: String,
        accessTokenProvider: suspend () -> String?
    ) {
        if (isAgoraCallActive() || !isAppForeground()) {
            _state.value = VoiceInteractionState.INTERRUPTED
            _liveError.value = "Finish the active voice call before starting Live Concierge."
            return
        }
        if (!hasMicPermission()) {
            _state.value = VoiceInteractionState.ERROR_RECOVERY
            _liveError.value = "Microphone permission is needed for live conversation."
            return
        }

        stopSession(keepError = false)
        activeAssistantRole = "customer"
        activeJwtProvider = accessTokenProvider
        activeConversationId = conversationId
        latestCityArea = cityArea
        latestFullAddress = fullAddress
        latestLat = lat
        latestLng = lng
        latestLanguage = language
        _fallbackModeActive.value = false
        _liveError.value = null
        _liveUserTranscript.value = ""
        _liveAssistantTranscript.value = ""
        _state.value = VoiceInteractionState.UNDERSTANDING

        sessionJob = scope.launch {
            val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey }
            if (jwt == null) {
                triggerFallback("Please sign in with WhatsApp to use Live Concierge.")
                return@launch
            }

            val reqJson = JSONObject().apply {
                put("mode", "create_session")
                put("language", language)
                if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
                if (!cityArea.isNullOrBlank()) put("city_area", cityArea)
                if (!fullAddress.isNullOrBlank()) put("full_address", fullAddress)
                if (lat != null && !lat.isNaN()) put("lat", lat)
                if (lng != null && !lng.isNaN()) put("lng", lng)
            }

            val res = postEdgeJson(jwt, reqJson)
            if (res == null || res.first !in 200..299 || !res.second.optBoolean("success", false)) {
                val msg = res?.second?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "Live voice unavailable right now. Text concierge is ready."
                triggerFallback(msg)
                return@launch
            }

            val payload = res.second
            val wsUrl = payload.optString("ws_url", "").trim()
            if (wsUrl.isBlank()) {
                triggerFallback("Live voice endpoint unavailable. Switched to text concierge.")
                return@launch
            }

            val convObj = payload.optJSONObject("conversation")
            val resolvedConvId = convObj?.optString("id")?.takeIf { it.isNotBlank() } ?: activeConversationId
            activeConversationId = resolvedConvId
            currentSetupRequired = payload.optBoolean("setup_required", false)
            currentLiveSetupJson = payload.optJSONObject("live_setup")

            val initialDraft = payload.optJSONObject("draft")?.let { conciergeService.parseDraft(it) }
            val initialConfirm = payload.optJSONObject("pending_confirmation")?.let { conciergeService.parseConfirmation(it) }
            hasPendingConfirmation = initialConfirm != null
            val initialBookings = conciergeService.parseBookingList(payload.optJSONArray("bookings"))

            scope.launch(Dispatchers.Main) {
                onMarketplaceUpdated(
                    GeminiLiveMarketplaceUpdate(
                        conversationId = resolvedConvId,
                        draft = initialDraft,
                        pendingConfirmation = initialConfirm,
                        bookings = initialBookings.takeIf { it.isNotEmpty() },
                        aiEnabled = payload.optBoolean("ai_enabled", true),
                        actionsEnabled = payload.optBoolean("actions_enabled", true),
                        smartBookingEnabled = payload.optBoolean("smart_booking_enabled", true)
                    )
                )
            }

            openWebSocket(wsUrl)
        }
    }

    fun startProviderOnboardingSession(
        conversationId: String?,
        seedDraft: JSONObject,
        isResubmission: Boolean,
        rejectionReason: String?,
        language: String,
        accessTokenProvider: suspend () -> String?
    ) {
        if (isAgoraCallActive() || !isAppForeground()) {
            _state.value = VoiceInteractionState.INTERRUPTED
            _liveError.value = "Finish the active call before starting voice onboarding."
            return
        }
        if (!hasMicPermission()) {
            _state.value = VoiceInteractionState.ERROR_RECOVERY
            _liveError.value = "Microphone permission is needed for voice onboarding."
            return
        }

        stopSession(keepError = false)
        activeAssistantRole = "provider_onboarding"
        activeJwtProvider = accessTokenProvider
        activeConversationId = conversationId
        latestLanguage = language
        _fallbackModeActive.value = false
        _liveError.value = null
        _liveUserTranscript.value = ""
        _liveAssistantTranscript.value = ""
        _state.value = VoiceInteractionState.UNDERSTANDING

        sessionJob = scope.launch {
            val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey }
            if (jwt == null) {
                triggerFallback("Please sign in with WhatsApp to start voice onboarding.")
                return@launch
            }
            val reqJson = JSONObject().apply {
                put("mode", "create_session")
                put("assistant_role", "provider_onboarding")
                put("language", language)
                put("onboarding_draft", seedDraft)
                put("is_resubmission", isResubmission)
                if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
                if (!rejectionReason.isNullOrBlank()) put("rejection_reason", rejectionReason)
            }
            val res = postEdgeJson(jwt, reqJson)
            if (res == null || res.first !in 200..299 || !res.second.optBoolean("success", false)) {
                triggerFallback("Voice onboarding unavailable right now. Continue using the step-by-step form below.")
                return@launch
            }
            val payload = res.second
            val wsUrl = payload.optString("ws_url", "").trim()
            if (wsUrl.isBlank()) {
                triggerFallback("Live voice endpoint unavailable.")
                return@launch
            }
            val convObj = payload.optJSONObject("conversation")
            val resolvedConvId = convObj?.optString("id")?.takeIf { it.isNotBlank() } ?: activeConversationId
            activeConversationId = resolvedConvId
            currentSetupRequired = payload.optBoolean("setup_required", false)
            currentLiveSetupJson = payload.optJSONObject("live_setup")

            val parsedDraft = payload.optJSONObject("onboarding_draft")?.let { parseOnboardingDraft(it) }
            val missing = parseStringList(payload.optJSONArray("missing_fields"))
            scope.launch(Dispatchers.Main) {
                onProviderOnboardingUpdated(
                    GeminiLiveProviderOnboardingUpdate(
                        conversationId = resolvedConvId,
                        draft = parsedDraft,
                        missingFields = missing
                    )
                )
            }
            openWebSocket(wsUrl)
        }
    }

    suspend fun syncOnboardingState(
        draft: JSONObject,
        archive: Boolean = false,
        accessTokenProvider: suspend () -> String?
    ) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey } ?: return@withContext
        val req = JSONObject().apply {
            put("mode", "sync_onboarding_state")
            put("assistant_role", "provider_onboarding")
            put("onboarding_draft", draft)
            put("archive", archive)
            if (!activeConversationId.isNullOrBlank()) put("conversation_id", activeConversationId)
        }
        val res = postEdgeJson(jwt, req)
        if (res != null && res.first in 200..299) {
            res.second.optString("conversation_id").takeIf { it.isNotBlank() }?.let { activeConversationId = it }
        }
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() && it != "null" }?.let { add(it) }
            }
        }
    }

    private fun parseOnboardingDraft(obj: JSONObject): ProviderOnboardingDraft {
        fun clean(k: String): String? = obj.optString(k, "").takeIf { it.isNotBlank() && !it.equals("null", true) }
        return ProviderOnboardingDraft(
            fullName = clean("full_name"),
            hasCnicNumber = obj.optBoolean("has_cnic_number", false),
            hasDateOfBirth = obj.optBoolean("has_date_of_birth", false),
            cityArea = clean("city_area"),
            homeAddress = clean("home_address"),
            lat = if (obj.has("lat") && !obj.isNull("lat")) obj.optDouble("lat") else null,
            lng = if (obj.has("lng") && !obj.isNull("lng")) obj.optDouble("lng") else null,
            serviceCategories = parseStringList(obj.optJSONArray("service_categories")),
            yearsOfExperience = if (obj.has("years_of_experience") && !obj.isNull("years_of_experience")) obj.optInt("years_of_experience") else null,
            serviceRadiusKm = if (obj.has("service_radius_km") && !obj.isNull("service_radius_km")) obj.optInt("service_radius_km") else null,
            businessName = clean("business_name"),
            bio = clean("bio"),
            referenceName = clean("reference_name"),
            payoutMethod = clean("payout_method"),
            hasPayoutAccountNumber = obj.optBoolean("has_payout_account_number", false),
            focusedCard = clean("focused_card") ?: "identity",
            hasProfilePhoto = obj.optBoolean("has_profile_photo", false),
            hasCnicFront = obj.optBoolean("has_cnic_front", false),
            hasCnicBack = obj.optBoolean("has_cnic_back", false),
            hasBusinessPhoto = obj.optBoolean("has_business_photo", false)
        )
    }

    private fun openWebSocket(wsUrl: String) {
        val request = Request.Builder().url(wsUrl).build()
        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Gemini Live WebSocket opened")
                if (currentSetupRequired && currentLiveSetupJson != null) {
                    val setupFrame = JSONObject().apply {
                        put("setup", currentLiveSetupJson)
                    }
                    webSocket.send(setupFrame.toString())
                } else {
                    startAudioAndReady(webSocket)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerJson(webSocket, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleServerJson(webSocket, bytes.utf8())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Gemini Live WS failure: ${t.message} code=${response?.code}")
                val wasConnected = _isSessionConnected.value
                cleanupSocketAndAudio()
                if (!wasConnected) {
                    triggerFallback("Live voice could not connect. Switched cleanly to text concierge.")
                } else {
                    _state.value = VoiceInteractionState.ERROR_RECOVERY
                    _liveError.value = "Voice connection interrupted. Tap orb to reconnect or use text."
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Gemini Live WS closed: $code $reason")
                cleanupSocketAndAudio()
                if (_state.value != VoiceInteractionState.ERROR_RECOVERY && _state.value != VoiceInteractionState.INTERRUPTED) {
                    _state.value = VoiceInteractionState.IDLE
                }
            }
        })

        expiryWatchJob?.cancel()
        expiryWatchJob = scope.launch {
            delay(4 * 60 * 1000L + 30 * 1000L) // Refresh/close gracefully before 5m token expiry
            if (_isSessionConnected.value) {
                _liveError.value = "Voice session time limit reached. Tap orb to start a fresh session."
                stopSession(keepError = true)
            }
        }
    }

    private fun startAudioAndReady(ws: WebSocket) {
        if (!audioEngine.startSessionAudio()) {
            triggerFallback("Microphone could not start. Continue typing below.")
            runCatching { ws.close(1000, "audio_init_failed") }
            return
        }
        audioEngine.setSpeakerMuted(_isMuted.value)
        audioEngine.setMicPaused(_isMuted.value)
        _isSessionConnected.value = true
        _state.value = if (_isMuted.value) VoiceInteractionState.IDLE else VoiceInteractionState.LISTENING
    }

    private fun handleServerJson(ws: WebSocket, raw: String) {
        val msg = runCatching { JSONObject(raw) }.getOrNull() ?: return

        if (msg.has("setupComplete")) {
            startAudioAndReady(ws)
            return
        }

        msg.optJSONObject("error")?.let { err ->
            val errMsg = err.optString("message", "Live voice session error.")
            Log.w(TAG, "Gemini Live server error: $errMsg")
            cleanupSocketAndAudio()
            triggerFallback("Live voice temporarily unavailable. Text concierge ready.")
            return
        }

        msg.optJSONObject("toolCall")?.let { tc ->
            val calls = tc.optJSONArray("functionCalls")
            if (calls != null && calls.length() > 0) {
                _state.value = VoiceInteractionState.PREPARING_ACTION
                executeToolCalls(ws, calls)
            }
        }

        msg.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                audioEngine.interruptPlayback()
                _liveAssistantTranscript.value = ""
                if (_isSessionConnected.value && !_isMuted.value) {
                    _state.value = VoiceInteractionState.LISTENING
                }
                return
            }

            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { chunk ->
                val combined = (_liveUserTranscript.value + chunk).trimStart()
                _liveUserTranscript.value = sanitizeLiveText(combined)
                if (!audioEngine.isPlayingOutput.value) {
                    _state.value = VoiceInteractionState.LISTENING
                }
            }

            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { chunk ->
                val combined = (_liveAssistantTranscript.value + chunk).trimStart()
                _liveAssistantTranscript.value = sanitizeLiveText(combined)
            }

            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                var receivedAudio = false
                for (i in 0 until parts.length()) {
                    val p = parts.optJSONObject(i) ?: continue
                    val inline = p.optJSONObject("inlineData")
                    if (inline != null) {
                        val mime = inline.optString("mimeType", "")
                        val dataB64 = inline.optString("data", "")
                        if (mime.startsWith("audio/pcm") && dataB64.isNotEmpty()) {
                            val pcmBytes = runCatching { Base64.decode(dataB64, Base64.DEFAULT) }.getOrNull()
                            if (pcmBytes != null && pcmBytes.isNotEmpty()) {
                                audioEngine.enqueueOutputPcm24k(pcmBytes)
                                receivedAudio = true
                            }
                        }
                    } else if (p.has("text")) {
                        val txt = p.optString("text", "").trim()
                        if (txt.isNotEmpty() && _liveAssistantTranscript.value.isBlank()) {
                            _liveAssistantTranscript.value = sanitizeLiveText(txt)
                        }
                    }
                }
                if (receivedAudio && !_isMuted.value) {
                    _state.value = VoiceInteractionState.SPEAKING
                }
            }

            if (sc.optBoolean("turnComplete", false)) {
                val uText = sanitizeLiveText(_liveUserTranscript.value.trim())
                val aText = sanitizeLiveText(_liveAssistantTranscript.value.trim())
                if (uText.isNotEmpty() || aText.isNotEmpty()) {
                    val capturedU = uText
                    val capturedA = aText
                    _liveUserTranscript.value = ""
                    _liveAssistantTranscript.value = ""
                    scope.launch(Dispatchers.Main) {
                        onTurnCommitted(capturedU, capturedA)
                    }
                    persistVoiceTurnAsync(capturedU, capturedA)
                }
                if (_isSessionConnected.value) {
                    _state.value = when {
                        hasPendingConfirmation -> VoiceInteractionState.AWAITING_CONFIRMATION
                        _isMuted.value -> VoiceInteractionState.IDLE
                        else -> VoiceInteractionState.LISTENING
                    }
                }
            }
        }
    }

    private fun executeToolCalls(ws: WebSocket, functionCalls: JSONArray) {
        scope.launch {
            val jwt = activeJwtProvider?.invoke()?.takeIf { it.isNotBlank() && it != anonKey }
            val responses = JSONArray()
            for (i in 0 until functionCalls.length()) {
                val call = functionCalls.optJSONObject(i) ?: continue
                val callId = call.optString("id", UUID.randomUUID().toString())
                val toolName = call.optString("name", "")
                val args = call.optJSONObject("args") ?: JSONObject()

                var responsePayload = JSONObject().put("error", "Authentication expired.")
                if (jwt != null && toolName.isNotBlank()) {
                    val body = JSONObject().apply {
                        put("mode", "execute_tool")
                        put("assistant_role", activeAssistantRole)
                        put("tool_name", toolName)
                        put("arguments", args)
                        put("language", latestLanguage)
                        if (!activeConversationId.isNullOrBlank()) put("conversation_id", activeConversationId)
                        if (activeAssistantRole == "provider_onboarding") {
                            put("onboarding_state", onboardingStateProvider())
                        } else {
                            if (!latestCityArea.isNullOrBlank()) put("city_area", latestCityArea)
                            if (!latestFullAddress.isNullOrBlank()) put("full_address", latestFullAddress)
                            if (latestLat != null && !latestLat!!.isNaN()) put("lat", latestLat)
                            if (latestLng != null && !latestLng!!.isNaN()) put("lng", latestLng)
                        }
                    }
                    val res = postEdgeJson(jwt, body)
                    if (res != null && res.first in 200..299 && res.second.optBoolean("success", false)) {
                        val json = res.second
                        responsePayload = json.optJSONObject("tool_response") ?: JSONObject().put("ok", true)
                        val convId = json.optString("conversation_id").takeIf { it.isNotBlank() } ?: activeConversationId
                        activeConversationId = convId

                        if (activeAssistantRole == "provider_onboarding") {
                            val onboardingDraft = json.optJSONObject("onboarding_draft")?.let { parseOnboardingDraft(it) }
                            val missing = parseStringList(json.optJSONArray("missing_fields"))
                            val docTarget = json.optString("requested_document_target", "").takeIf { it.isNotBlank() && !it.equals("null", true) }
                            val docHint = json.optString("requested_document_source_hint", "").takeIf { it.isNotBlank() && !it.equals("null", true) }
                            val pinReq = json.optBoolean("request_location_pin", false)
                            scope.launch(Dispatchers.Main) {
                                onProviderOnboardingUpdated(
                                    GeminiLiveProviderOnboardingUpdate(
                                        conversationId = convId,
                                        draft = onboardingDraft,
                                        missingFields = missing,
                                        requestedDocumentTarget = docTarget,
                                        requestedDocumentSourceHint = docHint,
                                        requestLocationPin = pinReq
                                    )
                                )
                            }
                        } else {
                            val draft = json.optJSONObject("draft")?.let { conciergeService.parseDraft(it) }
                            if (draft != null) syncActiveLocationFromDraft(draft)
                            val confirm = json.optJSONObject("pending_confirmation")?.let { conciergeService.parseConfirmation(it) }
                            hasPendingConfirmation = confirm != null
                            val modalMode = json.optString("address_modal_mode", "").takeIf { it.isNotBlank() }
                                ?: responsePayload.optString("address_modal_mode", "").takeIf { it.isNotBlank() }
                            val missingField = responsePayload.optString("missing", "")
                            val needsAddr = json.optBoolean("requires_address_modal", false) ||
                                missingField == "full_address" ||
                                missingField == "address_confirmation"
                            val staleInvalidated = json.optBoolean("stale_confirmations_invalidated", false) ||
                                responsePayload.optBoolean("stale_confirmations_invalidated", false)
                            val offers = json.optJSONArray("offers")?.let { conciergeService.parseOfferList(it) }
                            val bookings = json.optJSONArray("bookings")?.let { conciergeService.parseBookingList(it) }

                            scope.launch(Dispatchers.Main) {
                                onMarketplaceUpdated(
                                    GeminiLiveMarketplaceUpdate(
                                        conversationId = convId,
                                        draft = draft,
                                        pendingConfirmation = confirm,
                                        requiresAddressModal = needsAddr,
                                        addressModalMode = modalMode,
                                        staleConfirmationsInvalidated = staleInvalidated,
                                        offers = offers,
                                        bookings = bookings
                                    )
                                )
                            }
                        }
                    } else {
                        responsePayload = JSONObject().put(
                            "error",
                            res?.second?.optString("error")?.takeIf { it.isNotBlank() } ?: "Tool execution failed."
                        )
                    }
                }

                responses.put(
                    JSONObject().apply {
                        put("id", callId)
                        put("name", toolName)
                        put("response", JSONObject().put("output", responsePayload))
                    }
                )
            }

            val toolRespFrame = JSONObject().apply {
                put("toolResponse", JSONObject().put("functionResponses", responses))
            }
            ws.send(toolRespFrame.toString())
        }
    }

    private fun persistVoiceTurnAsync(userText: String, assistantText: String) {
        val convId = activeConversationId ?: return
        val safeUser = sanitizeLiveText(userText)
        val safeAssistant = sanitizeLiveText(assistantText)
        scope.launch {
            val jwt = activeJwtProvider?.invoke()?.takeIf { it.isNotBlank() && it != anonKey } ?: return@launch
            val req = JSONObject().apply {
                put("mode", "log_turn")
                put("assistant_role", activeAssistantRole)
                put("conversation_id", convId)
                put("user_text", safeUser)
                put("assistant_text", safeAssistant)
                put("turn_id", UUID.randomUUID().toString())
            }
            postEdgeJson(jwt, req)
        }
    }

    private fun syncActiveLocationFromDraft(draft: ConciergeDraftPlan) {
        draft.fullAddress?.takeIf { it.isNotBlank() }?.let { latestFullAddress = it }
        draft.cityArea?.takeIf { it.isNotBlank() }?.let { latestCityArea = it }
        latestLat = draft.lat
        latestLng = draft.lng
    }

    suspend fun saveDraftAddress(
        conversationId: String?,
        cityArea: String,
        fullAddress: String,
        lat: Double?,
        lng: Double?,
        confirmExisting: Boolean = false,
        accessTokenProvider: suspend () -> String?
    ): GeminiLiveAddressSaveResult? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey } ?: return@withContext null
        val req = JSONObject().apply {
            put("mode", "set_draft_address")
            put("confirm_existing", confirmExisting)
            if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
            if (cityArea.isNotBlank()) put("city_area", cityArea)
            if (fullAddress.isNotBlank()) put("full_address", fullAddress)
            if (lat != null && !lat.isNaN()) put("lat", lat)
            if (lng != null && !lng.isNaN()) put("lng", lng)
        }
        val res = postEdgeJson(jwt, req) ?: return@withContext null
        if (res.first in 200..299 && res.second.optBoolean("success", false)) {
            res.second.optString("conversation_id").takeIf { it.isNotBlank() }?.let { activeConversationId = it }
            val parsedDraft = res.second.optJSONObject("draft")?.let { conciergeService.parseDraft(it) }
            if (parsedDraft != null) syncActiveLocationFromDraft(parsedDraft)
            val pendingConf = res.second.optJSONObject("pending_confirmation")?.let { conciergeService.parseConfirmation(it) }
            hasPendingConfirmation = pendingConf != null
            return@withContext GeminiLiveAddressSaveResult(
                draft = parsedDraft,
                pendingConfirmation = pendingConf,
                staleInvalidated = res.second.optBoolean("stale_confirmations_invalidated", false)
            )
        }
        null
    }

    fun sendAudioChunk(pcm16k: ByteArray) {
        val ws = webSocket ?: return
        if (!_isSessionConnected.value || _isMuted.value) return
        val b64 = Base64.encodeToString(pcm16k, Base64.NO_WRAP)
        val chunk = JSONObject().apply {
            put("mimeType", "audio/pcm;rate=16000")
            put("data", b64)
        }
        val frame = JSONObject().apply {
            put(
                "realtimeInput",
                JSONObject().put("mediaChunks", JSONArray().put(chunk))
            )
        }
        ws.send(frame.toString())
    }

    fun sendLiveTextTurn(text: String) {
        val clean = sanitizeLiveText(text.trim())
        val ws = webSocket ?: return
        if (!_isSessionConnected.value || clean.isEmpty()) return
        audioEngine.interruptPlayback()
        _liveUserTranscript.value = clean
        val part = JSONObject().put("text", clean)
        val turn = JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(part))
        }
        val frame = JSONObject().apply {
            put(
                "clientContent",
                JSONObject()
                    .put("turns", JSONArray().put(turn))
                    .put("turnComplete", true)
            )
        }
        _state.value = VoiceInteractionState.UNDERSTANDING
        ws.send(frame.toString())
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        audioEngine.setMicPaused(next)
        audioEngine.setSpeakerMuted(next)
        if (_isSessionConnected.value) {
            _state.value = if (next) VoiceInteractionState.IDLE else VoiceInteractionState.LISTENING
        }
        return next
    }

    fun interruptPlayback() {
        audioEngine.interruptPlayback()
        if (_isSessionConnected.value && !_isMuted.value) {
            _state.value = VoiceInteractionState.LISTENING
        }
    }

    fun interruptOrPause(reason: String) {
        stopSession(keepError = false)
        _state.value = VoiceInteractionState.INTERRUPTED
        _liveError.value = reason
    }

    fun stopSession(keepError: Boolean = false) {
        sessionJob?.cancel()
        sessionJob = null
        expiryWatchJob?.cancel()
        expiryWatchJob = null
        cleanupSocketAndAudio()
        _state.value = VoiceInteractionState.IDLE
        _liveUserTranscript.value = ""
        _liveAssistantTranscript.value = ""
        if (!keepError) _liveError.value = null
    }

    private fun cleanupSocketAndAudio() {
        _isSessionConnected.value = false
        runCatching { webSocket?.close(1000, "session_ended") }
        webSocket = null
        audioEngine.stopAll()
    }

    private fun triggerFallback(reason: String) {
        _fallbackModeActive.value = true
        _liveError.value = reason
        _state.value = VoiceInteractionState.ERROR_RECOVERY
        scope.launch(Dispatchers.Main) {
            onFallbackRequested(reason)
        }
    }

    private fun postEdgeJson(jwt: String, body: JSONObject): Pair<Int, JSONObject>? {
        val req = Request.Builder()
            .url("$baseUrl/functions/v1/gemini-live-session")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return try {
            httpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
                res.code to json
            }
        } catch (e: Exception) {
            Log.w(TAG, "postEdgeJson failed: ${e.message}")
            null
        }
    }

    private fun sanitizeLiveText(text: String): String {
        val normalized = stripUnsupportedDevanagari(text)
        return if (activeAssistantRole == "provider_onboarding") {
            redactSensitiveOnboardingText(normalized)
        } else {
            normalized
        }
    }

    private fun stripUnsupportedDevanagari(text: String): String {
        // Ensure Devanagari codepoints (U+0900..U+097F) never leak into Urdu UI display
        return text.replace(Regex("[\u0900-\u097F]+"), " ").replace(Regex("\\s{2,}"), " ")
    }

    companion object {
        internal fun redactSensitiveOnboardingText(raw: String): String {
            if (raw.isEmpty()) return ""
            val text = raw
                .replace(Regex("(?<![A-Za-z0-9])PK\\d{2}[A-Z0-9]{10,24}(?![A-Za-z0-9])", RegexOption.IGNORE_CASE), "[ACCOUNT_REDACTED]")
                .replace(Regex("(?<!\\d)(?:19|20)\\d{2}[-/](?:0?[1-9]|1[0-2])[-/](?:0?[1-9]|[12]\\d|3[01])(?!\\d)"), "[DOB_REDACTED]")
                .replace(Regex("(?<!\\d)(?:0?[1-9]|[12]\\d|3[01])[-/](?:0?[1-9]|1[0-2])[-/](?:19|20)\\d{2}(?!\\d)"), "[DOB_REDACTED]")
                .replace(
                    Regex(
                        "(?<!\\d)(?:0?[1-9]|[12]\\d|3[01])\\s+(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+(?:19|20)\\d{2}(?!\\d)",
                        RegexOption.IGNORE_CASE
                    ),
                    "[DOB_REDACTED]"
                )
                .replace(
                    Regex(
                        "(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+(?:0?[1-9]|[12]\\d|3[01]),?\\s+(?:19|20)\\d{2}(?!\\d)",
                        RegexOption.IGNORE_CASE
                    ),
                    "[DOB_REDACTED]"
                )

            val sb = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                val ch = text[i]
                val isPlusBeforeDigit = ch == '+' && i + 1 < text.length && text[i + 1].isDigit()
                if (!ch.isDigit() && !isPlusBeforeDigit) {
                    sb.append(ch)
                    i += 1
                    continue
                }
                var j = if (isPlusBeforeDigit) i + 1 else i
                var digitCount = 0
                while (j < text.length) {
                    val c = text[j]
                    if (c.isDigit()) {
                        digitCount += 1
                        j += 1
                    } else if ((c == '-' || c == ' ') && j + 1 < text.length && text[j + 1].isDigit()) {
                        j += 1
                    } else {
                        break
                    }
                }
                when {
                    digitCount == 13 -> sb.append("[CNIC_REDACTED]")
                    digitCount >= 10 -> sb.append("[ACCOUNT_REDACTED]")
                    else -> sb.append(text, i, j)
                }
                i = j
            }
            return sb.toString()
        }
    }
}
