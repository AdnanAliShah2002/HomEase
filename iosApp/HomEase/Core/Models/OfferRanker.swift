import Foundation

enum OfferSortStrategy: String, CaseIterable, Identifiable, Codable {
    case bestOverall = "best_overall"
    case lowestPrice = "lowest_price"
    case highestRated = "highest_rated"
    case nearest = "nearest"
    case priorTrusted = "prior_trusted"

    var id: String { rawValue }

    func title(language: AppLanguage) -> String {
        switch self {
        case .bestOverall: return Strings.copy(en: "Best Match", ur: "بہترین", language)
        case .lowestPrice: return Strings.copy(en: "Lowest Price", ur: "کم قیمت", language)
        case .highestRated: return Strings.copy(en: "Top Rated", ur: "اعلیٰ ریٹنگ", language)
        case .nearest: return Strings.copy(en: "Nearest", ur: "قریب ترین", language)
        case .priorTrusted: return Strings.copy(en: "Previous Pro", ur: "سابقہ ماہر", language)
        }
    }
}

struct RankedOffer: Identifiable, Equatable {
    var id: String { offer.id }
    let offer: JobOffer
    let rank: Int
    let score: Double
    let isRecommended: Bool
    let tags: [String]
    let recommendationReason: String?
    var ratingCount: Int = 0
    var completedJobs: Int = 0
    var experienceYears: Int = 0
    var isPriorTrusted: Bool = false
    var meetsConstraints: Bool = true
    var constraintFailureReason: String? = nil
    var priceScope: String = "full_job_offer"
}

struct ServerRankedOfferOverride: Equatable {
    let offerId: String
    let effectivePriceRs: Int
    let priceScope: String
    let ratingCount: Int
    let completedJobs: Int
    let experienceYears: Int
    let distanceKm: Double?
    let proximitySource: String?
    let isPriorProvider: Bool
    let priorPositiveHistory: Bool
    let eligible: Bool
    let ineligibleReason: String?
    let meetsConstraints: Bool
    let constraintFailureReason: String?
    let score: Double
    let rankPosition: Int
    let isRecommended: Bool
    let recommendationReason: String?
}

/// Deterministic, explainable marketplace ranking for technician offers.
/// Merges live server-authoritative ranking telemetry (`rank_job_offers`) when available and falls back
/// deterministically to verified offer attributes without fabricating ETAs or excluding newcomers.
enum OfferRanker {
    static func rankOffers(_ offers: [JobOffer], customerBudgetRs: Int) -> [RankedOffer] {
        rankOffers(offers, customerBudgetRs: customerBudgetRs, strategy: .bestOverall)
    }

