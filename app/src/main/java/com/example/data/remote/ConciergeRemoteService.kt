package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.TimeUnit

interface ConciergeGateway {
    suspend fun loadHistory(
        conversationId: String? = null,
        accessTokenProvider: suspend () -> String?
    ): ConciergeHistoryResponse

    suspend fun resetConversation(accessTokenProvider: suspend () -> String?): Boolean

    suspend fun sendTurn(
        message: String,
        conversationId: String?,
        cityArea: String?,
        fullAddress: String?,
        lat: Double?,
        lng: Double?,
        language: String,
        idempotencyKey: String,
        inputModality: String = "text",
        accessTokenProvider: suspend () -> String?,
        onStatusUpdate: ((String) -> Unit)? = null,
        onStreamDelta: ((String) -> Unit)? = null
    ): ConciergeTurnResponse

    suspend fun confirmAction(
        confirmation: ConciergeConfirmationCard,
        idempotencyKey: String,
        accessTokenProvider: suspend () -> String?
    ): ConciergeConfirmResponse

    suspend fun stopSmartBooking(
        jobId: String,
        policyId: String? = null,
        accessTokenProvider: suspend () -> String?
    ): Boolean = false
}

class ConciergeRemoteService(
    private val baseUrl: String = CategoryDetectionRemoteService.SUPABASE_URL,
    private val anonKey: String = CategoryDetectionRemoteService.SUPABASE_ANON_KEY,
    private val httpClient: OkHttpClient = defaultClient()
) : ConciergeGateway {

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(24, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private fun JSONObject.optClean(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key, "").trim()
        return if (v.isEmpty() || v.equals("null", ignoreCase = true)) null else v
    }

    override suspend fun loadHistory(
        conversationId: String?,
        accessTokenProvider: suspend () -> String?
    ): ConciergeHistoryResponse = withContext(Dispatchers.IO) {
        val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey }
            ?: return@withContext ConciergeHistoryResponse(success = false, error = "Sign in required.")

        val body = JSONObject().apply {
            put("mode", "history")
            if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
        }
        val res = postJson(jwt, body) ?: return@withContext ConciergeHistoryResponse(
            success = false,
            error = "Unable to connect to HomEase Concierge."
        )
        val (code, json) = res
        if (code !in 200..299 || !json.optBoolean("success", false)) {
            return@withContext ConciergeHistoryResponse(
                success = false,
                error = json.optClean("error") ?: "Unable to load conversation."
            )
        }

        val conv = json.optJSONObject("conversation")
        val convId = conv?.optClean("id")
        val draft = conv?.optJSONObject("active_draft")?.let { parseDraft(it) }
        val msgsArr = json.optJSONArray("messages") ?: JSONArray()
        val messages = buildList {
            for (i in 0 until msgsArr.length()) {
                msgsArr.optJSONObject(i)?.let { add(parseMessage(it)) }
            }
        }
        val pending = json.optJSONObject("pending_confirmation")?.let { parseConfirmation(it) }
        val activePolicy = json.optJSONObject("active_smart_policy")?.let { parseSmartPolicy(it) }
        ConciergeHistoryResponse(
            success = true,
            conversationId = convId,
            draft = draft,
            messages = messages,
            pendingConfirmation = pending,
            aiEnabled = json.optBoolean("ai_enabled", true),
            actionsEnabled = json.optBoolean("actions_enabled", true),
            smartBookingEnabled = json.optBoolean("smart_booking_enabled", true),
            activeSmartPolicy = activePolicy
        )
    }

    override suspend fun stopSmartBooking(
        jobId: String,
        policyId: String?,
        accessTokenProvider: suspend () -> String?
    ): Boolean = withContext(Dispatchers.IO) {
        val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey } ?: return@withContext false
        val payload = JSONObject().apply {
            put("mode", "stop_smart_booking")
            put("job_id", jobId)
            if (!policyId.isNullOrBlank()) put("policy_id", policyId)
        }
        val res = postJson(jwt, payload) ?: return@withContext false
        res.first in 200..299 && res.second.optBoolean("success", false)
    }

    override suspend fun resetConversation(accessTokenProvider: suspend () -> String?): Boolean =
        withContext(Dispatchers.IO) {
            val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey } ?: return@withContext false
            val res = postJson(jwt, JSONObject().apply { put("mode", "reset") }) ?: return@withContext false
            res.first in 200..299 && res.second.optBoolean("success", false)
        }

    override suspend fun sendTurn(
        message: String,
        conversationId: String?,
        cityArea: String?,
        fullAddress: String?,
        lat: Double?,
        lng: Double?,
        language: String,
        idempotencyKey: String,
        inputModality: String,
        accessTokenProvider: suspend () -> String?,
        onStatusUpdate: ((String) -> Unit)?,
        onStreamDelta: ((String) -> Unit)?
    ): ConciergeTurnResponse = withContext(Dispatchers.IO) {
        val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey }
            ?: return@withContext ConciergeTurnResponse(
                success = false,
                fallbackToManual = true,
                errorCode = "unauthenticated",
                error = "Please sign in with WhatsApp to chat with HomEase AI."
            )

        val useStream = onStreamDelta != null || onStatusUpdate != null
        val body = JSONObject().apply {
            put("mode", "turn")
            put("message", message.trim().take(700))
            put("language", language)
            put("input_modality", inputModality)
            put("idempotency_key", idempotencyKey)
            put("stream", useStream)
            if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
            if (!cityArea.isNullOrBlank()) put("city_area", cityArea)
            if (!fullAddress.isNullOrBlank()) put("full_address", fullAddress)
            if (lat != null && !lat.isNaN()) put("lat", lat)
            if (lng != null && !lng.isNaN()) put("lng", lng)
        }

        val req = Request.Builder()
            .url("$baseUrl/functions/v1/ai-concierge")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()

        try {
            httpClient.newCall(req).execute().use { res ->
                val contentType = res.header("Content-Type").orEmpty().lowercase()
                if (res.isSuccessful && contentType.contains("text/event-stream") && res.body != null) {
                    val reader = BufferedReader(InputStreamReader(res.body!!.byteStream()))
                    var currentEvent = ""
                    var streamedText = ""
                    var finalJson: JSONObject? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("event:")) {
                            currentEvent = line.removePrefix("event:").trim()
                        } else if (line.startsWith("data:")) {
                            val raw = line.removePrefix("data:").trim()
                            val dataObj = try { JSONObject(raw) } catch (_: Exception) { null } ?: continue
                            when (currentEvent) {
                                "status" -> dataObj.optClean("status")?.let { onStatusUpdate?.invoke(it) }
                                "delta" -> {
                                    val delta = dataObj.optString("text", "")
                                    if (delta.isNotEmpty()) {
                                        streamedText += delta
                                        onStreamDelta?.invoke(streamedText)
                                    }
                                }
                                "complete" -> finalJson = dataObj
                            }
                        }
                    }
                    return@withContext if (finalJson != null) {
                        parseTurnJson(finalJson!!)
                    } else {
                        ConciergeTurnResponse(success = false, fallbackToManual = true, error = "Stream ended unexpectedly.")
                    }
                }

                val rawBody = res.body?.string().orEmpty()
                val json = try { JSONObject(rawBody) } catch (_: Exception) { JSONObject() }
                if (!res.isSuccessful) {
                    return@withContext ConciergeTurnResponse(
                        success = false,
                        fallbackToManual = json.optBoolean("fallback_to_manual", true),
                        errorCode = json.optClean("error_code"),
                        error = json.optClean("error") ?: "Assistant unavailable right now."
                    )
                }
                parseTurnJson(json)
            }
        } catch (io: IOException) {
            Log.w("ConciergeRemote", "Network error: ${io.message}")
            ConciergeTurnResponse(
                success = false,
                fallbackToManual = true,
                error = "Connection unavailable. You can use manual booking instead."
            )
        }
    }

    override suspend fun confirmAction(
        confirmation: ConciergeConfirmationCard,
        idempotencyKey: String,
        accessTokenProvider: suspend () -> String?
    ): ConciergeConfirmResponse = withContext(Dispatchers.IO) {
        val jwt = accessTokenProvider()?.takeIf { it.isNotBlank() && it != anonKey }
            ?: return@withContext ConciergeConfirmResponse(success = false, error = "Session expired.")

        val body = JSONObject().apply {
            put("mode", "confirm")
            put("confirmation_id", confirmation.id)
            put("payload_hash", confirmation.payloadHash)
            put("idempotency_key", idempotencyKey)
        }
        val res = postJson(jwt, body) ?: return@withContext ConciergeConfirmResponse(
            success = false,
            error = "Unable to connect to execute action."
        )
        val (code, json) = res
        if (code !in 200..299 || !json.optBoolean("success", false)) {
            return@withContext ConciergeConfirmResponse(
                success = false,
                error = json.optClean("error") ?: "Could not confirm action."
            )
        }
        val resultObj = json.optJSONObject("result")
        val jobObj = resultObj?.optJSONObject("job")
        ConciergeConfirmResponse(
            success = true,
            idempotentReplay = json.optBoolean("idempotent_replay", false),
            assistantMessage = json.optClean("assistant_message"),
            actionName = resultObj?.optClean("action") ?: confirmation.actionName,
            createdJobId = jobObj?.optClean("id") ?: resultObj?.optClean("job_id")
        )
    }

    private fun postJson(jwt: String, body: JSONObject): Pair<Int, JSONObject>? {
        val req = Request.Builder()
            .url("$baseUrl/functions/v1/ai-concierge")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()
        return try {
            httpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
                res.code to json
            }
        } catch (_: IOException) {
            null
        }
    }

    fun parseTurnJson(json: JSONObject): ConciergeTurnResponse {
        if (!json.optBoolean("success", false)) {
            return ConciergeTurnResponse(
                success = false,
                fallbackToManual = json.optBoolean("fallback_to_manual", true),
                errorCode = json.optClean("error_code"),
                error = json.optClean("error")
            )
        }
        val conv = json.optJSONObject("conversation")
        val draft = json.optJSONObject("draft")?.let { parseDraft(it) }
            ?: conv?.optJSONObject("active_draft")?.let { parseDraft(it) }
        val msgObj = json.optJSONObject("assistant_message")
        val pending = json.optJSONObject("pending_confirmation")?.let { parseConfirmation(it) }
        return ConciergeTurnResponse(
            success = true,
            conversationId = conv?.optClean("id"),
            assistantMessage = msgObj?.let { parseMessage(it) },
            draft = draft,
            pendingConfirmation = pending,
            actionsEnabled = json.optBoolean("actions_enabled", true)
        )
    }

    private fun parseMessage(obj: JSONObject): ConciergeMessage {
        val cardsObj = obj.optJSONObject("structured_cards")
        return ConciergeMessage(
            id = obj.optClean("id") ?: UUID.randomUUID().toString(),
            role = obj.optClean("role") ?: "assistant",
            content = obj.optString("content", ""),
            cards = cardsObj?.let { parseCards(it) },
            createdAt = obj.optClean("created_at") ?: ""
        )
    }

    private fun parseCards(obj: JSONObject): ConciergeCards {
        val draft = obj.optJSONObject("draft")?.let { parseDraft(it) }
        val bookings = buildList {
            val arr = obj.optJSONArray("bookings") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                add(
                    ConciergeBookingSnapshot(
                        id = b.optString("id", ""),
                        serviceTitle = b.optClean("service_title") ?: "Service",
                        categoryId = b.optClean("category_id") ?: "plumbing",
                        status = b.optClean("status") ?: "searching",
                        bookingType = b.optClean("booking_type") ?: "custom_quote",
                        budgetRs = b.optInt("budget_rs", 0),
                        agreedPriceRs = b.optInt("agreed_price_rs", 0),
                        quotedRepairPriceRs = if (b.isNull("quoted_repair_price_rs")) null else b.optInt("quoted_repair_price_rs"),
                        quoteApproved = b.optBoolean("quote_approved", false),
                        preferredSchedule = b.optClean("preferred_schedule"),
                        providerName = b.optClean("provider_name")
                    )
                )
            }
        }
        val offersObj = obj.optJSONObject("offers")
        val offers = buildList {
            val arr = offersObj?.optJSONArray("items") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ConciergeOfferSnapshot(
                        id = o.optString("id", ""),
                        jobId = o.optString("job_id", ""),
                        providerName = o.optClean("provider_name") ?: "Technician",
                        effectivePriceRs = o.optInt("effective_price_rs", 0),
                        providerRating = o.optDouble("provider_rating", 4.8),
                        distanceKm = o.optDouble("distance_km", 0.0),
                        proposedAvailability = o.optClean("proposed_availability"),
                        offerNote = o.optClean("offer_note"),
                        isRecommended = o.optBoolean("is_recommended", false),
                        version = o.optInt("version", 1),
                        ratingCount = o.optInt("rating_count", 0),
                        proximitySource = o.optClean("proximity_source"),
                        recommendationReason = o.optClean("recommendation_reason")
                    )
                )
            }
        }
        val confirm = obj.optJSONObject("confirmation")?.let { parseConfirmation(it) }
        val navObj = obj.optJSONObject("navigation")
        val navHint = navObj?.optClean("destination")?.let { dest ->
            ConciergeNavigationHint(
                destination = dest,
                jobId = navObj.optClean("job_id"),
                serviceTitle = navObj.optClean("service_title")
            )
        }
        val smartStatusObj = obj.optJSONObject("smart_booking_status")
        val smartStatus = smartStatusObj?.optClean("job_id")?.let { jId ->
            val dr = smartStatusObj.optJSONObject("dispatch_run")
            DispatchProgressSnapshot(
                jobId = jId,
                jobStatus = smartStatusObj.optClean("job_status") ?: "searching",
                assignmentSource = smartStatusObj.optClean("assignment_source") ?: "manual",
                pendingOffersCount = smartStatusObj.optInt("pending_offers_count", 0),
                eligibleOnlineCount = smartStatusObj.optInt("eligible_online_count", 0),
                currentStage = dr?.optInt("current_stage", 1) ?: 1,
                stageRadiusKm = dr?.optDouble("stage_radius_km", 10.0) ?: 10.0,
                maxRadiusKm = dr?.optDouble("max_radius_km", 40.0) ?: 40.0,
                notifiedCountTotal = dr?.optInt("notified_count_total", 0) ?: 0,
                dispatchStatus = dr?.optClean("status") ?: "active",
                latestPolicy = smartStatusObj.optJSONObject("latest_policy")?.let { parseSmartPolicy(it) }
            )
        }
        return ConciergeCards(
            draft = draft,
            bookings = bookings,
            offers = offers,
            offersJobId = offersObj?.optClean("job_id"),
            confirmation = confirm,
            navigation = navHint,
            smartBookingStatus = smartStatus
        )
    }

    private fun parseSmartPolicy(obj: JSONObject): SmartBookingPolicySnapshot? {
        val id = obj.optClean("id") ?: return null
        return SmartBookingPolicySnapshot(
            id = id,
            jobId = obj.optString("job_id", ""),
            status = obj.optClean("status") ?: "active",
            maxPriceRs = obj.optInt("max_price_rs", 0),
            minRating = if (obj.has("min_rating") && !obj.isNull("min_rating")) obj.optDouble("min_rating") else null,
            strategy = obj.optClean("strategy") ?: "best_overall",
            maxWaitMinutes = obj.optInt("max_wait_minutes", 30),
            expiresAt = obj.optClean("expires_at") ?: "",
            version = obj.optInt("version", 1),
            statusReason = obj.optClean("status_reason"),
            selectedOfferId = obj.optClean("selected_offer_id")
        )
    }

    private fun parseDraft(obj: JSONObject): ConciergeDraftPlan {
        if (obj.length() == 0) return ConciergeDraftPlan()
        return ConciergeDraftPlan(
            categoryId = obj.optClean("category_id"),
            categoryTitle = obj.optClean("category_title"),
            specificProblem = obj.optClean("specific_problem"),
            serviceNote = obj.optClean("service_note"),
            assetName = obj.optClean("asset_name"),
            bookingType = obj.optClean("booking_type"),
            dispatchMode = obj.optClean("dispatch_mode"),
            requestedDateIso = obj.optClean("requested_date_iso"),
            preferredTimeWindow = obj.optClean("preferred_time_window"),
            preferredScheduleLabel = obj.optClean("preferred_schedule_label"),
            scheduleFlexibility = obj.optClean("schedule_flexibility"),
            urgency = obj.optClean("urgency"),
            explicitBudgetRs = if (obj.has("explicit_budget_rs") && !obj.isNull("explicit_budget_rs")) obj.optInt("explicit_budget_rs") else null,
            diagnosticFeeRs = if (obj.has("diagnostic_fee_rs") && !obj.isNull("diagnostic_fee_rs")) obj.optInt("diagnostic_fee_rs") else null,
            cityArea = obj.optClean("city_area"),
            fullAddress = obj.optClean("full_address"),
            lat = if (obj.has("lat") && !obj.isNull("lat")) obj.optDouble("lat") else null,
            lng = if (obj.has("lng") && !obj.isNull("lng")) obj.optDouble("lng") else null,
            hazardCategory = obj.optClean("hazard_category"),
            safetyNotice = obj.optClean("safety_notice"),
            isSafetySensitive = obj.optBoolean("is_safety_sensitive", false),
            relatedPriorJobId = obj.optClean("related_prior_job_id"),
            priorServiceContext = obj.optClean("prior_service_context"),
            usePriorContext = obj.optBoolean("use_prior_context", false)
        )
    }

    private fun parseConfirmation(obj: JSONObject): ConciergeConfirmationCard {
        val actionName = obj.optString("action_name", "")
        val payload = obj.optJSONObject("payload") ?: JSONObject()
        val lines = mutableListOf<String>()
        var amount: Int? = null
        val title = when (actionName) {
            "submit_service_request" -> {
                payload.optClean("service_title")?.let { lines.add("Service: $it") }
                payload.optClean("preferred_schedule")?.let { lines.add("Schedule: $it") }
                payload.optClean("full_address")?.let { lines.add("Location: $it") }
                payload.optJSONObject("smart_booking_policy")?.let { sb ->
                    val cap = sb.optInt("max_price_rs", 0)
                    val minR = if (sb.has("min_rating") && !sb.isNull("min_rating")) " · ≥ ${sb.optDouble("min_rating")}★" else ""
                    val waitM = sb.optInt("max_wait_minutes", 30)
                    lines.add("Smart Booking: Auto-book ≤ Rs $cap$minR (${waitM}m window)")
                }
                amount = payload.optInt("budget_rs", 0).takeIf { it > 0 }
                if (payload.has("smart_booking_policy") && !payload.isNull("smart_booking_policy")) {
                    "Confirm Request + Smart Booking"
                } else {
                    "Confirm Service Request"
                }
            }
            "enable_smart_booking" -> {
                payload.optClean("service_title")?.let { lines.add("Booking: $it") }
                val strat = payload.optClean("strategy")?.replace('_', ' ') ?: "best overall"
                lines.add("Strategy: $strat")
                if (payload.has("min_rating") && !payload.isNull("min_rating")) {
                    lines.add("Min Rating: ${payload.optDouble("min_rating")}★")
                }
                lines.add("Window: ${payload.optInt("max_wait_minutes", 30)} min auto-expiry")
                amount = payload.optInt("max_price_rs", 0).takeIf { it > 0 }
                "Confirm Smart Booking Policy"
            }
            "adjust_booking_budget" -> {
                payload.optClean("service_title")?.let { lines.add("Booking: $it") }
                val prev = payload.optInt("previous_budget_rs", 0)
                if (prev > 0) lines.add("Previous Budget: Rs $prev")
                amount = payload.optInt("new_budget_rs", 0).takeIf { it > 0 }
                "Confirm Budget Update"
            }
            "accept_job_offer" -> {
                payload.optClean("provider_name")?.let { lines.add("Specialist: $it") }
                payload.optClean("service_title")?.let { lines.add("Booking: $it") }
                amount = payload.optInt("expected_price_rs", 0).takeIf { it > 0 }
                "Confirm Offer Acceptance"
            }
            "approve_diagnostic_quote" -> {
                payload.optClean("provider_name")?.let { lines.add("Specialist: $it") }
                payload.optClean("service_title")?.let { lines.add("Booking: $it") }
                amount = payload.optInt("quoted_repair_price_rs", 0).takeIf { it > 0 }
                "Approve Repair Quote"
            }
            "cancel_booking" -> {
                payload.optClean("service_title")?.let { lines.add("Booking: $it") }
                payload.optClean("reason")?.let { lines.add("Reason: $it") }
                "Confirm Cancellation"
            }
            "reschedule_booking" -> {
                payload.optClean("service_title")?.let { lines.add("Booking: $it") }
                payload.optClean("preferred_schedule")?.let { lines.add("New Time: $it") }
                "Confirm Schedule Change"
            }
            else -> "Confirm Action"
        }
        return ConciergeConfirmationCard(
            id = obj.optString("id", ""),
            conversationId = obj.optString("conversation_id", ""),
            actionName = actionName,
            payloadHash = obj.optString("payload_hash", ""),
            targetJobId = obj.optClean("target_job_id"),
            targetOfferId = obj.optClean("target_offer_id"),
            expectedVersion = if (obj.has("expected_version") && !obj.isNull("expected_version")) obj.optInt("expected_version") else null,
            status = obj.optClean("status") ?: "pending",
            expiresAtIso = obj.optString("expires_at", ""),
            title = title,
            summaryLines = lines,
            primaryAmountRs = amount
        )
    }
}
