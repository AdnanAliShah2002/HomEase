package com.example.ui.components

import android.content.Context
import android.graphics.Matrix
import android.graphics.PathMeasure
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePeach
import com.example.ui.theme.ConciergePine
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import android.graphics.Path as AndroidPath

/**
 * HomEase Brand Kit Vector Geometry & 830ms Draw-On Motion Spec.
 * Source of truth: HomEase-Brand-Kit (mark: 240x240 viewBox, wordmark: custom geometric paths).
 */
enum class HomEaseMarkVariant {
    Standard,
    Reversed,
    Monochrome
}

@Immutable
data class WordmarkGlyphSpec(
    val tx: Float,
    val ty: Float,
    val sx: Float,
    val sy: Float,
    val d: String
)

@Immutable
data class BrandMotionSnapshot(
    val outlineTrim: Float,
    val seamTrim: Float,
    val fillAlpha: Float,
    val traceAlpha: Float,
    val wordAlpha: Float,
    val wordOffsetDp: Float
)

object HomEaseBrandGeometry {
    const val MARK_VIEWBOX_SIZE = 240f
    // Tight wordmark bounds computed from the 7 transformed glyph paths in homease-lockup.svg
    const val WORDMARK_ORIGIN_X = 52.0f
    const val WORDMARK_ORIGIN_Y = 209.23f
    const val WORDMARK_WIDTH = 216.0f
    const val WORDMARK_HEIGHT = 33.143f
    const val WORDMARK_ASPECT_RATIO = WORDMARK_WIDTH / WORDMARK_HEIGHT
    const val MOTION_DURATION_MS = 830L

    // Exact filled mark paths (viewBox 0 0 240 240)
    const val ROOF_PATH_STRING =
        "M24 119 V106 Q24 93 35 83 L105 24 Q120 11 135 24 L178 61 C177 85 156 104 121 105 C84 106 53 97 24 119 Z"
    const val BASE_DOOR_PATH_STRING =
        "M24 128 C52 107 82 114 118 114 C151 114 168 139 168 172 V214 H148 V170 C148 154 135 141 120 141 C105 141 92 154 92 170 V214 H51 Q24 214 24 187 Z"
    const val RIGHT_WING_PATH_STRING =
        "M185 66 L205 83 Q216 93 216 106 V187 Q216 214 189 214 H175 V172 C175 140 155 118 132 111 C158 104 181 88 185 66 Z"

    // Exact draw-on trace paths (viewBox 0 0 240 240, stroke-width 5.5, round cap/join)
    const val OUTLINE_TRACE_PATH_STRING =
        "M92 214 H51 Q24 214 24 187 V106 Q24 93 35 83 L105 24 Q120 11 135 24 L205 83 Q216 93 216 106 V187 Q216 214 189 214 H148 V170 C148 154 135 141 120 141 C105 141 92 154 92 170 Z"
    const val SEAM_TOP_PATH_STRING =
        "M24 123 C53 103 83 110 121 109 C156 109 181 85 182 63"
    const val SEAM_DOOR_PATH_STRING =
        "M121 109 C159 115 172 141 172 172 V214"

