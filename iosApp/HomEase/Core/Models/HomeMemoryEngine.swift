import Foundation

struct HomeMemoryContextItem: Codable, Equatable {
    let assetName: String
    let categoryId: String
    let serviceTitle: String
    let lastDateLabel: String

    enum CodingKeys: String, CodingKey {
        case assetName = "asset_name"
        case categoryId = "category_id"
        case serviceTitle = "service_title"
        case lastDateLabel = "last_date_label"
    }
}

struct RelatedPriorService: Equatable {
    let priorJobId: String
    let assetName: String
    let priorDateLabel: String
    let factualSummary: String
}

struct HomeAssetRecord: Identifiable, Equatable {
    var id: String { assetName.lowercased() }
    let assetName: String
    let categoryId: String
    let visits: [ServiceRequest]
    let latestVisit: ServiceRequest
}

/// Operational Home Memory grounded strictly in the customer's own completed records.
/// Strips PII before passing minimal asset hints to AI intake and never fabricates health scores.
enum HomeMemoryEngine {
    private static let dateFormatter: DateFormatter = {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.timeZone = HomEaseConfig.karachiTimeZone
        df.dateFormat = "dd MMM yyyy"
        return df
    }()

    static func formatShortDate(_ date: Date) -> String {
        dateFormatter.string(from: date)
    }

    static func buildMemoryContextForAI(history: [ServiceRequest], maxItems: Int = 6) -> [HomeMemoryContextItem] {
        var seenAssets = Set<String>()
        let sorted = history
            .filter { $0.status == .completed || !$0.assetName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
            .sorted { ($0.completedAt ?? $0.createdAt) > ($1.completedAt ?? $1.createdAt) }

        var out: [HomeMemoryContextItem] = []
        for job in sorted {
            let asset = job.assetName.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !asset.isEmpty else { continue }
            let key = asset.lowercased()
            guard !seenAssets.contains(key) else { continue }
            seenAssets.insert(key)
            out.append(
                HomeMemoryContextItem(
                    assetName: String(asset.prefix(60)),
                    categoryId: ServiceCatalog.normalizeCategoryId(job.categoryId),
                    serviceTitle: String(job.serviceTitle.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80)),
                    lastDateLabel: formatShortDate(job.completedAt ?? job.createdAt)
                )
            )
            if out.count >= maxItems { break }
        }
        return out
    }

    static func groupAssets(completedJobs: [ServiceRequest]) -> [HomeAssetRecord] {
        let tagged = completedJobs.filter { !$0.assetName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        let grouped = Dictionary(grouping: tagged) { $0.assetName.trimmingCharacters(in: .whitespacesAndNewlines) }

        return grouped.compactMap { asset, visits in
            let sorted = visits.sorted { ($0.completedAt ?? $0.createdAt) > ($1.completedAt ?? $1.createdAt) }
            guard let latest = sorted.first else { return nil }
            return HomeAssetRecord(
                assetName: asset,
                categoryId: ServiceCatalog.normalizeCategoryId(latest.categoryId),
                visits: sorted,
                latestVisit: latest
            )
        }
        .sorted { ($0.latestVisit.completedAt ?? $0.latestVisit.createdAt) > ($1.latestVisit.completedAt ?? $1.latestVisit.createdAt) }
    }

    static func findRelatedPriorService(
        history: [ServiceRequest],
        categoryId: String?,
        assetName: String?,
        description: String
    ) -> RelatedPriorService? {
        let completed = history
            .filter { $0.status == .completed }
            .sorted { ($0.completedAt ?? $0.createdAt) > ($1.completedAt ?? $1.createdAt) }
        guard !completed.isEmpty else { return nil }

        let cleanAsset = assetName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let normDesc = description.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let normCat = ServiceCatalog.normalizeCategoryId(categoryId)

        let assetMatch: ServiceRequest?
        if !cleanAsset.isEmpty {
            let lowerAsset = cleanAsset.lowercased()
            assetMatch = completed.first { job in
                let known = job.assetName.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !known.isEmpty else { return false }
                let lowerKnown = known.lowercased()
                return lowerKnown == lowerAsset || lowerAsset.contains(lowerKnown) || lowerKnown.contains(lowerAsset)
            }
        } else {
            assetMatch = completed.first { job in
                let known = job.assetName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                return known.count >= 3 && normDesc.contains(known)
            }
        }

        let recurringHintWords = ["again", "recurring", "same issue", "dobara", "phir se", "دوبارہ", "پھر سے"]
        let match: ServiceRequest? = assetMatch ?? {
            if !normCat.isEmpty && recurringHintWords.contains(where: { normDesc.contains($0) }) {
                return completed.first { ServiceCatalog.normalizeCategoryId($0.categoryId) == normCat }
            }
            return nil
        }()

        guard let matched = match else { return nil }

        let dateLabel = formatShortDate(matched.completedAt ?? matched.createdAt)
        let resolvedAsset = matched.assetName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? matched.serviceTitle
            : matched.assetName.trimmingCharacters(in: .whitespacesAndNewlines)
        let priorWork = String(matched.serviceTitle.trimmingCharacters(in: .whitespacesAndNewlines).prefix(90))
        let detailNote = String(matched.description.trimmingCharacters(in: .whitespacesAndNewlines).prefix(100))

        var summary = "Prior service on \(resolvedAsset) (\(dateLabel)): \(priorWork)"
        if !detailNote.isEmpty && detailNote.caseInsensitiveCompare(priorWork) != .orderedSame {
            summary += " — \(detailNote)"
        }

        return RelatedPriorService(
            priorJobId: matched.id,
            assetName: resolvedAsset,
            priorDateLabel: dateLabel,
            factualSummary: String(summary.prefix(240))
        )
    }
}
