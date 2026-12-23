package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import java.text.NumberFormat
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Work
import androidx.compose.foundation.lazy.LazyRow
import com.example.data.remote.ProviderDashboardSummary
import com.example.data.remote.ProviderRankedOpportunity
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.example.ui.components.CounterOfferBottomSheet
import com.example.ui.components.HomEaseCommunicationBar
import com.example.ui.components.HomEaseConfirmationDialog
import com.example.ui.components.HomEaseFeedbackBanner
import com.example.ui.components.HomEaseModalTone
import com.example.ui.components.JobWonCelebrationDialog
import com.example.ui.theme.ConciergePeachSoft
import com.example.ui.theme.ConciergePeachText
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.data.db.ServiceRequestEntity
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.UserRole
import com.example.ui.components.BookingModelBadge
import com.example.ui.components.CategoryVectorEmblem
import com.example.ui.components.ConciergeHorizontalProgress
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassBadgeTone
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonVariant
import com.example.ui.components.GlassDock
import com.example.ui.components.GlassSwitch
import com.example.ui.components.HomEaseTopBar
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.JobCancellationDialog
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.ProviderCompleteConfirmationDialog
import com.example.ui.components.ServiceLifecycleTimeline
import com.example.ui.components.getCategoryIcon
import com.example.ui.theme.ConciergePeach
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.HomEaseUiFont
import com.example.ui.theme.LinenWhite
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.OatGround
import com.example.ui.theme.PineInk
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SageTintSurface
import com.example.ui.theme.SlateMoss
import com.example.ui.theme.homEaseFontFor
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.BorderStroke
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.DeepIndigoContainer
import com.example.ui.theme.GlassContentBackdropBox
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.ui.theme.StatusYellowContainer
import com.example.ui.theme.SurfaceVariantLight
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextSlateMuted
import com.example.ui.theme.LiquidAmbientCanvas
import com.example.ui.theme.liquidGlassCard
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.AppleSystemGreen
import com.example.ui.theme.AppleSystemGreenContainer
import com.example.ui.theme.AppleSystemOrange
import com.example.ui.theme.AppleSystemOrangeDark
import com.example.ui.theme.AppleSystemOrangeContainer
import com.example.ui.theme.AppleSystemIndigo
import com.example.ui.theme.AppleSystemTeal
import com.example.ui.theme.AppleLabelPrimary
import com.example.ui.theme.AppleLabelSecondary

