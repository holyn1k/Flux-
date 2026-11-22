import Foundation
import CoreLocation
import UIKit
import UserNotifications

/// iOS-only background keep-alive manager using minimal-accuracy CLLocationManager
/// (`kCLLocationAccuracyThreeKilometers`) so iOS keeps the MAX WebSocket alive in background
/// and delivers instant local message notifications.
/// Coordinates are NEVER read, logged, stored, or transmitted anywhere.
@MainActor
final class FluxIosBackgroundKeepAlive: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = FluxIosBackgroundKeepAlive()

    private static let enabledKey = "flux_ios_bg_location_keepalive_enabled"

    @Published private(set) var isEnabled: Bool
    @Published private(set) var authorizationStatus: CLAuthorizationStatus
    @Published private(set) var isRunning: Bool = false

    private let locationManager = CLLocationManager()
    private var lastHeartbeatTime: TimeInterval = 0
    private var pendingUpgradeToAlways: Bool = false

    var onHeartbeat: (() -> Void)?

    override private init() {
        let savedEnabled = UserDefaults.standard.bool(forKey: Self.enabledKey)
        self.isEnabled = savedEnabled
        self.authorizationStatus = locationManager.authorizationStatus
        super.init()

        locationManager.delegate = self
        locationManager.desiredAccuracy = kCLLocationAccuracyThreeKilometers
        locationManager.distanceFilter = 3000
        locationManager.pausesLocationUpdatesAutomatically = false
        locationManager.showsBackgroundLocationIndicator = true

        if savedEnabled {
            applyTrackingState()
        }
    }

    var statusLabelRu: String {
        if !isEnabled {
            return "Отключено в настройках"
        }
        switch authorizationStatus {
        case .authorizedAlways:
            return "Активно («Всегда»)"
        case .authorizedWhenInUse:
            return "Только при использовании — выберите «Всегда» в настройках iPhone"
        case .denied, .restricted:
            return "Доступ запрещён — разрешите в настройках iPhone"
        case .notDetermined:
            return "Ожидается разрешение"
        @unknown default:
            return "Неизвестно"
        }
    }

    var isFullyAuthorized: Bool {
        authorizationStatus == .authorizedAlways
    }

    func requestNotificationsAndAlwaysLocation() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
        setEnabled(true)
    }

    func setEnabled(_ enabled: Bool) {
        isEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: Self.enabledKey)
        if enabled {
            requestPermissionIfNeededAndStart()
        } else {
            pendingUpgradeToAlways = false
            stopTracking()
        }
    }

    func refreshStatus() {
        authorizationStatus = locationManager.authorizationStatus
        applyTrackingState()
    }

    func openSystemAppSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    private func requestPermissionIfNeededAndStart() {
        authorizationStatus = locationManager.authorizationStatus
        switch authorizationStatus {
        case .notDetermined:
            pendingUpgradeToAlways = true
            locationManager.requestAlwaysAuthorization()
        case .authorizedWhenInUse:
            pendingUpgradeToAlways = true
            locationManager.requestAlwaysAuthorization()
            startTracking(allowBackground: false)
        case .authorizedAlways:
            pendingUpgradeToAlways = false
            startTracking(allowBackground: true)
        case .denied, .restricted:
            pendingUpgradeToAlways = false
            stopTracking()
        @unknown default:
            stopTracking()
        }
    }

    private func applyTrackingState() {
        guard isEnabled else {
            stopTracking()
            return
        }
        switch authorizationStatus {
        case .authorizedAlways:
            startTracking(allowBackground: true)
        case .authorizedWhenInUse:
            startTracking(allowBackground: false)
        default:
            stopTracking()
        }
    }

    private func startTracking(allowBackground: Bool) {
        locationManager.desiredAccuracy = kCLLocationAccuracyThreeKilometers
        locationManager.distanceFilter = 3000
        locationManager.pausesLocationUpdatesAutomatically = false
        locationManager.showsBackgroundLocationIndicator = true
        locationManager.allowsBackgroundLocationUpdates = allowBackground
        locationManager.startUpdatingLocation()
        isRunning = true
    }

    private func stopTracking() {
        locationManager.stopUpdatingLocation()
        locationManager.allowsBackgroundLocationUpdates = false
        isRunning = false
    }

    // MARK: - CLLocationManagerDelegate

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor [weak self] in
            guard let self else { return }
            self.authorizationStatus = status
            if self.isEnabled {
                if status == .authorizedWhenInUse && self.pendingUpgradeToAlways {
                    self.pendingUpgradeToAlways = false
                    self.locationManager.requestAlwaysAuthorization()
                }
                self.applyTrackingState()
            } else {
                self.stopTracking()
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        // Coordinates are intentionally ignored — never stored, logged, or transmitted.
        Task { @MainActor [weak self] in
            guard let self, self.isEnabled else { return }
            let now = Date().timeIntervalSince1970
            if now - self.lastHeartbeatTime >= 25.0 {
                self.lastHeartbeatTime = now
                self.onHeartbeat?()
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        // Ignore transient CoreLocation errors; keep-alive will resume on next cycle.
    }
}
