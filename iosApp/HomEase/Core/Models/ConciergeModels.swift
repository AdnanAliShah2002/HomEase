import Foundation

enum ConciergeActionLevel: Int, Codable {
    case readOnly = 1
    case preparation = 2
    case consequential = 3
}

enum ConciergeActionType: String, CaseIterable, Codable {
    case getServiceCatalog = "get_service_catalog"
    case getHomeMemory = "get_home_memory"
    case getCustomerBookings = "get_customer_bookings"
    case getJobOffers = "get_job_offers"
    case compareJobOffers = "compare_job_offers"
    case getSmartBookingStatus = "get_smart_booking_status"
    case explainBookingStatus = "explain_booking_status"
    case checkPriorTechnicianAvailability = "check_prior_technician_availability"
    case updateServiceDraft = "update_service_draft"
    case prepareBookingSubmission = "prepare_booking_submission"
    case prepareAcceptOffer = "prepare_accept_offer"
    case prepareApproveQuote = "prepare_approve_quote"
    case prepareCancelBooking = "prepare_cancel_booking"
    case prepareRescheduleBooking = "prepare_reschedule_booking"
    case prepareSmartBookingPolicy = "prepare_smart_booking_policy"
    case prepareBudgetAdjustment = "prepare_budget_adjustment"
    case cancelSmartBookingPolicy = "cancel_smart_booking_policy"
    case submitServiceRequest = "submit_service_request"
    case acceptJobOffer = "accept_job_offer"
    case approveDiagnosticQuote = "approve_diagnostic_quote"
    case cancelBooking = "cancel_booking"
    case rescheduleBooking = "reschedule_booking"
    case enableSmartBooking = "enable_smart_booking"
    case adjustBookingBudget = "adjust_booking_budget"

    var level: ConciergeActionLevel {
        switch self {
        case .getServiceCatalog, .getHomeMemory, .getCustomerBookings,
             .getJobOffers, .compareJobOffers, .getSmartBookingStatus,
             .explainBookingStatus, .checkPriorTechnicianAvailability:
            return .readOnly
        case .updateServiceDraft, .prepareBookingSubmission, .prepareAcceptOffer,
             .prepareApproveQuote, .prepareCancelBooking, .prepareRescheduleBooking,
             .prepareSmartBookingPolicy, .prepareBudgetAdjustment, .cancelSmartBookingPolicy:
            return .preparation
        case .submitServiceRequest, .acceptJobOffer, .approveDiagnosticQuote,
             .cancelBooking, .rescheduleBooking, .enableSmartBooking, .adjustBookingBudget:
            return .consequential
        }
    }
}

struct SmartBookingPolicyConfig: Equatable {
    var enabled: Bool = false
    var maxPriceRs: Int = 1500
    var minRating: Double? = 4.5
    var strategy: String = "best_overall"
    var maxWaitMinutes: Int = 30
    var requirePriorProvider: Bool = false
    var preferredPriorProviderId: String? = nil
}

struct SmartBookingPolicySnapshot: Identifiable, Equatable {
    let id: String
    let jobId: String
    let status: String
    let maxPriceRs: Int
    var minRating: Double? = nil
    var strategy: String = "best_overall"
    var maxWaitMinutes: Int = 30
    var expiresAt: String = ""
    var version: Int = 1
    var statusReason: String? = nil
    var selectedOfferId: String? = nil
}

struct DispatchProgressSnapshot: Equatable {
    let jobId: String
    let jobStatus: String
    var assignmentSource: String = "manual"
    var pendingOffersCount: Int = 0
    var eligibleOnlineCount: Int = 0
    var currentStage: Int = 1
    var stageRadiusKm: Double = 10.0
    var maxRadiusKm: Double = 40.0
    var notifiedCountTotal: Int = 0
    var dispatchStatus: String = "active"
    var latestPolicy: SmartBookingPolicySnapshot? = nil
}

struct ConciergeDraftPlan: Codable, Equatable {
    var categoryId: String?
    var categoryTitle: String?
    var specificProblem: String?
    var serviceNote: String?
    var assetName: String?
    var bookingType: String?
    var dispatchMode: String?
    var requestedDateIso: String?
    var preferredTimeWindow: String?
    var preferredScheduleLabel: String?
    var scheduleFlexibility: String?
    var urgency: String?
    var explicitBudgetRs: Int?
    var diagnosticFeeRs: Int?
    var cityArea: String?
    var fullAddress: String?
    var lat: Double?
    var lng: Double?
    var hazardCategory: String?
    var safetyNotice: String?
    var isSafetySensitive: Bool = false
    var relatedPriorJobId: String?
    var priorServiceContext: String?
    var usePriorContext: Bool = false