@Composable
fun ProviderHomeScreen(
    provider: UserEntity,
    incomingJobs: List<ServiceRequestEntity>,
    activeJob: ServiceRequestEntity?,
    pastJobs: List<ServiceRequestEntity> = emptyList(),
    completedJobs: List<ServiceRequestEntity>,
    language: AppLanguage,
    isRefreshingStatus: Boolean = false,
    statusCheckMessage: String? = null,
    providerActionError: String? = null,
    onClearProviderActionError: () -> Unit = {},
    providerActionNotice: String? = null,
    onClearProviderActionNotice: () -> Unit = {},
    rejectionReason: String? = null,
    submittedOffersByJobId: Map<String, com.example.data.db.JobOfferEntity> = emptyMap(),
    onEditRejectedApplication: () -> Unit = {},
    onWithdrawOffer: (com.example.data.db.JobOfferEntity) -> Unit = {},
    onAcceptHomeaseCounteroffer: (com.example.data.db.JobOfferEntity) -> Unit = {},
    onDeclineHomeaseCounteroffer: (com.example.data.db.JobOfferEntity) -> Unit = {},
    onReviseHomeaseCounteroffer: (ServiceRequestEntity, com.example.data.db.JobOfferEntity, Int, String?) -> Unit = { _, _, _, _ -> },
    onToggleRole: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleOnline: (Boolean) -> Unit,
    onCheckVerificationStatus: () -> Unit = {},
    onClearStatusMessage: () -> Unit = {},
    onAcceptJob: (ServiceRequestEntity) -> Unit,
    onRejectJob: (ServiceRequestEntity) -> Unit,
    onCounterJob: (ServiceRequestEntity, Int, String?) -> Unit,
    onStartTrip: (ServiceRequestEntity) -> Unit = {},
    onArrived: (ServiceRequestEntity) -> Unit = {},
    onStartWork: (ServiceRequestEntity) -> Unit = {},
    onSubmitQuote: (ServiceRequestEntity, Int) -> Unit = { _, _ -> },
    onCompleteActiveJob: (Long) -> Unit,
    onOpenChat: (ServiceRequestEntity) -> Unit = {},
    onStartCall: (ServiceRequestEntity) -> Unit = {},
    onUpdateProfile: (
        name: String,
        cityArea: String,
        categoriesCsv: String,
        yearsExperience: String,
        serviceRadiusKm: Int,
        bio: String,
        shopName: String,
        payoutMethod: String,
        payoutAccountNumber: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    jobWonConfirmation: ServiceRequestEntity? = null,
    onDismissJobWonConfirmation: () -> Unit = {},
    onCancelJob: (ServiceRequestEntity, String) -> Unit = { _, _ -> },
    onOpenLiquidGlassShowcase: () -> Unit = {},
    onLogout: () -> Unit = {},
    onDeleteAccount: ((String?) -> Unit) -> Unit = { cb -> cb("Account deletion unavailable right now.") },
    dashboardSummary: ProviderDashboardSummary? = null,
    rankedOpportunities: List<ProviderRankedOpportunity> = emptyList(),
    selectedOpportunityFilter: String = "all",
    onSelectOpportunityFilter: (String) -> Unit = {},
    onOpenProviderCopilot: (String?, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val workListState = rememberLazyListState()
    val isOnline = provider.isOnline
    var counterTargetJob by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var counterPriceInput by remember { mutableStateOf("") }
    var counterNoteInput by remember { mutableStateOf("") }
    var showCompleteConfirmation by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var currentNavTab by remember { mutableStateOf("jobs") }
    var selectedJobsFilter by remember { mutableStateOf(ProviderJobsFilter.ACTIVE) }
    val providerStatusUpper = provider.status.uppercase()
    val isApproved = providerStatusUpper == "APPROVED" || providerStatusUpper == "ACTIVE"

    val onlinePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onToggleOnline(true)
    }
    var showLocationPermissionExplanation by remember { mutableStateOf(false) }
    var pendingTripJob by remember { mutableStateOf<ServiceRequestEntity?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        pendingTripJob?.let { job ->
            onStartTrip(job)
            pendingTripJob = null
        }
    }

    if (counterTargetJob != null) {
        val job = counterTargetJob!!
        val existingOffer = job.remoteId?.let { submittedOffersByJobId[it] }
        CounterOfferBottomSheet(
            job = job,
            initialPriceInput = counterPriceInput,
            initialNoteInput = counterNoteInput,
            isRevision = existingOffer != null,
            language = language,
            inputTestTag = "counter_price_input",
            onDismiss = {
                counterTargetJob = null
                counterNoteInput = ""
            },
            onSubmit = { price, note ->
                if (existingOffer?.negotiationState == "homease_counter_sent") {
                    onReviseHomeaseCounteroffer(job, existingOffer, price, note)
                } else {
                    onCounterJob(job, price, note)
                }
                counterTargetJob = null
                counterNoteInput = ""
            }
        )
    }

    if (showCompleteConfirmation && activeJob != null) {
        ProviderCompleteConfirmationDialog(
            jobTitle = activeJob.serviceTitle,
            language = language,
            onConfirm = {
                showCompleteConfirmation = false
                onCompleteActiveJob(activeJob.id)
            },
            onDismiss = {
                showCompleteConfirmation = false
            }
        )
    }

    if (showCancelDialog && activeJob != null) {
        JobCancellationDialog(
            role = UserRole.PROVIDER,
            language = language,
            onDismiss = { showCancelDialog = false },
            onConfirm = { reason ->
                showCancelDialog = false
                onCancelJob(activeJob, reason)
            }
        )
    }

    if (jobWonConfirmation != null) {
        JobWonCelebrationDialog(
            job = jobWonConfirmation,
            language = language,
            onDismiss = onDismissJobWonConfirmation
        )
    }

    if (showLocationPermissionExplanation && pendingTripJob != null) {
        HomEaseConfirmationDialog(
            title = if (language == AppLanguage.URDU) "لائیو لوکیشن شیئرنگ" else "Live Location Sharing",
            message = if (language == AppLanguage.URDU)
                "کسٹمر کو آپ کے سفر کی لائیو ٹریکنگ دکھانے کے لیے، ہوم ایز آپ کی لوکیشن کو پس منظر میں شیئر کرے گا۔ ٹریکنگ کے دوران ایک مستقل نوٹیفکیشن ظاہر رہے گا، اور آپ کے پہنچنے پر ٹریکنگ خود بخود بند ہو جائے گی۔"
            else
                "To share live arrival progress with the customer, HomEase shares your location while you are on the way. Location sharing stops immediately when you tap Arrived.",
            language = language,
            tone = HomEaseModalTone.Primary,
            icon = Icons.Default.NearMe,
            confirmText = if (language == AppLanguage.URDU) "اجازت دیں اور شروع کریں" else "Allow & Start Trip",
            dismissText = Strings.get("cancel", language),
            onDismiss = {
                showLocationPermissionExplanation = false
                pendingTripJob = null
            },
            onConfirm = {
                showLocationPermissionExplanation = false
                val perms = mutableListOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    perms.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                locationPermissionLauncher.launch(perms.toTypedArray())
            }
        )
    }

    LiquidAmbientCanvas {
        Scaffold(
            topBar = {
                HomEaseTopBar(
                    currentRole = UserRole.PROVIDER,
                    language = language,
                    onToggleRole = onToggleRole,
                    onToggleLanguage = onToggleLanguage,
                    userAvatar = provider.profilePhotoUri ?: "👤",
                    onLogout = onLogout,
                    onOpenProfile = { currentNavTab = "profile" },
                    onOpenGlassLab = onOpenLiquidGlassShowcase
                )
            },
            containerColor = Color.Transparent
        ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            GlassContentBackdropBox(modifier = Modifier.fillMaxSize()) {
            when (currentNavTab) {
                "bookings" -> {
                    Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                        val mergedJobs = remember(activeJob, pastJobs, completedJobs) {
                            (listOfNotNull(activeJob) + pastJobs + completedJobs).distinctBy { it.id }
                        }
                        val availableById = remember(incomingJobs) {
                            incomingJobs.mapNotNull { j -> j.remoteId?.let { id -> id to j } }.toMap()
                        }
                        ProviderBookingsView(
                            allJobs = mergedJobs,
                            language = language,
                            selectedFilter = selectedJobsFilter,
                            onSelectFilter = { selectedJobsFilter = it },
                            submittedOffersByJobId = submittedOffersByJobId,
                            availableJobsById = availableById,
                            onAcceptHomeaseCounteroffer = onAcceptHomeaseCounteroffer,
                            onDeclineHomeaseCounteroffer = onDeclineHomeaseCounteroffer,
                            onNavigateToWork = { currentNavTab = "jobs" }
                        )
                    }
                }
                "profile" -> {
                    Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                        ProviderProfileView(
                            user = provider,
                            language = language,
                            onToggleRole = onToggleRole,
                            onToggleLanguage = onToggleLanguage,
                            onCheckVerificationStatus = onCheckVerificationStatus,
                            onSaveProfile = onUpdateProfile,
                            onLogout = onLogout,
                            onDeleteAccount = onDeleteAccount
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = workListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = innerPadding.calculateTopPadding() + 12.dp,
                            bottom = 125.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
            // Concierge Operations Dispatch Header + Availability Pill
            item {
                val workHeadline = when {
                    activeJob?.status.equals("ACCEPTED", true) -> if (language == AppLanguage.URDU) "روانگی کے لیے تیار" else "Assigned visit"
                    activeJob?.status.equals("ON_THE_WAY", true) -> if (language == AppLanguage.URDU) "راستے میں ہیں" else "On the way"
                    activeJob?.status.equals("ARRIVED", true) && (activeJob?.quotedRepairPriceRs ?: 0) > 0 && activeJob?.quoteApprovedAt == null ->
                        if (language == AppLanguage.URDU) "منظوری کا انتظار" else "Awaiting approval"
                    activeJob?.status.equals("ARRIVED", true) -> if (language == AppLanguage.URDU) "پہنچ چکے ہیں" else "On site"
                    activeJob?.status.equals("IN_PROGRESS", true) -> if (language == AppLanguage.URDU) "مرمت جاری ہے" else "Repair in progress"
                    activeJob?.status.equals("AWAITING_CUSTOMER_CONFIRMATION", true) -> if (language == AppLanguage.URDU) "کسٹمر کی تصدیق کا انتظار" else "Work submitted"
                    incomingJobs.isNotEmpty() -> if (language == AppLanguage.URDU) "نئی وزٹ درخواستیں" else "New visit requests"
                    else -> if (language == AppLanguage.URDU) "اس وقت کوئی کام نہیں" else "No active jobs"
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (language == AppLanguage.URDU) "ٹیکنیشن · کام" else "TECHNICIAN · WORK",
                            fontFamily = HomEaseUiFont,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeQuiet,
                            letterSpacing = 0.8.sp
                        )
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!isRefreshingStatus) onCheckVerificationStatus()
                            },
                            shape = CircleShape,
                            color = ConciergePineSoft,
                            border = androidx.compose.foundation.BorderStroke(1.dp, ConciergePine.copy(alpha = 0.2f)),
                            modifier = Modifier.testTag("provider_refresh_ping_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isRefreshingStatus) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = ConciergePine
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh status and jobs",
                                        tint = ConciergePine,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = if (isRefreshingStatus) {
                                        if (language == AppLanguage.URDU) "تازہ ہو رہا ہے" else "Syncing..."
                                    } else {
                                        if (language == AppLanguage.URDU) "تازہ کریں" else "Refresh"
                                    },
                                    fontFamily = HomEaseUiFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine
                                )
                            }
                        }
                    }
                    Text(
                        text = workHeadline,
                        fontFamily = homEaseFontFor(language, display = true),
                        fontSize = 31.sp,
                        lineHeight = 36.sp,
                        fontWeight = if (language == AppLanguage.URDU) FontWeight.Bold else FontWeight.ExtraBold,
                        color = ConciergeInk
                    )

                    // Unified Availability Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ConciergeCard,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isOnline) ConciergePine.copy(alpha = 0.28f) else ConciergeHairline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (isOnline) MossJadeContainer else ConciergeTint),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(if (isOnline) MossJade else ConciergeQuiet.copy(alpha = 0.45f))
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (isOnline) Strings.get("online", language) else Strings.get("offline", language),
                                        fontFamily = HomEaseUiFont,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ConciergeInk
                                    )
                                    Text(
                                        text = if (isOnline) Strings.get("ready_for_jobs", language) else Strings.get("switch_on_to_get_jobs", language),
                                        fontFamily = HomEaseUiFont,
                                        fontSize = 12.5.sp,
                                        color = ConciergeQuiet,
                                        maxLines = 2
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            GlassSwitch(
                                checked = isOnline,
                                onCheckedChange = { next ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (next) {
                                        val needed = buildList {
                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                            }
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                            ) {
                                                add(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                        if (needed.isNotEmpty()) {
                                            onlinePermissionLauncher.launch(needed.toTypedArray())
                                        } else {
                                            onToggleOnline(true)
                                        }
                                    } else {
                                        onToggleOnline(false)
                                    }
                                },
                                modifier = Modifier.testTag("provider_online_switch")
                            )
                        }
                    }

                    // Concierge Verification Status Strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isApproved -> MossJadeContainer
                            providerStatusUpper in setOf("REJECTED", "SUSPENDED") -> MadderClayContainer
                            else -> CedarAmberContainer
                        },
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            when {
                                isApproved -> MossJade.copy(alpha = 0.24f)
                                providerStatusUpper in setOf("REJECTED", "SUSPENDED") -> MadderClay.copy(alpha = 0.28f)
                                else -> CedarAmber.copy(alpha = 0.26f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isApproved) Icons.Default.CheckCircle else Icons.Default.HourglassTop,
                                contentDescription = null,
                                tint = when {
                                    isApproved -> MossJade
                                    providerStatusUpper in setOf("REJECTED", "SUSPENDED") -> MadderClay
                                    else -> CedarAmber
                                },
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isApproved -> if (language == AppLanguage.URDU) "حیثیت: تصدیق شدہ کاریگر" else "Status: Approved & Verified"
                                    providerStatusUpper == "REJECTED" -> if (language == AppLanguage.URDU) "درخواست مسترد ہو گئی" else "Status: Needs Resubmission"
                                    providerStatusUpper == "SUSPENDED" -> if (language == AppLanguage.URDU) "اکاؤنٹ معطل ہے" else "Status: Account Suspended"
                                    else -> if (language == AppLanguage.URDU) "حیثیت: جائزہ جاری ہے" else "Status: Under Review"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isApproved -> MossJade
                                    providerStatusUpper in setOf("REJECTED", "SUSPENDED") -> MadderClay
                                    else -> CedarAmber
                                },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { if (!isRefreshingStatus) onCheckVerificationStatus() },
                                modifier = Modifier.size(26.dp).testTag("provider_status_refresh_btn")
                            ) {
                                if (isRefreshingStatus) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = if (isApproved) MossJade else CedarAmber
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh verification status",
                                        tint = if (isApproved) MossJade else CedarAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isApproved && !statusCheckMessage.isNullOrBlank()) {
                        HomEaseFeedbackBanner(
                            message = statusCheckMessage,
                            tone = HomEaseModalTone.Success,
                            onDismiss = onClearStatusMessage
                        )
                    }
                }
            }

            // Voice-First Provider Copilot Launcher Card (flush 16.dp alignment)
            item {
                val ur = language == AppLanguage.URDU
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ConciergePine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("provider_copilot_launcher_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (ur) "پرووائیڈر کوپائلٹ (آواز اور ٹیکسٹ)" else "Provider Copilot · Voice & Text",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isApproved) {
                                    if (ur) "بول کر کام دیکھیں، بولی لگائیں یا اسٹیٹس اپ ڈیٹ کریں" else "Speak in Urdu or English to browse jobs, bid, or update milestones"
                                } else {
                                    if (ur) "تصدیق اور کمی کے بارے میں اردو/انگریزی میں پوچھیں" else "Ask in Urdu or English about onboarding checklist & review status"
                                },
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenProviderCopilot(null, true)
                            },
                            shape = CircleShape,
                            color = ConciergePeach,
                            modifier = Modifier
                                .size(46.dp)
                                .testTag("provider_copilot_mic_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Mic, contentDescription = "Voice Copilot", tint = PineInk, modifier = Modifier.size(21.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { onOpenProviderCopilot(null, false) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.42f)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("provider_copilot_open_btn")
                        ) {
                            Text(if (ur) "کھولیں" else "Open", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Case A: PROVIDER IS UNAPPROVED / PENDING / REJECTED / SUSPENDED
            if (!isApproved) {
                item {
                    PendingProviderVerificationCard(
                        provider = provider,
                        language = language,
                        rejectionReason = rejectionReason,
                        isRefreshingStatus = isRefreshingStatus,
                        statusCheckMessage = statusCheckMessage,
                        onCheckVerificationStatus = onCheckVerificationStatus,
                        onEditRejectedApplication = onEditRejectedApplication,
                        onClearStatusMessage = onClearStatusMessage
                    )
                }
            } else {
                // Case B: PROVIDER IS APPROVED -> Show Action Notice, Active Job & Job Requests
                if (!providerActionNotice.isNullOrBlank()) {
                    item {
                        HomEaseFeedbackBanner(
                            message = providerActionNotice,
                            tone = HomEaseModalTone.Success,
                            onDismiss = onClearProviderActionNotice,
                            testTag = "provider_action_notice_banner"
                        )
                    }
                }

                val summaryCard: @Composable () -> Unit = {
                    val ur = language == AppLanguage.URDU
                    val ds = dashboardSummary
                    val completedVal = ds?.earnings?.completedAgreedValueRs ?: completedJobs.sumOf {
                        if (it.agreedPriceRs > 0) it.agreedPriceRs.toLong() else it.budgetRs.toLong()
                    }
                    val awaitingVal = ds?.earnings?.awaitingConfirmationValueRs
                        ?: (if (activeJob?.status.equals("AWAITING_CUSTOMER_CONFIRMATION", true)) activeJob?.agreedPriceRs?.toLong() ?: 0L else 0L)
                    val newCount = incomingJobs.size
                    val todayCount = ds?.schedule?.todayAssignedCount ?: if (activeJob != null) 1 else 0
                    val upcomingCount = ds?.schedule?.upcomingScheduledCount ?: 0
                    val pendingOffersCount = ds?.pendingOffersCount ?: submittedOffersByJobId.size
                    val completedCount = ds?.schedule?.completedCount ?: completedJobs.size
                    val ratingVal = ds?.avgRating ?: provider.avgRating
                    val ratingCount = ds?.ratingCount ?: 0
                    val hasGps = ds?.hasGpsFix ?: (provider.lat != null && provider.lng != null)

                    val fmtCompleted = NumberFormat.getNumberInstance(Locale.US).format(completedVal)
                    val fmtAwaiting = NumberFormat.getNumberInstance(Locale.US).format(awaitingVal)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_metrics_summary_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Hero Deep Forest Agreed Value Card
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ConciergePine,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (ur) "آپ کا کاروباری خلاصہ" else "OPERATIONS & AGREED VALUE",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White.copy(alpha = 0.78f),
                                        letterSpacing = 0.7.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = if (hasGps) {
                                                    if (ur) "GPS فعال" else "GPS Live"
                                                } else {
                                                    if (ur) "GPS سست" else "GPS Idle"
                                                },
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (hasGps) ConciergePeach else Color.White.copy(alpha = 0.75f),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = if (ratingCount > 0) {
                                                    String.format(Locale.US, "★ %.1f (%d)", ratingVal, ratingCount)
                                                } else {
                                                    if (ur) "نیا کاریگر" else "New pro"
                                                },
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = if (ur) "مکمل شدہ طے رقم" else "Completed Agreed Value",
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.76f)
                                        )
                                        Text(
                                            text = "Rs $fmtCompleted",
                                            fontFamily = HomEaseDisplayFont,
                                            fontSize = 28.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
                                        )
                                    }

                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedJobsFilter = ProviderJobsFilter.ACTIVE
                                            currentNavTab = "bookings"
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.12f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text(
                                                text = if (ur) "تصدیق کا انتظار" else "Awaiting Confirm",
                                                fontSize = 10.5.sp,
                                                color = Color.White.copy(alpha = 0.75f)
                                            )
                                            Text(
                                                text = "Rs $fmtAwaiting",
                                                fontFamily = HomEaseDisplayFont,
                                                fontSize = 16.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = ConciergePeach
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = if (ur) "صرف طے شدہ بکنگ رقم؛ ایپ میں نقد ادائیگی کی تصدیق شامل نہیں ہے۔"
                                    else "Agreed booking values only; in-app cash settlement is not tracked.",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }
                        }

                        // Compact, individually tappable operational metric tiles -> filtered views
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            data class OpMetricTile(
                                val count: Int,
                                val label: String,
                                val highlight: Boolean,
                                val onTap: () -> Unit
                            )

                            val tiles = listOf(
                                OpMetricTile(
                                    count = newCount,
                                    label = if (ur) "نئی" else "New",
                                    highlight = newCount > 0,
                                    onTap = {
                                        onSelectOpportunityFilter("all")
                                        coroutineScope.launch {
                                            workListState.animateScrollToItem(2)
                                        }
                                    }
                                ),
                                OpMetricTile(
                                    count = todayCount,
                                    label = if (ur) "آج" else "Today",
                                    highlight = todayCount > 0,
                                    onTap = {
                                        selectedJobsFilter = ProviderJobsFilter.TODAY
                                        currentNavTab = "bookings"
                                    }
                                ),
                                OpMetricTile(
                                    count = upcomingCount,
                                    label = if (ur) "آئندہ" else "Upcoming",
                                    highlight = false,
                                    onTap = {
                                        selectedJobsFilter = ProviderJobsFilter.UPCOMING
                                        currentNavTab = "bookings"
                                    }
                                ),
                                OpMetricTile(
                                    count = pendingOffersCount,
                                    label = if (ur) "پیشکش" else "Offers",
                                    highlight = pendingOffersCount > 0,
                                    onTap = {
                                        selectedJobsFilter = ProviderJobsFilter.OFFERS
                                        currentNavTab = "bookings"
                                    }
                                ),
                                OpMetricTile(
                                    count = completedCount,
                                    label = if (ur) "مکمل" else "Done",
                                    highlight = false,
                                    onTap = {
                                        selectedJobsFilter = ProviderJobsFilter.COMPLETED
                                        currentNavTab = "bookings"
                                    }
                                )
                            )

                            tiles.forEach { tile ->
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tile.onTap()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = ConciergeCard,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (tile.highlight) ConciergePine.copy(alpha = 0.25f) else ConciergeHairline
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${tile.count}",
                                            fontFamily = HomEaseDisplayFont,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (tile.highlight) ConciergePine else ConciergeInk,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = tile.label,
                                            fontFamily = HomEaseUiFont,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ConciergeQuiet,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val newRequestsSection: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (language == AppLanguage.URDU) "نئی درخواستیں" else "NEW REQUESTS",
                                fontFamily = HomEaseUiFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergeQuiet,
                                letterSpacing = 0.7.sp
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (incomingJobs.isNotEmpty()) ConciergePineSoft else ConciergeTint,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (incomingJobs.isNotEmpty()) ConciergePine.copy(alpha = 0.2f) else ConciergeHairline
                                )
                            ) {
                                Text(
                                    text = "${incomingJobs.size} ${if (language == AppLanguage.URDU) "دستیاب" else "Available"}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (incomingJobs.isNotEmpty()) ConciergePine else ConciergeQuiet,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        val filterOptions = listOf(
                            "all" to if (language == AppLanguage.URDU) "سب" else "All",
                            "nearest" to if (language == AppLanguage.URDU) "قریب ترین" else "Nearest",
                            "today" to if (language == AppLanguage.URDU) "آج" else "Today",
                            "tomorrow" to if (language == AppLanguage.URDU) "کل" else "Tomorrow",
                            "urgent" to if (language == AppLanguage.URDU) "فوری" else "Urgent"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filterOptions) { (key, label) ->
                                val selected = selectedOpportunityFilter == key
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectOpportunityFilter(key)
                                    },
                                    shape = CircleShape,
                                    color = if (selected) ConciergePine else ConciergeCard,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (selected) ConciergePine else ConciergeHairline
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = HomEaseUiFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White else ConciergeQuiet,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        val rankedMap = rankedOpportunities.associateBy { it.id }
                        val displayJobs = if (rankedOpportunities.isNotEmpty() && selectedOpportunityFilter != "all") {
                            val rankedIds = rankedOpportunities.map { it.id }.toSet()
                            incomingJobs.filter { it.remoteId in rankedIds }
                        } else {
                            incomingJobs
                        }

                        if (!isOnline && displayJobs.isEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = ConciergeCard,
                                border = androidx.compose.foundation.BorderStroke(1.dp, ConciergeHairline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(ConciergeTint),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.HourglassTop, contentDescription = null, tint = ConciergeQuiet, modifier = Modifier.size(20.dp))
                                    }
                                    Text(
                                        text = if (language == AppLanguage.URDU) "آپ اس وقت آف لائن ہیں" else "You're currently offline",
                                        color = ConciergeInk,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (language == AppLanguage.URDU) "اپنے دائرہ کار میں کام کی درخواستیں دیکھنے کے لیے اوپر آن لائن سوئچ آن کریں۔"
                                        else "Switch Online above to start receiving matching service requests within your radius.",
                                        color = ConciergeQuiet,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else if (displayJobs.isEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = ConciergeCard,
                                border = androidx.compose.foundation.BorderStroke(1.dp, ConciergeHairline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(ConciergePineSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Radar, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(20.dp))
                                    }
                                    Text(
                                        text = if (language == AppLanguage.URDU) "اس وقت کوئی نئی درخواست نہیں" else "No matching requests in your radius",
                                        color = ConciergeInk,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (language == AppLanguage.URDU) "آن لائن رہیں — نئی درخواستیں فوری یہاں ظاہر ہوں گی۔"
                                        else "Stay online — incoming requests will ping and appear here automatically.",
                                        color = ConciergeQuiet,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                displayJobs.forEach { job ->
                                    val submittedOffer = job.remoteId?.let { submittedOffersByJobId[it] }
                                    val rankedMeta = job.remoteId?.let { rankedMap[it] }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        rankedMeta?.matchReason?.let { reasonTxt ->
                                            Text(
                                                text = reasonTxt,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ConciergePine,
                                                modifier = Modifier.padding(horizontal = 2.dp)
                                            )
                                        }
                                        SimplifiedJobPingCard(
                                            job = job,
                                            language = language,
                                            providerLat = provider.lat,
                                            providerLng = provider.lng,
                                            submittedOffer = submittedOffer,
                                            onAccept = { onAcceptJob(job) },
                                            onReject = { onRejectJob(job) },
                                            onWithdrawOffer = { submittedOffer?.let { onWithdrawOffer(it) } },
                                            onAcceptHomeaseCounter = { submittedOffer?.let { onAcceptHomeaseCounteroffer(it) } },
                                            onDeclineHomeaseCounter = { submittedOffer?.let { onDeclineHomeaseCounteroffer(it) } },
                                            onCounter = {
                                                counterTargetJob = job
                                                val curPrice = submittedOffer?.let {
                                                    if (it.counterPriceRs > 0) it.counterPriceRs else it.offerPriceRs
                                                } ?: (job.budgetRs + 200)
                                                counterPriceInput = curPrice.toString()
                                                counterNoteInput = submittedOffer?.offerNote.orEmpty()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Error banner for action failures (e.g. job already claimed by another provider)
                if (!providerActionError.isNullOrBlank()) {
                    item {
                        HomEaseFeedbackBanner(
                            message = providerActionError,
                            tone = HomEaseModalTone.Destructive,
                            onDismiss = onClearProviderActionError
                        )
                    }
                }

                // Surface incoming requests ABOVE Operations summary when idle so new jobs show without scrolling
                if (incomingJobs.isNotEmpty() && activeJob == null) {
                    item { newRequestsSection() }
                }

                // Current Active Job (if any)
                if (activeJob != null) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = Strings.get("active_job", language).uppercase(),
                                fontFamily = HomEaseUiFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergePine,
                                letterSpacing = 0.7.sp
                            )

                            SimplifiedActiveJobCard(
                                job = activeJob,
                                language = language,
                                onStartTrip = {
                                    val hasFine = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasFine) {
                                        onStartTrip(activeJob)
                                    } else {
                                        pendingTripJob = activeJob
                                        showLocationPermissionExplanation = true
                                    }
                                },
                                onArrived = { onArrived(activeJob) },
                                onStartWork = { onStartWork(activeJob) },
                                onSubmitQuote = { priceRs -> onSubmitQuote(activeJob, priceRs) },
                                onComplete = { showCompleteConfirmation = true },
                                onOpenChat = { onOpenChat(activeJob) },
                                onStartCall = { onStartCall(activeJob) },
                                onCancelJob = { showCancelDialog = true }
                            )
                        }
                    }
                }

                item { summaryCard() }

                if (incomingJobs.isEmpty() || activeJob != null) {
                    item { newRequestsSection() }
                }
            }
        }
    }
    }
    }

            // Concierge Bottom Navigation Dock for Provider: Work · Jobs · Account
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(ConciergeCard)
                    .navigationBarsPadding()
            ) {
                GlassDock(shape = RoundedCornerShape(0.dp)) {
                    ProfessionalBottomNavItem(
                        icon = Icons.Default.Work,
                        label = Strings.get("nav_work", language),
                        isActive = currentNavTab == "jobs",
                        onClick = { currentNavTab = "jobs" }
                    )
                    ProfessionalBottomNavItem(
                        icon = Icons.Default.Assignment,
                        label = Strings.get("nav_jobs", language),
                        isActive = currentNavTab == "bookings",
                        onClick = { currentNavTab = "bookings" }
                    )
                    ProfessionalBottomNavItem(
                        icon = Icons.Default.Person,
                        label = Strings.get("nav_account", language),
                        isActive = currentNavTab == "profile",
                        onClick = { currentNavTab = "profile" }
                    )
                }
            }
        }
    }
}
}

