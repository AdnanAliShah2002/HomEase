package com.example

import android.app.Application
import com.example.data.remote.ConciergeActionLevel
import com.example.data.remote.ConciergeActionType
import com.example.data.remote.ConciergeRemoteService
import com.example.data.remote.SpokenBidPriceParser
import com.example.voice.ConfirmationGateDecision
import com.example.voice.SpokenConfirmationGate
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Phase5ProviderCopilotTests {

    @Test
    fun providerActionRegistryLevelsAreStrictAndComplete() {
        val readOnly = listOf(
            "provider_get_dashboard_summary",
            "provider_get_eligible_jobs",
            "provider_explain_job",
            "provider_get_my_offers",
            "provider_get_assigned_jobs",
            "provider_explain_onboarding_status",
            "provider_suggest_bid_range"
        )
        val prep = listOf(
            "provider_prepare_offer",
            "provider_prepare_withdraw_offer",
            "provider_prepare_accept_instant",
            "provider_prepare_availability_change",
            "provider_prepare_job_status_update",
            "provider_prepare_diagnostic_quote",
            "provider_prepare_cancel_booking"
        )
        val exec = listOf(
            "provider_submit_offer",
            "provider_withdraw_offer",
            "provider_accept_instant_job",
            "provider_update_availability",
            "provider_advance_job_status",
            "provider_submit_diagnostic_quote",
            "provider_cancel_booking"
        )
        readOnly.forEach { assertEquals(ConciergeActionLevel.READ_ONLY, ConciergeActionType.fromWire(it)?.level) }
        prep.forEach { assertEquals(ConciergeActionLevel.PREPARATION, ConciergeActionType.fromWire(it)?.level) }
        exec.forEach { assertEquals(ConciergeActionLevel.CONSEQUENTIAL, ConciergeActionType.fromWire(it)?.level) }
        assertNull(ConciergeActionType.fromWire("approve_self_provider_account"))
    }

    @Test
    fun spokenBidPriceParserHandlesUrduRomanUrduAndOutliers() {
        assertEquals(1500, SpokenBidPriceParser.parsePkrAmount("pandrah sau rupay offer karo"))
        assertEquals(2500, SpokenBidPriceParser.parsePkrAmount("pachees sau"))
        assertEquals(2000, SpokenBidPriceParser.parsePkrAmount("do hazaar"))
        assertEquals(1500, SpokenBidPriceParser.parsePkrAmount("dedh hazaar"))
        assertEquals(1800, SpokenBidPriceParser.parsePkrAmount("Rs. 1,800"))
        assertEquals(1500, SpokenBidPriceParser.parsePkrAmount("۱۵۰۰ روپے"))
        assertNull(SpokenBidPriceParser.parsePkrAmount("kaam dikhao"))

        assertTrue(SpokenBidPriceParser.isOutlierAgainstBudget(150, 1500))
        assertTrue(SpokenBidPriceParser.isOutlierAgainstBudget(15000, 1500))
        assertFalse(SpokenBidPriceParser.isOutlierAgainstBudget(1400, 1500))
        assertFalse(SpokenBidPriceParser.isOutlierAgainstBudget(1800, 1500))
    }

    @Test
    fun providerCardsAndConfirmationsParseCleanly() {
        val service = ConciergeRemoteService()
        val json = JSONObject(
            """
            {
              "success": true,
              "assistant_role": "provider",
              "actions_enabled": true,
              "conversation": { "id": "prov-conv-1" },
              "assistant_message": {
                "id": "m-p1",
                "role": "assistant",
                "content": "Aapke liye Rs 1,500 ki offer tayyar hai.",
                "structured_cards": {
                  "provider_dashboard": {
                    "has_provider_profile": true,
                    "verification_status": "approved",
                    "is_approved": true,
                    "is_online": true,
                    "avg_rating": 4.8,
                    "rating_count": 12,
                    "offers": { "pending_count": 2 },
                    "schedule": { "today_assigned_count": 1, "completed_count": 9, "eligible_opportunities_count": 3 },
                    "earnings": {
                      "completed_agreed_value_rs": 16500,
                      "awaiting_confirmation_value_rs": 1500,
                      "active_pipeline_value_rs": 2000,
                      "recorded_in_app_payments_rs": 0,
                      "payment_status_summary": "agreed_value_only_no_inapp_settlement_ledger"
                    }
                  },
                  "provider_opportunities": [
                    {
                      "id": "job-101",
                      "category_id": "electrical",
                      "service_title": "Breaker Box Inspection",
                      "city_area": "Islamabad - Banigala",
                      "budget_rs": 1500,
                      "distance_km": 1.8,
                      "match_reason": "1.8 km straight-line · Budget Rs 1500 · Today"
                    }
                  ]
                }
              },
              "pending_confirmation": {
                "id": "conf-prov-1",
                "conversation_id": "prov-conv-1",
                "action_name": "provider_submit_offer",
                "payload_hash": "abc123",
                "target_job_id": "job-101",
                "status": "pending",
                "expires_at": "2026-12-21T10:00:00Z",
                "payload": {
                  "job_id": "job-101",
                  "service_title": "Breaker Box Inspection",
                  "city_area": "Islamabad - Banigala",
                  "customer_budget_rs": 1500,
                  "offer_price_rs": 1500,
                  "is_revision": false
                }
              }
            }
            """.trimIndent()
        )
        val parsed = service.parseTurnJson(json)
        assertTrue(parsed.success)
        assertEquals("provider", parsed.assistantRole)
        val cards = parsed.assistantMessage?.cards
        assertNotNull(cards)
        assertEquals(16500L, cards?.providerDashboard?.earnings?.completedAgreedValueRs)
        assertEquals(0L, cards?.providerDashboard?.earnings?.recordedInAppPaymentsRs)
        assertEquals("agreed_value_only_no_inapp_settlement_ledger", cards?.providerDashboard?.earnings?.paymentStatusSummary)
        assertEquals(1, cards?.providerOpportunities?.size)
        assertEquals("job-101", cards?.providerOpportunities?.first()?.id)
        val conf = parsed.pendingConfirmation
        assertNotNull(conf)
        assertEquals(ConciergeActionType.PROVIDER_SUBMIT_OFFER, conf?.actionType)
        assertEquals(1500, conf?.primaryAmountRs)

        // Verify voice confirmation gate allows explicit confirm & rejects rejection
        assertTrue(
            SpokenConfirmationGate.evaluate("haan confirm karo", conf, spokenReadbackCompleted = true, ttsCurrentlySpeaking = false, actionsEnabled = true, elapsedSinceReadbackMs = 500)
                is ConfirmationGateDecision.Confirmed
        )
        assertTrue(
            SpokenConfirmationGate.evaluate("nahi cancel", conf, spokenReadbackCompleted = true, ttsCurrentlySpeaking = false, actionsEnabled = true, elapsedSinceReadbackMs = 500)
                is ConfirmationGateDecision.Cancelled
        )
    }

    @Test
    fun providerCopilotRequestsSendRoleAndRespectKillSwitch() = runBlocking {
        val queue = ArrayDeque<Pair<Int, String>>()
        val capturedBodies = mutableListOf<JSONObject>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/functions/v1/ai-concierge") { exchange ->
            val rawReq = String(exchange.requestBody.readBytes(), StandardCharsets.UTF_8)
            synchronized(capturedBodies) { capturedBodies.add(JSONObject(rawReq)) }
            val (status, respBody) = synchronized(queue) { queue.removeFirst() }
            val bytes = respBody.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            queue.addLast(
                503 to """{"success":false,"fallback_to_manual":true,"error_code":"provider_copilot_disabled","error":"Provider Copilot is paused by operations."}"""
            )
            queue.addLast(
                200 to """{"success":true,"assistant_role":"provider","provider_copilot_enabled":false,"provider_copilot_actions_enabled":false,"messages":[]}"""
            )
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val service = ConciergeRemoteService(baseUrl = baseUrl, anonKey = "test-anon")
            val killedTurn = service.sendTurn(
                message = "Mere aas paas kaam dikhao",
                conversationId = null,
                cityArea = "Banigala",
                fullAddress = null,
                lat = null,
                lng = null,
                language = "ur",
                idempotencyKey = "p-idemp-1",
                inputModality = "voice",
                assistantRole = "provider",
                accessTokenProvider = { "valid-provider-jwt" }
            )
            assertFalse(killedTurn.success)
            assertTrue(killedTurn.fallbackToManual)
            assertEquals("provider_copilot_disabled", killedTurn.errorCode)

            assertEquals("provider", capturedBodies[0].getString("assistant_role"))
            assertEquals("voice", capturedBodies[0].getString("input_modality"))

            val hist = service.loadHistory(conversationId = null, assistantRole = "provider") { "valid-provider-jwt" }
            assertTrue(hist.success)
            assertEquals("provider", hist.assistantRole)
            assertFalse(hist.providerCopilotEnabled)
            assertFalse(hist.providerCopilotActionsEnabled)
            assertEquals("provider", capturedBodies[1].getString("assistant_role"))
        } finally {
            server.stop(0)
        }
    }
}
