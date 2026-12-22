package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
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
import com.example.ui.theme.ConciergeStone
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.HomEaseUiFont
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.homEaseFontFor
import java.text.NumberFormat
import java.util.Locale

enum class HomEaseModalTone {
    Primary,
    Success,
    Warning,
    Destructive
}

private data class ModalToneStyle(
    val iconTint: Color,
    val iconBg: Color,
    val ctaBg: Color,
    val ctaContent: Color,
    val defaultIcon: ImageVector
)

private fun toneStyleFor(tone: HomEaseModalTone): ModalToneStyle = when (tone) {
    HomEaseModalTone.Primary -> ModalToneStyle(
        iconTint = ConciergePine,
        iconBg = ConciergePineSoft,
        ctaBg = ConciergePine,
        ctaContent = Color.White,
        defaultIcon = Icons.Default.Info
    )
    HomEaseModalTone.Success -> ModalToneStyle(
        iconTint = MossJade,
        iconBg = MossJadeContainer,
        ctaBg = ConciergePine,
        ctaContent = Color.White,
        defaultIcon = Icons.Default.CheckCircle
    )
    HomEaseModalTone.Warning -> ModalToneStyle(
        iconTint = CedarAmber,
        iconBg = CedarAmberContainer,
        ctaBg = ConciergePeach,
        ctaContent = ConciergeInk,
        defaultIcon = Icons.Default.WarningAmber
    )
    HomEaseModalTone.Destructive -> ModalToneStyle(
        iconTint = MadderClay,
        iconBg = MadderClayContainer,
        ctaBg = MadderClay,
        ctaContent = Color.White,
        defaultIcon = Icons.Default.ErrorOutline
    )
}

/**
 * Unified Warm Ivory bottom sheet used for interactive marketplace decisions
 * (counteroffers, cancellation reasons, issue reporting, quotes, location updates).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomEaseBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    language: AppLanguage = AppLanguage.ENGLISH,
    tone: HomEaseModalTone = HomEaseModalTone.Primary,
    icon: ImageVector? = null,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val style = toneStyleFor(tone)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ConciergePaper,
        contentColor = ConciergeInk,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(ConciergeStone)
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(style.iconBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = style.iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            fontFamily = homEaseFontFor(language, display = true),
                            fontSize = 22.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.Medium,
                            color = ConciergeInk
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                fontFamily = homEaseFontFor(language),
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = ConciergeQuiet
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = ConciergeQuiet,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            content()
        }
    }
}

/**
 * Compact Warm Ivory modal dialog for simple confirmations, permissions, and outcome celebrations.
 */
@Composable
fun HomEaseConfirmationDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    language: AppLanguage = AppLanguage.ENGLISH,
    tone: HomEaseModalTone = HomEaseModalTone.Primary,
    icon: ImageVector? = null,
    dismissText: String? = null,
    isLoading: Boolean = false,
    confirmEnabled: Boolean = true,
    confirmTestTag: String? = null,
    dialogTestTag: String? = null,
    bodyContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val style = toneStyleFor(tone)
    val haptic = LocalHapticFeedback.current

    Dialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = modifier
                .widthIn(max = 410.dp)
                .fillMaxWidth(0.90f)
                .imePadding()
                .then(if (dialogTestTag != null) Modifier.testTag(dialogTestTag) else Modifier),
            shape = RoundedCornerShape(24.dp),
            color = ConciergeCard,
            border = BorderStroke(1.dp, ConciergeHairline),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(style.iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon ?: style.defaultIcon,
                            contentDescription = null,
                            tint = style.iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = title,
                        fontFamily = homEaseFontFor(language, display = true),
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Medium,
                        color = ConciergeInk,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!message.isNullOrBlank()) {
                    Text(
                        text = message,
                        fontFamily = homEaseFontFor(language),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = ConciergeQuiet
                    )
                }

                if (bodyContent != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = bodyContent
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!dismissText.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ConciergeHairline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ConciergeQuiet),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text(
                                text = dismissText,
                                fontFamily = homEaseFontFor(language),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onConfirm()
                        },
                        enabled = confirmEnabled && !isLoading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = style.ctaBg,
                            contentColor = style.ctaContent,
                            disabledContainerColor = style.ctaBg.copy(alpha = 0.42f),
                            disabledContentColor = style.ctaContent.copy(alpha = 0.72f)
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .then(if (dismissText.isNullOrBlank()) Modifier.fillMaxWidth() else Modifier.weight(1f))
                            .height(46.dp)
                            .then(if (confirmTestTag != null) Modifier.testTag(confirmTestTag) else Modifier)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = style.ctaContent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = confirmText,
                            fontFamily = homEaseFontFor(language),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Branded inline alert/status notice banner supporting Success, Warning, and Error tones.
 */
