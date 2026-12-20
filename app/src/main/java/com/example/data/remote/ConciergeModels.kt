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
    ADJUST_BOOKING_BUDGET("adjust_booking_budget", ConciergeActionLevel.CONSEQUENTIAL);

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
    val preferredPriorProviderId: String? = null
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
    val selectedOfferId: String? = null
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
    val latestPolicy: SmartBookingPolicySnapshot? = null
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

data class ConciergeCards(
    val draft: ConciergeDraftPlan? = null,
    val bookings: List<ConciergeBookingSnapshot> = emptyList(),
    val offers: List<ConciergeOfferSnapshot> = emptyList(),
    val offersJobId: String? = null,
    val confirmation: ConciergeConfirmationCard? = null,
    val navigation: ConciergeNavigationHint? = null,
    val smartBookingStatus: DispatchProgressSnapshot? = null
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
    val conversationId: String? = null,
    val draft: ConciergeDraftPlan? = null,
    val messages: List<ConciergeMessage> = emptyList(),
    val pendingConfirmation: ConciergeConfirmationCard? = null,
    val aiEnabled: Boolean = true,
    val actionsEnabled: Boolean = true,
    val smartBookingEnabled: Boolean = true,
    val activeSmartPolicy: SmartBookingPolicySnapshot? = null,
    val error: String? = null
)

data class ConciergeTurnResponse(
    val success: Boolean,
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
