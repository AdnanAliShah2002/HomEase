package com.example.data.remote

import com.example.data.model.HomeMemoryContextItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.concurrent.TimeUnit

data class CategoryDetectionResult(
    val success: Boolean,
    val supported: Boolean = success,
    val category: String? = null,
    val categoryId: String? = null,
    val specificProblem: String? = null,
    val serviceNote: String? = null,
    val confidence: String? = null, // "high", "medium", "low"
    val bookingType: String? = null, // "instant", "diagnostic", "custom_quote"
    val assetName: String? = null,
    val requestedDateIso: String? = null, // YYYY-MM-DD in Asia/Karachi ONLY when extracted
    val preferredTimeWindow: String? = null, // asap, morning, afternoon, evening, night, anytime
    val preferredScheduleLabel: String? = null,
    val aiUrgency: String? = null, // "urgent", "standard", "flexible" ONLY when indicated
    val scheduleFlexibility: String? = null, // "strict", "same_day", "flexible"
    val explicitBudgetRs: Int? = null,
    val hazardCategory: String = "none", // "none" | "electrical_arcing_or_shock" | "gas_or_burning_smell" | "active_water_flooding"
    val isSafetySensitive: Boolean = false,
    val safetyNotice: String? = null,
    val isRecurringIssue: Boolean = false,
    val missingEssentialInfo: List<String> = emptyList(),
    val needsClarification: Boolean = false,
    val clarificationQuestion: String? = null,
    val detectedLanguage: String? = null, // "en", "ur", "roman_ur"
    val unsupportedReason: String? = null,
    val usedLocalFallback: Boolean = false,
    val error: String? = null
)

