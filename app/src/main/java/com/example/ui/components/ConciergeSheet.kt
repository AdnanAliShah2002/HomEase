package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HomeRepairService
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.theme.CedarAmberContainer
import com.example.ui.theme.ConciergeCard
import com.example.ui.theme.ConciergeEmerald
import com.example.ui.theme.ConciergeEmeraldBright
import com.example.ui.theme.ConciergeEmeraldDeep
import com.example.ui.theme.ConciergeEmeraldSoft
import com.example.ui.theme.ConciergeHairline
import com.example.ui.theme.ConciergeInk
import com.example.ui.theme.ConciergePaper
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineDark
import com.example.ui.theme.ConciergePineLight
import com.example.ui.theme.ConciergePineSoft
import com.example.ui.theme.ConciergeQuiet
import com.example.ui.theme.ConciergeTint
import com.example.ui.theme.HomEaseDisplayFont
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MadderClayContainer
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.homEaseFontFor
import com.example.util.GeoapifyPlace
import com.example.util.GeoapifyService
import com.example.util.LocationHelper
import com.example.voice.VoiceCapabilities
import com.example.voice.VoiceInteractionState
import com.example.voice.VoiceLanguageMode
import com.example.voice.VoiceLatencyMetrics
import kotlinx.coroutines.launch
import kotlin.math.sin

