package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.localization.AppLanguage
import com.example.ui.components.HomEaseLaunchLockup
import com.example.ui.components.HomEaseMarkVariant
import com.example.ui.theme.ConciergePaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Editorial Warm Ivory launch screen matching the static windowBackground (#FAF9F5)
 * and playing the exact 830ms HomEase Brand Kit draw-on lockup before transitioning.
 */
@Composable
fun SplashScreen(
    @Suppress("UNUSED_PARAMETER") language: AppLanguage,
    onTimeout: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var hasDispatchedTransition by remember { mutableStateOf(false) }
    var isStartupPending by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ConciergePaper)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        HomEaseLaunchLockup(
            markSize = 132.dp,
            isPendingAfterEntry = isStartupPending,
            variant = HomEaseMarkVariant.Standard,
            onEntryAnimationComplete = {
                if (!hasDispatchedTransition) {
                    hasDispatchedTransition = true
                    scope.launch {
                        // Brief 90ms settle on the completed wordmark, then hand off immediately
                        delay(90)
                        isStartupPending = true
                        onTimeout()
                    }
                }
            }
        )
    }
}