@Composable
fun HomEaseFeedbackBanner(
    message: String,
    tone: HomEaseModalTone,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val style = toneStyleFor(tone)
    val borderCol = style.iconTint.copy(alpha = 0.25f)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = style.iconBg,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = style.defaultIcon,
                contentDescription = null,
                tint = style.iconTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                fontFamily = HomEaseUiFont,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = ConciergeInk,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = style.iconTint,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * Branded celebratory sheet/dialog shown to providers when a customer accepts their offer.
 */
@Composable
fun JobWonCelebrationDialog(
    job: ServiceRequestEntity,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val isUr = language == AppLanguage.URDU
    val amount = if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs
    val formatted = NumberFormat.getNumberInstance(Locale.US).format(amount)

    HomEaseConfirmationDialog(
        title = if (isUr) "پیشکش قبول ہو گئی" else "Offer Accepted · Job Assigned",
        message = if (isUr) "کسٹمر نے آپ کی پیشکش قبول کر لی ہے اور اب یہ وزٹ آپ کے سپرد ہے۔"
        else "Great news — the customer confirmed your offer and this visit is now active.",
        language = language,
        tone = HomEaseModalTone.Success,
        icon = Icons.Default.CheckCircle,
        confirmText = if (isUr) "فعال کام دیکھیں" else "View Active Job",
        onConfirm = onDismiss,
        onDismiss = onDismiss
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConciergeTint,
            border = BorderStroke(1.dp, ConciergeHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = job.serviceTitle,
                        fontFamily = homEaseFontFor(language),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rs $formatted",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = ConciergePine
                    )
                }
                if (job.cityArea.isNotBlank() || job.customerName.isNotBlank()) {
                    Text(
                        text = listOfNotNull(
                            job.customerName.takeIf { it.isNotBlank() },
                            job.cityArea.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        fontFamily = homEaseFontFor(language),
                        fontSize = 12.5.sp,
                        color = ConciergeQuiet
                    )
                }
            }
        }
    }
}

/**
 * Shared branded interactive bottom sheet for provider counteroffers and offer revisions.
 */
