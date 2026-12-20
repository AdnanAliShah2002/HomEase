import SwiftUI

struct RootContentView: View {
    @StateObject private var viewModel = HomEaseViewModel()
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        ZStack(alignment: .top) {
            Group {
                switch viewModel.destination {
                case .splash:
                    SplashView(viewModel: viewModel)
                case .languageSelect:
                    LanguageSelectView(viewModel: viewModel)
                case .roleSelect:
                    RoleSelectView(viewModel: viewModel)
                case .authChoice:
                    AuthChoiceView(viewModel: viewModel)
                case .phoneEntry:
                    PhoneEntryView(viewModel: viewModel)
                case .otpVerification:
                    OtpVerificationView(viewModel: viewModel)
                case .customerRegistration:
                    CustomerRegistrationView(viewModel: viewModel)
                case .providerRegistration:
                    ProviderRegistrationView(viewModel: viewModel)
                case .customerHome:
                    CustomerTabContainerView(viewModel: viewModel)
                case .providerHome:
                    ProviderTabContainerView(viewModel: viewModel)
                }
            }
            .environment(\.layoutDirection, viewModel.language.layoutDirection)

            if let banner = viewModel.inAppBanner {
                Button {
                    let targetId = banner.jobId
                    viewModel.inAppBanner = nil
                    let pool = viewModel.activeRole == .provider ? viewModel.providerAssignedJobs : viewModel.customerRequests
                    if let job = pool.first(where: { $0.id == targetId }) {
                        viewModel.openChat(for: job)
                    }
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "message.badge.filled.fill")
                            .foregroundStyle(.white)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(banner.senderName)
                                .font(HomEaseFont.ui(13, weight: .bold))
                                .foregroundStyle(.white)
                            Text(banner.messageText)
                                .font(HomEaseFont.ui(12, weight: .medium))
                                .foregroundStyle(.white.opacity(0.88))
                                .lineLimit(1)
                        }
                        Spacer()
                    }
                    .padding(12)
                    .background(HomEaseColors.pine)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                }
            }
        }
        .sheet(item: $viewModel.incomingCall) { info in
            IncomingCallSheet(viewModel: viewModel, info: info)
        }
        .fullScreenCover(isPresented: $viewModel.isShowingInCallSheet) {
            InCallView(viewModel: viewModel)
        }
        .alert(
            Strings.copy(en: "Session Expired", ur: "سیشن ختم ہو گیا", viewModel.language),
            isPresented: Binding(
                get: { viewModel.sessionExpiredMessage != nil },
                set: { if !$0 { viewModel.sessionExpiredMessage = nil } }
            )
        ) {
            Button(Strings.get("sign_in_cta", viewModel.language)) {
                viewModel.confirmSessionExpiredSignIn()
            }
        } message: {
            Text(viewModel.sessionExpiredMessage ?? "")
        }
        .preferredColorScheme(.light)
        .onChange(of: scenePhase) { _, next in
            viewModel.handleScenePhaseChange(isForeground: next == .active)
        }
    }
}
