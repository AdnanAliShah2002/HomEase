package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.localization.AppLanguage
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeMessage
import com.example.data.remote.ProviderDashboardSummary
import com.example.data.remote.ProviderRankedOpportunity
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.voice.VoiceCapabilities
import com.example.voice.VoiceInteractionState
import com.example.voice.VoiceLanguageMode
import com.example.voice.VoiceLatencyMetrics
import kotlinx.coroutines.launch

@Composable
fun ProviderCopilotSheet(
    language: AppLanguage,
    isApproved: Boolean,
    verificationStatus: String,
    messages: List<ConciergeMessage>,
    streamingText: String,
    statusText: String?,
    pendingConfirmation: ConciergeConfirmationCard?,
    isBusy: Boolean,
    isConfirmBusy: Boolean,
    actionsEnabled: Boolean,
    errorMessage: String?,
    voiceState: VoiceInteractionState,
    voiceLanguageMode: VoiceLanguageMode,
    voiceCapabilities: VoiceCapabilities,
    voicePartialTranscript: String,
    voiceEditableTranscript: String,
    voiceRmsLevel: Float,
    voiceContinuousMode: Boolean,
    voiceMuted: Boolean,
    voiceError: String?,
    voiceLatency: VoiceLatencyMetrics,
    onStartVoiceListening: (Boolean) -> Unit,
    onStopVoiceListening: () -> Unit,
    onVoiceLanguageSelected: (VoiceLanguageMode) -> Unit,
    onToggleVoiceContinuous: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onInterruptVoicePlayback: () -> Unit,
    onUpdateVoiceTranscript: (String) -> Unit,
    onSubmitVoiceTranscript: () -> Unit,
    onRefreshVoiceCapabilities: () -> Unit,
    onSendMessage: (String, Boolean) -> Unit,
    onConfirmAction: (ConciergeConfirmationCard) -> Unit,
    onResetConversation: () -> Unit,
    onClose: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    fun copy(en: String, urText: String) = if (ur) urText else en
    val context = LocalContext.current

    var input by remember { mutableStateOf("") }
    var reviewBeforeSending by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshVoiceCapabilities()
        if (granted) onStartVoiceListening(!reviewBeforeSending)
    }

    fun triggerVoiceMic() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartVoiceListening(!reviewBeforeSending)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(messages.size, streamingText, pendingConfirmation?.id) {
        if (messages.isNotEmpty() || pendingConfirmation != null) {
            listState.animateScrollToItem((messages.size + 2).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("provider_copilot_sheet"),
        color = ConciergePaper
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ConciergePineSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Build, contentDescription = null, tint = ConciergePine, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = copy("Provider Copilot", "پرووائیڈر کوپائلٹ"),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ConciergeInk
                    )
                    Text(
                        text = if (isApproved) {
                            copy("Voice-first bids, jobs & schedule", "آواز سے نئے کام، پیشکش اور شیڈول")
                        } else {
                            copy("Verification & onboarding help ($verificationStatus)", "تصدیق اور آن بورڈنگ رہنمائی")
                        },
                        fontSize = 11.5.sp,
                        color = ConciergeQuiet
                    )
                }
                IconButton(onClick = onToggleVoiceMute) {
                    Icon(
                        imageVector = if (voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = copy("Mute voice", "آواز بند کریں"),
                        tint = if (voiceMuted) MadderClay else ConciergePine
                    )
                }
                IconButton(onClick = onResetConversation, enabled = !isBusy) {
                    Icon(Icons.Default.Refresh, copy("New chat", "نئی گفتگو"), tint = ConciergeQuiet)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, copy("Close", "بند کریں"), tint = ConciergeInk)
                }
            }
            HorizontalDivider(color = ConciergeHairline)

            VoiceOrbPanel(
                language = language,
                voiceState = voiceState,
                voiceLanguageMode = voiceLanguageMode,
                capabilities = voiceCapabilities,
                rmsLevel = voiceRmsLevel,
                continuousMode = voiceContinuousMode,
                reviewBeforeSending = reviewBeforeSending,
                latency = voiceLatency,
                onTapMic = {
                    when (voiceState) {
                        VoiceInteractionState.LISTENING -> onStopVoiceListening()
                        VoiceInteractionState.SPEAKING -> {
                            onInterruptVoicePlayback()
                            triggerVoiceMic()
                        }
                        else -> triggerVoiceMic()
                    }
                },
                onInterruptSpeaking = onInterruptVoicePlayback,
                onSelectLanguage = onVoiceLanguageSelected,
                onToggleContinuous = onToggleVoiceContinuous,
                onToggleReviewMode = { reviewBeforeSending = !reviewBeforeSending }
            )
            HorizontalDivider(color = ConciergeHairline)

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty() && streamingText.isEmpty()) {
                    item {
                        ProviderCopilotWelcomePrompts(
                            language = language,
                            isApproved = isApproved,
                            onSelectPrompt = { prompt -> onSendMessage(prompt, false) }
                        )
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    ProviderCopilotMessageRow(
                        msg = msg,
                        language = language,
                        onQuickAction = { prompt -> onSendMessage(prompt, false) }
                    )
                }

                if (streamingText.isNotEmpty() || isBusy) {
                    item(key = "prov_streaming") {
                        ConciergeStreamingBubble(
                            text = streamingText,
                            statusText = statusText,
                            isUrdu = ur
                        )
                    }
                }

                if (pendingConfirmation != null && pendingConfirmation.status == "pending") {
                    item(key = "prov_confirm_${pendingConfirmation.id}") {
                        ConciergeConfirmationActionCard(
                            card = pendingConfirmation,
                            isConfirming = isConfirmBusy,
                            actionsEnabled = actionsEnabled,
                            language = language,
                            onConfirm = { onConfirmAction(pendingConfirmation) },
                            onEditDraft = null
                        )
                    }
                }
            }

            if (voicePartialTranscript.isNotBlank() || voiceEditableTranscript.isNotBlank()) {
                Surface(
                    color = ConciergeCard,
                    border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("provider_copilot_transcript_panel"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (voicePartialTranscript.isNotBlank()) {
                            Text(
                                text = copy("Hearing: ", "سن رہا ہے: ") + voicePartialTranscript,
                                fontSize = 12.5.sp,
                                color = ConciergePine,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (voiceEditableTranscript.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = voiceEditableTranscript,
                                    onValueChange = onUpdateVoiceTranscript,
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                                Button(
                                    onClick = onSubmitVoiceTranscript,
                                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(copy("Send", "بھیجیں"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            val bannerErr = voiceError ?: errorMessage
            if (!bannerErr.isNullOrBlank()) {
                Surface(
                    color = MadderClayContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MadderClay.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, null, tint = MadderClay, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(bannerErr, fontSize = 12.5.sp, color = MadderClay, modifier = Modifier.weight(1f))
                        TextButton(onClick = onClose) {
                            Text(copy("Manual", "دستی"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MadderClay)
                        }
                    }
                }
            }

            HorizontalDivider(color = ConciergeHairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConciergeCard)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        if (voiceState == VoiceInteractionState.LISTENING) onStopVoiceListening() else triggerVoiceMic()
                    },
                    shape = CircleShape,
                    color = if (voiceState == VoiceInteractionState.LISTENING) MadderClay else ConciergePineSoft,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = copy("Speak instruction", "بول کر ہدایت دیں") }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = if (voiceState == VoiceInteractionState.LISTENING) Color.White else ConciergePine,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(700) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("provider_copilot_input"),
                    placeholder = {
                        Text(
                            text = if (isApproved) {
                                copy("Ask for jobs, send Rs 1,500 bid, or update status…", "نئے کام دیکھیں، قیمت بھیجیں یا اسٹیٹس بدلیں…")
                            } else {
                                copy("Ask why verification is pending or what is missing…", "تصدیق کے اسٹیٹس یا کمی کے بارے میں پوچھیں…")
                            },
                            fontSize = 13.sp,
                            color = ConciergeQuiet
                        )
                    },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val txt = input.trim()
                        if (txt.length >= 2 && !isBusy) {
                            input = ""
                            onSendMessage(txt, false)
                        }
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ConciergePine,
                        unfocusedBorderColor = ConciergeHairline,
                        focusedContainerColor = ConciergePaper,
                        unfocusedContainerColor = ConciergePaper
                    )
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = {
                        val txt = input.trim()
                        if (txt.length >= 2 && !isBusy) {
                            input = ""
                            onSendMessage(txt, false)
                        }
                    },
                    shape = CircleShape,
                    color = if (input.trim().length >= 2 && !isBusy) ConciergePine else ConciergeHairline,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("provider_copilot_send_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ConciergePine)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, copy("Send", "بھیجیں"), tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderCopilotWelcomePrompts(
    language: AppLanguage,
    isApproved: Boolean,
    onSelectPrompt: (String) -> Unit
) {
    val ur = language == AppLanguage.URDU
    val prompts = if (isApproved) {
        if (ur) {
            listOf(
                "میرے آس پاس کون سے کام دستیاب ہیں؟",
                "آج میرا کیا شیڈول ہے؟",
                "میری زیر التوا پیشکشیں دکھائیں",
                "میری کمائی اور ریٹنگ بتائیں"
            )
        } else {
            listOf(
                "Mere aas paas kaun se kaam hain?",
                "What work do I have today?",
                "Show my pending offers",
                "Why am I not receiving jobs?"
            )
        }
    } else {
        if (ur) {
            listOf(
                "میری درخواست کا اسٹیٹس اور کمی بتائیں",
                "شناختی کارڈ اور دستاویزات کیسے اپ لوڈ کریں؟"
            )
        } else {
            listOf(
                "Why is my application pending or what steps are missing?",
                "Explain CNIC and payout requirements in Urdu/English"
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (ur) "آواز یا ٹیکسٹ سے ہدایت دیں" else "Tap a quick prompt or speak in Urdu, Roman Urdu, or English:",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = ConciergeInk
        )
        prompts.forEach { p ->
            Surface(
                onClick = { onSelectPrompt(p) },
                shape = RoundedCornerShape(14.dp),
                color = ConciergeCard,
                border = BorderStroke(1.dp, ConciergeHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(p, fontSize = 13.5.sp, color = ConciergeInk, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = ConciergePine, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ProviderCopilotMessageRow(
    msg: ConciergeMessage,
    language: AppLanguage,
    onQuickAction: (String) -> Unit
) {
    val isUser = msg.role == "user"
    val ur = language == AppLanguage.URDU
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) ConciergePine else ConciergeCard,
            border = if (isUser) null else BorderStroke(1.dp, ConciergeHairline),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = msg.content,
                color = if (isUser) Color.White else ConciergeInk,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        val opps = msg.cards?.providerOpportunities.orEmpty()
        if (!isUser && opps.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            opps.take(4).forEach { opp ->
                ProviderCopilotJobCard(opp = opp, isUrdu = ur, onQuickAction = onQuickAction)
                Spacer(Modifier.height(6.dp))
            }
        }

        msg.cards?.providerDashboard?.let { dash ->
            if (!isUser) {
                Spacer(Modifier.height(8.dp))
                ProviderCopilotSummaryCard(dash = dash, isUrdu = ur)
            }
        }
    }
}

@Composable
private fun ProviderCopilotJobCard(
    opp: ProviderRankedOpportunity,
    isUrdu: Boolean,
    onQuickAction: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(opp.serviceTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ConciergeInk, modifier = Modifier.weight(1f))
                if (opp.budgetRs > 0) {
                    Text("Rs ${opp.budgetRs}", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = ConciergePine)
                }
            }
            Text(
                text = opp.matchReason ?: opp.cityArea,
                fontSize = 12.sp,
                color = ConciergeQuiet
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val bidVal = opp.budgetRs.takeIf { it > 0 } ?: 1000
                OutlinedButton(
                    onClick = { onQuickAction("Prepare an offer of Rs $bidVal for job ${opp.id}") },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isUrdu) "پیشکش Rs $bidVal" else "Offer Rs $bidVal",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConciergePine
                    )
                }
                TextButton(onClick = { onQuickAction("Explain job ${opp.id}") }) {
                    Text(if (isUrdu) "تفصیل" else "Details", fontSize = 12.sp, color = ConciergeInk)
                }
            }
        }
    }
}

@Composable
private fun ProviderCopilotSummaryCard(dash: ProviderDashboardSummary, isUrdu: Boolean) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MossJadeContainer,
        border = BorderStroke(1.dp, MossJade.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, null, tint = MossJade, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isUrdu) "پرووائیڈر خلاصہ (${dash.verificationStatus})" else "Provider Summary (${dash.verificationStatus})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MossJade
                )
            }
            Text(
                text = "Today: ${dash.schedule.todayAssignedCount} · Pending Offers: ${dash.pendingOffersCount} · Completed: ${dash.schedule.completedCount}",
                fontSize = 12.sp,
                color = ConciergeInk
            )
            Text(
                text = "Completed Agreed Value: Rs ${dash.earnings.completedAgreedValueRs} · Awaiting Confirm: Rs ${dash.earnings.awaitingConfirmationValueRs}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ConciergePine
            )
            Text(
                text = if (isUrdu) "نوٹ: یہ طے شدہ رقم ہے؛ نقد ادائیگی کی تصدیق ایپ میں شامل نہیں۔" else "Agreed booking value only; in-app cash settlement is not tracked.",
                fontSize = 11.sp,
                color = ConciergeQuiet
            )
        }
    }
}
