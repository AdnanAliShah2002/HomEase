import XCTest
@testable import HomEase

final class HomEaseCoreTests: XCTestCase {
    func testPakistaniPhoneNormalizationAndValidation() {
        XCTAssertEqual(HomEaseSupabaseClient.normalizePhone("03325973916"), "+923325973916")
        XCTAssertEqual(HomEaseSupabaseClient.normalizePhone("9203325973916"), "+923325973916")
        XCTAssertEqual(HomEaseSupabaseClient.normalizePhone("923325973916"), "+923325973916")
        XCTAssertEqual(HomEaseSupabaseClient.normalizePhone("+92 332 5973916"), "+923325973916")
        XCTAssertTrue(HomEaseSupabaseClient.isValidPakistanOrE164("+923325973916"))
        XCTAssertFalse(HomEaseSupabaseClient.isValidPakistanOrE164("+92123"))
    }

    func testMultilingualIntakeFallbackAndBudgetExtraction() {
        let romanUrdu = CategoryDetectionService.classifyLocally(
            description: "Bedroom ka AC thanda nahi kar raha, kal subah aa sakte hain? Budget Rs 1800"
        )
        XCTAssertTrue(romanUrdu.supported)
        XCTAssertEqual(romanUrdu.categoryId, "ac_repair")
        XCTAssertEqual(romanUrdu.assetName, "Bedroom AC")
        XCTAssertEqual(romanUrdu.preferredTimeWindow, "morning")
        XCTAssertEqual(romanUrdu.explicitBudgetRs, 1800)

        let urdu = CategoryDetectionService.classifyLocally(
            description: "کچن کا نل لیک ہو رہا ہے فوری ٹھیک کر دیں"
        )
        XCTAssertTrue(urdu.supported)
        XCTAssertEqual(urdu.categoryId, "plumbing")
        XCTAssertEqual(urdu.aiUrgency, "urgent")
        XCTAssertEqual(urdu.detectedLanguage, "ur")

        // House number 412 should NOT be treated as budget without currency context
        let houseNumOnly = CategoryDetectionService.extractExplicitBudgetCandidates(from: "House 412 Street 9 tap leaking")
        XCTAssertTrue(houseNumOnly.isEmpty)
    }

    func testVettedHazardAdvisories() {
        let res = CategoryDetectionService.classifyLocally(description: "Switchboard sparking and shock in kitchen")
        XCTAssertTrue(res.isSafetySensitive)
        XCTAssertEqual(res.hazardCategory, "electrical_arcing_or_shock")
        XCTAssertTrue(res.safetyNotice?.contains("1122") == true)
    }

    func testHomeMemoryEnginePIIStrippingAndGrouping() {
        let completed = ServiceRequest(
            id: "11111111-1111-1111-1111-111111111111",
            customerPhone: "+923325973916",
            customerName: "Ayesha",
            categoryId: "ac_repair",
            categoryTitle: "AC & Climate",
            serviceTitle: "AC Gas Refill",
            description: "Low cooling",
            cityArea: "Lahore - Gulberg",
            fullAddress: "House 14 Block K",
            budgetRs: 2200,
            status: .completed,
            completedAt: Date(),
            assetName: "Bedroom AC"
        )

        let aiCtx = HomeMemoryEngine.buildMemoryContextForAI(history: [completed])
        XCTAssertEqual(aiCtx.count, 1)
        XCTAssertEqual(aiCtx.first?.assetName, "Bedroom AC")

        let groups = HomeMemoryEngine.groupAssets(completedJobs: [completed])
        XCTAssertEqual(groups.count, 1)
        XCTAssertEqual(groups.first?.visits.count, 1)

        let prior = HomeMemoryEngine.findRelatedPriorService(
            history: [completed],
            categoryId: "ac_repair",
            assetName: nil,
            description: "Bedroom AC not cooling again"
        )
        XCTAssertNotNil(prior)
        XCTAssertFalse(prior!.factualSummary.contains("+923325973916"))
    }

    func testOfferRankerBalancesQualityAndPrice() {
        let lowballDistant = JobOffer(
            id: "1",
            jobId: "j1",
            providerPhone: "+923001111111",
            providerName: "Distant Pro",
            offerPriceRs: 500,
            counterPriceRs: 500,
            distanceKm: 18.0,
            providerRating: 3.5,
            status: "pending",
            offerNote: nil,
            createdAt: Date(),
            proposedAvailability: nil,
            isSamePrice: false,
            proximitySource: "gps",
            version: 1
        )
        let balancedClose = JobOffer(
            id: "2",
            jobId: "j1",
            providerPhone: "+923002222222",
            providerName: "Nearby Ustad",
            offerPriceRs: 1500,
            counterPriceRs: 1500,
            distanceKm: 1.2,
            providerRating: 4.9,
            status: "pending",
            offerNote: nil,
            createdAt: Date(),
            proposedAvailability: "Arriving in 25m",
            isSamePrice: true,
            proximitySource: "gps",
            version: 1
        )

        let ranked = OfferRanker.rankOffers([lowballDistant, balancedClose], customerBudgetRs: 1500)
        XCTAssertEqual(ranked.first?.offer.id, "2")
        XCTAssertTrue(ranked.first?.isRecommended == true)
    }

    func testNullSafeJobParsingAndAgoraChannel() {
        let raw: [String: Any] = [
            "id": "4293e593-c7e9-4616-b1a6-5274b0f2e9ec",
            "customer_phone": "",
            "customer_name": "Customer",
            "category": "Plumbing & Water",
            "category_id": "plumbing",
            "service_title": "Tap leak",
            "description": "Kitchen sink leaking",
            "city_area": "Gulberg",
            "budget_rs": 1200,
            "status": "searching",
            "provider_name": NSNull(),
            "preferred_schedule": "null",
            "booking_type": "diagnostic",
            "dispatch_mode": "compare_offers"
        ]
        let parsed = HomEaseSupabaseClient.parseJob(raw)
        XCTAssertNotNil(parsed)
        XCTAssertNil(parsed?.selectedProviderName)
        XCTAssertEqual(parsed?.preferredSchedule, "")
        XCTAssertEqual(parsed?.bookingType, .diagnostic)
        XCTAssertEqual(
            AgoraVoiceManager.expectedChannelName(jobId: "4293e593-c7e9-4616-b1a6-5274b0f2e9ec"),
            "job_4293e593c7e94616"
        )
    }

