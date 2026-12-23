import Foundation

enum UserRole: String, Codable, CaseIterable {
    case customer = "CUSTOMER"
    case provider = "PROVIDER"

    var wireValue: String {
        self == .provider ? "provider" : "customer"
    }
}

enum AccountStatus: String, Codable {
    case pending = "PENDING"
    case active = "ACTIVE"
    case approved = "APPROVED"
    case rejected = "REJECTED"
    case suspended = "SUSPENDED"

    init(rawServerValue: String?) {
        switch rawServerValue?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "approved", "active": self = .approved
        case "rejected": self = .rejected
        case "suspended": self = .suspended
        default: self = .pending
        }
    }

    var isApproved: Bool {
        self == .approved || self == .active
    }
}

enum RequestStatus: String, Codable, CaseIterable {
    case searching = "SEARCHING"
    case accepted = "ACCEPTED"
    case onTheWay = "ON_THE_WAY"
    case arrived = "ARRIVED"
    case inProgress = "IN_PROGRESS"
    case awaitingCustomerConfirmation = "AWAITING_CUSTOMER_CONFIRMATION"
    case completed = "COMPLETED"
    case cancelled = "CANCELLED"

    init(wireValue: String?) {
        let clean = wireValue?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "searching"
        switch clean {
        case "searching": self = .searching
        case "accepted": self = .accepted
        case "on_the_way": self = .onTheWay
        case "arrived": self = .arrived
        case "in_progress": self = .inProgress
        case "awaiting_customer_confirmation", "awaiting_confirmation": self = .awaitingCustomerConfirmation
        case "completed": self = .completed
        case "cancelled": self = .cancelled
        default: self = .searching
        }
    }

    var wireValue: String {
        rawValue.lowercased()
    }

    var isActiveForCustomer: Bool {
        switch self {
        case .searching, .accepted, .onTheWay, .arrived, .inProgress, .awaitingCustomerConfirmation:
            return true
        case .completed, .cancelled:
            return false
        }
    }

    var isInField: Bool {
        switch self {
        case .accepted, .onTheWay, .arrived, .inProgress, .awaitingCustomerConfirmation:
            return true
        case .searching, .completed, .cancelled:
            return false
        }
    }
}

enum BookingType: String, Codable, CaseIterable, Identifiable {
    case instant = "instant"
    case diagnostic = "diagnostic"
    case customQuote = "custom_quote"

    var id: String { rawValue }

    init(wireValue: String?) {
        let clean = wireValue?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? ""
        self = BookingType(rawValue: clean) ?? .customQuote
    }

    func title(language: AppLanguage) -> String {
        switch self {
        case .instant: return Strings.get("booking_type_instant_short", language)
        case .diagnostic: return Strings.get("booking_type_diagnostic_short", language)
        case .customQuote: return Strings.get("booking_type_custom_short", language)
        }
    }

    func description(language: AppLanguage) -> String {
        switch self {
        case .instant:
            return Strings.copy(
                en: "Standardized visit & rate. First nearby verified specialist claims immediately.",
                ur: "معیاری وزٹ اور ریٹ۔ پہلا قریبی تصدیق شدہ ماہر فوری بکنگ قبول کرے گا۔",
                language
            )
        case .diagnostic:
            return Strings.copy(
                en: "Technician inspects on-site and submits a transparent repair quote for your approval before work proceeds.",
                ur: "کاریگر موقع پر معائنہ کر کے مرمت کی قیمت بھیجے گا، آپ کی منظوری کے بعد کام شروع ہوگا۔",
                language
            )
        case .customQuote:
            return Strings.copy(
                en: "Describe your scope; verified specialists review the brief and submit tailored price proposals.",
                ur: "آپ کی تفصیل کی بنیاد پر تصدیق شدہ ماہرین اپنی قیمت تجویز کریں گے۔",
                language
            )
        }
    }
}

enum DispatchMode: String, Codable, CaseIterable, Identifiable {
    case compareOffers = "compare_offers"
    case fastestAvailable = "fastest_available"

    var id: String { rawValue }

    init(wireValue: String?) {
        self = wireValue?.lowercased() == "fastest_available" ? .fastestAvailable : .compareOffers
    }

    func title(language: AppLanguage) -> String {
        switch self {
        case .compareOffers:
            return Strings.copy(en: "Compare offers", ur: "آفرز کا موازنہ", language)
        case .fastestAvailable:
            return Strings.copy(en: "Fastest available", ur: "فوری دستیاب ماہر", language)
        }
    }

