package com.example.data.model

import com.example.data.db.JobOfferEntity
import kotlin.math.max
import kotlin.math.roundToInt

enum class OfferSortStrategy(
    val wireName: String,
    val labelEn: String,
    val labelUr: String
) {
    BEST_OVERALL("best_overall", "Best Match", "بہترین انتخاب"),
    LOWEST_PRICE("lowest_price", "Lowest Price", "کم ترین قیمت"),
    HIGHEST_RATED("highest_rated", "Highest Rated", "اعلیٰ درجہ بندی"),
    NEAREST("nearest", "Nearest", "قریب ترین"),
    PRIOR_TRUSTED("prior_trusted", "Previous Pro", "سابقہ ماہر");

    companion object {
        fun fromWire(raw: String?): OfferSortStrategy {
            val clean = raw?.trim()?.lowercase() ?: return BEST_OVERALL
            return entries.firstOrNull { it.wireName == clean } ?: BEST_OVERALL
        }
    }
}

data class RankedOffer(
    val offer: JobOfferEntity,
    val rank: Int,
    val score: Double,
    val isRecommended: Boolean,
    val tags: List<String>,
    val recommendationReason: String?,
    val ratingCount: Int = 0,
    val completedJobs: Int = 0,
    val experienceYears: Int = 0,
    val isPriorTrusted: Boolean = false,
    val meetsConstraints: Boolean = true,
    val constraintFailureReason: String? = null,
    val priceScope: String = "full_job_offer"
)

data class ServerRankedOfferOverride(
    val offerId: String,
    val effectivePriceRs: Int,
    val priceScope: String,
    val ratingCount: Int,
    val completedJobs: Int,
    val experienceYears: Int,
    val distanceKm: Double?,
    val proximitySource: String?,
    val isPriorProvider: Boolean,
    val priorPositiveHistory: Boolean,
    val eligible: Boolean,
    val ineligibleReason: String?,
    val meetsConstraints: Boolean,
    val constraintFailureReason: String?,
    val score: Double,
    val rankPosition: Int,
    val isRecommended: Boolean,
    val recommendationReason: String?
)

/**
 * Deterministic, explainable marketplace ranking for technician offers.
 * Merges live server-authoritative ranking telemetry (`rank_job_offers`) when available and falls back
 * deterministically to verified offer attributes for offline/unit scenarios.
 * Never fabricates ETAs or undisclosed ratings; newcomers receive a neutral baseline instead of exclusion.
 */
object OfferRanker {

    fun rankOffers(
        offers: List<JobOfferEntity>,
        customerBudgetRs: Int
    ): List<RankedOffer> = rankOffersWithStrategy(
        offers = offers,
        customerBudgetRs = customerBudgetRs,
        strategy = OfferSortStrategy.BEST_OVERALL
    )

