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
 * HomEase Phase 4 Warm Ivory Concierge Theme
 */
@Composable
fun HomEaseDynamicTheme(
    activeTheme: MobileAppTheme,
    content: @Composable () -> Unit
) {
    DynamicThemeHolder.updateFromTheme(activeTheme)

    val colorScheme = lightColorScheme(
        primary = ConciergePine,
        onPrimary = Color.White,
        primaryContainer = ConciergePineSoft,
        onPrimaryContainer = ConciergePine,

        secondary = ConciergePeach,
        onSecondary = ConciergePine,
        secondaryContainer = ConciergePeachSoft,
        onSecondaryContainer = ConciergeInk,

        background = ConciergePaper,
        onBackground = ConciergeInk,

        surface = ConciergeCard,
        onSurface = ConciergeInk,
        surfaceVariant = ConciergeTint,
        onSurfaceVariant = ConciergeQuiet,

        error = MadderClay,
        onError = Color.White,
        errorContainer = MadderClayContainer,
        onErrorContainer = MadderClay,

        outline = ConciergeHairline,
        outlineVariant = Color(0xFFE7E6DF)
    )

    val conciergeShapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(24.dp)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = conciergeShapes,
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