    val wordmarkGlyphs: List<WordmarkGlyphSpec> = listOf(
        WordmarkGlyphSpec(
            49.1057f, 242f, 0.0466825f, -0.0466825f,
            "M78 0 Q62 0 62 16 V686 Q62 702 78 702 H215 Q231 702 231 686 V428 H501 V686 Q501 702 517 702 H654 Q670 702 670 686 V16 Q670 0 654 0 H517 Q501 0 501 16 V283 H231 V16 Q231 0 215 0 Z"
        ),
        WordmarkGlyphSpec(
            82.4837f, 242f, 0.0466825f, -0.0466825f,
            "M28 279Q28 365 66.0 430.5Q104 496 170.0 531.0Q236 566 318 566Q400 566 466.0 531.0Q532 496 570.0 430.5Q608 365 608 279Q608 193 569.5 127.5Q531 62 464.5 27.0Q398 -8 316 -8Q234 -8 168.5 27.0Q103 62 65.5 127.0Q28 192 28 279ZM434 279Q434 346 400.5 382.0Q367 418 318 418Q268 418 235.0 382.5Q202 347 202 279Q202 212 234.5 176.0Q267 140 316 140Q365 140 399.5 176.0Q434 212 434 279Z"
        ),
        WordmarkGlyphSpec(
            111.3802f, 242f, 0.0466825f, -0.0466825f,
            "M1001 326V0H831V303Q831 357 802.5 386.5Q774 416 724 416Q674 416 645.5 386.5Q617 357 617 303V0H447V303Q447 357 418.5 386.5Q390 416 340 416Q290 416 261.5 386.5Q233 357 233 303V0H62V558H233V488Q259 523 301.0 543.5Q343 564 396 564Q459 564 508.5 537.0Q558 510 586 460Q615 506 665.0 535.0Q715 564 774 564Q878 564 939.5 501.0Q1001 438 1001 326Z"
        ),
        WordmarkGlyphSpec(
            160.4435f, 242f, 0.0466825f, -0.0466825f,
            "M78 0 Q62 0 62 16 V686 Q62 702 78 702 H477 Q493 702 493 686 V579 Q493 563 477 563 H231 V419 H438 Q454 419 454 403 V310 Q454 294 438 294 H231 V139 H477 Q493 139 493 123 V16 Q493 0 477 0 Z"
        ),
        WordmarkGlyphSpec(
            184.4850f, 242f, 0.0466825f, -0.0466825f,
            "M274 566Q333 566 377.5 542.0Q422 518 446 479V558H617V0H446V79Q421 40 376.5 16.0Q332 -8 273 -8Q205 -8 149.0 27.5Q93 63 60.5 128.5Q28 194 28 280Q28 366 60.5 431.0Q93 496 149.0 531.0Q205 566 274 566ZM324 417Q273 417 237.5 380.5Q202 344 202 280Q202 216 237.5 178.5Q273 141 324 141Q375 141 410.5 178.0Q446 215 446 279Q446 343 410.5 380.0Q375 417 324 417Z"
        ),
        WordmarkGlyphSpec(
            215.2488f, 242f, 0.0466825f, -0.0466825f,
            "M32 183H201Q204 154 228.0 136.0Q252 118 287 118Q319 118 336.5 130.5Q354 143 354 163Q354 187 329.0 198.5Q304 210 248 224Q188 238 148.0 253.5Q108 269 79.0 302.5Q50 336 50 393Q50 441 76.5 480.5Q103 520 154.5 543.0Q206 566 277 566Q382 566 442.5 514.0Q503 462 512 376H354Q350 405 328.5 422.0Q307 439 272 439Q242 439 226.0 427.5Q210 416 210 396Q210 372 235.5 360.0Q261 348 315 336Q377 320 416.0 304.5Q455 289 484.5 254.5Q514 220 515 162Q515 113 487.5 74.5Q460 36 408.5 14.0Q357 -8 289 -8Q216 -8 159.0 17.0Q102 42 69.0 85.5Q36 129 32 183Z"
        ),
        WordmarkGlyphSpec(
            240.5507f, 242f, 0.0466825f, -0.0466825f,
            "M585 238H198Q202 186 231.5 158.5Q261 131 304 131Q368 131 393 185H575Q561 130 524.5 86.0Q488 42 433.0 17.0Q378 -8 310 -8Q228 -8 164.0 27.0Q100 62 64.0 127.0Q28 192 28 279Q28 366 63.5 431.0Q99 496 163.0 531.0Q227 566 310 566Q391 566 454.0 532.0Q517 498 552.5 435.0Q588 372 588 288Q588 264 585 238ZM413 333Q413 377 383.0 403.0Q353 429 308 429Q265 429 235.5 404.0Q206 379 199 333Z"
        )
    )