    fun rankOffersWithStrategy(
        offers: List<JobOfferEntity>,
        customerBudgetRs: Int,
        strategy: OfferSortStrategy = OfferSortStrategy.BEST_OVERALL,
        bookingType: String = "custom_quote",
        maxPriceRs: Int? = null,
        minRating: Double? = null,
        priorProviderId: String? = null,
        serverOverrides: Map<String, ServerRankedOfferOverride> = emptyMap()
    ): List<RankedOffer> {
        val pending = offers.filter { it.status.equals("pending", ignoreCase = true) }
        if (pending.isEmpty()) return emptyList()

        val safeBudget = max(customerBudgetRs, 200).toDouble()
        val scope = if (bookingType.equals("diagnostic", ignoreCase = true)) {
            "diagnostic_inspection_fee"
        } else {
            "full_job_offer"
        }

        val candidates = pending.mapNotNull { offer ->
            val remote = offer.remoteOfferId?.let { serverOverrides[it] }
            if (remote != null && !remote.eligible) {
                return@mapNotNull null
            }

            val price = remote?.effectivePriceRs
                ?: (if (offer.counterPriceRs > 0) offer.counterPriceRs else offer.offerPriceRs).coerceAtLeast(1)
            val ratingCount = remote?.ratingCount ?: 0
            val completedJobs = remote?.completedJobs ?: 0
            val experienceYears = remote?.experienceYears ?: 0
            val isPrior = remote?.let { it.isPriorProvider || it.priorPositiveHistory }
                ?: (!priorProviderId.isNullOrBlank() && offer.providerId == priorProviderId)
            val proxSource = remote?.proximitySource ?: offer.proximitySource
            val dist = remote?.distanceKm ?: offer.distanceKm
            val isGpsVerified = proxSource.equals("gps", ignoreCase = true) ||
                (proxSource.isNullOrBlank() && dist > 0.0)

            val localMeetsPrice = maxPriceRs == null || price <= maxPriceRs
            val localMeetsRating = minRating == null || (offer.providerRating >= minRating && (ratingCount > 0 || offer.providerRating > 0.0))
            val meetsConstraints = remote?.meetsConstraints ?: (localMeetsPrice && localMeetsRating)
            val constraintReason = remote?.constraintFailureReason ?: when {
                !localMeetsPrice -> "Price Rs $price exceeds Rs $maxPriceRs"
                !localMeetsRating -> "Rating below ${String.format(java.util.Locale.US, "%.1f", minRating)}★"
                else -> null
            }

            val localScore = computeCompositeScore(
                price = price.toDouble(),
                safeBudget = safeBudget,
                rating = offer.providerRating,
                ratingCount = ratingCount,
                isGpsVerified = isGpsVerified,
                distanceKm = dist,
                isSamePrice = offer.isSamePrice,
                proposedAvailability = offer.proposedAvailability,
                isPrior = isPrior
            )
            val finalScore = remote?.score ?: localScore
            val tags = buildTags(offer, price, safeBudget.roundToInt(), isGpsVerified, dist, proxSource, ratingCount, isPrior, scope)

            CandidateEntry(
                offer = offer,
                effectivePrice = price,
                score = finalScore,
                dist = dist,
                isGpsVerified = isGpsVerified,
                ratingCount = ratingCount,
                completedJobs = completedJobs,
                experienceYears = experienceYears,
                isPrior = isPrior,
                meetsConstraints = meetsConstraints,
                constraintReason = constraintReason,
                tags = tags,
                priceScope = remote?.priceScope ?: scope,
                remoteRank = remote?.rankPosition,
                remoteRecommended = remote?.isRecommended,
                remoteReason = remote?.recommendationReason
            )
        }

        val sorted = when (strategy) {
            OfferSortStrategy.BEST_OVERALL -> candidates.sortedWith(
                compareBy<CandidateEntry> { it.remoteRank ?: Int.MAX_VALUE }
                    .thenByDescending { it.score }
                    .thenBy { it.effectivePrice }
            )
            OfferSortStrategy.LOWEST_PRICE -> candidates.sortedWith(
                compareBy<CandidateEntry> { it.effectivePrice }
                    .thenByDescending { it.score }
            )
            OfferSortStrategy.HIGHEST_RATED -> candidates.sortedWith(
                compareByDescending<CandidateEntry> {
                    if (it.offer.providerRating > 0.0) it.offer.providerRating else 4.1
                }.thenByDescending { it.ratingCount }
                    .thenByDescending { it.score }
            )
            OfferSortStrategy.NEAREST -> candidates.sortedWith(
                compareBy<CandidateEntry> {
                    if (it.isGpsVerified && it.dist >= 0.0) it.dist else 999.0 + max(it.dist, 0.0)
                }.thenByDescending { it.score }
            )
            OfferSortStrategy.PRIOR_TRUSTED -> candidates.sortedWith(
                compareByDescending<CandidateEntry> { if (it.isPrior) 1 else 0 }
                    .thenByDescending { it.score }
            )
        }

        return sorted.mapIndexed { idx, entry ->
            val recommended = if (strategy == OfferSortStrategy.BEST_OVERALL) {
                entry.remoteRecommended ?: (idx == 0)
            } else {
                idx == 0
            }
            val reason = when {
                !recommended -> null
                strategy == OfferSortStrategy.BEST_OVERALL && !entry.remoteReason.isNullOrBlank() -> entry.remoteReason
                else -> buildRecommendationReason(
                    offer = entry.offer,
                    effectivePrice = entry.effectivePrice,
                    customerBudgetRs = customerBudgetRs,
                    strategy = strategy,
                    tags = entry.tags,
                    ratingCount = entry.ratingCount,
                    isGpsVerified = entry.isGpsVerified,
                    distanceKm = entry.dist,
                    isPrior = entry.isPrior
                )
            }
            RankedOffer(
                offer = entry.offer,
                rank = idx + 1,
                score = entry.score,
                isRecommended = recommended,
                tags = entry.tags,
                recommendationReason = reason,
                ratingCount = entry.ratingCount,
                completedJobs = entry.completedJobs,
                experienceYears = entry.experienceYears,
                isPriorTrusted = entry.isPrior,
                meetsConstraints = entry.meetsConstraints,
                constraintFailureReason = entry.constraintReason,
                priceScope = entry.priceScope
            )
        }
    }

    private data class CandidateEntry(
        val offer: JobOfferEntity,
        val effectivePrice: Int,
        val score: Double,
        val dist: Double,
        val isGpsVerified: Boolean,
        val ratingCount: Int,
        val completedJobs: Int,
        val experienceYears: Int,
        val isPrior: Boolean,
        val meetsConstraints: Boolean,
        val constraintReason: String?,
        val tags: List<String>,
        val priceScope: String,
        val remoteRank: Int?,
        val remoteRecommended: Boolean?,
        val remoteReason: String?
    )

