import SwiftUI
import MapKit

struct CustomerRequestFlowView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var selectedCategoryId: String = "plumbing"
    @State private var serviceTitle: String = ""
    @State private var descriptionText: String = ""
    @State private var assetName: String = ""
    @State private var cityArea: String = "Lahore - Gulberg"
    @State private var fullAddress: String = ""
    @State private var pickedLat: Double?
    @State private var pickedLng: Double?

    @State private var bookingType: BookingType = .customQuote
    @State private var dispatchMode: DispatchMode = .compareOffers
    @State private var smartBookingEnabled: Bool = false
    @State private var smartAutoNegotiate: Bool = false
    @State private var smartMinRating: Double? = 4.5
    @State private var smartWaitMinutes: Int = 30
    @State private var smartStrategy: OfferSortStrategy = .bestOverall
    @State private var urgency: String = "standard"
    @State private var timeWindow: String = "asap"
    @State private var selectedDateIso: String?
    @State private var scheduleFlexibility: String = "same_day"
    @State private var budgetText: String = "1500"

    @State private var usePriorContext: Bool = true
    @State private var isShowingLocationPicker: Bool = false
    @State private var localValidationError: String?

    var body: some View {
        NavigationStack {
            Group {
                if let live = viewModel.activeLiveRequest {
                    if live.status == .searching {
                        matchingOffersView(live)
                    } else {
                        confirmedJobView(live)
                    }
                } else {
                    visitPlanEditorView
                }
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) {
                        if viewModel.activeLiveRequest?.status != .searching {
                            viewModel.activeLiveRequest = nil
                            viewModel.stopWatchingOffers()
                        }
                        dismiss()
                    }
                    .foregroundStyle(HomEaseColors.pine)
                }
            }
            .sheet(isPresented: $isShowingLocationPicker) {
                LocationPickerSheet(
                    language: viewModel.language,
                    initialAddress: fullAddress,
                    initialArea: cityArea,
                    initialLat: pickedLat,
                    initialLng: pickedLng
                ) { area, address, lat, lng in
                    self.cityArea = area
                    self.fullAddress = address
                    self.pickedLat = lat
                    self.pickedLng = lng
                    viewModel.addSavedAddress(address)
                }
            }
        }
        .onAppear(perform: hydrateInitialPlan)
    }

    private var currentCategory: ServiceCategoryItem {
        ServiceCatalog.findCategory(selectedCategoryId) ?? ServiceCatalog.categories[0]
    }

    private var relatedPrior: RelatedPriorService? {
        HomeMemoryEngine.findRelatedPriorService(
            history: viewModel.customerRequests,
            categoryId: selectedCategoryId,
            assetName: assetName,
            description: descriptionText
        )
    }

    private var visitPlanEditorView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Text(Strings.copy(en: "Here’s the plan.", ur: "آپ کا سروس منصوبہ", viewModel.language))
                    .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)

                if let safety = viewModel.draftAiResult?.safetyNotice {
                    ConciergeCard(background: HomEaseColors.cedarAmberContainer, borderColor: HomEaseColors.cedarAmber.opacity(0.4)) {
                        HStack(alignment: .top, spacing: 10) {
                            Image(systemName: "exclamationmark.triangle.fill")
                                .foregroundStyle(HomEaseColors.cedarAmber)
                            Text(safety)
                                .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                        }
                    }
                }

                // Vertical selector
                VStack(alignment: .leading, spacing: 8) {
                    Text(Strings.copy(en: "Service discipline", ur: "سروس کا شعبہ", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(ServiceCatalog.categories) { cat in
                                let sel = cat.id == selectedCategoryId
                                Button {
                                    if selectedCategoryId != cat.id {
                                        assetName = ""
                                        usePriorContext = false
                                    }
                                    selectedCategoryId = cat.id
                                    bookingType = cat.defaultBookingType
                                    dispatchMode = cat.defaultBookingType == .instant ? .fastestAvailable : .compareOffers
                                    smartBookingEnabled = false
                                    let isPreviousDefaultTitle = ServiceCatalog.allCategories.contains {
                                        serviceTitle == $0.popularServices.first || serviceTitle == $0.localizedName(.english)
                                    }
                                    if serviceTitle.isEmpty || isPreviousDefaultTitle {
                                        serviceTitle = cat.popularServices.first ?? cat.localizedName(.english)
                                    }
                                    if cat.defaultBookingType == .diagnostic {
                                        budgetText = "\(max(cat.defaultDiagnosticFeeRs, 300))"
                                    } else if (Int(budgetText.filter(\.isNumber)) ?? 0) < cat.priceMin {
                                        budgetText = "\(max(cat.priceMin, 500))"
                                    }
                                } label: {
                                    HStack(spacing: 6) {
                                        CategoryVectorEmblem(
                                            categoryId: cat.id,
                                            size: 20,
                                            primaryStroke: sel ? .white : Color(hex: 0x173C31),
                                            accentStroke: sel ? HomEaseColors.peach : Color(hex: 0xBE5229)
                                        )
                                        Text(cat.localizedName(viewModel.language))
                                            .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                                    }
                                    .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 9)
                                    .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                                    .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                                    .clipShape(Capsule())
                                }
                            }
                        }
                    }
                }

                // Summary & Problem
                ConciergeCard {
                    VStack(alignment: .leading, spacing: 12) {
                        Text(Strings.copy(en: "Issue & equipment", ur: "مسئلہ اور آلہ", viewModel.language))
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)

                        TextField(Strings.copy(en: "Short service title", ur: "مختصر عنوان", viewModel.language), text: $serviceTitle)
                            .font(HomEaseFont.ui(15, weight: .bold, language: viewModel.language))
                            .padding(11)
                            .background(HomEaseColors.paper)
                            .clipShape(RoundedRectangle(cornerRadius: 10))

                        TextField(Strings.copy(en: "Describe the issue...", ur: "مسئلے کی تفصیل لکھیں...", viewModel.language), text: $descriptionText, axis: .vertical)
                            .lineLimit(2...5)
                            .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                            .padding(11)
                            .background(HomEaseColors.paper)
                            .clipShape(RoundedRectangle(cornerRadius: 10))

                        TextField(Strings.copy(en: "Household asset (optional, e.g. Bedroom AC)", ur: "گھریلو آلہ (اختیاری)", viewModel.language), text: $assetName)
                            .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                            .padding(11)
                            .background(HomEaseColors.paper)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }

                // Home Memory context with explicit consent toggle
                if let prior = relatedPrior {
                    ConciergeCard(background: HomEaseColors.pineSoft.opacity(0.45), borderColor: HomEaseColors.pine.opacity(0.25)) {
                        Toggle(isOn: $usePriorContext) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(Strings.copy(en: "Include prior service context", ur: "پچھلا سروس ریکارڈ شامل کریں", viewModel.language))
                                    .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.pine)
                                Text(prior.factualSummary)
                                    .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                        }
                        .tint(HomEaseColors.pine)
                    }
                }

                // Schedule & Urgency
                ConciergeCard {
                    VStack(alignment: .leading, spacing: 12) {
                        Text(Strings.copy(en: "Schedule & urgency", ur: "وقت اور اہمیت", viewModel.language))
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)

                        HStack(spacing: 8) {
                            datePresetChip(offsetDays: 0, title: Strings.copy(en: "Today", ur: "آج", viewModel.language))
                            datePresetChip(offsetDays: 1, title: Strings.copy(en: "Tomorrow", ur: "کل", viewModel.language))
                            datePresetChip(offsetDays: 2, title: Strings.copy(en: "+2 Days", ur: "پرسوں", viewModel.language))
                        }

                        HStack(spacing: 8) {
                            urgencyChip("urgent", Strings.copy(en: "Urgent", ur: "فوری", viewModel.language))
                            urgencyChip("standard", Strings.copy(en: "Standard", ur: "معمول", viewModel.language))
                            urgencyChip("flexible", Strings.copy(en: "Flexible", ur: "لچکدار", viewModel.language))
                        }

                        HStack(spacing: 8) {
                            windowChip("asap", Strings.copy(en: "ASAP", ur: "جلد از جلد", viewModel.language))
                            windowChip("morning", Strings.copy(en: "Morning", ur: "صبح", viewModel.language))
                            windowChip("afternoon", Strings.copy(en: "Afternoon", ur: "دوپہر", viewModel.language))
                            windowChip("evening", Strings.copy(en: "Evening", ur: "شام", viewModel.language))
                        }

                        Text("\(Strings.copy(en: "Selected:", ur: "منتخب وقت:", viewModel.language)) \(computedScheduleLabel)")
                            .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                }

                // Location Picker
                Button {
                    isShowingLocationPicker = true
                } label: {
                    ConciergeCard {
                        HStack(spacing: 12) {
                            Image(systemName: "mappin.circle.fill")
                                .font(.system(size: 24))
                                .foregroundStyle(HomEaseColors.peachText)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(cityArea)
                                    .font(HomEaseFont.ui(14.5, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                Text(fullAddress.isEmpty ? Strings.copy(en: "Tap to confirm pin & street address", ur: "پتہ اور لوکیشن منتخب کریں", viewModel.language) : fullAddress)
                                    .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.quiet)
                                    .lineLimit(2)
                            }
                            Spacer()
                            Image(systemName: "chevron.forward")
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                    }
                }
                .accessibilityIdentifier("visit_plan_location_btn")

                // Booking Model, Budget & Dispatch Mode
                ConciergeCard {
                    VStack(alignment: .leading, spacing: 14) {
                        Text(Strings.copy(en: "Pricing & dispatch", ur: "قیمت اور ترسیل", viewModel.language))
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)

                        HStack(spacing: 8) {
                            ForEach(BookingType.allCases) { type in
                                let sel = bookingType == type
                                Button {
                                    bookingType = type
                                    if type == .instant {
                                        dispatchMode = .fastestAvailable
                                    } else if type == .customQuote {
                                        dispatchMode = .compareOffers
                                    } else if type == .diagnostic {
                                        dispatchMode = .compareOffers
                                        budgetText = "\(max(currentCategory.defaultDiagnosticFeeRs, 300))"
                                    }
                                } label: {
                                    Text(type.title(language: viewModel.language))
                                        .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                                        .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 8)
                                        .background(sel ? HomEaseColors.pine : HomEaseColors.paper)
                                        .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                                        .clipShape(Capsule())
                                }
                            }
                        }

                        Text(bookingType.description(language: viewModel.language))
                            .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)

                        if bookingType == .diagnostic {
                            HStack {
                                Text(Strings.copy(en: "Standard Diagnostic Visit Fee", ur: "معیاری معائنہ فیس", viewModel.language))
                                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                                Spacer()
                                Text("Rs \(max(currentCategory.defaultDiagnosticFeeRs, 300))")
                                    .font(HomEaseFont.ui(16, weight: .extrabold))
                                    .foregroundStyle(HomEaseColors.pine)
                            }
                            .padding(10)
                            .background(HomEaseColors.paper)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                        } else {
                            HStack {
                                Text(Strings.copy(en: "Your Budget (PKR)", ur: "آپ کا بجٹ (روپے)", viewModel.language))
                                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                                Spacer()
                                TextField("1500", text: $budgetText)
                                    .keyboardType(.numberPad)
                                    .font(HomEaseFont.ui(16, weight: .bold))
                                    .multilineTextAlignment(.trailing)
                                    .frame(width: 110)
                                    .padding(10)
                                    .background(HomEaseColors.paper)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }

                            HStack(spacing: 8) {
                                ForEach([200, 500, 1000], id: \.self) { step in
                                    Button {
                                        let current = Int(budgetText.filter(\.isNumber)) ?? 500
                                        budgetText = "\(current + step)"
                                    } label: {
                                        Text("+Rs \(step)")
                                            .font(HomEaseFont.ui(12, weight: .bold))
                                            .foregroundStyle(HomEaseColors.pine)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(HomEaseColors.pineSoft)
                                            .clipShape(Capsule())
                                    }
                                }
                                Spacer()
                            }
                        }

                        Divider()

                        VStack(alignment: .leading, spacing: 8) {
                            ForEach(DispatchMode.allCases) { mode in
                                let sel = dispatchMode == mode && !smartBookingEnabled
                                Button {
                                    dispatchMode = mode
                                    smartBookingEnabled = false
                                } label: {
                                    HStack(alignment: .top, spacing: 10) {
                                        Image(systemName: sel ? "checkmark.circle.fill" : "circle")
                                            .foregroundStyle(sel ? HomEaseColors.pine : HomEaseColors.stone)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(mode.title(language: viewModel.language))
                                                .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                                .foregroundStyle(HomEaseColors.ink)
                                            Text(mode.subtitle(language: viewModel.language))
                                                .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                                .foregroundStyle(HomEaseColors.quiet)
                                                .multilineTextAlignment(.leading)
                                        }
                                        Spacer()
                                    }
                                    .padding(10)
                                    .background(sel ? HomEaseColors.pineSoft.opacity(0.4) : HomEaseColors.paper)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                                }
                            }

                            VStack(alignment: .leading, spacing: 8) {
                                Button {
                                    smartBookingEnabled.toggle()
                                    if smartBookingEnabled { dispatchMode = .compareOffers }
                                } label: {
                                    HStack(alignment: .top, spacing: 10) {
                                        Image(systemName: smartBookingEnabled ? "sparkles" : "circle")
                                            .foregroundStyle(smartBookingEnabled ? HomEaseColors.pine : HomEaseColors.stone)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(Strings.copy(en: "Smart Booking · Auto-book matching pro", ur: "سمارٹ آٹو بکنگ", viewModel.language))
                                                .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                                .foregroundStyle(HomEaseColors.pine)
                                            Text(Strings.copy(en: "Books automatically within your max budget & constraints. Stop anytime.", ur: "مقرر کردہ حد میں خودکار بکنگ۔ کسی بھی وقت روکیں۔", viewModel.language))
                                                .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                                .foregroundStyle(HomEaseColors.quiet)
                                                .multilineTextAlignment(.leading)
                                        }
                                        Spacer()
                                    }
                                }
                                if smartBookingEnabled {
                                    HStack(spacing: 6) {
                                        ForEach([4.0, 4.5], id: \.self) { rVal in
                                            let rSel = smartMinRating == rVal
                                            Button(String(format: "%.1f★+", rVal)) { smartMinRating = rSel ? nil : rVal }
                                                .font(HomEaseFont.ui(11.5, weight: .bold))
                                                .foregroundStyle(rSel ? .white : HomEaseColors.ink)
                                                .padding(.horizontal, 10).padding(.vertical, 6)
                                                .background(rSel ? HomEaseColors.pine : HomEaseColors.card)
                                                .clipShape(Capsule())
                                        }
                                        ForEach([15, 30, 60], id: \.self) { mins in
                                            let mSel = smartWaitMinutes == mins
                                            Button("\(mins)m") { smartWaitMinutes = mins }
                                                .font(HomEaseFont.ui(11.5, weight: .bold))
                                                .foregroundStyle(mSel ? .white : HomEaseColors.ink)
                                                .padding(.horizontal, 10).padding(.vertical, 6)
                                                .background(mSel ? HomEaseColors.pine : HomEaseColors.card)
                                                .clipShape(Capsule())
                                        }
                                    }
                                    Button {
                                        smartAutoNegotiate.toggle()
                                    } label: {
                                        HStack(spacing: 6) {
                                            Image(systemName: smartAutoNegotiate ? "checkmark.circle.fill" : "circle")
                                                .font(.system(size: 13))
                                            Text(Strings.copy(en: "Auto-negotiate counteroffers up to ceiling", ur: "مقررہ حد تک خودکار کاؤنٹر آفر", viewModel.language))
                                                .font(HomEaseFont.ui(11.5, weight: .bold, language: viewModel.language))
                                        }
                                        .foregroundStyle(smartAutoNegotiate ? .white : HomEaseColors.pine)
                                        .padding(.horizontal, 10).padding(.vertical, 6)
                                        .background(smartAutoNegotiate ? HomEaseColors.pine : HomEaseColors.card)
                                        .clipShape(Capsule())
                                    }
                                }
                            }
                            .padding(10)
                            .background(smartBookingEnabled ? HomEaseColors.pineSoft.opacity(0.45) : HomEaseColors.paper)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }
                }

                if let err = localValidationError ?? viewModel.requestSubmissionError {
                    Text(err)
                        .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                }

                PrimaryCTAButton(
                    title: (viewModel.isGuestMode || !viewModel.isAuthenticated)
                        ? Strings.copy(en: "Sign in via WhatsApp to Confirm", ur: "تصدیق کے لیے واٹس ایپ لاگ ان کریں", viewModel.language)
                        : Strings.copy(en: "Confirm & Find Specialist", ur: "تصدیق کریں اور ماہر تلاش کریں", viewModel.language),
                    language: viewModel.language,
                    isLoading: viewModel.isSubmittingRequest
                ) {
                    if viewModel.isGuestMode || !viewModel.isAuthenticated {
                        dismiss()
                        viewModel.promptSignIn {
                            viewModel.isShowingRequestFlow = true
                        }
                    } else {
                        submitRequest()
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
        }
        .scrollDismissesKeyboard(.interactively)
        .navigationTitle(Strings.copy(en: "Visit Plan", ur: "سروس منصوبہ", viewModel.language))
    }

    private func matchingOffersView(_ job: ServiceRequest) -> some View {
        let ranked = OfferRanker.rankOffers(
            viewModel.incomingOffers,
            customerBudgetRs: job.budgetRs,
            strategy: viewModel.offerSortStrategy,
            bookingType: job.bookingType.rawValue,
            serverOverrides: viewModel.serverRankedOffers
        )
        return ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.copy(en: "I’ll take it from here.", ur: "ہم قریبی ماہر تلاش کر رہے ہیں", viewModel.language))
                        .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Text(job.dispatchMode == .fastestAvailable
                         ? Strings.copy(en: "Fastest available mode: the first eligible specialist nearby claims your booking.", ur: "پہلا دستیاب تصدیق شدہ ماہر آپ کا کام فوری قبول کرے گا۔", viewModel.language)
                         : Strings.copy(en: "Broadcasting to eligible verified specialists nearby. Offers appear automatically.", ur: "قریبی ماہرین کو اطلاع دی جا رہی ہے۔ آفرز خودکار ظاہر ہوں گی۔", viewModel.language))
                        .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                }

                ConciergeCard(background: HomEaseColors.tint) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text(job.serviceTitle)
                                .font(HomEaseFont.ui(15, weight: .bold, language: viewModel.language))
                            Spacer()
                            Text("Rs \(job.budgetRs)")
                                .font(HomEaseFont.ui(15, weight: .extrabold))
                                .foregroundStyle(HomEaseColors.pine)
                        }
                        Text("\(job.cityArea) · \(job.preferredSchedule)")
                            .font(HomEaseFont.ui(12.5, weight: .medium))
                            .foregroundStyle(HomEaseColors.quiet)
                        if let progress = viewModel.dispatchProgress {
                            Text("Dispatch stage \(progress.currentStage) (\(Int(progress.stageRadiusKm)) km radius) · \(progress.eligibleOnlineCount) eligible online")
                                .font(HomEaseFont.ui(11.5, weight: .semibold))
                                .foregroundStyle(HomEaseColors.pine)
                        }
                    }
                }

                if let policy = viewModel.activeSmartBookingPolicy, policy.jobId == job.id {
                    let isActive = policy.status.lowercased() == "active"
                    let negStage = viewModel.dispatchProgress?.negotiationStage ?? "searching"
                    let stageHeading: String = {
                        switch negStage {
                        case "counteroffer_submitted":
                            return Strings.copy(en: "Counteroffer submitted", ur: "کاؤنٹر آفر بھیج دی گئی", viewModel.language)
                        case "negotiating":
                            return Strings.copy(en: "HomEase is negotiating an offer", ur: "ہوم ایز پیشکش پر بات چیت کر رہا ہے", viewModel.language)
                        case "secured_within_budget":
                            return Strings.copy(en: "Technician secured within budget", ur: "بجٹ کے اندر ماہر مقرر ہو گیا", viewModel.language)
                        case "booking_confirmed_tracking":
                            return Strings.copy(en: "Booking confirmed and live tracking available", ur: "بکنگ کنفرم اور لائیو ٹریکنگ دستیاب", viewModel.language)
                        default:
                            return isActive
                                ? Strings.copy(en: "Searching for suitable technicians", ur: "مناسب ماہرین کی تلاش جاری ہے", viewModel.language)
                                : "Smart Booking: \(policy.status.capitalized)"
                        }
                    }()
                    ConciergeCard(background: isActive ? HomEaseColors.pineSoft.opacity(0.55) : HomEaseColors.card, borderColor: isActive ? HomEaseColors.pine : HomEaseColors.hairline) {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(stageHeading)
                                        .font(HomEaseFont.ui(13.5, weight: .bold))
                                        .foregroundStyle(HomEaseColors.pine)
                                    let minTxt = policy.minRating.map { String(format: " · ≥ %.1f★", $0) } ?? ""
                                    let negTxt = policy.autoNegotiate ? " · Auto-negotiate ON" : ""
                                    Text("Max Rs \(policy.maxPriceRs)\(minTxt) · \(policy.strategy.replacingOccurrences(of: "_", with: " "))\(negTxt)")
                                        .font(HomEaseFont.ui(12, weight: .medium))
                                        .foregroundStyle(HomEaseColors.quiet)
                                    if let reason = policy.statusReason, !reason.isEmpty {
                                        Text(reason)
                                            .font(HomEaseFont.ui(11.5, weight: .medium))
                                            .foregroundStyle(HomEaseColors.ink)
                                    }
                                }
                                Spacer()
                                if isActive {
                                    Button(Strings.copy(en: "Stop", ur: "روکیں", viewModel.language)) {
                                        viewModel.stopSmartBooking(jobId: policy.jobId, policyId: policy.id)
                                    }
                                    .font(HomEaseFont.ui(12, weight: .bold))
                                    .foregroundStyle(HomEaseColors.madderClay)
                                    .padding(.horizontal, 10).padding(.vertical, 6)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(HomEaseColors.madderClay, lineWidth: 1))
                                }
                            }
                            if let events = viewModel.dispatchProgress?.negotiationEvents, !events.isEmpty {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(Strings.copy(en: "NEGOTIATION HISTORY", ur: "مذاکرات کی سرگزشت", viewModel.language))
                                        .font(HomEaseFont.ui(10.5, weight: .bold))
                                        .foregroundStyle(HomEaseColors.quiet)
                                    ForEach(events.suffix(6)) { ev in
                                        HStack(alignment: .top, spacing: 6) {
                                            Circle()
                                                .fill(ev.eventType == "counteroffer_sent" || ev.eventType == "assigned_within_budget" ? HomEaseColors.pine : HomEaseColors.quiet)
                                                .frame(width: 5, height: 5)
                                                .padding(.top, 5)
                                            Text(ev.summary)
                                                .font(HomEaseFont.ui(11.5, weight: .medium))
                                                .foregroundStyle(HomEaseColors.ink)
                                        }
                                    }
                                }
                                .padding(10)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(HomEaseColors.card)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                        }
                    }
                } else if job.dispatchMode != .fastestAvailable {
                    ConciergeCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(Strings.copy(en: "Enable Smart Booking?", ur: "سمارٹ بکنگ فعال کریں؟", viewModel.language))
                                    .font(HomEaseFont.ui(13, weight: .bold))
                                Text("Auto-confirm & counteroffer ≤ Rs \(job.budgetRs)")
                                    .font(HomEaseFont.ui(11.5, weight: .medium))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                            Spacer()
                            Button(Strings.copy(en: "Activate", ur: "فعال کریں", viewModel.language)) {
                                viewModel.enableSmartBookingOnActiveJob(
                                    SmartBookingPolicyConfig(enabled: true, maxPriceRs: max(job.budgetRs, 200), minRating: 4.5, strategy: viewModel.offerSortStrategy.rawValue, maxWaitMinutes: 30, autoNegotiate: true)
                                )
                            }
                            .font(HomEaseFont.ui(12.5, weight: .bold))
                            .foregroundStyle(HomEaseColors.pine)
                        }
                    }
                }

                if ranked.isEmpty {
                    if viewModel.dispatchedEligibleProviders == 0 {
                        ConciergeCard(background: HomEaseColors.cedarAmberContainer, borderColor: HomEaseColors.cedarAmber.opacity(0.35)) {
                            VStack(alignment: .leading, spacing: 6) {
                                Text(Strings.copy(en: "No specialists currently online nearby", ur: "فی الحال قریب کوئی ماہر آن لائن نہیں ہے", viewModel.language))
                                    .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                Text(Strings.copy(en: "Your request remains open so eligible technicians coming online can still respond, or you can cancel and adjust your timing.", ur: "آپ کی درخواست کھلی ہے، کوئی ماہر آن لائن ہوتے ہی جواب دے سکے گا یا آپ وقت تبدیل کر سکتے ہیں۔", viewModel.language))
                                    .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                        }
                    } else {
                        ConciergeCard {
                            HStack(spacing: 12) {
                                ProgressView().tint(HomEaseColors.pine)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(Strings.copy(en: "Waiting for specialist responses…", ur: "ماہرین کے جواب کا انتظار…", viewModel.language))
                                        .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                    Text(
                                        viewModel.dispatchedEligibleProviders.map { count in
                                            Strings.copy(en: "Notified \(count) nearby verified specialist\(count == 1 ? "" : "s"). Checking live every few seconds.", ur: "\(count) قریبی ماہرین کو اطلاع بھیجی گئی ہے۔", viewModel.language)
                                        } ?? Strings.copy(en: "Checking live every few seconds.", ur: "ہر چند سیکنڈ بعد اپڈیٹ ہو رہا ہے۔", viewModel.language)
                                    )
                                    .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.quiet)
                                }
                            }
                        }
                    }
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(OfferSortStrategy.allCases) { strat in
                                let sel = viewModel.offerSortStrategy == strat
                                Button(strat.title(language: viewModel.language)) {
                                    viewModel.setOfferSortStrategy(strat)
                                }
                                .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                                .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                .padding(.horizontal, 10).padding(.vertical, 6)
                                .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                                .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                                .clipShape(Capsule())
                            }
                        }
                    }
                    ForEach(ranked) { item in
                        offerCard(item, jobId: job.id)
                    }
                }

                SecondaryPillButton(
                    title: Strings.copy(en: "Cancel Request", ur: "درخواست منسوخ کریں", viewModel.language),
                    language: viewModel.language,
                    tint: HomEaseColors.madderClay
                ) {
                    Task {
                        _ = await viewModel.cancelJob(job, by: .customer, reason: "Cancelled before assignment")
                        dismiss()
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
        }
        .scrollDismissesKeyboard(.interactively)
        .navigationTitle(Strings.copy(en: "Visit Plan", ur: "سروس منصوبہ", viewModel.language))
    }

    private func offerCard(_ ranked: RankedOffer, jobId: String) -> some View {
        let offer = ranked.offer
        return ConciergeCard(
            background: HomEaseColors.card,
            borderColor: ranked.isRecommended ? HomEaseColors.pine : HomEaseColors.hairline
        ) {
            VStack(alignment: .leading, spacing: 12) {
                if let reason = ranked.recommendationReason {
                    Text(reason)
                        .font(HomEaseFont.ui(11.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(HomEaseColors.pineSoft)
                        .clipShape(Capsule())
                }

                HStack(spacing: 12) {
                    InitialsAvatar(name: offer.providerName, size: 42)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(offer.providerName)
                            .font(HomEaseFont.ui(15.5, weight: .bold))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(String(format: "%.1f★%@ · %.1f km", offer.providerRating, ranked.ratingCount > 0 ? " (\(ranked.ratingCount))" : "", offer.distanceKm))
                            .font(HomEaseFont.ui(12.5, weight: .medium))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                    Spacer()
                    Text("Rs \(offer.effectivePriceRs)")
                        .font(HomEaseFont.display(18, weight: .extrabold))
                        .foregroundStyle(HomEaseColors.pine)
                }

                if !ranked.tags.isEmpty {
                    HStack(spacing: 6) {
                        ForEach(ranked.tags, id: \.self) { tag in
                            Text(tag)
                                .font(HomEaseFont.ui(11, weight: .semibold))
                                .foregroundStyle(HomEaseColors.ink)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(HomEaseColors.tint)
                                .clipShape(Capsule())
                        }
                    }
                }

                if let note = offer.offerNote, !note.isEmpty {
                    Text(note)
                        .font(HomEaseFont.ui(13, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                }

                HStack(spacing: 10) {
                    PrimaryCTAButton(
                        title: Strings.copy(en: "Accept Offer", ur: "آفر قبول کریں", viewModel.language),
                        language: viewModel.language
                    ) {
                        Task {
                            let res = await viewModel.acceptOffer(offer, on: jobId)
                            if case .failure(let err) = res {
                                localValidationError = err.localizedDescription
                            }
                        }
                    }

                    Button {
                        Task { await viewModel.rejectOffer(offer, on: jobId) }
                    } label: {
                        Text(Strings.get("reject_btn", viewModel.language))
                            .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.madderClay)
                            .padding(.horizontal, 16)
                            .frame(height: 52)
                            .background(HomEaseColors.madderClayContainer)
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                }
            }
        }
    }

    private func confirmedJobView(_ job: ServiceRequest) -> some View {
        VStack(alignment: .leading, spacing: 20) {
            Spacer()
            Image(systemName: "checkmark.seal.fill")
                .font(.system(size: 54))
                .foregroundStyle(HomEaseColors.mossJade)

            Text(Strings.copy(en: "Specialist Confirmed!", ur: "ماہر کی تصدیق ہو گئی!", viewModel.language))
                .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.ink)

            ConciergeCard {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        InitialsAvatar(name: job.selectedProviderName ?? "Specialist", size: 46)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(job.selectedProviderName ?? "Assigned Specialist")
                                .font(HomEaseFont.ui(16, weight: .bold))
                            Text(job.selectedProviderPhone ?? "")
                                .font(HomEaseFont.ui(13.5, weight: .medium))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        Spacer()
                        Text("Rs \(job.agreedPriceRs > 0 ? job.agreedPriceRs : job.budgetRs)")
                            .font(HomEaseFont.ui(16, weight: .extrabold))
                            .foregroundStyle(HomEaseColors.pine)
                    }
                    Divider()
                    ServiceLifecycleTimeline(
                        status: job.status,
                        bookingType: job.bookingType,
                        quotedRepairPriceRs: job.quotedRepairPriceRs,
                        quoteApprovedAt: job.quoteApprovedAt,
                        language: viewModel.language
                    )
                }
            }

            Spacer()

            HStack(spacing: 10) {
                SecondaryPillButton(title: Strings.copy(en: "Chat", ur: "چیٹ", viewModel.language), language: viewModel.language) {
                    dismiss()
                    viewModel.openChat(for: job)
                }
                SecondaryPillButton(title: Strings.copy(en: "Call", ur: "کال", viewModel.language), language: viewModel.language) {
                    dismiss()
                    viewModel.initiateVoiceCall(for: job)
                }
                PrimaryCTAButton(title: Strings.copy(en: "Track", ur: "لائیو ٹریکنگ", viewModel.language), language: viewModel.language) {
                    dismiss()
                    viewModel.customerTab = .activity
                }
            }
        }
        .padding(24)
    }

    private func datePresetChip(offsetDays: Int, title: String) -> some View {
        let iso = Self.karachiDateIso(offsetDays: offsetDays)
        let sel = (selectedDateIso == iso) || (selectedDateIso == nil && offsetDays == 0)
        return Button {
            selectedDateIso = iso
        } label: {
            Text(title)
                .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                .foregroundStyle(sel ? .white : HomEaseColors.ink)
                .padding(.horizontal, 11)
                .padding(.vertical, 7)
                .background(sel ? HomEaseColors.pine : HomEaseColors.paper)
                .clipShape(Capsule())
        }
    }

    private static func karachiDateIso(offsetDays: Int) -> String {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Asia/Karachi") ?? .current
        let target = cal.date(byAdding: .day, value: offsetDays, to: Date()) ?? Date()
        let f = DateFormatter()
        f.calendar = cal
        f.timeZone = cal.timeZone
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: target)
    }

    private func urgencyChip(_ value: String, _ title: String) -> some View {
        let sel = urgency == value
        return Button {
            urgency = value
            scheduleFlexibility = value == "flexible" ? "flexible" : (value == "urgent" ? "immediate" : "same_day")
        } label: {
            Text(title)
                .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                .foregroundStyle(sel ? .white : HomEaseColors.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(sel ? HomEaseColors.pine : HomEaseColors.paper)
                .clipShape(Capsule())
        }
    }

    private func windowChip(_ value: String, _ title: String) -> some View {
        let sel = timeWindow == value
        return Button { timeWindow = value } label: {
            Text(title)
                .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                .foregroundStyle(sel ? HomEaseColors.pine : HomEaseColors.ink)
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(sel ? HomEaseColors.pineSoft : HomEaseColors.paper)
                .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                .clipShape(Capsule())
        }
    }

    private var computedScheduleLabel: String {
        CategoryDetectionService.formatKarachiDateLabel(selectedDateIso, timeWindow: timeWindow)
            ?? (timeWindow == "asap" ? "Today, ASAP" : timeWindow.capitalized)
    }

    private func hydrateInitialPlan() {
        let ai = viewModel.draftAiResult
        selectedCategoryId = viewModel.draftCategoryId ?? ai?.categoryId ?? "plumbing"
        let cat = ServiceCatalog.findCategory(selectedCategoryId) ?? ServiceCatalog.categories[0]
        serviceTitle = ai?.specificProblem ?? cat.popularServices.first ?? cat.localizedName(.english)
        descriptionText = viewModel.draftProblemText.isEmpty ? (ai?.serviceNote ?? "") : viewModel.draftProblemText
        assetName = viewModel.draftAssetName.isEmpty ? (ai?.assetName ?? "") : viewModel.draftAssetName
        bookingType = BookingType(wireValue: ai?.bookingType)
        if ai?.bookingType == nil { bookingType = cat.defaultBookingType }
        urgency = ai?.aiUrgency ?? "standard"
        timeWindow = ai?.preferredTimeWindow ?? "asap"
        selectedDateIso = ai?.requestedDateIso
        scheduleFlexibility = ai?.scheduleFlexibility ?? (urgency == "flexible" ? "flexible" : "same_day")
        if let budget = ai?.explicitBudgetRs {
            budgetText = "\(budget)"
        } else {
            budgetText = "\(max(cat.priceMin, 500))"
        }
        if let user = viewModel.currentUser {
            cityArea = user.cityArea.isEmpty ? "Lahore - Gulberg" : user.cityArea
            fullAddress = user.homeAddress
            pickedLat = user.lat
            pickedLng = user.lng
        }
    }

    private func submitRequest() {
        localValidationError = nil
        let cleanTitle = serviceTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanDesc = descriptionText.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAddr = fullAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        let budget = Int(budgetText.filter(\.isNumber)) ?? 0

        guard !cleanTitle.isEmpty else {
            localValidationError = Strings.copy(en: "Please enter a brief service title.", ur: "براہ کرم سروس کا عنوان لکھیں۔", viewModel.language)
            return
        }
        guard !cleanAddr.isEmpty else {
            localValidationError = Strings.copy(en: "Please choose your street address or map pin.", ur: "براہ کرم گھر کا پتہ یا نقشہ پن منتخب کریں۔", viewModel.language)
            return
        }
        guard budget >= 200 else {
            localValidationError = Strings.copy(en: "Minimum budget is Rs 200.", ur: "کم از کم بجٹ 200 روپے ہے۔", viewModel.language)
            return
        }

        let prior = usePriorContext ? relatedPrior : nil

        let policyCfg: SmartBookingPolicyConfig? = smartBookingEnabled ? SmartBookingPolicyConfig(
            enabled: true,
            maxPriceRs: max(budget, 200),
            minRating: smartMinRating,
            strategy: smartStrategy.rawValue,
            maxWaitMinutes: smartWaitMinutes,
            autoNegotiate: smartAutoNegotiate
        ) : nil

        Task {
            _ = await viewModel.submitCustomerRequest(
                categoryId: selectedCategoryId,
                serviceTitle: cleanTitle,
                description: cleanDesc.isEmpty ? cleanTitle : cleanDesc,
                cityArea: cityArea,
                fullAddress: cleanAddr,
                budgetRs: budget,
                lat: pickedLat,
                lng: pickedLng,
                bookingType: bookingType,
                diagnosticFeeRs: bookingType == .diagnostic ? currentCategory.defaultDiagnosticFeeRs : 0,
                urgency: urgency,
                preferredSchedule: computedScheduleLabel,
                assetName: assetName,
                dispatchMode: smartBookingEnabled ? .compareOffers : dispatchMode,
                requestedDateIso: selectedDateIso,
                preferredTimeWindow: timeWindow,
                scheduleFlexibility: scheduleFlexibility,
                isSafetySensitive: viewModel.draftAiResult?.isSafetySensitive ?? false,
                relatedPriorJobId: prior?.priorJobId,
                priorServiceContext: prior?.factualSummary,
                smartPolicy: policyCfg
            )
        }
    }
}