/**
 * Clean, respectful Pending Verification screen for unapproved providers.
 * Strictly enforces that pending providers do NOT receive live job pings.
 */
@Composable
fun PendingProviderVerificationCard(
    provider: UserEntity,
    language: AppLanguage,
    rejectionReason: String? = null,
    isRefreshingStatus: Boolean = false,
    statusCheckMessage: String? = null,
    onCheckVerificationStatus: () -> Unit = {},
    onEditRejectedApplication: () -> Unit = {},
    onClearStatusMessage: () -> Unit = {}
) {
    val statusUpper = provider.status.uppercase()
    val isRejected = statusUpper == "REJECTED"
    val isSuspended = statusUpper == "SUSPENDED"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, if (isRejected || isSuspended) Color(0xFFFCA5A5) else BorderStroke)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(if (isRejected || isSuspended) Color(0xFFFEE2E2) else StatusYellowContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = if (isRejected || isSuspended) Color(0xFFDC2626) else Color(0xFFB45309),
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = when {
                    isRejected -> "Application Rejected"
                    isSuspended -> "Account Suspended"
                    else -> "Account Under Review"
                },
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = TextSlate
            )
            Text(
                text = when {
                    isRejected -> "درخواست مسترد کر دی گئی"
                    isSuspended -> "اکاؤنٹ عارضی طور پر معطل ہے"
                    else -> "اکاؤنٹ کی تصدیق جاری ہے"
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (isRejected || isSuspended) Color(0xFF991B1B) else DeepIndigo
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = when {
                    isRejected -> rejectionReason?.takeIf { it.isNotBlank() }
                        ?: "Your application needs corrections before approval. Update your documents or details and resubmit."
                    isSuspended -> rejectionReason?.takeIf { it.isNotBlank() }
                        ?: "Your provider account has been suspended by an administrator. Please contact HomEase Support."
                    else -> "Your profile, trade credentials, and CNIC are being verified by HomEase Admin. Verification normally completes in 24–48 hours."
                },
                fontSize = 14.sp,
                color = if (isRejected || isSuspended) Color(0xFF991B1B) else TextSlate,
                lineHeight = 20.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            if (isRejected) {
                Spacer(modifier = Modifier.height(14.dp))
                PrimaryCtaButton(
                    text = if (language == AppLanguage.URDU) "درخواست میں ترمیم اور دوبارہ جمع کریں" else "Edit & Resubmit Application",
                    onClick = onEditRejectedApplication,
                    backgroundColor = SoftOrange,
                    isProviderStyle = true,
                    testTag = "resubmit_provider_app_btn"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Verification notice pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceVariantLight)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = TextSlateMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "You'll start receiving nearby job requests as soon as verification completes.",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSlateMuted
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Registered details summary
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BackgroundLight)
                    .border(1.dp, BorderStroke, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = if (language == AppLanguage.URDU) "رجسٹرڈ معلومات:" else "Registered Information:",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeepIndigo
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = "• ${if (language == AppLanguage.URDU) "نام:" else "Name:"} ${provider.name}", fontSize = 13.sp, color = TextSlate)
                Text(text = "• ${if (language == AppLanguage.URDU) "فون:" else "Phone:"} ${provider.phone}", fontSize = 13.sp, color = TextSlate)
                Text(text = "• ${if (language == AppLanguage.URDU) "شعبہ:" else "Trade:"} ${provider.categoriesCsv.ifBlank { if (language == AppLanguage.URDU) "گھریلو خدمات" else "Household Services" }}", fontSize = 13.sp, color = TextSlate)
                Text(text = "• ${if (language == AppLanguage.URDU) "علاقہ:" else "Area:"} ${provider.cityArea} (${provider.serviceRadiusKm} km)", fontSize = 13.sp, color = TextSlate)
                if (provider.cnicNumber.isNotBlank()) {
                    Text(text = "• CNIC: ${provider.cnicNumber}", fontSize = 13.sp, color = TextSlate)
                }
            }

            if (isRefreshingStatus) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = DeepIndigo
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (language == AppLanguage.URDU) "سرور سے تصدیق کی جا رہی ہے..." else "Checking verification status with server...",
                        fontSize = 13.sp,
                        color = TextSlateMuted
                    )
                }
            }

            if (statusCheckMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                val isApprovedMessage = statusCheckMessage.contains("approved", ignoreCase = true)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isApprovedMessage) Color(0xFFF0FDF4) else Color(0xFFFEF3C7)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isApprovedMessage) Color(0xFF86EFAC) else Color(0xFFFDE68A)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isApprovedMessage) Icons.Default.CheckCircle else Icons.Default.Info,
                            contentDescription = null,
                            tint = if (isApprovedMessage) Color(0xFF16A34A) else Color(0xFFD97706),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = statusCheckMessage,
                            fontSize = 12.sp,
                            color = if (isApprovedMessage) Color(0xFF15803D) else Color(0xFF92400E),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            PrimaryCtaButton(
                text = if (isRefreshingStatus) {
                    if (language == AppLanguage.URDU) "چیک کیا جا رہا ہے..." else "Checking Server Status..."
                } else {
                    if (language == AppLanguage.URDU) "حیثیت دوبارہ چیک کریں" else "Check Verification Status"
                },
                onClick = {
                    if (!isRefreshingStatus) {
                        onClearStatusMessage()
                        onCheckVerificationStatus()
                    }
                },
                backgroundColor = DeepIndigo,
                isProviderStyle = true,
                testTag = "check_status_btn"
            )
        }
    }
}

