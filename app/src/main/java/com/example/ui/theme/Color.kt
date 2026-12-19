package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.data.model.MobileAppTheme

/**
 * HomEase Unified Glassy UI Palette.
 *
 * Grounded, restrained color architecture with zero rainbow/indigo-purple slop:
 * - Primary Brand Action: Cobalt Azure (#0067D9) — crisp contrast on translucent glass
 * - Craftsman Warm Accent: Terracotta Vermilion (#E05324) — warm, localized physical craft accent
 * - Functional Semantics: Jade Emerald (#14A874), Warm Amber (#D9820B), Rose Crimson (#DC2645)
 * - Neutrals: Deep Ink Slate (#0F172A), Slate Muted (#475569), Cool Pearl Ground (#F2F5FA)
 */

// Primary Brand - Cobalt Azure (unified across Glassy UI & Material roles)
val AppleIrisPrimary = Color(0xFF0067D9)
val AppleIrisPrimaryDark = Color(0xFF004FA8)
val AppleIrisPrimaryLight = Color(0xFF2B84EB)
val AppleIrisContainer = Color(0xFFEAF3FD)

// Craftsman Warm Accent - Terracotta Vermilion
val AppleWarmChampagne = Color(0xFFE05324)
val AppleWarmChampagneDark = Color(0xFFB83E16)
val AppleWarmChampagneLight = Color(0xFFF27348)
val AppleWarmChampagneContainer = Color(0xFFFDF0EB)

// Functional Semantic Colors
val AppleSystemEmerald = Color(0xFF14A874)
val AppleSystemEmeraldDark = Color(0xFF0E8058)
val AppleSystemEmeraldLight = Color(0xFF33D69F)
val AppleSystemEmeraldContainer = Color(0xFFE8FAF2)

val AppleSystemGreen = AppleSystemEmerald
val AppleSystemGreenContainer = AppleSystemEmeraldContainer

val AppleSystemYellow = Color(0xFFD9820B)
val AppleSystemYellowContainer = Color(0xFFFEF6E7)

val AppleSystemRed = Color(0xFFDC2645)
val AppleSystemRedContainer = Color(0xFFFDECEF)

val AppleSystemIndigo = Color(0xFF0067D9)
val AppleSystemIndigoContainer = Color(0xFFEAF3FD)

val AppleSystemTeal = Color(0xFF0F766E)
val AppleSystemTealContainer = Color(0xFFE6F6F4)

val AppleSystemPurple = Color(0xFF5B4BDB)
val AppleSystemPink = Color(0xFFDC2645)

// Unified aliases so all existing references cleanly inherit the cohesive HomEase palette
val AppleSystemBlue = AppleIrisPrimary
val AppleSystemBlueDark = AppleIrisPrimaryDark
val AppleSystemBlueLight = AppleIrisPrimaryLight
val AppleSystemBlueContainer = AppleIrisContainer

val AppleSystemOrange = AppleWarmChampagne
val AppleSystemOrangeDark = AppleWarmChampagneDark
val AppleSystemOrangeLight = AppleWarmChampagneLight
val AppleSystemOrangeContainer = AppleWarmChampagneContainer

// Neutrals & Grouped Surfaces
val AppleGroupedBackground = Color(0xFFF2F5FA)
val AppleSecondaryGroupedBackground = Color(0xFFFFFFFF)
val AppleTertiaryGroupedBackground = Color(0xFFF8FAFC)

val AppleLabelPrimary = Color(0xFF0F172A)
val AppleLabelSecondary = Color(0xFF475569)
val AppleLabelTertiary = Color(0xFF64748B)
val AppleLabelQuaternary = Color(0xFFCBD5E1)

val AppleSeparator = Color(0x1F1E293B)
val AppleOpaqueSeparator = Color(0xFFE2E8F0)
val AppleHairlineBorder = Color(0x0F000000)

// HomEase Brand Colors
val CoralPrimary = AppleIrisPrimary
val CoralPrimaryDark = AppleIrisPrimaryDark
val CoralPrimaryLight = AppleIrisPrimaryLight
val CoralPrimaryContainer = AppleIrisContainer

val TealAccent = AppleWarmChampagne
val TealAccentDark = AppleWarmChampagneDark
val TealAccentLight = AppleWarmChampagneLight
val TealAccentContainer = AppleWarmChampagneContainer

val BackgroundCream = AppleGroupedBackground
val SurfaceCream = AppleSecondaryGroupedBackground
val SurfaceVariantCream = AppleTertiaryGroupedBackground

val TextWarmDark = AppleLabelPrimary
val TextWarmMuted = AppleLabelSecondary
val TextWarmSubtle = AppleLabelTertiary

val WarmBorder = AppleOpaqueSeparator
val WarmBorderFocused = AppleIrisPrimary

// Status indicators
val StatusGreen = AppleSystemEmerald
val StatusGreenContainer = AppleSystemEmeraldContainer
val StatusYellow = AppleSystemYellow
val StatusYellowContainer = AppleSystemYellowContainer
val StatusRed = AppleSystemRed
val StatusRedContainer = AppleSystemRedContainer

val EmeraldGreen = AppleSystemEmerald

/**
 * Dynamic runtime theme state holder.
 */
object DynamicThemeHolder {
    var currentTheme by mutableStateOf(MobileAppTheme.DEFAULT_FALLBACK_THEME)
        private set

    var primary by mutableStateOf(CoralPrimary)
    var primaryDark by mutableStateOf(CoralPrimaryDark)
    var primaryLight by mutableStateOf(CoralPrimaryLight)
    var primaryContainer by mutableStateOf(CoralPrimaryContainer)

    var accent by mutableStateOf(TealAccent)
    var accentDark by mutableStateOf(TealAccentDark)
    var accentLight by mutableStateOf(TealAccentLight)
    var accentContainer by mutableStateOf(TealAccentContainer)

    var background by mutableStateOf(BackgroundCream)
    var surface by mutableStateOf(SurfaceCream)
    var surfaceVariant by mutableStateOf(SurfaceVariantCream)

    var text by mutableStateOf(TextWarmDark)
    var textMuted by mutableStateOf(TextWarmMuted)
    var textSubtle by mutableStateOf(TextWarmSubtle)

    var border by mutableStateOf(WarmBorder)
    var borderFocused by mutableStateOf(WarmBorderFocused)

    fun updateFromTheme(theme: MobileAppTheme) {
        currentTheme = theme
        val p = parseColorSafe(theme.primaryColor, CoralPrimary)
        val a = parseColorSafe(theme.accentColor, TealAccent)
        val bg = parseColorSafe(theme.backgroundColor, BackgroundCream)
        val t = parseColorSafe(theme.textColor, TextWarmDark)

        primary = p
        primaryDark = darken(p, 0.18f)
        primaryLight = lighten(p, 0.18f)
        primaryContainer = p.copy(alpha = 0.12f)

        accent = a
        accentDark = darken(a, 0.18f)
        accentLight = lighten(a, 0.18f)
        accentContainer = a.copy(alpha = 0.12f)

        background = bg
        surface = Color.White
        surfaceVariant = if (bg == Color.White) Color(0xFFF8FAFC) else bg.copy(alpha = 0.85f)

        text = t
        textMuted = t.copy(alpha = 0.65f)
        textSubtle = t.copy(alpha = 0.45f)

        border = t.copy(alpha = 0.14f)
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
