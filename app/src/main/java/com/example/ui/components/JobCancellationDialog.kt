package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.localization.AppLanguage
import com.example.data.model.UserRole
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeStone
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.ui.theme.homEaseFontFor

private data class CancellationReasonItem(
    val id: String,
    val titleEn: String,
    val titleUr: String
)

private val customerReasons = listOf(
    CancellationReasonItem("too_long", "Provider is taking too long / not moving", "کاریگر بہت دیر لگا رہا ہے"),
    CancellationReasonItem("changed_mind", "Changed my mind / No longer needed", "اب سروس کی ضرورت نہیں ہے"),
    CancellationReasonItem("booked_mistake", "Booked by mistake", "غلطی سے بک ہو گیا"),
    CancellationReasonItem("price_dispute", "Price disagreement", "قیمت پر اتفاق نہیں ہوا"),
    CancellationReasonItem("found_other", "Found another service provider", "کوئی دوسرا انتظام ہو گیا"),
    CancellationReasonItem("emergency", "Personal emergency", "ہنگامی صورتحال"),
    CancellationReasonItem("other", "Other reason", "دیگر وجہ")
)

private val providerReasons = listOf(
    CancellationReasonItem("unreachable", "Customer unreachable / phone off", "کسٹمر سے رابطہ نہیں ہو رہا"),
    CancellationReasonItem("customer_requested", "Customer requested cancellation", "کسٹمر نے منسوخ کرنے کو کہا"),
    CancellationReasonItem("too_far", "Location too far or unreachable", "پتہ بہت دور یا غیر واضح ہے"),
    CancellationReasonItem("scope_mismatch", "Job scope changed / not as described", "کام کی نوعیت مختلف ہے"),
    CancellationReasonItem("vehicle_issue", "Vehicle or equipment problem", "گاڑی یا سامان میں خرابی"),
    CancellationReasonItem("emergency", "Personal emergency", "ذاتی مجبوری"),
    CancellationReasonItem("other", "Other reason", "دیگر وجہ")
)

/**
 * Branded Warm Ivory & Madder Clay cancellation bottom sheet for Customer and Provider.
 */
@Composable
fun JobCancellationDialog(
    role: UserRole,
    language: AppLanguage = AppLanguage.ENGLISH,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit
) {
    val reasons = if (role == UserRole.CUSTOMER) customerReasons else providerReasons
    var selectedReasonId by remember { mutableStateOf<String?>(null) }
    var customReasonText by remember { mutableStateOf("") }
    val haptic = LocalHapticFeedback.current
    val isUrdu = language == AppLanguage.URDU

    val title = if (role == UserRole.CUSTOMER) {
        if (isUrdu) "بکنگ منسوخ کریں" else "Cancel Booking"
    } else {
        if (isUrdu) "کام منسوخ کریں" else "Cancel Active Job"
    }

    val subtitle = if (isUrdu) {
        "براہ کرم منسوخی کی بنیادی وجہ منتخب کریں"
    } else {
        "Select a reason to notify the other participant and close this booking."
    }

    val finalReason = remember(selectedReasonId, customReasonText) {
        val selectedItem = reasons.find { it.id == selectedReasonId }
        val baseTitle = if (isUrdu) selectedItem?.titleUr else selectedItem?.titleEn
        if (selectedReasonId == "other" || customReasonText.isNotBlank()) {
            if (baseTitle != null && selectedReasonId != "other") {
                "$baseTitle - $customReasonText"
            } else {
                customReasonText.ifBlank { baseTitle ?: "Cancelled" }
            }
        } else {
            baseTitle.orEmpty()
        }
    }

    val canConfirm = finalReason.isNotBlank()

    HomEaseBottomSheet(
        title = title,
        subtitle = subtitle,
        language = language,
        tone = HomEaseModalTone.Destructive,
        icon = Icons.Default.Cancel,
        testTag = "job_cancellation_dialog",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            reasons.forEach { item ->
                val isSelected = selectedReasonId == item.id
                val itemText = if (isUrdu) item.titleUr else item.titleEn

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MadderClayContainer else ConciergeCard,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MadderClay else ConciergeHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedReasonId = item.id
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = itemText,
                            fontFamily = homEaseFontFor(language),
                            fontSize = 13.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MadderClay else ConciergeInk,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MadderClay else ConciergeStone,
                                    shape = CircleShape
                                )
                                .background(if (isSelected) MadderClay else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedReasonId != null) {
            OutlinedTextField(
                value = customReasonText,
                onValueChange = { customReasonText = it.take(240) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_cancellation_reason_input"),
                label = {
                    Text(
                        text = if (selectedReasonId == "other") {
                            if (isUrdu) "تفصیل لکھیں (ضروری)" else "Specify reason (Required)"
                        } else {
                            if (isUrdu) "اضافی تفصیلات (اختیاری)" else "Additional details (Optional)"
                        },
                        fontSize = 12.sp
                    )
                },
                placeholder = {
                    Text(
                        text = if (isUrdu) "یہاں لکھیں..." else "Add brief context...",
                        fontSize = 12.5.sp,
                        color = ConciergeQuiet
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ConciergeInk,
                    unfocusedTextColor = ConciergeInk,
                    cursorColor = MadderClay,
                    focusedBorderColor = MadderClay,
                    unfocusedBorderColor = ConciergeHairline,
                    focusedContainerColor = ConciergeCard,
                    unfocusedContainerColor = ConciergeCard
                ),
                shape = RoundedCornerShape(12.dp),
                singleLine = false,
                maxLines = 3
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ConciergeHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ConciergeInk)
            ) {
                Text(
                    text = if (isUrdu) "واپس جائیں" else "Keep Job",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = {
                    if (canConfirm) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm(finalReason)
                    }
                },
                enabled = canConfirm,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("confirm_cancel_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MadderClay,
                    disabledContainerColor = MadderClay.copy(alpha = 0.35f),
                    contentColor = Color.White,
                    disabledContentColor = Color.White.copy(alpha = 0.72f)
                )
            ) {
                Text(
                    text = if (isUrdu) "منسوخ کریں" else "Confirm Cancel",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