data class ExtractedIntakeSignals(
    val requestedDateIso: String? = null,
    val preferredTimeWindow: String? = null,
    val preferredScheduleLabel: String? = null,
    val urgency: String? = null,
    val scheduleFlexibility: String? = null,
    val explicitBudgetRs: Int? = null,
    val hazardCategory: String = "none",
    val isSafetySensitive: Boolean = false,
    val safetyNotice: String? = null,
    val detectedAssetName: String? = null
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

        val KARACHI_ZONE: ZoneId = ZoneId.of("Asia/Karachi")
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MAX_INPUT_CHARS = 600

        val ALLOWED_CATEGORIES = listOf(
            "Plumbing & Water",
            "Electrical & Power",
            "AC & Climate",
            "Appliance Repair"
        )

        private val ALLOWED_BOOKING_TYPES = setOf("instant", "diagnostic", "custom_quote")
        private val ALLOWED_URGENCY = setOf("urgent", "standard", "flexible")
        private val ALLOWED_HAZARDS = setOf(
            "none",
            "electrical_arcing_or_shock",
            "gas_or_burning_smell",
            "active_water_flooding"
        )

        fun getVettedHazardNotice(hazardCategory: String?, languageHint: String = "en"): String? {
            val isUrdu = languageHint == "ur"
            return when (hazardCategory) {
                "electrical_arcing_or_shock" -> if (isUrdu) {
                    "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ چنگاری یا کرنٹ کی صورت میں متعلقہ آلے سے دور رہیں، اور صرف محفوظ فاصلے سے بریکر بند کریں۔ آگ یا فوری خطرے کی صورت میں فوراً 1122 پر کال کریں۔"
                } else {
                    "Safety guidance: HomEase schedules repairs and is not an emergency service. Stay clear of sparking outlets or wires; switch off the breaker only if safely accessible from a distance. For fire or active danger, call 1122 immediately."
                }
                "gas_or_burning_smell" -> if (isUrdu) {
                    "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ گیس یا جلنے کی بو آئے تو برقی سوئچ مت دبائیں، کھڑکیاں کھولیں، محفوظ ہو تو والو بند کریں اور باہر نکل کر 1122 سے رابطہ کریں۔"
                } else {
                    "Safety guidance: HomEase schedules repairs and is not an emergency service. Do not flip electrical switches near suspected gas; ventilate the area, evacuate, and contact 1122 or gas utility emergency services if odor persists."
                }
                "active_water_flooding" -> if (isUrdu) {
                    "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ پانی کے تیز رساؤ پر محفوظ ہونے کی صورت میں مقامی اسٹاپ والو بند کریں اور گیلی جگہ کے قریب برقی سوئچز کو ہاتھ نہ لگائیں۔"
                } else {
                    "Safety guidance: HomEase is a repair scheduling platform, not an emergency service. Keep wet electrical outlets untouched and close the local shut-off valve only if safely reachable."
                }
                else -> null
            }
        }

        fun extractExplicitBudgetCandidates(description: String): Set<Int> {
            val cleaned = description.replace(",", "")
            val out = mutableSetOf<Int>()
            val prefixRegex = Regex(
                """(?:^|[\s(])(?:rs\.?|pkr|budget(?:\s*(?:is|of|:))?|around|under|max|بجٹ)\s*[:=-]?\s*(\d{3,6})(?=\b|$)""",
                RegexOption.IGNORE_CASE
            )
            val suffixRegex = Regex(
                """(\d{3,6})\s*(?:rs\.?|pkr|rupees|rupay|mein|tak|budget|روپے)(?=\b|$)""",
                RegexOption.IGNORE_CASE
            )
            for (r in listOf(prefixRegex, suffixRegex)) {
                for (m in r.findAll(cleaned)) {
                    val v = m.groupValues.getOrNull(1)?.toIntOrNull()
                    if (v != null && v in 200..500000) out.add(v)
                }
            }
            return out
        }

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

        private fun JSONObject.optClean(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val v = optString(key, "").trim()
            return if (v.isBlank() || v.equals("null", ignoreCase = true)) null else v
        }

        fun validateKarachiDate(
            rawIso: String?,
            todayKarachi: LocalDate = LocalDate.now(KARACHI_ZONE)
        ): String? {
            val clean = rawIso?.trim()?.takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) } ?: return null
            return try {
                val parsed = LocalDate.parse(clean)
                if (parsed.isBefore(todayKarachi) || parsed.isAfter(todayKarachi.plusDays(90))) null else clean
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Deterministic multilingual extractor for Asia/Karachi relative dates, time windows,
         * urgency, budget, safety sensitivity, and named equipment — strictly returning null
         * when the customer did not mention an attribute.
         */
        fun extractStructuredSignals(
            description: String,
            todayKarachi: LocalDate = LocalDate.now(KARACHI_ZONE),
            languageHint: String = "en"
        ): ExtractedIntakeSignals {
            val lower = description.trim().lowercase()
            val words = Regex("""[\p{L}\p{N}]+""").findAll(lower).map { it.value }.toList()

            // 1. Date resolution in Asia/Karachi (only when genuinely expressed)
            var resolvedDate: LocalDate? = null
            var dayTagEn: String? = null

            when {
                words.contains("today") || words.contains("aaj") || description.contains("آج") ||
                    words.contains("abhi") || words.contains("fawran") || words.contains("foran") -> {
                    resolvedDate = todayKarachi
                    dayTagEn = "Today"
                }
                words.contains("parso") || description.contains("پرسوں") || lower.contains("day after tomorrow") -> {
                    resolvedDate = todayKarachi.plusDays(2)
                    dayTagEn = resolvedDate.format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.US))
                }
                words.contains("tomorrow") || words.contains("kal") || description.contains("کل") -> {
                    resolvedDate = todayKarachi.plusDays(1)
                    dayTagEn = "Tomorrow"
                }
                else -> {
                    val weekdayMap = mapOf(
                        "monday" to DayOfWeek.MONDAY, "pir" to DayOfWeek.MONDAY, "پیر" to DayOfWeek.MONDAY,
                        "tuesday" to DayOfWeek.TUESDAY, "mangal" to DayOfWeek.TUESDAY,
                        "wednesday" to DayOfWeek.WEDNESDAY, "budh" to DayOfWeek.WEDNESDAY,
                        "thursday" to DayOfWeek.THURSDAY, "jumeraat" to DayOfWeek.THURSDAY,
                        "friday" to DayOfWeek.FRIDAY, "jumma" to DayOfWeek.FRIDAY, "جمعہ" to DayOfWeek.FRIDAY,
                        "saturday" to DayOfWeek.SATURDAY, "hafta" to DayOfWeek.SATURDAY,
                        "sunday" to DayOfWeek.SUNDAY, "itwar" to DayOfWeek.SUNDAY, "اتوار" to DayOfWeek.SUNDAY
                    )
                    val matchedDay = weekdayMap.entries.firstOrNull { (token, _) ->
                        words.contains(token) || description.contains(token)
                    }?.value
                    if (matchedDay != null) {
                        resolvedDate = todayKarachi.with(TemporalAdjusters.nextOrSame(matchedDay))
                        dayTagEn = resolvedDate.format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.US))
                    }
                }
            }

            // 2. Time window resolution (only when expressed)
            val window = when {
                words.contains("abhi") || words.contains("asap") || words.contains("immediately") ||
                    words.contains("fawran") || words.contains("foran") || description.contains("فوری") || description.contains("ابھی") -> "asap"
                words.contains("morning") || words.contains("subah") || description.contains("صبح") -> "morning"
                words.contains("afternoon") || words.contains("dopehar") || words.contains("dopehr") || description.contains("دوپہر") -> "afternoon"
                words.contains("evening") || words.contains("shaam") || words.contains("sham") || description.contains("شام") -> "evening"
                words.contains("night") || words.contains("raat") || description.contains("رات") -> "night"
                else -> null
            }

            // 3. Schedule label (strictly null if neither date nor window was mentioned)
            val scheduleLabel = when {
                dayTagEn != null && window != null -> {
                    val wLabel = when (window) {
                        "asap" -> "ASAP"
                        else -> window
                    }
                    "$dayTagEn ($wLabel)"
                }
                dayTagEn != null -> dayTagEn
                window != null -> if (window == "asap") "ASAP" else window.replaceFirstChar { it.uppercase() }
                else -> null
            }

            // 4. Urgency & flexibility (null when not indicated!)
            val isUrgent = listOf(
                "urgent", "emergency", "asap", "immediately", "abhi", "fawran", "foran", "jaldi",
                "sparking", "sparks", "burning smell", "smoke", "gas leak", "flood",
                "فوری", "ابھی", "جلدی", "ایمرجنسی", "چنگاری", "آگ", "گیس"
            ).any { lower.contains(it) || description.contains(it) }
            val isFlexible = listOf(
                "flexible", "whenever", "anytime", "this week", "no rush", "jab asaan", "kisi bhi waqt", "جب وقت ہو"
            ).any { lower.contains(it) || description.contains(it) }

            val urgency = when {
                isUrgent -> "urgent"
                isFlexible -> "flexible"
                resolvedDate != null -> "standard"
                else -> null
            }
            val flexibility = when {
                isUrgent -> "strict"
                isFlexible -> "flexible"
                resolvedDate == todayKarachi -> "same_day"
                else -> null
            }

            // 5. Vetted, hazard-specific safety classification (never unrestricted AI safety copy)
            val hasGasHazard = listOf("gas leak", "sui gas", "burning smell", "smoke", "گیس لیک", "گیس", "دھواں")
                .any { lower.contains(it) || description.contains(it) } && (
                lower.contains("leak") || lower.contains("smell") || lower.contains("smoke") || lower.contains("burning") ||
                    description.contains("لیک") || description.contains("دھواں") || description.contains("بو")
                )
            val hasArcHazard = listOf("spark", "sparking", "short circuit", "shock", "چنگاری", "کرنٹ", "آگ")
                .any { lower.contains(it) || description.contains(it) }
            val hasFloodHazard = listOf("flood", "flooding", "burst main", "پانی بھر", "پائپ پھٹ")
                .any { lower.contains(it) || description.contains(it) }

            val hazardCategory = when {
                hasGasHazard -> "gas_or_burning_smell"
                hasArcHazard -> "electrical_arcing_or_shock"
                hasFloodHazard -> "active_water_flooding"
                else -> "none"
            }
            val safetyTrigger = hazardCategory != "none"
            val safetyNotice = getVettedHazardNotice(hazardCategory, languageHint)

            // 6. Explicit PKR budget extraction (strict monetary cues ONLY — ignores house/street/tonnage numbers)
            val explicitBudget = extractExplicitBudgetCandidates(description).firstOrNull()

            // 7. Common Pakistani household room/equipment phrases
            val assetPatterns = listOf(
                "bedroom ac" to "Bedroom AC",
                "lounge ac" to "Lounge AC",
                "drawing room ac" to "Drawing Room AC",
                "kitchen fridge" to "Kitchen Fridge",
                "bedroom" to null,
                "split ac" to "Split AC",
                "inverter ac" to "Inverter AC",
                "washing machine" to "Washing Machine",
                "microwave" to "Microwave",
                "geyser" to "Water Geyser",
                "water motor" to "Water Motor",
                "ups" to "Home UPS"
            )
            val detectedAsset = assetPatterns.firstOrNull { (k, label) -> label != null && lower.contains(k) }?.second

            return ExtractedIntakeSignals(
                requestedDateIso = resolvedDate?.toString(),
                preferredTimeWindow = window,
                preferredScheduleLabel = scheduleLabel,
                urgency = urgency,
                scheduleFlexibility = flexibility,
                explicitBudgetRs = explicitBudget,
                hazardCategory = hazardCategory,
                isSafetySensitive = safetyTrigger,
                safetyNotice = safetyNotice,
                detectedAssetName = detectedAsset
            )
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
        homeMemoryContext: List<HomeMemoryContextItem> = emptyList(),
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

        val localSignals = extractStructuredSignals(combined)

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
                if (homeMemoryContext.isNotEmpty()) {
                    val arr = JSONArray()
                    homeMemoryContext.take(6).forEach { item ->
                        arr.put(JSONObject().apply {
                            put("asset_name", item.assetName)
                            put("category_id", item.categoryId)
                            put("service_title", item.serviceTitle)
                            put("last_date", item.lastDateLabel)
                        })
                    }
                    put("home_memory_context", arr)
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
                        val detectedLanguage = json.optClean("detected_language") ?: "en"
                        val confidence = (json.optClean("confidence") ?: "medium").lowercase()

                        if (!isSupported) {
                            val unsupportedMsg = json.optClean("unsupported_reason")
                                ?: json.optClean("error")
                                ?: "This request is outside our 4 supported home services."
                            return@withContext CategoryDetectionResult(
                                success = false,
                                supported = false,
                                detectedLanguage = detectedLanguage,
                                confidence = confidence,
                                unsupportedReason = unsupportedMsg,
                                error = unsupportedMsg
                            )
                        }

                        val rawCategory = json.optClean("category").orEmpty()
                        val mappedId = json.optClean("category_id") ?: mapCategoryToId(rawCategory)

                        if (mappedId != null) {
                            val specificProblem = json.optClean("specific_problem")
                            val summary = json.optClean("technician_summary")
                                ?: json.optClean("service_note")
                                ?: "Service requested"
                            val bookingType = json.optClean("booking_type")
                                ?.lowercase()
                                ?.takeIf { it in ALLOWED_BOOKING_TYPES } ?: "diagnostic"
                            val needsClarification = json.optBoolean("needs_clarification", false)
                            val clarifQuestion = json.optClean("clarification_question")
                                ?.takeIf { needsClarification }

                            val serverToday = validateKarachiDate(json.optClean("karachi_today_iso"))?.let { LocalDate.parse(it) }
                                ?: LocalDate.now(KARACHI_ZONE)
                            val requestedDate = validateKarachiDate(json.optClean("requested_date_iso"), serverToday)
                                ?: localSignals.requestedDateIso
                            val timeWindow = json.optClean("preferred_time_window") ?: localSignals.preferredTimeWindow
                            val scheduleLabel = json.optClean("preferred_schedule_label")
                                ?: if (requestedDate != null || timeWindow != null) localSignals.preferredScheduleLabel else null
                            val aiUrgency = json.optClean("urgency")?.lowercase()?.takeIf { it in ALLOWED_URGENCY }
                                ?: localSignals.urgency
                            val flex = json.optClean("schedule_flexibility") ?: localSignals.scheduleFlexibility
                            val serverCandidates = extractExplicitBudgetCandidates(combined)
                            val budget = if (json.has("explicit_budget_rs") && !json.isNull("explicit_budget_rs")) {
                                val candidate = json.optInt("explicit_budget_rs", 0)
                                candidate.takeIf { it >= 200 && it in serverCandidates }
                            } else {
                                localSignals.explicitBudgetRs
                            }
                            val rawHazard = json.optClean("hazard_category")?.takeIf { it in ALLOWED_HAZARDS }
                                ?: localSignals.hazardCategory
                            val isSafety = rawHazard != "none" || json.optBoolean("safety_sensitive", false)
                            val hazardCategory = if (isSafety && rawHazard == "none") "electrical_arcing_or_shock" else rawHazard
                            val safetyNotice = getVettedHazardNotice(hazardCategory, detectedLanguage)
                            val assetName = json.optClean("asset_name") ?: localSignals.detectedAssetName
                            val isRecurring = json.optBoolean("is_recurring_issue", false)
                            val missingArr = json.optJSONArray("missing_essential_info")
                            val missingList = buildList {
                                if (missingArr != null) {
                                    for (i in 0 until missingArr.length()) {
                                        missingArr.optString(i).takeIf { it.isNotBlank() && it != "null" }?.let { add(it) }
                                    }
                                }
                            }

                            return@withContext CategoryDetectionResult(
                                success = true,
                                supported = true,
                                category = rawCategory,
                                categoryId = mappedId,
                                specificProblem = specificProblem,
                                serviceNote = summary,
                                confidence = confidence,
                                bookingType = bookingType,
                                assetName = assetName,
                                requestedDateIso = requestedDate,
                                preferredTimeWindow = timeWindow,
                                preferredScheduleLabel = scheduleLabel,
                                aiUrgency = aiUrgency,
                                scheduleFlexibility = flex,
                                explicitBudgetRs = budget,
                                hazardCategory = hazardCategory,
                                isSafetySensitive = isSafety,
                                safetyNotice = safetyNotice,
                                isRecurringIssue = isRecurring,
                                missingEssentialInfo = missingList,
                                needsClarification = clarifQuestion != null,
                                clarificationQuestion = clarifQuestion,
                                detectedLanguage = detectedLanguage
                            )
                        }
                    }

                    val fallback = localHeuristicClassify(combined)
                    return@withContext fallback ?: CategoryDetectionResult(
                        success = false,
                        supported = false,
                        usedLocalFallback = true,
                        error = json.optClean("error") ?: "Could not classify issue. Please select a category manually."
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
        } catch (_: Exception) {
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
     * Extracts Asia/Karachi relative dates, urgency, budgets & safety signals truthfully without invented defaults.
     */
    fun localHeuristicClassify(
        description: String,
        todayKarachi: LocalDate = LocalDate.now(KARACHI_ZONE)
    ): CategoryDetectionResult? {
        val trimmed = description.trim()
        val lower = trimmed.lowercase()
        val hasUrduScript = trimmed.any { it in '\u0600'..'\u06FF' }
        val isRomanUrdu = !hasUrduScript && listOf(
            "nahi", "nhi", "raha", "rahi", "gaya", "gayi", "pani", "nal", "bijli",
            "thanda", "chal", "karna", "karwa", "kharab", "tapak", "pankha", "kal", "aaj", "fawran", "shaam", "subah"
        ).any { lower.contains(it) }
        val lang = when {
            hasUrduScript -> "ur"
            isRomanUrdu -> "roman_ur"
            else -> "en"
        }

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

        val signals = extractStructuredSignals(trimmed, todayKarachi, lang)

        val match: Triple<String, String, Pair<String, String>>? = when {
            lower.contains("fridge") || lower.contains("refrigerator") || lower.contains("freezer") ||
                lower.contains("microwave") || lower.contains("oven") || lower.contains("washing machine") ||
                lower.contains("dispenser") || lower.contains("appliance") ||
                lower.contains("فریج") || lower.contains("واشنگ") || lower.contains("اوون") -> {
                Triple("Appliance Repair", "appliance_repair", "Home appliance inspection & repair" to "diagnostic")
            }
            lower.contains("ac") || lower.contains("a/c") || lower.contains("air condition") ||
                lower.contains("cooling") || lower.contains("chilling") || lower.contains("compressor") ||
                lower.contains("thanda") || lower.contains("اے سی") || lower.contains("ٹھنڈا") ||
                lower.contains("گیس") -> {
                val isRoutineService = lower.contains("service") || lower.contains("clean") || lower.contains("wash") || lower.contains("dhul")
                Triple(
                    "AC & Climate",
                    "ac_repair",
                    (if (isRoutineService) "Routine AC servicing & cleaning" else "AC cooling inspection & repair") to
                        (if (isRoutineService) "instant" else "diagnostic")
                )
            }
            lower.contains("tap") || lower.contains("pipe") || lower.contains("leak") ||
                lower.contains("drain") || lower.contains("geyser") || lower.contains("flush") ||
                lower.contains("plumb") || lower.contains("faucet") || lower.contains("sink") ||
                lower.contains("water motor") || lower.contains("tank") || lower.contains("nal") ||
                lower.contains("pani") || lower.contains("tapak") || lower.contains("نل") ||
                lower.contains("پانی") || lower.contains("لیک") || lower.contains("گیزر") -> {
                Triple("Plumbing & Water", "plumbing", "Plumbing & water fitting repair" to "custom_quote")
            }
            lower.contains("fan") || lower.contains("switch") || lower.contains("wiring") ||
                lower.contains("electric") || lower.contains("breaker") || lower.contains("short circuit") ||
                lower.contains("light") || lower.contains("ups") || lower.contains("inverter") ||
                lower.contains("socket") || lower.contains("bijli") || lower.contains("pankha") ||
                lower.contains("بجلی") || lower.contains("پنکھا") || lower.contains("سوئچ") ||
                lower.contains("چنگاری") -> {
                val isDiagnosticElec = lower.contains("trip") || lower.contains("short") || lower.contains("spark") || lower.contains("breaker")
                Triple(
                    "Electrical & Power",
                    "electrical",
                    "Electrical inspection & wiring repair" to (if (isDiagnosticElec) "diagnostic" else "custom_quote")
                )
            }
            else -> null
        }

        return match?.let { (cat, catId, pair) ->
            CategoryDetectionResult(
                success = true,
                supported = true,
                category = cat,
                categoryId = catId,
                specificProblem = pair.first,
                serviceNote = pair.first,
                confidence = "high",
                bookingType = pair.second,
                assetName = signals.detectedAssetName,
                requestedDateIso = signals.requestedDateIso,
                preferredTimeWindow = signals.preferredTimeWindow,
                preferredScheduleLabel = signals.preferredScheduleLabel,
                aiUrgency = signals.urgency,
                scheduleFlexibility = signals.scheduleFlexibility,
                explicitBudgetRs = signals.explicitBudgetRs,
                hazardCategory = signals.hazardCategory,
                isSafetySensitive = signals.isSafetySensitive,
                safetyNotice = signals.safetyNotice,
                detectedLanguage = lang,
                usedLocalFallback = true
            )
        }
    }
}
