import SwiftUI

struct ProviderWorkView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var selectedOpenJob: ServiceRequest?
    @State private var quoteTargetJob: ServiceRequest?
    @State private var quoteAmountText: String = ""
    @State private var cancelTargetJob: ServiceRequest?
    @State private var cancelReason: String = "Schedule conflict"
    @State private var disputeCategory: String = "Issue during visit"
    @State private var disputeDetails: String = ""

    private var isApproved: Bool {
        viewModel.currentUser?.status.isApproved == true
    }

    var body: some View {
        ScrollViewReader { scrollProxy in
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(Strings.copy(en: "TECHNICIAN · WORK", ur: "ورک ڈسپیچ", viewModel.language))
                        .font(HomEaseFont.ui(11, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.peachText)
                        .tracking(0.8)
                    Spacer()
                    Button {
                        Task { await viewModel.refreshProviderWorkspace() }
                    } label: {
                        HStack(spacing: 5) {
                            if viewModel.isRefreshingStatus {
                                ProgressView()
                                    .controlSize(.mini)
                                    .tint(HomEaseColors.pine)
                            } else {
                                Image(systemName: "arrow.clockwise")
                                    .font(.system(size: 11, weight: .bold))
                            }
                            Text(viewModel.isRefreshingStatus
                                 ? Strings.copy(en: "Syncing...", ur: "تازہ ہو رہا ہے", viewModel.language)
                                 : Strings.copy(en: "Refresh", ur: "تازہ کریں", viewModel.language))
                                .font(HomEaseFont.ui(11.5, weight: .bold, language: viewModel.language))
                        }
                        .foregroundStyle(HomEaseColors.pine)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(HomEaseColors.pineSoft)
                        .clipShape(Capsule())
                    }
                    .disabled(viewModel.isRefreshingStatus)
                    .accessibilityIdentifier("provider_refresh_ping_btn")
                }

                if let msg = viewModel.statusCheckMessage, !msg.isEmpty {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundStyle(HomEaseColors.mossJade)
                        Text(msg)
                            .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                        Spacer()
                        Button {
                            viewModel.statusCheckMessage = nil
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                    }
                    .padding(10)
                    .background(HomEaseColors.mossJadeContainer)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                if viewModel.isOfflineBannerVisible {
                    OfflineStatusBanner(
                        language: viewModel.language,
                        isRetrying: viewModel.isRetryingConnection
                    ) {
                        Task { await viewModel.retryConnection() }
                    }
                }

                if let err = viewModel.providerActionError {
                    Text(err)
                        .font(HomEaseFont.ui(13, weight: .semibold))
                        .foregroundStyle(HomEaseColors.madderClay)
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.madderClayContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                if let notice = viewModel.providerActionNotice {
                    HStack {
                        Text(notice)
                            .font(HomEaseFont.ui(13, weight: .semibold))
                            .foregroundStyle(HomEaseColors.mossJade)
                        Spacer()
                        Button(Strings.get("close_btn", viewModel.language)) {
                            viewModel.providerActionNotice = nil
                        }
                        .font(HomEaseFont.ui(12, weight: .bold))
                    }
                    .padding(12)
                    .background(HomEaseColors.mossJadeContainer)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                // Voice-First Provider Copilot Launcher
                ConciergeCard(background: HomEaseColors.pine) {
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(Strings.copy(en: "Provider Copilot · Voice & Text", ur: "پرووائیڈر کوپائلٹ · آواز اور ٹیکسٹ", viewModel.language))
                                .font(HomEaseFont.ui(15, weight: .bold, language: viewModel.language))
                                .foregroundStyle(.white)
                            Text(isApproved
                                 ? Strings.copy(en: "Browse nearby jobs, send bids, or advance status by voice", ur: "بول کر قریبی کام دیکھیں، بولی لگائیں یا اسٹیٹس اپ ڈیٹ کریں", viewModel.language)
                                 : Strings.copy(en: "Get bilingual help on onboarding & review status", ur: "تصدیق اور درخواست کے بارے میں اردو/انگریزی میں پوچھیں", viewModel.language))
                            .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                            .foregroundStyle(.white.opacity(0.84))
                        }
                        Spacer()
                        Button {
                            viewModel.openProviderCopilot(startListeningImmediately: true)
                        } label: {
                            Image(systemName: "mic.fill")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(HomEaseColors.ink)
                                .frame(width: 44, height: 44)
                                .background(HomEaseColors.peach)
                                .clipShape(Circle())
                        }
                        .accessibilityIdentifier("provider_copilot_mic_btn")

                        Button(Strings.copy(en: "Open", ur: "کھولیں", viewModel.language)) {
                            viewModel.openProviderCopilot()
                        }
                        .font(HomEaseFont.ui(12.5, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(.white.opacity(0.5), lineWidth: 1))
                        .accessibilityIdentifier("provider_copilot_open_btn")
                    }
                }

                if !isApproved {
                    verificationGateCard
                } else {
                    onlineToggleCard

                    if !viewModel.availableJobs.isEmpty && viewModel.providerActiveJob == nil {
                        openRequestsSection
                    }

                    if let active = viewModel.providerActiveJob {
                        activeJobWorkspace(active)
                    }

                    operationsSummaryCard

                    if viewModel.availableJobs.isEmpty || viewModel.providerActiveJob != nil {
                        openRequestsSection
                            .id("open_requests_anchor")
                    } else {
                        EmptyView().id("open_requests_anchor")
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        }
        .refreshable {
            await viewModel.refreshProviderWorkspace()
        }
        .scrollDismissesKeyboard(.interactively)
        .background(HomEaseColors.paper.ignoresSafeArea())
        .navigationTitle(Strings.get("nav_work", viewModel.language))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                HomeaseLogoMark(size: 26)
            }
            ToolbarItem(placement: .topBarTrailing) {
                ConciergeGlassContainer(spacing: 8) {
                    HStack(spacing: 8) {
                        Button {
                            HomEaseHaptics.selection()
                            viewModel.toggleLanguage()
                        } label: {
                            Text(viewModel.language == .english ? "اردو" : "EN")
                                .font(HomEaseFont.ui(12, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .conciergeGlass(in: Capsule(), interactive: true)
                        }

                        Button {
                            HomEaseHaptics.selection()
                            viewModel.switchRole(.customer)
                        } label: {
                            Label(Strings.copy(en: "Pro", ur: "پرو", viewModel.language), systemImage: "wrench.and.screwdriver.fill")
                                .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .conciergeGlass(in: Capsule(), tint: HomEaseColors.pine, interactive: true, fallbackColor: HomEaseColors.pine)
                        }
                    }
                }
            }
        }
        .refreshable {
            await viewModel.refreshAllData()
        }
        .sheet(item: $selectedOpenJob) { job in
            ProviderJobRespondSheet(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(item: $quoteTargetJob) { job in
            ProviderDiagnosticQuoteSheet(
                language: viewModel.language,
                job: job,
                initialAmount: quoteAmountText,
                onDismiss: { quoteTargetJob = nil },
                onSubmit: { amount in
                    Task { _ = await viewModel.providerSubmitDiagnosticQuote(job: job, repairPriceRs: amount) }
                    quoteTargetJob = nil
                }
            )
            .presentationDetents([.medium])
            .presentationDragIndicator(.visible)
            .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(item: $cancelTargetJob) { job in
            ProviderCancellationSheet(
                language: viewModel.language,
                job: job,
                onDismiss: { cancelTargetJob = nil },
                onConfirm: { reason in
                    Task { _ = await viewModel.cancelJob(job, by: .provider, reason: reason) }
                    cancelTargetJob = nil
                }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
            .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(item: $viewModel.providerDisputeTarget) { job in
            ProviderDisputeSheet(
                language: viewModel.language,
                job: job,
                onDismiss: { viewModel.providerDisputeTarget = nil },
                onSubmit: { cat, details in
                    Task {
                        let res = await viewModel.reportDispute(jobId: job.id, role: .provider, category: cat, description: details)
                        if case .success = res {
                            viewModel.providerActionNotice = Strings.copy(en: "Issue report submitted to operations.", ur: "شکایت انتظامیہ کو بھیج دی گئی۔", viewModel.language)
                        }
                    }
                    viewModel.providerDisputeTarget = nil
                }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
            .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
    }

    private var verificationGateCard: some View {
        let status = viewModel.currentUser?.status ?? .pending
        let isRejected = status == .rejected
        let isSuspended = status == .suspended
        let bg = isRejected || isSuspended ? HomEaseColors.madderClayContainer : HomEaseColors.cedarAmberContainer
        let border = isRejected || isSuspended ? HomEaseColors.madderClay.opacity(0.35) : HomEaseColors.cedarAmber.opacity(0.35)
        let icon = isSuspended ? "exclamationmark.octagon.fill" : (isRejected ? "xmark.octagon.fill" : "clock.badge.exclamationmark")
        let iconColor = isRejected || isSuspended ? HomEaseColors.madderClay : HomEaseColors.cedarAmber

        return ConciergeCard(background: bg, borderColor: border) {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 10) {
                    Image(systemName: icon)
                        .font(.system(size: 24))
                        .foregroundStyle(iconColor)
                    Text(
                        isSuspended
                            ? Strings.copy(en: "Account suspended", ur: "اکاؤنٹ معطل ہے", viewModel.language)
                            : isRejected
                                ? Strings.copy(en: "Application needs revision", ur: "درخواست میں تبدیلی درکار ہے", viewModel.language)
                                : Strings.get("verification_under_review", viewModel.language)
                    )
                    .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                }

                if let reason = viewModel.providerRejectionReason ?? viewModel.currentUser?.rejectionReason,
                   !reason.isEmpty, (isRejected || isSuspended) {
                    Text(reason)
                        .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                } else {
                    Text(
                        isSuspended
                            ? Strings.copy(en: "Your technician account is currently suspended. You cannot accept or bid on jobs.", ur: "آپ کا اکاؤنٹ فی الحال معطل ہے، آپ کام قبول نہیں کر سکتے۔", viewModel.language)
                            : Strings.get("verification_under_review_desc", viewModel.language)
                    )
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)
                }

                if let msg = viewModel.statusCheckMessage {
                    Text(msg)
                        .font(HomEaseFont.ui(13, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                }

                if isRejected {
                    PrimaryCTAButton(
                        title: Strings.copy(en: "Edit & Resubmit Application", ur: "تفصیلات درست کر کے دوبارہ جمع کروائیں", viewModel.language),
                        language: viewModel.language
                    ) {
                        viewModel.beginProviderResubmission()
                    }
                }

                SecondaryPillButton(
                    title: Strings.copy(en: "Refresh Approval Status", ur: "منظوری چیک کریں", viewModel.language),
                    language: viewModel.language
                ) {
                    viewModel.refreshAccountStatus()
                }
            }
        }
    }

    private var onlineToggleCard: some View {
        let isOnline = viewModel.currentUser?.isOnline == true
        return ConciergeCard(background: isOnline ? HomEaseColors.pine : HomEaseColors.card) {
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text(isOnline ? Strings.get("ready_for_jobs", viewModel.language) : Strings.get("offline", viewModel.language))
                        .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                        .foregroundStyle(isOnline ? .white : HomEaseColors.ink)
                    Text(isOnline
                         ? Strings.copy(en: "Live GPS presence active for nearby requests", ur: "قریبی درخواستوں کے لیے آپ کی لوکیشن فعال ہے", viewModel.language)
                         : Strings.copy(en: "Turn online to receive eligible jobs nearby", ur: "قریبی کام دیکھنے کے لیے آن لائن ہوں", viewModel.language))
                    .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(isOnline ? .white.opacity(0.84) : HomEaseColors.quiet)
                }
                Spacer()
                Toggle("", isOn: Binding(
                    get: { isOnline },
                    set: { viewModel.toggleProviderOnline($0) }
                ))
                .labelsHidden()
                .tint(HomEaseColors.peach)
            }
        }
    }

    private var operationsSummaryCard: some View {
        let s = viewModel.providerDashboardSummary
        let todayCount = s?.schedule.todayAssignedCount ?? (viewModel.providerActiveJob != nil ? 1 : 0)
        let upcomingCount = s?.schedule.upcomingScheduledCount ?? 0
        let pendingOffers = s?.pendingOffersCount ?? viewModel.providerSubmittedOffers.filter { $0.status.lowercased() == "pending" }.count
        let completedCount = s?.schedule.completedCount ?? viewModel.providerAssignedJobs.filter { $0.status == .completed }.count
        let agreedRs = s?.earnings.completedAgreedValueRs ?? viewModel.providerTotalEarnedRs
        let awaitingRs = s?.earnings.awaitingConfirmationValueRs ?? 0
        let avgRating = s?.avgRating ?? (viewModel.currentUser?.avgRating ?? 0.0)
        let ratingCount = s?.ratingCount ?? 0
        let hasGps = s?.hasGpsFix ?? false

        return VStack(spacing: 10) {
            ConciergeCard(background: HomEaseColors.pine) {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text(Strings.copy(en: "OPERATIONS & AGREED VALUE", ur: "کام اور طے شدہ رقم", viewModel.language))
                            .font(HomEaseFont.ui(10.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(.white.opacity(0.78))
                            .tracking(0.6)
                        Spacer()
                        HStack(spacing: 6) {
                            Text(hasGps
                                 ? Strings.copy(en: "GPS Live", ur: "GPS فعال", viewModel.language)
                                 : Strings.copy(en: "GPS Idle", ur: "GPS سست", viewModel.language))
                                .font(HomEaseFont.ui(10.5, weight: .bold, language: viewModel.language))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(.white.opacity(0.14))
                                .foregroundStyle(hasGps ? HomEaseColors.peach : .white.opacity(0.75))
                                .clipShape(Capsule())

                            Text(ratingCount > 0
                                 ? String(format: "★ %.1f (%d)", avgRating, ratingCount)
                                 : Strings.copy(en: "New pro", ur: "نیا کاریگر", viewModel.language))
                                .font(HomEaseFont.ui(10.5, weight: .bold, language: viewModel.language))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(.white.opacity(0.14))
                                .foregroundStyle(.white)
                                .clipShape(Capsule())
                        }
                    }

                    HStack(alignment: .bottom) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(Strings.copy(en: "Completed Agreed Value", ur: "مکمل شدہ طے رقم", viewModel.language))
                                .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                                .foregroundStyle(.white.opacity(0.76))
                            Text("Rs \(agreedRs)")
                                .font(HomEaseFont.display(27, weight: .medium))
                                .foregroundStyle(.white)
                        }
                        Spacer()
                        Button {
                            HomEaseHaptics.selection()
                            viewModel.providerJobsFilter = .active
                            viewModel.providerTab = .jobs
                        } label: {
                            VStack(alignment: .trailing, spacing: 2) {
                                Text(Strings.copy(en: "Awaiting Confirm", ur: "تصدیق کا انتظار", viewModel.language))
                                    .font(HomEaseFont.ui(10.5, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(.white.opacity(0.75))
                                Text("Rs \(awaitingRs)")
                                    .font(HomEaseFont.display(16, weight: .medium))
                                    .foregroundStyle(HomEaseColors.peach)
                            }
                            .padding(.horizontal, 11)
                            .padding(.vertical, 7)
                            .background(.white.opacity(0.12))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }

                    Text(Strings.copy(en: "Agreed booking values only; cash settlement outside app is not tracked.", ur: "صرف طے شدہ رقم؛ ایپ سے باہر نقد ادائیگی کی تصدیق شامل نہیں۔", viewModel.language))
                        .font(HomEaseFont.ui(11, weight: .medium, language: viewModel.language))
                        .foregroundStyle(.white.opacity(0.68))
                }
            }

            HStack(spacing: 8) {
                tappableMetricTile(
                    label: Strings.copy(en: "New", ur: "نئی", viewModel.language),
                    value: "\(viewModel.availableJobs.count)",
                    highlighted: !viewModel.availableJobs.isEmpty
                ) {
                    viewModel.setProviderOpportunityFilter("all")
                }
                tappableMetricTile(
                    label: Strings.copy(en: "Today", ur: "آج", viewModel.language),
                    value: "\(todayCount)",
                    highlighted: todayCount > 0
                ) {
                    viewModel.providerJobsFilter = .today
                    viewModel.providerTab = .jobs
                }
                tappableMetricTile(
                    label: Strings.copy(en: "Upcoming", ur: "آئندہ", viewModel.language),
                    value: "\(upcomingCount)",
                    highlighted: false
                ) {
                    viewModel.providerJobsFilter = .upcoming
                    viewModel.providerTab = .jobs
                }
                tappableMetricTile(
                    label: Strings.copy(en: "Offers", ur: "بولی", viewModel.language),
                    value: "\(pendingOffers)",
                    highlighted: pendingOffers > 0
                ) {
                    viewModel.providerJobsFilter = .offers
                    viewModel.providerTab = .jobs
                }
                tappableMetricTile(
                    label: Strings.copy(en: "Done", ur: "مکمل", viewModel.language),
                    value: "\(completedCount)",
                    highlighted: false
                ) {
                    viewModel.providerJobsFilter = .completed
                    viewModel.providerTab = .jobs
                }
            }
        }
    }

    private func tappableMetricTile(
        label: String,
        value: String,
        highlighted: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button {
            HomEaseHaptics.selection()
            action()
        } label: {
            VStack(spacing: 2) {
                Text(value)
                    .font(HomEaseFont.display(18, weight: .medium))
                    .foregroundStyle(highlighted ? HomEaseColors.pine : HomEaseColors.ink)
                Text(label)
                    .font(HomEaseFont.ui(10.5, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 9)
            .background(HomEaseColors.card)
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(highlighted ? HomEaseColors.pine.opacity(0.28) : HomEaseColors.hairline, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
    }

    private func activeJobWorkspace(_ job: ServiceRequest) -> some View {
        ConciergeCard(background: HomEaseColors.card, borderColor: HomEaseColors.pine) {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text(Strings.copy(en: "ACTIVE JOB", ur: "جاری کام", viewModel.language))
                        .font(HomEaseFont.ui(11, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                    Spacer()
                    BookingModelBadge(bookingType: job.bookingType, language: viewModel.language)
                    Menu {
                        if job.status == .accepted || job.status == .onTheWay || job.status == .arrived {
                            Button(role: .destructive) {
                                cancelTargetJob = job
                            } label: {
                                Label(Strings.copy(en: "Cancel Job", ur: "کام منسوخ کریں", viewModel.language), systemImage: "xmark.circle")
                            }
                        }
                        Button {
                            viewModel.providerDisputeTarget = job
                        } label: {
                            Label(Strings.get("report_an_issue", viewModel.language), systemImage: "exclamationmark.triangle")
                        }
                    } label: {
                        Image(systemName: "ellipsis.circle")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(HomEaseColors.quiet)
                            .padding(.leading, 4)
                    }
                }

                Text(job.serviceTitle)
                    .font(HomEaseFont.display(20, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)

                Text("\(job.customerName) · \(job.customerPhone)")
                    .font(HomEaseFont.ui(13.5, weight: .bold))
                    .foregroundStyle(HomEaseColors.pine)

                Text(job.fullAddress)
                    .font(HomEaseFont.ui(13, weight: .medium))
                    .foregroundStyle(HomEaseColors.quiet)

                if !job.description.isEmpty {
                    Text(job.description)
                        .font(HomEaseFont.ui(13, weight: .medium))
                        .foregroundStyle(HomEaseColors.ink)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.tint)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }

                ServiceLifecycleTimeline(
                    status: job.status,
                    bookingType: job.bookingType,
                    quotedRepairPriceRs: job.quotedRepairPriceRs,
                    quoteApprovedAt: job.quoteApprovedAt,
                    language: viewModel.language
                )

                // Progression Action
                if let next = nextAction(for: job) {
                    PrimaryCTAButton(
                        title: next.label,
                        language: viewModel.language,
                        isLoading: viewModel.providerActionLoading
                    ) {
                        Task { _ = await viewModel.providerAdvanceStatus(job: job, to: next.status) }
                    }
                } else if job.bookingType == .diagnostic && job.status == .arrived && job.quoteApprovedAt == nil {
                    Text(
                        job.quotedRepairPriceRs == nil
                            ? Strings.copy(en: "Submit your diagnostic repair quote below before starting repair work.", ur: "مرمت شروع کرنے سے پہلے نیچے کوٹیشن بھیجیں۔", viewModel.language)
                            : Strings.copy(en: "Waiting for customer approval on Rs \(job.quotedRepairPriceRs!) repair quote.", ur: "گاہک کی جانب سے Rs \(job.quotedRepairPriceRs!) کوٹیشن کی منظوری کا انتظار ہے۔", viewModel.language)
                    )
                    .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.cedarAmber)
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(HomEaseColors.cedarAmberContainer)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }

                if job.bookingType == .diagnostic && job.status == .arrived && job.quoteApprovedAt == nil {
                    SecondaryPillButton(
                        title: job.quotedRepairPriceRs == nil
                            ? Strings.copy(en: "Submit Diagnostic Quote", ur: "مرمت کی قیمت بھیجیں", viewModel.language)
                            : Strings.copy(en: "Update Quote (Rs \(job.quotedRepairPriceRs!))", ur: "قیمت اپڈیٹ کریں", viewModel.language),
                        language: viewModel.language,
                        tint: HomEaseColors.peachText
                    ) {
                        quoteAmountText = job.quotedRepairPriceRs.map(String.init) ?? ""
                        quoteTargetJob = job
                    }
                }

                HomEaseCommunicationStrip(
                    phoneNumber: job.customerPhone,
                    language: viewModel.language,
                    onVoiceCall: { viewModel.initiateVoiceCall(for: job) },
                    onChat: { viewModel.openChat(for: job) }
                )
            }
        }
    }

    private func nextAction(for job: ServiceRequest) -> (status: RequestStatus, label: String)? {
        switch job.status {
        case .accepted:
            return (.onTheWay, Strings.copy(en: "Start Heading to Customer", ur: "روانہ ہوں", viewModel.language))
        case .onTheWay:
            return (.arrived, Strings.copy(en: "Mark Arrived at Site", ur: "مقام پر پہنچ گیا", viewModel.language))
        case .arrived:
            if job.bookingType == .diagnostic && job.quoteApprovedAt == nil {
                return nil
            }
            return (.inProgress, Strings.copy(en: "Start Repair Work", ur: "کام شروع کریں", viewModel.language))
        case .inProgress:
            return (.awaitingCustomerConfirmation, Strings.copy(en: "Confirm Completion", ur: "کام مکمل قرار دیں", viewModel.language))
        default:
            return nil
        }
    }

    private var openRequestsSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(Strings.copy(en: "Eligible Nearby Requests", ur: "قریبی دستیاب درخواستیں", viewModel.language))
                .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach([
                        ("all", Strings.copy(en: "All", ur: "سب", viewModel.language)),
                        ("nearest", Strings.copy(en: "Nearest", ur: "قریب ترین", viewModel.language)),
                        ("today", Strings.copy(en: "Today", ur: "آج", viewModel.language)),
                        ("tomorrow", Strings.copy(en: "Tomorrow", ur: "کل", viewModel.language)),
                        ("urgent", Strings.copy(en: "Urgent", ur: "فوری", viewModel.language))
                    ], id: \.0) { key, label in
                        let sel = viewModel.providerOpportunityFilter == key
                        Button {
                            viewModel.setProviderOpportunityFilter(key)
                        } label: {
                            Text(label)
                                .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                                .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                                .clipShape(Capsule())
                        }
                    }
                }
            }

            let rankedMap = Dictionary(uniqueKeysWithValues: viewModel.providerRankedOpportunities.map { ($0.id, $0) })
            let filteredJobs: [ServiceRequest] = {
                if viewModel.providerOpportunityFilter == "all" || viewModel.providerRankedOpportunities.isEmpty {
                    return viewModel.availableJobs
                }
                let ids = Set(viewModel.providerRankedOpportunities.map { $0.id })
                return viewModel.availableJobs.filter { ids.contains($0.id) }
            }()

            if viewModel.currentUser?.isOnline != true {
                EmptyStateCard(
                    systemImage: "moon.zzz",
                    title: Strings.copy(en: "You are currently offline", ur: "آپ فی الحال آف لائن ہیں", viewModel.language),
                    subtitle: Strings.copy(en: "Toggle online above to receive eligible requests within your coverage radius.", ur: "قریبی کام حاصل کرنے کے لیے آن لائن ہوں۔", viewModel.language),
                    language: viewModel.language
                )
            } else if filteredJobs.isEmpty {
                EmptyStateCard(
                    systemImage: "radar",
                    title: Strings.copy(en: "No open requests nearby", ur: "اس وقت کوئی نئی درخواست نہیں", viewModel.language),
                    subtitle: Strings.copy(en: "Stay online — matching requests appear automatically.", ur: "آن لائن رہیں، نئے کام خودکار ظاہر ہوں گے۔", viewModel.language),
                    language: viewModel.language
                )
            } else {
                ForEach(filteredJobs) { job in
                    Button {
                        selectedOpenJob = job
                    } label: {
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 10) {
                                if let reason = rankedMap[job.id]?.matchReason, !reason.isEmpty {
                                    Text(reason)
                                        .font(HomEaseFont.ui(11.5, weight: .bold))
                                        .foregroundStyle(HomEaseColors.pine)
                                }
                                HStack {
                                    CategoryVectorEmblem(categoryId: job.categoryId, size: 28)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(job.serviceTitle)
                                            .font(HomEaseFont.ui(15.5, weight: .bold, language: viewModel.language))
                                            .foregroundStyle(HomEaseColors.ink)
                                        Text(distanceLabel(job))
                                            .font(HomEaseFont.ui(12.5, weight: .medium))
                                            .foregroundStyle(HomEaseColors.quiet)
                                    }
                                    Spacer()
                                    Text("Rs \(job.budgetRs)")
                                        .font(HomEaseFont.display(17, weight: .extrabold))
                                        .foregroundStyle(HomEaseColors.pine)
                                }

                                if !job.description.isEmpty {
                                    Text(job.description)
                                        .font(HomEaseFont.ui(13, weight: .medium))
                                        .foregroundStyle(HomEaseColors.quiet)
                                        .lineLimit(2)
                                }

                                HStack {
                                    BookingModelBadge(bookingType: job.bookingType, language: viewModel.language)
                                    if let existingOffer = viewModel.providerOfferForJob(job.id) {
                                        let hasCounter = existingOffer.negotiationState == "homease_counter_sent" && (existingOffer.homeaseCounterPriceRs ?? 0) > 0
                                        Text(
                                            hasCounter
                                                ? Strings.copy(en: "Counteroffer: Rs \(existingOffer.homeaseCounterPriceRs ?? existingOffer.effectivePriceRs)", ur: "کاؤنٹر آفر: Rs \(existingOffer.homeaseCounterPriceRs ?? existingOffer.effectivePriceRs)", viewModel.language)
                                                : Strings.copy(en: "Offer sent: Rs \(existingOffer.effectivePriceRs)", ur: "آفر: Rs \(existingOffer.effectivePriceRs)", viewModel.language)
                                        )
                                        .font(HomEaseFont.ui(11.5, weight: .bold))
                                        .foregroundStyle(hasCounter ? HomEaseColors.pine : HomEaseColors.mossJade)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 4)
                                        .background(hasCounter ? HomEaseColors.pineSoft : HomEaseColors.mossJadeContainer)
                                        .clipShape(Capsule())
                                    } else {
                                        Text(job.dispatchMode.title(language: viewModel.language))
                                            .font(HomEaseFont.ui(11.5, weight: .semibold))
                                            .foregroundStyle(HomEaseColors.pine)
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 4)
                                            .background(HomEaseColors.pineSoft)
                                            .clipShape(Capsule())
                                    }
                                    Spacer()
                                    Text({
                                        if let existing = viewModel.providerOfferForJob(job.id) {
                                            if existing.negotiationState == "homease_counter_sent" {
                                                return Strings.copy(en: "Review Counteroffer →", ur: "کاؤنٹر آفر دیکھیں ←", viewModel.language)
                                            }
                                            return Strings.copy(en: "Revise / Withdraw", ur: "ترمیم / واپسی", viewModel.language)
                                        }
                                        return Strings.copy(en: "Respond →", ur: "جواب دیں ←", viewModel.language)
                                    }())
                                        .font(HomEaseFont.ui(12.5, weight: .bold))
                                        .foregroundStyle(HomEaseColors.peachText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private func distanceLabel(_ job: ServiceRequest) -> String {
        if let dist = job.distanceKm, dist > 0 {
            return String(format: "%@ · %.1f km", job.cityArea, dist)
        }
        return job.cityArea
    }
}

struct ProviderJobRespondSheet: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let job: ServiceRequest
    @Environment(\.dismiss) private var dismiss

    @State private var counterPriceText: String = ""
    @State private var offerNote: String = ""
    @State private var availabilityNote: String = "Available today"
    @State private var errorMsg: String?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text(job.serviceTitle)
                        .font(HomEaseFont.display(24, weight: .extrabold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)

                    ConciergeCard(background: HomEaseColors.tint) {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(job.cityArea)
                                .font(HomEaseFont.ui(14, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                            Text(job.description)
                                .font(HomEaseFont.ui(13.5, weight: .medium))
                                .foregroundStyle(HomEaseColors.ink)
                            if let prior = job.priorServiceContext, !prior.isEmpty {
                                Text(prior)
                                    .font(HomEaseFont.ui(12, weight: .semibold))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                            Text("\(Strings.copy(en: "Customer Budget:", ur: "گاہک کا بجٹ:", viewModel.language)) Rs \(job.budgetRs)")
                                .font(HomEaseFont.ui(14, weight: .extrabold))
                                .foregroundStyle(HomEaseColors.pine)
                        }
                    }

                    if job.dispatchMode == .fastestAvailable {
                        PrimaryCTAButton(
                            title: Strings.copy(en: "Accept Job at Rs \(job.budgetRs)", ur: "Rs \(job.budgetRs) پر فوری قبول کریں", viewModel.language),
                            language: viewModel.language,
                            isLoading: viewModel.providerActionLoading
                        ) {
                            Task {
                                let res = await viewModel.providerAcceptDirectly(job)
                                switch res {
                                case .success: dismiss()
                                case .failure(let err): errorMsg = err.localizedDescription
                                }
                            }
                        }
                    } else {
                        if let existingOffer = viewModel.providerOfferForJob(job.id),
                           existingOffer.negotiationState == "homease_counter_sent",
                           let counterRs = existingOffer.homeaseCounterPriceRs, counterRs > 0 {
                            ConciergeCard(background: HomEaseColors.pineSoft.opacity(0.6), borderColor: HomEaseColors.pine) {
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack {
                                        Text(Strings.copy(en: "HOMEASE COUNTEROFFER", ur: "ہوم ایز خودکار کاؤنٹر آفر", viewModel.language))
                                            .font(HomEaseFont.ui(11, weight: .extrabold))
                                            .foregroundStyle(HomEaseColors.pine)
                                        Spacer()
                                        Text("Rs \(counterRs)")
                                            .font(HomEaseFont.display(20, weight: .bold))
                                            .foregroundStyle(HomEaseColors.pine)
                                    }
                                    Text(Strings.copy(
                                        en: "HomEase countered your Rs \(existingOffer.effectivePriceRs) quote with Rs \(counterRs). Accept now for instant confirmation.",
                                        ur: "آپ کی Rs \(existingOffer.effectivePriceRs) پیشکش پر Rs \(counterRs) کی کاؤنٹر آفر ہے۔ فوری کنفرمیشن کے لیے قبول کریں۔",
                                        viewModel.language
                                    ))
                                    .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)

                                    PrimaryCTAButton(
                                        title: Strings.copy(en: "Accept Counteroffer · Rs \(counterRs)", ur: "کاؤنٹر آفر قبول کریں · Rs \(counterRs)", viewModel.language),
                                        language: viewModel.language,
                                        isLoading: viewModel.providerActionLoading
                                    ) {
                                        Task {
                                            let res = await viewModel.respondToHomeaseCounteroffer(offer: existingOffer, action: "accept")
                                            switch res {
                                            case .success: dismiss()
                                            case .failure(let err): errorMsg = err.localizedDescription
                                            }
                                        }
                                    }

                                    SecondaryPillButton(
                                        title: Strings.copy(en: "Decline Counteroffer", ur: "کاؤنٹر آفر مسترد کریں", viewModel.language),
                                        language: viewModel.language,
                                        tint: HomEaseColors.madderClay
                                    ) {
                                        Task {
                                            let res = await viewModel.respondToHomeaseCounteroffer(offer: existingOffer, action: "decline")
                                            switch res {
                                            case .success: dismiss()
                                            case .failure(let err): errorMsg = err.localizedDescription
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 12) {
                                Text(
                                    (viewModel.providerOfferForJob(job.id)?.negotiationState == "homease_counter_sent")
                                        ? Strings.copy(en: "Or Revise Your Offer", ur: "یا اپنی قیمت میں ترمیم کریں", viewModel.language)
                                        : Strings.copy(en: "Submit Your Offer", ur: "اپنی پیشکش بھیجیں", viewModel.language)
                                )
                                .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))

                                TextField("Price (PKR)", text: $counterPriceText)
                                    .keyboardType(.numberPad)
                                    .font(HomEaseFont.ui(16, weight: .bold))
                                    .padding(12)
                                    .background(HomEaseColors.paper)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))

                                TextField("Availability (e.g. Can arrive in 30 mins)", text: $availabilityNote)
                                    .font(HomEaseFont.ui(14, weight: .medium))
                                    .padding(12)
                                    .background(HomEaseColors.paper)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))

                                TextField("Short note (optional)", text: $offerNote)
                                    .font(HomEaseFont.ui(14, weight: .medium))
                                    .padding(12)
                                    .background(HomEaseColors.paper)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))

                                PrimaryCTAButton(
                                    title: viewModel.providerOfferForJob(job.id) != nil
                                        ? Strings.copy(en: "Revise Offer", ur: "پیشکش اپڈیٹ کریں", viewModel.language)
                                        : Strings.copy(en: "Send Offer", ur: "پیشکش بھیجیں", viewModel.language),
                                    language: viewModel.language,
                                    isLoading: viewModel.providerActionLoading
                                ) {
                                    let price = Int(counterPriceText.filter(\.isNumber)) ?? job.budgetRs
                                    Task {
                                        if let existing = viewModel.providerOfferForJob(job.id),
                                           existing.negotiationState == "homease_counter_sent" {
                                            let res = await viewModel.respondToHomeaseCounteroffer(
                                                offer: existing,
                                                action: "revise",
                                                revisedPriceRs: max(200, price),
                                                note: offerNote
                                            )
                                            switch res {
                                            case .success: dismiss()
                                            case .failure(let err): errorMsg = err.localizedDescription
                                            }
                                        } else {
                                            let res = await viewModel.providerSubmitOffer(
                                                job: job,
                                                priceRs: max(200, price),
                                                note: offerNote,
                                                proposedAvailability: availabilityNote
                                            )
                                            switch res {
                                            case .success: dismiss()
                                            case .failure(let err): errorMsg = err.localizedDescription
                                            }
                                        }
                                    }
                                }

                                if let existingOffer = viewModel.providerOfferForJob(job.id) {
                                    SecondaryPillButton(
                                        title: Strings.copy(en: "Withdraw Offer", ur: "پیشکش واپس لیں", viewModel.language),
                                        language: viewModel.language,
                                        tint: HomEaseColors.madderClay
                                    ) {
                                        Task {
                                            let res = await viewModel.withdrawProviderOffer(existingOffer)
                                            switch res {
                                            case .success: dismiss()
                                            case .failure(let err): errorMsg = err.localizedDescription
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if let errorMsg {
                        Text(errorMsg)
                            .font(HomEaseFont.ui(13, weight: .semibold))
                            .foregroundStyle(HomEaseColors.madderClay)
                    }
                }
                .padding(20)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) { dismiss() }
                }
            }
            .onAppear {
                if let existing = viewModel.providerOfferForJob(job.id) {
                    counterPriceText = "\(existing.effectivePriceRs)"
                    offerNote = existing.offerNote ?? ""
                    if let avail = existing.proposedAvailability, !avail.isEmpty {
                        availabilityNote = avail
                    }
                } else {
                    counterPriceText = "\(job.budgetRs)"
                }
            }
        }
    }
}

private struct ProviderDiagnosticQuoteSheet: View {
    let language: AppLanguage
    let job: ServiceRequest
    let initialAmount: String
    let onDismiss: () -> Void
    let onSubmit: (Int) -> Void

    @State private var amountText: String = ""

    private var parsedAmount: Int? {
        Int(amountText.filter(\.isNumber))
    }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                Text(job.serviceTitle)
                    .font(HomEaseFont.display(20, weight: .bold, language: language))
                    .foregroundStyle(HomEaseColors.ink)

                Text(Strings.copy(en: "Enter the estimated repair quote for customer approval before starting repair work.", ur: "مرمت شروع کرنے سے پہلے کسٹمر کی منظوری کے لیے تخمینہ رقم درج کریں۔", language))
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: language))
                    .foregroundStyle(HomEaseColors.quiet)

                HStack(spacing: 8) {
                    Text("Rs")
                        .font(HomEaseFont.display(20, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                    TextField("Amount in PKR (e.g. 2400)", text: $amountText)
                        .keyboardType(.numberPad)
                        .font(HomEaseFont.display(22, weight: .medium))
                }
                .padding(14)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 14))

                PrimaryCTAButton(
                    title: Strings.copy(en: "Submit Repair Quote", ur: "مرمت کی قیمت بھیجیں", language),
                    language: language
                ) {
                    if let amt = parsedAmount, amt > 0 {
                        HomEaseHaptics.notify(.success)
                        onSubmit(amt)
                    }
                }
                .disabled((parsedAmount ?? 0) <= 0)
                .opacity((parsedAmount ?? 0) > 0 ? 1 : 0.5)

                Spacer()
            }
            .padding(20)
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(Strings.copy(en: "Diagnostic Quote", ur: "معائنہ کوٹیشن", language))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("cancel", language), action: onDismiss)
                }
            }
            .onAppear { amountText = initialAmount }
        }
    }
}

