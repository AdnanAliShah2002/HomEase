package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.ui.components.BookingModelBadge
import com.example.ui.components.CategoryVectorEmblem
import com.example.ui.components.CounterOfferBottomSheet
import com.example.ui.components.HomEaseFeedbackBanner
import com.example.ui.components.HomEaseModalTone
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePeach
import com.example.ui.theme.ConciergePeachSoft
import com.example.ui.theme.ConciergePeachText
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.MadderClay
import com.example.ui.theme.homEaseFontFor
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ProviderJobAcceptScreen(
    job: ServiceRequestEntity,
    language: AppLanguage,
    providerLat: Double? = null,
    providerLng: Double? = null,
    actionError: String? = null,
    onDismissError: () -> Unit = {},
    onAccept: (ServiceRequestEntity) -> Unit,
    onReject: (ServiceRequestEntity) -> Unit,
    onCounter: (ServiceRequestEntity, Int, String?) -> Unit
) {
    val isUr = language == AppLanguage.URDU
    val uiFont = homEaseFontFor(language)
    val displayFont = homEaseFontFor(language, display = true)
    val haptic = LocalHapticFeedback.current

    val approxDistanceText = remember(providerLat, providerLng, job.lat, job.lng) {
        if (providerLat != null && providerLng != null && job.lat != null && job.lng != null) {
            val dLat = Math.toRadians(job.lat - providerLat)
            val dLng = Math.toRadians(job.lng - providerLng)
            val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(providerLat)) * Math.cos(Math.toRadians(job.lat)) *
                Math.sin(dLng / 2) * Math.sin(dLng / 2)
            val distKm = 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
            String.format(Locale.US, "Approx. %.1f km away", distKm.coerceAtLeast(0.1))
        } else {
            "Nearby in ${job.cityArea}"
        }
    }

    var timerSeconds by remember { mutableIntStateOf(45) }
    var showCounterSheet by remember { mutableStateOf(false) }

    LaunchedEffect(timerSeconds) {
        if (timerSeconds > 0) {
            delay(1000)
            timerSeconds -= 1
        } else {
            onReject(job)
        }
    }

    val progress = timerSeconds / 45f
    val formattedBudget = NumberFormat.getNumberInstance(Locale.US).format(job.budgetRs)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ConciergePaper
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Ping Bar & Countdown
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ConciergePeachSoft,
                        border = BorderStroke(1.dp, ConciergePeach.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = ConciergePeachText,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isUr) "قریبی نئی درخواست" else "New Visit Request Nearby",
                                fontFamily = uiFont,
                                color = ConciergePeachText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    IconButton(
                        onClick = { onReject(job) },
                        modifier = Modifier.testTag("dismiss_ping_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = ConciergeQuiet)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = if (timerSeconds < 15) MadderClay else ConciergePine,
                        trackColor = ConciergeHairline
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = if (isUr) "${timerSeconds} سیکنڈ باقی" else "Expires in ${timerSeconds}s",
                            fontSize = 11.5.sp,
                            color = if (timerSeconds < 15) MadderClay else ConciergeQuiet,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Main Details Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("incoming_job_fullscreen_card"),
                    shape = RoundedCornerShape(22.dp),
                    color = ConciergeCard,
                    border = BorderStroke(1.dp, ConciergeHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CategoryVectorEmblem(
                                categoryId = job.categoryId,
                                boxSize = 48.dp,
                                iconPadding = 9.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = job.categoryTitle,
                                    fontFamily = uiFont,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ConciergeQuiet
                                )
                                Text(
                                    text = job.serviceTitle,
                                    fontFamily = displayFont,
                                    fontSize = 21.sp,
                                    lineHeight = 26.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ConciergeInk
                                )
                            }
                        }

                        BookingModelBadge(bookingType = job.bookingType, language = language)

                        // Approximate area & straight-line proximity (no exact address pre-acceptance)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ConciergeTint,
                            border = BorderStroke(1.dp, ConciergeHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = ConciergePine,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = approxDistanceText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ConciergeInk
                                    )
                                    Text(
                                        text = job.cityArea,
                                        fontSize = 12.sp,
                                        color = ConciergeQuiet
                                    )
                                }
                            }
                        }

                        if (job.description.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = Strings.get("provider_ai_brief", language).uppercase(),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergeQuiet,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = job.description,
                                    fontFamily = uiFont,
                                    fontSize = 14.sp,
                                    color = ConciergeInk,
                                    lineHeight = 20.sp
                                )
                            }
                        }

                        // Customer Budget Highlight
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ConciergePineSoft,
                            border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.16f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (job.bookingType == "diagnostic") {
                                        if (isUr) "معائنہ فیس" else "DIAGNOSTIC VISIT FEE"
                                    } else {
                                        if (isUr) "کسٹمر کی پیشکش" else "CUSTOMER BUDGET"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = "Rs $formattedBudget",
                                    fontFamily = HomEaseDisplayFont,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ConciergePine
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!actionError.isNullOrBlank()) {
                    HomEaseFeedbackBanner(
                        message = actionError,
                        tone = HomEaseModalTone.Destructive,
                        onDismiss = onDismissError
                    )
                }

                val primaryFullscreenText = if (job.dispatchMode.equals("fastest_available", true)) {
                    "${Strings.get("accept_btn", language)} · Rs $formattedBudget"
                } else {
                    if (isUr) "کسٹمر بجٹ پر پیشکش بھیجیں · Rs $formattedBudget" else "Offer Customer Budget · Rs $formattedBudget"
                }
                PrimaryCtaButton(
                    text = primaryFullscreenText,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAccept(job)
                    },
                    backgroundColor = ConciergePine,
                    isProviderStyle = true,
                    testTag = "accept_job_fullscreen_btn"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onReject(job) },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("reject_job_fullscreen_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ConciergeHairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ConciergeCard,
                            contentColor = ConciergeQuiet
                        )
                    ) {
                        Text(
                            text = Strings.get("reject_btn", language),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showCounterSheet = true
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(50.dp)
                            .testTag("open_counter_sheet_btn"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ConciergePeachSoft,
                            contentColor = ConciergePeachText
                        ),
                        border = BorderStroke(1.dp, ConciergePeach.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = Strings.get("counter_btn", language),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (showCounterSheet) {
            CounterOfferBottomSheet(
                job = job,
                initialPriceInput = (job.budgetRs + 200).toString(),
                initialNoteInput = "",
                isRevision = false,
                language = language,
                inputTestTag = "counter_sheet_input",
                onDismiss = { showCounterSheet = false },
                onSubmit = { price, note ->
                    onCounter(job, price, note)
                    showCounterSheet = false
                }
            )
        }
    }
}
