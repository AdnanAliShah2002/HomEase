import Foundation

struct RankedOffer: Identifiable, Equatable {
    var id: String { offer.id }
    let offer: JobOffer
    let rank: Int
    let score: Double
    let isRecommended: Bool
    let tags: [String]
    let recommendationReason: String?
}

/// Deterministic, explainable marketplace ranking for technician offers in "Compare offers" mode.
enum OfferRanker {
    static func rankOffers(_ offers: [JobOffer], customerBudgetRs: Int) -> [RankedOffer] {
        let pending = offers.filter { $0.status.caseInsensitiveCompare("pending") == .orderedSame }
        guard !pending.isEmpty else { return [] }

        let safeBudget = Double(max(customerBudgetRs, 200))

        let scored: [(offer: JobOffer, score: Double, tags: [String])] = pending.map { offer in
            let price = Double(max(offer.effectivePriceRs, 1))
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

            let isGpsVerified = offer.proximitySource?.caseInsensitiveCompare("gps") == .orderedSame ||
                ((offer.proximitySource ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && offer.distanceKm > 0)
            let proximityScore: Double
            if isGpsVerified && offer.distanceKm >= 0 {
                let clampedDist = min(max(offer.distanceKm, 0), 40)
                proximityScore = min(max(28.0 - (clampedDist * 1.4), 4.0), 28.0)
            } else {
                proximityScore = 12.0
            }

            let ratingScore: Double
            if offer.providerRating > 0 {
                let clamped = min(max(offer.providerRating, 1.0), 5.0)
                ratingScore = ((clamped - 1.0) / 4.0) * 24.0
            } else {
                ratingScore = 14.0
            }

            let readinessScore: Double
            if offer.isSamePrice || Int(price.rounded()) <= Int(safeBudget.rounded()) {
                readinessScore = 8.0
            } else if let avail = offer.proposedAvailability, !avail.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                readinessScore = 5.0
            } else {
                readinessScore = 2.0
            }

            let total = ((priceScore + proximityScore + ratingScore + readinessScore) * 10.0).rounded() / 10.0
            let tags = buildTags(offer: offer, effectivePrice: Int(price.rounded()), customerBudgetRs: Int(safeBudget.rounded()), isGpsVerified: isGpsVerified)
            return (offer, total, tags)
        }
        .sorted { lhs, rhs in
            if lhs.score != rhs.score { return lhs.score > rhs.score }
            return lhs.offer.effectivePriceRs < rhs.offer.effectivePriceRs
        }

        return scored.enumerated().map { idx, entry in
            let recommended = idx == 0
            let reason = recommended ? buildRecommendationReason(offer: entry.offer, customerBudgetRs: customerBudgetRs, tags: entry.tags) : nil
            return RankedOffer(
                offer: entry.offer,
                rank: idx + 1,
                score: entry.score,
                isRecommended: recommended,
                tags: entry.tags,
                recommendationReason: reason
            )
        }
    }

    private static func buildTags(
        offer: JobOffer,
        effectivePrice: Int,
        customerBudgetRs: Int,
        isGpsVerified: Bool
    ) -> [String] {
        var tags: [String] = []
        if offer.isSamePrice || effectivePrice == customerBudgetRs {
            tags.append("Matches budget")
        } else if effectivePrice < customerBudgetRs {
            tags.append("Below budget")
        }
        if offer.providerRating >= 4.7 {
            tags.append(String(format: "%.1f★ rated", offer.providerRating))
        } else if offer.providerRating <= 0 {
            tags.append("Verified new pro")
        }
        if isGpsVerified && offer.distanceKm > 0 && offer.distanceKm <= 5.0 {
            tags.append(String(format: "%.1f km away", offer.distanceKm))
        } else if offer.proximitySource?.caseInsensitiveCompare("service_area_fallback") == .orderedSame {
            tags.append("Area match")
        }
        if let avail = offer.proposedAvailability, !avail.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            tags.append(avail)
        }
        return Array(tags.prefix(3))
    }

    private static func buildRecommendationReason(
        offer: JobOffer,
        customerBudgetRs: Int,
        tags: [String]
    ) -> String {
        var parts: [String] = []
        let effPrice = offer.effectivePriceRs
        if offer.isSamePrice || effPrice <= customerBudgetRs {
            parts.append("fits your Rs \(customerBudgetRs) budget")
        }
        if offer.providerRating >= 4.5 {
            parts.append(String(format: "%.1f★ rating", offer.providerRating))
        }
        if offer.distanceKm > 0 && offer.proximitySource?.caseInsensitiveCompare("service_area_fallback") != .orderedSame {
            parts.append(String(format: "%.1f km away", offer.distanceKm))
        }
        if !parts.isEmpty {
            return "Best overall · " + parts.joined(separator: ", ")
        }
        if !tags.isEmpty {
            return "Best overall · " + tags.joined(separator: ", ")
        }
        return "Best overall match"
    }
}
