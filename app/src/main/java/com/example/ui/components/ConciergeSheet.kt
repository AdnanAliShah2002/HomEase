package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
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
import com.example.data.remote.ConciergeBookingSnapshot
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeDraftPlan
import com.example.data.remote.ConciergeMessage
import com.example.data.remote.ConciergeNavigationHint
import com.example.data.remote.ConciergeOfferSnapshot
import com.example.data.remote.SmartBookingPolicySnapshot
import com.example.ui.theme.CedarAmber
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.voice.VoiceCapabilities
import com.example.voice.VoiceInteractionState
import com.example.voice.VoiceLanguageMode
import com.example.voice.VoiceLatencyMetrics

@Composable
fun ConciergeSheet(
    language: AppLanguage,
    messages: List<ConciergeMessage>,
    activeDraft: ConciergeDraftPlan?,
    pendingConfirmation: ConciergeConfirmationCard?,
    activeSmartPolicy: SmartBookingPolicySnapshot? = null,
    streamingText: String,
    statusText: String?,
    isBusy: Boolean,
    isConfirming: Boolean,
    actionsEnabled: Boolean,
    errorText: String?,
    voiceState: VoiceInteractionState = VoiceInteractionState.IDLE,
    voiceLanguageMode: VoiceLanguageMode = VoiceLanguageMode.AUTO,
    voiceCapabilities: VoiceCapabilities = VoiceCapabilities(recognitionAvailable = true, ttsReady = true),
    voicePartialTranscript: String = "",
    voiceEditableTranscript: String = "",
    voiceRmsLevel: Float = 0f,
    voiceContinuousMode: Boolean = false,
    voiceMuted: Boolean = false,
    voiceError: String? = null,
    voiceLatency: VoiceLatencyMetrics = VoiceLatencyMetrics(),
    onStartVoiceListening: (autoSendFinal: Boolean) -> Unit = {},
    onStopVoiceListening: () -> Unit = {},
    onVoiceLanguageSelected: (VoiceLanguageMode) -> Unit = {},
    onToggleVoiceContinuous: () -> Unit = {},
    onToggleVoiceMute: () -> Unit = {},
    onInterruptVoicePlayback: () -> Unit = {},
    onUpdateVoiceTranscript: (String) -> Unit = {},
    onSubmitVoiceTranscript: () -> Unit = {},
    onNavigateFromHint: (ConciergeNavigationHint) -> Unit = {},
    onSendMessage: (String) -> Unit,
    onConfirmAction: (ConciergeConfirmationCard) -> Unit,
    onStopSmartBooking: (jobId: String, policyId: String?) -> Unit = { _, _ -> },
    onOpenDraftInVisitPlan: (ConciergeDraftPlan) -> Unit,
    onResetConversation: () -> Unit,
    onFallbackManualBooking: () -> Unit,
    onClose: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    fun copy(en: String, urText: String) = if (ur) urText else en
    val context = LocalContext.current

    var inputText by remember { mutableStateOf("") }
    var micPermissionDenied by remember { mutableStateOf(false) }
    var reviewBeforeSending by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            onStartVoiceListening(!reviewBeforeSending)
        } else {
            micPermissionDenied = true
        }
    }

    fun triggerVoiceMic() {
        val granted = runCatching {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (granted) {
            micPermissionDenied = false
            onStartVoiceListening(!reviewBeforeSending)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(messages.size, streamingText, pendingConfirmation?.id) {
        val total = messages.size + (if (streamingText.isNotEmpty()) 1 else 0) + (if (pendingConfirmation != null) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("concierge_sheet"),
        color = ConciergePaper
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConciergeCard)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ConciergePineSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AutoAwesome, null, tint = ConciergePine, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = copy("HomEase Voice Concierge", "ہوم ایز وائس کنسیئرج"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = ConciergeInk
                    )
                    Text(
                        text = statusText ?: voiceStateLabel(voiceState, ur),
                        fontSize = 11.5.sp,
                        color = if (voiceState == VoiceInteractionState.LISTENING) ConciergePine else ConciergeQuiet,
                        modifier = Modifier.testTag("voice_state_label")
                    )
                }
                IconButton(
                    onClick = onToggleVoiceMute,
                    modifier = Modifier.testTag("voice_mute_btn")
                ) {
                    Icon(
                        if (voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        copy(if (voiceMuted) "Unmute voice" else "Mute voice", "آواز بند/چالو"),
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

            // Interactive Voice Orb & Controls Strip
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

            if (activeSmartPolicy != null && activeSmartPolicy.status.equals("active", true)) {
                Surface(
                    color = ConciergePineSoft,
                    border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("concierge_active_smart_policy_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = copy("Smart Booking Active", "سمارٹ بکنگ فعال ہے"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ConciergePine
                            )
                            val ratingTxt = activeSmartPolicy.minRating?.let { " · ≥ ${it}★" } ?: ""
                            Text(
                                text = copy(
                                    "Auto-book ≤ Rs ${activeSmartPolicy.maxPriceRs}$ratingTxt · ${activeSmartPolicy.maxWaitMinutes}m window",
                                    "زیادہ سے زیادہ Rs ${activeSmartPolicy.maxPriceRs}$ratingTxt"
                                ),
                                fontSize = 11.5.sp,
                                color = ConciergeQuiet
                            )
                        }
                        OutlinedButton(
                            onClick = { onStopSmartBooking(activeSmartPolicy.jobId, activeSmartPolicy.id) },
                            border = BorderStroke(1.dp, MadderClay),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("concierge_stop_smart_booking_btn")
                        ) {
                            Text(
                                text = copy("Stop Auto-Book", "بند کریں"),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MadderClay
                            )
                        }
                    }
                }
                HorizontalDivider(color = ConciergeHairline)
            }

            // Conversation list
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
                        ConciergeWelcomePrompts(
                            language = language,
                            onSelectPrompt = { prompt -> onSendMessage(prompt) }
                        )
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    ConciergeMessageRow(
                        msg = msg,
                        language = language,
                        onOpenDraftInVisitPlan = onOpenDraftInVisitPlan,
                        onNavigateFromHint = onNavigateFromHint,
                        onAskFollowUp = { prompt -> onSendMessage(prompt) }
                    )
                }

                if (streamingText.isNotEmpty() || isBusy) {
                    item(key = "streaming_bubble") {
                        ConciergeStreamingBubble(
                            text = streamingText,
                            statusText = statusText,
                            isUrdu = ur
                        )
                    }
                }

                if (activeDraft != null && !activeDraft.categoryId.isNullOrBlank() && pendingConfirmation == null) {
                    item(key = "active_draft_card") {
                        ConciergeDraftSummaryCard(
                            draft = activeDraft,
                            language = language,
                            onEditInVisitPlan = { onOpenDraftInVisitPlan(activeDraft) }
                        )
                    }
                }

                if (pendingConfirmation != null && pendingConfirmation.status == "pending") {
                    item(key = "pending_confirm_${pendingConfirmation.id}") {
                        ConciergeConfirmationActionCard(
                            card = pendingConfirmation,
                            isConfirming = isConfirming,
                            actionsEnabled = actionsEnabled,
                            language = language,
                            onConfirm = { onConfirmAction(pendingConfirmation) },
                            onEditDraft = activeDraft?.let { d -> { onOpenDraftInVisitPlan(d) } }
                        )
                    }
                }
            }

            // Live partial or editable final transcription preview
            AnimatedVisibility(visible = voicePartialTranscript.isNotBlank() || voiceEditableTranscript.isNotBlank()) {
                Surface(
                    color = ConciergeTint,
                    border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("voice_transcript_editor")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (voicePartialTranscript.isNotBlank() && voiceState == VoiceInteractionState.LISTENING) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.GraphicEq, null, tint = ConciergePine, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = voicePartialTranscript,
                                    color = ConciergeInk,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.testTag("voice_partial_text")
                                )
                            }
                        } else if (voiceEditableTranscript.isNotBlank()) {
                            OutlinedTextField(
                                value = voiceEditableTranscript,
                                onValueChange = onUpdateVoiceTranscript,
                                label = { Text(copy("Edit spoken request", "بولی گئی بات درست کریں"), fontSize = 11.5.sp) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_editable_field"),
                                maxLines = 3
                            )
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                TextButton(onClick = { onUpdateVoiceTranscript("") }) {
                                    Text(copy("Discard", "ختم کریں"), color = ConciergeQuiet)
                                }
                                Button(
                                    onClick = onSubmitVoiceTranscript,
                                    enabled = !isBusy && voiceEditableTranscript.trim().length >= 2,
                                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine),
                                    modifier = Modifier.testTag("voice_send_edited_btn")
                                ) {
                                    Text(copy("Send", "بھیجیں"))
                                }
                            }
                        }
                    }
                }
            }

            // Combined error / permission / service recovery banner
            val activeErr = when {
                micPermissionDenied -> copy(
                    "Microphone permission denied. Enable mic in Settings or type / book manually below.",
                    "مائیکروفون کی اجازت نہیں ملی۔ آپ نیچے ٹائپ کر کے یا دستی بکنگ کر سکتے ہیں۔"
                )
                !voiceError.isNullOrBlank() -> voiceError
                !errorText.isNullOrBlank() -> errorText
                else -> null
            }
            if (!activeErr.isNullOrBlank()) {
                Surface(
                    color = MadderClayContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("concierge_recovery_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, null, tint = MadderClay, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(activeErr, color = MadderClay, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onFallbackManualBooking) {
                            Text(copy("Manual", "دستی بکنگ"), fontWeight = FontWeight.Bold, color = ConciergePine)
                        }
                    }
                }
            }

            // Seamless voice & text input dock
            HorizontalDivider(color = ConciergeHairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConciergeCard)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it.take(700) },
                    enabled = !isBusy && !isConfirming,
                    placeholder = {
                        Text(
                            copy("Type or tap Speak above…", "ٹائپ کریں یا مائیک استعمال کریں…"),
                            fontSize = 13.5.sp,
                            color = ConciergeQuiet
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("concierge_chat_input"),
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val trimmed = inputText.trim()
                        if (trimmed.length >= 2 && !isBusy) {
                            inputText = ""
                            onSendMessage(trimmed)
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
                val canSend = inputText.trim().length >= 2 && !isBusy && !isConfirming
                if (canSend || isBusy) {
                    IconButton(
                        onClick = {
                            val trimmed = inputText.trim()
                            if (trimmed.length >= 2) {
                                inputText = ""
                                onSendMessage(trimmed)
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (canSend) ConciergePine else ConciergeTint)
                            .testTag("concierge_chat_send")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = ConciergePine, strokeWidth = 2.dp)
                        } else {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                copy("Send", "بھیجیں"),
                                tint = Color.White
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = {
                            if (voiceState == VoiceInteractionState.LISTENING) onStopVoiceListening() else triggerVoiceMic()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (voiceState == VoiceInteractionState.LISTENING) MadderClay else ConciergePine)
                            .testTag("concierge_mic_dock_btn")
                    ) {
                        Icon(
                            if (voiceState == VoiceInteractionState.LISTENING) Icons.Default.Stop else Icons.Default.Mic,
                            copy("Voice input", "آواز سے بولیں"),
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun VoiceOrbPanel(
    language: AppLanguage,
    voiceState: VoiceInteractionState,
    voiceLanguageMode: VoiceLanguageMode,
    capabilities: VoiceCapabilities,
    rmsLevel: Float,
    continuousMode: Boolean,
    reviewBeforeSending: Boolean,
    latency: VoiceLatencyMetrics,
    onTapMic: () -> Unit,
    onInterruptSpeaking: () -> Unit,
    onSelectLanguage: (VoiceLanguageMode) -> Unit,
    onToggleContinuous: () -> Unit,
    onToggleReviewMode: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    val pulse = if (voiceState == VoiceInteractionState.SPEAKING) {
        val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
        val p by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "pulse"
        )
        p
    } else {
        1f
    }
    val dynamicScale by animateFloatAsState(
        targetValue = when (voiceState) {
            VoiceInteractionState.LISTENING -> 1f + (rmsLevel * 0.24f)
            VoiceInteractionState.SPEAKING -> pulse
            VoiceInteractionState.UNDERSTANDING, VoiceInteractionState.PREPARING_ACTION -> 1.06f
            else -> 1f
        },
        label = "orb_scale"
    )
    val orbBrush = when (voiceState) {
        VoiceInteractionState.LISTENING -> Brush.radialGradient(listOf(Color(0xFFFF9368), ConciergePine))
        VoiceInteractionState.SPEAKING -> Brush.radialGradient(listOf(Color(0xFF2E6F5E), ConciergePine))
        VoiceInteractionState.AWAITING_CONFIRMATION -> Brush.radialGradient(listOf(CedarAmber, ConciergePine))
        VoiceInteractionState.INTERRUPTED, VoiceInteractionState.ERROR_RECOVERY -> Brush.radialGradient(listOf(MadderClay, ConciergeInk))
        else -> Brush.radialGradient(listOf(ConciergePine, Color(0xFF0E2A21)))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ConciergeCard)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Interactive Voice Orb
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .scale(dynamicScale)
                    .clip(CircleShape)
                    .background(orbBrush)
                    .clickable(onClick = onTapMic)
                    .semantics { contentDescription = "Voice Concierge orb" }
                    .testTag("voice_orb_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (voiceState) {
                        VoiceInteractionState.LISTENING -> Icons.Default.GraphicEq
                        VoiceInteractionState.SPEAKING -> Icons.AutoMirrored.Filled.VolumeUp
                        VoiceInteractionState.ERROR_RECOVERY -> Icons.Default.MicOff
                        else -> Icons.Default.Mic
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = voiceOrbHeadline(voiceState, ur),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = ConciergeInk
                )
                val capabilitySummary = buildString {
                    append(if (capabilities.recognitionAvailable) capabilities.activeRecognitionLocale else if (ur) "متن دستیاب" else "Speech unavailable (Text ready)")
                    if (capabilities.requiresNetworkDisclosure && capabilities.recognitionAvailable) {
                        append(if (ur) " · نیٹ ورک آواز" else " · Network speech")
                    }
                    if (!capabilities.urduTtsSupported && voiceLanguageMode == VoiceLanguageMode.URDU_PK) {
                        append(if (ur) " · اردو آواز دستیاب نہیں" else " · Urdu TTS unavailable")
                    }
                }
                Text(
                    text = capabilitySummary,
                    fontSize = 11.sp,
                    color = ConciergeQuiet
                )
                if (latency.lastTranscriptionMs != null || latency.lastLlmResponseMs != null) {
                    Text(
                        text = listOfNotNull(
                            latency.lastTranscriptionMs?.let { "STT ${it}ms" },
                            latency.lastLlmResponseMs?.let { "AI ${it}ms" },
                            latency.lastTtsStartMs?.let { "TTS ${it}ms" }
                        ).joinToString(" · "),
                        fontSize = 10.5.sp,
                        color = ConciergePine
                    )
                }
            }

            if (voiceState == VoiceInteractionState.SPEAKING) {
                OutlinedButton(
                    onClick = onInterruptSpeaking,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("voice_interrupt_btn")
                ) {
                    Icon(Icons.Default.Stop, null, modifier = Modifier.size(14.dp), tint = MadderClay)
                    Spacer(Modifier.width(4.dp))
                    Text(if (ur) "روکیں" else "Stop", fontSize = 11.5.sp, color = MadderClay)
                }
            } else {
                Button(
                    onClick = onTapMic,
                    enabled = capabilities.recognitionAvailable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState == VoiceInteractionState.LISTENING) MadderClay else ConciergePineSoft,
                        contentColor = if (voiceState == VoiceInteractionState.LISTENING) Color.White else ConciergePine
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("voice_listen_toggle_btn")
                ) {
                    Text(
                        text = if (voiceState == VoiceInteractionState.LISTENING) {
                            if (ur) "بند کریں" else "Done"
                        } else {
                            if (ur) "بولیں" else "Speak"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Language & Mode pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VoiceLanguageMode.entries.forEach { mode ->
                val selected = voiceLanguageMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onSelectLanguage(mode) },
                    label = { Text(if (ur) mode.labelUr else mode.labelEn, fontSize = 10.5.sp) },
                    modifier = Modifier.height(28.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ConciergePineSoft,
                        selectedLabelColor = ConciergePine
                    )
                )
            }
            Spacer(Modifier.weight(1f))
            FilterChip(
                selected = continuousMode,
                onClick = onToggleContinuous,
                label = { Text(if (ur) "مسلسل" else "Continuous", fontSize = 10.5.sp) },
                modifier = Modifier
                    .height(28.dp)
                    .testTag("voice_continuous_chip"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFFFE5D9),
                    selectedLabelColor = ConciergeInk
                )
            )
            FilterChip(
                selected = reviewBeforeSending,
                onClick = onToggleReviewMode,
                label = { Text(if (ur) "ترمیم" else "Review", fontSize = 10.5.sp) },
                modifier = Modifier
                    .height(28.dp)
                    .testTag("voice_review_chip")
            )
        }
    }
}

private fun voiceStateLabel(state: VoiceInteractionState, ur: Boolean): String = when (state) {
    VoiceInteractionState.IDLE -> if (ur) "انگریزی · اردو · رومن اردو" else "English · اردو · Roman Urdu"
    VoiceInteractionState.LISTENING -> if (ur) "سن رہا ہے (لائیو)…" else "Listening (live foreground mic)…"
    VoiceInteractionState.TRANSCRIBING -> if (ur) "تحریر مکمل ہو رہی ہے…" else "Review or send spoken text…"
    VoiceInteractionState.UNDERSTANDING -> if (ur) "آپ کی بات سمجھ رہا ہے…" else "Understanding your request…"
    VoiceInteractionState.PREPARING_ACTION -> if (ur) "منصوبہ یا آفر تیار کر رہا ہے…" else "Preparing your plan…"
    VoiceInteractionState.SPEAKING -> if (ur) "جواب سنا رہا ہے (روکنے کے لیے دبائیں)…" else "Speaking response (tap Stop to interrupt)…"
    VoiceInteractionState.AWAITING_CONFIRMATION -> if (ur) "واضح تصدیق کا انتظار…" else "Awaiting your explicit confirmation"
    VoiceInteractionState.INTERRUPTED -> if (ur) "آواز عارضی طور پر روک دی گئی" else "Voice session paused / interrupted"
    VoiceInteractionState.ERROR_RECOVERY -> if (ur) "متبادل ٹیکسٹ یا دستی بکنگ تیار ہے" else "Voice unavailable — type or book manually"
}

private fun voiceOrbHeadline(state: VoiceInteractionState, ur: Boolean): String = when (state) {
    VoiceInteractionState.IDLE -> if (ur) "بولنے کے لیے مائیک دبائیں" else "Tap the orb to talk"
    VoiceInteractionState.LISTENING -> if (ur) "میں سن رہا ہوں…" else "Listening now…"
    VoiceInteractionState.TRANSCRIBING -> if (ur) "متن چیک یا ترمیم کریں" else "Review transcript"
    VoiceInteractionState.UNDERSTANDING -> if (ur) "تجزیہ جاری ہے…" else "Understanding…"
    VoiceInteractionState.PREPARING_ACTION -> if (ur) "کارروائی تیار ہو رہی ہے…" else "Preparing action…"
    VoiceInteractionState.SPEAKING -> if (ur) "بول رہا ہے…" else "Speaking…"
    VoiceInteractionState.AWAITING_CONFIRMATION -> if (ur) "تصدیق کریں یا ترمیم کریں" else "Confirm details below"
    VoiceInteractionState.INTERRUPTED -> if (ur) "آڈیو فوکس متاثر ہوا" else "Session interrupted"
    VoiceInteractionState.ERROR_RECOVERY -> if (ur) "ٹیکسٹ یا دستی بکنگ استعمال کریں" else "Continue in text or manual"
}

@Composable
private fun ConciergeWelcomePrompts(
    language: AppLanguage,
    onSelectPrompt: (String) -> Unit
) {
    val ur = language == AppLanguage.URDU
    val suggestions = if (ur) {
        listOf(
            "میرا اے سی ٹھنڈا نہیں کر رہا، کل شام کاریگر بھیج دیں",
            "میری موجودہ بکنگز دکھائیں",
            "کچن کا نل لیک ہو رہا ہے، بجٹ 1500 ہے"
        )
    } else {
        listOf(
            "Mera AC cooling nahi kar raha, kal shaam technician bhej dein",
            "Show my current bookings and offers",
            "Find an electrician near me tomorrow evening"
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (ur) "بولیں یا لکھیں — مرمت، آفرز یا پچھلی سروس پوچھیں" else "Speak or type about repairs, quotes, offers, or booking tracking",
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.5.sp,
            color = ConciergeInk
        )
        suggestions.forEach { sample ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ConciergeCard,
                border = BorderStroke(1.dp, ConciergeHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPrompt(sample) }
            ) {
                Text(
                    text = sample,
                    fontSize = 13.5.sp,
                    color = ConciergePine,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun ConciergeMessageRow(
    msg: ConciergeMessage,
    language: AppLanguage,
    onOpenDraftInVisitPlan: (ConciergeDraftPlan) -> Unit,
    onNavigateFromHint: (ConciergeNavigationHint) -> Unit,
    onAskFollowUp: (String) -> Unit
) {
    val isUser = msg.role == "user"
    val ur = language == AppLanguage.URDU
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) ConciergePine else ConciergeCard,
            border = if (isUser) null else BorderStroke(1.dp, ConciergeHairline),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = msg.content,
                color = if (isUser) Color.White else ConciergeInk,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        val cards = msg.cards
        if (!isUser && cards != null) {
            if (cards.bookings.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ConciergeBookingsListCard(cards.bookings, language, onAskFollowUp)
            }
            if (cards.offers.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ConciergeOffersComparisonCard(cards.offers, language, onAskFollowUp)
            }
            cards.navigation?.let { nav ->
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onNavigateFromHint(nav) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("concierge_nav_hint_btn")
                ) {
                    Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(14.dp), tint = ConciergePine)
                    Spacer(Modifier.width(6.dp))
                    val navLabel = when (nav.destination) {
                        "tracking" -> if (ur) "لائیو ٹریکنگ کھولیں" else "Open Live Tracking"
                        "offers" -> if (ur) "آفرز موازنہ دیکھیں" else "Open Offers Comparison"
                        "quote_review" -> if (ur) "مرمت کوٹ دیکھیں" else "Review Repair Quote"
                        "visit_plan" -> if (ur) "وزٹ پلان کھولیں" else "Open Visit Plan"
                        else -> if (ur) "بکنگ کی تفصیل دیکھیں" else "Open Booking Details"
                    }
                    Text(navLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ConciergePine)
                }
            }
        }
    }
}

@Composable
internal fun ConciergeStreamingBubble(text: String, statusText: String?, isUrdu: Boolean) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier.widthIn(max = 300.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (text.isBlank()) {
                CircularProgressIndicator(Modifier.size(16.dp), color = ConciergePine, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = statusText ?: if (isUrdu) "سوچ رہا ہے…" else "Thinking…",
                    fontSize = 13.5.sp,
                    color = ConciergeQuiet
                )
            } else {
                Text(text = text, fontSize = 14.sp, lineHeight = 20.sp, color = ConciergeInk)
            }
        }
    }
}

