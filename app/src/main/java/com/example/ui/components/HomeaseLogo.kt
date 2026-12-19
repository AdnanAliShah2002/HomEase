package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePeach
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.HomEaseUiFont

/**
 * Architectural HomEase emblem matching the outline roof-and-arch mark
 * in the Concierge design boards.
 */
@Composable
fun HomeaseLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    primaryColor: Color = ConciergePine,
    accentColor: Color = ConciergePeach,
    doorColor: Color = Color.White
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = (w * 0.085f).coerceAtLeast(2f)

        val housePath = Path().apply {
            moveTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.43f)
            lineTo(w * 0.86f, h * 0.84f)
            lineTo(w * 0.14f, h * 0.84f)
            lineTo(w * 0.14f, h * 0.43f)
            close()
        }
        drawPath(
            path = housePath,
            color = primaryColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val doorPath = Path().apply {
            moveTo(w * 0.39f, h * 0.84f)
            lineTo(w * 0.39f, h * 0.55f)
            lineTo(w * 0.61f, h * 0.55f)
            lineTo(w * 0.61f, h * 0.84f)
        }
        drawPath(
            path = doorPath,
            color = primaryColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        drawCircle(
            color = accentColor,
            radius = w * 0.055f,
            center = Offset(w * 0.50f, h * 0.34f)
        )
    }
}

@Composable
fun HomeaseHeaderLogo(
    modifier: Modifier = Modifier,
    markSize: Dp = 28.dp
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeaseLogoMark(
            size = markSize,
            primaryColor = ConciergePine,
            accentColor = ConciergePeach
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "HomEase",
            fontFamily = HomEaseUiFont,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = ConciergeInk,
            letterSpacing = (-0.5).sp
        )
    }
}

@Composable
fun HomeaseSplashBranding(
    tagline: String = "What needs fixing?",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ConciergePine),
            contentAlignment = Alignment.Center
        ) {
            HomeaseLogoMark(
                size = 54.dp,
                primaryColor = Color.White,
                accentColor = ConciergePeach
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "HomEase",
            fontFamily = HomEaseUiFont,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            color = ConciergeInk,
            letterSpacing = (-0.8).sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tagline,
            fontFamily = HomEaseDisplayFont,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = ConciergeQuiet
        )
    }
}
