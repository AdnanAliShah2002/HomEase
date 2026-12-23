import Foundation
import Network

enum AuthFailureCategory: Equatable {
    case verificationTemporarilyUnavailable
    case rateLimited
    case offline
    case validation
}

struct AuthUserError: LocalizedError, Equatable {
    let category: AuthFailureCategory
    let titleEn: String
    let titleUr: String
    let messageEn: String
    let messageUr: String
    let suggestedCooldownSeconds: Int

    var errorDescription: String? { messageEn }

    func localizedTitle(_ language: AppLanguage) -> String {
        language == .urdu ? titleUr : titleEn
    }

    func localizedMessage(_ language: AppLanguage) -> String {
        language == .urdu ? messageUr : messageEn
    }
}

enum HomEaseAuthErrorMapper {
    static func mapOtpSendFailure(statusCode: Int?, rawMessage: String?, error: Error? = nil) -> AuthUserError {
        if let urlError = error as? URLError, isConnectivityError(urlError) {
            return offlineError()
        }
        let lower = (rawMessage ?? "").lowercased()
        if statusCode == 429 || lower.contains("rate") || lower.contains("too many") || lower.contains("once every") || lower.contains("wait") {
            return AuthUserError(
                category: .rateLimited,
                titleEn: "Too many code requests",
                titleUr: "بہت زیادہ کوششیں",
                messageEn: "For your security, please wait a moment before requesting another WhatsApp verification code.",
                messageUr: "حفاظت کے لیے نیا واٹس ایپ تصدیقی کوڈ مانگنے سے پہلے تھوڑا انتظار کریں۔",
                suggestedCooldownSeconds: 45
            )
        }
        if (statusCode ?? 0) >= 500 || lower.contains("hook") || lower.contains("template") || lower.contains("unavailable") || lower.contains("unexpected_failure") {
            return AuthUserError(
                category: .verificationTemporarilyUnavailable,
                titleEn: "WhatsApp verification unavailable",
                titleUr: "واٹس ایپ تصدیق فی الحال دستیاب نہیں",
                messageEn: "WhatsApp verification codes are temporarily paused right now. Please try again shortly, or continue browsing services as a guest.",
                messageUr: "واٹس ایپ تصدیقی کوڈز اس وقت عارضی طور پر معطل ہیں۔ کچھ دیر بعد دوبارہ کوشش کریں یا مہمان کے طور پر سروسز دیکھیں۔",
                suggestedCooldownSeconds: 12
            )
        }
        return AuthUserError(
            category: .validation,
            titleEn: "Couldn’t send verification code",
            titleUr: "تصدیقی کوڈ نہیں بھیجا جا سکا",
            messageEn: "Please check your Pakistani mobile number (+92 3XX XXXXXXX) and try again.",
            messageUr: "اپنا پاکستانی موبائل نمبر (+92 3XX XXXXXXX) چیک کریں اور دوبارہ کوشش کریں۔",
            suggestedCooldownSeconds: 0
        )
    }

    static func mapOtpVerifyFailure(statusCode: Int?, rawMessage: String?, error: Error? = nil) -> AuthUserError {
        if let urlError = error as? URLError, isConnectivityError(urlError) {
            return offlineError()
        }
        let lower = (rawMessage ?? "").lowercased()
        if statusCode == 429 || lower.contains("rate") || lower.contains("too many") {
            return AuthUserError(
                category: .rateLimited,
                titleEn: "Too many attempts",
                titleUr: "بہت زیادہ کوششیں",
                messageEn: "Please wait a moment before trying another verification code.",
                messageUr: "دوبارہ کوشش کرنے سے پہلے تھوڑا انتظار کریں۔",
                suggestedCooldownSeconds: 30
            )
        }
        if lower.contains("already used") || lower.contains("consumed") || lower.contains("newer code") {
            return AuthUserError(
                category: .validation,
                titleEn: "Code no longer valid",
                titleUr: "کوڈ اب قابلِ استعمال نہیں",
                messageEn: "That verification code was already used or replaced. Tap Resend code to get a new one.",
                messageUr: "یہ تصدیقی کوڈ پہلے ہی استعمال یا تبدیل ہو چکا ہے۔ نیا کوڈ حاصل کرنے کے لیے دوبارہ بھیجیں پر ٹیپ کریں۔",
                suggestedCooldownSeconds: 0
            )
        }
        if lower.contains("expired") {
            return AuthUserError(
                category: .validation,
                titleEn: "Code expired",
                titleUr: "کوڈ کی مدت ختم ہو گئی",
                messageEn: "Your verification code has expired. Tap Resend code to receive a fresh one.",
                messageUr: "تصدیقی کوڈ کی مدت ختم ہو گئی ہے۔ نیا کوڈ حاصل کرنے کے لیے دوبارہ بھیجیں پر ٹیپ کریں۔",
                suggestedCooldownSeconds: 0
            )
        }
        if (statusCode ?? 0) >= 500 || lower.contains("unavailable") || lower.contains("hook") {
            return AuthUserError(
                category: .verificationTemporarilyUnavailable,
                titleEn: "Verification temporarily unavailable",
                titleUr: "تصدیق عارضی طور پر دستیاب نہیں",
                messageEn: "We couldn’t verify the code right now. Please try again shortly.",
                messageUr: "اس وقت کوڈ کی تصدیق نہیں ہو سکی۔ براہ کرم تھوڑی دیر بعد دوبارہ کوشش کریں۔",
                suggestedCooldownSeconds: 10
            )
        }
        return AuthUserError(
            category: .validation,
            titleEn: "Incorrect code",
            titleUr: "غلط کوڈ",
            messageEn: "That 6-digit code didn’t match. Double-check the message on WhatsApp and try again.",
            messageUr: "یہ 6 ہندسوں کا کوڈ درست نہیں ہے۔ واٹس ایپ پیغام چیک کر کے دوبارہ کوشش کریں۔",
            suggestedCooldownSeconds: 0
        )
    }

    static func offlineError() -> AuthUserError {
        AuthUserError(
            category: .offline,
            titleEn: "No internet connection",
            titleUr: "انٹرنیٹ دستیاب نہیں",
            messageEn: "We couldn’t reach HomEase to verify your number. Check your Wi-Fi or mobile data and try again.",
            messageUr: "نمبر کی تصدیق کے لیے انٹرنیٹ سے رابطہ نہیں ہو سکا۔ نیٹ ورک چیک کر کے دوبارہ کوشش کریں۔",
            suggestedCooldownSeconds: 0
        )
    }

    static func isConnectivityError(_ err: URLError) -> Bool {
        switch err.code {
        case .notConnectedToInternet, .networkConnectionLost, .timedOut, .cannotFindHost, .cannotConnectToHost, .dnsLookupFailed, .dataNotAllowed, .internationalRoamingOff:
            return true
        default:
            return false
        }
    }

    static func isGenuineConnectivityError(_ error: Error?) -> Bool {
        guard let error else { return false }
        if error is HomEaseAPIError || error is AuthUserError {
            return false
        }
        if let urlError = error as? URLError {
            return isConnectivityError(urlError)
        }
        let nsErr = error as NSError
        if nsErr.domain == NSURLErrorDomain {
            let codes: Set<Int> = [
                NSURLErrorNotConnectedToInternet,
                NSURLErrorNetworkConnectionLost,
                NSURLErrorTimedOut,
                NSURLErrorCannotFindHost,
                NSURLErrorCannotConnectToHost,
                NSURLErrorDNSLookupFailed,
                NSURLErrorDataNotAllowed,
                NSURLErrorInternationalRoamingOff
            ]
            if codes.contains(nsErr.code) { return true }
        }
        if let underlying = nsErr.userInfo[NSUnderlyingErrorKey] as? Error {
            return isGenuineConnectivityError(underlying)
        }
        return false
    }
}

final class ConnectivityMonitor {
    static let shared = ConnectivityMonitor()

    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(label: "com.fyntryx.homease.network")
    private let lock = NSLock()
    private var _isConnected: Bool = true

    var onStatusChange: ((Bool) -> Void)?

    var isConnected: Bool {
        lock.lock()
        defer { lock.unlock() }
        return _isConnected
    }

    private init() {
        monitor.pathUpdateHandler = { [weak self] path in
            guard let self else { return }
            let satisfied = (path.status == .satisfied)
            self.lock.lock()
            let changed = (self._isConnected != satisfied)
            self._isConnected = satisfied
            self.lock.unlock()
            if changed {
                DispatchQueue.main.async {
                    self.onStatusChange?(satisfied)
                }
            }
        }
        monitor.start(queue: queue)
    }
}

enum HomEaseAPIError: LocalizedError {
    case sessionExpired(String)
    case httpError(Int, String)
    case validation(String)
    case invalidResponse

    var errorDescription: String? {
        switch self {
        case .sessionExpired(let msg): return msg
        case .httpError(_, let msg): return msg
        case .validation(let msg): return msg
        case .invalidResponse: return "Unexpected server response. Please try again."
        }
    }
}

struct OtpVerifyResult: Equatable {
    let isNewUser: Bool
    let userId: String
    let accessToken: String
    let refreshToken: String?
    let phone: String
}

struct AgoraTokenResponse: Equatable {
    let token: String
    let channelName: String
    let uid: Int
    let expiresIn: Int
    let appId: String
}

private actor RefreshCoordinator {
    private var inFlight: Task<Result<SupabaseSession, Error>, Never>?

    func refresh(
        failedAccessToken: String?,
        currentSession: () -> SupabaseSession?,
        performRefresh: @escaping (SupabaseSession) async -> Result<SupabaseSession, Error>
    ) async -> Result<SupabaseSession, Error> {
        if let existing = inFlight {
            return await existing.value
        }

        if let cur = currentSession(),
           let failed = failedAccessToken,
           cur.accessToken != failed,
           HomEaseSupabaseClient.isTokenValid(cur.accessToken) {
            return .success(cur)
        }

        guard let cur = currentSession() else {
            return .failure(HomEaseAPIError.sessionExpired("Your session expired. Please sign in again."))
        }

        let task = Task {
            await performRefresh(cur)
        }
        inFlight = task
        let result = await task.value
        inFlight = nil
        return result
    }
}

