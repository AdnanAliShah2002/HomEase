package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Phase 3 Botanical Editorial Surface Primitives
 * Preserves public modifier & composition-local APIs while replacing heavy frosted-orb overlays
 * with warm alabaster canvas (#F5F6F1), elevated linen surfaces (#FFFFFF), hairline stone borders
 * (#DDE2D8), deep forest green accents (#183E34), and subtle tactile spring motion.
 */

val LocalAmbientBackdropLayer = staticCompositionLocalOf<Any?> { null }
val LocalContentBackdropLayer = staticCompositionLocalOf<Any?> { null }

val AppleGlassSpecularBorder = Brush.linearGradient(
    colors = listOf(HairlineStone, HairlineStone)
)

val AppleGlassLightBorder = Brush.linearGradient(
    colors = listOf(HairlineStone, HairlineStone.copy(alpha = 0.7f))
)

val AppleGlassDarkBorder = Brush.linearGradient(
    colors = listOf(Color(0xFF285C4E), Color(0xFF1F4B3F))
)

val AppleGlassIrisBorder = Brush.linearGradient(
    colors = listOf(ForestPrimary.copy(alpha = 0.45f), SageSecondary.copy(alpha = 0.35f))
)

val AppleGlassChampagneBorder = Brush.linearGradient(
    colors = listOf(SageSecondary.copy(alpha = 0.50f), HairlineStone)
)

val AppleGlassAccentBorder = Brush.linearGradient(
    colors = listOf(ForestPrimary.copy(alpha = 0.38f), SageSecondary.copy(alpha = 0.25f))
)

fun Modifier.glassDropShadow(
    shape: Shape,
    color: Color = Color(0x0D141E1A),
    blurRadius: Dp = 8.dp,
    offsetY: Dp = 3.dp
): Modifier = this.shadow(
    elevation = (blurRadius / 3f).coerceIn(0.dp, 4.dp),
    shape = shape,
    ambientColor = color,
    spotColor = color,
    clip = false
)

fun Modifier.glassLiveBackdropBlur(
    shape: Shape = RoundedCornerShape(20.dp),
    blurRadius: Float = 0f,
    refractionHeight: Float = 0f,
    refractionAmount: Float = 0f,
    chromaticAberration: Float = 0f,
    cornerRadiusDp: Dp = 20.dp,
    backgroundColor: Color = LinenWhite,
    borderBrush: Brush = AppleGlassSpecularBorder,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 1.dp
): Modifier = this
    .then(
        if (elevation > 0.dp) {
            Modifier.shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color(0x0A141E1A),
                spotColor = Color(0x12141E1A)
            )
        } else {
            Modifier
        }
    )
    .clip(shape)
    .background(backgroundColor, shape)
    .then(
        if (borderWidth > 0.dp) {
            Modifier.border(width = borderWidth, brush = borderBrush, shape = shape)
        } else {
            Modifier
        }
    )

object LiquidGlassShaderEngine

fun Modifier.liquidGlassCard(
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = LinenWhite,
    elevation: Dp = 1.dp,
    borderBrush: Brush = AppleGlassSpecularBorder,
    borderWidth: Dp = 1.dp,
    @Suppress("UNUSED_PARAMETER") specularSheenAlpha: Float = 0f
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
        if (borderWidth > 0.dp) Modifier.border(borderWidth, borderBrush, shape)
        else Modifier
    )

fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    tintColor: Color = SageTintSurface,
    elevation: Dp = 0.dp,
    borderBrush: Brush = AppleGlassLightBorder,
    @Suppress("UNUSED_PARAMETER") specularSheenAlpha: Float = 0f
): Modifier = this.liquidGlassCard(
    shape = shape,
    backgroundColor = tintColor,
    elevation = elevation,
    borderBrush = borderBrush,
    borderWidth = 1.dp
)

fun Modifier.liquidGlassDarkCard(
    shape: Shape = RoundedCornerShape(20.dp),
    elevation: Dp = 2.dp
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = Color(0x1A102B24),
        spotColor = Color(0x26102B24)
    )
    .clip(shape)
    .background(ForestPrimary, shape)
    .border(1.dp, AppleGlassDarkBorder, shape)

fun Modifier.liquidGlassPill(
    shape: Shape = RoundedCornerShape(50),
    backgroundColor: Color = SageTintSurface,
    borderBrush: Brush = AppleGlassSpecularBorder
): Modifier = this
    .clip(shape)
    .background(backgroundColor, shape)
    .border(1.dp, borderBrush, shape)

fun Modifier.liquidGlassButton(
    shape: Shape = RoundedCornerShape(16.dp),
    gradientColors: List<Color> = listOf(ForestPrimary, ForestPrimary),
    elevation: Dp = 2.dp
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = Color(0x18102B24),
        spotColor = Color(0x24102B24)
    )
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(gradientColors),
        shape = shape
    )

fun Modifier.appleSpringPress(
    scalePressed: Float = 0.985f,
    enableHaptics: Boolean = true,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed) scalePressed else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "editorial_spring_press"
    )
    this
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
                        if (enableHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onClick()
                    }
                )
            } else {
                Modifier
            }
        )
}

@Composable
fun GlassContentBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(LocalContentBackdropLayer provides null) {
        Box(modifier = modifier, content = content)
    }
}

@Composable
fun LiquidAmbientCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(LocalAmbientBackdropLayer provides null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(OatGround)
        ) {
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    }
}
