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
import com.example.data.remote.CategoryDetectionResult
import com.example.ui.screens.CustomerBookingsView
import com.example.ui.screens.CustomerHomeScreen
import com.example.ui.screens.CustomerMyHomeView
import com.example.ui.screens.CustomerRequestFlowScreen
import com.example.ui.screens.FindingProvidersView
import com.example.ui.screens.ProviderHomeScreen
import com.example.ui.screens.RepairQuoteReviewScreen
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
class Phase4UiScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleCustomer = UserEntity(
        phone = "+923001112233",
        role = "CUSTOMER",
        name = "Adnan Shah",
        cityArea = "F-7/2, Islamabad"
    )

    private val sampleProvider = UserEntity(
        phone = "+923009998877",
        role = "PROVIDER",
        name = "Bilal Ahmed",
        cityArea = "G-11/3, Islamabad",
        status = "APPROVED",
        isOnline = true,
        categoriesCsv = "ac_repair,electrical",
        avgRating = 4.9,
        totalJobs = 34
    )

    private val activeDiagnosticJob = ServiceRequestEntity(
        id = 101L,
        customerPhone = "+923001112233",
        customerName = "Adnan Shah",
        categoryId = "ac_repair",
        categoryTitle = "AC & Climate",
        serviceTitle = "Split AC Not Cooling",
        description = "Clean the blocked cooling coil",
        cityArea = "F-7/2, Islamabad",
        fullAddress = "House 14, Street 6, F-7/2, Islamabad",
        budgetRs = 400,
        status = "ARRIVED",
        selectedProviderPhone = "+923009998877",
        selectedProviderName = "Bilal Ahmed",
        agreedPriceRs = 400,
        bookingType = "diagnostic",
        diagnosticFeeRs = 400,
        quotedRepairPriceRs = 2400,
        quoteApprovedAt = null,
        urgencyLevel = "STANDARD",
        preferredSchedule = "Sun 20 Dec · 10 am – 1 pm",
        assetName = "Bedroom AC"
    )

    private val completedMemoryJobs = listOf(
        ServiceRequestEntity(
            id = 201L,
            customerPhone = "+923001112233",
            customerName = "Adnan Shah",
            categoryId = "ac_repair",
            categoryTitle = "AC & Climate",
            serviceTitle = "AC inspection",
            description = "Inspected indoor coil, cleaned filters, resolved drainage clog.",
            cityArea = "F-7/2, Islamabad",
            fullAddress = "House 14, Street 6, F-7/2, Islamabad",
            budgetRs = 400,
            status = "COMPLETED",
            selectedProviderName = "Bilal Ahmed",
            agreedPriceRs = 400,
            ratingGiven = 5,
            assetName = "Bedroom AC"
        ),
        ServiceRequestEntity(
            id = 202L,
            customerPhone = "+923001112233",
            customerName = "Adnan Shah",
            categoryId = "appliance_repair",
            categoryTitle = "Appliance Repair",
            serviceTitle = "Washing machine repair",
            description = "Replaced faulty drain pump motor.",
            cityArea = "F-7/2, Islamabad",
            fullAddress = "House 14, Street 6, F-7/2, Islamabad",
            budgetRs = 1800,
            status = "COMPLETED",
            selectedProviderName = "Usman Tariq",
            agreedPriceRs = 1800,
            ratingGiven = 5,
            assetName = ""
        )
    )

    @Test
    fun phase4_customer_idle_concierge_home_screenshot() {
        composeTestRule.setContent {
            HomEaseTheme {
                CustomerHomeScreen(
                    user = sampleCustomer,
                    activeRequests = emptyList(),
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
        composeTestRule.onNodeWithTag("cat_card_plumbing").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("cat_card_ac_repair").performScrollTo().assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_customer_home.png")
    }

    @Test
    @Config(qualifiers = "w340dp-h740dp-xhdpi", sdk = [34])
    fun phase4_customer_urdu_rtl_small_screen_screenshot() {
        composeTestRule.setContent {
            HomEaseTheme {
                CustomerHomeScreen(
                    user = sampleCustomer.copy(cityArea = "اسلام آباد"),
                    activeRequests = emptyList(),
                    language = AppLanguage.URDU,
                    isGuestMode = true,
                    onToggleRole = {},
                    onToggleLanguage = {},
                    onStartNewRequest = {},
                    onOpenRequestDetails = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("ai_first_home_hero").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_customer_urdu_rtl.png")
        composeTestRule.onNodeWithTag("cat_card_ac_repair").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun phase4_visit_plan_screenshot() {
        composeTestRule.setContent {
            HomEaseTheme {
                CustomerRequestFlowScreen(
                    initialCategoryId = "ac_repair",
                    customerPhone = sampleCustomer.phone,
                    customerName = sampleCustomer.name,
                    savedAddress = "F-7/2, Islamabad",
                    cityArea = "F-7/2, Islamabad",
                    language = AppLanguage.ENGLISH,
                    activeLiveRequest = null,
                    incomingOffers = emptyList(),
                    initialProblemDraft = "Bedroom ka AC thanda nahi kar raha, kal aa sakte hain?",
                    initialAssetDraft = "Bedroom AC",
                    initialAiIntakeResult = CategoryDetectionResult(
                        success = true,
                        category = "AC & Climate",
                        categoryId = "ac_repair",
                        serviceNote = "AC isn't cooling",
                        confidence = "high",
                        bookingType = "diagnostic"
                    ),
                    onBack = {},
                    onSubmitRequest = {},
                    onSelectOffer = {},
                    onDoneViewingConfirmed = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("submit_service_request_btn").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_visit_plan.png")
    }

    @Test
    fun phase4_matching_and_active_visit_screenshots() {
        composeTestRule.setContent {
            HomEaseTheme {
                FindingProvidersView(
                    request = activeDiagnosticJob.copy(status = "SEARCHING"),
                    offers = emptyList(),
                    language = AppLanguage.ENGLISH,
                    onBack = {},
                    onSelectOffer = {}
                )
            }
        }

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_matching_view.png")
    }

    @Test
    fun phase4_activity_and_quote_approval_screenshots() {
        var approvedJobId: Long? = null

        composeTestRule.setContent {
            HomEaseTheme {
                RepairQuoteReviewScreen(
                    job = activeDiagnosticJob,
                    language = AppLanguage.ENGLISH,
                    onBack = {},
                    onApprove = { approvedJobId = activeDiagnosticJob.id }
                )
            }
        }

        composeTestRule.onNodeWithTag("approve_quote_confirm_btn_101").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rs 2,400").assertIsDisplayed()
        composeTestRule.onNodeWithText("Approving confirms agreed repair price of Rs 2,400 (separate from inspection fee).").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_quote_approval.png")

        composeTestRule.onNodeWithTag("approve_quote_confirm_btn_101").performClick()
        assertEquals(101L, approvedJobId)
    }

    @Test
    fun phase4_activity_list_screenshot() {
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
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_activity_timeline.png")
    }

    @Test
    fun phase4_my_home_memory_and_asset_link_regression() {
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
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_my_home.png")

        composeTestRule.onNodeWithTag("link_asset_btn_202").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("asset_tag_input").performScrollTo().performTextInput("Laundry Room Washer")
        composeTestRule.onNodeWithTag("save_asset_tag_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(202L to "Laundry Room Washer", linkedAssetResult)
    }

    @Test
    fun phase4_provider_workspace_screenshot() {
        val incomingPing = ServiceRequestEntity(
            id = 301L,
            customerPhone = "+923001112233",
            customerName = "Saad Malik",
            categoryId = "electrical",
            categoryTitle = "Electrical & Power",
            serviceTitle = "UPS Breaker Tripping",
            description = "Main UPS changeover breaker sparks under AC load.",
            cityArea = "F-10, Islamabad",
            fullAddress = "Street 12, F-10/2, Islamabad",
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
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/phase4_provider_workspace.png")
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
                    customerName = "Adnan",
                    categoryId = "ac_repair",
                    categoryTitle = "AC & Climate",
                    serviceTitle = "AC Inspection",
                    description = "Warm air",
                    cityArea = "F-7/2, Islamabad",
                    fullAddress = "Street 6",
                    budgetRs = 400,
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
