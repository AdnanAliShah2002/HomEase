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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Work
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.FilterChip
import com.example.data.remote.ProviderDashboardSummary
import com.example.data.remote.ProviderRankedOpportunity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val isOnline = provider.isOnline
    var counterTargetJob by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var counterPriceInput by remember { mutableStateOf("") }
    var counterNoteInput by remember { mutableStateOf("") }
    var showCompleteConfirmation by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var currentNavTab by remember { mutableStateOf("jobs") }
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

    // Counter Dialog with clear contrast and mathematical increments
    if (counterTargetJob != null) {
        val job = counterTargetJob!!
        AlertDialog(
            onDismissRequest = { counterTargetJob = null },
            title = {
                Text(
                    text = Strings.get("counter_dialog_title", language),
                    fontWeight = FontWeight.Bold,
                    color = TextSlate,
                    fontSize = 19.sp
                )
            },
            text = {
                Column {
                    Text(
                        text = "${job.serviceTitle} (${job.cityArea})",
                        fontWeight = FontWeight.Bold,
                        color = DeepIndigo,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${if (language == AppLanguage.URDU) "کسٹمر کی پیشکش:" else "Customer Offer:"} Rs ${job.budgetRs}",
                        color = TextSlateMuted,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = Strings.get("counter_dialog_desc", language),
                        color = TextSlate,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = counterPriceInput,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }
                            if (digits.length <= 6) {
                                counterPriceInput = digits
                            }
                        },
                        prefix = { Text("Rs ", fontWeight = FontWeight.Bold, color = DeepIndigo, fontSize = 18.sp) },
                        trailingIcon = {
                            if (counterPriceInput.isNotEmpty()) {
                                IconButton(onClick = { counterPriceInput = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextSlateMuted)
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = TextSlate,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("counter_price_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextSlate,
                            unfocusedTextColor = TextSlate,
                            cursorColor = DeepIndigo,
                            focusedBorderColor = DeepIndigo,
                            unfocusedBorderColor = BorderStroke,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    // Quick inspection quote preset chip
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SoftOrangeContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                counterPriceInput = "300"
                                counterNoteInput = "Rs 300 to inspect and quote"
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("💡", fontSize = 13.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Rs 300 to inspect and quote",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SoftOrange
                            )
                        }
                    }

                    // Quick increments: mathematical addition
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(200, 500, 1000).forEach { inc ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DeepIndigoContainer)
                                    .clickable {
                                        val currentVal = counterPriceInput.toIntOrNull() ?: job.budgetRs
                                        counterPriceInput = (currentVal + inc).coerceIn(100, 100000).toString()
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+ Rs $inc",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepIndigo
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Optional Counter Note
                    OutlinedTextField(
                        value = counterNoteInput,
                        onValueChange = { counterNoteInput = it },
                        placeholder = { Text(if (language == AppLanguage.URDU) "کوئی وضاحتی نوٹ (اختیاری)" else "Optional note (e.g. available in 20 mins)", color = TextSlateMuted, fontSize = 12.sp) },
                        maxLines = 2,
                        textStyle = androidx.compose.ui.text.TextStyle(color = TextSlate, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextSlate,
                            unfocusedTextColor = TextSlate,
                            cursorColor = DeepIndigo,
                            focusedBorderColor = DeepIndigo,
                            unfocusedBorderColor = BorderStroke,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val price = counterPriceInput.toIntOrNull() ?: job.budgetRs
                        onCounterJob(job, price, counterNoteInput.ifBlank { null })
                        counterTargetJob = null
                        counterNoteInput = ""
                    },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SoftOrange)
                ) {
                    Text(
                        text = Strings.get("send_counter_offer", language),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    counterTargetJob = null
                    counterNoteInput = ""
                }) {
                    Text(Strings.get("cancel", language), color = TextSlateMuted, fontSize = 14.sp)
                }
            }
        )
    }

    if (showCompleteConfirmation && activeJob != null) {
        ProviderCompleteConfirmationDialog(
            jobTitle = activeJob.serviceTitle,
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
        val wonJob = jobWonConfirmation
        AlertDialog(
            onDismissRequest = onDismissJobWonConfirmation,
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(AppleSystemGreenContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AppleSystemGreen,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            title = {
                Text(
                    text = if (language == AppLanguage.URDU) "پیشکش قبول ہو گئی!" else "Offer Accepted! Job Won",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color(0xFF1B5E20)
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (language == AppLanguage.URDU)
                            "صارف نے آپ کی پیشکش قبول کر لی ہے:"
                        else
                            "Great news! The customer has accepted your offer for:",
                        fontSize = 14.sp,
                        color = TextSlateMuted
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = wonJob.serviceTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color(0xFF1B5E20)
                            )
                            Text(
                                text = "Agreed Price: Rs. ${wonJob.agreedPriceRs}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color(0xFF2E7D32)
                            )
                            if (wonJob.cityArea.isNotBlank()) {
                                Text(
                                    text = "Location: ${wonJob.cityArea}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF388E3C)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onDismissJobWonConfirmation,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (language == AppLanguage.URDU) "فعال کام دیکھیں" else "View Active Job", color = Color.White)
                }
            }
        )
    }

    if (showLocationPermissionExplanation && pendingTripJob != null) {
        AlertDialog(
            onDismissRequest = {
                showLocationPermissionExplanation = false
                pendingTripJob = null
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.NearMe,
                        contentDescription = null,
                        tint = DeepIndigo,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (language == AppLanguage.URDU) "لائیو لوکیشن شیئرنگ" else "Live Location Sharing",
                        fontWeight = FontWeight.Bold,
                        color = TextSlate,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Text(
                    text = if (language == AppLanguage.URDU)
                        "کسٹمر کو آپ کے سفر کی لائیو ٹریکنگ دکھانے کے لیے، ہوم ایز آپ کی لوکیشن کو پس منظر میں شیئر کرے گا۔ ٹریکنگ کے دوران ایک مستقل نوٹیفکیشن ظاہر رہے گا، اور آپ کے پہنچنے پر ٹریکنگ خود بخود بند ہو جائے گی۔"
                    else
                        "To share real-time arrival tracking with the customer, HomEase will share your location while you are on the way. A persistent notification will remain visible, and location sharing stops immediately when you tap 'Arrived'.",
                    fontSize = 14.sp,
                    color = TextSlate,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLocationPermissionExplanation = false
                        val perms = mutableListOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        locationPermissionLauncher.launch(perms.toTypedArray())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepIndigo),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (language == AppLanguage.URDU) "اجازت دیں اور شروع کریں" else "Allow & Start Trip",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showLocationPermissionExplanation = false
                    pendingTripJob = null
                }) {
                    Text(text = Strings.get("cancel", language), color = TextSlateMuted)
                }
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
                        ProviderBookingsView(
                            allJobs = pastJobs.ifEmpty { completedJobs },
                            language = language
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            onClick = { if (!isRefreshingStatus) onCheckVerificationStatus() },
                            shape = RoundedCornerShape(999.dp),
                            color = ConciergePine.copy(alpha = 0.1f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ConciergePine.copy(alpha = 0.22f)),
                            modifier = Modifier.testTag("provider_refresh_ping_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassCard(shape = RoundedCornerShape(20.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(if (isOnline) AppleSystemGreen else AppleLabelSecondary)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (isOnline) Strings.get("online", language) else Strings.get("offline", language),
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppleLabelPrimary,
                                        letterSpacing = (-0.3).sp
                                    )
                                    Text(
                                        text = if (isOnline) Strings.get("ready_for_jobs", language) else Strings.get("switch_on_to_get_jobs", language),
                                        fontSize = 13.sp,
                                        color = AppleLabelSecondary
                                    )
                                }
                            }

                            GlassSwitch(
                                checked = isOnline,
                                onCheckedChange = { next ->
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

                    // Apple Inset Verification Status Pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isApproved) AppleSystemGreenContainer else AppleSystemOrangeContainer)
                            .border(0.5.dp, if (isApproved) AppleSystemGreen.copy(alpha = 0.25f) else AppleSystemOrange.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isApproved) Icons.Default.CheckCircle else Icons.Default.HourglassTop,
                            contentDescription = null,
                            tint = if (isApproved) AppleSystemGreen else AppleSystemOrangeDark,
                            modifier = Modifier.size(18.dp)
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
                                isApproved -> Color(0xFF065F46)
                                providerStatusUpper in setOf("REJECTED", "SUSPENDED") -> Color(0xFF991B1B)
                                else -> Color(0xFF92400E)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { if (!isRefreshingStatus) onCheckVerificationStatus() },
                            modifier = Modifier.size(28.dp).testTag("provider_status_refresh_btn")
                        ) {
                            if (isRefreshingStatus) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = if (isApproved) AppleSystemGreen else AppleSystemOrangeDark
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh verification status",
                                    tint = if (isApproved) AppleSystemGreen else AppleSystemOrangeDark,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                    if (isApproved && !statusCheckMessage.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ForestContainer)
                                .border(0.5.dp, ConciergePine.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = statusCheckMessage,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PineInk,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearStatusMessage, modifier = Modifier.size(22.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = ConciergePine, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            // Voice-First Provider Copilot Launcher Card (role-scoped, accessible for onboarding OR jobs)
            item {
                val ur = language == AppLanguage.URDU
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ConciergePine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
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
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isApproved) {
                                    if (ur) "بول کر کام دیکھیں، بولی لگائیں یا اسٹیٹس اپ ڈیٹ کریں" else "Speak in Urdu/English to browse jobs, bid, or update milestones"
                                } else {
                                    if (ur) "تصدیق اور کمی کے بارے میں اردو/انگریزی میں پوچھیں" else "Ask in Urdu/English about onboarding checklist & review status"
                                },
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            onClick = { onOpenProviderCopilot(null, true) },
                            shape = CircleShape,
                            color = ConciergePeach,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("provider_copilot_mic_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Mic, contentDescription = "Voice Copilot", tint = PineInk, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { onOpenProviderCopilot(null, false) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ForestContainer)
                                .border(1.dp, ConciergePine.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("provider_action_notice_banner"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = providerActionNotice,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PineInk,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearProviderActionNotice, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = ConciergePine, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                val summaryCard: @Composable () -> Unit = {
                    val ur = language == AppLanguage.URDU
                    val ds = dashboardSummary
                    val completedVal = ds?.earnings?.completedAgreedValueRs ?: completedJobs.sumOf { it.agreedPriceRs.toLong() }
                    val awaitingVal = ds?.earnings?.awaitingConfirmationValueRs ?: 0L
                    val newCount = incomingJobs.size
                    val todayCount = ds?.schedule?.todayAssignedCount ?: if (activeJob != null) 1 else 0
                    val upcomingCount = ds?.schedule?.upcomingScheduledCount ?: 0
                    val pendingOffersCount = ds?.pendingOffersCount ?: submittedOffersByJobId.size
                    val completedCount = ds?.schedule?.completedCount ?: completedJobs.size
                    val ratingVal = ds?.avgRating ?: provider.avgRating
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("provider_metrics_summary_card")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (ur) "آپ کا کاروباری خلاصہ" else "Operations & Agreed Value",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PineInk
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f★ (%d)", ratingVal, ds?.ratingCount ?: 0),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(if (ur) "نئی" else "New", fontSize = 11.sp, color = TextSlateMuted)
                                    Text(
                                        text = "$newCount",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (newCount > 0) ConciergePine else PineInk
                                    )
                                }
                                Column {
                                    Text(if (ur) "آج کے کام" else "Today", fontSize = 11.sp, color = TextSlateMuted)
                                    Text("$todayCount", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = PineInk)
                                }
                                Column {
                                    Text(if (ur) "آئندہ" else "Upcoming", fontSize = 11.sp, color = TextSlateMuted)
                                    Text("$upcomingCount", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = PineInk)
                                }
                                Column {
                                    Text(if (ur) "پیشکشیں" else "Offers", fontSize = 11.sp, color = TextSlateMuted)
                                    Text("$pendingOffersCount", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = DeepIndigo)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(if (ur) "مکمل" else "Completed", fontSize = 11.sp, color = TextSlateMuted)
                                    Text("$completedCount", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreen)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(if (ur) "مکمل شدہ طے رقم" else "Completed Agreed Value", fontSize = 11.sp, color = TextSlateMuted)
                                    Text("Rs $completedVal", fontSize = 16.sp, fontWeight = FontWeight.Black, color = StatusGreen)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(if (ur) "تصدیق کا انتظار" else "Awaiting Confirm", fontSize = 11.sp, color = TextSlateMuted)
                                    Text("Rs $awaitingVal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ConciergePine)
                                }
                            }
                            Text(
                                text = if (ur) "طے شدہ بکنگ رقم؛ ایپ میں نقد ادائیگی کی تصدیق شامل نہیں ہے۔" else "Agreed booking values only; in-app cash settlement is not tracked.",
                                fontSize = 10.5.sp,
                                color = TextSlateMuted
                            )
                        }
                    }
                }

                val newRequestsSection: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (language == AppLanguage.URDU) "نئی درخواستیں" else "NEW REQUESTS",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = TextSlate,
                                letterSpacing = 0.5.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DeepIndigoContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${incomingJobs.size} ${if (language == AppLanguage.URDU) "دستیاب" else "Available"}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepIndigo
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val filterOptions = listOf(
                            "all" to if (language == AppLanguage.URDU) "سب" else "All",
                            "nearest" to if (language == AppLanguage.URDU) "قریب ترین" else "Nearest",
                            "today" to if (language == AppLanguage.URDU) "آج" else "Today",
                            "tomorrow" to if (language == AppLanguage.URDU) "کل" else "Tomorrow",
                            "urgent" to if (language == AppLanguage.URDU) "فوری" else "Urgent"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filterOptions) { (key, label) ->
                                FilterChip(
                                    selected = selectedOpportunityFilter == key,
                                    onClick = { onSelectOpportunityFilter(key) },
                                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val rankedMap = rankedOpportunities.associateBy { it.id }
                        val displayJobs = if (rankedOpportunities.isNotEmpty() && selectedOpportunityFilter != "all") {
                            val rankedIds = rankedOpportunities.map { it.id }.toSet()
                            incomingJobs.filter { it.remoteId in rankedIds }
                        } else {
                            incomingJobs
                        }

                        if (displayJobs.isEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No job requests in your radius right now.",
                                        color = TextSlate,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Keep your status ONLINE to receive incoming pings automatically.",
                                        color = TextSlateMuted,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                                                modifier = Modifier.padding(horizontal = 4.dp)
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
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Error",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = providerActionError,
                                    color = Color(0xFF991B1B),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onClearProviderActionError,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss",
                                        tint = Color(0xFF991B1B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = Strings.get("active_job", language).uppercase(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = DeepIndigo,
                                letterSpacing = 0.5.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))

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

                // 3. Simple Earnings Summary
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        val totalEarned = completedJobs.sumOf { it.agreedPriceRs }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassCard(shape = RoundedCornerShape(16.dp))
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = Strings.get("completed_jobs", language),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSlate
                                )
                                Text(
                                    text = "${completedJobs.size} ${Strings.get("jobs_completed_badge", language)}",
                                    fontSize = 13.sp,
                                    color = TextSlateMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (language == AppLanguage.URDU) "کل کمائی" else "Total Earned",
                                    fontSize = 12.sp,
                                    color = TextSlateMuted
                                )
                                Text(
                                    text = "Rs $totalEarned",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = StatusGreen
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

            // Booking model + dispatch mode + safety + urgency metadata chips
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BookingModelBadge(bookingType = job.bookingType, language = language)
                GlassBadge(
                    text = if (job.dispatchMode.equals("fastest_available", true)) {
                        if (language == AppLanguage.URDU) "فوری قبول" else "Fastest available"
                    } else {
                        if (language == AppLanguage.URDU) "پیشکش موڈ" else "Compare offers"
                    },
                    tone = if (job.dispatchMode.equals("fastest_available", true)) GlassBadgeTone.BLUE else GlassBadgeTone.VIOLET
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
                    color = AppleSystemOrangeDark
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
                    color = SageSecondary
                )
            }

            if (job.description.isNotBlank() || !job.priorServiceContext.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SageTintSurface)
                        .border(1.dp, HairlineStone, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = Strings.get("provider_ai_brief", language).uppercase(),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SageSecondary,
                        letterSpacing = 0.6.sp
                    )
                    if (job.description.isNotBlank()) {
                        Text(
                            text = job.description,
                            fontSize = 13.5.sp,
                            color = PineInk,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Normal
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

            Spacer(modifier = Modifier.height(16.dp))

            // 1. Primary Evergreen Action Button (Compare offers creates/updates offer; Fastest available assigns)
            val isFastest = job.dispatchMode.equals("fastest_available", ignoreCase = true)
            if (submittedOffer != null) {
                val offeredAmount = if (submittedOffer.counterPriceRs > 0) submittedOffer.counterPriceRs else submittedOffer.offerPriceRs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForestContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (language == AppLanguage.URDU) "آپ کی بھیجی گئی پیشکش: Rs $offeredAmount" else "Pending Offer Sent: Rs $offeredAmount",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergePine
                    )
                    TextButton(onClick = onWithdrawOffer) {
                        Text(
                            text = if (language == AppLanguage.URDU) "واپس لیں" else "Withdraw",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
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
                onClick = if (submittedOffer != null) onCounter else onAccept,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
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
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = acceptCtaLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Row of Counter Price and Decline Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Counter Price Button
                Button(
                    onClick = onCounter,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(46.dp)
                        .testTag("counter_job_btn_${job.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleSystemOrangeContainer,
                        contentColor = AppleSystemOrangeDark
                    ),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, AppleSystemOrange.copy(alpha = 0.35f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Strings.get("counter_offer", language),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Decline / Reject Button
                Button(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("reject_job_btn_${job.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF2F2F7),
                        contentColor = AppleLabelSecondary
                    ),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Color(0x14000000))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = Strings.get("decline_job", language),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Noticeably simpler Active Job Card with direct Call, Trip Tracking, & Complete buttons.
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
    val context = LocalContext.current
    var repairQuoteInput by remember(job.id) { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_active_job_card")
            .liquidGlassCard(shape = RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Top Status & Agreed Price Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Trip Status Chip
                val (statusText, statusColor) = when (job.status.uppercase()) {
                    "ON_THE_WAY" -> Pair(
                        if (language == AppLanguage.URDU) "راستے میں ہے • لائیو ٹریکنگ" else "ON THE WAY • LIVE SHARING",
                        AppleSystemBlue
                    )
                    "ARRIVED" -> Pair(
                        if (language == AppLanguage.URDU) "پتہ پر پہنچ چکے ہیں" else "ARRIVED AT LOCATION",
                        AppleSystemIndigo
                    )
                    "IN_PROGRESS" -> Pair(
                        if (language == AppLanguage.URDU) "کام جاری ہے" else "WORK IN PROGRESS",
                        AppleSystemOrange
                    )
                    "AWAITING_CUSTOMER_CONFIRMATION" -> Pair(
                        if (language == AppLanguage.URDU) "کسٹمر کی تصدیق کا انتظار" else "AWAITING CONFIRMATION",
                        AppleLabelSecondary
                    )
                    else -> Pair(
                        if (language == AppLanguage.URDU) "روانگی کے لیے تیار" else "READY FOR DEPARTURE",
                        AppleSystemBlue
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.12f))
                        .border(0.5.dp, statusColor.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            letterSpacing = 0.3.sp
                        )
                    }
                }

                val agreedOrBudget = if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs
                val formattedPrice = NumberFormat.getNumberInstance(Locale.US).format(agreedOrBudget)
                Text(
                    text = "Rs $formattedPrice",
                    fontFamily = HomEaseDisplayFont,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = ConciergePine,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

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
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = ConciergeQuiet
                        )
                    }
                }
                InitialsAvatar(name = job.customerName, isProvider = false, size = 38.dp)
            }

            Spacer(modifier = Modifier.height(12.dp))
            val activeStepIdx = when (job.status.uppercase()) {
                "ACCEPTED" -> 1
                "ON_THE_WAY" -> 2
                "ARRIVED" -> 3
                "IN_PROGRESS" -> 4
                "AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED" -> 5
                else -> 1
            }
            ConciergeHorizontalProgress(currentStep = activeStepIdx, totalSteps = 5)

            Spacer(modifier = Modifier.height(12.dp))

            // Next Required Action & Lifecycle Timeline
            val nextStepHint = when (job.status.uppercase()) {
                "ACCEPTED" -> if (language == AppLanguage.URDU) "گاہک کے مقام کی طرف روانہ ہوں" else "Depart toward the customer's address"
                "ON_THE_WAY" -> if (language == AppLanguage.URDU) "پہنچنے پر اطلاع دیں" else "Mark arrived when at the property"
                "ARRIVED" -> if (job.bookingType.equals("diagnostic", true) && job.quotedRepairPriceRs == null) {
                    if (language == AppLanguage.URDU) "معائنہ کر کے مرمت کی قیمت بھیجیں یا کام شروع کریں" else "Inspect on-site and submit diagnostic repair quote"
                } else {
                    if (language == AppLanguage.URDU) "معائنہ مکمل ہو تو کام شروع کریں" else "Begin repair work once ready"
                }
                "IN_PROGRESS" -> if (language == AppLanguage.URDU) "مکمل ہونے پر کسٹمر تصدیق کے لیے نشان زد کریں" else "Complete work and request customer confirmation"
                else -> Strings.get("stage_awaiting_confirm", language)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForestContainer)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = Strings.get("provider_next_action", language).uppercase(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ForestPrimary,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = nextStepHint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = PineInk
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Unlocked Customer Address Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SageTintSurface)
                    .border(1.dp, HairlineStone, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = AppleSystemBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "سروس کا پتہ:" else "SERVICE ADDRESS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppleLabelSecondary,
                            letterSpacing = 0.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = job.fullAddress.ifBlank { job.cityArea },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppleLabelPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Secondary Communication Actions (Glassy Surface buttons so Primary Trip CTA dominates)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = onStartCall,
                    variant = GlassButtonVariant.SURFACE,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("provider_call_customer_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(17.dp), tint = AppleSystemGreen)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (language == AppLanguage.URDU) "صوتی کال" else "Voice Call", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppleLabelPrimary)
                    }
                }

                GlassButton(
                    onClick = onOpenChat,
                    variant = GlassButtonVariant.SURFACE,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("provider_chat_customer_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(17.dp), tint = AppleSystemBlue)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (language == AppLanguage.URDU) "چیٹ کریں" else "Job Chat", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppleLabelPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quiet Tertiary Fallback Options (WhatsApp & Cellular Dial)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        val phone = job.customerPhone.replace("+", "")
                        val url = "https://api.whatsapp.com/send?phone=$phone"
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        context.startActivity(intent)
                    }
                ) {
                    Text("WhatsApp", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFF14A874))
                }

                Box(modifier = Modifier.width(1.dp).height(14.dp).background(Color(0x220F172A)))

                TextButton(
                    onClick = {
                        val phone = job.customerPhone
                        val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$phone"))
                        context.startActivity(intent)
                    }
                ) {
                    Text(if (language == AppLanguage.URDU) "سیلولر ڈائلر" else "Cellular Dial", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = TextSlateMuted)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ================================================================
            // Single Primary Action: Contextual Trip Progression CTA
            // ================================================================
            when (job.status.uppercase()) {
                "ACCEPTED" -> {
                    GlassButton(
                        onClick = onStartTrip,
                        variant = GlassButtonVariant.PROMINENT,
                        shape = RoundedCornerShape(15.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("provider_on_the_way_btn")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Navigation,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.URDU) "راستے میں ہیں (شروع کریں)" else "On the way",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                "ON_THE_WAY" -> {
                    GlassButton(
                        onClick = onArrived,
                        variant = GlassButtonVariant.PROMINENT,
                        shape = RoundedCornerShape(15.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("provider_arrived_btn")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.URDU) "پتہ پر پہنچ گئے ہیں" else "Arrived",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                "ARRIVED", "IN_PROGRESS" -> {
                    val statusUpper = job.status.uppercase()
                    // Diagnostic repair quote submission when on-site (editable until customer approves)
                    val isDiagnosticJob = job.bookingType.equals("diagnostic", ignoreCase = true) || job.quotedRepairPriceRs != null
                    if (isDiagnosticJob) {
                        val existingQuote = job.quotedRepairPriceRs
                        if (existingQuote != null && existingQuote > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (job.quoteApprovedAt != null) Color(0xFFECFDF5) else Color(0xFFFFFBEB))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = if (job.quoteApprovedAt != null) {
                                        if (language == AppLanguage.URDU) "مرمت کی قیمت منظور: Rs $existingQuote" else "Repair Quote Approved: Rs $existingQuote"
                                    } else {
                                        if (language == AppLanguage.URDU) "بھیجی گئی قیمت: Rs $existingQuote (کسٹمر کی منظوری کا انتظار)" else "Repair Quote Sent: Rs $existingQuote (Awaiting customer approval)"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (job.quoteApprovedAt != null) Color(0xFF047857) else Color(0xFFB45309)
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
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = {
                                        val amount = repairQuoteInput.toIntOrNull()
                                        if (amount != null && amount > 0) {
                                            onSubmitQuote(amount)
                                        }
                                    },
                                    enabled = (repairQuoteInput.toIntOrNull() ?: 0) > 0,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("provider_submit_quote_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = AppleSystemIndigo)
                                ) {
                                    Text(
                                        text = if (existingQuote != null && existingQuote > 0) {
                                            if (language == AppLanguage.URDU) "اپ ڈیٹ" else "Update"
                                        } else {
                                            if (language == AppLanguage.URDU) "بھیجیں" else "Send Quote"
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
                            onClick = onStartWork,
                            enabled = canStartWork,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("provider_start_work_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleSystemTeal,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Work,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !canStartWork -> if (language == AppLanguage.URDU) "منظوری کا انتظار کریں" else "Awaiting Quote Approval"
                                    language == AppLanguage.URDU -> "کام شروع کریں"
                                    else -> "Start Work"
                                },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = onComplete,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("provider_complete_job_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleSystemGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Strings.get("job_completed", language),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF2F2F7))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (language == AppLanguage.URDU) "کسٹمر کی تصدیق کا انتظار ہے..." else "Awaiting customer confirmation...",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = AppleLabelSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // InDrive-style Cancel / Reject Assignment Button
            TextButton(
                onClick = onCancelJob,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("provider_cancel_job_btn"),
                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF3B30))
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = Color(0xFFFF3B30)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (language == AppLanguage.URDU) "کام منسوخ کریں" else "Cancel Job",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFFFF3B30)
                )
            }
        }
    }
}
