package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppleGlassSpecularBorder
import com.example.ui.theme.glassDropShadow
import com.example.ui.theme.glassLiveBackdropBlur
import com.example.ui.theme.liquidGlassCard

/**
 * Glassy UI Design System & Component Library for HomEase.
 *
 * Implements the core principles of Glassy UI (https://glassyui.com / alexburlis/glassyui):
 * - "Glass bends; it doesn't frost": Translucent optical slabs with live AGSL lens refraction
 *   and directional specular rim lighting.
 * - Prominent blue actions (`#0067d9`), Vermilion ribbon accents (`#f04a28`), and neutral charcoal/ivory surfaces.
 * - Buttons rest as slabs resting just above the page; pointer/touch sets them down without ballooning.
 * - Inputs fill in on focus rather than drawing harsh borders or focus rings.
 * - Status pills use the unified Jade, Gold, Rose, Violet, and Gray semantic palette.
 * - Uses glassDropShadow (ClipOp.Difference) so zero internal shadow lines appear inside translucent glass.
 */
object GlassyTokens {
    // Primary Brand & Action Colors
    val ProminentBlue = Color(0xFF0067D9)
    val ProminentBlueDark = Color(0xFF0056B3)
    val VermilionAccent = Color(0xFFF04A28)

    // Surfaces & Canvas
    val CanvasLight = Color(0xFFFAF9F7)
    val CanvasDark = Color(0xFF1C1C1E)
    val TileLight = Color(0xFFFFFFFF)
    val TileDark = Color(0xFF2C2C2E)

    // Text & Ink
    val TextPrimaryLight = Color(0xFF1C1C1E)
    val TextSecondaryLight = Color(0xFF66666A)
    val TextTertiaryLight = Color(0xFF8E8E93)

    val TextPrimaryDark = Color(0xFFF5F5F7)
    val TextSecondaryDark = Color(0xFFB8B8BE)
    val TextTertiaryDark = Color(0xFFA8A8AF)

    // Semantic Status Tones
    val ToneJade = Color(0xFF14A874)       // Success, Online, Completed
    val ToneJadeDark = Color(0xFF33D69F)
    val ToneGold = Color(0xFFE8960C)       // Warning, Pending, Awaiting
    val ToneGoldDark = Color(0xFFFFBD38)
    val ToneRose = Color(0xFFE8345A)       // Danger, Cancelled, Urgent
    val ToneRoseDark = Color(0xFFFF5C7A)
    val ToneViolet = Color(0xFF6A4CF0)     // Premium, Star, Highlight
    val ToneVioletDark = Color(0xFF9B80FF)
    val ToneGray = Color(0xFF8E8E93)       // Neutral, Offline, Draft

    // Specular Rim Gradient
    val GlassyRimLight = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.95f),
            Color.White.copy(alpha = 0.44f),
            Color.White.copy(alpha = 0.14f),
            Color(0x10000000)
        ),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )

    val GlassyRimDark = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.35f),
            Color.White.copy(alpha = 0.12f),
            Color.Transparent,
            Color.Black.copy(alpha = 0.20f)
        ),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
}

enum class GlassButtonVariant {
    PROMINENT,   // Solid/tinted Blue glass slab (#0067d9)
    SURFACE,     // Neutral resting glass slab with specular rim
    SUBTLE,      // Translucent light glass
    GHOST,       // Transparent with glass sheen on press
    DESTRUCTIVE  // Rose red glass slab (#e8345a)
}

enum class GlassBadgeTone {
    JADE, GOLD, ROSE, VIOLET, GRAY, BLUE
}

/**
 * Low-level Glass Surface modifier and container with live ambient refraction and external halo shadow.
 */
fun Modifier.glassySurface(
    shape: Shape = RoundedCornerShape(22.dp),
    backgroundColor: Color = Color.White.copy(alpha = 0.50f),
    rimBrush: Brush = GlassyTokens.GlassyRimLight,
    borderWidth: Dp = 0.9.dp,
    elevation: Dp = 8.dp
): Modifier = this.liquidGlassCard(
    shape = shape,
    backgroundColor = backgroundColor,
    elevation = elevation,
    borderBrush = rimBrush,
    borderWidth = borderWidth
)