/**
 * Noticeably simpler Job Ping Card designed for lower tech-fluency providers.
 * - Icon-first visual hierarchy
 * - Minimal text
 * - Large, prominent price offer
 * - Giant touch targets (54dp - 60dp height)
 */
@Composable
fun SimplifiedJobPingCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    providerLat: Double? = null,
    providerLng: Double? = null,
    submittedOffer: com.example.data.db.JobOfferEntity? = null,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onWithdrawOffer: () -> Unit = {},
    onAcceptHomeaseCounter: () -> Unit = {},
    onDeclineHomeaseCounter: () -> Unit = {},
    onCounter: () -> Unit
) {
    val distanceLabel = remember(providerLat, providerLng, job.lat, job.lng, job.distanceKm, job.proximitySource) {
        when {
            job.distanceKm != null && job.distanceKm > 0.0 ->
                String.format(java.util.Locale.US, "%.1f km", job.distanceKm)
            job.proximitySource.equals("service_area_fallback", ignoreCase = true) ->
                if (language == AppLanguage.URDU) "علاقائی مطابقت" else "Area match"
            providerLat != null && providerLng != null && job.lat != null && job.lng != null -> {
                val dLat = Math.toRadians(job.lat - providerLat)
                val dLng = Math.toRadians(job.lng - providerLng)
                val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                    Math.cos(Math.toRadians(providerLat)) * Math.cos(Math.toRadians(job.lat)) *
                    Math.sin(dLng / 2) * Math.sin(dLng / 2)
                val distKm = 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
                String.format(java.util.Locale.US, "%.1f km", distKm.coerceAtLeast(0.1))
            }
            else -> if (language == AppLanguage.URDU) "علاقائی مطابقت" else "Service area"
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_job_card_${job.id}")
            .liquidGlassCard(shape = RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Service Icon, Title, and Offer Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CategoryVectorEmblem(
                        categoryId = job.categoryId,
                        boxSize = 48.dp,
                        iconPadding = 9.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = job.serviceTitle,
                            fontFamily = HomEaseUiFont,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = ConciergeQuiet,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${job.cityArea} · $distanceLabel",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = ConciergeQuiet
                            )
                        }
                    }
                }

                // Price Display in Newsreader
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (job.bookingType == "diagnostic") "FEE" else "OFFER",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeQuiet,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Rs ${job.budgetRs}",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Medium,
                        color = ConciergePine
                    )
                }
            }

            val hapticCard = LocalHapticFeedback.current
            // 1. Cohesive Metadata Badges
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BookingModelBadge(bookingType = job.bookingType, language = language)
                GlassBadge(
                    text = if (job.dispatchMode.equals("fastest_available", true)) {
                        if (language == AppLanguage.URDU) "فوری قبول" else "Fastest available"
                    } else {
                        if (language == AppLanguage.URDU) "پیشکش موڈ" else "Compare offers"
                    },
                    tone = GlassBadgeTone.JADE
                )
                GlassBadge(
                    text = job.urgencyLevel.lowercase().replaceFirstChar { it.uppercase() },
                    tone = if (job.urgencyLevel.equals("URGENT", ignoreCase = true) || job.isSafetySensitive) GlassBadgeTone.GOLD else GlassBadgeTone.GRAY
                )
            }

            if (job.isSafetySensitive) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (language == AppLanguage.URDU) "⚠ فوری حفاظتی توجہ درکار" else "⚠ Safety-sensitive issue flagged",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = CedarAmber
                )
            }

            if (job.preferredSchedule.isNotBlank() && job.preferredSchedule != "Not specified") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${if (language == AppLanguage.URDU) "مطلوبہ وقت:" else "Timing:"} ${job.preferredSchedule}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ConciergeQuiet
                )
            }

            if (job.assetName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${Strings.get("intake_asset_label", language)}: ${job.assetName}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ConciergeQuiet
                )
            }

            if (job.description.isNotBlank() || !job.priorServiceContext.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ConciergeTint)
                        .border(1.dp, ConciergeHairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = Strings.get("provider_ai_brief", language).uppercase(),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeQuiet,
                        letterSpacing = 0.6.sp
                    )
                    if (job.description.isNotBlank()) {
                        Text(
                            text = job.description,
                            fontSize = 13.5.sp,
                            color = ConciergeInk,
                            lineHeight = 19.sp
                        )
                    }
                    if (!job.priorServiceContext.isNullOrBlank()) {
                        Text(
                            text = job.priorServiceContext,
                            fontSize = 12.sp,
                            color = ConciergePine,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Primary Evergreen Action Button
            val isFastest = job.dispatchMode.equals("fastest_available", ignoreCase = true)
            val hasHomeaseCounter = submittedOffer != null &&
                submittedOffer.negotiationState == "homease_counter_sent" &&
                (submittedOffer.homeaseCounterPriceRs ?: 0) > 0

            if (hasHomeaseCounter && submittedOffer != null) {
                val counterRs = submittedOffer.homeaseCounterPriceRs ?: job.budgetRs
                val originalAsk = if (submittedOffer.counterPriceRs > 0) submittedOffer.counterPriceRs else submittedOffer.offerPriceRs
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ConciergePineSoft,
                    border = androidx.compose.foundation.BorderStroke(1.25.dp, ConciergePine),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("homease_counteroffer_card_${job.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (language == AppLanguage.URDU) "ہوم ایز خودکار کاؤنٹر آفر" else "HOMEASE COUNTEROFFER",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ConciergePine,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "Rs $counterRs",
                                fontFamily = HomEaseDisplayFont,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergePine
                            )
                        }
                        Text(
                            text = if (language == AppLanguage.URDU) {
                                "کسٹمر کے Rs $counterRs بجٹ پر فوری کنفرمیشن دستیاب ہے (آپ کی پیشکش: Rs $originalAsk)"
                            } else {
                                "HomEase countered your Rs $originalAsk quote with Rs $counterRs. Accept now for instant confirmation."
                            },
                            fontSize = 12.5.sp,
                            color = ConciergeInk,
                            lineHeight = 18.sp
                        )
                        Button(
                            onClick = {
                                hapticCard.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAcceptHomeaseCounter()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("accept_homease_counter_btn_${job.id}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ConciergePine, contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (language == AppLanguage.URDU) "قبول کریں · Rs $counterRs" else "Accept Counteroffer · Rs $counterRs",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onCounter,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("revise_homease_counter_btn_${job.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ConciergePeachSoft, contentColor = ConciergePeachText)
                            ) {
                                Text(
                                    text = if (language == AppLanguage.URDU) "ترمیم کریں" else "Revise Offer",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = onDeclineHomeaseCounter,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("decline_homease_counter_btn_${job.id}"),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MadderClay.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MadderClay)
                            ) {
                                Text(
                                    text = if (language == AppLanguage.URDU) "مسترد کریں" else "Decline",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
            if (submittedOffer != null) {
                val offeredAmount = if (submittedOffer.counterPriceRs > 0) submittedOffer.counterPriceRs else submittedOffer.offerPriceRs
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MossJadeContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MossJade.copy(alpha = 0.24f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (language == AppLanguage.URDU) "آپ کی پیشکش: Rs $offeredAmount" else "Pending Offer Sent: Rs $offeredAmount",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MossJade
                        )
                        TextButton(onClick = onWithdrawOffer) {
                            Text(
                                text = if (language == AppLanguage.URDU) "واپس لیں" else "Withdraw",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MadderClay
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            val acceptCtaLabel = when {
                submittedOffer != null -> if (language == AppLanguage.URDU) "قیمت میں تبدیلی کریں" else "Revise Offer Price"
                isFastest -> if (language == AppLanguage.URDU) "فوری قبول کریں · Rs ${job.budgetRs}" else "Instant Accept · Rs ${job.budgetRs}"
                else -> if (language == AppLanguage.URDU) "پیشکش بھیجیں · Rs ${job.budgetRs}" else "Offer at Customer Budget · Rs ${job.budgetRs}"
            }
            Button(
                onClick = {
                    hapticCard.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (submittedOffer != null) onCounter() else onAccept()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("accept_job_btn_${job.id}"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ConciergePine,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = acceptCtaLabel,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Secondary Counter & Decline Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        hapticCard.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCounter()
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .height(44.dp)
                        .testTag("counter_job_btn_${job.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConciergePeachSoft,
                        contentColor = ConciergePeachText
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ConciergePeach.copy(alpha = 0.42f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Strings.get("counter_offer", language),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("reject_job_btn_${job.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ConciergeHairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ConciergeTint,
                        contentColor = ConciergeQuiet
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = Strings.get("decline_job", language),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            }
        }
    }
}

/**
 * Refined Active Job Workspace Card with labeled state progression, unified communication bar,
 * discreet overflow menu for destructive cancellation, and clean single primary CTA.
 */
@Composable
fun SimplifiedActiveJobCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onStartTrip: () -> Unit = {},
    onArrived: () -> Unit = {},
    onStartWork: () -> Unit = {},
    onSubmitQuote: (Int) -> Unit = {},
    onComplete: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onStartCall: () -> Unit = {},
    onCancelJob: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    var repairQuoteInput by remember(job.id) { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val statusUpper = job.status.uppercase()
    val canCancel = statusUpper in setOf("ACCEPTED", "ON_THE_WAY", "ARRIVED")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_active_job_card"),
        shape = RoundedCornerShape(22.dp),
        color = ConciergeCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, ConciergePine.copy(alpha = 0.25f)),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header: Status pill, Newsreader Price, Discreet Overflow Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (statusText, statusTint, statusBg) = when (statusUpper) {
                    "ON_THE_WAY" -> Triple(
                        if (language == AppLanguage.URDU) "راستے میں • لائیو شیئرنگ" else "ON THE WAY · LIVE",
                        ConciergePine,
                        ConciergePineSoft
                    )
                    "ARRIVED" -> Triple(
                        if (language == AppLanguage.URDU) "پتہ پر پہنچ چکے ہیں" else "ARRIVED ON SITE",
                        MossJade,
                        MossJadeContainer
                    )
                    "IN_PROGRESS" -> Triple(
                        if (language == AppLanguage.URDU) "کام جاری ہے" else "IN PROGRESS",
                        ConciergePeachText,
                        ConciergePeachSoft
                    )
                    "AWAITING_CUSTOMER_CONFIRMATION" -> Triple(
                        if (language == AppLanguage.URDU) "کسٹمر کی تصدیق کا انتظار" else "AWAITING CONFIRM",
                        CedarAmber,
                        CedarAmberContainer
                    )
                    else -> Triple(
                        if (language == AppLanguage.URDU) "روانگی کے لیے تیار" else "ASSIGNED VISIT",
                        ConciergePine,
                        ConciergePineSoft
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = statusBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, statusTint.copy(alpha = 0.24f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusTint)
                        )
                        Text(
                            text = statusText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusTint,
                            letterSpacing = 0.4.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val agreedOrBudget = if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs
                    val formattedPrice = NumberFormat.getNumberInstance(Locale.US).format(agreedOrBudget)
                    Text(
                        text = "Rs $formattedPrice",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Medium,
                        color = ConciergePine,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (canCancel) {
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("provider_active_job_more_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More job options",
                                    tint = ConciergeQuiet,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = ConciergeCard
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (language == AppLanguage.URDU) "کام منسوخ کریں" else "Cancel Job",
                                            fontWeight = FontWeight.SemiBold,
                                            color = MadderClay
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = MadderClay, modifier = Modifier.size(17.dp))
                                    },
                                    modifier = Modifier.testTag("provider_cancel_job_btn"),
                                    onClick = {
                                        showOverflowMenu = false
                                        onCancelJob()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Service Identity Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CategoryVectorEmblem(
                        categoryId = job.categoryId,
                        boxSize = 46.dp,
                        iconPadding = 8.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = job.serviceTitle,
                            fontFamily = HomEaseUiFont,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = "${if (language == AppLanguage.URDU) "کسٹمر:" else "Customer:"} ${job.customerName}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = ConciergeQuiet
                        )
                    }
                }
                InitialsAvatar(name = job.customerName, isProvider = false, size = 38.dp)
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Compact Labeled State Timeline
            val activeStepIdx = when (statusUpper) {
                "ACCEPTED" -> 1
                "ON_THE_WAY" -> 2
                "ARRIVED" -> 3
                "IN_PROGRESS" -> 4
                "AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED" -> 5
                else -> 1
            }
            ConciergeHorizontalProgress(currentStep = activeStepIdx, totalSteps = 5)
            Spacer(modifier = Modifier.height(6.dp))
            val stepLabels = if (language == AppLanguage.URDU) {
                listOf("قبول", "روانہ", "پہنچا", "کام", "مکمل")
            } else {
                listOf("Assigned", "En route", "Arrived", "Working", "Done")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                stepLabels.forEachIndexed { idx, lbl ->
                    val reached = (idx + 1) <= activeStepIdx
                    Text(
                        text = lbl,
                        fontSize = 10.sp,
                        fontWeight = if ((idx + 1) == activeStepIdx) FontWeight.Bold else FontWeight.Medium,
                        color = if (reached) ConciergePine else ConciergeQuiet.copy(alpha = 0.65f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Next Required Action Callout
            val nextStepHint = when (statusUpper) {
                "ACCEPTED" -> if (language == AppLanguage.URDU) "گاہک کے مقام کی طرف روانہ ہوں" else "Depart toward the customer's address"
                "ON_THE_WAY" -> if (language == AppLanguage.URDU) "پہنچنے پر اطلاع دیں" else "Mark arrived when at the property"
                "ARRIVED" -> if (job.bookingType.equals("diagnostic", true) && job.quotedRepairPriceRs == null) {
                    if (language == AppLanguage.URDU) "معائنہ کر کے مرمت کی قیمت بھیجیں" else "Inspect on-site and submit repair quote"
                } else {
                    if (language == AppLanguage.URDU) "معائنہ مکمل ہو تو کام شروع کریں" else "Start work once ready on site"
                }
                "IN_PROGRESS" -> if (language == AppLanguage.URDU) "مکمل ہونے پر کسٹمر تصدیق کے لیے نشان زد کریں" else "Mark job completed to request confirmation"
                else -> Strings.get("stage_awaiting_confirm", language)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ConciergePineSoft)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = Strings.get("provider_next_action", language).uppercase(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ConciergePine,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = nextStepHint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ConciergeInk
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Unlocked Service Address Box
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = ConciergeTint,
                border = androidx.compose.foundation.BorderStroke(1.dp, ConciergeHairline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = ConciergePine,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "سروس کا پتہ" else "SERVICE ADDRESS",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeQuiet,
                            letterSpacing = 0.5.sp
                        )
                    }
                    Text(
                        text = job.fullAddress.ifBlank { job.cityArea },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ConciergeInk
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Unified Communication Bar (Voice Call · Job Chat · WhatsApp · Cellular Dial)
            HomEaseCommunicationBar(
                phoneNumber = job.customerPhone,
                language = language,
                onStartCall = onStartCall,
                onOpenChat = onOpenChat
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Contextual Primary Progression CTA
            when (statusUpper) {
                "ACCEPTED" -> {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartTrip()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ConciergePine, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("provider_on_the_way_btn")
                    ) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "راستے میں ہیں (شروع کریں)" else "Start Trip · On the way",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                "ON_THE_WAY" -> {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onArrived()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ConciergePine, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("provider_arrived_btn")
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "پتہ پر پہنچ گئے ہیں" else "Mark Arrived on Site",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                "ARRIVED", "IN_PROGRESS" -> {
                    val isDiagnosticJob = job.bookingType.equals("diagnostic", ignoreCase = true) || job.quotedRepairPriceRs != null
                    if (isDiagnosticJob) {
                        val existingQuote = job.quotedRepairPriceRs
                        if (existingQuote != null && existingQuote > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (job.quoteApprovedAt != null) MossJadeContainer else CedarAmberContainer,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    (if (job.quoteApprovedAt != null) MossJade else CedarAmber).copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (job.quoteApprovedAt != null) {
                                        if (language == AppLanguage.URDU) "مرمت کی قیمت منظور: Rs $existingQuote" else "Repair Quote Approved: Rs $existingQuote"
                                    } else {
                                        if (language == AppLanguage.URDU) "بھیجی گئی قیمت: Rs $existingQuote (کسٹمر کی منظوری کا انتظار)" else "Repair Quote Sent: Rs $existingQuote (Awaiting approval)"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (job.quoteApprovedAt != null) MossJade else CedarAmber,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        if (job.quoteApprovedAt == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = repairQuoteInput,
                                    onValueChange = { repairQuoteInput = it.filter { c -> c.isDigit() }.take(6) },
                                    label = {
                                        Text(
                                            text = if (existingQuote != null && existingQuote > 0) {
                                                if (language == AppLanguage.URDU) "نئی قیمت (PKR)" else "Update Quote (PKR)"
                                            } else {
                                                if (language == AppLanguage.URDU) "مرمت کی قیمت (PKR)" else "Repair Quote (PKR)"
                                            },
                                            fontSize = 12.sp
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("provider_quote_input"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ConciergePine,
                                        unfocusedBorderColor = ConciergeHairline
                                    )
                                )
                                Button(
                                    onClick = {
                                        val amount = repairQuoteInput.toIntOrNull()
                                        if (amount != null && amount > 0) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSubmitQuote(amount)
                                        }
                                    },
                                    enabled = (repairQuoteInput.toIntOrNull() ?: 0) > 0,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("provider_submit_quote_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine, contentColor = Color.White)
                                ) {
                                    Text(
                                        text = if (existingQuote != null && existingQuote > 0) {
                                            if (language == AppLanguage.URDU) "اپ ڈیٹ" else "Update"
                                        } else {
                                            if (language == AppLanguage.URDU) "بھیجیں" else "Send"
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    if (statusUpper == "ARRIVED") {
                        val canStartWork = !job.bookingType.equals("diagnostic", ignoreCase = true) || job.quoteApprovedAt != null
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartWork()
                            },
                            enabled = canStartWork,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("provider_start_work_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ConciergePine,
                                contentColor = Color.White,
                                disabledContainerColor = ConciergeTint,
                                disabledContentColor = ConciergeQuiet
                            )
                        ) {
                            Icon(Icons.Default.Work, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !canStartWork -> if (language == AppLanguage.URDU) "منظوری کا انتظار کریں" else "Awaiting Quote Approval"
                                    language == AppLanguage.URDU -> "کام شروع کریں"
                                    else -> "Start Work"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onComplete()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("provider_complete_job_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MossJade,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Strings.get("job_completed", language),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                else -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = CedarAmberContainer,
                        border = androidx.compose.foundation.BorderStroke(1.dp, CedarAmber.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier.padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (language == AppLanguage.URDU) "کسٹمر کی تصدیق کا انتظار ہے..." else "Work submitted · awaiting customer confirmation",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CedarAmber
                            )
                        }
                    }
                }
            }
        }
    }
}