    static func rankOffers(
        _ offers: [JobOffer],
        customerBudgetRs: Int,
        strategy: OfferSortStrategy = .bestOverall,
        bookingType: String = "custom_quote",
        maxPriceRs: Int? = nil,
        minRating: Double? = nil,
        priorProviderId: String? = nil,
        serverOverrides: [String: ServerRankedOfferOverride] = [:]
    ) -> [RankedOffer] {
        let pending = offers.filter { $0.status.caseInsensitiveCompare("pending") == .orderedSame }
        guard !pending.isEmpty else { return [] }

        let safeBudget = Double(max(customerBudgetRs, 200))
        let scope = bookingType.caseInsensitiveCompare("diagnostic") == .orderedSame
            ? "diagnostic_inspection_fee"
            : "full_job_offer"

        struct Candidate {
            let offer: JobOffer
            let effectivePrice: Int
            let score: Double
            let dist: Double
            let isGpsVerified: Bool
            let ratingCount: Int
            let completedJobs: Int
            let experienceYears: Int
            let isPrior: Bool
            let meetsConstraints: Bool
            let constraintReason: String?
            let tags: [String]
            let priceScope: String
            let remoteRank: Int?
            let remoteRecommended: Bool?
            let remoteReason: String?
        }

        let candidates: [Candidate] = pending.compactMap { offer in
            let remote = serverOverrides[offer.id]
            if let remote, !remote.eligible { return nil }

            let price = max(remote?.effectivePriceRs ?? offer.effectivePriceRs, 1)
            let ratingCount = remote?.ratingCount ?? 0
            let completedJobs = remote?.completedJobs ?? 0
            let experienceYears = remote?.experienceYears ?? 0
            let isPrior = remote.map { $0.isPriorProvider || $0.priorPositiveHistory }
                ?? (!(priorProviderId ?? "").isEmpty && offer.providerId == priorProviderId)
            let proxSource = remote?.proximitySource ?? offer.proximitySource
            let dist = remote?.distanceKm ?? offer.distanceKm
            let isGpsVerified = proxSource?.caseInsensitiveCompare("gps") == .orderedSame ||
                ((proxSource ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && dist > 0)

            let localMeetsPrice = maxPriceRs == nil || price <= (maxPriceRs ?? Int.max)
            let localMeetsRating = minRating == nil || (offer.providerRating >= (minRating ?? 0) && (ratingCount > 0 || offer.providerRating > 0))
            let meetsConstraints = remote?.meetsConstraints ?? (localMeetsPrice && localMeetsRating)
            let constraintReason = remote?.constraintFailureReason ?? {
                if !localMeetsPrice, let maxP = maxPriceRs {
                    return "Price Rs \(price) exceeds Rs \(maxP)"
                }
                if !localMeetsRating, let minR = minRating {
                    return String(format: "Rating below %.1f★", minR)
                }
                return nil
            }()

            let localScore = computeCompositeScore(
                price: Double(price),
                safeBudget: safeBudget,
                rating: offer.providerRating,
                ratingCount: ratingCount,
                isGpsVerified: isGpsVerified,
                distanceKm: dist,
                isSamePrice: offer.isSamePrice,
                proposedAvailability: offer.proposedAvailability,
                isPrior: isPrior
            )
            let finalScore = remote?.score ?? localScore
            let tags = buildTags(
                offer: offer,
                effectivePrice: price,
                customerBudgetRs: Int(safeBudget.rounded()),
                isGpsVerified: isGpsVerified,
                distanceKm: dist,
                proximitySource: proxSource,
                ratingCount: ratingCount,
                isPrior: isPrior,
                priceScope: scope
            )

            return Candidate(
                offer: offer,
                effectivePrice: price,
                score: finalScore,
                dist: dist,
                isGpsVerified: isGpsVerified,
                ratingCount: ratingCount,
                completedJobs: completedJobs,
                experienceYears: experienceYears,
                isPrior: isPrior,
                meetsConstraints: meetsConstraints,
                constraintReason: constraintReason,
                tags: tags,
                priceScope: remote?.priceScope ?? scope,
                remoteRank: remote?.rankPosition,
                remoteRecommended: remote?.isRecommended,
                remoteReason: remote?.recommendationReason
            )
        }

        let sorted = candidates.sorted { lhs, rhs in
            switch strategy {
            case .bestOverall:
                let lr = lhs.remoteRank ?? Int.max
                let rr = rhs.remoteRank ?? Int.max
                if lr != rr {
                    return lr < rr
                }
                if lhs.score != rhs.score { return lhs.score > rhs.score }
                return lhs.effectivePrice < rhs.effectivePrice
            case .lowestPrice:
                if lhs.effectivePrice != rhs.effectivePrice { return lhs.effectivePrice < rhs.effectivePrice }
                return lhs.score > rhs.score
            case .highestRated:
                let lr = lhs.offer.providerRating > 0 ? lhs.offer.providerRating : 4.1
                let rr = rhs.offer.providerRating > 0 ? rhs.offer.providerRating : 4.1
                if lr != rr { return lr > rr }
                if lhs.ratingCount != rhs.ratingCount { return lhs.ratingCount > rhs.ratingCount }
                return lhs.score > rhs.score
            case .nearest:
                let ld = (lhs.isGpsVerified && lhs.dist >= 0) ? lhs.dist : (999.0 + max(lhs.dist, 0))
                let rd = (rhs.isGpsVerified && rhs.dist >= 0) ? rhs.dist : (999.0 + max(rhs.dist, 0))
                if ld != rd { return ld < rd }
                return lhs.score > rhs.score
            case .priorTrusted:
                if lhs.isPrior != rhs.isPrior { return lhs.isPrior && !rhs.isPrior }
                return lhs.score > rhs.score
            }
        }

        return sorted.enumerated().map { idx, entry in
            let recommended = strategy == .bestOverall
                ? (entry.remoteRecommended ?? (idx == 0))
                : (idx == 0)
            let reason: String? = {
                guard recommended else { return nil }
                if strategy == .bestOverall, let rr = entry.remoteReason, !rr.isEmpty { return rr }
                return buildRecommendationReason(
                    offer: entry.offer,
                    effectivePrice: entry.effectivePrice,
                    customerBudgetRs: customerBudgetRs,
                    strategy: strategy,
                    tags: entry.tags,
                    ratingCount: entry.ratingCount,
                    isGpsVerified: entry.isGpsVerified,
                    distanceKm: entry.dist,
                    isPrior: entry.isPrior
                )
            }()
            return RankedOffer(
                offer: entry.offer,
                rank: idx + 1,
                score: entry.score,
                isRecommended: recommended,
                tags: entry.tags,
                recommendationReason: reason,
                ratingCount: entry.ratingCount,
                completedJobs: entry.completedJobs,
                experienceYears: entry.experienceYears,
                isPriorTrusted: entry.isPrior,
                meetsConstraints: entry.meetsConstraints,
                constraintFailureReason: entry.constraintReason,
                priceScope: entry.priceScope
            )
        }
    }

    private static func computeCompositeScore(
        price: Double,
        safeBudget: Double,
        rating: Double,
        ratingCount: Int,
        isGpsVerified: Bool,
        distanceKm: Double,
        isSamePrice: Bool,
        proposedAvailability: String?,
        isPrior: BooleanLiteralType
    ) -> Double {
        let ratio = price / safeBudget
        let priceScore: Double
        if (0.85...1.02).contains(ratio) {
            priceScore = 40.0
        } else if (0.70..<0.85).contains(ratio) {
            priceScore = 36.0
        } else if ratio < 0.70 {
            priceScore = max(16.0, 36.0 - ((0.70 - ratio) * 45.0))
        } else if ratio <= 1.20 {
            priceScore = 40.0 - ((ratio - 1.02) * 55.0)
        } else {
            priceScore = max(4.0, 30.0 - ((ratio - 1.20) * 40.0))
        }

        let proximityScore: Double
        if isGpsVerified && distanceKm >= 0 {
            proximityScore = min(max(28.0 - (min(max(distanceKm, 0), 40) * 1.4), 4.0), 28.0)
        } else {
            proximityScore = 12.0
        }

        let effectiveRating: Double
        if rating <= 0 {
            effectiveRating = 4.25
        } else if ratingCount > 0 {
            effectiveRating = ((min(max(rating, 1.0), 5.0) * Double(ratingCount)) + (4.25 * 3.0)) / Double(ratingCount + 3)
        } else {
            effectiveRating = min(max(rating, 1.0), 5.0)
        }
        let ratingScore = ((effectiveRating - 1.0) / 4.0) * 24.0

        let readinessScore: Double
        if isSamePrice || Int(price.rounded()) <= Int(safeBudget.rounded()) {
            readinessScore = 8.0
        } else if let avail = proposedAvailability, !avail.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            readinessScore = 5.0
        } else {
            readinessScore = 2.0
        }

        let priorBoost = isPrior ? 5.0 : 0.0
        return ((priceScore + proximityScore + ratingScore + readinessScore + priorBoost) * 10.0).rounded() / 10.0
    }

