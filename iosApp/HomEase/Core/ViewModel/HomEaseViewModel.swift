import Foundation
import AudioToolbox
import Combine
import CoreLocation
import SwiftUI
import UserNotifications

enum AppDestination: Equatable {
    case splash
    case languageSelect
    case roleSelect
    case authChoice
    case phoneEntry
    case otpVerification
    case customerRegistration
    case providerRegistration
    case customerHome
    case providerHome
}

enum CustomerTab: Int, CaseIterable {
    case home = 0
    case activity = 1
    case myHome = 2
    case profile = 3
}

enum ProviderTab: Int, CaseIterable {
    case work = 0
    case jobs = 1
    case account = 2
}

enum ProviderJobsFilter: String, CaseIterable {
    case active
    case today
    case upcoming
    case offers
    case completed
}

enum StartupLoadState: Equatable {
    case loading
    case slowLoading
    case offline(String)
    case ready
}

@MainActor
final class HomEaseViewModel: ObservableObject {
    // Navigation & Auth State
    @Published var destination: AppDestination = .splash
    @Published var startupState: StartupLoadState = .loading
    @Published var isRetryingStartup: Bool = false
    @Published var isRetryingConnection: Bool = false
    @Published var customerTab: CustomerTab = .home
    @Published var providerTab: ProviderTab = .work
    @Published var providerJobsFilter: ProviderJobsFilter = .active
    @Published var language: AppLanguage = .english
    @Published var activeRole: UserRole = .customer
    @Published var isGuestMode: Bool = false
    @Published var isSignInMode: Bool = true

    @Published var currentPhoneNumber: String = ""
    @Published var currentUser: UserProfile?
    @Published var isAuthenticated: Bool = false
    @Published var sessionExpiredMessage: String?

    // OTP Flow
    @Published var isSendingOtp: Bool = false
    @Published var otpSendError: String?
    @Published var otpSendAuthError: AuthUserError?
    @Published var otpRetryCooldownSeconds: Int = 0
    @Published var isVerifyingOtp: Bool = false
    @Published var otpVerifyError: String?
    @Published var otpVerifyAuthError: AuthUserError?
    private var authAttemptToken: Int = 0
    private var otpCooldownTask: Task<Void, Never>?
    private var lastOtpSentAt: Date?
    private var lastOtpSentPhone: String?

    // Customer Intake & Request Flow
    @Published var isShowingRequestFlow: Bool = false
    @Published var draftCategoryId: String?
    @Published var draftProblemText: String = ""
    @Published var draftAssetName: String = ""
    @Published var draftAiResult: CategoryDetectionResult?

    @Published var customerRequests: [ServiceRequest] = []
    @Published var activeLiveRequest: ServiceRequest?
    @Published var incomingOffers: [JobOffer] = []
    @Published var isSubmittingRequest: Bool = false
    @Published var requestSubmissionError: String?
    @Published var isOfflineBannerVisible: Bool = false
    @Published var dispatchedEligibleProviders: Int? = nil

    // Customer Modals
    @Published var trackingJob: ServiceRequest?
    @Published var trackingProviderLocation: ProviderLocation?
    @Published var activeChatJob: ServiceRequest?
    @Published var chatMessages: [JobMessage] = []
    @Published var customerDisputeTarget: ServiceRequest?

    // Phase 2 Conversational Concierge State
    @Published var isShowingConcierge: Bool = false
    @Published var conciergeConversationId: String? = nil
    @Published var conciergeMessages: [ConciergeMessage] = []
    @Published var conciergeDraft: ConciergeDraftPlan? = nil
    @Published var conciergePendingConfirmation: ConciergeConfirmationCard? = nil
    @Published var conciergeStreamingText: String = ""
    @Published var conciergeStatusText: String? = nil
    @Published var isConciergeBusy: Bool = false
    @Published var isConciergeConfirming: Bool = false
    @Published var conciergeError: String? = nil
    @Published var conciergeActionsEnabled: Bool = true
    @Published var smartBookingEnabled: Bool = true
    @Published var activeSmartBookingPolicy: SmartBookingPolicySnapshot? = nil
    @Published var dispatchProgress: DispatchProgressSnapshot? = nil
    @Published var offerSortStrategy: OfferSortStrategy = .bestOverall
    @Published var serverRankedOffers: [String: ServerRankedOfferOverride] = [:]
    @Published var conciergeLiveOffers: [ConciergeOfferSnapshot] = []
    @Published var conciergeLiveBookings: [ConciergeBookingSnapshot] = []
    @Published var conciergeRequiresAddressModal: Bool = false
    @Published var conciergeAddressModalMode: String = "missing"
    @Published var isGeocodingPopupAddress: Bool = false
    @Published var providerOnboardingConversationId: String? = nil
    @Published var providerOnboardingDraft: ProviderOnboardingDraft? = nil
    @Published var providerOnboardingMissingFields: [String] = []
    @Published var providerOnboardingRequestedDocTarget: String? = nil
    @Published var providerOnboardingRequestedLocationPin: Bool = false
    @Published var providerOnboardingTurns: [ConciergeMessage] = []
    let voiceController = HomEaseVoiceController()
    let geminiLiveClient = GeminiLiveClient()
    private var appIsForeground: Bool = true
    private var lastConciergeTurnWasVoice: Bool = false
    private var voiceCancellables: Set<AnyCancellable> = []

    // Provider State
    @Published var availableJobs: [ServiceRequest] = []
    @Published var providerAssignedJobs: [ServiceRequest] = []
    @Published var providerSubmittedOffers: [JobOffer] = []
    @Published var providerActionLoading: Bool = false
    @Published var providerActionError: String?
    @Published var providerActionNotice: String?
    @Published var isRefreshingStatus: Bool = false
    @Published var statusCheckMessage: String?
    @Published var isProviderResubmission: Bool = false
    @Published var providerRejectionReason: String?
    @Published var providerDisputeTarget: ServiceRequest?
    @Published var providerDashboardSummary: ProviderDashboardSummary? = nil
    @Published var providerRankedOpportunities: [ProviderRankedOpportunity] = []
    @Published var providerOpportunityFilter: String = "all"

    // Phase 5 Provider Copilot State (strictly isolated from customer concierge)
    @Published var isShowingProviderCopilot: Bool = false
    @Published var providerCopilotConversationId: String? = nil
    @Published var providerCopilotMessages: [ConciergeMessage] = []
    @Published var providerCopilotPendingConfirmation: ConciergeConfirmationCard? = nil
    @Published var providerCopilotStreamingText: String = ""
    @Published var providerCopilotStatusText: String? = nil
    @Published var isProviderCopilotBusy: Bool = false
    @Published var isProviderCopilotConfirming: Bool = false
    @Published var providerCopilotError: String? = nil
    @Published var providerCopilotEnabled: Bool = true
    @Published var providerCopilotActionsEnabled: Bool = true

    // Comms & Notifications
    @Published var incomingCall: IncomingCallInfo?
    @Published var isShowingInCallSheet: Bool = false
    @Published var inAppBanner: InAppMessageBanner?
    @Published var activeTheme: MobileAppTheme = MobileAppTheme(
        name: "Concierge",
        primaryHex: "#153C30",
        accentHex: "#FF9368",
        backgroundHex: "#FAF9F5",
        textHex: "#192A24"
    )

    private let client: HomEaseSupabaseClient
    private let defaults: UserDefaults
    private let bookingIdempotencyStore: BookingIdempotencyStore
    private var pendingAuthCompletion: (() -> Void)?

    private var bootstrapTask: Task<Void, Never>?
    private var slowStartupTask: Task<Void, Never>?
    private var syncLoopTask: Task<Void, Never>?
    private var offersPollTask: Task<Void, Never>?
    private var trackingPollTask: Task<Void, Never>?
    private var chatPollTask: Task<Void, Never>?
    private var globalChatSub: SupabaseRealtimeSubscription?
    private var jobChatSub: SupabaseRealtimeSubscription?
    private var trackingSub: SupabaseRealtimeSubscription?
    private var offersSub: SupabaseRealtimeSubscription?
    private var openBroadcastSub: SupabaseRealtimeSubscription?
    private var providerProfileSub: SupabaseRealtimeSubscription?
    private var alertedOpenJobIds: Set<String> = []
    private var hasSeededInitialOpenJobs = false
    private var activeCallSessionId: String?

    private enum PrefKeys {
        static let language = "homease_language"
        static let role = "homease_role"
        static let onboardingDone = "homease_onboarding_done"
        static let cachedProfile = "homease_cached_profile"
        static let cachedCustomerJobs = "homease_cached_customer_jobs"
        static let cachedProviderJobs = "homease_cached_provider_jobs"
        static let conciergeConversationId = "homease_concierge_conv_id"
        static let providerCopilotConversationId = "homease_provider_copilot_conv_id"
    }

    init(
        client: HomEaseSupabaseClient = .shared,
        defaults: UserDefaults = .standard,
        bookingIdempotencyStore: BookingIdempotencyStore? = nil,
        skipBootstrap: Bool = false
    ) {
        self.client = client
        self.defaults = defaults
        self.bookingIdempotencyStore = bookingIdempotencyStore ?? BookingIdempotencyStore(store: defaults)

        if CommandLine.arguments.contains("-UITestResetOnboarding") {
            defaults.removeObject(forKey: PrefKeys.onboardingDone)
            defaults.removeObject(forKey: PrefKeys.language)
            defaults.removeObject(forKey: PrefKeys.role)
            defaults.removeObject(forKey: PrefKeys.cachedProfile)
            defaults.removeObject(forKey: PrefKeys.cachedCustomerJobs)
            defaults.removeObject(forKey: PrefKeys.cachedProviderJobs)
            client.clearSession()
        }

        if let rawLang = defaults.string(forKey: PrefKeys.language), let saved = AppLanguage(rawValue: rawLang) {
            self.language = saved
        }
        if let rawRole = defaults.string(forKey: PrefKeys.role), let savedRole = UserRole(rawValue: rawRole) {
            self.activeRole = savedRole
        }

        client.onSessionExpired = { [weak self] msg in
            Task { @MainActor in
                self?.handleSessionExpired(msg)
            }
        }

        if !skipBootstrap {
            loadCachedOfflineState()
            configureVoiceController()
            bootstrap()
        }
    }

    private func configureVoiceController() {
        voiceController.isAgoraCallActive = {
            switch AgoraVoiceManager.shared.callState {
            case .idle, .ended: return false
            case .connecting, .connected: return true
            }
        }
        voiceController.isAppForeground = { [weak self] in
            self?.appIsForeground ?? true
        }
        voiceController.onTranscriptReadyForSend = { [weak self] transcript in
            self?.sendConciergeMessage(transcript, fromVoice: true)
        }
        voiceController.onConfirmationSpokenAccepted = { [weak self] card in
            self?.confirmConciergeAction(card)
        }
        voiceController.objectWillChange
            .sink { [weak self] _ in self?.objectWillChange.send() }
            .store(in: &voiceCancellables)

        geminiLiveClient.isAgoraCallActive = {
            switch AgoraVoiceManager.shared.callState {
            case .idle, .ended: return false
            case .connecting, .connected: return true
            }
        }
        geminiLiveClient.isAppForeground = { [weak self] in
            self?.appIsForeground ?? true
        }
        geminiLiveClient.onMarketplaceUpdated = { [weak self] update in
            guard let self else { return }
            if let cid = update.conversationId, !cid.isEmpty {
                self.conciergeConversationId = cid
                self.defaults.set(cid, forKey: PrefKeys.conciergeConversationId)
            }
            if let draft = update.draft { self.conciergeDraft = draft }
            if update.staleConfirmationsInvalidated || update.pendingConfirmation == nil {
                if update.staleConfirmationsInvalidated {
                    self.conciergePendingConfirmation = nil
                } else {
                    self.conciergePendingConfirmation = update.pendingConfirmation
                }
            } else {
                self.conciergePendingConfirmation = update.pendingConfirmation
            }
            if update.requiresAddressModal {
                self.conciergeAddressModalMode = update.addressModalMode ?? (self.hasSavedOrDraftAddress ? "confirm_saved" : "missing")
                self.conciergeRequiresAddressModal = true
            }
            if update.pendingConfirmation != nil && !update.staleConfirmationsInvalidated {
                self.conciergeRequiresAddressModal = false
            }
            if let offers = update.offers { self.conciergeLiveOffers = offers }
            if let bookings = update.bookings { self.conciergeLiveBookings = bookings }
            if let actions = update.actionsEnabled { self.conciergeActionsEnabled = actions }
            if let smart = update.smartBookingEnabled { self.smartBookingEnabled = smart }
        }
        geminiLiveClient.onTurnCommitted = { [weak self] userTxt, assistantTxt in
            guard let self else { return }
            if self.destination == .providerRegistration {
                if !userTxt.isEmpty {
                    self.providerOnboardingTurns.append(ConciergeMessage(id: UUID().uuidString, role: "user", content: userTxt))
                }
                if !assistantTxt.isEmpty {
                    self.providerOnboardingTurns.append(ConciergeMessage(id: UUID().uuidString, role: "assistant", content: assistantTxt))
                }
            } else {
                if !userTxt.isEmpty {
                    self.conciergeMessages.append(ConciergeMessage(id: UUID().uuidString, role: "user", content: userTxt))
                }
                if !assistantTxt.isEmpty {
                    self.conciergeMessages.append(ConciergeMessage(id: UUID().uuidString, role: "assistant", content: assistantTxt))
                }
            }
        }
        geminiLiveClient.onProviderOnboardingUpdated = { [weak self] update in
            guard let self else { return }
            if let cid = update.conversationId, !cid.isEmpty {
                self.providerOnboardingConversationId = cid
            }
            if let draft = update.draft {
                self.providerOnboardingDraft = draft
            }
            self.providerOnboardingMissingFields = update.missingFields
            if let doc = update.requestedDocumentTarget, !doc.isEmpty {
                self.providerOnboardingRequestedDocTarget = doc
            }
            if update.requestLocationPin {
                self.providerOnboardingRequestedLocationPin = true
            }
        }
        geminiLiveClient.onFallbackRequested = { [weak self] reason in
            guard let self else { return }
            self.conciergeError = reason
            self.voiceController.setSessionActive(self.isShowingConcierge, appLanguage: self.language)
        }
        geminiLiveClient.objectWillChange
            .sink { [weak self] _ in self?.objectWillChange.send() }
            .store(in: &voiceCancellables)

        ConnectivityMonitor.shared.onStatusChange = { [weak self] connected in
            guard let self else { return }
            Task { @MainActor in
                if !connected {
                    self.isOfflineBannerVisible = true
                } else {
                    self.isOfflineBannerVisible = false
                    await self.retryConnection()
                }
            }
        }
    }

