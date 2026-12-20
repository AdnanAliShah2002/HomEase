import Foundation

struct CategoryDetectionResult: Equatable {
    let success: Bool
    let supported: Bool
    var category: String?
    var categoryId: String?
    var specificProblem: String?
    var serviceNote: String?
    var confidence: String?
    var bookingType: String?
    var assetName: String?
    var requestedDateIso: String?
    var preferredTimeWindow: String?
    var preferredScheduleLabel: String?
    var aiUrgency: String?
    var scheduleFlexibility: String?
    var explicitBudgetRs: Int?
    var hazardCategory: String = "none"
    var isSafetySensitive: Bool = false
    var safetyNotice: String?
    var isRecurringIssue: Bool = false
    var missingEssentialInfo: [String] = []
    var needsClarification: Bool = false
    var clarificationQuestion: String?
    var detectedLanguage: String?
    var unsupportedReason: String?
    var usedLocalFallback: Bool = false
    var error: String?
}

struct ExtractedIntakeSignals: Equatable {
    var requestedDateIso: String?
    var preferredTimeWindow: String?
    var preferredScheduleLabel: String?
    var urgency: String?
    var scheduleFlexibility: String?
    var explicitBudgetRs: Int?
    var hazardCategory: String = "none"
    var isSafetySensitive: Bool = false
    var safetyNotice: String?
    var detectedAssetName: String?
}

enum CategoryDetectionService {
    private static let allowedBookingTypes: Set<String> = ["instant", "diagnostic", "custom_quote"]
    private static let allowedUrgency: Set<String> = ["urgent", "standard", "flexible"]
    private static let allowedHazards: Set<String> = [
        "none",
        "electrical_arcing_or_shock",
        "gas_or_burning_smell",
        "active_water_flooding"
    ]

    static func getVettedHazardNotice(hazardCategory: String?, languageHint: String = "en") -> String? {
        let isUrdu = languageHint == "ur"
        switch hazardCategory {
        case "electrical_arcing_or_shock":
            return isUrdu
                ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ چنگاری یا کرنٹ کی صورت میں متعلقہ آلے سے دور رہیں، اور صرف محفوظ فاصلے سے بریکر بند کریں۔ آگ یا فوری خطرے کی صورت میں فوراً 1122 پر کال کریں۔"
                : "Safety guidance: HomEase schedules repairs and is not an emergency service. Stay clear of sparking outlets or wires; switch off the breaker only if safely accessible from a distance. For fire or active danger, call 1122 immediately."
        case "gas_or_burning_smell":
            return isUrdu
                ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ گیس یا جلنے کی بو آئے تو برقی سوئچ مت دبائیں، کھڑکیاں کھولیں، محفوظ ہو تو والو بند کریں اور باہر نکل کر 1122 سے رابطہ کریں۔"
                : "Safety guidance: HomEase schedules repairs and is not an emergency service. Do not flip electrical switches near suspected gas; ventilate the area, evacuate, and contact 1122 or gas utility emergency services if odor persists."
        case "active_water_flooding":
            return isUrdu
                ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ پانی کے تیز رساؤ پر محفوظ ہونے کی صورت میں مقامی اسٹاپ والو بند کریں اور گیلی جگہ کے قریب برقی سوئچز کو ہاتھ نہ لگائیں۔"
                : "Safety guidance: HomEase is a repair scheduling platform, not an emergency service. Keep wet electrical outlets untouched and close the local shut-off valve only if safely reachable."
        default:
            return nil
        }
    }

    static func extractExplicitBudgetCandidates(from description: String) -> Set<Int> {
        let cleaned = description.replacingOccurrences(of: ",", with: "")
        var out = Set<Int>()
        let patterns = [
            #"(?:^|[\s(])(?:rs\.?|pkr|budget(?:\s*(?:is|of|:))?|around|under|max|بجٹ)\s*[:=-]?\s*(\d{3,6})(?=\b|$)"#,
            #"(\d{3,6})\s*(?:rs\.?|pkr|rupees|rupay|mein|tak|budget|روپے)(?=\b|$)"#
        ]
        for pattern in patterns {
            guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else { continue }
            let ns = cleaned as NSString
            let matches = regex.matches(in: cleaned, range: NSRange(location: 0, length: ns.length))
            for match in matches where match.numberOfRanges > 1 {
                let raw = ns.substring(with: match.range(at: 1))
                if let val = Int(raw), (200...500_000).contains(val) {
                    out.insert(val)
                }
            }
        }
        return out
    }

