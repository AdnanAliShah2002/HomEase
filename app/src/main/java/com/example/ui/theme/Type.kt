package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.localization.AppLanguage

/**
 * HomEase Phase 4 Concierge Typography
 * - Newsreader Medium (he_display_500) for expressive headlines & major monetary figures
 * - Manrope Medium/SemiBold/Bold/ExtraBold (he_ui_*) for interface controls & tabular numerals
 * - Noto Sans Arabic Medium/Bold (he_urdu_*) for Urdu RTL interfaces
 */

val HomEaseDisplayFont = FontFamily(
    Font(R.font.he_display_500, FontWeight.Medium)
)

val HomEaseUiFont = FontFamily(
    Font(R.font.he_ui_500, FontWeight.Medium),
    Font(R.font.he_ui_600, FontWeight.SemiBold),
    Font(R.font.he_ui_700, FontWeight.Bold),
    Font(R.font.he_ui_800, FontWeight.ExtraBold)
)

val HomEaseUrduFont = FontFamily(
    Font(R.font.he_urdu_500, FontWeight.Medium),
    Font(R.font.he_urdu_700, FontWeight.Bold)
)

fun homEaseFontFor(language: AppLanguage, display: Boolean = false): FontFamily {
    return when {
        language == AppLanguage.URDU -> HomEaseUrduFont
        display -> HomEaseDisplayFont
        else -> HomEaseUiFont
    }
}

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = HomEaseDisplayFont,
        fontWeight = FontWeight.Medium,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.1).sp
    ),
    displayMedium = TextStyle(
        fontFamily = HomEaseDisplayFont,
        fontWeight = FontWeight.Medium,
        fontSize = 30.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.7).sp
    ),
    displaySmall = TextStyle(
        fontFamily = HomEaseDisplayFont,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = HomEaseUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)