    val roofUnitPath: AndroidPath by lazy { SvgPathParser.parse(ROOF_PATH_STRING) }
    val baseDoorUnitPath: AndroidPath by lazy { SvgPathParser.parse(BASE_DOOR_PATH_STRING) }
    val rightWingUnitPath: AndroidPath by lazy { SvgPathParser.parse(RIGHT_WING_PATH_STRING) }
    val outlineTraceUnitPath: AndroidPath by lazy { SvgPathParser.parse(OUTLINE_TRACE_PATH_STRING) }
    val seamTopUnitPath: AndroidPath by lazy { SvgPathParser.parse(SEAM_TOP_PATH_STRING) }
    val seamDoorUnitPath: AndroidPath by lazy { SvgPathParser.parse(SEAM_DOOR_PATH_STRING) }

    val wordmarkUnitPath: AndroidPath by lazy {
        val combined = AndroidPath()
        val matrix = Matrix()
        for (glyph in wordmarkGlyphs) {
            val raw = SvgPathParser.parse(glyph.d)
            matrix.reset()
            matrix.setScale(glyph.sx, glyph.sy)
            matrix.postTranslate(glyph.tx - WORDMARK_ORIGIN_X, glyph.ty - WORDMARK_ORIGIN_Y)
            raw.transform(matrix)
            combined.addPath(raw)
        }
        combined
    }

    /**
     * Pure-JVM helper for validating the staged 830ms draw-on milestones and reduced-motion state.
     */
    fun motionSnapshotAt(elapsedMs: Long, reduceMotion: Boolean): BrandMotionSnapshot {
        if (reduceMotion) {
            return BrandMotionSnapshot(
                outlineTrim = 1f,
                seamTrim = 1f,
                fillAlpha = 1f,
                traceAlpha = 0f,
                wordAlpha = 1f,
                wordOffsetDp = 0f
            )
        }
        fun linearWindow(startMs: Long, endMs: Long): Float {
            if (elapsedMs <= startMs) return 0f
            if (elapsedMs >= endMs) return 1f
            return (elapsedMs - startMs).toFloat() / (endMs - startMs).toFloat()
        }
        val outline = linearWindow(0L, 450L)
        val seam = linearWindow(160L, 480L)
        val fill = linearWindow(430L, 650L)
        val traceFade = linearWindow(470L, 640L)
        val word = linearWindow(590L, 830L)
        return BrandMotionSnapshot(
            outlineTrim = outline,
            seamTrim = seam,
            fillAlpha = fill,
            traceAlpha = 1f - traceFade,
            wordAlpha = word,
            wordOffsetDp = 6f * (1f - word)
        )
    }
}

object SvgPathParser {
    fun tokenize(d: String): List<String> {
        val result = ArrayList<String>(128)
        val buffer = StringBuilder()

        fun flush() {
            if (buffer.isNotEmpty()) {
                result.add(buffer.toString())
                buffer.setLength(0)
            }
        }

        for (ch in d) {
            when {
                ch.isLetter() -> {
                    flush()
                    result.add(ch.toString())
                }
                ch == ',' || ch.isWhitespace() -> flush()
                ch == '-' -> {
                    flush()
                    buffer.append(ch)
                }
                else -> buffer.append(ch)
            }
        }
        flush()
        return result
    }