    func subtitle(language: AppLanguage) -> String {
        switch self {
        case .compareOffers:
            return Strings.copy(
                en: "Review ranked prices, proximity & ratings before choosing",
                ur: "قیمت، فاصلہ اور ریٹنگ دیکھ کر ماہر منتخب کریں",
                language
            )
        case .fastestAvailable:
            return Strings.copy(
                en: "First eligible verified specialist nearby claims at your budget",
                ur: "پہلا قریبی تصدیق شدہ ماہر آپ کے بجٹ پر فوری کام قبول کرے گا",
                language
            )
        }
    }
}

struct ServiceCategoryItem: Identifiable, Hashable {
    let id: String
    let nameKey: String
    let descKey: String
    let popularServices: [String]
    let priceMin: Int
    let priceMax: Int
    let priceBasis: String
    let isEstimateOnly: Bool
    let isActive: Bool
    let defaultBookingType: BookingType
    let defaultDiagnosticFeeRs: Int
    var displayTitle: String? = nil
    var displayDescription: String? = nil

    func localizedName(_ language: AppLanguage) -> String {
        if language == .english, let displayTitle, !displayTitle.isEmpty {
            return displayTitle
        }
        return Strings.get(nameKey, language)
    }

    func localizedDesc(_ language: AppLanguage) -> String {
        if language == .english, let displayDescription, !displayDescription.isEmpty {
            return displayDescription
        }
        return Strings.get(descKey, language)
    }
}

enum ServiceCatalog {
    static let defaultCategories: [ServiceCategoryItem] = [
        ServiceCategoryItem(
            id: "plumbing",
            nameKey: "cat_plumbing",
            descKey: "cat_plumbing_desc",
            popularServices: ["Leaking Tap / Pipe", "Water Tank Motor", "Drain Blockage", "Geyser Installation"],
            priceMin: 300,
            priceMax: 2000,
            priceBasis: "varies by issue — indicative only",
            isEstimateOnly: true,
            isActive: true,
            defaultBookingType: .customQuote,
            defaultDiagnosticFeeRs: 300
        ),
        ServiceCategoryItem(
            id: "electrical",
            nameKey: "cat_electrical",
            descKey: "cat_electrical_desc",
            popularServices: ["Ceiling Fan Repair", "UPS / Battery Wiring", "Short Circuit Fix", "Switchboard Replacement"],
            priceMin: 300,
            priceMax: 2000,
            priceBasis: "varies by issue — indicative only",
            isEstimateOnly: true,
            isActive: true,
            defaultBookingType: .customQuote,
            defaultDiagnosticFeeRs: 300
        ),
        ServiceCategoryItem(
            id: "ac_repair",
            nameKey: "cat_ac_repair",
            descKey: "cat_ac_repair_desc",
            popularServices: ["AC General Service", "Gas Leakage & Refill", "Master Deep Cleaning", "Inverter PCB Repair"],
            priceMin: 1200,
            priceMax: 2000,
            priceBasis: "per unit",
            isEstimateOnly: false,
            isActive: true,
            defaultBookingType: .instant,
            defaultDiagnosticFeeRs: 400
        ),
        ServiceCategoryItem(
            id: "appliance_repair",
            nameKey: "cat_appliance_repair",
            descKey: "cat_appliance_repair_desc",
            popularServices: ["Refrigerator Cooling Fix", "Washing Machine Motor", "Microwave Repair", "Water Dispenser"],
            priceMin: 400,
            priceMax: 2500,
            priceBasis: "inspection & repair quote",
            isEstimateOnly: true,
            isActive: true,
            defaultBookingType: .diagnostic,
            defaultDiagnosticFeeRs: 400
        )
    ]

    static var categories: [ServiceCategoryItem] = defaultCategories

    static func applyRemoteCategories(_ items: [ServiceCategoryItem]) {
        let active = items.filter { $0.isActive }
        guard !active.isEmpty else { return }
        categories = active
    }

