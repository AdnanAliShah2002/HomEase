package com.example.data.remote

import com.example.data.model.BookingType

enum class ConciergeActionLevel(val level: Int) {
    READ_ONLY(1),
    PREPARATION(2),
    CONSEQUENTIAL(3)
}

enum class ConciergeActionType(val wireName: String, val level: ConciergeActionLevel) {
    GET_SERVICE_CATALOG("get_service_catalog", ConciergeActionLevel.READ_ONLY),
    GET_HOME_MEMORY("get_home_memory", ConciergeActionLevel.READ_ONLY),
    GET_CUSTOMER_BOOKINGS("get_customer_bookings", ConciergeActionLevel.READ_ONLY),
    GET_JOB_OFFERS("get_job_offers", ConciergeActionLevel.READ_ONLY),
    COMPARE_JOB_OFFERS("compare_job_offers", ConciergeActionLevel.READ_ONLY),
    GET_SMART_BOOKING_STATUS("get_smart_booking_status", ConciergeActionLevel.READ_ONLY),
    EXPLAIN_BOOKING_STATUS("explain_booking_status", ConciergeActionLevel.READ_ONLY),
    CHECK_PRIOR_TECHNICIAN_AVAILABILITY("check_prior_technician_availability", ConciergeActionLevel.READ_ONLY),
    UPDATE_SERVICE_DRAFT("update_service_draft", ConciergeActionLevel.PREPARATION),
    PREPARE_BOOKING_SUBMISSION("prepare_booking_submission", ConciergeActionLevel.PREPARATION),
    PREPARE_ACCEPT_OFFER("prepare_accept_offer", ConciergeActionLevel.PREPARATION),
    PREPARE_APPROVE_QUOTE("prepare_approve_quote", ConciergeActionLevel.PREPARATION),
    PREPARE_CANCEL_BOOKING("prepare_cancel_booking", ConciergeActionLevel.PREPARATION),
    PREPARE_RESCHEDULE_BOOKING("prepare_reschedule_booking", ConciergeActionLevel.PREPARATION),
    PREPARE_SMART_BOOKING_POLICY("prepare_smart_booking_policy", ConciergeActionLevel.PREPARATION),
    PREPARE_BUDGET_ADJUSTMENT("prepare_budget_adjustment", ConciergeActionLevel.PREPARATION),
    CANCEL_SMART_BOOKING_POLICY("cancel_smart_booking_policy", ConciergeActionLevel.PREPARATION),
    SUBMIT_SERVICE_REQUEST("submit_service_request", ConciergeActionLevel.CONSEQUENTIAL),
    ACCEPT_JOB_OFFER("accept_job_offer", ConciergeActionLevel.CONSEQUENTIAL),
    APPROVE_DIAGNOSTIC_QUOTE("approve_diagnostic_quote", ConciergeActionLevel.CONSEQUENTIAL),
    CANCEL_BOOKING("cancel_booking", ConciergeActionLevel.CONSEQUENTIAL),
    RESCHEDULE_BOOKING("reschedule_booking", ConciergeActionLevel.CONSEQUENTIAL),
    ENABLE_SMART_BOOKING("enable_smart_booking", ConciergeActionLevel.CONSEQUENTIAL),
    ADJUST_BOOKING_BUDGET("adjust_booking_budget", ConciergeActionLevel.CONSEQUENTIAL),
    // Phase 5 Provider Copilot actions
    PROVIDER_GET_DASHBOARD_SUMMARY("provider_get_dashboard_summary", ConciergeActionLevel.READ_ONLY),
    PROVIDER_GET_ELIGIBLE_JOBS("provider_get_eligible_jobs", ConciergeActionLevel.READ_ONLY),
    PROVIDER_EXPLAIN_JOB("provider_explain_job", ConciergeActionLevel.READ_ONLY),
    PROVIDER_GET_MY_OFFERS("provider_get_my_offers", ConciergeActionLevel.READ_ONLY),
    PROVIDER_GET_ASSIGNED_JOBS("provider_get_assigned_jobs", ConciergeActionLevel.READ_ONLY),
    PROVIDER_EXPLAIN_ONBOARDING_STATUS("provider_explain_onboarding_status", ConciergeActionLevel.READ_ONLY),
    PROVIDER_SUGGEST_BID_RANGE("provider_suggest_bid_range", ConciergeActionLevel.READ_ONLY),
    PROVIDER_PREPARE_OFFER("provider_prepare_offer", ConciergeActionLevel.PREPARATION),
    PROVIDER_PREPARE_WITHDRAW_OFFER("provider_prepare_withdraw_offer", ConciergeActionLevel.PREPARATION),
    PROVIDER_PREPARE_ACCEPT_INSTANT("provider_prepare_accept_instant", ConciergeActionLevel.PREPARATION),
    PROVIDER_PREPARE_AVAILABILITY_CHANGE("provider_prepare_availability_change", ConciergeActionLevel.PREPARATION),
    PROVIDER_PREPARE_JOB_STATUS_UPDATE("provider_prepare_job_status_update", ConciergeActionLevel.PREPARATION),
    PROVIDER_PREPARE_DIAGNOSTIC_QUOTE("provider_prepare_diagnostic_quote", ConciergeActionLevel.PREPARATION),
    PROVIDER_PREPARE_CANCEL_BOOKING("provider_prepare_cancel_booking", ConciergeActionLevel.PREPARATION),
    PROVIDER_SUBMIT_OFFER("provider_submit_offer", ConciergeActionLevel.CONSEQUENTIAL),
    PROVIDER_WITHDRAW_OFFER("provider_withdraw_offer", ConciergeActionLevel.CONSEQUENTIAL),
    PROVIDER_ACCEPT_INSTANT_JOB("provider_accept_instant_job", ConciergeActionLevel.CONSEQUENTIAL),
    PROVIDER_UPDATE_AVAILABILITY("provider_update_availability", ConciergeActionLevel.CONSEQUENTIAL),
    PROVIDER_ADVANCE_JOB_STATUS("provider_advance_job_status", ConciergeActionLevel.CONSEQUENTIAL),
    PROVIDER_SUBMIT_DIAGNOSTIC_QUOTE("provider_submit_diagnostic_quote", ConciergeActionLevel.CONSEQUENTIAL),
    PROVIDER_CANCEL_BOOKING("provider_cancel_booking", ConciergeActionLevel.CONSEQUENTIAL);

