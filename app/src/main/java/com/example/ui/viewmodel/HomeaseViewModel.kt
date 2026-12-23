package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.db.JobMessageEntity
import com.example.data.db.JobOfferEntity
import com.example.data.db.ServiceRequestEntity
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.model.HomeMemoryEngine
import com.example.data.model.JobMessage
import com.example.data.model.MobileAppTheme
import com.example.data.model.ProviderLocation
import com.example.data.model.UserRole
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.CategoryDetectionResult
import com.example.data.remote.ConciergeBookingSnapshot
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeDraftPlan
import com.example.data.remote.ConciergeGateway
import com.example.data.remote.ConciergeMessage
import com.example.data.remote.ConciergeNavigationHint
import com.example.data.remote.ConciergeOfferSnapshot
import com.example.data.remote.ConciergeRemoteService
import com.example.data.remote.DispatchProgressSnapshot
import com.example.data.remote.ProviderDashboardSummary
import com.example.data.remote.ProviderOnboardingDraft
import com.example.data.remote.ProviderRankedOpportunity
import com.example.data.remote.SmartBookingPolicyConfig
import com.example.data.remote.SmartBookingPolicySnapshot
import com.example.voice.VoiceCapabilities
import com.example.voice.GeminiLiveClient
import com.example.voice.VoiceConciergeController
import com.example.voice.VoiceInteractionState
import com.example.voice.VoiceLanguageMode
import com.example.voice.VoiceLatencyMetrics
import com.example.data.remote.FirebasePhoneAuthService
import com.example.data.remote.HomEaseSupabaseClient
import com.example.data.remote.OtpRemoteService
import com.example.data.remote.OtpVerifyResult
import com.example.data.remote.PhoneAuthStartResult
import com.example.data.remote.ProviderRemoteService
import com.example.data.remote.RealtimeChannel
import com.example.data.remote.SessionExpiredException
import com.example.data.remote.SupabaseSession
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.example.data.repository.HomeaseRepository
import com.example.data.theme.LocalThemeStore
import com.example.service.AgoraVoiceManager
import com.example.service.CallState
import com.example.service.ProviderLocationService
import com.example.util.GeoapifyService
import com.example.util.LocationHelper
import com.example.util.SessionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import com.google.firebase.messaging.FirebaseMessaging

data class IncomingCallInfo(
    val jobId: String,
    val channelName: String,
    val callerName: String,
    val callerRole: String,
    val callerPhone: String,
    val callSessionId: String = ""
)

