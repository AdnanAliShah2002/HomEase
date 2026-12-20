package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.localization.AppLanguage
import com.example.data.remote.ConciergeBookingSnapshot
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeDraftPlan
import com.example.data.remote.ConciergeMessage
import com.example.data.remote.ConciergeOfferSnapshot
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

@Composable
fun ConciergeSheet(
    language: AppLanguage,
    messages: List<ConciergeMessage>,
    activeDraft: ConciergeDraftPlan?,
    pendingConfirmation: ConciergeConfirmationCard?,
    streamingText: String,
    statusText: String?,
    isBusy: Boolean,
    isConfirming: Boolean,
    actionsEnabled: Boolean,
    errorText: String?,
    onSendMessage: (String) -> Unit,
    onConfirmAction: (ConciergeConfirmationCard) -> Unit,
    onOpenDraftInVisitPlan: (ConciergeDraftPlan) -> Unit,
    onResetConversation: () -> Unit,
    onFallbackManualBooking: () -> Unit,
    onClose: () -> Unit
) {
    val ur = language == AppLanguage.URDU
    fun copy(en: String, urText: String) = if (ur) urText else en
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        text = copy("HomEase Concierge", "ہوم ایز کنسیئرج"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = ConciergeInk
                    )
                    Text(
                        text = statusText ?: copy("English · اردو · Roman Urdu", "انگریزی · اردو · رومن اردو"),
                        fontSize = 11.5.sp,
                        color = ConciergeQuiet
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

            // Conversation list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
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

            if (!errorText.isNullOrBlank()) {
                Surface(
                    color = MadderClayContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, null, tint = MadderClay, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(errorText, color = MadderClay, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onFallbackManualBooking) {
                            Text(copy("Manual", "دستی بکنگ"), fontWeight = FontWeight.Bold, color = ConciergePine)
                        }
                    }
                }
            }

            // Input dock (voice-ready container for Phase 3)
            HorizontalDivider(color = ConciergeHairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConciergeCard)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it.take(700) },
                    enabled = !isBusy && !isConfirming,
                    placeholder = {
                        Text(
                            copy("Describe a repair, check offers, or update schedule…", "مسئلہ لکھیں، آفرز دیکھیں یا وقت تبدیل کریں…"),
                            fontSize = 14.sp,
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
                Spacer(Modifier.width(10.dp))
                val canSend = inputText.trim().length >= 2 && !isBusy && !isConfirming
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
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (canSend) ConciergePine else ConciergeTint)
                        .testTag("concierge_chat_send")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = ConciergePine, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            copy("Send", "بھیجیں"),
                            tint = if (canSend) Color.White else ConciergeQuiet
                        )
                    }
                }
            }
        }
    }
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
            "Find me a plumber tomorrow morning under Rs 1500"
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (ur) "آپ کس سلسلے میں مدد چاہتے ہیں؟" else "Ask anything about repairs, quotes, offers, or your home memory",
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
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
    onAskFollowUp: (String) -> Unit
) {
    val isUser = msg.role == "user"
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
        }
    }
}

@Composable
private fun ConciergeStreamingBubble(text: String, statusText: String?, isUrdu: Boolean) {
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
private fun ConciergeConfirmationActionCard(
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