    static func validateKarachiDate(_ rawIso: String?, referenceDate: Date = Date()) -> String? {
        guard let raw = rawIso?.trimmingCharacters(in: .whitespacesAndNewlines),
              raw.range(of: #"^\d{4}-\d{2}-\d{2}$"#, options: .regularExpression) != nil else {
            return nil
        }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = HomEaseConfig.karachiTimeZone
        formatter.dateFormat = "yyyy-MM-dd"
        guard let parsed = formatter.date(from: raw) else { return nil }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = HomEaseConfig.karachiTimeZone
        let todayStart = calendar.startOfDay(for: referenceDate)
        guard let maxDate = calendar.date(byAdding: .day, value: 90, to: todayStart) else { return nil }
        if parsed < todayStart || parsed > maxDate { return nil }
        return raw
    }

    static func formatKarachiDateLabel(_ isoDate: String?, timeWindow: String? = nil, referenceDate: Date = Date()) -> String? {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = HomEaseConfig.karachiTimeZone

        let isoFormatter = DateFormatter()
        isoFormatter.locale = Locale(identifier: "en_US_POSIX")
        isoFormatter.timeZone = HomEaseConfig.karachiTimeZone
        isoFormatter.dateFormat = "yyyy-MM-dd"

        let dateLabel: String? = {
            guard let isoDate, let parsed = isoFormatter.date(from: isoDate) else { return nil }
            let todayStart = calendar.startOfDay(for: referenceDate)
            let tomorrowStart = calendar.date(byAdding: .day, value: 1, to: todayStart)
            if calendar.isDate(parsed, inSameDayAs: todayStart) { return "Today" }
            if let tomorrowStart, calendar.isDate(parsed, inSameDayAs: tomorrowStart) { return "Tomorrow" }
            let display = DateFormatter()
            display.locale = Locale(identifier: "en_US_POSIX")
            display.timeZone = HomEaseConfig.karachiTimeZone
            display.dateFormat = "EEE, d MMM"
            return display.string(from: parsed)
        }()

        let winLabel: String? = switch timeWindow?.lowercased() {
        case "asap": "ASAP"
        case "morning": "Morning"
        case "afternoon": "Afternoon"
        case "evening": "Evening"
        case "night": "Night"
        case "anytime": "Anytime"
        default: nil
        }

        switch (dateLabel, winLabel) {
        case let (d?, w?): return "\(d), \(w)"
        case let (d?, nil): return d
        case let (nil, w?): return w
        default: return nil
        }
    }