struct LocationPickerSheet: View {
    let language: AppLanguage
    let initialAddress: String
    let initialArea: String
    let initialLat: Double?
    let initialLng: Double?
    let onPicked: (String, String, Double?, Double?) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var searchQuery: String = ""
    @State private var results: [GeoapifyPlace] = []
    @State private var areaText: String = ""
    @State private var addressText: String = ""
    @State private var selectedCoord: CLLocationCoordinate2D
    @State private var cameraPosition: MapCameraPosition
    @State private var isLocatingGPS: Bool = false
    @State private var gpsStatusError: String?

    init(
        language: AppLanguage,
        initialAddress: String,
        initialArea: String,
        initialLat: Double?,
        initialLng: Double?,
        onPicked: @escaping (String, String, Double?, Double?) -> Void
    ) {
        self.language = language
        self.initialAddress = initialAddress
        self.initialArea = initialArea
        self.initialLat = initialLat
        self.initialLng = initialLng
        self.onPicked = onPicked
        let coord = CLLocationCoordinate2D(latitude: initialLat ?? 31.5204, longitude: initialLng ?? 74.3587)
        _areaText = State(initialValue: initialArea)
        _addressText = State(initialValue: initialAddress)
        _selectedCoord = State(initialValue: coord)
        _cameraPosition = State(initialValue: .region(MKCoordinateRegion(center: coord, span: MKCoordinateSpan(latitudeDelta: 0.02, longitudeDelta: 0.02))))
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                TextField(Strings.copy(en: "Search sector, street, landmark...", ur: "محلہ یا پتہ تلاش کریں...", language), text: $searchQuery)
                    .font(HomEaseFont.ui(14, weight: .medium, language: language))
                    .foregroundStyle(HomEaseColors.ink)
                    .padding(12)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .padding(.horizontal, 16)
                    .onChange(of: searchQuery) { _, query in
                        Task {
                            results = await GeoapifyService.searchAutocomplete(
                                query: query,
                                proximityLat: selectedCoord.latitude,
                                proximityLng: selectedCoord.longitude
                            )
                        }
                    }

                if let gpsStatusError {
                    Text(gpsStatusError)
                        .font(HomEaseFont.ui(12, weight: .semibold, language: language))
                        .foregroundStyle(HomEaseColors.madderClay)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16)
                }

