package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ServiceRequestEntity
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
import com.example.ui.components.GlassInput
import com.example.ui.components.GlassSegmentedControl
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.JobCancellationDialog
import com.example.ui.components.JobDetailDialog
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.ServiceLifecycleTimeline
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePeach
import com.example.ui.theme.ConciergePeachSoft
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.HomEaseUiFont
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.MutedLichen
import com.example.ui.theme.homEaseFontFor
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Customer Activity & Active Resolution View ("Activity" tab)
 */
@Composable
fun CustomerBookingsView(
    allRequests: List<ServiceRequestEntity>,
    language: AppLanguage,
    onRateJob: (ServiceRequestEntity) -> Unit,
    onViewLiveJob: (Long) -> Unit,
    onOpenLiveTracking: (ServiceRequestEntity) -> Unit = {},
    onApproveQuote: (ServiceRequestEntity) -> Unit = {},
    onOpenChat: (ServiceRequestEntity) -> Unit = {},
    onStartCall: (ServiceRequestEntity) -> Unit = {},
    onCancelJob: (ServiceRequestEntity, String) -> Unit = { _, _ -> },
    onStartNewBooking: () -> Unit
) {
    val isUrdu = language == AppLanguage.URDU
    val displayFont = homEaseFontFor(language, display = true)
    val uiFont = homEaseFontFor(language)

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedJobForDetails by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var quoteReviewJob by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var jobToCancel by remember { mutableStateOf<ServiceRequestEntity?>(null) }

    if (quoteReviewJob != null) {
        RepairQuoteReviewScreen(
            job = quoteReviewJob!!,
            language = language,
            onBack = { quoteReviewJob = null },
            onApprove = {
                val target = quoteReviewJob!!
                quoteReviewJob = null
                onApproveQuote(target)
            },
            onOpenChat = { onOpenChat(quoteReviewJob!!) },
            onStartCall = { onStartCall(quoteReviewJob!!) }
        )
        return
    }

    if (selectedJobForDetails != null) {
        JobDetailDialog(
            job = selectedJobForDetails!!,
            isProviderPerspective = false,
            language = language,
            onDismiss = { selectedJobForDetails = null }
        )
    }

    if (jobToCancel != null) {
        JobCancellationDialog(
            role = UserRole.CUSTOMER,
            language = language,
            onDismiss = { jobToCancel = null },
            onConfirm = { reason ->
                val target = jobToCancel!!
                jobToCancel = null
                onCancelJob(target, reason)
            }
        )
    }

    val activeRequests = allRequests.filter { it.status != "COMPLETED" && it.status != "CANCELLED" }
    val pastRequests = allRequests.filter { it.status == "COMPLETED" || it.status == "CANCELLED" }

    CompositionLocalProvider(LocalLayoutDirection provides if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ConciergePaper)
        ) {
            Text(
                text = Strings.get("nav_activity", language),
                fontFamily = displayFont,
                fontSize = 31.sp,
                fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.ExtraBold,
                color = ConciergeInk,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )

            GlassSegmentedControl(
                items = listOf(
                    "${Strings.get("tab_active", language)} (${activeRequests.size})",
                    "${Strings.get("tab_past", language)} (${pastRequests.size})"
                ),
                selectedIndex = selectedTab,
                onItemSelected = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                itemTestTags = listOf("customer_tab_active", "customer_tab_past")
            )

            if (selectedTab == 0) {
                if (activeRequests.isEmpty()) {
                    EmptyBookingsState(
                        title = Strings.get("no_active_bookings", language),
                        description = Strings.get("no_active_bookings_sub", language),
                        buttonText = Strings.get("request_service", language),
                        onAction = onStartNewBooking
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(activeRequests, key = { it.id }) { job ->
                            CustomerActiveJobCard(
                                job = job,
                                language = language,
                                onRateClick = { onRateJob(job) },
                                onViewLiveClick = {
                                    if (job.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
                                        onOpenLiveTracking(job)
                                    } else {
                                        onViewLiveJob(job.id)
                                    }
                                },
                                onReviewQuote = { quoteReviewJob = job },
                                onApproveQuote = { onApproveQuote(job) },
                                onOpenChat = { onOpenChat(job) },
                                onStartCall = { onStartCall(job) },
                                onCancelClick = { jobToCancel = job },
                                onDetailsClick = { selectedJobForDetails = job }
                            )
                        }
                    }
                }
            } else {
                if (pastRequests.isEmpty()) {
                    EmptyBookingsState(
                        title = Strings.get("no_past_bookings", language),
                        description = Strings.get("no_past_bookings_sub", language),
                        buttonText = null,
                        onAction = {}
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(pastRequests, key = { it.id }) { job ->
                            CustomerPastJobCard(
                                job = job,
                                language = language,
                                onClick = { selectedJobForDetails = job }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Concierge Repair Quote Review Screen (HomEase-Concierge.png Frame 4)
 * Strictly renders authoritative persisted amounts (repaired quote + disclosed inspection fee).
 */
@Composable
fun RepairQuoteReviewScreen(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onBack: () -> Unit,
    onApprove: () -> Unit,
    onOpenChat: () -> Unit = {},
    onStartCall: () -> Unit = {}
) {
    val isUrdu = language == AppLanguage.URDU
    val displayFont = homEaseFontFor(language, display = true)
    val uiFont = homEaseFontFor(language)
    val quotedAmount = job.quotedRepairPriceRs ?: 0
    val inspectionFee = if (job.bookingType.equals("diagnostic", ignoreCase = true) && job.diagnosticFeeRs > 0) {
        job.diagnosticFeeRs
    } else 0
    val authoritativeTotal = quotedAmount + inspectionFee
    val providerName = job.selectedProviderName.cleanOrNull()
        ?: (if (isUrdu) "تصدیق شدہ ٹیکنیشن" else "Verified Technician")

    CompositionLocalProvider(LocalLayoutDirection provides if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr) {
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
                        text = if (isUrdu) "مرمت کی قیمت" else "Repair quote",
                        fontFamily = uiFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.size(48.dp))
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ConciergePaper)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = ConciergeHairline)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PrimaryCtaButton(
                            text = if (isUrdu) {
                                "مرمت منظور کریں · Rs ${NumberFormat.getInstance().format(quotedAmount)}"
                            } else {
                                "Approve repair · Rs ${NumberFormat.getInstance().format(quotedAmount)}"
                            },
                            enabled = quotedAmount > 0,
                            onClick = onApprove,
                            testTag = "approve_quote_confirm_btn_${job.id}"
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
                Text(
                    text = if (isUrdu) "کیا آگے بڑھنے کے لیے\nتیار ہیں؟" else "Ready to go ahead?",
                    fontFamily = displayFont,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.ExtraBold,
                    color = ConciergeInk
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryVectorEmblem(categoryId = job.categoryId, boxSize = 48.dp, iconPadding = 10.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = job.assetName.ifBlank { job.serviceTitle },
                            fontFamily = uiFont,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = job.serviceTitle,
                            fontFamily = uiFont,
                            fontSize = 13.5.sp,
                            color = ConciergeQuiet
                        )
                    }
                }

                // Opaque Elevated Quote Breakdown Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ConciergeCard,
                    border = BorderStroke(1.dp, ConciergeHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = (if (isUrdu) "مرمت کا تخمینہ" else "REPAIR QUOTE"),
                            fontFamily = uiFont,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeQuiet,
                            letterSpacing = 0.7.sp
                        )
                        Text(
                            text = job.description.ifBlank { job.serviceTitle },
                            fontFamily = uiFont,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = "Rs ${NumberFormat.getInstance().format(quotedAmount)}",
                            fontFamily = displayFont,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Medium,
                            color = ConciergeInk
                        )

                        if (inspectionFee > 0) {
                            HorizontalDivider(color = ConciergeHairline)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isUrdu) "پہلے سے طے شدہ معائنہ فیس (الگ)" else "Disclosed inspection fee (visit)",
                                    fontSize = 14.sp,
                                    color = ConciergeQuiet
                                )
                                Text(
                                    text = "Rs ${NumberFormat.getInstance().format(inspectionFee)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergeInk
                                )
                            }
                            Text(
                                text = if (isUrdu) {
                                    "منظوری کے بعد مرمت کی قیمت Rs ${NumberFormat.getInstance().format(quotedAmount)} محفوظ ہو جائے گی۔"
                                } else {
                                    "Approving confirms agreed repair price of Rs ${NumberFormat.getInstance().format(quotedAmount)} (separate from inspection fee)."
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = ConciergePine
                            )
                        }
                    }
                }

                // Technician Contact Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InitialsAvatar(name = providerName, isProvider = true, size = 46.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = providerName,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergeInk
                            )
                            Text(
                                text = Strings.get("my_home_technician_label", language),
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
                            Icon(Icons.Default.Message, contentDescription = "Message", tint = ConciergePine, modifier = Modifier.size(19.dp))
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

                // Safeguarding Note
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
                    Text(
                        text = if (isUrdu) {
                            "$providerName آپ کی منظوری کے بعد ہی مرمت کا کام شروع کر سکتے ہیں۔"
                        } else {
                            "$providerName can start the repair only after you approve this quote."
                        },
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = ConciergeInk
                    )
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onBack) {
                        Text(
                            text = if (isUrdu) "بعد میں جائزہ لیں" else "Review later",
                            fontWeight = FontWeight.Bold,
                            color = ConciergePine
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dedicated My Home Screen — Persistent Service Memory
 * Uses vector discipline icons (no fabricated equipment photos) and strict historical data.
 */
@Composable
fun CustomerMyHomeView(
    completedJobs: List<ServiceRequestEntity>,
    language: AppLanguage,
    onLinkAsset: (ServiceRequestEntity, String) -> Unit,
    onRequestFollowUp: (ServiceRequestEntity) -> Unit,
    onStartNewBooking: () -> Unit
) {
    val isUrdu = language == AppLanguage.URDU
    val displayFont = homEaseFontFor(language, display = true)
    val uiFont = homEaseFontFor(language)

    var editingJobId by remember { mutableStateOf<Long?>(null) }
    var assetInput by remember { mutableStateOf("") }
    var selectedJobForDetails by remember { mutableStateOf<ServiceRequestEntity?>(null) }

    if (selectedJobForDetails != null) {
        JobDetailDialog(
            job = selectedJobForDetails!!,
            isProviderPerspective = false,
            language = language,
            onDismiss = { selectedJobForDetails = null }
        )
    }

    val namedAssets = completedJobs
        .filter { it.assetName.isNotBlank() }
        .groupBy { it.assetName.trim() }

    CompositionLocalProvider(LocalLayoutDirection provides if (isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ConciergePaper)
                .testTag("my_home_screen"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = Strings.get("nav_my_home", language),
                        fontFamily = displayFont,
                        fontSize = 31.sp,
                        fontWeight = if (isUrdu) FontWeight.Bold else FontWeight.ExtraBold,
                        color = ConciergeInk
                    )
                    Text(
                        text = if (isUrdu) "آپ کے آلات اور مکمل شدہ خدمات کا مستند ریکارڈ۔" else "Your equipment and verified service history.",
                        fontFamily = uiFont,
                        fontSize = 14.sp,
                        color = ConciergeQuiet,
                        lineHeight = 20.sp
                    )
                }
            }

            if (completedJobs.isEmpty()) {
                item {
                    EmptyBookingsState(
                        title = Strings.get("my_home_empty_title", language),
                        description = Strings.get("my_home_empty_sub", language),
                        buttonText = Strings.get("request_service", language),
                        onAction = onStartNewBooking
                    )
                }
            } else {
                if (namedAssets.isNotEmpty()) {
                    items(namedAssets.entries.toList(), key = { "asset_${it.key}" }) { (asset, visits) ->
                        val latest = visits.maxByOrNull { it.completedAt ?: it.createdAt }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ConciergeCard,
                            border = BorderStroke(1.dp, ConciergeHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (latest != null) selectedJobForDetails = latest }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    CategoryVectorEmblem(
                                        categoryId = latest?.categoryId ?: "ac_repair",
                                        boxSize = 48.dp,
                                        iconPadding = 10.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = asset,
                                            fontFamily = uiFont,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ConciergeInk
                                        )
                                        val latestDate = latest?.let { formatDate(it.completedAt ?: it.createdAt) } ?: ""
                                        Text(
                                            text = "${visits.size} ${Strings.get("my_home_recorded_visit", language)} · $latestDate",
                                            fontSize = 12.5.sp,
                                            color = ConciergeQuiet
                                        )
                                    }
                                }
                                if (latest != null) {
                                    IconButton(onClick = { onRequestFollowUp(latest) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = Strings.get("my_home_request_followup", language),
                                            tint = ConciergePine
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    EditorialSectionHeader(
                        title = Strings.get("my_home_records_section", language)
                    )
                }

                items(completedJobs.sortedByDescending { it.completedAt ?: it.createdAt }, key = { "mem_${it.id}" }) { job ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ConciergeCard,
                        border = BorderStroke(1.dp, ConciergeHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedJobForDetails = job }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MossJade,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = formatDate(job.completedAt ?: job.createdAt),
                                        fontSize = 12.sp,
                                        color = ConciergeQuiet
                                    )
                                }
                                if (job.agreedPriceRs > 0) {
                                    Text(
                                        text = "Rs ${NumberFormat.getInstance().format(job.agreedPriceRs)}",
                                        fontFamily = HomEaseDisplayFont,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ConciergePine
                                    )
                                }
                            }

                            Text(
                                text = job.serviceTitle,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergeInk
                            )

                            if (job.description.isNotBlank()) {
                                Text(
                                    text = job.description,
                                    fontSize = 13.sp,
                                    color = ConciergeQuiet,
                                    lineHeight = 18.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${Strings.get("my_home_technician_label", language)}: ${job.selectedProviderName.cleanOrNull() ?: "Verified Specialist"}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ConciergeInk
                                )
                                if ((job.ratingGiven ?: 0) > 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = CedarAmber, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(text = "${job.ratingGiven}.0", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ConciergeInk)
                                    }
                                }
                            }

                            if (editingJobId == job.id) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ConciergeTint)
                                        .border(1.dp, ConciergeHairline, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = Strings.get("my_home_asset_dialog_sub", language),
                                        fontSize = 12.sp,
                                        color = ConciergeQuiet
                                    )
                                    GlassInput(
                                        value = assetInput,
                                        onValueChange = { assetInput = it },
                                        placeholder = Strings.get("intake_asset_hint", language),
                                        textFieldTestTag = "asset_tag_input",
                                        minHeight = 44.dp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GlassButton(
                                            text = Strings.get("save", language),
                                            variant = GlassButtonVariant.PROMINENT,
                                            height = 38.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("save_asset_tag_btn"),
                                            onClick = {
                                                onLinkAsset(job, assetInput.trim())
                                                editingJobId = null
                                            }
                                        )
                                        GlassButton(
                                            text = Strings.get("cancel", language),
                                            variant = GlassButtonVariant.GHOST,
                                            height = 38.dp,
                                            onClick = { editingJobId = null }
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassButton(
                                        text = if (job.assetName.isNotBlank()) job.assetName else Strings.get("my_home_link_asset", language),
                                        variant = GlassButtonVariant.SUBTLE,
                                        leadingIcon = Icons.Default.Edit,
                                        height = 38.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("link_asset_btn_${job.id}"),
                                        onClick = {
                                            assetInput = job.assetName
                                            editingJobId = job.id
                                        }
                                    )
                                    GlassButton(
                                        text = Strings.get("my_home_request_followup", language),
                                        variant = GlassButtonVariant.SURFACE,
                                        height = 38.dp,
                                        onClick = { onRequestFollowUp(job) }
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

/**
 * Provider Bookings & Job History View ("Jobs" tab)
 */
enum class ProviderJobsFilter {
    ACTIVE,
    TODAY,
    UPCOMING,
    OFFERS,
    COMPLETED
}

@Composable
fun ProviderBookingsView(
    allJobs: List<ServiceRequestEntity>,
    language: AppLanguage,
    selectedFilter: ProviderJobsFilter = ProviderJobsFilter.ACTIVE,
    onSelectFilter: (ProviderJobsFilter) -> Unit = {},
    submittedOffersByJobId: Map<String, com.example.data.db.JobOfferEntity> = emptyMap(),
    availableJobsById: Map<String, ServiceRequestEntity> = emptyMap(),
    onOpenJobDetails: (ServiceRequestEntity) -> Unit = {},
    onAcceptHomeaseCounteroffer: (com.example.data.db.JobOfferEntity) -> Unit = {},
    onDeclineHomeaseCounteroffer: (com.example.data.db.JobOfferEntity) -> Unit = {},
    onNavigateToWork: () -> Unit = {}
) {
    var internalFilter by remember(selectedFilter) { mutableStateOf(selectedFilter) }
    val activeFilter = internalFilter
    var selectedJobForDetails by remember { mutableStateOf<ServiceRequestEntity?>(null) }

    if (selectedJobForDetails != null) {
        JobDetailDialog(
            job = selectedJobForDetails!!,
            isProviderPerspective = true,
            language = language,
            onDismiss = { selectedJobForDetails = null }
        )
    }

    val activeJobs = allJobs.filter {
        it.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS", "AWAITING_CUSTOMER_CONFIRMATION")
    }
    val todayIso = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    val todayShort = remember {
        java.text.SimpleDateFormat("d MMM", Locale.US).format(Date()).lowercase()
    }
    val todayShortRev = remember {
        java.text.SimpleDateFormat("MMM d", Locale.US).format(Date()).lowercase()
    }
    val todayJobs = activeJobs.filter { job ->
        val sched = job.preferredSchedule.lowercase()
        sched.isBlank() || sched.contains("today") ||
            sched.contains("asap") || sched.contains("now") ||
            sched.contains(todayIso) || sched.contains(todayShort) ||
            sched.contains(todayShortRev) || job.urgencyLevel.equals("URGENT", true)
    }
    val upcomingJobs = activeJobs.filter { job ->
        job !in todayJobs
    }
    val pendingOffers = submittedOffersByJobId.entries.filter { (_, offer) ->
        offer.status.equals("pending", ignoreCase = true)
    }
    val pastJobs = allJobs.filter { it.status == "COMPLETED" }
    val totalAgreedCompleted = pastJobs.sumOf { if (it.agreedPriceRs > 0) it.agreedPriceRs else it.budgetRs }
    val awaitingConfirmRs = activeJobs
        .filter { it.status == "AWAITING_CUSTOMER_CONFIRMATION" }
        .sumOf { if (it.agreedPriceRs > 0) it.agreedPriceRs else it.budgetRs }
    val isUr = language == AppLanguage.URDU

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ConciergePaper)
    ) {
        Text(
            text = Strings.get("nav_jobs", language),
            fontFamily = homEaseFontFor(language, display = true),
            fontSize = 30.sp,
            fontWeight = FontWeight.Medium,
            color = ConciergeInk,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )

        GlassSegmentedControl(
            items = listOf(
                "${Strings.get("tab_active", language)} (${activeJobs.size})",
                "${Strings.get("tab_completed", language)} (${pastJobs.size})"
            ),
            selectedIndex = if (activeFilter == ProviderJobsFilter.COMPLETED) 1 else 0,
            onItemSelected = { idx ->
                val next = if (idx == 1) ProviderJobsFilter.COMPLETED else ProviderJobsFilter.ACTIVE
                internalFilter = next
                onSelectFilter(next)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            itemTestTags = listOf("provider_tab_active", "provider_tab_past")
        )

        // Sub-filter strip across Active, Today, Upcoming, Offers, and Completed
        val chips = listOf(
            ProviderJobsFilter.ACTIVE to (if (isUr) "فعال (${activeJobs.size})" else "All Active (${activeJobs.size})"),
            ProviderJobsFilter.TODAY to (if (isUr) "آج (${todayJobs.size})" else "Today (${todayJobs.size})"),
            ProviderJobsFilter.UPCOMING to (if (isUr) "آئندہ (${upcomingJobs.size})" else "Upcoming (${upcomingJobs.size})"),
            ProviderJobsFilter.OFFERS to (if (isUr) "بولی (${pendingOffers.size})" else "Offers (${pendingOffers.size})"),
            ProviderJobsFilter.COMPLETED to (if (isUr) "مکمل (${pastJobs.size})" else "Done (${pastJobs.size})")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEach { (filter, label) ->
                val isSelected = activeFilter == filter
                Surface(
                    onClick = {
                        internalFilter = filter
                        onSelectFilter(filter)
                    },
                    shape = CircleShape,
                    color = if (isSelected) ConciergePine else ConciergeCard,
                    border = BorderStroke(1.dp, if (isSelected) ConciergePine else ConciergeHairline)
                ) {
                    Text(
                        text = label,
                        fontFamily = homEaseFontFor(language),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) Color.White else ConciergeQuiet,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        when (activeFilter) {
            ProviderJobsFilter.OFFERS -> {
                if (pendingOffers.isEmpty()) {
                    EmptyBookingsState(
                        title = if (isUr) "کوئی زیر التوا پیشکش نہیں" else "No pending offers right now",
                        description = if (isUr) "نئی درخواستوں پر بھیجی گئی بولیاں یہاں نظر آئیں گی۔" else "Offers you submit on nearby requests will appear here until accepted or withdrawn.",
                        buttonText = if (isUr) "ورک ٹیب دیکھیں" else "Browse Requests",
                        onAction = onNavigateToWork
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(pendingOffers, key = { (_, offer) -> offer.id }) { (jobId, offer) ->
                            val matchingJob = availableJobsById[jobId]
                            val offeredAmount = if (offer.counterPriceRs > 0) offer.counterPriceRs else offer.offerPriceRs
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = ConciergeCard,
                                border = BorderStroke(1.dp, ConciergeHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToWork() }
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val hasCounter = offer.negotiationState == "homease_counter_sent" && (offer.homeaseCounterPriceRs ?: 0) > 0
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GlassBadge(
                                            text = when {
                                                hasCounter -> if (isUr) "ہوم ایز کاؤنٹر آفر" else "HomEase Counteroffer"
                                                else -> if (isUr) "پیشکش زیر التوا" else "Offer Pending"
                                            },
                                            tone = if (hasCounter) GlassBadgeTone.GOLD else GlassBadgeTone.JADE,
                                            leadingDot = true
                                        )
                                        Text(
                                            text = "Rs ${NumberFormat.getInstance().format(if (hasCounter) (offer.homeaseCounterPriceRs ?: offeredAmount) else offeredAmount)}",
                                            fontFamily = HomEaseDisplayFont,
                                            fontSize = 18.sp,
                                            color = ConciergePine
                                        )
                                    }
                                    Text(
                                        text = matchingJob?.serviceTitle ?: if (isUr) "سروس درخواست" else "Service Request",
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ConciergeInk
                                    )
                                    val subMeta = listOfNotNull(
                                        matchingJob?.cityArea?.takeIf { it.isNotBlank() },
                                        if (hasCounter) "Your quote: Rs $offeredAmount" else offer.offerNote?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(text = subMeta, fontSize = 12.5.sp, color = ConciergeQuiet)
                                    }
                                    if (hasCounter) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { onAcceptHomeaseCounteroffer(offer) },
                                                modifier = Modifier.weight(1f).height(40.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = ConciergePine, contentColor = Color.White)
                                            ) {
                                                Text(
                                                    text = "Accept Rs ${offer.homeaseCounterPriceRs}",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onDeclineHomeaseCounteroffer(offer) },
                                                modifier = Modifier.height(40.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, MadderClay.copy(alpha = 0.4f)),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MadderClay)
                                            ) {
                                                Text(
                                                    text = if (isUr) "مسترد" else "Decline",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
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

            ProviderJobsFilter.COMPLETED -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ConciergePine,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("provider_completed_counter_badge")
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (isUr) "مکمل شدہ طے رقم" else "Completed Agreed Value",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                        Text(
                                            text = "Rs ${NumberFormat.getInstance().format(totalAgreedCompleted)}",
                                            fontFamily = HomEaseDisplayFont,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (isUr) "تصدیق کا انتظار" else "Awaiting Confirm",
                                            fontSize = 11.5.sp,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = "Rs ${NumberFormat.getInstance().format(awaitingConfirmRs)}",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ConciergePeach
                                        )
                                    }
                                }
                                Text(
                                    text = if (isUr) "صرف طے شدہ رقم؛ ایپ میں نقد ادائیگی کی تصدیق شامل نہیں۔" else "Agreed booking values only; in-app cash settlement is not tracked.",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    if (pastJobs.isEmpty()) {
                        item {
                            EmptyBookingsState(
                                title = Strings.get("no_completed_jobs", language),
                                description = Strings.get("no_completed_jobs_provider_sub", language),
                                buttonText = null,
                                onAction = {}
                            )
                        }
                    } else {
                        items(pastJobs, key = { it.id }) { job ->
                            ProviderPastJobCard(
                                job = job,
                                language = language,
                                onClick = { selectedJobForDetails = job }
                            )
                        }
                    }
                }
            }

            else -> {
                val filteredActive = when (activeFilter) {
                    ProviderJobsFilter.TODAY -> todayJobs
                    ProviderJobsFilter.UPCOMING -> upcomingJobs
                    else -> activeJobs
                }
                if (filteredActive.isEmpty()) {
                    val emptyTitle = when (activeFilter) {
                        ProviderJobsFilter.TODAY -> if (isUr) "آج کا کوئی فعال کام نہیں" else "No jobs scheduled for today"
                        ProviderJobsFilter.UPCOMING -> if (isUr) "کوئی آئندہ بکنگ نہیں" else "No upcoming scheduled bookings"
                        else -> Strings.get("no_active_jobs_provider", language)
                    }
                    EmptyBookingsState(
                        title = emptyTitle,
                        description = Strings.get("no_active_jobs_provider_sub", language),
                        buttonText = null,
                        onAction = {}
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredActive, key = { it.id }) { job ->
                            ProviderActiveJobItemCard(
                                job = job,
                                language = language,
                                onClick = { selectedJobForDetails = job }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerActiveJobCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onRateClick: () -> Unit,
    onViewLiveClick: () -> Unit,
    onReviewQuote: () -> Unit = {},
    onApproveQuote: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onStartCall: () -> Unit = {},
    onCancelClick: () -> Unit = {},
    onDetailsClick: () -> Unit = {}
) {
    val hasPendingQuote = (job.quotedRepairPriceRs ?: 0) > 0 && job.quoteApprovedAt == null
    val isAwaitingRating = job.status == "AWAITING_CUSTOMER_CONFIRMATION"
    val actionRequired = hasPendingQuote || isAwaitingRating
    val stepIndex = when (job.status.uppercase()) {
        "SEARCHING" -> 1
        "ACCEPTED" -> 2
        "ON_THE_WAY" -> 2
        "ARRIVED" -> 3
        "IN_PROGRESS" -> 4
        "AWAITING_CUSTOMER_CONFIRMATION", "COMPLETED" -> 5
        else -> 1
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onDetailsClick() }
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
                BookingModelBadge(bookingType = job.bookingType, language = language)
                GlassBadge(
                    text = if (actionRequired) Strings.get("action_required_badge", language) else Strings.get("no_action_needed_badge", language),
                    tone = if (actionRequired) GlassBadgeTone.GOLD else GlassBadgeTone.JADE,
                    leadingDot = true
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryVectorEmblem(categoryId = job.categoryId, boxSize = 44.dp, iconPadding = 8.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.assetName.ifBlank { job.serviceTitle },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk
                    )
                    Text(
                        text = job.fullAddress.ifBlank { job.cityArea },
                        fontSize = 13.sp,
                        color = ConciergeQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            ConciergeHorizontalProgress(currentStep = stepIndex, totalSteps = 5)

            val validProviderName = job.selectedProviderName.cleanOrNull()
            val validSchedule = job.preferredSchedule.cleanOrNull()
                ?: (if (language == AppLanguage.URDU) "آج، جلد از جلد" else "Today, ASAP")

            if (validProviderName != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ConciergeTint)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InitialsAvatar(name = validProviderName, isProvider = true, size = 36.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = validProviderName,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergeInk
                            )
                            Text(
                                text = validSchedule,
                                fontSize = 12.sp,
                                color = ConciergeQuiet
                            )
                        }
                    }
                    if (job.agreedPriceRs > 0) {
                        Text(
                            text = "Rs ${NumberFormat.getInstance().format(job.agreedPriceRs)}",
                            fontFamily = HomEaseDisplayFont,
                            fontSize = 17.sp,
                            color = ConciergePine
                        )
                    }
                }
            }

            ServiceLifecycleTimeline(
                currentStatus = job.status,
                language = language,
                hasPendingQuote = hasPendingQuote
            )

            if (hasPendingQuote) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ConciergePeachSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${Strings.get("quote_review_title", language)}: Rs ${NumberFormat.getInstance().format(job.quotedRepairPriceRs ?: 0)}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk
                        )
                        Text(
                            text = Strings.get("quote_awaiting_msg", language),
                            fontSize = 12.5.sp,
                            color = ConciergeQuiet
                        )
                        PrimaryCtaButton(
                            text = if (language == AppLanguage.URDU) "قیمت دیکھیں اور منظور کریں" else "Review & Approve Quote",
                            onClick = onReviewQuote,
                            testTag = "approve_quote_btn_${job.id}"
                        )
                    }
                }
            }

            if (isAwaitingRating) {
                PrimaryCtaButton(
                    text = Strings.get("review_and_complete", language),
                    onClick = onRateClick
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (job.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED", "IN_PROGRESS")) {
                        GlassButton(
                            text = if (language == AppLanguage.URDU) "لائیو" else "Track",
                            variant = GlassButtonVariant.PROMINENT,
                            height = 42.dp,
                            modifier = Modifier.weight(1f),
                            onClick = onViewLiveClick
                        )
                        GlassButton(
                            text = if (language == AppLanguage.URDU) "چیٹ" else "Chat",
                            variant = GlassButtonVariant.SURFACE,
                            leadingIcon = Icons.Default.Message,
                            height = 42.dp,
                            onClick = onOpenChat
                        )
                        GlassButton(
                            text = "",
                            variant = GlassButtonVariant.SURFACE,
                            leadingIcon = Icons.Default.Call,
                            height = 42.dp,
                            onClick = onStartCall
                        )
                        if (job.status in listOf("ACCEPTED", "ON_THE_WAY", "ARRIVED")) {
                            GlassButton(
                                text = "",
                                variant = GlassButtonVariant.DESTRUCTIVE,
                                leadingIcon = Icons.Default.Close,
                                height = 42.dp,
                                onClick = onCancelClick
                            )
                        }
                    } else {
                        GlassButton(
                            text = Strings.get("view_progress", language),
                            variant = GlassButtonVariant.PROMINENT,
                            height = 42.dp,
                            modifier = Modifier.weight(1f),
                            onClick = onViewLiveClick
                        )
                        GlassButton(
                            text = Strings.get("cancel", language),
                            variant = GlassButtonVariant.DESTRUCTIVE,
                            height = 42.dp,
                            onClick = onCancelClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerPastJobCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onClick: () -> Unit = {}
) {
    val isCancelled = job.status == "CANCELLED"
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isCancelled) Icons.Default.Close else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isCancelled) MutedLichen else MossJade,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCancelled) "Cancelled" else Strings.get("status_completed", language),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCancelled) MutedLichen else MossJade
                    )
                }
                Text(
                    text = formatDate(job.completedAt ?: job.createdAt),
                    fontSize = 11.5.sp,
                    color = ConciergeQuiet
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = job.serviceTitle,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = ConciergeInk
            )

            if (job.assetName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                GlassBadge(text = job.assetName, tone = GlassBadgeTone.VIOLET)
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = job.selectedProviderName.cleanOrNull() ?: job.fullAddress,
                    fontSize = 12.5.sp,
                    color = ConciergeQuiet
                )
                if (job.agreedPriceRs > 0) {
                    Text(
                        text = "Rs ${NumberFormat.getInstance().format(job.agreedPriceRs)}",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 16.sp,
                        color = ConciergePine
                    )
                }
            }
        }
    }
}

@Composable
fun ProviderActiveJobItemCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onClick: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassBadge(text = job.status.replace('_', ' '), tone = GlassBadgeTone.JADE, leadingDot = true)
                if (job.agreedPriceRs > 0 || job.budgetRs > 0) {
                    Text(
                        text = "Rs ${NumberFormat.getInstance().format(if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs)}",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 18.sp,
                        color = ConciergePine
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = job.serviceTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ConciergeInk)
            Text(text = "${job.customerName} · ${job.fullAddress.ifBlank { job.cityArea }}", fontSize = 13.sp, color = ConciergeQuiet)
        }
    }
}