    static func extractSignalsLocally(from text: String, referenceDate: Date = Date()) -> ExtractedIntakeSignals {
        let lower = text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = HomEaseConfig.karachiTimeZone
        let todayStart = calendar.startOfDay(for: referenceDate)

        let isoFormatter = DateFormatter()
        isoFormatter.locale = Locale(identifier: "en_US_POSIX")
        isoFormatter.timeZone = HomEaseConfig.karachiTimeZone
        isoFormatter.dateFormat = "yyyy-MM-dd"

        var requestedDate: String?
        if ["today", "aaj", "tonight", "aaj raat", "آج", "abhi", "right now", "foran", "فوراً"].contains(where: { lower.contains($0) }) {
            requestedDate = isoFormatter.string(from: todayStart)
        } else if ["tomorrow", "kal", "کل"].contains(where: { lower.contains($0) }) {
            if let tmr = calendar.date(byAdding: .day, value: 1, to: todayStart) {
                requestedDate = isoFormatter.string(from: tmr)
            }
        } else if lower.contains("day after tomorrow") || lower.contains("parson") || lower.contains("پرسوں") {
            if let dat = calendar.date(byAdding: .day, value: 2, to: todayStart) {
                requestedDate = isoFormatter.string(from: dat)
            }
        }

        var window: String?
        if ["asap", "immediately", "abhi", "foran", "jaldi", "right now", "فوراً", "ابھی"].contains(where: { lower.contains($0) }) {
            window = "asap"
        } else if ["morning", "subah", "صبح"].contains(where: { lower.contains($0) }) {
            window = "morning"
        } else if ["afternoon", "dopahar", "دوپہر"].contains(where: { lower.contains($0) }) {
            window = "afternoon"
        } else if ["evening", "shaam", "شام"].contains(where: { lower.contains($0) }) {
            window = "evening"
        } else if ["night", "raat", "tonight", "رات"].contains(where: { lower.contains($0) }) {
            window = "night"
        }

        var urgency: String?
        if ["urgent", "emergency", "asap", "immediately", "abhi", "foran", "jaldi", "sparking", "current", "short circuit", "burst", "flooding", "gas leak", "فوراً", "فوری", "ہنگامی", "جلدی"].contains(where: { lower.contains($0) }) {
            urgency = "urgent"
        } else if ["flexible", "whenever", "anytime", "no rush", "jab time ho", "jab bhi", "کسی بھی وقت"].contains(where: { lower.contains($0) }) {
            urgency = "flexible"
        }

        let flexibility: String? = (urgency == "flexible") ? "flexible" : (requestedDate != nil ? "same_day" : nil)

        var hazard = "none"
        if ["spark", "sparking", "shock", "current", "short circuit", "smoke from", "burning wire", "چنگاری", "کرنٹ"].contains(where: { lower.contains($0) }) {
            hazard = "electrical_arcing_or_shock"
        } else if ["gas leak", "smell gas", "gas ki boo", "burning smell", "گیس"].contains(where: { lower.contains($0) }) {
            hazard = "gas_or_burning_smell"
        } else if ["flooding", "burst pipe", "pani beh", "water everywhere", "پانی بہہ"].contains(where: { lower.contains($0) }) {
            hazard = "active_water_flooding"
        }

        let asset: String? = {
            if lower.contains("bedroom ac") || lower.contains("bedroom ka ac") { return "Bedroom AC" }
            if lower.contains("lounge ac") || lower.contains("tv lounge ac") { return "Lounge AC" }
            if lower.contains("kitchen sink") { return "Kitchen Sink" }
            if lower.contains("bathroom") && (lower.contains("tap") || lower.contains("nal") || lower.contains("sink")) { return "Bathroom Tap" }
            if lower.contains("geyser") || lower.contains("گیزر") { return "Water Geyser" }
            if lower.contains("water motor") || lower.contains("motor") { return "Water Motor" }
            if lower.contains("fridge") || lower.contains("refrigerator") || lower.contains("فریج") { return "Refrigerator" }
            if lower.contains("washing machine") || lower.contains("واشنگ مشین") { return "Washing Machine" }
            if lower.contains("microwave") { return "Microwave" }
            if lower.contains("ups") { return "Home UPS" }
            return nil
        }()

        let budget = extractExplicitBudgetCandidates(from: text).first
        let langHint = text.unicodeScalars.contains(where: { $0.value >= 0x0600 && $0.value <= 0x06FF }) ? "ur" : "en"

        return ExtractedIntakeSignals(
            requestedDateIso: requestedDate,
            preferredTimeWindow: window,
            preferredScheduleLabel: formatKarachiDateLabel(requestedDate, timeWindow: window, referenceDate: referenceDate),
            urgency: urgency,
            scheduleFlexibility: flexibility,
            explicitBudgetRs: budget,
            hazardCategory: hazard,
            isSafetySensitive: hazard != "none",
            safetyNotice: getVettedHazardNotice(hazardCategory: hazard, languageHint: langHint),
            detectedAssetName: asset
        )
    }