    private fun computeCompositeScore(
        price: Double,
        safeBudget: Double,
        rating: Double,
        ratingCount: Int,
        isGpsVerified: Boolean,
        distanceKm: Double,
        isSamePrice: Boolean,
        proposedAvailability: String?,
        isPrior: Boolean
    ): Double {
        val ratio = price / safeBudget
        val priceScore = when {
            ratio in 0.85..1.02 -> 40.0
            ratio in 0.70..0.85 -> 36.0
            ratio < 0.70 -> max(16.0, 36.0 - ((0.70 - ratio) * 45.0))
            ratio <= 1.20 -> 40.0 - ((ratio - 1.02) * 55.0)
            else -> max(4.0, 30.0 - ((ratio - 1.20) * 40.0))
        }
        val proximityScore = if (isGpsVerified && distanceKm >= 0.0) {
            (28.0 - (distanceKm.coerceIn(0.0, 40.0) * 1.4)).coerceIn(4.0, 28.0)
        } else {
            12.0
        }
        val effectiveRating = if (rating <= 0.0) {
            4.25
        } else if (ratingCount > 0) {
            ((rating.coerceIn(1.0, 5.0) * ratingCount) + (4.25 * 3.0)) / (ratingCount + 3.0)
        } else {
            rating.coerceIn(1.0, 5.0)
        }
        val ratingScore = ((effectiveRating - 1.0) / 4.0) * 24.0
        val readinessScore = when {
            isSamePrice || price.roundToInt() <= safeBudget.roundToInt() -> 8.0
            !proposedAvailability.isNullOrBlank() -> 5.0
            else -> 2.0
        }
        val priorBoost = if (isPrior) 5.0 else 0.0
        return ((priceScore + proximityScore + ratingScore + readinessScore + priorBoost) * 10.0).roundToInt() / 10.0
    }

    private fun buildTags(
        offer: JobOfferEntity,
        effectivePrice: Int,
        customerBudgetRs: Int,
        isGpsVerified: Boolean,
        distanceKm: Double,
        proximitySource: String?,
        ratingCount: Int,
        isPrior: Boolean,
        priceScope: String
    ): List<String> {
        val tags = mutableListOf<String>()
        if (isPrior) {
            tags += "Previous pro"
        }
        if (priceScope == "diagnostic_inspection_fee") {
            tags += "Inspection fee"
        } else if (offer.isSamePrice || effectivePrice == customerBudgetRs) {
            tags += "Matches budget"
        } else if (effectivePrice < customerBudgetRs) {
            tags += "Below budget"
        } else if (effectivePrice > customerBudgetRs) {
            tags += "+Rs ${effectivePrice - customerBudgetRs}"
        }
        if (offer.providerRating >= 4.7) {
            tags += if (ratingCount > 0) {
                "${String.format(java.util.Locale.US, "%.1f", offer.providerRating)}★ ($ratingCount)"
            } else {
                "${String.format(java.util.Locale.US, "%.1f", offer.providerRating)}★ rated"
            }
        } else if (offer.providerRating <= 0.0) {
            tags += "Verified new pro"
        }
        if (isGpsVerified && distanceKm > 0.0 && distanceKm <= 10.0) {
            tags += "${String.format(java.util.Locale.US, "%.1f", distanceKm)} km"
        } else if (proximitySource.equals("service_area_fallback", ignoreCase = true)) {
            tags += "Area match"
        }
        if (!offer.proposedAvailability.isNullOrBlank()) {
            tags += offer.proposedAvailability
        }
        return tags.take(3)
    }

    private fun buildRecommendationReason(
        offer: JobOfferEntity,
        effectivePrice: Int,
        customerBudgetRs: Int,
        strategy: OfferSortStrategy,
        tags: List<String>,
        ratingCount: Int,
        isGpsVerified: Boolean,
        distanceKm: Double,
        isPrior: Boolean
    ): String {
        val prefix = when (strategy) {
            OfferSortStrategy.BEST_OVERALL -> "Best overall"
            OfferSortStrategy.LOWEST_PRICE -> "Lowest price"
            OfferSortStrategy.HIGHEST_RATED -> "Highest rated"
            OfferSortStrategy.NEAREST -> "Nearest verified"
            OfferSortStrategy.PRIOR_TRUSTED -> "Trusted specialist"
        }
        val parts = mutableListOf<String>()
        if (isPrior) parts += "previously served your home"
        if (offer.isSamePrice || effectivePrice <= customerBudgetRs) {
            parts += "fits your Rs $customerBudgetRs budget"
        } else {
            parts += "Rs $effectivePrice (Rs ${effectivePrice - customerBudgetRs} over budget)"
        }
        if (offer.providerRating >= 4.5) {
            val countSuffix = if (ratingCount > 0) " ($ratingCount reviews)" else ""
            parts += "${String.format(java.util.Locale.US, "%.1f", offer.providerRating)}★$countSuffix"
        }
        if (isGpsVerified && distanceKm > 0.0) {
            parts += "${String.format(java.util.Locale.US, "%.1f", distanceKm)} km away"
        } else if (offer.proximitySource.equals("service_area_fallback", ignoreCase = true)) {
            parts += "area match (GPS unconfirmed)"
        }
        return if (parts.isNotEmpty()) {
            "$prefix · ${parts.joinToString(", ")}"
        } else if (tags.isNotEmpty()) {
            "$prefix · ${tags.joinToString(", ")}"
        } else {
            prefix
        }
    }
}
