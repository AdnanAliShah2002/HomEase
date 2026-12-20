import SwiftUI

struct CustomerHomeView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var problemDraft: String = ""
    @State private var clarificationQuestion: String?
    @State private var clarificationAnswer: String = ""
    @State private var isAnalyzing: Bool = false
    @State private var intakeError: String?
    @State private var hazardNotice: String?

    private var canSubmitDraft: Bool {
        problemDraft.trimmingCharacters(in: .whitespacesAndNewlines).count >= 3 && !isAnalyzing
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if viewModel.isOfflineBannerVisible {
                    OfflineStatusBanner(
                        language: viewModel.language,
                        isRetrying: viewModel.isRetryingConnection
                    ) {
                        Task { await viewModel.retryConnection() }
                    }
                }

                if let activeJob = viewModel.activeCustomerJob {
                    activeVisitHeroCard(activeJob)
                } else {
                    conciergeComposerSection
                }

                if let awaitingJob = viewModel.customerAwaitingRatingJob, viewModel.activeCustomerJob == nil {
                    Button {
                        viewModel.customerTab = .activity
                    } label: {
                        ConciergeCard(background: HomEaseColors.cedarAmberContainer, borderColor: HomEaseColors.cedarAmber.opacity(0.35)) {
                            HStack(spacing: 12) {
                                Image(systemName: "star.bubble.fill")
                                    .font(.system(size: 22))
                                    .foregroundStyle(HomEaseColors.cedarAmber)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(awaitingJob.status == .awaitingCustomerConfirmation
                                         ? Strings.copy(en: "Confirm completion & rate", ur: "کام مکمل ہونے کی تصدیق اور ریٹنگ", viewModel.language)
                                         : Strings.copy(en: "Rate your completed visit", ur: "اپنے مکمل کام کو ریٹنگ دیں", viewModel.language))
                                        .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                        .foregroundStyle(HomEaseColors.ink)
                                    Text(awaitingJob.serviceTitle)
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

                if let latestDone = viewModel.latestCompletedCustomerJob, viewModel.activeCustomerJob == nil {
                    followUpBanner(latestDone)
                }

                disciplinesSection
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 24)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(HomEaseColors.paper.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                HomeaseHeaderLogo(language: viewModel.language, markSize: 24)
            }
            ToolbarItem(placement: .topBarTrailing) {
                ConciergeGlassContainer(spacing: 8) {
                    HStack(spacing: 8) {
                        if viewModel.isGuestMode || !viewModel.isAuthenticated {
                            Button {
                                HomEaseHaptics.selection()
                                viewModel.promptSignIn()
                            } label: {
                                Label(Strings.get("sign_in_cta", viewModel.language), systemImage: "person.crop.circle")
                                    .labelStyle(.titleAndIcon)
                                    .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.pine)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .conciergeGlass(in: Capsule(), interactive: true)
                            }
                            .accessibilityIdentifier("home_guest_signin_btn")
                        }

                        Button {
                            HomEaseHaptics.selection()
                            HomEaseMotion.animateIfAllowed(reduceMotion) {
                                viewModel.toggleLanguage()
                            }
                        } label: {
                            Text(viewModel.language == .english ? "اردو" : "EN")
                                .font(HomEaseFont.ui(12.5, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 6)
                                .conciergeGlass(in: Capsule(), tint: HomEaseColors.pineSoft.opacity(0.65), interactive: true)
                        }
                        .accessibilityLabel(viewModel.language == .english ? "Switch to Urdu" : "Switch to English")
                    }
                }
            }
        }
        .refreshable {
            await viewModel.refreshAllData()
        }
    }

    private var conciergeComposerSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(Strings.get("home_hero_eyebrow", viewModel.language))
                    .font(HomEaseFont.ui(11, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.peachText)
                    .tracking(0.8)

                Text(Strings.get("home_hero_title", viewModel.language))
                    .font(HomEaseFont.display(25, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                    .fixedSize(horizontal: false, vertical: true)

                Text(Strings.get("home_hero_subtitle", viewModel.language))
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.quiet)
                    .fixedSize(horizontal: false, vertical: true)
            }

            ConciergeCard(background: HomEaseColors.card) {
                VStack(alignment: .leading, spacing: 12) {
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
                    .lineLimit(3...5)
                    .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                    .padding(12)
                    .background(HomEaseColors.paper)
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .stroke(HomEaseColors.hairline, lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                    HStack(spacing: 10) {
                        HStack(spacing: 6) {
                            Image(systemName: "sparkles")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(HomEaseColors.peachText)
                            Text(Strings.copy(
                                en: "English · اردو · Roman Urdu",
                                ur: "انگریزی · اردو · رومن اردو",
                                viewModel.language
                            ))
                            .font(HomEaseFont.ui(11.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                            .lineLimit(1)
                        }

                        Spacer(minLength: 4)

                        Button {
                            analyzeProblem()
                        } label: {
                            Group {
                                if isAnalyzing {
                                    ProgressView()
                                        .tint(.white)
                                } else {
                                    Image(systemName: "arrow.up")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(.white)
                                }
                            }
                            .frame(width: 40, height: 40)
                            .conciergeGlass(
                                in: Circle(),
                                tint: canSubmitDraft ? HomEaseColors.pine : HomEaseColors.stone,
                                interactive: canSubmitDraft,
                                fallbackColor: canSubmitDraft ? HomEaseColors.pine : HomEaseColors.stone
                            )
                        }
                        .disabled(!canSubmitDraft)
                        .accessibilityIdentifier("home_composer_send")
                        .accessibilityLabel(Strings.copy(en: "Analyze problem", ur: "مسئلہ سمجھیں", viewModel.language))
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
                        .transition(.opacity.combined(with: .move(edge: .top)))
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

                    HStack(spacing: 8) {
                        Button {
                            HomEaseHaptics.selection()
                            let draft = problemDraft.trimmingCharacters(in: .whitespacesAndNewlines)
                            if draft.count >= 3 {
                                problemDraft = ""
                                viewModel.openConcierge(initialPrompt: draft)
                            } else {
                                viewModel.openConcierge()
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "bubble.left.and.text.bubble.right.fill")
                                    .font(.system(size: 13))
                                Text(
                                    !viewModel.conciergeMessages.isEmpty
                                        ? Strings.copy(en: "Resume Concierge", ur: "گفتگو جاری رکھیں", viewModel.language)
                                        : Strings.copy(en: "Open HomEase Concierge", ur: "ہوم ایز کنسیئرج کھولیں", viewModel.language)
                                )
                                .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                                Spacer()
                                Image(systemName: "chevron.forward")
                                    .font(.system(size: 11, weight: .semibold))
                            }
                            .foregroundStyle(HomEaseColors.pine)
                            .padding(11)
                            .background(HomEaseColors.pineSoft.opacity(0.5))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        .accessibilityIdentifier("open_concierge_chat_btn")

                        Button {
                            HomEaseHaptics.impact(.light)
                            viewModel.openConcierge(startListeningImmediately: true)
                        } label: {
                            Image(systemName: "mic.fill")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                                .frame(width: 42, height: 42)
                                .background(HomEaseColors.pineSoft)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        .accessibilityIdentifier("open_voice_concierge_btn")
                        .accessibilityLabel(Strings.copy(en: "Talk to HomEase Concierge", ur: "آواز سے بات کریں", viewModel.language))
                    }
                }
            }
        }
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
                        HomEaseHaptics.selection()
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
                            HomEaseHaptics.selection()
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
            HomEaseHaptics.selection()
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
        VStack(alignment: .leading, spacing: 10) {
            Text(Strings.get("home_secondary_verticals", viewModel.language))
                .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            LazyVGrid(
                columns: [
                    GridItem(.flexible(minimum: 0), spacing: 10),
                    GridItem(.flexible(minimum: 0), spacing: 10)
                ],
                spacing: 10
            ) {
                ForEach(ServiceCatalog.categories) { cat in
                    Button {
                        HomEaseHaptics.selection()
                        viewModel.openRequestFlow(categoryId: cat.id)
                    } label: {
                        VStack(alignment: .leading, spacing: 6) {
                            HStack(spacing: 8) {
                                CategoryVectorEmblem(categoryId: cat.id, size: 24)
                                Spacer(minLength: 0)
                                Image(systemName: "chevron.forward")
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundStyle(HomEaseColors.subtle)
                            }
                            Text(cat.localizedName(viewModel.language))
                                .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                                .multilineTextAlignment(.leading)
                                .lineLimit(2)
                                .minimumScaleFactor(0.9)
                            Text("Rs \(cat.priceMin)–\(cat.priceMax)")
                                .font(HomEaseFont.ui(11.5, weight: .semibold))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(HomEaseColors.card)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .stroke(HomEaseColors.hairline, lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                }
            }
        }
    }

    private func analyzeProblem() {
        let trimmed = problemDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 3 else { return }
        if viewModel.isAuthenticated && !viewModel.isGuestMode && clarificationQuestion == nil {
            UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
            problemDraft = ""
            viewModel.openConcierge(initialPrompt: trimmed)
            return
        }
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        HomEaseHaptics.impact(.light)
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
                HomEaseHaptics.notify(.warning)
                self.intakeError = result.unsupportedReason
                    ?? Strings.copy(en: "Choose one of the four services below.", ur: "نیچے دی گئی خدمات میں سے انتخاب کریں۔", viewModel.language)
            } else if answer == nil && result.needsClarification, let q = result.clarificationQuestion {
                HomEaseMotion.animateIfAllowed(reduceMotion) {
                    self.clarificationQuestion = q
                }
            } else {
                let fullProblem = answer?.isEmpty == false ? "\(trimmed) — \(answer!)" : trimmed
                self.clarificationQuestion = nil
                self.clarificationAnswer = ""
                HomEaseHaptics.notify(.success)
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