    static func classifyLocally(
        description: String,
        clarificationAnswer: String? = nil,
        memoryContext: [HomeMemoryContextItem] = []
    ) -> CategoryDetectionResult {
        let combined = [description, clarificationAnswer]
            .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
        let lower = combined.lowercased()
        let isUrduScript = combined.unicodeScalars.contains(where: { $0.value >= 0x0600 && $0.value <= 0x06FF })
        let lang = isUrduScript ? "ur" : "en"
        let signals = extractSignalsLocally(from: combined)

        let plumbingKeywords = ["leak", "tap", "pipe", "sink", "drain", "toilet", "flush", "geyser", "tank", "water motor", "plumb", "nal", "nalka", "paani", "pani", "نل", "پائپ", "ٹینکی", "پانی", "گیزر"]
        let electricalKeywords = ["fan", "light", "switch", "socket", "breaker", "wiring", "wire", "ups", "short circuit", "spark", "current", "bijli", "pankha", "بجلی", "پنکھا", "سوئچ", "وائرنگ", "بریکر"]
        let acKeywords = ["ac", "air conditioner", "cooling", "gas refill", "compressor", "split", "thanda", "اے سی", "ٹھنڈا"]
        let applianceKeywords = ["fridge", "refrigerator", "washing machine", "microwave", "oven", "dispenser", "freezer", "washer", "فریج", "واشنگ مشین", "مائیکروویو"]

        let score: ([String]) -> Int = { keywords in
            keywords.reduce(0) { acc, kw in acc + (lower.contains(kw) ? 1 : 0) }
        }

        let scores: [(String, String, String, Int)] = [
            ("Plumbing & Water", "plumbing", "custom_quote", score(plumbingKeywords)),
            ("Electrical & Power", "electrical", "custom_quote", score(electricalKeywords)),
            ("AC & Climate", "ac_repair", lower.contains("service") || lower.contains("clean") ? "instant" : "diagnostic", score(acKeywords)),
            ("Appliance Repair", "appliance_repair", "diagnostic", score(applianceKeywords))
        ]

        guard let best = scores.max(by: { $0.3 < $1.3 }), best.3 > 0 else {
            return CategoryDetectionResult(
                success: true,
                supported: false,
                detectedLanguage: lang,
                unsupportedReason: isUrduScript
                    ? "براہ کرم پلمبنگ، بجلی، اے سی یا گھریلو آلات میں سے متعلقہ مسئلہ بیان کریں۔"
                    : "Please describe an issue in Plumbing, Electrical, AC, or Appliance Repair, or pick a service below.",
                usedLocalFallback: true
            )
        }

        var matchedAsset = signals.detectedAssetName
        var isRecurring = false
        if let memMatch = memoryContext.first(where: { item in
            let assetLower = item.assetName.lowercased()
            return (!assetLower.isEmpty && lower.contains(assetLower)) ||
                (item.categoryId == best.1 && ["again", "dobara", "phir se", "same", "دوبارہ"].contains(where: { lower.contains($0) }))
        }) {
            if matchedAsset == nil { matchedAsset = memMatch.assetName }
            isRecurring = true
        }

        return CategoryDetectionResult(
            success: true,
            supported: true,
            category: best.0,
            categoryId: best.1,
            specificProblem: String(description.trimmingCharacters(in: .whitespacesAndNewlines).prefix(90)),
            serviceNote: String(combined.prefix(180)),
            confidence: best.3 >= 2 ? "high" : "medium",
            bookingType: best.2,
            assetName: matchedAsset,
            requestedDateIso: signals.requestedDateIso,
            preferredTimeWindow: signals.preferredTimeWindow,
            preferredScheduleLabel: signals.preferredScheduleLabel,
            aiUrgency: signals.urgency,
            scheduleFlexibility: signals.scheduleFlexibility,
            explicitBudgetRs: signals.explicitBudgetRs,
            hazardCategory: signals.hazardCategory,
            isSafetySensitive: signals.isSafetySensitive,
            safetyNotice: signals.safetyNotice,
            isRecurringIssue: isRecurring,
            needsClarification: false,
            detectedLanguage: lang,
            usedLocalFallback: true
        )
    }

