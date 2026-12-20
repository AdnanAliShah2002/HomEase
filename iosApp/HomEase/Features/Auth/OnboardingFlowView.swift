import SwiftUI
import Combine

struct SplashView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    private var isStartupPending: Bool {
        viewModel.startupState == .loading || viewModel.startupState == .slowLoading
    }

    var body: some View {
        ZStack {
            HomEaseColors.paper.ignoresSafeArea()

            VStack(spacing: 24) {
                Spacer()

                HomEaseLaunchLockup(
                    markSize: 132,
                    isPendingAfterEntry: isStartupPending,
                    variant: .standard
                )

                if viewModel.startupState == .slowLoading {
                    HStack(spacing: 8) {
                        ProgressView()
                            .tint(HomEaseColors.pine)
                            .scaleEffect(0.85)
                        Text(Strings.copy(
                            en: "Connecting to HomEase…",
                            ur: "ہوم ایز سے رابطہ ہو رہا ہے…",
                            viewModel.language
                        ))
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                    }
                    .transition(.opacity)
                } else if case .offline(let message) = viewModel.startupState {
                    ConciergeCard(background: HomEaseColors.card) {
                        VStack(alignment: .leading, spacing: 12) {
                            HStack(spacing: 8) {
                                Image(systemName: "wifi.slash")
                                    .foregroundStyle(HomEaseColors.cedarAmber)
                                Text(Strings.copy(
                                    en: "Connection unavailable",
                                    ur: "انٹرنیٹ دستیاب نہیں",
                                    viewModel.language
                                ))
                                .font(HomEaseFont.ui(15, weight: .bold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                            }

                            Text(message)
                                .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)

                            PrimaryCTAButton(
                                title: Strings.copy(en: "Retry", ur: "دوبارہ کوشش کریں", viewModel.language),
                                language: viewModel.language,
                                isLoading: viewModel.isRetryingStartup
                            ) {
                                viewModel.retryBootstrap()
                            }

                            Button {
                                viewModel.continueOfflineFromStartup()
                            } label: {
                                Text(Strings.copy(
                                    en: "Continue offline",
                                    ur: "آف لائن جاری رکھیں",
                                    viewModel.language
                                ))
                                .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.pine)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                            }
                        }
                    }
                    .padding(.horizontal, 24)
                    .transition(.opacity)
                }

                Spacer()
            }
        }
    }
}

struct LanguageSelectView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    HomeaseLogoMark(size: 52)
                        .padding(.top, 20)

                    VStack(alignment: .leading, spacing: 8) {
                        Text(Strings.get("choose_language", viewModel.language))
                            .font(HomEaseFont.display(27, weight: .extrabold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(Strings.get("choose_language_sub", viewModel.language))
                            .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }

                    VStack(spacing: 12) {
                        languageCard(lang: .english, title: "English", subtitle: "Continue in English")
                        languageCard(lang: .urdu, title: "اردو", subtitle: "اردو میں جاری رکھیں")
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 20)
            }

            PrimaryCTAButton(
                title: Strings.get("continue_btn", viewModel.language),
                language: viewModel.language
            ) {
                HomEaseHaptics.impact(.light)
                HomEaseMotion.animateIfAllowed(reduceMotion) {
                    viewModel.destination = .roleSelect
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
            .padding(.top, 8)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
    }

    private func languageCard(lang: AppLanguage, title: String, subtitle: String) -> some View {
        let selected = viewModel.language == lang
        return Button {
            HomEaseHaptics.selection()
            HomEaseMotion.animateIfAllowed(reduceMotion) {
                viewModel.setLanguage(lang)
            }
        } label: {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text(title)
                        .font(HomEaseFont.ui(18, weight: .bold, language: lang))
                        .foregroundStyle(HomEaseColors.ink)
                    Text(subtitle)
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: lang))
                        .foregroundStyle(HomEaseColors.quiet)
                }
                Spacer()
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 22))
                    .foregroundStyle(selected ? HomEaseColors.pine : HomEaseColors.stone)
            }
            .padding(18)
            .background(selected ? HomEaseColors.pineSoft.opacity(0.45) : HomEaseColors.card)
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(selected ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: selected ? 1.5 : 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        }
    }
}

private struct OnboardingBackButton: View {
    let action: () -> Void

