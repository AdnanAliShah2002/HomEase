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
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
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
        .alert(Strings.copy(en: "Submit Diagnostic Repair Quote", ur: "مرمت کی قیمت بھیجیں", viewModel.language), isPresented: Binding(
            get: { quoteTargetJob != nil },
            set: { if !$0 { quoteTargetJob = nil } }
        )) {
            TextField("Amount in PKR (e.g. 2400)", text: $quoteAmountText)
                .keyboardType(.numberPad)
            Button(Strings.get("confirm", viewModel.language)) {
                if let job = quoteTargetJob, let amount = Int(quoteAmountText.filter(\.isNumber)), amount > 0 {
                    Task { _ = await viewModel.providerSubmitDiagnosticQuote(job: job, repairPriceRs: amount) }
                }
                quoteTargetJob = nil
            }
            Button(Strings.get("cancel", viewModel.language), role: .cancel) { quoteTargetJob = nil }
        }
        .alert(Strings.copy(en: "Cancel active job?", ur: "جاری کام منسوخ کریں؟", viewModel.language), isPresented: Binding(
            get: { cancelTargetJob != nil },
            set: { if !$0 { cancelTargetJob = nil } }
        )) {
            TextField("Reason", text: $cancelReason)
            Button(Strings.get("confirm", viewModel.language), role: .destructive) {
                if let job = cancelTargetJob {
                    Task { _ = await viewModel.cancelJob(job, by: .provider, reason: cancelReason) }
                }
                cancelTargetJob = nil
            }
            Button(Strings.get("back", viewModel.language), role: .cancel) { cancelTargetJob = nil }
        }
        .alert(Strings.get("report_an_issue", viewModel.language), isPresented: Binding(
            get: { viewModel.providerDisputeTarget != nil },
            set: { if !$0 { viewModel.providerDisputeTarget = nil } }
        )) {
            TextField("Issue category", text: $disputeCategory)
            TextField("Describe the issue", text: $disputeDetails)
            Button(Strings.get("confirm", viewModel.language)) {
                if let job = viewModel.providerDisputeTarget,
                   !disputeDetails.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Task {
                        let res = await viewModel.reportDispute(jobId: job.id, role: .provider, category: disputeCategory, description: disputeDetails)
                        if case .success = res {
                            viewModel.providerActionNotice = Strings.copy(en: "Issue report submitted to operations.", ur: "شکایت انتظامیہ کو بھیج دی گئی۔", viewModel.language)
                        }
                        disputeDetails = ""
                    }
                }
                viewModel.providerDisputeTarget = nil
            }
            Button(Strings.get("cancel", viewModel.language), role: .cancel) { viewModel.providerDisputeTarget = nil }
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
        let todayCount = s?.schedule.todayAssignedCount ?? 0
        let upcomingCount = s?.schedule.upcomingScheduledCount ?? 0
        let pendingOffers = s?.pendingOffersCount ?? viewModel.providerSubmittedOffers.filter { ($0.status ?? "pending") == "pending" }.count
        let completedCount = s?.schedule.completedCount ?? viewModel.providerAssignedJobs.filter { $0.status == .completed }.count
        let agreedRs = s?.earnings.completedAgreedValueRs ?? viewModel.providerTotalEarnedRs
        let pipelineRs = s?.earnings.activePipelineValueRs ?? 0
        let avgRating = s?.avgRating ?? (viewModel.currentUser?.avgRating ?? 0.0)
        let ratingCount = s?.ratingCount ?? 0
        let hasGps = s?.hasGpsFix ?? false

        return ConciergeCard {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text(Strings.copy(en: "Operations & Agreed Value", ur: "کام اور طے شدہ رقم", viewModel.language))
                        .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                    Spacer()
                    Text(hasGps
                         ? Strings.copy(en: "GPS Fresh", ur: "لوکیشن فعال", viewModel.language)
                         : Strings.copy(en: "GPS Idle", ur: "لوکیشن معطل", viewModel.language))
                        .font(HomEaseFont.ui(11, weight: .bold, language: viewModel.language))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(hasGps ? HomEaseColors.pineSoft : HomEaseColors.paper)
                        .foregroundStyle(hasGps ? HomEaseColors.pine : HomEaseColors.quiet)
                        .clipShape(Capsule())
                }

                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 6) {
                    metricPill(label: Strings.copy(en: "New", ur: "نئی", viewModel.language), value: "\(viewModel.availableJobs.count)")
                    metricPill(label: Strings.copy(en: "Today", ur: "آج", viewModel.language), value: "\(todayCount)")
                    metricPill(label: Strings.copy(en: "Upcoming", ur: "آئندہ", viewModel.language), value: "\(upcomingCount)")
                    metricPill(label: Strings.copy(en: "Offers", ur: "بولی", viewModel.language), value: "\(pendingOffers)")
                    metricPill(label: Strings.copy(en: "Done", ur: "مکمل", viewModel.language), value: "\(completedCount)")
                }

                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(Strings.copy(en: "Agreed Completed", ur: "طے شدہ مکمل", viewModel.language))
                            .font(HomEaseFont.ui(11.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                        Text("Rs \(agreedRs)")
                            .font(HomEaseFont.ui(15, weight: .extrabold))
                            .foregroundStyle(HomEaseColors.pine)
                    }
                    Spacer()
                    VStack(alignment: .leading, spacing: 2) {
                        Text(Strings.copy(en: "Active Pipeline", ur: "جاری رقم", viewModel.language))
                            .font(HomEaseFont.ui(11.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                        Text("Rs \(pipelineRs)")
                            .font(HomEaseFont.ui(15, weight: .bold))
                            .foregroundStyle(HomEaseColors.ink)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(Strings.copy(en: "Rating", ur: "درجہ بندی", viewModel.language))
                            .font(HomEaseFont.ui(11.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                        Text(ratingCount > 0 ? String(format: "%.1f (%d)", avgRating, ratingCount) : "—")
                            .font(HomEaseFont.ui(13.5, weight: .bold))
                            .foregroundStyle(HomEaseColors.ink)
                    }
                }

                Text(Strings.copy(en: "Agreed booking values only; cash settlement outside app is not tracked.", ur: "صرف طے شدہ رقم؛ ایپ سے باہر نقد ادائیگی کی تصدیق شامل نہیں۔", viewModel.language))
                    .font(HomEaseFont.ui(11, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)
            }
        }
    }

    private func metricPill(label: String, value: String) -> some View {
        VStack(spacing: 2) {
            Text(value)
                .font(HomEaseFont.ui(15, weight: .extrabold))
                .foregroundStyle(HomEaseColors.pine)
            Text(label)
                .font(HomEaseFont.ui(11, weight: .semibold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 6)
        .background(HomEaseColors.paper)
        .clipShape(RoundedRectangle(cornerRadius: 10))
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

                HStack(spacing: 10) {
                    SecondaryPillButton(title: Strings.copy(en: "Chat", ur: "چیٹ", viewModel.language), language: viewModel.language) {
                        viewModel.openChat(for: job)
                    }
                    SecondaryPillButton(title: Strings.copy(en: "Voice Call", ur: "وائس کال", viewModel.language), language: viewModel.language) {
                        viewModel.initiateVoiceCall(for: job)
                    }
                }

                HStack {
                    if job.status == .accepted || job.status == .onTheWay {
                        Button(Strings.get("cancel", viewModel.language)) {
                            cancelTargetJob = job
                        }
                        .font(HomEaseFont.ui(12.5, weight: .semibold))
                        .foregroundStyle(HomEaseColors.madderClay)
                    }
                    Spacer()
                    Button(Strings.get("report_an_issue", viewModel.language)) {
                        viewModel.providerDisputeTarget = job
                    }
                    .font(HomEaseFont.ui(12.5, weight: .semibold))
                    .foregroundStyle(HomEaseColors.madderClay)
                }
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
                                        Text(Strings.copy(en: "Offer sent: Rs \(existingOffer.effectivePriceRs)", ur: "آفر: Rs \(existingOffer.effectivePriceRs)", viewModel.language))
                                            .font(HomEaseFont.ui(11.5, weight: .bold))
                                            .foregroundStyle(HomEaseColors.mossJade)
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 4)
                                            .background(HomEaseColors.mossJadeContainer)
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
                                    Text(viewModel.providerOfferForJob(job.id) != nil
                                         ? Strings.copy(en: "Revise / Withdraw", ur: "ترمیم / واپسی", viewModel.language)
                                         : Strings.copy(en: "Respond →", ur: "جواب دیں ←", viewModel.language))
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
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 12) {
                                Text(Strings.copy(en: "Submit Your Offer", ur: "اپنی پیشکش بھیجیں", viewModel.language))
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