    fun parse(d: String): AndroidPath {
        val tokens = tokenize(d)
        val path = AndroidPath()
        var index = 0
        var command = 'M'
        var currentX = 0f
        var currentY = 0f
        var subpathStartX = 0f
        var subpathStartY = 0f

        fun nextFloat(): Float? {
            if (index >= tokens.size) return null
            val parsed = tokens[index].toFloatOrNull() ?: return null
            index += 1
            return parsed
        }

        while (index < tokens.size) {
            val token = tokens[index]
            if (token.length == 1 && token[0].isLetter()) {
                command = token[0]
                index += 1
                if (command == 'Z' || command == 'z') {
                    path.close()
                    currentX = subpathStartX
                    currentY = subpathStartY
                }
                continue
            }

            when (command) {
                'M' -> {
                    val x = nextFloat()
                    val y = nextFloat()
                    if (x != null && y != null) {
                        currentX = x
                        currentY = y
                        subpathStartX = x
                        subpathStartY = y
                        path.moveTo(x, y)
                        command = 'L'
                    }
                }
                'm' -> {
                    val dx = nextFloat()
                    val dy = nextFloat()
                    if (dx != null && dy != null) {
                        currentX += dx
                        currentY += dy
                        subpathStartX = currentX
                        subpathStartY = currentY
                        path.moveTo(currentX, currentY)
                        command = 'l'
                    }
                }
                'L' -> {
                    val x = nextFloat()
                    val y = nextFloat()
                    if (x != null && y != null) {
                        currentX = x
                        currentY = y
                        path.lineTo(x, y)
                    }
                }
                'l' -> {
                    val dx = nextFloat()
                    val dy = nextFloat()
                    if (dx != null && dy != null) {
                        currentX += dx
                        currentY += dy
                        path.lineTo(currentX, currentY)
                    }
                }
                'H' -> {
                    val x = nextFloat()
                    if (x != null) {
                        currentX = x
                        path.lineTo(currentX, currentY)
                    }
                }
                'h' -> {
                    val dx = nextFloat()
                    if (dx != null) {
                        currentX += dx
                        path.lineTo(currentX, currentY)
                    }
                }
                'V' -> {
                    val y = nextFloat()
                    if (y != null) {
                        currentY = y
                        path.lineTo(currentX, currentY)
                    }
                }
                'v' -> {
                    val dy = nextFloat()
                    if (dy != null) {
                        currentY += dy
                        path.lineTo(currentX, currentY)
                    }
                }
                'Q' -> {
                    val cx = nextFloat()
                    val cy = nextFloat()
                    val x = nextFloat()
                    val y = nextFloat()
                    if (cx != null && cy != null && x != null && y != null) {
                        currentX = x
                        currentY = y
                        path.quadTo(cx, cy, x, y)
                    }
                }
                'q' -> {
                    val dcx = nextFloat()
                    val dcy = nextFloat()
                    val dx = nextFloat()
                    val dy = nextFloat()
                    if (dcx != null && dcy != null && dx != null && dy != null) {
                        val cx = currentX + dcx
                        val cy = currentY + dcy
                        currentX += dx
                        currentY += dy
                        path.quadTo(cx, cy, currentX, currentY)
                    }
                }
                'C' -> {
                    val c1x = nextFloat()
                    val c1y = nextFloat()
                    val c2x = nextFloat()
                    val c2y = nextFloat()
                    val x = nextFloat()
                    val y = nextFloat()
                    if (c1x != null && c1y != null && c2x != null && c2y != null && x != null && y != null) {
                        currentX = x
                        currentY = y
                        path.cubicTo(c1x, c1y, c2x, c2y, x, y)
                    }
                }
                'c' -> {
                    val dc1x = nextFloat()
                    val dc1y = nextFloat()
                    val dc2x = nextFloat()
                    val dc2y = nextFloat()
                    val dx = nextFloat()
                    val dy = nextFloat()
                    if (dc1x != null && dc1y != null && dc2x != null && dc2y != null && dx != null && dy != null) {
                        val c1x = currentX + dc1x
                        val c1y = currentY + dc1y
                        val c2x = currentX + dc2x
                        val c2y = currentY + dc2y
                        currentX += dx
                        currentY += dy
                        path.cubicTo(c1x, c1y, c2x, c2y, currentX, currentY)
                    }
                }
                else -> index += 1
            }
        }
        return path
    }
}

