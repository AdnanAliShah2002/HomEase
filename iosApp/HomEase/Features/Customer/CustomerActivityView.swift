import SwiftUI

struct CustomerActivityView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var showPast: Bool = false
    @State private var quoteReviewJob: ServiceRequest?
    @State private var ratingJob: ServiceRequest?
    @State private var disputeJob: ServiceRequest?
    @State private var cancelTargetJob: ServiceRequest?
    @State private var cancelReason: String = "Plans changed"

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(Strings.get("nav_activity", viewModel.language))
                        .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Spacer()
                }

                if viewModel.isOfflineBannerVisible {
                    OfflineStatusBanner(
                        language: viewModel.language,
                        isRetrying: viewModel.isRetryingConnection
                    ) {
                        Task { await viewModel.retryConnection() }
                    }
                }

                Picker("", selection: $showPast) {
                    Text(Strings.copy(en: "Active", ur: "جاری", viewModel.language)).tag(false)
                    Text(Strings.copy(en: "Past", ur: "سابقہ", viewModel.language)).tag(true)
                }
                .pickerStyle(.segmented)

                let list = viewModel.customerRequests.filter { showPast ? !$0.status.isActiveForCustomer : $0.status.isActiveForCustomer }

                if list.isEmpty {
                    EmptyStateCard(
                        systemImage: showPast ? "clock" : "sparkles",
                        title: showPast
                            ? Strings.copy(en: "No past visits yet", ur: "کوئی سابقہ وزٹ نہیں", viewModel.language)
                            : Strings.copy(en: "No active requests", ur: "کوئی فعال درخواست نہیں", viewModel.language),
                        subtitle: showPast
                            ? Strings.copy(en: "Completed and cancelled bookings will appear here.", ur: "مکمل شدہ بکنگز یہاں نظر آئیں گی۔", viewModel.language)
                            : Strings.copy(en: "Describe a home problem on Home to request a specialist.", ur: "ہوم ٹیب پر جا کر سروس کی درخواست کریں۔", viewModel.language),
                        language: viewModel.language
                    )
                } else {
                    ForEach(list) { job in
                        activityCard(job)
                    }
                }
            }
            .padding(18)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .refreshable { await viewModel.refreshAllData() }
        .sheet(item: $quoteReviewJob) { job in
            RepairQuoteReviewSheet(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(item: $ratingJob) { job in
            RatingAndCompletionSheet(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(item: $disputeJob) { job in
            DisputeReportSheet(viewModel: viewModel, job: job, role: .customer)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .alert(Strings.copy(en: "Cancel booking?", ur: "بکنگ منسوخ کریں؟", viewModel.language), isPresented: Binding(
            get: { cancelTargetJob != nil },
            set: { if !$0 { cancelTargetJob = nil } }
        )) {
            TextField(Strings.copy(en: "Reason", ur: "وجہ", viewModel.language), text: $cancelReason)
            Button(Strings.get("confirm", viewModel.language), role: .destructive) {
                if let job = cancelTargetJob {
                    Task { _ = await viewModel.cancelJob(job, by: .customer, reason: cancelReason) }
                }
                cancelTargetJob = nil
            }
            Button(Strings.get("back", viewModel.language), role: .cancel) { cancelTargetJob = nil }
        }
    }

    private func activityCard(_ job: ServiceRequest) -> some View {
        ConciergeCard {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    CategoryVectorEmblem(categoryId: job.categoryId, size: 28)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(job.serviceTitle)
                            .font(HomEaseFont.ui(15.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text("\(job.cityArea) · \(job.preferredSchedule.isEmpty ? HomeMemoryEngine.formatShortDate(job.createdAt) : job.preferredSchedule)")
                            .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                    Spacer()
                    BookingModelBadge(bookingType: job.bookingType, language: viewModel.language)
                }

                ServiceLifecycleTimeline(
                    status: job.status,
                    bookingType: job.bookingType,
                    quotedRepairPriceRs: job.quotedRepairPriceRs,
                    quoteApprovedAt: job.quoteApprovedAt,
                    language: viewModel.language
                )

                if let provName = job.selectedProviderName {
                    HStack(spacing: 10) {
                        InitialsAvatar(name: provName, size: 34)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(provName)
                                .font(HomEaseFont.ui(13.5, weight: .bold))
                                .foregroundStyle(HomEaseColors.ink)
                            Text("Rs \(job.agreedPriceRs > 0 ? job.agreedPriceRs : job.budgetRs)")
                                .font(HomEaseFont.ui(12.5, weight: .semibold))
                                .foregroundStyle(HomEaseColors.pine)
                        }
                        Spacer()
                    }
                }

                // Contextual Next Action
                if job.status == .searching {
                    PrimaryCTAButton(title: Strings.copy(en: "Review Offers", ur: "آفرز دیکھیں", viewModel.language), language: viewModel.language) {
                        viewModel.activeLiveRequest = job
                        viewModel.startWatchingOffers(for: job.id)
                        viewModel.isShowingRequestFlow = true
                    }
                } else if job.bookingType == .diagnostic, let quoted = job.quotedRepairPriceRs, quoted > 0, job.quoteApprovedAt == nil {
                    PrimaryCTAButton(
                        title: Strings.copy(en: "Review Quote (Rs \(quoted))", ur: "کوٹیشن دیکھیں (Rs \(quoted))", viewModel.language),
                        language: viewModel.language,
                        backgroundColor: HomEaseColors.peachText
                    ) {
                        quoteReviewJob = job
                    }
                } else if job.status == .awaitingCustomerConfirmation {
                    PrimaryCTAButton(
                        title: Strings.copy(en: "Confirm Completion & Rate", ur: "تکمیل کی تصدیق اور ریٹنگ", viewModel.language),
                        language: viewModel.language
                    ) {
                        ratingJob = job
                    }
                }

                if job.status.isInField {
                    HStack(spacing: 8) {
                        if job.status == .onTheWay || job.status == .arrived {
                            Button { viewModel.openTracking(for: job) } label: {
                                Label(Strings.copy(en: "Map", ur: "نقشہ", viewModel.language), systemImage: "map.fill")
                                    .font(HomEaseFont.ui(12.5, weight: .bold))
                                    .foregroundStyle(HomEaseColors.pine)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(HomEaseColors.pineSoft)
                                    .clipShape(Capsule())
                            }
                        }
                        Button { viewModel.openChat(for: job) } label: {
                            Label(Strings.copy(en: "Chat", ur: "چیٹ", viewModel.language), systemImage: "message.fill")
                                .font(HomEaseFont.ui(12.5, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(HomEaseColors.pineSoft)
                                .clipShape(Capsule())
                        }
                        Button { viewModel.initiateVoiceCall(for: job) } label: {
                            Label(Strings.copy(en: "Call", ur: "کال", viewModel.language), systemImage: "phone.fill")
                                .font(HomEaseFont.ui(12.5, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(HomEaseColors.pineSoft)
                                .clipShape(Capsule())
                        }
                        Spacer()
                    }
                }

                HStack {
                    if job.status == .completed && job.ratingGiven == nil {
                        Button(Strings.copy(en: "Rate Visit", ur: "ریٹنگ دیں", viewModel.language)) {
                            ratingJob = job
                        }
                        .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                    }
                    if job.status == .completed || job.status == .awaitingCustomerConfirmation {
                        Button(Strings.get("report_an_issue", viewModel.language)) {
                            disputeJob = job
                        }
                        .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                    }
                    Spacer()
                    if job.status == .searching || job.status == .accepted || job.status == .onTheWay {
                        Button(Strings.get("cancel", viewModel.language)) {
                            cancelTargetJob = job
                        }
                        .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                    }
                }
            }
        }
    }
}

struct RepairQuoteReviewSheet: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let job: ServiceRequest
    @Environment(\.dismiss) private var dismiss

    @State private var isApproving: Bool = false
    @State private var errorMsg: String?

    var body: some View {
        NavigationStack {
            let quoted = job.quotedRepairPriceRs ?? 0
            let diag = job.diagnosticFeeRs
            let total = quoted + diag

            VStack(alignment: .leading, spacing: 20) {
                Text(Strings.copy(en: "Ready to go ahead?", ur: "کیا مرمت شروع کی جائے؟", viewModel.language))
                    .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)

                Text(Strings.copy(en: "Your technician inspected the issue and submitted this repair quote.", ur: "کاریگر نے معائنے کے بعد یہ مرمت کوٹیشن بھیجی ہے۔", viewModel.language))
                    .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)

                ConciergeCard {
                    VStack(spacing: 12) {
                        HStack {
                            Text(Strings.copy(en: "Diagnostic fee", ur: "معائنہ فیس", viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                            Spacer()
                            Text("Rs \(diag)")
                                .font(HomEaseFont.ui(15, weight: .bold))
                        }
                        HStack {
                            Text(Strings.copy(en: "Repair quote", ur: "مرمت کی قیمت", viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                            Spacer()
                            Text("Rs \(quoted)")
                                .font(HomEaseFont.ui(15, weight: .bold))
                        }
                        Divider()
                        HStack {
                            Text(Strings.copy(en: "Total authorized", ur: "کل رقم", viewModel.language))
                                .font(HomEaseFont.ui(16, weight: .bold))
                            Spacer()
                            Text("Rs \(total)")
                                .font(HomEaseFont.display(20, weight: .extrabold))
                                .foregroundStyle(HomEaseColors.pine)
                        }
                    }
                }

                if let errorMsg {
                    Text(errorMsg)
                        .font(HomEaseFont.ui(13, weight: .semibold))
                        .foregroundStyle(HomEaseColors.madderClay)
                }

                Spacer()

                PrimaryCTAButton(
                    title: Strings.copy(en: "Approve Quote & Proceed", ur: "منظور کریں اور کام شروع کروائیں", viewModel.language),
                    language: viewModel.language,
                    isLoading: isApproving
                ) {
                    isApproving = true
                    errorMsg = nil
                    Task {
                        let res = await viewModel.approveDiagnosticQuote(job: job)
                        isApproving = false
                        switch res {
                        case .success: dismiss()
                        case .failure(let err): errorMsg = err.localizedDescription
                        }
                    }
                }

                SecondaryPillButton(title: Strings.copy(en: "Review later", ur: "بعد میں دیکھیں", viewModel.language), language: viewModel.language) {
                    dismiss()
                }
            }
            .padding(24)
            .background(HomEaseColors.paper.ignoresSafeArea())
        }
    }
}

struct RatingAndCompletionSheet: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let job: ServiceRequest
    @Environment(\.dismiss) private var dismiss

    @State private var rating: Int = 5
    @State private var comment: String = ""
    @State private var isSubmitting: Bool = false
    @State private var errorMsg: String?

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 20) {
                Text(Strings.copy(en: "How did it go?", ur: "کام کیسا رہا؟", viewModel.language))
                    .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)

                Text(job.selectedProviderName ?? job.serviceTitle)
                    .font(HomEaseFont.ui(15, weight: .bold))
                    .foregroundStyle(HomEaseColors.pine)

                HStack(spacing: 12) {
                    ForEach(1...5, id: \.self) { star in
                        Button {
                            rating = star
                        } label: {
                            Image(systemName: star <= rating ? "star.fill" : "star")
                                .font(.system(size: 32))
                                .foregroundStyle(star <= rating ? HomEaseColors.peach : HomEaseColors.stone)
                        }
                    }
                }

                TextField(Strings.copy(en: "Write a brief review (optional)", ur: "مختصر رائے لکھیں (اختیاری)", viewModel.language), text: $comment, axis: .vertical)
                    .lineLimit(3...5)
                    .padding(14)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))

                if let errorMsg {
                    Text(errorMsg).font(HomEaseFont.ui(13, weight: .semibold)).foregroundStyle(HomEaseColors.madderClay)
                }

                Spacer()

                PrimaryCTAButton(
                    title: Strings.copy(en: "Submit Rating & Complete", ur: "ریٹنگ جمع کریں اور مکمل کریں", viewModel.language),
                    language: viewModel.language,
                    isLoading: isSubmitting
                ) {
                    isSubmitting = true
                    Task {
                        let res = await viewModel.confirmCustomerCompletionAndRate(job: job, rating: rating, comment: comment)
                        isSubmitting = false
                        switch res {
                        case .success: dismiss()
                        case .failure(let err): errorMsg = err.localizedDescription
                        }
                    }
                }
            }
            .padding(24)
            .background(HomEaseColors.paper.ignoresSafeArea())
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) { dismiss() }
                }
            }
        }
    }
}