/**
 * Glassy UI Panel: Content section wrapper with optical depth and rim highlight.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    backgroundColor: Color = Color.White.copy(alpha = 0.50f),
    borderBrush: Brush = GlassyTokens.GlassyRimLight,
    elevation: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.glassySurface(
            shape = shape,
            backgroundColor = backgroundColor,
            rimBrush = borderBrush,
            elevation = elevation
        ),
        content = content
    )
}

/**
 * Glassy UI Card: Standard content card with comfortable padding and polished glass bevel.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    backgroundColor: Color = Color.White.copy(alpha = 0.52f),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "card_spring"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .glassySurface(shape = shape, backgroundColor = backgroundColor)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            ),
        content = content
    )
}

/**
 * Glassy UI Button: Tactile glass slab resting just above the page.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.PROMINENT,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "button_scale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isPressed || !enabled) 2.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "button_elevation"
    )

    val (bgColor, contentColor, borderBrush) = when (variant) {
        GlassButtonVariant.PROMINENT -> Triple(
            if (enabled) GlassyTokens.ProminentBlue.copy(alpha = 0.90f) else Color(0xFFB8D3F5),
            Color.White,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.65f),
                    Color.White.copy(alpha = 0.18f),
                    Color.Transparent
                )
            )
        )
        GlassButtonVariant.SURFACE -> Triple(
            if (enabled) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.35f),
            GlassyTokens.TextPrimaryLight,
            GlassyTokens.GlassyRimLight
        )
        GlassButtonVariant.SUBTLE -> Triple(
            if (enabled) Color.White.copy(alpha = 0.44f) else Color.White.copy(alpha = 0.25f),
            GlassyTokens.TextPrimaryLight,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.50f), Color.Transparent))
        )
        GlassButtonVariant.GHOST -> Triple(
            if (isPressed && enabled) Color.White.copy(alpha = 0.35f) else Color.Transparent,
            GlassyTokens.ProminentBlue,
            Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
        )
        GlassButtonVariant.DESTRUCTIVE -> Triple(
            if (enabled) GlassyTokens.ToneRose.copy(alpha = 0.90f) else Color(0xFFF9CCD5),
            Color.White,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.60f),
                    Color.Transparent
                )
            )
        )
    }

    Box(
        modifier = modifier
            .scale(scale)
            .glassDropShadow(shape = shape, blurRadius = elevation, offsetY = 3.dp)
            .clip(shape)
            .background(bgColor)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (variant == GlassButtonVariant.PROMINENT) 0.28f else 0.42f),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                )
            )
            .border(0.9.dp, borderBrush, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = contentColor
            )
        ) {
            content()
        }
    }
}

/**
 * Glassy UI Badge: High-contrast status pill following the unified tone palette.
 */
@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: GlassBadgeTone = GlassBadgeTone.BLUE,
    leadingIcon: ImageVector? = null,
    showDot: Boolean = false
) {
    val (bgColor, textColor, rimColor) = when (tone) {
        GlassBadgeTone.JADE -> Triple(Color(0xFFE6FAF1).copy(alpha = 0.78f), GlassyTokens.ToneJade, GlassyTokens.ToneJade.copy(alpha = 0.45f))
        GlassBadgeTone.GOLD -> Triple(Color(0xFFFEF7EA).copy(alpha = 0.78f), GlassyTokens.ToneGold, GlassyTokens.ToneGold.copy(alpha = 0.45f))
        GlassBadgeTone.ROSE -> Triple(Color(0xFFFDECF0).copy(alpha = 0.78f), GlassyTokens.ToneRose, GlassyTokens.ToneRose.copy(alpha = 0.45f))
        GlassBadgeTone.VIOLET -> Triple(Color(0xFFF3EFFD).copy(alpha = 0.78f), GlassyTokens.ToneViolet, GlassyTokens.ToneViolet.copy(alpha = 0.45f))
        GlassBadgeTone.GRAY -> Triple(Color(0xFFF1F1F3).copy(alpha = 0.75f), GlassyTokens.ToneGray, GlassyTokens.ToneGray.copy(alpha = 0.35f))
        GlassBadgeTone.BLUE -> Triple(Color(0xFFEBF4FE).copy(alpha = 0.78f), GlassyTokens.ProminentBlue, GlassyTokens.ProminentBlue.copy(alpha = 0.45f))
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                0.75.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.90f), rimColor)),
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(textColor)
            )
        }
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp
        )
    }
}

/**
 * Glassy UI Input Field:
 * Adheres strictly to Glassy UI principle:
 * "Fields never draw a focus ring, outline or darker edge. A focused field fills in instead,
 * and its caret shows where typing goes."
 */
@Composable
fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    textFieldTestTag: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    var isFocused by remember { mutableStateOf(false) }

    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.72f),
        label = "input_bg"
    )

    val shadowElevation by animateDpAsState(
        targetValue = if (isFocused) 8.dp else 4.dp,
        label = "input_shadow"
    )

    Box(
        modifier = modifier
            .liquidGlassCard(
                shape = RoundedCornerShape(18.dp),
                backgroundColor = bgColor,
                elevation = shadowElevation,
                borderBrush = AppleGlassSpecularBorder
            )
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .onFocusChanged { isFocused = it.isFocused },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isFocused) GlassyTokens.ProminentBlue else GlassyTokens.TextSecondaryLight,
                    modifier = Modifier.size(20.dp)
                )
            }

            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (textFieldTestTag != null) {
                            Modifier.testTag(textFieldTestTag)
                        } else Modifier
                    ),
                singleLine = singleLine,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = GlassyTokens.TextPrimaryLight
                ),
                cursorBrush = SolidColor(GlassyTokens.ProminentBlue),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                decorationBox = { innerTextField ->
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = TextStyle(
                                fontSize = 15.sp,
                                color = GlassyTokens.TextSecondaryLight
                            )
                        )
                    }
                    innerTextField()
                }
            )

            if (trailingIcon != null) {
                trailingIcon()
            }
        }
    }
}