    companion object {
        fun fromWire(value: String?): ConciergeActionType? {
            val clean = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wireName == clean }
        }
    }
}

data class SmartBookingPolicyConfig(
    val enabled: Boolean = false,
    val maxPriceRs: Int = 1500,
    val minRating: Double? = 4.5,
    val strategy: String = "best_overall",
    val maxWaitMinutes: Int = 30,
    val requirePriorProvider: Boolean = false,
    val preferredPriorProviderId: String? = null,
    val autoNegotiate: Boolean = false
)

data class SmartBookingPolicySnapshot(
    val id: String,
    val jobId: String,
    val status: String, // active | executed | cancelled | expired | failed
    val maxPriceRs: Int,
    val minRating: Double? = null,
    val strategy: String = "best_overall",
    val maxWaitMinutes: Int = 30,
    val expiresAt: String = "",
    val version: Int = 1,
    val statusReason: String? = null,
    val selectedOfferId: String? = null,
    val autoNegotiate: Boolean = false,
    val negotiationState: String = "idle",
    val negotiationCount: Int = 0
)

data class NegotiationEventSnapshot(
    val id: String,
    val eventType: String,
    val actor: String,
    val providerName: String? = null,
    val amountRs: Int? = null,
    val previousAmountRs: Int? = null,
    val summary: String,
    val createdAt: String = ""
)

data class DispatchProgressSnapshot(
    val jobId: String,
    val jobStatus: String,
    val assignmentSource: String = "manual",
    val pendingOffersCount: Int = 0,
    val eligibleOnlineCount: Int = 0,
    val currentStage: Int = 1,
    val stageRadiusKm: Double = 10.0,
    val maxRadiusKm: Double = 40.0,
    val notifiedCountTotal: Int = 0,
    val dispatchStatus: String = "active",
    val latestPolicy: SmartBookingPolicySnapshot? = null,
    val negotiationStage: String = "searching",
    val activeCounteroffersCount: Int = 0,
    val negotiationEvents: List<NegotiationEventSnapshot> = emptyList()
)