    var body: some View {
        Button {
            HomEaseHaptics.selection()
            action()
        } label: {
            Image(systemName: "chevron.backward")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(HomEaseColors.ink)
                .frame(width: 40, height: 40)
                .conciergeGlass(in: Circle(), interactive: true)
        }
        .accessibilityLabel("Back")
    }
}

private struct AuthUserErrorCard: View {
    let error: AuthUserError
    let language: AppLanguage
    var showGuestBrowseAction: Bool = false
    var onGuestBrowse: (() -> Void)? = nil

    private var iconName: String {
        switch error.category {
        case .offline: return "wifi.slash"
        case .rateLimited: return "clock.badge.exclamationmark"
        case .verificationTemporarilyUnavailable: return "exclamationmark.bubble.fill"
        case .validation: return "exclamationmark.circle.fill"
        }
    }

    private var accentColor: Color {
        error.category == .validation ? HomEaseColors.madderClay : HomEaseColors.cedarAmber
    }

    private var containerColor: Color {
        error.category == .validation ? HomEaseColors.madderClayContainer : HomEaseColors.cedarAmberContainer
    }

    var body: some View {
        ConciergeCard(background: containerColor, borderColor: accentColor.opacity(0.32)) {
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: iconName)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(accentColor)
                    Text(error.localizedTitle(language))
                        .font(HomEaseFont.ui(14, weight: .bold, language: language))
                        .foregroundStyle(HomEaseColors.ink)
                }

                Text(error.localizedMessage(language))
                    .font(HomEaseFont.ui(13, weight: .medium, language: language))
                    .foregroundStyle(HomEaseColors.quiet)
                    .fixedSize(horizontal: false, vertical: true)

                if showGuestBrowseAction, error.category != .validation, let onGuestBrowse {
                    Button {
                        HomEaseHaptics.selection()
                        onGuestBrowse()
                    } label: {
                        Text(Strings.get("browse_as_guest", language))
                            .font(HomEaseFont.ui(13, weight: .bold, language: language))
                            .foregroundStyle(HomEaseColors.pine)
                            .padding(.top, 2)
                    }
                }
            }
        }
    }
}

