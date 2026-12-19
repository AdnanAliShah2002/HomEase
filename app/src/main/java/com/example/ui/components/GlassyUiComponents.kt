package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Phase 3 Botanical Editorial Component Primitives
 * Preserves full call-site compatibility across existing and new screens.
 */

object GlassyTokens {
    val DeepGround = OatGround
    val SurfaceDark = LinenWhite
    val SurfaceLight = LinenWhite
    val SurfaceTint = SageTintSurface

    val BorderPrimary = HairlineStone
    val BorderHairline = HairlineStone

    val TextPrimary = PineInk
    val TextSecondary = SlateMoss
    val TextTertiary = MutedLichen
    val TextOnPrimary = LinenWhite

    val JadeAccent = ForestPrimary
    val EmeraldAccent = MossJade
    val GoldAccent = CedarAmber
    val RoseAccent = MadderClay
    val VioletAccent = SageSecondary
    val BlueAccent = ForestPrimary

    val DockGround = LinenWhite
}

enum class GlassButtonVariant {
    PROMINENT,
    SURFACE,
    SUBTLE,
    GHOST,
    DESTRUCTIVE
}

enum class GlassBadgeTone {
    JADE,
    GOLD,
    ROSE,
    VIOLET,
    GRAY,
    BLUE
}

fun Modifier.glassySurface(
    shape: Shape = RoundedCornerShape(18.dp),
    backgroundColor: Color = GlassyTokens.SurfaceLight,
    borderColor: Color = GlassyTokens.BorderPrimary,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 0.dp
): Modifier = this
    .then(
        if (elevation > 0.dp) {
            Modifier.shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color(0x0A141E1A),
                spotColor = Color(0x10141E1A)
            )
        } else Modifier
    )
    .clip(shape)
    .background(backgroundColor, shape)
    .then(
        if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, shape)
        else Modifier
    )

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = GlassyTokens.SurfaceLight,
    borderColor: Color = GlassyTokens.BorderPrimary,
    elevation: Dp = 1.dp,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = elevation
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    backgroundColor: Color = GlassyTokens.SurfaceLight,
    borderColor: Color = GlassyTokens.BorderPrimary,
    elevation: Dp = 0.5.dp,
    padding: PaddingValues = PaddingValues(16.dp),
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
        label = "editorial_card_scale"
    )

    Surface(
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = elevation,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                } else Modifier
            )
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.PROMINENT,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    height: Dp = 50.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (enabled && !isLoading && isPressed) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "editorial_btn_scale"
    )

    val containerColor = when (variant) {
        GlassButtonVariant.PROMINENT -> ForestPrimary
        GlassButtonVariant.SURFACE -> LinenWhite
        GlassButtonVariant.SUBTLE -> SageTintSurface
        GlassButtonVariant.GHOST -> Color.Transparent
        GlassButtonVariant.DESTRUCTIVE -> MadderClayContainer
    }
    val contentColor = when (variant) {
        GlassButtonVariant.PROMINENT -> LinenWhite
        GlassButtonVariant.SURFACE -> PineInk
        GlassButtonVariant.SUBTLE -> ForestPrimary
        GlassButtonVariant.GHOST -> ForestPrimary
        GlassButtonVariant.DESTRUCTIVE -> MadderClay
    }
    val borderColor = when (variant) {
        GlassButtonVariant.PROMINENT -> ForestPrimary
        GlassButtonVariant.SURFACE -> HairlineStone
        GlassButtonVariant.SUBTLE -> HairlineStone
        GlassButtonVariant.GHOST -> Color.Transparent
        GlassButtonVariant.DESTRUCTIVE -> MadderClay.copy(alpha = 0.28f)
    }

    val effectiveBg = if (enabled) containerColor else SageTintSurface
    val effectiveFg = if (enabled) contentColor else MutedLichen
    val effectiveBorder = if (enabled) borderColor else HairlineStone

    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(effectiveBg, shape)
            .then(
                if (effectiveBorder != Color.Transparent) {
                    Modifier.border(1.dp, effectiveBorder, shape)
                } else Modifier
            )
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = effectiveFg,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.PROMINENT,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    height: Dp = 50.dp,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    val contentColor = when {
        !enabled -> MutedLichen
        variant == GlassButtonVariant.PROMINENT -> LinenWhite
        variant == GlassButtonVariant.SURFACE -> PineInk
        variant == GlassButtonVariant.SUBTLE -> ForestPrimary
        variant == GlassButtonVariant.GHOST -> ForestPrimary
        else -> MadderClay
    }
    GlassButton(
        onClick = onClick,
        modifier = modifier,
        variant = variant,
        enabled = enabled,
        isLoading = isLoading,
        height = height,
        shape = shape
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun GlassBadge(
    text: String,
    tone: GlassBadgeTone = GlassBadgeTone.JADE,
    modifier: Modifier = Modifier,
    leadingDot: Boolean = false
) {
    val bgColor = when (tone) {
        GlassBadgeTone.JADE -> MossJadeContainer
        GlassBadgeTone.GOLD -> CedarAmberContainer
        GlassBadgeTone.ROSE -> MadderClayContainer
        GlassBadgeTone.VIOLET -> SageContainer
        GlassBadgeTone.GRAY -> SageTintSurface
        GlassBadgeTone.BLUE -> ForestContainer
    }
    val fgColor = when (tone) {
        GlassBadgeTone.JADE -> MossJade
        GlassBadgeTone.GOLD -> CedarAmber
        GlassBadgeTone.ROSE -> MadderClay
        GlassBadgeTone.VIOLET -> SageSecondary
        GlassBadgeTone.GRAY -> SlateMoss
        GlassBadgeTone.BLUE -> ForestPrimary
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fgColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = fgColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    textFieldTestTag: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 6,
    minHeight: Dp = 50.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    Column(modifier = modifier) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = SlateMoss,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (singleLine) minHeight else Dp.Unspecified)
                .clip(RoundedCornerShape(14.dp))
                .background(LinenWhite)
                .border(1.dp, HairlineStone, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = if (singleLine) 0.dp else 12.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = SlateMoss,
                    modifier = Modifier
                        .padding(top = if (singleLine) 0.dp else 2.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        color = MutedLichen,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        color = PineInk,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    singleLine = singleLine,
                    maxLines = maxLines,
                    cursorBrush = SolidColor(ForestPrimary),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    visualTransformation = visualTransformation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!textFieldTestTag.isNullOrBlank()) Modifier.testTag(textFieldTestTag) else Modifier)
                )
            }
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingIcon()
            }
        }
    }
}

