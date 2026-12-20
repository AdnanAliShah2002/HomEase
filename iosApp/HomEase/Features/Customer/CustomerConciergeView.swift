import SwiftUI

struct CustomerConciergeView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var inputText: String = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollViewReader { proxy in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            if viewModel.conciergeMessages.isEmpty && viewModel.conciergeStreamingText.isEmpty {
                                welcomeSuggestions
                            }

                            ForEach(viewModel.conciergeMessages) { msg in
                                messageRow(msg)
                                    .id(msg.id)
                            }

                            if !viewModel.conciergeStreamingText.isEmpty || viewModel.isConciergeBusy {
                                streamingBubble
                                    .id("streaming")
                            }

                            if let draft = viewModel.conciergeDraft,
                               let cat = draft.categoryId, !cat.isEmpty,
                               viewModel.conciergePendingConfirmation == nil {
                                draftCard(draft)
                                    .id("draft_card")
                            }

                            if let conf = viewModel.conciergePendingConfirmation, conf.status == "pending" {
                                confirmationCard(conf)
                                    .id("confirm_\(conf.id)")
                            }
                        }
                        .padding(16)
                    }
                    .onChange(of: viewModel.conciergeMessages.count) { _, _ in
                        if let last = viewModel.conciergeMessages.last {
                            withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                        }
                    }
                }

                if let err = viewModel.conciergeError {
                    HStack(spacing: 8) {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .foregroundStyle(HomEaseColors.madderClay)
                        Text(err)
                            .font(HomEaseFont.ui(12.5, weight: .semibold))
                            .foregroundStyle(HomEaseColors.madderClay)
                        Spacer()
                        Button(Strings.copy(en: "Manual", ur: "دستی بکنگ", viewModel.language)) {
                            dismiss()
                            viewModel.openRequestFlow(categoryId: viewModel.conciergeDraft?.categoryId)
                        }
                        .font(HomEaseFont.ui(12.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                    }
                    .padding(12)
                    .background(HomEaseColors.madderClayContainer)
                }

                Divider()
                HStack(spacing: 10) {
                    TextField(
                        Strings.copy(en: "Ask anything, modify budget/schedule, or check offers…", ur: "مسئلہ لکھیں، آفرز دیکھیں یا وقت تبدیل کریں…", viewModel.language),
                        text: $inputText,
                        axis: .vertical
                    )
                    .lineLimit(1...4)
                    .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                    .padding(11)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .accessibilityIdentifier("concierge_chat_input")

                    let canSend = inputText.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 &&
                        !viewModel.isConciergeBusy && !viewModel.isConciergeConfirming

                    Button {
                        let text = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard text.count >= 2 else { return }
                        inputText = ""
                        viewModel.sendConciergeMessage(text)
                    } label: {
                        Group {
                            if viewModel.isConciergeBusy {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: "arrow.up")
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                        .frame(width: 42, height: 42)
                        .background(canSend ? HomEaseColors.pine : HomEaseColors.stone)
                        .clipShape(Circle())
                    }
                    .disabled(!canSend)
                    .accessibilityIdentifier("concierge_chat_send")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(HomEaseColors.paper)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(viewModel.conciergeStatusText ?? Strings.copy(en: "HomEase Concierge", ur: "ہوم ایز کنسیئرج", viewModel.language))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) { dismiss() }
                        .foregroundStyle(HomEaseColors.pine)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        viewModel.resetConciergeConversation()
                    } label: {
                        Image(systemName: "arrow.counterclockwise")
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                    .disabled(viewModel.isConciergeBusy)
                }
            }
        }
    }

    private var welcomeSuggestions: some View {
        let samples = viewModel.language == .urdu
            ? [
                "میرا اے سی ٹھنڈا نہیں کر رہا، کل شام کاریگر بھیج دیں",
                "میری موجودہ بکنگز دکھائیں",
                "کچن کا نل لیک ہو رہا ہے، بجٹ 1500 ہے"
            ]
            : [
                "Mera AC cooling nahi kar raha, kal shaam technician bhej dein",
                "Show my current bookings and offers",
                "Find me a plumber tomorrow morning under Rs 1500"
            ]
        return VStack(alignment: .leading, spacing: 8) {
            Text(Strings.copy(en: "Ask anything about repairs, quotes, offers, or your home memory", ur: "مرمت، آفرز یا پچھلے ریکارڈ کے بارے میں پوچھیں", viewModel.language))
                .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            ForEach(samples, id: \.self) { s in
                Button {
                    viewModel.sendConciergeMessage(s)
                } label: {
                    Text(s)
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
        }
    }

    @ViewBuilder
    private func messageRow(_ msg: ConciergeMessage) -> some View {
        let isUser = msg.role == "user"
        VStack(alignment: isUser ? .trailing : .leading, spacing: 8) {
            HStack {
                if isUser { Spacer(minLength: 48) }
                Text(msg.content)
                    .font(HomEaseFont.ui(14, weight: .medium, language: viewModel.language))
                    .foregroundStyle(isUser ? .white : HomEaseColors.ink)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(isUser ? HomEaseColors.pine : HomEaseColors.card)
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(isUser ? .clear : HomEaseColors.hairline, lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                if !isUser { Spacer(minLength: 48) }
            }

            if !isUser, let cards = msg.cards {
                if !cards.bookings.isEmpty {
                    ForEach(cards.bookings.prefix(4)) { b in
                        ConciergeCard(background: HomEaseColors.tint) {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(b.serviceTitle).font(HomEaseFont.ui(13.5, weight: .bold))
                                    Text("\(b.status.replacingOccurrences(of: "_", with: " ")) · Rs \(b.agreedPriceRs > 0 ? b.agreedPriceRs : b.budgetRs)")
                                        .font(HomEaseFont.ui(12, weight: .medium))
                                        .foregroundStyle(HomEaseColors.quiet)
                                }
                                Spacer()
                                if b.status.lowercased() == "searching" {
                                    Button(Strings.copy(en: "Offers", ur: "آفرز", viewModel.language)) {
                                        viewModel.sendConciergeMessage("Compare offers for booking \(b.id)")
                                    }
                                    .font(HomEaseFont.ui(12, weight: .bold))
                                    .foregroundStyle(HomEaseColors.pine)
                                }
                            }
                        }
                    }
                }

                if !cards.offers.isEmpty {
                    ForEach(cards.offers.prefix(4)) { o in
                        ConciergeCard(borderColor: o.isRecommended ? HomEaseColors.pine : HomEaseColors.hairline) {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    HStack(spacing: 6) {
                                        Text(o.providerName).font(HomEaseFont.ui(13.5, weight: .bold))
                                        if o.isRecommended {
                                            Text("Recommended")
                                                .font(HomEaseFont.ui(10.5, weight: .bold))
                                                .foregroundStyle(HomEaseColors.pine)
                                        }
                                    }
                                    Text(String(format: "%.1f★ · %.1f km · Rs %d", o.providerRating, o.distanceKm, o.effectivePriceRs))
                                        .font(HomEaseFont.ui(12, weight: .medium))
                                        .foregroundStyle(HomEaseColors.quiet)
                                }
                                Spacer()
                                Button(Strings.copy(en: "Select", ur: "منتخب", viewModel.language)) {
                                    viewModel.sendConciergeMessage("Prepare accepting offer \(o.id) on job \(o.jobId)")
                                }
                                .font(HomEaseFont.ui(12, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                            }
                        }
                    }
                }
            }
        }
    }

    private var streamingBubble: some View {
        HStack {
            HStack(spacing: 8) {
                if viewModel.conciergeStreamingText.isEmpty {
                    ProgressView().tint(HomEaseColors.pine)
                    Text(viewModel.conciergeStatusText ?? Strings.copy(en: "Thinking…", ur: "سوچ رہا ہے…", viewModel.language))
                        .font(HomEaseFont.ui(13.5, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                } else {
                    Text(viewModel.conciergeStreamingText)
                        .font(HomEaseFont.ui(14, weight: .medium))
                        .foregroundStyle(HomEaseColors.ink)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 16))
            Spacer(minLength: 48)
        }
    }

    private func draftCard(_ draft: ConciergeDraftPlan) -> some View {
        ConciergeCard(borderColor: HomEaseColors.pine.opacity(0.4)) {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(Strings.copy(en: "Prepared Service Plan", ur: "تیار سروس منصوبہ", viewModel.language))
                        .font(HomEaseFont.ui(12.5, weight: .bold))
                        .foregroundStyle(HomEaseColors.pine)
                    Spacer()
                    Button(Strings.copy(en: "Edit / Address", ur: "ترمیم / پتہ", viewModel.language)) {
                        dismiss()
                        viewModel.openConciergeDraftInVisitPlan(draft)
                    }
                    .font(HomEaseFont.ui(12, weight: .bold))
                    .foregroundStyle(HomEaseColors.pine)
                }
                Text(draft.specificProblem ?? draft.categoryTitle ?? "Service Request")
                    .font(HomEaseFont.ui(14.5, weight: .semibold))
                let meta = [
                    draft.categoryTitle,
                    draft.preferredScheduleLabel,
                    draft.explicitBudgetRs.map { "Max Rs \($0)" },
                    draft.bookingType?.replacingOccurrences(of: "_", with: " ")
                ].compactMap { $0 }.joined(separator: " · ")
                if !meta.isEmpty {
                    Text(meta)
                        .font(HomEaseFont.ui(12, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                }
                if let safety = draft.safetyNotice, !safety.isEmpty {
                    Text(safety)
                        .font(HomEaseFont.ui(12, weight: .semibold))
                        .padding(8)
                        .background(HomEaseColors.cedarAmberContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
        }
    }

    private func confirmationCard(_ card: ConciergeConfirmationCard) -> some View {
        ConciergeCard(borderColor: HomEaseColors.pine) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Image(systemName: "checkmark.shield.fill")
                        .foregroundStyle(HomEaseColors.pine)
                    Text(card.title)
                        .font(HomEaseFont.ui(15, weight: .bold))
                    Spacer()
                    if let amt = card.primaryAmountRs {
                        Text("Rs \(amt)")
                            .font(HomEaseFont.ui(15.5, weight: .extrabold))
                            .foregroundStyle(HomEaseColors.pine)
                    }
                }
                ForEach(card.summaryLines, id: \.self) { line in
                    Text(line)
                        .font(HomEaseFont.ui(13, weight: .medium))
                        .foregroundStyle(HomEaseColors.quiet)
                }
                if !viewModel.conciergeActionsEnabled {
                    Text(Strings.copy(en: "AI action execution is temporarily paused by operations.", ur: "انتظامیہ کی جانب سے خودکار کارروائی عارضی طور پر معطل ہے۔", viewModel.language))
                        .font(HomEaseFont.ui(12, weight: .semibold))
                        .padding(8)
                        .background(HomEaseColors.cedarAmberContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
                HStack(spacing: 10) {
                    if card.actionName == "submit_service_request", let draft = viewModel.conciergeDraft {
                        SecondaryPillButton(title: Strings.copy(en: "Edit Plan", ur: "ترمیم", viewModel.language), language: viewModel.language) {
                            dismiss()
                            viewModel.openConciergeDraftInVisitPlan(draft)
                        }
                    }
                    PrimaryCTAButton(
                        title: Strings.copy(en: "Confirm & Proceed", ur: "تصدیق کریں", viewModel.language),
                        language: viewModel.language,
                        isLoading: viewModel.isConciergeConfirming,
                        isDisabled: !viewModel.conciergeActionsEnabled
                    ) {
                        viewModel.confirmConciergeAction(card)
                    }
                    .accessibilityIdentifier("concierge_confirm_action_btn")
                }
            }
        }
        .accessibilityIdentifier("concierge_confirmation_card")
    }
}
