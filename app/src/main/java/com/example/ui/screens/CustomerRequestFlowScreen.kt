package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.JobOfferEntity
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.HomeMemoryEngine
import com.example.data.model.OfferRanker
import com.example.data.model.OfferSortStrategy
import com.example.data.model.RankedOffer
import com.example.data.model.ServerRankedOfferOverride
import com.example.data.model.ServiceCatalog
import com.example.data.model.UserRole
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.CategoryDetectionResult
import com.example.data.remote.DispatchProgressSnapshot
import com.example.data.remote.SmartBookingPolicyConfig
import com.example.data.remote.SmartBookingPolicySnapshot
import com.example.ui.components.BookingModelBadge
import com.example.ui.components.CategoryVectorEmblem
import com.example.ui.components.ConciergeHorizontalProgress
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonVariant
import com.example.ui.components.GlassInput
import com.example.ui.components.HomeaseHeaderLogo
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.JobCancellationDialog
import com.example.ui.components.LocationPickerInput
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePeachSoft
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.HomEaseUiFont
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.MutedLichen
import com.example.ui.theme.homEaseFontFor
import kotlinx.coroutines.launch

/**
 * Phase 4 Concierge Editable Visit Plan & Matching Flow
 * Aligns visually with HomEase-Concierge.png ("Here's the plan." / "I'll take it from here.")
 * while preserving every authoritative server workflow, AI intake callback, and testTag.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerRequestFlowScreen(
    initialCategoryId: String?,
    customerPhone: String,
    customerName: String,
    savedAddress: String,
    cityArea: String,
    initialLat: Double? = null,
    initialLng: Double? = null,
    language: AppLanguage,
    activeLiveRequest: ServiceRequestEntity?,
    incomingOffers: List<JobOfferEntity>,
    dispatchedEligibleProviders: Int? = null,
    offerSortStrategy: OfferSortStrategy = OfferSortStrategy.BEST_OVERALL,
    serverRankedOffers: Map<String, ServerRankedOfferOverride> = emptyMap(),
    dispatchProgress: DispatchProgressSnapshot? = null,
    activeSmartPolicy: SmartBookingPolicySnapshot? = null,
    isSubmitting: Boolean = false,
    submissionError: String? = null,
    initialProblemDraft: String = "",
    initialAssetDraft: String = "",
    initialAiIntakeResult: CategoryDetectionResult? = null,
    customerHistory: List<ServiceRequestEntity> = emptyList(),
    onDismissError: () -> Unit = {},
    onBack: () -> Unit,
    onSubmitRequest: (ServiceRequestEntity) -> Unit,
    onSubmitWithSmartBooking: ((ServiceRequestEntity, SmartBookingPolicyConfig) -> Unit)? = null,
    onOfferSortStrategyChange: (OfferSortStrategy) -> Unit = {},
    onStopSmartBooking: (jobId: String, policyId: String?) -> Unit = { _, _ -> },
    onEnableSmartBooking: (SmartBookingPolicyConfig) -> Unit = {},
    onSelectOffer: (JobOfferEntity) -> Unit,
    onRejectOffer: (JobOfferEntity) -> Unit = {},
    onDoneViewingConfirmed: () -> Unit,
    onOpenLiveTracking: (ServiceRequestEntity) -> Unit = {},
    onOpenChat: (ServiceRequestEntity) -> Unit = {},
    onStartCall: (ServiceRequestEntity) -> Unit = {},
    onCancelRequest: ((ServiceRequestEntity, String) -> Unit)? = null,
    onDetectCategory: (suspend (String, String?) -> CategoryDetectionResult)? = null
) {
    if (activeLiveRequest != null) {
        if (activeLiveRequest.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
            JobConfirmedView(
                request = activeLiveRequest,
                language = language,
                onOpenLiveTracking = onOpenLiveTracking,
                onOpenChat = { onOpenChat(activeLiveRequest) },
                onStartCall = { onStartCall(activeLiveRequest) },
                onDone = onDoneViewingConfirmed
            )
        } else {
            FindingProvidersView(
                request = activeLiveRequest,
                offers = incomingOffers,
                eligibleProvidersCount = dispatchedEligibleProviders,
                offerSortStrategy = offerSortStrategy,
                serverRankedOffers = serverRankedOffers,
                dispatchProgress = dispatchProgress,
                activeSmartPolicy = activeSmartPolicy,
                language = language,
                submissionError = submissionError,
                onDismissError = onDismissError,
                onBack = onBack,
                onSortStrategySelected = onOfferSortStrategyChange,
                onStopSmartBooking = onStopSmartBooking,
                onEnableSmartBooking = onEnableSmartBooking,
                onSelectOffer = onSelectOffer,
                onRejectOffer = onRejectOffer,
                onCancelRequest = { reason -> onCancelRequest?.invoke(activeLiveRequest, reason) }
            )
        }
        return
    }

    val isUrdu = language == AppLanguage.URDU
    val uiFont = homEaseFontFor(language)
    val displayFont = homEaseFontFor(language, display = true)

    val defaultDetector = remember { CategoryDetectionRemoteService() }
    val detectCategoryAction: suspend (String, String?) -> CategoryDetectionResult =
        onDetectCategory ?: { desc, clarif -> defaultDetector.detectCategory(desc, clarif) }
    val coroutineScope = rememberCoroutineScope()

    val hasHomeDraft = initialProblemDraft.isNotBlank()
    var aiProblemInput by remember { mutableStateOf(initialProblemDraft) }
    var aiClarificationInput by remember { mutableStateOf("") }
    var isAiLoading by remember { mutableStateOf(false) }
    var aiDetectionResult by remember {
        mutableStateOf(
            if (initialAiIntakeResult != null && initialAiIntakeResult.needsClarification) {
                initialAiIntakeResult
            } else null
        )
    }
    var aiErrorMessage by remember { mutableStateOf<String?>(null) }

    var selectedCatId by remember {
        mutableStateOf(
            initialCategoryId
                ?: initialAiIntakeResult?.categoryId
                ?: ServiceCatalog.categories.first().id
        )
    }
    val currentCat = ServiceCatalog.categories.firstOrNull { it.id == selectedCatId }
        ?: ServiceCatalog.categories.first()

    var selectedServiceDetail by remember {
        mutableStateOf(
            initialAiIntakeResult?.specificProblem?.takeIf { it.isNotBlank() }
                ?: initialAiIntakeResult?.serviceNote?.takeIf { it.isNotBlank() }
                ?: currentCat.popularServices.firstOrNull()
                ?: Strings.get(currentCat.nameKey, language)
        )
    }
    var problemDescription by remember { mutableStateOf(initialProblemDraft) }
    var selectedBookingType by remember {
        mutableStateOf(
            initialAiIntakeResult?.bookingType?.takeIf { it in listOf("instant", "diagnostic", "custom_quote") }
                ?: currentCat.defaultBookingType.wireValue
        )
    }

    var selectedUrgency by remember {
        mutableStateOf(initialAiIntakeResult?.aiUrgency?.uppercase() ?: "STANDARD")
    }
    val urgencyWasInferred = remember { mutableStateOf(!initialAiIntakeResult?.aiUrgency.isNullOrBlank()) }

    var requestedDateIso by remember { mutableStateOf(initialAiIntakeResult?.requestedDateIso) }
    var preferredTimeWindow by remember { mutableStateOf(initialAiIntakeResult?.preferredTimeWindow) }
    var scheduleFlexibility by remember { mutableStateOf(initialAiIntakeResult?.scheduleFlexibility) }
    var selectedSchedule by remember {
        mutableStateOf(initialAiIntakeResult?.preferredScheduleLabel.orEmpty())
    }
    val scheduleWasInferred = remember { mutableStateOf(!initialAiIntakeResult?.preferredScheduleLabel.isNullOrBlank()) }

    var hazardCategory by remember { mutableStateOf(initialAiIntakeResult?.hazardCategory ?: "none") }
    var isSafetySensitive by remember { mutableStateOf(initialAiIntakeResult?.isSafetySensitive == true) }
    var safetyNoticeText by remember { mutableStateOf(initialAiIntakeResult?.safetyNotice) }
    var assetNameInput by remember {
        mutableStateOf(initialAssetDraft.ifBlank { initialAiIntakeResult?.assetName.orEmpty() })
    }
    var dispatchMode by remember(selectedBookingType) {
        mutableStateOf(if (selectedBookingType == "instant") "fastest_available" else "compare_offers")
    }
    var smartBookingEnabledInPlan by remember { mutableStateOf(false) }
    var smartBookingAutoNegotiate by remember { mutableStateOf(false) }
    var smartBookingMinRating by remember { mutableStateOf<Double?>(4.5) }
    var smartBookingWaitMinutes by remember { mutableStateOf(30) }
    var smartBookingStrategy by remember { mutableStateOf(OfferSortStrategy.BEST_OVERALL) }

    var activeCityArea by remember { mutableStateOf(cityArea) }
    var addressInput by remember { mutableStateOf(savedAddress) }
    var requestLat by remember { mutableStateOf(initialLat) }
    var requestLng by remember { mutableStateOf(initialLng) }

    // Collapsible plan sections: keep Visit Plan concise without redundant entry boxes
    var editIssueExpanded by remember { mutableStateOf(false) }
    var editTimeExpanded by remember { mutableStateOf(false) }
    var editLocationExpanded by remember { mutableStateOf(savedAddress.isBlank()) }

    val suggestedMidpoint = (currentCat.priceMin + currentCat.priceMax) / 2
    var budgetInput by remember {
        mutableStateOf(
            (initialAiIntakeResult?.explicitBudgetRs ?: suggestedMidpoint).toString()
        )
    }

    val matchedPriorVisit = remember(customerHistory, selectedCatId, assetNameInput, problemDescription) {
        HomeMemoryEngine.findRelatedPriorService(
            history = customerHistory,
            categoryId = selectedCatId,
            assetName = assetNameInput,
            description = problemDescription.ifBlank { aiProblemInput }
        )
    }
    var includePriorContext by remember(matchedPriorVisit?.priorJobLocalId) { mutableStateOf(true) }

    LaunchedEffect(selectedCatId) {
        val cat = ServiceCatalog.categories.firstOrNull { it.id == selectedCatId }
            ?: ServiceCatalog.categories.first()
        if (initialAiIntakeResult?.explicitBudgetRs == null || initialAiIntakeResult.categoryId != selectedCatId) {
            budgetInput = ((cat.priceMin + cat.priceMax) / 2).toString()
        }
        if (initialAiIntakeResult?.categoryId != selectedCatId) {
            selectedBookingType = cat.defaultBookingType.wireValue
        }
        if (selectedServiceDetail.isBlank() || (initialCategoryId == null && initialAiIntakeResult == null)) {
            selectedServiceDetail = cat.popularServices.firstOrNull() ?: Strings.get(cat.nameKey, language)
        }
    }

    val isDiagnostic = selectedBookingType == "diagnostic"
    val inspectionFee = currentCat.defaultDiagnosticFeeRs.takeIf { it > 0 } ?: 300
    val parsedOffer = (budgetInput.toIntOrNull() ?: suggestedMidpoint).coerceIn(100, 100000)

    CompositionLocalProvider(LocalLayoutDirection provides if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Scaffold(
            topBar = {
                Column(modifier = Modifier.fillMaxWidth().background(ConciergePaper)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("request_flow_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = ConciergeInk
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = if (isUrdu) "آپ کی درخواست" else "Your request",
                            fontFamily = uiFont,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Box(modifier = Modifier.size(48.dp))
                    }
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ConciergePaper)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = ConciergeHairline, thickness = 1.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (submissionError != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MadderClayContainer)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = MadderClay, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = submissionError, color = MadderClay, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                                IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Clear, contentDescription = null, tint = MadderClay, modifier = Modifier.size(15.dp))
                                }
                            }
                        }

                        val ctaText = when {
                            isDiagnostic -> if (isUrdu) "کاریگر تلاش کریں · Rs $inspectionFee" else "Find a technician · Rs $inspectionFee"
                            else -> if (isUrdu) "تصدیق کریں · Rs $parsedOffer" else "Find a technician · Rs $parsedOffer"
                        }

                        PrimaryCtaButton(
                            text = ctaText,
                            enabled = addressInput.isNotBlank() && (isDiagnostic || budgetInput.isNotBlank()) && !isSubmitting,
                            isLoading = isSubmitting,
                            testTag = "submit_service_request_btn",
                            onClick = {
                                val effectiveBudget = if (isDiagnostic) inspectionFee else parsedOffer
                                val req = ServiceRequestEntity(
                                    customerPhone = customerPhone,
                                    customerName = customerName,
                                    categoryId = selectedCatId,
                                    categoryTitle = Strings.get(currentCat.nameKey, language),
                                    serviceTitle = selectedServiceDetail.ifBlank { Strings.get(currentCat.nameKey, language) },
                                    description = problemDescription.ifBlank { aiProblemInput }.ifBlank { selectedServiceDetail },
                                    cityArea = activeCityArea,
                                    fullAddress = addressInput,
                                    budgetRs = effectiveBudget,
                                    customerAskingPrice = effectiveBudget,
                                    status = "SEARCHING",
                                    lat = requestLat,
                                    lng = requestLng,
                                    bookingType = selectedBookingType,
                                    diagnosticFeeRs = if (isDiagnostic) inspectionFee else 0,
                                    urgencyLevel = selectedUrgency,
                                    preferredSchedule = selectedSchedule.ifBlank { if (isUrdu) "جب سہولت ہو" else "Flexible timing" },
                                    assetName = assetNameInput.trim().ifBlank { matchedPriorVisit?.assetName.orEmpty() },
                                    dispatchMode = if (smartBookingEnabledInPlan) "compare_offers" else dispatchMode,
                                    requestedDateIso = requestedDateIso,
                                    preferredTimeWindow = preferredTimeWindow,
                                    scheduleFlexibility = scheduleFlexibility,
                                    isSafetySensitive = isSafetySensitive,
                                    relatedPriorJobId = if (includePriorContext) matchedPriorVisit?.priorJobRemoteId else null,
                                    priorServiceContext = if (includePriorContext) matchedPriorVisit?.factualSummary else null,
                                    priorHistoryOptedOut = (matchedPriorVisit != null && !includePriorContext)
                                )
                                if (smartBookingEnabledInPlan && onSubmitWithSmartBooking != null) {
                                    onSubmitWithSmartBooking(
                                        req,
                                        SmartBookingPolicyConfig(
                                            enabled = true,
                                            maxPriceRs = effectiveBudget.coerceAtLeast(200),
                                            minRating = smartBookingMinRating,
                                            strategy = smartBookingStrategy.wireName,
                                            maxWaitMinutes = smartBookingWaitMinutes,
                                            preferredPriorProviderId = null,
                                            autoNegotiate = smartBookingAutoNegotiate
                                        )
                                    )
                                } else {
                                    onSubmitRequest(req)
                                }
                            }
                        )
                    }
                }
            },
            containerColor = ConciergePaper
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Concierge Display Title (Manrope ExtraBold)
                Text(
                    text = if (isUrdu) "یہ رہا وزٹ کا منصوبہ۔" else "Here’s the plan.",
                    fontFamily = displayFont,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.ExtraBold,
                    color = ConciergeInk
                )

                // Soft Apricot Speech Bubble showing initial natural-language request from Home
                if (hasHomeDraft) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(ConciergePeachSoft)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = problemDescription.ifBlank { initialProblemDraft },
                                fontFamily = uiFont,
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp,
                                color = ConciergeInk
                            )
                        }
                    }
                }

                // Vetted hazard-specific escalation notice (only when hazard detected; non-emergency platform)
                val vettedSafetyCopy = CategoryDetectionRemoteService.getVettedHazardNotice(
                    hazardCategory = if (isSafetySensitive && hazardCategory == "none") "electrical_arcing_or_shock" else hazardCategory,
                    languageHint = if (isUrdu) "ur" else "en"
                ) ?: safetyNoticeText
                if (isSafetySensitive && !vettedSafetyCopy.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MadderClayContainer)
                            .border(1.dp, MadderClay.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                            .testTag("safety_escalation_banner"),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MadderClay, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = vettedSafetyCopy,
                            fontFamily = uiFont,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MadderClay
                        )
                    }
                }

                // HomEase Concierge Summary Line
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HomeaseHeaderLogo(markSize = 22.dp)
                    val disciplinePerson = when (selectedCatId) {
                        "plumbing" -> if (isUrdu) "پلمبر" else "a plumber"
                        "electrical" -> if (isUrdu) "الیکٹریشن" else "an electrician"
                        "ac_repair" -> if (isUrdu) "اے سی ٹیکنیشن" else "an AC technician"
                        else -> if (isUrdu) "اپلائنس ٹیکنیشن" else "an appliance technician"
                    }
                    val conciergeNote = if (isUrdu) {
                        val timeText = if (selectedSchedule.isNotBlank()) " ($selectedSchedule)" else ""
                        "ہم $disciplinePerson تلاش کریں گے$timeText۔ نیچے کسی بھی تفصیل کو تبدیل کیا جا سکتا ہے۔"
                    } else {
                        val timeText = if (selectedSchedule.isNotBlank()) " for $selectedSchedule" else ""
                        val assetHintText = if (assetNameInput.isNotBlank()) " · Asset: ${assetNameInput.trim()}." else ""
                        "I’ll coordinate $disciplinePerson$timeText. Adjust timing, dispatch mode or location below before confirming.$assetHintText"
                    }
                    Text(
                        text = conciergeNote,
                        fontFamily = uiFont,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = ConciergeInk
                    )
                }

                // Show AI problem composer ONLY when entering Visit Plan without a Home prompt
                // (avoids redundant request-entry boxes when the customer already described their issue on Home).
                if (!hasHomeDraft) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ConciergeCard,
                        border = BorderStroke(1.dp, ConciergeHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = aiProblemInput,
                                onValueChange = {
                                    aiProblemInput = it
                                    problemDescription = it
                                    aiErrorMessage = null
                                },
                                placeholder = {
                                    Text(
                                        text = Strings.get("ai_describe_hint", language),
                                        color = MutedLichen,
                                        fontSize = 14.sp
                                    )
                                },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = ConciergePaper,
                                    unfocusedContainerColor = ConciergePaper,
                                    focusedBorderColor = ConciergePine,
                                    unfocusedBorderColor = ConciergeHairline,
                                    focusedTextColor = ConciergeInk,
                                    unfocusedTextColor = ConciergeInk
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_problem_input")
                            )

                            GlassButton(
                                text = if (isAiLoading) Strings.get("ai_thinking", language) else Strings.get("ai_suggest_service_button", language),
                                variant = GlassButtonVariant.SUBTLE,
                                leadingIcon = Icons.Default.AutoAwesome,
                                isLoading = isAiLoading,
                                enabled = aiProblemInput.trim().length >= 3 && !isAiLoading,
                                height = 44.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_suggest_service_btn"),
                                onClick = {
                                    isAiLoading = true
                                    aiErrorMessage = null
                                    coroutineScope.launch {
                                        val res = detectCategoryAction(aiProblemInput, null)
                                        isAiLoading = false
                                        if (res.success || res.supported) {
                                            aiDetectionResult = res
                                        } else {
                                            aiErrorMessage = res.error ?: res.unsupportedReason
                                            aiDetectionResult = res
                                        }
                                    }
                                }
                            )

                            if (aiErrorMessage != null) {
                                Text(
                                    text = aiErrorMessage!!,
                                    fontSize = 12.5.sp,
                                    color = MadderClay
                                )
                            }

                            val suggestion = aiDetectionResult
                            if (suggestion != null && suggestion.supported && suggestion.categoryId != null) {
                                val isHighConfidence = suggestion.confidence == "high"
                                val prefixText = if (isHighConfidence) {
                                    Strings.get("ai_looks_like_prefix", language)
                                } else {
                                    Strings.get("ai_might_be_prefix", language)
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ConciergeTint)
                                        .border(1.dp, ConciergePine.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                                        .padding(14.dp)
                                        .testTag("ai_suggestion_card"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$prefixText ${suggestion.category ?: suggestion.categoryId}",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ConciergeInk,
                                            modifier = Modifier.weight(1f)
                                        )
                                        BookingModelBadge(
                                            bookingType = suggestion.bookingType ?: "diagnostic",
                                            language = language
                                        )
                                    }

                                    if (!suggestion.serviceNote.isNullOrBlank()) {
                                        Text(text = suggestion.serviceNote, fontSize = 13.sp, color = ConciergeQuiet)
                                    }

                                    if (suggestion.needsClarification && !suggestion.clarificationQuestion.isNullOrBlank()) {
                                        Text(
                                            text = suggestion.clarificationQuestion,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ConciergeInk
                                        )
                                        GlassInput(
                                            value = aiClarificationInput,
                                            onValueChange = { aiClarificationInput = it },
                                            placeholder = Strings.get("intake_clarification_hint", language),
                                            minHeight = 42.dp
                                        )
                                        GlassButton(
                                            text = Strings.get("intake_clarification_submit", language),
                                            variant = GlassButtonVariant.SURFACE,
                                            enabled = aiClarificationInput.isNotBlank() && !isAiLoading,
                                            height = 40.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = {
                                                isAiLoading = true
                                                coroutineScope.launch {
                                                    val refined = detectCategoryAction(aiProblemInput, aiClarificationInput)
                                                    aiDetectionResult = refined
                                                    val merged = "$aiProblemInput — $aiClarificationInput"
                                                    aiProblemInput = merged
                                                    problemDescription = merged
                                                    aiClarificationInput = ""
                                                    isAiLoading = false
                                                }
                                            }
                                        )
                                    } else {
                                        Text(text = Strings.get("ai_continue_prompt", language), fontSize = 12.5.sp, color = ConciergeQuiet)
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GlassButton(
                                            text = Strings.get("ai_confirm_button", language),
                                            variant = GlassButtonVariant.PROMINENT,
                                            height = 42.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("ai_confirm_suggestion_btn"),
                                            onClick = {
                                                selectedCatId = suggestion.categoryId
                                                val note = suggestion.specificProblem ?: suggestion.serviceNote
                                                if (!note.isNullOrBlank()) {
                                                    selectedServiceDetail = note
                                                }
                                                if (!suggestion.bookingType.isNullOrBlank()) {
                                                    selectedBookingType = suggestion.bookingType
                                                }
                                                if (!suggestion.assetName.isNullOrBlank()) {
                                                    assetNameInput = suggestion.assetName
                                                }
                                                if (!suggestion.preferredScheduleLabel.isNullOrBlank()) {
                                                    selectedSchedule = suggestion.preferredScheduleLabel
                                                    requestedDateIso = suggestion.requestedDateIso
                                                    preferredTimeWindow = suggestion.preferredTimeWindow
                                                    scheduleWasInferred.value = true
                                                }
                                                if (!suggestion.aiUrgency.isNullOrBlank()) {
                                                    selectedUrgency = suggestion.aiUrgency.uppercase()
                                                    urgencyWasInferred.value = true
                                                }
                                                if (suggestion.explicitBudgetRs != null) {
                                                    budgetInput = suggestion.explicitBudgetRs.toString()
                                                }
                                                if (suggestion.isSafetySensitive) {
                                                    hazardCategory = suggestion.hazardCategory
                                                    isSafetySensitive = true
                                                    safetyNoticeText = suggestion.safetyNotice
                                                }
                                                problemDescription = aiProblemInput
                                                aiDetectionResult = null
                                            }
                                        )
                                        GlassButton(
                                            text = Strings.get("ai_choose_myself", language),
                                            variant = GlassButtonVariant.GHOST,
                                            height = 42.dp,
                                            modifier = Modifier.testTag("ai_dismiss_suggestion_btn"),
                                            onClick = { aiDetectionResult = null }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Operational Home Memory: highlight matching recurring service record for technician context
                if (matchedPriorVisit != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ConciergePineSoft)
                            .border(1.dp, ConciergePine.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                            .clickable { includePriorContext = !includePriorContext }
                            .padding(14.dp)
                            .testTag("home_memory_prior_match"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isUrdu) "گھر کی تاریخ سے ربط ملا" else "Home memory · Prior service linked",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergePine
                            )
                            Text(
                                text = matchedPriorVisit.factualSummary,
                                fontSize = 13.sp,
                                color = ConciergeInk,
                                lineHeight = 18.sp
                            )
                            Text(
                                text = if (includePriorContext) {
                                    if (isUrdu) "تکنیکی خلاصے میں شامل ہے (تبدیل کرنے کے لیے ٹیپ کریں)" else "Included in technician brief (tap to exclude)"
                                } else {
                                    if (isUrdu) "تکنیکی خلاصے میں شامل نہیں (شامل کرنے کے لیے ٹیپ کریں)" else "Not shared with technician (tap to include)"
                                },
                                fontSize = 11.5.sp,
                                color = ConciergeQuiet
                            )
                        }
                    }
                }

                // ================================================================
                // Editable Plan Rows (HomEase-Concierge.png Frame 2 Pattern)
                // ================================================================
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = ConciergeHairline)

                    // Row 1: Issue, Category & Optional Asset
                    PlanSummaryRow(
                        leading = {
                            CategoryVectorEmblem(categoryId = selectedCatId, boxSize = 44.dp, iconPadding = 8.dp)
                        },
                        title = assetNameInput.ifBlank { Strings.get(currentCat.nameKey, language) },
                        subtitle = selectedServiceDetail,
                        onClick = { editIssueExpanded = !editIssueExpanded }
                    )

                    AnimatedVisibility(visible = editIssueExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ServiceCatalog.categories.forEach { cat ->
                                    val selected = cat.id == selectedCatId
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) ConciergePine else ConciergeTint)
                                            .clickable {
                                                if (selectedCatId != cat.id) {
                                                    assetNameInput = ""
                                                    includePriorContext = false
                                                }
                                                selectedCatId = cat.id
                                                selectedBookingType = cat.defaultBookingType.wireValue
                                                dispatchMode = if (cat.defaultBookingType.wireValue == "instant") "fastest_available" else "compare_offers"
                                                selectedServiceDetail = cat.popularServices.firstOrNull()
                                                    ?: Strings.get(cat.nameKey, language)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = Strings.get(cat.nameKey, language),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else ConciergeInk
                                        )
                                    }
                                }
                            }
                            if (hasHomeDraft) {
                                GlassInput(
                                    value = problemDescription,
                                    onValueChange = {
                                        problemDescription = it
                                        aiProblemInput = it
                                    },
                                    label = if (isUrdu) "مسئلے کی تفصیل" else "Problem description",
                                    placeholder = Strings.get("ai_describe_hint", language)
                                )
                            }
                            GlassInput(
                                value = selectedServiceDetail,
                                onValueChange = { selectedServiceDetail = it },
                                label = Strings.get(currentCat.nameKey, language),
                                placeholder = Strings.get(currentCat.nameKey, language)
                            )
                            GlassInput(
                                value = assetNameInput,
                                onValueChange = { assetNameInput = it },
                                label = Strings.get("intake_asset_label", language),
                                placeholder = Strings.get("intake_asset_hint", language),
                                textFieldTestTag = "intake_asset_input"
                            )
                        }
                    }

                    HorizontalDivider(color = ConciergeHairline)

                    // Row 2: Preferred Time & Priority ("When suits you?")
                    val urgencySourceNote = if (urgencyWasInferred.value) {
                        if (isUrdu) "درخواست سے منتخب" else "Detected from message"
                    } else {
                        if (isUrdu) "تبدیل کرنے کے لیے ٹیپ کریں" else "Tap to adjust"
                    }
                    PlanSummaryRow(
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ConciergeTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(21.dp))
                            }
                        },
                        title = selectedSchedule.ifBlank {
                            if (isUrdu) "مناسب وقت منتخب کریں" else "Flexible · choose time window"
                        },
                        subtitle = "${selectedUrgency.lowercase().replaceFirstChar { it.uppercase() }} · $urgencySourceNote",
                        onClick = { editTimeExpanded = !editTimeExpanded }
                    )

                    AnimatedVisibility(visible = editTimeExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val todayKarachi = remember {
                                java.time.LocalDate.now(CategoryDetectionRemoteService.KARACHI_ZONE)
                            }
                            data class SchedulePreset(
                                val label: String,
                                val dateIso: String?,
                                val windowCode: String,
                                val flexCode: String?,
                                val urgencyCode: String? = null
                            )
                            val scheduleOptions = listOf(
                                SchedulePreset(
                                    Strings.get("schedule_asap", language),
                                    todayKarachi.toString(),
                                    "asap",
                                    "same_day",
                                    "URGENT"
                                ),
                                SchedulePreset(
                                    Strings.get("schedule_today_evening", language),
                                    todayKarachi.toString(),
                                    "evening",
                                    "same_day"
                                ),
                                SchedulePreset(
                                    Strings.get("schedule_tomorrow_morning", language),
                                    todayKarachi.plusDays(1).toString(),
                                    "morning",
                                    "same_day"
                                ),
                                SchedulePreset(
                                    Strings.get("schedule_this_week", language),
                                    null,
                                    "anytime",
                                    "flexible",
                                    "FLEXIBLE"
                                )
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                scheduleOptions.forEach { preset ->
                                    val selected = selectedSchedule == preset.label
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) ConciergePine else ConciergeTint)
                                            .clickable {
                                                selectedSchedule = preset.label
                                                requestedDateIso = preset.dateIso
                                                preferredTimeWindow = preset.windowCode
                                                scheduleFlexibility = preset.flexCode
                                                preset.urgencyCode?.let { selectedUrgency = it }
                                                scheduleWasInferred.value = false
                                                urgencyWasInferred.value = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = preset.label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else ConciergeInk
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "URGENT" to Strings.get("urgency_urgent", language),
                                    "STANDARD" to Strings.get("urgency_standard", language),
                                    "FLEXIBLE" to Strings.get("urgency_flexible", language)
                                ).forEach { (code, label) ->
                                    val selected = selectedUrgency == code
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) ConciergePine else ConciergeTint)
                                            .clickable {
                                                selectedUrgency = code
                                                urgencyWasInferred.value = false
                                                scheduleFlexibility = when (code) {
                                                    "URGENT" -> "strict"
                                                    "FLEXIBLE" -> "flexible"
                                                    else -> "same_day"
                                                }
                                                if (code == "FLEXIBLE" && requestedDateIso == todayKarachi.toString()) {
                                                    requestedDateIso = null
                                                    preferredTimeWindow = "anytime"
                                                    selectedSchedule = Strings.get("schedule_this_week", language)
                                                }
                                            }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else ConciergeInk
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = ConciergeHairline)

                    // Row 3: Visit Address ("Where should we visit?")
                    PlanSummaryRow(
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ConciergeTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(21.dp))
                            }
                        },
                        title = addressInput.ifBlank { activeCityArea }.ifBlank { Strings.get("select_area", language) },
                        subtitle = if (activeCityArea.isNotBlank()) "$activeCityArea · ${if (isUrdu) "پتہ تبدیل کریں" else "Tap to change"}" else Strings.get("required", language),
                        onClick = { editLocationExpanded = !editLocationExpanded }
                    )

                    AnimatedVisibility(visible = editLocationExpanded) {
                        Box(modifier = Modifier.padding(bottom = 14.dp)) {
                            LocationPickerInput(
                                label = Strings.get("city_area", language),
                                addressValue = addressInput,
                                cityAreaValue = activeCityArea,
                                latitude = requestLat,
                                longitude = requestLng,
                                language = language,
                                testTagPrefix = "request_location",
                                isRequired = true,
                                showGpsShortcut = true,
                                onLocationSelected = { address, city, lat, lng ->
                                    addressInput = address
                                    activeCityArea = city
                                    requestLat = lat
                                    requestLng = lng
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = ConciergeHairline)
                }

                // ================================================================
                // Booking Model Selector (Instant / Diagnostic / Custom Quote)
                // ================================================================
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isUrdu) "بکنگ کا انداز" else "Booking type",
                        fontFamily = uiFont,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("instant", if (isUrdu) "فوری" else "Instant", "Fixed-scope"),
                            Triple("diagnostic", if (isUrdu) "معائنہ" else "Diagnostic", "Inspect + Quote"),
                            Triple("custom_quote", if (isUrdu) "بولی" else "Custom Bid", "Negotiate")
                        ).forEach { (typeKey, label, sub) ->
                            val selected = selectedBookingType == typeKey
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) ConciergePineSoft else ConciergeCard,
                                border = BorderStroke(1.dp, if (selected) ConciergePine else ConciergeHairline),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("booking_type_$typeKey")
                                    .clickable {
                                        selectedBookingType = typeKey
                                        dispatchMode = if (typeKey == "instant") "fastest_available" else "compare_offers"
                                    }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) ConciergePine else ConciergeInk
                                    )
                                    Text(
                                        text = sub,
                                        fontSize = 11.sp,
                                        color = ConciergeQuiet
                                    )
                                }
                            }
                        }
                    }
                }

                // ================================================================
                // Transparent Fee / Pricing Explanation
                // ================================================================
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isDiagnostic) {
                                if (isUrdu) "معائنہ فیس" else "Inspection fee"
                            } else {
                                Strings.get("customer_offer_label", language)
                            },
                            fontFamily = uiFont,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = "Rs ${if (isDiagnostic) inspectionFee else parsedOffer}",
                            fontFamily = displayFont,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = ConciergePine
                        )
                    }

                    Text(
                        text = when (selectedBookingType) {
                            "diagnostic" -> Strings.get("booking_model_diagnostic_desc", language)
                            "instant" -> Strings.get("booking_model_instant_desc", language)
                            else -> Strings.get("booking_model_custom_desc", language)
                        },
                        fontFamily = uiFont,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = ConciergeQuiet
                    )

                    if (!isDiagnostic) {
                        GlassInput(
                            value = budgetInput,
                            onValueChange = { input -> budgetInput = input.filter { it.isDigit() } },
                            placeholder = suggestedMidpoint.toString(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textFieldTestTag = "budget_input"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(200, 500, 1000).forEach { inc ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ConciergeTint)
                                        .clickable {
                                            val cur = budgetInput.toIntOrNull() ?: suggestedMidpoint
                                            budgetInput = (cur + inc).toString()
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+ Rs $inc",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ConciergePine
                                    )
                                }
                            }
                        }
                    }

                    // Explicit Competitive Dispatch Mode Selector (Compare offers default vs Fastest available)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isUrdu) "ماہر کے انتخاب کا طریقہ" else "How should we confirm a technician?",
                        fontFamily = uiFont,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isCompare = dispatchMode == "compare_offers" && !smartBookingEnabledInPlan
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCompare) ConciergePineSoft else ConciergeCard,
                            border = BorderStroke(1.dp, if (isCompare) ConciergePine else ConciergeHairline),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dispatch_mode_compare_offers")
                                .clickable {
                                    dispatchMode = "compare_offers"
                                    smartBookingEnabledInPlan = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isUrdu) "پیشکشوں کا موازنہ" else "Compare offers",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine
                                )
                                Text(
                                    text = if (isUrdu) "قیمت، فاصلے اور درجہ بندی دیکھ کر خود منتخب کریں۔" else "Default · Review price, distance & rating first.",
                                    fontSize = 11.5.sp,
                                    color = ConciergeQuiet,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        val isFastest = dispatchMode == "fastest_available" && !smartBookingEnabledInPlan
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isFastest) ConciergePineSoft else ConciergeCard,
                            border = BorderStroke(1.dp, if (isFastest) ConciergePine else ConciergeHairline),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dispatch_mode_fastest_available")
                                .clickable {
                                    dispatchMode = "fastest_available"
                                    smartBookingEnabledInPlan = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isUrdu) "فوری دستیاب ماہر" else "Fastest available",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine
                                )
                                Text(
                                    text = if (isUrdu) "شرائط قبول کرنے والا پہلا ماہر فوراً مقرر ہوگا۔" else "Auto-assign first eligible pro at your price.",
                                    fontSize = 11.5.sp,
                                    color = ConciergeQuiet,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    // Controlled Autonomous Smart Booking Selector
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (smartBookingEnabledInPlan) ConciergePineSoft else ConciergeCard,
                        border = BorderStroke(1.dp, if (smartBookingEnabledInPlan) ConciergePine else ConciergeHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dispatch_mode_smart_booking")
                            .clickable {
                                smartBookingEnabledInPlan = !smartBookingEnabledInPlan
                                if (smartBookingEnabledInPlan) {
                                    dispatchMode = "compare_offers"
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isUrdu) "سمارٹ آٹو بکنگ (شرائط کے مطابق)" else "Smart Booking · Auto-book matching pro",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (smartBookingEnabledInPlan) (if (isUrdu) "فعال" else "ON") else (if (isUrdu) "اختیاری" else "OFF"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (smartBookingEnabledInPlan) ConciergePine else ConciergeQuiet
                                )
                            }
                            Text(
                                text = if (isUrdu) "آپ کی مقرر کردہ حد (قیمت ≤ Rs ${if (isDiagnostic) inspectionFee else parsedOffer}) کے اندر پہلی اہل پیشکش خودکار بک ہوگی۔ آپ کسی بھی وقت روک سکتے ہیں۔"
                                else "Books automatically only within your max Rs ${if (isDiagnostic) inspectionFee else parsedOffer} budget & selected filters. Stop anytime.",
                                fontSize = 11.5.sp,
                                color = ConciergeQuiet,
                                lineHeight = 16.sp
                            )
                            AnimatedVisibility(visible = smartBookingEnabledInPlan) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isUrdu) "کم از کم درجہ بندی اور انتظار:" else "Min rating & auto-expiry window:",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ConciergeInk
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(null to "Any ★", 4.0 to "4.0★+", 4.5 to "4.5★+").forEach { (rVal, rLabel) ->
                                            val sel = smartBookingMinRating == rVal
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (sel) ConciergePine else ConciergeCard)
                                                    .clickable { smartBookingMinRating = rVal }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(rLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else ConciergeInk)
                                            }
                                        }
                                        listOf(15, 30, 60).forEach { wMin ->
                                            val sel = smartBookingWaitMinutes == wMin
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (sel) ConciergePine else ConciergeCard)
                                                    .clickable { smartBookingWaitMinutes = wMin }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("${wMin}m", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else ConciergeInk)
                                            }
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OfferSortStrategy.entries.forEach { strat ->
                                            val sel = smartBookingStrategy == strat
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (sel) ConciergePine else ConciergeCard)
                                                    .clickable { smartBookingStrategy = strat }
                                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = if (isUrdu) strat.labelUr else strat.labelEn,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (sel) Color.White else ConciergeInk
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        onClick = { smartBookingAutoNegotiate = !smartBookingAutoNegotiate },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (smartBookingAutoNegotiate) ConciergePine else ConciergeCard,
                                        border = BorderStroke(1.dp, if (smartBookingAutoNegotiate) ConciergePine else ConciergeHairline),
                                        modifier = Modifier.testTag("smart_booking_auto_negotiate_toggle")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (smartBookingAutoNegotiate) Color.White else ConciergePine,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isUrdu) {
                                                    "زیادہ پیشکشوں پر Rs ${if (isDiagnostic) inspectionFee else parsedOffer} تک خودکار کاؤنٹر آفر کریں"
                                                } else {
                                                    "Auto-negotiate counteroffers up to Rs ${if (isDiagnostic) inspectionFee else parsedOffer}"
                                                },
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (smartBookingAutoNegotiate) Color.White else ConciergeInk
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PlanSummaryRow(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = HomEaseUiFont,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = ConciergeInk
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontFamily = HomEaseUiFont,
                    fontSize = 13.sp,
                    color = ConciergeQuiet
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = ConciergeQuiet
        )
    }
}

/**
 * Phase 4 Frame 3 — "I'll take it from here."
 * Authoritative live matching progress (no timer simulation).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FindingProvidersView(
    request: ServiceRequestEntity,
    offers: List<JobOfferEntity>,
    eligibleProvidersCount: Int? = null,
    offerSortStrategy: OfferSortStrategy = OfferSortStrategy.BEST_OVERALL,
    serverRankedOffers: Map<String, ServerRankedOfferOverride> = emptyMap(),
    dispatchProgress: DispatchProgressSnapshot? = null,
    activeSmartPolicy: SmartBookingPolicySnapshot? = null,
    language: AppLanguage,
    submissionError: String? = null,
    onDismissError: () -> Unit = {},
    onBack: () -> Unit,
    onSortStrategySelected: (OfferSortStrategy) -> Unit = {},
    onStopSmartBooking: (jobId: String, policyId: String?) -> Unit = { _, _ -> },
    onEnableSmartBooking: (SmartBookingPolicyConfig) -> Unit = {},
    onSelectOffer: (JobOfferEntity) -> Unit,
    onRejectOffer: (JobOfferEntity) -> Unit = {},
    onCancelRequest: ((reason: String) -> Unit)? = null
) {
    var showCancelDialog by remember { mutableStateOf(false) }
    val isUrdu = language == AppLanguage.URDU
    val displayFont = homEaseFontFor(language, display = true)
    val uiFont = homEaseFontFor(language)
    val rankedOffers = remember(offers, request.budgetRs, offerSortStrategy, serverRankedOffers) {
        OfferRanker.rankOffersWithStrategy(
            offers = offers,
            customerBudgetRs = request.budgetRs,
            strategy = offerSortStrategy,
            bookingType = request.bookingType,
            priorProviderId = null,
            serverOverrides = serverRankedOffers
        )
    }

    if (showCancelDialog) {
        JobCancellationDialog(
            role = UserRole.CUSTOMER,
            language = language,
            onDismiss = { showCancelDialog = false },
            onConfirm = { reason ->
                showCancelDialog = false
                onCancelRequest?.invoke(reason)
            }
        )
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConciergePaper)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ConciergeInk)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (isUrdu) "ماہر کی تلاش" else "Finding a technician",
                    fontFamily = uiFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = ConciergeInk
                )
                Spacer(modifier = Modifier.weight(1f))
                if (onCancelRequest != null) {
                    TextButton(onClick = { showCancelDialog = true }) {
                        Text(Strings.get("cancel", language), color = MadderClay, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Box(modifier = Modifier.size(48.dp))
                }
            }
        },
        containerColor = ConciergePaper
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("finding_providers_list")
                .padding(innerPadding)
                .padding(horizontal = 22.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!submissionError.isNullOrBlank()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MadderClayContainer)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MadderClay, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = submissionError, color = MadderClay, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismissError) {
                            Icon(Icons.Default.Clear, contentDescription = null, tint = MadderClay, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (isUrdu) "باقی کام ہم\nسنبھال لیں گے۔" else "I’ll take it\nfrom here.",
                    fontFamily = displayFont,
                    fontSize = 34.sp,
                    lineHeight = 39.sp,
                    fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.ExtraBold,
                    color = ConciergeInk
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryVectorEmblem(categoryId = request.categoryId, boxSize = 48.dp, iconPadding = 10.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = request.assetName.ifBlank { request.serviceTitle },
                            fontFamily = uiFont,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = request.serviceTitle,
                            fontFamily = uiFont,
                            fontSize = 13.5.sp,
                            color = ConciergeQuiet
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MatchingMilestoneRow(
                        iconBg = MossJadeContainer,
                        iconTint = MossJade,
                        icon = Icons.Default.Check,
                        title = Strings.get("stage_requested", language),
                        subtitle = request.preferredSchedule
                    )
                    MatchingMilestoneRow(
                        iconBg = ConciergePeachSoft,
                        iconTint = ConciergeInk,
                        icon = Icons.Default.Schedule,
                        title = if (isUrdu) "قریبی دستیابی چیک ہو رہی ہے" else "Checking availability",
                        subtitle = if (isUrdu) {
                            "${request.cityArea.ifBlank { request.fullAddress }} کے قریب ماہرین کو اطلاع بھیج دی گئی ہے"
                        } else {
                            "Looking for a technician near ${request.cityArea.ifBlank { request.fullAddress }}."
                        }
                    )
                    MatchingMilestoneRow(
                        iconBg = ConciergeTint,
                        iconTint = ConciergeQuiet,
                        icon = Icons.Default.Message,
                        title = if (request.dispatchMode.equals("fastest_available", true)) {
                            if (isUrdu) "فوری تصدیق کا موڈ فعال" else "Instant confirmation enabled"
                        } else {
                            if (isUrdu) "پیشکشوں کا موازنہ" else "Compare technician offers"
                        },
                        subtitle = if (request.dispatchMode.equals("fastest_available", true)) {
                            if (isUrdu) "جیسے ہی کوئی ماہر آپ کی شرائط قبول کرے گا وزٹ کنفرم ہو جائے گا۔" else "First eligible pro accepting your terms confirms automatically."
                        } else {
                            if (isUrdu) "تصدیق شدہ ماہرین کی پیشکشیں موصول ہوتے ہی نیچے نظر آئیں گی۔" else "You will review price, distance & ratings before confirming."
                        }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ConciergePineSoft)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    val noteText = if (request.bookingType == "diagnostic") {
                        if (isUrdu) "آپ کی طے شدہ معائنہ فیس Rs ${request.diagnosticFeeRs} ہے۔ مرمت کی قیمت پہلے آپ کی منظوری کے لیے آئے گی۔"
                        else "You’ve agreed to the Rs ${request.diagnosticFeeRs} inspection. You’ll approve any repair quote first."
                    } else {
                        Strings.get("searching_real_msg", language)
                    }
                    Text(
                        text = noteText,
                        fontFamily = uiFont,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = ConciergeInk
                    )
                }
            }

            if (activeSmartPolicy != null && activeSmartPolicy.jobId == request.remoteId) {
                item {
                    val isActive = activeSmartPolicy.status.equals("active", true)
                    val negStage = dispatchProgress?.negotiationStage ?: "searching"
                    val stageTitle = when (negStage) {
                        "counteroffer_submitted" -> if (isUrdu) "کاؤنٹر آفر بھیج دی گئی" else "Counteroffer submitted"
                        "negotiating" -> if (isUrdu) "ہوم ایز پیشکش پر بات چیت کر رہا ہے" else "HomEase is negotiating an offer"
                        "secured_within_budget" -> if (isUrdu) "بجٹ کے اندر ماہر مقرر ہو گیا" else "Technician secured within budget"
                        "booking_confirmed_tracking" -> if (isUrdu) "بکنگ کنفرم اور لائیو ٹریکنگ دستیاب ہے" else "Booking confirmed and live tracking available"
                        else -> when (activeSmartPolicy.status.lowercase()) {
                            "active" -> if (isUrdu) "مناسب ماہرین کی تلاش جاری ہے" else "Searching for suitable technicians"
                            "executed" -> if (isUrdu) "بجٹ کے اندر ماہر مقرر ہو گیا" else "Technician secured within budget"
                            "expired" -> if (isUrdu) "سمارٹ بکنگ کا وقت ختم ہو گیا" else "Smart Booking expired"
                            else -> if (isUrdu) "سمارٹ بکنگ بند ہے" else "Smart Booking stopped"
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isActive) ConciergePineSoft else ConciergeTint)
                            .border(1.dp, if (isActive) ConciergePine else ConciergeHairline, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                            .testTag("smart_booking_status_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(stageTitle, fontFamily = uiFont, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ConciergePine)
                                val minTxt = activeSmartPolicy.minRating?.let { " · ≥ ${it}★" } ?: ""
                                val negTxt = if (activeSmartPolicy.autoNegotiate) {
                                    if (isUrdu) " · خودکار مذاکرات آن" else " · Auto-negotiate ON"
                                } else ""
                                Text(
                                    text = "Max Rs ${activeSmartPolicy.maxPriceRs}$minTxt · ${activeSmartPolicy.strategy.replace('_', ' ')}$negTxt",
                                    fontFamily = uiFont,
                                    fontSize = 12.sp,
                                    color = ConciergeQuiet
                                )
                                activeSmartPolicy.statusReason?.let { reason ->
                                    Text(reason, fontFamily = uiFont, fontSize = 11.5.sp, color = ConciergeInk)
                                }
                            }
                            if (isActive) {
                                OutlinedButton(
                                    onClick = { onStopSmartBooking(activeSmartPolicy.jobId, activeSmartPolicy.id) },
                                    border = BorderStroke(1.dp, MadderClay),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("stop_smart_booking_btn")
                                ) {
                                    Text(
                                        text = if (isUrdu) "روکیں" else "Stop",
                                        color = MadderClay,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        val events = dispatchProgress?.negotiationEvents.orEmpty()
                        if (events.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ConciergeCard)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isUrdu) "مذاکرات کی سرگزشت" else "NEGOTIATION HISTORY",
                                    fontFamily = uiFont,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergeQuiet
                                )
                                events.takeLast(6).forEach { ev ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 5.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (ev.eventType == "counteroffer_sent" || ev.eventType == "assigned_within_budget") ConciergePine else ConciergeQuiet)
                                        )
                                        Text(
                                            text = ev.summary,
                                            fontFamily = uiFont,
                                            fontSize = 11.5.sp,
                                            color = ConciergeInk,
                                            lineHeight = 16.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (!request.remoteId.isNullOrBlank() && request.dispatchMode != "fastest_available") {
                item {
                    var inlineAutoNegotiate by remember { mutableStateOf(true) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ConciergeTint)
                            .border(1.dp, ConciergeHairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (isUrdu) "خودکار سمارٹ بکنگ فعال کریں؟" else "Enable Smart Booking?",
                                    fontFamily = uiFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergeInk
                                )
                                Text(
                                    text = if (isUrdu) "Rs ${request.budgetRs} تک بہترین اہل پیشکش فوری بک کریں" else "Auto-confirm best pro ≤ Rs ${request.budgetRs}",
                                    fontFamily = uiFont,
                                    fontSize = 11.5.sp,
                                    color = ConciergeQuiet
                                )
                            }
                            TextButton(
                                onClick = {
                                    onEnableSmartBooking(
                                        SmartBookingPolicyConfig(
                                            enabled = true,
                                            maxPriceRs = request.budgetRs.coerceAtLeast(200),
                                            minRating = 4.5,
                                            strategy = offerSortStrategy.wireName,
                                            maxWaitMinutes = 30,
                                            autoNegotiate = inlineAutoNegotiate
                                        )
                                    )
                                }
                            ) {
                                Text(if (isUrdu) "فعال کریں" else "Activate", fontWeight = FontWeight.Bold, color = ConciergePine, fontSize = 12.5.sp)
                            }
                        }
                        Surface(
                            onClick = { inlineAutoNegotiate = !inlineAutoNegotiate },
                            shape = RoundedCornerShape(9.dp),
                            color = if (inlineAutoNegotiate) ConciergePineSoft else ConciergeCard,
                            border = BorderStroke(1.dp, if (inlineAutoNegotiate) ConciergePine else ConciergeHairline)
                        ) {
                            Text(
                                text = if (inlineAutoNegotiate) {
                                    if (isUrdu) "✓ خودکار کاؤنٹر آفر شامل (Rs ${request.budgetRs} تک)" else "✓ Auto-negotiate counteroffers at Rs ${request.budgetRs}"
                                } else {
                                    if (isUrdu) "خودکار کاؤنٹر آفر فعال کریں" else "+ Include auto-counteroffers up to Rs ${request.budgetRs}"
                                },
                                fontFamily = uiFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (inlineAutoNegotiate) ConciergePine else ConciergeQuiet,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (dispatchProgress != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ConciergeTint)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isUrdu) {
                                "مرحلہ ${dispatchProgress.currentStage} (${dispatchProgress.stageRadiusKm.toInt()} km) · ${dispatchProgress.eligibleOnlineCount} ماہرین دستیاب"
                            } else {
                                "Dispatch stage ${dispatchProgress.currentStage} (${dispatchProgress.stageRadiusKm.toInt()} km radius) · ${dispatchProgress.eligibleOnlineCount} eligible nearby"
                            },
                            fontFamily = uiFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ConciergeQuiet
                        )
                    }
                }
            }

            if (rankedOffers.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isUrdu) "موصول شدہ پیشکشیں (${rankedOffers.size})" else "Compare Offers (${rankedOffers.size})",
                            fontFamily = uiFont,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OfferSortStrategy.entries.forEach { strat ->
                                val selected = offerSortStrategy == strat
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) ConciergePine else ConciergeTint)
                                        .border(1.dp, if (selected) ConciergePine else ConciergeHairline, RoundedCornerShape(10.dp))
                                        .clickable { onSortStrategySelected(strat) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("offer_sort_${strat.wireName}")
                                ) {
                                    Text(
                                        text = if (isUrdu) strat.labelUr else strat.labelEn,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color.White else ConciergeInk
                                    )
                                }
                            }
                        }
                    }
                }
                items(rankedOffers, key = { it.offer.id }) { ranked ->
                    ProviderOfferCard(
                        ranked = ranked,
                        language = language,
                        onSelect = { onSelectOffer(ranked.offer) },
                        onDecline = { onRejectOffer(ranked.offer) }
                    )
                }
            } else {
                val noNearbyPros = eligibleProvidersCount == 0
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (noNearbyPros) Color(0xFFFFFBEB) else ConciergeTint)
                            .border(
                                1.dp,
                                if (noNearbyPros) Color(0xFFFDE68A) else ConciergeHairline,
                                RoundedCornerShape(16.dp)
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                noNearbyPros && isUrdu -> "اس وقت قریب کوئی دستیاب ماہر آن لائن نہیں"
                                noNearbyPros -> "No online specialists in your radius right now"
                                isUrdu -> "ابھی تک کوئی پیشکش موصول نہیں ہوئی"
                                else -> "Waiting for eligible technicians"
                            },
                            fontFamily = uiFont,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = when {
                                noNearbyPros && isUrdu ->
                                    "آپ کے علاقے اور وقت کے مطابق فی الحال کوئی منظور شدہ ماہر آن لائن نہیں ملا۔ درخواست کھلی رہے گی یا آپ منسوخ کر کے وقت/بجٹ تبدیل کر سکتے ہیں۔"
                                noNearbyPros ->
                                    "0 approved online technicians currently match your category, area/radius, and time window. Your request stays open if one comes online, or you can cancel to adjust schedule/budget."
                                isUrdu ->
                                    "آپ کے علاقے کے تصدیق شدہ ماہرین کو اطلاع دی گئی ہے۔ اگر جلد جواب نہ آئے تو آپ درخواست منسوخ کر کے بجٹ یا وقت تبدیل کر سکتے ہیں۔"
                                else ->
                                    "Only approved technicians within range are notified. If no proposal arrives shortly, you can cancel and adjust your budget or timing."
                            },
                            fontFamily = uiFont,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = ConciergeQuiet
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchingMilestoneRow(
    iconBg: Color,
    iconTint: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = title, fontFamily = HomEaseUiFont, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ConciergeInk)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, fontFamily = HomEaseUiFont, fontSize = 13.sp, color = ConciergeQuiet)
            }
        }
    }
}

@Composable
fun ProviderOfferCard(
    ranked: RankedOffer,
    language: AppLanguage,
    onSelect: () -> Unit,
    onDecline: () -> Unit = {}
) {
    val offer = ranked.offer
    val isUrgentOrRec = ranked.isRecommended
    val displayPrice = if (offer.counterPriceRs > 0) offer.counterPriceRs else offer.offerPriceRs
    val ratingLabel = if (offer.providerRating > 0.0) {
        val formatted = String.format(java.util.Locale.US, "%.1f", offer.providerRating)
        if (ranked.ratingCount > 0) "$formatted★ (${ranked.ratingCount})" else "$formatted★"
    } else {
        if (language == AppLanguage.URDU) "نیا ماہر" else "New pro"
    }
    val distanceLabel = when {
        offer.proximitySource.equals("service_area_fallback", ignoreCase = true) ->
            if (language == AppLanguage.URDU) "علاقائی مطابقت" else "Area match"
        offer.distanceKm > 0.0 -> "${String.format(java.util.Locale.US, "%.1f", offer.distanceKm)} km"
        else -> if (language == AppLanguage.URDU) "تصدیق شدہ دائرہ کار" else "In service radius"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ConciergeCard,
        border = BorderStroke(
            width = if (isUrgentOrRec) 1.5.dp else 1.dp,
            color = if (isUrgentOrRec) ConciergePine else ConciergeHairline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offer_card_${offer.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isUrgentOrRec && !ranked.recommendationReason.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ConciergePineSoft)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = ranked.recommendationReason,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergePine
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    InitialsAvatar(name = offer.providerName, isProvider = true, size = 44.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = offer.providerName,
                            fontFamily = HomEaseUiFont,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$ratingLabel · $distanceLabel",
                                fontFamily = HomEaseUiFont,
                                fontSize = 12.5.sp,
                                color = ConciergeQuiet
                            )
                        }
                    }
                }
                Text(
                    text = "Rs $displayPrice",
                    fontFamily = HomEaseDisplayFont,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ConciergePine
                )
            }

            if (ranked.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ranked.tags.take(3).forEach { tag ->
                        Text(
                            text = tag,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ConciergePine,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ConciergeTint)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!offer.offerNote.isNullOrBlank()) {
                Text(text = offer.offerNote, fontSize = 13.sp, color = ConciergeQuiet)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ConciergeHairline),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(
                        text = if (language == AppLanguage.URDU) "مسترد" else "Decline",
                        color = MadderClay,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    PrimaryCtaButton(
                        text = if (language == AppLanguage.URDU) "اس ماہر کو منتخب کریں" else "Confirm ${offer.providerName.split(" ").first()} · Rs $displayPrice",
                        onClick = onSelect,
                        testTag = "accept_offer_btn_${offer.id}"
                    )
                }
            }
        }
    }
}

@Composable
fun JobConfirmedView(
    request: ServiceRequestEntity,
    language: AppLanguage,
    onOpenLiveTracking: (ServiceRequestEntity) -> Unit = {},
    onOpenChat: () -> Unit = {},
    onStartCall: () -> Unit = {},
    onDone: () -> Unit
) {
    val stepIndex = when (request.status.uppercase()) {
        "ACCEPTED" -> 1
        "ON_THE_WAY" -> 2
        "ARRIVED" -> 3
        "IN_PROGRESS" -> 4
        "AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED" -> 5
        else -> 1
    }

    Scaffold(containerColor = ConciergePaper) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MossJadeContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Confirmed", tint = MossJade, modifier = Modifier.size(40.dp))
            }

            Text(
                text = Strings.get("job_confirmed_title", language),
                fontFamily = homEaseFontFor(language, display = true),
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
                color = ConciergeInk,
                textAlign = TextAlign.Center
            )
            Text(
                text = Strings.get("job_confirmed_desc", language),
                fontSize = 14.sp,
                color = ConciergeQuiet,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = ConciergeCard,
                border = BorderStroke(1.dp, ConciergeHairline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            InitialsAvatar(
                                name = request.selectedProviderName ?: "Verified Pro",
                                isProvider = true,
                                size = 48.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = request.selectedProviderName ?: "Verified Specialist",
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergeInk
                                )
                                Text(
                                    text = request.serviceTitle,
                                    fontSize = 13.sp,
                                    color = ConciergeQuiet
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = onOpenChat,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ConciergeTint)
                            ) {
                                Icon(Icons.Default.Message, contentDescription = "Chat", tint = ConciergePine, modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = onStartCall,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ConciergeTint)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = "Call", tint = ConciergePine, modifier = Modifier.size(19.dp))
                            }
                        }
                    }

                    ConciergeHorizontalProgress(currentStep = stepIndex, totalSteps = 5)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = Strings.get("booking_model_title", language),
                            fontSize = 12.5.sp,
                            color = ConciergeQuiet
                        )
                        Text(
                            text = "Rs ${if (request.agreedPriceRs > 0) request.agreedPriceRs else request.budgetRs}",
                            fontFamily = HomEaseDisplayFont,
                            fontSize = 18.sp,
                            color = ConciergePine
                        )
                    }
                }
            }

            PrimaryCtaButton(
                text = if (language == AppLanguage.URDU) "لائیو وزٹ دیکھیں" else "Track Active Visit",
                onClick = { onOpenLiveTracking(request) },
                testTag = "track_job_on_map_btn"
            )

            GlassButton(
                text = Strings.get("nav_home", language),
                variant = GlassButtonVariant.GHOST,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .testTag("job_confirmed_done_btn"),
                onClick = onDone
            )
        }
    }
}
