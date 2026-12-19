package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Iron
import androidx.compose.material.icons.filled.Plumbing
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ServiceRequestEntity
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.ServiceCatalog
import com.example.data.model.ServiceCategoryItem
import com.example.data.model.UserRole
import com.example.ui.components.AutoLocationFetcher
import com.example.ui.components.LocationPickerInput
import com.example.ui.components.HomEaseTopBar
import com.example.ui.components.HomeaseLogoMark
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassBadgeTone
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonVariant
import com.example.ui.components.GlassDock
import com.example.ui.components.GlassInput
import com.example.ui.components.HowDidItGoDialog
import com.example.ui.components.PaymentStubDialog
import com.example.ui.components.RatingStubDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.BorderStroke
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.DeepIndigoContainer
import com.example.ui.theme.GlassContentBackdropBox
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.ui.theme.SurfaceVariantLight
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextSlateMuted
import com.example.ui.theme.AppleGlassSpecularBorder
import com.example.ui.theme.LiquidAmbientCanvas
import com.example.ui.theme.appleSpringPress
import com.example.ui.theme.liquidGlassCard
import com.example.ui.theme.liquidGlassPill
import com.example.util.LocationHelper

@Composable
fun CustomerHomeScreen(
    user: UserEntity,
    activeRequests: List<ServiceRequestEntity>,
    awaitingRatingJob: ServiceRequestEntity? = null,
    language: AppLanguage,
    onToggleRole: () -> Unit,
    onToggleLanguage: () -> Unit,
    onStartNewRequest: (String?) -> Unit,
    onOpenRequestDetails: (Long) -> Unit,
    onOpenLiveTracking: (ServiceRequestEntity) -> Unit = {},
    onSubmitRating: (jobId: Long, rating: Int, comment: String) -> Unit = { _, _, _ -> },
    onReportIssue: (jobId: Long, category: String, description: String) -> Unit = { _, _, _ -> },
    onAutoCompleteJob: (jobId: Long) -> Unit = {},
    onUpdateProfile: (name: String, cityArea: String, savedAddresses: String) -> Unit = { _, _, _ -> },
    onOpenLiquidGlassShowcase: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAllCategories by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var selectedLocation by remember { mutableStateOf(user.cityArea.ifBlank { "" }) }
    var isGpsDetected by remember { mutableStateOf(false) }
    var activeJobForRatingDialog by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    val context = LocalContext.current

    val coroutineScope = rememberCoroutineScope()
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) {
            // Permission granted, trigger location fetch
            coroutineScope.launch {
                LocationHelper.getCurrentLocation(context)?.let { loc ->
                    selectedLocation = loc.cityArea
                    isGpsDetected = true
                    onUpdateProfile(user.name, loc.cityArea, user.savedAddressesCsv)
                }
            }
        }
    }

    // Auto trigger rating dialog if there is a job awaiting confirmation
    LaunchedEffect(awaitingRatingJob?.id) {
        if (awaitingRatingJob != null) {
            activeJobForRatingDialog = awaitingRatingJob
        }
    }

    // Auto-fetch location if GPS is enabled on device, or request permission
    LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context)) {
            if (LocationHelper.isLocationEnabled(context)) {
                val loc = LocationHelper.getCurrentLocation(context)
                if (loc != null) {
                    selectedLocation = loc.cityArea
                    isGpsDetected = true
                } else if (selectedLocation.isBlank()) {
                    selectedLocation = "Detecting location..."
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
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showRatingDialog by remember { mutableStateOf(false) }
    var currentNavTab by remember { mutableStateOf("home") }

    val pendingRequests = activeRequests.filter { 
        it.status.uppercase() in listOf("SEARCHING", "ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS") 
    }
    val pastBookings = activeRequests.filter { it.status == "COMPLETED" }

    val categoriesToDisplay = remember(searchQuery, showAllCategories, language) {
        if (searchQuery.isNotBlank()) {
            ServiceCatalog.categories.filter {
                Strings.get(it.nameKey, language).contains(searchQuery, ignoreCase = true) ||
                        it.popularServices.any { s -> s.contains(searchQuery, ignoreCase = true) }
            }
        } else if (showAllCategories) {
            ServiceCatalog.categories
        } else {
            ServiceCatalog.categories.take(6)
        }
    }

    // Pulsing animation for the active request dot
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    if (showLocationDialog) {
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            title = {
                Text(
                    text = Strings.get("select_area", language),
                    fontWeight = FontWeight.Bold,
                    color = TextSlate
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                        onLocationSelected = { address, city, lat, lng ->
                            selectedLocation = if (city.isNotBlank()) city else address
                            isGpsDetected = true
                            showLocationDialog = false
                            onUpdateProfile(user.name, selectedLocation, user.savedAddressesCsv)
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLocationDialog = false }) {
                    Text(Strings.get("cancel", language), color = TextSlateMuted)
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
                    userAvatar = user.profilePhotoUri ?: "👤",
                    onLogout = onLogout,
                    onOpenProfile = { currentNavTab = "profile" }
                )
            },
            containerColor = Color.Transparent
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

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            GlassContentBackdropBox(modifier = Modifier.fillMaxSize()) {
            when (currentNavTab) {
                "bookings" -> {
                    Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                        CustomerBookingsView(
                            allRequests = activeRequests,
                            language = language,
                            onRateJob = { job -> activeJobForRatingDialog = job },
                            onViewLiveJob = onOpenRequestDetails,
                            onStartNewBooking = { onStartNewRequest(null) }
                        )
                    }
                }
                "help" -> {
                    Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                        CustomerHelpSupportView(
                            language = language,
                            onReportIssue = { category, description ->
                                onReportIssue(0L, category, description)
                            }
                        )
                    }
                }
                "profile" -> {
                    Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                        CustomerProfileView(
                            user = user,
                            language = language,
                            onToggleRole = onToggleRole,
                            onToggleLanguage = onToggleLanguage,
                            onSaveProfile = onUpdateProfile,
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
                            top = innerPadding.calculateTopPadding() + 8.dp,
                            bottom = 125.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        // Section 0: Urgent Awaiting Confirmation Banner if provider marked job complete
                        item {
                            val unconfirmedJob = awaitingRatingJob ?: activeRequests.firstOrNull { it.status == "AWAITING_CUSTOMER_CONFIRMATION" }
                            if (unconfirmedJob != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlassCard(
                                            shape = RoundedCornerShape(20.dp),
                                            backgroundColor = Color(0xFFFFFBEB).copy(alpha = 0.68f),
                                            elevation = 6.dp,
                                            borderBrush = Brush.linearGradient(
                                                listOf(
                                                    Color(0xFFF59E0B).copy(alpha = 0.70f),
                                                    Color(0xFFF59E0B).copy(alpha = 0.25f)
                                                )
                                            )
                                        )
                                        .testTag("customer_unconfirmed_job_banner")
                                        .padding(18.dp)
                                ) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(22.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = Strings.get("how_did_it_go_title", language),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = Color(0xFF92400E)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (language == AppLanguage.URDU) "${unconfirmedJob.selectedProviderName ?: "کاریگر"} نے '${unconfirmedJob.serviceTitle}' کو مکمل نشان زد کر دیا ہے۔" else "${unconfirmedJob.selectedProviderName ?: "Provider"} marked '${unconfirmedJob.serviceTitle}' as complete.",
                                            fontSize = 13.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            Color(0xFF4F46E5),
                                                            Color(0xFF4338CA)
                                                        )
                                                    )
                                                )
                                                .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                                .appleSpringPress(onClick = { activeJobForRatingDialog = unconfirmedJob }),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                Strings.get("review_and_complete", language),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

            // Section 1: Location selector bar (clean, single-purpose — no dead duplicate search icon)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassCard(
                            shape = RoundedCornerShape(18.dp),
                            backgroundColor = Color.White.copy(alpha = 0.72f),
                            elevation = 5.dp,
                            borderBrush = AppleGlassSpecularBorder
                        )
                        .clickable { showLocationDialog = true }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(DeepIndigo.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isGpsDetected) Icons.Default.MyLocation else Icons.Default.LocationOn,
                                contentDescription = "Location",
                                tint = if (isGpsDetected) StatusGreen else DeepIndigo,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Strings.get("city_area", language),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = selectedLocation.ifBlank { if (language == AppLanguage.URDU) "مقام منتخب کریں" else "Select location" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(DeepIndigo.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (language == AppLanguage.URDU) "تبدیل کریں" else "Change",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepIndigo
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Change Location",
                            tint = DeepIndigo,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Active Live Booking Banner — promoted above the fold whenever a request is active
            if (pendingRequests.isNotEmpty()) {
                val req = pendingRequests.first()
                val isTrackable = req.status.uppercase() in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassCard(
                                shape = RoundedCornerShape(20.dp),
                                backgroundColor = Color.White.copy(alpha = 0.78f),
                                elevation = 7.dp,
                                borderBrush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.95f),
                                        SoftOrange.copy(alpha = 0.35f)
                                    )
                                )
                            )
                            .clickable {
                                if (isTrackable) onOpenLiveTracking(req) else onOpenRequestDetails(req.id)
                            }
                            .testTag("active_request_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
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
                                        .background(SoftOrange.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(SoftOrange.copy(alpha = pulseAlpha))
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = Strings.get("active_requests_header", language),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = when (req.status.uppercase()) {
                                            "SEARCHING" -> if (language == AppLanguage.URDU) "قریبی ماہرین تلاش کیے جا رہے ہیں..." else "Finding providers near you..."
                                            "ACCEPTED" -> if (language == AppLanguage.URDU) "${req.selectedProviderName ?: "کاریگر"} نے قبول کر لیا" else "Accepted by ${req.selectedProviderName ?: "Pro"}"
                                            "ON_THE_WAY" -> if (language == AppLanguage.URDU) "${req.selectedProviderName ?: "کاریگر"} راستے میں ہے" else "${req.selectedProviderName ?: "Provider"} is on the way"
                                            "ARRIVED" -> if (language == AppLanguage.URDU) "${req.selectedProviderName ?: "کاریگر"} پہنچ چکا ہے" else "${req.selectedProviderName ?: "Provider"} has arrived"
                                            "IN_PROGRESS" -> if (language == AppLanguage.URDU) "کام جاری ہے" else "Work in progress"
                                            else -> req.serviceTitle
                                        },
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isTrackable) SoftOrange else DeepIndigo.copy(alpha = 0.10f)
                                    )
                                    .border(
                                        0.75.dp,
                                        if (isTrackable) SolidColor(Color.White.copy(alpha = 0.35f)) else AppleGlassSpecularBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .appleSpringPress(
                                        onClick = {
                                            if (isTrackable) onOpenLiveTracking(req) else onOpenRequestDetails(req.id)
                                        }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                                    .testTag("track_active_request_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isTrackable) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (language == AppLanguage.URDU) "لائیو ٹریکنگ" else "Track Live",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    } else {
                                        Text(
                                            text = Strings.get("view_progress", language),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DeepIndigo
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Glassy UI Optical Search Bar (fills on focus without harsh borders)
            item {
                GlassInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = Strings.get("search_hint", language),
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = Icons.Default.Search,
                    textFieldTestTag = "customer_search_bar",
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = Color(0xFF64748B),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    } else null
                )
            }

            // Section 2: Focused Action Card (no marketing eyebrow badge — heading carries its own weight)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassCard(
                            shape = RoundedCornerShape(24.dp),
                            backgroundColor = Color.White.copy(alpha = 0.74f),
                            elevation = 8.dp,
                            borderBrush = AppleGlassSpecularBorder
                        )
                        .clickable { onStartNewRequest(null) }
                        .padding(20.dp)
                        .testTag("request_service_hero_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (language == AppLanguage.URDU) "کیا آج گھریلو مدد درکار ہے؟" else "Need help at home?",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = if (language == AppLanguage.URDU) "اپنا بجٹ بتائیں، قریبی کاریگروں کی پیشکشیں دیکھیں اور بہترین منتخب کریں" else "Post a job, set your budget, and pick a verified local pro.",
                            fontSize = 14.sp,
                            color = Color(0xFF475569),
                            fontWeight = FontWeight.Normal,
                            lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Glassy UI Prominent Blue Slab Button
                        GlassButton(
                            onClick = { onStartNewRequest(null) },
                            variant = GlassButtonVariant.PROMINENT,
                            shape = RoundedCornerShape(15.dp),
                            modifier = Modifier.testTag("hero_request_service_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = Strings.get("request_service_cta", language),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = (-0.1).sp
                                )
                                Text(text = "→", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Section 3: Categories (3-column grid)
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Strings.get("categories_header", language),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSlate,
                            letterSpacing = (-0.2).sp
                        )

                        Text(
                            text = if (showAllCategories) Strings.get("show_less", language) else Strings.get("view_all", language),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepIndigo,
                            modifier = Modifier
                                .clickable { showAllCategories = !showAllCategories }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val chunked = categoriesToDisplay.chunked(3)
                    chunked.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { item ->
                                ProfessionalCategoryCard(
                                    item = item,
                                    language = language,
                                    onClick = { onStartNewRequest(item.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            for (i in 0 until (3 - rowItems.size)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }

            // Past Bookings Section
            if (pastBookings.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = Strings.get("past_bookings_header", language),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            letterSpacing = (-0.2).sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        pastBookings.forEach { booking ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .liquidGlassCard(
                                        shape = RoundedCornerShape(18.dp),
                                        backgroundColor = Color.White.copy(alpha = 0.48f),
                                        elevation = 4.dp,
                                        borderBrush = AppleGlassSpecularBorder
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = booking.serviceTitle,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.5.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Provider: ${booking.selectedProviderName ?: "Verified Pro"}",
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                    Text(
                                        text = "Rs ${booking.agreedPriceRs}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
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
    }

            // Glassy UI Floating Bottom Navigation Dock with Live Backdrop Blur & Refraction
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                GlassDock(shape = RoundedCornerShape(28.dp)) {
                    ProfessionalBottomNavItem(
                        icon = Icons.Default.Home,
                        label = if (language == AppLanguage.URDU) "ہوم" else "Home",
                        isActive = currentNavTab == "home",
                        onClick = { currentNavTab = "home" }
                    )
                    ProfessionalBottomNavItem(
                        icon = Icons.Default.Assignment,
                        label = if (language == AppLanguage.URDU) "بکنگز" else "Bookings",
                        isActive = currentNavTab == "bookings",
                        onClick = { currentNavTab = "bookings" }
                    )
                    ProfessionalBottomNavItem(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        label = if (language == AppLanguage.URDU) "مدد" else "Help",
                        isActive = currentNavTab == "help",
                        onClick = { currentNavTab = "help" }
                    )
                    ProfessionalBottomNavItem(
                        icon = Icons.Default.Person,
                        label = if (language == AppLanguage.URDU) "پروفائل" else "Profile",
                        isActive = currentNavTab == "profile",
                        onClick = { currentNavTab = "profile" }
                    )
                }
            }
        }
    }
}
}

fun getCategoryVectorIcon(id: String): ImageVector {
    return when (id.lowercase()) {
        "dry_cleaning", "laundry" -> Icons.Default.Iron
        "cleaning" -> Icons.Default.CleaningServices
        "ac_repair", "ac" -> Icons.Default.Thermostat
        "car_care", "car" -> Icons.Default.DirectionsCar
        "plumbing" -> Icons.Default.Plumbing
        "electrical" -> Icons.Default.ElectricBolt
        "painting" -> Icons.Default.FormatPaint
        else -> Icons.Default.Handyman
    }
}

fun getCategoryTint(id: String): Color {
    // Cohesive 3-tone architectural palette: Cobalt Azure, Craftsman Terracotta, Deep Slate Teal
    return when (id.lowercase()) {
        "dry_cleaning", "laundry", "electrical", "carpentry" -> Color(0xFFE05324)  // Craftsman Terracotta
        "cleaning", "painting" -> Color(0xFF0F766E)                                // Deep Slate Teal
        else -> Color(0xFF0067D9)                                                  // Cobalt Azure
    }
}

@Composable
fun ProfessionalCategoryCard(
    item: ServiceCategoryItem,
    language: AppLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
        ),
        label = "category_card_press"
    )

    val tint = getCategoryTint(item.id)
    val icon = getCategoryVectorIcon(item.id)

    Box(
        modifier = modifier
            .scale(scale)
            .liquidGlassCard(
                shape = RoundedCornerShape(20.dp),
                backgroundColor = Color.White.copy(alpha = 0.72f),
                elevation = if (isPressed) 2.dp else 5.dp,
                borderBrush = AppleGlassSpecularBorder
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
            .testTag("cat_card_${item.id}")
            .padding(vertical = 15.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Jewel-Toned Apple Squircle Emblem with Specular Rim
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                tint.copy(alpha = 0.20f),
                                tint.copy(alpha = 0.06f)
                            )
                        )
                    )
                    .border(
                        0.75.dp,
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.70f),
                                tint.copy(alpha = 0.25f)
                            )
                        ),
                        RoundedCornerShape(15.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Deep Slate SF Pro bold label
            Text(
                text = Strings.get(item.nameKey, language),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                textAlign = TextAlign.Center,
                lineHeight = 15.sp,
                maxLines = 2,
                letterSpacing = (-0.2).sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
fun ProfessionalBottomNavItem(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (isActive) {
                    Modifier
                        .background(com.example.ui.theme.AppleIrisPrimary.copy(alpha = 0.12f))
                        .border(0.75.dp, com.example.ui.theme.AppleIrisPrimary.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
                } else Modifier
            )
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 16.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) com.example.ui.theme.AppleIrisPrimary else Color(0xFF475569),
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) com.example.ui.theme.AppleIrisPrimary else Color(0xFF475569),
                letterSpacing = (-0.1).sp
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
                    "کیٹیگری منتخب کریں یا اپنا مسئلہ بیان کریں۔ اپنا بجٹ اور مقام درج کریں، اور قریبی تصدیق شدہ کاریگر آپ کی درخواست پر بولیاں لگائیں گے۔"
                else
                    "Select a category or use AI problem description. Enter your location and price offer, and nearby verified professionals will bid on your request."
            ),
            Pair(
                if (language == AppLanguage.URDU) "ادائیگی کیسے کی جاتی ہے؟" else "How does payment work?",
                if (language == AppLanguage.URDU)
                    "قیمت کا تعین کام سے پہلے باہمی رضامندی سے ہوتا ہے۔ کام تسلی بخش مکمل ہونے کے بعد آپ براہ راست کیش یا آن لائن ادائیگی کر سکتے ہیں۔"
                else
                    "Prices are agreed upon before work starts. You pay the provider directly via Cash or digital transfer only after the job is completed to your satisfaction."
            ),
            Pair(
                if (language == AppLanguage.URDU) "کیا کام کی وارنٹی یا ضمانت ہے؟" else "What is HomEase's Quality Guarantee?",
                if (language == AppLanguage.URDU)
                    "ہمارے تمام ماہرین شناختی کارڈ سے تصدیق شدہ ہیں۔ اگر کام کے دوران کوئی خرابی پیش آئے تو ہماری سپورٹ ٹیم فوری مدد فراہم کرتی ہے۔"
                else
                    "All providers are CNIC-verified and vetted. In the rare event of service dissatisfaction or issues, our support team mediates and provides coverage."
            ),
            Pair(
                if (language == AppLanguage.URDU) "کیا بکنگ منسوخ کی جا سکتی ہے؟" else "Can I cancel or reschedule a booking?",
                if (language == AppLanguage.URDU)
                    "جی ہاں، کاریگر کی آمد سے قبل آپ کسی بھی وقت بغیر کسی فیس کے بکنگ منسوخ یا وقت تبدیل کر سکتے ہیں۔"
                else
                    "Yes, you can cancel or reschedule any booking free of charge before the provider arrives at your address."
            ),
            Pair(
                if (language == AppLanguage.URDU) "کسی مسئلے یا شکایت کی اطلاع کیسے دیں؟" else "How do I report an issue or dispute?",
                if (language == AppLanguage.URDU)
                    "نیچے دیے گئے فارم سے شکایت درج کریں یا ہماری 24/7 ہیلپ لائن 042-111-HOME پر رابطہ کریں۔ ہم 15 منٹ میں مدد فراہم کرتے ہیں۔"
                else
                    "Use the issue reporting form below or contact our 24/7 hotline at 042-111-HOME (4663). Our team investigates and resolves disputes quickly."
            )
        )
    }

    val issueCategories = remember(language) {
        listOf(
            "Quality of Work" to if (language == AppLanguage.URDU) "کام کا معیار" else "Quality of Work",
            "Payment/Charges" to if (language == AppLanguage.URDU) "ادائیگی/بل" else "Payment/Billing",
            "Provider Conduct" to if (language == AppLanguage.URDU) "کاریگر کا رویہ" else "Provider Conduct",
            "Booking Delay" to if (language == AppLanguage.URDU) "تاخیر" else "Delay",
            "Other" to if (language == AppLanguage.URDU) "دیگر" else "Other"
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("customer_help_screen")
            .testTag("customer_help_view"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassCard(shape = RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(DeepIndigoContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = DeepIndigo,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (language == AppLanguage.URDU) "مدد اور رہنمائی" else "Help & Support",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = TextSlate
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (language == AppLanguage.URDU) "24/7 کسٹمر اسسٹنس • اکثر پوچھے جانے والے سوالات" else "24/7 Customer Assistance • FAQs & Problem Resolution",
                        fontSize = 12.sp,
                        color = TextSlateMuted
                    )
                }
            }
        }

        // Quick Contact Channels
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (language == AppLanguage.URDU) "فوری رابطہ" else "Quick Contact",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSlate
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 24/7 Helpline
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("help_call_hotline_card"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(StatusGreenContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Helpline",
                                    tint = StatusGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "042-111-HOME",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = TextSlate
                            )
                            Text(
                                text = "24/7 Helpline",
                                fontSize = 10.sp,
                                color = TextSlateMuted
                            )
                        }
                    }

                    // WhatsApp Support
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("help_whatsapp_support_card"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(DeepIndigoContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = "WhatsApp",
                                    tint = DeepIndigo,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "WhatsApp Support",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = TextSlate
                            )
                            Text(
                                text = "Live Chat",
                                fontSize = 10.sp,
                                color = TextSlateMuted
                            )
                        }
                    }
                }
            }
        }

        // FAQs Section
        item {
            Text(
                text = if (language == AppLanguage.URDU) "عام سوالات (FAQ)" else "Frequently Asked Questions",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextSlate
            )
        }

        items(faqItems.size) { index ->
            val (question, answer) = faqItems[index]
            val isExpanded = expandedFaqIndex == index

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedFaqIndex = if (isExpanded) null else index }
                    .testTag("faq_item_$index"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = question,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextSlate,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            tint = DeepIndigo,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = answer,
                            fontSize = 12.sp,
                            color = Color(0xFF475569),
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        // Report an Issue / Contact Us Form
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = DeepIndigo,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "مسئلہ یا شکایت درج کریں" else "Report an Issue or Contact Us",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSlate
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (language == AppLanguage.URDU) "مسئلے کی قسم:" else "Select Category:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSlateMuted
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        issueCategories.take(3).forEach { (catKey, label) ->
                            FilterChip(
                                selected = selectedCategory == catKey,
                                onClick = { selectedCategory = catKey },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepIndigo,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        issueCategories.drop(3).forEach { (catKey, label) ->
                            FilterChip(
                                selected = selectedCategory == catKey,
                                onClick = { selectedCategory = catKey },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepIndigo,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = issueDescription,
                        onValueChange = { issueDescription = it },
                        label = { Text(if (language == AppLanguage.URDU) "مسئلے کی تفصیل بتائیں" else "Describe your issue") },
                        placeholder = { Text(if (language == AppLanguage.URDU) "کیا مسئلہ درپیش ہے؟" else "e.g., Provider arrived late, pricing dispute...", fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("help_issue_description_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    if (showSuccessBanner) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StatusGreenContainer)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.URDU)
                                    "آپ کی شکایت موصول ہو گئی۔ ہماری سپورٹ ٹیم جلد رابطہ کرے گی۔"
                                else
                                    "Your report has been submitted! Our support team will contact you within 15 minutes.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF065F46)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Button(
                        onClick = {
                            if (issueDescription.isNotBlank()) {
                                onReportIssue(selectedCategory, issueDescription)
                                showSuccessBanner = true
                                issueDescription = ""
                            }
                        },
                        enabled = issueDescription.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("help_submit_issue_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepIndigo)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "شکایت جمع کروائیں" else "Submit Report",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