    // MARK: - Bootstrap & Persistence

    private func bootstrap(isRetry: Bool = false) {
        bootstrapTask?.cancel()
        slowStartupTask?.cancel()

        if isRetry {
            isRetryingStartup = true
        }
        startupState = .loading

        slowStartupTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 1_800_000_000)
            guard !Task.isCancelled, let self, self.startupState == .loading else { return }
            self.startupState = .slowLoading
        }

        bootstrapTask = Task { [weak self] in
            guard let self else { return }
            defer {
                self.slowStartupTask?.cancel()
                self.isRetryingStartup = false
            }

            let themeResult = await client.fetchActiveThemeStatus()
            guard !Task.isCancelled else { return }

            if let remoteCats = try? await client.fetchServiceCategories(), !remoteCats.isEmpty {
                ServiceCatalog.applyRemoteCategories(remoteCats)
            }

            switch themeResult {
            case .success(let remoteTheme):
                if let remoteTheme {
                    self.activeTheme = remoteTheme
                }
                self.isOfflineBannerVisible = !ConnectivityMonitor.shared.isConnected
                self.startupState = .ready
                await self.routeAfterStartup(allowRemoteHydration: true)

            case .failure(let err):
                let genuineOffline = HomEaseAuthErrorMapper.isGenuineConnectivityError(err) || !ConnectivityMonitor.shared.isConnected
                if !genuineOffline {
                    // Individual backend endpoint error (HTTP 4xx/5xx/decode) while network is online:
                    // never show a false "Offline or unreachable" banner or block startup.
                    self.isOfflineBannerVisible = false
                    self.startupState = .ready
                    await self.routeAfterStartup(allowRemoteHydration: true)
                } else {
                    self.isOfflineBannerVisible = true
                    if (client.getSession() != nil && currentUser != nil) || defaults.bool(forKey: PrefKeys.onboardingDone) {
                        self.startupState = .ready
                        await self.routeAfterStartup(allowRemoteHydration: false)
                    } else {
                        self.startupState = .offline(Strings.copy(
                            en: "Unable to connect to HomEase. Check your internet connection and tap Retry.",
                            ur: "ہوم ایز سے رابطہ نہیں ہو سکا۔ انٹرنیٹ چیک کریں اور دوبارہ کوشش کریں۔",
                            self.language
                        ))
                    }
                }
            }
        }
    }

    func retryBootstrap() {
        bootstrap(isRetry: true)
    }

    func continueOfflineFromStartup() {
        bootstrapTask?.cancel()
        slowStartupTask?.cancel()
        isOfflineBannerVisible = true
        startupState = .ready
        Task {
            await routeAfterStartup(allowRemoteHydration: false)
        }
    }

    private func routeAfterStartup(allowRemoteHydration: Bool) async {
        if let session = client.getSession() {
            self.currentPhoneNumber = session.phone
            self.isAuthenticated = true
            self.isGuestMode = false
            if let cached = currentUser {
                self.destination = (cached.role == .provider) ? .providerHome : .customerHome
            } else {
                self.destination = (activeRole == .provider) ? .providerHome : .customerHome
            }
            if allowRemoteHydration {
                await hydrateAuthenticatedSession(phone: session.phone, userId: session.userId)
            }
            startRealtimeAndSyncLoops()
        } else if defaults.bool(forKey: PrefKeys.onboardingDone) {
            self.isGuestMode = true
            self.destination = .customerHome
        } else if self.destination == .splash {
            self.destination = .languageSelect
        }
    }

    func retryConnection() async {
        guard !isRetryingConnection else { return }
        isRetryingConnection = true
        defer { isRetryingConnection = false }

        if isAuthenticated {
            await refreshAllData()
        } else {
            let res = await client.fetchActiveThemeStatus()
            switch res {
            case .success(let remoteTheme):
                if let remoteTheme { self.activeTheme = remoteTheme }
                self.isOfflineBannerVisible = !ConnectivityMonitor.shared.isConnected
            case .failure(let err):
                self.isOfflineBannerVisible = HomEaseAuthErrorMapper.isGenuineConnectivityError(err) || !ConnectivityMonitor.shared.isConnected
            }
        }
    }

    private func loadCachedOfflineState() {
        if let data = defaults.data(forKey: PrefKeys.cachedProfile),
           let profile = try? JSONDecoder().decode(UserProfile.self, from: data) {
            self.currentUser = profile
        }
        if let data = defaults.data(forKey: PrefKeys.cachedCustomerJobs),
           let jobs = try? JSONDecoder().decode([ServiceRequest].self, from: data) {
            self.customerRequests = jobs
        }
        if let data = defaults.data(forKey: PrefKeys.cachedProviderJobs),
           let jobs = try? JSONDecoder().decode([ServiceRequest].self, from: data) {
            self.providerAssignedJobs = jobs
        }
    }

    private func cacheProfile(_ profile: UserProfile) {
        if let data = try? JSONEncoder().encode(profile) {
            defaults.set(data, forKey: PrefKeys.cachedProfile)
        }
    }

    private func cacheCustomerJobs(_ jobs: [ServiceRequest]) {
        if let data = try? JSONEncoder().encode(jobs) {
            defaults.set(data, forKey: PrefKeys.cachedCustomerJobs)
        }
    }

    private func cacheProviderJobs(_ jobs: [ServiceRequest]) {
        if let data = try? JSONEncoder().encode(jobs) {
            defaults.set(data, forKey: PrefKeys.cachedProviderJobs)
        }
    }

    // MARK: - Language & Role Controls

    func setLanguage(_ newLanguage: AppLanguage) {
        language = newLanguage
        defaults.set(newLanguage.rawValue, forKey: PrefKeys.language)
    }

    func toggleLanguage() {
        setLanguage(language == .english ? .urdu : .english)
    }

    func selectRole(_ role: UserRole) {
        activeRole = role
        defaults.set(role.rawValue, forKey: PrefKeys.role)
    }

    func enterGuestMode() {
        isGuestMode = true
        isAuthenticated = false
        activeRole = .customer
        defaults.set(true, forKey: PrefKeys.onboardingDone)
        defaults.set(UserRole.customer.rawValue, forKey: PrefKeys.role)
        customerTab = .home
        destination = .customerHome
    }

    func promptSignIn(then action: (() -> Void)? = nil) {
        pendingAuthCompletion = action
        isSignInMode = true
        otpSendError = nil
        otpSendAuthError = nil
        otpVerifyError = nil
        otpVerifyAuthError = nil
        destination = .phoneEntry
    }

    func switchRole(_ target: UserRole) {
        voiceController.stopAll()
        if isGuestMode && target == .provider {
            activeRole = .provider
            promptSignIn()
            return
        }
        if target != .provider {
            LocationManager.shared.stopContinuousUpdates()
        }
        selectRole(target)
        Task {
            await refreshAllData()
            if target == .provider {
                let phone = currentPhoneNumber
                let userId = client.getSession()?.userId ?? ""
                let prov = try? await client.getProviderOwnProfile(providerId: userId)
                if prov == nil {
                    destination = .providerRegistration
                } else {
                    await hydrateAuthenticatedSession(phone: phone, userId: userId)
                    providerTab = .work
                    destination = .providerHome
                }
            } else {
                customerTab = .home
                destination = .customerHome
            }
        }
    }

    func signOut() {
        voiceController.stopAll()
        authAttemptToken += 1
        stopRealtimeAndSyncLoops()
        LocationManager.shared.stopContinuousUpdates()
        if currentUser?.isOnline == true {
            Task {
                _ = try? await HomEaseSupabaseClient.shared.updateProviderPresence(isOnline: false)
            }
        }
        bookingIdempotencyStore.clear(userId: currentUser?.id)
        client.clearSession()
        defaults.removeObject(forKey: PrefKeys.cachedProfile)
        defaults.removeObject(forKey: PrefKeys.cachedCustomerJobs)
        defaults.removeObject(forKey: PrefKeys.cachedProviderJobs)
        defaults.removeObject(forKey: PrefKeys.conciergeConversationId)

        isAuthenticated = false
        isGuestMode = true
        isShowingConcierge = false
        conciergeConversationId = nil
        conciergeMessages = []
        conciergeDraft = nil
        conciergePendingConfirmation = nil
        conciergeStreamingText = ""
        conciergeStatusText = nil
        conciergeError = nil
        currentUser = nil
        currentPhoneNumber = ""
        customerRequests = []
        providerAssignedJobs = []
        providerSubmittedOffers = []
        availableJobs = []
        activeLiveRequest = nil
        incomingOffers = []
        dispatchedEligibleProviders = nil
        trackingJob = nil
        activeChatJob = nil
        chatMessages = []
        providerRejectionReason = nil
        isProviderResubmission = false
        activeRole = .customer
        defaults.set(UserRole.customer.rawValue, forKey: PrefKeys.role)
        destination = .authChoice
    }

    private func handleSessionExpired(_ message: String) {
        sessionExpiredMessage = message
    }

    func confirmSessionExpiredSignIn() {
        sessionExpiredMessage = nil
        signOut()
        destination = .phoneEntry
    }

    func deleteAccount() async -> String? {
        guard isAuthenticated, !isGuestMode else {
            return Strings.copy(en: "Sign in before deleting an account.", ur: "اکاؤنٹ حذف کرنے سے پہلے سائن ان کریں۔", language)
        }
        let res = await client.deleteAccount()
        switch res {
        case .success:
            signOut()
            return nil
        case .failure(let err):
            return err.localizedDescription
        }
    }

    // MARK: - WhatsApp OTP Flow

    func sendOtp(phoneInput: String) {
        guard otpRetryCooldownSeconds == 0, !isSendingOtp else { return }
        let e164 = HomEaseSupabaseClient.normalizePhone(phoneInput)
        if let lastAt = lastOtpSentAt, lastOtpSentPhone == e164 {
            let elapsed = Int(Date().timeIntervalSince(lastAt))
            if elapsed < 45 {
                let remaining = max(1, 45 - elapsed)
                let msg = Strings.copy(
                    en: "Please wait \(remaining)s before requesting another WhatsApp code.",
                    ur: "نیا واٹس ایپ کوڈ مانگنے سے پہلے \(remaining) سیکنڈ انتظار کریں۔",
                    language
                )
                let err = AuthUserError(
                    category: .rateLimited,
                    titleEn: "Please wait",
                    titleUr: "تھوڑا انتظار کریں",
                    messageEn: "Please wait \(remaining)s before requesting another WhatsApp code.",
                    messageUr: "نیا واٹس ایپ کوڈ مانگنے سے پہلے \(remaining) سیکنڈ انتظار کریں۔",
                    suggestedCooldownSeconds: remaining
                )
                otpSendAuthError = err
                otpSendError = msg
                otpVerifyAuthError = err
                otpVerifyError = msg
                startOtpRetryCooldown(remaining)
                return
            }
        }
        authAttemptToken += 1
        let attempt = authAttemptToken
        currentPhoneNumber = e164
        otpSendError = nil
        otpSendAuthError = nil
        otpVerifyError = nil
        otpVerifyAuthError = nil
        isSendingOtp = true

        let localeCode = (language == .urdu ? "ur" : "en")
        Task {
            let result = await client.sendWhatsAppOtp(phone: e164, locale: localeCode)
            guard attempt == self.authAttemptToken else { return }
            self.isSendingOtp = false
            switch result {
            case .success:
                self.lastOtpSentAt = Date()
                self.lastOtpSentPhone = e164
                HomEaseHaptics.notify(.success)
                self.destination = .otpVerification
            case .failure(let err):
                HomEaseHaptics.notify(.warning)
                let mapped = (err as? AuthUserError)
                    ?? HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: nil, rawMessage: err.localizedDescription, error: err)
                self.otpSendAuthError = mapped
                self.otpSendError = mapped.localizedMessage(self.language)
                if mapped.suggestedCooldownSeconds > 0 {
                    self.startOtpRetryCooldown(mapped.suggestedCooldownSeconds)
                }
            }
        }
    }

    private func startOtpRetryCooldown(_ seconds: Int) {
        otpCooldownTask?.cancel()
        otpRetryCooldownSeconds = seconds
        otpCooldownTask = Task { [weak self] in
            while let self, !Task.isCancelled, self.otpRetryCooldownSeconds > 0 {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                guard !Task.isCancelled else { return }
                self.otpRetryCooldownSeconds = max(0, self.otpRetryCooldownSeconds - 1)
            }
        }
    }

    func verifyOtp(code: String) {
        authAttemptToken += 1
        let attempt = authAttemptToken
        otpVerifyError = nil
        otpVerifyAuthError = nil
        isVerifyingOtp = true

        Task {
            let result = await client.verifyWhatsAppOtp(phone: currentPhoneNumber, code: code)
            guard attempt == self.authAttemptToken else { return }
            self.isVerifyingOtp = false
            switch result {
            case .success(let verified):
                HomEaseHaptics.notify(.success)
                self.isAuthenticated = true
                self.isGuestMode = false
                self.currentPhoneNumber = verified.phone
                self.defaults.set(true, forKey: PrefKeys.onboardingDone)

                await self.hydrateAuthenticatedSession(phone: verified.phone, userId: verified.userId)
                self.startRealtimeAndSyncLoops()
                LocalNotificationManager.shared.requestAuthorizationIfNeeded()

                if verified.isNewUser {
                    self.destination = (self.activeRole == .provider) ? .providerRegistration : .customerRegistration
                } else if self.activeRole == .provider {
                    let hasProvider = (try? await self.client.getProviderOwnProfile(providerId: verified.userId)) != nil
                    self.destination = hasProvider ? .providerHome : .providerRegistration
                } else {
                    self.destination = .customerHome
                    if let action = self.pendingAuthCompletion {
                        self.pendingAuthCompletion = nil
                        action()
                    }
                }
            case .failure(let err):
                HomEaseHaptics.notify(.error)
                let mapped = (err as? AuthUserError)
                    ?? HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: nil, rawMessage: err.localizedDescription, error: err)
                self.otpVerifyAuthError = mapped
                self.otpVerifyError = mapped.localizedMessage(self.language)
            }
        }
    }

    // MARK: - Profile Hydration & Registration

    func hydrateAuthenticatedSession(phone: String, userId: String) async {
        let userObj = try? await client.getUserByPhone(phone)
        let provById = try? await client.getProviderOwnProfile(providerId: userId)
        let provObj: [String: Any]?
        if let provById {
            provObj = provById
        } else {
            provObj = try? await client.getProviderByPhone(phone)
        }

        var profile = currentUser ?? UserProfile(
            id: userId,
            phone: phone,
            role: activeRole,
            name: ""
        )
        profile.id = userId
        profile.phone = phone

        if let userObj {
            if let name = HomEaseSupabaseClient.cleanString(userObj["full_name"]) { profile.name = name }
            if let city = HomEaseSupabaseClient.cleanString(userObj["city"]) { profile.cityArea = city }
            if let pref = HomEaseSupabaseClient.cleanString(userObj["notification_preference"]) { profile.notificationPreference = pref }
        }

        if let provObj {
            if profile.name.isEmpty, let pname = HomEaseSupabaseClient.cleanString(provObj["full_name"]) {
                profile.name = pname
            }
            profile.status = AccountStatus(rawServerValue: HomEaseSupabaseClient.cleanString(provObj["status"]))
            profile.isOnline = (provObj["is_online"] as? Bool ?? false) && profile.status.isApproved
            profile.avgRating = provObj["avg_rating"] as? Double ?? 5.0
            profile.totalJobs = provObj["total_jobs"] as? Int ?? 0
            profile.cityArea = HomEaseSupabaseClient.cleanString(provObj["city_area"]) ?? profile.cityArea
            profile.homeAddress = HomEaseSupabaseClient.cleanString(provObj["home_address"]) ?? profile.homeAddress
            profile.serviceRadiusKm = min(max(provObj["service_radius_km"] as? Int ?? 10, 2), 40)
            profile.yearsExperience = HomEaseSupabaseClient.cleanString(provObj["years_of_experience"]) ?? ""
            profile.shopName = HomEaseSupabaseClient.cleanString(provObj["business_name"]) ?? ""
            profile.bio = HomEaseSupabaseClient.cleanString(provObj["bio"]) ?? ""
            profile.cnicNumber = HomEaseSupabaseClient.cleanString(provObj["cnic_number"]) ?? ""
            profile.cnicFrontURL = HomEaseSupabaseClient.cleanString(provObj["cnic_front_url"])
            profile.cnicBackURL = HomEaseSupabaseClient.cleanString(provObj["cnic_back_url"])
            profile.profilePhotoURL = HomEaseSupabaseClient.cleanString(provObj["profile_photo_url"])
            profile.businessPhotoURL = HomEaseSupabaseClient.cleanString(provObj["business_photo_url"])
            profile.dateOfBirth = HomEaseSupabaseClient.cleanString(provObj["date_of_birth"]) ?? ""
            profile.referenceName = HomEaseSupabaseClient.cleanString(provObj["reference_name"]) ?? ""
            profile.referencePhone = HomEaseSupabaseClient.cleanString(provObj["reference_phone"]) ?? ""
            profile.consentAgreed = provObj["consent_agreed"] as? Bool ?? true
            profile.lat = provObj["last_lat"] as? Double
            profile.lng = provObj["last_lng"] as? Double
            profile.payoutMethod = HomEaseSupabaseClient.cleanString(provObj["payout_method"]) ?? "Cash"
            profile.payoutAccountNumber = HomEaseSupabaseClient.cleanString(provObj["payout_account_number"]) ?? ""
            profile.availabilityWindow = HomEaseSupabaseClient.cleanString(provObj["availability_window"]) ?? "all_day"
            profile.rejectionReason = HomEaseSupabaseClient.cleanString(provObj["rejection_reason"])
            self.providerRejectionReason = profile.rejectionReason
            if let cats = provObj["service_categories"] as? [String] {
                profile.categories = cats
            }
        } else {
            self.providerRejectionReason = nil
        }

        profile.role = activeRole
        self.currentUser = profile
        cacheProfile(profile)
        await refreshAllData()

        if activeRole == .customer {
            if let searchingJob = customerRequests.first(where: { $0.status == .searching }) {
                if activeLiveRequest == nil {
                    activeLiveRequest = searchingJob
                }
                startWatchingOffers(for: searchingJob.id)
            }
            Task { await restoreConciergeHistory() }
        }
        if activeRole == .provider, providerActiveJob?.status == .onTheWay {
            startStreamingProviderLocationIfNeeded()
        }
    }

    // MARK: - Phase 2 Conversational Concierge

    func openConcierge(initialPrompt: String? = nil, startListeningImmediately: Bool = false) {
        if isGuestMode || !isAuthenticated {
            promptSignIn { [weak self] in
                self?.openConcierge(initialPrompt: initialPrompt, startListeningImmediately: startListeningImmediately)
            }
            return
        }
        conciergeError = nil
        isShowingConcierge = true
        voiceController.setSessionActive(true, appLanguage: language)
        Task {
            await restoreConciergeHistory()
            if let prompt = initialPrompt?.trimmingCharacters(in: .whitespacesAndNewlines), !prompt.isEmpty {
                sendConciergeMessage(prompt, fromVoice: false)
            } else if startListeningImmediately {
                startGeminiLiveSession()
            }
        }
    }

    private func bestCustomerAddress() -> String? {
        if let direct = currentUser?.homeAddress.trimmingCharacters(in: .whitespacesAndNewlines), !direct.isEmpty {
            return direct
        }
        return currentUser?.savedAddresses.first(where: { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty })?
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    func startGeminiLiveSession() {
        guard !isGuestMode, client.isAuthenticated else { return }
        voiceController.stopAll()
        geminiLiveClient.startSession(
            conversationId: conciergeConversationId,
            cityArea: currentUser?.cityArea.isEmpty == false ? currentUser?.cityArea : nil,
            fullAddress: bestCustomerAddress(),
            lat: currentUser?.lat,
            lng: currentUser?.lng,
            language: language.rawValue,
            authTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
    }

    private var hasSavedOrDraftAddress: Bool {
        let draftAddr = conciergeDraft?.fullAddress?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return !draftAddr.isEmpty || !(bestCustomerAddress() ?? "").isEmpty
    }

    func openConciergeAddressModal() {
        conciergeAddressModalMode = hasSavedOrDraftAddress ? "confirm_saved" : "missing"
        conciergeRequiresAddressModal = true
    }

    func dismissConciergeAddressModal() {
        conciergeRequiresAddressModal = false
    }

    func confirmCurrentConciergeLocation() {
        let draftArea = conciergeDraft?.cityArea?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let area = !draftArea.isEmpty ? draftArea : (currentUser?.cityArea.trimmingCharacters(in: .whitespacesAndNewlines) ?? "")
        let draftAddr = conciergeDraft?.fullAddress?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let addr = !draftAddr.isEmpty ? draftAddr : (bestCustomerAddress() ?? "")
        guard addr.count >= 4 else {
            conciergeAddressModalMode = "missing"
            return
        }
        let lat = conciergeDraft?.lat ?? currentUser?.lat
        let lng = conciergeDraft?.lng ?? currentUser?.lng
        conciergeRequiresAddressModal = false

        Task {
            if let res = await geminiLiveClient.saveDraftAddress(
                conversationId: conciergeConversationId,
                cityArea: area,
                fullAddress: addr,
                lat: lat,
                lng: lng,
                confirmExisting: true,
                authToken: client.getSession()?.accessToken
            ) {
                if let updated = res.draft { conciergeDraft = updated }
                if res.staleInvalidated { conciergePendingConfirmation = nil }
            } else {
                var d = conciergeDraft ?? ConciergeDraftPlan()
                d.fullAddress = addr
                if !area.isEmpty { d.cityArea = area }
                d.lat = lat
                d.lng = lng
                d.addressConfirmed = true
                conciergeDraft = d
            }

            let prompt = area.isEmpty
                ? "I confirm using \(addr) for this request. Please prepare my booking confirmation now."
                : "I confirm using \(addr) in \(area) for this request. Please prepare my booking confirmation now."
            if geminiLiveClient.isSessionConnected {
                geminiLiveClient.sendLiveTextTurn(prompt)
            } else {
                sendConciergeMessage(prompt, fromVoice: false)
            }
        }
    }

    func saveConciergePopupAddress(
        cityArea: String,
        fullAddress: String,
        lat: Double? = nil,
        lng: Double? = nil,
        saveAsDefault: Bool = false
    ) {
        let cleanAddr = String(fullAddress.trimmingCharacters(in: .whitespacesAndNewlines).prefix(220))
        let cleanArea = String(cityArea.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        guard cleanAddr.count >= 4 else { return }

        // Check whether location text actually changed vs old draft; invalidate stale confirmations immediately
        let prevAddr = conciergeDraft?.fullAddress?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let locationChanged = prevAddr.caseInsensitiveCompare(cleanAddr) != .orderedSame || lat != conciergeDraft?.lat || lng != conciergeDraft?.lng
        if locationChanged {
            conciergePendingConfirmation = nil
        }

        Task {
            isGeocodingPopupAddress = true
            var resolvedLat = lat
            var resolvedLng = lng
            var finalArea = cleanArea

            if resolvedLat == nil || resolvedLng == nil {
                let query = finalArea.isEmpty ? cleanAddr : "\(cleanAddr), \(finalArea)"
                if let match = (await GeoapifyService.searchAutocomplete(
                    query: query,
                    proximityLat: currentUser?.lat ?? 33.6844,
                    proximityLng: currentUser?.lng ?? 73.0479,
                    limit: 1
                )).first {
                    resolvedLat = match.lat
                    resolvedLng = match.lng
                    if finalArea.isEmpty, !match.city.isEmpty {
                        finalArea = match.suburb.isEmpty ? match.city : "\(match.city) - \(match.suburb)"
                    }
                } else {
                    // Never reuse mismatched GPS coords from a prior neighborhood
                    resolvedLat = nil
                    resolvedLng = nil
                }
            }
            isGeocodingPopupAddress = false
            conciergeRequiresAddressModal = false

            // Only update the customer's default profile address if they explicitly granted permission!
            if saveAsDefault, var profile = currentUser {
                var saved = profile.savedAddresses.filter { $0.caseInsensitiveCompare(cleanAddr) != .orderedSame }
                saved.insert(cleanAddr, at: 0)
                profile.savedAddresses = Array(saved.prefix(6))
                profile.homeAddress = cleanAddr
                if !finalArea.isEmpty { profile.cityArea = finalArea }
                if let resolvedLat, let resolvedLng {
                    profile.lat = resolvedLat
                    profile.lng = resolvedLng
                }
                currentUser = profile
                cacheProfile(profile)
                Task { try? await client.upsertUser(profile) }
            }

            if let res = await geminiLiveClient.saveDraftAddress(
                conversationId: conciergeConversationId,
                cityArea: finalArea,
                fullAddress: cleanAddr,
                lat: resolvedLat,
                lng: resolvedLng,
                confirmExisting: false,
                authToken: client.getSession()?.accessToken
            ) {
                if let updated = res.draft { conciergeDraft = updated }
                if res.staleInvalidated { conciergePendingConfirmation = nil }
            } else {
                var d = conciergeDraft ?? ConciergeDraftPlan()
                d.fullAddress = cleanAddr
                if !finalArea.isEmpty { d.cityArea = finalArea }
                d.lat = resolvedLat
                d.lng = resolvedLng
                d.addressConfirmed = true
                conciergeDraft = d
            }

            let coordNote = (resolvedLat != nil && resolvedLng != nil) ? " (with matching GPS coordinates pinned)" : ""
            let prompt = finalArea.isEmpty
                ? "My updated service address for this request is \(cleanAddr)\(coordNote). Please prepare a fresh booking confirmation now."
                : "My updated service address for this request is \(cleanAddr) in \(finalArea)\(coordNote). Please prepare a fresh booking confirmation now."
            if geminiLiveClient.isSessionConnected {
                geminiLiveClient.sendLiveTextTurn(prompt)
            } else {
                sendConciergeMessage(prompt, fromVoice: false)
            }
        }
    }

    func stopGeminiLiveSession() {
        geminiLiveClient.stopSession()
    }

    func closeConcierge() {
        geminiLiveClient.stopSession()
        voiceController.stopAll()
        voiceController.setSessionActive(false, appLanguage: language)
        isShowingConcierge = false
    }

    func handleScenePhaseChange(isForeground: Bool) {
        appIsForeground = isForeground
        if !isForeground {
            geminiLiveClient.interruptOrPause("Live voice paused while app moved to background.")
            voiceController.onAppBackgrounded()
        } else if isShowingConcierge {
            voiceController.setSessionActive(true, appLanguage: language)
        }
    }

    func navigateFromConciergeHint(_ hint: ConciergeNavigationHint) {
        closeConcierge()
        let match = hint.jobId.flatMap { id in customerRequests.first(where: { $0.id == id }) }
        switch hint.destination {
        case "tracking":
            if let match { openTracking(for: match) } else { customerTab = .activity }
        case "offers":
            if let match {
                activeLiveRequest = match
                startWatchingOffers(for: match.id)
                isShowingRequestFlow = true
            } else { customerTab = .activity }
        case "quote_review", "activity":
            if let match {
                activeLiveRequest = match
                isShowingRequestFlow = true
            } else { customerTab = .activity }
        case "visit_plan":
            if let draft = conciergeDraft { openConciergeDraftInVisitPlan(draft) } else { customerTab = .home }
        default:
            customerTab = .activity
        }
    }

    func restoreConciergeHistory() async {
        let savedId = conciergeConversationId ?? defaults.string(forKey: PrefKeys.conciergeConversationId)
        let hist = await HomEaseConciergeService.shared.loadHistory(
            conversationId: savedId,
            authToken: client.getSession()?.accessToken
        )
        guard hist.success else { return }
        if let convId = hist.conversationId, !convId.isEmpty {
            conciergeConversationId = convId
            defaults.set(convId, forKey: PrefKeys.conciergeConversationId)
        }
        conciergeMessages = hist.messages
        conciergeDraft = hist.draft
        conciergePendingConfirmation = hist.pendingConfirmation
        conciergeActionsEnabled = hist.actionsEnabled
        smartBookingEnabled = hist.smartBookingEnabled
        activeSmartBookingPolicy = hist.activeSmartPolicy
    }

    func sendConciergeMessage(_ text: String, fromVoice: Bool = false) {
        let clean = String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(700))
        guard clean.count >= 2, !isConciergeBusy else { return }
        if geminiLiveClient.isSessionConnected && !fromVoice {
            geminiLiveClient.sendLiveTextTurn(clean)
            return
        }
        lastConciergeTurnWasVoice = fromVoice

        conciergeMessages.append(ConciergeMessage(id: UUID().uuidString, role: "user", content: clean))
        isConciergeBusy = true
        conciergeError = nil
        conciergeStreamingText = ""
        conciergeStatusText = nil
        voiceController.onBackendRequestStarted(isVoiceTurn: fromVoice)
        let idempKey = UUID().uuidString

        Task {
            let res = await HomEaseConciergeService.shared.sendTurn(
                message: clean,
                conversationId: conciergeConversationId,
                cityArea: currentUser?.cityArea.isEmpty == false ? currentUser?.cityArea : nil,
                fullAddress: bestCustomerAddress(),
                lat: currentUser?.lat,
                lng: currentUser?.lng,
                language: language.rawValue,
                idempotencyKey: idempKey,
                inputModality: fromVoice ? "voice" : "text",
                authToken: client.getSession()?.accessToken,
                onStatusUpdate: { status in
                    Task { @MainActor in
                        self.conciergeStatusText = status
                        self.voiceController.onBackendStatusEvent(status)
                    }
                },
                onStreamDelta: { partial in
                    Task { @MainActor in self.conciergeStreamingText = partial }
                }
            )
            isConciergeBusy = false
            conciergeStreamingText = ""
            conciergeStatusText = nil

            guard res.success else {
                let errMsg = res.error ?? "Assistant unavailable right now."
                conciergeError = errMsg
                voiceController.onBackendResponseReceived(
                    assistantText: nil,
                    pendingConfirmation: nil,
                    actionsEnabled: conciergeActionsEnabled,
                    wasVoiceTurn: fromVoice,
                    fallbackError: errMsg
                )
                return
            }
            if let convId = res.conversationId, !convId.isEmpty {
                conciergeConversationId = convId
                defaults.set(convId, forKey: PrefKeys.conciergeConversationId)
            }
            if let msg = res.assistantMessage {
                conciergeMessages.append(msg)
            }
            if let d = res.draft { conciergeDraft = d }
            conciergePendingConfirmation = res.pendingConfirmation
            conciergeActionsEnabled = res.actionsEnabled
            let replyLower = (res.assistantMessage?.content ?? "").lowercased()
            let missingAddr = (conciergeDraft?.fullAddress?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true) &&
                (replyLower.contains("edit address") || replyLower.contains("street address") || replyLower.contains("add your address"))
            if res.pendingConfirmation != nil {
                conciergeRequiresAddressModal = false
            } else if missingAddr {
                conciergeRequiresAddressModal = true
            }
            voiceController.onBackendResponseReceived(
                assistantText: res.assistantMessage?.content,
                pendingConfirmation: res.pendingConfirmation,
                actionsEnabled: res.actionsEnabled,
                wasVoiceTurn: fromVoice,
                fallbackError: nil
            )
        }
    }

    func confirmConciergeAction(_ confirmation: ConciergeConfirmationCard) {
        guard !isConciergeConfirming else { return }
        isConciergeConfirming = true
        conciergeError = nil
        voiceController.stopListening()
        let idempKey = "confirm_\(confirmation.id)"

        Task {
            let res = await HomEaseConciergeService.shared.confirmAction(
                confirmation: confirmation,
                idempotencyKey: idempKey,
                authToken: client.getSession()?.accessToken
            )
            isConciergeConfirming = false
            guard res.success else {
                conciergeError = res.error ?? "Could not confirm action."
                await restoreConciergeHistory()
                return
            }
            conciergePendingConfirmation = nil
            voiceController.clearConfirmationState()
            if confirmation.actionName == "submit_service_request" {
                conciergeDraft = nil
            }
            if let msgText = res.assistantMessage, !msgText.isEmpty {
                conciergeMessages.append(ConciergeMessage(id: UUID().uuidString, role: "assistant", content: msgText))
                if lastConciergeTurnWasVoice && !voiceController.isMuted {
                    voiceController.speakAssistantText(msgText)
                }
            }
            await refreshAllData()
            if confirmation.actionName == "submit_service_request",
               let createdId = res.createdJobId,
               let job = customerRequests.first(where: { $0.id == createdId }) {
                activeLiveRequest = job
                startWatchingOffers(for: createdId)
            }
        }
    }

    func resetConciergeConversation() {
        geminiLiveClient.stopSession()
        voiceController.stopAll()
        Task {
            _ = await HomEaseConciergeService.shared.resetConversation(authToken: client.getSession()?.accessToken)
            defaults.removeObject(forKey: PrefKeys.conciergeConversationId)
            conciergeConversationId = nil
            conciergeMessages = []
            conciergeDraft = nil
            conciergeLiveOffers = []
            conciergeLiveBookings = []
            conciergePendingConfirmation = nil
            conciergeError = nil
        }
    }

    func openConciergeDraftInVisitPlan(_ draft: ConciergeDraftPlan) {
        geminiLiveClient.stopSession()
        voiceController.stopAll()
        isShowingConcierge = false
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 250_000_000)
            openRequestFlow(
                categoryId: draft.categoryId,
                problemDraft: draft.serviceNote ?? draft.specificProblem ?? "",
                assetDraft: draft.assetName ?? "",
                aiResult: draft.toDetectionResult()
            )
        }
    }

    // MARK: - Phase 5 Provider Copilot & Dashboard

    func loadProviderDashboardData() async {
        guard isAuthenticated, !isGuestMode else { return }
        if let summary = try? await client.fetchProviderDashboardSummary() {
            self.providerDashboardSummary = summary
        }
        if let opps = try? await client.fetchProviderRankedOpportunities(category: nil, filter: providerOpportunityFilter) {
            self.providerRankedOpportunities = opps
        }
    }

    func setProviderOpportunityFilter(_ filter: String) {
        providerOpportunityFilter = filter
        Task { await loadProviderDashboardData() }
    }

    func openProviderCopilot(initialPrompt: String? = nil, startListeningImmediately: Bool = false) {
        if isGuestMode || !client.isAuthenticated {
            promptSignIn()
            return
        }
        isShowingConcierge = false
        providerCopilotError = nil
        isShowingProviderCopilot = true
        voiceController.setSessionActive(true, appLanguage: language)
        Task {
            await restoreProviderCopilotHistory()
            await loadProviderDashboardData()
            let trimmed = initialPrompt?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            if !trimmed.isEmpty {
                sendProviderCopilotMessage(trimmed, fromVoice: false)
            } else if startListeningImmediately {
                voiceController.startListening(autoSendFinal: true)
            }
        }
    }

    func closeProviderCopilot() {
        voiceController.stopAll()
        voiceController.setSessionActive(false, appLanguage: language)
        isShowingProviderCopilot = false
    }

    func restoreProviderCopilotHistory() async {
        let savedId = providerCopilotConversationId ?? defaults.string(forKey: PrefKeys.providerCopilotConversationId)
        let hist = await HomEaseConciergeService.shared.loadHistory(
            conversationId: savedId,
            assistantRole: "provider",
            authToken: client.getSession()?.accessToken
        )
        guard hist.success else { return }
        if let convId = hist.conversationId, !convId.isEmpty {
            providerCopilotConversationId = convId
            defaults.set(convId, forKey: PrefKeys.providerCopilotConversationId)
        }
        providerCopilotMessages = hist.messages
        providerCopilotPendingConfirmation = hist.pendingConfirmation
        providerCopilotEnabled = hist.providerCopilotEnabled
        providerCopilotActionsEnabled = hist.actionsEnabled && hist.providerCopilotActionsEnabled
    }

    func sendProviderCopilotMessage(_ text: String, fromVoice: Bool = false) {
        let clean = String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(700))
        guard clean.count >= 2, !isProviderCopilotBusy else { return }
        lastConciergeTurnWasVoice = fromVoice
        providerCopilotMessages.append(ConciergeMessage(id: UUID().uuidString, role: "user", content: clean))
        isProviderCopilotBusy = true
        providerCopilotError = nil
        providerCopilotStreamingText = ""
        providerCopilotStatusText = nil
        voiceController.onBackendRequestStarted(isVoiceTurn: fromVoice)

        let idempKey = UUID().uuidString
        let user = currentUser
        Task {
            let res = await HomEaseConciergeService.shared.sendTurn(
                message: clean,
                conversationId: providerCopilotConversationId,
                cityArea: user?.cityArea,
                fullAddress: nil,
                lat: nil,
                lng: nil,
                language: language.rawValue,
                idempotencyKey: idempKey,
                inputModality: fromVoice ? "voice" : "text",
                assistantRole: "provider",
                authToken: client.getSession()?.accessToken,
                onStatusUpdate: { [weak self] st in
                    Task { @MainActor in
                        self?.providerCopilotStatusText = st
                        self?.voiceController.onBackendStatusEvent(st)
                    }
                },
                onStreamDelta: { [weak self] partial in
                    Task { @MainActor in
                        self?.providerCopilotStreamingText = partial
                    }
                }
            )
            isProviderCopilotBusy = false
            providerCopilotStreamingText = ""
            providerCopilotStatusText = nil

            guard res.success else {
                let errMsg = res.error ?? "Provider Copilot unavailable right now."
                providerCopilotError = errMsg
                voiceController.onBackendResponseReceived(
                    assistantText: nil,
                    pendingConfirmation: nil,
                    actionsEnabled: providerCopilotActionsEnabled,
                    wasVoiceTurn: fromVoice,
                    fallbackError: errMsg
                )
                return
            }
            if let convId = res.conversationId, !convId.isEmpty {
                providerCopilotConversationId = convId
                defaults.set(convId, forKey: PrefKeys.providerCopilotConversationId)
            }
            if let msg = res.assistantMessage {
                providerCopilotMessages.append(msg)
                if let dash = msg.cards?.providerDashboard {
                    self.providerDashboardSummary = dash
                }
                if let opps = msg.cards?.providerOpportunities, !opps.isEmpty {
                    self.providerRankedOpportunities = opps
                }
            }
            providerCopilotPendingConfirmation = res.pendingConfirmation
            providerCopilotActionsEnabled = res.actionsEnabled
            voiceController.onBackendResponseReceived(
                assistantText: res.assistantMessage?.content,
                pendingConfirmation: res.pendingConfirmation,
                actionsEnabled: res.actionsEnabled,
                wasVoiceTurn: fromVoice,
                fallbackError: nil
            )
        }
    }

    func confirmProviderCopilotAction(_ confirmation: ConciergeConfirmationCard) {
        guard !isProviderCopilotConfirming else { return }
        isProviderCopilotConfirming = true
        providerCopilotError = nil
        voiceController.stopListening()
        let idempKey = "prov_confirm_\(confirmation.id)"

        Task {
            let res = await HomEaseConciergeService.shared.confirmAction(
                confirmation: confirmation,
                idempotencyKey: idempKey,
                assistantRole: "provider",
                authToken: client.getSession()?.accessToken
            )
            isProviderCopilotConfirming = false
            guard res.success else {
                providerCopilotError = res.error ?? "Could not confirm action."
                await restoreProviderCopilotHistory()
                return
            }
            providerCopilotPendingConfirmation = nil
            voiceController.clearConfirmationState()
            if let msgText = res.assistantMessage, !msgText.isEmpty {
                providerCopilotMessages.append(ConciergeMessage(id: UUID().uuidString, role: "assistant", content: msgText))
                if lastConciergeTurnWasVoice && !voiceController.isMuted {
                    voiceController.speakAssistantText(msgText)
                }
            }
            await refreshAllData()
        }
    }

    func resetProviderCopilotConversation() {
        voiceController.stopAll()
        Task {
            _ = await HomEaseConciergeService.shared.resetConversation(
                assistantRole: "provider",
                authToken: client.getSession()?.accessToken
            )
            defaults.removeObject(forKey: PrefKeys.providerCopilotConversationId)
            providerCopilotConversationId = nil
            providerCopilotMessages = []
            providerCopilotPendingConfirmation = nil
            providerCopilotError = nil
        }
    }

    func completeCustomerRegistration(
        name: String,
        cityArea: String,
        homeAddress: String,
        notificationPreference: String
    ) async -> Result<Void, Error> {
        let userId = client.getSession()?.userId ?? ""
        var savedAddresses = currentUser?.savedAddresses ?? []
        if !homeAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !savedAddresses.contains(homeAddress) {
            savedAddresses.insert(homeAddress, at: 0)
        }
        let profile = UserProfile(
            id: userId,
            phone: currentPhoneNumber,
            role: .customer,
            name: name.trimmingCharacters(in: .whitespacesAndNewlines),
            cityArea: cityArea,
            homeAddress: homeAddress.trimmingCharacters(in: .whitespacesAndNewlines),
            status: currentUser?.status ?? .pending,
            savedAddresses: savedAddresses,
            notificationPreference: notificationPreference
        )
        do {
            try await client.upsertUser(profile)
            self.currentUser = profile
            cacheProfile(profile)
            self.activeRole = .customer
            self.destination = .customerHome
            if let action = self.pendingAuthCompletion {
                self.pendingAuthCompletion = nil
                action()
            }
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    func saveCustomerProfileUpdates(name: String, cityArea: String, homeAddress: String, notificationPreference: String) async -> Result<Void, Error> {
        guard var profile = currentUser else {
            return .failure(HomEaseAPIError.sessionExpired("Please sign in first."))
        }
        profile.name = name.trimmingCharacters(in: .whitespacesAndNewlines)
        profile.cityArea = cityArea
        profile.homeAddress = homeAddress
        profile.notificationPreference = notificationPreference
        if !homeAddress.isEmpty && !profile.savedAddresses.contains(homeAddress) {
            profile.savedAddresses.insert(homeAddress, at: 0)
        }
        do {
            try await client.upsertUser(profile)
            self.currentUser = profile
            cacheProfile(profile)
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    func addSavedAddress(_ address: String) {
        let trimmed = address.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, var profile = currentUser else { return }
        if !profile.savedAddresses.contains(trimmed) {
            profile.savedAddresses.insert(trimmed, at: 0)
            currentUser = profile
            cacheProfile(profile)
        }
    }

    func startProviderOnboardingVoiceSession(seedDraft: [String: Any], isResubmission: Bool) {
        guard client.isAuthenticated else { return }
        voiceController.stopAll()
        geminiLiveClient.onboardingStateProvider = { [weak self] in
            guard let d = self?.providerOnboardingDraft else { return [:] }
            return [
                "has_cnic_number": d.hasCnicNumber,
                "has_date_of_birth": d.hasDateOfBirth,
                "has_payout_account_number": d.hasPayoutAccountNumber,
                "has_profile_photo": d.hasProfilePhoto,
                "has_cnic_front": d.hasCnicFront,
                "has_cnic_back": d.hasCnicBack,
                "has_business_photo": d.hasBusinessPhoto
            ]
        }
        geminiLiveClient.startProviderOnboardingSession(
            conversationId: providerOnboardingConversationId,
            seedDraft: seedDraft,
            isResubmission: isResubmission,
            rejectionReason: providerRejectionReason ?? currentUser?.rejectionReason,
            language: language.rawValue,
            authTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
    }

    func syncProviderOnboardingDraftPatch(_ patch: [String: Any], archive: Bool = false) {
        Task {
            await geminiLiveClient.syncOnboardingState(
                draft: patch,
                archive: archive,
                authToken: client.getSession()?.accessToken
            )
        }
    }

    func clearProviderOnboardingRequestedTriggers() {
        providerOnboardingRequestedDocTarget = nil
        providerOnboardingRequestedLocationPin = false
    }

    func beginProviderResubmission() {
        isProviderResubmission = true
        destination = .providerRegistration
    }

    func submitProviderRegistration(
        profile: UserProfile,
        profilePhotoData: Data?,
        cnicFrontData: Data?,
        cnicBackData: Data?,
        businessPhotoData: Data?
    ) async -> Result<Void, Error> {
        do {
            if isProviderResubmission || currentUser?.status == .rejected {
                try await client.resubmitProviderApplication(
                    provider: profile,
                    profilePhotoData: profilePhotoData,
                    cnicFrontData: cnicFrontData,
                    cnicBackData: cnicBackData,
                    businessPhotoData: businessPhotoData
                )
            } else {
                try await client.submitProviderRegistration(
                    provider: profile,
                    profilePhotoData: profilePhotoData,
                    cnicFrontData: cnicFrontData,
                    cnicBackData: cnicBackData,
                    businessPhotoData: businessPhotoData
                )
            }
            geminiLiveClient.stopSession()
            await geminiLiveClient.syncOnboardingState(
                draft: ["focused_card": "review"],
                archive: true,
                authToken: client.getSession()?.accessToken
            )
            var updated = profile
            updated.role = .provider
            updated.status = .pending
            updated.isOnline = false
            updated.rejectionReason = nil
            self.isProviderResubmission = false
            self.providerRejectionReason = nil
            self.providerOnboardingConversationId = nil
            self.providerOnboardingDraft = nil
            self.providerOnboardingTurns = []
            self.currentUser = updated
            self.activeRole = .provider
            cacheProfile(updated)
            await refreshAllData()
            self.providerTab = .work
            self.destination = .providerHome
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    func refreshAccountStatus() {
        guard let userId = client.getSession()?.userId else { return }
        isRefreshingStatus = true
        statusCheckMessage = nil
        providerActionError = nil
        Task {
            await hydrateAuthenticatedSession(phone: currentPhoneNumber, userId: userId)
            self.isRefreshingStatus = false
            if self.currentUser?.status.isApproved == true {
                self.statusCheckMessage = Strings.copy(en: "Synced · Your provider account is approved & verified!", ur: "تازہ ہو گیا · آپ کا اکاؤنٹ منظور ہو چکا ہے!", self.language)
            } else if self.currentUser?.status == .suspended {
                let reason = self.providerRejectionReason ?? self.currentUser?.rejectionReason
                self.statusCheckMessage = Strings.copy(
                    en: reason?.isEmpty == false ? "Account suspended: \(reason!)" : "Account suspended by operations. Please contact support.",
                    ur: "اکاؤنٹ عارضی طور پر معطل ہے۔ سپورٹ سے رابطہ کریں۔",
                    self.language
                )
            } else if self.currentUser?.status == .rejected {
                let reason = self.providerRejectionReason ?? self.currentUser?.rejectionReason
                self.statusCheckMessage = Strings.copy(
                    en: reason?.isEmpty == false ? "Rejected: \(reason!)" : "Application needs revision. Update your details and resubmit.",
                    ur: "درخواست مسترد ہوئی۔ تفصیلات درست کر کے دوبارہ جمع کروائیں۔",
                    self.language
                )
            } else {
                self.statusCheckMessage = Strings.copy(en: "Synced · Still under review by operations.", ur: "تازہ ہو گیا · ابھی جانچ جاری ہے۔", self.language)
            }
        }
    }

    func refreshProviderWorkspace() async {
        guard let userId = client.getSession()?.userId else { return }
        isRefreshingStatus = true
        statusCheckMessage = nil
        providerActionError = nil
        defer { isRefreshingStatus = false }

        await hydrateAuthenticatedSession(phone: currentPhoneNumber, userId: userId)
        await refreshAllData()
        if currentUser?.status.isApproved == true {
            await loadProviderDashboardData()
            statusCheckMessage = Strings.copy(
                en: currentUser?.isOnline == true ? "Synced just now · Approved & Online" : "Synced just now · Approved & Verified",
                ur: "تازہ ہو گیا · تصدیق شدہ کاریگر",
                language
            )
        } else {
            statusCheckMessage = Strings.copy(en: "Synced just now · Still under review.", ur: "تازہ ہو گیا · ابھی جانچ جاری ہے۔", language)
        }
    }

    // MARK: - Customer Flows

    var activeCustomerJob: ServiceRequest? {
        customerRequests.first { $0.status.isActiveForCustomer }
    }

    var latestCompletedCustomerJob: ServiceRequest? {
        customerRequests
            .filter { $0.status == .completed }
            .sorted { ($0.completedAt ?? $0.createdAt) > ($1.completedAt ?? $1.createdAt) }
            .first
    }

    var customerAwaitingRatingJob: ServiceRequest? {
        customerRequests.first { $0.status == .awaitingCustomerConfirmation || ($0.status == .completed && $0.ratingGiven == nil) }
    }

    func openRequestFlow(
        categoryId: String? = nil,
        problemDraft: String = "",
        assetDraft: String = "",
        aiResult: CategoryDetectionResult? = nil
    ) {
        draftCategoryId = categoryId ?? aiResult?.categoryId ?? "plumbing"
        draftProblemText = problemDraft
        draftAssetName = assetDraft.isEmpty ? (aiResult?.assetName ?? "") : assetDraft
        draftAiResult = aiResult
        requestSubmissionError = nil
        isShowingRequestFlow = true
    }

    func submitCustomerRequest(
        categoryId: String,
        serviceTitle: String,
        description: String,
        cityArea: String,
        fullAddress: String,
        budgetRs: Int,
        lat: Double?,
        lng: Double?,
        bookingType: BookingType,
        diagnosticFeeRs: Int,
        urgency: String,
        preferredSchedule: String,
        assetName: String,
        dispatchMode: DispatchMode,
        requestedDateIso: String?,
        preferredTimeWindow: String?,
        scheduleFlexibility: String?,
        isSafetySensitive: Bool,
        relatedPriorJobId: String?,
        priorServiceContext: String?,
        smartPolicy: SmartBookingPolicyConfig? = nil
    ) async -> ServiceRequest? {
        guard !isSubmittingRequest, let user = currentUser else { return nil }
        isSubmittingRequest = true
        requestSubmissionError = nil
        defer { isSubmittingRequest = false }

        let catItem = ServiceCatalog.findCategory(categoryId)
        let categoryTitle = catItem?.localizedName(.english) ?? "Plumbing & Water"
        let requestSignature = BookingIdempotencyStore.computeSignature(
            categoryId: categoryId,
            serviceTitle: serviceTitle,
            fullAddress: fullAddress,
            budgetRs: budgetRs,
            dispatchMode: dispatchMode.rawValue,
            bookingType: bookingType.rawValue,
            smartBookingMaxRs: (smartPolicy?.enabled == true) ? smartPolicy?.maxPriceRs : nil,
            requestedDateIso: requestedDateIso,
            preferredTimeWindow: preferredTimeWindow,
            preferredSchedule: preferredSchedule,
            scheduleFlexibility: scheduleFlexibility,
            urgency: urgency,
            cityArea: cityArea,
            assetName: assetName,
            smartBookingStrategy: (smartPolicy?.enabled == true) ? smartPolicy?.strategy : nil,
            smartBookingMinRating: (smartPolicy?.enabled == true) ? smartPolicy?.minRating : nil
        )
        let clientRequestId = bookingIdempotencyStore.resolveOrCreateKey(userId: user.id, signature: requestSignature)

        do {
            let result = try await client.createJobWithSmartBooking(
                customerPhone: user.phone,
                customerName: user.name.isEmpty ? "Customer" : user.name,
                category: categoryTitle,
                categoryId: categoryId,
                serviceTitle: serviceTitle,
                description: description,
                cityArea: cityArea,
                fullAddress: fullAddress,
                budgetRs: budgetRs,
                lat: lat,
                lng: lng,
                bookingType: bookingType,
                diagnosticFeeRs: diagnosticFeeRs,
                urgency: urgency,
                preferredSchedule: preferredSchedule,
                assetName: assetName,
                dispatchMode: dispatchMode,
                requestedDateIso: requestedDateIso,
                preferredTimeWindow: preferredTimeWindow,
                scheduleFlexibility: scheduleFlexibility,
                isSafetySensitive: isSafetySensitive,
                relatedPriorJobId: relatedPriorJobId,
                priorServiceContext: priorServiceContext,
                smartPolicy: smartPolicy,
                clientRequestId: clientRequestId
            )
            bookingIdempotencyStore.clear(userId: user.id)
            let jobId = result.jobId

            let created = ServiceRequest(
                id: jobId,
                customerId: user.id,
                customerPhone: user.phone,
                customerName: user.name.isEmpty ? "Customer" : user.name,
                categoryId: categoryId,
                categoryTitle: categoryTitle,
                serviceTitle: serviceTitle,
                description: description,
                cityArea: cityArea,
                fullAddress: fullAddress,
                budgetRs: budgetRs,
                status: result.immediateExecution ? .accepted : .searching,
                createdAt: Date(),
                lat: lat,
                lng: lng,
                bookingType: bookingType,
                diagnosticFeeRs: diagnosticFeeRs,
                urgencyLevel: urgency,
                preferredSchedule: preferredSchedule,
                assetName: assetName,
                dispatchMode: dispatchMode,
                requestedDateIso: requestedDateIso,
                preferredTimeWindow: preferredTimeWindow,
                scheduleFlexibility: scheduleFlexibility,
                isSafetySensitive: isSafetySensitive,
                relatedPriorJobId: relatedPriorJobId,
                priorServiceContext: priorServiceContext
            )
            if !customerRequests.contains(where: { $0.id == created.id }) {
                customerRequests.insert(created, at: 0)
            }
            activeLiveRequest = created
            dispatchedEligibleProviders = nil
            activeSmartBookingPolicy = result.policy
            dispatchProgress = nil
            cacheCustomerJobs(customerRequests)
            startWatchingOffers(for: jobId)
            if result.immediateExecution {
                await refreshOffersAndActiveJob(jobId: jobId)
            }
            Task {
                let res = await client.dispatchNotificationEvent(jobId: jobId, event: "job_created")
                if let res {
                    self.dispatchedEligibleProviders = res.eligibleProviders
                }
            }
            return created
        } catch {
            if !BookingIdempotencyStore.isRetryableSubmissionError(error) {
                bookingIdempotencyStore.clear(userId: user.id)
            }
            requestSubmissionError = error.localizedDescription
            return nil
        }
    }

    func startWatchingOffers(for jobId: String) {
        offersPollTask?.cancel()
        offersSub?.disconnect()

        let sub = SupabaseRealtimeSubscription(
            topic: "job-offers-\(jobId)",
            table: "job_offers",
            filter: "job_id=eq.\(jobId)",
            accessTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
        sub.onPostgresChange = { [weak self] _ in
            Task { @MainActor in
                await self?.refreshOffersAndActiveJob(jobId: jobId)
            }
        }
        sub.connect()
        offersSub = sub

        offersPollTask = Task { [weak self] in
            while !Task.isCancelled {
                await self?.refreshOffersAndActiveJob(jobId: jobId)
                try? await Task.sleep(nanoseconds: 4_000_000_000)
            }
        }
    }

    func stopWatchingOffers() {
        offersPollTask?.cancel()
        offersSub?.disconnect()
        offersSub = nil
    }

    func refreshOffersAndActiveJob(jobId: String) async {
        if let updated = try? await client.getJobById(jobId) {
            if activeLiveRequest?.id == jobId {
                activeLiveRequest = updated
            }
            upsertLocalCustomerJob(updated)
            if updated.status != .searching {
                stopWatchingOffers()
            }
        }
        if let offers = try? await client.getOffersForJob(jobId) {
            let prevIds = Set(incomingOffers.map(\.id))
            incomingOffers = offers
            if let newest = offers.first(where: { $0.status == "pending" && !prevIds.contains($0.id) }) {
                LocalNotificationManager.shared.post(
                    title: "New technician offer",
                    body: "\(newest.providerName) proposed Rs \(newest.effectivePriceRs)",
                    identifier: "offer-\(newest.id)"
                )
            }
        }
        await refreshServerRankedOffers(jobId: jobId)
    }

    func setOfferSortStrategy(_ strategy: OfferSortStrategy) {
        offerSortStrategy = strategy
        guard let jobId = activeLiveRequest?.id, !jobId.isEmpty else { return }
        Task { await refreshServerRankedOffers(jobId: jobId) }
    }

    func refreshServerRankedOffers(jobId: String) async {
        if let rows = try? await client.fetchRankedJobOffers(jobId: jobId, strategy: offerSortStrategy.rawValue) {
            var map: [String: ServerRankedOfferOverride] = [:]
            for r in rows { map[r.offerId] = r }
            serverRankedOffers = map
        }
        if let progress = try? await client.fetchCustomerDispatchStatus(jobId: jobId) {
            dispatchProgress = progress
            activeSmartBookingPolicy = progress.latestPolicy
            if progress.eligibleOnlineCount > 0 || dispatchedEligibleProviders == nil {
                dispatchedEligibleProviders = progress.eligibleOnlineCount
            }
        }
    }

    func stopSmartBooking(jobId: String, policyId: String? = nil) {
        Task {
            let rpcOk = (try? await client.cancelSmartBookingPolicy(jobId: jobId, policyId: policyId, reason: "Stopped by customer")) ?? false
            let edgeOk = rpcOk ? true : await HomEaseConciergeService.shared.stopSmartBooking(jobId: jobId, policyId: policyId, authToken: client.getSession()?.accessToken)
            if rpcOk || edgeOk {
                if activeSmartBookingPolicy?.jobId == jobId { activeSmartBookingPolicy = nil }
                await refreshServerRankedOffers(jobId: jobId)
            }
        }
    }

    func enableSmartBookingOnActiveJob(_ config: SmartBookingPolicyConfig) {
        guard let jobId = activeLiveRequest?.id, !jobId.isEmpty else { return }
        Task {
            requestSubmissionError = nil
            do {
                let res = try await client.enableSmartBookingPolicy(
                    jobId: jobId,
                    maxPriceRs: config.maxPriceRs,
                    minRating: config.minRating,
                    strategy: config.strategy,
                    maxWaitMinutes: config.maxWaitMinutes,
                    requirePriorProvider: config.requirePriorProvider,
                    priorProviderId: config.preferredPriorProviderId,
                    createdBy: "manual_ui",
                    autoNegotiate: config.autoNegotiate
                )
                activeSmartBookingPolicy = res.policy
                await refreshOffersAndActiveJob(jobId: jobId)
            } catch {
                requestSubmissionError = error.localizedDescription
            }
        }
    }

    func acceptOffer(_ offer: JobOffer, on jobId: String) async -> Result<Void, Error> {
        do {
            try await client.acceptJobOffer(jobId: jobId, offer: offer)
            await refreshOffersAndActiveJob(jobId: jobId)
            return .success(())
        } catch {
            await refreshOffersAndActiveJob(jobId: jobId)
            return .failure(error)
        }
    }

    func rejectOffer(_ offer: JobOffer, on jobId: String) async {
        _ = try? await client.rejectJobOffer(offerId: offer.id)
        await refreshOffersAndActiveJob(jobId: jobId)
    }

    func approveDiagnosticQuote(job: ServiceRequest) async -> Result<Void, Error> {
        guard let quoted = job.quotedRepairPriceRs else {
            return .failure(HomEaseAPIError.validation("No quote amount available."))
        }
        do {
            try await client.approveJobQuote(jobId: job.id, expectedQuotedPriceRs: quoted)
            await refreshAllData()
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    func confirmCustomerCompletionAndRate(job: ServiceRequest, rating: Int, comment: String) async -> Result<Void, Error> {
        do {
            if job.status != .completed {
                try await client.updateJobStatus(jobId: job.id, status: .completed)
            }
            if let customerId = client.getSession()?.userId, let providerId = job.selectedProviderId {
                try await client.submitJobRating(jobId: job.id, customerId: customerId, providerId: providerId, rating: rating, comment: comment)
            }
            if let idx = customerRequests.firstIndex(where: { $0.id == job.id }) {
                customerRequests[idx].status = .completed
                customerRequests[idx].completedAt = Date()
                customerRequests[idx].ratingGiven = rating
                customerRequests[idx].ratingComment = comment
                cacheCustomerJobs(customerRequests)
            }
            await refreshAllData()
            return .success(())
        } catch {
            await refreshAllData()
            return .failure(error)
        }
    }

    func cancelJob(_ job: ServiceRequest, by role: UserRole, reason: String) async -> Result<Void, Error> {
        do {
            try await client.cancelJob(jobId: job.id, cancelledBy: role.wireValue, reason: reason)
            if activeLiveRequest?.id == job.id {
                activeLiveRequest = nil
                stopWatchingOffers()
            }
            await refreshAllData()
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    func reportDispute(jobId: String, role: UserRole, category: String, description: String) async -> Result<Void, Error> {
        do {
            try await client.reportJobDispute(jobId: jobId, reporterRole: role.wireValue, category: category, description: description)
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    func updateJobAsset(jobId: String, assetName: String) async -> Result<Void, Error> {
        do {
            let ok = try await client.updateJobAssetName(jobId: jobId, assetName: assetName)
            if ok {
                if let idx = customerRequests.firstIndex(where: { $0.id == jobId }) {
                    customerRequests[idx].assetName = assetName.trimmingCharacters(in: .whitespacesAndNewlines)
                    cacheCustomerJobs(customerRequests)
                }
                return .success(())
            }
            return .failure(HomEaseAPIError.validation("Could not update asset tag."))
        } catch {
            return .failure(error)
        }
    }

    // MARK: - Provider Flows

    var providerActiveJob: ServiceRequest? {
        providerAssignedJobs.first {
            $0.status == .accepted || $0.status == .onTheWay || $0.status == .arrived || $0.status == .inProgress
        }
    }

    var providerPastJobs: [ServiceRequest] {
        providerAssignedJobs.filter {
            $0.status == .awaitingCustomerConfirmation || $0.status == .completed || $0.status == .cancelled
        }
    }

    var providerTotalEarnedRs: Int {
        providerAssignedJobs
            .filter { $0.status == .completed }
            .reduce(0) { $0 + ($1.agreedPriceRs > 0 ? $1.agreedPriceRs : $1.budgetRs) }
    }

    func toggleProviderOnline(_ isOnline: Bool) {
        providerActionLoading = true
        providerActionError = nil
        Task {
            if isOnline && currentUser?.status.isApproved != true,
               let userId = client.getSession()?.userId {
                await hydrateAuthenticatedSession(phone: currentPhoneNumber, userId: userId)
            }
            guard currentUser?.status.isApproved == true || !isOnline else {
                self.providerActionError = Strings.copy(en: "Verification must be approved before going online.", ur: "آن لائن ہونے سے پہلے اکاؤنٹ کی منظوری ضروری ہے۔", language)
                self.providerActionLoading = false
                return
            }
            let loc = await LocationManager.shared.requestCurrentLocation()
            do {
                let ok = try await client.updateProviderPresence(
                    isOnline: isOnline,
                    lat: loc?.coordinate.latitude,
                    lng: loc?.coordinate.longitude,
                    availabilityWindow: currentUser?.availabilityWindow ?? "all_day"
                )
                if ok {
                    self.currentUser?.isOnline = isOnline
                    if let loc {
                        self.currentUser?.lat = loc.coordinate.latitude
                        self.currentUser?.lng = loc.coordinate.longitude
                    }
                    if let u = self.currentUser { self.cacheProfile(u) }
                    if isOnline {
                        await self.refreshOpenJobs()
                    } else {
                        self.availableJobs = []
                    }
                }
            } catch {
                self.providerActionError = error.localizedDescription
            }
            self.providerActionLoading = false
        }
    }

    func refreshOpenJobs(category: String? = nil) async {
        guard activeRole == .provider, currentUser?.status.isApproved == true else { return }
        if let jobs = try? await client.getOpenJobs(category: category) {
            let prevIds = Set(self.availableJobs.map(\.id))
            let newIds = Set(jobs.map(\.id))
            self.availableJobs = jobs
            if !hasSeededInitialOpenJobs {
                alertedOpenJobIds.formUnion(newIds)
                hasSeededInitialOpenJobs = true
            } else {
                for job in jobs where !alertedOpenJobIds.contains(job.id) {
                    alertProviderOfNewOpenJob(job)
                }
            }
            if prevIds != newIds {
                await loadProviderDashboardData()
            }
        }
        if let userId = client.getSession()?.userId,
           let offers = try? await client.getProviderSubmittedOffers(providerId: userId) {
            self.providerSubmittedOffers = offers
        }
    }

    private func alertProviderOfNewOpenJob(_ job: ServiceRequest) {
        guard alertedOpenJobIds.insert(job.id).inserted else { return }
        AudioServicesPlaySystemSound(1007)
        let content = UNMutableNotificationContent()
        content.title = Strings.copy(
            en: "New \(job.categoryTitle) Request · Rs \(job.budgetRs)",
            ur: "نئی سروس درخواست · Rs \(job.budgetRs)",
            language
        )
        content.body = "\(job.serviceTitle) (\(job.cityArea))"
        content.sound = .default
        let req = UNNotificationRequest(identifier: "job_ping_\(job.id)", content: content, trigger: nil)
        UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
    }

    func providerOfferForJob(_ jobId: String) -> JobOffer? {
        providerSubmittedOffers.first(where: { $0.jobId == jobId && $0.status == "pending" })
    }

    func withdrawProviderOffer(_ offer: JobOffer) async -> Result<Void, Error> {
        providerActionLoading = true
        providerActionError = nil
        defer { providerActionLoading = false }
        do {
            let ok = try await client.withdrawJobOffer(offerId: offer.id, expectedVersion: offer.version)
            if ok {
                providerActionNotice = Strings.copy(en: "Offer withdrawn.", ur: "پیشکش واپس لے لی گئی۔", language)
                await refreshOpenJobs()
                await loadProviderDashboardData()
                return .success(())
            }
            let err = HomEaseAPIError.validation("Unable to withdraw offer (it may already have been accepted or closed).")
            providerActionError = err.localizedDescription
            return .failure(err)
        } catch {
            providerActionError = error.localizedDescription
            return .failure(error)
        }
    }

    func providerAcceptDirectly(_ job: ServiceRequest) async -> Result<Void, Error> {
        providerActionLoading = true
        providerActionError = nil
        defer { providerActionLoading = false }
        do {
            try await client.acceptJobDirectly(jobId: job.id)
            providerActionNotice = Strings.copy(en: "Job accepted! Customer address unlocked.", ur: "کام قبول ہو گیا! گاہک کا پتہ کھل گیا ہے۔", language)
            await refreshAllData()
            await loadProviderDashboardData()
            startStreamingProviderLocationIfNeeded()
            return .success(())
        } catch {
            providerActionError = error.localizedDescription
            return .failure(error)
        }
    }

    func providerSubmitOffer(
        job: ServiceRequest,
        priceRs: Int,
        note: String?,
        proposedAvailability: String?
    ) async -> Result<String, Error> {
        providerActionLoading = true
        providerActionError = nil
        defer { providerActionLoading = false }
        do {
            let existing = providerOfferForJob(job.id)
            let offerId = try await client.submitJobOffer(
                jobId: job.id,
                priceRs: priceRs,
                offerNote: note,
                proposedAvailability: proposedAvailability,
                expectedOfferId: existing?.id,
                expectedVersion: existing?.version
            )
            providerActionNotice = Strings.copy(en: "Offer sent to customer (Rs \(priceRs)).", ur: "پیشکش گاہک کو بھیج دی گئی۔", language)
            await refreshOpenJobs()
            await loadProviderDashboardData()
            return .success(offerId)
        } catch {
            providerActionError = error.localizedDescription
            return .failure(error)
        }
    }

    func respondToHomeaseCounteroffer(
        offer: JobOffer,
        action: String,
        revisedPriceRs: Int? = nil,
        note: String? = nil
    ) async -> Result<[String: Any], Error> {
        providerActionLoading = true
        providerActionError = nil
        providerActionNotice = nil
        defer { providerActionLoading = false }
        do {
            let res = try await client.respondToHomeaseCounteroffer(
                offerId: offer.id,
                action: action,
                expectedVersion: offer.version,
                revisedPriceRs: revisedPriceRs,
                offerNote: note
            )
            let act = action.lowercased()
            let assigned = res["assigned"] as? Bool ?? false
            let assignedToMe = res["assigned_to_caller"] as? Bool ?? false
            if act == "accept" && assignedToMe {
                let agreed = res["agreed_price_rs"] as? Int ?? (offer.homeaseCounterPriceRs ?? offer.effectivePriceRs)
                providerActionNotice = Strings.copy(en: "Counteroffer accepted! Job assigned at Rs \(agreed).", ur: "کاؤنٹر آفر قبول! کام تفویض ہو گیا۔", language)
            } else if act == "accept" && assigned {
                providerActionNotice = Strings.copy(en: "Updated; customer preference selected another specialist.", ur: "اپڈیٹ ہو گیا۔", language)
            } else if act == "decline" {
                providerActionNotice = Strings.copy(en: "Counteroffer declined. Search continues for the customer.", ur: "کاؤنٹر آفر مسترد کر دی گئی۔", language)
            } else if act == "revise" && assigned {
                providerActionNotice = Strings.copy(en: "Revised offer accepted automatically!", ur: "ترمیم شدہ پیشکش خودکار قبول ہو گئی!", language)
            } else {
                providerActionNotice = Strings.copy(en: "Revised offer Rs \(revisedPriceRs ?? offer.effectivePriceRs) submitted.", ur: "ترمیم شدہ پیشکش بھیج دی گئی۔", language)
            }
            await refreshAllData()
            return .success(res)
        } catch {
            providerActionError = error.localizedDescription
            await refreshOpenJobs()
            return .failure(error)
        }
    }

    func providerAdvanceStatus(job: ServiceRequest, to nextStatus: RequestStatus) async -> Result<Void, Error> {
        providerActionLoading = true
        providerActionError = nil
        defer { providerActionLoading = false }
        do {
            try await client.updateJobStatus(jobId: job.id, status: nextStatus)
            await refreshAllData()
            if nextStatus == .onTheWay {
                startStreamingProviderLocationIfNeeded()
            } else if !nextStatus.isInField {
                LocationManager.shared.stopContinuousUpdates()
            }
            return .success(())
        } catch {
            providerActionError = error.localizedDescription
            return .failure(error)
        }
    }

    func providerSubmitDiagnosticQuote(job: ServiceRequest, repairPriceRs: Int) async -> Result<Void, Error> {
        providerActionLoading = true
        providerActionError = nil
        defer { providerActionLoading = false }
        do {
            try await client.submitJobQuote(jobId: job.id, quotedRepairPriceRs: repairPriceRs)
            providerActionNotice = Strings.copy(en: "Diagnostic quote (Rs \(repairPriceRs)) sent for customer approval.", ur: "مرمت کی قیمت منظوری کے لیے بھیج دی گئی۔", language)
            await refreshAllData()
            return .success(())
        } catch {
            providerActionError = error.localizedDescription
            return .failure(error)
        }
    }

    func updateProviderProfile(
        name: String,
        cityArea: String,
        categories: [String],
        yearsExperience: String,
        serviceRadiusKm: Int,
        bio: String,
        shopName: String,
        payoutMethod: String,
        payoutAccountNumber: String
    ) async -> Result<Void, Error> {
        guard var profile = currentUser else {
            return .failure(HomEaseAPIError.sessionExpired("Please sign in first."))
        }
        do {
            try await client.updateProviderRemoteProfile(
                phone: profile.phone,
                name: name,
                cityArea: cityArea,
                categories: categories,
                yearsExperience: yearsExperience,
                serviceRadiusKm: serviceRadiusKm,
                bio: bio,
                shopName: shopName,
                payoutMethod: payoutMethod,
                payoutAccountNumber: payoutAccountNumber
            )
            profile.name = name
            profile.cityArea = cityArea
            profile.categories = categories
            profile.yearsExperience = yearsExperience
            profile.serviceRadiusKm = serviceRadiusKm
            profile.bio = bio
            profile.shopName = shopName
            profile.payoutMethod = payoutMethod
            profile.payoutAccountNumber = payoutAccountNumber
            self.currentUser = profile
            cacheProfile(profile)
            return .success(())
        } catch {
            return .failure(error)
        }
    }

    private func startStreamingProviderLocationIfNeeded() {
        guard activeRole == .provider, let active = providerActiveJob else {
            LocationManager.shared.stopContinuousUpdates()
            return
        }
        let providerId = client.getSession()?.userId ?? active.selectedProviderId ?? ""
        LocationManager.shared.startContinuousUpdates { [weak self] location in
            Task {
                await self?.client.upsertProviderLocation(
                    jobId: active.id,
                    providerId: providerId,
                    lat: location.coordinate.latitude,
                    lng: location.coordinate.longitude,
                    heading: location.course >= 0 ? location.course : nil
                )
            }
        }
    }

    // MARK: - Live Tracking, Chat & Agora Voice Signaling

    func openTracking(for job: ServiceRequest) {
        trackingJob = job
        trackingPollTask?.cancel()
        trackingSub?.disconnect()

        let sub = SupabaseRealtimeSubscription(
            topic: "tracking-\(job.id)",
            table: "provider_locations",
            filter: "job_id=eq.\(job.id)",
            accessTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
        sub.onPostgresChange = { [weak self] ev in
            guard let lat = ev.record["lat"] as? Double, let lng = ev.record["lng"] as? Double else { return }
            let loc = ProviderLocation(
                jobId: job.id,
                providerId: (ev.record["provider_id"] as? String) ?? "",
                lat: lat,
                lng: lng,
                heading: ev.record["heading"] as? Double,
                updatedAt: ev.record["updated_at"] as? String
            )
            Task { @MainActor in
                self?.trackingProviderLocation = loc
            }
        }
        sub.connect()
        trackingSub = sub

        trackingPollTask = Task { [weak self] in
            while !Task.isCancelled {
                if let loc = await self?.client.getProviderLocation(jobId: job.id) {
                    self?.trackingProviderLocation = loc
                }
                if let updated = try? await self?.client.getJobById(job.id) {
                    self?.trackingJob = updated
                    self?.upsertLocalCustomerJob(updated)
                }
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
    }

    func closeTracking() {
        trackingPollTask?.cancel()
        trackingSub?.disconnect()
        trackingSub = nil
        trackingJob = nil
        trackingProviderLocation = nil
    }

    func openChat(for job: ServiceRequest) {
        activeChatJob = job
        chatPollTask?.cancel()
        jobChatSub?.disconnect()

        let sub = SupabaseRealtimeSubscription(
            topic: "job-chat-\(job.id)",
            table: "job_messages",
            filter: "job_id=eq.\(job.id)",
            accessTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
        sub.onBroadcast = { [weak self] event in
            if event.event == "call_signal" {
                if let text = event.payload["message"] as? String {
                    Task { @MainActor in self?.handleIncomingCallSignal(text: text, jobId: job.id) }
                }
            } else if event.event == "chat_message", let msg = HomEaseSupabaseClient.parseMessage(event.payload) {
                Task { @MainActor in self?.appendChatMessageIfNew(msg) }
            }
        }
        sub.onPostgresChange = { [weak self] ev in
            if let msg = HomEaseSupabaseClient.parseMessage(ev.record) {
                Task { @MainActor in
                    if msg.isCallSignal {
                        self?.handleIncomingCallSignal(text: msg.message, jobId: job.id)
                    } else {
                        self?.appendChatMessageIfNew(msg)
                    }
                }
            }
        }
        sub.connect()
        jobChatSub = sub

        chatPollTask = Task { [weak self] in
            while !Task.isCancelled {
                let msgs = await self?.client.getJobMessages(jobId: job.id) ?? []
                self?.chatMessages = msgs.filter { !$0.isCallSignal }
                if let readerId = self?.client.getSession()?.userId {
                    await self?.client.markMessagesAsRead(jobId: job.id, readerId: readerId)
                }
                try? await Task.sleep(nanoseconds: 4_000_000_000)
            }
        }
    }

    func closeChat() {
        chatPollTask?.cancel()
        jobChatSub?.disconnect()
        jobChatSub = nil
        activeChatJob = nil
        chatMessages = []
    }

    func sendChatMessage(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let job = activeChatJob else { return }
        let senderId = client.getSession()?.userId ?? ""
        let senderType = activeRole.wireValue

        Task {
            let sent = await client.sendJobMessage(jobId: job.id, senderId: senderId, senderType: senderType, messageText: trimmed)
            appendChatMessageIfNew(sent)
            jobChatSub?.sendBroadcast(event: "chat_message", payload: [
                "id": sent.id,
                "job_id": sent.jobId,
                "sender_id": sent.senderId,
                "sender_type": sent.senderType,
                "message": sent.message,
                "created_at": sent.createdAt
            ])
        }
    }

    private func appendChatMessageIfNew(_ msg: JobMessage) {
        guard !msg.isCallSignal else { return }
        if !chatMessages.contains(where: { $0.id == msg.id }) {
            chatMessages.append(msg)
        }
    }

    func initiateVoiceCall(for job: ServiceRequest) {
        geminiLiveClient.interruptOrPause("Voice assistant paused while Agora call starts.")
        voiceController.abortInteractionToInterrupted("Voice assistant paused while Agora call starts.")
        let callerId = client.getSession()?.userId ?? ""
        let callerName = currentUser?.name ?? (activeRole == .provider ? "Technician" : "Customer")
        let targetName = activeRole == .provider ? job.customerName : (job.selectedProviderName ?? "Technician")
        let targetRole = activeRole == .provider ? "Customer" : "Service Provider"
        let targetPhone = activeRole == .provider ? job.customerPhone : (job.selectedProviderPhone ?? "")

        let channelName = AgoraVoiceManager.expectedChannelName(jobId: job.id)
        let sessionId = String(UUID().uuidString.prefix(8))
        activeCallSessionId = sessionId

        AgoraVoiceManager.shared.startCall(
            jobId: job.id,
            targetName: targetName,
            targetRole: targetRole,
            targetPhone: targetPhone,
            callerId: callerId,
            isIncoming: false
        )
        isShowingInCallSheet = true

        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let signal = "[[CALL_SIGNAL:START:\(channelName):\(callerName):\(currentPhoneNumber):\(targetPhone):\(sessionId):\(nowMs)]]"
        sendCallSignal(jobId: job.id, signal: signal)
    }

    func acceptIncomingCall(_ info: IncomingCallInfo) {
        geminiLiveClient.interruptOrPause("Voice assistant paused for incoming Agora call.")
        voiceController.abortInteractionToInterrupted("Voice assistant paused for incoming Agora call.")
        incomingCall = nil
        activeCallSessionId = info.callSessionId
        let callerId = client.getSession()?.userId ?? ""
        AgoraVoiceManager.shared.startCall(
            jobId: info.jobId,
            targetName: info.callerName,
            targetRole: info.callerRole,
            targetPhone: info.callerPhone,
            callerId: callerId,
            isIncoming: true
        )
        isShowingInCallSheet = true
        let signal = "[[CALL_SIGNAL:ACCEPT:\(info.channelName):\(currentPhoneNumber):\(info.callSessionId)]]"
        sendCallSignal(jobId: info.jobId, signal: signal)
    }

    func declineIncomingCall(_ info: IncomingCallInfo) {
        incomingCall = nil
        let signal = "[[CALL_SIGNAL:DECLINE:\(info.channelName):\(currentPhoneNumber):\(info.callSessionId)]]"
        sendCallSignal(jobId: info.jobId, signal: signal)
    }

    func endActiveVoiceCall() {
        let currentState = AgoraVoiceManager.shared.callState
        AgoraVoiceManager.shared.endCall()
        if let sid = activeCallSessionId {
            activeCallSessionId = nil
            let jobId: String? = switch currentState {
            case .connecting(let j, _, _, _, _): j
            case .connected(let j, _, _, _, _, _, _, _, _): j
            default: nil
            }
            if let jobId {
                let channel = AgoraVoiceManager.expectedChannelName(jobId: jobId)
                let signal = "[[CALL_SIGNAL:END:\(channel):\(currentPhoneNumber):\(sid)]]"
                sendCallSignal(jobId: jobId, signal: signal)
            }
        }
    }

    private func sendCallSignal(jobId: String, signal: String) {
        let senderId = client.getSession()?.userId ?? ""
        let senderType = activeRole.wireValue
        let payload: [String: Any] = [
            "id": UUID().uuidString.lowercased(),
            "job_id": jobId,
            "sender_id": senderId,
            "sender_type": senderType,
            "message": signal,
            "created_at": HomEaseSupabaseClient.isoTimestamp()
        ]
        globalChatSub?.sendBroadcast(event: "call_signal", payload: payload)
        jobChatSub?.sendBroadcast(event: "call_signal", payload: payload)
        Task {
            _ = await client.sendJobMessage(jobId: jobId, senderId: senderId, senderType: senderType, messageText: signal)
        }
    }

    func handleIncomingCallSignal(text: String, jobId: String) {
        guard text.hasPrefix("[[CALL_SIGNAL:"), text.hasSuffix("]]") else { return }
        let inner = String(text.dropFirst("[[CALL_SIGNAL:".count).dropLast(2))
        let parts = inner.split(separator: ":", omittingEmptySubsequences: false).map(String.init)
        guard parts.count >= 2 else { return }
        let action = parts[0]
        let channel = parts[1]

        switch action {
        case "START":
            guard parts.count >= 7 else { return }
            let callerName = parts[2]
            let callerPhone = parts[3]
            let targetPhone = parts[4]
            let sessionId = parts[5]
            let myDigits = String(currentPhoneNumber.filter(\.isNumber).suffix(10))
            let callerDigits = String(callerPhone.filter(\.isNumber).suffix(10))
            let targetDigits = String(targetPhone.filter(\.isNumber).suffix(10))
            guard !myDigits.isEmpty, callerDigits != myDigits, (targetDigits.isEmpty || targetDigits == myDigits) else { return }
            incomingCall = IncomingCallInfo(
                jobId: jobId,
                channelName: channel,
                callerName: callerName,
                callerRole: activeRole == .provider ? "Customer" : "Service Provider",
                callerPhone: callerPhone,
                callSessionId: sessionId
            )
        case "ACCEPT":
            AgoraVoiceManager.shared.markRemoteAccepted()
        case "DECLINE":
            AgoraVoiceManager.shared.endCall(reason: "Call declined")
        case "END":
            if incomingCall?.channelName == channel {
                incomingCall = nil
            }
            if case .connected = AgoraVoiceManager.shared.callState {
                AgoraVoiceManager.shared.endCall(reason: "Call ended")
            }
        default:
            break
        }
    }

    // MARK: - Background Sync & Realtime Setup

    func startRealtimeAndSyncLoops() {
        syncLoopTask?.cancel()
        globalChatSub?.disconnect()
        openBroadcastSub?.disconnect()
        providerProfileSub?.disconnect()

        if let userId = client.getSession()?.userId, !userId.isEmpty {
            let profileSub = SupabaseRealtimeSubscription(
                topic: "provider-profile-\(userId)",
                table: "service_providers",
                filter: "id=eq.\(userId)",
                accessTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
            )
            profileSub.onPostgresChange = { [weak self] _ in
                Task { @MainActor in
                    await self?.refreshProviderWorkspace()
                }
            }
            profileSub.connect()
            providerProfileSub = profileSub
        }

        let global = SupabaseRealtimeSubscription(
            topic: "homease-global-chat",
            accessTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
        global.onBroadcast = { [weak self] event in
            guard let self else { return }
            if event.event == "call_signal",
               let text = event.payload["message"] as? String,
               let jobId = event.payload["job_id"] as? String {
                Task { @MainActor in self.handleIncomingCallSignal(text: text, jobId: jobId) }
            } else if event.event == "chat_message", let msg = HomEaseSupabaseClient.parseMessage(event.payload) {
                let myId = self.client.getSession()?.userId
                if msg.senderId != myId && self.activeChatJob?.id != msg.jobId {
                    Task { @MainActor in
                        self.inAppBanner = InAppMessageBanner(
                            jobId: msg.jobId,
                            senderName: msg.senderType == "provider" ? "Technician" : "Customer",
                            senderRole: msg.senderType,
                            messageText: msg.message
                        )
                    }
                }
            }
        }
        global.connect()
        globalChatSub = global

        let broadcasts = SupabaseRealtimeSubscription(
            topic: "open-job-broadcasts",
            table: "open_job_broadcasts",
            accessTokenProvider: { [weak self] in self?.client.getSession()?.accessToken }
        )
        broadcasts.onPostgresChange = { [weak self] _ in
            Task { @MainActor in
                await self?.refreshOpenJobs()
            }
        }
        broadcasts.connect()
        openBroadcastSub = broadcasts

        syncLoopTask = Task { [weak self] in
            while !Task.isCancelled {
                await self?.refreshAllData()
                try? await Task.sleep(nanoseconds: 4_000_000_000)
            }
        }
    }

    func stopRealtimeAndSyncLoops() {
        syncLoopTask?.cancel()
        offersPollTask?.cancel()
        trackingPollTask?.cancel()
        chatPollTask?.cancel()
        globalChatSub?.disconnect()
        jobChatSub?.disconnect()
        trackingSub?.disconnect()
        offersSub?.disconnect()
        openBroadcastSub?.disconnect()
        providerProfileSub?.disconnect()
    }

    func refreshAllData() async {
        guard isAuthenticated, let userId = client.getSession()?.userId else { return }
        do {
            let cJobs = try await client.getCustomerJobs(customerId: userId)
            self.customerRequests = cJobs
            self.cacheCustomerJobs(cJobs)
            self.isOfflineBannerVisible = false

            if let liveId = activeLiveRequest?.id, let updatedLive = cJobs.first(where: { $0.id == liveId }) {
                self.activeLiveRequest = updatedLive
            }

            if let pending = bookingIdempotencyStore.peekPendingSubmission(userId: userId),
               let recovered = try? await client.fetchJobByClientRequestId(pending.clientRequestId) {
                bookingIdempotencyStore.clear(userId: userId)
                if activeLiveRequest == nil && recovered.status.isActiveForCustomer {
                    self.activeLiveRequest = recovered
                }
            }

            if activeRole == .provider || currentUser?.status.isApproved == true {
                let pJobs = try await client.getProviderAssignedJobs(providerId: userId)
                self.providerAssignedJobs = pJobs
                self.cacheProviderJobs(pJobs)
                if let offers = try? await client.getProviderSubmittedOffers(providerId: userId) {
                    self.providerSubmittedOffers = offers
                }
                if currentUser?.isOnline == true && currentUser?.status.isApproved == true {
                    await refreshOpenJobs()
                }
            }
        } catch {
            if case HomEaseAPIError.sessionExpired = error {
                // Handled by refresh coordinator
            } else if HomEaseAuthErrorMapper.isGenuineConnectivityError(error) || !ConnectivityMonitor.shared.isConnected {
                self.isOfflineBannerVisible = true
            } else {
                // Server/request error while connectivity is healthy: never display misleading offline banner
                self.isOfflineBannerVisible = false
            }
        }
    }

    private func upsertLocalCustomerJob(_ job: ServiceRequest) {
        if let idx = customerRequests.firstIndex(where: { $0.id == job.id }) {
            customerRequests[idx] = job
        } else {
            customerRequests.insert(job, at: 0)
        }
        cacheCustomerJobs(customerRequests)
    }
}