    func testBrandKitVectorsAndWordmarkBounds() {
        let markPaths = [
            HomEaseBrandGeometry.roofUnitPath,
            HomEaseBrandGeometry.baseDoorUnitPath,
            HomEaseBrandGeometry.rightWingUnitPath,
            HomEaseBrandGeometry.outlineTraceUnitPath,
            HomEaseBrandGeometry.seamTopUnitPath,
            HomEaseBrandGeometry.seamDoorUnitPath
        ]
        for path in markPaths {
            let rect = path.boundingRect
            XCTAssertFalse(rect.isEmpty)
            XCTAssertGreaterThanOrEqual(rect.minX, 20)
            XCTAssertLessThanOrEqual(rect.maxX, 220)
            XCTAssertGreaterThanOrEqual(rect.minY, 10)
            XCTAssertLessThanOrEqual(rect.maxY, 220)
        }

        let wordRect = HomEaseBrandGeometry.wordmarkUnitPath.boundingRect
        XCTAssertFalse(wordRect.isEmpty)
        XCTAssertEqual(wordRect.width, HomEaseBrandGeometry.wordmarkWidth, accuracy: 0.5)
        XCTAssertEqual(wordRect.height, HomEaseBrandGeometry.wordmarkHeight, accuracy: 0.5)
    }

    func testAuthErrorMapperHidesInfraAndDistinguishesStates() {
        let hookUnavailable = HomEaseAuthErrorMapper.mapOtpSendFailure(
            statusCode: 500,
            rawMessage: "Service currently unavailable due to hook"
        )
        XCTAssertEqual(hookUnavailable.category, .verificationTemporarilyUnavailable)
        XCTAssertGreaterThan(hookUnavailable.suggestedCooldownSeconds, 0)
        for text in [hookUnavailable.localizedTitle(.english), hookUnavailable.localizedMessage(.english), hookUnavailable.localizedMessage(.urdu)] {
            XCTAssertFalse(text.localizedCaseInsensitiveContains("hook"))
            XCTAssertFalse(text.localizedCaseInsensitiveContains("meta"))
            XCTAssertFalse(text.localizedCaseInsensitiveContains("500"))
            XCTAssertFalse(text.localizedCaseInsensitiveContains("503"))
        }

        let rateLimit = HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: 429, rawMessage: "For security purposes, you can only request this after 45 seconds.")
        XCTAssertEqual(rateLimit.category, .rateLimited)
        XCTAssertGreaterThan(rateLimit.suggestedCooldownSeconds, 0)

