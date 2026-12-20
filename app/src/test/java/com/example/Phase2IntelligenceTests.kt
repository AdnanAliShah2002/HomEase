package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.localization.AppLanguage
import com.example.data.remote.ConciergeConfirmationCard
import com.example.data.remote.ConciergeDraftPlan
import com.example.data.remote.ConciergeMessage
import com.example.ui.components.ConciergeSheet
import com.example.ui.theme.HomEaseTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Phase2IntelligenceTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `concierge sheet renders confirmation card and blocks confirm when kill switch paused`() {
        var confirmedCalled = false
        val card = ConciergeConfirmationCard(
            id = "conf-ui-1",
            conversationId = "conv-1",
            actionName = "submit_service_request",
            payloadHash = "abc",
            expiresAtIso = "2099-01-01T00:00:00Z",
            title = "Confirm Service Request",
            summaryLines = listOf("Service: AC cooling fix", "Schedule: Tomorrow Evening"),
            primaryAmountRs = 2000
        )

        composeRule.setContent {
            HomEaseTheme {
                ConciergeSheet(
                    language = AppLanguage.ENGLISH,
                    messages = listOf(ConciergeMessage("m1", "assistant", "Please confirm below.")),
                    activeDraft = ConciergeDraftPlan(categoryId = "ac_repair", specificProblem = "AC cooling fix"),
                    pendingConfirmation = card,
                    streamingText = "",
                    statusText = null,
                    isBusy = false,
                    isConfirming = false,
                    actionsEnabled = false,
                    errorText = null,
                    onSendMessage = {},
                    onConfirmAction = { confirmedCalled = true },
                    onOpenDraftInVisitPlan = {},
                    onResetConversation = {},
                    onFallbackManualBooking = {},
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("concierge_confirmation_card").assertIsDisplayed()
        composeRule.onNodeWithText("Rs 2000").assertIsDisplayed()
        composeRule.onNodeWithTag("concierge_confirm_action_btn").performClick()
        assertFalse(confirmedCalled)
    }
}
