import CryptoKit
import Foundation

protocol IdempotencyKeyValueStore {
    func string(forKey defaultName: String) -> String?
    func set(_ value: String?, forKey defaultName: String)
    func removeObject(forKey defaultName: String)
}

extension UserDefaults: IdempotencyKeyValueStore {
    func set(_ value: String?, forKey defaultName: String) {
        self.set(value as Any?, forKey: defaultName)
    }
}

struct PendingBookingSubmission: Equatable {
    let clientRequestId: String
    let signature: String
}

/// Persists booking idempotency keys (`client_request_id`) across retries,
/// lost HTTP responses, and iOS app restarts so duplicate bookings are never created.
final class BookingIdempotencyStore {
    private let store: IdempotencyKeyValueStore
    private let uuidGenerator: () -> String
    private let lock = NSLock()

    private static let keyIdPrefix = "booking_idemp_id_"
    private static let keySigPrefix = "booking_idemp_sig_"

    init(
        store: IdempotencyKeyValueStore = UserDefaults.standard,
        uuidGenerator: @escaping () -> String = { UUID().uuidString.lowercased() }
    ) {
        self.store = store
        self.uuidGenerator = uuidGenerator
    }

    static func computeSignature(
        categoryId: String,
        serviceTitle: String,
        fullAddress: String,
        budgetRs: Int,
        dispatchMode: String,
        bookingType: String = "custom_quote",
        smartBookingMaxRs: Int? = nil,
        requestedDateIso: String? = nil,
        preferredTimeWindow: String? = nil,
        preferredSchedule: String? = nil,
        scheduleFlexibility: String? = nil,
        urgency: String? = nil,
        cityArea: String? = nil,
        assetName: String? = nil,
        smartBookingStrategy: String? = nil,
        smartBookingMinRating: Double? = nil
    ) -> String {
        let raw = [
            categoryId.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            serviceTitle.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            fullAddress.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            String(budgetRs),
            dispatchMode.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            bookingType.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            smartBookingMaxRs.map(String.init) ?? "",
            requestedDateIso?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            preferredTimeWindow?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            preferredSchedule?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            scheduleFlexibility?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            urgency?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            cityArea?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            assetName?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            smartBookingStrategy?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? "",
            smartBookingMinRating.map { String($0) } ?? ""
        ].joined(separator: "|")
        let digest = SHA256.hash(data: Data(raw.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    static func isRetryableSubmissionError(_ error: Error) -> Bool {
        if case let HomEaseAPIError.httpError(code, _) = error {
            if (400..<500).contains(code) && code != 408 && code != 429 {
                return false
            }
        }
        return true
    }

    func resolveOrCreateKey(userId: String?, signature: String) -> String {
        lock.lock()
        defer { lock.unlock() }
        let scope = (userId?.isEmpty == false) ? userId! : "anon"
        if let existingId = store.string(forKey: "\(Self.keyIdPrefix)\(scope)"),
           !existingId.isEmpty,
           store.string(forKey: "\(Self.keySigPrefix)\(scope)") == signature {
            return existingId
        }
        let fresh = uuidGenerator()
        store.set(fresh, forKey: "\(Self.keyIdPrefix)\(scope)")
        store.set(signature, forKey: "\(Self.keySigPrefix)\(scope)")
        return fresh
    }

    func peekPendingSubmission(userId: String?) -> PendingBookingSubmission? {
        lock.lock()
        defer { lock.unlock() }
        let scope = (userId?.isEmpty == false) ? userId! : "anon"
        guard let id = store.string(forKey: "\(Self.keyIdPrefix)\(scope)"), !id.isEmpty else {
            return nil
        }
        let sig = store.string(forKey: "\(Self.keySigPrefix)\(scope)") ?? ""
        return PendingBookingSubmission(clientRequestId: id, signature: sig)
    }

    func clear(userId: String?) {
        lock.lock()
        defer { lock.unlock() }
        let scope = (userId?.isEmpty == false) ? userId! : "anon"
        store.removeObject(forKey: "\(Self.keyIdPrefix)\(scope)")
        store.removeObject(forKey: "\(Self.keySigPrefix)\(scope)")
    }
}
