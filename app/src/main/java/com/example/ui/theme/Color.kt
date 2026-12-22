package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.data.model.MobileAppTheme

/**
 * HomEase Phase 4 — Warm Ivory Concierge Design System Tokens
 *
 * Visual Identity:
 * - Warm Ivory Paper (#FAF9F5), Elevated Linen Card (#FFFEFA), Quiet Warm Tint (#EFEEE7)
 * - Evergreen Primary (#153C30)
 * - Apricot Accent (#FF9368), Soft Apricot Pill (#FFE6DA), Warm Clay Label (#A34421)
 * - Deep Ink (#192A24), Quiet Ink (#58635E), Hairline Rule (#DFDFD7)
 */

// Canonical Concierge Palette
val ConciergePaper = Color(0xFFFAF9F5)
val ConciergeCard = Color(0xFFFFFEFA)
val ConciergeTint = Color(0xFFEFEEE7)
val ConciergeHairline = Color(0xFFDFDFD7)

val ConciergePine = Color(0xFF153C30)
val ConciergePineDark = Color(0xFF0E2921)
val ConciergePineLight = Color(0xFF1F5444)
val ConciergePineSoft = Color(0xFFE6EFEA)

val ConciergePeach = Color(0xFFFF9368)
val ConciergePeachDisabled = Color(0xFFFFD6BE)
val ConciergePeachSoft = Color(0xFFFFE7DB)
val ConciergePeachText = Color(0xFFA34421)

val ConciergeInk = Color(0xFF192A24)
val ConciergeQuiet = Color(0xFF58635E)
val ConciergeSubtle = Color(0xFF7B8580)
val ConciergeStone = Color(0xFFC8CCC4)

// Semantic Accents mapped to Concierge palette
val ForestPrimary = ConciergePine
val ForestPrimaryDark = ConciergePineDark
val ForestPrimaryLight = ConciergePineLight
val ForestContainer = ConciergePineSoft

val SageSecondary = ConciergeQuiet
val SageSecondaryDark = ConciergeInk
val SageSecondaryLight = Color(0xFF6F7E77)
val SageContainer = ConciergeTint

val OatGround = ConciergePaper
val LinenWhite = ConciergeCard
val SageTintSurface = ConciergeTint
val HairlineStone = ConciergeHairline

val PineInk = ConciergeInk
val SlateMoss = ConciergeQuiet
val MutedLichen = ConciergeSubtle
val SubtleStone = ConciergeStone

val MossJade = Color(0xFF1B664E)
val MossJadeContainer = Color(0xFFE5F0EB)
val ConciergeEmerald = Color(0xFF10B981)
val ConciergeEmeraldBright = Color(0xFF34D399)
val ConciergeEmeraldDeep = Color(0xFF047857)
val ConciergeEmeraldSoft = Color(0xFFD1FAE5)
val CedarAmber = ConciergePeachText
val CedarAmberContainer = Color(0xFFFFF1EA)
val MadderClay = Color(0xFF9E3628)
val MadderClayContainer = Color(0xFFFDF0ED)

// Compatibility Mappings (ensures existing screens inherit the cohesive Concierge palette)
val AppleIrisPrimary = ConciergePine
val AppleIrisPrimaryDark = ConciergePineDark
val AppleIrisPrimaryLight = ConciergePineLight
val AppleIrisContainer = ConciergePineSoft

val AppleWarmChampagne = ConciergePine
val AppleWarmChampagneDark = ConciergePineDark
val AppleWarmChampagneLight = ConciergePineLight
val AppleWarmChampagneContainer = ConciergePineSoft

val AppleSystemEmerald = MossJade
val AppleSystemEmeraldDark = ConciergePineDark
val AppleSystemEmeraldLight = ConciergeQuiet
val AppleSystemEmeraldContainer = MossJadeContainer

val AppleSystemGreen = MossJade
val AppleSystemGreenContainer = MossJadeContainer

val AppleSystemYellow = ConciergePeachText
val AppleSystemYellowContainer = CedarAmberContainer

val AppleSystemRed = MadderClay
val AppleSystemRedContainer = MadderClayContainer

val AppleSystemIndigo = ConciergePine
val AppleSystemIndigoContainer = ConciergePineSoft

val AppleSystemTeal = ConciergePineLight
val AppleSystemTealContainer = ConciergeTint

val AppleSystemPurple = ConciergePine
val AppleSystemPink = MadderClay

val AppleSystemBlue = ConciergePine
val AppleSystemBlueDark = ConciergePineDark
val AppleSystemBlueLight = ConciergePineLight
val AppleSystemBlueContainer = ConciergePineSoft

val AppleSystemOrange = ConciergePeach
val AppleSystemOrangeDark = ConciergePeachText
val AppleSystemOrangeLight = Color(0xFFFFB293)
val AppleSystemOrangeContainer = ConciergePeachSoft

val AppleGroupedBackground = ConciergePaper
val AppleSecondaryGroupedBackground = ConciergeCard
val AppleTertiaryGroupedBackground = ConciergeTint

val AppleLabelPrimary = ConciergeInk
val AppleLabelSecondary = ConciergeQuiet
val AppleLabelTertiary = ConciergeSubtle
val AppleLabelQuaternary = ConciergeStone

val AppleSeparator = Color(0x1A192A24)
val AppleOpaqueSeparator = ConciergeHairline
val AppleHairlineBorder = Color(0x14192A24)

val CoralPrimary = ConciergePeach
val CoralPrimaryDark = ConciergePeachText
val CoralPrimaryLight = Color(0xFFFFB293)
val CoralPrimaryContainer = ConciergePeachSoft

