package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.data.model.MobileAppTheme

/**
 * HomEase Phase 3 — Restrained Botanical Editorial Design Tokens
 *
 * Product Philosophy: Understand -> Resolve -> Remember
 * - Ground Canvas: Warm Alabaster Off-White (#F5F6F1)
 * - Elevated Linen Surface: (#FFFFFF) & Soft Sage Wash (#EAECE5)
 * - Primary Accent: Deep Forest Green (#183E34) & Canopy Moss (#245447)
 * - Botanical Secondary: Eucalyptus Sage (#5C7C6B), Botanical Tint (#E6EDE9)
 * - Restrained Semantics: Moss Jade (#1D6B52), Cedar Amber (#9E632B), Madder Clay (#B5413C)
 * - Typography Ink: Pine Obsidian (#141E1A), Slate Moss (#4A5952), Muted Lichen (#738079)
 */

// Botanical Editorial Canonical Palette
val ForestPrimary = Color(0xFF183E34)
val ForestPrimaryDark = Color(0xFF102B24)
val ForestPrimaryLight = Color(0xFF285C4E)
val ForestContainer = Color(0xFFE5ECE8)

val SageSecondary = Color(0xFF5C7C6B)
val SageSecondaryDark = Color(0xFF425C4E)
val SageSecondaryLight = Color(0xFF7B9B8A)
val SageContainer = Color(0xFFEBF0EC)

val OatGround = Color(0xFFF5F6F1)
val LinenWhite = Color(0xFFFFFFFF)
val SageTintSurface = Color(0xFFECEEE7)
val HairlineStone = Color(0xFFDDE2D8)

val PineInk = Color(0xFF141E1A)
val SlateMoss = Color(0xFF4A5952)
val MutedLichen = Color(0xFF738079)
val SubtleStone = Color(0xFFC8CFC5)

// Restrained Semantic Accents
val MossJade = Color(0xFF1D6B52)
val MossJadeContainer = Color(0xFFE4F2EC)
val CedarAmber = Color(0xFF9E632B)
val CedarAmberContainer = Color(0xFFFBF3EA)
val MadderClay = Color(0xFFB5413C)
val MadderClayContainer = Color(0xFFFDF0EF)

// Unified Legacy Token Mappings (keeps every screen coherent without rainbow clashes)
val AppleIrisPrimary = ForestPrimary
val AppleIrisPrimaryDark = ForestPrimaryDark
val AppleIrisPrimaryLight = ForestPrimaryLight
val AppleIrisContainer = ForestContainer

val AppleWarmChampagne = ForestPrimary
val AppleWarmChampagneDark = ForestPrimaryDark
val AppleWarmChampagneLight = ForestPrimaryLight
val AppleWarmChampagneContainer = ForestContainer

val AppleSystemEmerald = MossJade
val AppleSystemEmeraldDark = ForestPrimaryDark
val AppleSystemEmeraldLight = SageSecondary
val AppleSystemEmeraldContainer = MossJadeContainer

val AppleSystemGreen = MossJade
val AppleSystemGreenContainer = MossJadeContainer

val AppleSystemYellow = CedarAmber
val AppleSystemYellowContainer = CedarAmberContainer

val AppleSystemRed = MadderClay
val AppleSystemRedContainer = MadderClayContainer

val AppleSystemIndigo = ForestPrimary
val AppleSystemIndigoContainer = ForestContainer

val AppleSystemTeal = SageSecondary
val AppleSystemTealContainer = SageContainer

val AppleSystemPurple = ForestPrimary
val AppleSystemPink = MadderClay

val AppleSystemBlue = ForestPrimary
val AppleSystemBlueDark = ForestPrimaryDark
val AppleSystemBlueLight = ForestPrimaryLight
val AppleSystemBlueContainer = ForestContainer

val AppleSystemOrange = CedarAmber
val AppleSystemOrangeDark = Color(0xFF7D4D20)
val AppleSystemOrangeLight = Color(0xFFB87C44)
val AppleSystemOrangeContainer = CedarAmberContainer