    private static func buildTags(
        offer: JobOffer,
        effectivePrice: Int,
        customerBudgetRs: Int,
        isGpsVerified: Bool,
        distanceKm: Double,
        proximitySource: String?,
        ratingCount: Int,
        isPrior: Bool,
        priceScope: String
    ) -> [String] {
        var tags: [String] = []
        if isPrior { tags.append("Previous pro") }
        if priceScope == "diagnostic_inspection_fee" {
            tags.append("Inspection fee")
        } else if offer.isSamePrice || effectivePrice == customerBudgetRs {
            tags.append("Matches budget")
        } else if effectivePrice < customerBudgetRs {
            tags.append("Below budget")
        } else if effectivePrice > customerBudgetRs {
            tags.append("+Rs \(effectivePrice - customerBudgetRs)")
        }
        if offer.providerRating >= 4.7 {
            if ratingCount > 0 {
                tags.append(String(format: "%.1f★ (%d)", offer.providerRating, ratingCount))
            } else {
                tags.append(String(format: "%.1f★ rated", offer.providerRating))
            }
        } else if offer.providerRating <= 0 {
            tags.append("Verified new pro")
        }
        if isGpsVerified && distanceKm > 0 && distanceKm <= 10.0 {
            tags.append(String(format: "%.1f km", distanceKm))
        } else if proximitySource?.caseInsensitiveCompare("service_area_fallback") == .orderedSame {
            tags.append("Area match")
        }
        if let avail = offer.proposedAvailability, !avail.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            tags.append(avail)
        }
        return Array(tags.prefix(3))
    }

    private static func buildRecommendationReason(
        offer: JobOffer,
        effectivePrice: Int,
        customerBudgetRs: Int,
        strategy: OfferSortStrategy,
        tags: [String],
        ratingCount: Int,
        isGpsVerified: Bool,
        distanceKm: Double,
        isPrior: Bool
    ) -> String {
        let prefix: String
        switch strategy {
        case .bestOverall: prefix = "Best overall"
        case .lowestPrice: prefix = "Lowest price"
        case .highestRated: prefix = "Highest rated"
        case .nearest: prefix = "Nearest verified"
        case .priorTrusted: prefix = "Trusted specialist"
        }
        var parts: [String] = []
        if isPrior { parts.append("previously served your home") }
        if offer.isSamePrice || effectivePrice <= customerBudgetRs {
            parts.append("fits your Rs \(customerBudgetRs) budget")
        } else {
            parts.append("Rs \(effectivePrice) (Rs \(effectivePrice - customerBudgetRs) over budget)")
        }
        if offer.providerRating >= 4.5 {
            let suffix = ratingCount > 0 ? " (\(ratingCount) reviews)" : ""
            parts.append(String(format: "%.1f★%@", offer.providerRating, suffix))
        }
        if isGpsVerified && distanceKm > 0 {
            parts.append(String(format: "%.1f km away", distanceKm))
        } else if offer.proximitySource?.caseInsensitiveCompare("service_area_fallback") == .orderedSame {
            parts.append("area match (GPS unconfirmed)")
        }
        if !parts.isEmpty {
            return "\(prefix) · " + parts.joined(separator: ", ")
        }
        if !tags.isEmpty {
            return "\(prefix) · " + tags.joined(separator: ", ")
        }
        return prefix
    }
}