@Composable
fun ConciergeSheet(
    language: AppLanguage,
    messages: List<ConciergeMessage>,
    activeDraft: ConciergeDraftPlan? = null,
    pendingConfirmation: ConciergeConfirmationCard? = null,
    activeSmartPolicy: SmartBookingPolicySnapshot? = null,
    streamingText: String = "",
    statusText: String? = null,
    isBusy: Boolean = false,
    isConfirming: Boolean = false,
    actionsEnabled: Boolean = true,
    errorText: String? = null,
    voiceState: VoiceInteractionState = VoiceInteractionState.IDLE,
    voiceLanguageMode: VoiceLanguageMode = VoiceLanguageMode.AUTO,
    voiceCapabilities: VoiceCapabilities = VoiceCapabilities(),
    voicePartialTranscript: String = "",
    voiceEditableTranscript: String = "",
    voiceRmsLevel: Float = 0f,
    voiceContinuousMode: Boolean = false,
    voiceMuted: Boolean = false,
    voiceError: String? = null,
    voiceLatency: VoiceLatencyMetrics = VoiceLatencyMetrics(),
    liveSessionConnected: Boolean = false,
    liveAssistantTranscript: String = "",
    liveOffers: List<ConciergeOfferSnapshot> = emptyList(),
    liveBookings: List<ConciergeBookingSnapshot> = emptyList(),
    liveFallbackActive: Boolean = false,
    requiresAddressModal: Boolean = false,
    addressModalMode: String = "missing",
    isGeocodingPopupAddress: Boolean = false,
    savedAddresses: List<String> = emptyList(),
    defaultCityArea: String = "",
    defaultFullAddress: String = "",
    defaultLat: Double? = null,
    defaultLng: Double? = null,
    onRequestAddressModal: () -> Unit = {},
    onDismissAddressModal: () -> Unit = {},
    onConfirmExistingAddress: () -> Unit = {},
    onSavePopupAddress: (area: String, address: String, lat: Double?, lng: Double?, saveAsDefault: Boolean) -> Unit = { _, _, _, _, _ -> },
    onStartVoiceListening: (Boolean) -> Unit = {},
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
    val context = LocalContext.current
    val ur = language == AppLanguage.URDU
    val copy = { en: String, urdu: String -> if (ur) urdu else en }
    var input by remember { mutableStateOf("") }
    var reviewBeforeSending by remember { mutableStateOf(false) }
    var keyboardExpanded by remember { mutableStateOf(false) }
    var confirmMinimized by remember(pendingConfirmation?.id) { mutableStateOf(false) }
    var modalArea by remember(defaultCityArea, requiresAddressModal) { mutableStateOf(defaultCityArea.ifBlank { "Islamabad" }) }
    var modalAddress by remember(defaultFullAddress, requiresAddressModal) { mutableStateOf(defaultFullAddress) }
    var modalLat by remember(defaultLat, requiresAddressModal) { mutableStateOf(defaultLat) }
    var modalLng by remember(defaultLng, requiresAddressModal) { mutableStateOf(defaultLng) }
    var modalSaveAsDefault by remember(requiresAddressModal) { mutableStateOf(false) }
    var modalSearchQuery by remember(requiresAddressModal) { mutableStateOf("") }
    var modalSuggestions by remember(requiresAddressModal) { mutableStateOf<List<GeoapifyPlace>>(emptyList()) }
    var modalIsLocatingGps by remember(requiresAddressModal) { mutableStateOf(false) }
    var modalEditingLocation by remember(requiresAddressModal, addressModalMode, defaultFullAddress) {
        mutableStateOf(defaultFullAddress.isBlank() || addressModalMode == "missing")
    }
    val modalScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceListening(!reviewBeforeSending)
        }
    }

    fun triggerVoiceMic() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartVoiceListening(!reviewBeforeSending)
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(
        messages.size,
        streamingText,
        pendingConfirmation?.id,
        voiceState,
        liveAssistantTranscript,
        voicePartialTranscript,
        liveOffers.size
    ) {
        val target = (messages.size + 4).coerceAtLeast(0)
        runCatching { listState.animateScrollToItem(target) }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("concierge_sheet"),
        color = ConciergePaper
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
            // =================================================================
            // IMMERSIVE DEEP FOREST GREEN + EMERALD VOICE HERO STAGE
            // =================================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ConciergePineDark, ConciergePine)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Minimal top chrome
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            liveSessionConnected -> ConciergeEmeraldBright
                                            voiceState == VoiceInteractionState.ERROR_RECOVERY -> Color(0xFFFFB4A2)
                                            else -> ConciergeEmerald.copy(alpha = 0.65f)
                                        }
                                    )
                            )
                            Spacer(Modifier.width(9.dp))
                            Column {
                                Text(
                                    text = copy("HomEase Concierge", "ہوم ایز کنسیرج"),
                                    fontFamily = if (ur) homEaseFontFor(language) else HomEaseDisplayFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = ConciergePaper
                                )
                                Text(
                                    text = immersiveStateSubtitle(voiceState, liveSessionConnected, ur),
                                    fontSize = 12.sp,
                                    color = ConciergeEmeraldSoft.copy(alpha = 0.85f),
                                    modifier = Modifier.testTag("voice_state_label")
                                )
                            }
                        }

                        IconButton(
                            onClick = onToggleVoiceMute,
                            modifier = Modifier.testTag("voice_mute_btn")
                        ) {
                            Icon(
                                imageVector = if (voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = copy("Mute voice", "آواز بند کریں"),
                                tint = if (voiceMuted) Color(0xFFFFB4A2) else ConciergeEmeraldSoft
                            )
                        }
                        IconButton(
                            onClick = onResetConversation,
                            modifier = Modifier.testTag("concierge_reset_btn")
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = copy("New chat", "نئی گفتگو"),
                                tint = ConciergeEmeraldSoft.copy(alpha = 0.82f)
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("concierge_close_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = copy("Close", "بند کریں"),
                                tint = ConciergePaper
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Central Emerald Voice Orb + Acoustic Waveform
                    EmeraldVoiceStage(
                        voiceState = voiceState,
                        rmsLevel = voiceRmsLevel,
                        liveSessionConnected = liveSessionConnected,
                        isMuted = voiceMuted,
                        language = language,
                        onTapOrb = {
                            when {
                                voiceState == VoiceInteractionState.SPEAKING -> onInterruptVoicePlayback()
                                liveSessionConnected || voiceState == VoiceInteractionState.LISTENING -> onStopVoiceListening()
                                else -> triggerVoiceMic()
                            }
                        },
                        onInterrupt = onInterruptVoicePlayback
                    )

                    // Live streaming speech captions (User & Concierge Urdu/English)
                    val activeUserCaption = voicePartialTranscript.trim()
                    val activeAssistantCaption = liveAssistantTranscript.trim()
                    AnimatedVisibility(visible = activeUserCaption.isNotEmpty() || activeAssistantCaption.isNotEmpty()) {
                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, ConciergeEmeraldBright.copy(alpha = 0.24f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (activeUserCaption.isNotEmpty()) {
                                    Text(
                                        text = activeUserCaption,
                                        color = ConciergeEmeraldSoft,
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("voice_partial_text")
                                    )
                                }
                                if (activeAssistantCaption.isNotEmpty()) {
                                    Text(
                                        text = activeAssistantCaption,
                                        color = ConciergePaper,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Minimalist control pills inside dark pine stage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val micActive = liveSessionConnected || voiceState == VoiceInteractionState.LISTENING
                        Surface(
                            onClick = {
                                if (voiceState == VoiceInteractionState.SPEAKING) {
                                    onInterruptVoicePlayback()
                                } else if (micActive) {
                                    onStopVoiceListening()
                                } else {
                                    triggerVoiceMic()
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                voiceState == VoiceInteractionState.SPEAKING -> Color(0xFFFFE5DF)
                                micActive -> ConciergeEmerald
                                else -> Color.White.copy(alpha = 0.14f)
                            },
                            modifier = Modifier.testTag("voice_listen_toggle_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when {
                                        voiceState == VoiceInteractionState.SPEAKING -> Icons.Default.Stop
                                        micActive -> Icons.Default.MicOff
                                        else -> Icons.Default.Mic
                                    },
                                    contentDescription = null,
                                    tint = if (voiceState == VoiceInteractionState.SPEAKING) MadderClay else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        voiceState == VoiceInteractionState.SPEAKING -> copy("Interrupt", "روکیں")
                                        micActive -> copy("End Live", "لائیو بند کریں")
                                        else -> copy("Start Live Voice", "لائیو آواز شروع کریں")
                                    },
                                    color = if (voiceState == VoiceInteractionState.SPEAKING) MadderClay else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Surface(
                            onClick = { keyboardExpanded = !keyboardExpanded },
                            shape = RoundedCornerShape(999.dp),
                            color = if (keyboardExpanded) ConciergePaper else Color.White.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Keyboard,
                                    contentDescription = copy("Type instead", "لکھ کر بات کریں"),
                                    tint = if (keyboardExpanded) ConciergePineDark else ConciergeEmeraldSoft,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = copy("Type", "لکھیں"),
                                    color = if (keyboardExpanded) ConciergePineDark else ConciergeEmeraldSoft,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // =================================================================
            // WARM IVORY DYNAMIC SERVICE CASE & CONVERSATION WORKSPACE
            // =================================================================
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(ConciergePaper),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeSmartPolicy != null && activeSmartPolicy.status.equals("active", true)) {
                    item(key = "smart_policy_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ConciergeCard,
                            border = BorderStroke(1.dp, ConciergeEmerald.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("concierge_active_smart_policy_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = ConciergeEmeraldDeep, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    val stageHeading = when {
                                        activeSmartPolicy.negotiationState == "counteroffer_submitted" ->
                                            copy("HomEase Counteroffer Submitted", "ہوم ایز نے کاؤنٹر آفر بھیج دی ہے")
                                        activeSmartPolicy.negotiationState == "negotiating" ->
                                            copy("HomEase Negotiating Offer", "ہوم ایز پیشکش پر بات چیت کر رہا ہے")
                                        activeSmartPolicy.autoNegotiate ->
                                            copy("Smart Booking · Auto-Negotiate Active", "سمارٹ بکنگ · خودکار مذاکرات فعال")
                                        else ->
                                            copy("Smart Booking Active", "سمارٹ بکنگ فعال ہے")
                                    }
                                    Text(
                                        text = stageHeading,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = ConciergeInk
                                    )
                                    val ratingLabel = activeSmartPolicy.minRating?.let { " · ≥ ${it}★" } ?: ""
                                    Text(
                                        text = "Cap Rs ${activeSmartPolicy.maxPriceRs}$ratingLabel · ${activeSmartPolicy.maxWaitMinutes}m",
                                        fontSize = 12.sp,
                                        color = ConciergeQuiet
                                    )
                                    activeSmartPolicy.statusReason?.let { reason ->
                                        Text(
                                            text = reason,
                                            fontSize = 11.5.sp,
                                            color = ConciergePine
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { onStopSmartBooking(activeSmartPolicy.jobId, activeSmartPolicy.id) },
                                    modifier = Modifier.testTag("concierge_stop_smart_booking_btn")
                                ) {
                                    Text(copy("Pause", "روکیں"), fontWeight = FontWeight.Bold, color = MadderClay, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }

                // Live dynamically evolving Service Case Card
                if (activeDraft != null && (
                        !activeDraft.categoryId.isNullOrBlank() ||
                            !activeDraft.specificProblem.isNullOrBlank() ||
                            activeDraft.explicitBudgetRs != null ||
                            !activeDraft.preferredScheduleLabel.isNullOrBlank()
                        )
                ) {
                    item(key = "live_service_case") {
                        EvolvingServiceCaseCard(
                            draft = activeDraft,
                            hasPendingConfirmation = pendingConfirmation != null && pendingConfirmation.status == "pending",
                            activeBooking = liveBookings.firstOrNull { !it.status.equals("cancelled", true) },
                            language = language,
                            onTapAddress = onRequestAddressModal,
                            onEditPlan = { onOpenDraftInVisitPlan(activeDraft) }
                        )
                    }
                }

                // Live offers retrieved during voice conversation
                if (liveOffers.isNotEmpty()) {
                    item(key = "live_voice_offers") {
                        ConciergeOffersComparisonCard(
                            offers = liveOffers,
                            language = language,
                            onAskFollowUp = { prompt -> onSendMessage(prompt) }
                        )
                    }
                }

                // Live bookings retrieved during voice conversation
                if (liveBookings.isNotEmpty() && messages.none { it.cards?.bookings?.isNotEmpty() == true }) {
                    item(key = "live_voice_bookings") {
                        ConciergeBookingsListCard(
                            bookings = liveBookings,
                            language = language,
                            onAskFollowUp = { prompt -> onSendMessage(prompt) }
                        )
                    }
                }

                if (messages.isEmpty() && streamingText.isEmpty() && activeDraft == null) {
                    item(key = "welcome") {
                        ConciergeWelcomePrompts(
                            language = language,
                            onSelectPrompt = onSendMessage,
                            onFallbackManual = onFallbackManualBooking
                        )
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    ConciergeMessageRow(
                        msg = msg,
                        language = language,
                        onOpenDraftInVisitPlan = onOpenDraftInVisitPlan,
                        onAskFollowUp = onSendMessage,
                        onNavigateFromHint = onNavigateFromHint
                    )
                }

                if (streamingText.isNotEmpty() || isBusy) {
                    item(key = "streaming") {
                        ConciergeStreamingBubble(
                            text = streamingText,
                            statusText = statusText,
                            isUrdu = ur
                        )
                    }
                }

                if (voiceEditableTranscript.isNotBlank()) {
                    item(key = "editable_transcript") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ConciergeCard,
                            border = BorderStroke(1.dp, ConciergeEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_transcript_editor")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = voiceEditableTranscript,
                                    onValueChange = onUpdateVoiceTranscript,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("voice_editable_field"),
                                    shape = RoundedCornerShape(12.dp),
                                    maxLines = 3
                                )
                                Button(
                                    onClick = onSubmitVoiceTranscript,
                                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .testTag("voice_send_edited_btn")
                                ) {
                                    Text(copy("Send", "بھیجیں"), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                val recoveryBanner = errorText ?: voiceError
                if (recoveryBanner != null || voiceState == VoiceInteractionState.ERROR_RECOVERY || liveFallbackActive) {
                    item(key = "recovery_banner") {
                        Surface(
                            color = if (liveFallbackActive || voiceState == VoiceInteractionState.ERROR_RECOVERY) CedarAmberContainer else MadderClayContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("concierge_recovery_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = recoveryBanner ?: copy("Type your request below or continue with manual booking.", "نیچے لکھیں یا دستی بکنگ استعمال کریں۔"),
                                    color = ConciergeInk,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onFallbackManualBooking,
                                    modifier = Modifier.testTag("concierge_fallback_manual_btn")
                                ) {
                                    Text(copy("Manual", "دستی"), fontWeight = FontWeight.Bold, color = ConciergePine, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // MINIMIZED CONFIRMATION RESTORE PILL (WHEN USER MINIMIZED MODAL)
            // =================================================================
            if (pendingConfirmation != null && pendingConfirmation.status == "pending" && confirmMinimized) {
                Surface(
                    onClick = { confirmMinimized = false },
                    color = ConciergePine,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.VerifiedUser, null, tint = ConciergeEmeraldBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = copy("Action Ready · Tap to Confirm", "تصدیق کے لیے یہاں دبائیں"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        pendingConfirmation.primaryAmountRs?.let { amt ->
                            Text("Rs $amt", color = ConciergeEmeraldSoft, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                        }
                    }
                }
            }

            // =================================================================
            // COLLAPSIBLE / FALLBACK TEXT COMPOSER DOCK
            // =================================================================
            AnimatedVisibility(visible = keyboardExpanded || liveFallbackActive || messages.isNotEmpty() || voiceError != null) {
                Surface(
                    color = ConciergeCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        HorizontalDivider(color = ConciergeHairline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (liveSessionConnected || voiceState == VoiceInteractionState.LISTENING) ConciergeEmerald else ConciergePineSoft,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clickable {
                                        if (liveSessionConnected || voiceState == VoiceInteractionState.LISTENING) {
                                            onStopVoiceListening()
                                        } else {
                                            triggerVoiceMic()
                                        }
                                    }
                                    .testTag("concierge_mic_dock_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (liveSessionConnected || voiceState == VoiceInteractionState.LISTENING) Icons.Default.GraphicEq else Icons.Default.Mic,
                                        contentDescription = copy("Voice mode", "وائس موڈ"),
                                        tint = if (liveSessionConnected || voiceState == VoiceInteractionState.LISTENING) Color.White else ConciergePine,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = {
                                    Text(
                                        copy("Message HomEase Concierge…", "یہاں اپنا مسئلہ لکھیں…"),
                                        fontSize = 13.5.sp,
                                        color = ConciergeQuiet
                                    )
                                },
                                singleLine = false,
                                maxLines = 3,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("concierge_chat_input"),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ConciergeEmeraldDeep,
                                    unfocusedBorderColor = ConciergeHairline,
                                    focusedContainerColor = ConciergePaper,
                                    unfocusedContainerColor = ConciergePaper
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (input.trim().length >= 2 && !isBusy) {
                                            onSendMessage(input.trim())
                                            input = ""
                                        }
                                    }
                                )
                            )

                            Spacer(Modifier.width(8.dp))

                            Surface(
                                shape = CircleShape,
                                color = if (input.trim().length >= 2 && !isBusy) ConciergePine else ConciergeHairline,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clickable(enabled = input.trim().length >= 2 && !isBusy) {
                                        onSendMessage(input.trim())
                                        input = ""
                                    }
                                    .testTag("concierge_chat_send")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = ConciergePine)
                                    } else {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = copy("Send", "بھیجیں"),
                                            tint = Color.White,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } // end inner Column

            // =================================================================
            // ANIMATED SPRING POP-UP MODAL: ADDRESS ENTRY
            // =================================================================
            AnimatedVisibility(
                visible = requiresAddressModal,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(200)) + scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                ),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ConciergePineDark.copy(alpha = 0.52f))
                        .pointerInput(Unit) { detectTapGestures { onDismissAddressModal() } }
                        .padding(20.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = ConciergeCard,
                        border = BorderStroke(1.dp, ConciergeEmerald.copy(alpha = 0.45f)),
                        shadowElevation = 18.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) { detectTapGestures { } }
                            .testTag("concierge_address_modal")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = CircleShape, color = ConciergeEmeraldSoft, modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.LocationOn, null, tint = ConciergeEmeraldDeep, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = if (modalEditingLocation) {
                                            copy("Update Service Location", "سروس کا نیا پتہ منتخب کریں")
                                        } else {
                                            copy("Use Your Saved Location?", "کیا یہی محفوظ پتہ استعمال کریں؟")
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = ConciergeInk
                                    )
                                    Text(
                                        text = if (modalEditingLocation) {
                                            copy("Pin GPS or choose an area for this booking only", "اس درخواست کے لیے درست مقام اور جی پی ایس منتخب کریں")
                                        } else {
                                            copy("Confirm this location for your current service request", "اپنی موجودہ درخواست کے لیے اس پتے کی تصدیق کریں")
                                        },
                                        fontSize = 12.sp,
                                        color = ConciergeQuiet
                                    )
                                }
                                IconButton(onClick = onDismissAddressModal) {
                                    Icon(Icons.Default.Close, copy("Close", "بند"), tint = ConciergeQuiet)
                                }
                            }

                            if (!modalEditingLocation && modalAddress.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ConciergeTint,
                                    border = BorderStroke(1.dp, ConciergeEmerald.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = if (modalLat != null && modalLng != null) {
                                                copy("Pinned Location Ready", "پن شدہ مقام تیار ہے")
                                            } else {
                                                copy("Saved Address", "محفوظ پتہ")
                                            },
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ConciergeEmeraldDeep
                                        )
                                        Text(
                                            text = modalAddress,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ConciergeInk
                                        )
                                        if (modalArea.isNotBlank()) {
                                            Text(
                                                text = modalArea,
                                                fontSize = 12.5.sp,
                                                color = ConciergeQuiet
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = onConfirmExistingAddress,
                                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("concierge_use_saved_address_btn")
                                ) {
                                    Text(copy("Use This Location", "یہی مقام استعمال کریں"), fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = { modalEditingLocation = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("concierge_change_address_btn")
                                ) {
                                    Text(copy("Change Location", "مقام تبدیل کریں"), fontWeight = FontWeight.Bold, color = ConciergePine)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = modalIsLocatingGps,
                                        onClick = {
                                            modalScope.launch {
                                                modalIsLocatingGps = true
                                                val loc = runCatching { LocationHelper.getCurrentLocation(context) }.getOrNull()
                                                modalIsLocatingGps = false
                                                if (loc != null) {
                                                    modalLat = loc.latitude
                                                    modalLng = loc.longitude
                                                    if (loc.cityArea.isNotBlank()) modalArea = loc.cityArea
                                                    if (loc.fullAddress.isNotBlank()) modalAddress = loc.fullAddress
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            if (modalIsLocatingGps) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(16.dp), tint = ConciergeEmeraldDeep)
                                            }
                                        },
                                        label = { Text(copy("Use Current GPS", "موجودہ جی پی ایس"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                    )
                                }

                                OutlinedTextField(
                                    value = modalSearchQuery,
                                    onValueChange = { q ->
                                        modalSearchQuery = q
                                        modalScope.launch {
                                            modalSuggestions = if (q.trim().length >= 3) {
                                                GeoapifyService.searchAutocomplete(
                                                    query = q,
                                                    proximityLat = modalLat ?: 33.6844,
                                                    proximityLng = modalLng ?: 73.0479,
                                                    limit = 4
                                                )
                                            } else {
                                                emptyList()
                                            }
                                        }
                                    },
                                    label = { Text(copy("Search sector, street or landmark...", "سیکٹر یا سڑک تلاش کریں...")) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (modalSuggestions.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        modalSuggestions.take(3).forEach { place ->
                                            Surface(
                                                onClick = {
                                                    modalAddress = place.formatted
                                                    modalArea = if (place.suburb.isNotBlank()) {
                                                        "${place.city.ifBlank { "Islamabad" }} - ${place.suburb}"
                                                    } else {
                                                        place.city.ifBlank { modalArea }
                                                    }
                                                    modalLat = place.lat
                                                    modalLng = place.lng
                                                    modalSuggestions = emptyList()
                                                    modalSearchQuery = ""
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                color = ConciergeTint
                                            ) {
                                                Row(modifier = Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.LocationOn, null, tint = ConciergeEmeraldDeep, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(place.displayTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ConciergeInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(place.displaySubtitle, fontSize = 11.sp, color = ConciergeQuiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (savedAddresses.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        savedAddresses.take(2).forEach { addr ->
                                            FilterChip(
                                                selected = modalAddress.equals(addr, ignoreCase = true),
                                                onClick = {
                                                    modalAddress = addr
                                                    modalLat = null
                                                    modalLng = null
                                                },
                                                label = { Text(addr, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.5.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ConciergeEmeraldSoft,
                                                    selectedLabelColor = ConciergeEmeraldDeep
                                                )
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = modalArea,
                                    onValueChange = { modalArea = it },
                                    label = { Text(copy("City / Area / Sector", "علاقہ / سیکٹر")) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = modalAddress,
                                    onValueChange = { next ->
                                        modalAddress = next
                                        if (!next.trim().equals(defaultFullAddress.trim(), ignoreCase = true)) {
                                            modalLat = null
                                            modalLng = null
                                        }
                                    },
                                    label = { Text(copy("House, Street & Landmark", "مکان نمبر، گلی اور قریبی نشان")) },
                                    maxLines = 2,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("concierge_modal_address_input")
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { modalSaveAsDefault = !modalSaveAsDefault },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = modalSaveAsDefault,
                                        onCheckedChange = { modalSaveAsDefault = it }
                                    )
                                    Text(
                                        text = copy("Also save as my default home address", "اسے میرا مستقل گھریلو پتہ بھی بنائیں"),
                                        fontSize = 12.5.sp,
                                        color = ConciergeInk
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (modalAddress.trim().length >= 4) {
                                            onSavePopupAddress(
                                                modalArea.trim(),
                                                modalAddress.trim(),
                                                modalLat,
                                                modalLng,
                                                modalSaveAsDefault
                                            )
                                        }
                                    },
                                    enabled = modalAddress.trim().length >= 4 && !isGeocodingPopupAddress,
                                    colors = ButtonDefaults.buttonColors(containerColor = ConciergePine),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("concierge_save_address_btn")
                                ) {
                                    if (isGeocodingPopupAddress) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    } else {
                                        Text(copy("Confirm Location for Request", "اس درخواست کے لیے مقام کی تصدیق کریں"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // ANIMATED SPRING POP-UP MODAL: LEVEL-3 ACTION CONFIRMATION
            // =================================================================
            AnimatedVisibility(
                visible = pendingConfirmation != null && pendingConfirmation.status == "pending" && !confirmMinimized,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(220)) + scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                ),
                exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.92f)
            ) {
                if (pendingConfirmation != null && pendingConfirmation.status == "pending") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ConciergePineDark.copy(alpha = 0.54f))
                            .pointerInput(Unit) { detectTapGestures { confirmMinimized = true } }
                            .padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) { detectTapGestures { } },
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Surface(
                                onClick = { confirmMinimized = true },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = copy("Minimize", "چھپائیں"),
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp).size(18.dp)
                                )
                            }
                            ConciergeConfirmationActionCard(
                                card = pendingConfirmation,
                                isConfirming = isConfirming,
                                actionsEnabled = actionsEnabled,
                                language = language,
                                onConfirm = { onConfirmAction(pendingConfirmation) },
                                onEditDraft = activeDraft?.let { { onOpenDraftInVisitPlan(it) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmeraldVoiceStage(
    voiceState: VoiceInteractionState,
    rmsLevel: Float,
    liveSessionConnected: Boolean,
    isMuted: Boolean,
    language: AppLanguage,
    onTapOrb: () -> Unit,
    onInterrupt: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    val transition = rememberInfiniteTransition(label = "emeraldOrb")
    val ambientPulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambientPulse"
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val rmsScale by animateFloatAsState(
        targetValue = when (voiceState) {
            VoiceInteractionState.LISTENING -> 1f + (rmsLevel.coerceIn(0f, 1f) * 0.24f)
            VoiceInteractionState.SPEAKING -> 1.04f + (rmsLevel.coerceIn(0f, 1f) * 0.28f)
            VoiceInteractionState.UNDERSTANDING, VoiceInteractionState.PREPARING_ACTION -> ambientPulse
            else -> if (liveSessionConnected) ambientPulse * 0.98f else 1f
        },
        animationSpec = tween(durationMillis = 120),
        label = "rmsScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_orb_panel")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(124.dp)
        ) {
            // Luminous emerald outer aura
            Box(
                modifier = Modifier
                    .size(118.dp)
                    .scale(rmsScale * ambientPulse)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ConciergeEmerald.copy(
                                    alpha = if (liveSessionConnected || voiceState == VoiceInteractionState.SPEAKING) 0.34f else 0.14f
                                ),
                                Color.Transparent
                            )
                        )
                    )
            )
            // Secondary delicate ring
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(
                    1.dp,
                    if (voiceState == VoiceInteractionState.SPEAKING) ConciergeEmeraldBright.copy(alpha = 0.65f)
                    else ConciergeEmerald.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .size(94.dp)
                    .scale(rmsScale)
            ) {}

            // Core Emerald / Forest Sphere
            Surface(
                shape = CircleShape,
                color = when {
                    isMuted -> ConciergePineLight
                    voiceState == VoiceInteractionState.SPEAKING -> ConciergeEmeraldBright
                    liveSessionConnected || voiceState == VoiceInteractionState.LISTENING -> ConciergeEmerald
                    else -> ConciergePineLight
                },
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(74.dp)
                    .scale(rmsScale)
                    .clickable(onClick = onTapOrb)
                    .testTag("voice_orb_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (voiceState == VoiceInteractionState.UNDERSTANDING || voiceState == VoiceInteractionState.PREPARING_ACTION) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = when {
                                isMuted -> Icons.Default.MicOff
                                voiceState == VoiceInteractionState.SPEAKING -> Icons.Default.GraphicEq
                                else -> Icons.Default.Mic
                            },
                            contentDescription = if (ur) "وائس کنسیرج" else "Voice Concierge",
                            tint = if (voiceState == VoiceInteractionState.SPEAKING) ConciergePineDark else Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }

        // Dynamic reactive acoustic equalizer bars when live audio is flowing
        if (liveSessionConnected || voiceState == VoiceInteractionState.SPEAKING || voiceState == VoiceInteractionState.LISTENING) {
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(20.dp)
            ) {
                val activeLevel = maxOf(0.18f, rmsLevel)
                for (i in 0 until 7) {
                    val weight = 0.55f + 0.45f * kotlin.math.abs(sin(phase + i * 0.72f))
                    val barH = (6f + (14f * activeLevel * weight)).dp
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height(barH)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (voiceState == VoiceInteractionState.SPEAKING) ConciergeEmeraldBright
                                else ConciergeEmeraldSoft.copy(alpha = 0.85f)
                            )
                    )
                }
            }
        }

        if (voiceState == VoiceInteractionState.SPEAKING) {
            TextButton(
                onClick = onInterrupt,
                modifier = Modifier.testTag("voice_interrupt_btn")
            ) {
                Text(
                    text = if (ur) "بولنا روکیں" else "Tap anywhere to interrupt",
                    fontSize = 11.5.sp,
                    color = ConciergeEmeraldSoft.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun EvolvingServiceCaseCard(
    draft: ConciergeDraftPlan,
    hasPendingConfirmation: Boolean = false,
    activeBooking: ConciergeBookingSnapshot? = null,
    language: AppLanguage,
    onTapAddress: () -> Unit = {},
    onEditPlan: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    val stageIdx = when (activeBooking?.status?.lowercase()) {
        "completed" -> 4
        "accepted", "on_the_way", "arrived", "in_progress", "awaiting_confirmation" -> 3
        "searching" -> 2
        else -> if (hasPendingConfirmation) 1 else 0
    }
    val stageLabels = if (ur) {
        listOf("کیس", "تصدیق", "تلاش", "منظور")
    } else {
        listOf("Plan", "Confirm", "Matching", "Active")
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeEmerald.copy(alpha = 0.3f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MossJadeContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.HomeRepairService, null, tint = ConciergeEmeraldDeep, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = draft.categoryTitle ?: if (ur) "سروس کیس" else "Service Case",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = ConciergeEmeraldDeep
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onEditPlan,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (ur) "وزٹ پلان میں ترمیم" else "Edit in Visit Plan",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ConciergePine
                    )
                }
            }

            Text(
                text = draft.specificProblem ?: draft.serviceNote ?: draft.categoryTitle ?: if (ur) "نئی مرمت کی درخواست" else "Preparing your request",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = ConciergeInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                draft.assetName?.takeIf { it.isNotBlank() }?.let { asset ->
                    Surface(shape = RoundedCornerShape(10.dp), color = ConciergeTint) {
                        Text(asset, fontSize = 12.sp, color = ConciergeInk, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                draft.preferredScheduleLabel?.takeIf { it.isNotBlank() }?.let { sched ->
                    Surface(shape = RoundedCornerShape(10.dp), color = ConciergeTint) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, null, tint = ConciergeQuiet, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(sched, fontSize = 12.sp, color = ConciergeInk)
                        }
                    }
                }
                draft.explicitBudgetRs?.let { budget ->
                    Surface(shape = RoundedCornerShape(10.dp), color = ConciergeEmeraldSoft) {
                        Text(
                            text = "Rs $budget",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ConciergeEmeraldDeep,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = onTapAddress,
                shape = RoundedCornerShape(10.dp),
                color = if (draft.fullAddress.isNullOrBlank()) CedarAmberContainer else ConciergeTint,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        null,
                        tint = if (draft.fullAddress.isNullOrBlank()) MadderClay else ConciergeEmeraldDeep,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = draft.fullAddress?.takeIf { it.isNotBlank() }
                            ?: if (ur) "پتہ شامل کرنے کے لیے یہاں دبائیں" else "Tap to add street address",
                        fontSize = 12.sp,
                        fontWeight = if (draft.fullAddress.isNullOrBlank()) FontWeight.SemiBold else FontWeight.Medium,
                        color = ConciergeInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!draft.safetyNotice.isNullOrBlank()) {
                Surface(color = CedarAmberContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(draft.safetyNotice, fontSize = 12.sp, color = ConciergeInk, modifier = Modifier.padding(10.dp))
                }
            }

            // Minimal Service Case & Booking Progress Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stageLabels.forEachIndexed { idx, label ->
                    val reached = idx <= stageIdx
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (reached) ConciergeEmerald else ConciergeHairline)
                        )
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (idx == stageIdx) FontWeight.Bold else FontWeight.Medium,
                            color = if (reached) ConciergeEmeraldDeep else ConciergeQuiet
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared VoiceOrbPanel preserved for ProviderCopilotSheet and backward-compatible unit tests.
 */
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
    val targetScale = when (voiceState) {
        VoiceInteractionState.LISTENING -> 1f + (rmsLevel.coerceIn(0f, 1f) * 0.25f)
        VoiceInteractionState.SPEAKING -> 1.12f
        VoiceInteractionState.UNDERSTANDING, VoiceInteractionState.PREPARING_ACTION -> 1.06f
        else -> 1f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 160),
        label = "voiceOrbScale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ConciergePineDark)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("voice_orb_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .scale(animatedScale)
                    .clip(CircleShape)
                    .background(
                        when (voiceState) {
                            VoiceInteractionState.LISTENING -> ConciergeEmerald
                            VoiceInteractionState.SPEAKING -> ConciergeEmeraldBright
                            VoiceInteractionState.ERROR_RECOVERY -> CedarAmberContainer
                            VoiceInteractionState.INTERRUPTED -> Color(0xFFFFD8CC)
                            else -> ConciergePineLight
                        }
                    )
                    .clickable(enabled = capabilities.recognitionAvailable) { onTapMic() }
                    .testTag("voice_orb_btn")
            ) {
                Icon(
                    imageVector = when (voiceState) {
                        VoiceInteractionState.SPEAKING -> Icons.Default.GraphicEq
                        VoiceInteractionState.AWAITING_CONFIRMATION -> Icons.Default.VerifiedUser
                        else -> Icons.Default.Mic
                    },
                    contentDescription = if (ur) "وائس اسسٹنٹ" else "Voice assistant",
                    tint = if (voiceState == VoiceInteractionState.SPEAKING) ConciergePineDark else Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = voiceOrbHeadline(voiceState, ur),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = ConciergePaper
                )
                Text(
                    text = immersiveStateSubtitle(voiceState, voiceState == VoiceInteractionState.LISTENING, ur),
                    fontSize = 11.5.sp,
                    color = ConciergeEmeraldSoft.copy(alpha = 0.85f)
                )
            }

            if (voiceState == VoiceInteractionState.SPEAKING) {
                OutlinedButton(
                    onClick = onInterruptSpeaking,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("voice_interrupt_btn")
                ) {
                    Icon(Icons.Default.Stop, null, modifier = Modifier.size(14.dp), tint = Color(0xFFFFB4A2))
                    Spacer(Modifier.width(4.dp))
                    Text(if (ur) "روکیں" else "Stop", fontSize = 11.5.sp, color = Color(0xFFFFB4A2))
                }
            } else {
                Button(
                    onClick = onTapMic,
                    enabled = capabilities.recognitionAvailable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState == VoiceInteractionState.LISTENING) MadderClay else ConciergeEmerald,
                        contentColor = Color.White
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
                        selectedContainerColor = ConciergeEmerald,
                        selectedLabelColor = Color.White,
                        containerColor = Color.White.copy(alpha = 0.08f),
                        labelColor = ConciergeEmeraldSoft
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
                    selectedContainerColor = ConciergeEmeraldSoft,
                    selectedLabelColor = ConciergePineDark,
                    containerColor = Color.White.copy(alpha = 0.08f),
                    labelColor = ConciergeEmeraldSoft
                )
            )
            FilterChip(
                selected = reviewBeforeSending,
                onClick = onToggleReviewMode,
                label = { Text(if (ur) "ترمیم" else "Review", fontSize = 10.5.sp) },
                modifier = Modifier
                    .height(28.dp)
                    .testTag("voice_review_chip"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ConciergeEmeraldSoft,
                    selectedLabelColor = ConciergePineDark,
                    containerColor = Color.White.copy(alpha = 0.08f),
                    labelColor = ConciergeEmeraldSoft
                )
            )
        }
    }
}

private fun immersiveStateSubtitle(state: VoiceInteractionState, liveConnected: Boolean, ur: Boolean): String = when (state) {
    VoiceInteractionState.IDLE -> if (liveConnected) {
        if (ur) "لائیو سیشن منسلک ہے" else "Live voice ready"
    } else {
        if (ur) "اردو · انگریزی · رومن اردو" else "English · اردو · Roman Urdu"
    }
    VoiceInteractionState.LISTENING -> if (ur) "میں سن رہا ہوں…" else "Listening naturally…"
    VoiceInteractionState.TRANSCRIBING -> if (ur) "متن چیک کریں" else "Review spoken text"
    VoiceInteractionState.UNDERSTANDING -> if (ur) "سمجھ رہا ہے…" else "Understanding…"
    VoiceInteractionState.PREPARING_ACTION -> if (ur) "مارکیٹ پلیس سے منسلک…" else "Preparing service action…"
    VoiceInteractionState.SPEAKING -> if (ur) "بول رہا ہے — روکنے کے لیے بولیں یا دبائیں" else "Speaking — interrupt anytime"
    VoiceInteractionState.AWAITING_CONFIRMATION -> if (ur) "نیچے تصدیق کریں" else "Tap Confirm below to proceed"
    VoiceInteractionState.INTERRUPTED -> if (ur) "عارضی طور پر رکا ہوا" else "Paused"
    VoiceInteractionState.ERROR_RECOVERY -> if (ur) "ٹیکسٹ یا دستی بکنگ تیار ہے" else "Text & manual booking ready"
}

private fun voiceOrbHeadline(state: VoiceInteractionState, ur: Boolean): String = when (state) {
    VoiceInteractionState.IDLE -> if (ur) "بولنے کے لیے مائیک دبائیں" else "Tap the orb to talk"
    VoiceInteractionState.LISTENING -> if (ur) "میں سن رہا ہوں…" else "Listening now…"
    VoiceInteractionState.TRANSCRIBING -> if (ur) "متن چیک کریں" else "Review spoken text"
    VoiceInteractionState.UNDERSTANDING -> if (ur) "تجزیہ جاری ہے…" else "Understanding…"
    VoiceInteractionState.PREPARING_ACTION -> if (ur) "کارروائی تیار ہو رہی ہے…" else "Preparing action…"
    VoiceInteractionState.SPEAKING -> if (ur) "بول رہا ہے…" else "Speaking…"
    VoiceInteractionState.AWAITING_CONFIRMATION -> if (ur) "تصدیق یا ترمیم کریں" else "Confirm details below"
    VoiceInteractionState.INTERRUPTED -> if (ur) "آواز روک دی گئی" else "Interrupted"
    VoiceInteractionState.ERROR_RECOVERY -> if (ur) "ٹیکسٹ یا دستی بکنگ" else "Continue in text or manual"
}

@Composable
private fun ConciergeWelcomePrompts(
    language: AppLanguage,
    onSelectPrompt: (String) -> Unit,
    onFallbackManual: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    val samples = if (ur) {
        listOf(
            "میرا اے سی ٹھنڈا نہیں کر رہا، کل شام کاریگر بھیج دیں",
            "میری موجودہ بکنگز اور آفرز دکھائیں",
            "کچن کا نل لیک ہو رہا ہے، بجٹ 1500 روپے ہے"
        )
    } else {
        listOf(
            "Mera AC cooling nahi kar raha, kal shaam technician bhej dein",
            "Compare offers on my current booking",
            "Kitchen sink tap is leaking, budget is around Rs 1500"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (ur) "آپ اردو یا انگریزی میں براہ راست بات کر سکتے ہیں، یا نیچے سے آغاز کریں:"
            else "Tap the emerald orb to speak naturally in Urdu or English, or try:",
            color = ConciergeQuiet,
            fontSize = 13.sp,
            textAlign = TextAlign.Start
        )
        samples.forEach { sample ->
            Surface(
                onClick = { onSelectPrompt(sample) },
                shape = RoundedCornerShape(14.dp),
                color = ConciergeCard,
                border = BorderStroke(1.dp, ConciergeHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(sample, fontSize = 13.5.sp, color = ConciergeInk, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = ConciergeEmeraldDeep, modifier = Modifier.size(16.dp))
                }
            }
        }
        TextButton(
            onClick = onFallbackManual,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(
                text = if (ur) "دستی بکنگ فارم کھولیں" else "Or book manually",
                color = ConciergePine,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ConciergeMessageRow(
    msg: ConciergeMessage,
    language: AppLanguage,
    onOpenDraftInVisitPlan: (ConciergeDraftPlan) -> Unit,
    onAskFollowUp: (String) -> Unit,
    onNavigateFromHint: (ConciergeNavigationHint) -> Unit
) {
    val isUser = msg.role == "user"
    val ur = language == AppLanguage.URDU
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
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
                ConciergeBookingsListCard(cards.bookings, language, onAskFollowUp)
            }
            if (cards.offers.isNotEmpty()) {
                ConciergeOffersComparisonCard(cards.offers, language, onAskFollowUp)
            }
            cards.navigation?.let { nav ->
                OutlinedButton(
                    onClick = { onNavigateFromHint(nav) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ConciergeEmeraldDeep.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("concierge_nav_hint_btn")
                ) {
                    val label = when (nav.destination) {
                        "tracking" -> if (ur) "لائیو ٹریکنگ کھولیں" else "Open Live Tracking"
                        "offers" -> if (ur) "آفرز دیکھیں" else "Open Offers Comparison"
                        "quote_review" -> if (ur) "مرمت کوٹ دیکھیں" else "Review Repair Quote"
                        else -> if (ur) "بکنگ دیکھیں" else "Open Booking Details"
                    }
                    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ConciergeEmeraldDeep)
                }
            }
        }
    }
}

@Composable
internal fun ConciergeStreamingBubble(
    text: String,
    statusText: String?,
    isUrdu: Boolean
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ConciergeCard,
        border = BorderStroke(1.dp, ConciergeHairline),
        modifier = Modifier.widthIn(max = 310.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!statusText.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = ConciergeEmeraldDeep)
                    Spacer(Modifier.width(6.dp))
                    Text(statusText, fontSize = 11.5.sp, color = ConciergeEmeraldDeep, fontWeight = FontWeight.Medium)
                }
            }
            Text(
                text = if (text.isNotEmpty()) text else if (isUrdu) "جواب تیار ہو رہا ہے…" else "Thinking…",
                fontSize = 14.sp,
                color = ConciergeInk
            )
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
                            Text(if (ur) "آفرز" else "Offers", fontWeight = FontWeight.Bold, color = ConciergeEmeraldDeep, fontSize = 12.sp)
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
                border = BorderStroke(1.dp, if (o.isRecommended) ConciergeEmeraldDeep else ConciergeHairline),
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
                                    color = ConciergeEmeraldDeep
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
                        Text(if (ur) "منتخب کریں" else "Select", fontWeight = FontWeight.Bold, color = ConciergeEmeraldDeep, fontSize = 12.sp)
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
        shape = RoundedCornerShape(18.dp),
        color = ConciergeCard,
        border = BorderStroke(1.5.dp, ConciergeEmeraldDeep),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("concierge_confirmation_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, null, tint = ConciergeEmeraldDeep, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(card.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ConciergeInk, modifier = Modifier.weight(1f))
                card.primaryAmountRs?.let { amt ->
                    Text("Rs $amt", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = ConciergeEmeraldDeep)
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
