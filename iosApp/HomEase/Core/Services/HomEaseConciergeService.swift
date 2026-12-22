import Foundation

protocol ConciergeGateway {
    func loadHistory(conversationId: String?, assistantRole: String, authToken: String?) async -> ConciergeHistoryResponse
    func resetConversation(assistantRole: String, authToken: String?) async -> Bool
    func sendTurn(
        message: String,
        conversationId: String?,
        cityArea: String?,
        fullAddress: String?,
        lat: Double?,
        lng: Double?,
        language: String,
        idempotencyKey: String,
        inputModality: String,
        assistantRole: String,
        authToken: String?,
        onStatusUpdate: (@Sendable (String) -> Void)?,
        onStreamDelta: (@Sendable (String) -> Void)?
    ) async -> ConciergeTurnResponse
    func confirmAction(
        confirmation: ConciergeConfirmationCard,
        idempotencyKey: String,
        assistantRole: String,
        authToken: String?
    ) async -> ConciergeConfirmResponse
}

extension ConciergeGateway {
    func loadHistory(conversationId: String?, authToken: String?) async -> ConciergeHistoryResponse {
        await loadHistory(conversationId: conversationId, assistantRole: "customer", authToken: authToken)
    }
    func resetConversation(authToken: String?) async -> Bool {
        await resetConversation(assistantRole: "customer", authToken: authToken)
    }
}

final class HomEaseConciergeService: ConciergeGateway {
    static let shared = HomEaseConciergeService()

    private let baseURL: String
    private let anonKey: String
    private let session: URLSession

    init(
        baseURL: String = HomEaseConfig.supabaseURL,
        anonKey: String = HomEaseConfig.supabaseAnonKey,
        session: URLSession = .shared
    ) {
        self.baseURL = baseURL
        self.anonKey = anonKey
        self.session = session
    }

    private func cleanString(_ raw: Any?) -> String? {
        guard let str = raw as? String else { return nil }
        let trimmed = str.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty || trimmed.caseInsensitiveCompare("null") == .orderedSame { return nil }
        return trimmed
    }

    private func makeRequest(jwt: String, body: [String: Any]) -> URLRequest? {
        guard let url = URL(string: "\(baseURL)/functions/v1/ai-concierge") else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 24)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(anonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer \(jwt)", forHTTPHeaderField: "Authorization")
        req.httpBody = try? JSONSerialization.data(withJSONObject: body)
        return req
    }

    func loadHistory(conversationId: String?, assistantRole: String = "customer", authToken: String?) async -> ConciergeHistoryResponse {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey else {
            return ConciergeHistoryResponse(success: false, error: "Sign in required.")
        }
        var body: [String: Any] = ["mode": "history", "assistant_role": assistantRole]
        if let conversationId, !conversationId.isEmpty {
            body["conversation_id"] = conversationId
        }
        guard let req = makeRequest(jwt: jwt, body: body) else {
            return ConciergeHistoryResponse(success: false, error: "Invalid concierge endpoint.")
        }
        do {
            let (data, resp) = try await session.data(for: req)
            guard let http = resp as? HTTPURLResponse,
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  (200...299).contains(http.statusCode),
                  json["success"] as? Bool == true else {
                return ConciergeHistoryResponse(success: false, error: "Unable to load conversation.")
            }
            let conv = json["conversation"] as? [String: Any]
            let convId = cleanString(conv?["id"])
            let draft = (conv?["active_draft"] as? [String: Any]).flatMap(parseDraft)
            let rawMsgs = json["messages"] as? [[String: Any]] ?? []
            let msgs = rawMsgs.map(parseMessage)
            let pending = (json["pending_confirmation"] as? [String: Any]).map(parseConfirmation)
            return ConciergeHistoryResponse(
                success: true,
                assistantRole: cleanString(json["assistant_role"]) ?? assistantRole,
                conversationId: convId,
                draft: draft,
                messages: msgs,
                pendingConfirmation: pending,
                aiEnabled: json["ai_enabled"] as? Bool ?? true,
                actionsEnabled: json["actions_enabled"] as? Bool ?? true,
                smartBookingEnabled: json["smart_booking_enabled"] as? Bool ?? true,
                providerCopilotEnabled: json["provider_copilot_enabled"] as? Bool ?? true,
                providerCopilotActionsEnabled: json["provider_copilot_actions_enabled"] as? Bool ?? true,
                activeSmartPolicy: (json["active_smart_policy"] as? [String: Any]).flatMap(parseSmartPolicy)
            )
        } catch {
            return ConciergeHistoryResponse(success: false, error: "Network error loading conversation.")
        }
    }