private struct ProviderCancellationSheet: View {
    let language: AppLanguage
    let job: ServiceRequest
    let onDismiss: () -> Void
    let onConfirm: (String) -> Void

    @State private var selectedReason: String = "Customer unreachable / phone off"
    @State private var customNote: String = ""

    private var reasons: [String] {
        [
            Strings.copy(en: "Customer unreachable / phone off", ur: "کسٹمر سے رابطہ نہیں ہو رہا", language),
            Strings.copy(en: "Customer requested cancellation", ur: "کسٹمر نے منسوخ کرنے کو کہا", language),
            Strings.copy(en: "Location too far or unreachable", ur: "پتہ بہت دور یا غیر واضح ہے", language),
            Strings.copy(en: "Job scope changed", ur: "کام کی نوعیت مختلف ہے", language),
            Strings.copy(en: "Vehicle or equipment problem", ur: "گاڑی یا سامان میں خرابی", language),
            Strings.copy(en: "Personal emergency", ur: "ذاتی مجبوری", language)
        ]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(Strings.copy(en: "Select a reason before cancelling this active assignment.", ur: "اس فعال کام کو منسوخ کرنے کی وجہ منتخب کریں۔", language))
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: language))
                        .foregroundStyle(HomEaseColors.quiet)

                    ForEach(reasons, id: \.self) { reason in
                        let isSelected = selectedReason == reason
                        Button {
                            HomEaseHaptics.selection()
                            selectedReason = reason
                        } label: {
                            HStack {
                                Text(reason)
                                    .font(HomEaseFont.ui(13.5, weight: isSelected ? .bold : .medium, language: language))
                                    .foregroundStyle(isSelected ? HomEaseColors.madderClay : HomEaseColors.ink)
                                Spacer()
                                Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(isSelected ? HomEaseColors.madderClay : HomEaseColors.stone)
                            }
                            .padding(13)
                            .background(isSelected ? HomEaseColors.madderClayContainer : HomEaseColors.card)
                            .overlay(
                                RoundedRectangle(cornerRadius: 12)
                                    .stroke(isSelected ? HomEaseColors.madderClay : HomEaseColors.hairline, lineWidth: 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }

                    TextField(Strings.copy(en: "Additional details (optional)", ur: "اضافی تفصیل (اختیاری)", language), text: $customNote)
                        .font(HomEaseFont.ui(13.5, weight: .medium))
                        .padding(12)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                    Button {
                        HomEaseHaptics.notify(.error)
                        let combined = customNote.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            ? selectedReason
                            : "\(selectedReason) - \(customNote.trimmingCharacters(in: .whitespacesAndNewlines))"
                        onConfirm(combined)
                    } label: {
                        Text(Strings.copy(en: "Confirm Cancel", ur: "منسوخ کریں", language))
                            .font(HomEaseFont.ui(15, weight: .bold, language: language))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(HomEaseColors.madderClay)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                    .padding(.top, 6)
                }
                .padding(20)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(Strings.copy(en: "Cancel Active Job", ur: "کام منسوخ کریں", language))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.copy(en: "Keep Job", ur: "واپس", language), action: onDismiss)
                }
            }
            .onAppear { selectedReason = reasons.first ?? "" }
        }
    }
}