private fun scaleUnitPath(
    source: AndroidPath,
    sourceWidth: Float,
    sourceHeight: Float,
    targetWidth: Float,
    targetHeight: Float,
    dst: AndroidPath,
    matrix: Matrix
) {
    dst.set(source)
    val scale = minOf(targetWidth / sourceWidth, targetHeight / sourceHeight)
    val offsetX = (targetWidth - sourceWidth * scale) / 2f
    val offsetY = (targetHeight - sourceHeight * scale) / 2f
    matrix.reset()
    matrix.setScale(scale, scale)
    matrix.postTranslate(offsetX, offsetY)
    dst.transform(matrix)
}

private fun extractTrimmedSegment(
    scaledSource: AndroidPath,
    from: Float,
    to: Float,
    dst: AndroidPath
): Boolean {
    val startFrac = from.coerceIn(0f, 1f)
    val endFrac = to.coerceIn(0f, 1f)
    if (endFrac <= startFrac) return false
    val pm = PathMeasure(scaledSource, false)
    val len = pm.length
    if (len <= 0f) return false
    dst.reset()
    return pm.getSegment(len * startFrac, len * endFrac, dst, true)
}

private fun isAnimatorReducedMotion(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale <= 0f
    } catch (_: Throwable) {
        false
    }
}

/**
 * Crisp geometric HomEase home emblem rendered directly from the HomEase-Brand-Kit vector paths.
 */
@Composable
fun HomEaseBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    variant: HomEaseMarkVariant = HomEaseMarkVariant.Standard,
    monochromeColor: Color = ConciergePine
) {
    val primaryColor = when (variant) {
        HomEaseMarkVariant.Standard -> ConciergePine
        HomEaseMarkVariant.Reversed -> ConciergePaper
        HomEaseMarkVariant.Monochrome -> monochromeColor
    }
    val accentColor = when (variant) {
        HomEaseMarkVariant.Standard, HomEaseMarkVariant.Reversed -> ConciergePeach
        HomEaseMarkVariant.Monochrome -> monochromeColor
    }

    val matrix = remember { Matrix() }
    val roofScaled = remember { AndroidPath() }
    val baseScaled = remember { AndroidPath() }
    val rightScaled = remember { AndroidPath() }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val vb = HomEaseBrandGeometry.MARK_VIEWBOX_SIZE
        scaleUnitPath(HomEaseBrandGeometry.roofUnitPath, vb, vb, w, h, roofScaled, matrix)
        scaleUnitPath(HomEaseBrandGeometry.baseDoorUnitPath, vb, vb, w, h, baseScaled, matrix)
        scaleUnitPath(HomEaseBrandGeometry.rightWingUnitPath, vb, vb, w, h, rightScaled, matrix)

        drawPath(path = roofScaled.asComposePath(), color = primaryColor)
        drawPath(path = baseScaled.asComposePath(), color = primaryColor)
        drawPath(path = rightScaled.asComposePath(), color = accentColor)
    }
}

/**
 * Custom geometric "HomEase" wordmark path matching HomEase-Brand-Kit/homease-lockup.svg.
 */
@Composable
fun HomEaseWordmark(
    modifier: Modifier = Modifier,
    height: Dp = 20.dp,
    color: Color = ConciergePine
) {
    val width = height * HomEaseBrandGeometry.WORDMARK_ASPECT_RATIO
    val matrix = remember { Matrix() }
    val wordScaled = remember { AndroidPath() }

    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .semantics { contentDescription = "HomEase" }
    ) {
        scaleUnitPath(
            HomEaseBrandGeometry.wordmarkUnitPath,
            HomEaseBrandGeometry.WORDMARK_WIDTH,
            HomEaseBrandGeometry.WORDMARK_HEIGHT,
            this.size.width,
            this.size.height,
            wordScaled,
            matrix
        )
        drawPath(path = wordScaled.asComposePath(), color = color)
    }
}

