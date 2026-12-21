import SwiftUI

struct ProviderJobsView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                ConciergeCard(background: HomEaseColors.pine) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(Strings.copy(en: "Completed Agreed Value", ur: "مکمل شدہ طے رقم", viewModel.language))
                                    .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                                    .foregroundStyle(.white.opacity(0.8))
                                Text("Rs \(viewModel.providerDashboardSummary?.earnings.completedAgreedValueRs ?? viewModel.providerTotalEarnedRs)")
                                    .font(HomEaseFont.display(26, weight: .extrabold))
                                    .foregroundStyle(.white)
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                Text("\(viewModel.providerAssignedJobs.filter { $0.status == .completed }.count)")
                                    .font(HomEaseFont.display(24, weight: .extrabold))
                                    .foregroundStyle(HomEaseColors.peach)
                                Text(Strings.copy(en: "Completed", ur: "مکمل کام", viewModel.language))
                                    .font(HomEaseFont.ui(12, weight: .semibold))
                                    .foregroundStyle(.white.opacity(0.8))
                            }
                        }
                        Text(Strings.copy(en: "Agreed booking values only; in-app cash settlement is not tracked.", ur: "طے شدہ بکنگ رقم؛ ایپ میں نقد ادائیگی کی تصدیق شامل نہیں۔", viewModel.language))
                            .font(HomEaseFont.ui(11, weight: .medium, language: viewModel.language))
                            .foregroundStyle(.white.opacity(0.75))
                    }
                }

                if viewModel.providerPastJobs.isEmpty {
                    EmptyStateCard(
                        systemImage: "tray",
                        title: Strings.copy(en: "No completed or past jobs yet", ur: "ابھی کوئی مکمل کام نہیں", viewModel.language),
                        subtitle: Strings.copy(en: "Completed and awaiting-confirmation jobs appear here.", ur: "مکمل شدہ کام یہاں نظر آئیں گے۔", viewModel.language),
                        language: viewModel.language
                    )
                } else {
                    ForEach(viewModel.providerPastJobs) { job in
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text(job.serviceTitle)
                                        .font(HomEaseFont.ui(15.5, weight: .bold))
                                    Spacer()
                                    Text("Rs \(job.agreedPriceRs > 0 ? job.agreedPriceRs : job.budgetRs)")
                                        .font(HomEaseFont.ui(14.5, weight: .extrabold))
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
}