    static let legacyCategories: [ServiceCategoryItem] = [
        ServiceCategoryItem(id: "dry_cleaning", nameKey: "cat_dry_cleaning", descKey: "cat_dry_cleaning", popularServices: [], priceMin: 40, priceMax: 150, priceBasis: "legacy", isEstimateOnly: false, isActive: false, defaultBookingType: .customQuote, defaultDiagnosticFeeRs: 0),
        ServiceCategoryItem(id: "cleaning", nameKey: "cat_cleaning", descKey: "cat_cleaning", popularServices: [], priceMin: 1500, priceMax: 3500, priceBasis: "legacy", isEstimateOnly: false, isActive: false, defaultBookingType: .customQuote, defaultDiagnosticFeeRs: 0),
        ServiceCategoryItem(id: "car_care", nameKey: "cat_car_care", descKey: "cat_car_care", popularServices: [], priceMin: 500, priceMax: 1500, priceBasis: "legacy", isEstimateOnly: false, isActive: false, defaultBookingType: .customQuote, defaultDiagnosticFeeRs: 0),
        ServiceCategoryItem(id: "carpentry", nameKey: "cat_carpentry", descKey: "cat_carpentry", popularServices: [], priceMin: 400, priceMax: 2500, priceBasis: "legacy", isEstimateOnly: true, isActive: false, defaultBookingType: .customQuote, defaultDiagnosticFeeRs: 0),
        ServiceCategoryItem(id: "painting", nameKey: "cat_painting", descKey: "cat_painting", popularServices: [], priceMin: 1500, priceMax: 6000, priceBasis: "legacy", isEstimateOnly: true, isActive: false, defaultBookingType: .customQuote, defaultDiagnosticFeeRs: 0)
    ]

    static var allCategories: [ServiceCategoryItem] { categories + legacyCategories }

    static func normalizeCategoryId(_ raw: String?) -> String {
        let clean = raw?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? ""
        if clean == "plumbing" || clean.contains("plumb") || clean.contains("water") || clean.contains("pipe") || clean.contains("geyser") {
            return "plumbing"
        }
        if clean == "electrical" || clean.contains("electr") || clean.contains("power") || clean.contains("wiring") {
            return "electrical"
        }
        if clean == "ac_repair" || clean == "ac_climate" || clean == "ac_servicing" || clean == "ac" || clean.contains("ac ") || clean.contains("climate") || clean.contains("air condition") {
            return "ac_repair"
        }
        if clean == "appliance_repair" || clean.contains("appliance") || clean.contains("fridge") || clean.contains("refrigerator") || clean.contains("microwave") {
            return "appliance_repair"
        }
        if clean == "dry_cleaning" || clean.contains("laundry") || clean.contains("dry clean") { return "dry_cleaning" }
        if clean == "cleaning" || clean.contains("home clean") { return "cleaning" }
        if clean == "car_care" || clean == "car" || clean.contains("car ") { return "car_care" }
        if clean == "carpentry" || clean.contains("carpent") { return "carpentry" }
        if clean == "painting" || clean.contains("paint") { return "painting" }
        return clean
    }

    static func findCategory(_ rawIdOrTitle: String?) -> ServiceCategoryItem? {
        let norm = normalizeCategoryId(rawIdOrTitle)
        return allCategories.first { $0.id == norm }
    }

    static func isLegacyCategory(_ rawIdOrTitle: String?) -> Bool {
        let norm = normalizeCategoryId(rawIdOrTitle)
        return legacyCategories.contains { $0.id == norm }
    }
}

struct UserProfile: Codable, Equatable {
    var id: String = ""
    var phone: String
    var role: UserRole
    var name: String
    var profilePhotoURL: String?
    var cityArea: String = "Lahore - Gulberg"
    var homeAddress: String = ""
    var categories: [String] = []
    var yearsExperience: String = ""
    var serviceRadiusKm: Int = 10
    var cnicNumber: String = ""
    var cnicFrontURL: String?
    var cnicBackURL: String?
    var dateOfBirth: String = ""
    var shopName: String = ""
    var businessPhotoURL: String?
    var bio: String = ""
    var referenceName: String = ""
    var referencePhone: String = ""
    var payoutMethod: String = "Cash"
    var payoutAccountNumber: String = ""
    var consentAgreed: Bool = true
    var status: AccountStatus = .pending
    var isOnline: Bool = false
    var avgRating: Double = 5.0
    var totalJobs: Int = 0
    var savedAddresses: [String] = []
    var lat: Double?
    var lng: Double?
    var availabilityWindow: String = "all_day"
    var notificationPreference: String = "whatsapp"
    var rejectionReason: String? = nil
}