/**
 * 830ms draw-on brand lockup matching HomEase-Brand-Kit/HomEase-Motion-Preview.html:
 * - 0–450ms: outer home silhouette trace
 * - 160–480ms: interlocking seam paths trace simultaneously
 * - 430–650ms: filled brand symbol resolves
 * - 470–640ms: trace fades cleanly
 * - 590–830ms: custom wordmark fades in with subtle 6dp upward rise
 * Honors system reduced-motion setting; runs one quiet seam highlight sweep if loading persists past 830ms.
 */
@Composable
fun HomEaseLaunchLockup(
    modifier: Modifier = Modifier,
    markSize: Dp = 132.dp,
    isPendingAfterEntry: Boolean = false,
    variant: HomEaseMarkVariant = HomEaseMarkVariant.Standard,
    monochromeColor: Color = ConciergePine,
    onEntryAnimationComplete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val reduceMotion = remember(context) { isAnimatorReducedMotion(context) }

    val primaryColor = when (variant) {
        HomEaseMarkVariant.Standard -> ConciergePine
        HomEaseMarkVariant.Reversed -> ConciergePaper
        HomEaseMarkVariant.Monochrome -> monochromeColor
    }
    val seamHighlightColor = when (variant) {
        HomEaseMarkVariant.Standard -> ConciergePaper.copy(alpha = 0.65f)
        HomEaseMarkVariant.Reversed -> ConciergePeach.copy(alpha = 0.75f)
        HomEaseMarkVariant.Monochrome -> Color.White.copy(alpha = 0.55f)
    }

    val outlineTrim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val seamTrim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val traceOpacity = remember { Animatable(if (reduceMotion) 0f else 1f) }
    val fillOpacity = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val wordOpacity = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val wordOffsetDp = remember { Animatable(if (reduceMotion) 0f else 6f) }
    var sweepActive by remember { mutableStateOf(false) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            outlineTrim.snapTo(1f)
            seamTrim.snapTo(1f)
            traceOpacity.snapTo(0f)
            fillOpacity.snapTo(1f)
            wordOpacity.snapTo(1f)
            wordOffsetDp.snapTo(0f)
            onEntryAnimationComplete?.invoke()
            return@LaunchedEffect
        }

        val outlineEasing = CubicBezierEasing(0.22f, 0.68f, 0.36f, 1.0f)
        val wordEasing = CubicBezierEasing(0.20f, 0.70f, 0.30f, 1.0f)

        coroutineScope {
            // 0–450ms: outer home silhouette trace
            launch {
                outlineTrim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 450, easing = outlineEasing)
                )
            }
            // 160–480ms: interlocking seam paths trace simultaneously
            launch {
                delay(160)
                seamTrim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            }
            // 430–650ms: filled brand symbol resolves
            launch {
                delay(430)
                fillOpacity.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            }
            // 470–640ms: trace fades cleanly as fill resolves
            launch {
                delay(470)
                traceOpacity.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing)
                )
            }
            // 590–830ms: custom wordmark fades in with subtle 6dp rise
            launch {
                delay(590)
                launch {
                    wordOpacity.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 240, easing = wordEasing)
                    )
                }
                launch {
                    wordOffsetDp.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 240, easing = wordEasing)
                    )
                }
            }
        }

        onEntryAnimationComplete?.invoke()
        if (isPendingAfterEntry) {
            sweepActive = true
        }
    }

    LaunchedEffect(isPendingAfterEntry) {
        if (!isPendingAfterEntry) {
            sweepActive = false
        }
    }

    val sweepTransition = rememberInfiniteTransition(label = "seam_sweep")
    val seamSweepPhase by sweepTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "seam_sweep_phase"
    )

    val wordmarkHeight = (markSize.value / 142f * 19.8f).dp
    val spacing = (markSize.value * 0.085f).coerceAtLeast(8f).dp

    val matrix = remember { Matrix() }
    val outlineScaled = remember { AndroidPath() }
    val seamTopScaled = remember { AndroidPath() }
    val seamDoorScaled = remember { AndroidPath() }
    val segmentTmp = remember { AndroidPath() }

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "HomEase"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        Box(
            modifier = Modifier.size(markSize),
            contentAlignment = Alignment.Center
        ) {
            HomEaseBrandMark(
                modifier = Modifier.alpha(fillOpacity.value),
                size = markSize,
                variant = variant,
                monochromeColor = monochromeColor
            )

            if (!reduceMotion && traceOpacity.value > 0.005f) {
                Canvas(
                    modifier = Modifier
                        .size(markSize)
                        .alpha(traceOpacity.value)
                ) {
                    val w = this.size.width
                    val h = this.size.height
                    val vb = HomEaseBrandGeometry.MARK_VIEWBOX_SIZE
                    val strokeWidth = (5.5f / vb) * w
                    val stroke = Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )

                    scaleUnitPath(HomEaseBrandGeometry.outlineTraceUnitPath, vb, vb, w, h, outlineScaled, matrix)
                    if (extractTrimmedSegment(outlineScaled, 0f, outlineTrim.value, segmentTmp)) {
                        drawPath(path = segmentTmp.asComposePath(), color = primaryColor, style = stroke)
                    }

                    scaleUnitPath(HomEaseBrandGeometry.seamTopUnitPath, vb, vb, w, h, seamTopScaled, matrix)
                    if (extractTrimmedSegment(seamTopScaled, 0f, seamTrim.value, segmentTmp)) {
                        drawPath(path = segmentTmp.asComposePath(), color = primaryColor, style = stroke)
                    }

                    scaleUnitPath(HomEaseBrandGeometry.seamDoorUnitPath, vb, vb, w, h, seamDoorScaled, matrix)
                    if (extractTrimmedSegment(seamDoorScaled, 0f, seamTrim.value, segmentTmp)) {
                        drawPath(path = segmentTmp.asComposePath(), color = primaryColor, style = stroke)
                    }
                }
            }

            if (sweepActive && isPendingAfterEntry && !reduceMotion) {
                Canvas(modifier = Modifier.size(markSize)) {
                    val w = this.size.width
                    val h = this.size.height
                    val vb = HomEaseBrandGeometry.MARK_VIEWBOX_SIZE
                    val traceStrokeWidth = (5.5f / vb) * w
                    val stroke = Stroke(
                        width = maxOf(with(density) { 1.6.dp.toPx() }, traceStrokeWidth * 0.55f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val from = seamSweepPhase.coerceIn(0f, 1f)
                    val to = (seamSweepPhase + 0.30f).coerceIn(0f, 1f)
                    if (to > from) {
                        scaleUnitPath(HomEaseBrandGeometry.seamTopUnitPath, vb, vb, w, h, seamTopScaled, matrix)
                        if (extractTrimmedSegment(seamTopScaled, from, to, segmentTmp)) {
                            drawPath(path = segmentTmp.asComposePath(), color = seamHighlightColor, style = stroke)
                        }

                        scaleUnitPath(HomEaseBrandGeometry.seamDoorUnitPath, vb, vb, w, h, seamDoorScaled, matrix)
                        if (extractTrimmedSegment(seamDoorScaled, from, to, segmentTmp)) {
                            drawPath(path = segmentTmp.asComposePath(), color = seamHighlightColor, style = stroke)
                        }
                    }
                }
            }
        }

        HomEaseWordmark(
            modifier = Modifier
                .alpha(wordOpacity.value)
                .offset { IntOffset(x = 0, y = with(density) { wordOffsetDp.value.dp.toPx() }.roundToInt()) },
            height = wordmarkHeight,
            color = primaryColor
        )
    }
}