data class ConciergeDraftPlan(
    val categoryId: String? = null,
    val categoryTitle: String? = null,
    val specificProblem: String? = null,
    val serviceNote: String? = null,
    val assetName: String? = null,
    val bookingType: String? = null,
    val dispatchMode: String? = null,
    val requestedDateIso: String? = null,
    val preferredTimeWindow: String? = null,
    val preferredScheduleLabel: String? = null,
    val scheduleFlexibility: String? = null,
    val urgency: String? = null,
    val explicitBudgetRs: Int? = null,
    val diagnosticFeeRs: Int? = null,
    val cityArea: String? = null,
    val fullAddress: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val addressConfirmed: Boolean = false,
    val hazardCategory: String? = null,
    val safetyNotice: String? = null,
    val isSafetySensitive: Boolean = false,
    val relatedPriorJobId: String? = null,
    val priorServiceContext: String? = null,
    val usePriorContext: Boolean = false
) {
    fun toDetectionResult(): CategoryDetectionResult {
        val normCat = categoryId ?: "plumbing"
        return CategoryDetectionResult(
            success = true,
            supported = true,
            category = categoryTitle ?: "Plumbing & Water",
            categoryId = normCat,
            specificProblem = specificProblem,
            serviceNote = serviceNote,
            confidence = "high",
            bookingType = BookingType.fromWireValue(bookingType).wireValue,
            assetName = assetName,
            requestedDateIso = requestedDateIso,
            preferredTimeWindow = preferredTimeWindow,
            preferredScheduleLabel = preferredScheduleLabel,
            aiUrgency = urgency,
            scheduleFlexibility = scheduleFlexibility,
            explicitBudgetRs = explicitBudgetRs,
            hazardCategory = hazardCategory ?: "none",
            isSafetySensitive = isSafetySensitive,
            safetyNotice = safetyNotice,
            isRecurringIssue = !relatedPriorJobId.isNullOrBlank(),
            needsClarification = false,
            detectedLanguage = "en",
            usedLocalFallback = false
        )
    }
}

data class ConciergeOfferSnapshot(
    val id: String,
    val jobId: String,
    val providerName: String,
    val effectivePriceRs: Int,
    val providerRating: Double,
    val distanceKm: Double,
    val proposedAvailability: String? = null,
    val offerNote: String? = null,
    val isRecommended: Boolean = false,
    val version: Int = 1,
    val ratingCount: Int = 0,
    val proximitySource: String? = null,
    val recommendationReason: String? = null
)

data class ConciergeBookingSnapshot(
    val id: String,
    val serviceTitle: String,
    val categoryId: String,
    val status: String,
    val bookingType: String,
    val budgetRs: Int,
    val agreedPriceRs: Int,
    val quotedRepairPriceRs: Int? = null,
    val quoteApproved: Boolean = false,
    val preferredSchedule: String? = null,
    val providerName: String? = null
)

data class ConciergeConfirmationCard(
    val id: String,
    val conversationId: String,
    val actionName: String,
    val payloadHash: String,
    val targetJobId: String? = null,
    val targetOfferId: String? = null,
    val expectedVersion: Int? = null,
    val status: String = "pending",
    val expiresAtIso: String,
    val title: String,
    val summaryLines: List<String>,
    val primaryAmountRs: Int? = null
) {
    val actionType: ConciergeActionType?
        get() = ConciergeActionType.fromWire(actionName)
}

data class ConciergeNavigationHint(
    val destination: String, // "offers" | "tracking" | "activity" | "quote_review" | "visit_plan"
    val jobId: String? = null,
    val serviceTitle: String? = null
)

data class ProviderScheduleSummary(
    val todayAssignedCount: Int = 0,
    val upcomingScheduledCount: Int = 0,
    val activeAssignedCount: Int = 0,
    val awaitingConfirmationCount: Int = 0,
    val completedCount: Int = 0,
    val eligibleOpportunitiesCount: Int = 0
)

