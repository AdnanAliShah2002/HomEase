package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.MobileAppTheme

/**
 * Restrained Botanical Editorial theme wrapper for HomEase.
 */
@Composable
fun HomEaseDynamicTheme(
    activeTheme: MobileAppTheme,
    content: @Composable () -> Unit
) {
    DynamicThemeHolder.updateFromTheme(activeTheme)

    val colorScheme = lightColorScheme(
        primary = DynamicThemeHolder.primary,
        onPrimary = Color.White,
        primaryContainer = DynamicThemeHolder.primaryContainer,
        onPrimaryContainer = DynamicThemeHolder.primary,

        secondary = DynamicThemeHolder.accent,
        onSecondary = Color.White,
        secondaryContainer = DynamicThemeHolder.accentContainer,
        onSecondaryContainer = DynamicThemeHolder.primary,

        background = DynamicThemeHolder.background,
        onBackground = DynamicThemeHolder.text,

        surface = LinenWhite,
        onSurface = DynamicThemeHolder.text,
        surfaceVariant = SageTintSurface,
        onSurfaceVariant = SlateMoss,

        error = MadderClay,
        onError = Color.White,
        errorContainer = MadderClayContainer,
        onErrorContainer = MadderClay,

        outline = HairlineStone,
        outlineVariant = Color(0xFFE9EDE5)
    )

    val editorialShapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(24.dp)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = editorialShapes,
        content = content
    )
}

@Composable
fun HomEaseTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    HomEaseDynamicTheme(
        activeTheme = DynamicThemeHolder.currentTheme,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    HomEaseTheme(darkTheme = darkTheme, content = content)
}
