package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class CategoryDetectionResult(
    val success: Boolean,
    val supported: Boolean = success,
    val category: String? = null,
    val categoryId: String? = null,
    val serviceNote: String? = null,
    val confidence: String? = null, // "high", "medium", "low"
    val bookingType: String? = null, // "instant", "diagnostic", "custom_quote"
    val needsClarification: Boolean = false,
    val clarificationQuestion: String? = null,
    val detectedLanguage: String? = null, // "en", "ur", "roman_ur"
    val unsupportedReason: String? = null,
    val usedLocalFallback: Boolean = false,
    val error: String? = null
)

class CategoryDetectionRemoteService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val SUPABASE_URL = "https://nsqrfagylbqrwlbvnsug.supabase.co"
        const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im5zcXJmYWd5bGJxcndsYnZuc3VnIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzI5NTY4NTIsImV4cCI6MjA4ODUzMjg1Mn0.qNnOe8xR6ehutINqCGVK7tfHLBh14tBWgbhFeHvFa40"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MAX_INPUT_CHARS = 600

        // Consolidated Phase 1/2 active service verticals
        val ALLOWED_CATEGORIES = listOf(
            "Plumbing & Water",
            "Electrical & Power",
            "AC & Climate",
            "Appliance Repair"
        )

        private val ALLOWED_BOOKING_TYPES = setOf("instant", "diagnostic", "custom_quote")

        fun mapCategoryToId(categoryName: String?): String? {
            if (categoryName == null) return null
            val clean = categoryName.trim().lowercase()
            return when {
                clean.contains("plumb") || clean.contains("water") || clean.contains("pipe") || clean.contains("leak") || clean.contains("tap") || clean.contains("geyser") -> "plumbing"
                clean.contains("electr") || clean.contains("power") || clean.contains("wiring") || clean.contains("switch") || clean.contains("fan") -> "electrical"
                clean.contains("ac") || clean.contains("climate") || clean.contains("air condition") -> "ac_repair"
                clean.contains("appliance") || clean.contains("fridge") || clean.contains("refrigerator") || clean.contains("microwave") || clean.contains("washing machine") -> "appliance_repair"
                else -> null
            }
        }
    }

    /**
     * Calls the authenticated Supabase Edge Function `detect-category` powered by Claude Haiku 5.5.
     * Unauthenticated / guest users or offline sessions automatically use the deterministic
     * multilingual fallback so paid AI endpoints are never exposed to anonymous traffic.
     */
    suspend fun detectCategory(
        description: String,
        clarificationAnswer: String? = null,
        accessTokenProvider: (suspend () -> String?)? = null
    ): CategoryDetectionResult = withContext(Dispatchers.IO) {
        val trimmed = description.trim().take(MAX_INPUT_CHARS)
        if (trimmed.length < 3) {
            return@withContext CategoryDetectionResult(
                success = false,
                supported = false,
                error = "Please describe your issue in a few words."
            )
        }

        val combined = if (!clarificationAnswer.isNullOrBlank()) {
            "$trimmed — ${clarificationAnswer.trim()}".take(MAX_INPUT_CHARS)
        } else {
            trimmed
        }

        val userJwt = try {
            accessTokenProvider?.invoke()?.takeIf { it.isNotBlank() && it != SUPABASE_ANON_KEY }
        } catch (_: Exception) {
            null
        }

        if (userJwt == null) {
            val fallback = localHeuristicClassify(combined)
            return@withContext fallback ?: CategoryDetectionResult(
                success = false,
                supported = false,
                usedLocalFallback = true,
                error = "Please sign in for smart AI intake or choose a category manually below."
            )
        }

        try {
            val payload = JSONObject().apply {
                put("description", trimmed)
                if (!clarificationAnswer.isNullOrBlank()) {
                    put("clarification_answer", clarificationAnswer.trim().take(250))
                }
            }.toString()

            val request = Request.Builder()
                .url("$SUPABASE_URL/functions/v1/detect-category")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $userJwt")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val response = try {
                client.newCall(request).execute()
            } catch (_: IOException) {
                null
            }

            if (response != null) {
                response.use { res ->
                    val bodyString = res.body?.string().orEmpty()
                    val json = try { JSONObject(bodyString) } catch (_: Exception) { JSONObject() }

                    if (res.isSuccessful) {
                        val isSupported = json.optBoolean("supported", json.optBoolean("success", false))
                        val detectedLanguage = json.optString("detected_language", "en")
                        val confidence = json.optString("confidence", "medium").lowercase()

                        if (!isSupported) {
                            val unsupportedMsg = json.optString("unsupported_reason", "")
                                .ifBlank { json.optString("error", "This request is outside our 4 supported home services.") }
                            return@withContext CategoryDetectionResult(
                                success = false,
                                supported = false,
                                detectedLanguage = detectedLanguage,
                                confidence = confidence,
                                unsupportedReason = unsupportedMsg,
                                error = unsupportedMsg
                            )
                        }

                        val rawCategory = json.optString("category", "")
                        val mappedId = json.optString("category_id", "").takeIf { it.isNotBlank() && it != "null" }
                            ?: mapCategoryToId(rawCategory)

                        if (mappedId != null) {
                            val summary = json.optString("technician_summary", "")
                                .ifBlank { json.optString("service_note", "") }
                                .ifBlank { "Recommended service" }
                            val bookingType = json.optString("booking_type", "")
                                .lowercase()
                                .takeIf { it in ALLOWED_BOOKING_TYPES } ?: "diagnostic"
                            val needsClarification = json.optBoolean("needs_clarification", false)
                            val clarifQuestion = json.optString("clarification_question", "")
                                .takeIf { needsClarification && it.isNotBlank() && it != "null" }

                            return@withContext CategoryDetectionResult(
                                success = true,
                                supported = true,
                                category = rawCategory,
                                categoryId = mappedId,
                                serviceNote = summary,
                                confidence = confidence,
                                bookingType = bookingType,
                                needsClarification = clarifQuestion != null,
                                clarificationQuestion = clarifQuestion,
                                detectedLanguage = detectedLanguage
                            )
                        }
                    }

                    // Server unavailable / rate-limited / timeout -> deterministic fallback
                    val fallback = localHeuristicClassify(combined)
                    return@withContext fallback ?: CategoryDetectionResult(
                        success = false,
                        supported = false,
                        usedLocalFallback = true,
                        error = json.optString("error", "Could not classify issue. Please select a category manually.")
                    )
                }
            } else {
                val fallback = localHeuristicClassify(combined)
                return@withContext fallback ?: CategoryDetectionResult(
                    success = false,
                    supported = false,
                    usedLocalFallback = true,
                    error = "Network unavailable. Please select a category manually."
                )
            }
        } catch (e: Exception) {
            val fallback = localHeuristicClassify(combined)
            return@withContext fallback ?: CategoryDetectionResult(
                success = false,
                supported = false,
                usedLocalFallback = true,
                error = "Could not classify issue. Please select a category manually."
            )
        }
    }

    /**
     * Deterministic multilingual fallback classifier (English, Urdu, Roman Urdu).
     * Never invents prices or guarantees diagnoses.
     */
    fun localHeuristicClassify(description: String): CategoryDetectionResult? {
        val trimmed = description.trim()
        val lower = trimmed.lowercase()
        val hasUrduScript = trimmed.any { it in '\u0600'..'\u06FF' }
        val isRomanUrdu = !hasUrduScript && listOf(
            "nahi", "nhi", "raha", "rahi", "gaya", "gayi", "pani", "nal", "bijli",
            "thanda", "chal", "karna", "karwa", "kharab", "tapak", "pankha"
        ).any { lower.contains(it) }
        val lang = when {
            hasUrduScript -> "ur"
            isRomanUrdu -> "roman_ur"
            else -> "en"
        }

        // Explicitly reject out-of-scope categories instead of guessing a wrong vertical
        val unsupportedKeywords = listOf(
            "carpenter", "furniture", "wood", "sofa", "lakri", "فرنیچر", "لکڑی",
            "paint", "whitewash", "rang", "پینٹ", "رنگ",
            "car wash", "car detail", "gaari", "گاڑی",
            "carpet", "maid", "safai", "house cleaning", "صفائی",
            "laundry", "dry clean", "ironing", "ironed", "shalwar", "kameez", "clothes", "kapray", "کپڑے", "استری"
        )
        if (unsupportedKeywords.any { lower.contains(it) }) {
            return CategoryDetectionResult(
                success = false,
                supported = false,
                detectedLanguage = lang,
                confidence = "high",
                usedLocalFallback = true,
                unsupportedReason = "HomEase currently supports Plumbing & Water, Electrical & Power, AC & Climate, and Appliance Repair.",
                error = "HomEase currently supports Plumbing & Water, Electrical & Power, AC & Climate, and Appliance Repair."
            )
        }

        return when {
            lower.contains("fridge") || lower.contains("refrigerator") || lower.contains("freezer") ||
                lower.contains("microwave") || lower.contains("oven") || lower.contains("washing machine") ||
                lower.contains("dispenser") || lower.contains("appliance") ||
                lower.contains("فریج") || lower.contains("واشنگ") || lower.contains("اوون") -> {
                CategoryDetectionResult(
                    success = true,
                    supported = true,
                    category = "Appliance Repair",
                    categoryId = "appliance_repair",
                    serviceNote = "Home appliance inspection & repair",
                    confidence = "high",
                    bookingType = "diagnostic",
                    detectedLanguage = lang,
                    usedLocalFallback = true
                )
            }
            lower.contains("ac") || lower.contains("a/c") || lower.contains("air condition") ||
                lower.contains("cooling") || lower.contains("chilling") || lower.contains("compressor") ||
                lower.contains("thanda") || lower.contains("اے سی") || lower.contains("ٹھنڈا") ||
                lower.contains("گیس") -> {
                val isRoutineService = lower.contains("service") || lower.contains("clean") || lower.contains("wash") || lower.contains("dhul")
                CategoryDetectionResult(
                    success = true,
                    supported = true,
                    category = "AC & Climate",
                    categoryId = "ac_repair",
                    serviceNote = if (isRoutineService) "Routine AC servicing & cleaning" else "AC cooling inspection & repair",
                    confidence = "high",
                    bookingType = if (isRoutineService) "instant" else "diagnostic",
                    detectedLanguage = lang,
                    usedLocalFallback = true
                )
            }
            lower.contains("tap") || lower.contains("pipe") || lower.contains("leak") ||
                lower.contains("drain") || lower.contains("geyser") || lower.contains("flush") ||
                lower.contains("plumb") || lower.contains("faucet") || lower.contains("sink") ||
                lower.contains("water motor") || lower.contains("tank") || lower.contains("nal") ||
                lower.contains("pani") || lower.contains("tapak") || lower.contains("نل") ||
                lower.contains("پانی") || lower.contains("لیک") || lower.contains("گیزر") -> {
                CategoryDetectionResult(
                    success = true,
                    supported = true,
                    category = "Plumbing & Water",
                    categoryId = "plumbing",
                    serviceNote = "Plumbing & water fitting repair",
                    confidence = "high",
                    bookingType = "custom_quote",
                    detectedLanguage = lang,
                    usedLocalFallback = true
                )
            }
            lower.contains("fan") || lower.contains("switch") || lower.contains("wiring") ||
                lower.contains("short circuit") || lower.contains("ups") || lower.contains("breaker") ||
                lower.contains("mcb") || lower.contains("electric") || lower.contains("spark") ||
                lower.contains("inverter") || lower.contains("bijli") || lower.contains("pankha") ||
                lower.contains("بجلی") || lower.contains("پنکھا") || lower.contains("وائرنگ") ||
                lower.contains("شارٹ") -> {
                CategoryDetectionResult(
                    success = true,
                    supported = true,
                    category = "Electrical & Power",
                    categoryId = "electrical",
                    serviceNote = "Electrical & power inspection",
                    confidence = "high",
                    bookingType = if (lower.contains("trip") || lower.contains("spark") || lower.contains("jal")) "diagnostic" else "custom_quote",
                    detectedLanguage = lang,
                    usedLocalFallback = true
                )
            }
            else -> null
        }
    }
}
