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
    onLogout: () -> Unit = {},
    onDeleteAccount: ((String?) -> Unit) -> Unit = { cb -> cb("Account deletion unavailable right now.") },
    onOpenConcierge: ((String?) -> Unit)? = null,
    onOpenVoiceConcierge: (() -> Unit)? = null,
    conciergeHasHistory: Boolean = false
) {
    var currentNavTab by remember { mutableStateOf("home") }

    var showLocationDialog by remember { mutableStateOf(false) }
    var selectedLocation by remember(user.cityArea) { mutableStateOf(user.cityArea) }
    var activeJobForRatingDialog by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showRatingDialog by remember { mutableStateOf(false) }

    LaunchedEffect(awaitingRatingJob?.id) {
        if (awaitingRatingJob != null) {
            activeJobForRatingDialog = awaitingRatingJob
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
                if (currentNavTab != "home") HomEaseTopBar(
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
                                    completedJobs = activeRequests.filter { it.status == "COMPLETED" },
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
                                    onLogout = onLogout,
                                    onDeleteAccount = onDeleteAccount
                                )
                            }
                        }

                        else -> {
                            val quote = pendingRequests.firstOrNull {
                                it.status.equals("ARRIVED", true) &&
                                    (it.quotedRepairPriceRs ?: 0) > 0 && it.quoteApprovedAt == null
                            }
                            val active = quote ?: pendingRequests.firstOrNull {
                                it.status.equals("AWAITING_CUSTOMER_CONFIRMATION", true)
                            } ?: pendingRequests.firstOrNull()
                            val completedList = activeRequests.filter { it.status == "COMPLETED" }
                            val latestCompleted = completedList.maxByOrNull { it.completedAt ?: it.createdAt }
                            val latestAssetLabel = latestCompleted?.let {
                                it.assetName.ifBlank { it.serviceTitle }
                            }
                            CustomerStart(
                                language = language,
                                location = selectedLocation,
                                guest = isGuestMode,
                                activeLabel = when {
                                    quote != null -> Strings.get("quote_review_title", language)
                                    active != null -> formatLifecycleHeadline(active.status, language)
                                    else -> null
                                },
                                activeDetail = active?.serviceTitle,
                                followUpLabel = latestAssetLabel?.let {
                                    if (language == AppLanguage.URDU) "$it — دوبارہ وزٹ کی درخواست کریں"
                                    else "Follow up on $it"
                                },
                                onFollowUp = latestCompleted?.let { job ->
                                    {
                                        launchWithContext(
                                            categoryId = job.categoryId,
                                            problem = "Follow-up on: ${job.assetName.ifBlank { job.serviceTitle }}",
                                            asset = job.assetName,
                                            aiResult = null
                                        )
                                    }
                                },
                                onActive = {
                                    when {
                                        active == null || quote != null -> currentNavTab = "activity"
                                        active.status.equals("AWAITING_CUSTOMER_CONFIRMATION", true) ->
                                            activeJobForRatingDialog = active
                                        active.status.equals("SEARCHING", true) -> onOpenRequestDetails(active.id)
                                        else -> onOpenLiveTracking(active)
                                    }
                                },
                                onArea = { showLocationDialog = true },
                                onSignIn = onSignInFromGuest,
                                onService = { category -> launchWithContext(category) },
                                detect = { request, response ->
                                    if (onDetectCategory != null) onDetectCategory(request, response)
                                    else CategoryDetectionRemoteService().detectCategory(request, response)
                                },
                                onPlan = { request, result ->
                                    val matchedAsset = completedList.firstOrNull { past ->
                                        past.assetName.isNotBlank() &&
                                            request.contains(past.assetName, ignoreCase = true)
                                    }?.assetName.orEmpty()
                                    launchWithContext(result.categoryId, request, matchedAsset, result)
                                },
                                onOpenConcierge = onOpenConcierge,
                                onOpenVoiceConcierge = onOpenVoiceConcierge,
                                conciergeHasHistory = conciergeHasHistory
                            )
                        }
                    }
                }

                // Customer Navigation Dock: Home · Activity · My Home · Profile
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(com.example.ui.theme.ConciergeCard)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(com.example.ui.theme.ConciergeHairline)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .height(30.dp)
                .clip(CircleShape)
                .background(if (isActive) com.example.ui.theme.ConciergePeachSoft else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) com.example.ui.theme.ConciergeInk else com.example.ui.theme.ConciergeQuiet,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontFamily = com.example.ui.theme.HomEaseUiFont,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = if (isActive) com.example.ui.theme.ConciergeInk else com.example.ui.theme.ConciergeQuiet,
            maxLines = 1
        )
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
