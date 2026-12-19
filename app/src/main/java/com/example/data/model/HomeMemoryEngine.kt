package com.example.data.model

import com.example.data.db.ServiceRequestEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeMemoryContextItem(
    val assetName: String,
    val categoryId: String,
    val serviceTitle: String,
    val lastDateLabel: String
)

data class RelatedPriorService(
    val priorJobRemoteId: String?,
    val priorJobLocalId: Long,
    val assetName: String,
    val priorDateLabel: String,
    val factualSummary: String
)

data class HomeAssetRecord(
    val assetName: String,
    val categoryId: String,
    val visits: List<ServiceRequestEntity>,
    val latestVisit: ServiceRequestEntity
)

/**
 * Operational Home Memory engine grounded strictly in the customer's own persisted service records.
 * Never fabricates health scores, maintenance predictions, or unrelated household data, and strips PII
 * before supplying minimal asset hints to the intake assistant.
 */
object HomeMemoryEngine {

    private fun formatShortDate(epochMs: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.US)
        return sdf.format(Date(epochMs))
    }

    /**
     * Minimal, privacy-safe asset metadata passed to the AI intake endpoint for asset recognition.
     * Omits phone numbers, street addresses, customer names, and payment figures.
     */
    fun buildMemoryContextForAi(
        history: List<ServiceRequestEntity>,
        maxItems: Int = 6
    ): List<HomeMemoryContextItem> {
        return history
            .asSequence()
            .filter { it.status.equals("COMPLETED", ignoreCase = true) || it.assetName.isNotBlank() }
            .sortedByDescending { it.completedAt ?: it.createdAt }
            .filter { it.assetName.isNotBlank() }
            .distinctBy { it.assetName.trim().lowercase() }
            .take(maxItems)
            .map { job ->
                HomeMemoryContextItem(
                    assetName = job.assetName.trim().take(60),
                    categoryId = ServiceCatalog.normalizeCategoryId(job.categoryId),
                    serviceTitle = job.serviceTitle.trim().take(80),
                    lastDateLabel = formatShortDate(job.completedAt ?: job.createdAt)
                )
            }
            .toList()
    }

    /**
     * Groups completed customer service records by named household asset (e.g. "Bedroom AC").
     */
    fun groupAssets(completedJobs: List<ServiceRequestEntity>): List<HomeAssetRecord> {
        return completedJobs
            .filter { it.assetName.isNotBlank() }
            .groupBy { it.assetName.trim() }
            .mapNotNull { (asset, visits) ->
                val sorted = visits.sortedByDescending { it.completedAt ?: it.createdAt }
                val latest = sorted.firstOrNull() ?: return@mapNotNull null
                HomeAssetRecord(
                    assetName = asset,
                    categoryId = ServiceCatalog.normalizeCategoryId(latest.categoryId),
                    visits = sorted,
                    latestVisit = latest
                )
            }
            .sortedByDescending { it.latestVisit.completedAt ?: it.latestVisit.createdAt }
    }

    /**
     * Finds the most relevant prior service record when a customer reports a recurring asset or problem.
     * Returns only verified facts from the customer's own completed history.
     */
    fun findRelatedPriorService(
        history: List<ServiceRequestEntity>,
        categoryId: String?,
        assetName: String?,
        description: String
    ): RelatedPriorService? {
        val completed = history
            .filter { it.status.equals("COMPLETED", ignoreCase = true) }
            .sortedByDescending { it.completedAt ?: it.createdAt }
        if (completed.isEmpty()) return null

        val cleanAsset = assetName?.trim().orEmpty()
        val normDesc = description.trim().lowercase()
        val normCat = ServiceCatalog.normalizeCategoryId(categoryId)

        // 1. Direct or phrase match against a named household asset from customer history
        val assetMatch = if (cleanAsset.isNotBlank()) {
            completed.firstOrNull {
                it.assetName.equals(cleanAsset, ignoreCase = true) ||
                    (it.assetName.isNotBlank() && cleanAsset.lowercase().contains(it.assetName.trim().lowercase())) ||
                    (it.assetName.isNotBlank() && it.assetName.trim().lowercase().contains(cleanAsset.lowercase()))
            }
        } else {
            completed.firstOrNull { job ->
                val knownAsset = job.assetName.trim().lowercase()
                knownAsset.length >= 3 && normDesc.contains(knownAsset)
            }
        }

        // 2. Fallback: explicit recurring signal ("again", "dobara", "phir se", "same issue") within same vertical
        val recurringHintWords = listOf("again", "recurring", "same issue", "dobara", "phir se", "دوبارہ", "پھر سے")
        val match = assetMatch ?: if (normCat.isNotBlank() && recurringHintWords.any { normDesc.contains(it) }) {
            completed.firstOrNull { ServiceCatalog.normalizeCategoryId(it.categoryId) == normCat }
        } else null

        match ?: return null

        val dateLabel = formatShortDate(match.completedAt ?: match.createdAt)
        val resolvedAsset = match.assetName.trim().ifBlank { match.serviceTitle }
        val priorWork = match.serviceTitle.trim().take(90)
        val detailNote = match.description.trim().take(100)
        val factualSummary = buildString {
            append("Prior service on ")
            append(resolvedAsset)
            append(" (")
            append(dateLabel)
            append("): ")
            append(priorWork)
            if (detailNote.isNotBlank() && !detailNote.equals(priorWork, ignoreCase = true)) {
                append(" — ")
                append(detailNote)
            }
        }.take(240)

        return RelatedPriorService(
            priorJobRemoteId = match.remoteId,
            priorJobLocalId = match.id,
            assetName = resolvedAsset,
            priorDateLabel = dateLabel,
            factualSummary = factualSummary
        )
    }
}