final class HomEaseSupabaseClient {
    static let shared = HomEaseSupabaseClient()

    private let refreshCoordinator = RefreshCoordinator()
    private let sessionLock = NSLock()
    private var cachedSession: SupabaseSession?
    private let urlSession: URLSession

    var onSessionExpired: ((String) -> Void)?

    internal init(urlSession: URLSession = .shared, initialSession: SupabaseSession? = nil) {
        self.urlSession = urlSession
        self.cachedSession = initialSession ?? KeychainSessionStore.shared.load()
    }

    // MARK: - Phone Normalization

    static func normalizePhone(_ phone: String) -> String {
        let digits = phone.filter { $0.isNumber }
        guard !digits.isEmpty else { return "" }
        let national: String
        if digits.hasPrefix("920") {
            national = String(digits.dropFirst(3))
        } else if digits.hasPrefix("92") {
            national = String(digits.dropFirst(2))
        } else if digits.hasPrefix("0") {
            national = String(digits.dropFirst(1))
        } else {
            national = digits
        }
        return "+92\(national)"
    }

    static func isValidPakistanOrE164(_ phoneE164: String) -> Bool {
        phoneE164.range(of: #"^\+923\d{9}$"#, options: .regularExpression) != nil ||
        phoneE164.range(of: #"^\+[1-9]\d{7,14}$"#, options: .regularExpression) != nil
    }

    // MARK: - Session & JWT Lifecycle

    func getSession() -> SupabaseSession? {
        sessionLock.lock()
        defer { sessionLock.unlock() }
        if cachedSession == nil {
            cachedSession = KeychainSessionStore.shared.load()
        }
        return cachedSession
    }

    func setSession(_ session: SupabaseSession) {
        sessionLock.lock()
        cachedSession = session
        sessionLock.unlock()
        KeychainSessionStore.shared.save(session)
    }

    func clearSession() {
        sessionLock.lock()
        cachedSession = nil
        pendingOtpChallengeId = nil
        pendingOtpPhone = nil
        sessionLock.unlock()
        clearPendingOtpChallenge()
        KeychainSessionStore.shared.clear()
    }

    private var pendingOtpChallengeId: String?
    private var pendingOtpPhone: String?

    private enum OtpStorageKeys {
        static let deviceId = "homease_otp_device_id"
        static let challengeId = "homease_pending_otp_challenge_id"
        static let challengePhone = "homease_pending_otp_challenge_phone"
    }

    private func getOrCreateOtpDeviceId() -> String {
        if let existing = UserDefaults.standard.string(forKey: OtpStorageKeys.deviceId), !existing.isEmpty {
            return existing
        }
        let created = UUID().uuidString
        UserDefaults.standard.set(created, forKey: OtpStorageKeys.deviceId)
        return created
    }

    private func savePendingOtpChallenge(phoneE164: String, challengeId: String) {
        sessionLock.lock()
        pendingOtpPhone = phoneE164
        pendingOtpChallengeId = challengeId
        sessionLock.unlock()
        UserDefaults.standard.set(phoneE164, forKey: OtpStorageKeys.challengePhone)
        UserDefaults.standard.set(challengeId, forKey: OtpStorageKeys.challengeId)
    }

    private func loadPendingOtpChallengeId(phoneE164: String) -> String? {
        sessionLock.lock()
        let memPhone = pendingOtpPhone
        let memId = pendingOtpChallengeId
        sessionLock.unlock()
        if memPhone == phoneE164, let memId, !memId.isEmpty {
            return memId
        }
        let savedPhone = UserDefaults.standard.string(forKey: OtpStorageKeys.challengePhone)
        let savedId = UserDefaults.standard.string(forKey: OtpStorageKeys.challengeId)
        if savedPhone == phoneE164, let savedId, !savedId.isEmpty {
            return savedId
        }
        return nil
    }

    func clearPendingOtpChallenge() {
        UserDefaults.standard.removeObject(forKey: OtpStorageKeys.challengePhone)
        UserDefaults.standard.removeObject(forKey: OtpStorageKeys.challengeId)
    }

    var isAuthenticated: Bool {
        guard let session = getSession() else { return false }
        return Self.isTokenValid(session.accessToken) || !(session.refreshToken ?? "").isEmpty
    }

    static func isTokenValid(_ token: String?) -> Bool {
        guard let token, !token.isEmpty, token != HomEaseConfig.supabaseAnonKey else { return false }
        let parts = token.split(separator: ".")
        guard parts.count == 3 else { return false }
        var base64 = String(parts[1])
            .replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
        let rem = base64.count % 4
        if rem > 0 { base64 += String(repeating: "=", count: 4 - rem) }
        guard let data = Data(base64Encoded: base64),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let exp = json["exp"] as? TimeInterval else {
            return false
        }
        return Date().timeIntervalSince1970 + 30 < exp
    }

    private func baseHeaders(bearer: String? = nil) -> [String: String] {
        let token = bearer ?? HomEaseConfig.supabaseAnonKey
        return [
            "apikey": HomEaseConfig.supabaseAnonKey,
            "Authorization": "Bearer \(token)",
            "Content-Type": "application/json",
            "Accept": "application/json"
        ]
    }

    func refreshSession(failedAccessToken: String? = nil) async -> Result<SupabaseSession, Error> {
        await refreshCoordinator.refresh(
            failedAccessToken: failedAccessToken,
            currentSession: { [weak self] in self?.getSession() },
            performRefresh: { [weak self] cur in
                guard let self else {
                    return .failure(HomEaseAPIError.sessionExpired("Session unavailable."))
                }
                guard let refresh = cur.refreshToken?.trimmingCharacters(in: .whitespacesAndNewlines),
                      !refresh.isEmpty,
                      let url = URL(string: "\(HomEaseConfig.supabaseURL)/auth/v1/token?grant_type=refresh_token") else {
                    self.clearSession()
                    let msg = "Your session expired. Please sign in again."
                    self.onSessionExpired?(msg)
                    return .failure(HomEaseAPIError.sessionExpired(msg))
                }

                var req = URLRequest(url: url, timeoutInterval: 15)
                req.httpMethod = "POST"
                self.baseHeaders().forEach { req.setValue($1, forHTTPHeaderField: $0) }
                req.httpBody = try? JSONSerialization.data(withJSONObject: ["refresh_token": refresh])

                do {
                    let (data, response) = try await self.urlSession.data(for: req)
                    guard let http = response as? HTTPURLResponse else {
                        return .failure(HomEaseAPIError.invalidResponse)
                    }
                    guard (200...299).contains(http.statusCode),
                          let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                          let newAccess = Self.cleanString(json["access_token"]) else {
                        if http.statusCode == 400 || http.statusCode == 401 || http.statusCode == 403 {
                            self.clearSession()
                            let msg = "Your session expired. Please sign in again."
                            self.onSessionExpired?(msg)
                            return .failure(HomEaseAPIError.sessionExpired(msg))
                        }
                        return .failure(HomEaseAPIError.httpError(http.statusCode, "Session refresh failed (HTTP \(http.statusCode))."))
                    }

                    let newRefresh = Self.cleanString(json["refresh_token"]) ?? refresh
                    let userObj = json["user"] as? [String: Any]
                    let userId = Self.cleanString(userObj?["id"]) ?? cur.userId
                    let updated = SupabaseSession(
                        userId: userId,
                        phone: cur.phone,
                        accessToken: newAccess,
                        role: cur.role,
                        refreshToken: newRefresh
                    )
                    self.setSession(updated)
                    return .success(updated)
                } catch {
                    return .failure(error)
                }
            }
        )
    }

    private func requireAccessToken() async throws -> String {
        guard let session = getSession() else {
            throw HomEaseAPIError.sessionExpired("Please sign in to continue.")
        }
        if Self.isTokenValid(session.accessToken) {
            return session.accessToken
        }
        switch await refreshSession(failedAccessToken: session.accessToken) {
        case .success(let refreshed):
            return refreshed.accessToken
        case .failure(let err):
            throw err
        }
    }

    private func executeAuthenticated(
        method: String,
        urlString: String,
        body: Any? = nil,
        extraHeaders: [String: String] = [:]
    ) async throws -> (Data, HTTPURLResponse) {
        guard let url = URL(string: urlString) else {
            throw HomEaseAPIError.validation("Invalid URL: \(urlString)")
        }
        let token = try await requireAccessToken()
        let (data, http) = try await performRequest(method: method, url: url, token: token, body: body, extraHeaders: extraHeaders)

        if http.statusCode == 401 {
            if case .success(let refreshed) = await refreshSession(failedAccessToken: token) {
                return try await performRequest(method: method, url: url, token: refreshed.accessToken, body: body, extraHeaders: extraHeaders)
            }
        }
        return (data, http)
    }

    private func performRequest(
        method: String,
        url: URL,
        token: String,
        body: Any?,
        extraHeaders: [String: String],
        timeoutInterval: TimeInterval = 20
    ) async throws -> (Data, HTTPURLResponse) {
        var req = URLRequest(url: url, timeoutInterval: timeoutInterval)
        req.httpMethod = method
        baseHeaders(bearer: token).forEach { req.setValue($1, forHTTPHeaderField: $0) }
        extraHeaders.forEach { req.setValue($1, forHTTPHeaderField: $0) }
        if let rawData = body as? Data {
            req.httpBody = rawData
        } else if let body {
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        let (data, response) = try await urlSession.data(for: req)
        guard let http = response as? HTTPURLResponse else {
            throw HomEaseAPIError.invalidResponse
        }
        return (data, http)
    }

    // MARK: - WhatsApp-First Auth (OTP.com + Supabase Session Bridge)

    func sendWhatsAppOtp(phone: String, locale: String = "en") async -> Result<Bool, Error> {
        let e164 = Self.normalizePhone(phone)
        guard Self.isValidPakistanOrE164(e164) else {
            return .failure(HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: 422, rawMessage: "invalid phone"))
        }
        guard let url = URL(string: "\(HomEaseConfig.supabaseURL)/functions/v1/send-otp") else {
            return .failure(HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: 500, rawMessage: "unavailable"))
        }
        do {
            let body: [String: Any] = [
                "phone": e164,
                "locale": (locale == "ur" ? "ur" : "en"),
                "device_id": getOrCreateOtpDeviceId()
            ]
            let (data, http) = try await performRequest(
                method: "POST",
                url: url,
                token: HomEaseConfig.supabaseAnonKey,
                body: body,
                extraHeaders: [:],
                timeoutInterval: 15
            )
            if (200...299).contains(http.statusCode),
               let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               json["success"] as? Bool == true,
               let challengeId = Self.cleanString(json["challengeId"]) {
                savePendingOtpChallenge(phoneE164: e164, challengeId: challengeId)
                return .success(true)
            }
            let raw = Self.parseErrorMessage(data: data, fallback: "")
            return .failure(HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: http.statusCode, rawMessage: raw))
        } catch {
            return .failure(HomEaseAuthErrorMapper.mapOtpSendFailure(statusCode: nil, rawMessage: nil, error: error))
        }
    }

