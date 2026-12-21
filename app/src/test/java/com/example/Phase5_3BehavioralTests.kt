package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.BookingHttpException
import com.example.data.remote.BookingIdempotencyStore
import com.example.data.remote.HomEaseSupabaseClient
import com.example.data.remote.SharedPrefsIdempotencyStore
import com.example.data.remote.SupabaseSession
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase5_3BehavioralTests {

    private fun fakeJwtWithFutureExp(): String {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val futureExp = (System.currentTimeMillis() / 1000L) + 3600L
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"cust-1","exp":$futureExp}""".toByteArray())
        return "$header.$payload.sig"
    }

    @Test
    fun `booking idempotency key survives lost HTTP response retry and simulated Android process restart`() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "test_idemp_${System.nanoTime()}"
        val prefs1 = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs1.edit().clear().commit()

        var seq = 0
        val ids = listOf(
            "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa1",
            "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2"
        )
        val storeProcess1 = BookingIdempotencyStore(SharedPrefsIdempotencyStore(prefs1)) { ids[seq++] }

        val sig = BookingIdempotencyStore.computeSignature(
            categoryId = "plumbing",
            serviceTitle = "Kitchen Sink Leak",
            fullAddress = "House 9, Banigala",
            budgetRs = 1800,
            dispatchMode = "compare_offers",
            bookingType = "custom_quote",
            smartBookingMaxRs = 1800
        )

        val keyAttempt1 = storeProcess1.resolveOrCreateKey("cust-1", sig)
        assertEquals("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa1", keyAttempt1)

        // Simulated server commits on attempt 1 then drops TCP stream before client reads response;
        // attempt 2 (after process restart!) replays the exact same p_client_request_id -> single DB job!
        val serverCommits = AtomicInteger(0)
        val committedByClientKey = LinkedHashMap<String, String>()
        val capturedRequestKeys = mutableListOf<String>()

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buf = Buffer()
                req.body?.writeTo(buf)
                val reqJson = JSONObject(buf.readUtf8())
                val clientKey = reqJson.getString("p_client_request_id")
                capturedRequestKeys.add(clientKey)

                val replay = committedByClientKey.containsKey(clientKey)
                val jobId = committedByClientKey.getOrPut(clientKey) {
                    serverCommits.incrementAndGet()
                    "99999999-9999-4999-8999-999999999999"
                }

                if (!replay) {
                    // Simulate lost HTTP response AFTER server committed
                    throw IOException("Simulated connection drop after server commit")
                }

                val respBody = JSONObject().apply {
                    put("idempotent_replay", true)
                    put("job_id", jobId)
                    put("smart_booking", JSONObject().apply {
                        put("policy", JSONObject().apply {
                            put("id", "77777777-7777-4777-8777-777777777777")
                            put("job_id", jobId)
                            put("status", "active")
                            put("max_price_rs", 1800)
                        })
                        put("execution", JSONObject().apply { put("executed", false) })
                    })
                }.toString()

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(respBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val clientProcess1 = HomEaseSupabaseClient(
            context = null,
            httpClientOverride = mockHttp,
            initialSession = SupabaseSession(
                userId = "cust-1",
                phone = "+923001112233",
                accessToken = fakeJwtWithFutureExp(),
                role = "customer"
            )
        )

        val attempt1 = clientProcess1.createJobWithSmartBooking(
            customerPhone = "+923001112233",
            customerName = "Test Customer",
            category = "Plumbing & Water",
            categoryId = "plumbing",
            serviceTitle = "Kitchen Sink Leak",
            description = "Leaking pipe",
            cityArea = "Banigala",
            fullAddress = "House 9, Banigala",
            budgetRs = 1800,
            clientRequestId = keyAttempt1
        )
        assertTrue(attempt1.isFailure)
        assertEquals("Server must have committed booking before connection drop", 1, serverCommits.get())
        assertTrue(BookingIdempotencyStore.isRetryableSubmissionFailure(attempt1.exceptionOrNull()))
        assertNotNull("Key must remain persisted after network drop", storeProcess1.peekPendingSubmission("cust-1"))

        // Simulate OS process restart: brand new BookingIdempotencyStore reading persisted SharedPreferences
        val prefs2 = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val storeProcess2 = BookingIdempotencyStore(SharedPrefsIdempotencyStore(prefs2)) { ids[seq++] }
        val keyAfterRestart = storeProcess2.resolveOrCreateKey("cust-1", sig)
        assertEquals("Restarted process must reuse persisted idempotency key", keyAttempt1, keyAfterRestart)

        val clientProcess2 = HomEaseSupabaseClient(
            context = null,
            httpClientOverride = mockHttp,
            initialSession = SupabaseSession(
                userId = "cust-1",
                phone = "+923001112233",
                accessToken = fakeJwtWithFutureExp(),
                role = "customer"
            )
        )

        val attempt2 = clientProcess2.createJobWithSmartBooking(
            customerPhone = "+923001112233",
            customerName = "Test Customer",
            category = "Plumbing & Water",
            categoryId = "plumbing",
            serviceTitle = "Kitchen Sink Leak",
            description = "Leaking pipe",
            cityArea = "Banigala",
            fullAddress = "House 9, Banigala",
            budgetRs = 1800,
            clientRequestId = keyAfterRestart
        )
        assertTrue("Retry after restart should converge cleanly", attempt2.isSuccess)
        assertEquals("99999999-9999-4999-8999-999999999999", attempt2.getOrThrow().first)
        assertEquals("Server must commit strictly once across lost response + retry", 1, serverCommits.get())
        assertEquals(listOf(keyAttempt1, keyAttempt1), capturedRequestKeys)

        storeProcess2.clearKey("cust-1")
        assertNull(storeProcess2.peekPendingSubmission("cust-1"))

        // Subsequent distinct booking generates a fresh key
        val sigNext = BookingIdempotencyStore.computeSignature(
            categoryId = "electrical",
            serviceTitle = "Switchboard Fix",
            fullAddress = "House 9, Banigala",
            budgetRs = 1200,
            dispatchMode = "compare_offers"
        )
        val keyNext = storeProcess2.resolveOrCreateKey("cust-1", sigNext)
        assertNotEquals(keyAttempt1, keyNext)
    }

    @Test
    fun `changed scheduling preferences during booking retry generate a fresh idempotency key`() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val prefs = appContext.getSharedPreferences("test_sched_change_${System.nanoTime()}", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        var seq = 0
        val ids = listOf(
            "11111111-1111-4111-8111-111111110001",
            "22222222-2222-4222-8222-222222220002",
            "33333333-3333-4333-8333-333333330003"
        )
        val store = BookingIdempotencyStore(SharedPrefsIdempotencyStore(prefs)) { ids[seq++] }

        val sigMorning = BookingIdempotencyStore.computeSignature(
            categoryId = "ac_repair",
            serviceTitle = "AC Cooling Check",
            fullAddress = "House 9, Banigala",
            budgetRs = 1800,
            dispatchMode = "compare_offers",
            bookingType = "custom_quote",
            requestedDateIso = "2026-12-22",
            preferredTimeWindow = "morning",
            preferredSchedule = "Tomorrow Morning",
            scheduleFlexibility = "same_day"
        )
        val key1 = store.resolveOrCreateKey("cust-1", sigMorning)
        val key1Retry = store.resolveOrCreateKey("cust-1", sigMorning)
        assertEquals("Unchanged retry must keep exact idempotency key", key1, key1Retry)

        val sigEvening = BookingIdempotencyStore.computeSignature(
            categoryId = "ac_repair",
            serviceTitle = "AC Cooling Check",
            fullAddress = "House 9, Banigala",
            budgetRs = 1800,
            dispatchMode = "compare_offers",
            bookingType = "custom_quote",
            requestedDateIso = "2026-12-22",
            preferredTimeWindow = "evening",
            preferredSchedule = "Tomorrow Evening",
            scheduleFlexibility = "same_day"
        )
        val key2ChangedWindow = store.resolveOrCreateKey("cust-1", sigEvening)
        assertNotEquals("Changed time window must generate a distinct key", key1, key2ChangedWindow)

        val sigStrict = BookingIdempotencyStore.computeSignature(
            categoryId = "ac_repair",
            serviceTitle = "AC Cooling Check",
            fullAddress = "House 9, Banigala",
            budgetRs = 1800,
            dispatchMode = "compare_offers",
            bookingType = "custom_quote",
            requestedDateIso = "2026-12-23",
            preferredTimeWindow = "evening",
            preferredSchedule = "Wed, Dec 23 Evening",
            scheduleFlexibility = "strict"
        )
        val key3ChangedDate = store.resolveOrCreateKey("cust-1", sigStrict)
        assertNotEquals("Changed requested date/flexibility must generate a distinct key", key2ChangedWindow, key3ChangedDate)
    }

    @Test
    fun `non-retryable 4xx validation error clears key policy while timeout and 5xx preserve it`() {
        assertFalse(BookingIdempotencyStore.isRetryableSubmissionFailure(BookingHttpException(400, "Bad address")))
        assertFalse(BookingIdempotencyStore.isRetryableSubmissionFailure(BookingHttpException(422, "Invalid vertical")))
        assertTrue(BookingIdempotencyStore.isRetryableSubmissionFailure(BookingHttpException(503, "Service unavailable")))
        assertTrue(BookingIdempotencyStore.isRetryableSubmissionFailure(BookingHttpException(429, "Rate limited")))
        assertTrue(BookingIdempotencyStore.isRetryableSubmissionFailure(SocketTimeoutException("Timed out")))
    }
}