@Composable
fun ProviderPastJobCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onClick: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MossJade, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = formatDate(job.completedAt ?: job.createdAt), fontSize = 12.sp, color = ConciergeQuiet)
                }
                Text(
                    text = "Rs ${NumberFormat.getInstance().format(if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs)}",
                    fontFamily = HomEaseDisplayFont,
                    fontSize = 17.sp,
                    color = ConciergePine
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = job.serviceTitle, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = ConciergeInk)
            Text(text = "${job.customerName} · ${job.cityArea.ifBlank { job.fullAddress }}", fontSize = 12.5.sp, color = ConciergeQuiet)
        }
    }
}

@Composable
fun EmptyBookingsState(
    title: String,
    description: String,
    buttonText: String? = null,
    onAction: () -> Unit = {}
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        shape = RoundedCornerShape(20.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(ConciergePineSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Assignment, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(28.dp))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                fontFamily = HomEaseUiFont,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = ConciergeInk,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = ConciergeQuiet,
                textAlign = TextAlign.Center
            )
            if (buttonText != null) {
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryCtaButton(text = buttonText, onClick = onAction)
            }
        }
    }
}

private fun String?.cleanOrNull(): String? {
    val trimmed = this?.trim().orEmpty()
    return if (trimmed.isBlank() || trimmed.equals("null", ignoreCase = true)) null else trimmed
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
