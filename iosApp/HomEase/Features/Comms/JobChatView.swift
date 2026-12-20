import SwiftUI

struct JobChatView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let job: ServiceRequest
    @State private var messageText: String = ""

    private var currentUserId: String {
        HomEaseSupabaseClient.shared.getSession()?.userId ?? ""
    }

    private var peerName: String {
        viewModel.activeRole == .provider ? job.customerName : (job.selectedProviderName ?? "Specialist")
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 10) {
                            if viewModel.chatMessages.isEmpty {
                                Text(Strings.copy(
                                    en: "Messages are synced in real time for this booking.",
                                    ur: "اس بکنگ کے پیغامات لائیو سنک ہوتے ہیں۔",
                                    viewModel.language
                                ))
                                .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                                .padding(.top, 40)
                            }
                            ForEach(viewModel.chatMessages) { msg in
                                let isMine = msg.senderId == currentUserId || msg.senderType == viewModel.activeRole.wireValue
                                HStack {
                                    if isMine { Spacer(minLength: 48) }
                                    VStack(alignment: isMine ? .trailing : .leading, spacing: 3) {
                                        Text(msg.message)
                                            .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                                            .foregroundStyle(isMine ? .white : HomEaseColors.ink)
                                            .padding(.horizontal, 14)
                                            .padding(.vertical, 10)
                                            .background(isMine ? HomEaseColors.pine : HomEaseColors.card)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                                    .stroke(isMine ? Color.clear : HomEaseColors.hairline, lineWidth: 1)
                                            )
                                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                                    }
                                    if !isMine { Spacer(minLength: 48) }
                                }
                                .id(msg.id)
                            }
                        }
                        .padding(16)
                    }
                    .onChange(of: viewModel.chatMessages.count) { _, _ in
                        if let lastId = viewModel.chatMessages.last?.id {
                            withAnimation { proxy.scrollTo(lastId, anchor: .bottom) }
                        }
                    }
                }

                Divider()

                HStack(spacing: 10) {
                    TextField(Strings.copy(en: "Message \(peerName)...", ur: "پیغام لکھیں...", viewModel.language), text: $messageText)
                        .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                        .padding(12)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 20))

                    Button {
                        let draft = messageText
                        messageText = ""
                        viewModel.sendChatMessage(draft)
                    } label: {
                        Image(systemName: "arrow.up.circle.fill")
                            .font(.system(size: 34))
                            .foregroundStyle(messageText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? HomEaseColors.stone : HomEaseColors.pine)
                    }
                    .disabled(messageText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                .padding(12)
                .background(HomEaseColors.paper)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle(peerName)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", viewModel.language)) {
                        viewModel.closeChat()
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        viewModel.initiateVoiceCall(for: job)
                    } label: {
                        Image(systemName: "phone.fill")
                            .foregroundStyle(HomEaseColors.pine)
                    }
                }
            }
        }
    }
}
