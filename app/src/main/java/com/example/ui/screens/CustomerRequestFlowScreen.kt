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
import com.example.data.model.ServiceCatalog
import com.example.data.model.UserRole
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.CategoryDetectionResult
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
    isSubmitting: Boolean = false,
    submissionError: String? = null,
    initialProblemDraft: String = "",
    initialAssetDraft: String = "",
    initialAiIntakeResult: CategoryDetectionResult? = null,
    onDismissError: () -> Unit = {},
    onBack: () -> Unit,
    onSubmitRequest: (ServiceRequestEntity) -> Unit,
    onSelectOffer: (JobOfferEntity) -> Unit,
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
                language = language,
                submissionError = submissionError,
                onDismissError = onDismissError,
                onBack = onBack,
                onSelectOffer = onSelectOffer,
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
            initialAiIntakeResult?.serviceNote?.takeIf { it.isNotBlank() }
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

    var selectedUrgency by remember { mutableStateOf("STANDARD") }
    var selectedSchedule by remember { mutableStateOf(Strings.get("schedule_tomorrow_morning", language)) }
    var assetNameInput by remember { mutableStateOf(initialAssetDraft) }

    var activeCityArea by remember { mutableStateOf(cityArea) }
    var addressInput by remember { mutableStateOf(savedAddress) }
    var requestLat by remember { mutableStateOf(initialLat) }
    var requestLng by remember { mutableStateOf(initialLng) }

    // Collapsible sections for crisp editorial plan rows (expanded automatically when essential inputs missing)
    var editIssueExpanded by remember { mutableStateOf(initialProblemDraft.isBlank()) }
    var editTimeExpanded by remember { mutableStateOf(false) }
    var editLocationExpanded by remember { mutableStateOf(savedAddress.isBlank()) }

    val suggestedMidpoint = (currentCat.priceMin + currentCat.priceMax) / 2
    var budgetInput by remember { mutableStateOf(suggestedMidpoint.toString()) }

    LaunchedEffect(selectedCatId) {
        val cat = ServiceCatalog.categories.firstOrNull { it.id == selectedCatId }
            ?: ServiceCatalog.categories.first()
        budgetInput = ((cat.priceMin + cat.priceMax) / 2).toString()
        if (initialAiIntakeResult?.categoryId != selectedCatId) {
            selectedBookingType = cat.defaultBookingType.wireValue
        }
        if (selectedServiceDetail.isBlank() || (initialCategoryId == null && initialAiIntakeResult == null)) {
            selectedServiceDetail = cat.popularServices.firstOrNull() ?: Strings.get(cat.nameKey, language)
        }
    }

    val isDiagnostic = selectedBookingType == "diagnostic"
    val inspectionFee = if (isDiagnostic && currentCat.defaultDiagnosticFeeRs > 0) {
        currentCat.defaultDiagnosticFeeRs
    } else 400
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
                                val req = ServiceRequestEntity(
                                    customerPhone = customerPhone,
                                    customerName = customerName,
                                    categoryId = selectedCatId,
                                    categoryTitle = Strings.get(currentCat.nameKey, language),
                                    serviceTitle = selectedServiceDetail.ifBlank { Strings.get(currentCat.nameKey, language) },
                                    description = problemDescription.ifBlank { aiProblemInput }.ifBlank { selectedServiceDetail },
                                    cityArea = activeCityArea,
                                    fullAddress = addressInput,
                                    budgetRs = if (isDiagnostic) inspectionFee else parsedOffer,
                                    customerAskingPrice = if (isDiagnostic) inspectionFee else parsedOffer,
                                    status = "SEARCHING",
                                    lat = requestLat,
                                    lng = requestLng,
                                    bookingType = selectedBookingType,
                                    diagnosticFeeRs = if (isDiagnostic) inspectionFee else 0,
                                    urgencyLevel = selectedUrgency,
                                    preferredSchedule = selectedSchedule,
                                    assetName = assetNameInput.trim()
                                )
                                onSubmitRequest(req)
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
                // Concierge Display Title
                Text(
                    text = if (isUrdu) "یہ رہا وزٹ کا منصوبہ۔" else "Here’s the plan.",
                    fontFamily = displayFont,
                    fontSize = 36.sp,
                    lineHeight = 42.sp,
                    fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.Medium,
                    color = ConciergeInk
                )

                // Soft Apricot Speech Bubble showing initial natural-language request from Home
                if (initialProblemDraft.isNotBlank()) {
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
                        "ہم $selectedSchedule کے لیے $disciplinePerson تلاش کریں گے۔ تفصیلات نیچے تبدیل کی جا سکتی ہیں۔"
                    } else {
                        val assetHintText = if (assetNameInput.isNotBlank()) {
                            " Linked asset: ${assetNameInput.trim()}."
                        } else ""
                        "I’ll look for $disciplinePerson ($selectedSchedule). You can adjust any detail below before confirming.$assetHintText"
                    }
                    Text(
                        text = conciergeNote,
                        fontFamily = uiFont,
                        fontSize = 15.5.sp,
                        lineHeight = 22.sp,
                        color = ConciergeInk
                    )
                }

                // Always accessible AI / Problem Composer (preserves AiCategoryDetectionTest testTags)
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
                                            if (!suggestion.serviceNote.isNullOrBlank()) {
                                                selectedServiceDetail = suggestion.serviceNote
                                            }
                                            if (!suggestion.bookingType.isNullOrBlank()) {
                                                selectedBookingType = suggestion.bookingType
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
                                                selectedCatId = cat.id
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
                        title = selectedSchedule,
                        subtitle = "${selectedUrgency.lowercase().replaceFirstChar { it.uppercase() }} · ${if (isUrdu) "تبدیل کرنے کے لیے ٹیپ کریں" else "Tap to change"}",
                        onClick = { editTimeExpanded = !editTimeExpanded }
                    )

                    AnimatedVisibility(visible = editTimeExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val scheduleOptions = listOf(
                                Strings.get("schedule_asap", language),
                                Strings.get("schedule_today_evening", language),
                                Strings.get("schedule_tomorrow_morning", language),
                                Strings.get("schedule_this_week", language)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                scheduleOptions.forEach { option ->
                                    val selected = selectedSchedule == option
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) ConciergePine else ConciergeTint)
                                            .clickable { selectedSchedule = option }
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = option,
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
                                            .clickable { selectedUrgency = code }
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
@Composable
fun FindingProvidersView(
    request: ServiceRequestEntity,
    offers: List<JobOfferEntity>,
    language: AppLanguage,
    submissionError: String? = null,
    onDismissError: () -> Unit = {},
    onBack: () -> Unit,
    onSelectOffer: (JobOfferEntity) -> Unit,
    onCancelRequest: ((reason: String) -> Unit)? = null
) {
    var showCancelDialog by remember { mutableStateOf(false) }
    val isUrdu = language == AppLanguage.URDU
    val displayFont = homEaseFontFor(language, display = true)
    val uiFont = homEaseFontFor(language)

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
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.Medium,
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
                        title = if (isUrdu) "یہیں اطلاع ملے گی" else "I’ll update you here",
                        subtitle = if (isUrdu) "تصدیق شدہ پیشکش موصول ہوتے ہی یہاں ظاہر ہوگی۔" else "Proposals from approved technicians will appear right below."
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

            if (offers.isNotEmpty()) {
                item {
                    Text(
                        text = if (isUrdu) "موصول شدہ پیشکشیں (${offers.size})" else "Technician Proposals (${offers.size})",
                        fontFamily = uiFont,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk
                    )
                }
                items(offers, key = { it.id }) { offer ->
                    ProviderOfferCard(
                        offer = offer,
                        language = language,
                        onSelect = { onSelectOffer(offer) }
                    )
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
    offer: JobOfferEntity,
    language: AppLanguage,
    onSelect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                                text = "${offer.providerRating} · ${String.format("%.1f", offer.distanceKm)} km",
                                fontFamily = HomEaseUiFont,
                                fontSize = 12.5.sp,
                                color = ConciergeQuiet
                            )
                        }
                    }
                }
                Text(
                    text = "Rs ${offer.offerPriceRs}",
                    fontFamily = HomEaseDisplayFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = ConciergePine
                )
            }

            if (!offer.offerNote.isNullOrBlank()) {
                Text(text = offer.offerNote, fontSize = 13.sp, color = ConciergeQuiet)
            }

            PrimaryCtaButton(
                text = Strings.get("accept_offer", language),
                onClick = onSelect,
                testTag = "accept_offer_btn_${offer.id}"
            )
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
