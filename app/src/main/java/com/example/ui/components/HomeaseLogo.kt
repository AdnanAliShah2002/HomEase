package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePeach
import com.example.ui.theme.ConciergePine

/**
 * Geometric HomEase brand symbol delegating directly to the HomEase Brand Kit.
 */
@Composable
fun HomeaseLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    primaryColor: Color = ConciergePine,
    accentColor: Color = ConciergePeach,
    @Suppress("UNUSED_PARAMETER") doorColor: Color = Color.White
) {
    val isLightPrimary = primaryColor == Color.White || primaryColor == ConciergePaper
    val variant = when {
        primaryColor == accentColor -> HomEaseMarkVariant.Monochrome
        isLightPrimary -> HomEaseMarkVariant.Reversed
        else -> HomEaseMarkVariant.Standard
    }
    HomEaseBrandMark(
        modifier = modifier,
        size = size,
        variant = variant,
        monochromeColor = primaryColor
    )
}

@Composable
fun HomeaseHeaderLogo(
    modifier: Modifier = Modifier,
    markSize: Dp = 28.dp,
    variant: HomEaseMarkVariant = HomEaseMarkVariant.Standard
) {
    val wordmarkColor = when (variant) {
        HomEaseMarkVariant.Standard, HomEaseMarkVariant.Monochrome -> ConciergePine
        HomEaseMarkVariant.Reversed -> ConciergePaper
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomEaseBrandMark(
            size = markSize,
            variant = variant
        )
        Spacer(modifier = Modifier.width(8.dp))
        HomEaseWordmark(
            height = (markSize.value * 0.64f).coerceAtLeast(13f).dp,
            color = wordmarkColor
        )
    }
}

@Composable
fun HomeaseSplashBranding(
    @Suppress("UNUSED_PARAMETER") tagline: String = "What needs fixing?",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        HomEaseLaunchLockup(
            markSize = 132.dp,
            isPendingAfterEntry = false,
            variant = HomEaseMarkVariant.Standard
        )
    }
}
