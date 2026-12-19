package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Iron
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Plumbing
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.UserRole
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.LinenWhite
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
import com.example.ui.theme.SubtleStone

@Composable
fun PrimaryCtaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    backgroundColor: Color = ForestPrimary,
    contentColor: Color = LinenWhite,
    isProviderStyle: Boolean = false,
    testTag: String = "primary_cta_button"
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (enabled && !isLoading && isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "editorial_cta_scale"
    )

    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .height(if (isProviderStyle) 54.dp else 52.dp)
            .scale(scale)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = backgroundColor,
            contentColor = contentColor,
            disabledContainerColor = SageTintSurface,
            disabledContentColor = MutedLichen
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.2.dp,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                text = text,
                fontSize = if (isProviderStyle) 15.5.sp else 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp
            )
        }
    }
}

@Composable
fun HomEaseTopBar(
    currentRole: UserRole,
    language: AppLanguage,
    onToggleRole: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
    showRoleSwitcher: Boolean = true,
    userAvatar: String? = null,
    onLogout: (() -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
    onOpenGlassLab: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(OatGround)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HomeaseHeaderLogo(markSize = 30.dp)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LinenWhite)
                        .border(1.dp, HairlineStone, RoundedCornerShape(20.dp))
                        .clickable { onToggleLanguage() }
                        .padding(horizontal = 14.dp)
                        .testTag("language_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (language == AppLanguage.ENGLISH) "EN" else "اردو",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PineInk
                    )
                }

                if (showRoleSwitcher) {
                    val isProvider = currentRole == UserRole.PROVIDER
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isProvider) ForestPrimary else LinenWhite)
                            .border(
                                width = 1.dp,
                                color = if (isProvider) ForestPrimary else HairlineStone,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { onToggleRole() }
                            .padding(horizontal = 14.dp)
                            .testTag("role_switcher"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isProvider) Icons.Default.Handyman else Icons.Default.Home,
                                contentDescription = if (isProvider) "Switch to Customer" else "Switch to Provider",
                                tint = if (isProvider) LinenWhite else PineInk,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isProvider) {
                                    if (language == AppLanguage.URDU) "کاریگر" else "Pro"
                                } else {
                                    if (language == AppLanguage.URDU) "صارف" else "Home"
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isProvider) LinenWhite else PineInk
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HairlineStone.copy(alpha = 0.7f))
        )
    }
}

@Composable
fun StatusBadge(
    statusText: String,
    isSuccess: Boolean = false,
    isWarning: Boolean = false,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isError -> MadderClayContainer
        isSuccess -> MossJadeContainer
        isWarning -> CedarAmberContainer
        else -> ForestContainer
    }
    val textColor = when {
        isError -> MadderClay
        isSuccess -> MossJade
        isWarning -> CedarAmber
        else -> ForestPrimary
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = statusText,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun BookingModelBadge(
    bookingType: String,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val (label, bg, fg) = when (bookingType.lowercase()) {
        "instant" -> Triple(
            Strings.get("booking_type_instant_short", language),
            MossJadeContainer,
            MossJade
        )
        "diagnostic" -> Triple(
            Strings.get("booking_type_diagnostic_short", language),
            CedarAmberContainer,
            CedarAmber
        )
        else -> Triple(
            Strings.get("booking_type_custom_short", language),
            SageContainer,
            ForestPrimary
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun EditorialSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SageSecondary,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = PineInk,
                letterSpacing = (-0.2).sp
            )
        }
        if (actionText != null && onActionClick != null) {
            Text(
                text = actionText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = ForestPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onActionClick() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * Persisted service lifecycle timeline backed exclusively by real job statuses.
 */
@Composable
fun ServiceLifecycleTimeline(
    currentStatus: String,
    language: AppLanguage,
    hasPendingQuote: Boolean = false,
    modifier: Modifier = Modifier
) {
    val stages = listOf(
        "SEARCHING" to Strings.get("stage_requested", language),
        "ACCEPTED" to Strings.get("stage_assigned", language),
        "ON_THE_WAY" to Strings.get("stage_on_the_way", language),
        "ARRIVED" to Strings.get("stage_arrived", language),
        "IN_PROGRESS" to Strings.get("stage_in_progress", language),
        "AWAITING_CUSTOMER_CONFIRMATION" to Strings.get("stage_awaiting_confirm", language),
        "COMPLETED" to Strings.get("stage_completed", language)
    )

    val currentIndex = stages.indexOfFirst { it.first == currentStatus }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SageTintSurface)
            .border(1.dp, HairlineStone, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        stages.forEachIndexed { idx, (_, label) ->
            val isDone = currentIndex > idx || (currentStatus == "COMPLETED" && idx == stages.lastIndex)
            val isActive = currentIndex == idx && currentStatus != "COMPLETED"

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isDone -> MossJade
                                isActive -> ForestPrimary
                                else -> LinenWhite
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = when {
                                isDone -> MossJade
                                isActive -> ForestPrimary
                                else -> SubtleStone
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDone) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = LinenWhite,
                            modifier = Modifier.size(12.dp)
                        )
                    } else if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(LinenWhite)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = when {
                            isActive -> PineInk
                            isDone -> SlateMoss
                            else -> MutedLichen
                        }
                    )
                    if (isActive && hasPendingQuote) {
                        Text(
                            text = Strings.get("timeline_quote_action_needed", language),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = CedarAmber
                        )
                    }
                }
            }
            if (idx < stages.lastIndex) {
                Box(
                    modifier = Modifier
                        .padding(start = 9.dp, top = 2.dp, bottom = 2.dp)
                        .width(2.dp)
                        .height(10.dp)
                        .background(if (isDone) MossJade.copy(alpha = 0.5f) else HairlineStone)
                )
            }
        }
    }
}

