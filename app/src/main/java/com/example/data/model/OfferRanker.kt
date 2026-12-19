package com.example.data.model

import com.example.data.db.JobOfferEntity
import kotlin.math.max
import kotlin.math.roundToInt

data class RankedOffer(
    val offer: JobOfferEntity,
    val rank: Int,
    val score: Double,
    val isRecommended: Boolean,
    val tags: List<String>,
    val recommendationReason: String?
)

/**
 * Deterministic, explainable marketplace ranking for technician offers in "Compare offers" mode.
 * Balances fair price alignment, verified distance, technician rating, and schedule fit —
 * avoiding blindly ranking extreme lowballs over highly rated, closer specialists.
 */
object OfferRanker {

    fun rankOffers(
        offers: List<JobOfferEntity>,
        customerBudgetRs: Int
    ): List<RankedOffer> {
        val pending = offers.filter { it.status.equals("pending", ignoreCase = true) }
        if (pending.isEmpty()) return emptyList()

        val safeBudget = max(customerBudgetRs, 200).toDouble()

        val scored = pending.map { offer ->
            val price = (if (offer.counterPriceRs > 0) offer.counterPriceRs else offer.offerPriceRs)
                .coerceAtLeast(1)
                .toDouble()
            val ratio = price / safeBudget

            // 1. Price score (0..40): exact budget gets top marks; extreme lowballs (<0.55x) or high markups (>1.6x) score lower
            val priceScore = when {
                ratio in 0.85..1.02 -> 40.0
                ratio in 0.70..0.85 -> 36.0
                ratio < 0.70 -> max(16.0, 36.0 - ((0.70 - ratio) * 45.0))
                ratio <= 1.20 -> 40.0 - ((ratio - 1.02) * 55.0)
                else -> max(4.0, 30.0 - ((ratio - 1.20) * 40.0))
            }

            // 2. Proximity score (0..28): closer GPS-verified technicians preferred; uncertain area fallback gets modest neutral weight
            val isGpsVerified = offer.proximitySource.equals("gps", ignoreCase = true) ||
                (offer.proximitySource.isNullOrBlank() && offer.distanceKm > 0.0)
            val proximityScore = if (isGpsVerified && offer.distanceKm >= 0.0) {
                (28.0 - (offer.distanceKm.coerceIn(0.0, 40.0) * 1.4)).coerceIn(4.0, 28.0)
            } else {
                12.0
            }

            // 3. Verified rating score (0..24): real rating when > 0; modest neutral 14.0 for unrated newcomers
            val ratingScore = if (offer.providerRating > 0.0) {
                ((offer.providerRating.coerceIn(1.0, 5.0) - 1.0) / 4.0) * 24.0
            } else {
                14.0
            }

            // 4. Readiness & availability score (0..8)
            val readinessScore = when {
                offer.isSamePrice || price.roundToInt() <= safeBudget.roundToInt() -> 8.0
                !offer.proposedAvailability.isNullOrBlank() -> 5.0
                else -> 2.0
            }

            val total = ((priceScore + proximityScore + ratingScore + readinessScore) * 10.0).roundToInt() / 10.0
            Triple(offer, total, buildTags(offer, price.roundToInt(), safeBudget.roundToInt(), isGpsVerified))
        }.sortedWith(
            compareByDescending<Triple<JobOfferEntity, Double, List<String>>> { it.second }
                .thenBy { if (it.first.counterPriceRs > 0) it.first.counterPriceRs else it.first.offerPriceRs }
        )

        return scored.mapIndexed { idx, (offer, score, tags) ->
            val recommended = idx == 0
            val reason = if (recommended) buildRecommendationReason(offer, customerBudgetRs, tags) else null
            RankedOffer(
                offer = offer,
                rank = idx + 1,
                score = score,
                isRecommended = recommended,
                tags = tags,
                recommendationReason = reason
            )
        }
    }

    private fun buildTags(
        offer: JobOfferEntity,
        effectivePrice: Int,
        customerBudgetRs: Int,
        isGpsVerified: Boolean
    ): List<String> {
        val tags = mutableListOf<String>()
        if (offer.isSamePrice || effectivePrice == customerBudgetRs) {
            tags += "Matches budget"
        } else if (effectivePrice < customerBudgetRs) {
            tags += "Below budget"
        }
        if (offer.providerRating >= 4.7) {
            tags += "${String.format(java.util.Locale.US, "%.1f", offer.providerRating)}★ rated"
        } else if (offer.providerRating <= 0.0) {
            tags += "Verified new pro"
        }
        if (isGpsVerified && offer.distanceKm > 0.0 && offer.distanceKm <= 5.0) {
            tags += "${String.format(java.util.Locale.US, "%.1f", offer.distanceKm)} km away"
        } else if (offer.proximitySource.equals("service_area_fallback", ignoreCase = true)) {
            tags += "Area match"
        }
        if (!offer.proposedAvailability.isNullOrBlank()) {
            tags += offer.proposedAvailability
        }
        return tags.take(3)
    }

    private fun buildRecommendationReason(
        offer: JobOfferEntity,
        customerBudgetRs: Int,
        tags: List<String>
    ): String {
        val parts = mutableListOf<String>()
        val effPrice = if (offer.counterPriceRs > 0) offer.counterPriceRs else offer.offerPriceRs
        if (offer.isSamePrice || effPrice <= customerBudgetRs) {
            parts += "fits your Rs $customerBudgetRs budget"
        }
        if (offer.providerRating >= 4.5) {
            parts += "${String.format(java.util.Locale.US, "%.1f", offer.providerRating)}★ rating"
        }
        if (offer.distanceKm > 0.0 && !offer.proximitySource.equals("service_area_fallback", ignoreCase = true)) {
            parts += "${String.format(java.util.Locale.US, "%.1f", offer.distanceKm)} km away"
        }
        return if (parts.isNotEmpty()) {
            "Best overall · ${parts.joinToString(", ")}"
        } else if (tags.isNotEmpty()) {
            "Best overall · ${tags.joinToString(", ")}"
        } else {
            "Best overall match"
        }
    }
}
