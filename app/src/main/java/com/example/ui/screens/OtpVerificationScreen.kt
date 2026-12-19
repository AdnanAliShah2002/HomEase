package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.ui.components.HomeaseLogoMark
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.theme.AppleGlassSpecularBorder
import com.example.ui.theme.AppleIrisContainer
import com.example.ui.theme.AppleIrisPrimary
import com.example.ui.theme.AppleLabelPrimary
import com.example.ui.theme.AppleLabelSecondary
import com.example.ui.theme.AppleWarmChampagne
import com.example.ui.theme.LiquidAmbientCanvas
import com.example.ui.theme.liquidGlassCard
import com.example.ui.theme.liquidGlassPill
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OtpVerificationScreen(
    phoneNumber: String,
    language: AppLanguage,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onBack: () -> Unit,
    onResend: () -> Unit = {},
    onVerified: (String) -> Unit
) {
    var otpValue by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(45) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // 30s countdown timer for resend
    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown -= 1
        }
    }

    // Auto submit on 6 digits (Firebase Phone Auth uses 6-digit SMS codes)
    LaunchedEffect(otpValue) {
        if (otpValue.length == 6 && !isLoading) {
            delay(200)
            onVerified(otpValue)
        }
    }

    LiquidAmbientCanvas {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Apple-style Frosted Back Button & Title Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .liquidGlassPill(shape = CircleShape)
                                .clickable { onBack() }
                                .testTag("otp_back_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AppleLabelPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = Strings.get("verify_number_title", language),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppleLabelPrimary,
                            letterSpacing = (-0.3).sp
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Floating Apple Liquid Glass OTP Form Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassCard(shape = RoundedCornerShape(26.dp), elevation = 4.dp)
                            .padding(22.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HomeaseLogoMark(size = 56.dp)

                            Spacer(modifier = Modifier.height(18.dp))

                            Text(
                                text = Strings.get("verify_number_title", language),
                                fontFamily = com.example.ui.theme.homEaseFontFor(language, display = true),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Medium,
                                color = AppleLabelPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${Strings.get("verify_number_sub", language)} $phoneNumber",
                                fontSize = 13.5.sp,
                                color = AppleLabelSecondary,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(28.dp))

                            // 6-digit Liquid Glass OTP Tiles with Hidden BasicTextField
                            BasicTextField(
                                value = otpValue,
                                onValueChange = { input ->
                                    val digits = input.filter { it.isDigit() }
                                    if (digits.length <= 6) {
                                        otpValue = digits
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_input_field"),
                                decorationBox = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (i in 0 until 6) {
                                            val digit = if (i < otpValue.length) otpValue[i].toString() else ""
                                            val isFocused = i == otpValue.length
                                            val tileBg = if (isFocused) {
                                                AppleIrisContainer.copy(alpha = 0.85f)
                                            } else {
                                                Color.White.copy(alpha = 0.78f)
                                            }
                                            val tileBorder = if (isFocused) {
                                                SolidColor(AppleIrisPrimary)
                                            } else {
                                                AppleGlassSpecularBorder
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(56.dp)
                                                    .liquidGlassCard(
                                                        shape = RoundedCornerShape(14.dp),
                                                        backgroundColor = tileBg,
                                                        borderBrush = tileBorder,
                                                        borderWidth = if (isFocused) 2.dp else 0.75.dp,
                                                        elevation = if (isFocused) 4.dp else 1.dp
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = digit,
                                                    fontSize = 23.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AppleIrisPrimary,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            )

                            // Error Message Banner if validation failed
                            if (!errorMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(20.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFFEF2F2))
                                        .border(1.dp, Color(0xFFFCA5A5), RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = errorMessage,
                                        color = com.example.ui.theme.MadderClay,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(26.dp))

                            // Resend Code link with 30s countdown in frosted pill
                            Box(
                                modifier = Modifier
                                    .liquidGlassPill(
                                        shape = RoundedCornerShape(16.dp),
                                        backgroundColor = Color.White.copy(alpha = 0.70f)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (countdown > 0) {
                                    Text(
                                        text = "${Strings.get("resend_code_cooldown", language)} ${countdown}${Strings.get("seconds", language)}",
                                        color = AppleLabelSecondary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else {
                                    Text(
                                        text = Strings.get("resend_code", language),
                                        color = AppleIrisPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable {
                                                countdown = 45
                                                otpValue = ""
                                                onResend()
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (language == AppLanguage.URDU) "تصدیقی کوڈ واٹس ایپ پر دوبارہ بھیج دیا گیا۔" else "Verification code resent on WhatsApp."
                                                    )
                                                }
                                            }
                                            .testTag("resend_code_button")
                                    )
                                }
                            }
                        }
                    }
                }

                // Verify Button
                Column(modifier = Modifier.fillMaxWidth()) {
                    PrimaryCtaButton(
                        text = if (isLoading) Strings.get("verifying_code", language) else Strings.get("confirm", language),
                        onClick = { onVerified(otpValue) },
                        enabled = otpValue.length == 6 && !isLoading,
                        backgroundColor = AppleIrisPrimary,
                        testTag = "verify_otp_button"
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
