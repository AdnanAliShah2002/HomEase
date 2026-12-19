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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.UserRole
import com.example.ui.components.BookingModelBadge
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassBadgeTone
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassButtonVariant
import com.example.ui.components.GlassInput
import com.example.ui.components.GlassSegmentedControl
import com.example.ui.components.JobCancellationDialog
import com.example.ui.components.JobDetailDialog
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.ServiceLifecycleTimeline
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.LinenWhite
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.MutedLichen
import com.example.ui.theme.OatGround
import com.example.ui.theme.PineInk
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SageTintSurface
import com.example.ui.theme.SlateMoss
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Customer Activity & Active Resolution View
 * Continuous timeline backed exclusively by real persisted states and authoritative actions.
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
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedJobForDetails by remember { mutableStateOf<ServiceRequestEntity?>(null) }
    var jobToCancel by remember { mutableStateOf<ServiceRequestEntity?>(null) }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OatGround)
    ) {
        GlassSegmentedControl(
            items = listOf(
                "${Strings.get("tab_active", language)} (${activeRequests.size})",
                "${Strings.get("tab_past", language)} (${pastRequests.size})"
            ),
            selectedIndex = selectedTab,
            onItemSelected = { selectedTab = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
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
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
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
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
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

/**
 * Dedicated My Home Screen — Persistent Service Memory
 * Grounded strictly in verified COMPLETED jobs. Never fabricates equipment health scores,
 * maintenance predictions, or warranties.
 */
@Composable
fun CustomerMyHomeView(
    completedJobs: List<ServiceRequestEntity>,
    language: AppLanguage,
    onLinkAsset: (ServiceRequestEntity, String) -> Unit,
    onRequestFollowUp: (ServiceRequestEntity) -> Unit,
    onStartNewBooking: () -> Unit
) {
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(OatGround)
            .testTag("my_home_screen"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = Strings.get("my_home_title", language),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PineInk,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = Strings.get("my_home_subtitle", language),
                    fontSize = 13.5.sp,
                    color = SlateMoss,
                    lineHeight = 19.sp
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
            // Named Household Assets section (real grouped counts only)
            if (namedAssets.isNotEmpty()) {
                item {
                    EditorialSectionHeader(
                        title = Strings.get("my_home_assets_section", language)
                    )
                }
                items(namedAssets.entries.toList(), key = { "asset_${it.key}" }) { (asset, visits) ->
                    val latest = visits.maxByOrNull { it.completedAt ?: it.createdAt }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = LinenWhite,
                        border = BorderStroke(1.dp, HairlineStone),
                        modifier = Modifier.fillMaxWidth()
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
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ForestContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Inventory2,
                                        contentDescription = null,
                                        tint = ForestPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = asset,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PineInk
                                    )
                                    val latestDate = latest?.let { formatDate(it.completedAt ?: it.createdAt) } ?: ""
                                    Text(
                                        text = "${visits.size} ${Strings.get("my_home_recorded_visit", language)} · $latestDate",
                                        fontSize = 12.5.sp,
                                        color = SlateMoss
                                    )
                                }
                            }
                            if (latest != null) {
                                GlassButton(
                                    text = Strings.get("my_home_request_followup", language),
                                    variant = GlassButtonVariant.SUBTLE,
                                    height = 38.dp,
                                    onClick = { onRequestFollowUp(latest) }
                                )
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
                    color = LinenWhite,
                    border = BorderStroke(1.dp, HairlineStone),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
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
                                    color = SlateMoss
                                )
                            }
                            if (job.agreedPriceRs > 0) {
                                Text(
                                    text = "Rs ${NumberFormat.getInstance().format(job.agreedPriceRs)}",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MossJade
                                )
                            }
                        }

                        Text(
                            text = job.serviceTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PineInk
                        )

                        if (job.description.isNotBlank()) {
                            Text(
                                text = job.description,
                                fontSize = 13.sp,
                                color = SlateMoss,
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
                                text = "${Strings.get("my_home_technician_label", language)}: ${job.selectedProviderName ?: "Verified Specialist"}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = PineInk
                            )
                            if ((job.ratingGiven ?: 0) > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = CedarAmber,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${job.ratingGiven}.0",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PineInk
                                    )
                                }
                            }
                        }

                        if (editingJobId == job.id) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SageTintSurface)
                                    .border(1.dp, HairlineStone, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = Strings.get("my_home_asset_dialog_sub", language),
                                    fontSize = 12.sp,
                                    color = SlateMoss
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
                                    text = if (job.assetName.isNotBlank()) {
                                        job.assetName
                                    } else {
                                        Strings.get("my_home_link_asset", language)
                                    },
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

/**
 * Provider Bookings & Job History View ("Jobs" tab)
 */
@Composable
fun ProviderBookingsView(
    allJobs: List<ServiceRequestEntity>,
    language: AppLanguage,
    onOpenJobDetails: (ServiceRequestEntity) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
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
    val pastJobs = allJobs.filter { it.status == "COMPLETED" }
    val totalEarnings = pastJobs.sumOf { if (it.agreedPriceRs > 0) it.agreedPriceRs else it.budgetRs }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OatGround)
    ) {
        GlassSegmentedControl(
            items = listOf(
                "${Strings.get("tab_active", language)} (${activeJobs.size})",
                "${Strings.get("tab_completed", language)} (${pastJobs.size})"
            ),
            selectedIndex = selectedTab,
            onItemSelected = { selectedTab = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            itemTestTags = listOf("provider_tab_active", "provider_tab_past")
        )

        if (selectedTab == 0) {
            if (activeJobs.isEmpty()) {
                EmptyBookingsState(
                    title = Strings.get("no_active_jobs_provider", language),
                    description = Strings.get("no_active_jobs_provider_sub", language),
                    buttonText = null,
                    onAction = {}
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(activeJobs, key = { it.id }) { job ->
                        ProviderActiveJobItemCard(
                            job = job,
                            language = language,
                            onClick = { selectedJobForDetails = job }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = LinenWhite,
                        border = BorderStroke(1.dp, HairlineStone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_completed_counter_badge")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MossJadeContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = MossJade,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "${pastJobs.size} ${Strings.get("jobs_completed_badge", language)}",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PineInk
                                    )
                                    Text(
                                        text = Strings.get("total_earnings", language),
                                        fontSize = 12.sp,
                                        color = SlateMoss
                                    )
                                }
                            }
                            Text(
                                text = "Rs ${NumberFormat.getInstance().format(totalEarnings)}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ForestPrimary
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
    }
}

@Composable
fun CustomerActiveJobCard(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onRateClick: () -> Unit,
    onViewLiveClick: () -> Unit,
    onApproveQuote: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onStartCall: () -> Unit = {},
    onCancelClick: () -> Unit = {},
    onDetailsClick: () -> Unit = {}
) {
    val hasPendingQuote = (job.quotedRepairPriceRs ?: 0) > 0 && job.quoteApprovedAt == null
    val isAwaitingRating = job.status == "AWAITING_CUSTOMER_CONFIRMATION"
    val actionRequired = hasPendingQuote || isAwaitingRating

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
        shadowElevation = 1.dp,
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
                BookingModelBadge(
                    bookingType = job.bookingType,
                    language = language
                )
                GlassBadge(
                    text = if (actionRequired) {
                        Strings.get("action_required_badge", language)
                    } else {
                        Strings.get("no_action_needed_badge", language)
                    },
                    tone = if (actionRequired) GlassBadgeTone.GOLD else GlassBadgeTone.JADE,
                    leadingDot = true
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = job.serviceTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PineInk
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = SlateMoss,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = job.fullAddress.ifBlank { job.cityArea },
                        fontSize = 13.sp,
                        color = SlateMoss,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (job.preferredSchedule.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = SlateMoss,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${job.preferredSchedule} · ${job.urgencyLevel.lowercase().replaceFirstChar { it.uppercase() }}",
                            fontSize = 12.5.sp,
                            color = SlateMoss
                        )
                    }
                }
            }

            if (!job.selectedProviderName.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SageTintSurface)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = Strings.get("my_home_technician_label", language),
                            fontSize = 11.sp,
                            color = SageSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = job.selectedProviderName,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PineInk
                        )
                    }
                    if (job.agreedPriceRs > 0) {
                        Text(
                            text = "Rs ${NumberFormat.getInstance().format(job.agreedPriceRs)}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ForestPrimary
                        )
                    }
                }
            }

            // Continuous Persisted Service Timeline
            ServiceLifecycleTimeline(
                currentStatus = job.status,
                language = language,
                hasPendingQuote = hasPendingQuote
            )

            // Diagnostic Quote Review Box when provider submitted a pending repair quote
            if (hasPendingQuote) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CedarAmberContainer,
                    border = BorderStroke(1.dp, CedarAmber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${Strings.get("quote_review_title", language)}: Rs ${NumberFormat.getInstance().format(job.quotedRepairPriceRs ?: 0)}",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PineInk
                        )
                        Text(
                            text = Strings.get("quote_awaiting_msg", language),
                            fontSize = 12.5.sp,
                            color = SlateMoss
                        )
                        PrimaryCtaButton(
                            text = Strings.get("quote_approve_btn", language),
                            onClick = onApproveQuote,
                            testTag = "approve_quote_btn_${job.id}"
                        )
                    }
                }
            }

            // Actions Row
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
        shape = RoundedCornerShape(16.dp),
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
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
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCancelled) MutedLichen else MossJade
                    )
                }
                Text(
                    text = formatDate(job.completedAt ?: job.createdAt),
                    fontSize = 11.5.sp,
                    color = SlateMoss
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = job.serviceTitle,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PineInk
            )

            if (job.assetName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                GlassBadge(
                    text = job.assetName,
                    tone = GlassBadgeTone.VIOLET
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = job.selectedProviderName ?: job.fullAddress,
                    fontSize = 12.5.sp,
                    color = SlateMoss
                )
                if (job.agreedPriceRs > 0) {
                    Text(
                        text = "Rs ${NumberFormat.getInstance().format(job.agreedPriceRs)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ForestPrimary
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
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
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
                GlassBadge(
                    text = job.status.replace('_', ' '),
                    tone = GlassBadgeTone.JADE,
                    leadingDot = true
                )
                if (job.agreedPriceRs > 0 || job.budgetRs > 0) {
                    Text(
                        text = "Rs ${NumberFormat.getInstance().format(if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ForestPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = job.serviceTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = PineInk
            )
            Text(
                text = "${job.customerName} · ${job.fullAddress.ifBlank { job.cityArea }}",
                fontSize = 13.sp,
                color = SlateMoss
            )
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
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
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
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MossJade,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatDate(job.completedAt ?: job.createdAt),
                        fontSize = 12.sp,
                        color = SlateMoss
                    )
                }
                Text(
                    text = "Rs ${NumberFormat.getInstance().format(if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs)}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ForestPrimary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = job.serviceTitle,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PineInk
            )
            Text(
                text = "${job.customerName} · ${job.cityArea.ifBlank { job.fullAddress }}",
                fontSize = 12.5.sp,
                color = SlateMoss
            )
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
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(ForestContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Assignment,
                    contentDescription = null,
                    tint = ForestPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = PineInk,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = SlateMoss,
                textAlign = TextAlign.Center
            )
            if (buttonText != null) {
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryCtaButton(
                    text = buttonText,
                    onClick = onAction
                )
            }
        }
    }
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
