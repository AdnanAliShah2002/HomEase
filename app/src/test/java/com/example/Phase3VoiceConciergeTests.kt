package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.localization.AppLanguage
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeMessage
import com.example.data.remote.ConciergeNavigationHint
import com.example.data.remote.ConciergeCards
import com.example.ui.components.ConciergeSheet
import com.example.ui.theme.HomEaseTheme
import com.example.voice.ConfirmationGateDecision
import com.example.voice.DuplicateUtteranceGuard
import com.example.voice.SpeechTextSanitizer
import com.example.voice.SpokenConfirmationGate
import com.example.voice.VoiceCapabilities
import com.example.voice.VoiceConciergeController
import com.example.voice.VoiceInteractionState
import com.example.voice.VoiceLanguageMode
import com.example.voice.VoiceLatencyMetrics
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Phase3VoiceConciergeUnitTest {

    private fun sampleCard() = ConciergeConfirmationCard(
        id = "conf-voice-1",
        conversationId = "conv-voice-1",
        actionName = "submit_service_request",
        payloadHash = "sha256-voice",
        status = "pending",
        expiresAtIso = "2099-01-01T00:00:00Z",
        title = "Confirm Service Request",
        summaryLines = listOf("AC & Climate · Tomorrow Evening", "Max Budget: Rs 2,000"),
        primaryAmountRs = 2000
    )

    @Test
    fun `speech sanitizer removes uuids and formats readback`() {
        val raw = "Booking 11111111-2222-3333-4444-555555555555 **confirmed** for Rs 2,000."
        val clean = SpeechTextSanitizer.formatForSpeech(raw)
        assertFalse(clean.contains("11111111"))
        assertFalse(clean.contains("**"))
        assertTrue(clean.contains("Rupees 2,000"))

        val readback = SpeechTextSanitizer.buildConfirmationReadback(sampleCard(), isUrdu = false)
        assertTrue(readback.contains("Confirm Service Request"))
        assertTrue(readback.contains("2000"))
    }

    @Test
    fun `spoken confirmation gate rejects ambiguous premature or negated speech and enforces kill switch`() {
        val card = sampleCard()

        // Premature speech while TTS still speaking -> blocked
        val duringTts = SpokenConfirmationGate.evaluate(
            transcript = "yes confirm",
            pendingCard = card,
            spokenReadbackCompleted = false,
            ttsCurrentlySpeaking = true,
            actionsEnabled = true,
            elapsedSinceReadbackMs = 1000L
        )
        assertTrue(duringTts is ConfirmationGateDecision.AmbiguousFallback)

        // Bare "yes" or "ok" -> rejected as ambiguous fallback
        val bareYes = SpokenConfirmationGate.evaluate(
            transcript = "yes ok theek hai",
            pendingCard = card,
            spokenReadbackCompleted = true,
            ttsCurrentlySpeaking = false,
            actionsEnabled = true,
            elapsedSinceReadbackMs = 1200L
        )
        assertTrue(bareYes is ConfirmationGateDecision.AmbiguousFallback)

        // Negation overrides even if "confirm" is mentioned
        val negated = SpokenConfirmationGate.evaluate(
            transcript = "nahi confirm mat karo",
            pendingCard = card,
            spokenReadbackCompleted = true,
            ttsCurrentlySpeaking = false,
            actionsEnabled = true,
            elapsedSinceReadbackMs = 1200L
        )
        assertTrue(negated is ConfirmationGateDecision.Cancelled)

        // Operations kill switch disabled -> blocked
        val killSwitched = SpokenConfirmationGate.evaluate(
            transcript = "yes confirm",
            pendingCard = card,
            spokenReadbackCompleted = true,
            ttsCurrentlySpeaking = false,
            actionsEnabled = false,
            elapsedSinceReadbackMs = 1200L
        )
        assertTrue(killSwitched is ConfirmationGateDecision.AmbiguousFallback)

        // Explicit deliberate confirmation after readback completes -> accepted
        val explicitEn = SpokenConfirmationGate.evaluate(
            transcript = "Yes confirm booking",
            pendingCard = card,
            spokenReadbackCompleted = true,
            ttsCurrentlySpeaking = false,
            actionsEnabled = true,
            elapsedSinceReadbackMs = 900L
        )
        assertTrue(explicitEn is ConfirmationGateDecision.Confirmed)

        val explicitUr = SpokenConfirmationGate.evaluate(
            transcript = "haan confirm kar dein",
            pendingCard = card,
            spokenReadbackCompleted = true,
            ttsCurrentlySpeaking = false,
            actionsEnabled = true,
            elapsedSinceReadbackMs = 900L
        )
        assertTrue(explicitUr is ConfirmationGateDecision.Confirmed)
    }

    @Test
    fun `duplicate utterance guard prevents double callback submissions`() {
        val guard = DuplicateUtteranceGuard(dedupeWindowMs = 2000L)
        val utt = guard.beginUtterance()
        assertTrue(guard.tryConsumeFinal(utt, "Mera AC cooling nahi kar raha", nowMs = 10_000L))
        assertFalse(guard.tryConsumeFinal(utt, "Mera AC cooling nahi kar raha", nowMs = 10_400L))
        assertFalse(guard.tryConsumeFinal("different-utt", "mera ac cooling nahi kar raha", nowMs = 11_000L))
        val utt2 = guard.beginUtterance()
        assertTrue(guard.tryConsumeFinal(utt2, "Mera AC cooling nahi kar raha", nowMs = 12_500L))
    }

    @Test
    fun `voice controller blocks agora call overlap handles backgrounding and recovers gracefully`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        var agoraActive = false
        val controller = VoiceConciergeController(
            context = ctx,
            isAgoraCallActive = { agoraActive },
            isAppForeground = { true },
            onTranscriptReadyForSend = { _, _ -> },
            onConfirmationSpokenAccepted = {}
        )
        try {
            controller.setSessionActive(true, AppLanguage.URDU)
            assertEquals("ur-PK", controller.capabilities.value.activeRecognitionLocale)

            controller.setLanguageMode(VoiceLanguageMode.ENGLISH_PK)
            assertEquals("en-PK", controller.capabilities.value.activeRecognitionLocale)

            // Active Agora call prevents voice assistant microphone activation
            agoraActive = true
            controller.startListening()
            assertEquals(VoiceInteractionState.INTERRUPTED, controller.state.value)
            assertTrue(controller.voiceError.value?.contains("Agora") == true)

            // Error recovery on missing recognition permission/service cleanly falls back
            agoraActive = false
            controller.startListening()
            assertEquals(VoiceInteractionState.ERROR_RECOVERY, controller.state.value)

            // Editable transcript works cleanly
            controller.updateEditableTranscript("Do hazaar rupay tak")
            assertEquals("Do hazaar rupay tak", controller.finalEditableTranscript.value)

            // Backgrounding clears continuous mode & resets listening state
            controller.toggleContinuousMode(true)
            controller.onAppBackgrounded()
            assertFalse(controller.continuousMode.value)
            assertEquals(VoiceInteractionState.IDLE, controller.state.value)
        } finally {
            controller.destroy()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34], application = Application::class)
