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
import com.example.data.remote.ConciergeRemoteService
import com.example.data.remote.ProviderOnboardingDraft
import com.example.ui.components.ConciergeSheet
import com.example.ui.theme.HomEaseTheme
import com.example.voice.GeminiLiveClient
import org.json.JSONObject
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

    @Test
    fun `phase 9 draft parses addressConfirmed flag and provider onboarding draft`() {
        val svc = ConciergeRemoteService()
        val parsed = svc.parseDraft(
            JSONObject().apply {
                put("category_id", "ac_repair")
                put("full_address", "House 9, Banigala Road")
                put("city_area", "Islamabad - Banigala")
                put("lat", 33.7115)
                put("lng", 73.1510)
                put("address_confirmed", true)
            }
        )
        assertTrue(parsed.addressConfirmed)
        assertEquals(33.7115, parsed.lat ?: 0.0, 0.0001)

        val prov = ProviderOnboardingDraft(
            fullName = "Bilal Tariq",
            hasCnicNumber = true,
            hasDateOfBirth = false,
            serviceCategories = listOf("electrical", "ac_repair"),
            yearsOfExperience = 6,
            serviceRadiusKm = 15,
            hasPayoutAccountNumber = false,
            focusedCard = "documents",
            hasProfilePhoto = true,
            hasCnicFront = true,
            hasCnicBack = false
        )
        assertEquals("documents", prov.focusedCard)
        assertTrue(prov.hasCnicNumber)
        assertFalse(prov.hasDateOfBirth)
        assertTrue(prov.hasProfilePhoto)
        assertFalse(prov.hasCnicBack)

        val redacted = GeminiLiveClient.redactSensitiveOnboardingText(
            "CNIC 35202-1234567-1 DOB 1994-05-12 wallet 03001234567 IBAN PK36SCBL0000001123456702 experience 6 years"
        )
        assertFalse(redacted.contains("35202"))
        assertFalse(redacted.contains("1994-05-12"))
        assertFalse(redacted.contains("03001234567"))
        assertFalse(redacted.contains("PK36SCBL"))
        assertTrue(redacted.contains("6 years"))
    }
}