data class ProviderOnboardingDraft(
    val fullName: String? = null,
    val hasCnicNumber: Boolean = false,
    val hasDateOfBirth: Boolean = false,
    val cityArea: String? = null,
    val homeAddress: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val serviceCategories: List<String> = emptyList(),
    val yearsOfExperience: Int? = null,
    val serviceRadiusKm: Int? = null,
    val businessName: String? = null,
    val bio: String? = null,
    val referenceName: String? = null,
    val payoutMethod: String? = null,
    val hasPayoutAccountNumber: Boolean = false,
    val focusedCard: String = "identity",
    val hasProfilePhoto: Boolean = false,
    val hasCnicFront: Boolean = false,
    val hasCnicBack: Boolean = false,
    val hasBusinessPhoto: Boolean = false
)

data class ProviderEarningsSummary(
    val completedAgreedValueRs: Long = 0,
    val awaitingConfirmationValueRs: Long = 0,
    val activePipelineValueRs: Long = 0,
    val recordedInAppPaymentsRs: Long = 0,
    val paymentStatusSummary: String = "agreed_value_only_no_inapp_settlement_ledger"
)

data class ProviderOnboardingChecklist(
    val hasProfilePhoto: Boolean = false,
    val hasCnicNumber: Boolean = false,
    val hasCnicFront: Boolean = false,
    val hasCnicBack: Boolean = false,
    val hasHomeAddress: Boolean = false,
    val hasCategories: Boolean = false,
    val hasPayoutMethod: Boolean = false
)

data class ProviderDashboardSummary(
    val hasProviderProfile: Boolean = false,
    val verificationStatus: String = "pending",
    val isApproved: Boolean = false,
    val rejectionReason: String? = null,
    val isOnline: Boolean = false,
    val availabilityWindow: String = "all_day",
    val serviceRadiusKm: Int = 10,
    val avgRating: Double = 0.0,
    val ratingCount: Int = 0,
    val pendingOffersCount: Int = 0,
    val hasGpsFix: Boolean = false,
    val schedule: ProviderScheduleSummary = ProviderScheduleSummary(),
    val earnings: ProviderEarningsSummary = ProviderEarningsSummary(),
    val onboardingChecklist: ProviderOnboardingChecklist = ProviderOnboardingChecklist(),
    val noJobsReasons: List<String> = emptyList()
)

data class ProviderRankedOpportunity(
    val id: String,
    val categoryId: String,
    val serviceTitle: String,
    val description: String = "",
    val cityArea: String = "",
    val budgetRs: Int = 0,
    val bookingType: String = "custom_quote",
    val diagnosticFeeRs: Int = 0,
    val urgency: String = "standard",
    val preferredSchedule: String? = null,
    val requestedDate: String? = null,
    val preferredTimeWindow: String? = null,
    val distanceKm: Double? = null,
    val proximitySource: String? = null,
    val matchScore: Double = 0.0,
    val matchReason: String? = null,
    val hasMyOffer: Boolean = false,
    val myOfferId: String? = null,
    val myOfferPriceRs: Int? = null,
    val myOfferStatus: String? = null
)

object SpokenBidPriceParser {
    private val urduDigitMap = mapOf(
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )
    private val units = mapOf(
        "ek" to 1, "aik" to 1, "one" to 1,
        "do" to 2, "two" to 2,
        "teen" to 3, "three" to 3,
        "char" to 4, "chaar" to 4, "four" to 4,
        "paanch" to 5, "panch" to 5, "five" to 5,
        "chhe" to 6, "che" to 6, "six" to 6,
        "saat" to 7, "sat" to 7, "seven" to 7,
        "aath" to 8, "ath" to 8, "eight" to 8,
        "nau" to 9, "no" to 9, "nine" to 9,
        "das" to 10, "ten" to 10,
        "gyarah" to 11, "barah" to 12, "terah" to 13, "chaudah" to 14,
        "pandrah" to 15, "pandra" to 15, "fifteen" to 15,
        "solah" to 16, "satrah" to 17, "atharah" to 18, "unnis" to 19,
        "bees" to 20, "twenty" to 20,
        "pachees" to 25, "pachis" to 25, "twentyfive" to 25,
        "tees" to 30, "chalees" to 40, "pachaas" to 50
    )