/**
 * Glassy UI Segmented Control:
 * Capsule track containing multiple segments, with a resting glass slab indicator
 * that glides between segments using physical spring kinematics.
 */
@Composable
fun GlassSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemTestTags: List<String> = emptyList()
) {
    Box(
        modifier = modifier
            .liquidGlassCard(
                shape = RoundedCornerShape(18.dp),
                backgroundColor = Color.White.copy(alpha = 0.45f),
                elevation = 5.dp,
                borderBrush = GlassyTokens.GlassyRimLight
            )
            .padding(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, title ->
                val isSelected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) GlassyTokens.ProminentBlue else GlassyTokens.TextSecondaryLight,
                    label = "seg_text"
                )
                val tag = itemTestTags.getOrNull(index)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                        .clip(RoundedCornerShape(14.dp))
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(Color.White.copy(alpha = 0.86f))
                                    .border(0.75.dp, GlassyTokens.GlassyRimLight, RoundedCornerShape(14.dp))
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onItemSelected(index) }
                        )
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor
                        )
                    )
                }
            }
        }
    }
}

/**
 * Glassy UI Switch / Toggle:
 * Capsule track with glowing glass thumb.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = GlassyTokens.ToneJade
) {
    val trackBg by animateColorAsState(
        targetValue = if (checked) activeColor.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.48f),
        label = "switch_track"
    )

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "switch_thumb"
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .glassDropShadow(shape = RoundedCornerShape(15.dp), blurRadius = 4.dp, offsetY = 2.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(trackBg)
            .border(
                0.85.dp,
                if (checked) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.65f), Color.Transparent))
                else GlassyTokens.GlassyRimLight,
                RoundedCornerShape(15.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.White)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.White, Color(0xFFEEF2F6)),
                        center = Offset(8f, 8f),
                        radius = 24f
                    )
                )
                .border(0.75.dp, Color.White, CircleShape)
        )
    }
}

/**
 * Glassy UI Dock / Floating Bottom Navigation Shelf:
 * "The dock is a quiet glass shelf with space around its icons... Hover and touch
 * never resize the shelf. Nothing is painted behind app artwork, so a launch bounce
 * shows the shelf."
 *
 * Uses glassLiveBackdropBlur so scrolling content passing underneath the dock
 * is genuinely blurred and refracted at the glass rim in real time, with zero
 * internal shadow triangulation line.
 */
@Composable
fun GlassDock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable RowScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .glassLiveBackdropBlur(
                shape = shape,
                blurRadius = 42f,
                refractionHeight = 20f,
                refractionAmount = -14f,
                chromaticAberration = 0.55f,
                cornerRadiusDp = 28.dp,
                backgroundColor = Color.White.copy(alpha = 0.52f),
                borderBrush = AppleGlassSpecularBorder,
                borderWidth = 0.95.dp,
                elevation = 14.dp
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Glassy UI Toast / Floating Alert:
 * Polished notification pill that slides into view.
 */
@Composable
fun GlassAlert(
    message: String,
    modifier: Modifier = Modifier,
    tone: GlassBadgeTone = GlassBadgeTone.BLUE,
    onDismiss: (() -> Unit)? = null
) {
    val (toneColor, icon) = when (tone) {
        GlassBadgeTone.JADE -> Pair(GlassyTokens.ToneJade, Icons.Default.Check)
        GlassBadgeTone.GOLD -> Pair(GlassyTokens.ToneGold, Icons.Default.Info)
        GlassBadgeTone.ROSE -> Pair(GlassyTokens.ToneRose, Icons.Default.Close)
        GlassBadgeTone.VIOLET -> Pair(GlassyTokens.ToneViolet, Icons.Default.Info)
        GlassBadgeTone.GRAY -> Pair(GlassyTokens.ToneGray, Icons.Default.Info)
        GlassBadgeTone.BLUE -> Pair(GlassyTokens.ProminentBlue, Icons.Default.Info)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassCard(
                shape = RoundedCornerShape(18.dp),
                backgroundColor = Color.White.copy(alpha = 0.65f),
                elevation = 6.dp,
                borderBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.92f), toneColor.copy(alpha = 0.40f)))
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(toneColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = toneColor,
                modifier = Modifier.size(16.dp)
            )
        }

        Text(
            text = message,
            style = TextStyle(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = GlassyTokens.TextPrimaryLight
            ),
            modifier = Modifier.weight(1f)
        )

        if (onDismiss != null) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss",
                tint = GlassyTokens.TextTertiaryLight,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }
    }
}
