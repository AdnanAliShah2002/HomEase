package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.ServiceRequestEntity
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.repository.HomeaseRepository
import com.example.ui.screens.CustomerBookingsView
import com.example.ui.screens.CustomerHomeScreen
import com.example.ui.screens.CustomerMyHomeView
import com.example.ui.screens.CustomerRequestFlowScreen
import com.example.ui.screens.ProviderHomeScreen
import com.example.ui.theme.HomEaseTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class Phase3UiScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleCustomer = UserEntity(
        phone = "+923001112233",
        role = "CUSTOMER",
        name = "Ayesha Khan",
        cityArea = "DHA Phase 5, Lahore"
    )

    private val sampleProvider = UserEntity(
        phone = "+923009998877",
        role = "PROVIDER",
        name = "Bilal Ahmed",
        cityArea = "Gulberg III, Lahore",
        status = "APPROVED",
        isOnline = true,
        categoriesCsv = "ac_repair,electrical",
        avgRating = 4.9,
        totalJobs = 34
    )

    private val activeDiagnosticJob = ServiceRequestEntity(
        id = 101L,
        customerPhone = "+923001112233",
        customerName = "Ayesha Khan",
        categoryId = "ac_repair",
        categoryTitle = "AC & Climate",
        serviceTitle = "Split AC Not Cooling",
        description = "Living room 1.5 ton inverter AC blowing warm air since morning.",
        cityArea = "DHA Phase 5, Lahore",
        fullAddress = "House 14, Street 6, Sector K, DHA Phase 5",
        budgetRs = 2500,
        status = "ARRIVED",
        selectedProviderPhone = "+923009998877",
        selectedProviderName = "Bilal Ahmed",
        agreedPriceRs = 1000,
        bookingType = "diagnostic",
        diagnosticFeeRs = 1000,
        quotedRepairPriceRs = 4500,
        quoteApprovedAt = null,
        urgencyLevel = "URGENT",
        preferredSchedule = "Today, ASAP",
        assetName = "Lounge Inverter AC"
    )

    private val completedMemoryJobs = listOf(
        ServiceRequestEntity(
            id = 201L,
            customerPhone = "+923001112233",
            customerName = "Ayesha Khan",
            categoryId = "ac_repair",
            categoryTitle = "AC & Climate",
            serviceTitle = "Gas Recharge & Filter Clean",
            description = "Inspected indoor coil, cleaned filters, resolved drainage clog.",
            cityArea = "DHA Phase 5, Lahore",
            fullAddress = "House 14, Street 6, Sector K, DHA Phase 5",
            budgetRs = 3500,
            status = "COMPLETED",
            selectedProviderName = "Bilal Ahmed",
            agreedPriceRs = 3500,
            ratingGiven = 5,
            assetName = "Bedroom AC"
        ),
        ServiceRequestEntity(
            id = 202L,
            customerPhone = "+923001112233",
            customerName = "Ayesha Khan",
            categoryId = "plumbing",
            categoryTitle = "Plumbing & Water",
            serviceTitle = "Mixer Valve Replacement",
            description = "Replaced leaking cold water spindle under sink.",
            cityArea = "DHA Phase 5, Lahore",
            fullAddress = "House 14, Street 6, Sector K, DHA Phase 5",
            budgetRs = 1800,
            status = "COMPLETED",
            selectedProviderName = "Usman Tariq",
            agreedPriceRs = 1800,
            ratingGiven = 5,
            assetName = ""
        )
    )

    @Test
    fun phase3_customer_ai_home_screenshot() {
        composeTestRule.setContent {
            HomEaseTheme {
                CustomerHomeScreen(
                    user = sampleCustomer,
                    activeRequests = listOf(activeDiagnosticJob) + completedMemoryJobs,
                    language = AppLanguage.ENGLISH,
                    isGuestMode = false,
                    onToggleRole = {},
                    onToggleLanguage = {},
                    onStartNewRequest = {},
                    onOpenRequestDetails = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("ai_first_home_hero").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cat_card_plumbing").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cat_card_ac_repair").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase3_customer_home.png")
    }

    @Test
    fun phase3_guided_intake_screenshot() {
        composeTestRule.setContent {
            HomEaseTheme {
                CustomerRequestFlowScreen(
                    initialCategoryId = "ac_repair",
                    customerPhone = sampleCustomer.phone,
                    customerName = sampleCustomer.name,
                    savedAddress = "House 14, Street 6, DHA Phase 5",
                    cityArea = "DHA Phase 5, Lahore",
                    language = AppLanguage.ENGLISH,
                    activeLiveRequest = null,
                    incomingOffers = emptyList(),
                    initialProblemDraft = "My AC isn't cooling properly. Can someone fix it tomorrow?",
                    initialAssetDraft = "Bedroom AC",
                    onBack = {},
                    onSubmitRequest = {},
                    onSelectOffer = {},
                    onDoneViewingConfirmed = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("ai_problem_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("submit_service_request_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase3_guided_intake.png")
    }

    @Test
    fun phase3_activity_timeline_screenshot() {
        composeTestRule.setContent {
            HomEaseTheme {
                CustomerBookingsView(
                    allRequests = listOf(activeDiagnosticJob) + completedMemoryJobs,
                    language = AppLanguage.ENGLISH,
                    onRateJob = {},
                    onViewLiveJob = {},
                    onStartNewBooking = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("approve_quote_btn_101").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase3_activity_timeline.png")
    }

    @Test
    fun phase3_my_home_memory_and_asset_link_regression() {
        var linkedAssetResult: Pair<Long, String>? = null

        composeTestRule.setContent {
            HomEaseTheme {
                CustomerMyHomeView(
                    completedJobs = completedMemoryJobs,
                    language = AppLanguage.ENGLISH,
                    onLinkAsset = { job, asset -> linkedAssetResult = job.id to asset },
                    onRequestFollowUp = {},
                    onStartNewBooking = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("my_home_screen").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase3_my_home.png")

        composeTestRule.onNodeWithTag("link_asset_btn_202").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("asset_tag_input").performScrollTo().performTextInput("Kitchen Sink")
        composeTestRule.onNodeWithTag("save_asset_tag_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(202L to "Kitchen Sink", linkedAssetResult)
    }

    @Test
    fun phase3_provider_workspace_screenshot() {
        val incomingPing = ServiceRequestEntity(
            id = 301L,
            customerPhone = "+923001112233",
            customerName = "Saad Malik",
            categoryId = "electrical",
            categoryTitle = "Electrical & Power",
            serviceTitle = "UPS Breaker Tripping",
            description = "Main UPS changeover breaker sparks under AC load.",
            cityArea = "Model Town, Lahore",
            fullAddress = "Block D, Model Town",
            budgetRs = 2000,
            status = "SEARCHING",
            bookingType = "custom_quote",
            urgencyLevel = "URGENT",
            preferredSchedule = "Today Evening",
            assetName = "Home UPS Panel"
        )

        composeTestRule.setContent {
            HomEaseTheme {
                ProviderHomeScreen(
                    provider = sampleProvider,
                    incomingJobs = listOf(incomingPing),
                    activeJob = activeDiagnosticJob,
                    completedJobs = completedMemoryJobs,
                    language = AppLanguage.ENGLISH,
                    onToggleRole = {},
                    onToggleLanguage = {},
                    onToggleOnline = {},
                    onAcceptJob = {},
                    onRejectJob = {},
                    onCounterJob = { _, _, _ -> },
                    onCompleteActiveJob = {},
                    onUpdateProfile = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("provider_active_job_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Work").assertIsDisplayed()
        composeTestRule.onNodeWithText("Jobs").assertIsDisplayed()
        composeTestRule.onNodeWithText("Account").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase3_provider_workspace.png")
    }

    @Test
    fun verify_room_asset_name_and_schedule_persistence() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.serviceRequestDao()
            val id = dao.insertRequest(
                ServiceRequestEntity(
                    customerPhone = "+923001112233",
                    customerName = "Ayesha",
                    categoryId = "ac_repair",
                    categoryTitle = "AC & Climate",
                    serviceTitle = "AC Inspection",
                    description = "Warm air",
                    cityArea = "DHA Lahore",
                    fullAddress = "Street 6",
                    budgetRs = 1500,
                    urgencyLevel = "URGENT",
                    preferredSchedule = "Tomorrow Morning",
                    assetName = ""
                )
            )
            dao.updateJobAssetName(id, "Master Bedroom AC")
            val stored = dao.getRequestById(id)
            assertEquals("URGENT", stored?.urgencyLevel)
            assertEquals("Tomorrow Morning", stored?.preferredSchedule)
            assertEquals("Master Bedroom AC", stored?.assetName)
        } finally {
            db.close()
        }
    }
}
