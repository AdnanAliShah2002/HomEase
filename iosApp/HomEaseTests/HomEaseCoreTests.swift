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
}