@Composable
fun GlassSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemTestTags: List<String> = emptyList()
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SageTintSurface)
            .border(1.dp, HairlineStone, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEachIndexed { index, title ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) LinenWhite else Color.Transparent,
                label = "seg_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) ForestPrimary else SlateMoss,
                label = "seg_fg"
            )
            val tag = itemTestTags.getOrNull(index)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .then(if (!tag.isNullOrBlank()) Modifier.testTag(tag) else Modifier)
                    .clickable { onItemSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) ForestPrimary else HairlineStone,
        label = "switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "switch_thumb"
    )
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(trackColor)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .clip(CircleShape)
                .background(LinenWhite)
        )
    }
}

@Composable
fun GlassDock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(0.dp),
    content: @Composable RowScope.() -> Unit
) {
    Column(
        modifier = modifier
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
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun GlassAlert(
    title: String,
    message: String,
    tone: GlassBadgeTone = GlassBadgeTone.BLUE,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val bgColor = when (tone) {
        GlassBadgeTone.JADE -> MossJadeContainer
        GlassBadgeTone.GOLD -> CedarAmberContainer
        GlassBadgeTone.ROSE -> MadderClayContainer
        GlassBadgeTone.VIOLET -> SageContainer
        GlassBadgeTone.GRAY -> SageTintSurface
        GlassBadgeTone.BLUE -> ForestContainer
    }
    val accent = when (tone) {
        GlassBadgeTone.JADE -> MossJade
        GlassBadgeTone.GOLD -> CedarAmber
        GlassBadgeTone.ROSE -> MadderClay
        GlassBadgeTone.VIOLET -> SageSecondary
        GlassBadgeTone.GRAY -> SlateMoss
        GlassBadgeTone.BLUE -> ForestPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PineInk,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = message,
                    color = SlateMoss,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            }
        }
        if (actionText != null && onAction != null) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = actionText,
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAction() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}