                if !results.isEmpty {
                    ScrollView {
                        VStack(spacing: 6) {
                            ForEach(results) { place in
                                Button {
                                    HomEaseHaptics.selection()
                                    selectedCoord = CLLocationCoordinate2D(latitude: place.lat, longitude: place.lng)
                                    cameraPosition = .region(MKCoordinateRegion(center: selectedCoord, span: MKCoordinateSpan(latitudeDelta: 0.01, longitudeDelta: 0.01)))
                                    areaText = place.suburb.isEmpty ? (place.city.isEmpty ? areaText : place.city) : "\(place.city.isEmpty ? "Lahore" : place.city) - \(place.suburb)"
                                    addressText = place.formatted
                                    results = []
                                    searchQuery = ""
                                } label: {
                                    HStack {
                                        Image(systemName: "mappin").foregroundStyle(HomEaseColors.pine)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(place.displayTitle).font(HomEaseFont.ui(13.5, weight: .bold)).foregroundStyle(HomEaseColors.ink)
                                            Text(place.displaySubtitle).font(HomEaseFont.ui(12, weight: .medium)).foregroundStyle(HomEaseColors.quiet)
                                        }
                                        Spacer()
                                    }
                                    .padding(10)
                                    .background(HomEaseColors.card)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                    .frame(maxHeight: 160)
                }

                ZStack {
                    Map(position: $cameraPosition) {
                        Marker("Service Location", coordinate: selectedCoord)
                            .tint(HomEaseColors.pine)
                    }
                    .onMapCameraChange(frequency: .onEnd) { ctx in
                        selectedCoord = ctx.region.center
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .padding(.horizontal, 16)

                    Image(systemName: "mappin.and.ellipse")
                        .font(.system(size: 32, weight: .bold))
                        .foregroundStyle(HomEaseColors.peachText)
                        .offset(y: -14)

                    VStack {
                        Spacer()
                        HStack {
                            Spacer()
                            Button {
                                HomEaseHaptics.impact(.light)
                                Task {
                                    gpsStatusError = nil
                                    isLocatingGPS = true
                                    defer { isLocatingGPS = false }
                                    if LocationManager.shared.isDenied {
                                        gpsStatusError = Strings.copy(
                                            en: "Location permission is turned off. Enable While Using App in Settings or move the map pin.",
                                            ur: "لوکیشن کی اجازت بند ہے۔ سیٹنگز سے فعال کریں یا نقشے پر پن منتقل کریں۔",
                                            language
                                        )
                                        return
                                    }
                                    if let loc = await LocationManager.shared.requestCurrentLocation() {
                                        HomEaseHaptics.notify(.success)
                                        selectedCoord = loc.coordinate
                                        cameraPosition = .region(MKCoordinateRegion(center: loc.coordinate, span: MKCoordinateSpan(latitudeDelta: 0.012, longitudeDelta: 0.012)))
                                        if let rev = await GeoapifyService.reverseGeocode(lat: loc.coordinate.latitude, lng: loc.coordinate.longitude) {
                                            areaText = rev.suburb.isEmpty ? (rev.city.isEmpty ? areaText : rev.city) : "\(rev.city) - \(rev.suburb)"
                                            addressText = rev.formatted
                                        } else {
                                            addressText = String(format: "%.5f, %.5f", loc.coordinate.latitude, loc.coordinate.longitude)
                                        }
                                    } else {
                                        HomEaseHaptics.notify(.warning)
                                        gpsStatusError = Strings.copy(
                                            en: "Could not lock GPS fix right now. Move the pin on the map or try again.",
                                            ur: "جی پی ایس لوکیشن حاصل نہیں ہو سکی۔ نقشے پر پن منتقل کریں یا دوبارہ کوشش کریں۔",
                                            language
                                        )
                                    }
                                }
                            } label: {
                                Group {
                                    if isLocatingGPS {
                                        ProgressView().tint(.white)
                                    } else {
                                        Image(systemName: "location.fill")
                                            .font(.system(size: 16, weight: .bold))
                                    }
                                }
                                .foregroundStyle(.white)
                                .frame(width: 44, height: 44)
                                .conciergeGlass(in: Circle(), tint: HomEaseColors.pine, interactive: true, fallbackColor: HomEaseColors.pine)
                            }
                            .disabled(isLocatingGPS)
                            .accessibilityIdentifier("gps_locate_btn")
                            .padding(.trailing, 26)
                            .padding(.bottom, 12)
                        }
                    }
                }
                .frame(minHeight: 210)

                VStack(spacing: 10) {
                    TextField(Strings.copy(en: "Area / Sector", ur: "علاقہ", language), text: $areaText)
                        .font(HomEaseFont.ui(14, weight: .semibold, language: language))
                        .padding(12)
                        .background(HomEaseColors.card)
                        .clipShape(RoundedRectangle(cornerRadius: 10))

                    TextField(Strings.copy(en: "House / Flat & Street", ur: "مکان اور گلی نمبر", language), text: $addressText)
                        .font(HomEaseFont.ui(14, weight: .medium, language: language))
                        .padding(12)
                        .background(HomEaseColors.card)
                        .clipShape(RoundedRectangle(cornerRadius: 10))

                    PrimaryCTAButton(title: Strings.get("confirm", language), language: language) {
                        onPicked(
                            areaText.isEmpty ? "Lahore" : areaText,
                            addressText.isEmpty ? areaText : addressText,
                            selectedCoord.latitude,
                            selectedCoord.longitude
                        )
                        dismiss()
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 16)
            }
            .padding(.top, 10)
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(Strings.copy(en: "Confirm Service Location", ur: "لوکیشن کی تصدیق", language))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("cancel", language)) { dismiss() }
                }
            }
        }
    }
}
