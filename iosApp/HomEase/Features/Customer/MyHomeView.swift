import SwiftUI

struct MyHomeView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var editingJob: ServiceRequest?
    @State private var assetInput: String = ""
    @State private var isSavingAsset: Bool = false

    private var completedJobs: [ServiceRequest] {
        viewModel.customerRequests
            .filter { $0.status == .completed }
            .sorted { ($0.completedAt ?? $0.createdAt) > ($1.completedAt ?? $1.createdAt) }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text(Strings.get("my_home_subtitle", viewModel.language))
                    .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)

                let assets = HomeMemoryEngine.groupAssets(completedJobs: completedJobs)

                if completedJobs.isEmpty {
                    EmptyStateCard(
                        systemImage: "house.and.flag",
                        title: Strings.get("my_home_empty_title", viewModel.language),
                        subtitle: Strings.get("my_home_empty_sub", viewModel.language),
                        language: viewModel.language
                    )
                } else {
                    if !assets.isEmpty {
                        Text(Strings.get("my_home_assets_section", viewModel.language))
                            .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)

                        ForEach(assets) { asset in
                            ConciergeCard {
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack {
                                        CategoryVectorEmblem(categoryId: asset.categoryId, size: 28)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(asset.assetName)
                                                .font(HomEaseFont.ui(16, weight: .bold))
                                                .foregroundStyle(HomEaseColors.ink)
                                            Text("\(asset.visits.count) \(Strings.copy(en: "recorded visit(s)", ur: "ریکارڈ شدہ وزٹس", viewModel.language)) · \(HomeMemoryEngine.formatShortDate(asset.latestVisit.completedAt ?? asset.latestVisit.createdAt))")
                                                .font(HomEaseFont.ui(12.5, weight: .medium))
                                                .foregroundStyle(HomEaseColors.quiet)
                                        }
                                        Spacer()
                                    }

                                    Button {
                                        viewModel.openRequestFlow(
                                            categoryId: asset.categoryId,
                                            problemDraft: "Follow-up for \(asset.assetName): ",
                                            assetDraft: asset.assetName
                                        )
                                    } label: {
                                        Text(Strings.get("my_home_request_followup", viewModel.language))
                                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                                            .foregroundStyle(HomEaseColors.pine)
                                            .padding(.horizontal, 14)
                                            .padding(.vertical, 8)
                                            .background(HomEaseColors.pineSoft)
                                            .clipShape(Capsule())
                                    }
                                }
                            }
                        }
                    }

                    Text(Strings.get("my_home_records_section", viewModel.language))
                        .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)

                    ForEach(completedJobs) { job in
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text(job.serviceTitle)
                                        .font(HomEaseFont.ui(15, weight: .bold, language: viewModel.language))
                                    Spacer()
                                    Text("Rs \(job.agreedPriceRs > 0 ? job.agreedPriceRs : job.budgetRs)")
                                        .font(HomEaseFont.ui(14, weight: .extrabold))
                                        .foregroundStyle(HomEaseColors.pine)
                                }
                                Text("\(HomeMemoryEngine.formatShortDate(job.completedAt ?? job.createdAt)) · \(job.selectedProviderName ?? "Technician")")
                                    .font(HomEaseFont.ui(12.5, weight: .medium))
                                    .foregroundStyle(HomEaseColors.quiet)

                                HStack {
                                    Text(job.assetName.isEmpty ? Strings.copy(en: "Untagged fixture", ur: "نامزد نہیں", viewModel.language) : job.assetName)
                                        .font(HomEaseFont.ui(12, weight: .semibold))
                                        .foregroundStyle(job.assetName.isEmpty ? HomEaseColors.quiet : HomEaseColors.pine)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(HomEaseColors.tint)
                                        .clipShape(Capsule())

                                    Spacer()

                                    Button {
                                        assetInput = job.assetName
                                        editingJob = job
                                    } label: {
                                        Text(job.assetName.isEmpty ? Strings.get("my_home_link_asset", viewModel.language) : Strings.get("my_home_rename_asset", viewModel.language))
                                            .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                                            .foregroundStyle(HomEaseColors.peachText)
                                    }
                                }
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
        .navigationTitle(Strings.get("my_home_title", viewModel.language))
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await viewModel.refreshAllData() }
        .alert(Strings.copy(en: "Tag Household Asset", ur: "گھریلو آلہ منسلک کریں", viewModel.language), isPresented: Binding(
            get: { editingJob != nil },
            set: { if !$0 { editingJob = nil } }
        )) {
            TextField("e.g. Bedroom AC, Kitchen Sink", text: $assetInput)
            Button(Strings.get("save", viewModel.language)) {
                if let job = editingJob {
                    isSavingAsset = true
                    Task {
                        _ = await viewModel.updateJobAsset(jobId: job.id, assetName: assetInput)
                        isSavingAsset = false
                    }
                }
                editingJob = nil
            }
            Button(Strings.get("cancel", viewModel.language), role: .cancel) { editingJob = nil }
        }
    }
}
