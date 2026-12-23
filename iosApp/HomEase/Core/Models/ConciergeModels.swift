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
    // Phase 5 Provider Copilot actions
    case providerGetDashboardSummary = "provider_get_dashboard_summary"
    case providerGetEligibleJobs = "provider_get_eligible_jobs"
    case providerExplainJob = "provider_explain_job"
    case providerGetMyOffers = "provider_get_my_offers"
    case providerGetAssignedJobs = "provider_get_assigned_jobs"
    case providerExplainOnboardingStatus = "provider_explain_onboarding_status"
    case providerSuggestBidRange = "provider_suggest_bid_range"
    case providerPrepareOffer = "provider_prepare_offer"
    case providerPrepareWithdrawOffer = "provider_prepare_withdraw_offer"
    case providerPrepareAcceptInstant = "provider_prepare_accept_instant"
    case providerPrepareAvailabilityChange = "provider_prepare_availability_change"
    case providerPrepareJobStatusUpdate = "provider_prepare_job_status_update"
    case providerPrepareDiagnosticQuote = "provider_prepare_diagnostic_quote"
    case providerPrepareCancelBooking = "provider_prepare_cancel_booking"
    case providerSubmitOffer = "provider_submit_offer"
    case providerWithdrawOffer = "provider_withdraw_offer"
    case providerAcceptInstantJob = "provider_accept_instant_job"
    case providerUpdateAvailability = "provider_update_availability"
    case providerAdvanceJobStatus = "provider_advance_job_status"
    case providerSubmitDiagnosticQuote = "provider_submit_diagnostic_quote"
    case providerCancelBooking = "provider_cancel_booking"

    var level: ConciergeActionLevel {
        switch self {
        case .getServiceCatalog, .getHomeMemory, .getCustomerBookings,
             .getJobOffers, .compareJobOffers, .getSmartBookingStatus,
             .explainBookingStatus, .checkPriorTechnicianAvailability,
             .providerGetDashboardSummary, .providerGetEligibleJobs,
             .providerExplainJob, .providerGetMyOffers, .providerGetAssignedJobs,
             .providerExplainOnboardingStatus, .providerSuggestBidRange:
            return .readOnly
        case .updateServiceDraft, .prepareBookingSubmission, .prepareAcceptOffer,
             .prepareApproveQuote, .prepareCancelBooking, .prepareRescheduleBooking,
             .prepareSmartBookingPolicy, .prepareBudgetAdjustment, .cancelSmartBookingPolicy,
             .providerPrepareOffer, .providerPrepareWithdrawOffer, .providerPrepareAcceptInstant,
             .providerPrepareAvailabilityChange, .providerPrepareJobStatusUpdate,
             .providerPrepareDiagnosticQuote, .providerPrepareCancelBooking:
            return .preparation
        case .submitServiceRequest, .acceptJobOffer, .approveDiagnosticQuote,
             .cancelBooking, .rescheduleBooking, .enableSmartBooking, .adjustBookingBudget,
             .providerSubmitOffer, .providerWithdrawOffer, .providerAcceptInstantJob,
             .providerUpdateAvailability, .providerAdvanceJobStatus,
             .providerSubmitDiagnosticQuote, .providerCancelBooking:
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
    var autoNegotiate: Bool = false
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
    var autoNegotiate: Bool = false
    var negotiationState: String = "idle"
    var negotiationCount: Int = 0
}

struct NegotiationEventSnapshot: Identifiable, Equatable {
    let id: String
    let eventType: String
    let actor: String
    var providerName: String? = nil
    var amountRs: Int? = nil
    var previousAmountRs: Int? = nil
    let summary: String
    var createdAt: String = ""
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
    var negotiationStage: String = "searching"
    var activeCounteroffersCount: Int = 0
    var negotiationEvents: [NegotiationEventSnapshot] = []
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
    var addressConfirmed: Bool = false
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

struct ProviderScheduleSummary: Equatable {
    var todayAssignedCount: Int = 0
    var upcomingScheduledCount: Int = 0
    var activeAssignedCount: Int = 0
    var awaitingConfirmationCount: Int = 0
    var completedCount: Int = 0
    var eligibleOpportunitiesCount: Int = 0
}

struct ProviderOnboardingDraft: Equatable {
    var fullName: String?
    var hasCnicNumber: Bool = false
    var hasDateOfBirth: Bool = false
    var cityArea: String?
    var homeAddress: String?
    var lat: Double?
    var lng: Double?
    var serviceCategories: [String] = []
    var yearsOfExperience: Int?
    var serviceRadiusKm: Int?
    var businessName: String?
    var bio: String?
    var referenceName: String?
    var payoutMethod: String?
    var hasPayoutAccountNumber: Bool = false
    var focusedCard: String = "identity"
    var hasProfilePhoto: Bool = false
    var hasCnicFront: Bool = false
    var hasCnicBack: Bool = false
    var hasBusinessPhoto: Bool = false

    static func fromDictionary(_ dict: [String: Any]) -> ProviderOnboardingDraft {
        func str(_ k: String) -> String? {
            guard let v = dict[k] as? String else { return nil }
            let t = v.trimmingCharacters(in: .whitespacesAndNewlines)
            return t.isEmpty || t.caseInsensitiveCompare("null") == .orderedSame ? nil : t
        }
        return ProviderOnboardingDraft(
            fullName: str("full_name"),
            hasCnicNumber: dict["has_cnic_number"] as? Bool ?? false,
            hasDateOfBirth: dict["has_date_of_birth"] as? Bool ?? false,
            cityArea: str("city_area"),
            homeAddress: str("home_address"),
            lat: dict["lat"] as? Double,
            lng: dict["lng"] as? Double,
            serviceCategories: dict["service_categories"] as? [String] ?? [],
            yearsOfExperience: dict["years_of_experience"] as? Int,
            serviceRadiusKm: dict["service_radius_km"] as? Int,
            businessName: str("business_name"),
            bio: str("bio"),
            referenceName: str("reference_name"),
            payoutMethod: str("payout_method"),
            hasPayoutAccountNumber: dict["has_payout_account_number"] as? Bool ?? false,
            focusedCard: str("focused_card") ?? "identity",
            hasProfilePhoto: dict["has_profile_photo"] as? Bool ?? false,
            hasCnicFront: dict["has_cnic_front"] as? Bool ?? false,
            hasCnicBack: dict["has_cnic_back"] as? Bool ?? false,
            hasBusinessPhoto: dict["has_business_photo"] as? Bool ?? false
        )
    }
}

struct ProviderEarningsSummary: Equatable {
    var completedAgreedValueRs: Int = 0
    var awaitingConfirmationValueRs: Int = 0
    var activePipelineValueRs: Int = 0
    var recordedInAppPaymentsRs: Int = 0
    var paymentStatusSummary: String = "agreed_value_only_no_inapp_settlement_ledger"
}

struct ProviderOnboardingChecklist: Equatable {
    var hasProfilePhoto: Bool = false
    var hasCnicNumber: Bool = false
    var hasCnicFront: Bool = false
    var hasCnicBack: Bool = false
    var hasHomeAddress: Bool = false
    var hasCategories: Bool = false
    var hasPayoutMethod: Bool = false
}

struct ProviderDashboardSummary: Equatable {
    var hasProviderProfile: Bool = false
    var verificationStatus: String = "pending"
    var isApproved: Bool = false
    var rejectionReason: String? = nil
    var isOnline: Bool = false
    var availabilityWindow: String = "all_day"
    var serviceRadiusKm: Int = 10
    var avgRating: Double = 0.0
    var ratingCount: Int = 0
    var pendingOffersCount: Int = 0
    var hasGpsFix: Bool = false
    var schedule = ProviderScheduleSummary()
    var earnings = ProviderEarningsSummary()
    var onboardingChecklist = ProviderOnboardingChecklist()
    var noJobsReasons: [String] = []
}

struct ProviderRankedOpportunity: Identifiable, Equatable {
    let id: String
    let categoryId: String
    let serviceTitle: String
    var description: String = ""
    var cityArea: String = ""
    var budgetRs: Int = 0
    var bookingType: String = "custom_quote"
    var diagnosticFeeRs: Int = 0
    var urgency: String = "standard"
    var preferredSchedule: String? = nil
    var requestedDate: String? = nil
    var preferredTimeWindow: String? = nil
    var distanceKm: Double? = nil
    var proximitySource: String? = nil
    var matchScore: Double = 0.0
    var matchReason: String? = nil
    var hasMyOffer: Bool = false
    var myOfferId: String? = nil
    var myOfferPriceRs: Int? = nil
    var myOfferStatus: String? = nil
}

enum SpokenBidPriceParser {
    private static let urduDigits: [Character: Character] = [
        "۰": "0", "۱": "1", "۲": "2", "۳": "3", "۴": "4",
        "۵": "5", "۶": "6", "۷": "7", "۸": "8", "۹": "9"
    ]
    private static let units: [String: Int] = [
        "ek": 1, "aik": 1, "one": 1,
        "do": 2, "two": 2,
        "teen": 3, "three": 3,
        "char": 4, "chaar": 4, "four": 4,
        "paanch": 5, "panch": 5, "five": 5,
        "chhe": 6, "che": 6, "six": 6,
        "saat": 7, "sat": 7, "seven": 7,
        "aath": 8, "ath": 8, "eight": 8,
        "nau": 9, "no": 9, "nine": 9,
        "das": 10, "ten": 10,
        "gyarah": 11, "barah": 12, "terah": 13, "chaudah": 14,
        "pandrah": 15, "pandra": 15, "fifteen": 15,
        "solah": 16, "satrah": 17, "atharah": 18, "unnis": 19,
        "bees": 20, "twenty": 20,
        "pachees": 25, "pachis": 25, "twentyfive": 25,
        "tees": 30, "chalees": 40, "pachaas": 50
    ]

    static func normalizeDigits(_ raw: String) -> String {
        String(raw.map { urduDigits[$0] ?? $0 })
    }

    static func parsePkrAmount(_ raw: String) -> Int? {
        let cleaned = normalizeDigits(raw)
            .lowercased()
            .replacingOccurrences(of: ",", with: "")
            .replacingOccurrences(of: ".", with: " ")
            .trimmingCharacters(in: .whitespacesAndNewlines)

        if let regex = try? NSRegularExpression(pattern: #"(?:rs|pkr)?\s*(\d{3,6})\b"#),
           let match = regex.firstMatch(in: cleaned, range: NSRange(cleaned.startIndex..., in: cleaned)),
           let r = Range(match.range(at: 1), in: cleaned),
           let val = Int(cleaned[r]), (100...500_000).contains(val) {
            return val
        }
        if cleaned.contains("dedh") && (cleaned.contains("hazaar") || cleaned.contains("hazar")) { return 1500 }
        if cleaned.contains("dhai") && (cleaned.contains("hazaar") || cleaned.contains("hazar")) { return 2500 }

        let tokens = cleaned.split(whereSeparator: { $0.isWhitespace }).map(String.init)
        var total = 0
        var matched = false
        for (i, w) in tokens.enumerated() {
            if w == "hazaar" || w == "hazar" || w == "thousand" {
                let prev = i > 0 ? (Int(tokens[i - 1]) ?? units[tokens[i - 1]] ?? 1) : 1
                total += prev * 1000
                matched = true
            } else if w == "sau" || w == "so" || w == "hundred" {
                let prev = i > 0 ? (Int(tokens[i - 1]) ?? units[tokens[i - 1]] ?? 1) : 1
                total += prev * 100
                matched = true
            }
        }
        if matched && (100...500_000).contains(total) { return total }
        return nil
    }

    static func isOutlierAgainstBudget(_ offerPriceRs: Int, budgetRs: Int) -> Bool {
        guard budgetRs > 0, offerPriceRs > 0 else { return false }
        return Double(offerPriceRs) < Double(budgetRs) * 0.25 || Double(offerPriceRs) > Double(budgetRs) * 3.0
    }
}

struct ConciergeCards: Equatable {
    var draft: ConciergeDraftPlan?
    var bookings: [ConciergeBookingSnapshot] = []
    var offers: [ConciergeOfferSnapshot] = []
    var offersJobId: String?
    var confirmation: ConciergeConfirmationCard?
    var navigation: ConciergeNavigationHint?
    var smartBookingStatus: DispatchProgressSnapshot?
    var providerOpportunities: [ProviderRankedOpportunity] = []
    var providerDashboard: ProviderDashboardSummary?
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
    var assistantRole: String = "customer"
    var conversationId: String? = nil
    var draft: ConciergeDraftPlan? = nil
    var messages: [ConciergeMessage] = []
    var pendingConfirmation: ConciergeConfirmationCard? = nil
    var aiEnabled: Bool = true
    var actionsEnabled: Bool = true
    var smartBookingEnabled: Bool = true
    var providerCopilotEnabled: Bool = true
    var providerCopilotActionsEnabled: Bool = true
    var activeSmartPolicy: SmartBookingPolicySnapshot? = nil
    var error: String? = nil
}

struct ConciergeTurnResponse {
    let success: Bool
    var assistantRole: String = "customer"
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
