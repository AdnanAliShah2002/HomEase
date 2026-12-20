import Foundation
import CoreLocation
import Combine

@MainActor
final class LocationManager: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = LocationManager()

    @Published private(set) var authorizationStatus: CLAuthorizationStatus
    @Published private(set) var lastLocation: CLLocation?
    @Published private(set) var lastError: String?

    private let manager = CLLocationManager()
    private var oneShotContinuations: [CheckedContinuation<CLLocation?, Never>] = []
    private var onContinuousUpdate: ((CLLocation) -> Void)?

    private override init() {
        self.authorizationStatus = manager.authorizationStatus
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.distanceFilter = 15
    }

    var isAuthorized: Bool {
        authorizationStatus == .authorizedWhenInUse || authorizationStatus == .authorizedAlways
    }

    var isDenied: Bool {
        authorizationStatus == .denied || authorizationStatus == .restricted
    }

    func requestPermissionIfNeeded() {
        if authorizationStatus == .notDetermined {
            manager.requestWhenInUseAuthorization()
        } else if authorizationStatus == .authorizedWhenInUse {
            manager.requestAlwaysAuthorization()
        }
    }

    func requestCurrentLocation() async -> CLLocation? {
        if authorizationStatus == .notDetermined {
            manager.requestWhenInUseAuthorization()
        }
        if isDenied {
            return nil
        }
        if let recent = manager.location, abs(recent.timestamp.timeIntervalSinceNow) < 45 {
            lastLocation = recent
            return recent
        }
        return await withCheckedContinuation { continuation in
            oneShotContinuations.append(continuation)
            manager.requestLocation()
            Task { @MainActor [weak self] in
                try? await Task.sleep(nanoseconds: 8_000_000_000)
                self?.flushContinuations(with: self?.lastLocation)
            }
        }
    }

    func startContinuousUpdates(onUpdate: @escaping (CLLocation) -> Void) {
        onContinuousUpdate = onUpdate
        requestPermissionIfNeeded()
        guard !isDenied else { return }
        manager.startUpdatingLocation()
    }

    func stopContinuousUpdates() {
        onContinuousUpdate = nil
        manager.stopUpdatingLocation()
    }

    private func flushContinuations(with location: CLLocation?) {
        guard !oneShotContinuations.isEmpty else { return }
        let pending = oneShotContinuations
        oneShotContinuations.removeAll()
        for cont in pending {
            cont.resume(returning: location)
        }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor in
            self.authorizationStatus = status
            if status == .authorizedWhenInUse || status == .authorizedAlways {
                manager.requestLocation()
            } else if status == .denied || status == .restricted {
                self.flushContinuations(with: nil)
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let latest = locations.last else { return }
        Task { @MainActor in
            self.lastLocation = latest
            self.lastError = nil
            self.flushContinuations(with: latest)
            self.onContinuousUpdate?(latest)
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            self.lastError = error.localizedDescription
            self.flushContinuations(with: self.lastLocation)
        }
    }
}
