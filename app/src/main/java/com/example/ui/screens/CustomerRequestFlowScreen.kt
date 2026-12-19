package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassBadgeTone
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonVariant
import com.example.ui.components.GlassInput
import com.example.ui.components.JobCancellationDialog
import com.example.ui.components.LocationPickerInput
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.ServiceLifecycleTimeline
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.LinenWhite
import com.example.ui.theme.LiquidAmbientCanvas
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.MutedLichen
import com.example.ui.theme.OatGround
import com.example.ui.theme.PineInk
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SageTintSurface
import com.example.ui.theme.SlateMoss
import kotlinx.coroutines.launch

/**
 * Phase 3 Guided Intelligent Intake & Resolution Flow
 * Understand -> Visit Details (Urgency, Schedule, Asset, Location) -> Review & Confirm
 * Preserves all AiCategoryDetectionTest UI tags & localized copy cleanly.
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
    var selectedSchedule by remember { mutableStateOf(Strings.get("schedule_asap", language)) }
    var assetNameInput by remember { mutableStateOf(initialAssetDraft) }

    var activeCityArea by remember { mutableStateOf(cityArea) }
    var addressInput by remember { mutableStateOf(savedAddress) }
    var requestLat by remember { mutableStateOf(initialLat) }
    var requestLng by remember { mutableStateOf(initialLng) }

    val suggestedMidpoint = (currentCat.priceMin + currentCat.priceMax) / 2
    var budgetInput by remember { mutableStateOf(suggestedMidpoint.toString()) }

    LaunchedEffect(selectedCatId) {
        val cat = ServiceCatalog.categories.firstOrNull { it.id == selectedCatId }
            ?: ServiceCatalog.categories.first()
        budgetInput = ((cat.priceMin + cat.priceMax) / 2).toString()
        if (initialAiIntakeResult?.categoryId != selectedCatId) {
            selectedBookingType = cat.defaultBookingType.wireValue
        }
        if (selectedServiceDetail.isBlank() || initialCategoryId == null && initialAiIntakeResult == null) {
            selectedServiceDetail = cat.popularServices.firstOrNull() ?: Strings.get(cat.nameKey, language)
        }
    }

    LiquidAmbientCanvas {
        Scaffold(
            topBar = {
                Column(modifier = Modifier.fillMaxWidth().background(OatGround)) {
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
                                tint = PineInk
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Strings.get(currentCat.nameKey, language),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PineInk
                            )
                            Text(
                                text = Strings.get("home_hero_eyebrow", language),
                                fontSize = 11.sp,
                                color = SageSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        BookingModelBadge(bookingType = selectedBookingType, language = language)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineStone))
                }
            },
            containerColor = OatGround
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // ================================================================
                // STEP 1: UNDERSTAND — AI Problem Composer & 4 Consolidated Verticals
                // ================================================================
                EditorialSectionHeader(
                    eyebrow = Strings.get("intake_step_understand", language),
                    title = Strings.get("ai_describe_title", language)
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LinenWhite,
                    border = BorderStroke(1.dp, HairlineStone),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                focusedContainerColor = OatGround,
                                unfocusedContainerColor = OatGround,
                                focusedBorderColor = ForestPrimary,
                                unfocusedBorderColor = HairlineStone,
                                focusedTextColor = PineInk,
                                unfocusedTextColor = PineInk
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

                        // Suggestion / Single Clarification Card (Preserves ai_suggestion_card & buttons)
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
                                    .background(SageTintSurface)
                                    .border(1.dp, ForestPrimary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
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
                                        fontWeight = FontWeight.SemiBold,
                                        color = PineInk,
                                        modifier = Modifier.weight(1f)
                                    )
                                    BookingModelBadge(
                                        bookingType = suggestion.bookingType ?: "diagnostic",
                                        language = language
                                    )
                                }

                                if (!suggestion.serviceNote.isNullOrBlank()) {
                                    Text(
                                        text = suggestion.serviceNote,
                                        fontSize = 13.sp,
                                        color = SlateMoss
                                    )
                                }

                                if (suggestion.needsClarification && !suggestion.clarificationQuestion.isNullOrBlank()) {
                                    Text(
                                        text = suggestion.clarificationQuestion,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = PineInk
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
                                    Text(
                                        text = Strings.get("ai_continue_prompt", language),
                                        fontSize = 12.5.sp,
                                        color = SlateMoss
                                    )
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

                        // Consolidated 4 Service Verticals Selector
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ServiceCatalog.categories.forEach { cat ->
                                val selected = cat.id == selectedCatId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) ForestPrimary else SageTintSurface)
                                        .border(
                                            1.dp,
                                            if (selected) ForestPrimary else HairlineStone,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            selectedCatId = cat.id
                                            selectedServiceDetail = cat.popularServices.firstOrNull()
                                                ?: Strings.get(cat.nameKey, language)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = LinenWhite,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = Strings.get(cat.nameKey, language),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) LinenWhite else PineInk
                                    )
                                }
                            }
                        }

                        // Common task chips within the chosen vertical
                        if (currentCat.popularServices.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                currentCat.popularServices.forEach { task ->
                                    val active = selectedServiceDetail == task
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) ForestContainer else LinenWhite)
                                            .border(
                                                1.dp,
                                                if (active) ForestPrimary.copy(alpha = 0.4f) else HairlineStone,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { selectedServiceDetail = task }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = task,
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (active) ForestPrimary else SlateMoss
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ================================================================
                // STEP 2: VISIT DETAILS — Urgency, Preferred Time, Asset & Location
                // ================================================================
                EditorialSectionHeader(
                    eyebrow = Strings.get("intake_step_configure", language),
                    title = Strings.get("intake_schedule_label", language)
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LinenWhite,
                    border = BorderStroke(1.dp, HairlineStone),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Urgency Selection
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = Strings.get("intake_urgency_label", language),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = SlateMoss
                            )
                            val urgencies = listOf(
                                "URGENT" to Strings.get("urgency_urgent", language),
                                "STANDARD" to Strings.get("urgency_standard", language),
                                "FLEXIBLE" to Strings.get("urgency_flexible", language)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                urgencies.forEach { (code, label) ->
                                    val selected = selectedUrgency == code
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) ForestPrimary else SageTintSurface)
                                            .border(
                                                1.dp,
                                                if (selected) ForestPrimary else HairlineStone,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { selectedUrgency = code }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) LinenWhite else PineInk
                                        )
                                    }
                                }
                            }
                        }

                        // Preferred Availability Window
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = Strings.get("intake_schedule_label", language),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = SlateMoss
                            )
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
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) ForestContainer else LinenWhite)
                                            .border(
                                                1.dp,
                                                if (selected) ForestPrimary else HairlineStone,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { selectedSchedule = option }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = if (selected) ForestPrimary else SlateMoss,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = option,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) ForestPrimary else PineInk
                                        )
                                    }
                                }
                            }
                        }

                        // Optional Household Asset Link (for My Home memory)
                        GlassInput(
                            value = assetNameInput,
                            onValueChange = { assetNameInput = it },
                            label = Strings.get("intake_asset_label", language),
                            placeholder = Strings.get("intake_asset_hint", language),
                            leadingIcon = Icons.Default.Inventory2,
                            textFieldTestTag = "intake_asset_input"
                        )

                        // Service Location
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

                        // Customer Offer / Visit Budget
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassInput(
                                value = budgetInput,
                                onValueChange = { input -> budgetInput = input.filter { it.isDigit() } },
                                label = Strings.get("customer_offer_label", language) + " (Rs ${currentCat.priceMin}–${currentCat.priceMax} ${currentCat.priceBasis})",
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
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SageTintSurface)
                                            .border(1.dp, HairlineStone, RoundedCornerShape(8.dp))
                                            .clickable {
                                                val currentVal = budgetInput.toIntOrNull() ?: suggestedMidpoint
                                                budgetInput = (currentVal + inc).toString()
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "+ Rs $inc",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ForestPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ================================================================
                // STEP 3: REVIEW & CONFIRM + BOOKING MODEL EXPLANATION
                // ================================================================
                EditorialSectionHeader(
                    eyebrow = Strings.get("intake_step_confirm", language),
                    title = Strings.get("intake_summary_title", language)
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LinenWhite,
                    border = BorderStroke(1.dp, HairlineStone),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassInput(
                            value = selectedServiceDetail,
                            onValueChange = { selectedServiceDetail = it },
                            label = Strings.get(currentCat.nameKey, language),
                            placeholder = Strings.get(currentCat.nameKey, language)
                        )

                        GlassInput(
                            value = problemDescription,
                            onValueChange = { problemDescription = it },
                            label = Strings.get("details_label", language),
                            placeholder = Strings.get("tell_us_more", language),
                            singleLine = false,
                            minHeight = 76.dp
                        )

                        // Booking & Pricing Model Explanation Card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SageTintSurface)
                                .border(1.dp, HairlineStone, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Strings.get("booking_model_title", language),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PineInk
                                )
                                BookingModelBadge(bookingType = selectedBookingType, language = language)
                            }
                            Text(
                                text = when (selectedBookingType) {
                                    "instant" -> Strings.get("booking_model_instant_desc", language)
                                    "diagnostic" -> Strings.get("booking_model_diagnostic_desc", language)
                                    else -> Strings.get("booking_model_custom_desc", language)
                                },
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = SlateMoss
                            )
                        }

                        if (submissionError != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MadderClayContainer)
                                    .border(1.dp, MadderClay.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Error",
                                    tint = MadderClay,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = submissionError,
                                    color = MadderClay,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissError) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Dismiss",
                                        tint = MadderClay,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        PrimaryCtaButton(
                            text = Strings.get("intake_confirm_cta", language),
                            enabled = addressInput.isNotBlank() && budgetInput.isNotBlank() && !isSubmitting,
                            isLoading = isSubmitting,
                            testTag = "submit_service_request_btn",
                            onClick = {
                                val parsed = budgetInput.toIntOrNull() ?: suggestedMidpoint
                                val budget = parsed.coerceIn(100, 100000)
                                val req = ServiceRequestEntity(
                                    customerPhone = customerPhone,
                                    customerName = customerName,
                                    categoryId = selectedCatId,
                                    categoryTitle = Strings.get(currentCat.nameKey, language),
                                    serviceTitle = selectedServiceDetail.ifBlank { Strings.get(currentCat.nameKey, language) },
                                    description = problemDescription.ifBlank { selectedServiceDetail },
                                    cityArea = activeCityArea,
                                    fullAddress = addressInput,
                                    budgetRs = budget,
                                    customerAskingPrice = budget,
                                    status = "SEARCHING",
                                    lat = requestLat,
                                    lng = requestLng,
                                    bookingType = selectedBookingType,
                                    diagnosticFeeRs = if (selectedBookingType == "diagnostic") currentCat.defaultDiagnosticFeeRs else 0,
                                    urgencyLevel = selectedUrgency,
                                    preferredSchedule = selectedSchedule,
                                    assetName = assetNameInput.trim()
                                )
                                onSubmitRequest(req)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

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

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "radar"
    )

    LiquidAmbientCanvas {
        Scaffold(
            topBar = {
                Column(modifier = Modifier.fillMaxWidth().background(OatGround)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PineInk)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = request.serviceTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PineInk,
                            modifier = Modifier.weight(1f)
                        )
                        if (onCancelRequest != null) {
                            TextButton(onClick = { showCancelDialog = true }) {
                                Text(Strings.get("cancel", language), color = MadderClay, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineStone))
                }
            },
            containerColor = OatGround
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!submissionError.isNullOrBlank()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MadderClayContainer)
                                .border(1.dp, MadderClay.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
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
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = LinenWhite,
                        border = BorderStroke(1.dp, HairlineStone),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .scale(scale)
                                    .clip(CircleShape)
                                    .background(ForestContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Radar,
                                    contentDescription = null,
                                    tint = ForestPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = Strings.get("stage_requested", language),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PineInk
                            )
                            Text(
                                text = Strings.get("searching_real_msg", language),
                                fontSize = 13.sp,
                                color = SlateMoss,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BookingModelBadge(bookingType = request.bookingType, language = language)
                                GlassBadge(
                                    text = "Rs ${request.budgetRs}",
                                    tone = GlassBadgeTone.GRAY
                                )
                            }
                        }
                    }
                }

                item {
                    ServiceLifecycleTimeline(
                        currentStatus = request.status,
                        language = language
                    )
                }

                if (offers.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SageTintSurface,
                            border = BorderStroke(1.dp, HairlineStone),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = Strings.get("waiting_for_offers", language),
                                fontSize = 13.sp,
                                color = SlateMoss,
                                modifier = Modifier.padding(16.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    item {
                        EditorialSectionHeader(
                            title = if (language == AppLanguage.URDU) "موصول شدہ پیشکشیں (${offers.size})" else "Specialist Proposals (${offers.size})"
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
}

@Composable
fun ProviderOfferCard(
    offer: JobOfferEntity,
    language: AppLanguage,
    onSelect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = offer.providerName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PineInk
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = CedarAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${offer.providerRating} · ${String.format("%.1f", offer.distanceKm)} km",
                            fontSize = 12.5.sp,
                            color = SlateMoss
                        )
                    }
                }
                Text(
                    text = "Rs ${offer.offerPriceRs}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ForestPrimary
                )
            }

            if (!offer.offerNote.isNullOrBlank()) {
                Text(
                    text = offer.offerNote,
                    fontSize = 13.sp,
                    color = SlateMoss
                )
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
    Scaffold(containerColor = OatGround) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MossJadeContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Confirmed",
                    tint = MossJade,
                    modifier = Modifier.size(42.dp)
                )
            }

            Text(
                text = Strings.get("job_confirmed_title", language),
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                color = PineInk,
                textAlign = TextAlign.Center
            )
            Text(
                text = Strings.get("job_confirmed_desc", language),
                fontSize = 13.5.sp,
                color = SlateMoss,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = LinenWhite,
                border = BorderStroke(1.dp, HairlineStone)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = Strings.get("my_home_technician_label", language),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SageSecondary
                    )
                    Text(
                        text = request.selectedProviderName ?: "Verified Specialist",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PineInk
                    )
                    Text(
                        text = "Rs ${if (request.agreedPriceRs > 0) request.agreedPriceRs else request.budgetRs}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MossJade
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassButton(
                            text = Strings.get("call_provider", language),
                            variant = GlassButtonVariant.SURFACE,
                            leadingIcon = Icons.Default.Call,
                            modifier = Modifier.weight(1f),
                            onClick = onStartCall
                        )
                        GlassButton(
                            text = if (language == AppLanguage.URDU) "چیٹ" else "Chat",
                            variant = GlassButtonVariant.SURFACE,
                            leadingIcon = Icons.Default.Message,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenChat
                        )
                    }
                }
            }

            ServiceLifecycleTimeline(
                currentStatus = request.status,
                language = language,
                hasPendingQuote = (request.quotedRepairPriceRs ?: 0) > 0 && request.quoteApprovedAt == null
            )

            PrimaryCtaButton(
                text = if (language == AppLanguage.URDU) "لائیو اسٹیٹس دیکھیں" else "Track Active Visit",
                onClick = { onOpenLiveTracking(request) },
                testTag = "track_job_on_map_btn"
            )

            GlassButton(
                text = Strings.get("nav_home", language),
                variant = GlassButtonVariant.SUBTLE,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .testTag("job_confirmed_done_btn"),
                onClick = onDone
            )
        }
    }
}