data class InAppMessageNotification(
    val id: String = UUID.randomUUID().toString(),
    val jobId: String,
    val senderName: String,
    val senderRole: String,
    val messageText: String,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class AppNavDestination {
    SPLASH,
    LANGUAGE_SELECT,
    ROLE_SELECT,
    AUTH_CHOICE,
    PHONE_ENTRY,
    OTP_VERIFICATION,
    CUSTOMER_REGISTRATION,
    PROVIDER_REGISTRATION,
    CUSTOMER_HOME,
    PROVIDER_HOME,
    CUSTOMER_REQUEST_FLOW,
    PROVIDER_JOB_ACCEPT,
    CUSTOMER_LIVE_TRACKING,
    JOB_CHAT,
    IN_CALL,
    LIQUID_GLASS_SHOWCASE
}

class HomeaseViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = HomeaseRepository(AppDatabase.getDatabase(application))
    private val sessionManager = SessionManager(application)
    private val firebasePhoneAuthService = FirebasePhoneAuthService(application)
    private var firebaseVerificationId: String? = null
    private var firebaseResendToken: PhoneAuthProvider.ForceResendingToken? = null
    // Monotonic attempt token prevents stale/concurrent OTP callbacks from authenticating the wrong session
    private val authAttemptSeq = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile
    private var lastOtpSentEpochMs: Long = 0L
    private val bookingIdempotencyStore = com.example.data.remote.BookingIdempotencyStore(
        com.example.data.remote.SharedPrefsIdempotencyStore(
            application.getSharedPreferences("homease_booking_idempotency", Context.MODE_PRIVATE)
        )
    )
    private val providerRemoteService = ProviderRemoteService(application)
    private val supabaseClient = HomEaseSupabaseClient.getInstance(application)
    private val categoryDetectionService = CategoryDetectionRemoteService()
    private val conciergeService: ConciergeGateway = ConciergeRemoteService()
    private val conciergePrefs = application.getSharedPreferences("homease_concierge", Context.MODE_PRIVATE)
    private val localThemeStore = LocalThemeStore(application)
    private val agoraVoiceManager = AgoraVoiceManager.getInstance(application)

    val callState: StateFlow<CallState> = agoraVoiceManager.callState

    private val _incomingCall = MutableStateFlow<IncomingCallInfo?>(null)
    val incomingCall: StateFlow<IncomingCallInfo?> = _incomingCall.asStateFlow()

    private val _inAppMessageNotification = MutableStateFlow<InAppMessageNotification?>(null)
    val inAppMessageNotification: StateFlow<InAppMessageNotification?> = _inAppMessageNotification.asStateFlow()

    private val _activeChatJob = MutableStateFlow<ServiceRequestEntity?>(null)
    val activeChatJob: StateFlow<ServiceRequestEntity?> = _activeChatJob.asStateFlow()

    // Phase 2 Conversational Concierge State
    private val _isConciergeOpen = MutableStateFlow(false)
    val isConciergeOpen: StateFlow<Boolean> = _isConciergeOpen.asStateFlow()

    private val _conciergeConversationId = MutableStateFlow<String?>(
        conciergePrefs.getString("conv_id", null)
    )
    val conciergeConversationId: StateFlow<String?> = _conciergeConversationId.asStateFlow()

    private val _conciergeMessages = MutableStateFlow<List<ConciergeMessage>>(emptyList())
    val conciergeMessages: StateFlow<List<ConciergeMessage>> = _conciergeMessages.asStateFlow()

    private val _conciergeDraft = MutableStateFlow<ConciergeDraftPlan?>(null)
    val conciergeDraft: StateFlow<ConciergeDraftPlan?> = _conciergeDraft.asStateFlow()

    private val _conciergePendingConfirmation = MutableStateFlow<ConciergeConfirmationCard?>(null)
    val conciergePendingConfirmation: StateFlow<ConciergeConfirmationCard?> = _conciergePendingConfirmation.asStateFlow()

    private val _conciergeStreamingText = MutableStateFlow("")
    val conciergeStreamingText: StateFlow<String> = _conciergeStreamingText.asStateFlow()

    private val _conciergeStatusText = MutableStateFlow<String?>(null)
    val conciergeStatusText: StateFlow<String?> = _conciergeStatusText.asStateFlow()

    private val _conciergeBusy = MutableStateFlow(false)
    val conciergeBusy: StateFlow<Boolean> = _conciergeBusy.asStateFlow()

    private val _conciergeConfirmBusy = MutableStateFlow(false)
    val conciergeConfirmBusy: StateFlow<Boolean> = _conciergeConfirmBusy.asStateFlow()

    private val _conciergeError = MutableStateFlow<String?>(null)
    val conciergeError: StateFlow<String?> = _conciergeError.asStateFlow()

    private val _conciergeActionsEnabled = MutableStateFlow(true)
    val conciergeActionsEnabled: StateFlow<Boolean> = _conciergeActionsEnabled.asStateFlow()

    private val _smartBookingEnabled = MutableStateFlow(true)
    val smartBookingEnabled: StateFlow<Boolean> = _smartBookingEnabled.asStateFlow()

    private val _activeSmartBookingPolicy = MutableStateFlow<SmartBookingPolicySnapshot?>(null)
    val activeSmartBookingPolicy: StateFlow<SmartBookingPolicySnapshot?> = _activeSmartBookingPolicy.asStateFlow()

    private val _dispatchProgress = MutableStateFlow<DispatchProgressSnapshot?>(null)
    val dispatchProgress: StateFlow<DispatchProgressSnapshot?> = _dispatchProgress.asStateFlow()

    private val _offerSortStrategy = MutableStateFlow(com.example.data.model.OfferSortStrategy.BEST_OVERALL)
    val offerSortStrategy: StateFlow<com.example.data.model.OfferSortStrategy> = _offerSortStrategy.asStateFlow()

    private val _serverRankedOffers = MutableStateFlow<Map<String, com.example.data.model.ServerRankedOfferOverride>>(emptyMap())
    val serverRankedOffers: StateFlow<Map<String, com.example.data.model.ServerRankedOfferOverride>> = _serverRankedOffers.asStateFlow()

    // Phase 5 Provider Copilot & Dashboard State (strictly isolated from customer Concierge)
    private val _isProviderCopilotOpen = MutableStateFlow(false)
    val isProviderCopilotOpen: StateFlow<Boolean> = _isProviderCopilotOpen.asStateFlow()

    private val _providerCopilotConversationId = MutableStateFlow<String?>(
        conciergePrefs.getString("provider_conv_id", null)
    )
    val providerCopilotConversationId: StateFlow<String?> = _providerCopilotConversationId.asStateFlow()

    private val _providerCopilotMessages = MutableStateFlow<List<ConciergeMessage>>(emptyList())
    val providerCopilotMessages: StateFlow<List<ConciergeMessage>> = _providerCopilotMessages.asStateFlow()

    private val _providerCopilotPendingConfirmation = MutableStateFlow<ConciergeConfirmationCard?>(null)
    val providerCopilotPendingConfirmation: StateFlow<ConciergeConfirmationCard?> = _providerCopilotPendingConfirmation.asStateFlow()

    private val _providerCopilotStreamingText = MutableStateFlow("")
    val providerCopilotStreamingText: StateFlow<String> = _providerCopilotStreamingText.asStateFlow()

    private val _providerCopilotStatusText = MutableStateFlow<String?>(null)
    val providerCopilotStatusText: StateFlow<String?> = _providerCopilotStatusText.asStateFlow()

    private val _providerCopilotBusy = MutableStateFlow(false)
    val providerCopilotBusy: StateFlow<Boolean> = _providerCopilotBusy.asStateFlow()

    private val _providerCopilotConfirmBusy = MutableStateFlow(false)
    val providerCopilotConfirmBusy: StateFlow<Boolean> = _providerCopilotConfirmBusy.asStateFlow()

    private val _providerCopilotError = MutableStateFlow<String?>(null)
    val providerCopilotError: StateFlow<String?> = _providerCopilotError.asStateFlow()

    private val _providerCopilotEnabled = MutableStateFlow(true)
    val providerCopilotEnabled: StateFlow<Boolean> = _providerCopilotEnabled.asStateFlow()

    private val _providerCopilotActionsEnabled = MutableStateFlow(true)
    val providerCopilotActionsEnabled: StateFlow<Boolean> = _providerCopilotActionsEnabled.asStateFlow()

    private val _providerDashboardSummary = MutableStateFlow<ProviderDashboardSummary?>(null)
    val providerDashboardSummary: StateFlow<ProviderDashboardSummary?> = _providerDashboardSummary.asStateFlow()

    private val _providerRankedOpportunities = MutableStateFlow<List<ProviderRankedOpportunity>>(emptyList())
    val providerRankedOpportunities: StateFlow<List<ProviderRankedOpportunity>> = _providerRankedOpportunities.asStateFlow()

    private val _providerOpportunityFilter = MutableStateFlow("all")
    val providerOpportunityFilter: StateFlow<String> = _providerOpportunityFilter.asStateFlow()

    @Volatile
    private var appInForeground: Boolean = true
    @Volatile
    private var lastTurnWasVoice: Boolean = false

    private val voiceController: VoiceConciergeController by lazy {
        VoiceConciergeController(
            context = application,
            isAgoraCallActive = { agoraVoiceManager.callState.value !is CallState.Idle && agoraVoiceManager.callState.value !is CallState.Ended },
            isAppForeground = { appInForeground },
            onTranscriptReadyForSend = { transcript, _ ->
                if (_isProviderCopilotOpen.value && _activeRole.value == UserRole.PROVIDER) {
                    sendProviderCopilotMessage(transcript, fromVoice = true)
                } else {
                    sendConciergeMessage(transcript, fromVoice = true)
                }
            },
            onConfirmationSpokenAccepted = { card ->
                if (_isProviderCopilotOpen.value && _activeRole.value == UserRole.PROVIDER) {
                    confirmProviderCopilotAction(card)
                } else {
                    confirmConciergeAction(card)
                }
            }
        )
    }

    private val geminiLiveClient: GeminiLiveClient by lazy {
        GeminiLiveClient(
            context = application,
            conciergeService = (conciergeService as? ConciergeRemoteService) ?: ConciergeRemoteService(),
            isAgoraCallActive = { agoraVoiceManager.callState.value !is CallState.Idle && agoraVoiceManager.callState.value !is CallState.Ended },
            isAppForeground = { appInForeground },
            onMarketplaceUpdated = { update ->
                update.conversationId?.takeIf { it.isNotBlank() }?.let { cid ->
                    _conciergeConversationId.value = cid
                    conciergePrefs.edit().putString("conv_id", cid).apply()
                }
                if (update.draft != null) _conciergeDraft.value = update.draft
                if (update.staleConfirmationsInvalidated) {
                    _conciergePendingConfirmation.value = null
                } else {
                    _conciergePendingConfirmation.value = update.pendingConfirmation
                }
                if (update.requiresAddressModal) {
                    _conciergeAddressModalMode.value = update.addressModalMode ?: if (hasSavedOrDraftAddress()) "confirm_saved" else "missing"
                    _conciergeRequiresAddressModal.value = true
                }
                if (update.pendingConfirmation != null && !update.staleConfirmationsInvalidated) {
                    _conciergeRequiresAddressModal.value = false
                }
                update.offers?.let { _conciergeLiveOffers.value = it }
                update.bookings?.let { _conciergeLiveBookings.value = it }
                update.aiEnabled?.let { _conciergeError.value = if (!it) "HomEase AI is paused by operations." else _conciergeError.value }
                update.actionsEnabled?.let { _conciergeActionsEnabled.value = it }
                update.smartBookingEnabled?.let { _smartBookingEnabled.value = it }
            },
            onTurnCommitted = { userTxt, assistantTxt ->
                if (_currentDestination.value == AppNavDestination.PROVIDER_REGISTRATION) {
                    val additions = buildList {
                        if (userTxt.isNotBlank()) add(ConciergeMessage(id = "p_live_u_${UUID.randomUUID()}", role = "user", content = userTxt))
                        if (assistantTxt.isNotBlank()) add(ConciergeMessage(id = "p_live_a_${UUID.randomUUID()}", role = "assistant", content = assistantTxt))
                    }
                    if (additions.isNotEmpty()) {
                        _providerOnboardingTurns.value = _providerOnboardingTurns.value + additions
                    }
                } else {
                    val additions = buildList {
                        if (userTxt.isNotBlank()) {
                            add(ConciergeMessage(id = "live_u_${UUID.randomUUID()}", role = "user", content = userTxt))
                        }
                        if (assistantTxt.isNotBlank()) {
                            add(ConciergeMessage(id = "live_a_${UUID.randomUUID()}", role = "assistant", content = assistantTxt))
                        }
                    }
                    if (additions.isNotEmpty()) {
                        _conciergeMessages.value = _conciergeMessages.value + additions
                    }
                }
            },
            onFallbackRequested = { reason ->
                _conciergeError.value = reason
                voiceController.setSessionActive(_isConciergeOpen.value, _language.value)
            }
        ).apply {
            onProviderOnboardingUpdated = { update ->
                update.conversationId?.takeIf { it.isNotBlank() }?.let { _providerOnboardingConversationId.value = it }
                update.draft?.let { _providerOnboardingDraft.value = it }
                update.requestedDocumentTarget?.takeIf { it.isNotBlank() }?.let { _providerOnboardingRequestedDocTarget.value = it }
                if (update.requestLocationPin) _providerOnboardingRequestedLocationPin.value = true
            }
            onboardingStateProvider = {
                val d = _providerOnboardingDraft.value
                JSONObject().apply {
                    put("has_cnic_number", d?.hasCnicNumber == true)
                    put("has_date_of_birth", d?.hasDateOfBirth == true)
                    put("has_payout_account_number", d?.hasPayoutAccountNumber == true)
                    put("has_profile_photo", d?.hasProfilePhoto == true)
                    put("has_cnic_front", d?.hasCnicFront == true)
                    put("has_cnic_back", d?.hasCnicBack == true)
                    put("has_business_photo", d?.hasBusinessPhoto == true)
                }
            }
        }
    }

    private val _providerOnboardingConversationId = MutableStateFlow<String?>(null)
    private val _providerOnboardingDraft = MutableStateFlow<ProviderOnboardingDraft?>(null)
    val providerOnboardingDraft: StateFlow<ProviderOnboardingDraft?> = _providerOnboardingDraft.asStateFlow()

    private val _providerOnboardingTurns = MutableStateFlow<List<ConciergeMessage>>(emptyList())
    val providerOnboardingTurns: StateFlow<List<ConciergeMessage>> = _providerOnboardingTurns.asStateFlow()

    private val _providerOnboardingRequestedDocTarget = MutableStateFlow<String?>(null)
    val providerOnboardingRequestedDocTarget: StateFlow<String?> = _providerOnboardingRequestedDocTarget.asStateFlow()

    private val _providerOnboardingRequestedLocationPin = MutableStateFlow(false)
    val providerOnboardingRequestedLocationPin: StateFlow<Boolean> = _providerOnboardingRequestedLocationPin.asStateFlow()

    private val _conciergeLiveOffers = MutableStateFlow<List<ConciergeOfferSnapshot>>(emptyList())
    val conciergeLiveOffers: StateFlow<List<ConciergeOfferSnapshot>> = _conciergeLiveOffers.asStateFlow()

    private val _conciergeLiveBookings = MutableStateFlow<List<ConciergeBookingSnapshot>>(emptyList())
    val conciergeLiveBookings: StateFlow<List<ConciergeBookingSnapshot>> = _conciergeLiveBookings.asStateFlow()

    private val _conciergeRequiresAddressModal = MutableStateFlow(false)
    val conciergeRequiresAddressModal: StateFlow<Boolean> = _conciergeRequiresAddressModal.asStateFlow()

    private val _conciergeAddressModalMode = MutableStateFlow("missing")
    val conciergeAddressModalMode: StateFlow<String> = _conciergeAddressModalMode.asStateFlow()

    private val _isGeocodingPopupAddress = MutableStateFlow(false)
    val isGeocodingPopupAddress: StateFlow<Boolean> = _isGeocodingPopupAddress.asStateFlow()

    private fun hasSavedOrDraftAddress(): Boolean {
        val draftAddr = _conciergeDraft.value?.fullAddress?.trim().orEmpty()
        return draftAddr.isNotBlank() || !bestCustomerAddress(_currentUser.value).isNullOrBlank()
    }

    private fun bestCustomerAddress(user: UserEntity?): String? {
        if (user == null) return null
        val direct = user.homeAddress.trim()
        if (direct.isNotBlank()) return direct
        return user.savedAddressesCsv.split("|").firstOrNull { it.trim().isNotBlank() }?.trim()
    }

    val geminiLiveConnected: StateFlow<Boolean> by lazy { geminiLiveClient.isSessionConnected }
    val geminiLiveUserTranscript: StateFlow<String> by lazy { geminiLiveClient.liveUserTranscript }
    val geminiLiveAssistantTranscript: StateFlow<String> by lazy { geminiLiveClient.liveAssistantTranscript }
    val geminiLiveState: StateFlow<VoiceInteractionState> by lazy { geminiLiveClient.state }
    val geminiLiveRmsLevel: StateFlow<Float> by lazy { geminiLiveClient.rmsLevel }
    val geminiLiveMuted: StateFlow<Boolean> by lazy { geminiLiveClient.isMuted }
    val geminiLiveError: StateFlow<String?> by lazy { geminiLiveClient.liveError }
    val geminiLiveFallbackActive: StateFlow<Boolean> by lazy { geminiLiveClient.fallbackModeActive }

    val voiceState: StateFlow<VoiceInteractionState> by lazy { voiceController.state }
    val voiceLanguageMode: StateFlow<VoiceLanguageMode> by lazy { voiceController.languageMode }
    val voiceCapabilities: StateFlow<VoiceCapabilities> by lazy { voiceController.capabilities }
    val voicePartialTranscript: StateFlow<String> by lazy { voiceController.partialTranscript }
    val voiceEditableTranscript: StateFlow<String> by lazy { voiceController.finalEditableTranscript }
    val voiceRmsLevel: StateFlow<Float> by lazy { voiceController.rmsLevel }
    val voiceContinuousMode: StateFlow<Boolean> by lazy { voiceController.continuousMode }
    val voiceMuted: StateFlow<Boolean> by lazy { voiceController.isMuted }
    val voiceError: StateFlow<String?> by lazy { voiceController.voiceError }
    val voiceLatency: StateFlow<VoiceLatencyMetrics> by lazy { voiceController.latency }

    // Dynamic Remote Theming State
    private val _currentTheme = MutableStateFlow<MobileAppTheme>(
        localThemeStore.getCachedTheme() ?: MobileAppTheme.DEFAULT_FALLBACK_THEME
    )
    val currentTheme: StateFlow<MobileAppTheme> = _currentTheme.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppNavDestination.SPLASH)
    val currentDestination: StateFlow<AppNavDestination> = _currentDestination.asStateFlow()

    private val _language = MutableStateFlow(AppLanguage.ENGLISH)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _activeRole = MutableStateFlow(UserRole.CUSTOMER)
    val activeRole: StateFlow<UserRole> = _activeRole.asStateFlow()

    private val _isSignInMode = MutableStateFlow(false)
    val isSignInMode: StateFlow<Boolean> = _isSignInMode.asStateFlow()

    private val _isGuestMode = MutableStateFlow(false)
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    private val _currentPhoneNumber = MutableStateFlow("")
    val currentPhoneNumber: StateFlow<String> = _currentPhoneNumber.asStateFlow()

    private val _currentUser = MutableStateFlow<UserEntity?>(null)
    val currentUser: StateFlow<UserEntity?> = _currentUser.asStateFlow()

    // OTP Network States
    private val _isSendingOtp = MutableStateFlow(false)
    val isSendingOtp: StateFlow<Boolean> = _isSendingOtp.asStateFlow()

    private val _otpSendError = MutableStateFlow<String?>(null)
    val otpSendError: StateFlow<String?> = _otpSendError.asStateFlow()

    private val _isVerifyingOtp = MutableStateFlow(false)
    val isVerifyingOtp: StateFlow<Boolean> = _isVerifyingOtp.asStateFlow()

    private val _otpVerifyError = MutableStateFlow<String?>(null)
    val otpVerifyError: StateFlow<String?> = _otpVerifyError.asStateFlow()

    // Active customer request being created or viewed
    private val _activeLiveRequest = MutableStateFlow<ServiceRequestEntity?>(null)
    val activeLiveRequest: StateFlow<ServiceRequestEntity?> = _activeLiveRequest.asStateFlow()

    private val _initialCategoryForRequest = MutableStateFlow<String?>(null)
    val initialCategoryForRequest: StateFlow<String?> = _initialCategoryForRequest.asStateFlow()

    private val _initialProblemDraft = MutableStateFlow("")
    val initialProblemDraft: StateFlow<String> = _initialProblemDraft.asStateFlow()

    private val _initialAssetDraft = MutableStateFlow("")
    val initialAssetDraft: StateFlow<String> = _initialAssetDraft.asStateFlow()

    private val _initialAiIntakeResult = MutableStateFlow<CategoryDetectionResult?>(null)
    val initialAiIntakeResult: StateFlow<CategoryDetectionResult?> = _initialAiIntakeResult.asStateFlow()

    private val _incomingOffers = MutableStateFlow<List<JobOfferEntity>>(emptyList())
    val incomingOffers: StateFlow<List<JobOfferEntity>> = _incomingOffers.asStateFlow()

    // Full-screen incoming ping job for Provider
    private val _fullscreenPingJob = MutableStateFlow<ServiceRequestEntity?>(null)
    val fullscreenPingJob: StateFlow<ServiceRequestEntity?> = _fullscreenPingJob.asStateFlow()

    // Provider notification when their offer or application wins/gets accepted
    private val _providerJobWonConfirmation = MutableStateFlow<ServiceRequestEntity?>(null)
    val providerJobWonConfirmation: StateFlow<ServiceRequestEntity?> = _providerJobWonConfirmation.asStateFlow()
    private val acknowledgedJobWonIds = mutableSetOf<String>()

    fun clearProviderJobWonConfirmation() {
        _providerJobWonConfirmation.value?.remoteId?.let { acknowledgedJobWonIds.add(it) }
        _providerJobWonConfirmation.value = null
    }

    // Request Submission State (Customer)
    private val _isSubmittingRequest = MutableStateFlow(false)
    val isSubmittingRequest: StateFlow<Boolean> = _isSubmittingRequest.asStateFlow()

    private val _requestSubmissionError = MutableStateFlow<String?>(null)
    val requestSubmissionError: StateFlow<String?> = _requestSubmissionError.asStateFlow()

    // Provider Action State (Accept / Counter)
    private val _isProviderActionLoading = MutableStateFlow(false)
    val isProviderActionLoading: StateFlow<Boolean> = _isProviderActionLoading.asStateFlow()

    private val _providerActionError = MutableStateFlow<String?>(null)
    val providerActionError: StateFlow<String?> = _providerActionError.asStateFlow()

    private val _providerActionNotice = MutableStateFlow<String?>(null)
    val providerActionNotice: StateFlow<String?> = _providerActionNotice.asStateFlow()

    private val _providerRejectionReason = MutableStateFlow<String?>(null)
    val providerRejectionReason: StateFlow<String?> = _providerRejectionReason.asStateFlow()

    private val _isProviderResubmission = MutableStateFlow(false)
    val isProviderResubmission: StateFlow<Boolean> = _isProviderResubmission.asStateFlow()

    private val _dispatchedEligibleProviders = MutableStateFlow<Int?>(null)
    val dispatchedEligibleProviders: StateFlow<Int?> = _dispatchedEligibleProviders.asStateFlow()

    private val _providerSubmittedOffers = MutableStateFlow<Map<String, JobOfferEntity>>(emptyMap())
    val providerSubmittedOffers: StateFlow<Map<String, JobOfferEntity>> = _providerSubmittedOffers.asStateFlow()

    fun clearProviderActionNotice() {
        _providerActionNotice.value = null
    }

    // Global Session Expired Prompt State
    private val _sessionExpiredMessage = MutableStateFlow<String?>(null)
    val sessionExpiredMessage: StateFlow<String?> = _sessionExpiredMessage.asStateFlow()

    private val _fcmToken = MutableStateFlow("")
    val fcmToken: StateFlow<String> = _fcmToken.asStateFlow()

    /**
     * Fetches a genuine Firebase-issued FCM token and registers it for the active account.
     * Never creates synthetic fallback tokens; Realtime and polling operate independently when GMS is absent.
     */
    fun fetchFcmTokenAndRegister() {
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                val token = if (task.isSuccessful) task.result?.trim().orEmpty() else ""
                if (HomEaseSupabaseClient.isGenuineFcmToken(token)) {
                    val prefs = getApplication<Application>().getSharedPreferences("homease_prefs", android.content.Context.MODE_PRIVATE)
                    prefs.edit().putString("fcm_token", token).apply()
                    updateFcmToken(token)
                } else {
                    android.util.Log.d("HomeaseViewModel", "Genuine FCM token unavailable on this device/runtime; skipping push registration")
                }
            }
        } catch (_: Exception) {
            // Google Play Services / Firebase Messaging unavailable; Realtime + RPC polling remain active
        }
    }

    fun updateFcmToken(token: String) {
        val cleanToken = token.trim()
        if (!HomEaseSupabaseClient.isGenuineFcmToken(cleanToken)) return
        _fcmToken.value = cleanToken
        viewModelScope.launch {
            if (!supabaseClient.isAuthenticated()) return@launch
            val phone = _currentPhoneNumber.value
            val role = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
            if (phone.isNotBlank()) {
                val user = _currentUser.value ?: repository.getUser(phone)
                val categories = user?.categoriesCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                val isOnline = if (role == "provider") (user?.isOnline ?: true) else true
                supabaseClient.registerDeviceToken(
                    phone = phone,
                    role = role,
                    fcmToken = cleanToken,
                    categories = categories,
                    isOnline = isOnline
                )
            }
        }
    }

    private fun unregisterActiveDeviceTokenAsync(
        tokenSnapshot: String?,
        accessTokenSnapshot: String?
    ) {
        val cleanToken = tokenSnapshot?.trim()?.takeIf { HomEaseSupabaseClient.isGenuineFcmToken(it) }
        val cleanJwt = accessTokenSnapshot?.trim()?.takeIf { it.isNotBlank() && it != HomEaseSupabaseClient.SUPABASE_ANON_KEY }
            ?: return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                supabaseClient.unregisterDeviceToken(
                    fcmToken = cleanToken,
                    accessTokenSnapshot = cleanJwt
                )
            } catch (_: Exception) {}
        }
    }

    fun handleNotificationClick(jobId: String, notificationType: String?) {
        viewModelScope.launch {
            var localJob = repository.getRequestByRemoteId(jobId) ?: repository.getRequestById(jobId.toLongOrNull() ?: -1L)

            // If job isn't in local Room DB yet, fetch from Supabase and sync
            if (localJob == null && jobId.isNotBlank()) {
                try {
                    val result = supabaseClient.getJobById(jobId)
                    if (result.isSuccess && result.getOrNull() != null) {
                        result.getOrNull()?.let { remoteObj ->
                            val entity = jsonToServiceRequestEntity(remoteObj)
                            val localId = repository.syncRemoteJob(entity)
                            localJob = entity.copy(id = localId)
                        }
                    } else if (notificationType == "job_ping") {
                        // Unassigned providers fetch redacted job details via authorized eligibility RPC
                        val openJobs = supabaseClient.getOpenJobs(null).getOrNull().orEmpty()
                        val matched = openJobs.firstOrNull { it.optString("id") == jobId }
                        if (matched != null) {
                            val entity = jsonToServiceRequestEntity(matched)
                            val localId = repository.syncRemoteJob(entity)
                            localJob = entity.copy(id = localId)
                        }
                    }
                } catch (_: Exception) {}
            }

            if (localJob != null) {
                when (notificationType) {
                    "job_ping" -> {
                        _fullscreenPingJob.value = localJob
                        _currentDestination.value = AppNavDestination.PROVIDER_JOB_ACCEPT
                    }
                    "offer_received" -> {
                        openRequestDetails(localJob!!.id)
                    }
                    "offer_accepted", "status_update" -> {
                        openLiveTracking(localJob!!)
                    }
                    "new_message" -> {
                        openJobChat(localJob!!)
                    }
                    else -> {
                        openLiveTracking(localJob!!)
                    }
                }
            }
        }
    }

    private val _providerRegistrationLoading = MutableStateFlow(false)
    val providerRegistrationLoading: StateFlow<Boolean> = _providerRegistrationLoading.asStateFlow()

    private val _providerRegistrationError = MutableStateFlow<String?>(null)
    val providerRegistrationError: StateFlow<String?> = _providerRegistrationError.asStateFlow()

    private val _isRefreshingStatus = MutableStateFlow(false)
    val isRefreshingStatus: StateFlow<Boolean> = _isRefreshingStatus.asStateFlow()

    private val _statusCheckMessage = MutableStateFlow<String?>(null)
    val statusCheckMessage: StateFlow<String?> = _statusCheckMessage.asStateFlow()

    fun clearProviderRegistrationError() {
        _providerRegistrationError.value = null
    }

    fun clearStatusCheckMessage() {
        _statusCheckMessage.value = null
    }

    fun clearRequestSubmissionError() {
        _requestSubmissionError.value = null
    }

    fun clearProviderActionError() {
        _providerActionError.value = null
    }

    // Active job being tracked on the Live Map (Customer or Provider view)
    private val _trackingJob = MutableStateFlow<ServiceRequestEntity?>(null)
    val trackingJob: StateFlow<ServiceRequestEntity?> = _trackingJob.asStateFlow()

    // Customer live requests
    @OptIn(ExperimentalCoroutinesApi::class)
    val customerRequests = _currentPhoneNumber.flatMapLatest { phone ->
        if (phone.isNotBlank()) repository.getCustomerRequests(phone) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun calculateDistanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLng / 2) * Math.sin(dLng / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return earthRadiusKm * c
    }

    private fun isJobEligibleForProvider(job: ServiceRequestEntity, user: UserEntity): Boolean {
        val statusUpper = user.status.uppercase()
        if (statusUpper != "APPROVED" && statusUpper != "ACTIVE") {
            return false
        }

        // Never show a provider their own customer request
        val provDigits = user.phone.filter { it.isDigit() }
        val custDigits = job.customerPhone.filter { it.isDigit() }
        if (provDigits.isNotBlank() && custDigits.isNotBlank() && provDigits.takeLast(10) == custDigits.takeLast(10)) {
            return false
        }

        // Category match using centralized ServiceCatalog normalization (supports legacy aliases)
        val providerCategories = user.categoriesCsv
            .split(",")
            .map { com.example.data.model.ServiceCatalog.normalizeCategoryId(it) }
            .filter { it.isNotBlank() }
        if (providerCategories.isNotEmpty()) {
            val jobCatId = com.example.data.model.ServiceCatalog.normalizeCategoryId(job.categoryId)
            val jobCatTitle = com.example.data.model.ServiceCatalog.normalizeCategoryId(job.categoryTitle)
            val categoryMatched = providerCategories.any { cat ->
                cat == jobCatId || cat == jobCatTitle
            }
            if (!categoryMatched) {
                android.util.Log.d(
                    "HomeaseViewModel",
                    "Vicinity/Category filter: skipped job=${job.remoteId} cat=${job.categoryId}/${job.categoryTitle} (provider cats=$providerCategories)"
                )
                return false
            }
        }

        // Geographic vicinity filter: prefer authoritative server distance/proximity first
        // (because pre-assignment exact job coordinates are redacted for customer privacy).
        val providerRadiusKm = if (user.serviceRadiusKm > 0) user.serviceRadiusKm.toDouble() else 15.0
        val effectiveMaxKm = minOf(providerRadiusKm, 40.0)
        if (job.distanceKm != null) {
            return job.distanceKm <= effectiveMaxKm
        }
        if (job.proximitySource == "gps" || job.proximitySource == "service_area_fallback") {
            return true
        }

        val providerLat = user.lat
        val providerLng = user.lng
        val jobLat = job.lat
        val jobLng = job.lng
        val providerCityArea = user.cityArea.trim().lowercase()

        return if (providerLat != null && providerLng != null && jobLat != null && jobLng != null) {
            val distanceKm = calculateDistanceKm(providerLat, providerLng, jobLat, jobLng)
            // Realtime open_job_broadcasts supplies ~1.1km rounded coords ("approx"); allow small rounding tolerance
            val radiusLimit = if (job.proximitySource == "approx") effectiveMaxKm + 1.5 else effectiveMaxKm
            val within = distanceKm <= radiusLimit
            android.util.Log.d(
                "HomeaseViewModel",
                "Vicinity filter: job=${job.remoteId} dist=${String.format(java.util.Locale.US, "%.2f", distanceKm)}km radius=${effectiveMaxKm}km -> within=$within"
            )
            within
        } else if (providerCityArea.isNotBlank() && job.cityArea.isNotBlank()) {
            val jobArea = job.cityArea.trim().lowercase()
            jobArea.contains(providerCityArea) || providerCityArea.contains(jobArea)
        } else {
            true
        }
    }

    companion object {
        /**
         * Preserves customer Home Memory consent strictly:
         * - If the customer explicitly opted out (`priorHistoryOptedOut == true`), NEVER reconstruct prior records.
         * - Only attaches verified prior service context when the customer consented/did not opt out.
         */
        fun resolvePriorHistoryForSubmission(
            request: ServiceRequestEntity,
            customerHistory: List<ServiceRequestEntity>
        ): Triple<String?, String?, String> {
            if (request.priorHistoryOptedOut) {
                return Triple(null, null, request.assetName)
            }
            val priorMatch = if (request.relatedPriorJobId.isNullOrBlank() && request.priorServiceContext.isNullOrBlank()) {
                HomeMemoryEngine.findRelatedPriorService(
                    history = customerHistory,
                    categoryId = request.categoryId,
                    assetName = request.assetName,
                    description = request.description
                )
            } else null

            val resolvedPriorId = request.relatedPriorJobId ?: priorMatch?.priorJobRemoteId
            val resolvedPriorContext = request.priorServiceContext ?: priorMatch?.factualSummary
            val resolvedAsset = request.assetName.ifBlank { priorMatch?.assetName.orEmpty() }
            return Triple(resolvedPriorId, resolvedPriorContext, resolvedAsset)
        }
    }

    private suspend fun refreshProviderGpsLocation() {
        val current = _currentUser.value ?: return
        if (current.role != "PROVIDER") return
        val rawLoc = LocationHelper.getRawLocation(getApplication())
        if (rawLoc != null) {
            val latChanged = current.lat == null || Math.abs(current.lat - rawLoc.latitude) > 0.0001
            val lngChanged = current.lng == null || Math.abs(current.lng - rawLoc.longitude) > 0.0001
            if (latChanged || lngChanged) {
                val updated = current.copy(lat = rawLoc.latitude, lng = rawLoc.longitude)
                repository.saveUser(updated)
                _currentUser.value = updated
            }
            android.util.Log.i(
                "HomeaseViewModel",
                "Provider GPS fix acquired: lat=${rawLoc.latitude}, lng=${rawLoc.longitude}, online=${current.isOnline}"
            )
        } else {
            android.util.Log.w(
                "HomeaseViewModel",
                "Provider GPS fix unavailable (perm=${LocationHelper.hasLocationPermission(getApplication())}, enabled=${LocationHelper.isLocationEnabled(getApplication())}); syncing online status without coordinates."
            )
        }
        // Always refresh server-side presence (passing real coordinates ONLY when actually obtained)
        if (supabaseClient.isAuthenticated()) {
            supabaseClient.updateProviderPresence(
                isOnline = current.isOnline,
                lat = rawLoc?.latitude,
                lng = rawLoc?.longitude
            )
        }
    }

    // Provider available jobs (filtered by provider's configured service radius, GPS location, and categories)
    val availableJobs = combine(
        repository.getAvailableJobs(),
        _currentUser
    ) { jobs, user ->
        if (user == null || user.role != "PROVIDER") {
            jobs
        } else {
            jobs.filter { job -> isJobEligibleForProvider(job, user) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Provider active job
    @OptIn(ExperimentalCoroutinesApi::class)
    val providerActiveJob = _currentPhoneNumber.flatMapLatest { phone ->
        if (phone.isNotBlank()) repository.getActiveJobForProvider(phone) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Provider past / completed jobs (including awaiting rating)
    @OptIn(ExperimentalCoroutinesApi::class)
    val providerPastJobs = _currentPhoneNumber.flatMapLatest { phone ->
        if (phone.isNotBlank()) repository.getPastJobsForProvider(phone) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Provider completed jobs
    @OptIn(ExperimentalCoroutinesApi::class)
    val providerCompletedJobs = _currentPhoneNumber.flatMapLatest { phone ->
        if (phone.isNotBlank()) repository.getCompletedJobsForProvider(phone) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Customer job awaiting rating / confirmation
    @OptIn(ExperimentalCoroutinesApi::class)
    val customerAwaitingRatingJob = _currentPhoneNumber.flatMapLatest { phone ->
        if (phone.isNotBlank()) repository.getAwaitingConfirmationForCustomer(phone) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        // Use only genuine cached Firebase tokens; purge any legacy synthetic dev_token_* entries
        val prefs = getApplication<Application>().getSharedPreferences("homease_prefs", android.content.Context.MODE_PRIVATE)
        val cached = prefs.getString("fcm_token", null)?.trim()
        if (cached != null && !HomEaseSupabaseClient.isGenuineFcmToken(cached)) {
            prefs.edit().remove("fcm_token").apply()
            _fcmToken.value = ""
        } else {
            _fcmToken.value = cached.orEmpty()
        }
        fetchFcmTokenAndRegister()

        // Observe onNewToken rotations while the app is alive
        viewModelScope.launch {
            com.example.service.HomEaseFirebaseMessagingService.latestTokenFlow.collect { rotatedToken ->
                if (HomEaseSupabaseClient.isGenuineFcmToken(rotatedToken) && _fcmToken.value != rotatedToken) {
                    updateFcmToken(rotatedToken)
                }
            }
        }

        viewModelScope.launch {
            refreshActiveTheme()
        }

        // Observe permanent auth/refresh failures from Supabase client so expired sessions prompt re-login cleanly
        viewModelScope.launch {
            supabaseClient.sessionExpiredEvent.collect { message ->
                if (!message.isNullOrBlank()) {
                    handleSessionExpired(message)
                }
            }
        }

        // Auto-subscribe to call signals for any active job (provider or customer)
        viewModelScope.launch {
            providerActiveJob.collect { job ->
                val rId = job?.remoteId
                if (!rId.isNullOrBlank()) {
                    watchCallSignals(rId)
                }
            }
        }
        viewModelScope.launch {
            customerRequests.collect { list ->
                val job = list.firstOrNull { it.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS") }
                val rId = job?.remoteId
                if (!rId.isNullOrBlank()) {
                    watchCallSignals(rId)
                }
            }
        }

        // Broadcast END signal whenever call ends or errors out
        viewModelScope.launch {
            agoraVoiceManager.callState.collect { state ->
                if (state is CallState.Ended) {
                    val sessionId = activeCallSessionId
                    if (!sessionId.isNullOrBlank()) {
                        endedCallSessionIds.add(sessionId)
                        val channelName = AgoraVoiceManager.expectedChannelName(state.jobId)
                        val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
                        val senderType = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
                        val signalPayload = "[[CALL_SIGNAL:END:$channelName:$currentPhone:$sessionId]]"
                        if (state.jobId.isNotBlank()) {
                            supabaseClient.sendJobMessage(state.jobId, currentPhone, senderType, signalPayload)
                        }
                    }
                }
            }
        }

        // Continuous customer active jobs sync loop (detects provider arrival, cancellation, completion)
        viewModelScope.launch {
            while (isActive) {
                if (_currentUser.value == null || !supabaseClient.isAuthenticated()) {
                    delay(2500L)
                    continue
                }
                try {
                    val activeJobs = customerRequests.value.filter {
                        it.status in listOf("SEARCHING", "ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")
                    }
                    for (job in activeJobs) {
                        val rId = job.remoteId ?: continue
                        val jobRes = supabaseClient.getJobById(rId)
                        if (jobRes.isSuccess) {
                            val jobJson = jobRes.getOrNull()
                            if (jobJson != null) {
                                val remoteStatus = jobJson.optString("status", "").uppercase()
                                if (remoteStatus == "CANCELLED" && job.status != "CANCELLED") {
                                    val cancelledBy = jobJson.optString("cancelled_by").ifBlank { "provider" }
                                    val reason = jobJson.optString("cancellation_reason").ifBlank { "Cancelled" }
                                    repository.cancelJobByRemoteId(rId, cancelledBy, reason)
                                    if (job.id > 0) {
                                        repository.cancelJob(job.id, cancelledBy, reason)
                                    }
                                    if (_trackingJob.value?.remoteId == rId || _trackingJob.value?.id == job.id) {
                                        _trackingJob.value = null
                                    }
                                    if (_activeLiveRequest.value?.remoteId == rId || _activeLiveRequest.value?.id == job.id) {
                                        _activeLiveRequest.value = null
                                    }
                                    if (_currentDestination.value == AppNavDestination.CUSTOMER_LIVE_TRACKING) {
                                        _currentDestination.value = AppNavDestination.CUSTOMER_HOME
                                    }
                                } else if (remoteStatus.isNotBlank() && remoteStatus != job.status) {
                                    val entity = jsonToServiceRequestEntity(jobJson).copy(id = job.id)
                                    repository.syncRemoteJob(entity)
                                    if (remoteStatus in listOf("AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED") &&
                                        _currentDestination.value == AppNavDestination.CUSTOMER_LIVE_TRACKING &&
                                        (_trackingJob.value?.remoteId == rId || _trackingJob.value?.id == job.id)
                                    ) {
                                        _trackingJob.value = null
                                        _currentDestination.value = AppNavDestination.CUSTOMER_HOME
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
                delay(2500L)
            }
        }
    }

    /**
     * Refreshes active theme from Supabase with local caching and offline fallback.
     */
    fun refreshActiveTheme() {
        viewModelScope.launch {
            val theme = fetchActiveTheme(supabaseClient)
            if (theme != null) {
                _currentTheme.value = theme
            }
        }
    }

    /**
     * Fetches active theme from Supabase with local caching fallback matching the requested signature.
     */
    suspend fun fetchActiveTheme(client: HomEaseSupabaseClient): MobileAppTheme? {
        return try {
            val theme = client.fetchActiveThemeRemote()
            theme?.let { localThemeStore.saveTheme(it) }
            theme ?: localThemeStore.getCachedTheme() ?: MobileAppTheme.DEFAULT_FALLBACK_THEME
        } catch (e: Exception) {
            localThemeStore.getCachedTheme() ?: MobileAppTheme.DEFAULT_FALLBACK_THEME
        }
    }

    fun setLanguage(newLanguage: AppLanguage) {
        _language.value = newLanguage
    }

    fun toggleLanguage() {
        _language.value = if (_language.value == AppLanguage.ENGLISH) AppLanguage.URDU else AppLanguage.ENGLISH
    }

    fun selectRole(role: UserRole) {
        _activeRole.value = role
        _currentDestination.value = AppNavDestination.AUTH_CHOICE
    }

    fun toggleRole() {
        voiceController.stopAll()
        voiceController.stopAll()
        _isConciergeOpen.value = false
        _isProviderCopilotOpen.value = false
        val newRole = if (_activeRole.value == UserRole.CUSTOMER) UserRole.PROVIDER else UserRole.CUSTOMER
        _activeRole.value = newRole
        val phone = _currentPhoneNumber.value
        if (phone.isNotBlank()) {
            viewModelScope.launch {
                val user = repository.getUser(phone)
                if (user != null) {
                    _currentUser.value = user
                }
                val token = _fcmToken.value
                if (HomEaseSupabaseClient.isGenuineFcmToken(token)) {
                    updateFcmToken(token)
                } else {
                    fetchFcmTokenAndRegister()
                }
            }
            if (newRole == UserRole.PROVIDER) {
                watchProviderProfileRealtime()
                watchProviderJobsAndOffers(phone)
                loadProviderDashboardData()
                refreshProviderStatus(userInitiated = false)
            }
        }
        _currentDestination.value = if (newRole == UserRole.PROVIDER) {
            AppNavDestination.PROVIDER_HOME
        } else {
            AppNavDestination.CUSTOMER_HOME
        }
    }

    fun onSplashFinished() {
        viewModelScope.launch {
            val session = sessionManager.getSession()
            if (session != null) {
                val savedPhone = session.phone
                val savedRole = if (session.role == "PROVIDER") UserRole.PROVIDER else UserRole.CUSTOMER
                _activeRole.value = savedRole
                _currentPhoneNumber.value = savedPhone

                // Synchronize Supabase Auth session state before entering home
                val supabaseSession = supabaseClient.getSession()
                if (supabaseSession == null) {
                    supabaseClient.acknowledgeSessionExpired()
                    sessionManager.clearSession()
                    _currentUser.value = null
                    _isSignInMode.value = true
                    _otpSendError.value = "Your session has expired. Please sign in again."
                    _currentDestination.value = AppNavDestination.PHONE_ENTRY
                    return@launch
                }

                if (!supabaseClient.isUserAccessTokenValid(supabaseSession.accessToken)) {
                    val refreshResult = supabaseClient.refreshSession()
                    if (refreshResult.exceptionOrNull() is SessionExpiredException) {
                        supabaseClient.acknowledgeSessionExpired()
                        sessionManager.clearSession()
                        _currentUser.value = null
                        _isSignInMode.value = true
                        _otpSendError.value = refreshResult.exceptionOrNull()?.message
                            ?: "Your session has expired. Please sign in again."
                        _currentDestination.value = AppNavDestination.PHONE_ENTRY
                        return@launch
                    }
                }

                val user = repository.getUser(savedPhone)
                _isGuestMode.value = false
                if (user != null) {
                    _currentUser.value = user
                } else if (savedRole == UserRole.PROVIDER) {
                    val remoteProvider = supabaseClient.getProviderOwnProfile(supabaseSession.userId).getOrNull()
                        ?: supabaseClient.getProviderByPhone(savedPhone).getOrNull()
                    val remoteStatus = remoteProvider?.optString("status", "pending")?.uppercase() ?: "PENDING"
                    _providerRejectionReason.value = remoteProvider?.optString("rejection_reason", "")
                        ?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                    val defaultUser = UserEntity(
                        phone = savedPhone,
                        role = "PROVIDER",
                        name = remoteProvider?.optString("full_name")?.takeIf { it.isNotBlank() && it != "null" } ?: "Service Provider",
                        cityArea = remoteProvider?.optString("city_area")?.takeIf { it.isNotBlank() && it != "null" } ?: "",
                        status = remoteStatus,
                        isOnline = remoteProvider?.optBoolean("is_online", false) == true &&
                                (remoteStatus == "APPROVED" || remoteStatus == "ACTIVE")
                    )
                    repository.saveUser(defaultUser)
                    _currentUser.value = defaultUser
                } else {
                    val remoteUser = supabaseClient.getUserProfile(supabaseSession.userId).getOrNull()
                        ?: supabaseClient.getUserByPhone(savedPhone).getOrNull()
                    val defaultUser = UserEntity(
                        phone = savedPhone,
                        role = "CUSTOMER",
                        name = remoteUser?.optString("full_name")?.takeIf { it.isNotBlank() && it != "null" } ?: "Customer",
                        cityArea = remoteUser?.optString("city")?.takeIf { it.isNotBlank() && it != "null" } ?: "",
                        status = "ACTIVE"
                    )
                    repository.saveUser(defaultUser)
                    _currentUser.value = defaultUser
                }

                // Hydrate latest remote customer/provider jobs & ratings on app restart
                launch {
                    try {
                        if (savedRole == UserRole.CUSTOMER) {
                            restoreConciergeHistory()
                            val remoteCustJobs = supabaseClient.getCustomerJobs(supabaseSession.userId).getOrNull().orEmpty()
                            for (jObj in remoteCustJobs) {
                                val entity = jsonToServiceRequestEntity(jObj)
                                val localId = repository.syncRemoteJob(entity)
                                if (entity.status == "SEARCHING" && _activeLiveRequest.value == null) {
                                    val savedReq = entity.copy(id = localId)
                                    _activeLiveRequest.value = savedReq
                                    val rId = savedReq.remoteId
                                    if (!rId.isNullOrBlank()) {
                                        watchCustomerJobAccepted(rId, localId)
                                        startWatchingOffersForJob(rId, localId)
                                    }
                                }
                            }
                        } else {
                            val remoteProvJobs = supabaseClient.getProviderAssignedJobs(supabaseSession.userId).getOrNull().orEmpty()
                            for (jObj in remoteProvJobs) {
                                val entity = jsonToServiceRequestEntity(jObj)
                                val localId = repository.syncRemoteJob(entity)
                                if (entity.status == "ON_THE_WAY" && !entity.remoteId.isNullOrBlank()) {
                                    ProviderLocationService.start(
                                        context = getApplication(),
                                        jobId = entity.remoteId,
                                        providerId = supabaseSession.userId,
                                        destLat = entity.lat,
                                        destLng = entity.lng
                                    )
                                }
                                handleJobWonOnProviderSide(jObj.apply { put("_local_id_hint", localId) })
                            }
                        }
                    } catch (_: Exception) {}
                }

                if (_currentDestination.value == AppNavDestination.SPLASH) {
                    _currentDestination.value = if (savedRole == UserRole.PROVIDER) {
                        watchProviderProfileRealtime()
                        watchProviderJobsAndOffers(savedPhone)
                        refreshProviderStatus(userInitiated = false)
                        val latestUser = _currentUser.value ?: user
                        val isApproved = latestUser?.status?.uppercase() in setOf("APPROVED", "ACTIVE")
                        val wasOnline = (latestUser?.isOnline ?: false) && isApproved
                        if (wasOnline) {
                            toggleProviderOnline(true)
                        }
                        AppNavDestination.PROVIDER_HOME
                    } else {
                        AppNavDestination.CUSTOMER_HOME
                    }
                }
            } else {
                _currentDestination.value = AppNavDestination.LANGUAGE_SELECT
            }
        }
    }

    fun onLanguageSelected(lang: AppLanguage) {
        _language.value = lang
        _currentDestination.value = AppNavDestination.ROLE_SELECT
    }

    fun onSkipLanguage() {
        _currentDestination.value = AppNavDestination.ROLE_SELECT
    }

    fun startCreateAccount() {
        _isGuestMode.value = false
        _isSignInMode.value = false
        _otpSendError.value = null
        _currentDestination.value = AppNavDestination.PHONE_ENTRY
    }

    fun startSignIn() {
        _isGuestMode.value = false
        _isSignInMode.value = true
        _otpSendError.value = null
        _currentDestination.value = AppNavDestination.PHONE_ENTRY
    }

    fun enterGuestBrowsing() {
        _activeRole.value = UserRole.CUSTOMER
        _isGuestMode.value = true
        _currentUser.value = null
        _otpSendError.value = null
        _otpVerifyError.value = null
        _currentDestination.value = AppNavDestination.CUSTOMER_HOME
    }

    fun onSendCode(phone: String, @Suppress("UNUSED_PARAMETER") activity: Activity? = null) {
        val formattedPhone = OtpRemoteService.normalizePhone(phone)
        if (!OtpRemoteService.isValidPakistanOrE164(formattedPhone)) {
            _otpSendError.value = "Please enter a valid Pakistani mobile number (+92 3XX XXXXXXX)."
            return
        }
        val elapsedSecs = ((System.currentTimeMillis() - lastOtpSentEpochMs) / 1000L).toInt()
        if (lastOtpSentEpochMs > 0L && elapsedSecs < 45 && formattedPhone == _currentPhoneNumber.value) {
            val remaining = (45 - elapsedSecs).coerceAtLeast(1)
            _otpSendError.value = "Please wait ${remaining}s before requesting another WhatsApp code."
            return
        }

        val attemptId = authAttemptSeq.incrementAndGet()
        _currentPhoneNumber.value = formattedPhone
        _isSendingOtp.value = true
        _otpSendError.value = null
        _otpVerifyError.value = null
        firebaseVerificationId = null
        firebaseResendToken = null

        val localeCode = if (_language.value == AppLanguage.URDU) "ur" else "en"
        viewModelScope.launch {
            val sendResult = supabaseClient.sendWhatsAppOtp(formattedPhone, locale = localeCode)
            if (authAttemptSeq.get() != attemptId) return@launch
            _isSendingOtp.value = false
            if (sendResult.isSuccess) {
                lastOtpSentEpochMs = System.currentTimeMillis()
                _otpVerifyError.value = null
                _currentDestination.value = AppNavDestination.OTP_VERIFICATION
            } else {
                _otpSendError.value = sendResult.exceptionOrNull()?.message
                    ?: "Failed to send WhatsApp verification code. Please try again."
            }
        }
    }

    fun resendOtpCode(@Suppress("UNUSED_PARAMETER") activity: Activity? = null) {
        val phone = OtpRemoteService.normalizePhone(_currentPhoneNumber.value)
        if (!OtpRemoteService.isValidPakistanOrE164(phone)) {
            _otpVerifyError.value = "Invalid phone number. Please go back and re-enter your number."
            return
        }
        val elapsedSecs = ((System.currentTimeMillis() - lastOtpSentEpochMs) / 1000L).toInt()
        if (lastOtpSentEpochMs > 0L && elapsedSecs < 45) {
            val remaining = (45 - elapsedSecs).coerceAtLeast(1)
            _otpVerifyError.value = "Please wait ${remaining}s before resending the WhatsApp code."
            return
        }

        val attemptId = authAttemptSeq.incrementAndGet()
        val localeCode = if (_language.value == AppLanguage.URDU) "ur" else "en"
        _isSendingOtp.value = true
        _otpVerifyError.value = null
        viewModelScope.launch {
            val sendResult = supabaseClient.sendWhatsAppOtp(phone, locale = localeCode)
            if (authAttemptSeq.get() != attemptId) return@launch
            _isSendingOtp.value = false
            if (sendResult.isSuccess) {
                lastOtpSentEpochMs = System.currentTimeMillis()
            } else {
                _otpVerifyError.value = sendResult.exceptionOrNull()?.message
                    ?: "Could not resend WhatsApp code. Please try again."
            }
        }
    }

    fun onOtpVerified(code: String) {
        val phone = OtpRemoteService.normalizePhone(_currentPhoneNumber.value)
        val cleanCode = code.filter { it.isDigit() }
        val attemptId = authAttemptSeq.get()
        if (cleanCode.length != 6) {
            _otpVerifyError.value = "Please enter the 6-digit WhatsApp verification code."
            return
        }
        if (_isVerifyingOtp.value) return
        _isVerifyingOtp.value = true
        _otpVerifyError.value = null
        viewModelScope.launch {
            val result = supabaseClient.verifyWhatsAppOtp(phone, cleanCode)
            if (authAttemptSeq.get() != attemptId) return@launch
            _isVerifyingOtp.value = false
            if (result.isSuccess) {
                _isGuestMode.value = false
                completeVerifiedLogin(phone, result.getOrThrow())
            } else {
                _otpVerifyError.value = result.exceptionOrNull()?.message
                    ?: "Incorrect or expired WhatsApp code. Please try again."
            }
        }
    }

    private suspend fun completeVerifiedLogin(phone: String, verifyData: OtpVerifyResult) {
                val previousSession = supabaseClient.getSession()
                val sessionUserId = verifyData.userId?.takeIf { it.isNotBlank() }
                val finalToken = verifyData.accessToken?.takeIf { it.isNotBlank() && it != HomEaseSupabaseClient.SUPABASE_ANON_KEY }
                val sessionRefreshToken = verifyData.refreshToken?.takeIf { it.isNotBlank() }
                if (sessionUserId == null || finalToken == null || sessionRefreshToken == null) {
                    _otpVerifyError.value = "Authentication session was incomplete. Please try verifying again."
                    return
                }
                // If switching accounts on this device without explicit logout, unregister the prior account's binding cleanly
                if (previousSession != null && previousSession.userId.isNotBlank() && previousSession.userId != sessionUserId) {
                    unregisterActiveDeviceTokenAsync(_fcmToken.value, previousSession.accessToken)
                }
                supabaseClient.setSession(
                    SupabaseSession(
                        userId = sessionUserId,
                        phone = phone,
                        accessToken = finalToken,
                        role = _activeRole.value.name.lowercase(),
                        refreshToken = sessionRefreshToken
                    )
                )
                supabaseClient.acknowledgeSessionExpired()
                _sessionExpiredMessage.value = null

                val localUser = repository.getUser(phone)
                val isProvider = _activeRole.value == UserRole.PROVIDER

                if (isProvider) {
                    // 1. Check remote service_providers table by phone (or sessionUserId as fallback)
                    val remoteProfileRes = supabaseClient.getProviderByPhone(phone)
                    var remoteProviderProfile = remoteProfileRes.getOrNull()
                    if (remoteProviderProfile == null && sessionUserId.isNotBlank()) {
                        remoteProviderProfile = supabaseClient.getProviderOwnProfile(sessionUserId).getOrNull()
                    }

                    val hasValidRemoteProfile = remoteProviderProfile != null &&
                            remoteProviderProfile.optString("full_name").isNotBlank() &&
                            remoteProviderProfile.optString("full_name") != "Service Provider"

                    val hasValidLocalProfile = localUser != null &&
                            localUser.role == "PROVIDER" &&
                            localUser.cnicNumber.isNotBlank() &&
                            localUser.cnicNumber != "PENDING" &&
                            localUser.name.isNotBlank() &&
                            localUser.name != "Service Provider"

                    val isProviderRegistered = hasValidRemoteProfile || hasValidLocalProfile

                    if (isProviderRegistered) {
                        // Provider has registered profile; sync status from remote if available
                        // Never default an unverified provider to APPROVED on the client
                        val remoteStatus = remoteProviderProfile?.optString("status")?.uppercase()
                        val currentStatus = remoteStatus ?: localUser?.status ?: "PENDING"

                        // Map remote profile fields (bio, years_of_experience, service_categories, shop_name, etc.)
                        val remoteCategories = remoteProviderProfile?.optJSONArray("service_categories")?.let { arr ->
                            val list = mutableListOf<String>()
                            for (i in 0 until arr.length()) list.add(arr.getString(i))
                            list.joinToString(",")
                        } ?: localUser?.categoriesCsv ?: ""

                        fun JSONObject?.optClean(key: String): String? {
                            if (this == null || this.isNull(key)) return null
                            return this.optString(key, "").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                        }

                        val remoteExp = remoteProviderProfile.optClean("years_of_experience")
                            ?: localUser?.yearsExperience?.takeIf { !it.equals("null", ignoreCase = true) } ?: ""
                        val remoteBio = remoteProviderProfile.optClean("bio")
                            ?: localUser?.bio?.takeIf { !it.equals("null", ignoreCase = true) } ?: ""
                        val remoteShopName = remoteProviderProfile.optClean("business_name")
                            ?: localUser?.shopName?.takeIf { !it.equals("null", ignoreCase = true) } ?: ""
                        val remoteCnic = remoteProviderProfile.optClean("cnic_number")
                            ?: localUser?.cnicNumber?.takeIf { !it.equals("null", ignoreCase = true) } ?: ""
                        val remoteCity = remoteProviderProfile.optClean("city_area")
                            ?: localUser?.cityArea?.takeIf { !it.equals("null", ignoreCase = true) } ?: "Islamabad"
                        val remoteRadiusKm = remoteProviderProfile?.optInt("service_radius_km", 0)?.takeIf { it > 0 }
                            ?: localUser?.serviceRadiusKm?.takeIf { it > 0 } ?: 15
                        val liveGps = LocationHelper.getRawLocation(getApplication())
                        val isApproved = currentStatus == "APPROVED" || currentStatus == "ACTIVE"
                        val remoteOnline = remoteProviderProfile?.optBoolean("is_online", false) == true && isApproved
                        _providerRejectionReason.value = remoteProviderProfile.optClean("rejection_reason")
                        _isProviderResubmission.value = false

                        val user = (localUser ?: UserEntity(
                            phone = phone,
                            role = "PROVIDER",
                            name = remoteProviderProfile.optClean("full_name") ?: "Service Provider",
                            cityArea = remoteCity,
                            status = currentStatus
                        )).copy(
                            status = currentStatus,
                            profilePhotoUri = remoteProviderProfile.optClean("profile_photo_url") ?: localUser?.profilePhotoUri,
                            cnicFrontUri = remoteProviderProfile.optClean("cnic_front_url") ?: localUser?.cnicFrontUri,
                            cnicBackUri = remoteProviderProfile.optClean("cnic_back_url") ?: localUser?.cnicBackUri,
                            dateOfBirth = remoteProviderProfile.optClean("date_of_birth") ?: localUser?.dateOfBirth.orEmpty(),
                            homeAddress = remoteProviderProfile.optClean("home_address") ?: localUser?.homeAddress.orEmpty(),
                            businessPhotoUri = remoteProviderProfile.optClean("business_photo_url") ?: localUser?.businessPhotoUri,
                            referenceName = remoteProviderProfile.optClean("reference_name") ?: localUser?.referenceName.orEmpty(),
                            referencePhone = remoteProviderProfile.optClean("reference_phone") ?: localUser?.referencePhone.orEmpty(),
                            payoutMethod = remoteProviderProfile.optClean("payout_method") ?: localUser?.payoutMethod ?: "Cash",
                            payoutAccountNumber = remoteProviderProfile.optClean("payout_account_number") ?: localUser?.payoutAccountNumber.orEmpty(),
                            avgRating = remoteProviderProfile?.optDouble("avg_rating", localUser?.avgRating ?: 0.0) ?: (localUser?.avgRating ?: 0.0),
                            totalJobs = remoteProviderProfile?.optInt("total_jobs", localUser?.totalJobs ?: 0) ?: (localUser?.totalJobs ?: 0),
                            bio = remoteBio,
                            yearsExperience = remoteExp,
                            categoriesCsv = remoteCategories,
                            shopName = remoteShopName,
                            cnicNumber = remoteCnic,
                            cityArea = remoteCity,
                            serviceRadiusKm = remoteRadiusKm,
                            isOnline = remoteOnline,
                            lat = liveGps?.latitude ?: localUser?.lat,
                            lng = liveGps?.longitude ?: localUser?.lng
                        )

                        repository.saveUser(user)
                        _currentUser.value = user
                        sessionManager.saveSession(user.phone, "PROVIDER")
                        _activeRole.value = UserRole.PROVIDER
                        fetchFcmTokenAndRegister()
                        watchProviderProfileRealtime()
                        watchProviderJobsAndOffers(user.phone)
                        if (isApproved && remoteOnline) {
                            toggleProviderOnline(true)
                        }
                        _currentDestination.value = AppNavDestination.PROVIDER_HOME
                    } else {
                        // Incomplete or new provider: route to Provider Registration screen
                        fetchFcmTokenAndRegister()
                        _currentDestination.value = AppNavDestination.PROVIDER_REGISTRATION
                    }
                } else {
                    // Customer: check remote Supabase users table and jobs table first
                    val remoteUserResult = supabaseClient.getUserByPhone(phone)
                    val remoteUser = remoteUserResult.getOrNull()
                    val remoteName = remoteUser?.optString("full_name")?.ifBlank { null }
                    val remoteCity = remoteUser?.optString("city")?.ifBlank { null }

                    // Also check jobs table if customer posted jobs before
                    var lastJobName: String? = null
                    var lastJobCity: String? = null
                    if (remoteName.isNullOrBlank()) {
                        val lastJobResult = supabaseClient.getCustomerLastJob(phone)
                        val lastJob = lastJobResult.getOrNull()
                        lastJobName = lastJob?.optString("customer_name")?.ifBlank { null }
                        lastJobCity = lastJob?.optString("city_area")?.ifBlank { null }
                    }

                    val resolvedName = remoteName ?: lastJobName ?: localUser?.name?.takeIf {
                        it.isNotBlank() && it != "Valued Customer" && it != "Customer"
                    }
                    val resolvedCity = remoteCity ?: lastJobCity ?: localUser?.cityArea?.takeIf { it.isNotBlank() } ?: "Islamabad"

                    val hasExistingCustomerAccount = !resolvedName.isNullOrBlank()

                    if (hasExistingCustomerAccount) {
                        val customerUser = (localUser ?: UserEntity(
                            phone = phone,
                            role = "CUSTOMER",
                            name = resolvedName!!,
                            cityArea = resolvedCity,
                            status = "ACTIVE"
                        )).copy(
                            name = resolvedName!!,
                            cityArea = resolvedCity,
                            status = "ACTIVE"
                        )

                        repository.saveUser(customerUser)
                        _currentUser.value = customerUser
                        sessionManager.saveSession(phone, "CUSTOMER")
                        _activeRole.value = UserRole.CUSTOMER
                        fetchFcmTokenAndRegister()
                        _currentDestination.value = AppNavDestination.CUSTOMER_HOME
                    } else {
                        // Incomplete or new customer: route to Customer Registration screen
                        fetchFcmTokenAndRegister()
                        _currentDestination.value = AppNavDestination.CUSTOMER_REGISTRATION
                    }
                }
    }

    fun completeCustomerRegistration(user: UserEntity) {
        viewModelScope.launch {
            repository.saveUser(user)
            sessionManager.saveSession(user.phone, "CUSTOMER")
            _currentUser.value = user
            _activeRole.value = UserRole.CUSTOMER
            supabaseClient.upsertUser(user)
            fetchFcmTokenAndRegister()
            _currentDestination.value = AppNavDestination.CUSTOMER_HOME
        }
    }

    fun openEditRejectedProviderApplication() {
        _providerRegistrationError.value = null
        _isProviderResubmission.value = true
        _currentDestination.value = AppNavDestination.PROVIDER_REGISTRATION
    }

    fun startProviderOnboardingVoiceSession(seedDraft: JSONObject) {
        if (!supabaseClient.isAuthenticated()) return
        voiceController.stopAll()
        viewModelScope.launch {
            geminiLiveClient.startProviderOnboardingSession(
                conversationId = _providerOnboardingConversationId.value,
                seedDraft = seedDraft,
                isResubmission = _isProviderResubmission.value,
                rejectionReason = _providerRejectionReason.value,
                language = _language.value.code,
                accessTokenProvider = { getBearerTokenOrNull() }
            )
        }
    }

    fun syncProviderOnboardingDraftState(draftObj: ProviderOnboardingDraft, patchJson: JSONObject) {
        _providerOnboardingDraft.value = draftObj
        viewModelScope.launch {
            geminiLiveClient.syncOnboardingState(
                draft = patchJson,
                archive = false,
                accessTokenProvider = { getBearerTokenOrNull() }
            )
        }
    }

    fun sendProviderOnboardingTextTurn(text: String) {
        geminiLiveClient.sendLiveTextTurn(text)
    }

    fun toggleProviderOnboardingVoiceMute() {
        geminiLiveClient.toggleMute()
    }

    fun stopProviderOnboardingVoice() {
        geminiLiveClient.stopSession()
    }

    fun clearProviderOnboardingTriggers() {
        _providerOnboardingRequestedDocTarget.value = null
        _providerOnboardingRequestedLocationPin.value = false
    }

    fun completeProviderRegistration(user: UserEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _providerRegistrationLoading.value = true
            _providerRegistrationError.value = null

            val pendingUser = user.copy(status = "PENDING", isOnline = false)
            val result = if (_isProviderResubmission.value) {
                providerRemoteService.resubmitProviderApplication(pendingUser)
            } else {
                providerRemoteService.submitProviderRegistration(pendingUser)
            }

            _providerRegistrationLoading.value = false
            if (result.isSuccess) {
                geminiLiveClient.stopSession()
                geminiLiveClient.syncOnboardingState(
                    draft = JSONObject().put("focused_card", "review"),
                    archive = true,
                    accessTokenProvider = { getBearerTokenOrNull() }
                )
                _providerOnboardingConversationId.value = null
                _providerOnboardingDraft.value = null
                _providerOnboardingTurns.value = emptyList()
                _providerRejectionReason.value = null
                _isProviderResubmission.value = false
                repository.saveUser(pendingUser)
                sessionManager.saveSession(pendingUser.phone, "PROVIDER")
                _currentUser.value = pendingUser
                _activeRole.value = UserRole.PROVIDER
                fetchFcmTokenAndRegister()
                onSuccess()
            } else {
                val error = result.exceptionOrNull()?.message ?: "Provider registration failed on server"
                _providerRegistrationError.value = error
            }
        }
    }

    fun proceedToProviderDashboard() {
        watchProviderProfileRealtime()
        val phone = _currentPhoneNumber.value
        if (phone.isNotBlank()) {
            watchProviderJobsAndOffers(phone)
        }
        _currentDestination.value = AppNavDestination.PROVIDER_HOME
    }

    private fun isNetworkException(throwable: Throwable?): Boolean {
        var current = throwable
        while (current != null) {
            if (current is java.net.UnknownHostException ||
                current is java.net.SocketTimeoutException ||
                current is java.net.ConnectException ||
                current is java.net.NoRouteToHostException ||
                current is javax.net.ssl.SSLException
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun formatActionError(actionPrefix: String, throwable: Throwable?, defaultMessage: String): String {
        if (throwable is SessionExpiredException) {
            return throwable.message ?: "Your session has expired. Please sign in again."
        }
        if (isNetworkException(throwable)) {
            return "Connection error: $actionPrefix. Check your internet connection and try again."
        }
        val detail = throwable?.message?.takeIf { it.isNotBlank() } ?: defaultMessage
        return "$actionPrefix: $detail"
    }

    private fun handleSessionExpired(message: String) {
        sessionManager.clearSession()
        supabaseClient.clearSession()
        _isSubmittingRequest.value = false
        _isProviderActionLoading.value = false

        val dest = _currentDestination.value
        val isAuthScreen = dest in setOf(
            AppNavDestination.SPLASH,
            AppNavDestination.LANGUAGE_SELECT,
            AppNavDestination.ROLE_SELECT,
            AppNavDestination.AUTH_CHOICE,
            AppNavDestination.PHONE_ENTRY,
            AppNavDestination.OTP_VERIFICATION
        )
        if (isAuthScreen) {
            supabaseClient.acknowledgeSessionExpired()
            return
        }

        _currentUser.value = null
        _sessionExpiredMessage.value = message
    }

    fun confirmSessionExpiredSignIn() {
        voiceController.stopAll()
        geminiLiveClient.stopSession()
        val tokenSnapshot = _fcmToken.value
        val jwtSnapshot = supabaseClient.getSession()?.accessToken
        authAttemptSeq.incrementAndGet()
        ProviderLocationService.stop(getApplication())
        unregisterActiveDeviceTokenAsync(tokenSnapshot, jwtSnapshot)
        supabaseClient.acknowledgeSessionExpired()
        firebasePhoneAuthService.signOut()
        firebaseVerificationId = null
        firebaseResendToken = null
        _isSendingOtp.value = false
        _isVerifyingOtp.value = false
        _sessionExpiredMessage.value = null
        _requestSubmissionError.value = null
        _providerActionError.value = null
        _otpSendError.value = null
        _otpVerifyError.value = null
        _activeChatJob.value = null
        sessionManager.clearSession()
        supabaseClient.clearSession()
        acknowledgedJobWonIds.clear()
        _currentUser.value = null
        _activeLiveRequest.value = null
        _trackingJob.value = null
        _fullscreenPingJob.value = null
        _isSignInMode.value = true
        _currentDestination.value = AppNavDestination.PHONE_ENTRY
    }

    fun logout() {
        voiceController.stopAll()
        geminiLiveClient.stopSession()
        val tokenSnapshot = _fcmToken.value
        val jwtSnapshot = supabaseClient.getSession()?.accessToken
        val wasProvider = _activeRole.value == UserRole.PROVIDER
        authAttemptSeq.incrementAndGet()
        lastOtpSentEpochMs = 0L
        ProviderLocationService.stop(getApplication())
        if (wasProvider && !jwtSnapshot.isNullOrBlank()) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { supabaseClient.updateProviderPresence(isOnline = false) }
            }
        }
        bookingIdempotencyStore.clearKey(supabaseClient.getSession()?.userId)
        unregisterActiveDeviceTokenAsync(tokenSnapshot, jwtSnapshot)
        supabaseClient.acknowledgeSessionExpired()
        firebasePhoneAuthService.signOut()
        firebaseVerificationId = null
        firebaseResendToken = null
        _isGuestMode.value = false
        _isSendingOtp.value = false
        _isVerifyingOtp.value = false
        _sessionExpiredMessage.value = null
        _activeChatJob.value = null
        _activeLiveRequest.value = null
        _trackingJob.value = null
        _fullscreenPingJob.value = null
        sessionManager.clearSession()
        supabaseClient.clearSession()
        conciergePrefs.edit().clear().apply()
        _isConciergeOpen.value = false
        _conciergeConversationId.value = null
        _conciergeMessages.value = emptyList()
        _conciergeDraft.value = null
        _conciergeLiveOffers.value = emptyList()
        _conciergeLiveBookings.value = emptyList()
        _conciergePendingConfirmation.value = null
        _conciergeStreamingText.value = ""
        _conciergeStatusText.value = null
        _conciergeError.value = null
        _isProviderCopilotOpen.value = false
        _providerCopilotConversationId.value = null
        _providerCopilotMessages.value = emptyList()
        _providerCopilotPendingConfirmation.value = null
        _providerCopilotStreamingText.value = ""
        _providerCopilotStatusText.value = null
        _providerCopilotError.value = null
        _providerDashboardSummary.value = null
        _providerRankedOpportunities.value = emptyList()
        acknowledgedJobWonIds.clear()
        _currentUser.value = null
        _currentDestination.value = AppNavDestination.ROLE_SELECT
    }

    fun deleteAccount(onComplete: (String?) -> Unit) {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) {
            onComplete("Sign in before deleting an account.")
            return
        }
        viewModelScope.launch {
            val res = supabaseClient.deleteAccount()
            res.onSuccess {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { AppDatabase.getDatabase(getApplication()).clearAllTables() }
                }
                logout()
                onComplete(null)
            }.onFailure { err ->
                onComplete(err.message ?: "Unable to delete account right now.")
            }
        }
    }

    private suspend fun getBearerTokenOrNull(): String? {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) return null
        return supabaseClient.requireValidAuthHeaders()
            .getOrNull()
            ?.get("Authorization")
            ?.removePrefix("Bearer ")
            ?.trim()
    }

    fun openConcierge(initialPrompt: String? = null, startListeningImmediately: Boolean = false) {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) {
            _isGuestMode.value = false
            _isSignInMode.value = true
            _otpSendError.value = "Sign in with WhatsApp to chat with HomEase AI."
            _currentDestination.value = AppNavDestination.PHONE_ENTRY
            return
        }
        _conciergeError.value = null
        _isConciergeOpen.value = true
        voiceController.setSessionActive(true, _language.value)
        viewModelScope.launch {
            restoreConciergeHistory()
            val trimmed = initialPrompt?.trim()
            if (!trimmed.isNullOrBlank()) {
                sendConciergeMessage(trimmed, fromVoice = false)
            } else if (startListeningImmediately && geminiLiveClient.hasMicPermission()) {
                startGeminiLiveSession()
            }
        }
    }

    fun startGeminiLiveSession() {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) return
        voiceController.stopAll()
        val user = _currentUser.value
        geminiLiveClient.startLiveSession(
            conversationId = _conciergeConversationId.value,
            cityArea = user?.cityArea?.ifBlank { null },
            fullAddress = bestCustomerAddress(user),
            lat = user?.lat,
            lng = user?.lng,
            language = _language.value.code,
            accessTokenProvider = { getBearerTokenOrNull() }
        )
    }

    fun openConciergeAddressModal() {
        _conciergeAddressModalMode.value = if (hasSavedOrDraftAddress()) "confirm_saved" else "missing"
        _conciergeRequiresAddressModal.value = true
    }

    fun dismissConciergeAddressModal() {
        _conciergeRequiresAddressModal.value = false
    }

    fun confirmCurrentConciergeLocation() {
        val user = _currentUser.value
        val draft = _conciergeDraft.value
        val area = draft?.cityArea?.trim()?.takeIf { it.isNotBlank() } ?: user?.cityArea?.trim().orEmpty()
        val addr = draft?.fullAddress?.trim()?.takeIf { it.isNotBlank() } ?: bestCustomerAddress(user).orEmpty()
        if (addr.length < 4) {
            _conciergeAddressModalMode.value = "missing"
            return
        }
        val lat = draft?.lat ?: user?.lat
        val lng = draft?.lng ?: user?.lng
        _conciergeRequiresAddressModal.value = false

        viewModelScope.launch {
            val savedRes = geminiLiveClient.saveDraftAddress(
                conversationId = _conciergeConversationId.value,
                cityArea = area,
                fullAddress = addr,
                lat = lat,
                lng = lng,
                confirmExisting = true,
                accessTokenProvider = { getBearerTokenOrNull() }
            )
            if (savedRes != null) {
                savedRes.draft?.let { _conciergeDraft.value = it }
                if (savedRes.staleInvalidated) _conciergePendingConfirmation.value = null
            } else {
                _conciergeDraft.value = (draft ?: ConciergeDraftPlan()).copy(
                    cityArea = area.ifBlank { draft?.cityArea },
                    fullAddress = addr,
                    lat = lat,
                    lng = lng,
                    addressConfirmed = true
                )
            }
            val prompt = if (area.isNotBlank()) {
                "I confirm using $addr in $area for this request. Please prepare my booking confirmation now."
            } else {
                "I confirm using $addr for this request. Please prepare my booking confirmation now."
            }
            if (geminiLiveConnected.value) {
                geminiLiveClient.sendLiveTextTurn(prompt)
            } else {
                sendConciergeMessage(prompt, fromVoice = false)
            }
        }
    }

    fun saveConciergePopupAddress(
        cityArea: String,
        fullAddress: String,
        lat: Double? = null,
        lng: Double? = null,
        saveAsDefault: Boolean = false
    ) {
        val cleanAddr = fullAddress.trim().take(220)
        val cleanArea = cityArea.trim().take(80)
        if (cleanAddr.length < 4) return

        val prevDraft = _conciergeDraft.value
        val prevAddr = prevDraft?.fullAddress?.trim().orEmpty()
        val locationChanged = !prevAddr.equals(cleanAddr, ignoreCase = true) || lat != prevDraft?.lat || lng != prevDraft?.lng
        if (locationChanged) {
            _conciergePendingConfirmation.value = null
        }

        viewModelScope.launch {
            _isGeocodingPopupAddress.value = true
            var resolvedLat = lat
            var resolvedLng = lng
            var finalArea = cleanArea
            if (resolvedLat == null || resolvedLng == null) {
                val query = if (finalArea.isBlank()) cleanAddr else "$cleanAddr, $finalArea"
                val match = runCatching {
                    GeoapifyService.searchAutocomplete(
                        query = query,
                        proximityLat = _currentUser.value?.lat ?: 33.6844,
                        proximityLng = _currentUser.value?.lng ?: 73.0479,
                        limit = 1
                    ).firstOrNull()
                }.getOrNull()
                if (match != null) {
                    resolvedLat = match.lat
                    resolvedLng = match.lng
                    if (finalArea.isBlank() && match.city.isNotBlank()) {
                        finalArea = if (match.suburb.isNotBlank()) "${match.city} - ${match.suburb}" else match.city
                    }
                } else {
                    // Never reuse mismatched GPS coords from a prior neighborhood
                    resolvedLat = null
                    resolvedLng = null
                }
            }
            _isGeocodingPopupAddress.value = false
            _conciergeRequiresAddressModal.value = false

            // Never overwrite default customer home address unless explicit permission granted
            val user = _currentUser.value
            if (saveAsDefault && user != null) {
                val existing = user.savedAddressesCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }
                val merged = (listOf(cleanAddr) + existing.filterNot { it.equals(cleanAddr, ignoreCase = true) }).take(6)
                val newCsv = merged.joinToString("|")
                val updatedArea = finalArea.ifBlank { user.cityArea }
                updateCustomerProfile(user.name, updatedArea, newCsv, resolvedLat, resolvedLng)
                _currentUser.value = _currentUser.value?.copy(
                    homeAddress = cleanAddr,
                    cityArea = updatedArea,
                    savedAddressesCsv = newCsv,
                    lat = resolvedLat ?: user.lat,
                    lng = resolvedLng ?: user.lng
                )
            }

            val savedRes = geminiLiveClient.saveDraftAddress(
                conversationId = _conciergeConversationId.value,
                cityArea = finalArea,
                fullAddress = cleanAddr,
                lat = resolvedLat,
                lng = resolvedLng,
                confirmExisting = false,
                accessTokenProvider = { getBearerTokenOrNull() }
            )
            if (savedRes != null) {
                savedRes.draft?.let { _conciergeDraft.value = it }
                if (savedRes.staleInvalidated) _conciergePendingConfirmation.value = null
            } else {
                _conciergeDraft.value = (_conciergeDraft.value ?: ConciergeDraftPlan()).copy(
                    cityArea = finalArea.ifBlank { _conciergeDraft.value?.cityArea },
                    fullAddress = cleanAddr,
                    lat = resolvedLat,
                    lng = resolvedLng,
                    addressConfirmed = true
                )
            }
            val coordNote = if (resolvedLat != null && resolvedLng != null) " (with matching GPS coordinates pinned)" else ""
            val prompt = if (finalArea.isNotBlank()) {
                "My updated service address for this request is $cleanAddr in $finalArea$coordNote. Please prepare a fresh booking confirmation now."
            } else {
                "My updated service address for this request is $cleanAddr$coordNote. Please prepare a fresh booking confirmation now."
            }
            if (geminiLiveConnected.value) {
                geminiLiveClient.sendLiveTextTurn(prompt)
            } else {
                sendConciergeMessage(prompt, fromVoice = false)
            }
        }
    }

    fun stopGeminiLiveSession() {
        geminiLiveClient.stopSession()
    }

    fun closeConcierge() {
        geminiLiveClient.stopSession()
        voiceController.stopAll()
        voiceController.setSessionActive(false, _language.value)
        _isConciergeOpen.value = false
    }

    fun onStartVoiceListening(autoSendFinal: Boolean = true) {
        if (_isConciergeOpen.value && !_isProviderCopilotOpen.value && !geminiLiveFallbackActive.value) {
            startGeminiLiveSession()
        } else {
            voiceController.setSessionActive(true, _language.value)
            voiceController.startListening(autoSendFinal = autoSendFinal)
        }
    }

    fun onStopVoiceListening() {
        if (geminiLiveConnected.value) {
            geminiLiveClient.stopSession()
        } else {
            voiceController.stopListening()
        }
    }
    fun onVoiceLanguageSelected(mode: VoiceLanguageMode) = voiceController.setLanguageMode(mode)
    fun onToggleVoiceContinuous() = voiceController.toggleContinuousMode(!voiceController.continuousMode.value)
    fun onToggleVoiceMute() {
        if (_isConciergeOpen.value && (geminiLiveConnected.value || !geminiLiveFallbackActive.value)) {
            geminiLiveClient.toggleMute()
        } else {
            voiceController.toggleMute()
        }
    }
    fun onInterruptVoicePlayback() {
        if (geminiLiveConnected.value) {
            geminiLiveClient.interruptPlayback()
        } else {
            voiceController.interruptPlayback()
        }
    }
    fun onUpdateVoiceTranscript(text: String) = voiceController.updateEditableTranscript(text)
    fun onSubmitVoiceTranscript() = voiceController.submitEditedTranscript()
    fun onRefreshVoiceCapabilities() = voiceController.refreshCapabilities()

    fun onAppBackgroundedForVoice() {
        appInForeground = false
        geminiLiveClient.interruptOrPause("Live voice paused while app moved to background.")
        voiceController.onAppBackgrounded()
    }

    fun onAppForegroundedForVoice() {
        appInForeground = true
        if (_isConciergeOpen.value || _isProviderCopilotOpen.value) {
            voiceController.setSessionActive(true, _language.value)
        }
    }

    // =========================================================================
    // PHASE 5 PROVIDER COPILOT & DASHBOARD METHODS
    // =========================================================================

    fun loadProviderDashboardData() {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) return
        viewModelScope.launch {
            supabaseClient.fetchProviderDashboardSummary().getOrNull()?.let { summary ->
                _providerDashboardSummary.value = summary
            }
            val filter = _providerOpportunityFilter.value
            supabaseClient.fetchProviderRankedOpportunities(null, filter).getOrNull()?.let { list ->
                _providerRankedOpportunities.value = list
            }
        }
    }

    fun setProviderOpportunityFilter(filter: String) {
        _providerOpportunityFilter.value = filter
        loadProviderDashboardData()
    }

    fun openProviderCopilot(initialPrompt: String? = null, startListeningImmediately: Boolean = false) {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) {
            _otpSendError.value = "Sign in with WhatsApp to use Provider Copilot."
            _currentDestination.value = AppNavDestination.PHONE_ENTRY
            return
        }
        _isConciergeOpen.value = false
        _providerCopilotError.value = null
        _isProviderCopilotOpen.value = true
        voiceController.setSessionActive(true, _language.value)
        viewModelScope.launch {
            restoreProviderCopilotHistory()
            loadProviderDashboardData()
            val trimmed = initialPrompt?.trim()
            if (!trimmed.isNullOrBlank()) {
                sendProviderCopilotMessage(trimmed, fromVoice = false)
            } else if (startListeningImmediately && voiceController.hasMicPermission()) {
                voiceController.startListening(autoSendFinal = true)
            }
        }
    }

    fun closeProviderCopilot() {
        voiceController.stopAll()
        voiceController.setSessionActive(false, _language.value)
        _isProviderCopilotOpen.value = false
    }

    fun restoreProviderCopilotHistory() {
        viewModelScope.launch {
            val savedId = _providerCopilotConversationId.value
            val hist = conciergeService.loadHistory(savedId, assistantRole = "provider") { getBearerTokenOrNull() }
            if (hist.success) {
                if (!hist.conversationId.isNullOrBlank()) {
                    _providerCopilotConversationId.value = hist.conversationId
                    conciergePrefs.edit().putString("provider_conv_id", hist.conversationId).apply()
                }
                _providerCopilotMessages.value = hist.messages
                _providerCopilotPendingConfirmation.value = hist.pendingConfirmation
                _providerCopilotEnabled.value = hist.providerCopilotEnabled
                _providerCopilotActionsEnabled.value = hist.actionsEnabled && hist.providerCopilotActionsEnabled
            }
        }
    }

    fun sendProviderCopilotMessage(text: String, fromVoice: Boolean = false) {
        val clean = text.trim().take(700)
        if (clean.length < 2 || _providerCopilotBusy.value) return
        lastTurnWasVoice = fromVoice
        val localMsg = ConciergeMessage(
            id = "prov_local_${UUID.randomUUID()}",
            role = "user",
            content = clean
        )
        _providerCopilotMessages.value = _providerCopilotMessages.value + localMsg
        _providerCopilotBusy.value = true
        _providerCopilotError.value = null
        _providerCopilotStreamingText.value = ""
        _providerCopilotStatusText.value = null
        voiceController.onBackendRequestStarted(isVoiceTurn = fromVoice)
        val idempKey = UUID.randomUUID().toString()

        viewModelScope.launch {
            val res = conciergeService.sendTurn(
                message = clean,
                conversationId = _providerCopilotConversationId.value,
                cityArea = _currentUser.value?.cityArea?.ifBlank { null },
                fullAddress = null, // Never send residential street PII to Provider Copilot
                lat = null,
                lng = null,
                language = _language.value.code,
                idempotencyKey = idempKey,
                inputModality = if (fromVoice) "voice" else "text",
                assistantRole = "provider",
                accessTokenProvider = { getBearerTokenOrNull() },
                onStatusUpdate = { status ->
                    _providerCopilotStatusText.value = status
                    voiceController.onBackendStatusEvent(status)
                },
                onStreamDelta = { partial -> _providerCopilotStreamingText.value = partial }
            )
            _providerCopilotBusy.value = false
            _providerCopilotStreamingText.value = ""
            _providerCopilotStatusText.value = null

            if (!res.success) {
                val errMsg = res.error ?: "Provider Copilot unavailable right now."
                _providerCopilotError.value = errMsg
                voiceController.onBackendResponseReceived(null, null, _providerCopilotActionsEnabled.value, fromVoice, errMsg)
                return@launch
            }
            if (!res.conversationId.isNullOrBlank()) {
                _providerCopilotConversationId.value = res.conversationId
                conciergePrefs.edit().putString("provider_conv_id", res.conversationId).apply()
            }
            res.assistantMessage?.let { assistantMsg ->
                _providerCopilotMessages.value = _providerCopilotMessages.value + assistantMsg
                assistantMsg.cards?.providerDashboard?.let { _providerDashboardSummary.value = it }
                if (assistantMsg.cards?.providerOpportunities?.isNotEmpty() == true) {
                    _providerRankedOpportunities.value = assistantMsg.cards.providerOpportunities
                }
            }
            _providerCopilotPendingConfirmation.value = res.pendingConfirmation
            _providerCopilotActionsEnabled.value = res.actionsEnabled
            voiceController.onBackendResponseReceived(
                assistantText = res.assistantMessage?.content,
                pendingConfirmation = res.pendingConfirmation,
                actionsEnabled = res.actionsEnabled,
                wasVoiceTurn = fromVoice,
                fallbackError = null
            )
        }
    }

    fun confirmProviderCopilotAction(confirmation: ConciergeConfirmationCard) {
        if (_providerCopilotConfirmBusy.value) return
        _providerCopilotConfirmBusy.value = true
        _providerCopilotError.value = null
        voiceController.stopListening()
        val idempKey = "prov_confirm_${confirmation.id}"

        viewModelScope.launch {
            val res = conciergeService.confirmAction(confirmation, idempKey, assistantRole = "provider") { getBearerTokenOrNull() }
            _providerCopilotConfirmBusy.value = false
            if (!res.success) {
                _providerCopilotError.value = res.error ?: "Action confirmation failed."
                restoreProviderCopilotHistory()
                return@launch
            }
            _providerCopilotPendingConfirmation.value = null
            voiceController.clearConfirmationState()
            res.assistantMessage?.let { msgText ->
                _providerCopilotMessages.value = _providerCopilotMessages.value + ConciergeMessage(
                    id = "prov_confirm_${UUID.randomUUID()}",
                    role = "assistant",
                    content = msgText
                )
                if (lastTurnWasVoice && !voiceController.isMuted.value) {
                    voiceController.speakAssistantText(msgText)
                }
            }
            loadProviderDashboardData()
            val phone = _currentPhoneNumber.value
            if (phone.isNotBlank()) {
                watchProviderJobsAndOffers(phone)
            }
        }
    }

    fun resetProviderCopilotConversation() {
        voiceController.stopAll()
        viewModelScope.launch {
            conciergeService.resetConversation(assistantRole = "provider") { getBearerTokenOrNull() }
            conciergePrefs.edit().remove("provider_conv_id").apply()
            _providerCopilotConversationId.value = null
            _providerCopilotMessages.value = emptyList()
            _providerCopilotPendingConfirmation.value = null
            _providerCopilotError.value = null
        }
    }

    fun restoreConciergeHistory() {
        viewModelScope.launch {
            val savedId = _conciergeConversationId.value
            val hist = conciergeService.loadHistory(savedId) { getBearerTokenOrNull() }
            if (hist.success) {
                if (!hist.conversationId.isNullOrBlank()) {
                    _conciergeConversationId.value = hist.conversationId
                    conciergePrefs.edit().putString("conv_id", hist.conversationId).apply()
                }
                _conciergeMessages.value = hist.messages
                _conciergeDraft.value = hist.draft
                _conciergePendingConfirmation.value = hist.pendingConfirmation
                _conciergeActionsEnabled.value = hist.actionsEnabled
                _smartBookingEnabled.value = hist.smartBookingEnabled
                _activeSmartBookingPolicy.value = hist.activeSmartPolicy
            }
        }
    }

    fun sendConciergeMessage(text: String, fromVoice: Boolean = false) {
        val clean = text.trim().take(700)
        if (clean.length < 2 || _conciergeBusy.value) return
        if (geminiLiveConnected.value && !fromVoice) {
            geminiLiveClient.sendLiveTextTurn(clean)
            return
        }
        lastTurnWasVoice = fromVoice
        val localMsg = ConciergeMessage(
            id = "local_${UUID.randomUUID()}",
            role = "user",
            content = clean
        )
        _conciergeMessages.value = _conciergeMessages.value + localMsg
        _conciergeBusy.value = true
        _conciergeError.value = null
        _conciergeStreamingText.value = ""
        _conciergeStatusText.value = null
        voiceController.onBackendRequestStarted(isVoiceTurn = fromVoice)
        val user = _currentUser.value
        val idempKey = UUID.randomUUID().toString()

        viewModelScope.launch {
            val res = conciergeService.sendTurn(
                message = clean,
                conversationId = _conciergeConversationId.value,
                cityArea = user?.cityArea?.ifBlank { null },
                fullAddress = bestCustomerAddress(user),
                lat = user?.lat,
                lng = user?.lng,
                language = _language.value.code,
                idempotencyKey = idempKey,
                inputModality = if (fromVoice) "voice" else "text",
                accessTokenProvider = { getBearerTokenOrNull() },
                onStatusUpdate = { status ->
                    _conciergeStatusText.value = status
                    voiceController.onBackendStatusEvent(status)
                },
                onStreamDelta = { partial -> _conciergeStreamingText.value = partial }
            )
            _conciergeBusy.value = false
            _conciergeStreamingText.value = ""
            _conciergeStatusText.value = null

            if (!res.success) {
                val errMsg = res.error ?: "Assistant unavailable right now."
                _conciergeError.value = errMsg
                voiceController.onBackendResponseReceived(null, null, _conciergeActionsEnabled.value, fromVoice, errMsg)
                return@launch
            }
            if (!res.conversationId.isNullOrBlank()) {
                _conciergeConversationId.value = res.conversationId
                conciergePrefs.edit().putString("conv_id", res.conversationId).apply()
            }
            res.assistantMessage?.let { assistantMsg ->
                _conciergeMessages.value = _conciergeMessages.value + assistantMsg
            }
            if (res.draft != null) _conciergeDraft.value = res.draft
            _conciergePendingConfirmation.value = res.pendingConfirmation
            _conciergeActionsEnabled.value = res.actionsEnabled
            val assistantReplyLower = res.assistantMessage?.content?.lowercase().orEmpty()
            val draftMissingAddr = (_conciergeDraft.value?.fullAddress.isNullOrBlank()) &&
                (assistantReplyLower.contains("edit address") || assistantReplyLower.contains("street address") || assistantReplyLower.contains("add your address"))
            if (res.pendingConfirmation != null) {
                _conciergeRequiresAddressModal.value = false
            } else if (draftMissingAddr) {
                _conciergeRequiresAddressModal.value = true
            }
            voiceController.onBackendResponseReceived(
                assistantText = res.assistantMessage?.content,
                pendingConfirmation = res.pendingConfirmation,
                actionsEnabled = res.actionsEnabled,
                wasVoiceTurn = fromVoice,
                fallbackError = null
            )
        }
    }

    fun confirmConciergeAction(confirmation: ConciergeConfirmationCard) {
        if (_conciergeConfirmBusy.value) return
        _conciergeConfirmBusy.value = true
        _conciergeError.value = null
        voiceController.stopListening()
        val idempKey = "confirm_${confirmation.id}"

        viewModelScope.launch {
            val res = conciergeService.confirmAction(confirmation, idempKey) { getBearerTokenOrNull() }
            _conciergeConfirmBusy.value = false
            if (!res.success) {
                _conciergeError.value = res.error ?: "Confirmation failed."
                restoreConciergeHistory()
                return@launch
            }
            _conciergePendingConfirmation.value = null
            voiceController.clearConfirmationState()
            if (confirmation.actionName == "submit_service_request") {
                _conciergeDraft.value = null
            }
            res.assistantMessage?.let { msgText ->
                _conciergeMessages.value = _conciergeMessages.value + ConciergeMessage(
                    id = "confirm_${UUID.randomUUID()}",
                    role = "assistant",
                    content = msgText
                )
                if (lastTurnWasVoice && !voiceController.isMuted.value) {
                    voiceController.speakAssistantText(msgText)
                }
            }
            val uid = supabaseClient.getSession()?.userId
            if (!uid.isNullOrBlank()) {
                val remoteJobs = supabaseClient.getCustomerJobs(uid).getOrNull().orEmpty()
                for (jObj in remoteJobs) {
                    val entity = jsonToServiceRequestEntity(jObj)
                    val localId = repository.syncRemoteJob(entity)
                    if (confirmation.actionName == "submit_service_request" && entity.remoteId == res.createdJobId) {
                        val saved = entity.copy(id = localId)
                        _activeLiveRequest.value = saved
                        watchCustomerJobAccepted(entity.remoteId!!, localId)
                        startWatchingOffersForJob(entity.remoteId, localId)
                    }
                }
            }
        }
    }

    fun setOfferSortStrategy(strategy: com.example.data.model.OfferSortStrategy) {
        _offerSortStrategy.value = strategy
        val jobId = _activeLiveRequest.value?.remoteId?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            refreshServerRankedOffers(jobId)
        }
    }

    private suspend fun refreshServerRankedOffers(remoteJobId: String) {
        val strat = _offerSortStrategy.value.wireName
        supabaseClient.fetchRankedJobOffers(remoteJobId, strategy = strat).getOrNull()?.let { rows ->
            _serverRankedOffers.value = rows.associateBy { it.offerId }
        }
        supabaseClient.fetchCustomerDispatchStatus(remoteJobId).getOrNull()?.let { progress ->
            _dispatchProgress.value = progress
            _activeSmartBookingPolicy.value = progress.latestPolicy
            if (progress.eligibleOnlineCount > 0 || _dispatchedEligibleProviders.value == null) {
                _dispatchedEligibleProviders.value = progress.eligibleOnlineCount
            }
        }
    }

    fun stopSmartBooking(jobId: String, policyId: String? = null) {
        viewModelScope.launch {
            val rpcOk = supabaseClient.cancelSmartBookingPolicy(jobId, policyId, "Stopped by customer").getOrDefault(false)
            val edgeOk = if (!rpcOk) conciergeService.stopSmartBooking(jobId, policyId) { getBearerTokenOrNull() } else true
            if (rpcOk || edgeOk) {
                _activeSmartBookingPolicy.value = _activeSmartBookingPolicy.value?.takeIf { it.jobId != jobId }
                refreshServerRankedOffers(jobId)
            }
        }
    }

    fun enableSmartBookingOnActiveJob(config: SmartBookingPolicyConfig) {
        val req = _activeLiveRequest.value ?: return
        val remoteId = req.remoteId?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            _requestSubmissionError.value = null
            val res = supabaseClient.enableSmartBookingPolicy(
                jobId = remoteId,
                maxPriceRs = config.maxPriceRs,
                minRating = config.minRating,
                strategy = config.strategy,
                maxWaitMinutes = config.maxWaitMinutes,
                requirePriorProvider = config.requirePriorProvider,
                priorProviderId = config.preferredPriorProviderId,
                createdBy = "manual_ui",
                autoNegotiate = config.autoNegotiate
            )
            if (res.isFailure) {
                _requestSubmissionError.value = formatActionError(
                    actionPrefix = "Smart Booking unavailable",
                    throwable = res.exceptionOrNull(),
                    defaultMessage = "Could not activate Smart Booking policy"
                )
                return@launch
            }
            val (policy, immediate) = res.getOrThrow()
            _activeSmartBookingPolicy.value = policy
            if (immediate) {
                val uid = supabaseClient.getSession()?.userId
                if (!uid.isNullOrBlank()) {
                    syncRemoteCustomerJobs(uid)
                }
            } else {
                refreshServerRankedOffers(remoteId)
            }
        }
    }

    private suspend fun syncRemoteCustomerJobs(uid: String) {
        val pending = bookingIdempotencyStore.peekPendingSubmission(uid)
        val remoteJobs = supabaseClient.getCustomerJobs(uid).getOrNull().orEmpty()
        for (jObj in remoteJobs) {
            val entity = jsonToServiceRequestEntity(jObj)
            val localId = repository.syncRemoteJob(entity)
            val synced = entity.copy(id = localId)
            if (_activeLiveRequest.value?.remoteId == entity.remoteId) {
                _activeLiveRequest.value = synced
            }
            if (pending != null && jObj.optString("client_request_id") == pending.clientRequestId) {
                bookingIdempotencyStore.clearKey(uid)
                if (_activeLiveRequest.value == null && entity.status !in listOf("COMPLETED", "CANCELLED")) {
                    _activeLiveRequest.value = synced
                    _trackingJob.value = synced
                }
            }
        }
    }

    fun resetConciergeConversation() {
        geminiLiveClient.stopSession()
        voiceController.stopAll()
        viewModelScope.launch {
            conciergeService.resetConversation { getBearerTokenOrNull() }
            conciergePrefs.edit().remove("conv_id").apply()
            _conciergeConversationId.value = null
            _conciergeMessages.value = emptyList()
            _conciergeDraft.value = null
            _conciergeLiveOffers.value = emptyList()
            _conciergeLiveBookings.value = emptyList()
            _conciergePendingConfirmation.value = null
            _conciergeError.value = null
        }
    }

    fun openConciergeDraftInVisitPlan(draft: ConciergeDraftPlan) {
        geminiLiveClient.stopSession()
        voiceController.stopAll()
        _isConciergeOpen.value = false
        startNewRequestFlow(
            categoryId = draft.categoryId,
            prefilledProblem = draft.serviceNote ?: draft.specificProblem.orEmpty(),
            prefilledAsset = draft.assetName.orEmpty(),
            prefilledAiResult = draft.toDetectionResult()
        )
    }

    fun navigateFromConciergeHint(hint: ConciergeNavigationHint) {
        closeConcierge()
        val jobId = hint.jobId
        viewModelScope.launch {
            val match = if (!jobId.isNullOrBlank()) {
                customerRequests.value.firstOrNull { it.remoteId == jobId || it.id.toString() == jobId }
                    ?: repository.getRequestByRemoteId(jobId)
            } else null
            when (hint.destination) {
                "tracking" -> if (match != null) openLiveTracking(match) else navigateToHome()
                "offers" -> if (match != null) openRequestDetails(match.id) else navigateToHome()
                "quote_review", "activity" -> if (match != null) openRequestDetails(match.id) else navigateToHome()
                "visit_plan" -> _conciergeDraft.value?.let { openConciergeDraftInVisitPlan(it) } ?: navigateToHome()
                else -> navigateToHome()
            }
        }
    }

    suspend fun detectCategory(
        description: String,
        clarificationAnswer: String? = null
    ): CategoryDetectionResult {
        val memoryContext = HomeMemoryEngine.buildMemoryContextForAi(customerRequests.value)
        return categoryDetectionService.detectCategory(
            description = description,
            clarificationAnswer = clarificationAnswer,
            homeMemoryContext = memoryContext,
            accessTokenProvider = {
                if (_isGuestMode.value || !supabaseClient.isAuthenticated()) null
                else supabaseClient.requireValidAuthHeaders()
                    .getOrNull()
                    ?.get("Authorization")
                    ?.removePrefix("Bearer ")
                    ?.trim()
            }
        )
    }

    fun startNewRequestFlow(
        categoryId: String?,
        prefilledProblem: String = "",
        prefilledAsset: String = "",
        prefilledAiResult: CategoryDetectionResult? = null
    ) {
        if (_isGuestMode.value || !supabaseClient.isAuthenticated()) {
            _isGuestMode.value = false
            _isSignInMode.value = true
            _otpSendError.value = "Sign in with WhatsApp to schedule a technician."
            _currentDestination.value = AppNavDestination.PHONE_ENTRY
            return
        }
        _initialCategoryForRequest.value = categoryId ?: prefilledAiResult?.categoryId
        _initialProblemDraft.value = prefilledProblem
        _initialAssetDraft.value = prefilledAsset
        _initialAiIntakeResult.value = prefilledAiResult
        _activeLiveRequest.value = null
        _incomingOffers.value = emptyList()
        _dispatchedEligibleProviders.value = null
        _currentDestination.value = AppNavDestination.CUSTOMER_REQUEST_FLOW
    }

    fun updateJobAssetName(job: ServiceRequestEntity, assetName: String) {
        val clean = assetName.trim().take(80)
        viewModelScope.launch {
            val remoteId = job.remoteId
            if (!remoteId.isNullOrBlank() && supabaseClient.isAuthenticated()) {
                supabaseClient.updateJobAssetName(remoteId, clean)
            }
            repository.updateJobAssetName(job.id, clean)
        }
    }

    private var customerOffersRealtimeChannel: RealtimeChannel? = null
    private var customerOffersSyncJob: kotlinx.coroutines.Job? = null
    private var customerOffersRoomJob: kotlinx.coroutines.Job? = null

    private fun startWatchingOffersForJob(remoteJobId: String, localId: Long) {
        customerOffersRoomJob?.cancel()
        customerOffersSyncJob?.cancel()
        viewModelScope.launch {
            try {
                customerOffersRealtimeChannel?.unsubscribe()
            } catch (_: Exception) {}

            customerOffersRoomJob = launch {
                repository.getOffersForRequest(localId).collect { offers ->
                    _incomingOffers.value = offers
                }
            }

            if (remoteJobId.isNotBlank() && supabaseClient.isAuthenticated()) {
                val offersChannel = supabaseClient.realtime.channel("job-offers-$remoteJobId")
                customerOffersRealtimeChannel = offersChannel
                offersChannel.subscribe()
                val realtimeCollect = launch {
                    offersChannel.postgresChangeFlow<JSONObject>("public") {
                        table = "job_offers"
                        filter = "job_id=eq.$remoteJobId"
                    }.collect { action ->
                        try {
                            val offerEntity = jsonToJobOfferEntity(action.record, localId)
                            repository.syncRemoteOffer(offerEntity)
                        } catch (_: Exception) {}
                    }
                }

                customerOffersSyncJob = launch {
                    while (_activeLiveRequest.value?.status == "SEARCHING" && _activeLiveRequest.value?.remoteId == remoteJobId) {
                        try {
                            val offersResult = supabaseClient.getOffersForJob(remoteJobId)
                            if (offersResult.isSuccess) {
                                for (offerJson in offersResult.getOrThrow()) {
                                    repository.syncRemoteOffer(jsonToJobOfferEntity(offerJson, localId))
                                }
                            }
                            refreshServerRankedOffers(remoteJobId)
                        } catch (_: Exception) {}
                        delay(8000L)
                    }
                    try {
                        offersChannel.unsubscribe()
                    } catch (_: Exception) {}
                    realtimeCollect.cancel()
                }
            }
        }
    }

    fun openRequestDetails(requestId: Long) {
        viewModelScope.launch {
            val req = repository.getRequestById(requestId)
            if (req != null) {
                _activeLiveRequest.value = req
                _trackingJob.value = req
                val rId = req.remoteId.orEmpty()
                startWatchingOffersForJob(rId, req.id)
                if (rId.isNotBlank() && req.status.uppercase() in listOf("SEARCHING", "ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
                    watchCustomerJobAccepted(rId, req.id)
                }
            }
        }
        _currentDestination.value = AppNavDestination.CUSTOMER_REQUEST_FLOW
    }

    fun openLiveTracking(job: ServiceRequestEntity) {
        _trackingJob.value = job
        _activeLiveRequest.value = job
        _currentDestination.value = AppNavDestination.CUSTOMER_LIVE_TRACKING
        val rId = job.remoteId ?: job.id.toString()
        if (rId.isNotBlank()) {
            watchCallSignals(rId)
        }
    }

    fun openChat(job: ServiceRequestEntity) = openJobChat(job)

    fun openJobChat(job: ServiceRequestEntity) {
        _activeChatJob.value = job
        _currentDestination.value = AppNavDestination.JOB_CHAT
        val currentUserId = supabaseClient.getSession()?.userId ?: (_currentUser.value?.phone ?: _currentPhoneNumber.value)
        val canonicalJobId = job.remoteId ?: job.id.toString()
        watchCallSignals(canonicalJobId)
        viewModelScope.launch {
            repository.markMessagesAsRead(canonicalJobId, currentUserId)
            supabaseClient.markMessagesAsRead(canonicalJobId, currentUserId)
        }
    }

    fun dismissInAppMessageNotification() {
        _inAppMessageNotification.value = null
    }

    fun openChatForJobId(jobId: String) {
        _inAppMessageNotification.value = null
        viewModelScope.launch {
            val activeProvider = providerActiveJob.value
            val activeCustomer = customerRequests.value.firstOrNull { it.remoteId == jobId || it.id.toString() == jobId }
            val targetJob: ServiceRequestEntity? = if (activeProvider?.remoteId == jobId || activeProvider?.id.toString() == jobId) {
                activeProvider
            } else if (activeCustomer != null) {
                activeCustomer
            } else {
                repository.getRequestByRemoteId(jobId) ?: repository.getRequestById(jobId.toLongOrNull() ?: -1L)
            }
            if (targetJob != null) {
                openJobChat(targetJob)
            }
        }
    }

    private var activeWatchedCallSignalJobId: String? = null
    private var callSignalsJob: kotlinx.coroutines.Job? = null
    private var activeCallSessionId: String? = null
    private var destinationBeforeCall: AppNavDestination? = null
    private val handledSignalTexts = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val endedCallSessionIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun startVoiceCall(job: ServiceRequestEntity) {
        geminiLiveClient.interruptOrPause("Voice assistant paused while Agora call starts.")
        voiceController.abortInteractionToInterrupted("Voice assistant paused while customer-provider Agora call starts.")
        val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
        val isProvider = _activeRole.value == UserRole.PROVIDER
        val targetName = if (isProvider) job.customerName.ifBlank { "Customer" } else (job.selectedProviderName ?: "Service Provider")
        val targetRole = if (isProvider) "Customer" else "Service Provider"
        val targetPhone = if (isProvider) job.customerPhone else (job.selectedProviderPhone ?: "")
        val canonicalJobId = job.remoteId ?: job.id.toString()
        val channelName = AgoraVoiceManager.expectedChannelName(canonicalJobId)
        val callSessionId = "call_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        activeCallSessionId = callSessionId
        if (_currentDestination.value != AppNavDestination.IN_CALL) {
            destinationBeforeCall = _currentDestination.value
        }

        agoraVoiceManager.startCall(
            jobId = canonicalJobId,
            targetName = targetName,
            targetRole = targetRole,
            targetPhone = targetPhone,
            currentUserId = currentPhone,
            repository = repository,
            supabaseClient = supabaseClient
        )
        _currentDestination.value = AppNavDestination.IN_CALL

        // Send call signal to callee
        viewModelScope.launch {
            val callerName = _currentUser.value?.name ?: if (isProvider) "Service Provider" else "Customer"
            val nowMs = System.currentTimeMillis()
            val signalPayload = "[[CALL_SIGNAL:START:$channelName:$callerName:$currentPhone:$targetPhone:$callSessionId:$nowMs]]"
            val senderType = if (isProvider) "provider" else "customer"
            supabaseClient.sendJobMessage(canonicalJobId, currentPhone, senderType, signalPayload)
        }
    }

    fun acceptIncomingCall(info: IncomingCallInfo) {
        geminiLiveClient.interruptOrPause("Voice assistant paused for incoming Agora call.")
        voiceController.abortInteractionToInterrupted("Voice assistant paused for incoming Agora call.")
        val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
        activeCallSessionId = info.callSessionId
        _incomingCall.value = null
        if (_currentDestination.value != AppNavDestination.IN_CALL) {
            destinationBeforeCall = _currentDestination.value
        }
        agoraVoiceManager.joinIncomingCall(
            jobId = info.jobId,
            channelName = info.channelName,
            targetName = info.callerName,
            targetRole = info.callerRole,
            targetPhone = info.callerPhone,
            currentUserId = currentPhone,
            repository = repository,
            supabaseClient = supabaseClient
        )
        agoraVoiceManager.markRemoteUserConnected()
        _currentDestination.value = AppNavDestination.IN_CALL

        viewModelScope.launch {
            val senderType = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
            val signalPayload = "[[CALL_SIGNAL:ACCEPT:${info.channelName}:$currentPhone:${info.callSessionId}]]"
            supabaseClient.sendJobMessage(info.jobId, currentPhone, senderType, signalPayload)
        }
    }

    fun declineIncomingCall(info: IncomingCallInfo) {
        val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
        if (info.callSessionId.isNotBlank()) {
            endedCallSessionIds.add(info.callSessionId)
        }
        _incomingCall.value = null
        viewModelScope.launch {
            val senderType = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
            val signalPayload = "[[CALL_SIGNAL:DECLINE:${info.channelName}:$currentPhone:${info.callSessionId}]]"
            supabaseClient.sendJobMessage(info.jobId, currentPhone, senderType, signalPayload)
        }
    }

    fun toggleCallMute() {
        agoraVoiceManager.toggleMute()
    }

    fun toggleCallSpeaker() {
        agoraVoiceManager.toggleSpeaker()
    }

    fun endVoiceCall() {
        val current = agoraVoiceManager.callState.value
        val jobId = when (current) {
            is CallState.Connecting -> current.jobId
            is CallState.Connected -> current.jobId
            is CallState.Ended -> current.jobId
            else -> null
        }
        val channelName = when (current) {
            is CallState.Connecting -> current.channelName
            is CallState.Connected -> current.channelName
            else -> null
        }
        val sessionId = activeCallSessionId.orEmpty()
        if (sessionId.isNotBlank()) {
            endedCallSessionIds.add(sessionId)
        }
        _incomingCall.value = null
        agoraVoiceManager.endCall(repository, supabaseClient)

        if (jobId != null && channelName != null) {
            viewModelScope.launch {
                val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
                val senderType = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
                val signalPayload = "[[CALL_SIGNAL:END:$channelName:$currentPhone:$sessionId]]"
                supabaseClient.sendJobMessage(jobId, currentPhone, senderType, signalPayload)
            }
        }
    }

    fun closeCallScreen() {
        val current = agoraVoiceManager.callState.value
        if (current is CallState.Connecting || current is CallState.Connected) {
            endVoiceCall()
        }
        agoraVoiceManager.resetToIdle()
        navigateBack()
    }

    fun watchCallSignals(jobId: String) {
        if (jobId.isBlank()) return
        if (activeWatchedCallSignalJobId == jobId && callSignalsJob?.isActive == true) {
            // Already listening for this job's signals and messages
            return
        }
        activeWatchedCallSignalJobId = jobId
        callSignalsJob?.cancel()
        callSignalsJob = viewModelScope.launch {
            val channel = supabaseClient.realtime.channel("job-chat-$jobId")
            try {
                val flow = channel.postgresChangeFlow<JobMessage>("public") {
                    table = "job_messages"
                    filter = "job_id=eq.$jobId"
                }
                channel.subscribe()
                flow.collect { action ->
                    val msg = action.record
                    if (msg.message.startsWith("[[CALL_SIGNAL:")) {
                        handleIncomingSignalIfNeeded(jobId, msg.message, msg.senderId)
                    } else {
                        handleIncomingChatMessage(jobId, msg)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("HomeaseViewModel", "Error in call signals listener", e)
            } finally {
                if (activeWatchedCallSignalJobId == jobId) {
                    activeWatchedCallSignalJobId = null
                }
            }
        }
    }

    private fun cleanPhoneForCompare(p: String): String {
        return p.replace("+", "").replace("-", "").replace(" ", "").trimStart('0')
    }

    private fun handleIncomingChatMessage(jobId: String, msg: JobMessage) {
        // Discard self-messages based on senderType vs current active role
        val myRole = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
        val isSelf = msg.senderType.equals(myRole, ignoreCase = true)
        if (isSelf) return

        viewModelScope.launch {
            val entity = JobMessageEntity(
                id = msg.id,
                jobId = jobId,
                senderId = msg.senderId,
                senderType = msg.senderType,
                message = msg.message,
                createdAtEpochMs = parseIsoOrNow(msg.createdAt),
                createdAtIso = msg.createdAt,
                readAtEpochMs = if (msg.readAt != null) parseIsoOrNow(msg.readAt) else null
            )
            repository.insertMessage(entity)

            val isViewingThisChat = _currentDestination.value == AppNavDestination.JOB_CHAT &&
                    (_activeChatJob.value?.remoteId == jobId || _activeChatJob.value?.id.toString() == jobId)
            if (isViewingThisChat) return@launch

            val isProvider = _activeRole.value == UserRole.PROVIDER
            val senderRole = if (isProvider) "Customer" else "Service Provider"
            val senderName = if (isProvider) {
                providerActiveJob.value?.customerName?.ifBlank { "Customer" } ?: "Customer"
            } else {
                val req = customerRequests.value.firstOrNull { it.remoteId == jobId || it.id.toString() == jobId }
                req?.selectedProviderName?.ifBlank { "Service Provider" } ?: "Service Provider"
            }

            _inAppMessageNotification.value = InAppMessageNotification(
                id = msg.id,
                jobId = jobId,
                senderName = senderName,
                senderRole = senderRole,
                messageText = msg.message
            )

            try {
                com.example.service.HomEaseFirebaseMessagingService.showChatNotification(
                    context = getApplication(),
                    jobId = jobId,
                    senderName = senderName,
                    messageText = msg.message
                )
            } catch (e: Exception) {
                android.util.Log.w("HomeaseViewModel", "Could not trigger system notification: ${e.message}")
            }
        }
    }

    private fun handleIncomingSignalIfNeeded(jobId: String, text: String, senderId: String) {
        if (!text.startsWith("[[CALL_SIGNAL:")) return

        if (!handledSignalTexts.add(text)) {
            // Already processed this exact signal string once
            return
        }
        if (handledSignalTexts.size > 200) {
            handledSignalTexts.clear()
            handledSignalTexts.add(text)
        }

        val myPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
        val myUserId = supabaseClient.getSession()?.userId

        // Never self-signal
        if (senderId.isNotBlank()) {
            if (cleanPhoneForCompare(senderId) == cleanPhoneForCompare(myPhone)) return
            if (myUserId != null && senderId == myUserId) return
        }

        val content = text.removePrefix("[[CALL_SIGNAL:").removeSuffix("]]")
        val parts = content.split(":")
        val action = parts.getOrNull(0) ?: ""
        val channelName = parts.getOrNull(1) ?: ""

        when (action) {
            "START" -> {
                val callerName: String
                val callerPhone: String
                val targetPhone: String
                val callSessionId: String
                val timestampMs: Long

                if (parts.size >= 7) {
                    callerName = parts[2]
                    callerPhone = parts[3]
                    targetPhone = parts[4]
                    callSessionId = parts[5]
                    timestampMs = parts[6].toLongOrNull() ?: 0L
                } else {
                    callerName = parts.getOrNull(2) ?: "User"
                    callerPhone = senderId
                    targetPhone = parts.getOrNull(3) ?: ""
                    callSessionId = parts.getOrNull(4) ?: ""
                    timestampMs = parts.getOrNull(5)?.toLongOrNull() ?: 0L
                }

                // Never self-signal
                if (callerPhone.isNotBlank() && cleanPhoneForCompare(callerPhone) == cleanPhoneForCompare(myPhone)) {
                    return
                }

                // Freshness check: Require a valid recent timestamp (within last 35 seconds)
                val now = System.currentTimeMillis()
                if (timestampMs <= 0L || (now - timestampMs) > 35_000L) {
                    return
                }

                // Never re-display a dismissed / ended session
                if (callSessionId.isNotBlank() && endedCallSessionIds.contains(callSessionId)) {
                    return
                }

                // If targetPhone is specified, ensure it's addressed to this user
                if (targetPhone.isNotBlank() && myPhone.isNotBlank()) {
                    if (cleanPhoneForCompare(targetPhone) != cleanPhoneForCompare(myPhone)) {
                        return
                    }
                }

                val currentCallState = agoraVoiceManager.callState.value
                // Allow call if Idle OR if previously Ended (reset to Idle)
                if (currentCallState is CallState.Idle || currentCallState is CallState.Ended) {
                    if (currentCallState is CallState.Ended) {
                        agoraVoiceManager.resetToIdle()
                    }
                    val isProvider = _activeRole.value == UserRole.PROVIDER
                    val callerRole = if (isProvider) "Customer" else "Service Provider"
                    _incomingCall.value = IncomingCallInfo(
                        jobId = jobId,
                        channelName = channelName,
                        callerName = callerName,
                        callerRole = callerRole,
                        callerPhone = if (callerPhone.isNotBlank()) callerPhone else senderId,
                        callSessionId = callSessionId
                    )
                }
            }
            "ACCEPT" -> {
                val senderPhone = parts.getOrNull(2) ?: ""
                if (senderPhone.isNotBlank() && cleanPhoneForCompare(senderPhone) == cleanPhoneForCompare(myPhone)) return
                agoraVoiceManager.markRemoteUserConnected()
            }
            "DECLINE" -> {
                val senderPhone = parts.getOrNull(2) ?: ""
                val callSessionId = parts.getOrNull(3) ?: parts.getOrNull(2) ?: ""
                if (senderPhone.isNotBlank() && cleanPhoneForCompare(senderPhone) == cleanPhoneForCompare(myPhone)) return
                if (callSessionId.isNotBlank()) {
                    endedCallSessionIds.add(callSessionId)
                }
                _incomingCall.value = null
                val current = agoraVoiceManager.callState.value
                if (current is CallState.Connecting || current is CallState.Connected) {
                    agoraVoiceManager.endCall(repository, supabaseClient, reason = "Call declined")
                }
            }
            "END" -> {
                val senderPhone = parts.getOrNull(2) ?: ""
                val callSessionId = parts.getOrNull(3) ?: parts.getOrNull(2) ?: ""
                if (senderPhone.isNotBlank() && cleanPhoneForCompare(senderPhone) == cleanPhoneForCompare(myPhone)) return
                if (callSessionId.isNotBlank()) {
                    endedCallSessionIds.add(callSessionId)
                }
                _incomingCall.value = null
                val current = agoraVoiceManager.callState.value
                if (current is CallState.Connecting || current is CallState.Connected) {
                    agoraVoiceManager.endCall(repository, supabaseClient)
                }
            }
        }
    }

    fun getJobMessagesFlow(jobId: String): Flow<List<JobMessageEntity>> {
        val currentUserId = _currentUser.value?.phone ?: _currentPhoneNumber.value
        viewModelScope.launch {
            // Initial sync from remote Supabase (if available)
            try {
                val remoteMessages = supabaseClient.getJobMessages(jobId)
                if (remoteMessages.isNotEmpty()) {
                    val entities = remoteMessages.map { m ->
                        JobMessageEntity(
                            id = m.id,
                            jobId = m.jobId,
                            senderId = m.senderId,
                            senderType = m.senderType,
                            message = m.message,
                            createdAtEpochMs = parseIsoOrNow(m.createdAt),
                            createdAtIso = m.createdAt,
                            readAtEpochMs = if (m.readAt != null) parseIsoOrNow(m.readAt) else null
                        )
                    }
                    repository.insertMessages(entities)
                }
            } catch (_: Exception) {}

            // Realtime subscription on shared job-chat channel
            val channel = supabaseClient.realtime.channel("job-chat-$jobId")
            channel.subscribe()

            // Request history from peer over broadcast
            channel.sendBroadcast("history_request", JSONObject().apply {
                put("job_id", jobId)
            })

            // When peer requests history, respond with our cached Room messages
            channel.onHistoryRequest = { requestedJobId ->
                if (requestedJobId == jobId) {
                    viewModelScope.launch {
                        val localMsgs = repository.getMessagesForJob(jobId)
                        if (localMsgs.isNotEmpty()) {
                            val arr = org.json.JSONArray()
                            for (m in localMsgs) {
                                arr.put(JSONObject().apply {
                                    put("id", m.id)
                                    put("job_id", m.jobId)
                                    put("sender_id", m.senderId)
                                    put("sender_type", m.senderType)
                                    put("message", m.message)
                                    put("created_at", m.createdAtIso)
                                })
                            }
                            val resp = JSONObject().apply {
                                put("job_id", jobId)
                                put("messages", arr)
                            }
                            channel.sendBroadcast("history_response", resp)
                        }
                    }
                }
            }

            try {
                val msgFlow = channel.postgresChangeFlow<JobMessage>(schema = "public") {
                    table = "job_messages"
                    filter = "job_id=eq.$jobId"
                }
                msgFlow.collect { action ->
                    val m = action.record
                    handleIncomingSignalIfNeeded(jobId, m.message, m.senderId)
                    val entity = JobMessageEntity(
                        id = m.id,
                        jobId = m.jobId,
                        senderId = m.senderId,
                        senderType = m.senderType,
                        message = m.message,
                        createdAtEpochMs = parseIsoOrNow(m.createdAt),
                        createdAtIso = m.createdAt,
                        readAtEpochMs = if (m.readAt != null) parseIsoOrNow(m.readAt) else null
                    )
                    repository.insertMessage(entity)
                }
            } catch (e: Exception) {
                android.util.Log.w("HomeaseViewModel", "Error in chat messages collector", e)
            }
        }
        return repository.getMessagesForJobFlow(jobId)
    }

    fun sendJobMessage(jobId: String, text: String) {
        if (text.isBlank()) return
        val currentUserId = supabaseClient.getSession()?.userId ?: (_currentUser.value?.phone ?: _currentPhoneNumber.value)
        val senderType = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
        val tempId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val isoTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date(nowMs))

        val localEntity = JobMessageEntity(
            id = tempId,
            jobId = jobId,
            senderId = currentUserId,
            senderType = senderType,
            message = text.trim(),
            createdAtEpochMs = nowMs,
            createdAtIso = isoTime,
            readAtEpochMs = null
        )

        viewModelScope.launch {
            repository.insertMessage(localEntity)
            val result = supabaseClient.sendJobMessage(
                jobId = jobId,
                senderId = currentUserId,
                senderType = senderType,
                messageText = text.trim(),
                messageId = tempId
            )
            if (result.isSuccess) {
                val sent = result.getOrNull()
                if (sent != null) {
                    val updated = localEntity.copy(id = sent.id, createdAtIso = sent.createdAt)
                    repository.insertMessage(updated)
                }
            }
        }
    }

    fun markMessagesAsRead(jobId: String) {
        val currentUserId = supabaseClient.getSession()?.userId ?: (_currentUser.value?.phone ?: _currentPhoneNumber.value)
        viewModelScope.launch {
            repository.markMessagesAsRead(jobId, currentUserId)
            supabaseClient.markMessagesAsRead(jobId, currentUserId)
        }
    }

    fun getUnreadCountFlow(jobId: String): Flow<Int> {
        val currentUserId = _currentUser.value?.phone ?: _currentPhoneNumber.value
        return repository.getUnreadMessageCountFlow(jobId, currentUserId)
    }

    private fun parseIsoOrNow(iso: String): Long {
        return try {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            sdf.parse(iso.take(19))?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    /**
     * Subscribes to Realtime location updates for the active job.
     * Continuously emits smooth moving coordinates as the provider moves.
     */
    fun getLiveTrackingLocationFlow(jobId: String): Flow<ProviderLocation> = flow {
        // 1. Initial cached position if available
        val initialLocal = repository.getProviderLocationForJob(jobId)
        if (initialLocal != null) {
            emit(
                ProviderLocation(
                    jobId = initialLocal.jobId,
                    providerId = initialLocal.providerId,
                    lat = initialLocal.lat,
                    lng = initialLocal.lng,
                    heading = initialLocal.heading,
                    updatedAt = initialLocal.updatedAt.toString()
                )
            )
        }

        // 2. Realtime subscription to Supabase provider_locations table
        // IMPORTANT: Configure the filter BEFORE subscribing so the WebSocket
        // join message includes the correct job_id filter and polling fallback starts
        val channel = supabaseClient.realtime.channel("job-tracking-$jobId")
        try {
            val locationFlow = channel.postgresChangeFlow<ProviderLocation>(schema = "public") {
                table = "provider_locations"
                filter = "job_id=eq.$jobId"
            }
            channel.subscribe()
            locationFlow.collect { change ->
                emit(change.record)
            }
        } finally {
            channel.unsubscribe()
        }
    }

    private fun JSONObject.optCleanString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return if (value.isBlank() || value.equals("null", ignoreCase = true)) null else value
    }

    private fun jsonToServiceRequestEntity(obj: JSONObject): ServiceRequestEntity {
        val remoteId = obj.optCleanString("id") ?: obj.optString("id", "")
        val customerPhone = obj.optCleanString("customer_phone") ?: ""
        val customerName = obj.optCleanString("customer_name") ?: "Customer"
        val category = obj.optCleanString("category") ?: "General"
        val categoryId = obj.optCleanString("category_id") ?: "general"
        val serviceTitle = obj.optCleanString("service_title") ?: "Service Request"
        val description = obj.optCleanString("description") ?: ""
        val cityArea = obj.optCleanString("city_area") ?: ""
        val fullAddress = obj.optCleanString("full_address") ?: ""
        val budgetRs = obj.optInt("budget_rs", 1500)
        val statusRaw = (obj.optCleanString("status") ?: "searching").uppercase()
        val status = when (statusRaw) {
            "SEARCHING" -> "SEARCHING"
            "ACCEPTED" -> "ACCEPTED"
            "ON_THE_WAY" -> "ON_THE_WAY"
            "ARRIVED" -> "ARRIVED"
            "IN_PROGRESS" -> "IN_PROGRESS"
            "AWAITING_CUSTOMER_CONFIRMATION" -> "AWAITING_CUSTOMER_CONFIRMATION"
            "COMPLETED" -> "COMPLETED"
            "CANCELLED" -> "CANCELLED"
            else -> statusRaw
        }
        val providerPhone = obj.optCleanString("provider_phone")
        val providerName = obj.optCleanString("provider_name")
        val agreedPriceRs = obj.optInt("agreed_price_rs", budgetRs)
        val lat = if (obj.has("lat") && !obj.isNull("lat")) obj.optDouble("lat").takeIf { !it.isNaN() } else null
        val lng = if (obj.has("lng") && !obj.isNull("lng")) obj.optDouble("lng").takeIf { !it.isNaN() } else null
        val cancelledBy = obj.optCleanString("cancelled_by")
        val cancellationReason = obj.optCleanString("cancellation_reason")
        val cancelledAt = obj.optCleanString("cancelled_at")?.let { iso ->
            try {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).parse(iso.take(19))?.time
            } catch (_: Exception) { null }
        }
        val bookingType = obj.optCleanString("booking_type") ?: "custom_quote"
        val diagnosticFeeRs = obj.optInt("diagnostic_fee_rs", 0)
        val quotedRepairPriceRs = if (obj.has("quoted_repair_price_rs") && !obj.isNull("quoted_repair_price_rs")) obj.optInt("quoted_repair_price_rs") else null
        val quoteApprovedAt = obj.optCleanString("quote_approved_at")?.let { parseIsoOrNow(it) }
        val urgencyLevel = (obj.optCleanString("urgency") ?: "standard").uppercase()
        val preferredSchedule = obj.optCleanString("preferred_schedule") ?: "Not specified"
        val assetName = obj.optCleanString("asset_name") ?: ""
        val dispatchMode = (obj.optCleanString("dispatch_mode") ?: "compare_offers").lowercase()
        val requestedDateIso = obj.optCleanString("requested_date")
        val preferredTimeWindow = obj.optCleanString("preferred_time_window")
        val scheduleFlexibility = obj.optCleanString("schedule_flexibility")
        val isSafetySensitive = obj.optBoolean("is_safety_sensitive", false)
        val relatedPriorJobId = obj.optCleanString("related_prior_job_id")
        val priorServiceContext = obj.optCleanString("prior_service_context")
        val distanceKm = if (obj.has("distance_km") && !obj.isNull("distance_km")) obj.optDouble("distance_km").takeIf { !it.isNaN() } else null
        val proximitySource = obj.optCleanString("proximity_source")
        val ratingGiven = if (obj.has("rating_given") && !obj.isNull("rating_given")) obj.optInt("rating_given").takeIf { it in 1..5 } else null
        val ratingComment = obj.optCleanString("rating_comment")

        return ServiceRequestEntity(
            id = 0,
            customerPhone = customerPhone,
            customerName = customerName,
            categoryId = categoryId,
            categoryTitle = category,
            serviceTitle = serviceTitle,
            description = description,
            cityArea = cityArea,
            fullAddress = fullAddress,
            budgetRs = budgetRs,
            customerAskingPrice = budgetRs,
            status = status,
            selectedProviderPhone = providerPhone,
            selectedProviderName = providerName,
            agreedPriceRs = agreedPriceRs,
            remoteId = remoteId,
            lat = lat,
            lng = lng,
            cancelledBy = cancelledBy,
            cancellationReason = cancellationReason,
            cancelledAt = cancelledAt,
            ratingGiven = ratingGiven,
            ratingComment = ratingComment,
            bookingType = bookingType,
            diagnosticFeeRs = diagnosticFeeRs,
            quotedRepairPriceRs = quotedRepairPriceRs,
            quoteApprovedAt = quoteApprovedAt,
            urgencyLevel = urgencyLevel,
            preferredSchedule = preferredSchedule,
            assetName = assetName,
            dispatchMode = dispatchMode,
            requestedDateIso = requestedDateIso,
            preferredTimeWindow = preferredTimeWindow,
            scheduleFlexibility = scheduleFlexibility,
            isSafetySensitive = isSafetySensitive,
            relatedPriorJobId = relatedPriorJobId,
            priorServiceContext = priorServiceContext,
            distanceKm = distanceKm,
            proximitySource = proximitySource
        )
    }

    private fun jsonToJobOfferEntity(obj: JSONObject, localRequestId: Long): JobOfferEntity {
        val remoteOfferId = obj.optCleanString("id") ?: obj.optString("id", "")
        val providerPhone = obj.optCleanString("provider_phone") ?: ""
        val providerName = obj.optCleanString("provider_name") ?: "Provider"
        val offerPrice = obj.optInt("offer_price_rs", 0)
        val counterPrice = obj.optInt("counter_price_rs", offerPrice)
        val distanceKm = if (obj.has("distance_km") && !obj.isNull("distance_km")) obj.optDouble("distance_km", 0.0).takeIf { !it.isNaN() } ?: 0.0 else 0.0
        val rating = if (obj.has("provider_rating") && !obj.isNull("provider_rating")) obj.optDouble("provider_rating", 0.0).takeIf { !it.isNaN() } ?: 0.0 else 0.0
        val status = obj.optCleanString("status") ?: "pending"
        val offerNote = obj.optCleanString("offer_note")
        val providerId = obj.optCleanString("provider_id")
        val proposedAvailability = obj.optCleanString("proposed_availability")
        val isSamePrice = obj.optBoolean("is_same_price", false)
        val proximitySource = obj.optCleanString("proximity_source")
        val version = obj.optInt("version", 1)
        val negotiationState = obj.optCleanString("negotiation_state") ?: "none"
        val homeaseCounterPriceRs = if (obj.has("homease_counter_price_rs") && !obj.isNull("homease_counter_price_rs")) {
            obj.optInt("homease_counter_price_rs", 0).takeIf { it > 0 }
        } else null
        val homeaseCounteredAt = obj.optCleanString("homease_countered_at")
        val homeaseCounterPolicyId = obj.optCleanString("homease_counter_policy_id")

        return JobOfferEntity(
            id = 0,
            requestId = localRequestId,
            providerPhone = providerPhone,
            providerName = providerName,
            counterPriceRs = counterPrice,
            offerPriceRs = offerPrice,
            distanceKm = distanceKm,
            providerRating = rating,
            status = status,
            offerNote = offerNote,
            remoteOfferId = remoteOfferId,
            providerId = providerId,
            proposedAvailability = proposedAvailability,
            isSamePrice = isSamePrice,
            proximitySource = proximitySource,
            version = version,
            negotiationState = negotiationState,
            homeaseCounterPriceRs = homeaseCounterPriceRs,
            homeaseCounteredAt = homeaseCounteredAt,
            homeaseCounterPolicyId = homeaseCounterPolicyId
        )
    }

    private fun broadcastToServiceRequestEntity(obj: JSONObject): ServiceRequestEntity {
        val jobId = obj.optCleanString("job_id") ?: obj.optString("job_id", "")
        val category = obj.optCleanString("category") ?: "General"
        val categoryId = obj.optCleanString("category_id") ?: "general"
        val serviceTitle = obj.optCleanString("service_title") ?: "Service Request"
        val summaryScope = obj.optCleanString("summary_scope") ?: ""
        val cityArea = obj.optCleanString("city_area") ?: ""
        val budgetRs = obj.optInt("budget_rs", 1500)
        val bookingType = obj.optCleanString("booking_type") ?: "custom_quote"
        val diagnosticFeeRs = obj.optInt("diagnostic_fee_rs", 0)
        val urgencyLevel = (obj.optCleanString("urgency") ?: "standard").uppercase()
        val preferredSchedule = obj.optCleanString("preferred_schedule") ?: "Not specified"
        val requestedDateIso = obj.optCleanString("requested_date")
        val preferredTimeWindow = obj.optCleanString("preferred_time_window")
        val scheduleFlexibility = obj.optCleanString("schedule_flexibility")
        val assetLabel = obj.optCleanString("asset_label") ?: ""
        val dispatchMode = (obj.optCleanString("dispatch_mode") ?: "compare_offers").lowercase()
        val isSafetySensitive = obj.optBoolean("is_safety_sensitive", false)
        val isRecurringHint = obj.optBoolean("is_recurring_hint", false)
        val approxLat = if (obj.has("approx_lat") && !obj.isNull("approx_lat")) obj.optDouble("approx_lat").takeIf { !it.isNaN() } else null
        val approxLng = if (obj.has("approx_lng") && !obj.isNull("approx_lng")) obj.optDouble("approx_lng").takeIf { !it.isNaN() } else null
        val distKm = if (obj.has("distance_km") && !obj.isNull("distance_km")) obj.optDouble("distance_km").takeIf { !it.isNaN() } else null
        val proxSource = obj.optCleanString("proximity_source") ?: if (approxLat != null && approxLng != null) "approx" else null

        return ServiceRequestEntity(
            id = 0,
            customerPhone = "",
            customerName = "Customer",
            categoryId = categoryId,
            categoryTitle = category,
            serviceTitle = serviceTitle,
            description = summaryScope,
            cityArea = cityArea,
            fullAddress = cityArea,
            budgetRs = budgetRs,
            customerAskingPrice = budgetRs,
            status = "SEARCHING",
            remoteId = jobId,
            lat = approxLat,
            lng = approxLng,
            bookingType = bookingType,
            diagnosticFeeRs = diagnosticFeeRs,
            urgencyLevel = urgencyLevel,
            preferredSchedule = preferredSchedule,
            assetName = assetLabel,
            dispatchMode = dispatchMode,
            requestedDateIso = requestedDateIso,
            preferredTimeWindow = preferredTimeWindow,
            scheduleFlexibility = scheduleFlexibility,
            isSafetySensitive = isSafetySensitive,
            priorServiceContext = if (isRecurringHint) "Repeat visit on equipment (full history unlocked upon assignment)" else null,
            distanceKm = distKm,
            proximitySource = proxSource
        )
    }

    fun submitServiceRequest(
        request: ServiceRequestEntity,
        smartPolicyConfig: SmartBookingPolicyConfig? = null
    ) {
        if (_isSubmittingRequest.value) return
        val sessionUserId = supabaseClient.getSession()?.userId
        val normalizedCat = com.example.data.model.ServiceCatalog.normalizeCategoryId(request.categoryId)
        val requestSignature = com.example.data.remote.BookingIdempotencyStore.computeSignature(
            categoryId = normalizedCat,
            serviceTitle = request.serviceTitle,
            fullAddress = request.fullAddress,
            budgetRs = request.budgetRs,
            dispatchMode = request.dispatchMode,
            bookingType = request.bookingType,
            smartBookingMaxRs = smartPolicyConfig?.takeIf { it.enabled }?.maxPriceRs,
            requestedDateIso = request.requestedDateIso,
            preferredTimeWindow = request.preferredTimeWindow,
            preferredSchedule = request.preferredSchedule,
            scheduleFlexibility = request.scheduleFlexibility,
            urgency = request.urgencyLevel,
            cityArea = request.cityArea,
            assetName = request.assetName,
            smartBookingStrategy = smartPolicyConfig?.takeIf { it.enabled }?.strategy,
            smartBookingMinRating = smartPolicyConfig?.takeIf { it.enabled }?.minRating
        )
        val clientRequestId = bookingIdempotencyStore.resolveOrCreateKey(sessionUserId, requestSignature)
        viewModelScope.launch {
            _isSubmittingRequest.value = true
            _requestSubmissionError.value = null
            _dispatchedEligibleProviders.value = null
            _activeSmartBookingPolicy.value = null
            _dispatchProgress.value = null

            val (resolvedPriorId, resolvedPriorContext, resolvedAsset) =
                resolvePriorHistoryForSubmission(request, customerRequests.value)

            // 1. Single-transaction Supabase creation (job + optional Smart Booking policy)
            val createResult = supabaseClient.createJobWithSmartBooking(
                customerPhone = request.customerPhone,
                customerName = request.customerName,
                category = request.categoryTitle,
                categoryId = normalizedCat,
                serviceTitle = request.serviceTitle,
                description = request.description,
                cityArea = request.cityArea,
                fullAddress = request.fullAddress,
                budgetRs = request.budgetRs,
                lat = request.lat,
                lng = request.lng,
                bookingType = request.bookingType,
                diagnosticFeeRs = request.diagnosticFeeRs,
                clientRequestId = clientRequestId,
                urgency = request.urgencyLevel.lowercase(),
                preferredSchedule = request.preferredSchedule,
                assetName = resolvedAsset.takeIf { it.isNotBlank() },
                dispatchMode = request.dispatchMode,
                requestedDateIso = request.requestedDateIso,
                preferredTimeWindow = request.preferredTimeWindow,
                scheduleFlexibility = request.scheduleFlexibility,
                isSafetySensitive = request.isSafetySensitive,
                relatedPriorJobId = resolvedPriorId,
                priorServiceContext = resolvedPriorContext,
                smartPolicyConfig = smartPolicyConfig
            )

            // 2. Preserve clientRequestId on transient/network failure so retries & restarts deduplicate safely;
            // only clear key on non-retryable validation errors (4xx).
            if (createResult.isFailure) {
                val ex = createResult.exceptionOrNull()
                if (!com.example.data.remote.BookingIdempotencyStore.isRetryableSubmissionFailure(ex)) {
                    bookingIdempotencyStore.clearKey(sessionUserId)
                }
                _isSubmittingRequest.value = false
                _requestSubmissionError.value = formatActionError(
                    actionPrefix = "Could not submit request",
                    throwable = ex,
                    defaultMessage = "Failed to post job to server"
                )
                return@launch
            }

            bookingIdempotencyStore.clearKey(sessionUserId)
            val (remoteJobId, smartPolicySnapshot, immediateSmartExec) = createResult.getOrThrow()

            // 3. Only save to local Room cache AFTER successful Supabase commit
            val syncedEntity = request.copy(
                remoteId = remoteJobId,
                status = if (immediateSmartExec) "ACCEPTED" else "SEARCHING",
                assetName = resolvedAsset,
                relatedPriorJobId = resolvedPriorId,
                priorServiceContext = resolvedPriorContext
            )
            val localId = repository.syncRemoteJob(syncedEntity)
            val activeEntity = syncedEntity.copy(id = localId)

            _isSubmittingRequest.value = false
            _activeLiveRequest.value = activeEntity
            _trackingJob.value = activeEntity
            _activeSmartBookingPolicy.value = smartPolicySnapshot
            if (immediateSmartExec) {
                supabaseClient.getSession()?.userId?.let { syncRemoteCustomerJobs(it) }
            }

            // Instant Realtime WebSocket + fast-poll listener for job acceptance and incoming offers
            watchCustomerJobAccepted(remoteJobId, localId)
            startWatchingOffersForJob(remoteJobId, localId)

            // Dispatch notification event to notify server-verified eligible providers via Edge Function / FCM
            launch {
                try {
                    val jobJson = JSONObject().apply {
                        put("id", remoteJobId)
                        put("category", request.categoryTitle)
                        put("category_id", request.categoryId)
                        put("service_title", request.serviceTitle)
                        put("budget_rs", request.budgetRs)
                        put("city_area", request.cityArea)
                        put("customer_phone", request.customerPhone)
                        put("dispatch_mode", request.dispatchMode)
                        put("status", "searching")
                    }
                    val dispatchRes = supabaseClient.dispatchNotificationEvent("INSERT", "jobs", jobJson)
                    dispatchRes.getOrNull()?.let { res ->
                        _dispatchedEligibleProviders.value = res.eligibleProviders
                    }
                } catch (_: Exception) {}
            }
        }
    }

    fun rejectCustomerOffer(offer: JobOfferEntity) {
        val remoteOfferId = offer.remoteOfferId ?: return
        viewModelScope.launch {
            _requestSubmissionError.value = null
            val res = supabaseClient.rejectJobOffer(remoteOfferId)
            if (res.isFailure) {
                _requestSubmissionError.value = formatActionError(
                    actionPrefix = "Could not decline offer",
                    throwable = res.exceptionOrNull(),
                    defaultMessage = "Failed to decline offer"
                )
                return@launch
            }
            repository.syncRemoteOffer(offer.copy(status = "rejected", version = offer.version + 1))
        }
    }

    fun withdrawProviderOffer(offer: JobOfferEntity) {
        val remoteOfferId = offer.remoteOfferId ?: return
        viewModelScope.launch {
            _isProviderActionLoading.value = true
            _providerActionError.value = null
            val res = supabaseClient.withdrawJobOffer(
                offerId = remoteOfferId,
                expectedVersion = offer.version.takeIf { it > 0 }
            )
            _isProviderActionLoading.value = false
            if (res.isFailure) {
                _providerActionError.value = formatActionError(
                    actionPrefix = "Could not withdraw offer",
                    throwable = res.exceptionOrNull(),
                    defaultMessage = "Failed to withdraw offer"
                )
                return@launch
            }
            repository.syncRemoteOffer(offer.copy(status = "withdrawn", version = offer.version + 1))
            val updatedMap = _providerSubmittedOffers.value.toMutableMap()
            val remoteJobKey = updatedMap.entries.firstOrNull { it.value.remoteOfferId == remoteOfferId }?.key
            if (remoteJobKey != null) updatedMap.remove(remoteJobKey)
            _providerSubmittedOffers.value = updatedMap
            _providerActionNotice.value = "Offer withdrawn."
            loadProviderDashboardData()
        }
    }

    fun selectOfferForRequest(offer: JobOfferEntity) {
        viewModelScope.launch {
            val req = _activeLiveRequest.value ?: return@launch
            _isSubmittingRequest.value = true
            _requestSubmissionError.value = null

            val remoteJobId = req.remoteId ?: req.id.toString()
            val remoteOfferId = offer.remoteOfferId ?: offer.id.toString()
            val agreedPrice = if (offer.offerPriceRs > 0) offer.offerPriceRs else offer.counterPriceRs

            // Primary blocking update to Supabase
            val acceptResult = supabaseClient.acceptJobOffer(
                jobId = remoteJobId,
                offerId = remoteOfferId,
                providerId = offer.providerId,
                providerPhone = offer.providerPhone,
                providerName = offer.providerName,
                agreedPriceRs = agreedPrice,
                offerVersion = offer.version
            )

            if (acceptResult.isFailure) {
                val err = acceptResult.exceptionOrNull()?.message ?: "Failed to accept offer on network"
                _isSubmittingRequest.value = false
                _requestSubmissionError.value = "Failed to accept offer on network: $err"
                return@launch
            }

            // Sync to local Room after remote success
            repository.customerSelectOffer(req.id, offer)
            val accepted = req.copy(
                status = "ACCEPTED",
                selectedProviderName = offer.providerName,
                selectedProviderPhone = offer.providerPhone,
                agreedPriceRs = agreedPrice
            )
            _activeLiveRequest.value = accepted
            _trackingJob.value = accepted
            _isSubmittingRequest.value = false
        }
    }

    fun acceptJobAsProvider(job: ServiceRequestEntity) {
        if (job.dispatchMode.equals("fastest_available", ignoreCase = true)) {
            viewModelScope.launch {
                _isProviderActionLoading.value = true
                _providerActionError.value = null
                _providerActionNotice.value = null

                val phone = _currentPhoneNumber.value
                val provider = _currentUser.value ?: if (phone.isNotBlank()) repository.getUser(phone) else null
                val resolvedPhone = provider?.phone ?: phone
                val resolvedName = provider?.name?.ifBlank { null } ?: "Service Provider"
                val remoteJobId = job.remoteId ?: job.id.toString()
                val sessionUserId = supabaseClient.getSession()?.userId

                val acceptResult = supabaseClient.acceptJobDirectly(
                    jobId = remoteJobId,
                    providerId = sessionUserId,
                    providerPhone = resolvedPhone,
                    providerName = resolvedName,
                    priceRs = job.budgetRs
                )

                if (acceptResult.isFailure) {
                    val ex = acceptResult.exceptionOrNull()
                    _isProviderActionLoading.value = false
                    _providerActionError.value = formatActionError(
                        actionPrefix = "Failed to accept job",
                        throwable = ex,
                        defaultMessage = "Failed to accept job on server"
                    )
                    return@launch
                }

                repository.acceptJobByProvider(
                    requestId = job.id,
                    providerPhone = resolvedPhone,
                    providerName = resolvedName,
                    agreedPrice = job.budgetRs
                )
                _isProviderActionLoading.value = false
                _fullscreenPingJob.value = null
                _currentDestination.value = AppNavDestination.PROVIDER_HOME
                loadProviderDashboardData()
            }
        } else {
            // Compare Offers (default): same-price acceptances create an offer for customer comparison
            counterJobAsProvider(
                job = job,
                counterPrice = job.budgetRs,
                note = "Available at your budget (Rs ${job.budgetRs})",
                proposedAvailability = job.preferredSchedule.takeIf { it.isNotBlank() && it != "Not specified" }
            )
        }
    }

    fun rejectJobAsProvider(job: ServiceRequestEntity) {
        _fullscreenPingJob.value = null
        _currentDestination.value = AppNavDestination.PROVIDER_HOME
    }

    fun counterJobAsProvider(
        job: ServiceRequestEntity,
        counterPrice: Int,
        note: String? = null,
        proposedAvailability: String? = null
    ) {
        viewModelScope.launch {
            _isProviderActionLoading.value = true
            _providerActionError.value = null
            _providerActionNotice.value = null

            val phone = _currentPhoneNumber.value
            val provider = _currentUser.value ?: if (phone.isNotBlank()) repository.getUser(phone) else null
            val resolvedPhone = provider?.phone ?: phone
            val resolvedName = provider?.name?.ifBlank { null } ?: "Service Provider"
            val remoteJobId = job.remoteId ?: job.id.toString()

            val resolvedRating = if ((provider?.avgRating ?: 0.0) > 0.0) provider!!.avgRating else 0.0
            val sessionUserId = supabaseClient.getSession()?.userId
            val existingOffer = _providerSubmittedOffers.value[remoteJobId]

            // Server RPC computes authoritative proximity, checks approval & radius, and enforces expectedVersion under row lock
            val offerResult = supabaseClient.submitJobOffer(
                jobId = remoteJobId,
                providerId = sessionUserId,
                providerPhone = resolvedPhone,
                providerName = resolvedName,
                offerPriceRs = counterPrice,
                counterPriceRs = counterPrice,
                distanceKm = job.distanceKm ?: 0.0,
                providerRating = resolvedRating,
                offerNote = note,
                proposedAvailability = proposedAvailability,
                expectedOfferId = existingOffer?.remoteOfferId,
                expectedVersion = existingOffer?.version?.takeIf { it > 0 }
            )

            if (offerResult.isFailure) {
                val ex = offerResult.exceptionOrNull()
                _isProviderActionLoading.value = false
                _providerActionError.value = formatActionError(
                    actionPrefix = "Failed to submit offer",
                    throwable = ex,
                    defaultMessage = "Failed to submit offer"
                )
                return@launch
            }

            val remoteOfferId = offerResult.getOrThrow()
            val nextVersion = if (existingOffer != null && existingOffer.remoteOfferId == remoteOfferId) {
                existingOffer.version + 1
            } else {
                1
            }

            val offerWithRemote = JobOfferEntity(
                requestId = job.id,
                providerPhone = resolvedPhone,
                providerName = resolvedName,
                counterPriceRs = counterPrice,
                offerPriceRs = counterPrice,
                distanceKm = job.distanceKm ?: 0.0,
                providerRating = resolvedRating,
                status = "pending",
                offerNote = note,
                remoteOfferId = remoteOfferId,
                providerId = sessionUserId,
                proposedAvailability = proposedAvailability,
                isSamePrice = (counterPrice == job.budgetRs),
                proximitySource = job.proximitySource,
                version = nextVersion
            )
            repository.syncRemoteOffer(offerWithRemote)
            _providerSubmittedOffers.value = _providerSubmittedOffers.value.toMutableMap().apply {
                put(remoteJobId, offerWithRemote)
            }

            _isProviderActionLoading.value = false
            _fullscreenPingJob.value = null
            _providerActionNotice.value = "Offer of Rs $counterPrice sent. Waiting for customer selection."

            watchProviderJobsAndOffers(resolvedPhone)

            _currentDestination.value = AppNavDestination.PROVIDER_HOME
        }
    }

    /**
     * Responds to an autonomous HomEase Smart Booking counteroffer ("accept" | "decline" | "revise").
     */
    fun respondToHomeaseCounteroffer(
        offer: JobOfferEntity,
        action: String,
        revisedPriceRs: Int? = null,
        note: String? = null
    ) {
        val offerId = offer.remoteOfferId?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            _providerActionError.value = null
            _providerActionNotice.value = null
            val res = supabaseClient.respondToHomeaseCounteroffer(
                offerId = offerId,
                action = action,
                expectedVersion = offer.version,
                revisedPriceRs = revisedPriceRs,
                offerNote = note
            )
            if (res.isFailure) {
                _providerActionError.value = formatActionError(
                    "Counteroffer response failed",
                    res.exceptionOrNull(),
                    "Unable to update counteroffer. Refresh offers and try again."
                )
                refreshProviderStatus()
                return@launch
            }
            val out = res.getOrThrow()
            val assigned = out.optBoolean("assigned", false)
            val assignedToMe = out.optBoolean("assigned_to_caller", false)
            val act = action.lowercase()
            _providerActionNotice.value = when {
                act == "accept" && assignedToMe -> "Counteroffer accepted! Job assigned at Rs ${out.optInt("agreed_price_rs", offer.homeaseCounterPriceRs ?: offer.counterPriceRs)}."
                act == "accept" && assigned -> "Offer updated; another specialist was selected per customer preference."
                act == "decline" -> "Counteroffer declined. Customer search continues."
                act == "revise" && assigned -> "Revised offer accepted automatically!"
                else -> "Revised offer Rs ${revisedPriceRs ?: offer.counterPriceRs} sent to customer."
            }
            val resolvedPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
            if (resolvedPhone.isNotBlank()) {
                watchProviderJobsAndOffers(resolvedPhone)
            }
            refreshProviderStatus(userInitiated = false)
        }
    }

    /**
     * Authoritative backend-first lifecycle transitions.
     * Room is only updated AFTER Supabase confirms the transition succeeded.
     */
    fun startProviderJobTrip(job: ServiceRequestEntity) {
        viewModelScope.launch {
            val remoteId = job.remoteId ?: return@launch
            _providerActionError.value = null
            val remoteRes = supabaseClient.updateJobStatus(remoteId, "on_the_way")
            if (remoteRes.isFailure) {
                _providerActionError.value = formatActionError(
                    "Could not start trip",
                    remoteRes.exceptionOrNull(),
                    "Server rejected status update"
                )
                return@launch
            }
            repository.markJobOnTheWay(job.id)
            val pId = supabaseClient.getSession()?.userId ?: (job.selectedProviderPhone ?: _currentPhoneNumber.value)
            ProviderLocationService.start(
                context = getApplication(),
                jobId = remoteId,
                providerId = pId,
                destLat = job.lat,
                destLng = job.lng
            )
        }
    }

    fun markProviderJobArrived(job: ServiceRequestEntity) {
        viewModelScope.launch {
            val remoteId = job.remoteId ?: return@launch
            _providerActionError.value = null
            val remoteRes = supabaseClient.updateJobStatus(remoteId, "arrived")
            if (remoteRes.isFailure) {
                _providerActionError.value = formatActionError(
                    "Could not mark arrival",
                    remoteRes.exceptionOrNull(),
                    "Server rejected status update"
                )
                return@launch
            }
            ProviderLocationService.stop(getApplication())
            repository.markJobArrived(job.id)

            val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
            supabaseClient.sendJobMessage(
                remoteId,
                currentPhone,
                "provider",
                "I have arrived at your doorstep! Please receive me."
            )
            val record = JSONObject().apply {
                put("id", remoteId)
                put("status", "arrived")
                put("customer_phone", job.customerPhone)
                put("provider_phone", job.selectedProviderPhone ?: currentPhone)
            }
            supabaseClient.dispatchNotificationEvent("UPDATE", "jobs", record)
        }
    }

    fun startProviderJobWork(job: ServiceRequestEntity) {
        viewModelScope.launch {
            val remoteId = job.remoteId ?: return@launch
            _providerActionError.value = null
            val remoteRes = supabaseClient.updateJobStatus(remoteId, "in_progress")
            if (remoteRes.isFailure) {
                _providerActionError.value = formatActionError(
                    "Could not start work",
                    remoteRes.exceptionOrNull(),
                    "Server rejected status update"
                )
                return@launch
            }
            ProviderLocationService.stop(getApplication())
            repository.markJobInProgress(job.id)
        }
    }

    fun submitProviderJobQuote(job: ServiceRequestEntity, quotedRepairPriceRs: Int) {
        viewModelScope.launch {
            val remoteId = job.remoteId ?: return@launch
            _providerActionError.value = null
            _isProviderActionLoading.value = true
            val quoteRes = supabaseClient.submitJobQuote(remoteId, quotedRepairPriceRs)
            _isProviderActionLoading.value = false
            if (quoteRes.isFailure) {
                _providerActionError.value = formatActionError(
                    "Could not submit repair quote",
                    quoteRes.exceptionOrNull(),
                    "Server rejected quote"
                )
                return@launch
            }
            val updated = job.copy(
                quotedRepairPriceRs = quotedRepairPriceRs,
                quoteApprovedAt = null
            )
            repository.syncRemoteJob(updated)
            val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
            supabaseClient.sendJobMessage(
                remoteId,
                currentPhone,
                "provider",
                "Submitted inspection repair quote: Rs $quotedRepairPriceRs. Please approve in the app to proceed."
            )
        }
    }

    fun approveCustomerJobQuote(job: ServiceRequestEntity) {
        viewModelScope.launch {
            val remoteId = job.remoteId ?: return@launch
            val quoted = job.quotedRepairPriceRs ?: return@launch
            _requestSubmissionError.value = null
            val approveRes = supabaseClient.approveJobQuote(remoteId, quoted)
            if (approveRes.isFailure) {
                _requestSubmissionError.value = formatActionError(
                    "Could not approve repair quote",
                    approveRes.exceptionOrNull(),
                    "Server rejected quote approval"
                )
                return@launch
            }
            val updated = job.copy(
                agreedPriceRs = quoted,
                quoteApprovedAt = System.currentTimeMillis()
            )
            repository.syncRemoteJob(updated)
            if (_trackingJob.value?.id == job.id) _trackingJob.value = updated
            if (_activeLiveRequest.value?.id == job.id) _activeLiveRequest.value = updated
        }
    }

    fun completeActiveJob(jobId: Long) {
        viewModelScope.launch {
            val job = repository.getRequestById(jobId) ?: return@launch
            val remoteId = job.remoteId ?: return@launch
            _providerActionError.value = null
            val remoteRes = supabaseClient.updateJobStatus(remoteId, "awaiting_customer_confirmation")
            if (remoteRes.isFailure) {
                _providerActionError.value = formatActionError(
                    "Could not mark job complete",
                    remoteRes.exceptionOrNull(),
                    "Server rejected status update"
                )
                return@launch
            }
            ProviderLocationService.stop(getApplication())
            repository.markJobAwaitingConfirmation(jobId)
        }
    }

    fun submitCustomerRating(jobId: Long, rating: Int, comment: String) {
        viewModelScope.launch {
            val localJob = repository.getRequestById(jobId) ?: return@launch
            val remoteId = localJob.remoteId ?: return@launch
            _requestSubmissionError.value = null

            val statusRes = supabaseClient.updateJobStatus(remoteId, "completed")
            if (statusRes.isFailure) {
                _requestSubmissionError.value = formatActionError(
                    "Could not confirm completion",
                    statusRes.exceptionOrNull(),
                    "Server rejected completion update"
                )
                return@launch
            }

            try {
                val customerId = supabaseClient.getSession()?.userId.orEmpty()
                val remoteJob = supabaseClient.getJobById(remoteId).getOrNull()
                val providerId = remoteJob?.optString("provider_id")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                if (customerId.isNotBlank() && providerId.isNotBlank()) {
                    val ratingRes = supabaseClient.submitJobRating(
                        jobId = remoteId,
                        customerId = customerId,
                        providerId = providerId,
                        rating = rating,
                        comment = comment
                    )
                    if (ratingRes.isFailure) {
                        _requestSubmissionError.value = formatActionError(
                            "Job completed, but rating failed to save",
                            ratingRes.exceptionOrNull(),
                            "Duplicate or rejected rating"
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("HomeaseViewModel", "Error syncing customer rating to Supabase", e)
            }

            repository.completeJobWithRating(jobId, rating, comment)

            val phone = _currentPhoneNumber.value
            val updated = repository.getUser(phone)
            if (updated != null) {
                _currentUser.value = updated
            }
        }
    }

    fun reportCustomerIssue(jobId: Long, category: String, description: String) {
        viewModelScope.launch {
            if (jobId <= 0L) {
                val user = _currentUser.value
                val role = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
                val reportRes = supabaseClient.submitGeneralIssueReport(
                    reporterRole = role,
                    category = category,
                    description = description,
                    reporterName = user?.name.orEmpty(),
                    reporterPhone = user?.phone ?: _currentPhoneNumber.value
                )
                if (reportRes.isFailure) {
                    _requestSubmissionError.value = formatActionError(
                        "Could not submit support report",
                        reportRes.exceptionOrNull(),
                        "Server rejected issue report"
                    )
                }
                return@launch
            }
            val localJob = repository.getRequestById(jobId) ?: return@launch
            val remoteId = localJob.remoteId ?: return@launch
            val role = if (_activeRole.value == UserRole.PROVIDER) "provider" else "customer"
            val disputeRes = supabaseClient.reportJobDispute(remoteId, role, category, description)
            if (disputeRes.isFailure) {
                _requestSubmissionError.value = formatActionError(
                    "Could not submit issue report",
                    disputeRes.exceptionOrNull(),
                    "Server rejected dispute"
                )
                return@launch
            }
            repository.reportJobIssue(jobId, category, description)
        }
    }

    fun autoCompleteJobWithoutRating(jobId: Long) {
        viewModelScope.launch {
            val localJob = repository.getRequestById(jobId) ?: return@launch
            val remoteId = localJob.remoteId ?: return@launch
            val statusRes = supabaseClient.updateJobStatus(remoteId, "completed")
            if (statusRes.isFailure) {
                _requestSubmissionError.value = formatActionError(
                    "Could not auto-complete booking",
                    statusRes.exceptionOrNull(),
                    "Server rejected completion update"
                )
                return@launch
            }
            repository.autoCompleteJobWithoutRating(jobId)
        }
    }

    fun cancelJobByCustomer(job: ServiceRequestEntity, reason: String) {
        viewModelScope.launch {
            val remoteId = job.remoteId
            val localId = job.id
            _requestSubmissionError.value = null

            if (!remoteId.isNullOrBlank()) {
                val cancelRes = supabaseClient.cancelJob(remoteId, cancelledBy = "customer", cancellationReason = reason)
                if (cancelRes.isFailure) {
                    _requestSubmissionError.value = formatActionError(
                        "Could not cancel booking",
                        cancelRes.exceptionOrNull(),
                        "Server rejected cancellation"
                    )
                    return@launch
                }
                val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
                supabaseClient.sendJobMessage(
                    jobId = remoteId,
                    senderId = currentPhone,
                    senderType = "customer",
                    messageText = "🚫 Booking cancelled by customer. Reason: $reason"
                )
            }

            val currentCall = agoraVoiceManager.callState.value
            if (currentCall !is CallState.Idle) {
                endVoiceCall()
            }

            if (localId > 0) {
                repository.cancelJob(localId, cancelledBy = "customer", reason = reason)
            }
            if (!remoteId.isNullOrBlank()) {
                repository.cancelJobByRemoteId(remoteId, cancelledBy = "customer", reason = reason)
            }

            if (_activeLiveRequest.value?.id == localId || _activeLiveRequest.value?.remoteId == remoteId) {
                _activeLiveRequest.value = null
            }
            if (_trackingJob.value?.id == localId || _trackingJob.value?.remoteId == remoteId) {
                _trackingJob.value = null
            }

            customerJobRealtimeChannel?.unsubscribe()
            customerJobRealtimeJob?.cancel()
            customerJobPollingJob?.cancel()

            _currentDestination.value = AppNavDestination.CUSTOMER_HOME
        }
    }

    fun cancelJobByProvider(job: ServiceRequestEntity, reason: String) {
        viewModelScope.launch {
            val remoteId = job.remoteId
            val localId = job.id
            _providerActionError.value = null

            if (!remoteId.isNullOrBlank()) {
                val cancelRes = supabaseClient.cancelJob(remoteId, cancelledBy = "provider", cancellationReason = reason)
                if (cancelRes.isFailure) {
                    _providerActionError.value = formatActionError(
                        "Could not cancel job",
                        cancelRes.exceptionOrNull(),
                        "Server rejected cancellation"
                    )
                    return@launch
                }
                val currentPhone = _currentUser.value?.phone ?: _currentPhoneNumber.value
                supabaseClient.sendJobMessage(
                    jobId = remoteId,
                    senderId = currentPhone,
                    senderType = "provider",
                    messageText = "🚫 Booking cancelled by provider. Reason: $reason"
                )
            }

            val currentCall = agoraVoiceManager.callState.value
            if (currentCall !is CallState.Idle) {
                endVoiceCall()
            }

            ProviderLocationService.stop(getApplication())

            if (localId > 0) {
                repository.cancelJob(localId, cancelledBy = "provider", reason = reason)
            }
            if (!remoteId.isNullOrBlank()) {
                repository.cancelJobByRemoteId(remoteId, cancelledBy = "provider", reason = reason)
            }

            if (_fullscreenPingJob.value?.id == localId || _fullscreenPingJob.value?.remoteId == remoteId) {
                _fullscreenPingJob.value = null
            }
            if (_providerJobWonConfirmation.value?.id == localId || _providerJobWonConfirmation.value?.remoteId == remoteId) {
                _providerJobWonConfirmation.value = null
            }
        }
    }

    fun updateCustomerProfile(
        name: String,
        cityArea: String,
        savedAddressesCsv: String,
        lat: Double? = null,
        lng: Double? = null
    ) {
        viewModelScope.launch {
            val phone = _currentPhoneNumber.value
            repository.updateCustomerProfile(phone, name, cityArea, savedAddressesCsv, lat, lng)
            val updated = repository.getUser(phone)
            if (updated != null) {
                _currentUser.value = updated
            }
        }
    }

    fun updateProviderProfile(
        name: String,
        cityArea: String,
        categoriesCsv: String,
        yearsExperience: String,
        serviceRadiusKm: Int,
        bio: String,
        shopName: String,
        payoutMethod: String,
        payoutAccountNumber: String,
        lat: Double? = null,
        lng: Double? = null
    ) {
        viewModelScope.launch {
            val phone = _currentPhoneNumber.value
            repository.updateProviderProfile(
                phone = phone,
                name = name,
                cityArea = cityArea,
                categoriesCsv = categoriesCsv,
                yearsExperience = yearsExperience,
                serviceRadiusKm = serviceRadiusKm,
                bio = bio,
                shopName = shopName,
                payoutMethod = payoutMethod,
                payoutAccountNumber = payoutAccountNumber,
                lat = lat,
                lng = lng
            )
            val updated = repository.getUser(phone)
            if (updated != null) {
                _currentUser.value = updated
            }

            // Sync profile changes to Supabase service_providers table via PATCH
            val catList = categoriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            supabaseClient.updateProviderRemoteProfile(
                phone = phone,
                name = name,
                cityArea = cityArea,
                categories = catList,
                yearsExperience = yearsExperience,
                serviceRadiusKm = serviceRadiusKm,
                bio = bio,
                shopName = shopName,
                payoutMethod = payoutMethod,
                payoutAccountNumber = payoutAccountNumber
            )
        }
    }

    // Customer job acceptance realtime & fast-poll watchers
    private var customerJobRealtimeChannel: RealtimeChannel? = null
    private var customerJobRealtimeJob: kotlinx.coroutines.Job? = null
    private var customerJobPollingJob: kotlinx.coroutines.Job? = null

    // Provider assigned jobs & won offers realtime & fast-poll watchers
    private var providerAssignedRealtimeChannel: RealtimeChannel? = null
    private var providerAssignedRealtimeJob: kotlinx.coroutines.Job? = null
    private var providerOffersRealtimeChannel: RealtimeChannel? = null
    private var providerOffersRealtimeJob: kotlinx.coroutines.Job? = null
    private var providerAcceptedPollingJob: kotlinx.coroutines.Job? = null

    fun watchCustomerJobAccepted(remoteJobId: String, localJobId: Long) {
        if (remoteJobId.isBlank()) return

        customerJobRealtimeChannel?.unsubscribe()
        customerJobRealtimeJob?.cancel()
        customerJobPollingJob?.cancel()

        // 1. Direct Realtime WebSocket listener on 'jobs' table filtered by id
        val channel = supabaseClient.realtime.channel("customer-job-$remoteJobId")
        customerJobRealtimeChannel = channel

        val flow = channel.postgresChangeFlow<JSONObject>("public") {
            table = "jobs"
            filter = "id=eq.$remoteJobId"
        }
        channel.subscribe()

        customerJobRealtimeJob = viewModelScope.launch {
            flow.collect { action ->
                try {
                    val record = action.record
                    val status = record.optString("status", "").uppercase()
                    if (status.isNotBlank() && status != "SEARCHING") {
                        android.util.Log.d("HomeaseViewModel", "Realtime customer job update: status=$status")
                        handleJobAcceptedOnCustomerSide(remoteJobId, localJobId, record)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("HomeaseViewModel", "Error in customer realtime job listener", e)
                }
            }
        }

        // 2. High-speed dual-engine polling (every 1.5 seconds) while status == "SEARCHING"
        customerJobPollingJob = viewModelScope.launch {
            while (isActive && _activeLiveRequest.value?.status == "SEARCHING" && _activeLiveRequest.value?.remoteId == remoteJobId) {
                try {
                    val jobResult = supabaseClient.getJobById(remoteJobId)
                    if (jobResult.isSuccess) {
                        val jobJson = jobResult.getOrNull()
                        if (jobJson != null) {
                            val status = jobJson.optString("status", "").uppercase()
                            if (status.isNotBlank() && status != "SEARCHING") {
                                android.util.Log.d("HomeaseViewModel", "Polling customer job acceptance: status=$status")
                                handleJobAcceptedOnCustomerSide(remoteJobId, localJobId, jobJson)
                                break
                            }
                        }
                    }
                } catch (_: Exception) {}
                delay(1500L)
            }
        }
    }

    private suspend fun handleJobAcceptedOnCustomerSide(
        remoteJobId: String,
        localJobId: Long,
        record: JSONObject
    ) {
        val statusRaw = (record.optCleanString("status") ?: "accepted").uppercase()
        val providerPhone = record.optCleanString("provider_phone")
        val providerName = record.optCleanString("provider_name") ?: "Service Provider"
        val budgetRs = _activeLiveRequest.value?.budgetRs ?: record.optInt("budget_rs", 1500)
        val agreedPrice = record.optInt("agreed_price_rs", budgetRs)

        // Update local Room database immediately
        if (!providerPhone.isNullOrBlank()) {
            repository.acceptJobByProvider(
                requestId = localJobId,
                providerPhone = providerPhone,
                providerName = providerName,
                agreedPrice = agreedPrice
            )
        }
        val entity = jsonToServiceRequestEntity(record).copy(id = localJobId)
        repository.syncRemoteJob(entity)

        val current = _activeLiveRequest.value
        val updated = (current ?: entity).copy(
            status = statusRaw,
            selectedProviderPhone = providerPhone ?: current?.selectedProviderPhone,
            selectedProviderName = providerName ?: current?.selectedProviderName,
            agreedPriceRs = agreedPrice
        )
        _activeLiveRequest.value = updated
        _trackingJob.value = updated

        // Watch incoming call signals only while the job is actively in progress
        if (statusRaw in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
            watchCallSignals(remoteJobId)
        }

        // Only terminate watcher when job is awaiting rating, completed, or cancelled
        if (statusRaw == "CANCELLED") {
            _trackingJob.value = null
            _activeLiveRequest.value = null
            customerJobRealtimeChannel?.unsubscribe()
            customerJobRealtimeJob?.cancel()
            customerJobPollingJob?.cancel()
            if (_currentDestination.value == AppNavDestination.CUSTOMER_LIVE_TRACKING) {
                _currentDestination.value = AppNavDestination.CUSTOMER_HOME
            }
        } else if (statusRaw in listOf("AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED")) {
            _trackingJob.value = null
            _activeLiveRequest.value = null
            customerJobRealtimeChannel?.unsubscribe()
            customerJobRealtimeJob?.cancel()
            customerJobPollingJob?.cancel()
            if (_currentDestination.value == AppNavDestination.CUSTOMER_LIVE_TRACKING) {
                _currentDestination.value = AppNavDestination.CUSTOMER_HOME
            }
        }
    }

    fun watchProviderJobsAndOffers(providerPhone: String) {
        if (providerPhone.isBlank()) return

        providerAssignedRealtimeChannel?.unsubscribe()
        providerAssignedRealtimeJob?.cancel()
        providerOffersRealtimeChannel?.unsubscribe()
        providerOffersRealtimeJob?.cancel()
        providerAcceptedPollingJob?.cancel()
        loadProviderDashboardData()

        // 1. Direct Realtime WebSocket listener on 'jobs' table for this provider
        val channel = supabaseClient.realtime.channel("provider-jobs-$providerPhone")
        providerAssignedRealtimeChannel = channel

        val jobsFlow = channel.postgresChangeFlow<JSONObject>("public") {
            table = "jobs"
            filter = "provider_phone=eq.$providerPhone"
        }
        channel.subscribe()

        providerAssignedRealtimeJob = viewModelScope.launch {
            jobsFlow.collect { action ->
                try {
                    val record = action.record
                    val status = record.optString("status", "").uppercase()
                    if (status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS", "AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED", "CANCELLED")) {
                        android.util.Log.d("HomeaseViewModel", "Provider assigned job realtime event: status=$status")
                        handleJobWonOnProviderSide(record)
                        loadProviderDashboardData()
                    }
                } catch (e: Exception) {
                    android.util.Log.w("HomeaseViewModel", "Error in provider assigned jobs flow", e)
                }
            }
        }

        // 2. Realtime WebSocket listener on 'job_offers' table for this provider
        val offersChannel = supabaseClient.realtime.channel("provider-offers-$providerPhone")
        providerOffersRealtimeChannel = offersChannel

        val offersFlow = offersChannel.postgresChangeFlow<JSONObject>("public") {
            table = "job_offers"
            filter = "provider_phone=eq.$providerPhone"
        }
        offersChannel.subscribe()

        providerOffersRealtimeJob = viewModelScope.launch {
            offersFlow.collect { action ->
                try {
                    val record = action.record
                    val status = record.optString("status", "").lowercase()
                    if (status == "accepted") {
                        android.util.Log.d("HomeaseViewModel", "Provider offer accepted realtime event: $record")
                        val jobId = record.optString("job_id")
                        if (jobId.isNotBlank()) {
                            val jobResult = supabaseClient.getJobById(jobId)
                            if (jobResult.isSuccess) {
                                jobResult.getOrNull()?.let { handleJobWonOnProviderSide(it) }
                            }
                        }
                        loadProviderDashboardData()
                    }
                } catch (e: Exception) {
                    android.util.Log.w("HomeaseViewModel", "Error in provider offers flow", e)
                }
            }
        }

        // 3. High-reliability companion polling (every 2.5 seconds)
        providerAcceptedPollingJob = viewModelScope.launch {
            while (isActive) {
                try {
                    val jobsResult = supabaseClient.getProviderAcceptedJobs(providerPhone)
                    if (jobsResult.isSuccess) {
                        val jobsList = jobsResult.getOrThrow()
                        for (jobJson in jobsList) {
                            handleJobWonOnProviderSide(jobJson)
                        }

                        // Check if provider's active job was cancelled remotely
                        val currentActive = providerActiveJob.value
                        if (currentActive != null && !currentActive.remoteId.isNullOrBlank()) {
                            val activeRemoteId = currentActive.remoteId
                            val isStillInAcceptedList = jobsList.any { it.optString("id") == activeRemoteId }
                            if (!isStillInAcceptedList) {
                                val checkRes = supabaseClient.getJobById(activeRemoteId)
                                if (checkRes.isSuccess) {
                                    val checkJson = checkRes.getOrNull()
                                    if (checkJson != null && checkJson.optString("status").uppercase() == "CANCELLED") {
                                        val rReason = checkJson.optString("cancellation_reason").ifBlank { "Cancelled by customer" }
                                        val rBy = checkJson.optString("cancelled_by").ifBlank { "customer" }
                                        repository.cancelJobByRemoteId(activeRemoteId, rBy, rReason)
                                    }
                                }
                            }
                        }
                    }

                    val offersResult = supabaseClient.getProviderAcceptedOffers(providerPhone)
                    if (offersResult.isSuccess) {
                        val offersList = offersResult.getOrThrow()
                        for (offerJson in offersList) {
                            val jobId = offerJson.optString("job_id")
                            if (jobId.isNotBlank()) {
                                val jobResult = supabaseClient.getJobById(jobId)
                                if (jobResult.isSuccess) {
                                    jobResult.getOrNull()?.let { handleJobWonOnProviderSide(it) }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
                delay(2500L)
            }
        }
    }

    private suspend fun handleJobWonOnProviderSide(record: JSONObject) {
        val entity = jsonToServiceRequestEntity(record)
        val localId = repository.syncRemoteJob(entity)
        val saved = entity.copy(id = localId)

        val statusUpper = entity.status.uppercase()
        val rId = entity.remoteId

        if (statusUpper == "CANCELLED") {
            if (!rId.isNullOrBlank()) {
                repository.cancelJobByRemoteId(rId, entity.cancelledBy ?: "customer", entity.cancellationReason ?: "Cancelled by customer")
            }
            if (_fullscreenPingJob.value?.remoteId == rId || _fullscreenPingJob.value?.id == localId) {
                _fullscreenPingJob.value = null
            }
            if (_providerJobWonConfirmation.value?.remoteId == rId || _providerJobWonConfirmation.value?.id == localId) {
                _providerJobWonConfirmation.value = null
            }
            return
        }

        // Clear ping if this job was currently showing on screen
        if (_fullscreenPingJob.value?.remoteId == entity.remoteId || _fullscreenPingJob.value?.id == localId) {
            _fullscreenPingJob.value = null
        }

        // Watch call signals / chat only for currently active jobs (never for completed/historical jobs)
        if (!rId.isNullOrBlank() && statusUpper in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
            watchCallSignals(rId)
        }
        if (statusUpper == "ACCEPTED") {
            if (!rId.isNullOrBlank() && rId !in acknowledgedJobWonIds) {
                if (_providerJobWonConfirmation.value?.remoteId != rId) {
                    _providerJobWonConfirmation.value = saved
                }
            }
        }
    }

    private var providerJobsRealtimeChannel: com.example.data.remote.RealtimeChannel? = null
    private var providerJobRealtimeJob: kotlinx.coroutines.Job? = null
    private var providerJobPollingJob: kotlinx.coroutines.Job? = null
    private var providerProfileRealtimeChannel: com.example.data.remote.RealtimeChannel? = null
    private var providerProfileRealtimeJob: kotlinx.coroutines.Job? = null
    private val alertedOpenJobIds = mutableSetOf<String>()

    private fun alertProviderOfNewOpenJob(
        savedEntity: ServiceRequestEntity,
        openFullScreen: Boolean = true
    ) {
        val remoteId = savedEntity.remoteId?.takeIf { it.isNotBlank() } ?: return
        if (!alertedOpenJobIds.add(remoteId)) return

        val appCtx = getApplication<Application>()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            try {
                val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                android.media.RingtoneManager.getRingtone(appCtx, uri)?.play()
            } catch (_: Exception) {}

            val areaLabel = savedEntity.cityArea.ifBlank { "Nearby" }
            val title = if (_language.value == AppLanguage.URDU) {
                "نئی سروس درخواست · Rs ${savedEntity.budgetRs}"
            } else {
                "New ${savedEntity.categoryTitle} Request · Rs ${savedEntity.budgetRs}"
            }
            val body = "${savedEntity.serviceTitle} ($areaLabel)"
            com.example.service.HomEaseFirebaseMessagingService.showLocalJobPingNotification(
                context = appCtx,
                jobId = remoteId,
                title = title,
                body = body
            )

            if (openFullScreen) {
                _fullscreenPingJob.value = savedEntity
                if (_currentDestination.value == AppNavDestination.PROVIDER_HOME) {
                    _currentDestination.value = AppNavDestination.PROVIDER_JOB_ACCEPT
                }
            }
        }
    }

    private fun applyRemoteProviderProfile(current: UserEntity, profile: JSONObject): UserEntity {
        val remoteStatus = profile.optString("status", current.status.ifBlank { "pending" }).uppercase()
        val isApproved = remoteStatus == "APPROVED" || remoteStatus == "ACTIVE"
        val remoteRejection = profile.optString("rejection_reason", "")
            .takeIf { it.isNotBlank() && !it.equals("null", true) }
        _providerRejectionReason.value = remoteRejection

        val categoriesCsv = profile.optJSONArray("service_categories")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() && !it.equals("null", true) }?.let { add(it) }
                }
            }.joinToString(",")
        }?.takeIf { it.isNotBlank() } ?: current.categoriesCsv

        val remoteName = profile.optString("full_name", "")
            .takeIf { it.isNotBlank() && !it.equals("null", true) } ?: current.name
        val remoteCity = profile.optString("city_area", "")
            .takeIf { it.isNotBlank() && !it.equals("null", true) } ?: current.cityArea
        val remoteShop = profile.optString("business_name", "")
            .takeIf { it.isNotBlank() && !it.equals("null", true) } ?: current.shopName
        val remoteRadius = profile.optInt("service_radius_km", 0)
            .takeIf { it > 0 } ?: current.serviceRadiusKm
        val remoteOnline = if (profile.has("is_online") && !profile.isNull("is_online")) {
            profile.optBoolean("is_online", current.isOnline)
        } else {
            current.isOnline
        }

        val updated = current.copy(
            status = remoteStatus,
            isOnline = isApproved && remoteOnline,
            name = remoteName,
            cityArea = remoteCity,
            shopName = remoteShop,
            categoriesCsv = categoriesCsv,
            serviceRadiusKm = remoteRadius,
            avgRating = if (profile.has("avg_rating") && !profile.isNull("avg_rating")) profile.optDouble("avg_rating", current.avgRating) else current.avgRating,
            totalJobs = if (profile.has("total_jobs") && !profile.isNull("total_jobs")) profile.optInt("total_jobs", current.totalJobs) else current.totalJobs
        )
        if (isApproved && _providerActionError.value?.contains("approved providers", ignoreCase = true) == true) {
            _providerActionError.value = null
        }
        return updated
    }

    fun watchProviderProfileRealtime() {
        val sessionUserId = supabaseClient.getSession()?.userId ?: return
        if (!supabaseClient.isAuthenticated()) return
        providerProfileRealtimeChannel?.unsubscribe()
        providerProfileRealtimeJob?.cancel()

        val channel = supabaseClient.realtime.channel("provider-profile-$sessionUserId")
        providerProfileRealtimeChannel = channel
        val flow = channel.postgresChangeFlow<JSONObject>("public") {
            table = "service_providers"
            filter = "id=eq.$sessionUserId"
        }
        channel.subscribe()

        providerProfileRealtimeJob = viewModelScope.launch {
            flow.collect { action ->
                try {
                    val record = action.record
                    val current = _currentUser.value ?: return@collect
                    if (current.role != "PROVIDER") return@collect
                    val prevStatus = current.status.uppercase()
                    val updated = applyRemoteProviderProfile(current, record)
                    repository.saveUser(updated)
                    _currentUser.value = updated

                    val nextStatus = updated.status.uppercase()
                    val nowApproved = nextStatus == "APPROVED" || nextStatus == "ACTIVE"
                    if (nowApproved && prevStatus != nextStatus) {
                        _providerActionError.value = null
                        _statusCheckMessage.value = if (_language.value == AppLanguage.URDU) {
                            "آپ کا اکاؤنٹ ایڈمن نے منظور کر لیا ہے! اب آپ آن لائن ہو سکتے ہیں۔"
                        } else {
                            "Approved by Operations HQ! You can go online now."
                        }
                        loadProviderDashboardData()
                        if (updated.phone.isNotBlank()) {
                            watchProviderJobsAndOffers(updated.phone)
                        }
                    } else if (!nowApproved && prevStatus != nextStatus) {
                        _statusCheckMessage.value = when (nextStatus) {
                            "REJECTED" -> _providerRejectionReason.value?.let { "Application rejected: $it" }
                                ?: "Application was not approved by admin."
                            "SUSPENDED" -> _providerRejectionReason.value?.let { "Account suspended: $it" }
                                ?: "Provider account is currently suspended."
                            else -> "Status: Under review by admin."
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("HomeaseViewModel", "Error in provider profile realtime flow", e)
                }
            }
        }
    }

    fun toggleProviderOnline(isOnline: Boolean) {
        viewModelScope.launch {
            _providerActionError.value = null
            _providerActionNotice.value = null
            val phone = _currentPhoneNumber.value
            var latestUser = _currentUser.value ?: repository.getUser(phone)
            var statusUpper = latestUser?.status?.uppercase() ?: "PENDING"
            if (isOnline && statusUpper != "APPROVED" && statusUpper != "ACTIVE") {
                val sessionUserId = supabaseClient.getSession()?.userId ?: ""
                if (sessionUserId.isNotBlank()) {
                    val freshProfile = supabaseClient.getProviderOwnProfile(sessionUserId).getOrNull()
                    if (freshProfile != null && latestUser != null) {
                        val synced = applyRemoteProviderProfile(latestUser, freshProfile)
                        repository.saveUser(synced)
                        _currentUser.value = synced
                        latestUser = synced
                        statusUpper = synced.status.uppercase()
                    }
                }
            }
            if (isOnline && statusUpper != "APPROVED" && statusUpper != "ACTIVE") {
                _providerActionError.value = "Only approved providers can go online."
                repository.setProviderOnline(phone, false)
                _currentUser.value = latestUser?.copy(isOnline = false)
                return@launch
            }

            repository.setProviderOnline(phone, isOnline)
            _currentUser.value = latestUser?.copy(isOnline = isOnline)

            // Update is_online & timestamped GPS presence in Supabase service_providers table
            val presenceRes = supabaseClient.updateProviderPresence(
                isOnline = isOnline,
                lat = latestUser?.lat,
                lng = latestUser?.lng
            )
            if (isOnline && presenceRes.isFailure) {
                repository.setProviderOnline(phone, false)
                _currentUser.value = _currentUser.value?.copy(isOnline = false)
                _providerActionError.value = presenceRes.exceptionOrNull()?.message ?: "Could not go online"
                return@launch
            }

            // Sync genuine FCM token (if available) and online status; Realtime + polling stay active regardless
            val token = _fcmToken.value
            val user = _currentUser.value ?: repository.getUser(phone)
            val categories = user?.categoriesCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
            if (phone.isNotBlank() && HomEaseSupabaseClient.isGenuineFcmToken(token)) {
                supabaseClient.registerDeviceToken(
                    phone = phone,
                    role = "provider",
                    fcmToken = token,
                    categories = categories,
                    isOnline = isOnline
                )
            }

            providerJobsRealtimeChannel?.unsubscribe()
            providerJobRealtimeJob?.cancel()
            providerJobPollingJob?.cancel()

            if (isOnline) {
                // Capture latest provider GPS position for accurate Haversine vicinity matching
                refreshProviderGpsLocation()

                // Watch for this provider's assigned jobs and won offers in realtime
                watchProviderJobsAndOffers(phone)

                // 1. Instant Realtime WebSocket subscription for redacted open-job broadcasts (PII withheld until assignment)
                val channel = supabaseClient.realtime.channel("provider-open-broadcasts")
                providerJobsRealtimeChannel = channel

                val openJobsFlow = channel.postgresChangeFlow<JSONObject>("public") {
                    table = "open_job_broadcasts"
                    filter = ""
                }
                channel.subscribe()

                providerJobRealtimeJob = launch {
                    openJobsFlow.collect { action ->
                        try {
                            val eventType = action.eventType
                            val record = action.record
                            val removedId = record.optCleanString("job_id") ?: record.optCleanString("id")

                            if (eventType.equals("DELETE", ignoreCase = true)) {
                                if (!removedId.isNullOrBlank() && _fullscreenPingJob.value?.remoteId == removedId) {
                                    _fullscreenPingJob.value = null
                                    if (_currentDestination.value == AppNavDestination.PROVIDER_JOB_ACCEPT) {
                                        _currentDestination.value = AppNavDestination.PROVIDER_HOME
                                    }
                                }
                                return@collect
                            }

                            val entity = broadcastToServiceRequestEntity(record)
                            if (!entity.remoteId.isNullOrBlank()) {
                                val localId = repository.syncRemoteJob(entity)
                                val savedEntity = entity.copy(id = localId)
                                refreshProviderGpsLocation()
                                val currentProvider = _currentUser.value
                                val isEligible = currentProvider == null || isJobEligibleForProvider(savedEntity, currentProvider)
                                if (isEligible) {
                                    loadProviderDashboardData()
                                    alertProviderOfNewOpenJob(savedEntity, openFullScreen = true)
                                }
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("HomeaseViewModel", "Error processing realtime open_job_broadcasts event", e)
                        }
                    }
                }

                // 2. Initial fetch & 3s safety check across all open jobs filtered locally by category + GPS vicinity
                providerJobPollingJob = launch {
                    val seenJobIds = mutableSetOf<String>()
                    var lastOpenSet: Set<String> = emptySet()
                    var initialLoadDone = false
                    while (isActive) {
                        try {
                            refreshProviderGpsLocation()
                            val currentProvider = _currentUser.value
                            val jobsResult = supabaseClient.getOpenJobs(null)
                            if (jobsResult.isSuccess) {
                                val jobList = jobsResult.getOrThrow()
                                val openRemoteIds = jobList.mapNotNull { it.optString("id").takeIf { id -> id.isNotBlank() } }
                                val openSet = openRemoteIds.toSet()
                                if (openSet != lastOpenSet) {
                                    lastOpenSet = openSet
                                    loadProviderDashboardData()
                                }
                                repository.reconcileOpenJobs(openRemoteIds)

                                // Refresh provider's own pending/rejected offers so revise & withdraw stay accurate
                                val providerUid = supabaseClient.getSession()?.userId
                                if (!providerUid.isNullOrBlank()) {
                                    val myOffers = supabaseClient.getProviderSubmittedOffers(providerUid).getOrNull().orEmpty()
                                    val offerMap = mutableMapOf<String, JobOfferEntity>()
                                    for (oJson in myOffers) {
                                        val jid = oJson.optString("job_id")
                                        val st = oJson.optString("status", "").lowercase()
                                        if (jid.isNotBlank() && st == "pending") {
                                            offerMap[jid] = jsonToJobOfferEntity(oJson, 0L)
                                        }
                                    }
                                    _providerSubmittedOffers.value = offerMap
                                }

                                for (jobObj in jobList) {
                                    val remoteId = jobObj.optString("id")
                                    val isNew = remoteId.isNotBlank() && seenJobIds.add(remoteId)
                                    val entity = jsonToServiceRequestEntity(jobObj)
                                    val localId = repository.syncRemoteJob(entity)
                                    val savedEntity = entity.copy(id = localId)

                                    val isEligible = currentProvider == null || isJobEligibleForProvider(savedEntity, currentProvider)
                                    if (!initialLoadDone && remoteId.isNotBlank()) {
                                        alertedOpenJobIds.add(remoteId)
                                    } else if (isNew && initialLoadDone && isEligible) {
                                        alertProviderOfNewOpenJob(savedEntity, openFullScreen = true)
                                    }
                                }
                                initialLoadDone = true
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("HomeaseViewModel", "Error polling open jobs", e)
                        }
                        delay(3000L)
                    }
                }
            }
        }
    }

    fun refreshProviderStatus(userInitiated: Boolean = true) {
        viewModelScope.launch {
            val current = _currentUser.value ?: return@launch
            if (current.role != "PROVIDER") return@launch

            if (userInitiated) {
                _isRefreshingStatus.value = true
                _statusCheckMessage.value = null
            }
            _providerActionError.value = null

            val sessionUserId = supabaseClient.getSession()?.userId ?: ""
            if (sessionUserId.isBlank()) {
                if (userInitiated) {
                    _statusCheckMessage.value = "Session expired. Please sign in again."
                    _isRefreshingStatus.value = false
                }
                return@launch
            }

            val result = supabaseClient.getProviderOwnProfile(sessionUserId)
            _isRefreshingStatus.value = false

            if (result.isSuccess) {
                val profile = result.getOrNull()
                if (profile != null) {
                    val updated = applyRemoteProviderProfile(current, profile)
                    repository.saveUser(updated)
                    _currentUser.value = updated

                    val remoteStatus = updated.status.uppercase()
                    val isApproved = remoteStatus == "APPROVED" || remoteStatus == "ACTIVE"
                    loadProviderDashboardData()
                    if (isApproved && updated.phone.isNotBlank()) {
                        watchProviderProfileRealtime()
                        watchProviderJobsAndOffers(updated.phone)
                        if (updated.isOnline) {
                            refreshProviderGpsLocation()
                            val openRes = supabaseClient.getOpenJobs(null)
                            if (openRes.isSuccess) {
                                val jobList = openRes.getOrThrow()
                                val openRemoteIds = jobList.mapNotNull { it.optString("id").takeIf { id -> id.isNotBlank() } }
                                repository.reconcileOpenJobs(openRemoteIds)
                                for (jobObj in jobList) {
                                    val entity = jsonToServiceRequestEntity(jobObj)
                                    val localId = repository.syncRemoteJob(entity)
                                    val savedEntity = entity.copy(id = localId)
                                    if (isJobEligibleForProvider(savedEntity, updated)) {
                                        alertProviderOfNewOpenJob(savedEntity, openFullScreen = false)
                                    }
                                }
                            }
                        }
                    }

                    if (userInitiated) {
                        if (isApproved) {
                            _statusCheckMessage.value = if (_language.value == AppLanguage.URDU) {
                                "تازہ ہو گیا · آپ کا اکاؤنٹ تصدیق شدہ ہے"
                            } else if (updated.isOnline) {
                                "Synced just now · Approved & Online"
                            } else {
                                "Synced just now · Approved & Verified"
                            }
                        } else if (remoteStatus == "REJECTED") {
                            _statusCheckMessage.value = _providerRejectionReason.value?.let { "Application rejected: $it" }
                                ?: "Application was not approved by admin."
                        } else if (remoteStatus == "SUSPENDED") {
                            _statusCheckMessage.value = _providerRejectionReason.value?.let { "Account suspended: $it" }
                                ?: "Provider account is currently suspended."
                        } else {
                            _statusCheckMessage.value = "Synced just now · Still under review by admin."
                        }
                    }
                } else if (userInitiated) {
                    _statusCheckMessage.value = "No provider profile found on server."
                }
            } else if (userInitiated) {
                val err = result.exceptionOrNull()?.message ?: "Failed to query server"
                _statusCheckMessage.value = "Status check error: $err"
            }
        }
    }

    fun navigateBack() {
        when (_currentDestination.value) {
            AppNavDestination.OTP_VERIFICATION -> {
                _otpVerifyError.value = null
                _currentDestination.value = AppNavDestination.PHONE_ENTRY
            }
            AppNavDestination.PHONE_ENTRY -> {
                _otpSendError.value = null
                _currentDestination.value = AppNavDestination.AUTH_CHOICE
            }
            AppNavDestination.CUSTOMER_HOME -> if (_isGuestMode.value) {
                _isGuestMode.value = false
                _currentDestination.value = AppNavDestination.AUTH_CHOICE
            }
            AppNavDestination.AUTH_CHOICE -> _currentDestination.value = AppNavDestination.ROLE_SELECT
            AppNavDestination.ROLE_SELECT -> _currentDestination.value = AppNavDestination.LANGUAGE_SELECT
            AppNavDestination.CUSTOMER_REQUEST_FLOW -> _currentDestination.value = AppNavDestination.CUSTOMER_HOME
            AppNavDestination.CUSTOMER_LIVE_TRACKING -> _currentDestination.value = AppNavDestination.CUSTOMER_HOME
            AppNavDestination.PROVIDER_JOB_ACCEPT -> _currentDestination.value = AppNavDestination.PROVIDER_HOME
            AppNavDestination.JOB_CHAT -> {
                _activeChatJob.value = null
                _currentDestination.value = if (_activeRole.value == UserRole.PROVIDER) {
                    AppNavDestination.PROVIDER_HOME
                } else {
                    AppNavDestination.CUSTOMER_LIVE_TRACKING
                }
            }
            AppNavDestination.IN_CALL -> {
                val returnTarget = destinationBeforeCall
                destinationBeforeCall = null
                _currentDestination.value = when {
                    returnTarget != null && returnTarget != AppNavDestination.IN_CALL &&
                        (returnTarget != AppNavDestination.JOB_CHAT || _activeChatJob.value != null) -> returnTarget
                    _activeRole.value == UserRole.PROVIDER -> AppNavDestination.PROVIDER_HOME
                    else -> AppNavDestination.CUSTOMER_LIVE_TRACKING
                }
            }
            AppNavDestination.LIQUID_GLASS_SHOWCASE -> navigateToHome()
            else -> {}
        }
    }

    fun openLiquidGlassShowcase() {
        _currentDestination.value = AppNavDestination.LIQUID_GLASS_SHOWCASE
    }

    fun navigateToHome() {
        _currentDestination.value = if (_activeRole.value == UserRole.PROVIDER) {
            AppNavDestination.PROVIDER_HOME
        } else {
            AppNavDestination.CUSTOMER_HOME
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceController.destroy()
    }
}
