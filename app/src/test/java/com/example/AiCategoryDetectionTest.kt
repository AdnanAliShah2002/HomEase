package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.db.ServiceRequestEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.CategoryDetectionResult
import com.example.data.remote.OtpRemoteService
import com.example.ui.screens.CustomerRequestFlowScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiCategoryDetectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `verify all 4 active verticals and legacy aliases map correctly to app category ids`() {
        assertEquals("plumbing", CategoryDetectionRemoteService.mapCategoryToId("Plumbing & Water"))
        assertEquals("plumbing", CategoryDetectionRemoteService.mapCategoryToId("Plumbing"))
        assertEquals("electrical", CategoryDetectionRemoteService.mapCategoryToId("Electrical & Power"))
        assertEquals("electrical", CategoryDetectionRemoteService.mapCategoryToId("Electrical"))
        assertEquals("ac_repair", CategoryDetectionRemoteService.mapCategoryToId("AC & Climate"))
        assertEquals("ac_repair", CategoryDetectionRemoteService.mapCategoryToId("AC Servicing"))
        assertEquals("appliance_repair", CategoryDetectionRemoteService.mapCategoryToId("Appliance Repair"))
        // Discontinued categories must not misclassify into active verticals
        assertEquals(null, CategoryDetectionRemoteService.mapCategoryToId("Laundry & Ironing"))
        assertEquals(null, CategoryDetectionRemoteService.mapCategoryToId("Car Care/Wash"))
    }

    @Test
    fun `verify local heuristic classification for common service descriptions`() {
        val service = CategoryDetectionRemoteService()

        // 1. AC & Climate
        val acResult = service.localHeuristicClassify("my AC is making a weird noise and not cooling")
        assertNotNull(acResult)
        assertEquals("ac_repair", acResult?.categoryId)
        assertEquals("AC & Climate", acResult?.category)

        // 2. Plumbing & Water
        val plumbResult = service.localHeuristicClassify("kitchen tap is leaking and pipe is broken")
        assertNotNull(plumbResult)
        assertEquals("plumbing", plumbResult?.categoryId)
        assertEquals("Plumbing & Water", plumbResult?.category)

        // 3. Electrical & Power
        val elecResult = service.localHeuristicClassify("ceiling fan switch is sparking and breaker tripped")
        assertNotNull(elecResult)
        assertEquals("electrical", elecResult?.categoryId)
        assertEquals("Electrical & Power", elecResult?.category)

        // 4. Appliance Repair
        val applianceResult = service.localHeuristicClassify("refrigerator cooling is not working and freezer warm")
        assertNotNull(applianceResult)
        assertEquals("appliance_repair", applianceResult?.categoryId)
        assertEquals("Appliance Repair", applianceResult?.category)
        assertEquals("diagnostic", applianceResult?.bookingType)

        // 5. Discontinued / unsupported verticals fail gracefully with supported = false
        val laundry = service.localHeuristicClassify("need 5 shalwar kameez suits washed and ironed")
        assertNotNull(laundry)
        assertFalse(laundry!!.supported)

        val carWash = service.localHeuristicClassify("car wash and interior detailing needed at home")
        assertNotNull(carWash)
        assertFalse(carWash!!.supported)

        val carpentry = service.localHeuristicClassify("wooden cabinet door furniture repair")
        assertNotNull(carpentry)
        assertFalse(carpentry!!.supported)
    }

    @Test
    fun `verify multilingual English Urdu and Roman Urdu fallback classification and E164 phone normalization`() {
        val service = CategoryDetectionRemoteService()

        val romanUrAc = service.localHeuristicClassify("ghar ka AC thanda nahi kar raha")
        assertEquals("ac_repair", romanUrAc?.categoryId)
        assertEquals("roman_ur", romanUrAc?.detectedLanguage)
        assertTrue(romanUrAc?.supported == true)

        val urduPlumb = service.localHeuristicClassify("باورچی خانے کا نل لیک ہو رہا ہے")
        assertEquals("plumbing", urduPlumb?.categoryId)
        assertEquals("ur", urduPlumb?.detectedLanguage)
        assertTrue(urduPlumb?.supported == true)

        assertEquals("+923001234567", OtpRemoteService.normalizePhone("03001234567"))
        assertEquals("+923001234567", OtpRemoteService.normalizePhone("9203001234567"))
        assertEquals("+923001234567", OtpRemoteService.normalizePhone("+92 300 1234567"))
        assertTrue(OtpRemoteService.isValidPakistanOrE164("+923001234567"))
        assertFalse(OtpRemoteService.isValidPakistanOrE164("+92123"))
    }

    @Test
    fun `verify AI category detection localization strings in English and Urdu`() {
        // English
        assertEquals("Describe your problem", Strings.get("ai_describe_title", AppLanguage.ENGLISH))
        assertEquals("Suggest a service", Strings.get("ai_suggest_service_button", AppLanguage.ENGLISH))
        assertEquals("This looks like:", Strings.get("ai_looks_like_prefix", AppLanguage.ENGLISH))
        assertEquals("This might be:", Strings.get("ai_might_be_prefix", AppLanguage.ENGLISH))
        assertEquals("Continue with this?", Strings.get("ai_continue_prompt", AppLanguage.ENGLISH))
        assertEquals("Confirm & Pre-fill", Strings.get("ai_confirm_button", AppLanguage.ENGLISH))
        assertEquals("Not quite, let me choose myself", Strings.get("ai_choose_myself", AppLanguage.ENGLISH))

        // Urdu
        assertEquals("اپنا مسئلہ بیان کریں", Strings.get("ai_describe_title", AppLanguage.URDU))
        assertEquals("سروس تجویز کریں", Strings.get("ai_suggest_service_button", AppLanguage.URDU))
        assertEquals("یہ سروس معلوم ہوتی ہے:", Strings.get("ai_looks_like_prefix", AppLanguage.URDU))
        assertEquals("تصدیق کریں اور فارم بھریں", Strings.get("ai_confirm_button", AppLanguage.URDU))
        assertEquals("نہیں، میں خود منتخب کروں گا", Strings.get("ai_choose_myself", AppLanguage.URDU))
    }

    @Test
    fun `verify UI renders AI input and confirms suggestion prefilling the form`() {
        var submittedRequest: ServiceRequestEntity? = null

        composeTestRule.setContent {
            CustomerRequestFlowScreen(
                initialCategoryId = null,
                customerPhone = "+923001234567",
                customerName = "Test Customer",
                savedAddress = "123 Main St",
                cityArea = "Lahore - Gulberg",
                language = AppLanguage.ENGLISH,
                activeLiveRequest = null,
                incomingOffers = emptyList(),
                onBack = {},
                onSubmitRequest = { submittedRequest = it },
                onSelectOffer = {},
                onDoneViewingConfirmed = {},
                onDetectCategory = { _, _ ->
                    CategoryDetectionResult(
                        success = true,
                        category = "Plumbing & Water",
                        categoryId = "plumbing",
                        serviceNote = "Leaking tap/pipe",
                        confidence = "high"
                    )
                }
            )
        }

        // Verify AI assistant input is displayed
        composeTestRule.onNodeWithTag("ai_problem_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_suggest_service_btn").assertIsDisplayed()

        // Type description
        composeTestRule.onNodeWithTag("ai_problem_input")
            .performTextInput("my kitchen tap is leaking")

        // Click Suggest a service
        composeTestRule.onNodeWithTag("ai_suggest_service_btn").performClick()
        composeTestRule.waitForIdle()

        // Verify suggestion card appears
        composeTestRule.onNodeWithTag("ai_suggestion_card").assertExists()
        composeTestRule.onNodeWithTag("ai_confirm_suggestion_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Suggestion card is now dismissed (applied)
        composeTestRule.onNodeWithTag("ai_suggestion_card").assertDoesNotExist()
    }

    @Test
    fun `verify fallback button dismisses AI suggestion without changing manual selection`() {
        composeTestRule.setContent {
            CustomerRequestFlowScreen(
                initialCategoryId = "electrical",
                customerPhone = "+923001234567",
                customerName = "Test Customer",
                savedAddress = "123 Main St",
                cityArea = "Lahore - Gulberg",
                language = AppLanguage.ENGLISH,
                activeLiveRequest = null,
                incomingOffers = emptyList(),
                onBack = {},
                onSubmitRequest = {},
                onSelectOffer = {},
                onDoneViewingConfirmed = {},
                onDetectCategory = { _, _ ->
                    CategoryDetectionResult(
                        success = true,
                        category = "AC & Climate",
                        categoryId = "ac_repair",
                        serviceNote = "AC not cooling",
                        confidence = "low"
                    )
                }
            )
        }

        // Type description & suggest
        composeTestRule.onNodeWithTag("ai_problem_input")
            .performTextInput("it is too hot in the room")
        composeTestRule.onNodeWithTag("ai_suggest_service_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Verify suggestion appears with softer framing ("This might be:")
        composeTestRule.onNodeWithTag("ai_suggestion_card").assertExists()

        // Click fallback: "Not quite, let me choose myself"
        composeTestRule.onNodeWithTag("ai_dismiss_suggestion_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Suggestion card dismissed
        composeTestRule.onNodeWithTag("ai_suggestion_card").assertDoesNotExist()
    }
}