        let offline = HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: nil, rawMessage: nil, error: URLError(.notConnectedToInternet))
        XCTAssertEqual(offline.category, .offline)
        XCTAssertEqual(offline.suggestedCooldownSeconds, 0)

        let reused = HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: 400, rawMessage: "This verification code was already used.")
        XCTAssertEqual(reused.category, .validation)
        XCTAssertFalse(reused.localizedMessage(.english).localizedCaseInsensitiveContains("otpcom"))
    }

    func testProviderOnboardingValidationRules() {
        XCTAssertEqual(ProviderValidationRules.formatCNIC("3520212345671"), "35202-1234567-1")
        XCTAssertTrue(ProviderValidationRules.isValidCNIC("35202-1234567-1"))
        XCTAssertFalse(ProviderValidationRules.isValidCNIC("35202-12345-1"))

        let minorDob = Calendar(identifier: .gregorian).date(byAdding: .year, value: -16, to: Date())!
        let adultDob = Calendar(identifier: .gregorian).date(byAdding: .year, value: -24, to: Date())!
        XCTAssertFalse(ProviderValidationRules.isAdultDOB(minorDob))
        XCTAssertTrue(ProviderValidationRules.isAdultDOB(adultDob))

        XCTAssertTrue(ProviderValidationRules.isValidPayoutAccount(method: "Cash", account: ""))
        XCTAssertFalse(ProviderValidationRules.isValidPayoutAccount(method: "JazzCash", account: "03001"))
        XCTAssertTrue(ProviderValidationRules.isValidPayoutAccount(method: "JazzCash", account: "03001234567"))
        XCTAssertTrue(ProviderValidationRules.isValidPayoutAccount(method: "EasyPaisa", account: "0345-1234567"))
    }

    func testAccountStatusSuspendedAndRemoteCatalogApplication() {
        XCTAssertEqual(AccountStatus(rawServerValue: "suspended"), .suspended)
        XCTAssertFalse(AccountStatus.suspended.isApproved)
        XCTAssertTrue(AccountStatus(rawServerValue: "approved").isApproved)
        XCTAssertTrue(AccountStatus(rawServerValue: "active").isApproved)

        let customCat = ServiceCategoryItem(
            id: "plumbing",
            nameKey: "cat_plumbing",
            descKey: "cat_plumbing_desc",
            popularServices: ["Leak Fix"],
            priceMin: 350,
            priceMax: 2200,
            priceBasis: "per visit",
            isEstimateOnly: true,
            isActive: true,
            defaultBookingType: .customQuote,
            defaultDiagnosticFeeRs: 350,
            displayTitle: "Plumbing & Water"
        )
        ServiceCatalog.applyRemoteCategories([customCat])
        XCTAssertEqual(ServiceCatalog.categories.count, 1)
        XCTAssertEqual(ServiceCatalog.categories.first?.priceMin, 350)
        // Restore defaults for other tests
        ServiceCatalog.applyRemoteCategories(ServiceCatalog.defaultCategories)
        XCTAssertEqual(ServiceCatalog.categories.count, 4)
    }

    func testConciergeActionContractAndJsonParity() {
        let level1 = ConciergeActionType.allCases.filter { $0.level == .readOnly }
        let level2 = ConciergeActionType.allCases.filter { $0.level == .preparation }
        let level3 = ConciergeActionType.allCases.filter { $0.level == .consequential }
        XCTAssertEqual(level1.count, 15)
        XCTAssertEqual(level2.count, 16)
        XCTAssertEqual(level3.count, 14)

        let payload: [String: Any] = [
            "success": true,
            "conversation": [
                "id": "conv-ios-1",
                "active_draft": [
                    "category_id": "ac_repair",
                    "category_title": "AC & Climate",
                    "specific_problem": "Bedroom AC cooling fix",
                    "asset_name": "Bedroom AC",
                    "explicit_budget_rs": 2000,
                    "requested_date_iso": "2026-12-22",
                    "preferred_time_window": "evening",
                    "preferred_schedule_label": "Tue, Dec 22, Evening"
                ]
            ],
            "assistant_message": [
                "id": "msg-1",
                "role": "assistant",
                "content": "Prepared your request for tomorrow evening.",
                "structured_cards": [
                    "offers": [
                        "job_id": "job-1",
                        "items": [
                            [
                                "id": "offer-1",
                                "job_id": "job-1",
                                "provider_name": "Tariq Ustadh",
                                "effective_price_rs": 1800,
                                "provider_rating": 4.9,
                                "distance_km": 1.4,
                                "is_recommended": true,
                                "version": 2
                            ]
                        ]
                    ]
                ]
            ],
            "pending_confirmation": [
                "id": "conf-ios-1",
                "conversation_id": "conv-ios-1",
                "action_name": "accept_job_offer",
                "payload_hash": "sha256hex",
                "target_job_id": "job-1",
                "target_offer_id": "offer-1",
                "expected_version": 2,
                "status": "pending",
                "expires_at": "2099-01-01T00:00:00Z",
                "payload": [
                    "job_id": "job-1",
                    "service_title": "AC Gas Refill",
                    "provider_name": "Tariq Ustadh",
                    "expected_price_rs": 1800
                ]
            ],
            "actions_enabled": true
        ]

        let parsed = HomEaseConciergeService.shared.parseTurnJSON(payload)
        XCTAssertTrue(parsed.success)
        XCTAssertEqual(parsed.conversationId, "conv-ios-1")
        XCTAssertEqual(parsed.draft?.explicitBudgetRs, 2000)
        XCTAssertEqual(parsed.draft?.assetName, "Bedroom AC")
        XCTAssertEqual(parsed.assistantMessage?.cards?.offers.count, 1)
        XCTAssertEqual(parsed.assistantMessage?.cards?.offers.first?.version, 2)
        XCTAssertEqual(parsed.pendingConfirmation?.actionType, .acceptJobOffer)
        XCTAssertEqual(parsed.pendingConfirmation?.primaryAmountRs, 1800)

        let detection = parsed.draft?.toDetectionResult()
        XCTAssertEqual(detection?.categoryId, "ac_repair")
        XCTAssertEqual(detection?.explicitBudgetRs, 2000)
    }

    func testConciergeServiceHttpErrorAndFallbackCases() async {
        final class MockConciergeURLProtocol: URLProtocol {
            static var queued: [(status: Int, contentType: String, body: String)] = []
            override class func canInit(with request: URLRequest) -> Bool { true }
            override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
            override func startLoading() {
                guard !Self.queued.isEmpty, let url = request.url else {
                    client?.urlProtocol(self, didFailWithError: URLError(.badServerResponse))
                    return
                }
                let next = Self.queued.removeFirst()
                let data = next.body.data(using: .utf8) ?? Data()
                let resp = HTTPURLResponse(
                    url: url,
                    statusCode: next.status,
                    httpVersion: "HTTP/1.1",
                    headerFields: ["Content-Type": next.contentType]
                )!
                client?.urlProtocol(self, didReceive: resp, cacheStoragePolicy: .notAllowed)
                client?.urlProtocol(self, didLoad: data)
                client?.urlProtocolDidFinishLoading(self)
            }
            override func stopLoading() {}
        }

        let cfg = URLSessionConfiguration.ephemeral
        cfg.protocolClasses = [MockConciergeURLProtocol.self]
        let mockSession = URLSession(configuration: cfg)
        let service = HomEaseConciergeService(
            baseURL: "https://mock.homease.local",
            anonKey: "anon-key",
            session: mockSession
        )

        MockConciergeURLProtocol.queued = [
            // 1. SSE multi-turn response with draft & confirmation card
            (
                200,
                "text/event-stream",
                """
                event: status
                data: {"status":"Checking your Home Memory"}

                event: delta
                data: {"text":"Prepared request "}

                event: complete
                data: {"success":true,"conversation":{"id":"conv-ios-2","active_draft":{"category_id":"ac_repair","explicit_budget_rs":2000}},"assistant_message":{"id":"m1","role":"assistant","content":"Prepared request for tomorrow evening."},"pending_confirmation":{"id":"conf-2","conversation_id":"conv-ios-2","action_name":"submit_service_request","payload_hash":"hash-ok","status":"pending","expires_at":"2099-01-01T00:00:00Z","payload":{"service_title":"Bedroom AC","budget_rs":2000}},"actions_enabled":true}

                """
            ),
            // 2. Expired or tampered confirmation returns 409
            (409, "application/json", #"{"success":false,"error":"Confirmation expired or offer changed."}"#),
            // 3. Idempotent confirmation execution returns 200
            (200, "application/json", #"{"success":true,"idempotent_replay":true,"assistant_message":"Submitted.","result":{"action":"submit_service_request","job":{"id":"job-ios-77"}}}"#),
            // 4. Quota limit triggers graceful manual fallback
            (429, "application/json", #"{"success":false,"fallback_to_manual":true,"error_code":"daily_user_limit","error":"Daily limit reached."}"#),
            // 5. History load with kill switch disabled
            (200, "application/json", #"{"success":true,"conversation":{"id":"conv-ios-2","active_draft":{"category_id":"plumbing","explicit_budget_rs":1500}},"messages":[{"id":"m1","role":"user","content":"Fix sink"}],"ai_enabled":true,"actions_enabled":false}"#)
        ]

        var statuses: [String] = []
        var deltas: [String] = []
        let turn = await service.sendTurn(
            message: "Wohi bedroom wala, budget 2000",
            conversationId: nil,
            cityArea: "Lahore",
            fullAddress: "House 14",
            lat: 31.52,
            lng: 74.35,
            language: "en",
            idempotencyKey: "ios-turn-1",
            authToken: "valid-user-jwt",
            onStatusUpdate: { statuses.append($0) },
            onStreamDelta: { deltas.append($0) }
        )
        XCTAssertTrue(turn.success)
        XCTAssertEqual(turn.conversationId, "conv-ios-2")
        XCTAssertEqual(statuses, ["Checking your Home Memory"])
        XCTAssertEqual(deltas, ["Prepared request "])
        XCTAssertEqual(turn.pendingConfirmation?.id, "conf-2")

        let card = turn.pendingConfirmation!
        let rejected = await service.confirmAction(confirmation: card, idempotencyKey: "ios-c-1", authToken: "valid-user-jwt")
        XCTAssertFalse(rejected.success)
        XCTAssertTrue(rejected.error?.contains("expired") == true)

        let confirmed = await service.confirmAction(confirmation: card, idempotencyKey: "ios-c-2", authToken: "valid-user-jwt")
        XCTAssertTrue(confirmed.success)
        XCTAssertTrue(confirmed.idempotentReplay)
        XCTAssertEqual(confirmed.createdJobId, "job-ios-77")

        let fallback = await service.sendTurn(
            message: "Another query",
            conversationId: "conv-ios-2",
            cityArea: nil,
            fullAddress: nil,
            lat: nil,
            lng: nil,
            language: "en",
            idempotencyKey: "ios-turn-2",
            authToken: "valid-user-jwt",
            onStatusUpdate: nil,
            onStreamDelta: nil
        )
        XCTAssertFalse(fallback.success)
        XCTAssertTrue(fallback.fallbackToManual)
        XCTAssertEqual(fallback.errorCode, "daily_user_limit")

        let history = await service.loadHistory(conversationId: nil, authToken: "valid-user-jwt")
        XCTAssertTrue(history.success)
        XCTAssertEqual(history.conversationId, "conv-ios-2")
        XCTAssertEqual(history.messages.count, 1)
        XCTAssertEqual(history.draft?.categoryId, "plumbing")
        XCTAssertFalse(history.actionsEnabled)
    }

    @MainActor
    func testVoiceConciergeGateSanitizerDedupeAndAgoraGuards() {
        let cleaned = SpeechTextSanitizer.formatForSpeech("Job 11111111-2222-3333-4444-555555555555 **ready** for Rs 2,000")
        XCTAssertFalse(cleaned.contains("11111111"))
        XCTAssertFalse(cleaned.contains("**"))
        XCTAssertTrue(cleaned.contains("Rupees 2,000"))

        let card = ConciergeConfirmationCard(
            id: "conf-voice-ios",
            conversationId: "conv-voice-ios",
            actionName: "submit_service_request",
            payloadHash: "sha256-ios",
            targetJobId: nil,
            targetOfferId: nil,
            expectedVersion: nil,
            status: "pending",
            expiresAtIso: "2099-01-01T00:00:00Z",
            title: "Confirm Service Request",
            summaryLines: ["AC & Climate · Tomorrow Evening"],
            primaryAmountRs: 2000
        )

        let readback = SpeechTextSanitizer.buildConfirmationReadback(card: card, isUrdu: false)
        XCTAssertTrue(readback.contains("Confirm Service Request"))
        XCTAssertTrue(readback.contains("2000"))

        // Rejects premature / ambient bare yes / negated speech / paused actions
        XCTAssertEqual(
            SpokenConfirmationGate.evaluate(
                transcript: "yes confirm",
                pendingCard: card,
                spokenReadbackCompleted: false,
                ttsCurrentlySpeaking: true,
                actionsEnabled: true,
                elapsedSinceReadbackMs: 900
            ),
            .ambiguousFallback("Wait until readback finishes, then tap Confirm or speak clearly.")
        )
        XCTAssertEqual(
            SpokenConfirmationGate.evaluate(
                transcript: "yes ok",
                pendingCard: card,
                spokenReadbackCompleted: true,
                ttsCurrentlySpeaking: false,
                actionsEnabled: true,
                elapsedSinceReadbackMs: 1200
            ),
            .ambiguousFallback("Say 'yes confirm' clearly or tap Confirm & Proceed.")
        )
        XCTAssertEqual(
            SpokenConfirmationGate.evaluate(
                transcript: "nahi confirm mat karo",
                pendingCard: card,
                spokenReadbackCompleted: true,
                ttsCurrentlySpeaking: false,
                actionsEnabled: true,
                elapsedSinceReadbackMs: 1200
            ),
            .cancelled(card)
        )
        XCTAssertEqual(
            SpokenConfirmationGate.evaluate(
                transcript: "yes confirm",
                pendingCard: card,
                spokenReadbackCompleted: true,
                ttsCurrentlySpeaking: false,
                actionsEnabled: false,
                elapsedSinceReadbackMs: 1200
            ),
            .ambiguousFallback("Action execution is paused by operations.")
        )
        XCTAssertEqual(
            SpokenConfirmationGate.evaluate(
                transcript: "haan confirm kar dein",
                pendingCard: card,
                spokenReadbackCompleted: true,
                ttsCurrentlySpeaking: false,
                actionsEnabled: true,
                elapsedSinceReadbackMs: 800
            ),
            .confirmed(card)
        )

        // Duplicate STT callback guard
        let dedupe = DuplicateUtteranceGuard(dedupeWindowSec: 2.0)
        let u1 = dedupe.beginUtterance()
        XCTAssertTrue(dedupe.tryConsumeFinal(utteranceId: u1, transcript: "Do hazaar rupay tak", nowSec: 100.0))
        XCTAssertFalse(dedupe.tryConsumeFinal(utteranceId: u1, transcript: "Do hazaar rupay tak", nowSec: 100.4))

        // Controller lifecycle + Agora conflict + editable transcript + capability inspection
        let voice = HomEaseVoiceController()
        var agoraRunning = false
        voice.isAgoraCallActive = { agoraRunning }
        voice.setSessionActive(true, appLanguage: .urdu)
        XCTAssertTrue(voice.capabilities.ttsReady)
        voice.languageMode = .englishPK
        XCTAssertTrue(voice.capabilities.activeRecognitionLocale.hasPrefix("en"))

        agoraRunning = true
        voice.startListening()
        XCTAssertEqual(voice.state, .interrupted)
        XCTAssertTrue(voice.voiceError?.contains("Agora") == true)

        voice.editableTranscript = "Electrician tomorrow evening"
        XCTAssertEqual(voice.editableTranscript, "Electrician tomorrow evening")

        voice.onAppBackgrounded()
        XCTAssertFalse(voice.continuousMode)
        XCTAssertEqual(voice.state, .idle)
    }

    func testPhase4OfferRankingStrategiesAndSmartBookingContracts() {
        let cheap = JobOffer(
            id: "off-cheap", jobId: "j1", providerId: "p-new", providerPhone: "+923001111111",
            providerName: "New Pro", offerPriceRs: 1100, counterPriceRs: 1100,
            distanceKm: 8.0, providerRating: 0.0, status: "pending", createdAt: Date(), isSamePrice: false, proximitySource: "gps", version: 1
        )
        let trusted = JobOffer(
            id: "off-top", jobId: "j1", providerId: "p-top", providerPhone: "+923002222222",
            providerName: "Tariq Master", offerPriceRs: 1450, counterPriceRs: 1450,
            distanceKm: 3.1, providerRating: 4.9, status: "pending", createdAt: Date(), isSamePrice: false, proximitySource: "gps", version: 1
        )
        let near = JobOffer(
            id: "off-near", jobId: "j1", providerId: "p-near", providerPhone: "+923003333333",
            providerName: "Bilal Near", offerPriceRs: 1400, counterPriceRs: 1400,
            distanceKm: 0.8, providerRating: 4.5, status: "pending", createdAt: Date(), isSamePrice: false, proximitySource: "gps", version: 1
        )
        let suspended = JobOffer(
            id: "off-susp", jobId: "j1", providerId: "p-susp", providerPhone: "+923004444444",
            providerName: "Suspended Pro", offerPriceRs: 800, counterPriceRs: 800,
            distanceKm: 0.4, providerRating: 4.9, status: "pending", createdAt: Date(), isSamePrice: false, proximitySource: "gps", version: 1
        )

        let overrides: [String: ServerRankedOfferOverride] = [
            "off-top": ServerRankedOfferOverride(
                offerId: "off-top", effectivePriceRs: 1450, priceScope: "full_job_offer",
                ratingCount: 18, completedJobs: 22, experienceYears: 6, distanceKm: 3.1,
                proximitySource: "gps", isPriorProvider: true, priorPositiveHistory: true,
                eligible: true, ineligibleReason: nil, meetsConstraints: true,
                constraintFailureReason: nil, score: 93.0, rankPosition: 1,
                isRecommended: true, recommendationReason: "Trusted from your past visit"
            ),
            "off-susp": ServerRankedOfferOverride(
                offerId: "off-susp", effectivePriceRs: 800, priceScope: "full_job_offer",
                ratingCount: 4, completedJobs: 5, experienceYears: 3, distanceKm: 0.4,
                proximitySource: "gps", isPriorProvider: false, priorPositiveHistory: false,
                eligible: false, ineligibleReason: "provider_suspended", meetsConstraints: false,
                constraintFailureReason: "Ineligible", score: 0, rankPosition: 99,
                isRecommended: false, recommendationReason: nil
            )
        ]

        let best = OfferRanker.rankOffers([cheap, trusted, near, suspended], customerBudgetRs: 1500, strategy: .bestOverall, serverOverrides: overrides)
        XCTAssertEqual(best.count, 3)
        XCTAssertFalse(best.contains(where: { $0.offer.id == "off-susp" }))
        XCTAssertEqual(best.first?.offer.id, "off-top")
        XCTAssertEqual(best.first?.ratingCount, 18)

        let lowest = OfferRanker.rankOffers([cheap, trusted, near, suspended], customerBudgetRs: 1500, strategy: .lowestPrice, serverOverrides: overrides)
        XCTAssertEqual(lowest.first?.offer.id, "off-cheap")

        let nearest = OfferRanker.rankOffers([cheap, trusted, near, suspended], customerBudgetRs: 1500, strategy: .nearest, serverOverrides: overrides)
        XCTAssertEqual(nearest.first?.offer.id, "off-near")

        let prior = OfferRanker.rankOffers([cheap, trusted, near, suspended], customerBudgetRs: 1500, strategy: .priorTrusted, serverOverrides: overrides)
        XCTAssertEqual(prior.first?.offer.id, "off-top")

        let parsed = HomEaseConciergeService.shared.parseTurnJSON([
            "success": true,
            "conversation": ["id": "conv-sb-1", "active_draft": ["category_id": "electrical"]],
            "assistant_message": ["id": "m-sb", "role": "assistant", "content": "Confirm Smart Booking"],
            "pending_confirmation": [
                "id": "conf-sb",
                "conversation_id": "conv-sb-1",
                "action_name": "enable_smart_booking",
                "payload_hash": "hash-abc",
                "target_job_id": "job-1",
                "status": "pending",
                "expires_at": "2099-01-01T00:00:00Z",
                "payload": [
                    "job_id": "job-1",
                    "service_title": "Outlet repair",
                    "max_price_rs": 1500,
                    "min_rating": 4.5,
                    "strategy": "best_overall",
                    "max_wait_minutes": 30
                ]
            ],
            "actions_enabled": true
        ])
        XCTAssertTrue(parsed.success)
        XCTAssertEqual(parsed.pendingConfirmation?.actionType, .enableSmartBooking)
        XCTAssertEqual(parsed.pendingConfirmation?.primaryAmountRs, 1500)
    }

    func testPhase5ProviderCopilotActionsSpokenBidsAndDashboardParsing() {
        XCTAssertEqual(ConciergeActionType(rawValue: "provider_get_eligible_jobs")?.level, .readOnly)
        XCTAssertEqual(ConciergeActionType(rawValue: "provider_prepare_offer")?.level, .preparation)
        XCTAssertEqual(ConciergeActionType(rawValue: "provider_submit_offer")?.level, .consequential)
        XCTAssertNil(ConciergeActionType(rawValue: "provider_self_approve"))

        XCTAssertEqual(SpokenBidPriceParser.parsePkrAmount("pandrah sau rupay"), 1500)
        XCTAssertEqual(SpokenBidPriceParser.parsePkrAmount("pachees sau"), 2500)
        XCTAssertEqual(SpokenBidPriceParser.parsePkrAmount("do hazaar"), 2000)
        XCTAssertEqual(SpokenBidPriceParser.parsePkrAmount("۱۵۰۰"), 1500)
        XCTAssertTrue(SpokenBidPriceParser.isOutlierAgainstBudget(150, budgetRs: 1500))
        XCTAssertFalse(SpokenBidPriceParser.isOutlierAgainstBudget(1400, budgetRs: 1500))

        let service = HomEaseConciergeService.shared
        let parsed = service.parseTurnJSON([
            "success": true,
            "assistant_role": "provider",
            "conversation": ["id": "prov-ios-1"],
            "assistant_message": [
                "id": "m-ios-p1",
                "role": "assistant",
                "content": "Prepared offer for Rs 1,500",
                "structured_cards": [
                    "provider_dashboard": [
                        "has_provider_profile": true,
                        "verification_status": "approved",
                        "is_approved": true,
                        "is_online": true,
                        "earnings": [
                            "completed_agreed_value_rs": 12000,
                            "awaiting_confirmation_value_rs": 1500,
                            "recorded_in_app_payments_rs": 0,
                            "payment_status_summary": "agreed_value_only_no_inapp_settlement_ledger"
                        ]
                    ],
                    "provider_opportunities": [
                        [
                            "id": "job-ios-1",
                            "category_id": "electrical",
                            "service_title": "Fan Regulator Fix",
                            "city_area": "Banigala",
                            "budget_rs": 1500,
                            "distance_km": 2.1,
                            "match_reason": "2.1 km straight-line · Budget Rs 1500"
                        ]
                    ]
                ]
            ],
            "pending_confirmation": [
                "id": "conf-ios-p1",
                "conversation_id": "prov-ios-1",
                "action_name": "provider_submit_offer",
                "payload_hash": "hash-p1",
                "target_job_id": "job-ios-1",
                "status": "pending",
                "expires_at": "2099-01-01T00:00:00Z",
                "payload": [
                    "job_id": "job-ios-1",
                    "service_title": "Fan Regulator Fix",
                    "city_area": "Banigala",
                    "customer_budget_rs": 1500,
                    "offer_price_rs": 1500
                ]
            ],
            "actions_enabled": true
        ])
        XCTAssertTrue(parsed.success)
        XCTAssertEqual(parsed.assistantRole, "provider")
        XCTAssertEqual(parsed.assistantMessage?.cards?.providerDashboard?.earnings.completedAgreedValueRs, 12000)
        XCTAssertEqual(parsed.assistantMessage?.cards?.providerDashboard?.earnings.recordedInAppPaymentsRs, 0)
        XCTAssertEqual(parsed.assistantMessage?.cards?.providerOpportunities.first?.id, "job-ios-1")
        XCTAssertEqual(parsed.pendingConfirmation?.actionType, .providerSubmitOffer)
        XCTAssertEqual(parsed.pendingConfirmation?.primaryAmountRs, 1500)
    }

    func testPhase5_2ReleaseHardeningContracts() {
        let offer = JobOffer(
            id: "11111111-1111-4111-8111-111111111111",
            jobId: "22222222-2222-4222-8222-222222222222",
            providerId: "33333333-3333-4333-8333-333333333333",
            providerPhone: "+923001234567",
            providerName: "Verified Specialist",
            offerPriceRs: 1400,
            counterPriceRs: 1400,
            distanceKm: 1.8,
            providerRating: 4.8,
            status: "pending",
            offerNote: nil,
            createdAt: Date(),
            proposedAvailability: "Today Evening",
            isSamePrice: true,
            proximitySource: "gps",
            version: 4
        )
        XCTAssertEqual(offer.version, 4)
        XCTAssertEqual(offer.effectivePriceRs, 1400)

        let sb = SmartBookingPolicyConfig(
            enabled: true,
            maxPriceRs: 1600,
            minRating: 4.5,
            strategy: "best_overall",
            maxWaitMinutes: 30,
            requirePriorProvider: false,
            preferredPriorProviderId: nil
        )
        XCTAssertTrue(sb.enabled)
        XCTAssertEqual(sb.maxPriceRs, 1600)
        XCTAssertEqual(ConciergeActionType.submitServiceRequest.level, .consequential)
        XCTAssertNotEqual(ConciergeActionType.providerGetEligibleJobs.level, .consequential)
    }

    @MainActor
    func testBookingIdempotencyAcrossLostHttpResponseRetryAndAppRestart() async throws {
        final class MockBookingURLProtocol: URLProtocol {
            static var handler: ((URLRequest) throws -> (HTTPURLResponse, Data))?

            override class func canInit(with request: URLRequest) -> Bool { true }
            override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

            override func startLoading() {
                guard let handler = Self.handler else {
                    client?.urlProtocol(self, didFailWithError: URLError(.unknown))
                    return
                }
                do {
                    let (response, data) = try handler(request)
                    client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
                    client?.urlProtocol(self, didLoad: data)
                    client?.urlProtocolDidFinishLoading(self)
                } catch {
                    client?.urlProtocol(self, didFailWithError: error)
                }
            }

            override func stopLoading() {}
        }

        func makeFakeJwt(sub: String) -> String {
            func b64url(_ obj: [String: Any]) -> String {
                let d = try! JSONSerialization.data(withJSONObject: obj)
                return d.base64EncodedString()
                    .replacingOccurrences(of: "+", with: "-")
                    .replacingOccurrences(of: "/", with: "_")
                    .replacingOccurrences(of: "=", with: "")
            }
            let h = b64url(["alg": "HS256", "typ": "JWT"])
            let p = b64url(["sub": sub, "exp": Int(Date().timeIntervalSince1970) + 3600])
            return "\(h).\(p).sig"
        }

        func readBodyData(_ req: URLRequest) -> Data {
            if let body = req.httpBody { return body }
            guard let stream = req.httpBodyStream else { return Data() }
            stream.open()
            defer { stream.close() }
            var out = Data()
            var buf = [UInt8](repeating: 0, count: 4096)
            while stream.hasBytesAvailable {
                let read = stream.read(&buf, maxLength: buf.count)
                if read > 0 { out.append(buf, count: read) } else { break }
            }
            return out
        }

        let suiteName = "test.homease.idemp.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defaults.removePersistentDomain(forName: suiteName)
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let config = URLSessionConfiguration.ephemeral
        config.protocolClasses = [MockBookingURLProtocol.self]
        let session = URLSession(configuration: config)

        let userId = "11111111-1111-4111-8111-111111119999"
        let authSession = SupabaseSession(
            userId: userId,
            phone: "+923001112233",
            accessToken: makeFakeJwt(sub: userId),
            role: "customer",
            refreshToken: "ref-token"
        )

        var serverCommits = 0
        var jobsByClientKey: [String: String] = [:]
        var capturedClientKeys: [String] = []
        var capturedNotifPayloads: [[String: Any]] = []

        MockBookingURLProtocol.handler = { req in
            let urlStr = req.url?.absoluteString ?? ""
            let bodyData = readBodyData(req)
            let json = (try? JSONSerialization.jsonObject(with: bodyData) as? [String: Any]) ?? [:]

            if urlStr.contains("/rest/v1/rpc/create_job_with_smart_booking_atomic") {
                let key = (json["p_client_request_id"] as? String) ?? ""
                capturedClientKeys.append(key)
                let wasCommitted = jobsByClientKey[key] != nil
                let jobId: String
                if let existing = jobsByClientKey[key] {
                    jobId = existing
                } else {
                    serverCommits += 1
                    jobId = "88888888-8888-4888-8888-888888888888"
                    jobsByClientKey[key] = jobId
                }

                if !wasCommitted {
                    // Simulate dropped connection AFTER server committed the booking!
                    throw URLError(.networkConnectionLost)
                }

                let respObj: [String: Any] = [
                    "idempotent_replay": true,
                    "job_id": jobId
                ]
                let data = try! JSONSerialization.data(withJSONObject: respObj)
                let http = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (http, data)
            }

            if urlStr.contains("/functions/v1/notify-job-event") {
                capturedNotifPayloads.append(json)
                let data = try! JSONSerialization.data(withJSONObject: ["success": true, "eligible_providers": 2])
                let http = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (http, data)
            }

            let http = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
            return (http, Data("[]".utf8))
        }

        let user = UserProfile(
            id: userId,
            phone: "+923001112233",
            role: .customer,
            name: "Idemp Test User",
            cityArea: "Banigala"
        )

        let client1 = HomEaseSupabaseClient(urlSession: session, initialSession: authSession)
        let store1 = BookingIdempotencyStore(store: defaults)
        let vm1 = HomEaseViewModel(client: client1, defaults: defaults, bookingIdempotencyStore: store1, skipBootstrap: true)
        vm1.currentUser = user

        let firstResult = await vm1.submitCustomerRequest(
            categoryId: "plumbing",
            serviceTitle: "Sink Leak Fix",
            description: "Leaking under sink",
            cityArea: "Banigala",
            fullAddress: "House 9, Banigala",
            budgetRs: 1800,
            lat: 33.7115,
            lng: 73.1510,
            bookingType: .customQuote,
            diagnosticFeeRs: 0,
            urgency: "standard",
            preferredSchedule: "Tomorrow Morning",
            assetName: "Kitchen Sink",
            dispatchMode: .compareOffers,
            requestedDateIso: nil,
            preferredTimeWindow: "morning",
            scheduleFlexibility: "same_day",
            isSafetySensitive: false,
            relatedPriorJobId: nil,
            priorServiceContext: nil
        )
        XCTAssertNil(firstResult)
        XCTAssertNotNil(vm1.requestSubmissionError)
        XCTAssertNotNil(store1.peekPendingSubmission(userId: userId), "Idempotency key must survive dropped HTTP response")

        // Simulate app restart with fresh ViewModel & client backed by persisted UserDefaults
        let client2 = HomEaseSupabaseClient(urlSession: session, initialSession: authSession)
        let store2 = BookingIdempotencyStore(store: defaults)
        let vm2 = HomEaseViewModel(client: client2, defaults: defaults, bookingIdempotencyStore: store2, skipBootstrap: true)
        vm2.currentUser = user

        let secondResult = await vm2.submitCustomerRequest(
            categoryId: "plumbing",
            serviceTitle: "Sink Leak Fix",
            description: "Leaking under sink",
            cityArea: "Banigala",
            fullAddress: "House 9, Banigala",
            budgetRs: 1800,
            lat: 33.7115,
            lng: 73.1510,
            bookingType: .customQuote,
            diagnosticFeeRs: 0,
            urgency: "standard",
            preferredSchedule: "Tomorrow Morning",
            assetName: "Kitchen Sink",
            dispatchMode: .compareOffers,
            requestedDateIso: nil,
            preferredTimeWindow: "morning",
            scheduleFlexibility: "same_day",
            isSafetySensitive: false,
            relatedPriorJobId: nil,
            priorServiceContext: nil
        )

        XCTAssertEqual(secondResult?.id, "88888888-8888-4888-8888-888888888888")
        XCTAssertEqual(serverCommits, 1, "Lost HTTP response + restart retry must commit strictly once on server")
        XCTAssertEqual(capturedClientKeys.count, 2)
        XCTAssertEqual(capturedClientKeys[0], capturedClientKeys[1])
        XCTAssertNil(store2.peekPendingSubmission(userId: userId), "Idempotency key must clear after confirmed commit")

        try? await Task.sleep(nanoseconds: 150_000_000)
        XCTAssertEqual(capturedNotifPayloads.first?["type"] as? String, "INSERT")
        XCTAssertEqual(capturedNotifPayloads.first?["table"] as? String, "jobs")

        // Verify changing scheduling preference produces a distinct idempotency key on retry
        let schedSigMorning = BookingIdempotencyStore.computeSignature(
            categoryId: "ac_repair",
            serviceTitle: "AC Check",
            fullAddress: "House 9, Banigala",
            budgetRs: 1800,
            dispatchMode: "compare_offers",
            bookingType: "custom_quote",
            requestedDateIso: "2026-12-22",
            preferredTimeWindow: "morning",
            preferredSchedule: "Tomorrow Morning",
            scheduleFlexibility: "same_day"
        )
        let schedSigEvening = BookingIdempotencyStore.computeSignature(
            categoryId: "ac_repair",
            serviceTitle: "AC Check",
            fullAddress: "House 9, Banigala",
            budgetRs: 1800,
            dispatchMode: "compare_offers",
            bookingType: "custom_quote",
            requestedDateIso: "2026-12-22",
            preferredTimeWindow: "evening",
            preferredSchedule: "Tomorrow Evening",
            scheduleFlexibility: "strict"
        )
        let schedKey1 = store2.resolveOrCreateKey(userId: userId, signature: schedSigMorning)
        let schedKeySame = store2.resolveOrCreateKey(userId: userId, signature: schedSigMorning)
        let schedKeyChanged = store2.resolveOrCreateKey(userId: userId, signature: schedSigEvening)
        XCTAssertEqual(schedKey1, schedKeySame)
        XCTAssertNotEqual(schedKey1, schedKeyChanged)
    }

    func testPhase9ConnectivityErrorDistinguishesHttpErrorsFromTrueOffline() {
        XCTAssertFalse(HomEaseAuthErrorMapper.isGenuineConnectivityError(HomEaseAPIError.httpError(500, "Database error")))
        XCTAssertFalse(HomEaseAuthErrorMapper.isGenuineConnectivityError(HomEaseAPIError.httpError(404, "Not found")))
        XCTAssertFalse(HomEaseAuthErrorMapper.isGenuineConnectivityError(HomEaseAPIError.validation("Invalid field")))
        XCTAssertFalse(HomEaseAuthErrorMapper.isGenuineConnectivityError(HomEaseAPIError.invalidResponse))
        XCTAssertTrue(HomEaseAuthErrorMapper.isGenuineConnectivityError(URLError(.notConnectedToInternet)))
        XCTAssertTrue(HomEaseAuthErrorMapper.isGenuineConnectivityError(URLError(.timedOut)))
        XCTAssertTrue(HomEaseAuthErrorMapper.isGenuineConnectivityError(URLError(.cannotFindHost)))
    }

    func testPhase9DraftAddressConfirmedAndProviderOnboardingParsing() {
        let parsed = HomEaseConciergeService.shared.parseDraft([
            "category_id": "ac_repair",
            "full_address": "House 9, Banigala Road",
            "city_area": "Islamabad - Banigala",
            "lat": 33.7115,
            "lng": 73.1510,
            "address_confirmed": true
        ])
        XCTAssertEqual(parsed?.addressConfirmed, true)
        XCTAssertEqual(parsed?.lat ?? 0, 33.7115, accuracy: 0.0001)

        let provDraft = ProviderOnboardingDraft.fromDictionary([
            "full_name": "Bilal Tariq",
            "has_cnic_number": true,
            "has_date_of_birth": false,
            "city_area": "Islamabad - G-11",
            "service_categories": ["electrical", "ac_repair"],
            "years_of_experience": 6,
            "service_radius_km": 15,
            "payout_method": "JazzCash",
            "has_payout_account_number": false,
            "focused_card": "documents",
            "has_profile_photo": true,
            "has_cnic_front": true,
            "has_cnic_back": false
        ])
        XCTAssertEqual(provDraft.fullName, "Bilal Tariq")
        XCTAssertTrue(provDraft.hasCnicNumber)
        XCTAssertFalse(provDraft.hasDateOfBirth)
        XCTAssertFalse(provDraft.hasPayoutAccountNumber)
        XCTAssertEqual(provDraft.serviceCategories, ["electrical", "ac_repair"])
        XCTAssertEqual(provDraft.focusedCard, "documents")
        XCTAssertTrue(provDraft.hasProfilePhoto)
        XCTAssertFalse(provDraft.hasCnicBack)

        let redacted = GeminiLiveClient.redactSensitiveOnboardingText(
            "CNIC 35202-1234567-1 DOB 1994-05-12 wallet 03001234567 IBAN PK36SCBL0000001123456702 experience 6 years"
        )
        XCTAssertFalse(redacted.contains("35202"))
        XCTAssertFalse(redacted.contains("1994-05-12"))
        XCTAssertFalse(redacted.contains("03001234567"))
        XCTAssertFalse(redacted.contains("PK36SCBL"))
        XCTAssertTrue(redacted.contains("6 years"))
    }

    func testPhase11AutonomousCounterofferAndNegotiationTimeline() {
        let parsedOffer = HomEaseSupabaseClient.parseOffer([
            "id": "off-p11-1",
            "job_id": "job-p11-1",
            "provider_id": "prov-1",
            "provider_phone": "+923001112233",
            "provider_name": "Zubair Electric",
            "offer_price_rs": 1350,
            "counter_price_rs": 1350,
            "distance_km": 1.4,
            "provider_rating": 4.9,
            "status": "pending",
            "version": 2,
            "negotiation_state": "homease_counter_sent",
            "homease_counter_price_rs": 1200,
            "homease_counter_policy_id": "pol-1"
        ])
        XCTAssertEqual(parsedOffer?.effectivePriceRs, 1350)
        XCTAssertEqual(parsedOffer?.negotiationState, "homease_counter_sent")
        XCTAssertEqual(parsedOffer?.homeaseCounterPriceRs, 1200)
        XCTAssertEqual(parsedOffer?.homeaseCounterPolicyId, "pol-1")

        let cfgDefault = SmartBookingPolicyConfig(enabled: true, maxPriceRs: 1200)
        XCTAssertFalse(cfgDefault.autoNegotiate)

        let policy = SmartBookingPolicySnapshot(
            id: "pol-1",
            jobId: "job-p11-1",
            status: "active",
            maxPriceRs: 1200,
            minRating: 4.5,
            strategy: "lowest_price",
            autoNegotiate: true,
            negotiationState: "counteroffer_submitted",
            negotiationCount: 1
        )
        let ev = NegotiationEventSnapshot(
            id: "ev-1",
            eventType: "counteroffer_sent",
            actor: "homease_auto",
            providerName: "Zubair Electric",
            amountRs: 1200,
            previousAmountRs: 1350,
            summary: "HomEase countered Rs 1350 offer with Rs 1200"
        )
        let progress = DispatchProgressSnapshot(
            jobId: "job-p11-1",
            jobStatus: "searching",
            latestPolicy: policy,
            negotiationStage: "counteroffer_submitted",
            activeCounteroffersCount: 1,
            negotiationEvents: [ev]
        )
        XCTAssertEqual(progress.negotiationStage, "counteroffer_submitted")
        XCTAssertEqual(progress.activeCounteroffersCount, 1)
        XCTAssertEqual(progress.negotiationEvents.first?.amountRs, 1200)
        XCTAssertTrue(progress.latestPolicy?.autoNegotiate == true)
    }
}