fun getCategoryIcon(iconType: String): ImageVector {
    return when (iconType.lowercase()) {
        "plumbing" -> Icons.Default.Plumbing
        "electrical" -> Icons.Default.ElectricBolt
        "carpentry" -> Icons.Default.Build
        "dry_cleaning" -> Icons.Default.Iron
        "car_care" -> Icons.Default.DirectionsCar
        "ac_repair", "ac_climate" -> Icons.Default.Thermostat
        "appliance_repair", "appliances" -> Icons.Default.Kitchen
        "painting" -> Icons.Default.FormatPaint
        "cleaning" -> Icons.Default.CleaningServices
        else -> Icons.Default.Handyman
    }
}

@Composable
fun PaymentStubDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LinenWhite,
        title = {
            Text(
                text = Strings.get("payment_method", language),
                fontWeight = FontWeight.SemiBold,
                color = PineInk
            )
        },
        text = {
            Column {
                Text(
                    text = Strings.get("payment_placeholder", language),
                    color = SlateMoss,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = Strings.get("cash_on_completion", language),
                    color = PineInk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary)
            ) {
                Text(Strings.get("done", language), color = LinenWhite)
            }
        }
    )
}

@Composable
fun RatingStubDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LinenWhite,
        title = {
            Text(
                text = Strings.get("ratings_stub_title", language),
                fontWeight = FontWeight.SemiBold,
                color = PineInk
            )
        },
        text = {
            Text(
                text = Strings.get("ratings_stub_desc", language),
                color = SlateMoss,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary)
            ) {
                Text(Strings.get("done", language), color = LinenWhite)
            }
        }
    )
}

@Composable
fun AppleCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = LinenWhite,
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = 1.dp,
    borderColor: Color = HairlineStone,
    elevation: Dp = 0.5.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "editorial_apple_card"
    )

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = elevation,
        modifier = modifier
            .scale(scale)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun AppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = SageSecondary,
            letterSpacing = 0.8.sp
        )
        if (actionText != null && onActionClick != null) {
            Text(
                text = actionText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = ForestPrimary,
                modifier = Modifier.clickable { onActionClick() }
            )
        }
    }
}

@Composable
fun AppleSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SageTintSurface)
            .border(1.dp, HairlineStone, RoundedCornerShape(12.dp))
            .padding(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEachIndexed { index, title ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) LinenWhite else Color.Transparent)
                        .then(
                            if (isSelected) {
                                Modifier.shadow(0.5.dp, RoundedCornerShape(9.dp), spotColor = Color(0x10141E1A))
                            } else Modifier
                        )
                        .clickable { onSelectIndex(index) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) ForestPrimary else SlateMoss
                    )
                }
            }
        }
    }
}

@Composable
fun AppleLiveActivityCard(
    title: String,
    subtitle: String,
    statusText: String,
    leadingIcon: ImageVector = Icons.Default.Handyman,
    trailingText: String? = null,
    isPulseActive: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LinenWhite,
        border = BorderStroke(1.dp, HairlineStone),
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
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
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForestContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = ForestPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPulseActive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MossJade)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = statusText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ForestPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PineInk
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.5.sp,
                        color = SlateMoss
                    )
                }
            }

            if (trailingText != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SageTintSurface)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = trailingText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PineInk
                    )
                }
            }
        }
    }
}
