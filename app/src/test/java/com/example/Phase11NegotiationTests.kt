package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.db.JobOfferEntity
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.remote.DispatchProgressSnapshot
import com.example.data.remote.NegotiationEventSnapshot
import com.example.data.remote.SmartBookingPolicyConfig
import com.example.data.remote.SmartBookingPolicySnapshot
import com.example.ui.screens.FindingProvidersView
import com.example.ui.screens.SimplifiedJobPingCard
import com.example.ui.theme.HomEaseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class Phase11NegotiationTests {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `provider job card displays HomEase counteroffer with Accept Decline and Revise actions`() {
        var accepted = false
        var declined = false
        var revised = false

        val job = ServiceRequestEntity(
            id = 101L,
            remoteId = "job-p11-1",
            customerPhone = "+923001112233",
            customerName = "Adnan Shah",
            categoryId = "electrical",
            categoryTitle = "Electrical & Power",
            serviceTitle = "Ceiling fan regulator sparking",
            description = "Replace regulator cleanly",
            cityArea = "Banigala",
            fullAddress = "Banigala",
            budgetRs = 1200,
            status = "SEARCHING"
        )
        val counteredOffer = JobOfferEntity(
            id = 55L,
            requestId = 101L,
            providerPhone = "+923002223344",
            providerName = "Zubair Electric",
            counterPriceRs = 1350,
            offerPriceRs = 1350,
            distanceKm = 1.2,
            providerRating = 4.9,
            status = "pending",
            remoteOfferId = "offer-p11-1",
            version = 2,
            negotiationState = "homease_counter_sent",
            homeaseCounterPriceRs = 1200
        )

        composeTestRule.setContent {
            HomEaseTheme {
                SimplifiedJobPingCard(
                    job = job,
                    language = AppLanguage.ENGLISH,
                    submittedOffer = counteredOffer,
                    onAccept = {},
                    onReject = {},
                    onAcceptHomeaseCounter = { accepted = true },
                    onDeclineHomeaseCounter = { declined = true },
                    onCounter = { revised = true }
                )
            }
        }

        composeTestRule.onNodeWithText("HOMEASE COUNTEROFFER").assertIsDisplayed()
        composeTestRule.onNodeWithText("Accept Counteroffer · Rs 1200").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Revise Offer").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Decline").assertIsDisplayed().performClick()

        assertTrue(accepted)
        assertTrue(revised)
        assertTrue(declined)
    }

    @Test
    fun `customer finding screen shows autonomous counteroffer stage and genuine negotiation history`() {
        val req = ServiceRequestEntity(
            id = 102L,
            remoteId = "job-p11-2",
            customerPhone = "+923001112233",
            customerName = "Adnan Shah",
            categoryId = "ac_repair",
            categoryTitle = "AC & Climate",
            serviceTitle = "AC cooling low",
            description = "Split AC indoor coil check",
            cityArea = "Banigala",
            fullAddress = "House 14, Street 5, Banigala",
            budgetRs = 1200,
            status = "SEARCHING",
            dispatchMode = "compare_offers"
        )
        val policy = SmartBookingPolicySnapshot(
            id = "pol-p11-1",
            jobId = "job-p11-2",
            status = "active",
            maxPriceRs = 1200,
            minRating = 4.5,
            strategy = "lowest_price",
            autoNegotiate = true,
            negotiationState = "counteroffer_submitted",
            negotiationCount = 1,
            statusReason = "HomEase countered offer at max budget Rs 1200. Waiting for technician reply."
        )
        val progress = DispatchProgressSnapshot(
            jobId = "job-p11-2",
            jobStatus = "searching",
            eligibleOnlineCount = 2,
            latestPolicy = policy,
            negotiationStage = "counteroffer_submitted",
            activeCounteroffersCount = 1,
            negotiationEvents = listOf(
                NegotiationEventSnapshot(
                    id = "ev-1",
                    eventType = "offer_received",
                    actor = "provider",
                    providerName = "Tariq Pro",
                    amountRs = 1350,
                    summary = "Tariq Pro offered Rs 1350"
                ),
                NegotiationEventSnapshot(
                    id = "ev-2",
                    eventType = "counteroffer_sent",
                    actor = "homease_auto",
                    providerName = "Tariq Pro",
                    amountRs = 1200,
                    previousAmountRs = 1350,
                    summary = "HomEase countered Rs 1350 offer from Tariq Pro with Rs 1200"
                )
            )
        )

        composeTestRule.setContent {
            HomEaseTheme {
                FindingProvidersView(
                    request = req,
                    offers = emptyList(),
                    dispatchProgress = progress,
                    activeSmartPolicy = policy,
                    language = AppLanguage.ENGLISH,
                    onBack = {},
                    onSelectOffer = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("smart_booking_status_card").performScrollTo()
        composeTestRule.onNodeWithText("Counteroffer submitted").assertIsDisplayed()
        composeTestRule.onNodeWithText("NEGOTIATION HISTORY").assertIsDisplayed()
        composeTestRule.onNodeWithText("HomEase countered Rs 1350 offer from Tariq Pro with Rs 1200").assertIsDisplayed()

        val defaultCfg = SmartBookingPolicyConfig(enabled = true, maxPriceRs = 1200)
        assertFalse(defaultCfg.autoNegotiate)
    }
}