struct DisputeReportSheet: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let job: ServiceRequest
    let role: UserRole
    @Environment(\.dismiss) private var dismiss

    @State private var category: String = "Incomplete Work"
    @State private var details: String = ""
    @State private var isSubmitting: Bool = false
    @State private var errorMsg: String?

    private let categories = ["Incomplete Work", "Overcharged / Price Dispute", "Late or Unprofessional", "Damage Caused", "Other Issue"]

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 18) {
                Text(Strings.copy(en: "Report an Issue", ur: "مسئلہ رپورٹ کریں", viewModel.language))
                    .font(HomEaseFont.display(24, weight: .extrabold, language: viewModel.language))

                Picker("Category", selection: $category) {
                    ForEach(categories, id: \.self) { Text($0).tag($0) }
                }
                .pickerStyle(.menu)

                TextField(Strings.copy(en: "Describe what happened...", ur: "تفصیل لکھیں...", viewModel.language), text: $details, axis: .vertical)
                    .lineLimit(4...6)
                    .padding(14)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))

                if let errorMsg {
                    Text(errorMsg).font(HomEaseFont.ui(13, weight: .semibold)).foregroundStyle(HomEaseColors.madderClay)
                }

                Spacer()

                PrimaryCTAButton(
                    title: Strings.copy(en: "Submit Report", ur: "رپورٹ جمع کریں", viewModel.language),
                    language: viewModel.language,
                    isLoading: isSubmitting,
                    isDisabled: details.trimmingCharacters(in: .whitespacesAndNewlines).count < 5
                ) {
                    isSubmitting = true
                    Task {
                        let res = await viewModel.reportDispute(jobId: job.id, role: role, category: category, description: details)
                        isSubmitting = false
                        switch res {
                        case .success: dismiss()
                        case .failure(let err): errorMsg = err.localizedDescription
                        }
                    }
                }
            }
            .padding(24)
            .background(HomEaseColors.paper.ignoresSafeArea())
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("cancel", viewModel.language)) { dismiss() }
                }
            }
        }
    }
}