@Composable
private fun ConciergeDraftSummaryCard(
    draft: ConciergeDraftPlan,
    language: AppLanguage,
    onEditInVisitPlan: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergePine.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (ur) "سروس ڈرافٹ" else "Prepared Service Plan",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = ConciergePine,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onEditInVisitPlan, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp), tint = ConciergePine)
                    Spacer(Modifier.width(4.dp))
                    Text(if (ur) "ترمیم / پتہ" else "Edit / Address", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ConciergePine)
                }
            }
            Text(
                text = draft.specificProblem ?: draft.categoryTitle ?: "Service Request",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = ConciergeInk
            )
            val meta = listOfNotNull(
                draft.categoryTitle,
                draft.preferredScheduleLabel,
                draft.explicitBudgetRs?.let { "Max Rs $it" },
                draft.bookingType?.replace('_', ' ')
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, fontSize = 12.5.sp, color = ConciergeQuiet)
            }
            if (!draft.safetyNotice.isNullOrBlank()) {
                Surface(color = CedarAmberContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(draft.safetyNotice, fontSize = 12.sp, color = ConciergeInk, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ConciergeBookingsListCard(
    bookings: List<ConciergeBookingSnapshot>,
    language: AppLanguage,
    onAskFollowUp: (String) -> Unit
) {
    val ur = language == AppLanguage.URDU
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        bookings.take(4).forEach { b ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ConciergeTint,
                border = BorderStroke(1.dp, ConciergeHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(b.serviceTitle, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ConciergeInk)
                        Text(
                            "${b.status.replace('_', ' ')} · Rs ${if (b.agreedPriceRs > 0) b.agreedPriceRs else b.budgetRs}",
                            fontSize = 12.sp,
                            color = ConciergeQuiet
                        )
                    }
                    if (b.status.equals("searching", true)) {
                        TextButton(onClick = { onAskFollowUp("Compare offers for booking ${b.id}") }) {
                            Text(if (ur) "آفرز" else "Offers", fontWeight = FontWeight.Bold, color = ConciergePine, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConciergeOffersComparisonCard(
    offers: List<ConciergeOfferSnapshot>,
    language: AppLanguage,
    onAskFollowUp: (String) -> Unit
) {
    val ur = language == AppLanguage.URDU
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        offers.take(4).forEach { o ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ConciergeCard,
                border = BorderStroke(1.dp, if (o.isRecommended) ConciergePine else ConciergeHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(o.providerName, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ConciergeInk)
                            if (o.isRecommended) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (ur) "تجویز کردہ" else "Recommended",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ConciergePine
                                )
                            }
                        }
                        Text(
                            "${o.providerRating}★ · ${o.distanceKm} km · Rs ${o.effectivePriceRs}",
                            fontSize = 12.sp,
                            color = ConciergeQuiet
                        )
                    }
                    TextButton(onClick = { onAskFollowUp("Prepare accepting offer ${o.id} on job ${o.jobId}") }) {
                        Text(if (ur) "منتخب کریں" else "Select", fontWeight = FontWeight.Bold, color = ConciergePine, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConciergeConfirmationActionCard(
    card: ConciergeConfirmationCard,
    isConfirming: Boolean,
    actionsEnabled: Boolean,
    language: AppLanguage,
    onConfirm: () -> Unit,
    onEditDraft: (() -> Unit)?
) {
    val ur = language == AppLanguage.URDU
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ConciergeCard,
        border = BorderStroke(1.5.dp, ConciergePine),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("concierge_confirmation_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, null, tint = ConciergePine, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(card.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ConciergeInk, modifier = Modifier.weight(1f))
                card.primaryAmountRs?.let { amt ->
                    Text("Rs $amt", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = ConciergePine)
                }
            }

            card.summaryLines.forEach { line ->
                Text(line, fontSize = 13.sp, color = ConciergeQuiet)
            }

            if (!actionsEnabled) {
                Surface(color = CedarAmberContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        if (ur) "انتظامیہ کی جانب سے خودکار کارروائی عارضی طور پر معطل ہے۔"
                        else "Consequential AI actions are temporarily paused by operations.",
                        fontSize = 12.sp,
                        color = ConciergeInk,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (card.actionName == "submit_service_request" && onEditDraft != null) {
                    OutlinedButton(
                        onClick = onEditDraft,
                        enabled = !isConfirming,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (ur) "ترمیم کریں" else "Edit Plan", color = ConciergePine)
                    }
                }
                Button(
                    onClick = onConfirm,
                    enabled = actionsEnabled && !isConfirming,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("concierge_confirm_action_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isConfirming) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (ur) "تصدیق اور عمل کریں" else "Confirm & Proceed", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
