package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.example.ui.theme.AppleGlassSpecularBorder
import com.example.ui.theme.LiquidAmbientCanvas
import com.example.ui.theme.appleSpringPress
import com.example.ui.theme.liquidGlassCard
import com.example.ui.theme.liquidGlassPill
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.JobMessageEntity
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.model.UserRole
import com.example.ui.viewmodel.HomeaseViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobChatScreen(
    job: ServiceRequestEntity,
    viewModel: HomeaseViewModel,
    onBack: () -> Unit,
    onStartCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canonicalJobId = job.remoteId ?: job.id.toString()
    val messages by viewModel.getJobMessagesFlow(canonicalJobId).collectAsStateWithLifecycle(initialValue = emptyList())
    val language by viewModel.language.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()

    val currentPhone = currentUser?.phone ?: viewModel.currentPhoneNumber.collectAsStateWithLifecycle().value
    val isProvider = activeRole == UserRole.PROVIDER

    val targetName = if (isProvider) {
        job.customerName.ifBlank { "Customer" }
    } else {
        job.selectedProviderName ?: "Service Provider"
    }

    val targetRole = if (isProvider) {
        if (language == AppLanguage.URDU) "صارف (کسٹمر)" else "Customer"
    } else {
        if (language == AppLanguage.URDU) "ماہر کاریگر" else "Service Provider"
    }

    var textInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var lastSendTimeMs by remember { mutableStateOf(0L) }

    val displayMessages = remember(messages) {
        messages.filterNot { it.message.startsWith("[[CALL_SIGNAL:") }
    }

    // Scroll to bottom when messages update
    LaunchedEffect(displayMessages.size) {
        if (displayMessages.isNotEmpty()) {
            listState.animateScrollToItem(displayMessages.size - 1)
        }
    }

    // Mark messages read as soon as user opens chat
    LaunchedEffect(canonicalJobId) {
        viewModel.markMessagesAsRead(canonicalJobId)
    }

    val quickReplies = remember(language) {
        if (language == AppLanguage.URDU) {
            listOf(
                "میں باہر موجود ہوں",
                "بیل بجا دیں",
                "راستے میں ہوں (5 منٹ)",
                "گیٹ نمبر بتائیں",
                "میں پہنچ گیا ہوں"
            )
        } else {
            listOf(
                "I'm outside",
                "Please ring the bell",
                "On my way (5 mins)",
                "Gate code is...",
                "I have arrived"
            )
        }
    }

    LiquidAmbientCanvas {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0067D9).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = targetName.take(1).uppercase(Locale.getDefault()),
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0067D9),
                                    fontSize = 16.sp
                                )
                            }

                            Column {
                                Text(
                                    text = targetName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF14A874))
                                    )
                                    Text(
                                        text = "$targetRole • Online",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("chat_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF0067D9)
                            )
                        }
                    },
                    actions = {
                        FilledIconButton(
                            onClick = onStartCall,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFF14A874),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(42.dp)
                                .testTag("chat_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Start Voice Call",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.White.copy(alpha = 0.78f)
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val formattedStatus = when (job.status.uppercase()) {
                    "ON_THE_WAY" -> if (language == AppLanguage.URDU) "راستے میں" else "On the way"
                    "ARRIVED" -> if (language == AppLanguage.URDU) "پہنچ چکا ہے" else "Arrived"
                    "IN_PROGRESS" -> if (language == AppLanguage.URDU) "کام جاری ہے" else "In progress"
                    "ACCEPTED" -> if (language == AppLanguage.URDU) "قبول شدہ" else "Accepted"
                    "AWAITING_CUSTOMER_CONFIRMATION" -> if (language == AppLanguage.URDU) "تصدیق کا انتظار" else "Pending confirmation"
                    "COMPLETED" -> if (language == AppLanguage.URDU) "مکمل" else "Completed"
                    else -> job.status.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
                }

                // Context Job Card (Glassy UI)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .liquidGlassCard(
                            shape = RoundedCornerShape(18.dp),
                            backgroundColor = Color.White.copy(alpha = 0.78f),
                            borderBrush = AppleGlassSpecularBorder
                        )
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Handyman,
                            contentDescription = null,
                            tint = Color(0xFF0067D9),
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = job.serviceTitle.ifBlank { "Home Service" },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Rs ${if (job.agreedPriceRs > 0) job.agreedPriceRs else job.budgetRs} • $formattedStatus",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF0067D9)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        color = Color(0xFF0067D9).copy(alpha = 0.10f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (!job.remoteId.isNullOrBlank()) "#${job.remoteId.take(6).uppercase()}" else "#${job.id}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF0067D9),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Messages LazyColumn
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Person,
                                            contentDescription = null,
                                            tint = Color(0xFF0067D9)
                                        )
                                    }
                                }
                                Text(
                                    text = if (language == AppLanguage.URDU) "پیغامات یہاں ظاہر ہوں گے" else "Chat with $targetName",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (language == AppLanguage.URDU) "تیز رابطہ کے لیے نیچے دیے گئے فوری جوابات پر کلک کریں" else "Coordinate arrival time or job details here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }

                items(displayMessages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == currentPhone || (isProvider && msg.senderType == "provider") || (!isProvider && msg.senderType == "customer")
                    MessageBubble(
                        message = msg,
                        isMine = isMine
                    )
                }
            }

            // Quick reply chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickReplies) { reply ->
                    Box(
                        modifier = Modifier
                            .liquidGlassPill(
                                shape = RoundedCornerShape(18.dp),
                                backgroundColor = Color.White.copy(alpha = 0.80f),
                                borderBrush = AppleGlassSpecularBorder
                            )
                            .appleSpringPress {
                                val now = System.currentTimeMillis()
                                if (now - lastSendTimeMs > 800L) {
                                    lastSendTimeMs = now
                                    viewModel.sendJobMessage(canonicalJobId, reply)
                                }
                            }
                    ) {
                        Text(
                            text = reply,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom Input Bar (Glassy UI surface)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.82f))
                    .border(androidx.compose.foundation.BorderStroke(0.75.dp, AppleGlassSpecularBorder))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = {
                            Text(
                                text = if (language == AppLanguage.URDU) "پیغام لکھیں..." else "Write a message...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF64748B)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF0067D9),
                            unfocusedBorderColor = Color(0x1F0F172A),
                            focusedContainerColor = Color.White.copy(alpha = 0.95f),
                            unfocusedContainerColor = Color(0xFFF2F5FA),
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A)
                        ),
                        maxLines = 4
                    )

                    FilledIconButton(
                        onClick = {
                            val text = textInput.trim()
                            if (text.isNotBlank()) {
                                val now = System.currentTimeMillis()
                                if (now - lastSendTimeMs > 600L) {
                                    lastSendTimeMs = now
                                    viewModel.sendJobMessage(canonicalJobId, text)
                                    textInput = ""
                                }
                            }
                        },
                        enabled = textInput.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (textInput.isNotBlank()) Color(0xFF0067D9) else Color(0xFFE2E8F0),
                            contentColor = if (textInput.isNotBlank()) Color.White else Color(0xFF64748B),
                            disabledContainerColor = Color(0xFFE2E8F0),
                            disabledContentColor = Color(0xFF64748B)
                        ),
                        modifier = Modifier
                            .size(44.dp)
                            .appleSpringPress()
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Message",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
fun MessageBubble(
    message: JobMessageEntity,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val timeFormatted = remember(message.createdAtEpochMs) {
        val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
        sdf.format(Date(message.createdAtEpochMs))
    }

    val bubbleColor = if (isMine) {
        Color(0xFF0067D9) // HomEase Cobalt Azure
    } else {
        Color.White.copy(alpha = 0.88f) // Frosted glass incoming bubble
    }

    val textColor = if (isMine) {
        Color.White
    } else {
        Color(0xFF0F172A)
    }

    val timeColor = if (isMine) {
        Color.White.copy(alpha = 0.75f)
    } else {
        Color(0xFF8E8E93)
    }

    val bubbleShape = if (isMine) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = bubbleShape,
            modifier = Modifier.widthIn(min = 64.dp, max = 280.dp),
            shadowElevation = 0.5.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                if (!isMine) {
                    Text(
                        text = if (message.senderType == "provider") "Provider" else "Customer",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = timeFormatted,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = timeColor
                    )

                    if (isMine) {
                        if (message.readAtEpochMs != null) {
                            Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = "Read",
                                tint = Color(0xFF4DD0E1), // Teal/Cyan double check
                                modifier = Modifier.size(13.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Sent",
                                tint = timeColor,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