    func stopSmartBooking(jobId: String, policyId: String? = nil, authToken: String?) async -> Bool {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey else { return false }
        var body: [String: Any] = ["mode": "stop_smart_booking", "job_id": jobId]
        if let policyId, !policyId.isEmpty { body["policy_id"] = policyId }
        guard let req = makeRequest(jwt: jwt, body: body) else { return false }
        guard let (data, resp) = try? await session.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return false }
        return json["success"] as? Bool == true
    }

    func resetConversation(assistantRole: String = "customer", authToken: String?) async -> Bool {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey,
              let req = makeRequest(jwt: jwt, body: ["mode": "reset", "assistant_role": assistantRole]) else {
            return false
        }
        guard let (data, resp) = try? await session.data(for: req),
              let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return false
        }
        return json["success"] as? Bool == true
    }

    func sendTurn(
        message: String,
        conversationId: String?,
        cityArea: String?,
        fullAddress: String?,
        lat: Double?,
        lng: Double?,
        language: String,
        idempotencyKey: String,
        inputModality: String = "text",
        assistantRole: String = "customer",
        authToken: String?,
        onStatusUpdate: (@Sendable (String) -> Void)?,
        onStreamDelta: (@Sendable (String) -> Void)?
    ) async -> ConciergeTurnResponse {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey else {
            return ConciergeTurnResponse(
                success: false,
                fallbackToManual: true,
                errorCode: "unauthenticated",
                error: "Please sign in with WhatsApp to chat with HomEase AI."
            )
        }

        let wantsStream = onStatusUpdate != nil || onStreamDelta != nil
        var body: [String: Any] = [
            "mode": "turn",
            "assistant_role": assistantRole,
            "message": String(message.trimmingCharacters(in: .whitespacesAndNewlines).prefix(700)),
            "language": language,
            "input_modality": inputModality,
            "idempotency_key": idempotencyKey,
            "stream": wantsStream
        ]
        if let conversationId, !conversationId.isEmpty { body["conversation_id"] = conversationId }
        if let cityArea, !cityArea.isEmpty { body["city_area"] = cityArea }
        if let fullAddress, !fullAddress.isEmpty { body["full_address"] = fullAddress }
        if let lat, !lat.isNaN { body["lat"] = lat }
        if let lng, !lng.isNaN { body["lng"] = lng }

        guard let req = makeRequest(jwt: jwt, body: body) else {
            return ConciergeTurnResponse(success: false, fallbackToManual: true, error: "Invalid request.")
        }

        do {
            if wantsStream {
                let (bytes, resp) = try await session.bytes(for: req)
                if let http = resp as? HTTPURLResponse {
                    let contentType = http.value(forHTTPHeaderField: "Content-Type")?.lowercased() ?? ""
                    if !(200...299).contains(http.statusCode) || !contentType.contains("text/event-stream") {
                        var buffer = Data()
                        for try await byte in bytes { buffer.append(byte) }
                        let json = (try? JSONSerialization.jsonObject(with: buffer) as? [String: Any]) ?? [:]
                        return parseTurnJSON(json)
                    }
                }
                var currentEvent = ""
                var accumulated = ""
                var finalJson: [String: Any]?
                for try await line in bytes.lines {
                    if line.hasPrefix("event:") {
                        currentEvent = line.dropFirst("event:".count).trimmingCharacters(in: .whitespaces)
                    } else if line.hasPrefix("data:") {
                        let raw = String(line.dropFirst("data:".count)).trimmingCharacters(in: .whitespaces)
                        guard let rawData = raw.data(using: .utf8),
                              let obj = try? JSONSerialization.jsonObject(with: rawData) as? [String: Any] else { continue }
                        switch currentEvent {
                        case "status":
                            if let st = cleanString(obj["status"]) { onStatusUpdate?(st) }
                        case "delta":
                            if let chunk = obj["text"] as? String, !chunk.isEmpty {
                                accumulated += chunk
                                onStreamDelta?(accumulated)
                            }
                        case "complete":
                            finalJson = obj
                        default:
                            break
                        }
                    }
                }
                if let finalJson {
                    return parseTurnJSON(finalJson)
                }
                return ConciergeTurnResponse(success: false, fallbackToManual: true, error: "Stream ended unexpectedly.")
            } else {
                let (data, _) = try await session.data(for: req)
                let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
                return parseTurnJSON(json)
            }
        } catch {
            return ConciergeTurnResponse(success: false, fallbackToManual: true, error: "Connection unavailable. Manual booking remains ready.")
        }
    }

    func confirmAction(
        confirmation: ConciergeConfirmationCard,
        idempotencyKey: String,
        assistantRole: String = "customer",
        authToken: String?
    ) async -> ConciergeConfirmResponse {
        guard let jwt = authToken?.trimmingCharacters(in: .whitespacesAndNewlines),
              !jwt.isEmpty, jwt != anonKey else {
            return ConciergeConfirmResponse(success: false, error: "Session expired.")
        }
        let body: [String: Any] = [
            "mode": "confirm",
            "assistant_role": assistantRole,
            "confirmation_id": confirmation.id,
            "payload_hash": confirmation.payloadHash,
            "idempotency_key": idempotencyKey
        ]
        guard let req = makeRequest(jwt: jwt, body: body) else {
            return ConciergeConfirmResponse(success: false, error: "Invalid confirmation request.")
        }
        do {
            let (data, resp) = try await session.data(for: req)
            let http = resp as? HTTPURLResponse
            let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
            guard let statusCode = http?.statusCode, (200...299).contains(statusCode),
                  json["success"] as? Bool == true else {
                return ConciergeConfirmResponse(
                    success: false,
                    error: cleanString(json["error"]) ?? "Could not execute confirmation."
                )
            }
            let resultObj = json["result"] as? [String: Any]
            let jobObj = resultObj?["job"] as? [String: Any]
            return ConciergeConfirmResponse(
                success: true,
                idempotentReplay: json["idempotent_replay"] as? Bool ?? false,
                assistantMessage: cleanString(json["assistant_message"]),
                actionName: cleanString(resultObj?["action"]) ?? confirmation.actionName,
                createdJobId: cleanString(jobObj?["id"]) ?? cleanString(resultObj?["job_id"])
            )
        } catch {
            return ConciergeConfirmResponse(success: false, error: "Network error during confirmation.")
        }
    }

    func parseTurnJSON(_ json: [String: Any]) -> ConciergeTurnResponse {
        guard json["success"] as? Bool == true else {
            return ConciergeTurnResponse(
                success: false,
                fallbackToManual: json["fallback_to_manual"] as? Bool ?? true,
                errorCode: cleanString(json["error_code"]),
                error: cleanString(json["error"]) ?? "Assistant unavailable right now."
            )
        }
        let conv = json["conversation"] as? [String: Any]
        let draft = (json["draft"] as? [String: Any]).flatMap(parseDraft)
            ?? (conv?["active_draft"] as? [String: Any]).flatMap(parseDraft)
        let msg = (json["assistant_message"] as? [String: Any]).map(parseMessage)
        let pending = (json["pending_confirmation"] as? [String: Any]).map(parseConfirmation)
        return ConciergeTurnResponse(
            success: true,
            assistantRole: cleanString(json["assistant_role"]) ?? "customer",
            conversationId: cleanString(conv?["id"]),
            assistantMessage: msg,
            draft: draft,
            pendingConfirmation: pending,
            actionsEnabled: json["actions_enabled"] as? Bool ?? true
        )
    }

    private func parseMessage(_ obj: [String: Any]) -> ConciergeMessage {
        ConciergeMessage(
            id: cleanString(obj["id"]) ?? UUID().uuidString,
            role: cleanString(obj["role"]) ?? "assistant",
            content: obj["content"] as? String ?? "",
            cards: (obj["structured_cards"] as? [String: Any]).map(parseCards),
            createdAt: cleanString(obj["created_at"]) ?? ""
        )
    }

    private func parseCards(_ obj: [String: Any]) -> ConciergeCards {
        let draft = (obj["draft"] as? [String: Any]).flatMap(parseDraft)
        let bookings = parseLiveBookings(obj["bookings"] as? [[String: Any]] ?? [])
        let offersObj = obj["offers"] as? [String: Any]
        let rawOffers = offersObj?["items"] as? [[String: Any]] ?? []
        let offers = parseLiveOffers(rawOffers)
        let conf = (obj["confirmation"] as? [String: Any]).map(parseConfirmation)
        let navObj = obj["navigation"] as? [String: Any]
        let navHint: ConciergeNavigationHint? = cleanString(navObj?["destination"]).map { dest in
            ConciergeNavigationHint(
                destination: dest,
                jobId: cleanString(navObj?["job_id"]),
                serviceTitle: cleanString(navObj?["service_title"])
            )
        }
        let rawProvOpps = obj["provider_opportunities"] as? [[String: Any]] ?? []
        let provOpps = rawProvOpps.map { p in
            ProviderRankedOpportunity(
                id: cleanString(p["id"]) ?? "",
                categoryId: cleanString(p["category_id"]) ?? "plumbing",
                serviceTitle: cleanString(p["service_title"]) ?? "Service",
                description: cleanString(p["description"]) ?? "",
                cityArea: cleanString(p["city_area"]) ?? "",
                budgetRs: p["budget_rs"] as? Int ?? 0,
                bookingType: cleanString(p["booking_type"]) ?? "custom_quote",
                diagnosticFeeRs: p["diagnostic_fee_rs"] as? Int ?? 0,
                urgency: cleanString(p["urgency"]) ?? "standard",
                preferredSchedule: cleanString(p["preferred_schedule"]),
                requestedDate: cleanString(p["requested_date"]),
                preferredTimeWindow: cleanString(p["preferred_time_window"]),
                distanceKm: p["distance_km"] as? Double,
                proximitySource: cleanString(p["proximity_source"]),
                matchScore: p["match_score"] as? Double ?? 0.0,
                matchReason: cleanString(p["match_reason"]),
                hasMyOffer: p["has_my_offer"] as? Bool ?? false,
                myOfferId: cleanString(p["my_offer_id"]),
                myOfferPriceRs: p["my_offer_price_rs"] as? Int,
                myOfferStatus: cleanString(p["my_offer_status"])
            )
        }
        let provDash = (obj["provider_dashboard"] as? [String: Any]).map(Self.parseProviderDashboard)
        return ConciergeCards(
            draft: draft,
            bookings: bookings,
            offers: offers,
            offersJobId: cleanString(offersObj?["job_id"]),
            confirmation: conf,
            navigation: navHint,
            smartBookingStatus: (obj["smart_booking_status"] as? [String: Any]).flatMap(parseDispatchStatus),
            providerOpportunities: provOpps,
            providerDashboard: provDash
        )
    }

    static func parseProviderDashboard(_ obj: [String: Any]) -> ProviderDashboardSummary {
        let sched = obj["schedule"] as? [String: Any]
        let earn = obj["earnings"] as? [String: Any]
        let chk = obj["onboarding_checklist"] as? [String: Any]
        let off = obj["offers"] as? [String: Any]
        let reasons = (obj["no_jobs_reasons"] as? [Any])?.compactMap { $0 as? String } ?? []
        return ProviderDashboardSummary(
            hasProviderProfile: obj["has_provider_profile"] as? Bool ?? false,
            verificationStatus: (obj["verification_status"] as? String) ?? "pending",
            isApproved: obj["is_approved"] as? Bool ?? false,
            rejectionReason: obj["rejection_reason"] as? String,
            isOnline: obj["is_online"] as? Bool ?? false,
            availabilityWindow: (obj["availability_window"] as? String) ?? "all_day",
            serviceRadiusKm: obj["service_radius_km"] as? Int ?? 10,
            avgRating: obj["avg_rating"] as? Double ?? 0.0,
            ratingCount: obj["rating_count"] as? Int ?? 0,
            pendingOffersCount: off?["pending_count"] as? Int ?? 0,
            hasGpsFix: obj["has_gps_fix"] as? Bool ?? false,
            schedule: ProviderScheduleSummary(
                todayAssignedCount: sched?["today_assigned_count"] as? Int ?? 0,
                upcomingScheduledCount: sched?["upcoming_scheduled_count"] as? Int ?? 0,
                activeAssignedCount: sched?["active_assigned_count"] as? Int ?? 0,
                awaitingConfirmationCount: sched?["awaiting_confirmation_count"] as? Int ?? 0,
                completedCount: sched?["completed_count"] as? Int ?? 0,
                eligibleOpportunitiesCount: sched?["eligible_opportunities_count"] as? Int ?? 0
            ),
            earnings: ProviderEarningsSummary(
                completedAgreedValueRs: earn?["completed_agreed_value_rs"] as? Int ?? 0,
                awaitingConfirmationValueRs: earn?["awaiting_confirmation_value_rs"] as? Int ?? 0,
                activePipelineValueRs: earn?["active_pipeline_value_rs"] as? Int ?? 0,
                recordedInAppPaymentsRs: earn?["recorded_in_app_payments_rs"] as? Int ?? 0,
                paymentStatusSummary: (earn?["payment_status_summary"] as? String) ?? "agreed_value_only_no_inapp_settlement_ledger"
            ),
            onboardingChecklist: ProviderOnboardingChecklist(
                hasProfilePhoto: chk?["has_profile_photo"] as? Bool ?? false,
                hasCnicNumber: chk?["has_cnic_number"] as? Bool ?? false,
                hasCnicFront: chk?["has_cnic_front"] as? Bool ?? false,
                hasCnicBack: chk?["has_cnic_back"] as? Bool ?? false,
                hasHomeAddress: chk?["has_home_address"] as? Bool ?? false,
                hasCategories: chk?["has_categories"] as? Bool ?? false,
                hasPayoutMethod: chk?["has_payout_method"] as? Bool ?? false
            ),
            noJobsReasons: reasons
        )
    }

    private func parseSmartPolicy(_ obj: [String: Any]) -> SmartBookingPolicySnapshot? {
        guard let id = cleanString(obj["id"]) else { return nil }
        return SmartBookingPolicySnapshot(
            id: id,
            jobId: cleanString(obj["job_id"]) ?? "",
            status: cleanString(obj["status"]) ?? "active",
            maxPriceRs: obj["max_price_rs"] as? Int ?? 0,
            minRating: obj["min_rating"] as? Double,
            strategy: cleanString(obj["strategy"]) ?? "best_overall",
            maxWaitMinutes: obj["max_wait_minutes"] as? Int ?? 30,
            expiresAt: cleanString(obj["expires_at"]) ?? "",
            version: obj["version"] as? Int ?? 1,
            statusReason: cleanString(obj["status_reason"]),
            selectedOfferId: cleanString(obj["selected_offer_id"])
        )
    }

    private func parseDispatchStatus(_ obj: [String: Any]) -> DispatchProgressSnapshot? {
        guard let jobId = cleanString(obj["job_id"]) else { return nil }
        let dr = obj["dispatch_run"] as? [String: Any]
        return DispatchProgressSnapshot(
            jobId: jobId,
            jobStatus: cleanString(obj["job_status"]) ?? "searching",
            assignmentSource: cleanString(obj["assignment_source"]) ?? "manual",
            pendingOffersCount: obj["pending_offers_count"] as? Int ?? 0,
            eligibleOnlineCount: obj["eligible_online_count"] as? Int ?? 0,
            currentStage: dr?["current_stage"] as? Int ?? 1,
            stageRadiusKm: dr?["stage_radius_km"] as? Double ?? 10.0,
            maxRadiusKm: dr?["max_radius_km"] as? Double ?? 40.0,
            notifiedCountTotal: dr?["notified_count_total"] as? Int ?? 0,
            dispatchStatus: cleanString(dr?["status"]) ?? "active",
            latestPolicy: (obj["latest_policy"] as? [String: Any]).flatMap(parseSmartPolicy)
        )
    }

    func parseLiveBookings(_ rawBookings: [[String: Any]]) -> [ConciergeBookingSnapshot] {
        rawBookings.map { b in
            ConciergeBookingSnapshot(
                id: cleanString(b["id"]) ?? "",
                serviceTitle: cleanString(b["service_title"]) ?? "Service",
                categoryId: cleanString(b["category_id"]) ?? "plumbing",
                status: cleanString(b["status"]) ?? "searching",
                bookingType: cleanString(b["booking_type"]) ?? "custom_quote",
                budgetRs: b["budget_rs"] as? Int ?? 0,
                agreedPriceRs: b["agreed_price_rs"] as? Int ?? 0,
                quotedRepairPriceRs: b["quoted_repair_price_rs"] as? Int,
                quoteApproved: b["quote_approved"] as? Bool ?? false,
                preferredSchedule: cleanString(b["preferred_schedule"]),
                providerName: cleanString(b["provider_name"])
            )
        }
    }

    func parseLiveOffers(_ rawOffers: [[String: Any]]) -> [ConciergeOfferSnapshot] {
        rawOffers.map { o in
            ConciergeOfferSnapshot(
                id: cleanString(o["id"]) ?? "",
                jobId: cleanString(o["job_id"]) ?? "",
                providerName: cleanString(o["provider_name"]) ?? "Technician",
                effectivePriceRs: o["effective_price_rs"] as? Int ?? 0,
                providerRating: o["provider_rating"] as? Double ?? 4.8,
                distanceKm: o["distance_km"] as? Double ?? 0.0,
                proposedAvailability: cleanString(o["proposed_availability"]),
                offerNote: cleanString(o["offer_note"]),
                isRecommended: o["is_recommended"] as? Bool ?? false,
                version: o["version"] as? Int ?? 1,
                ratingCount: o["rating_count"] as? Int ?? 0,
                proximitySource: cleanString(o["proximity_source"]),
                recommendationReason: cleanString(o["recommendation_reason"])
            )
        }
    }

    func parseDraft(_ obj: [String: Any]) -> ConciergeDraftPlan? {
        guard !obj.isEmpty else { return nil }
        return ConciergeDraftPlan(
            categoryId: cleanString(obj["category_id"]),
            categoryTitle: cleanString(obj["category_title"]),
            specificProblem: cleanString(obj["specific_problem"]),
            serviceNote: cleanString(obj["service_note"]),
            assetName: cleanString(obj["asset_name"]),
            bookingType: cleanString(obj["booking_type"]),
            dispatchMode: cleanString(obj["dispatch_mode"]),
            requestedDateIso: cleanString(obj["requested_date_iso"]),
            preferredTimeWindow: cleanString(obj["preferred_time_window"]),
            preferredScheduleLabel: cleanString(obj["preferred_schedule_label"]),
            scheduleFlexibility: cleanString(obj["schedule_flexibility"]),
            urgency: cleanString(obj["urgency"]),
            explicitBudgetRs: obj["explicit_budget_rs"] as? Int,
            diagnosticFeeRs: obj["diagnostic_fee_rs"] as? Int,
            cityArea: cleanString(obj["city_area"]),
            fullAddress: cleanString(obj["full_address"]),
            lat: obj["lat"] as? Double,
            lng: obj["lng"] as? Double,
            addressConfirmed: obj["address_confirmed"] as? Bool ?? false,
            hazardCategory: cleanString(obj["hazard_category"]),
            safetyNotice: cleanString(obj["safety_notice"]),
            isSafetySensitive: obj["is_safety_sensitive"] as? Bool ?? false,
            relatedPriorJobId: cleanString(obj["related_prior_job_id"]),
            priorServiceContext: cleanString(obj["prior_service_context"]),
            usePriorContext: obj["use_prior_context"] as? Bool ?? false
        )
    }

    func parseConfirmation(_ obj: [String: Any]) -> ConciergeConfirmationCard {
        let actionName = cleanString(obj["action_name"]) ?? ""
        let payload = obj["payload"] as? [String: Any] ?? [:]
        var lines: [String] = []
        var amount: Int?
        let title: String
        switch actionName {
        case "submit_service_request":
            if let s = cleanString(payload["service_title"]) { lines.append("Service: \(s)") }
            if let sched = cleanString(payload["preferred_schedule"]) { lines.append("Schedule: \(sched)") }
            if let addr = cleanString(payload["full_address"]) { lines.append("Location: \(addr)") }
            if let sb = payload["smart_booking_policy"] as? [String: Any] {
                let cap = sb["max_price_rs"] as? Int ?? 0
                let minR = (sb["min_rating"] as? Double).map { String(format: " · ≥ %.1f★", $0) } ?? ""
                let waitM = sb["max_wait_minutes"] as? Int ?? 30
                lines.append("Smart Booking: Auto-book ≤ Rs \(cap)\(minR) (\(waitM)m window)")
                title = "Confirm Request + Smart Booking"
            } else {
                title = "Confirm Service Request"
            }
            amount = payload["budget_rs"] as? Int
        case "enable_smart_booking":
            if let s = cleanString(payload["service_title"]) { lines.append("Booking: \(s)") }
            let strat = cleanString(payload["strategy"])?.replacingOccurrences(of: "_", with: " ") ?? "best overall"
            lines.append("Strategy: \(strat)")
            if let minR = payload["min_rating"] as? Double {
                lines.append(String(format: "Min Rating: %.1f★", minR))
            }
            let waitM = payload["max_wait_minutes"] as? Int ?? 30
            lines.append("Window: \(waitM) min auto-expiry")
            amount = payload["max_price_rs"] as? Int
            title = "Confirm Smart Booking Policy"
        case "adjust_booking_budget":
            if let s = cleanString(payload["service_title"]) { lines.append("Booking: \(s)") }
            if let prev = payload["previous_budget_rs"] as? Int, prev > 0 {
                lines.append("Previous Budget: Rs \(prev)")
            }
            amount = payload["new_budget_rs"] as? Int
            title = "Confirm Budget Update"
        case "accept_job_offer":
            if let p = cleanString(payload["provider_name"]) { lines.append("Specialist: \(p)") }
            if let s = cleanString(payload["service_title"]) { lines.append("Booking: \(s)") }
            amount = payload["expected_price_rs"] as? Int
            title = "Confirm Offer Acceptance"
        case "approve_diagnostic_quote":
            if let p = cleanString(payload["provider_name"]) { lines.append("Specialist: \(p)") }
            if let s = cleanString(payload["service_title"]) { lines.append("Booking: \(s)") }
            amount = payload["quoted_repair_price_rs"] as? Int
            title = "Approve Repair Quote"
        case "cancel_booking":
            if let s = cleanString(payload["service_title"]) { lines.append("Booking: \(s)") }
            if let r = cleanString(payload["reason"]) { lines.append("Reason: \(r)") }
            title = "Confirm Cancellation"
        case "reschedule_booking":
            if let s = cleanString(payload["service_title"]) { lines.append("Booking: \(s)") }
            if let n = cleanString(payload["preferred_schedule"]) { lines.append("New Time: \(n)") }
            title = "Confirm Schedule Change"
        case "provider_submit_offer":
            if let s = cleanString(payload["service_title"]) { lines.append("Job: \(s)") }
            if let a = cleanString(payload["city_area"]) { lines.append("Area: \(a)") }
            if let cb = payload["customer_budget_rs"] as? Int, cb > 0 { lines.append("Customer Budget: Rs \(cb)") }
            if let note = cleanString(payload["offer_note"]) { lines.append("Note: \(note)") }
            if let warn = cleanString(payload["sanity_warning"]) { lines.append("Warning: \(warn)") }
            amount = payload["offer_price_rs"] as? Int
            title = (payload["is_revision"] as? Bool == true) ? "Confirm Offer Revision" : "Confirm Offer Submission"
        case "provider_withdraw_offer":
            if let p = payload["offer_price_rs"] as? Int, p > 0 { lines.append("Offer Amount: Rs \(p)"); amount = p }
            title = "Confirm Offer Withdrawal"
        case "provider_accept_instant_job":
            if let s = cleanString(payload["service_title"]) { lines.append("Instant Job: \(s)") }
            if let a = cleanString(payload["city_area"]) { lines.append("Area: \(a)") }
            amount = payload["budget_rs"] as? Int
            title = "Confirm Instant Booking Acceptance"
        case "provider_update_availability":
            let on = payload["is_online"] as? Bool ?? false
            lines.append("Status: \(on ? "ONLINE" : "OFFLINE")")
            if let w = cleanString(payload["availability_window"]) { lines.append("Window: \(w)") }
            title = "Confirm Availability Update"
        case "provider_advance_job_status":
            if let s = cleanString(payload["service_title"]) { lines.append("Job: \(s)") }
            if let st = cleanString(payload["next_status"]) { lines.append("Next Milestone: \(st.replacingOccurrences(of: "_", with: " "))") }
            if let eta = cleanString(payload["eta_note"]) { lines.append("Provider Arrival Note: \(eta)") }
            title = "Confirm Job Progress Update"
        case "provider_submit_diagnostic_quote":
            if let s = cleanString(payload["service_title"]) { lines.append("Job: \(s)") }
            if let fee = payload["diagnostic_fee_rs"] as? Int, fee > 0 { lines.append("Diagnostic Fee: Rs \(fee)") }
            amount = payload["quoted_repair_price_rs"] as? Int
            title = "Confirm Diagnostic Repair Quote"
        case "provider_cancel_booking":
            if let s = cleanString(payload["service_title"]) { lines.append("Job: \(s)") }
            if let r = cleanString(payload["reason"]) { lines.append("Reason: \(r)") }
            title = "Confirm Provider Cancellation"
        default:
            title = "Confirm Action"
        }

        return ConciergeConfirmationCard(
            id: cleanString(obj["id"]) ?? "",
            conversationId: cleanString(obj["conversation_id"]) ?? "",
            actionName: actionName,
            payloadHash: cleanString(obj["payload_hash"]) ?? "",
            targetJobId: cleanString(obj["target_job_id"]),
            targetOfferId: cleanString(obj["target_offer_id"]),
            expectedVersion: obj["expected_version"] as? Int,
            status: cleanString(obj["status"]) ?? "pending",
            expiresAtIso: cleanString(obj["expires_at"]) ?? "",
            title: title,
            summaryLines: lines,
            primaryAmountRs: amount
        )
    }
}
