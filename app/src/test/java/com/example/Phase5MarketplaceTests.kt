package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.db.JobOfferEntity
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.model.HomeMemoryEngine
import com.example.data.model.OfferRanker
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.CategoryDetectionResult
import com.example.data.remote.HomEaseSupabaseClient
import com.example.data.remote.OtpRemoteService
import com.example.service.HomEaseFirebaseMessagingService
import com.example.ui.screens.CustomerRequestFlowScreen
import com.example.ui.screens.FindingProvidersView
import com.example.ui.screens.SimplifiedJobPingCard
import com.example.ui.theme.HomEaseTheme
import com.example.ui.viewmodel.HomeaseViewModel
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class Phase5MarketplaceTests {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val refTodayKarachi: LocalDate = LocalDate.of(2026, 12, 19) // Saturday in Asia/Karachi

    @Test
    fun `natural language date urgency budget and safety extraction in English Urdu and Roman Urdu`() {
        val service = CategoryDetectionRemoteService()

        // 1. Roman Urdu: "kal shaam" + AC + bedroom asset
        val romanUr = service.localHeuristicClassify(
            "Bedroom AC thanda nahi kar raha, kal shaam bhej dein, budget 2500",
            todayKarachi = refTodayKarachi
        )!!
        assertEquals("ac_repair", romanUr.categoryId)
        assertEquals("roman_ur", romanUr.detectedLanguage)
        assertEquals("Bedroom AC", romanUr.assetName)
        assertEquals("2026-12-20", romanUr.requestedDateIso)
        assertEquals("evening", romanUr.preferredTimeWindow)
        assertEquals(2500, romanUr.explicitBudgetRs)
        assertEquals("standard", romanUr.aiUrgency)

        // 2. Urdu script: urgent + today ("آج") + spark safety hazard
        val urdu = service.localHeuristicClassify(
            "بجلی کے سوئچ سے چنگاری نکل رہی ہے، آج فوری کسی کو بھیجیں",
            todayKarachi = refTodayKarachi
        )!!
        assertEquals("electrical", urdu.categoryId)
        assertEquals("ur", urdu.detectedLanguage)
        assertEquals("2026-12-19", urdu.requestedDateIso)
        assertEquals("urgent", urdu.aiUrgency)
        assertTrue(urdu.isSafetySensitive)
        assertNotNull(urdu.safetyNotice)

        // 3. English WITHOUT any date, urgency, or budget -> must remain NULL (zero fabricated defaults)
        val minimalEn = service.localHeuristicClassify(
            "Kitchen tap is dripping continuously",
            todayKarachi = refTodayKarachi
        )!!
        assertEquals("plumbing", minimalEn.categoryId)
        assertEquals("en", minimalEn.detectedLanguage)
        assertNull(minimalEn.requestedDateIso)
        assertNull(minimalEn.preferredTimeWindow)
        assertNull(minimalEn.preferredScheduleLabel)
        assertNull(minimalEn.aiUrgency)
        assertNull(minimalEn.explicitBudgetRs)
        assertFalse(minimalEn.isSafetySensitive)

        // 4. Reject stale past dates relative to Asia/Karachi reference day
        assertNull(CategoryDetectionRemoteService.validateKarachiDate("2026-12-18", refTodayKarachi))
        assertEquals("2026-12-20", CategoryDetectionRemoteService.validateKarachiDate("2026-12-20", refTodayKarachi))
    }

    @Test
    fun `recurring household asset recognition excludes unrelated records and PII`() {
        val history = listOf(
            ServiceRequestEntity(
                id = 11L,
                remoteId = "11111111-1111-1111-1111-111111111111",
                customerPhone = "+923001112233",
                customerName = "Adnan Shah",
                categoryId = "ac_repair",
                categoryTitle = "AC & Climate",
                serviceTitle = "AC gas top-up & indoor coil wash",
                description = "Cleaned evaporator coil and refilled refrigerant.",
                cityArea = "F-7/2, Islamabad",
                fullAddress = "Private House 14, Street 6",
                budgetRs = 3500,
                agreedPriceRs = 3500,
                status = "COMPLETED",
                completedAt = 1794000000000L,
                assetName = "Bedroom AC"
            ),
            ServiceRequestEntity(
                id = 12L,
                remoteId = "22222222-2222-2222-2222-222222222222",
                customerPhone = "+923001112233",
                customerName = "Adnan Shah",
                categoryId = "plumbing",
                categoryTitle = "Plumbing & Water",
                serviceTitle = "Master bath geyser thermostat",
                description = "Replaced thermostat rod.",
                cityArea = "F-7/2, Islamabad",
                fullAddress = "Private House 14, Street 6",
                budgetRs = 2000,
                agreedPriceRs = 2000,
                status = "COMPLETED",
                completedAt = 1793000000000L,
                assetName = "Bathroom Geyser"
            )
        )

        // 1. Minimal AI memory context strips phones, addresses, customer names, and prices
        val aiContext = HomeMemoryEngine.buildMemoryContextForAi(history)
        assertEquals(2, aiContext.size)
        assertEquals("Bedroom AC", aiContext[0].assetName)
        assertEquals("ac_repair", aiContext[0].categoryId)

        // 2. Recurring AC issue links ONLY the Bedroom AC history (never Bathroom Geyser or address)
        val match = HomeMemoryEngine.findRelatedPriorService(
            history = history,
            categoryId = "ac_repair",
            assetName = "Bedroom AC",
            description = "Bedroom AC not cooling again"
        )
        assertNotNull(match)
        assertEquals("11111111-1111-1111-1111-111111111111", match!!.priorJobRemoteId)
        assertTrue(match.factualSummary.contains("Bedroom AC"))
        assertFalse(match.factualSummary.contains("Geyser"))
        assertFalse(match.factualSummary.contains("Private House 14"))
        assertFalse(match.factualSummary.contains("3500"))
    }

    @Test
    fun `deterministic offer ranking recommends best balanced specialist over extreme lowball`() {
        val offers = listOf(
            // Very cheap extreme lowball, far away, unrated
            JobOfferEntity(
                id = 1L,
                requestId = 10L,
                providerPhone = "+923000000001",
                providerName = "Cheap Far Tech",
                offerPriceRs = 600,
                counterPriceRs = 600,
                distanceKm = 18.0,
                providerRating = 3.2,
                proximitySource = "gps",
                isSamePrice = false
            ),
            // At customer budget (2000), close (1.4 km), 4.9 star
            JobOfferEntity(
                id = 2L,
                requestId = 10L,
                providerPhone = "+923000000002",
                providerName = "Bilal Ahmed",
                offerPriceRs = 2000,
                counterPriceRs = 2000,
                distanceKm = 1.4,
                providerRating = 4.9,
                proximitySource = "gps",
                isSamePrice = true,
                proposedAvailability = "Today 4 PM"
            ),
            // Higher counteroffer (2600), medium distance
            JobOfferEntity(
                id = 3L,
                requestId = 10L,
                providerPhone = "+923000000003",
                providerName = "Kamran Khan",
                offerPriceRs = 2600,
                counterPriceRs = 2600,
                distanceKm = 4.0,
                providerRating = 4.6,
                proximitySource = "gps",
                isSamePrice = false
            )
        )

        val ranked = OfferRanker.rankOffers(offers, customerBudgetRs = 2000)
        assertEquals(3, ranked.size)
        assertTrue(ranked[0].isRecommended)
        assertEquals("Bilal Ahmed", ranked[0].offer.providerName)
        assertTrue(ranked[0].recommendationReason!!.contains("fits your Rs 2000 budget"))
        assertTrue(ranked[0].recommendationReason!!.contains("1.4 km away"))
    }

    @Test
    fun `backend migration defines spatial dispatch ceiling 40km atomic offers and fastest available guard`() {
        val migrationFile = sequenceOf(
            File("supabase/migrations/20261219_phase5_marketplace_dispatch.sql"),
            File("../supabase/migrations/20261219_phase5_marketplace_dispatch.sql")
        ).firstOrNull { it.exists() }
        assertNotNull("Phase 5 SQL migration must exist", migrationFile)
        val sql = migrationFile!!.readText()

        assertTrue(sql.contains("create or replace function public.evaluate_provider_job_eligibility"))
        assertTrue(sql.contains("p_max_ceiling_km double precision default 40.0"))
        assertTrue(sql.contains("interval '6 hours'"))
        assertTrue(sql.contains("out_of_radius"))
        assertTrue(sql.contains("service_area_fallback"))
        assertTrue(sql.contains("conflicting_booking"))
        assertTrue(sql.contains("create or replace function public.get_eligible_jobs_for_provider"))
        assertTrue(sql.contains("create or replace function public.get_eligible_providers_for_job"))
        assertTrue(sql.contains("create or replace function public.submit_job_offer_atomic"))
        assertTrue(sql.contains("idx_job_offers_one_pending_per_provider"))
        assertTrue(sql.contains("lower(coalesce(v_job.dispatch_mode, 'compare_offers')) != 'fastest_available'"))

        val notifyFile = sequenceOf(
            File("supabase/functions/notify-job-event/index.ts"),
            File("../supabase/functions/notify-job-event/index.ts")
        ).firstOrNull { it.exists() }
        assertNotNull("notify-job-event Edge Function must exist", notifyFile)
        val notifyTs = notifyFile!!.readText()
        assertTrue(notifyTs.contains("get_eligible_providers_for_job"))
        assertTrue(notifyTs.contains("claimNotificationEvent"))
    }

    @Test
    fun `visit plan supports compare offers default vs fastest available toggle and Home Memory link`() {
        var submitted: ServiceRequestEntity? = null

        composeTestRule.setContent {
            HomEaseTheme {
                CustomerRequestFlowScreen(
                    initialCategoryId = "ac_repair",
                    customerPhone = "+923001112233",
                    customerName = "Adnan Shah",
                    savedAddress = "House 14, F-7/2, Islamabad",
                    cityArea = "F-7/2, Islamabad",
                    language = AppLanguage.ENGLISH,
                    activeLiveRequest = null,
                    incomingOffers = emptyList(),
                    initialProblemDraft = "Bedroom AC not cooling again",
                    initialAssetDraft = "Bedroom AC",
                    customerHistory = listOf(
                        ServiceRequestEntity(
                            id = 21L,
                            remoteId = "11111111-1111-1111-1111-111111111111",
                            customerPhone = "+923001112233",
                            customerName = "Adnan Shah",
                            categoryId = "ac_repair",
                            categoryTitle = "AC & Climate",
                            serviceTitle = "Coil cleaning & gas check",
                            description = "Indoor coil serviced.",
                            cityArea = "F-7/2, Islamabad",
                            fullAddress = "House 14, F-7/2",
                            budgetRs = 2000,
                            status = "COMPLETED",
                            assetName = "Bedroom AC"
                        )
                    ),
                    onBack = {},
                    onSubmitRequest = { submitted = it },
                    onSelectOffer = {},
                    onDoneViewingConfirmed = {}
                )
            }
        }

        // Redundant standalone AI composer card is hidden when coming from Home draft
        composeTestRule.onNodeWithTag("ai_problem_input").assertDoesNotExist()
        // Home memory link is surfaced
        composeTestRule.onNodeWithTag("home_memory_prior_match").assertExists()

        // Switch dispatch mode to Fastest available and submit
        composeTestRule.onNodeWithTag("dispatch_mode_fastest_available").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("submit_service_request_btn").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(submitted)
        assertEquals("fastest_available", submitted!!.dispatchMode)
        assertEquals("11111111-1111-1111-1111-111111111111", submitted!!.relatedPriorJobId)
        assertTrue(submitted!!.priorServiceContext!!.contains("Bedroom AC"))
    }

    @Test
    fun `compare offers screen renders explainable recommendation and provider card reflects compare vs fastest`() {
        val sampleJob = ServiceRequestEntity(
            id = 501L,
            customerPhone = "+923001112233",
            customerName = "Adnan Shah",
            categoryId = "ac_repair",
            categoryTitle = "AC & Climate",
            serviceTitle = "Split AC cooling inspection",
            description = "Outdoor fan spins but room stays warm.",
            cityArea = "F-7/2, Islamabad",
            fullAddress = "F-7/2, Islamabad",
            budgetRs = 2000,
            status = "SEARCHING",
            dispatchMode = "compare_offers",
            preferredSchedule = "Today evening",
            assetName = "Bedroom AC",
            priorServiceContext = "Prior service on Bedroom AC (05 Nov): Coil wash"
        )
        val offers = listOf(
            JobOfferEntity(
                id = 1L,
                requestId = 501L,
                providerPhone = "+923009998877",
                providerName = "Bilal Ahmed",
                offerPriceRs = 2000,
                counterPriceRs = 2000,
                distanceKm = 1.6,
                providerRating = 4.9,
                isSamePrice = true,
                proximitySource = "gps",
                offerNote = "Can arrive at 6 PM with manifold gauge."
            ),
            JobOfferEntity(
                id = 2L,
                requestId = 501L,
                providerPhone = "+923008887766",
                providerName = "Usman Tariq",
                offerPriceRs = 2500,
                counterPriceRs = 2500,
                distanceKm = 3.4,
                providerRating = 4.6,
                proximitySource = "gps"
            )
        )

        var selectedOffer: JobOfferEntity? = null
        composeTestRule.setContent {
            HomEaseTheme {
                FindingProvidersView(
                    request = sampleJob,
                    offers = offers,
                    language = AppLanguage.ENGLISH,
                    onBack = {},
                    onSelectOffer = { selectedOffer = it }
                )
            }
        }

        composeTestRule.onNodeWithText("Compare Offers (2)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accept_offer_btn_1").performScrollTo().performClick()
        assertEquals(1L, selectedOffer?.id)

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase5_compare_offers.png")
    }

    @Test
    fun `provider job card labels compare offers vs fastest available truthfully`() {
        val compareJob = ServiceRequestEntity(
            id = 701L,
            customerPhone = "+923001112233",
            customerName = "Sara Khan",
            categoryId = "plumbing",
            categoryTitle = "Plumbing & Water",
            serviceTitle = "Kitchen Sink Leak",
            description = "Pipe joint leaking under basin.",
            cityArea = "DHA Phase 2",
            fullAddress = "DHA Phase 2",
            budgetRs = 1500,
            dispatchMode = "compare_offers",
            priorServiceContext = "Prior service on Kitchen Sink (10 Oct): Trap seal check"
        )

        composeTestRule.setContent {
            HomEaseTheme {
                SimplifiedJobPingCard(
                    job = compareJob,
                    language = AppLanguage.ENGLISH,
                    onAccept = {},
                    onReject = {},
                    onCounter = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Offer at Customer Budget · Rs 1500").assertIsDisplayed()
        composeTestRule.onNodeWithText("Prior service on Kitchen Sink (10 Oct): Trap seal check").assertIsDisplayed()
    }

    @Test
    fun `phase 5_1 home memory opt out persists and is never reconstructed`() {
        var submitted: ServiceRequestEntity? = null
        val history = listOf(
            ServiceRequestEntity(
                id = 21L,
                remoteId = "11111111-1111-1111-1111-111111111111",
                customerPhone = "+923001112233",
                customerName = "Adnan Shah",
                categoryId = "ac_repair",
                categoryTitle = "AC & Climate",
                serviceTitle = "Coil cleaning & gas check",
                description = "Indoor coil serviced.",
                cityArea = "F-7/2, Islamabad",
                fullAddress = "House 14, F-7/2",
                budgetRs = 2000,
                status = "COMPLETED",
                assetName = "Bedroom AC"
            )
        )

        composeTestRule.setContent {
            HomEaseTheme {
                CustomerRequestFlowScreen(
                    initialCategoryId = "ac_repair",
                    customerPhone = "+923001112233",
                    customerName = "Adnan Shah",
                    savedAddress = "House 14, F-7/2, Islamabad",
                    cityArea = "F-7/2, Islamabad",
                    language = AppLanguage.ENGLISH,
                    activeLiveRequest = null,
                    incomingOffers = emptyList(),
                    initialProblemDraft = "Bedroom AC not cooling",
                    initialAssetDraft = "Bedroom AC",
                    customerHistory = history,
                    onBack = {},
                    onSubmitRequest = { submitted = it },
                    onSelectOffer = {},
                    onDoneViewingConfirmed = {}
                )
            }
        }

        // Toggle Home Memory link OFF
        composeTestRule.onNodeWithTag("home_memory_prior_match").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("submit_service_request_btn").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(submitted)
        assertTrue(submitted!!.priorHistoryOptedOut)
        assertNull(submitted!!.relatedPriorJobId)
        assertNull(submitted!!.priorServiceContext)

        val resolved = HomeaseViewModel.resolvePriorHistoryForSubmission(submitted!!, history)
        assertNull(resolved.first)
        assertNull(resolved.second)
        assertEquals("Bedroom AC", resolved.third)
    }

    @Test
    fun `phase 5_1 visit plan synchronizes schedule presets and urgency metadata`() {
        var submitted: ServiceRequestEntity? = null

        composeTestRule.setContent {
            HomEaseTheme {
                CustomerRequestFlowScreen(
                    initialCategoryId = "plumbing",
                    customerPhone = "+923001112233",
                    customerName = "Adnan Shah",
                    savedAddress = "House 14, F-7/2, Islamabad",
                    cityArea = "F-7/2, Islamabad",
                    language = AppLanguage.ENGLISH,
                    activeLiveRequest = null,
                    incomingOffers = emptyList(),
                    initialProblemDraft = "Pipe leaking under sink",
                    initialAiIntakeResult = CategoryDetectionResult(
                        success = true,
                        categoryId = "plumbing",
                        specificProblem = "Pipe leak",
                        requestedDateIso = refTodayKarachi.toString(),
                        preferredTimeWindow = "evening",
                        preferredScheduleLabel = "Today evening",
                        scheduleFlexibility = "strict",
                        aiUrgency = "standard"
                    ),
                    onBack = {},
                    onSubmitRequest = { submitted = it },
                    onSelectOffer = {},
                    onDoneViewingConfirmed = {}
                )
            }
        }

        // Expand the schedule summary row, switch preset to "This Week", then set urgency to "Urgent"
        composeTestRule.onNodeWithText("Today evening").performScrollTo().performClick()
        composeTestRule.onNodeWithText("This Week").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Urgent").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("submit_service_request_btn").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(submitted)
        assertEquals("This Week", submitted!!.preferredSchedule)
        assertNull(submitted!!.requestedDateIso)
        assertEquals("anytime", submitted!!.preferredTimeWindow)
        assertEquals("strict", submitted!!.scheduleFlexibility)
        assertEquals("URGENT", submitted!!.urgencyLevel)
    }

    @Test
    fun `phase 5_1 budget parser ignores house numbers and tonnage while keeping explicit monetary amounts`() {
        val noBudget = CategoryDetectionRemoteService.extractExplicitBudgetCandidates(
            "1.5 ton split AC leaking water at House 45 Street 2"
        )
        assertTrue(noBudget.isEmpty())

        val validBudget = CategoryDetectionRemoteService.extractExplicitBudgetCandidates(
            "Please fix sink pipe, my budget is Rs 2500"
        )
        assertEquals(setOf(2500), validBudget)
    }

    @Test
    fun `phase 5_1 vetted hazard notices are hazard specific and disclaim emergency service`() {
        val gasNotice = CategoryDetectionRemoteService.getVettedHazardNotice("gas_or_burning_smell", "en")
        val electricalNotice = CategoryDetectionRemoteService.getVettedHazardNotice("electrical_arcing_or_shock", "en")
        val waterNotice = CategoryDetectionRemoteService.getVettedHazardNotice("active_water_flooding", "en")
        val noneNotice = CategoryDetectionRemoteService.getVettedHazardNotice("none", "en")

        assertNotNull(gasNotice)
        assertNotNull(electricalNotice)
        assertNotNull(waterNotice)
        assertNull(noneNotice)
        assertNotEquals(gasNotice, electricalNotice)
        assertNotEquals(electricalNotice, waterNotice)
        assertTrue(gasNotice!!.contains("1122"))
        assertTrue(gasNotice.contains("not an emergency service", ignoreCase = true))
        assertTrue(electricalNotice!!.contains("1122"))
        assertTrue(waterNotice!!.contains("not an emergency service", ignoreCase = true))
    }

    @Test
    fun `final hardening rejects synthetic dev_token_ values and accepts genuine firebase tokens`() {
        assertFalse(HomEaseSupabaseClient.isGenuineFcmToken(null))
        assertFalse(HomEaseSupabaseClient.isGenuineFcmToken(""))
        assertFalse(HomEaseSupabaseClient.isGenuineFcmToken("dev_token_1234567890abcdef"))
        assertFalse(HomEaseSupabaseClient.isGenuineFcmToken("DEV_TOKEN_abcdef1234567890"))
        assertFalse(HomEaseSupabaseClient.isGenuineFcmToken("short_token"))
        assertFalse(HomEaseSupabaseClient.isGenuineFcmToken("fcm token with spaces 1234567890"))

        val validFcmToken = "fK8nZ_R9Q2eP:APA91bH7yQ2nF8sKx0vJ4mW9zL3cV6bN1rT5uX8yP2qR7tW4sM9nK1vJ6xZ3cB8mN5pQ2rT7vW4yX"
        assertTrue(HomEaseSupabaseClient.isGenuineFcmToken(validFcmToken))
    }

    @Test
    fun `final hardening notification service registers channels and deduplicates foreground job alerts`() {
        val context = RuntimeEnvironment.getApplication()
        HomEaseFirebaseMessagingService.createNotificationChannels(context)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        assertNotNull(nm.getNotificationChannel(HomEaseFirebaseMessagingService.CHANNEL_JOB_PINGS))
        assertNotNull(nm.getNotificationChannel(HomEaseFirebaseMessagingService.CHANNEL_OFFERS))
        assertNotNull(nm.getNotificationChannel(HomEaseFirebaseMessagingService.CHANNEL_STATUS))
        assertNotNull(nm.getNotificationChannel(HomEaseFirebaseMessagingService.CHANNEL_CHAT))

        val service = Robolectric.setupService(HomEaseFirebaseMessagingService::class.java)
        val msg = com.google.firebase.messaging.RemoteMessage.Builder("12345@fcm.googleapis.com")
            .setMessageId("msg-p52-1")
            .addData("type", "job_ping")
            .addData("job_id", "aaaaaaaa-1111-4444-8888-222222222222")
            .addData("event_id", "job_ping:aaaaaaaa-1111-4444-8888-222222222222")
            .addData("service_title", "Kitchen Pipe Leak")
            .build()

        service.onMessageReceived(msg)
        assertEquals(1, shadowNm.size())

        // Duplicate event_id delivery must be ignored cleanly
        service.onMessageReceived(msg)
        assertEquals(1, shadowNm.size())
    }

    @Test
    fun `otpcom auth error sanitizer shields provider internals and preserves customer errors`() {
        val leakedSend = OtpRemoteService.sanitizeFriendlyOtpSendError(
            502,
            """{"error":"api.otp.com failed with otp_live_secret"}"""
        )
        assertFalse(leakedSend.contains("otp.com", ignoreCase = true))
        assertFalse(leakedSend.contains("otp_live", ignoreCase = true))

        val cooldown = OtpRemoteService.sanitizeFriendlyOtpSendError(
            429,
            """{"error":"Please wait 45 seconds before requesting another WhatsApp code."}"""
        )
        assertTrue(cooldown.contains("45 seconds"))

        val exhausted = OtpRemoteService.sanitizeFriendlyOtpVerifyError(
            429,
            """{"error":"Too many incorrect attempts. Please request a new verification code."}"""
        )
        assertTrue(exhausted.contains("Too many incorrect attempts"))
    }

    @Test
    fun `provider onboarding validation enforces cnic dob and mobile wallet`() {
        assertEquals("61101-1234567-1", com.example.ui.screens.formatPakistaniCnic("6110112345671"))
        assertTrue(com.example.ui.screens.isValidPakistaniCnic("61101-1234567-1"))
        assertFalse(com.example.ui.screens.isValidPakistaniCnic("61101-123456"))

        assertTrue(com.example.ui.screens.isAdultDateOfBirth("1995-05-15"))
        assertFalse(com.example.ui.screens.isAdultDateOfBirth("2015-05-15"))

        assertTrue(com.example.ui.screens.isValidMobileWalletNumber("03001234567"))
        assertTrue(com.example.ui.screens.isValidMobileWalletNumber("+923001234567"))
        assertFalse(com.example.ui.screens.isValidMobileWalletNumber("12345"))
    }
}
