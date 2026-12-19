package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Iron
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Plumbing
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ServiceRequestEntity
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.ServiceCatalog
import com.example.data.model.ServiceCategoryItem
import com.example.data.model.UserRole
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.CategoryDetectionResult
import com.example.ui.components.BookingModelBadge
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.GlassAlert
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassBadgeTone
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonVariant
import com.example.ui.components.GlassDock
import com.example.ui.components.GlassInput
import com.example.ui.components.HomEaseTopBar
import com.example.ui.components.HowDidItGoDialog
import com.example.ui.components.LocationPickerInput
import com.example.ui.components.PaymentStubDialog
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.RatingStubDialog
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.GlassContentBackdropBox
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
import com.example.util.LocationHelper
import kotlinx.coroutines.launch

@Composable
fun CustomerHomeScreen(
    user: UserEntity,
    activeRequests: List<ServiceRequestEntity>,
    awaitingRatingJob: ServiceRequestEntity? = null,
    language: AppLanguage,
    isGuestMode: Boolean = false,
    onToggleRole: () -> Unit,
    onToggleLanguage: () -> Unit,
    onStartNewRequest: (String?) -> Unit,
    onStartNewRequestWithContext: ((String?, String, String, CategoryDetectionResult?) -> Unit)? = null,
    onDetectCategory: (suspend (String, String?) -> CategoryDetectionResult)? = null,
    onOpenRequestDetails: (Long) -> Unit,
    onOpenLiveTracking: (ServiceRequestEntity) -> Unit = {},
    onApproveQuote: (ServiceRequestEntity) -> Unit = {},
    onOpenChat: (ServiceRequestEntity) -> Unit = {},
    onStartCall: (ServiceRequestEntity) -> Unit = {},
    onCancelJob: (ServiceRequestEntity, String) -> Unit = { _, _ -> },
    onLinkAsset: (ServiceRequestEntity, String) -> Unit = { _, _ -> },
    onSubmitRating: (jobId: Long, rating: Int, comment: String) -> Unit = { _, _, _ -> },
    onReportIssue: (jobId: Long, category: String, description: String) -> Unit = { _, _, _ -> },
    onAutoCompleteJob: (jobId: Long) -> Unit = {},
    onUpdateProfile: (name: String, cityArea: String, savedAddresses: String) -> Unit = { _, _, _ -> },
    onOpenLiquidGlassShowcase: () -> Unit = {},
    onSignInFromGuest: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    var currentNavTab by remember { mutableStateOf("home") }
    var problemPrompt by remember { mutableStateOf("") }
    var clarificationAnswer by remember { mutableStateOf("") }
    var isAnalyzingProblem by remember { mutableStateOf(false) }
    var aiDetectionResult by remember { mutableStateOf<CategoryDetectionResult?>(null) }

    var showLocationDialog by remember { mutableStateOf(false) }
    var selectedLocation by remember { mutableStateOf(user.cityArea.ifBlank { "" }) }
    var activeJobForRatingDialog by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showRatingDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) {
            coroutineScope.launch {
                LocationHelper.getCurrentLocation(context)?.let { loc ->
                    selectedLocation = loc.cityArea
                    onUpdateProfile(user.name, loc.cityArea, user.savedAddressesCsv)
                }
            }
        }
    }

    LaunchedEffect(awaitingRatingJob?.id) {
        if (awaitingRatingJob != null) {
            activeJobForRatingDialog = awaitingRatingJob
        }
    }

    LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context)) {
            if (LocationHelper.isLocationEnabled(context)) {
                LocationHelper.getCurrentLocation(context)?.let { loc ->
                    selectedLocation = loc.cityArea
                }
            }
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val pendingRequests = activeRequests.filter {
        it.status.uppercase() in listOf(
            "SEARCHING",
            "ACCEPTED",
            "ON_THE_WAY",
            "ARRIVED",
            "IN_PROGRESS",
            "AWAITING_CUSTOMER_CONFIRMATION"
        )
    }
    val completedJobs = activeRequests.filter { it.status == "COMPLETED" }

    val infiniteTransition = rememberInfiniteTransition(label = "live_dot")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    fun launchWithContext(
        categoryId: String?,
        problem: String = "",
        asset: String = "",
        aiResult: CategoryDetectionResult? = null
    ) {
        if (onStartNewRequestWithContext != null) {
            onStartNewRequestWithContext(categoryId, problem, asset, aiResult)
        } else {
            onStartNewRequest(categoryId)
        }
    }

    if (showLocationDialog) {
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            containerColor = LinenWhite,
            title = {
                Text(
                    text = Strings.get("select_area", language),
                    fontWeight = FontWeight.SemiBold,
                    color = PineInk
                )
            },
            text = {
                LocationPickerInput(
                    label = Strings.get("city_area", language),
                    addressValue = selectedLocation,
                    cityAreaValue = selectedLocation,
                    latitude = user.lat,
                    longitude = user.lng,
                    language = language,
                    testTagPrefix = "home_location",
                    isRequired = false,
                    showGpsShortcut = true,
                    onLocationSelected = { address, city, _, _ ->
                        selectedLocation = if (city.isNotBlank()) city else address
                        showLocationDialog = false
                        onUpdateProfile(user.name, selectedLocation, user.savedAddressesCsv)
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showLocationDialog = false }) {
                    Text(Strings.get("cancel", language), color = SlateMoss)
                }
            }
        )
    }

    if (showPaymentDialog) {
        PaymentStubDialog(language = language, onDismiss = { showPaymentDialog = false })
    }

    if (showRatingDialog) {
        RatingStubDialog(language = language, onDismiss = { showRatingDialog = false })
    }

    LiquidAmbientCanvas {
        Scaffold(
            topBar = {
                HomEaseTopBar(
                    currentRole = UserRole.CUSTOMER,
                    language = language,
                    onToggleRole = onToggleRole,
                    onToggleLanguage = onToggleLanguage,
                    userAvatar = user.profilePhotoUri,
                    onLogout = onLogout,
                    onOpenProfile = { currentNavTab = "profile" }
                )
            },
            containerColor = OatGround
        ) { innerPadding ->
            if (activeJobForRatingDialog != null) {
                HowDidItGoDialog(
                    job = activeJobForRatingDialog!!,
                    language = language,
                    onSubmitRating = { rating, comment ->
                        onSubmitRating(activeJobForRatingDialog!!.id, rating, comment)
                        activeJobForRatingDialog = null
                    },
                    onReportIssue = { category, description ->
                        onReportIssue(activeJobForRatingDialog!!.id, category, description)
                        activeJobForRatingDialog = null
                    },
                    onAutoCompleteWithoutRating = {
                        onAutoCompleteJob(activeJobForRatingDialog!!.id)
                        activeJobForRatingDialog = null
                    },
                    onDismiss = { activeJobForRatingDialog = null }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                GlassContentBackdropBox(modifier = Modifier.fillMaxSize()) {
                    when (currentNavTab) {
                        "activity" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = innerPadding.calculateTopPadding())
                            ) {
                                CustomerBookingsView(
                                    allRequests = activeRequests,
                                    language = language,
                                    onRateJob = { job -> activeJobForRatingDialog = job },
                                    onViewLiveJob = onOpenRequestDetails,
                                    onOpenLiveTracking = onOpenLiveTracking,
                                    onApproveQuote = onApproveQuote,
                                    onOpenChat = onOpenChat,
                                    onStartCall = onStartCall,
                                    onCancelJob = onCancelJob,
                                    onStartNewBooking = { onStartNewRequest(null) }
                                )
                            }
                        }

                        "my_home" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = innerPadding.calculateTopPadding())
                            ) {
                                CustomerMyHomeView(
                                    completedJobs = completedJobs,
                                    language = language,
                                    onLinkAsset = onLinkAsset,
                                    onRequestFollowUp = { job ->
                                        launchWithContext(
                                            categoryId = job.categoryId,
                                            problem = "Follow-up on: ${job.description.take(120)}",
                                            asset = job.assetName,
                                            aiResult = null
                                        )
                                    },
                                    onStartNewBooking = { onStartNewRequest(null) }
                                )
                            }
                        }

                        "profile" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = innerPadding.calculateTopPadding())
                            ) {
                                CustomerProfileView(
                                    user = user,
                                    language = language,
                                    isGuestMode = isGuestMode,
                                    onToggleRole = onToggleRole,
                                    onToggleLanguage = onToggleLanguage,
                                    onSaveProfile = onUpdateProfile,
                                    onSignInFromGuest = onSignInFromGuest,
                                    onReportSupportIssue = { category, desc ->
                                        onReportIssue(0L, category, desc)
                                    },
                                    onLogout = onLogout
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = innerPadding.calculateTopPadding() + 14.dp,
                                    bottom = 120.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                // Location Context Pill + Greeting Row
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = Strings.get("home_hero_eyebrow", language),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SageSecondary,
                                            letterSpacing = 0.7.sp
                                        )

                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(LinenWhite)
                                                .border(1.dp, HairlineStone, RoundedCornerShape(18.dp))
                                                .clickable { showLocationDialog = true }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                                .testTag("home_area_pill"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocationOn,
                                                contentDescription = null,
                                                tint = ForestPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = selectedLocation.ifBlank { Strings.get("select_area", language) },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = PineInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Guest Banner when unauthenticated
                                if (isGuestMode) {
                                    item {
                                        GlassAlert(
                                            title = Strings.get("guest_banner_title", language),
                                            message = Strings.get("guest_banner_desc", language),
                                            tone = GlassBadgeTone.VIOLET,
                                            actionText = Strings.get("sign_in_cta", language),
                                            onAction = onSignInFromGuest
                                        )
                                    }
                                }

                                // Urgent Action Banner: Awaiting Confirmation or Quote Approval
                                val urgentActionJob = awaitingRatingJob
                                    ?: activeRequests.firstOrNull {
                                        it.status == "AWAITING_CUSTOMER_CONFIRMATION" || (it.quotedRepairPriceRs != null && it.quotedRepairPriceRs > 0 && it.quoteApprovedAt == null)
                                    }
                                if (urgentActionJob != null) {
                                    item {
                                        val isQuotePending = urgentActionJob.quotedRepairPriceRs != null && urgentActionJob.quotedRepairPriceRs > 0 && urgentActionJob.quoteApprovedAt == null
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = CedarAmberContainer,
                                            border = BorderStroke(1.dp, CedarAmber.copy(alpha = 0.35f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (urgentActionJob.status == "AWAITING_CUSTOMER_CONFIRMATION") {
                                                        activeJobForRatingDialog = urgentActionJob
                                                    } else {
                                                        currentNavTab = "activity"
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    GlassBadge(
                                                        text = Strings.get("action_required_badge", language),
                                                        tone = GlassBadgeTone.GOLD,
                                                        leadingDot = true
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = urgentActionJob.serviceTitle,
                                                        fontSize = 15.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = PineInk
                                                    )
                                                    Text(
                                                        text = if (isQuotePending) {
                                                            Strings.get("timeline_quote_action_needed", language)
                                                        } else {
                                                            Strings.get("review_and_complete", language)
                                                        },
                                                        fontSize = 12.5.sp,
                                                        color = SlateMoss
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                    contentDescription = null,
                                                    tint = CedarAmber,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Live Active Visit Pill
                                val liveVisit = pendingRequests.firstOrNull { it.id != urgentActionJob?.id }
                                if (liveVisit != null) {
                                    item {
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = LinenWhite,
                                            border = BorderStroke(1.dp, HairlineStone),
                                            shadowElevation = 1.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (liveVisit.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
                                                        onOpenLiveTracking(liveVisit)
                                                    } else {
                                                        onOpenRequestDetails(liveVisit.id)
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .alpha(pulseAlpha)
                                                            .clip(CircleShape)
                                                            .background(MossJade)
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column {
                                                        Text(
                                                            text = formatLifecycleHeadline(liveVisit.status, language),
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MossJade
                                                        )
                                                        Text(
                                                            text = liveVisit.serviceTitle,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = PineInk
                                                        )
                                                        val sub = liveVisit.selectedProviderName?.let {
                                                            "$it · ${liveVisit.cityArea.ifBlank { liveVisit.fullAddress }}"
                                                        } ?: Strings.get("searching_real_msg", language)
                                                        Text(
                                                            text = sub,
                                                            fontSize = 12.5.sp,
                                                            color = SlateMoss,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = Strings.get("view_progress", language),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ForestPrimary
                                                )
                                            }
                                        }
                                    }
                                }

                                // ================================================================
                                // Primary AI-First Problem Submission Surface
                                // ================================================================
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(22.dp),
                                        color = LinenWhite,
                                        border = BorderStroke(1.dp, HairlineStone),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ai_first_home_hero")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = Strings.get("home_hero_title", language),
                                                fontSize = 25.sp,
                                                lineHeight = 31.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PineInk,
                                                letterSpacing = (-0.4).sp
                                            )
                                            Text(
                                                text = Strings.get("home_hero_subtitle", language),
                                                fontSize = 13.5.sp,
                                                lineHeight = 20.sp,
                                                color = SlateMoss
                                            )

                                            OutlinedTextField(
                                                value = problemPrompt,
                                                onValueChange = {
                                                    problemPrompt = it
                                                    if (aiDetectionResult != null) {
                                                        aiDetectionResult = null
                                                        clarificationAnswer = ""
                                                    }
                                                },
                                                placeholder = {
                                                    Text(
                                                        text = Strings.get("home_prompt_placeholder", language),
                                                        color = MutedLichen,
                                                        fontSize = 14.sp,
                                                        lineHeight = 20.sp
                                                    )
                                                },
                                                minLines = 3,
                                                maxLines = 5,
                                                shape = RoundedCornerShape(14.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedContainerColor = OatGround,
                                                    unfocusedContainerColor = OatGround,
                                                    focusedBorderColor = ForestPrimary,
                                                    unfocusedBorderColor = HairlineStone,
                                                    focusedTextColor = PineInk,
                                                    unfocusedTextColor = PineInk,
                                                    cursorColor = ForestPrimary
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("home_ai_prompt_input")
                                            )

                                            PrimaryCtaButton(
                                                text = if (isAnalyzingProblem) {
                                                    Strings.get("home_analyzing", language)
                                                } else {
                                                    Strings.get("home_ask_help_cta", language)
                                                },
                                                isLoading = isAnalyzingProblem,
                                                enabled = problemPrompt.trim().length >= 3 && !isAnalyzingProblem,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    isAnalyzingProblem = true
                                                    coroutineScope.launch {
                                                        val fallback = CategoryDetectionRemoteService().detectCategory(problemPrompt, null)
                                                        aiDetectionResult = if (onDetectCategory != null) {
                                                            onDetectCategory(problemPrompt, null)
                                                        } else {
                                                            fallback
                                                        }
                                                        isAnalyzingProblem = false
                                                    }
                                                },
                                                testTag = "home_understand_issue_btn"
                                            )

                                            // Inline AI Result / Single Clarification Question
                                            AnimatedVisibility(visible = aiDetectionResult != null) {
                                                val result = aiDetectionResult
                                                if (result != null) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(16.dp))
                                                            .background(SageTintSurface)
                                                            .border(1.dp, HairlineStone, RoundedCornerShape(16.dp))
                                                            .padding(14.dp)
                                                            .testTag("home_ai_result_card"),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        if (!result.supported) {
                                                            Text(
                                                                text = result.unsupportedReason
                                                                    ?: result.error
                                                                    ?: Strings.get("ai_unsupported_fallback", language),
                                                                fontSize = 13.sp,
                                                                color = MadderClay,
                                                                lineHeight = 19.sp
                                                            )
                                                        } else {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.AutoAwesome,
                                                                        contentDescription = null,
                                                                        tint = ForestPrimary,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                    Spacer(modifier = Modifier.width(6.dp))
                                                                    Text(
                                                                        text = result.category ?: "Matched Discipline",
                                                                        fontSize = 14.5.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = PineInk
                                                                    )
                                                                }
                                                                BookingModelBadge(
                                                                    bookingType = result.bookingType ?: "diagnostic",
                                                                    language = language
                                                                )
                                                            }

                                                            if (!result.serviceNote.isNullOrBlank()) {
                                                                Text(
                                                                    text = result.serviceNote,
                                                                    fontSize = 13.sp,
                                                                    color = SlateMoss,
                                                                    lineHeight = 18.sp
                                                                )
                                                            }

                                                            if (result.needsClarification && !result.clarificationQuestion.isNullOrBlank()) {
                                                                Column(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .clip(RoundedCornerShape(12.dp))
                                                                        .background(LinenWhite)
                                                                        .border(1.dp, HairlineStone, RoundedCornerShape(12.dp))
                                                                        .padding(12.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                                ) {
                                                                    Text(
                                                                        text = Strings.get("intake_clarification_title", language),
                                                                        fontSize = 11.5.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = SageSecondary
                                                                    )
                                                                    Text(
                                                                        text = result.clarificationQuestion,
                                                                        fontSize = 13.5.sp,
                                                                        fontWeight = FontWeight.Medium,
                                                                        color = PineInk
                                                                    )
                                                                    GlassInput(
                                                                        value = clarificationAnswer,
                                                                        onValueChange = { clarificationAnswer = it },
                                                                        placeholder = Strings.get("intake_clarification_hint", language),
                                                                        minHeight = 44.dp
                                                                    )
                                                                    GlassButton(
                                                                        text = Strings.get("intake_clarification_submit", language),
                                                                        variant = GlassButtonVariant.SUBTLE,
                                                                        enabled = clarificationAnswer.isNotBlank() && !isAnalyzingProblem,
                                                                        height = 42.dp,
                                                                        modifier = Modifier.fillMaxWidth(),
                                                                        onClick = {
                                                                            isAnalyzingProblem = true
                                                                            coroutineScope.launch {
                                                                                val refined = if (onDetectCategory != null) {
                                                                                    onDetectCategory(problemPrompt, clarificationAnswer)
                                                                                } else {
                                                                                    CategoryDetectionRemoteService().detectCategory(problemPrompt, clarificationAnswer)
                                                                                }
                                                                                aiDetectionResult = refined
                                                                                problemPrompt = "$problemPrompt — $clarificationAnswer"
                                                                                clarificationAnswer = ""
                                                                                isAnalyzingProblem = false
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }

                                                            GlassButton(
                                                                text = Strings.get("continue_btn", language),
                                                                variant = GlassButtonVariant.PROMINENT,
                                                                trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .testTag("home_continue_ai_request_btn"),
                                                                onClick = {
                                                                    launchWithContext(
                                                                        categoryId = result.categoryId,
                                                                        problem = problemPrompt,
                                                                        asset = "",
                                                                        aiResult = result
                                                                    )
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // ================================================================
                                // Secondary Entry Points: 4 Consolidated Core Disciplines
                                // ================================================================
                                item {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        EditorialSectionHeader(
                                            title = Strings.get("home_secondary_verticals", language),
                                            modifier = Modifier.padding(bottom = 10.dp)
                                        )

                                        val coreVerticals = ServiceCatalog.categories.take(4)
                                        val rows = coreVerticals.chunked(2)
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            rows.forEach { rowItems ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    rowItems.forEach { item ->
                                                        BotanicalVerticalCard(
                                                            item = item,
                                                            language = language,
                                                            onClick = { launchWithContext(item.id) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    if (rowItems.size == 1) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // ================================================================
                                // Persistent Memory Peek (Grounded strictly in Completed Records)
                                // ================================================================
                                if (completedJobs.isNotEmpty()) {
                                    item {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            EditorialSectionHeader(
                                                title = Strings.get("my_home_title", language),
                                                actionText = Strings.get("view_all", language),
                                                onActionClick = { currentNavTab = "my_home" }
                                            )
                                            completedJobs.take(2).forEach { job ->
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = LinenWhite,
                                                    border = BorderStroke(1.dp, HairlineStone),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { currentNavTab = "my_home" }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(14.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = if (job.assetName.isNotBlank()) job.assetName else job.serviceTitle,
                                                                fontSize = 14.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = PineInk
                                                            )
                                                            Text(
                                                                text = "${job.selectedProviderName ?: Strings.get("my_home_technician_label", language)} · ${job.serviceTitle}",
                                                                fontSize = 12.sp,
                                                                color = SlateMoss,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        if (job.agreedPriceRs > 0) {
                                                            Text(
                                                                text = "Rs ${job.agreedPriceRs}",
                                                                fontSize = 13.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MossJade
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ================================================================
                // Customer Navigation Dock: Home · Activity · My Home · Profile
                // ================================================================
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    GlassDock(shape = RoundedCornerShape(24.dp)) {
                        ProfessionalBottomNavItem(
                            icon = Icons.Default.Home,
                            label = Strings.get("nav_home", language),
                            isActive = currentNavTab == "home",
                            onClick = { currentNavTab = "home" }
                        )
                        ProfessionalBottomNavItem(
                            icon = Icons.Default.Timeline,
                            label = Strings.get("nav_activity", language),
                            isActive = currentNavTab == "activity",
                            onClick = { currentNavTab = "activity" }
                        )
                        ProfessionalBottomNavItem(
                            icon = Icons.Default.Inventory2,
                            label = Strings.get("nav_my_home", language),
                            isActive = currentNavTab == "my_home",
                            onClick = { currentNavTab = "my_home" }
                        )
                        ProfessionalBottomNavItem(
                            icon = Icons.Default.Person,
                            label = Strings.get("nav_profile", language),
                            isActive = currentNavTab == "profile",
                            onClick = { currentNavTab = "profile" }
                        )
                    }
                }
            }
        }
    }
}

private fun formatLifecycleHeadline(status: String, language: AppLanguage): String {
    return when (status.uppercase()) {
        "SEARCHING" -> Strings.get("stage_requested", language)
        "ACCEPTED" -> Strings.get("stage_assigned", language)
        "ON_THE_WAY" -> Strings.get("stage_on_the_way", language)
        "ARRIVED" -> Strings.get("stage_arrived", language)
        "IN_PROGRESS" -> Strings.get("stage_in_progress", language)
        "AWAITING_CUSTOMER_CONFIRMATION" -> Strings.get("stage_awaiting_confirm", language)
        "COMPLETED" -> Strings.get("stage_completed", language)
        else -> status
    }
}

@Composable
private fun BotanicalVerticalCard(
    item: ServiceCategoryItem,
    language: AppLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        label = "vertical_press"
    )

    val label = when (item.id.lowercase()) {
        "plumbing" -> Strings.get("vertical_plumbing", language)
        "electrical" -> Strings.get("vertical_electrical", language)
        "ac_repair" -> Strings.get("vertical_ac_repair", language)
        "appliance_repair" -> Strings.get("vertical_appliance_repair", language)
        else -> Strings.get(item.nameKey, language)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
        shadowElevation = 0.5.dp,
        modifier = modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("cat_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(ForestContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getCategoryVectorIcon(item.id),
                    contentDescription = label,
                    tint = ForestPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PineInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Rs ${item.priceMin}+",
                    fontSize = 11.5.sp,
                    color = SlateMoss,
                    maxLines = 1
                )
            }
        }
    }
}

fun getCategoryVectorIcon(id: String): ImageVector {
    return when (id.lowercase()) {
        "dry_cleaning", "laundry" -> Icons.Default.Iron
        "cleaning" -> Icons.Default.CleaningServices
        "ac_repair", "ac", "ac_climate" -> Icons.Default.AcUnit
        "appliance_repair", "appliances" -> Icons.Default.Kitchen
        "car_care", "car" -> Icons.Default.DirectionsCar
        "plumbing" -> Icons.Default.Plumbing
        "electrical" -> Icons.Default.ElectricBolt
        "painting" -> Icons.Default.FormatPaint
        "carpentry" -> Icons.Default.Build
        else -> Icons.Default.Handyman
    }
}

fun getCategoryTint(id: String): Color {
    return when (id.lowercase()) {
        "plumbing" -> ForestPrimary
        "electrical" -> CedarAmber
        "ac_repair", "ac_climate" -> MossJade
        else -> SageSecondary
    }
}

@Composable
fun ProfessionalCategoryCard(
    item: ServiceCategoryItem,
    language: AppLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BotanicalVerticalCard(
        item = item,
        language = language,
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
fun ProfessionalBottomNavItem(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (isActive) {
                    Modifier.background(ForestContainer)
                } else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) ForestPrimary else MutedLichen,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isActive) ForestPrimary else MutedLichen,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CustomerHelpSupportView(
    language: AppLanguage,
    onReportIssue: (category: String, description: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedFaqIndex by remember { mutableStateOf<Int?>(null) }
    var selectedCategory by remember { mutableStateOf("Quality of Work") }
    var issueDescription by remember { mutableStateOf("") }
    var showSuccessBanner by remember { mutableStateOf(false) }

    val faqItems = remember(language) {
        listOf(
            Pair(
                if (language == AppLanguage.URDU) "سروس کی درخواست کیسے کی جاتی ہے؟" else "How do I request a service?",
                if (language == AppLanguage.URDU)
                    "ہوم اسکرین پر اپنا مسئلہ لکھیں یا شعبہ منتخب کریں، وقت اور پتہ درج کریں، اور تصدیق شدہ ماہرین کی پیشکشیں دیکھیں۔"
                else
                    "Describe your problem naturally on Home or pick a vertical, choose your urgency and schedule, then review before finding specialists."
            ),
            Pair(
                if (language == AppLanguage.URDU) "معائنہ اور قیمت کی منظوری کیسے کام کرتی ہے؟" else "How do diagnostic quotes work?",
                if (language == AppLanguage.URDU)
                    "اگر معائنہ درکار ہو تو کاریگر موقع پر دیکھ کر قیمت بھیجتا ہے؛ کام شروع ہونے سے پہلے آپ کی منظوری ضروری ہے۔"
                else
                    "For diagnostic visits, a verified technician inspects on-site and submits a repair quote that proceeds only after your explicit approval."
            ),
            Pair(
                if (language == AppLanguage.URDU) "ادائیگی کیسے کی جاتی ہے؟" else "How does payment work?",
                Strings.get("cash_on_completion", language)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        EditorialSectionHeader(
            title = Strings.get("help_and_support", language)
        )

        faqItems.forEachIndexed { idx, (q, a) ->
            val expanded = expandedFaqIndex == idx
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LinenWhite,
                border = BorderStroke(1.dp, HairlineStone),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedFaqIndex = if (expanded) null else idx }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = q,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PineInk,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = SlateMoss
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(
                            text = a,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = SlateMoss,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SupportAgent,
                        contentDescription = null,
                        tint = ForestPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Strings.get("report_an_issue", language),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PineInk
                    )
                }

                GlassInput(
                    value = issueDescription,
                    onValueChange = { issueDescription = it },
                    placeholder = Strings.get("tell_us_more", language),
                    singleLine = false,
                    minHeight = 80.dp
                )

                PrimaryCtaButton(
                    text = Strings.get("submit_report", language),
                    enabled = issueDescription.isNotBlank(),
                    onClick = {
                        onReportIssue(selectedCategory, issueDescription)
                        issueDescription = ""
                        showSuccessBanner = true
                    }
                )

                if (showSuccessBanner) {
                    Text(
                        text = if (language == AppLanguage.URDU) "آپ کی رپورٹ موصول ہو گئی ہے۔" else "Support request logged.",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MossJade
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(100.dp))
    }
}