struct RoleSelectView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                OnboardingBackButton {
                    HomEaseMotion.animateIfAllowed(reduceMotion) {
                        viewModel.destination = .languageSelect
                    }
                }
                Spacer()
                HomeaseHeaderLogo(language: viewModel.language)
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 8)

            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(Strings.get("role_title", viewModel.language))
                            .font(HomEaseFont.display(26, weight: .extrabold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(Strings.get("role_subtitle", viewModel.language))
                            .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }

                    VStack(spacing: 12) {
                        roleCard(
                            role: .customer,
                            icon: "house.fill",
                            title: Strings.get("role_customer_title", viewModel.language),
                            desc: Strings.get("role_customer_desc", viewModel.language)
                        )
                        roleCard(
                            role: .provider,
                            icon: "wrench.and.screwdriver.fill",
                            title: Strings.get("role_provider_title", viewModel.language),
                            desc: Strings.get("role_provider_desc", viewModel.language)
                        )
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
            }

            PrimaryCTAButton(
                title: Strings.get("continue_btn", viewModel.language),
                language: viewModel.language
            ) {
                HomEaseHaptics.impact(.light)
                HomEaseMotion.animateIfAllowed(reduceMotion) {
                    viewModel.destination = .authChoice
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
            .padding(.top, 8)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
    }

    private func roleCard(role: UserRole, icon: String, title: String, desc: String) -> some View {
        let selected = viewModel.activeRole == role
        return Button {
            HomEaseHaptics.selection()
            HomEaseMotion.animateIfAllowed(reduceMotion) {
                viewModel.selectRole(role)
            }
        } label: {
            HStack(alignment: .top, spacing: 14) {
                Image(systemName: icon)
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(selected ? .white : HomEaseColors.pine)
                    .frame(width: 44, height: 44)
                    .background(selected ? HomEaseColors.pine : HomEaseColors.pineSoft)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    Text(title)
                        .font(HomEaseFont.ui(16.5, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Text(desc)
                        .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                        .multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
            }
            .padding(16)
            .background(selected ? HomEaseColors.pineSoft.opacity(0.38) : HomEaseColors.card)
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(selected ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: selected ? 1.5 : 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        }
    }
}

struct AuthChoiceView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                OnboardingBackButton {
                    HomEaseMotion.animateIfAllowed(reduceMotion) {
                        viewModel.destination = .roleSelect
                    }
                }
                Spacer()
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HomeaseLogoMark(size: 56)
                        .padding(.top, 12)

                    VStack(alignment: .leading, spacing: 8) {
                        Text(Strings.get("welcome_title", viewModel.language))
                            .font(HomEaseFont.display(27, weight: .extrabold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(Strings.get("welcome_subtitle", viewModel.language))
                            .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 20)
                .frame(maxWidth: .infinity, alignment: .leading)
            }

            VStack(spacing: 12) {
                PrimaryCTAButton(
                    title: Strings.get("create_account", viewModel.language),
                    language: viewModel.language
                ) {
                    HomEaseHaptics.impact(.light)
                    viewModel.isSignInMode = false
                    viewModel.otpSendError = nil
                    viewModel.otpSendAuthError = nil
                    HomEaseMotion.animateIfAllowed(reduceMotion) {
                        viewModel.destination = .phoneEntry
                    }
                }

                SecondaryPillButton(
                    title: Strings.get("already_have_account", viewModel.language),
                    language: viewModel.language
                ) {
                    HomEaseHaptics.impact(.light)
                    viewModel.isSignInMode = true
                    viewModel.otpSendError = nil
                    viewModel.otpSendAuthError = nil
                    HomEaseMotion.animateIfAllowed(reduceMotion) {
                        viewModel.destination = .phoneEntry
                    }
                }

                if viewModel.activeRole == .customer {
                    Button {
                        HomEaseHaptics.selection()
                        HomEaseMotion.animateIfAllowed(reduceMotion) {
                            viewModel.enterGuestMode()
                        }
                    } label: {
                        Text(Strings.get("browse_as_guest", viewModel.language))
                            .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.peachText)
                            .padding(.vertical, 8)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
    }
}

struct PhoneEntryView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phoneInput: String = ""

    private var cleanDigitsCount: Int {
        phoneInput.filter(\.isNumber).count
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                OnboardingBackButton {
                    viewModel.destination = viewModel.isGuestMode ? .customerHome : .authChoice
                }
                Spacer()
                HomeaseHeaderLogo(language: viewModel.language)
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 8)

            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(Strings.get("phone_entry_title", viewModel.language))
                            .font(HomEaseFont.display(25, weight: .extrabold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text(Strings.get("phone_entry_sub", viewModel.language))
                            .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }

                    HStack(spacing: 10) {
                        Text("+92")
                            .font(HomEaseFont.ui(16, weight: .bold))
                            .foregroundStyle(HomEaseColors.pine)
                            .padding(.horizontal, 14)
                            .frame(height: 54)
                            .background(HomEaseColors.tint)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                        TextField(Strings.get("phone_placeholder", viewModel.language), text: $phoneInput)
                            .accessibilityIdentifier("auth_phone_input")
                            .keyboardType(.phonePad)
                            .textContentType(.telephoneNumber)
                            .font(HomEaseFont.ui(17, weight: .semibold))
                            .foregroundStyle(HomEaseColors.ink)
                            .padding(.horizontal, 14)
                            .frame(height: 54)
                            .background(HomEaseColors.card)
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(HomEaseColors.hairline, lineWidth: 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .onChange(of: phoneInput) { _, newValue in
                                viewModel.currentPhoneNumber = HomEaseSupabaseClient.normalizePhone(newValue)
                            }
                    }

                    if let authError = viewModel.otpSendAuthError {
                        AuthUserErrorCard(
                            error: authError,
                            language: viewModel.language,
                            showGuestBrowseAction: viewModel.activeRole == .customer || viewModel.isGuestMode
                        ) {
                            viewModel.enterGuestMode()
                        }
                        .transition(.opacity.combined(with: .move(edge: .top)))
                    } else if let error = viewModel.otpSendError {
                        AuthUserErrorCard(
                            error: HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: nil, rawMessage: error),
                            language: viewModel.language,
                            showGuestBrowseAction: viewModel.activeRole == .customer || viewModel.isGuestMode
                        ) {
                            viewModel.enterGuestMode()
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
            }
            .scrollDismissesKeyboard(.interactively)

            VStack(spacing: 10) {
                PrimaryCTAButton(
                    title: viewModel.isSendingOtp
                        ? Strings.get("sending_code", viewModel.language)
                        : viewModel.otpRetryCooldownSeconds > 0
                        ? Strings.copy(
                            en: "Try again in \(viewModel.otpRetryCooldownSeconds)s",
                            ur: "\(viewModel.otpRetryCooldownSeconds) سیکنڈ میں دوبارہ کوشش کریں",
                            viewModel.language
                        )
                        : Strings.get("send_code", viewModel.language),
                    language: viewModel.language,
                    isLoading: viewModel.isSendingOtp,
                    isDisabled: cleanDigitsCount < 9 || viewModel.otpRetryCooldownSeconds > 0
                ) {
                    UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                    HomEaseHaptics.impact(.medium)
                    viewModel.sendOtp(phoneInput: phoneInput)
                }
                .accessibilityIdentifier("auth_send_code_btn")

                if viewModel.activeRole == .customer && !viewModel.isGuestMode {
                    Button {
                        HomEaseHaptics.selection()
                        HomEaseMotion.animateIfAllowed(reduceMotion) {
                            viewModel.enterGuestMode()
                        }
                    } label: {
                        Text(Strings.get("browse_as_guest", viewModel.language))
                            .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                            .padding(.vertical, 4)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
            .padding(.top, 8)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .onAppear {
            if phoneInput.isEmpty && !viewModel.currentPhoneNumber.isEmpty {
                phoneInput = viewModel.currentPhoneNumber.replacingOccurrences(of: "+92", with: "")
            }
        }
    }
}

struct OtpVerificationView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @State private var code: String = ""
    @State private var cooldownSeconds: Int = 45

    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                OnboardingBackButton {
                    viewModel.destination = .phoneEntry
                }
                Spacer()
                HomeaseHeaderLogo(language: viewModel.language)
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 8)

            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(Strings.get("verify_number_title", viewModel.language))
                            .font(HomEaseFont.display(25, weight: .extrabold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.ink)
                        Text("\(Strings.get("verify_number_sub", viewModel.language)) \(viewModel.currentPhoneNumber)")
                            .font(HomEaseFont.ui(14.5, weight: .medium, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.quiet)
                    }

                    TextField("123456", text: $code)
                        .keyboardType(.numberPad)
                        .textContentType(.oneTimeCode)
                        .font(HomEaseFont.display(26, weight: .bold))
                        .multilineTextAlignment(.center)
                        .foregroundStyle(HomEaseColors.ink)
                        .frame(height: 60)
                        .background(HomEaseColors.card)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .stroke(HomEaseColors.pine, lineWidth: 1.5)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .onChange(of: code) { _, newValue in
                            let digits = String(newValue.filter(\.isNumber).prefix(6))
                            if digits != newValue { code = digits }
                        }

                    if let authError = viewModel.otpVerifyAuthError {
                        AuthUserErrorCard(error: authError, language: viewModel.language)
                    } else if let error = viewModel.otpVerifyError {
                        AuthUserErrorCard(
                            error: HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: nil, rawMessage: error),
                            language: viewModel.language
                        )
                    }

                    HStack {
                        if cooldownSeconds > 0 {
                            Text("\(Strings.get("resend_code_cooldown", viewModel.language)) \(cooldownSeconds)\(Strings.get("seconds", viewModel.language))")
                                .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                        } else {
                            Button {
                                HomEaseHaptics.impact(.light)
                                cooldownSeconds = 45
                                viewModel.sendOtp(phoneInput: viewModel.currentPhoneNumber)
                            } label: {
                                Text(Strings.get("resend_code", viewModel.language))
                                    .font(HomEaseFont.ui(14, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.pine)
                            }
                        }
                        Spacer()
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
            }
            .scrollDismissesKeyboard(.interactively)

            PrimaryCTAButton(
                title: viewModel.isVerifyingOtp
                    ? Strings.get("verifying_code", viewModel.language)
                    : Strings.get("confirm", viewModel.language),
                language: viewModel.language,
                isLoading: viewModel.isVerifyingOtp,
                isDisabled: code.count != 6
            ) {
                UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                HomEaseHaptics.impact(.medium)
                viewModel.verifyOtp(code: code)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
            .padding(.top, 8)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .onReceive(timer) { _ in
            if cooldownSeconds > 0 { cooldownSeconds -= 1 }
        }
    }
}