val AppleGroupedBackground = OatGround
val AppleSecondaryGroupedBackground = LinenWhite
val AppleTertiaryGroupedBackground = SageTintSurface

val AppleLabelPrimary = PineInk
val AppleLabelSecondary = SlateMoss
val AppleLabelTertiary = MutedLichen
val AppleLabelQuaternary = SubtleStone

val AppleSeparator = Color(0x1A141E1A)
val AppleOpaqueSeparator = HairlineStone
val AppleHairlineBorder = Color(0x12141E1A)

val CoralPrimary = ForestPrimary
val CoralPrimaryDark = ForestPrimaryDark
val CoralPrimaryLight = ForestPrimaryLight
val CoralPrimaryContainer = ForestContainer

val TealAccent = SageSecondary
val TealAccentDark = SageSecondaryDark
val TealAccentLight = SageSecondaryLight
val TealAccentContainer = SageContainer

val BackgroundCream = OatGround
val SurfaceCream = LinenWhite
val SurfaceVariantCream = SageTintSurface

val TextWarmDark = PineInk
val TextWarmMuted = SlateMoss
val TextWarmSubtle = MutedLichen

val WarmBorder = HairlineStone
val WarmBorderFocused = ForestPrimary

val StatusGreen = MossJade
val StatusGreenContainer = MossJadeContainer
val StatusYellow = CedarAmber
val StatusYellowContainer = CedarAmberContainer
val StatusRed = MadderClay
val StatusRedContainer = MadderClayContainer

val EmeraldGreen = MossJade

/**
 * Dynamic runtime theme holder — defaults to Botanical Editorial (#183E34 / #F5F6F1).
 */
object DynamicThemeHolder {
    var currentTheme by mutableStateOf(MobileAppTheme.DEFAULT_FALLBACK_THEME)
        private set

    var primary by mutableStateOf(ForestPrimary)
    var primaryDark by mutableStateOf(ForestPrimaryDark)
    var primaryLight by mutableStateOf(ForestPrimaryLight)
    var primaryContainer by mutableStateOf(ForestContainer)

    var accent by mutableStateOf(SageSecondary)
    var accentDark by mutableStateOf(SageSecondaryDark)
    var accentLight by mutableStateOf(SageSecondaryLight)
    var accentContainer by mutableStateOf(SageContainer)

    var background by mutableStateOf(OatGround)
    var surface by mutableStateOf(LinenWhite)
    var surfaceVariant by mutableStateOf(SageTintSurface)

    var text by mutableStateOf(PineInk)
    var textMuted by mutableStateOf(SlateMoss)
    var textSubtle by mutableStateOf(MutedLichen)

    var border by mutableStateOf(HairlineStone)
    var borderFocused by mutableStateOf(ForestPrimary)

    fun updateFromTheme(theme: MobileAppTheme) {
        // Phase 3 editorial palette governs unless an explicit non-legacy editorial override is supplied
        val useIncoming = theme.name.contains("Botanical", ignoreCase = true)
        currentTheme = if (useIncoming) theme else MobileAppTheme.DEFAULT_FALLBACK_THEME
        val p = if (useIncoming) parseColorSafe(theme.primaryColor, ForestPrimary) else ForestPrimary
        val a = if (useIncoming) parseColorSafe(theme.accentColor, SageSecondary) else SageSecondary
        val bg = if (useIncoming) parseColorSafe(theme.backgroundColor, OatGround) else OatGround
        val t = if (useIncoming) parseColorSafe(theme.textColor, PineInk) else PineInk

        primary = p
        primaryDark = darken(p, 0.22f)
        primaryLight = lighten(p, 0.16f)
        primaryContainer = ForestContainer

        accent = a
        accentDark = darken(a, 0.20f)
        accentLight = lighten(a, 0.16f)
        accentContainer = SageContainer

        background = bg
        surface = LinenWhite
        surfaceVariant = SageTintSurface

        text = t
        textMuted = SlateMoss
        textSubtle = MutedLichen

        border = HairlineStone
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

// Semantic dynamic tokens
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
