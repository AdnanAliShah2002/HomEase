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
    case explainBookingStatus = "explain_booking_status"
    case checkPriorTechnicianAvailability = "check_prior_technician_availability"
    case updateServiceDraft = "update_service_draft"
    case prepareBookingSubmission = "prepare_booking_submission"
    case prepareAcceptOffer = "prepare_accept_offer"
    case prepareApproveQuote = "prepare_approve_quote"
    case prepareCancelBooking = "prepare_cancel_booking"
    case prepareRescheduleBooking = "prepare_reschedule_booking"
    case submitServiceRequest = "submit_service_request"
    case acceptJobOffer = "accept_job_offer"
    case approveDiagnosticQuote = "approve_diagnostic_quote"
    case cancelBooking = "cancel_booking"
    case rescheduleBooking = "reschedule_booking"

    var level: ConciergeActionLevel {
        switch self {
        case .getServiceCatalog, .getHomeMemory, .getCustomerBookings,
             .getJobOffers, .explainBookingStatus, .checkPriorTechnicianAvailability:
            return .readOnly
        case .updateServiceDraft, .prepareBookingSubmission, .prepareAcceptOffer,
             .prepareApproveQuote, .prepareCancelBooking, .prepareRescheduleBooking:
            return .preparation
        case .submitServiceRequest, .acceptJobOffer, .approveDiagnosticQuote,
             .cancelBooking, .rescheduleBooking:
            return .consequential
        }
    }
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
