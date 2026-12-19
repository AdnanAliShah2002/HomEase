package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.PineInk
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SlateMoss

@Composable
fun HomeaseLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    primaryColor: Color = ForestPrimary,
    accentColor: Color = SageSecondary,
    doorColor: Color = Color.White
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.18f)
            lineTo(w * 0.88f, h * 0.44f)
            lineTo(w * 0.80f, h * 0.50f)
            lineTo(w * 0.76f, h * 0.48f)
            lineTo(w * 0.76f, h * 0.88f)
            lineTo(w * 0.24f, h * 0.88f)
            lineTo(w * 0.24f, h * 0.48f)
            lineTo(w * 0.20f, h * 0.50f)
            lineTo(w * 0.12f, h * 0.44f)
            close()
        }
        drawPath(path = path, color = primaryColor, style = Fill)

        val doorWidth = w * 0.20f
        val doorHeight = h * 0.28f
        val doorLeft = (w - doorWidth) / 2f
        val doorTop = h * 0.88f - doorHeight
        drawRoundRect(
            color = doorColor,
            topLeft = Offset(doorLeft, doorTop),
            size = Size(doorWidth, doorHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f, w * 0.08f)
        )

        val pinDotRadius = w * 0.085f
        val pinDotCenter = Offset(w * 0.5f, h * 0.16f)
        drawCircle(color = accentColor, radius = pinDotRadius, center = pinDotCenter)
        drawCircle(color = Color.White, radius = pinDotRadius * 0.42f, center = pinDotCenter)
    }
}

@Composable
fun HomeaseHeaderLogo(
    modifier: Modifier = Modifier,
    markSize: Dp = 32.dp
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(markSize)
                .clip(RoundedCornerShape(10.dp))
                .background(ForestPrimary)
                .border(0.75.dp, HairlineStone, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            HomeaseLogoMark(
                size = markSize * 0.72f,
                primaryColor = Color.White,
                accentColor = SageSecondary,
                doorColor = ForestPrimary
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Hom",
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = PineInk,
                letterSpacing = (-0.5).sp,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                text = "Ease",
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = ForestPrimary,
                letterSpacing = (-0.5).sp,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

@Composable
fun HomeaseSplashBranding(
    modifier: Modifier = Modifier,
    tagline: String = "Understand. Resolve. Remember."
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
                .background(ForestPrimary),
            contentAlignment = Alignment.Center
        ) {
            HomeaseLogoMark(
                size = 66.dp,
                primaryColor = Color.White,
                accentColor = SageSecondary,
                doorColor = ForestPrimary
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Hom",
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                color = PineInk,
                letterSpacing = (-0.7).sp,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                text = "Ease",
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                color = ForestPrimary,
                letterSpacing = (-0.7).sp,
                fontFamily = FontFamily.SansSerif
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tagline,
            style = MaterialTheme.typography.bodyMedium,
            color = SlateMoss,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
