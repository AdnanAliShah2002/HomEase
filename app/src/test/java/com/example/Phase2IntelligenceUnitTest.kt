package com.example

import android.app.Application
import com.example.data.remote.CategoryDetectionRemoteService
import com.example.data.remote.ConciergeActionLevel
import com.example.data.remote.ConciergeActionType
import com.example.data.remote.ConciergeDraftPlan
import com.example.data.remote.ConciergeRemoteService
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.ArrayDeque

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Phase2IntelligenceUnitTest {

    @Test
    fun `action registry strictly separates read-only prep and consequential levels`() {
        val level1 = ConciergeActionType.entries.filter { it.level == ConciergeActionLevel.READ_ONLY }
        val level2 = ConciergeActionType.entries.filter { it.level == ConciergeActionLevel.PREPARATION }
        val level3 = ConciergeActionType.entries.filter { it.level == ConciergeActionLevel.CONSEQUENTIAL }
        assertEquals(15, level1.size)
        assertEquals(16, level2.size)
        assertEquals(14, level3.size)
        assertTrue(level3.map { it.wireName }.containsAll(listOf(
            "submit_service_request",
            "accept_job_offer",
            "approve_diagnostic_quote",
            "cancel_booking",
            "reschedule_booking"
        )))
    }

    @Test
    fun `multilingual intake preserves corrections across turns and maps to visit plan`() {
        val detector = CategoryDetectionRemoteService()
        val ref = LocalDate.of(2026, 12, 21)

        val en = CategoryDetectionRemoteService.extractStructuredSignals(
            description = "Find me a plumber tomorrow morning under Rs 1500",
            todayKarachi = ref
        )
        assertEquals("2026-12-22", en.requestedDateIso)
        assertEquals("morning", en.preferredTimeWindow)
        assertEquals(1500, en.explicitBudgetRs)

        val ur = detector.localHeuristicClassify("میرا اے سی ٹھنڈا نہیں کر رہا، کل شام کاریگر بھیج دیں", ref)
        assertNotNull(ur)
        assertEquals("ac_repair", ur!!.categoryId)
        assertEquals("ur", ur.detectedLanguage)

        val draft = ConciergeDraftPlan(
            categoryId = "ac_repair",
            categoryTitle = "AC & Climate",
            specificProblem = "Bedroom AC not cooling",
            assetName = "Bedroom AC",
            bookingType = "diagnostic",
            requestedDateIso = "2026-12-22",
            preferredTimeWindow = "evening",
            preferredScheduleLabel = "Tue, Dec 22, Evening",
            explicitBudgetRs = 2000,
            relatedPriorJobId = "11111111-1111-1111-1111-111111111111"
        )
        val converted = draft.toDetectionResult()
        assertEquals("ac_repair", converted.categoryId)
        assertEquals("Bedroom AC", converted.assetName)
        assertEquals(2000, converted.explicitBudgetRs)
        assertTrue(converted.isRecurringIssue)
    }

    @Test
    fun `concierge remote service handles streaming history confirmation tampering and quota fallback`() = runBlocking {
        data class StubHttpResponse(val status: Int, val contentType: String, val body: String)
        val queue = ArrayDeque<StubHttpResponse>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/functions/v1/ai-concierge") { exchange ->
            exchange.requestBody.readBytes()
            val next = synchronized(queue) { queue.removeFirst() }
            val bytes = next.body.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", next.contentType)
            exchange.sendResponseHeaders(next.status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val service = ConciergeRemoteService(baseUrl = baseUrl, anonKey = "test-anon")

            val ssePayload = """
                event: status
                data: {"status":"Checking your Home Memory"}

                event: delta
                data: {"text":"I prepared your request "}

                event: delta
                data: {"text":"for tomorrow evening with budget Rs 2,000."}

                event: complete
                data: {"success":true,"conversation":{"id":"conv-1","active_draft":{"category_id":"ac_repair","category_title":"AC & Climate","specific_problem":"AC cooling fix","asset_name":"Bedroom AC","explicit_budget_rs":2000,"preferred_schedule_label":"Tomorrow Evening"}},"assistant_message":{"id":"m1","role":"assistant","content":"I prepared your request for tomorrow evening with budget Rs 2,000.","structured_cards":{"draft":{"category_id":"ac_repair","specific_problem":"AC cooling fix","explicit_budget_rs":2000}}},"pending_confirmation":{"id":"conf-1","conversation_id":"conv-1","action_name":"submit_service_request","payload_hash":"hash123","status":"pending","expires_at":"2099-01-01T00:00:00Z","payload":{"service_title":"AC cooling fix","preferred_schedule":"Tomorrow Evening","full_address":"House 14 Block K","budget_rs":2000}},"actions_enabled":true}

            """.trimIndent()
            queue.addLast(StubHttpResponse(200, "text/event-stream", ssePayload))

            val statuses = mutableListOf<String>()
            val deltas = mutableListOf<String>()
            val turnRes = service.sendTurn(
                message = "Wohi bedroom wala, budget 2000 tak hai",
                conversationId = null,
                cityArea = "Lahore - Gulberg",
                fullAddress = "House 14 Block K",
                lat = 31.52,
                lng = 74.35,
                language = "en",
                idempotencyKey = "turn-1",
                accessTokenProvider = { "valid-user-jwt" },
                onStatusUpdate = { statuses.add(it) },
                onStreamDelta = { deltas.add(it) }
            )
            assertTrue(turnRes.success)
            assertEquals("conv-1", turnRes.conversationId)
            assertEquals(listOf("Checking your Home Memory"), statuses)
            assertTrue(deltas.last().contains("Rs 2,000"))
            assertNotNull(turnRes.pendingConfirmation)
            assertEquals("submit_service_request", turnRes.pendingConfirmation?.actionName)
            assertEquals(2000, turnRes.pendingConfirmation?.primaryAmountRs)

            queue.addLast(StubHttpResponse(409, "application/json", """{"success":false,"error":"Confirmation expired or offer changed."}"""))
            val staleRes = service.confirmAction(turnRes.pendingConfirmation!!, "idemp-1") { "valid-user-jwt" }
            assertFalse(staleRes.success)
            assertTrue(staleRes.error!!.contains("expired"))

            queue.addLast(StubHttpResponse(200, "application/json", """{"success":true,"idempotent_replay":true,"assistant_message":"Confirmed!","result":{"action":"submit_service_request","job":{"id":"job-999"}}}"""))
            val okRes = service.confirmAction(turnRes.pendingConfirmation!!, "idemp-2") { "valid-user-jwt" }
            assertTrue(okRes.success)
            assertTrue(okRes.idempotentReplay)
            assertEquals("job-999", okRes.createdJobId)

            queue.addLast(StubHttpResponse(429, "application/json", """{"success":false,"fallback_to_manual":true,"error_code":"daily_user_limit","error":"Daily limit reached."}"""))
            val quotaRes = service.sendTurn(
                message = "Help me",
                conversationId = "conv-1",
                cityArea = null,
                fullAddress = null,
                lat = null,
                lng = null,
                language = "en",
                idempotencyKey = "turn-2",
                accessTokenProvider = { "valid-user-jwt" }
            )
            assertFalse(quotaRes.success)
            assertTrue(quotaRes.fallbackToManual)
            assertEquals("daily_user_limit", quotaRes.errorCode)

            queue.addLast(StubHttpResponse(200, "application/json", """{"success":true,"conversation":{"id":"conv-1","active_draft":{"category_id":"ac_repair","explicit_budget_rs":2000}},"messages":[{"id":"m1","role":"user","content":"Hi"},{"id":"m2","role":"assistant","content":"Hello"}],"ai_enabled":true,"actions_enabled":false}"""))
            val histRes = service.loadHistory(null) { "valid-user-jwt" }
            assertTrue(histRes.success)
            assertEquals(2, histRes.messages.size)
            assertEquals("conv-1", histRes.conversationId)
            assertFalse(histRes.actionsEnabled)
        } finally {
            server.stop(0)
        }
    }
}
