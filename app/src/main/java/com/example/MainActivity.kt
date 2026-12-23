package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import com.example.voice.VoiceLanguageMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.localization.AppLanguage
import com.example.data.model.UserRole
import com.example.ui.screens.*
import com.example.ui.theme.HomEaseTheme
import com.example.ui.viewmodel.AppNavDestination
import com.example.ui.viewmodel.HomeaseViewModel
import com.example.ui.viewmodel.IncomingCallInfo

class MainActivity : ComponentActivity() {
    private var pendingNotifClick by mutableStateOf<Pair<String, String?>?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val jobId = intent.getStringExtra("job_id")?.takeIf { it.isNotBlank() } ?: return
        val notifType = intent.getStringExtra("notification_type")
        pendingNotifClick = jobId to notifType
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Create notification channels for local notifications
        com.example.service.HomEaseFirebaseMessagingService.createNotificationChannels(this)

        val initialNotifJobId = intent?.getStringExtra("job_id")?.takeIf { it.isNotBlank() }
        val initialNotifType = intent?.getStringExtra("notification_type")
        if (initialNotifJobId != null) {
            pendingNotifClick = initialNotifJobId to initialNotifType
        }

        setContent {
            val viewModel: HomeaseViewModel = viewModel()
            val currentDestination by viewModel.currentDestination.collectAsStateWithLifecycle()
            val language by viewModel.language.collectAsStateWithLifecycle()
            val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
            val isSignInMode by viewModel.isSignInMode.collectAsStateWithLifecycle()
            val isGuestMode by viewModel.isGuestMode.collectAsStateWithLifecycle()
            val currentPhoneNumber by viewModel.currentPhoneNumber.collectAsStateWithLifecycle()
            val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
            val isSendingOtp by viewModel.isSendingOtp.collectAsStateWithLifecycle()
            val otpSendError by viewModel.otpSendError.collectAsStateWithLifecycle()
            val isVerifyingOtp by viewModel.isVerifyingOtp.collectAsStateWithLifecycle()
            val otpVerifyError by viewModel.otpVerifyError.collectAsStateWithLifecycle()
            val activeLiveRequest by viewModel.activeLiveRequest.collectAsStateWithLifecycle()
            val initialCategoryForRequest by viewModel.initialCategoryForRequest.collectAsStateWithLifecycle()
            val initialProblemDraft by viewModel.initialProblemDraft.collectAsStateWithLifecycle()
            val initialAssetDraft by viewModel.initialAssetDraft.collectAsStateWithLifecycle()
            val initialAiIntakeResult by viewModel.initialAiIntakeResult.collectAsStateWithLifecycle()
            val incomingOffers by viewModel.incomingOffers.collectAsStateWithLifecycle()
            val fullscreenPingJob by viewModel.fullscreenPingJob.collectAsStateWithLifecycle()
            val isSubmittingRequest by viewModel.isSubmittingRequest.collectAsStateWithLifecycle()
            val requestSubmissionError by viewModel.requestSubmissionError.collectAsStateWithLifecycle()
            val currentTheme by viewModel.currentTheme.collectAsStateWithLifecycle()
            val trackingJob by viewModel.trackingJob.collectAsStateWithLifecycle()
            val activeChatJob by viewModel.activeChatJob.collectAsStateWithLifecycle()

            val customerRequests by viewModel.customerRequests.collectAsStateWithLifecycle()
            val availableJobs by viewModel.availableJobs.collectAsStateWithLifecycle()
            val providerActiveJob by viewModel.providerActiveJob.collectAsStateWithLifecycle()
            val providerPastJobs by viewModel.providerPastJobs.collectAsStateWithLifecycle()
            val providerCompletedJobs by viewModel.providerCompletedJobs.collectAsStateWithLifecycle()
            val customerAwaitingRatingJob by viewModel.customerAwaitingRatingJob.collectAsStateWithLifecycle()

            val providerRegistrationLoading by viewModel.providerRegistrationLoading.collectAsStateWithLifecycle()
            val providerRegistrationError by viewModel.providerRegistrationError.collectAsStateWithLifecycle()
            val isRefreshingStatus by viewModel.isRefreshingStatus.collectAsStateWithLifecycle()
            val statusCheckMessage by viewModel.statusCheckMessage.collectAsStateWithLifecycle()
            val providerActionError by viewModel.providerActionError.collectAsStateWithLifecycle()
            val providerActionNotice by viewModel.providerActionNotice.collectAsStateWithLifecycle()
            val providerRejectionReason by viewModel.providerRejectionReason.collectAsStateWithLifecycle()
            val isProviderResubmission by viewModel.isProviderResubmission.collectAsStateWithLifecycle()
            val dispatchedEligibleProviders by viewModel.dispatchedEligibleProviders.collectAsStateWithLifecycle()
            val providerSubmittedOffers by viewModel.providerSubmittedOffers.collectAsStateWithLifecycle()
            val providerJobWonConfirmation by viewModel.providerJobWonConfirmation.collectAsStateWithLifecycle()
            val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
            val inAppMessageNotification by viewModel.inAppMessageNotification.collectAsStateWithLifecycle()
            val sessionExpiredMessage by viewModel.sessionExpiredMessage.collectAsStateWithLifecycle()
            val isConciergeOpen by viewModel.isConciergeOpen.collectAsStateWithLifecycle()
            val conciergeMessages by viewModel.conciergeMessages.collectAsStateWithLifecycle()
            val conciergeDraft by viewModel.conciergeDraft.collectAsStateWithLifecycle()
            val conciergePendingConfirmation by viewModel.conciergePendingConfirmation.collectAsStateWithLifecycle()
            val conciergeStreamingText by viewModel.conciergeStreamingText.collectAsStateWithLifecycle()
            val conciergeStatusText by viewModel.conciergeStatusText.collectAsStateWithLifecycle()
            val conciergeBusy by viewModel.conciergeBusy.collectAsStateWithLifecycle()
            val conciergeConfirmBusy by viewModel.conciergeConfirmBusy.collectAsStateWithLifecycle()
            val conciergeError by viewModel.conciergeError.collectAsStateWithLifecycle()
            val conciergeActionsEnabled by viewModel.conciergeActionsEnabled.collectAsStateWithLifecycle()
            val activeSmartBookingPolicy by viewModel.activeSmartBookingPolicy.collectAsStateWithLifecycle()
            val dispatchProgress by viewModel.dispatchProgress.collectAsStateWithLifecycle()
            val offerSortStrategy by viewModel.offerSortStrategy.collectAsStateWithLifecycle()
            val serverRankedOffers by viewModel.serverRankedOffers.collectAsStateWithLifecycle()
            val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
            val voiceLanguageMode by viewModel.voiceLanguageMode.collectAsStateWithLifecycle()
            val voiceCapabilities by viewModel.voiceCapabilities.collectAsStateWithLifecycle()
            val voicePartialTranscript by viewModel.voicePartialTranscript.collectAsStateWithLifecycle()
            val voiceEditableTranscript by viewModel.voiceEditableTranscript.collectAsStateWithLifecycle()
            val voiceRmsLevel by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
            val voiceContinuousMode by viewModel.voiceContinuousMode.collectAsStateWithLifecycle()
            val voiceMuted by viewModel.voiceMuted.collectAsStateWithLifecycle()
            val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
            val voiceLatency by viewModel.voiceLatency.collectAsStateWithLifecycle()
            val geminiLiveConnected by viewModel.geminiLiveConnected.collectAsStateWithLifecycle()
            val geminiLiveState by viewModel.geminiLiveState.collectAsStateWithLifecycle()
            val geminiLiveUserTranscript by viewModel.geminiLiveUserTranscript.collectAsStateWithLifecycle()
            val geminiLiveAssistantTranscript by viewModel.geminiLiveAssistantTranscript.collectAsStateWithLifecycle()
            val geminiLiveRmsLevel by viewModel.geminiLiveRmsLevel.collectAsStateWithLifecycle()
            val geminiLiveMuted by viewModel.geminiLiveMuted.collectAsStateWithLifecycle()
            val geminiLiveError by viewModel.geminiLiveError.collectAsStateWithLifecycle()
            val geminiLiveFallbackActive by viewModel.geminiLiveFallbackActive.collectAsStateWithLifecycle()
            val conciergeLiveOffers by viewModel.conciergeLiveOffers.collectAsStateWithLifecycle()
            val conciergeLiveBookings by viewModel.conciergeLiveBookings.collectAsStateWithLifecycle()
            val conciergeRequiresAddressModal by viewModel.conciergeRequiresAddressModal.collectAsStateWithLifecycle()
            val conciergeAddressModalMode by viewModel.conciergeAddressModalMode.collectAsStateWithLifecycle()
            val isGeocodingPopupAddress by viewModel.isGeocodingPopupAddress.collectAsStateWithLifecycle()
            val providerOnboardingDraft by viewModel.providerOnboardingDraft.collectAsStateWithLifecycle()
            val providerOnboardingTurns by viewModel.providerOnboardingTurns.collectAsStateWithLifecycle()
            val providerOnboardingRequestedDocTarget by viewModel.providerOnboardingRequestedDocTarget.collectAsStateWithLifecycle()
            val providerOnboardingRequestedLocationPin by viewModel.providerOnboardingRequestedLocationPin.collectAsStateWithLifecycle()
            val isProviderCopilotOpen by viewModel.isProviderCopilotOpen.collectAsStateWithLifecycle()
            val providerCopilotMessages by viewModel.providerCopilotMessages.collectAsStateWithLifecycle()
            val providerCopilotPendingConfirmation by viewModel.providerCopilotPendingConfirmation.collectAsStateWithLifecycle()
            val providerCopilotStreamingText by viewModel.providerCopilotStreamingText.collectAsStateWithLifecycle()
            val providerCopilotStatusText by viewModel.providerCopilotStatusText.collectAsStateWithLifecycle()
            val providerCopilotBusy by viewModel.providerCopilotBusy.collectAsStateWithLifecycle()
            val providerCopilotConfirmBusy by viewModel.providerCopilotConfirmBusy.collectAsStateWithLifecycle()
            val providerCopilotError by viewModel.providerCopilotError.collectAsStateWithLifecycle()
            val providerCopilotActionsEnabled by viewModel.providerCopilotActionsEnabled.collectAsStateWithLifecycle()
            val providerDashboardSummary by viewModel.providerDashboardSummary.collectAsStateWithLifecycle()
            val providerRankedOpportunities by viewModel.providerRankedOpportunities.collectAsStateWithLifecycle()
            val providerOpportunityFilter by viewModel.providerOpportunityFilter.collectAsStateWithLifecycle()

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.onAppBackgroundedForVoice()
                        Lifecycle.Event.ON_RESUME -> viewModel.onAppForegroundedForVoice()
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Handle cold-start and singleTop onNewIntent notification clicks once ViewModel is ready
            LaunchedEffect(pendingNotifClick) {
                val click = pendingNotifClick
                if (click != null) {
                    viewModel.handleNotificationClick(click.first, click.second)
                    pendingNotifClick = null
                }
            }

            HomEaseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // System back button handling
                    BackHandler(enabled = currentDestination != AppNavDestination.SPLASH &&
                            !(currentDestination == AppNavDestination.CUSTOMER_HOME && !isGuestMode) &&
                            currentDestination != AppNavDestination.PROVIDER_HOME) {
                        viewModel.navigateBack()
                    }

                    when (currentDestination) {
                        AppNavDestination.SPLASH -> {
                            SplashScreen(
                                language = language,
                                onTimeout = { viewModel.onSplashFinished() }
                            )
                        }

                        AppNavDestination.LANGUAGE_SELECT -> {
                            LanguageSelectScreen(
                                currentLanguage = language,
                                onLanguageSelected = { lang -> viewModel.onLanguageSelected(lang) },
                                onSkip = { viewModel.onSkipLanguage() }
                            )
                        }

                        AppNavDestination.ROLE_SELECT -> {
                            RoleSelectionScreen(
                                language = language,
                                onRoleSelected = { role -> viewModel.selectRole(role) }
                            )
                        }

                        AppNavDestination.AUTH_CHOICE -> {
                            AuthChoiceScreen(
                                role = activeRole,
                                language = language,
                                onCreateAccount = { viewModel.startCreateAccount() },
                                onSignIn = { viewModel.startSignIn() },
                                onBrowseAsGuest = { viewModel.enterGuestBrowsing() }
                            )
                        }

                        AppNavDestination.PHONE_ENTRY -> {
                            PhoneEntryScreen(
                                role = activeRole,
                                isSignIn = isSignInMode,
                                language = language,
                                isLoading = isSendingOtp || isVerifyingOtp,
                                errorMessage = otpSendError,
                                onBack = { viewModel.navigateBack() },
                                onSendCode = { phone -> viewModel.onSendCode(phone, this@MainActivity) }
                            )
                        }

                        AppNavDestination.OTP_VERIFICATION -> {
                            OtpVerificationScreen(
                                phoneNumber = currentPhoneNumber,
                                language = language,
                                isLoading = isVerifyingOtp,
                                errorMessage = otpVerifyError,
                                onBack = { viewModel.navigateBack() },
                                onResend = { viewModel.resendOtpCode(this@MainActivity) },
                                onVerified = { code -> viewModel.onOtpVerified(code) }
                            )
                        }

                        AppNavDestination.CUSTOMER_REGISTRATION -> {
                            CustomerRegistrationScreen(
                                phoneNumber = currentPhoneNumber,
                                language = language,
                                onComplete = { user -> viewModel.completeCustomerRegistration(user) }
                            )
                        }

                        AppNavDestination.PROVIDER_REGISTRATION -> {
                            ProviderRegistrationScreen(
                                phoneNumber = currentPhoneNumber,
                                language = language,
                                isSubmitting = providerRegistrationLoading,
                                registrationError = providerRegistrationError,
                                existingApplication = if (isProviderResubmission) currentUser else null,
                                rejectionReason = providerRejectionReason,
                                isResubmission = isProviderResubmission,
                                voiceConnected = geminiLiveConnected,
                                voiceState = geminiLiveState,
                                voiceMuted = geminiLiveMuted,
                                voiceUserTranscript = geminiLiveUserTranscript,
                                voiceAssistantTranscript = geminiLiveAssistantTranscript,
                                voiceError = geminiLiveError,
                                onboardingDraft = providerOnboardingDraft,
                                onboardingTurns = providerOnboardingTurns,
                                requestedDocumentTarget = providerOnboardingRequestedDocTarget,
                                requestedLocationPin = providerOnboardingRequestedLocationPin,
                                onStartVoiceOnboarding = { seed -> viewModel.startProviderOnboardingVoiceSession(seed) },
                                onStopVoiceOnboarding = { viewModel.stopProviderOnboardingVoice() },
                                onToggleVoiceMute = { viewModel.toggleProviderOnboardingVoiceMute() },
                                onSendVoiceTextTurn = { txt -> viewModel.sendProviderOnboardingTextTurn(txt) },
                                onSyncOnboardingDraft = { draftObj, patchJson -> viewModel.syncProviderOnboardingDraftState(draftObj, patchJson) },
                                onClearVoiceTriggers = { viewModel.clearProviderOnboardingTriggers() },
                                onSubmit = { user, onSuccess ->
                                    viewModel.completeProviderRegistration(user, onSuccess)
                                },
                                onGoToDashboard = { viewModel.proceedToProviderDashboard() },
                                onClearError = { viewModel.clearProviderRegistrationError() }
                            )
                        }

                        AppNavDestination.CUSTOMER_HOME -> {
                            val user = currentUser ?: com.example.data.db.UserEntity(
                                phone = currentPhoneNumber.ifBlank { "" },
                                role = "CUSTOMER",
                                name = "Customer",
                                cityArea = ""
                            )
                            CustomerHomeScreen(
                                user = user,
                                activeRequests = customerRequests,
                                awaitingRatingJob = customerAwaitingRatingJob,
                                language = language,
                                isGuestMode = isGuestMode,
                                onToggleRole = { viewModel.toggleRole() },
                                onToggleLanguage = { viewModel.toggleLanguage() },
                                onStartNewRequest = { catId -> viewModel.startNewRequestFlow(catId) },
                                onStartNewRequestWithContext = { catId, problem, asset, aiResult ->
                                    viewModel.startNewRequestFlow(catId, problem, asset, aiResult)
                                },
                                onDetectCategory = { desc, clarif -> viewModel.detectCategory(desc, clarif) },
                                onOpenRequestDetails = { reqId ->
                                    val target = customerRequests.firstOrNull { it.id == reqId }
                                    if (target != null && target.status.uppercase() in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
                                        viewModel.openLiveTracking(target)
                                    } else {
                                        viewModel.openRequestDetails(reqId)
                                    }
                                },
                                onOpenLiveTracking = { job -> viewModel.openLiveTracking(job) },
                                onApproveQuote = { job -> viewModel.approveCustomerJobQuote(job) },
                                onOpenChat = { job -> viewModel.openJobChat(job) },
                                onStartCall = { job -> viewModel.startVoiceCall(job) },
                                onCancelJob = { job, reason -> viewModel.cancelJobByCustomer(job, reason) },
                                onLinkAsset = { job, assetName -> viewModel.updateJobAssetName(job, assetName) },
                                onSubmitRating = { jobId, rating, comment -> viewModel.submitCustomerRating(jobId, rating, comment) },
                                onReportIssue = { jobId, category, description -> viewModel.reportCustomerIssue(jobId, category, description) },
                                onAutoCompleteJob = { jobId -> viewModel.autoCompleteJobWithoutRating(jobId) },
                                onUpdateProfile = { name, cityArea, savedAddresses -> viewModel.updateCustomerProfile(name, cityArea, savedAddresses) },
                                onOpenLiquidGlassShowcase = { viewModel.openLiquidGlassShowcase() },
                                onSignInFromGuest = { viewModel.startSignIn() },
                                onLogout = { viewModel.logout() },
                                onDeleteAccount = { cb -> viewModel.deleteAccount(cb) },
                                onOpenConcierge = { prompt -> viewModel.openConcierge(prompt) },
                                onOpenVoiceConcierge = { viewModel.openConcierge(startListeningImmediately = true) },
                                conciergeHasHistory = conciergeMessages.isNotEmpty()
                            )
                        }

                        AppNavDestination.PROVIDER_HOME -> {
                            val provider = currentUser ?: com.example.data.db.UserEntity(
                                phone = currentPhoneNumber.ifBlank { "" },
                                role = "PROVIDER",
                                name = "Service Provider",
                                cityArea = "",
                                isOnline = true
                            )
                            ProviderHomeScreen(
                                provider = provider,
                                incomingJobs = availableJobs,
                                activeJob = providerActiveJob,
                                pastJobs = providerPastJobs,
                                completedJobs = providerCompletedJobs,
                                language = language,
                                isRefreshingStatus = isRefreshingStatus,
                                statusCheckMessage = statusCheckMessage,
                                providerActionError = providerActionError,
                                onClearProviderActionError = { viewModel.clearProviderActionError() },
                                providerActionNotice = providerActionNotice,
                                onClearProviderActionNotice = { viewModel.clearProviderActionNotice() },
                                rejectionReason = providerRejectionReason,
                                submittedOffersByJobId = providerSubmittedOffers,
                                onEditRejectedApplication = { viewModel.openEditRejectedProviderApplication() },
                                onWithdrawOffer = { offer -> viewModel.withdrawProviderOffer(offer) },
                                onAcceptHomeaseCounteroffer = { offer -> viewModel.respondToHomeaseCounteroffer(offer, "accept") },
                                onDeclineHomeaseCounteroffer = { offer -> viewModel.respondToHomeaseCounteroffer(offer, "decline") },
                                onReviseHomeaseCounteroffer = { _, offer, price, note ->
                                    viewModel.respondToHomeaseCounteroffer(offer, "revise", revisedPriceRs = price, note = note)
                                },
                                onToggleRole = { viewModel.toggleRole() },
                                onToggleLanguage = { viewModel.toggleLanguage() },
                                onToggleOnline = { online -> viewModel.toggleProviderOnline(online) },
                                onCheckVerificationStatus = { viewModel.refreshProviderStatus() },
                                onClearStatusMessage = { viewModel.clearStatusCheckMessage() },
                                jobWonConfirmation = providerJobWonConfirmation,
                                onDismissJobWonConfirmation = { viewModel.clearProviderJobWonConfirmation() },
                                onAcceptJob = { job -> viewModel.acceptJobAsProvider(job) },
                                onRejectJob = { job -> viewModel.rejectJobAsProvider(job) },
                                onCounterJob = { job, counterPrice, note -> viewModel.counterJobAsProvider(job, counterPrice, note) },
                                onStartTrip = { job -> viewModel.startProviderJobTrip(job) },
                                onArrived = { job -> viewModel.markProviderJobArrived(job) },
                                onStartWork = { job -> viewModel.startProviderJobWork(job) },
                                onSubmitQuote = { job, price -> viewModel.submitProviderJobQuote(job, price) },
                                onCompleteActiveJob = { jobId -> viewModel.completeActiveJob(jobId) },
                                onOpenChat = { job -> viewModel.openJobChat(job) },
                                onStartCall = { job -> viewModel.startVoiceCall(job) },
                                onUpdateProfile = { name, cityArea, categoriesCsv, exp, radiusKm, bio, shopName, payoutMethod, payoutAccountNumber ->
                                    viewModel.updateProviderProfile(name, cityArea, categoriesCsv, exp, radiusKm, bio, shopName, payoutMethod, payoutAccountNumber)
                                },
                                onCancelJob = { job, reason -> viewModel.cancelJobByProvider(job, reason) },
                                onOpenLiquidGlassShowcase = { viewModel.openLiquidGlassShowcase() },
                                onLogout = { viewModel.logout() },
                                onDeleteAccount = { cb -> viewModel.deleteAccount(cb) },
                                dashboardSummary = providerDashboardSummary,
                                rankedOpportunities = providerRankedOpportunities,
                                selectedOpportunityFilter = providerOpportunityFilter,
                                onSelectOpportunityFilter = { filter -> viewModel.setProviderOpportunityFilter(filter) },
                                onOpenProviderCopilot = { prompt, listen -> viewModel.openProviderCopilot(prompt, listen) }
                            )
                        }

                        AppNavDestination.CUSTOMER_REQUEST_FLOW -> {
                            val user = currentUser
                            CustomerRequestFlowScreen(
                                initialCategoryId = initialCategoryForRequest,
                                customerPhone = user?.phone ?: currentPhoneNumber,
                                customerName = user?.name ?: "Customer",
                                savedAddress = user?.homeAddress ?: "",
                                cityArea = user?.cityArea ?: "",
                                initialLat = user?.lat,
                                initialLng = user?.lng,
                                language = language,
                                activeLiveRequest = activeLiveRequest,
                                incomingOffers = incomingOffers,
                                dispatchedEligibleProviders = dispatchedEligibleProviders,
                                offerSortStrategy = offerSortStrategy,
                                serverRankedOffers = serverRankedOffers,
                                dispatchProgress = dispatchProgress,
                                activeSmartPolicy = activeSmartBookingPolicy,
                                isSubmitting = isSubmittingRequest,
                                submissionError = requestSubmissionError,
                                initialProblemDraft = initialProblemDraft,
                                initialAssetDraft = initialAssetDraft,
                                initialAiIntakeResult = initialAiIntakeResult,
                                customerHistory = customerRequests,
                                onDismissError = { viewModel.clearRequestSubmissionError() },
                                onBack = { viewModel.navigateBack() },
                                onSubmitRequest = { req -> viewModel.submitServiceRequest(req) },
                                onSubmitWithSmartBooking = { req, cfg -> viewModel.submitServiceRequest(req, cfg) },
                                onOfferSortStrategyChange = { strat -> viewModel.setOfferSortStrategy(strat) },
                                onStopSmartBooking = { jobId, policyId -> viewModel.stopSmartBooking(jobId, policyId) },
                                onEnableSmartBooking = { cfg -> viewModel.enableSmartBookingOnActiveJob(cfg) },
                                onSelectOffer = { offer -> viewModel.selectOfferForRequest(offer) },
                                onRejectOffer = { offer -> viewModel.rejectCustomerOffer(offer) },
                                onDoneViewingConfirmed = { viewModel.navigateToHome() },
                                onOpenLiveTracking = { job -> viewModel.openLiveTracking(job) },
                                onOpenChat = { job -> viewModel.openJobChat(job) },
                                onStartCall = { job -> viewModel.startVoiceCall(job) },
                                onCancelRequest = { job, reason -> viewModel.cancelJobByCustomer(job, reason) },
                                onDetectCategory = { desc, clarif -> viewModel.detectCategory(desc, clarif) }
                            )
                        }

                        AppNavDestination.PROVIDER_JOB_ACCEPT -> {
                            val pingJob = fullscreenPingJob ?: availableJobs.firstOrNull()
                            if (pingJob != null) {
                                ProviderJobAcceptScreen(
                                    job = pingJob,
                                    language = language,
                                    providerLat = currentUser?.lat,
                                    providerLng = currentUser?.lng,
                                    actionError = providerActionError,
                                    onDismissError = { viewModel.clearProviderActionError() },
                                    onAccept = { job -> viewModel.acceptJobAsProvider(job) },
                                    onReject = { job -> viewModel.rejectJobAsProvider(job) },
                                    onCounter = { job, price, note -> viewModel.counterJobAsProvider(job, price, note) }
                                )
                            } else {
                                viewModel.navigateToHome()
                            }
                        }

                        AppNavDestination.CUSTOMER_LIVE_TRACKING -> {
                            val job = trackingJob ?: customerRequests.firstOrNull { it.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS") }
                            if (job != null) {
                                LiveTrackingMapScreen(
                                    job = job,
                                    viewModel = viewModel,
                                    theme = currentTheme,
                                    language = language,
                                    onBack = { viewModel.navigateBack() },
                                    onOpenChat = { viewModel.openJobChat(job) },
                                    onStartCall = { viewModel.startVoiceCall(job) }
                                )
                            } else {
                                viewModel.navigateToHome()
                            }
                        }

                        AppNavDestination.JOB_CHAT -> {
                            val job = activeChatJob
                            if (job != null) {
                                JobChatScreen(
                                    job = job,
                                    viewModel = viewModel,
                                    onBack = { viewModel.navigateBack() },
                                    onStartCall = { viewModel.startVoiceCall(job) }
                                )
                            } else {
                                viewModel.navigateBack()
                            }
                        }

                        AppNavDestination.IN_CALL -> {
                            InCallScreen(
                                viewModel = viewModel,
                                onMinimize = { viewModel.closeCallScreen() },
                                onCallClosed = { viewModel.closeCallScreen() }
                            )
                        }

                        AppNavDestination.LIQUID_GLASS_SHOWCASE -> {
                            LiquidGlassShowcaseScreen(
                                onBack = { viewModel.navigateBack() }
                            )
                        }
                    }

                    incomingCall?.let { callInfo ->
                        val context = LocalContext.current
                        DisposableEffect(callInfo.callSessionId) {
                            var ringtone: android.media.Ringtone? = null
                            try {
                                val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
                                    ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                                ringtone = android.media.RingtoneManager.getRingtone(context, uri)
                                ringtone?.play()
                            } catch (_: Exception) {}
                            onDispose {
                                try {
                                    ringtone?.stop()
                                } catch (_: Exception) {}
                            }
                        }

                        IncomingCallDialog(
                            callInfo = callInfo,
                            language = language,
                            onAccept = { viewModel.acceptIncomingCall(callInfo) },
                            onDecline = { viewModel.declineIncomingCall(callInfo) }
                        )
                    }

                    inAppMessageNotification?.let { notif ->
                        com.example.ui.components.InAppMessageBanner(
                            notification = notif,
                            language = language,
                            onOpenChat = {
                                viewModel.openChatForJobId(notif.jobId)
                            },
                            onDismiss = {
                                viewModel.dismissInAppMessageNotification()
                            }
                        )
                    }

                    if (isConciergeOpen) {
                        val effectiveVoiceState = if (geminiLiveConnected || geminiLiveState != com.example.voice.VoiceInteractionState.IDLE) {
                            geminiLiveState
                        } else {
                            voiceState
                        }
                        val effectiveRms = if (geminiLiveConnected) geminiLiveRmsLevel else voiceRmsLevel
                        val effectivePartial = geminiLiveUserTranscript.ifBlank { voicePartialTranscript }
                        val effectiveMuted = if (geminiLiveConnected) geminiLiveMuted else voiceMuted
                        val effectiveVoiceErr = geminiLiveError ?: voiceError
                        com.example.ui.components.ConciergeSheet(
                            language = language,
                            messages = conciergeMessages,
                            activeDraft = conciergeDraft,
                            pendingConfirmation = conciergePendingConfirmation,
                            activeSmartPolicy = activeSmartBookingPolicy,
                            streamingText = conciergeStreamingText,
                            statusText = conciergeStatusText,
                            isBusy = conciergeBusy,
                            isConfirming = conciergeConfirmBusy,
                            actionsEnabled = conciergeActionsEnabled,
                            errorText = conciergeError,
                            voiceState = effectiveVoiceState,
                            voiceLanguageMode = voiceLanguageMode,
                            voiceCapabilities = voiceCapabilities,
                            voicePartialTranscript = effectivePartial,
                            voiceEditableTranscript = voiceEditableTranscript,
                            voiceRmsLevel = effectiveRms,
                            voiceContinuousMode = voiceContinuousMode,
                            voiceMuted = effectiveMuted,
                            voiceError = effectiveVoiceErr,
                            voiceLatency = voiceLatency,
                            liveSessionConnected = geminiLiveConnected,
                            liveAssistantTranscript = geminiLiveAssistantTranscript,
                            liveOffers = conciergeLiveOffers,
                            liveBookings = conciergeLiveBookings,
                            liveFallbackActive = geminiLiveFallbackActive,
                            requiresAddressModal = conciergeRequiresAddressModal,
                            addressModalMode = conciergeAddressModalMode,
                            isGeocodingPopupAddress = isGeocodingPopupAddress,
                            savedAddresses = currentUser?.savedAddressesCsv?.split("|")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty(),
                            defaultCityArea = conciergeDraft?.cityArea ?: currentUser?.cityArea.orEmpty(),
                            defaultFullAddress = conciergeDraft?.fullAddress ?: currentUser?.savedAddressesCsv?.split("|")?.firstOrNull { it.isNotBlank() } ?: currentUser?.homeAddress.orEmpty(),
                            defaultLat = conciergeDraft?.lat ?: currentUser?.lat,
                            defaultLng = conciergeDraft?.lng ?: currentUser?.lng,
                            onRequestAddressModal = { viewModel.openConciergeAddressModal() },
                            onDismissAddressModal = { viewModel.dismissConciergeAddressModal() },
                            onConfirmExistingAddress = { viewModel.confirmCurrentConciergeLocation() },
                            onSavePopupAddress = { area, addr, lat, lng, saveDef -> viewModel.saveConciergePopupAddress(area, addr, lat, lng, saveDef) },
                            onStartVoiceListening = { autoSend -> viewModel.onStartVoiceListening(autoSend) },
                            onStopVoiceListening = { viewModel.onStopVoiceListening() },
                            onVoiceLanguageSelected = { mode -> viewModel.onVoiceLanguageSelected(mode) },
                            onToggleVoiceContinuous = { viewModel.onToggleVoiceContinuous() },
                            onToggleVoiceMute = { viewModel.onToggleVoiceMute() },
                            onInterruptVoicePlayback = { viewModel.onInterruptVoicePlayback() },
                            onUpdateVoiceTranscript = { txt -> viewModel.onUpdateVoiceTranscript(txt) },
                            onSubmitVoiceTranscript = { viewModel.onSubmitVoiceTranscript() },
                            onNavigateFromHint = { hint -> viewModel.navigateFromConciergeHint(hint) },
                            onSendMessage = { text -> viewModel.sendConciergeMessage(text) },
                            onConfirmAction = { card -> viewModel.confirmConciergeAction(card) },
                            onStopSmartBooking = { jobId, policyId -> viewModel.stopSmartBooking(jobId, policyId) },
                            onOpenDraftInVisitPlan = { draft -> viewModel.openConciergeDraftInVisitPlan(draft) },
                            onResetConversation = { viewModel.resetConciergeConversation() },
                            onFallbackManualBooking = {
                                viewModel.closeConcierge()
                                viewModel.startNewRequestFlow(conciergeDraft?.categoryId)
                            },
                            onClose = { viewModel.closeConcierge() }
                        )
                    }

                    if (isProviderCopilotOpen) {
                        val provStatus = providerDashboardSummary?.verificationStatus ?: currentUser?.status ?: "pending"
                        val provApproved = (providerDashboardSummary?.isApproved == true) ||
                            (currentUser?.status?.uppercase() in setOf("APPROVED", "ACTIVE"))
                        com.example.ui.components.ProviderCopilotSheet(
                            language = language,
                            isApproved = provApproved,
                            verificationStatus = provStatus,
                            messages = providerCopilotMessages,
                            streamingText = providerCopilotStreamingText,
                            statusText = providerCopilotStatusText,
                            pendingConfirmation = providerCopilotPendingConfirmation,
                            isBusy = providerCopilotBusy,
                            isConfirmBusy = providerCopilotConfirmBusy,
                            actionsEnabled = providerCopilotActionsEnabled,
                            errorMessage = providerCopilotError,
                            voiceState = voiceState,
                            voiceLanguageMode = voiceLanguageMode,
                            voiceCapabilities = voiceCapabilities,
                            voicePartialTranscript = voicePartialTranscript,
                            voiceEditableTranscript = voiceEditableTranscript,
                            voiceRmsLevel = voiceRmsLevel,
                            voiceContinuousMode = voiceContinuousMode,
                            voiceMuted = voiceMuted,
                            voiceError = voiceError,
                            voiceLatency = voiceLatency,
                            onStartVoiceListening = { autoSend -> viewModel.onStartVoiceListening(autoSend) },
                            onStopVoiceListening = { viewModel.onStopVoiceListening() },
                            onVoiceLanguageSelected = { mode -> viewModel.onVoiceLanguageSelected(mode) },
                            onToggleVoiceContinuous = { viewModel.onToggleVoiceContinuous() },
                            onToggleVoiceMute = { viewModel.onToggleVoiceMute() },
                            onInterruptVoicePlayback = { viewModel.onInterruptVoicePlayback() },
                            onUpdateVoiceTranscript = { txt -> viewModel.onUpdateVoiceTranscript(txt) },
                            onSubmitVoiceTranscript = { viewModel.onSubmitVoiceTranscript() },
                            onRefreshVoiceCapabilities = { viewModel.onRefreshVoiceCapabilities() },
                            onSendMessage = { text, fromVoice -> viewModel.sendProviderCopilotMessage(text, fromVoice) },
                            onConfirmAction = { card -> viewModel.confirmProviderCopilotAction(card) },
                            onResetConversation = { viewModel.resetProviderCopilotConversation() },
                            onClose = { viewModel.closeProviderCopilot() }
                        )
                    }

                    sessionExpiredMessage?.let { expiredMsg ->
                        val isUrdu = language == AppLanguage.URDU
                        AlertDialog(
                            onDismissRequest = { /* Require explicit re-login */ },
                            properties = DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false
                            ),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = Color.White,
                            title = {
                                Text(
                                    text = if (isUrdu) "سیشن ختم ہو گیا" else "Session Expired",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color(0xFF111827)
                                )
                            },
                            text = {
                                Text(
                                    text = if (isUrdu) {
                                        "آپ کا سیشن ختم ہو گیا ہے۔ جاری رکھنے کے لیے براہ کرم دوبارہ سائن ان کریں۔"
                                    } else {
                                        expiredMsg
                                    },
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = Color(0xFF4B5563)
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = { viewModel.confirmSessionExpiredSignIn() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFEA580C),
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(
                                        text = if (isUrdu) "دوبارہ سائن ان کریں" else "Sign In Again",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingCallDialog(
    callInfo: IncomingCallInfo,
    language: AppLanguage,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Dialog(
        onDismissRequest = onDecline,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF1E293B),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top caller avatar with pulsating ring
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size((80 * pulseScale).dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34C759).copy(alpha = 0.25f))
                    )
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0F172A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                // Caller name & role
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = callInfo.callerName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = callInfo.callerRole,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (language == AppLanguage.URDU) "آنے والی وائس کال..." else "Incoming Voice Call...",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF34C759),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Actions: Decline (Red) and Accept (Green)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Decline
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = onDecline,
                            modifier = Modifier.size(60.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "Decline",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "مسترد کریں" else "Decline",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Accept
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = onAccept,
                            modifier = Modifier.size(60.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFF34C759),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Accept",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "قبول کریں" else "Accept",
                            color = Color(0xFF34C759),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun LaunchedEffectOnce(key: Any?, block: suspend () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(key) {
        block()
    }
}