    func toDetectionResult() -> CategoryDetectionResult {
        let cat = categoryId ?? "plumbing"
        return CategoryDetectionResult(
            success: true,
            supported: true,
            category: categoryTitle ?? "Plumbing & Water",
            categoryId: cat,
            specificProblem: specificProblem,
            serviceNote: serviceNote,
            confidence: "high",
            bookingType: BookingType(wireValue: bookingType).rawValue,
            assetName: assetName,
            requestedDateIso: requestedDateIso,
            preferredTimeWindow: preferredTimeWindow,
            preferredScheduleLabel: preferredScheduleLabel,
            aiUrgency: urgency,
            scheduleFlexibility: scheduleFlexibility,
            explicitBudgetRs: explicitBudgetRs,
            hazardCategory: hazardCategory ?? "none",
            isSafetySensitive: isSafetySensitive,
            safetyNotice: safetyNotice,
            isRecurringIssue: !(relatedPriorJobId ?? "").isEmpty,
            needsClarification: false,
            clarificationQuestion: nil,
            detectedLanguage: "en",
            unsupportedReason: nil,
            usedLocalFallback: false
        )
    }
}

struct ConciergeOfferSnapshot: Identifiable, Equatable {
    let id: String
    let jobId: String
    let providerName: String
    let effectivePriceRs: Int
    let providerRating: Double
    let distanceKm: Double
    let proposedAvailability: String?
    let offerNote: String?
    let isRecommended: Bool
    let version: Int
    var ratingCount: Int = 0
    var proximitySource: String? = nil
    var recommendationReason: String? = nil
}

struct ConciergeBookingSnapshot: Identifiable, Equatable {
    let id: String
    let serviceTitle: String
    let categoryId: String
    let status: String
    let bookingType: String
    let budgetRs: Int
    let agreedPriceRs: Int
    let quotedRepairPriceRs: Int?
    let quoteApproved: Bool
    let preferredSchedule: String?
    let providerName: String?
}

struct ConciergeConfirmationCard: Identifiable, Equatable {
    let id: String
    let conversationId: String
    let actionName: String
    let payloadHash: String
    let targetJobId: String?
    let targetOfferId: String?
    let expectedVersion: Int?
    let status: String
    let expiresAtIso: String
    let title: String
    let summaryLines: [String]
    let primaryAmountRs: Int?

    var actionType: ConciergeActionType? {
        ConciergeActionType(rawValue: actionName)
    }
}

struct ConciergeNavigationHint: Equatable {
    let destination: String
    var jobId: String? = nil
    var serviceTitle: String? = nil
}

struct ConciergeCards: Equatable {
    var draft: ConciergeDraftPlan?
    var bookings: [ConciergeBookingSnapshot] = []
    var offers: [ConciergeOfferSnapshot] = []
    var offersJobId: String?
    var confirmation: ConciergeConfirmationCard?
    var navigation: ConciergeNavigationHint?
    var smartBookingStatus: DispatchProgressSnapshot?
}

struct ConciergeMessage: Identifiable, Equatable {
    let id: String
    let role: String
    let content: String
    var cards: ConciergeCards?
    var createdAt: String = ""
}

struct ConciergeHistoryResponse {
    let success: Bool
    var conversationId: String? = nil
    var draft: ConciergeDraftPlan? = nil
    var messages: [ConciergeMessage] = []
    var pendingConfirmation: ConciergeConfirmationCard? = nil
    var aiEnabled: Bool = true
    var actionsEnabled: Bool = true
    var smartBookingEnabled: Bool = true
    var activeSmartPolicy: SmartBookingPolicySnapshot? = nil
    var error: String? = nil
}

struct ConciergeTurnResponse {
    let success: Bool
    var conversationId: String? = nil
    var assistantMessage: ConciergeMessage? = nil
    var draft: ConciergeDraftPlan? = nil
    var pendingConfirmation: ConciergeConfirmationCard? = nil
    var fallbackToManual: Bool = false
    var actionsEnabled: Bool = true
    var errorCode: String? = nil
    var error: String? = nil
}

struct ConciergeConfirmResponse {
    let success: Bool
    var idempotentReplay: Bool = false
    var assistantMessage: String? = nil
    var actionName: String? = nil
    var createdJobId: String? = nil
    var error: String? = nil
}