private struct ProviderDisputeSheet: View {
    let language: AppLanguage
    let job: ServiceRequest
    let onDismiss: () -> Void
    let onSubmit: (String, String) -> Void

    @State private var category: String = "Scope mismatch"
    @State private var details: String = ""

    private var categories: [String] {
        [
            Strings.copy(en: "Scope mismatch", ur: "کام کی نوعیت مختلف", language),
            Strings.copy(en: "Customer unavailable", ur: "کسٹمر دستیاب نہیں", language),
            Strings.copy(en: "Price disagreement", ur: "قیمت پر تنازع", language),
            Strings.copy(en: "Safety concern", ur: "حفاظتی مسئلہ", language)
        ]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text(job.serviceTitle)
                        .font(HomEaseFont.display(19, weight: .bold, language: language))
                        .foregroundStyle(HomEaseColors.ink)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(categories, id: \.self) { item in
                                let sel = category == item
                                Button {
                                    category = item
                                } label: {
                                    Text(item)
                                        .font(HomEaseFont.ui(12, weight: .bold, language: language))
                                        .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                                        .clipShape(Capsule())
                                }
                            }
                        }
                    }

                    TextField(Strings.copy(en: "Describe the issue for Operations HQ...", ur: "انتظامیہ کے لیے مسئلہ بیان کریں...", language), text: $details, axis: .vertical)
                        .lineLimit(3...6)
                        .padding(12)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                    PrimaryCTAButton(
                        title: Strings.get("submit_report", language),
                        language: language
                    ) {
                        let clean = details.trimmingCharacters(in: .whitespacesAndNewlines)
                        if !clean.isEmpty {
                            onSubmit(category, clean)
                        }
                    }
                    .disabled(details.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    .opacity(details.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.5 : 1)
                }
                .padding(20)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(Strings.get("report_an_issue", language))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("cancel", language), action: onDismiss)
                }
            }
            .onAppear { category = categories.first ?? "Other" }
        }
    }
}
