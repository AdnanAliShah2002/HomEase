package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.db.JobOfferEntity
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.model.OfferRanker
import com.example.data.model.OfferSortStrategy
import com.example.data.model.ServerRankedOfferOverride
import com.example.data.remote.ConciergeActionLevel
import com.example.data.remote.ConciergeActionType
import com.example.data.remote.ConciergeRemoteService
import com.example.data.remote.DispatchProgressSnapshot
import com.example.data.remote.SmartBookingPolicyConfig
import com.example.data.remote.SmartBookingPolicySnapshot
import com.example.ui.screens.FindingProvidersView
import com.example.ui.theme.HomEaseTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Phase4IntelligentMarketplaceTests {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `rankOffersWithStrategy supports lowest price highest rated nearest prior trusted and excludes server ineligible`() {
        val offers = listOf(
            JobOfferEntity(
                id = 1,
                requestId = 10,
                remoteOfferId = "off-cheap",
                providerId = "prov-cheap",
                providerPhone = "+923001111111",
                providerName = "Cheap Newcomer",
                counterPriceRs = 1100,
                offerPriceRs = 1100,
                distanceKm = 8.5,
                providerRating = 0.0,
                proximitySource = "gps",
                status = "pending"
            ),
            JobOfferEntity(
                id = 2,
                requestId = 10,
                remoteOfferId = "off-top",
                providerId = "prov-top",
                providerPhone = "+923002222222",
                providerName = "Master Tariq",
                counterPriceRs = 1450,
                offerPriceRs = 1450,
                distanceKm = 3.2,
                providerRating = 4.9,
                proximitySource = "gps",
                status = "pending"
            ),
            JobOfferEntity(
                id = 3,
                requestId = 10,
                remoteOfferId = "off-near",
                providerId = "prov-near",
                providerPhone = "+923003333333",
                providerName = "Nearby Bilal",
                counterPriceRs = 1400,
                offerPriceRs = 1400,
                distanceKm = 0.9,
                providerRating = 4.5,
                proximitySource = "gps",
                status = "pending"
            ),
            JobOfferEntity(
                id = 4,
                requestId = 10,
                remoteOfferId = "off-inelig",
                providerId = "prov-suspended",
                providerPhone = "+923004444444",
                providerName = "Suspended Pro",
                counterPriceRs = 900,
                offerPriceRs = 900,
                distanceKm = 0.5,
                providerRating = 4.9,
                proximitySource = "gps",
                status = "pending"
            )
        )

        val overrides = mapOf(
            "off-top" to ServerRankedOfferOverride(
                offerId = "off-top",
                effectivePriceRs = 1450,
                priceScope = "full_job_offer",
                ratingCount = 24,
                completedJobs = 30,
                experienceYears = 7,
                distanceKm = 3.2,
                proximitySource = "gps",
                isPriorProvider = true,
                priorPositiveHistory = true,
                eligible = true,
                ineligibleReason = null,
                meetsConstraints = true,
                constraintFailureReason = null,
                score = 92.4,
                rankPosition = 1,
                isRecommended = true,
                recommendationReason = "Trusted from your past visit · Within budget"
            ),
            "off-inelig" to ServerRankedOfferOverride(
                offerId = "off-inelig",
                effectivePriceRs = 900,
                priceScope = "full_job_offer",
                ratingCount = 10,
                completedJobs = 12,
                experienceYears = 5,
                distanceKm = 0.5,
                proximitySource = "gps",
                isPriorProvider = false,
                priorPositiveHistory = false,
                eligible = false,
                ineligibleReason = "provider_suspended",
                meetsConstraints = false,
                constraintFailureReason = "Provider no longer eligible",
                score = 0.0,
                rankPosition = 99,
                isRecommended = false,
                recommendationReason = null
            )
        )

        val best = OfferRanker.rankOffersWithStrategy(offers, 1500, OfferSortStrategy.BEST_OVERALL, serverOverrides = overrides)
        assertEquals(3, best.size)
        assertFalse(best.any { it.offer.remoteOfferId == "off-inelig" })
        assertEquals("off-top", best.first().offer.remoteOfferId)
        assertTrue(best.first().isRecommended)
        assertEquals(24, best.first().ratingCount)

        val lowest = OfferRanker.rankOffersWithStrategy(offers, 1500, OfferSortStrategy.LOWEST_PRICE, serverOverrides = overrides)
        assertEquals("off-cheap", lowest.first().offer.remoteOfferId)
        assertTrue(lowest.first().tags.contains("Verified new pro"))

        val highest = OfferRanker.rankOffersWithStrategy(offers, 1500, OfferSortStrategy.HIGHEST_RATED, serverOverrides = overrides)
        assertEquals("off-top", highest.first().offer.remoteOfferId)

        val nearest = OfferRanker.rankOffersWithStrategy(offers, 1500, OfferSortStrategy.NEAREST, serverOverrides = overrides)
        assertEquals("off-near", nearest.first().offer.remoteOfferId)

        val prior = OfferRanker.rankOffersWithStrategy(offers, 1500, OfferSortStrategy.PRIOR_TRUSTED, serverOverrides = overrides)
        assertEquals("off-top", prior.first().offer.remoteOfferId)
        assertTrue(prior.first().isPriorTrusted)
    }

    @Test
    fun `concierge action registry and smart booking confirmation parser validate Phase 4 contracts`() {
        assertEquals(ConciergeActionLevel.READ_ONLY, ConciergeActionType.COMPARE_JOB_OFFERS.level)
        assertEquals(ConciergeActionLevel.READ_ONLY, ConciergeActionType.GET_SMART_BOOKING_STATUS.level)
        assertEquals(ConciergeActionLevel.PREPARATION, ConciergeActionType.PREPARE_SMART_BOOKING_POLICY.level)
        assertEquals(ConciergeActionLevel.CONSEQUENTIAL, ConciergeActionType.ENABLE_SMART_BOOKING.level)
        assertEquals(ConciergeActionLevel.CONSEQUENTIAL, ConciergeActionType.ADJUST_BOOKING_BUDGET.level)

        val svc = ConciergeRemoteService()
        val histJson = JSONObject(
            """
            {
              "success": true,
              "conversation": { "id": "conv-1" },
              "messages": [],
              "ai_enabled": true,
              "actions_enabled": true,
              "smart_booking_enabled": true,
              "active_smart_policy": {
                "id": "pol-1",
                "job_id": "job-9",
                "status": "active",
                "max_price_rs": 1500,
                "min_rating": 4.5,
                "strategy": "best_overall",
                "max_wait_minutes": 30,
                "expires_at": "2099-01-01T00:00:00Z",
                "version": 1
              }
            }
            """.trimIndent()
        )
        val conv = histJson.getJSONObject("conversation")
        val policy = histJson.getJSONObject("active_smart_policy")
        assertNotNull(conv)
        assertEquals("pol-1", policy.getString("id"))

        val turnJson = JSONObject(
            """
            {
              "success": true,
              "conversation": { "id": "conv-1", "active_draft": { "category_id": "electrical", "explicit_budget_rs": 1500 } },
              "assistant_message": { "id": "m1", "role": "assistant", "content": "Confirm Smart Booking up to Rs 1,500." },
              "pending_confirmation": {
                "id": "conf-sb-1",
                "conversation_id": "conv-1",
                "action_name": "enable_smart_booking",
                "payload_hash": "hash123",
                "target_job_id": "job-9",
                "status": "pending",
                "expires_at": "2099-01-01T00:00:00Z",
                "payload": {
                  "job_id": "job-9",
                  "service_title": "Socket Repair",
                  "max_price_rs": 1500,
                  "min_rating": 4.5,
                  "strategy": "best_overall",
                  "max_wait_minutes": 30
                }
              },
              "actions_enabled": true
            }
            """.trimIndent()
        )
        val parsed = svc.parseTurnJson(turnJson)
        assertTrue(parsed.success)
        assertEquals(ConciergeActionType.ENABLE_SMART_BOOKING, parsed.pendingConfirmation?.actionType)
        assertEquals(1500, parsed.pendingConfirmation?.primaryAmountRs)
    }

    @Test
    fun `FindingProvidersView renders Smart Booking banner Stop control dispatch stage and sort chips`() {
        val req = ServiceRequestEntity(
            id = 5,
            remoteId = "job-55",
            customerPhone = "+923001234567",
            customerName = "Ali",
            categoryId = "electrical",
            categoryTitle = "Electrical & Power",
            serviceTitle = "Fix breaker tripping",
            description = "Main breaker tripping frequently",
            cityArea = "Islamabad - Banigala",
            fullAddress = "Street 3, Banigala",
            budgetRs = 1500,
            status = "SEARCHING",
            dispatchMode = "compare_offers"
        )
        val offer = JobOfferEntity(
            id = 12,
            requestId = 5,
            remoteOfferId = "off-1",
            providerId = "prov-1",
            providerPhone = "+923009998887",
            providerName = "Zain Electrician",
            counterPriceRs = 1400,
            offerPriceRs = 1400,
            distanceKm = 2.1,
            providerRating = 4.8,
            proximitySource = "gps",
            status = "pending"
        )
        var stoppedPolicy: String? = null
        var selectedStrategy: OfferSortStrategy? = null

        composeTestRule.setContent {
            HomEaseTheme {
                FindingProvidersView(
                    request = req,
                    offers = listOf(offer),
                    eligibleProvidersCount = 2,
                    offerSortStrategy = OfferSortStrategy.BEST_OVERALL,
                    dispatchProgress = DispatchProgressSnapshot(
                        jobId = "job-55",
                        jobStatus = "searching",
                        pendingOffersCount = 1,
                        eligibleOnlineCount = 2,
                        currentStage = 2,
                        stageRadiusKm = 20.0
                    ),
                    activeSmartPolicy = SmartBookingPolicySnapshot(
                        id = "pol-55",
                        jobId = "job-55",
                        status = "active",
                        maxPriceRs = 1500,
                        minRating = 4.5,
                        strategy = "best_overall",
                        maxWaitMinutes = 30
                    ),
                    language = AppLanguage.ENGLISH,
                    onBack = {},
                    onSortStrategySelected = { selectedStrategy = it },
                    onStopSmartBooking = { _, polId -> stoppedPolicy = polId },
                    onEnableSmartBooking = { _: SmartBookingPolicyConfig -> },
                    onSelectOffer = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("finding_providers_list")
            .performScrollToNode(hasTestTag("smart_booking_status_card"))
        composeTestRule.onNodeWithTag("smart_booking_status_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stop_smart_booking_btn").performClick()
        assertEquals("pol-55", stoppedPolicy)

        composeTestRule.onNodeWithTag("finding_providers_list")
            .performScrollToNode(hasTestTag("offer_sort_lowest_price"))
        composeTestRule.onNodeWithTag("offer_sort_lowest_price").performClick()
        assertEquals(OfferSortStrategy.LOWEST_PRICE, selectedStrategy)
    }
}