@Composable
fun CounterOfferBottomSheet(
    job: ServiceRequestEntity,
    initialPriceInput: String,
    initialNoteInput: String,
    isRevision: Boolean = false,
    language: AppLanguage,
    inputTestTag: String = "counter_price_input",
    onDismiss: () -> Unit,
    onSubmit: (priceRs: Int, note: String?) -> Unit
) {
    val isUr = language == AppLanguage.URDU
    val haptic = LocalHapticFeedback.current
    var priceInput by remember(job.id, initialPriceInput) { mutableStateOf(initialPriceInput) }
    var noteInput by remember(job.id, initialNoteInput) { mutableStateOf(initialNoteInput) }

    val parsedPrice = priceInput.toIntOrNull()
    val isPriceValid = parsedPrice != null && parsedPrice in 100..250000
    val formattedBudget = NumberFormat.getNumberInstance(Locale.US).format(job.budgetRs)

    HomEaseBottomSheet(
        title = if (isRevision) {
            if (isUr) "پیشکش میں ترمیم" else "Revise Your Offer"
        } else {
            Strings.get("counter_dialog_title", language)
        },
        subtitle = Strings.get("counter_dialog_desc", language),
        language = language,
        tone = HomEaseModalTone.Primary,
        onDismiss = onDismiss
    ) {
        // Context card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConciergeCard,
            border = BorderStroke(1.dp, ConciergeHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = job.serviceTitle,
                        fontFamily = homEaseFontFor(language),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeInk
                    )
                    Text(
                        text = job.cityArea.ifBlank { if (isUr) "قریبی علاقہ" else "Nearby service area" },
                        fontFamily = homEaseFontFor(language),
                        fontSize = 12.5.sp,
                        color = ConciergeQuiet
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isUr) "کسٹمر بجٹ" else "CUSTOMER BUDGET",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergeQuiet,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "Rs $formattedBudget",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 18.sp,
                        color = ConciergePine
                    )
                }
            }
        }

        // Price Input
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isUr) "آپ کی رقم (PKR)" else "Your Proposed Price (PKR)",
                fontFamily = homEaseFontFor(language),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = ConciergeInk
            )
            OutlinedTextField(
                value = priceInput,
                onValueChange = { input ->
                    val digits = input.filter { it.isDigit() }
                    if (digits.length <= 6) {
                        priceInput = digits
                    }
                },
                prefix = {
                    Text(
                        text = "Rs ",
                        fontFamily = HomEaseDisplayFont,
                        fontSize = 20.sp,
                        color = ConciergePine
                    )
                },
                trailingIcon = {
                    if (priceInput.isNotEmpty()) {
                        IconButton(onClick = { priceInput = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = ConciergeQuiet)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = priceInput.isNotEmpty() && !isPriceValid,
                supportingText = if (priceInput.isNotEmpty() && !isPriceValid) {
                    {
                        Text(
                            text = if (isUr) "کم از کم Rs 100 درج کریں" else "Enter an amount of at least Rs 100",
                            color = MadderClay,
                            fontSize = 11.5.sp
                        )
                    }
                } else null,
                textStyle = TextStyle(
                    fontFamily = HomEaseDisplayFont,
                    color = ConciergeInk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(inputTestTag),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ConciergeInk,
                    unfocusedTextColor = ConciergeInk,
                    cursorColor = ConciergePine,
                    focusedBorderColor = ConciergePine,
                    unfocusedBorderColor = ConciergeHairline,
                    errorBorderColor = MadderClay,
                    focusedContainerColor = ConciergeCard,
                    unfocusedContainerColor = ConciergeCard
                )
            )
        }

        // Quick inspection quote + delta chips
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                priceInput = "300"
                noteInput = "Rs 300 to inspect and quote"
            },
            shape = RoundedCornerShape(12.dp),
            color = ConciergePeachSoft,
            border = BorderStroke(1.dp, ConciergePeach.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.TipsAndUpdates,
                    contentDescription = null,
                    tint = ConciergePeachText,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isUr) "معائنہ فیس سیٹ کریں: Rs 300" else "Set inspection quote preset: Rs 300 to inspect & quote",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ConciergePeachText
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(200, 500, 1000).forEach { inc ->
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val base = priceInput.toIntOrNull() ?: job.budgetRs
                        priceInput = (base + inc).coerceIn(100, 250000).toString()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = ConciergePineSoft,
                    border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.16f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+ Rs $inc",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergePine
                        )
                    }
                }
            }
        }

        // Optional Note
        OutlinedTextField(
            value = noteInput,
            onValueChange = { noteInput = it.take(180) },
            placeholder = {
                Text(
                    text = if (isUr) "کوئی وضاحتی نوٹ (اختیاری، مثلاً 20 منٹ میں پہنچ سکتا ہوں)" else "Optional note (e.g. Available in 20 mins)",
                    color = ConciergeQuiet,
                    fontSize = 13.sp
                )
            },
            maxLines = 2,
            textStyle = TextStyle(color = ConciergeInk, fontSize = 13.5.sp),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ConciergeInk,
                unfocusedTextColor = ConciergeInk,
                cursorColor = ConciergePine,
                focusedBorderColor = ConciergePine,
                unfocusedBorderColor = ConciergeHairline,
                focusedContainerColor = ConciergeCard,
                unfocusedContainerColor = ConciergeCard
            )
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ConciergeHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ConciergeQuiet),
                modifier = Modifier
                    .weight(0.42f)
                    .height(50.dp)
            ) {
                Text(Strings.get("cancel", language), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }

            Button(
                onClick = {
                    val price = parsedPrice ?: job.budgetRs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSubmit(price, noteInput.trim().ifBlank { null })
                },
                enabled = isPriceValid || priceInput.isBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ConciergePine,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(0.58f)
                    .height(50.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRevision) {
                        if (isUr) "پیشکش اپڈیٹ کریں" else "Update Offer"
                    } else {
                        Strings.get("send_counter_offer", language)
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/**
 * Unified customer/provider communication hub consolidating Agora Voice Call, Job Chat,
 * WhatsApp, and Cellular Dial into a single clean surface.
 */
@Composable
fun HomEaseCommunicationBar(
    phoneNumber: String,
    language: AppLanguage,
    onStartCall: () -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier,
    callTestTag: String = "provider_call_customer_btn",
    chatTestTag: String = "provider_chat_customer_btn"
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isUr = language == AppLanguage.URDU
    val hasPhone = phoneNumber.isNotBlank()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ConciergeTint,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStartCall()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = ConciergeCard,
                    border = BorderStroke(1.dp, ConciergeHairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag(callTestTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = null,
                            tint = MossJade,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isUr) "صوتی کال" else "Voice Call",
                            fontFamily = homEaseFontFor(language),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenChat()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = ConciergeCard,
                    border = BorderStroke(1.dp, ConciergeHairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag(chatTestTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            tint = ConciergePine,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isUr) "جاب چیٹ" else "Job Chat",
                            fontFamily = homEaseFontFor(language),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeInk,
                            maxLines = 1
                        )
                    }
                }
            }

            if (hasPhone) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val normalized = phoneNumber.replace("+", "").replace(" ", "")
                                val url = "https://api.whatsapp.com/send?phone=$normalized"
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MossJade,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "WhatsApp",
                            fontFamily = HomEaseUiFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MossJade
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(ConciergeHairline)
                    )

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = null,
                            tint = ConciergeQuiet,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isUr) "سیلولر کال" else "Cellular Dial",
                            fontFamily = homEaseFontFor(language),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ConciergeQuiet
                        )
                    }
                }
            }
        }
    }
}