    func verifyWhatsAppOtp(phone: String, code: String) async -> Result<OtpVerifyResult, Error> {
        let e164 = Self.normalizePhone(phone)
        let cleanCode = code.filter { $0.isNumber }
        guard cleanCode.count == 6 else {
            return .failure(AuthUserError(
                category: .validation,
                titleEn: "Enter full code",
                titleUr: "مکمل کوڈ درج کریں",
                messageEn: "Please enter all 6 digits from your WhatsApp message.",
                messageUr: "براہ کرم اپنے واٹس ایپ پیغام کے تمام 6 ہندسے درج کریں۔",
                suggestedCooldownSeconds: 0
            ))
        }
        guard let challengeId = loadPendingOtpChallengeId(phoneE164: e164) else {
            return .failure(HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: 400, rawMessage: "expired"))
        }
        guard let url = URL(string: "\(HomEaseConfig.supabaseURL)/functions/v1/verify-otp") else {
            return .failure(HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: 500, rawMessage: "unavailable"))
        }
        do {
            let body: [String: Any] = [
                "challengeId": challengeId,
                "phone": e164,
                "code": cleanCode
            ]
            let (data, http) = try await performRequest(
                method: "POST",
                url: url,
                token: HomEaseConfig.supabaseAnonKey,
                body: body,
                extraHeaders: [:],
                timeoutInterval: 15
            )
            guard (200...299).contains(http.statusCode) else {
                let raw = Self.parseErrorMessage(data: data, fallback: "")
                return .failure(HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: http.statusCode, rawMessage: raw))
            }

            guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  json["success"] as? Bool == true,
                  let accessToken = Self.cleanString(json["accessToken"]),
                  let refreshToken = Self.cleanString(json["refreshToken"]),
                  let userId = Self.cleanString(json["userId"]) else {
                return .failure(HomEaseAPIError.validation("Authentication succeeded but session was incomplete."))
            }

            clearPendingOtpChallenge()
            let verifiedPhone = Self.cleanString(json["phone"]) ?? e164
            let existingRole = getSession()?.role ?? "customer"
            setSession(SupabaseSession(userId: userId, phone: verifiedPhone, accessToken: accessToken, role: existingRole, refreshToken: refreshToken))

            let existingUser = try? await getUserByPhone(verifiedPhone)
            let providerByPhone = try? await getProviderByPhone(verifiedPhone)
            let existingProvider: [String: Any]?
            if let providerByPhone {
                existingProvider = providerByPhone
            } else {
                existingProvider = try? await getProviderOwnProfile(providerId: userId)
            }
            let backendIsNew = json["isNewUser"] as? Bool ?? true
            let isNewUser = backendIsNew && existingUser == nil && existingProvider == nil

            return .success(OtpVerifyResult(
                isNewUser: isNewUser,
                userId: userId,
                accessToken: accessToken,
                refreshToken: refreshToken,
                phone: verifiedPhone
            ))
        } catch {
            return .failure(HomEaseAuthErrorMapper.mapOtpVerifyFailure(statusCode: nil, rawMessage: nil, error: error))
        }
    }

    // MARK: - Users & Providers

    func getUserByPhone(_ phone: String) async throws -> [String: Any]? {
        let encoded = Self.encodeQuery(phone)
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/users?phone=eq.\(encoded)&select=*&limit=1"
        )
        guard (200...299).contains(http.statusCode) else { return nil }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.first
    }

    func getProviderOwnProfile(providerId: String) async throws -> [String: Any]? {
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/service_providers?id=eq.\(providerId)&select=*&limit=1"
        )
        guard (200...299).contains(http.statusCode) else { return nil }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.first
    }

    func getProviderByPhone(_ phone: String) async throws -> [String: Any]? {
        let encoded = Self.encodeQuery(phone)
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/service_providers?phone=eq.\(encoded)&select=*&limit=1"
        )
        guard (200...299).contains(http.statusCode) else { return nil }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.first
    }

    func upsertUser(_ user: UserProfile) async throws {
        guard let userId = getSession()?.userId, UUID(uuidString: userId) != nil else {
            throw HomEaseAPIError.sessionExpired("Please sign in to save your profile.")
        }
        let formattedPhone = Self.normalizePhone(user.phone)
        let payload: [String: Any] = [
            "id": userId,
            "phone": formattedPhone,
            "full_name": user.name,
            "city": user.cityArea,
            "role": user.role.wireValue,
            "notification_preference": user.notificationPreference
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/users",
            body: payload,
            extraHeaders: ["Prefer": "resolution=merge-duplicates"]
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to save profile (HTTP \(http.statusCode))."))
        }
    }

    func uploadDocument(imageData: Data?, folder: String, phone: String) async throws -> String {
        guard let imageData, !imageData.isEmpty else {
            throw HomEaseAPIError.validation("Missing document image for \(folder).")
        }
        guard let userId = getSession()?.userId, UUID(uuidString: userId) != nil else {
            throw HomEaseAPIError.sessionExpired("Please sign in before uploading documents.")
        }
        let sanitized = phone.replacingOccurrences(of: "+", with: "").replacingOccurrences(of: " ", with: "")
        let fileName = "\(userId)/\(folder)/\(sanitized)_\(Int(Date().timeIntervalSince1970))_\(UUID().uuidString.prefix(6)).jpg"
        let uploadURL = "\(HomEaseConfig.supabaseURL)/storage/v1/object/\(HomEaseConfig.providerDocumentsBucket)/\(fileName)"
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: uploadURL,
            body: imageData,
            extraHeaders: ["Content-Type": "image/jpeg"]
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(
                http.statusCode,
                Self.parseErrorMessage(data: data, fallback: "Document upload failed for \(folder) (HTTP \(http.statusCode)).")
            )
        }
        return "\(HomEaseConfig.supabaseURL)/storage/v1/object/authenticated/\(HomEaseConfig.providerDocumentsBucket)/\(fileName)"
    }

    func submitProviderRegistration(
        provider: UserProfile,
        profilePhotoData: Data? = nil,
        cnicFrontData: Data? = nil,
        cnicBackData: Data? = nil,
        businessPhotoData: Data? = nil
    ) async throws {
        guard let userId = getSession()?.userId, UUID(uuidString: userId) != nil else {
            throw HomEaseAPIError.sessionExpired("Please sign in before submitting provider registration.")
        }
        guard ProviderValidationRules.isValidCNIC(provider.cnicNumber) else {
            throw HomEaseAPIError.validation("Enter a valid 13-digit CNIC (XXXXX-XXXXXXX-X).")
        }
        guard ProviderValidationRules.isValidPayoutAccount(method: provider.payoutMethod, account: provider.payoutAccountNumber) else {
            throw HomEaseAPIError.validation("Enter a valid \(provider.payoutMethod) account number.")
        }

        let formattedPhone = Self.normalizePhone(provider.phone)
        let profileURL: String
        if let profilePhotoData {
            profileURL = try await uploadDocument(imageData: profilePhotoData, folder: "avatars", phone: formattedPhone)
        } else if let existing = Self.cleanString(provider.profilePhotoURL), !existing.isEmpty {
            profileURL = existing
        } else {
            throw HomEaseAPIError.validation("Profile photo is required.")
        }

        let cnicFrontURL: String
        if let cnicFrontData {
            cnicFrontURL = try await uploadDocument(imageData: cnicFrontData, folder: "cnic_front", phone: formattedPhone)
        } else if let existing = Self.cleanString(provider.cnicFrontURL), !existing.isEmpty {
            cnicFrontURL = existing
        } else {
            throw HomEaseAPIError.validation("CNIC front photo is required.")
        }

        let cnicBackURL: String
        if let cnicBackData {
            cnicBackURL = try await uploadDocument(imageData: cnicBackData, folder: "cnic_back", phone: formattedPhone)
        } else if let existing = Self.cleanString(provider.cnicBackURL), !existing.isEmpty {
            cnicBackURL = existing
        } else {
            throw HomEaseAPIError.validation("CNIC back photo is required.")
        }

        let businessURL: String
        if let businessPhotoData {
            businessURL = try await uploadDocument(imageData: businessPhotoData, folder: "business", phone: formattedPhone)
        } else {
            businessURL = Self.cleanString(provider.businessPhotoURL) ?? ""
        }

        let clampedRadius = min(max(provider.serviceRadiusKm, 2), 40)
        var payload: [String: Any] = [
            "id": userId,
            "phone": formattedPhone,
            "full_name": provider.name,
            "profile_photo_url": profileURL,
            "cnic_number": provider.cnicNumber,
            "cnic_front_url": cnicFrontURL,
            "cnic_back_url": cnicBackURL,
            "date_of_birth": provider.dateOfBirth,
            "home_address": provider.homeAddress,
            "city_area": provider.cityArea,
            "service_categories": provider.categories,
            "years_of_experience": provider.yearsExperience,
            "service_area": provider.cityArea,
            "service_radius_km": clampedRadius,
            "business_name": provider.shopName,
            "business_photo_url": businessURL,
            "bio": provider.bio,
            "reference_name": provider.referenceName,
            "reference_phone": provider.referencePhone,
            "payout_method": provider.payoutMethod,
            "payout_account_number": provider.payoutAccountNumber,
            "status": "pending",
            "is_online": false,
            "consent_agreed": provider.consentAgreed
        ]
        if let lat = provider.lat, !lat.isNaN { payload["last_lat"] = lat }
        if let lng = provider.lng, !lng.isNaN { payload["last_lng"] = lng }

        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/service_providers",
            body: payload,
            extraHeaders: ["Prefer": "resolution=merge-duplicates"]
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Provider registration failed (HTTP \(http.statusCode))."))
        }

        // Best-effort users table sync
        try? await upsertUser(UserProfile(id: userId, phone: formattedPhone, role: .provider, name: provider.name, cityArea: provider.cityArea))
    }

    func resubmitProviderApplication(
        provider: UserProfile,
        profilePhotoData: Data? = nil,
        cnicFrontData: Data? = nil,
        cnicBackData: Data? = nil,
        businessPhotoData: Data? = nil
    ) async throws {
        guard getSession()?.userId != nil else {
            throw HomEaseAPIError.sessionExpired("Please sign in before resubmitting your application.")
        }
        guard ProviderValidationRules.isValidCNIC(provider.cnicNumber) else {
            throw HomEaseAPIError.validation("Enter a valid 13-digit CNIC (XXXXX-XXXXXXX-X).")
        }
        guard ProviderValidationRules.isValidPayoutAccount(method: provider.payoutMethod, account: provider.payoutAccountNumber) else {
            throw HomEaseAPIError.validation("Enter a valid \(provider.payoutMethod) account number.")
        }

        let formattedPhone = Self.normalizePhone(provider.phone)
        let profileURL: String
        if let profilePhotoData {
            profileURL = try await uploadDocument(imageData: profilePhotoData, folder: "avatars", phone: formattedPhone)
        } else if let existing = Self.cleanString(provider.profilePhotoURL), !existing.isEmpty {
            profileURL = existing
        } else {
            throw HomEaseAPIError.validation("Profile photo is required.")
        }

        let cnicFrontURL: String
        if let cnicFrontData {
            cnicFrontURL = try await uploadDocument(imageData: cnicFrontData, folder: "cnic_front", phone: formattedPhone)
        } else if let existing = Self.cleanString(provider.cnicFrontURL), !existing.isEmpty {
            cnicFrontURL = existing
        } else {
            throw HomEaseAPIError.validation("CNIC front photo is required.")
        }

        let cnicBackURL: String
        if let cnicBackData {
            cnicBackURL = try await uploadDocument(imageData: cnicBackData, folder: "cnic_back", phone: formattedPhone)
        } else if let existing = Self.cleanString(provider.cnicBackURL), !existing.isEmpty {
            cnicBackURL = existing
        } else {
            throw HomEaseAPIError.validation("CNIC back photo is required.")
        }

        let businessURL: String
        if let businessPhotoData {
            businessURL = try await uploadDocument(imageData: businessPhotoData, folder: "business", phone: formattedPhone)
        } else {
            businessURL = Self.cleanString(provider.businessPhotoURL) ?? ""
        }

        let clampedRadius = min(max(provider.serviceRadiusKm, 2), 40)
        let payload: [String: Any] = [
            "p_full_name": provider.name,
            "p_profile_photo_url": profileURL,
            "p_cnic_number": provider.cnicNumber,
            "p_cnic_front_url": cnicFrontURL,
            "p_cnic_back_url": cnicBackURL,
            "p_date_of_birth": provider.dateOfBirth,
            "p_home_address": provider.homeAddress,
            "p_city_area": provider.cityArea,
            "p_service_categories": provider.categories,
            "p_years_of_experience": provider.yearsExperience,
            "p_service_radius_km": clampedRadius,
            "p_business_name": provider.shopName,
            "p_business_photo_url": businessURL,
            "p_bio": provider.bio,
            "p_reference_name": provider.referenceName,
            "p_reference_phone": provider.referencePhone,
            "p_payout_method": provider.payoutMethod,
            "p_payout_account_number": provider.payoutAccountNumber,
            "p_consent_agreed": provider.consentAgreed
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/resubmit_provider_application",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              Self.cleanString(json["id"]) != nil else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to resubmit provider application."))
        }
    }

    func updateProviderRemoteProfile(
        phone: String,
        name: String,
        cityArea: String,
        categories: [String],
        yearsExperience: String,
        serviceRadiusKm: Int,
        bio: String,
        shopName: String,
        payoutMethod: String,
        payoutAccountNumber: String
    ) async throws {
        guard ProviderValidationRules.isValidPayoutAccount(method: payoutMethod, account: payoutAccountNumber) else {
            throw HomEaseAPIError.validation("Enter a valid \(payoutMethod) account number.")
        }
        let clampedRadius = min(max(serviceRadiusKm, 2), 40)
        let formattedPhone = Self.normalizePhone(phone)
        let filter: String
        if let userId = getSession()?.userId, UUID(uuidString: userId) != nil {
            filter = "id=eq.\(userId)"
        } else {
            filter = "phone=eq.\(Self.encodeQuery(formattedPhone))"
        }
        let payload: [String: Any] = [
            "full_name": name,
            "city_area": cityArea,
            "service_area": cityArea,
            "service_categories": categories,
            "years_of_experience": yearsExperience,
            "service_radius_km": clampedRadius,
            "bio": bio,
            "business_name": shopName,
            "payout_method": payoutMethod,
            "payout_account_number": payoutAccountNumber,
            "updated_at": Self.isoTimestamp()
        ]
        let (data, http) = try await executeAuthenticated(
            method: "PATCH",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/service_providers?\(filter)",
            body: payload,
            extraHeaders: ["Prefer": "return=representation"]
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              !arr.isEmpty else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to update provider profile."))
        }
    }

    func updateProviderPresence(
        isOnline: Bool,
        lat: Double? = nil,
        lng: Double? = nil,
        availabilityWindow: String? = nil
    ) async throws -> Bool {
        var payload: [String: Any] = ["p_is_online": isOnline]
        payload["p_lat"] = lat ?? NSNull()
        payload["p_lng"] = lng ?? NSNull()
        payload["p_availability_window"] = availabilityWindow ?? NSNull()

        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/update_provider_presence",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to update availability."))
        }
        return String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true"
    }

    // MARK: - Jobs & Dispatch RPCs

    func getCustomerJobs(customerId: String) async throws -> [ServiceRequest] {
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs?customer_id=eq.\(customerId)&select=*&order=created_at.desc"
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, "Failed to load customer bookings (HTTP \(http.statusCode)).")
        }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        var jobs = arr.compactMap(Self.parseJob)

        if let (rData, rHttp) = try? await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_ratings?customer_id=eq.\(customerId)&select=job_id,rating,comment"
        ), (200...299).contains(rHttp.statusCode),
           let ratingsArr = try? JSONSerialization.jsonObject(with: rData) as? [[String: Any]] {
            var ratingMap: [String: (Int, String?)] = [:]
            for item in ratingsArr {
                if let jid = Self.cleanString(item["job_id"]) {
                    let stars = item["rating"] as? Int ?? Int((item["rating"] as? Double) ?? 0)
                    if stars > 0 {
                        ratingMap[jid] = (stars, Self.cleanString(item["comment"]))
                    }
                }
            }
            for idx in jobs.indices {
                if let entry = ratingMap[jobs[idx].id] {
                    jobs[idx].ratingGiven = entry.0
                    jobs[idx].ratingComment = entry.1
                }
            }
        }
        return jobs
    }

    func getProviderAssignedJobs(providerId: String) async throws -> [ServiceRequest] {
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs?provider_id=eq.\(providerId)&select=*&order=created_at.desc"
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, "Failed to load provider jobs (HTTP \(http.statusCode)).")
        }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap(Self.parseJob)
    }

    func getOpenJobs(category: String? = nil) async throws -> [ServiceRequest] {
        var payload: [String: Any] = [:]
        if let cat = category, !cat.isEmpty, cat != "All" {
            payload["p_category"] = cat
        } else {
            payload["p_category"] = NSNull()
        }
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/get_eligible_jobs_for_provider",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to load eligible open jobs."))
        }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap(Self.parseJob)
    }

    func getJobById(_ jobId: String) async throws -> ServiceRequest? {
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs?id=eq.\(jobId)&select=*&limit=1"
        )
        guard (200...299).contains(http.statusCode) else { return nil }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.first.flatMap(Self.parseJob)
    }

    func fetchJobByClientRequestId(_ clientRequestId: String) async throws -> ServiceRequest? {
        guard UUID(uuidString: clientRequestId) != nil else { return nil }
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs?client_request_id=eq.\(clientRequestId)&select=*&limit=1"
        )
        guard (200...299).contains(http.statusCode) else { return nil }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.first.flatMap(Self.parseJob)
    }

    func createJob(
        customerPhone: String,
        customerName: String,
        category: String,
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
        preferredSchedule: String?,
        assetName: String?,
        dispatchMode: DispatchMode,
        requestedDateIso: String?,
        preferredTimeWindow: String?,
        scheduleFlexibility: String?,
        isSafetySensitive: Bool,
        relatedPriorJobId: String?,
        priorServiceContext: String?
    ) async throws -> String {
        guard let customerId = getSession()?.userId else {
            throw HomEaseAPIError.sessionExpired("Please sign in to submit a request.")
        }

        var payload: [String: Any] = [
            "customer_id": customerId,
            "customer_phone": Self.normalizePhone(customerPhone),
            "customer_name": customerName,
            "category": category,
            "category_id": categoryId,
            "service_title": serviceTitle,
            "description": description,
            "city_area": cityArea,
            "full_address": fullAddress,
            "budget_rs": budgetRs,
            "status": "searching",
            "booking_type": bookingType.rawValue,
            "dispatch_mode": dispatchMode.rawValue,
            "urgency": urgency.lowercased(),
            "is_safety_sensitive": isSafetySensitive,
            "client_request_id": UUID().uuidString.lowercased()
        ]
        if let preferredSchedule, !preferredSchedule.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            payload["preferred_schedule"] = preferredSchedule.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        if let requestedDateIso, !requestedDateIso.isEmpty {
            payload["requested_date"] = requestedDateIso
        }
        if let preferredTimeWindow, !preferredTimeWindow.isEmpty {
            payload["preferred_time_window"] = preferredTimeWindow.lowercased()
        }
        if let scheduleFlexibility, !scheduleFlexibility.isEmpty {
            payload["schedule_flexibility"] = scheduleFlexibility.lowercased()
        }
        if let assetName, !assetName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            payload["asset_name"] = String(assetName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        }
        if let relatedPriorJobId, UUID(uuidString: relatedPriorJobId) != nil {
            payload["related_prior_job_id"] = relatedPriorJobId
        }
        if let priorServiceContext, !priorServiceContext.isEmpty {
            payload["prior_service_context"] = String(priorServiceContext.prefix(240))
        }
        if diagnosticFeeRs > 0 {
            payload["diagnostic_fee_rs"] = diagnosticFeeRs
        }
        if let lat, !lat.isNaN { payload["lat"] = lat }
        if let lng, !lng.isNaN { payload["lng"] = lng }

        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs",
            body: payload,
            extraHeaders: ["Prefer": "return=representation"]
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              let createdId = Self.cleanString(arr.first?["id"]) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to create service request."))
        }
        return createdId
    }

    func createJobWithSmartBooking(
        customerPhone: String,
        customerName: String,
        category: String,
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
        preferredSchedule: String?,
        assetName: String?,
        dispatchMode: DispatchMode,
        requestedDateIso: String?,
        preferredTimeWindow: String?,
        scheduleFlexibility: String?,
        isSafetySensitive: Bool,
        relatedPriorJobId: String?,
        priorServiceContext: String?,
        smartPolicy: SmartBookingPolicyConfig? = nil,
        clientRequestId: String = UUID().uuidString.lowercased()
    ) async throws -> (jobId: String, policy: SmartBookingPolicySnapshot?, immediateExecution: Bool) {
        guard getSession()?.userId != nil else {
            throw HomEaseAPIError.sessionExpired("Please sign in to submit a request.")
        }
        let enableSb = smartPolicy?.enabled == true
        var payload: [String: Any] = [
            "p_customer_phone": Self.normalizePhone(customerPhone),
            "p_customer_name": customerName,
            "p_category": category,
            "p_category_id": categoryId,
            "p_service_title": serviceTitle,
            "p_description": description,
            "p_city_area": cityArea,
            "p_full_address": fullAddress,
            "p_budget_rs": budgetRs,
            "p_lat": (lat != nil && !(lat!.isNaN)) ? lat! : NSNull(),
            "p_lng": (lng != nil && !(lng!.isNaN)) ? lng! : NSNull(),
            "p_booking_type": bookingType.rawValue,
            "p_diagnostic_fee_rs": max(diagnosticFeeRs, 0),
            "p_client_request_id": clientRequestId,
            "p_urgency": urgency.lowercased(),
            "p_preferred_schedule": (preferredSchedule?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false) ? preferredSchedule!.trimmingCharacters(in: .whitespacesAndNewlines) : NSNull(),
            "p_asset_name": (assetName?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false) ? String(assetName!.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80)) : NSNull(),
            "p_dispatch_mode": dispatchMode.rawValue,
            "p_requested_date": (requestedDateIso?.isEmpty == false) ? requestedDateIso! : NSNull(),
            "p_preferred_time_window": (preferredTimeWindow?.isEmpty == false) ? preferredTimeWindow!.lowercased() : NSNull(),
            "p_schedule_flexibility": (scheduleFlexibility?.isEmpty == false) ? scheduleFlexibility!.lowercased() : "same_day",
            "p_is_safety_sensitive": isSafetySensitive,
            "p_related_prior_job_id": (relatedPriorJobId != nil && UUID(uuidString: relatedPriorJobId!) != nil) ? relatedPriorJobId! : NSNull(),
            "p_prior_service_context": (priorServiceContext?.isEmpty == false) ? String(priorServiceContext!.prefix(240)) : NSNull(),
            "p_enable_smart_booking": enableSb,
            "p_sb_max_price_rs": enableSb ? smartPolicy!.maxPriceRs : NSNull(),
            "p_sb_min_rating": (enableSb && smartPolicy!.minRating != nil) ? smartPolicy!.minRating! : NSNull(),
            "p_sb_strategy": smartPolicy?.strategy ?? "best_overall",
            "p_sb_require_same_schedule": true,
            "p_sb_preferred_prior_provider_id": smartPolicy?.preferredPriorProviderId ?? NSNull(),
            "p_sb_require_prior_provider": smartPolicy?.requirePriorProvider ?? false,
            "p_sb_max_wait_minutes": min(max(smartPolicy?.maxWaitMinutes ?? 30, 5), 240),
            "p_sb_conversation_id": NSNull(),
            "p_sb_created_by": "manual_ui",
            "p_sb_auto_negotiate": smartPolicy?.autoNegotiate ?? false
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/create_job_with_smart_booking_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let createdId = Self.cleanString(json["job_id"]) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to create service request."))
        }
        let sbObj = json["smart_booking"] as? [String: Any]
        let policy = (sbObj?["policy"] as? [String: Any]).flatMap { Self.parseSmartPolicy($0, defaultJobId: createdId) }
        let executed = (sbObj?["execution"] as? [String: Any])?["executed"] as? Bool ?? false
        return (createdId, policy, executed)
    }

    // MARK: - Offers (Authoritative RPCs)

    func submitJobOffer(
        jobId: String,
        priceRs: Int,
        offerNote: String?,
        proposedAvailability: String?,
        expectedOfferId: String? = nil,
        expectedVersion: Int? = nil
    ) async throws -> String {
        let payload: [String: Any] = [
            "p_job_id": jobId,
            "p_offer_price_rs": priceRs,
            "p_offer_note": (offerNote?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false) ? offerNote! : NSNull(),
            "p_proposed_availability": (proposedAvailability?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false) ? proposedAvailability! : NSNull(),
            "p_expected_offer_id": (expectedOfferId != nil && UUID(uuidString: expectedOfferId!) != nil) ? expectedOfferId! : NSNull(),
            "p_expected_version": (expectedVersion ?? 0) > 0 ? expectedVersion! : NSNull()
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/submit_job_offer_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to submit offer."))
        }
        let raw = String(data: data, encoding: .utf8)?.trimmingCharacters(in: CharacterSet(charactersIn: "\" \n\r")) ?? ""
        return UUID(uuidString: raw) != nil ? raw : UUID().uuidString.lowercased()
    }

    func withdrawJobOffer(offerId: String, expectedVersion: Int? = nil) async throws -> Bool {
        let payload: [String: Any] = [
            "p_offer_id": offerId,
            "p_expected_version": (expectedVersion ?? 0) > 0 ? expectedVersion! : NSNull()
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/withdraw_job_offer_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to withdraw offer."))
        }
        return String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true"
    }

    func rejectJobOffer(offerId: String) async throws -> Bool {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/reject_job_offer_atomic",
            body: ["p_offer_id": offerId]
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to decline offer."))
        }
        return String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true"
    }

    func getOffersForJob(_ jobId: String) async throws -> [JobOffer] {
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_offers?job_id=eq.\(jobId)&select=*&order=created_at.desc"
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, "Failed to load offers.")
        }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap(Self.parseOffer)
    }

    func getProviderSubmittedOffers(providerId: String) async throws -> [JobOffer] {
        guard UUID(uuidString: providerId) != nil else { return [] }
        let (data, http) = try await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_offers?provider_id=eq.\(providerId)&select=*&order=created_at.desc"
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, "Failed to load submitted offers.")
        }
        let arr = (try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]) ?? []
        return arr.compactMap(Self.parseOffer)
    }

    func fetchServiceCategories() async throws -> [ServiceCategoryItem] {
        guard let url = URL(string: "\(HomEaseConfig.supabaseURL)/rest/v1/service_categories?is_active=eq.true&select=*&order=display_order.asc") else {
            return ServiceCatalog.defaultCategories
        }
        let (data, http) = try await performRequest(
            method: "GET",
            url: url,
            token: HomEaseConfig.supabaseAnonKey,
            body: nil,
            extraHeaders: [:],
            timeoutInterval: 8.0
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return ServiceCatalog.defaultCategories
        }
        let mapped: [ServiceCategoryItem] = arr.compactMap { row in
            guard let id = Self.cleanString(row["slug"]) ?? Self.cleanString(row["id"]) else { return nil }
            let template = ServiceCatalog.findCategory(id)
            return ServiceCategoryItem(
                id: id,
                nameKey: template?.nameKey ?? id,
                descKey: template?.descKey ?? id,
                popularServices: template?.popularServices ?? [],
                priceMin: row["price_min_rs"] as? Int ?? row["price_range_min"] as? Int ?? template?.priceMin ?? 300,
                priceMax: row["price_max_rs"] as? Int ?? row["price_range_max"] as? Int ?? template?.priceMax ?? 2000,
                priceBasis: Self.cleanString(row["reference_price_text"]) ?? template?.priceBasis ?? "per visit",
                isEstimateOnly: row["is_estimate_only"] as? Bool ?? template?.isEstimateOnly ?? true,
                isActive: row["is_active"] as? Bool ?? true,
                defaultBookingType: BookingType(wireValue: Self.cleanString(row["default_booking_type"])),
                defaultDiagnosticFeeRs: row["default_diagnostic_fee_rs"] as? Int ?? template?.defaultDiagnosticFeeRs ?? 300,
                displayTitle: Self.cleanString(row["display_name_en"]) ?? Self.cleanString(row["name"]),
                displayDescription: Self.cleanString(row["reference_price_text"])
            )
        }
        return mapped.isEmpty ? ServiceCatalog.defaultCategories : mapped
    }

    func dispatchNotificationEvent(jobId: String, event: String, targetUserId: String? = nil) async -> NotificationDispatchResult? {
        var payload: [String: Any] = [
            "type": "INSERT",
            "table": "jobs",
            "record": ["id": jobId],
            "job_id": jobId,
            "event": event
        ]
        if let targetUserId, !targetUserId.isEmpty {
            payload["targetUserId"] = targetUserId
        }
        guard let (data, http) = try? await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/functions/v1/notify-job-event",
            body: payload
        ), (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }
        return NotificationDispatchResult(
            eligibleProviders: json["eligible_providers"] as? Int ?? (json["eligibleProviders"] as? Int ?? 0),
            dispatchedCount: json["dispatched_count"] as? Int ?? (json["dispatched"] as? Int ?? 0),
            deduplicated: json["deduplicated"] as? Bool ?? false
        )
    }

    func acceptJobOffer(
        jobId: String,
        offer: JobOffer
    ) async throws {
        var payload: [String: Any] = [
            "p_job_id": jobId,
            "p_offer_id": offer.id,
            "p_provider_phone": offer.providerPhone,
            "p_provider_name": offer.providerName,
            "p_agreed_price_rs": offer.effectivePriceRs,
            "p_expected_version": offer.version
        ]
        if let pid = offer.providerId, UUID(uuidString: pid) != nil {
            payload["p_provider_id"] = pid
        } else {
            payload["p_provider_id"] = NSNull()
        }

        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/accept_job_offer_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to accept offer."))
        }
        let ok = String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true"
        if !ok {
            throw HomEaseAPIError.validation("Offer changed or job was already claimed. Refreshing latest offers.")
        }
    }

    func acceptJobDirectly(jobId: String) async throws {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/accept_job_direct_atomic",
            body: ["p_job_id": jobId]
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to accept job."))
        }
        let ok = String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true"
        if !ok {
            throw HomEaseAPIError.validation("Job is no longer open or was already claimed.")
        }
    }

    // MARK: - Job Lifecycle, Quotes, Asset Memory, Ratings & Disputes

    func updateJobStatus(jobId: String, status: RequestStatus) async throws {
        var payload: [String: Any] = [
            "status": status.wireValue,
            "status_updated_at": Self.isoTimestamp()
        ]
        if status == .completed {
            payload["completed_at"] = Self.isoTimestamp()
        }
        let (data, http) = try await executeAuthenticated(
            method: "PATCH",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs?id=eq.\(jobId)",
            body: payload,
            extraHeaders: ["Prefer": "return=representation"]
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              !arr.isEmpty else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to update job status."))
        }
    }

    func cancelJob(jobId: String, cancelledBy: String, reason: String) async throws {
        let now = Self.isoTimestamp()
        let payload: [String: Any] = [
            "status": "cancelled",
            "status_updated_at": now,
            "cancelled_by": cancelledBy,
            "cancellation_reason": reason,
            "cancelled_at": now
        ]
        let (data, http) = try await executeAuthenticated(
            method: "PATCH",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/jobs?id=eq.\(jobId)",
            body: payload,
            extraHeaders: ["Prefer": "return=representation"]
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              !arr.isEmpty else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to cancel job."))
        }
    }

    func submitJobQuote(jobId: String, quotedRepairPriceRs: Int) async throws {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/submit_job_quote_atomic",
            body: ["p_job_id": jobId, "p_quoted_repair_price_rs": quotedRepairPriceRs]
        )
        guard (200...299).contains(http.statusCode),
              String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true" else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to submit repair quote."))
        }
    }

    func approveJobQuote(jobId: String, expectedQuotedPriceRs: Int) async throws {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/approve_job_quote_atomic",
            body: ["p_job_id": jobId, "p_approved_price_rs": expectedQuotedPriceRs]
        )
        guard (200...299).contains(http.statusCode),
              String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true" else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to approve repair quote."))
        }
    }

    func updateJobAssetName(jobId: String, assetName: String) async throws -> Bool {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/update_job_asset_name",
            body: ["p_job_id": jobId, "p_asset_name": String(assetName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))]
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to update asset label."))
        }
        return String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "true"
    }

    func submitJobRating(jobId: String, customerId: String, providerId: String, rating: Int, comment: String) async throws {
        let payload: [String: Any] = [
            "job_id": jobId,
            "customer_id": customerId,
            "provider_id": providerId,
            "rating": rating,
            "comment": comment
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_ratings",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to submit rating."))
        }
    }

    func reportJobDispute(jobId: String, reporterRole: String, category: String, description: String) async throws {
        guard let reporterId = getSession()?.userId else {
            throw HomEaseAPIError.sessionExpired("Please sign in to report an issue.")
        }
        let payload: [String: Any] = [
            "job_id": jobId,
            "reporter_id": reporterId,
            "reporter_role": reporterRole.lowercased(),
            "category": category,
            "description": description,
            "status": "open"
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_disputes",
            body: payload
        )
        guard (200...299).contains(http.statusCode) else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to submit issue report."))
        }
    }

    // MARK: - Live Tracking, Chat, Call Logs & Agora Token

    func upsertProviderLocation(jobId: String, providerId: String, lat: Double, lng: Double, heading: Double?) async {
        let resolvedId = UUID(uuidString: providerId) != nil ? providerId : (getSession()?.userId ?? providerId)
        var payload: [String: Any] = [
            "job_id": jobId,
            "provider_id": resolvedId,
            "lat": lat,
            "lng": lng,
            "updated_at": Self.isoTimestamp()
        ]
        if let heading { payload["heading"] = heading }
        _ = try? await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/provider_locations",
            body: payload,
            extraHeaders: ["Prefer": "resolution=merge-duplicates"]
        )
    }

    func getProviderLocation(jobId: String) async -> ProviderLocation? {
        guard let (data, http) = try? await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/provider_locations?job_id=eq.\(jobId)&select=*&limit=1"
        ), (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              let obj = arr.first else {
            return nil
        }
        return ProviderLocation(
            jobId: Self.cleanString(obj["job_id"]) ?? jobId,
            providerId: Self.cleanString(obj["provider_id"]) ?? "",
            lat: obj["lat"] as? Double ?? 0,
            lng: obj["lng"] as? Double ?? 0,
            heading: obj["heading"] as? Double,
            updatedAt: Self.cleanString(obj["updated_at"])
        )
    }

    func getJobMessages(jobId: String) async -> [JobMessage] {
        guard let (data, http) = try? await executeAuthenticated(
            method: "GET",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_messages?job_id=eq.\(jobId)&order=created_at.asc"
        ), (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return []
        }
        return arr.compactMap(Self.parseMessage)
    }

    func sendJobMessage(jobId: String, senderId: String, senderType: String, messageText: String) async -> JobMessage {
        let id = UUID().uuidString.lowercased()
        let iso = Self.isoTimestamp()
        let resolvedSender = UUID(uuidString: senderId) != nil ? senderId : (getSession()?.userId ?? senderId)
        let payload: [String: Any] = [
            "id": id,
            "job_id": jobId,
            "sender_id": resolvedSender,
            "sender_type": senderType,
            "message": messageText,
            "created_at": iso
        ]
        if let (data, http) = try? await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_messages",
            body: payload,
            extraHeaders: ["Prefer": "return=representation"]
        ), (200...299).contains(http.statusCode),
           let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
           let first = arr.first,
           let parsed = Self.parseMessage(first) {
            return parsed
        }
        return JobMessage(id: id, jobId: jobId, senderId: resolvedSender, senderType: senderType, message: messageText, createdAt: iso, readAt: nil)
    }

    func markMessagesAsRead(jobId: String, readerId: String) async {
        let resolved = UUID(uuidString: readerId) != nil ? readerId : (getSession()?.userId ?? readerId)
        _ = try? await executeAuthenticated(
            method: "PATCH",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/job_messages?job_id=eq.\(jobId)&sender_id=neq.\(resolved)&read_at=is.null",
            body: ["read_at": Self.isoTimestamp()]
        )
    }

    func logCallStart(jobId: String, callerId: String) async -> String {
        let id = UUID().uuidString.lowercased()
        let resolved = UUID(uuidString: callerId) != nil ? callerId : (getSession()?.userId ?? callerId)
        _ = try? await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/call_logs",
            body: [
                "id": id,
                "job_id": jobId,
                "caller_id": resolved,
                "started_at": Self.isoTimestamp()
            ]
        )
        return id
    }

    func logCallEnd(callId: String, durationSeconds: Int) async {
        _ = try? await executeAuthenticated(
            method: "PATCH",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/call_logs?id=eq.\(callId)",
            body: [
                "ended_at": Self.isoTimestamp(),
                "duration_seconds": durationSeconds
            ]
        )
    }

    func fetchAgoraToken(channelName: String, jobId: String) async -> Result<AgoraTokenResponse, Error> {
        do {
            let (data, http) = try await executeAuthenticated(
                method: "POST",
                urlString: "\(HomEaseConfig.supabaseURL)/functions/v1/generate-agora-token",
                body: ["channelName": channelName, "jobId": jobId]
            )
            guard (200...299).contains(http.statusCode),
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let token = Self.cleanString(json["token"]) else {
                let err = Self.parseErrorMessage(data: data, fallback: "Voice token service unavailable (HTTP \(http.statusCode)).")
                return .failure(HomEaseAPIError.httpError(http.statusCode, err))
            }
            return .success(AgoraTokenResponse(
                token: token,
                channelName: Self.cleanString(json["channelName"]) ?? channelName,
                uid: json["uid"] as? Int ?? 0,
                expiresIn: json["expiresIn"] as? Int ?? 1800,
                appId: Self.cleanString(json["appId"]) ?? ""
            ))
        } catch {
            return .failure(error)
        }
    }

    func deleteAccount() async -> Result<Void, Error> {
        do {
            let (data, http) = try await executeAuthenticated(
                method: "POST",
                urlString: "\(HomEaseConfig.supabaseURL)/functions/v1/delete-account",
                body: [:]
            )
            if (200...299).contains(http.statusCode) {
                return .success(())
            }
            let err = Self.parseErrorMessage(data: data, fallback: "Unable to delete account right now (HTTP \(http.statusCode)).")
            return .failure(HomEaseAPIError.httpError(http.statusCode, err))
        } catch {
            return .failure(error)
        }
    }

    func fetchActiveThemeStatus() async -> Result<MobileAppTheme?, Error> {
        guard let url = URL(string: "\(HomEaseConfig.supabaseURL)/rest/v1/app_themes?is_active=eq.true&select=*&limit=1") else {
            return .failure(HomEaseAPIError.invalidResponse)
        }
        do {
            let (data, http) = try await performRequest(
                method: "GET",
                url: url,
                token: HomEaseConfig.supabaseAnonKey,
                body: nil,
                extraHeaders: [:],
                timeoutInterval: 5.0
            )
            guard (200...299).contains(http.statusCode) else {
                return .failure(HomEaseAPIError.httpError(http.statusCode, "Unable to reach HomEase (\(http.statusCode))."))
            }
            guard let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
                  let obj = arr.first else {
                return .success(nil)
            }
            return .success(MobileAppTheme(
                name: Self.cleanString(obj["name"]) ?? "Concierge",
                primaryHex: Self.cleanString(obj["primary_color"]) ?? "#153C30",
                accentHex: Self.cleanString(obj["accent_color"]) ?? "#FF9368",
                backgroundHex: Self.cleanString(obj["background_color"]) ?? "#FAF9F5",
                textHex: Self.cleanString(obj["text_color"]) ?? "#192A24"
            ))
        } catch {
            return .failure(error)
        }
    }

    func fetchActiveThemeRemote() async -> MobileAppTheme? {
        try? await fetchActiveThemeStatus().get()
    }

    // MARK: - JSON Parsing Helpers (Clean null-safe mapping)

    static func cleanString(_ raw: Any?) -> String? {
        guard let str = raw as? String else { return nil }
        let trimmed = str.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty || trimmed.caseInsensitiveCompare("null") == .orderedSame { return nil }
        return trimmed
    }

    static func parseJob(_ obj: [String: Any]) -> ServiceRequest? {
        guard let id = cleanString(obj["id"]) else { return nil }
        let categoryTitle = cleanString(obj["category"]) ?? "Plumbing & Water"
        let categoryId = cleanString(obj["category_id"]) ?? ServiceCatalog.normalizeCategoryId(categoryTitle)

        return ServiceRequest(
            id: id,
            customerId: cleanString(obj["customer_id"]),
            customerPhone: cleanString(obj["customer_phone"]) ?? "",
            customerName: cleanString(obj["customer_name"]) ?? "Customer",
            categoryId: categoryId,
            categoryTitle: categoryTitle,
            serviceTitle: cleanString(obj["service_title"]) ?? categoryTitle,
            description: cleanString(obj["description"]) ?? "",
            cityArea: cleanString(obj["city_area"]) ?? "Lahore",
            fullAddress: cleanString(obj["full_address"]) ?? cleanString(obj["city_area"]) ?? "",
            budgetRs: obj["budget_rs"] as? Int ?? Int((obj["budget_rs"] as? Double) ?? 0),
            status: RequestStatus(wireValue: cleanString(obj["status"])),
            selectedProviderId: cleanString(obj["provider_id"]),
            selectedProviderPhone: cleanString(obj["provider_phone"]),
            selectedProviderName: cleanString(obj["provider_name"]),
            agreedPriceRs: obj["agreed_price_rs"] as? Int ?? 0,
            createdAt: parseISODate(cleanString(obj["created_at"])) ?? Date(),
            statusUpdatedAt: parseISODate(cleanString(obj["status_updated_at"])),
            completedAt: parseISODate(cleanString(obj["completed_at"])),
            lat: obj["lat"] as? Double,
            lng: obj["lng"] as? Double,
            cancelledBy: cleanString(obj["cancelled_by"]),
            cancellationReason: cleanString(obj["cancellation_reason"]),
            cancelledAt: parseISODate(cleanString(obj["cancelled_at"])),
            bookingType: BookingType(wireValue: cleanString(obj["booking_type"])),
            diagnosticFeeRs: obj["diagnostic_fee_rs"] as? Int ?? 0,
            quotedRepairPriceRs: obj["quoted_repair_price_rs"] as? Int,
            quoteApprovedAt: parseISODate(cleanString(obj["quote_approved_at"])),
            urgencyLevel: cleanString(obj["urgency"]) ?? "standard",
            preferredSchedule: cleanString(obj["preferred_schedule"]) ?? "",
            assetName: cleanString(obj["asset_name"]) ?? "",
            dispatchMode: DispatchMode(wireValue: cleanString(obj["dispatch_mode"])),
            requestedDateIso: cleanString(obj["requested_date"]),
            preferredTimeWindow: cleanString(obj["preferred_time_window"]),
            scheduleFlexibility: cleanString(obj["schedule_flexibility"]),
            isSafetySensitive: obj["is_safety_sensitive"] as? Bool ?? false,
            relatedPriorJobId: cleanString(obj["related_prior_job_id"]),
            priorServiceContext: cleanString(obj["prior_service_context"]),
            distanceKm: obj["distance_km"] as? Double,
            proximitySource: cleanString(obj["proximity_source"])
        )
    }

    static func parseOffer(_ obj: [String: Any]) -> JobOffer? {
        guard let id = cleanString(obj["id"]), let jobId = cleanString(obj["job_id"]) else { return nil }
        let offerPrice = obj["offer_price_rs"] as? Int ?? 0
        let counterPrice = obj["counter_price_rs"] as? Int ?? offerPrice
        return JobOffer(
            id: id,
            jobId: jobId,
            providerId: cleanString(obj["provider_id"]),
            providerPhone: cleanString(obj["provider_phone"]) ?? "",
            providerName: cleanString(obj["provider_name"]) ?? "Specialist",
            offerPriceRs: offerPrice > 0 ? offerPrice : counterPrice,
            counterPriceRs: counterPrice > 0 ? counterPrice : offerPrice,
            distanceKm: obj["distance_km"] as? Double ?? 0,
            providerRating: obj["provider_rating"] as? Double ?? 4.8,
            status: (cleanString(obj["status"]) ?? "pending").lowercased(),
            offerNote: cleanString(obj["offer_note"]),
            createdAt: parseISODate(cleanString(obj["created_at"])) ?? Date(),
            proposedAvailability: cleanString(obj["proposed_availability"]),
            isSamePrice: obj["is_same_price"] as? Bool ?? false,
            proximitySource: cleanString(obj["proximity_source"]),
            version: obj["version"] as? Int ?? 1,
            negotiationState: (cleanString(obj["negotiation_state"]) ?? "none").lowercased(),
            homeaseCounterPriceRs: (obj["homease_counter_price_rs"] as? Int).flatMap { $0 > 0 ? $0 : nil },
            homeaseCounteredAt: cleanString(obj["homease_countered_at"]),
            homeaseCounterPolicyId: cleanString(obj["homease_counter_policy_id"])
        )
    }

    static func parseMessage(_ obj: [String: Any]) -> JobMessage? {
        guard let id = cleanString(obj["id"]) ?? Optional(UUID().uuidString.lowercased()),
              let jobId = cleanString(obj["job_id"]) else { return nil }
        return JobMessage(
            id: id,
            jobId: jobId,
            senderId: cleanString(obj["sender_id"]) ?? "",
            senderType: cleanString(obj["sender_type"]) ?? "customer",
            message: cleanString(obj["message"]) ?? "",
            createdAt: cleanString(obj["created_at"]) ?? isoTimestamp(),
            readAt: cleanString(obj["read_at"])
        )
    }

    private static let isoFormatterWithFractional: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()

    private static let isoFormatterBasic: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f
    }()

    static func isoTimestamp(_ date: Date = Date()) -> String {
        isoFormatterWithFractional.string(from: date)
    }

    static func parseISODate(_ str: String?) -> Date? {
        guard let str else { return nil }
        return isoFormatterWithFractional.date(from: str) ?? isoFormatterBasic.date(from: str)
    }

    private static func encodeQuery(_ value: String) -> String {
        var allowed = CharacterSet.urlQueryAllowed
        allowed.remove(charactersIn: "+&=")
        return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
    }

    private static func parseErrorMessage(data: Data, fallback: String) -> String {
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return fallback }
        for key in ["msg", "error_description", "message", "error", "details", "hint"] {
            if let v = cleanString(json[key]) { return v }
        }
        return fallback
    }

    // MARK: - Phase 4: Server-Authoritative Ranking, Smart Booking & Staged Dispatch

    func fetchRankedJobOffers(
        jobId: String,
        strategy: String = "best_overall",
        maxPriceRs: Int? = nil,
        minRating: Double? = nil
    ) async throws -> [ServerRankedOfferOverride] {
        var payload: [String: Any] = [
            "p_job_id": jobId,
            "p_strategy": strategy,
            "p_max_price_rs": maxPriceRs ?? NSNull(),
            "p_min_rating": minRating ?? NSNull(),
            "p_prior_provider_id": NSNull()
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/rank_job_offers",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to rank offers."))
        }
        return arr.compactMap { o in
            guard let offerId = Self.cleanString(o["offer_id"]) else { return nil }
            return ServerRankedOfferOverride(
                offerId: offerId,
                effectivePriceRs: o["effective_price_rs"] as? Int ?? 0,
                priceScope: Self.cleanString(o["price_scope"]) ?? "full_job_offer",
                ratingCount: o["rating_count"] as? Int ?? 0,
                completedJobs: o["completed_jobs"] as? Int ?? 0,
                experienceYears: o["experience_years"] as? Int ?? 0,
                distanceKm: o["distance_km"] as? Double,
                proximitySource: Self.cleanString(o["proximity_source"]),
                isPriorProvider: o["is_prior_provider"] as? Bool ?? false,
                priorPositiveHistory: o["prior_positive_history"] as? Bool ?? false,
                eligible: o["eligible"] as? Bool ?? true,
                ineligibleReason: Self.cleanString(o["ineligible_reason"]),
                meetsConstraints: o["meets_constraints"] as? Bool ?? true,
                constraintFailureReason: Self.cleanString(o["constraint_failure_reason"]),
                score: o["score"] as? Double ?? 0.0,
                rankPosition: o["rank_position"] as? Int ?? 1,
                isRecommended: o["is_recommended"] as? Bool ?? false,
                recommendationReason: Self.cleanString(o["recommendation_reason"])
            )
        }
    }

    func enableSmartBookingPolicy(
        jobId: String,
        maxPriceRs: Int,
        minRating: Double? = nil,
        strategy: String = "best_overall",
        maxWaitMinutes: Int = 30,
        requirePriorProvider: Bool = false,
        priorProviderId: String? = nil,
        createdBy: String = "manual_ui",
        autoNegotiate: Bool = false
    ) async throws -> (policy: SmartBookingPolicySnapshot?, immediateExecution: Bool) {
        let payload: [String: Any] = [
            "p_job_id": jobId,
            "p_max_price_rs": maxPriceRs,
            "p_min_rating": minRating ?? NSNull(),
            "p_strategy": strategy,
            "p_require_same_schedule": true,
            "p_preferred_prior_provider_id": priorProviderId ?? NSNull(),
            "p_require_prior_provider": requirePriorProvider,
            "p_max_wait_minutes": min(max(maxWaitMinutes, 5), 240),
            "p_conversation_id": NSNull(),
            "p_created_by": createdBy,
            "p_auto_negotiate": autoNegotiate
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/enable_smart_booking_policy_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to enable Smart Booking."))
        }
        let policy = (json["policy"] as? [String: Any]).flatMap { Self.parseSmartPolicy($0, defaultJobId: jobId) }
        let executed = (json["execution"] as? [String: Any])?["executed"] as? Bool ?? false
        return (policy, executed)
    }

    func cancelSmartBookingPolicy(jobId: String, policyId: String? = nil, reason: String = "Stopped by customer") async throws -> Bool {
        let payload: [String: Any] = [
            "p_job_id": jobId,
            "p_policy_id": policyId ?? NSNull(),
            "p_reason": reason
        ]
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/cancel_smart_booking_policy_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to stop Smart Booking."))
        }
        return json["cancelled"] as? Bool ?? false
    }

    func fetchCustomerDispatchStatus(jobId: String) async throws -> DispatchProgressSnapshot {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/get_customer_dispatch_status",
            body: ["p_job_id": jobId]
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to fetch dispatch status."))
        }
        let dr = json["dispatch_run"] as? [String: Any]
        let lp = json["latest_policy"] as? [String: Any]
        let rawEvents = json["negotiation_events"] as? [[String: Any]] ?? []
        let negEvents: [NegotiationEventSnapshot] = rawEvents.compactMap { ev in
            guard let id = Self.cleanString(ev["id"]) else { return nil }
            return NegotiationEventSnapshot(
                id: id,
                eventType: Self.cleanString(ev["event_type"]) ?? "",
                actor: Self.cleanString(ev["actor"]) ?? "system",
                providerName: Self.cleanString(ev["provider_name"]),
                amountRs: ev["amount_rs"] as? Int,
                previousAmountRs: ev["previous_amount_rs"] as? Int,
                summary: Self.cleanString(ev["summary"]) ?? "",
                createdAt: Self.cleanString(ev["created_at"]) ?? ""
            )
        }
        return DispatchProgressSnapshot(
            jobId: Self.cleanString(json["job_id"]) ?? jobId,
            jobStatus: Self.cleanString(json["job_status"]) ?? "searching",
            assignmentSource: Self.cleanString(json["assignment_source"]) ?? "manual",
            pendingOffersCount: json["pending_offers_count"] as? Int ?? 0,
            eligibleOnlineCount: json["eligible_online_count"] as? Int ?? 0,
            currentStage: dr?["current_stage"] as? Int ?? 1,
            stageRadiusKm: dr?["stage_radius_km"] as? Double ?? 10.0,
            maxRadiusKm: dr?["max_radius_km"] as? Double ?? 40.0,
            notifiedCountTotal: dr?["notified_count_total"] as? Int ?? 0,
            dispatchStatus: Self.cleanString(dr?["status"]) ?? "active",
            latestPolicy: lp.flatMap { Self.parseSmartPolicy($0, defaultJobId: jobId) },
            negotiationStage: Self.cleanString(json["negotiation_stage"]) ?? "searching",
            activeCounteroffersCount: json["active_counteroffers_count"] as? Int ?? 0,
            negotiationEvents: negEvents
        )
    }

    func respondToHomeaseCounteroffer(
        offerId: String,
        action: String,
        expectedVersion: Int,
        revisedPriceRs: Int? = nil,
        offerNote: String? = nil
    ) async throws -> [String: Any] {
        var payload: [String: Any] = [
            "p_offer_id": offerId,
            "p_action": action.lowercased(),
            "p_expected_version": expectedVersion
        ]
        if let revisedPriceRs { payload["p_revised_price_rs"] = revisedPriceRs } else { payload["p_revised_price_rs"] = NSNull() }
        if let clean = offerNote?.trimmingCharacters(in: .whitespacesAndNewlines), !clean.isEmpty {
            payload["p_offer_note"] = String(clean.prefix(240))
        } else {
            payload["p_offer_note"] = NSNull()
        }
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/respond_to_homease_counteroffer_atomic",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Failed to respond to counteroffer."))
        }
        if let ok = json["success"] as? Bool, !ok {
            throw HomEaseAPIError.httpError(409, Self.cleanString(json["message"]) ?? "Counteroffer is no longer active.")
        }
        return json
    }

    private static func parseSmartPolicy(_ obj: [String: Any], defaultJobId: String) -> SmartBookingPolicySnapshot? {
        guard let id = cleanString(obj["id"]) else { return nil }
        return SmartBookingPolicySnapshot(
            id: id,
            jobId: cleanString(obj["job_id"]) ?? defaultJobId,
            status: cleanString(obj["status"]) ?? "active",
            maxPriceRs: obj["max_price_rs"] as? Int ?? 0,
            minRating: obj["min_rating"] as? Double,
            strategy: cleanString(obj["strategy"]) ?? "best_overall",
            maxWaitMinutes: obj["max_wait_minutes"] as? Int ?? 30,
            expiresAt: cleanString(obj["expires_at"]) ?? "",
            version: obj["version"] as? Int ?? 1,
            statusReason: cleanString(obj["status_reason"]),
            selectedOfferId: cleanString(obj["selected_offer_id"]),
            autoNegotiate: obj["auto_negotiate"] as? Bool ?? false,
            negotiationState: cleanString(obj["negotiation_state"]) ?? "idle",
            negotiationCount: obj["negotiation_count"] as? Int ?? 0
        )
    }

    func fetchProviderDashboardSummary() async throws -> ProviderDashboardSummary {
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/get_provider_dashboard_summary",
            body: [:]
        )
        guard (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to load provider summary."))
        }
        return HomEaseConciergeService.parseProviderDashboard(json)
    }

    func fetchProviderRankedOpportunities(category: String? = nil, filter: String = "all") async throws -> [ProviderRankedOpportunity] {
        var payload: [String: Any] = ["p_filter": filter.isEmpty ? "all" : filter]
        if let category, !category.isEmpty { payload["p_category"] = category }
        let (data, http) = try await executeAuthenticated(
            method: "POST",
            urlString: "\(HomEaseConfig.supabaseURL)/rest/v1/rpc/get_provider_ranked_opportunities",
            body: payload
        )
        guard (200...299).contains(http.statusCode),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            throw HomEaseAPIError.httpError(http.statusCode, Self.parseErrorMessage(data: data, fallback: "Unable to load opportunities."))
        }
        return arr.map { p in
            ProviderRankedOpportunity(
                id: Self.cleanString(p["id"]) ?? "",
                categoryId: Self.cleanString(p["category_id"]) ?? "plumbing",
                serviceTitle: Self.cleanString(p["service_title"]) ?? "Service",
                description: Self.cleanString(p["description"]) ?? "",
                cityArea: Self.cleanString(p["city_area"]) ?? "",
                budgetRs: p["budget_rs"] as? Int ?? 0,
                bookingType: Self.cleanString(p["booking_type"]) ?? "custom_quote",
                diagnosticFeeRs: p["diagnostic_fee_rs"] as? Int ?? 0,
                urgency: Self.cleanString(p["urgency"]) ?? "standard",
                preferredSchedule: Self.cleanString(p["preferred_schedule"]),
                requestedDate: Self.cleanString(p["requested_date"]),
                preferredTimeWindow: Self.cleanString(p["preferred_time_window"]),
                distanceKm: p["distance_km"] as? Double,
                proximitySource: Self.cleanString(p["proximity_source"]),
                matchScore: p["match_score"] as? Double ?? 0.0,
                matchReason: Self.cleanString(p["match_reason"]),
                hasMyOffer: p["has_my_offer"] as? Bool ?? false,
                myOfferId: Self.cleanString(p["my_offer_id"]),
                myOfferPriceRs: p["my_offer_price_rs"] as? Int,
                myOfferStatus: Self.cleanString(p["my_offer_status"])
            )
        }
    }
}
