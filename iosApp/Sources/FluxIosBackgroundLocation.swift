import Foundation
import CoreLocation
import UIKit
import UserNotifications

/// iOS-only background keep-alive manager using CoreLocation (`allowsBackgroundLocationUpdates`,
/// `pausesLocationUpdatesAutomatically = false`, `kCLDistanceFilterNone`, `CLBackgroundActivitySession` on iOS 17+,
/// and `startMonitoringSignificantLocationChanges`) so iOS NEVER suspends location access when the app is fully
/// backgrounded, keeping the MAX WebSocket alive and delivering instant local message notifications.
/// Coordinates are NEVER read, logged, stored, or transmitted anywhere.
@MainActor
final class FluxIosBackgroundKeepAlive: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = FluxIosBackgroundKeepAlive()

    private static let enabledKey = "flux_ios_bg_location_keepalive_enabled"

    @Published private(set) var isEnabled: Bool
    @Published private(set) var authorizationStatus: CLAuthorizationStatus
    @Published private(set) var isRunning: Bool = false

    private let locationManager = CLLocationManager()
    private var backgroundActivitySessionStorage: AnyObject? = nil
    private var lastHeartbeatTime: TimeInterval = 0
    private var pendingUpgradeToAlways: Bool = false
    private var bgTaskId: UIBackgroundTaskIdentifier = .invalid

    var onHeartbeat: (() -> Void)?

    override private init() {
        let savedEnabled = UserDefaults.standard.bool(forKey: Self.enabledKey)
        self.isEnabled = savedEnabled
        self.authorizationStatus = locationManager.authorizationStatus
        super.init()

        locationManager.delegate = self
        locationManager.activityType = .other
        locationManager.desiredAccuracy = kCLLocationAccuracyKilometer
        locationManager.distanceFilter = kCLDistanceFilterNone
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
            return isRunning ? "Активно в фоне («Всегда»)" : "Разрешено («Всегда»)"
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

    func restoreOnLaunch() {
        authorizationStatus = locationManager.authorizationStatus
        if isEnabled {
            applyTrackingState()
        }
    }

    /// Called right as the app transitions to background so iOS keeps CoreLocation + WebSocket alive continuously.
    func ensureRunningInBackground() {
        authorizationStatus = locationManager.authorizationStatus
        guard isEnabled else { return }

        // Keep process awake briefly while transitioning to background so location session latches cleanly.
        if bgTaskId == .invalid {
            bgTaskId = UIApplication.shared.beginBackgroundTask(withName: "FluxBgLocationLatch") { [weak self] in
                Task { @MainActor in
                    self?.endBgTask()
                }
            }
        }

        if authorizationStatus == .authorizedAlways {
            startTracking(allowBackground: true, forceRestart: false)
        } else if authorizationStatus == .authorizedWhenInUse {
            startTracking(allowBackground: true, forceRestart: false)
        }

        DispatchQueue.main.asyncAfter(deadline: .now() + 8.0) { [weak self] in
            self?.endBgTask()
        }
    }

    private func endBgTask() {
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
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
            startTracking(allowBackground: true, forceRestart: false)
        case .authorizedAlways:
            pendingUpgradeToAlways = false
            startTracking(allowBackground: true, forceRestart: false)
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
            startTracking(allowBackground: true, forceRestart: false)
        case .authorizedWhenInUse:
            // Even in WhenInUse with showsBackgroundLocationIndicator = true, iOS allows background updates
            // while transitioning and while prompting user to upgrade to Always.
            startTracking(allowBackground: true, forceRestart: false)
        default:
            stopTracking()
        }
    }

    private func startTracking(allowBackground: Bool, forceRestart: Bool) {
        locationManager.activityType = .other
        // Kilometer accuracy + kCLDistanceFilterNone prevents iOS from idling/closing the location session
        // when the user is stationary after fully minimizing the app, while staying gentle on battery.
        locationManager.desiredAccuracy = kCLLocationAccuracyKilometer
        locationManager.distanceFilter = kCLDistanceFilterNone
        locationManager.pausesLocationUpdatesAutomatically = false
        locationManager.showsBackgroundLocationIndicator = true
        locationManager.allowsBackgroundLocationUpdates = allowBackground

        if #available(iOS 17.0, *) {
            if allowBackground && backgroundActivitySessionStorage == nil {
                backgroundActivitySessionStorage = CLBackgroundActivitySession()
            }
        }

        if forceRestart || !isRunning {
            locationManager.startUpdatingLocation()
            if CLLocationManager.significantLocationChangeMonitoringAvailable() {
                locationManager.startMonitoringSignificantLocationChanges()
            }
            isRunning = true
        }
    }

    private func stopTracking() {
        locationManager.stopUpdatingLocation()
        if CLLocationManager.significantLocationChangeMonitoringAvailable() {
            locationManager.stopMonitoringSignificantLocationChanges()
        }
        locationManager.allowsBackgroundLocationUpdates = false
        if #available(iOS 17.0, *) {
            if let session = backgroundActivitySessionStorage as? CLBackgroundActivitySession {
                session.invalidate()
            }
        }
        backgroundActivitySessionStorage = nil
        isRunning = false
        endBgTask()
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
            if now - self.lastHeartbeatTime >= 20.0 {
                self.lastHeartbeatTime = now
                self.onHeartbeat?()
            }
        }
    }

    nonisolated func locationManagerDidPauseLocationUpdates(_ manager: CLLocationManager) {
        // If iOS attempts to pause location updates anyway, immediately resume them.
        Task { @MainActor [weak self] in
            guard let self, self.isEnabled else { return }
            self.startTracking(allowBackground: true, forceRestart: true)
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        // Ignore transient CoreLocation errors; keep-alive will resume on next cycle.
    }
}