    fun normalizeDigits(raw: String): String =
        raw.map { urduDigitMap[it] ?: it }.joinToString("")

    fun parsePkrAmount(raw: String): Int? {
        val cleaned = normalizeDigits(raw)
            .lowercase()
            .replace(",", "")
            .replace(".", " ")
            .trim()
        Regex("""(?:rs|pkr)?\s*(\d{3,6})\b""").findAll(cleaned).firstOrNull()?.let { m ->
            return m.groupValues[1].toIntOrNull()?.takeIf { it in 100..500000 }
        }
        if (cleaned.contains("dedh") && (cleaned.contains("hazaar") || cleaned.contains("hazar"))) return 1500
        if (cleaned.contains("dhai") && (cleaned.contains("hazaar") || cleaned.contains("hazar"))) return 2500
        val tokens = cleaned.split(Regex("""\s+""")).filter { it.isNotBlank() }
        var total = 0
        var matched = false
        var i = 0
        while (i < tokens.size) {
            val w = tokens[i]
            if (w == "hazaar" || w == "hazar" || w == "thousand") {
                val mult = if (i > 0) (tokens[i - 1].toIntOrNull() ?: units[tokens[i - 1]] ?: 1) else 1
                total += mult * 1000
                matched = true
            } else if (w == "sau" || w == "so" || w == "hundred") {
                val mult = if (i > 0) (tokens[i - 1].toIntOrNull() ?: units[tokens[i - 1]] ?: 1) else 1
                total += mult * 100
                matched = true
            }
            i++
        }
        if (matched && total in 100..500000) return total
        return null
    }

    fun isOutlierAgainstBudget(offerPriceRs: Int, budgetRs: Int): Boolean {
        if (budgetRs <= 0 || offerPriceRs <= 0) return false
        return offerPriceRs < (budgetRs * 0.25) || offerPriceRs > (budgetRs * 3.0)
    }
}

data class ConciergeCards(
    val draft: ConciergeDraftPlan? = null,
    val bookings: List<ConciergeBookingSnapshot> = emptyList(),
    val offers: List<ConciergeOfferSnapshot> = emptyList(),
    val offersJobId: String? = null,
    val confirmation: ConciergeConfirmationCard? = null,
    val navigation: ConciergeNavigationHint? = null,
    val smartBookingStatus: DispatchProgressSnapshot? = null,
    val providerOpportunities: List<ProviderRankedOpportunity> = emptyList(),
    val providerDashboard: ProviderDashboardSummary? = null
)

data class ConciergeMessage(
    val id: String,
    val role: String, // "user" | "assistant"
    val content: String,
    val cards: ConciergeCards? = null,
    val createdAt: String = ""
)

data class ConciergeHistoryResponse(
    val success: Boolean,
    val assistantRole: String = "customer",
    val conversationId: String? = null,
    val draft: ConciergeDraftPlan? = null,
    val messages: List<ConciergeMessage> = emptyList(),
    val pendingConfirmation: ConciergeConfirmationCard? = null,
    val aiEnabled: Boolean = true,
    val actionsEnabled: Boolean = true,
    val smartBookingEnabled: Boolean = true,
    val providerCopilotEnabled: Boolean = true,
    val providerCopilotActionsEnabled: Boolean = true,
    val activeSmartPolicy: SmartBookingPolicySnapshot? = null,
    val error: String? = null
)

data class ConciergeTurnResponse(
    val success: Boolean,
    val assistantRole: String = "customer",
    val conversationId: String? = null,
    val assistantMessage: ConciergeMessage? = null,
    val draft: ConciergeDraftPlan? = null,
    val pendingConfirmation: ConciergeConfirmationCard? = null,
    val fallbackToManual: Boolean = false,
    val actionsEnabled: Boolean = true,
    val errorCode: String? = null,
    val error: String? = null
)

data class ConciergeConfirmResponse(
    val success: Boolean,
    val idempotentReplay: Boolean = false,
    val assistantMessage: String? = null,
    val actionName: String? = null,
    val createdJobId: String? = null,
    val error: String? = null
)
