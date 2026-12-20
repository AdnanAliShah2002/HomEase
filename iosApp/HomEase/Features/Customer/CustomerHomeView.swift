import SwiftUI

struct CustomerHomeView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var problemDraft: String = ""
    @State private var clarificationQuestion: String?
    @State private var clarificationAnswer: String = ""
    @State private var isAnalyzing: Bool = false
    @State private var intakeError: String?
    @State private var hazardNotice: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                headerBar

                if viewModel.isOfflineBannerVisible {
                    OfflineStatusBanner(
                        language: viewModel.language,
                        isRetrying: viewModel.isRetryingConnection
                    ) {
                        Task { await viewModel.retryConnection() }
                    }
                }

                if viewModel.isGuestMode || !viewModel.isAuthenticated {
                    GuestNoticeBanner(language: viewModel.language) {
                        viewModel.promptSignIn()
                    }
                }

                if let activeJob = viewModel.activeCustomerJob {
                    activeVisitHeroCard(activeJob)
                } else {
                    atmosphericConciergeHero
                }

                if let latestDone = viewModel.latestCompletedCustomerJob, viewModel.activeCustomerJob == nil {
                    followUpBanner(latestDone)
                }

                disciplinesSection
            }
            .padding(.horizontal, 18)
            .padding(.bottom, 28)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .refreshable {
            await viewModel.refreshAllData()
        }
    }

    private var headerBar: some View {
        HStack {
            HomeaseHeaderLogo(language: viewModel.language)
            Spacer()
            Button {
                viewModel.toggleLanguage()
            } label: {
                Text(viewModel.language == .english ? "اردو" : "EN")
                    .font(HomEaseFont.ui(12.5, weight: .bold))
                    .foregroundStyle(HomEaseColors.pine)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(HomEaseColors.pineSoft)
                    .clipShape(Capsule())
            }
        }
        .padding(.top, 8)
    }

    private var atmosphericConciergeHero: some View {
        VStack(alignment: .leading, spacing: 0) {
            ZStack(alignment: .bottomLeading) {
                Color.clear
                    .frame(height: 196)
                    .overlay(
                        Image("he_room")
                            .resizable()
                            .scaledToFill()
                    )
                    .clipped()

                LinearGradient(
                    colors: [.clear, HomEaseColors.pineDark.opacity(0.84)],
                    startPoint: .top,
                    endPoint: .bottom
                )

                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("home_hero_eyebrow", viewModel.language))
                        .font(HomEaseFont.ui(11.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.peachSoft)
                        .textCase(.uppercase)

                    Text(Strings.get("home_hero_title", viewModel.language))
                        .font(HomEaseFont.display(25, weight: .extrabold, language: viewModel.language))
                        .foregroundStyle(.white)
                }
                .padding(18)
            }

            VStack(alignment: .leading, spacing: 12) {
                Text(Strings.get("home_hero_subtitle", viewModel.language))
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)

                HStack(alignment: .bottom, spacing: 10) {
                    TextField(
                        Strings.copy(
                            en: "Bedroom ka AC thanda nahi kar raha, kal aa sakte hain?",
                            ur: "بیڈروم کا اے سی ٹھنڈا نہیں کر رہا، کل آ سکتے ہیں؟",
                            viewModel.language
                        ),
                        text: $problemDraft,
                        axis: .vertical
                    )
                    .accessibilityIdentifier("home_composer_input")
                    .lineLimit(2...4)
                    .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                    .padding(12)
                    .background(HomEaseColors.paper)
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .stroke(HomEaseColors.hairline, lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                    Button {
                        analyzeProblem()
                    } label: {
                        Group {
                            if isAnalyzing {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: "arrow.forward")
                                    .font(.system(size: 17, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                        .frame(width: 46, height: 46)
                        .background(problemDraft.trimmingCharacters(in: .whitespacesAndNewlines).count >= 3 ? HomEaseColors.peach : HomEaseColors.peachDisabled)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .disabled(isAnalyzing || problemDraft.trimmingCharacters(in: .whitespacesAndNewlines).count < 3)
                    .accessibilityIdentifier("home_composer_send")
                }

                if let question = clarificationQuestion {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(question)
                            .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                        HStack(spacing: 8) {
                            TextField(Strings.copy(en: "Reply briefly...", ur: "مختصر جواب دیں...", viewModel.language), text: $clarificationAnswer)
                                .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                                .padding(10)
                                .background(HomEaseColors.paper)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                            Button(Strings.get("confirm", viewModel.language)) {
                                analyzeProblem()
                            }
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 10)
                            .background(HomEaseColors.pine)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                    .padding(12)
                    .background(HomEaseColors.pineSoft.opacity(0.6))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                if let hazardNotice {
                    HStack(alignment: .top, spacing: 8) {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .foregroundStyle(HomEaseColors.cedarAmber)
                        Text(hazardNotice)
                            .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                    }
                    .padding(12)
                    .background(HomEaseColors.cedarAmberContainer)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                if let intakeError {
                    Text(intakeError)
                        .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                }
            }
            .padding(16)
            .background(HomEaseColors.card)
        }
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(HomEaseColors.hairline, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    private func activeVisitHeroCard(_ job: ServiceRequest) -> some View {
        ConciergeCard(background: HomEaseColors.pine, borderColor: HomEaseColors.pineDark) {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text(Strings.copy(en: "ACTIVE VISIT", ur: "جاری سروس", viewModel.language))
                        .font(HomEaseFont.ui(11, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.peachSoft)
                    Spacer()
                    BookingModelBadge(bookingType: job.bookingType, language: viewModel.language)
                }

                Text(job.serviceTitle)
                    .font(HomEaseFont.display(22, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(.white)

                if let prov = job.selectedProviderName {
                    Text("\(Strings.copy(en: "Specialist:", ur: "ماہر:", viewModel.language)) \(prov)")
                        .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(.white.opacity(0.88))
                } else {
                    Text(Strings.copy(en: "Matching nearby specialists…", ur: "قریبی ماہرین تلاش کیے جا رہے ہیں…", viewModel.language))
                        .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(.white.opacity(0.88))
                }

                HStack(spacing: 10) {
                    Button {
                        if job.status == .searching {
                            viewModel.activeLiveRequest = job
                            viewModel.startWatchingOffers(for: job.id)
                            viewModel.isShowingRequestFlow = true
                        } else if job.status == .onTheWay || job.status == .arrived {
                            viewModel.openTracking(for: job)
                        } else {
                            viewModel.customerTab = .activity
                        }
                    } label: {
                        Text(job.status == .searching
                             ? Strings.copy(en: "View Offers", ur: "آفرز دیکھیں", viewModel.language)
                             : (job.status == .onTheWay || job.status == .arrived)
                             ? Strings.copy(en: "Live Map", ur: "لائیو نقشہ", viewModel.language)
                             : Strings.copy(en: "Open Activity", ur: "سرگرمی دیکھیں", viewModel.language))
                        .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(.white)
                        .clipShape(Capsule())
                    }

                    if job.status.isInField {
                        Button {
                            viewModel.openChat(for: job)
                        } label: {
                            Label(Strings.copy(en: "Chat", ur: "چیٹ", viewModel.language), systemImage: "message.fill")
                                .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 10)
                                .background(.white.opacity(0.16))
                                .clipShape(Capsule())
                        }
                    }
                }
            }
        }
    }

    private func followUpBanner(_ job: ServiceRequest) -> some View {
        Button {
            let label = job.assetName.isEmpty ? job.serviceTitle : job.assetName
            viewModel.openRequestFlow(
                categoryId: job.categoryId,
                problemDraft: "Follow-up for \(label): ",
                assetDraft: job.assetName
            )
        } label: {
            ConciergeCard(background: HomEaseColors.tint) {
                HStack(spacing: 12) {
                    CategoryVectorEmblem(categoryId: job.categoryId, size: 28)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(Strings.copy(en: "Need a follow-up visit?", ur: "فالو اپ وزٹ درکار ہے؟", viewModel.language))
                            .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(job.assetName.isEmpty ? job.serviceTitle : job.assetName)
                            .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                    Spacer()
                    Image(systemName: "chevron.forward")
                        .foregroundStyle(HomEaseColors.pine)
                }
            }
        }
    }

    private var disciplinesSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(Strings.get("home_secondary_verticals", viewModel.language))
                .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                ForEach(ServiceCatalog.categories) { cat in
                    Button {
                        viewModel.openRequestFlow(categoryId: cat.id)
                    } label: {
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 10) {
                                CategoryVectorEmblem(categoryId: cat.id, size: 32)
                                Text(cat.localizedName(viewModel.language))
                                    .font(HomEaseFont.ui(15, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                    .multilineTextAlignment(.leading)
                                Text("Rs \(cat.priceMin)–\(cat.priceMax)")
                                    .font(HomEaseFont.ui(12, weight: .semibold))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                        }
                    }
                }
            }
        }
    }

    private func analyzeProblem() {
        let trimmed = problemDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 3 else { return }
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        isAnalyzing = true
        intakeError = nil
        hazardNotice = nil

        let mem = HomeMemoryEngine.buildMemoryContextForAI(history: viewModel.customerRequests)
        let answer = clarificationQuestion != nil ? clarificationAnswer.trimmingCharacters(in: .whitespacesAndNewlines) : nil

        Task {
            let result = await CategoryDetectionService.detectCategory(
                description: trimmed,
                clarificationAnswer: answer,
                memoryContext: mem,
                authToken: HomEaseSupabaseClient.shared.getSession()?.accessToken
            )
            self.isAnalyzing = false
            self.hazardNotice = result.safetyNotice

            if !result.supported {
                self.intakeError = result.unsupportedReason
                    ?? Strings.copy(en: "Choose one of the four services below.", ur: "نیچے دی گئی خدمات میں سے انتخاب کریں۔", viewModel.language)
            } else if answer == nil && result.needsClarification, let q = result.clarificationQuestion {
                self.clarificationQuestion = q
            } else {
                let fullProblem = answer?.isEmpty == false ? "\(trimmed) — \(answer!)" : trimmed
                self.clarificationQuestion = nil
                self.clarificationAnswer = ""
                viewModel.openRequestFlow(
                    categoryId: result.categoryId,
                    problemDraft: fullProblem,
                    assetDraft: result.assetName ?? "",
                    aiResult: result
                )
            }
        }
    }
}