    static func detectCategory(
        description: String,
        clarificationAnswer: String? = nil,
        memoryContext: [HomeMemoryContextItem] = [],
        authToken: String? = nil
    ) async -> CategoryDetectionResult {
        let trimmed = String(description.trimmingCharacters(in: .whitespacesAndNewlines).prefix(600))
        guard trimmed.count >= 3 else {
            return CategoryDetectionResult(success: false, supported: false, error: "Please enter a brief description of your issue.")
        }

        let cleanAuth = authToken?.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let cleanAuth, !cleanAuth.isEmpty, cleanAuth != HomEaseConfig.supabaseAnonKey else {
            return classifyLocally(description: trimmed, clarificationAnswer: clarificationAnswer, memoryContext: memoryContext)
        }

        guard let url = URL(string: "\(HomEaseConfig.supabaseURL)/functions/v1/detect-category") else {
            return classifyLocally(description: trimmed, clarificationAnswer: clarificationAnswer, memoryContext: memoryContext)
        }

        var body: [String: Any] = ["description": trimmed]
        if let clar = clarificationAnswer?.trimmingCharacters(in: .whitespacesAndNewlines), !clar.isEmpty {
            body["clarificationAnswer"] = String(clar.prefix(250))
        }
        if !memoryContext.isEmpty,
           let memData = try? JSONEncoder().encode(memoryContext),
           let memArray = try? JSONSerialization.jsonObject(with: memData) {
            body["memoryContext"] = memArray
        }

        var request = URLRequest(url: url, timeoutInterval: 15)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(HomEaseConfig.supabaseAnonKey, forHTTPHeaderField: "apikey")
        request.setValue("Bearer \(cleanAuth)", forHTTPHeaderField: "Authorization")
        request.httpBody = try? JSONSerialization.data(withJSONObject: body)

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode),
                  let json = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                return classifyLocally(description: trimmed, clarificationAnswer: clarificationAnswer, memoryContext: memoryContext)
            }

            let success = json["success"] as? Bool ?? false
            let supported = json["supported"] as? Bool ?? success
            if !success && !supported {
                return classifyLocally(description: trimmed, clarificationAnswer: clarificationAnswer, memoryContext: memoryContext)
            }

            let rawCategory = cleanString(json["category"])
            let rawCategoryId = cleanString(json["categoryId"]) ?? ServiceCatalog.normalizeCategoryId(rawCategory)
            let localSignals = extractSignalsLocally(from: [trimmed, clarificationAnswer].compactMap { $0 }.joined(separator: " "))

            let validDate = validateKarachiDate(cleanString(json["requestedDateIso"])) ?? localSignals.requestedDateIso
            let rawWindow = cleanString(json["preferredTimeWindow"])?.lowercased() ?? localSignals.preferredTimeWindow
            let schedLabel = cleanString(json["preferredScheduleLabel"]) ?? formatKarachiDateLabel(validDate, timeWindow: rawWindow)
            let rawUrgency = cleanString(json["aiUrgency"])?.lowercased()
            let validUrgency = (rawUrgency != nil && allowedUrgency.contains(rawUrgency!)) ? rawUrgency : localSignals.urgency
            let rawBooking = cleanString(json["bookingType"])?.lowercased()
            let validBooking = (rawBooking != nil && allowedBookingTypes.contains(rawBooking!)) ? rawBooking : "custom_quote"

            let combinedText = [trimmed, clarificationAnswer].compactMap { $0 }.joined(separator: " ")
            let budgetCandidates = extractExplicitBudgetCandidates(from: combinedText)
            let serverBudget = json["explicitBudgetRs"] as? Int
            let verifiedBudget = (serverBudget != nil && budgetCandidates.contains(serverBudget!)) ? serverBudget : budgetCandidates.first

            let rawHazard = cleanString(json["hazardCategory"])?.lowercased() ?? localSignals.hazardCategory
            let validHazard = allowedHazards.contains(rawHazard) ? rawHazard : "none"
            let langHint = cleanString(json["detectedLanguage"]) ?? "en"
            let safetySensitive = (json["isSafetySensitive"] as? Bool ?? false) || (validHazard != "none")
            let safetyNotice = getVettedHazardNotice(hazardCategory: validHazard, languageHint: langHint)
                ?? (safetySensitive ? getVettedHazardNotice(hazardCategory: localSignals.hazardCategory, languageHint: langHint) : nil)

            return CategoryDetectionResult(
                success: success,
                supported: supported,
                category: rawCategory ?? ServiceCatalog.findCategory(rawCategoryId)?.localizedName(.english),
                categoryId: rawCategoryId,
                specificProblem: cleanString(json["specificProblem"]),
                serviceNote: cleanString(json["serviceNote"]),
                confidence: cleanString(json["confidence"]),
                bookingType: validBooking,
                assetName: cleanString(json["assetName"]) ?? localSignals.detectedAssetName,
                requestedDateIso: validDate,
                preferredTimeWindow: rawWindow,
                preferredScheduleLabel: schedLabel,
                aiUrgency: validUrgency,
                scheduleFlexibility: cleanString(json["scheduleFlexibility"]) ?? localSignals.scheduleFlexibility,
                explicitBudgetRs: verifiedBudget,
                hazardCategory: validHazard,
                isSafetySensitive: safetySensitive,
                safetyNotice: safetyNotice,
                isRecurringIssue: json["isRecurringIssue"] as? Bool ?? false,
                missingEssentialInfo: json["missingEssentialInfo"] as? [String] ?? [],
                needsClarification: json["needsClarification"] as? Bool ?? false,
                clarificationQuestion: cleanString(json["clarificationQuestion"]),
                detectedLanguage: langHint,
                unsupportedReason: cleanString(json["unsupportedReason"]),
                usedLocalFallback: false,
                error: cleanString(json["error"])
            )
        } catch {
            return classifyLocally(description: trimmed, clarificationAnswer: clarificationAnswer, memoryContext: memoryContext)
        }
    }

    private static func cleanString(_ value: Any?) -> String? {
        guard let str = value as? String else { return nil }
        let trimmed = str.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty || trimmed.caseInsensitiveCompare("null") == .orderedSame { return nil }
        return trimmed
    }
}