val TealAccent = ConciergePine
val TealAccentDark = ConciergePineDark
val TealAccentLight = ConciergePineLight
val TealAccentContainer = ConciergePineSoft

val BackgroundCream = ConciergePaper
val SurfaceCream = ConciergeCard
val SurfaceVariantCream = ConciergeTint

val TextWarmDark = ConciergeInk
val TextWarmMuted = ConciergeQuiet
val TextWarmSubtle = ConciergeSubtle

val WarmBorder = ConciergeHairline
val WarmBorderFocused = ConciergePine

val StatusGreen = MossJade
val StatusGreenContainer = MossJadeContainer
val StatusYellow = ConciergePeachText
val StatusYellowContainer = CedarAmberContainer
val StatusRed = MadderClay
val StatusRedContainer = MadderClayContainer

val EmeraldGreen = MossJade

object DynamicThemeHolder {
    var currentTheme by mutableStateOf(MobileAppTheme.DEFAULT_FALLBACK_THEME)
        private set

    var primary by mutableStateOf(ConciergePine)
    var primaryDark by mutableStateOf(ConciergePineDark)
    var primaryLight by mutableStateOf(ConciergePineLight)
    var primaryContainer by mutableStateOf(ConciergePineSoft)

    var accent by mutableStateOf(ConciergePeach)
    var accentDark by mutableStateOf(ConciergePeachText)
    var accentLight by mutableStateOf(Color(0xFFFFB293))
    var accentContainer by mutableStateOf(ConciergePeachSoft)

    var background by mutableStateOf(ConciergePaper)
    var surface by mutableStateOf(ConciergeCard)
    var surfaceVariant by mutableStateOf(ConciergeTint)

    var text by mutableStateOf(ConciergeInk)
    var textMuted by mutableStateOf(ConciergeQuiet)
    var textSubtle by mutableStateOf(ConciergeSubtle)

    var border by mutableStateOf(ConciergeHairline)
    var borderFocused by mutableStateOf(ConciergePine)

    fun updateFromTheme(theme: MobileAppTheme) {
        val useIncoming = theme.name.contains("Concierge", ignoreCase = true)
        currentTheme = if (useIncoming) theme else MobileAppTheme.DEFAULT_FALLBACK_THEME
        val p = if (useIncoming) parseColorSafe(theme.primaryColor, ConciergePine) else ConciergePine
        val a = if (useIncoming) parseColorSafe(theme.accentColor, ConciergePeach) else ConciergePeach
        val bg = if (useIncoming) parseColorSafe(theme.backgroundColor, ConciergePaper) else ConciergePaper
        val t = if (useIncoming) parseColorSafe(theme.textColor, ConciergeInk) else ConciergeInk

        primary = p
        primaryDark = darken(p, 0.22f)
        primaryLight = lighten(p, 0.16f)
        primaryContainer = ConciergePineSoft

        accent = a
        accentDark = ConciergePeachText
        accentLight = lighten(a, 0.18f)
        accentContainer = ConciergePeachSoft

        background = bg
        surface = ConciergeCard
        surfaceVariant = ConciergeTint

        text = t
        textMuted = ConciergeQuiet
        textSubtle = ConciergeSubtle

        border = ConciergeHairline
        borderFocused = p
    }
}

fun parseColorSafe(colorString: String?, fallback: Color): Color {
    if (colorString.isNullOrBlank()) return fallback
    return try {
        val clean = colorString.trim()
        val formatted = if (clean.startsWith("#")) clean else "#$clean"
        Color(android.graphics.Color.parseColor(formatted))
    } catch (_: Exception) {
        fallback
    }
}

fun darken(color: Color, factor: Float = 0.2f): Color {
    val r = (color.red * (1f - factor)).coerceIn(0f, 1f)
    val g = (color.green * (1f - factor)).coerceIn(0f, 1f)
    val b = (color.blue * (1f - factor)).coerceIn(0f, 1f)
    return Color(r, g, b, color.alpha)
}

fun lighten(color: Color, factor: Float = 0.2f): Color {
    val r = (color.red + (1f - color.red) * factor).coerceIn(0f, 1f)
    val g = (color.green + (1f - color.green) * factor).coerceIn(0f, 1f)
    val b = (color.blue + (1f - color.blue) * factor).coerceIn(0f, 1f)
    return Color(r, g, b, color.alpha)
}

val DeepIndigo: Color get() = DynamicThemeHolder.primary
val DeepIndigoDark: Color get() = DynamicThemeHolder.primaryDark
val DeepIndigoLight: Color get() = DynamicThemeHolder.primaryLight
val DeepIndigoContainer: Color get() = DynamicThemeHolder.primaryContainer

val SoftOrange: Color get() = DynamicThemeHolder.accent
val SoftOrangeDark: Color get() = DynamicThemeHolder.accentDark
val SoftOrangeLight: Color get() = DynamicThemeHolder.accentLight
val SoftOrangeContainer: Color get() = DynamicThemeHolder.accentContainer

val BackgroundLight: Color get() = DynamicThemeHolder.background
val SurfaceLight: Color get() = DynamicThemeHolder.surface
val SurfaceVariantLight: Color get() = DynamicThemeHolder.surfaceVariant

val TextSlate: Color get() = DynamicThemeHolder.text
val TextSlateMuted: Color get() = DynamicThemeHolder.textMuted
val TextSlateSubtle: Color get() = DynamicThemeHolder.textSubtle

val BorderStroke: Color get() = DynamicThemeHolder.border
val BorderStrokeFocused: Color get() = DynamicThemeHolder.borderFocused
