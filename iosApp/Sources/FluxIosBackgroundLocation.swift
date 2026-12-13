import Foundation
import CoreLocation
import UIKit
import UserNotifications

/// iOS-only background keep-alive manager using CoreLocation (`allowsBackgroundLocationUpdates`,
/// `pausesLocationUpdatesAutomatically = false`, `kCLDistanceFilterNone`, `CLBackgroundActivitySession` on iOS 17+,
/// and `startMonitoringSignificantLocationChanges`) so iOS keeps background execution & local notifications alive 24/7
/// and automatically re-arms after app crashes or background `.location` relaunches.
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
    private var retryWorkItem: DispatchWorkItem? = nil
    private var lifecycleObservers: [NSObjectProtocol] = []

    var onHeartbeat: (() -> Void)?

    override private init() {
        let initialStatus = locationManager.authorizationStatus
        let defaults = UserDefaults.standard
        let resolvedEnabled: Bool
        if let stored = defaults.object(forKey: Self.enabledKey) as? Bool {
            resolvedEnabled = stored
        } else if initialStatus == .authorizedAlways {
            // Auto-recover 24/7 keep-alive if the user already granted "Always" permission
            // (e.g. after a crash before UserDefaults flushed or reinstall with preserved TCC grant).
            resolvedEnabled = true
            defaults.set(true, forKey: Self.enabledKey)
            defaults.synchronize()
        } else {
            resolvedEnabled = false
        }

        self.isEnabled = resolvedEnabled
        self.authorizationStatus = initialStatus
        super.init()

        locationManager.delegate = self
        configureLocationManager(allowBackground: resolvedEnabled)
        registerLifecycleObservers()

        if resolvedEnabled {
            applyTrackingState(forceRestart: true)
        }
    }

    private func registerLifecycleObservers() {
        let nc = NotificationCenter.default
        let activeObs = nc.addObserver(
            forName: UIApplication.didBecomeActiveNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                guard let self else { return }
                self.authorizationStatus = self.locationManager.authorizationStatus
                if self.isEnabled {
                    // Refresh foreground CLBackgroundActivitySession and re-arm CoreLocation after every resume/crash recovery.
                    self.ensureForegroundActivitySession()
                    self.applyTrackingState(forceRestart: true)
                }
            }
        }
        let resignObs = nc.addObserver(
            forName: UIApplication.willResignActiveNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.prepareForBackgroundTransition()
            }
        }
        let bgObs = nc.addObserver(
            forName: UIApplication.didEnterBackgroundNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.ensureRunningInBackground()
            }
        }
        lifecycleObservers = [activeObs, resignObs, bgObs]
    }

    private func configureLocationManager(allowBackground: Bool) {
        locationManager.activityType = .other
        // HundredMeters + kCLDistanceFilterNone keeps iOS 17/18 background location sessions reliably active
        // even when stationary, without pulling high-power GPS lock.
        locationManager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        locationManager.distanceFilter = kCLDistanceFilterNone
        locationManager.pausesLocationUpdatesAutomatically = false
        locationManager.showsBackgroundLocationIndicator = true
        locationManager.allowsBackgroundLocationUpdates = allowBackground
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

    /// Must be called synchronously from `application(_:didFinishLaunchingWithOptions:)` so iOS immediately
    /// latches CoreLocation updates on cold start, crash relaunch, or background `.location` wake.
    func restoreOnLaunch(fromLocationWake: Bool = false) {
        authorizationStatus = locationManager.authorizationStatus
        if !isEnabled && (fromLocationWake || (UserDefaults.standard.object(forKey: Self.enabledKey) == nil && authorizationStatus == .authorizedAlways)) {
            isEnabled = true
            UserDefaults.standard.set(true, forKey: Self.enabledKey)
            UserDefaults.standard.synchronize()
        }
        guard isEnabled else { return }

        if UIApplication.shared.applicationState != .background {
            ensureForegroundActivitySession()
        }
        applyTrackingState(forceRestart: true)

        if fromLocationWake {
            lastHeartbeatTime = Date().timeIntervalSince1970
            onHeartbeat?()
        }
    }

    /// Called on `willResignActive` / `.inactive` while still in foreground so `CLBackgroundActivitySession`
    /// (iOS 17+) is guaranteed to be created before entering background.
    func prepareForBackgroundTransition() {
        authorizationStatus = locationManager.authorizationStatus
        guard isEnabled else { return }
        if authorizationStatus == .authorizedAlways || authorizationStatus == .authorizedWhenInUse {
            ensureForegroundActivitySession()
            startTracking(allowBackground: true, forceRestart: true)
        }
    }

    /// Called right as the app transitions to background so iOS keeps CoreLocation + WebSocket alive continuously.
    func ensureRunningInBackground() {
        authorizationStatus = locationManager.authorizationStatus
        guard isEnabled else { return }

        // Keep process awake briefly while transitioning to background so location session latches cleanly.
        if bgTaskId == .invalid {
            bgTaskId = UIApplication.shared.beginBackgroundTask(withName: "FluxBgLocationLatch") { [weak self] in
                Task { @MainActor [weak self] in
                    self?.endBgTask()
                }
            }
        }

        if authorizationStatus == .authorizedAlways || authorizationStatus == .authorizedWhenInUse {
            startTracking(allowBackground: true, forceRestart: true)
        }

        DispatchQueue.main.asyncAfter(deadline: .now() + 8.0) { [weak self] in
            self?.endBgTask()
        }
    }

    private func ensureForegroundActivitySession() {
        if #available(iOS 17.0, *) {
            if backgroundActivitySessionStorage == nil {
                backgroundActivitySessionStorage = CLBackgroundActivitySession()
            }
        }
    }

    private func endBgTask() {
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
    }

    func requestNotificationsAndAlwaysLocation() {
        Task {
            _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
        }
        setEnabled(true)
    }

    func setEnabled(_ enabled: Bool) {
        isEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: Self.enabledKey)
        UserDefaults.standard.synchronize()
        if enabled {
            requestPermissionIfNeededAndStart()
        } else {
            pendingUpgradeToAlways = false
            retryWorkItem?.cancel()
            retryWorkItem = nil
            stopTracking()
        }
    }

    func refreshStatus() {
        authorizationStatus = locationManager.authorizationStatus
        if isEnabled && UIApplication.shared.applicationState != .background {
            ensureForegroundActivitySession()
        }
        applyTrackingState(forceRestart: !isRunning)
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
            ensureForegroundActivitySession()
            startTracking(allowBackground: true, forceRestart: true)
        case .authorizedAlways:
            pendingUpgradeToAlways = false
            ensureForegroundActivitySession()
            startTracking(allowBackground: true, forceRestart: true)
        case .denied, .restricted:
            pendingUpgradeToAlways = false
            stopTracking()
        @unknown default:
            stopTracking()
        }
    }

    private func applyTrackingState(forceRestart: Bool = false) {
        guard isEnabled else {
            stopTracking()
            return
        }
        switch authorizationStatus {
        case .authorizedAlways:
            startTracking(allowBackground: true, forceRestart: forceRestart)
        case .authorizedWhenInUse:
            // Even in WhenInUse with showsBackgroundLocationIndicator = true, iOS allows background updates
            // while transitioning and while prompting user to upgrade to Always.
            startTracking(allowBackground: true, forceRestart: forceRestart)
        default:
            stopTracking()
        }
    }

    private func startTracking(allowBackground: Bool, forceRestart: Bool) {
        retryWorkItem?.cancel()
        retryWorkItem = nil
        configureLocationManager(allowBackground: allowBackground)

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

    private func scheduleRecoveryRestart() {
        guard isEnabled else { return }
        retryWorkItem?.cancel()
        let work = DispatchWorkItem { [weak self] in
            Task { @MainActor [weak self] in
                guard let self, self.isEnabled else { return }
                self.authorizationStatus = self.locationManager.authorizationStatus
                self.applyTrackingState(forceRestart: true)
            }
        }
        retryWorkItem = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 5.0, execute: work)
    }

    private func stopTracking() {
        retryWorkItem?.cancel()
        retryWorkItem = nil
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
                if status == .authorizedAlways || status == .authorizedWhenInUse {
                    if UIApplication.shared.applicationState != .background {
                        self.ensureForegroundActivitySession()
                    }
                    self.applyTrackingState(forceRestart: true)
                } else {
                    self.stopTracking()
                }
            } else {
                self.stopTracking()
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        // Coordinates are intentionally ignored — never stored, logged, or transmitted.
        Task { @MainActor [weak self] in
            guard let self, self.isEnabled else { return }
            self.isRunning = true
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
        let clErrorCode = (error as? CLError)?.code
        Task { @MainActor [weak self] in
            guard let self, self.isEnabled else { return }
            if clErrorCode == .denied {
                self.authorizationStatus = self.locationManager.authorizationStatus
                self.stopTracking()
                return
            }
            // Recover automatically from transient CoreLocation failures (e.g. after crash/background wake).
            self.scheduleRecoveryRestart()
        }
    }
}