class Phase3VoiceConciergeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `voice concierge sheet displays orb states editable transcript stop control and nav hint`() {
        var interrupted = false
        var sentEdited = false
        var navigatedDest: String? = null

        composeRule.setContent {
            HomEaseTheme {
                ConciergeSheet(
                    language = AppLanguage.ENGLISH,
                    messages = listOf(
                        ConciergeMessage(
                            id = "m-voice-1",
                            role = "assistant",
                            content = "Your specialist Tariq is on the way.",
                            cards = ConciergeCards(
                                navigation = ConciergeNavigationHint(
                                    destination = "tracking",
                                    jobId = "job-1",
                                    serviceTitle = "AC Service"
                                )
                            )
                        )
                    ),
                    activeDraft = null,
                    pendingConfirmation = null,
                    streamingText = "",
                    statusText = null,
                    isBusy = false,
                    isConfirming = false,
                    actionsEnabled = true,
                    errorText = null,
                    voiceState = VoiceInteractionState.SPEAKING,
                    voiceLanguageMode = VoiceLanguageMode.ENGLISH_PK,
                    voiceCapabilities = VoiceCapabilities(recognitionAvailable = true, ttsReady = true),
                    voiceEditableTranscript = "Find electrician tomorrow evening",
                    voiceLatency = VoiceLatencyMetrics(lastTranscriptionMs = 420, lastLlmResponseMs = 950, lastTtsStartMs = 85),
                    onInterruptVoicePlayback = { interrupted = true },
                    onSubmitVoiceTranscript = { sentEdited = true },
                    onNavigateFromHint = { navigatedDest = it.destination },
                    onSendMessage = {},
                    onConfirmAction = {},
                    onOpenDraftInVisitPlan = {},
                    onResetConversation = {},
                    onFallbackManualBooking = {},
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("voice_orb_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_state_label").assertIsDisplayed()
        composeRule.onNodeWithText("Your specialist Tariq is on the way.").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_interrupt_btn").performClick()
        assertTrue(interrupted)

        composeRule.onNodeWithTag("voice_send_edited_btn").performScrollTo().performClick()
        assertTrue(sentEdited)

        composeRule.onNodeWithTag("concierge_nav_hint_btn").performScrollTo().performClick()
        assertEquals("tracking", navigatedDest)
    }
}
