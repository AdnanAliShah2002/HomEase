package com.example.ui.theme

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.intellij.lang.annotations.Language
import kotlin.math.cos
import kotlin.math.sin

/**
 * Apple Liquid & Glassy UI Optical Design System for HomEase.
 *
 * Implements a two-tier GPU hardware GraphicsLayer backdrop refraction & blur pipeline:
 * - Tier 1 (LocalAmbientBackdropLayer): Captures the animated multi-spectral ambient orbs & sculpted
 *   Glassy UI ribbons. Every card/panel in the scroll view refracts and frosts this layer.
 * - Tier 2 (LocalContentBackdropLayer): Captures Tier 1 + the live scrolling screen content.
 *   Floating glass chrome (HomEaseTopBar & GlassDock bottom bar) blurs and refracts this layer
 *   in real time as cards, text, and icons slide underneath.
 * - True External Halo Drop Shadow (glassDropShadow): Clips out the interior contour using
 *   ClipOp.Difference so Android's internal shadow triangulation spine never appears inside
 *   translucent glass surfaces.
 */

val LocalAmbientBackdropLayer = compositionLocalOf<GraphicsLayer?> { null }
val LocalContentBackdropLayer = compositionLocalOf<GraphicsLayer?> { null }

// AGSL Shaders (Android 13+ / API 33+)
@Language("AGSL")
private const val RoundedRectSDF = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

@Language("AGSL")
private const val SpecularHighlightShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;

$RoundedRectSDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    float t = step(0.0, d);
    return half4(color.rgb * t, color.a * intensity);
}
"""

@Language("AGSL")
private const val LensRefractionShaderString = """
uniform shader content;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float chromaticAberration;

$RoundedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);
    
    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius));
    
    float2 refractedCoord = coord + d * grad;
    if (chromaticAberration <= 0.0) {
        return content.eval(refractedCoord);
    }
    
    float dispersion = chromaticAberration * 3.5;
    half4 color = half4(0.0);
    color.r = content.eval(refractedCoord + grad * dispersion).r;
    color.g = content.eval(refractedCoord).g;
    color.b = content.eval(refractedCoord - grad * dispersion).b;
    color.a = content.eval(refractedCoord).a;
    return color;
}
"""

/**
 * Runtime AGSL Shader provider with safe version gating and fallback.
 */
object LiquidGlassShaderEngine {
    val isSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createLensRefractionEffect(
        width: Float,
        height: Float,
        radius: Float,
        refractionHeight: Float = 18f,
        refractionAmount: Float = -14f,
        chromaticAberration: Float = 0.65f
    ): RenderEffect? {
        return try {
            val shader = android.graphics.RuntimeShader(LensRefractionShaderString)
            shader.setFloatUniform("size", width, height)
            shader.setFloatUniform("cornerRadii", radius, radius, radius, radius)
            shader.setFloatUniform("refractionHeight", refractionHeight)
            shader.setFloatUniform("refractionAmount", refractionAmount)
            shader.setFloatUniform("chromaticAberration", chromaticAberration)
            android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        } catch (_: Exception) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createLiquidGlassEffect(
        width: Float,
        height: Float,
        radius: Float,
        blurRadius: Float = 28f,
        refractionHeight: Float = 18f,
        refractionAmount: Float = -14f,
        chromaticAberration: Float = 0.65f
    ): RenderEffect? {
        return try {
            val shader = android.graphics.RuntimeShader(LensRefractionShaderString)
            shader.setFloatUniform("size", width, height)
            shader.setFloatUniform("cornerRadii", radius, radius, radius, radius)
            shader.setFloatUniform("refractionHeight", refractionHeight)
            shader.setFloatUniform("refractionAmount", refractionAmount)
            shader.setFloatUniform("chromaticAberration", chromaticAberration)
            val lensEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
            if (blurRadius > 0f) {
                val blurEffect = android.graphics.RenderEffect.createBlurEffect(
                    blurRadius,
                    blurRadius,
                    android.graphics.Shader.TileMode.CLAMP
                )
                android.graphics.RenderEffect.createChainEffect(lensEffect, blurEffect).asComposeRenderEffect()
            } else {
                lensEffect.asComposeRenderEffect()
            }
        } catch (_: Exception) {
            null
        }
    }
}

// Directional Specular Borders (Simulates 45° overhead studio lighting)
val AppleGlassSpecularBorder = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.96f),   // Crisp specular glint top-left
        Color.White.copy(alpha = 0.48f),   // Soft rim highlight
        Color.White.copy(alpha = 0.16f),   // Subtle edge
        Color(0x12000000)                  // Ambient contact rim bottom-right
    ),
    start = Offset(0f, 0f),
    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
)

val AppleGlassLightBorder = Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.92f),
        Color.White.copy(alpha = 0.38f),
        Color(0x0E000000)
    )
)

val AppleGlassDarkBorder = Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.30f),
        Color.White.copy(alpha = 0.10f),
        Color(0x00000000)
    )
)

val AppleGlassIrisBorder = Brush.linearGradient(
    colors = listOf(
        Color(0x554F46E5),
        Color(0x1F4F46E5),
        Color.Transparent
    )
)

val AppleGlassChampagneBorder = Brush.linearGradient(
    colors = listOf(
        Color(0x59D97706),
        Color(0x1FD97706),
        Color.Transparent
    )
)

// Legacy alias for compatibility
val AppleGlassAccentBorder = AppleGlassIrisBorder

/**
 * True external drop shadow for translucent glass surfaces.
 * Uses ClipOp.Difference to clip out the interior of the glass shape so that
 * Android's hardware shadow triangulation spine never appears inside translucent glass.
 */
fun Modifier.glassDropShadow(
    shape: Shape,
    color: Color = Color(0x180F172A),
    blurRadius: Dp = 12.dp,
    offsetY: Dp = 4.dp
): Modifier = if (blurRadius <= 0.dp) this else this.drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    clipPath(path, ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val frameworkPaint = Paint().asFrameworkPaint().apply {
                isAntiAlias = true
                this.color = android.graphics.Color.TRANSPARENT
                setShadowLayer(
                    blurRadius.toPx(),
                    0f,
                    offsetY.toPx(),
                    color.toArgb()
                )
            }
            canvas.nativeCanvas.drawPath(path.asAndroidPath(), frameworkPaint)
        }
    }
}

/**
 * Live GPU Backdrop Blur + AGSL Lens Refraction modifier for floating glass chrome
 * (Top Bar, Bottom GlassDock, Floating Modals).
 * Samples LocalContentBackdropLayer (or LocalAmbientBackdropLayer) at the element's live
 * screen coordinates so scrolling content underneath is visibly blurred and refracted.
 */
fun Modifier.glassLiveBackdropBlur(
    shape: Shape = RoundedCornerShape(28.dp),
    blurRadius: Float = 40f,
    refractionHeight: Float = 20f,
    refractionAmount: Float = -14f,
    chromaticAberration: Float = 0.55f,
    cornerRadiusDp: Dp = 28.dp,
    backgroundColor: Color = Color.White.copy(alpha = 0.58f),
    borderBrush: Brush = AppleGlassSpecularBorder,
    borderWidth: Dp = 0.9.dp,
    elevation: Dp = 14.dp
): Modifier = composed {
    val contentBackdrop = LocalContentBackdropLayer.current
    val ambientBackdrop = LocalAmbientBackdropLayer.current
    val sourceLayer = contentBackdrop ?: ambientBackdrop
    val blurLayer = rememberGraphicsLayer()
    var offsetInRoot by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadiusDp.toPx() }

    this
        .onGloballyPositioned { coords ->
            offsetInRoot = coords.positionInRoot()
            boxSize = coords.size
        }
        .glassDropShadow(
            shape = shape,
            color = Color(0x1A0F172A),
            blurRadius = elevation,
            offsetY = 5.dp
        )
        .clip(shape)
        .drawBehind {
            if (sourceLayer != null && boxSize.width > 0 && boxSize.height > 0) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cornerPx > 0f && refractionHeight > 0f) {
                    blurLayer.renderEffect = LiquidGlassShaderEngine.createLiquidGlassEffect(
                        width = boxSize.width.toFloat(),
                        height = boxSize.height.toFloat(),
                        radius = cornerPx,
                        blurRadius = blurRadius,
                        refractionHeight = refractionHeight,
                        refractionAmount = refractionAmount,
                        chromaticAberration = chromaticAberration
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    blurLayer.renderEffect = android.graphics.RenderEffect.createBlurEffect(
                        blurRadius,
                        blurRadius,
                        android.graphics.Shader.TileMode.CLAMP
                    ).asComposeRenderEffect()
                }
                blurLayer.record(size = boxSize) {
                    translate(-offsetInRoot.x, -offsetInRoot.y) {
                        drawLayer(sourceLayer)
                    }
                }
                drawLayer(blurLayer)
            }
        }
        .background(backgroundColor)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.44f),
                    Color.White.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                start = Offset(0f, 0f),
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            )
        )
        .then(if (borderWidth > 0.dp) Modifier.border(borderWidth, borderBrush, shape) else Modifier)
}

/**
 * Applies a crisp, high-performance frosted glass surface with directional specular rim light
 * and clean external halo shadow (zero internal shadow lines, zero per-card blur jank).
 */
fun Modifier.liquidGlassCard(
    shape: Shape = RoundedCornerShape(22.dp),
    backgroundColor: Color = Color.White.copy(alpha = 0.72f),
    elevation: Dp = 8.dp,
    borderBrush: Brush = AppleGlassSpecularBorder,
    borderWidth: Dp = 0.9.dp
): Modifier = this
    .glassDropShadow(
        shape = shape,
        color = Color(0x140F172A),
        blurRadius = elevation,
        offsetY = 3.dp
    )
    .clip(shape)
    .background(backgroundColor)
    .background(
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f),
                Color.White.copy(alpha = 0.12f),
                Color.Transparent
            ),
            start = Offset(0f, 0f),
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    )
    .border(borderWidth, borderBrush, shape)

/**
 * Ultra-translucent liquid glass surface designed for maximum optical contrast
 * over dynamic glowing wallpaper or colorful backdrop content.
 */
fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color = Color.White.copy(alpha = 0.28f),
    specularSheenAlpha: Float = 0.44f,
    borderBrush: Brush = AppleGlassSpecularBorder,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 8.dp
): Modifier = this
    .glassDropShadow(
        shape = shape,
        color = Color(0x20000000),
        blurRadius = elevation,
        offsetY = 4.dp
    )
    .clip(shape)
    .background(tintColor)
    .background(
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = specularSheenAlpha),
                Color.White.copy(alpha = specularSheenAlpha * 0.25f),
                Color.Transparent
            ),
            start = Offset(0f, 0f),
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    )
    .border(borderWidth, borderBrush, shape)

/**
 * Deep, sleek Apple space-glass card for hero sections and focus widgets.
 */
fun Modifier.liquidGlassDarkCard(
    shape: Shape = RoundedCornerShape(24.dp),
    elevation: Dp = 8.dp
): Modifier = this
    .glassDropShadow(
        shape = shape,
        color = Color(0x2A0F172A),
        blurRadius = elevation,
        offsetY = 4.dp
    )
    .clip(shape)
    .background(
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF1E2638).copy(alpha = 0.90f),
                Color(0xFF131822).copy(alpha = 0.92f)
            ),
            start = Offset(0f, 0f),
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    )
    .border(0.85.dp, AppleGlassDarkBorder, shape)

/**
 * Interactive pill container with glassmorphic specular finish.
 */
fun Modifier.liquidGlassPill(
    shape: Shape = RoundedCornerShape(16.dp),
    backgroundColor: Color = Color.White.copy(alpha = 0.56f),
    borderBrush: Brush = AppleGlassSpecularBorder
): Modifier = this
    .glassDropShadow(shape = shape, blurRadius = 4.dp, offsetY = 2.dp)
    .clip(shape)
    .background(backgroundColor)
    .background(
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.44f),
                Color.Transparent
            ),
            start = Offset(0f, 0f),
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    )
    .border(0.8.dp, borderBrush, shape)

/**
 * Interactive liquid glass button with tactile touch feedback and specular edge.
 */
fun Modifier.liquidGlassButton(
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(18.dp),
    backgroundColor: Color = Color.White.copy(alpha = 0.85f),
    borderBrush: Brush = AppleGlassSpecularBorder
): Modifier = this
    .liquidGlassCard(shape = shape, backgroundColor = backgroundColor, borderBrush = borderBrush)
    .appleSpringPress(onClick = onClick)

/**
 * Tactile physical spring interaction directly aligned with Apple HIG & Glassy UI slab physics:
 * Responds immediately on pointer-down (scale to 0.965f)
 * and springs back smoothly on release without bounce overshoot.
 */
fun Modifier.appleSpringPress(
    pressedScale: Float = 0.965f,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "apple_spring_scale"
    )

    val modifier = this.scale(scale)
    if (onClick != null) {
        modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else {
        modifier
    }
}

/**
 * Records the ambient canvas + live scrolling content into LocalContentBackdropLayer
 * so floating overlays (HomEaseTopBar & GlassDock) can blur and refract the live scroll stream.
 */
@Composable
fun GlassContentBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ambientLayer = LocalAmbientBackdropLayer.current
    val contentLayer = LocalContentBackdropLayer.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                if (contentLayer != null) {
                    contentLayer.record {
                        if (ambientLayer != null) {
                            drawLayer(ambientLayer)
                        }
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(contentLayer)
                } else {
                    drawContent()
                }
            },
        content = content
    )
}

/**
 * Calm architectural atmospheric lightfield canvas grounded in HomEase's palette:
 * Paints subtle, hardware-blurred Cobalt Azure and Warm Terracotta tonal washes
 * over a cool pearl ground (#F2F5FA). Rendered statically into a shared GPU GraphicsLayer
 * so every frosted glass surface has refined tonal depth to refract without distracting
 * neon disco orbs or 60fps idle animation overhead.
 */
@Composable
fun LiquidAmbientCanvas(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val ambientBackdropLayer = rememberGraphicsLayer()
    val contentBackdropLayer = rememberGraphicsLayer()

    CompositionLocalProvider(
        LocalAmbientBackdropLayer provides ambientBackdropLayer,
        LocalContentBackdropLayer provides contentBackdropLayer
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFF2F5FA))
        ) {
            // LAYER 1: Calm Architectural Lightfield recorded once into ambientBackdropLayer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        ambientBackdropLayer.record {
                            drawRect(Color(0xFFF2F5FA))
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(ambientBackdropLayer)
                    }
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            try {
                                renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                    64f,
                                    64f,
                                    android.graphics.Shader.TileMode.CLAMP
                                ).asComposeRenderEffect()
                            } catch (_: Exception) {}
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height

                    // Wash 1: Calm Cobalt Azure mist (Top-right / Hero & Header depth)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF0067D9).copy(alpha = 0.22f),
                                Color(0xFF3B82F6).copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.84f, height * 0.12f),
                            radius = width * 0.88f
                        ),
                        radius = width * 0.88f,
                        center = Offset(width * 0.84f, height * 0.12f)
                    )

                    // Wash 2: Warm Craftsman Terracotta / Sandstone glow (Mid-left / Category warmth)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFE05324).copy(alpha = 0.15f),
                                Color(0xFFF59E0B).copy(alpha = 0.07f),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.10f, height * 0.44f),
                            radius = width * 0.78f
                        ),
                        radius = width * 0.78f,
                        center = Offset(width * 0.10f, height * 0.44f)
                    )

                    // Wash 3: Cool Mist Blue-Teal sweep low across the Floating Dock
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF0067D9).copy(alpha = 0.16f),
                                Color(0xFF14A874).copy(alpha = 0.09f),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.78f, height * 0.86f),
                            radius = width * 0.82f
                        ),
                        radius = width * 0.82f,
                        center = Offset(width * 0.78f, height * 0.86f)
                    )
                }
            }

            // LAYER 2: Translucent Content Layer
            content()
        }
    }
}
