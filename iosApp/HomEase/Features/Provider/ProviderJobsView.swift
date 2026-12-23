import SwiftUI

struct ProviderJobsView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    private var activeJobs: [ServiceRequest] {
        viewModel.providerAssignedJobs.filter {
            [.accepted, .onTheWay, .arrived, .inProgress, .awaitingCustomerConfirmation].contains($0.status)
        }
    }

    private var todayJobs: [ServiceRequest] {
        let now = Date()
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        let todayIso = f.string(from: now)
        f.dateFormat = "d MMM"
        let todayShort = f.string(from: now).lowercased()
        f.dateFormat = "MMM d"
        let todayShortRev = f.string(from: now).lowercased()
        return activeJobs.filter { job in
            let sched = (job.preferredSchedule ?? "").lowercased()
            return sched.isEmpty || sched.contains("today") ||
                sched.contains("asap") || sched.contains("now") ||
                sched.contains(todayIso) || sched.contains(todayShort) ||
                sched.contains(todayShortRev) || job.urgencyLevel.lowercased() == "urgent"
        }
    }

    private var upcomingJobs: [ServiceRequest] {
        let todayIds = Set(todayJobs.map(\.id))
        return activeJobs.filter { !todayIds.contains($0.id) }
    }

    private var pendingOffers: [JobOffer] {
        viewModel.providerSubmittedOffers.filter { $0.status.lowercased() == "pending" }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Consistent Deep Forest Agreed Value header
                ConciergeCard(background: HomEaseColors.pine) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(alignment: .bottom) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(Strings.copy(en: "Completed Agreed Value", ur: "مکمل شدہ طے رقم", viewModel.language))
                                    .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                                    .foregroundStyle(.white.opacity(0.8))
                                Text("Rs \(viewModel.providerDashboardSummary?.earnings.completedAgreedValueRs ?? viewModel.providerTotalEarnedRs)")
                                    .font(HomEaseFont.display(26, weight: .medium))
                                    .foregroundStyle(.white)
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 2) {
                                Text(Strings.copy(en: "Awaiting Confirm", ur: "تصدیق کا انتظار", viewModel.language))
                                    .font(HomEaseFont.ui(11, weight: .medium, language: viewModel.language))
                                    .foregroundStyle(.white.opacity(0.75))
                                Text("Rs \(viewModel.providerDashboardSummary?.earnings.awaitingConfirmationValueRs ?? 0)")
                                    .font(HomEaseFont.display(16, weight: .medium))
                                    .foregroundStyle(HomEaseColors.peach)
                            }
                        }
                        Text(Strings.copy(en: "Agreed booking values only; in-app cash settlement is not tracked.", ur: "طے شدہ بکنگ رقم؛ ایپ میں نقد ادائیگی کی تصدیق شامل نہیں۔", viewModel.language))
                            .font(HomEaseFont.ui(11, weight: .medium, language: viewModel.language))
                            .foregroundStyle(.white.opacity(0.72))
                    }
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        filterChip(.active, Strings.copy(en: "Active (\(activeJobs.count))", ur: "فعال (\(activeJobs.count))", viewModel.language))
                        filterChip(.today, Strings.copy(en: "Today (\(todayJobs.count))", ur: "آج (\(todayJobs.count))", viewModel.language))
                        filterChip(.upcoming, Strings.copy(en: "Upcoming (\(upcomingJobs.count))", ur: "آئندہ (\(upcomingJobs.count))", viewModel.language))
                        filterChip(.offers, Strings.copy(en: "Offers (\(pendingOffers.count))", ur: "بولی (\(pendingOffers.count))", viewModel.language))
                        filterChip(.completed, Strings.copy(en: "Done (\(viewModel.providerPastJobs.count))", ur: "مکمل (\(viewModel.providerPastJobs.count))", viewModel.language))
                    }
                }

                switch viewModel.providerJobsFilter {
                case .offers:
                    if pendingOffers.isEmpty {
                        EmptyStateCard(
                            systemImage: "doc.text",
                            title: Strings.copy(en: "No pending offers right now", ur: "کوئی زیر التوا پیشکش نہیں", viewModel.language),
                            subtitle: Strings.copy(en: "Offers you submit on open requests appear here until accepted or withdrawn.", ur: "بھیجی گئی پیشکشیں یہاں نظر آئیں گی۔", viewModel.language),
                            language: viewModel.language
                        )
                    } else {
                        ForEach(pendingOffers, id: \.id) { offer in
                            let matchedJob = viewModel.availableJobs.first(where: { $0.id == offer.jobId })
                            Button {
                                viewModel.providerTab = .work
                            } label: {
                                ConciergeCard(borderColor: offer.negotiationState == "homease_counter_sent" ? HomEaseColors.pine : HomEaseColors.hairline) {
                                    VStack(alignment: .leading, spacing: 6) {
                                        let hasCounter = offer.negotiationState == "homease_counter_sent" && (offer.homeaseCounterPriceRs ?? 0) > 0
                                        HStack {
                                            Text(matchedJob?.serviceTitle ?? Strings.copy(en: "Service Request", ur: "سروس درخواست", viewModel.language))
                                                .font(HomEaseFont.ui(15.5, weight: .bold))
                                                .foregroundStyle(HomEaseColors.ink)
                                            Spacer()
                                            Text("Rs \(hasCounter ? (offer.homeaseCounterPriceRs ?? offer.effectivePriceRs) : offer.effectivePriceRs)")
                                                .font(HomEaseFont.display(17, weight: .medium))
                                                .foregroundStyle(HomEaseColors.pine)
                                        }
                                        if hasCounter, let counterRs = offer.homeaseCounterPriceRs {
                                            Text(Strings.copy(en: "HomEase counteroffer: Rs \(counterRs) (your quote Rs \(offer.effectivePriceRs))", ur: "ہوم ایز کاؤنٹر آفر: Rs \(counterRs)", viewModel.language))
                                                .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                                                .foregroundStyle(HomEaseColors.pine)
                                        } else if let note = offer.offerNote, !note.isEmpty {
                                            Text(note)
                                                .font(HomEaseFont.ui(12.5, weight: .medium))
                                                .foregroundStyle(HomEaseColors.quiet)
                                        }
                                        Text(hasCounter
                                             ? Strings.copy(en: "Tap to Accept, Decline, or Revise on Work tab", ur: "قبول یا مسترد کرنے کے لیے ورک ٹیب کھولیں", viewModel.language)
                                             : Strings.copy(en: "Tap to revise or manage on Work tab", ur: "ورک ٹیب پر ترمیم کریں", viewModel.language))
                                            .font(HomEaseFont.ui(11.5, weight: .semibold, language: viewModel.language))
                                            .foregroundStyle(HomEaseColors.peachText)
                                    }
                                }
                            }
                        }
                    }

                case .completed:
                    if viewModel.providerPastJobs.isEmpty {
                        EmptyStateCard(
                            systemImage: "tray",
                            title: Strings.copy(en: "No completed or past jobs yet", ur: "ابھی کوئی مکمل کام نہیں", viewModel.language),
                            subtitle: Strings.copy(en: "Completed and awaiting-confirmation jobs appear here.", ur: "مکمل شدہ کام یہاں نظر آئیں گے۔", viewModel.language),
                            language: viewModel.language
                        )
                    } else {
                        ForEach(viewModel.providerPastJobs) { job in
                            jobRowCard(job)
                        }
                    }

                case .today, .upcoming, .active:
                    let list: [ServiceRequest] = {
                        switch viewModel.providerJobsFilter {
                        case .today: return todayJobs
                        case .upcoming: return upcomingJobs
                        default: return activeJobs
                        }
                    }()
                    if list.isEmpty {
                        EmptyStateCard(
                            systemImage: "briefcase",
                            title: Strings.copy(en: "No jobs in this schedule view", ur: "اس شیڈول میں کوئی کام نہیں", viewModel.language),
                            subtitle: Strings.copy(en: "Accepted visits appear here and on your Work tab.", ur: "قبول شدہ کام یہاں اور ورک ٹیب پر نظر آئیں گے۔", viewModel.language),
                            language: viewModel.language
                        )
                    } else {
                        ForEach(list) { job in
                            jobRowCard(job)
                        }
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .navigationTitle(Strings.get("nav_jobs", viewModel.language))
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await viewModel.refreshAllData() }
    }

    private func filterChip(_ filter: ProviderJobsFilter, _ label: String) -> some View {
        let sel = viewModel.providerJobsFilter == filter
        return Button {
            HomEaseHaptics.selection()
            viewModel.providerJobsFilter = filter
        } label: {
            Text(label)
                .font(HomEaseFont.ui(12, weight: .bold, language: viewModel.language))
                .foregroundStyle(sel ? .white : HomEaseColors.quiet)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                .clipShape(Capsule())
        }
    }

    private func jobRowCard(_ job: ServiceRequest) -> some View {
        ConciergeCard {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(job.serviceTitle)
                        .font(HomEaseFont.ui(15.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.ink)
                    Spacer()
                    Text("Rs \(job.agreedPriceRs > 0 ? job.agreedPriceRs : job.budgetRs)")
                        .font(HomEaseFont.display(17, weight: .medium))
                        .foregroundStyle(HomEaseColors.pine)
                }
                Text("\(job.customerName) · \(job.cityArea)")
                    .font(HomEaseFont.ui(12.5, weight: .medium))
                    .foregroundStyle(HomEaseColors.quiet)
                ServiceLifecycleTimeline(
                    status: job.status,
                    bookingType: job.bookingType,
                    quotedRepairPriceRs: job.quotedRepairPriceRs,
                    quoteApprovedAt: job.quoteApprovedAt,
                    language: viewModel.language
                )
            }
        }
    }
}