struct ServiceRequest: Identifiable, Codable, Equatable {
    let id: String // Supabase UUID
    var customerId: String?
    var customerPhone: String
    var customerName: String
    var categoryId: String
    var categoryTitle: String
    var serviceTitle: String
    var description: String
    var cityArea: String
    var fullAddress: String
    var budgetRs: Int
    var status: RequestStatus
    var selectedProviderId: String?
    var selectedProviderPhone: String?
    var selectedProviderName: String?
    var agreedPriceRs: Int = 0
    var createdAt: Date = Date()
    var statusUpdatedAt: Date?
    var completedAt: Date?
    var ratingGiven: Int?
    var ratingComment: String?
    var lat: Double?
    var lng: Double?
    var cancelledBy: String?
    var cancellationReason: String?
    var cancelledAt: Date?
    var bookingType: BookingType = .customQuote
    var diagnosticFeeRs: Int = 0
    var quotedRepairPriceRs: Int?
    var quoteApprovedAt: Date?
    var urgencyLevel: String = "standard"
    var preferredSchedule: String = ""
    var assetName: String = ""
    var dispatchMode: DispatchMode = .compareOffers
    var requestedDateIso: String?
    var preferredTimeWindow: String?
    var scheduleFlexibility: String?
    var isSafetySensitive: Bool = false
    var relatedPriorJobId: String?
    var priorServiceContext: String?
    var distanceKm: Double?
    var proximitySource: String?
}

struct JobOffer: Identifiable, Codable, Equatable {
    let id: String
    let jobId: String
    var providerId: String?
    var providerPhone: String
    var providerName: String
    var offerPriceRs: Int
    var counterPriceRs: Int
    var distanceKm: Double
    var providerRating: Double
    var status: String // pending, accepted, rejected, withdrawn
    var offerNote: String?
    var createdAt: Date
    var proposedAvailability: String?
    var isSamePrice: Bool
    var proximitySource: String?
    var version: Int
    var negotiationState: String = "none"
    var homeaseCounterPriceRs: Int? = nil
    var homeaseCounteredAt: String? = nil
    var homeaseCounterPolicyId: String? = nil

    var effectivePriceRs: Int {
        counterPriceRs > 0 ? counterPriceRs : offerPriceRs
    }
}

struct ProviderLocation: Codable, Equatable {
    let jobId: String
    let providerId: String
    let lat: Double
    let lng: Double
    let heading: Double?
    let updatedAt: String?
}

struct JobMessage: Identifiable, Codable, Equatable {
    let id: String
    let jobId: String
    let senderId: String
    let senderType: String // "customer" | "provider"
    let message: String
    let createdAt: String
    var readAt: String?

    var isCallSignal: Bool {
        message.hasPrefix("[[CALL_SIGNAL:")
    }
}

struct CallLogRecord: Identifiable, Codable, Equatable {
    let id: String
    let jobId: String
    let callerId: String
    let startedAt: String
    var endedAt: String?
    var durationSeconds: Int?
}

struct IncomingCallInfo: Identifiable, Equatable {
    var id: String { callSessionId.isEmpty ? "\(jobId)-\(channelName)" : callSessionId }
    let jobId: String
    let channelName: String
    let callerName: String
    let callerRole: String
    let callerPhone: String
    let callSessionId: String
}

struct InAppMessageBanner: Identifiable, Equatable {
    let id = UUID()
    let jobId: String
    let senderName: String
    let senderRole: String
    let messageText: String
}

struct MobileAppTheme: Equatable {
    let name: String
    let primaryHex: String
    let accentHex: String
    let backgroundHex: String
    let textHex: String
}

struct NotificationDispatchResult: Equatable {
    let eligibleProviders: Int
    let dispatchedCount: Int
    let deduplicated: Bool
}

enum ProviderValidationRules {
    static func digitsOnly(_ input: String) -> String {
        String(input.filter(\.isNumber))
    }

    static func formatCNIC(_ input: String) -> String {
        let digits = String(digitsOnly(input).prefix(13))
        var result = ""
        for (idx, ch) in digits.enumerated() {
            if idx == 5 || idx == 12 { result.append("-") }
            result.append(ch)
        }
        return result
    }

    static func isValidCNIC(_ input: String) -> Bool {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.range(of: #"^\d{5}-\d{7}-\d$"#, options: .regularExpression) != nil
    }

    static func isAdultDOB(_ dob: Date, now: Date = Date()) -> Bool {
        guard let age = Calendar(identifier: .gregorian).dateComponents([.year], from: dob, to: now).year else {
            return false
        }
        return age >= 18
    }

    static func isValidPayoutAccount(method: String, account: String) -> Bool {
        let normalized = method.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if normalized == "cash" || normalized.isEmpty { return true }
        let digits = digitsOnly(account)
        return digits.count >= 10 && digits.count <= 13
    }
}
