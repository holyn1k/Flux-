import SwiftUI
import UIKit
import UserNotifications
import BackgroundTasks

private let fluxBgRefreshTaskId = "ru.flux.app.refresh"

final class FluxIosAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    weak var maxClient: FluxMaxClient?

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        let center = UNUserNotificationCenter.current()
        center.delegate = self
        center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }

        BGTaskScheduler.shared.register(forTaskWithIdentifier: fluxBgRefreshTaskId, using: nil) { [weak self] task in
            guard let refreshTask = task as? BGAppRefreshTask else {
                task.setTaskCompleted(success: false)
                return
            }
            self?.handleAppRefresh(task: refreshTask)
        }
        Task { @MainActor in
            FluxIosBackgroundKeepAlive.shared.restoreOnLaunch()
        }
        return true
    }

    func scheduleBackgroundRefresh() {
        let request = BGAppRefreshTaskRequest(identifier: fluxBgRefreshTaskId)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }

    private func handleAppRefresh(task: BGAppRefreshTask) {
        scheduleBackgroundRefresh()
        let workTask = Task { @MainActor in
            let ok = await (self.maxClient?.performBackgroundSync() ?? false)
            task.setTaskCompleted(success: ok)
        }
        task.expirationHandler = {
            workTask.cancel()
            task.setTaskCompleted(success: false)
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound, .list])
    }
}

@main
struct FluxApp: App {
    @UIApplicationDelegateAdaptor(FluxIosAppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var maxClient = FluxMaxClient()

    var body: some Scene {
        WindowGroup {
            FluxRootView()
                .environmentObject(maxClient)
                .onAppear {
                    appDelegate.maxClient = maxClient
                }
                .onOpenURL { url in
                    Task {
                        await maxClient.handleDeepLink(url: url.absoluteString)
                    }
                }
        }
        .onChange(of: scenePhase) { newPhase in
            switch newPhase {
            case .active:
                FluxIosBackgroundKeepAlive.shared.refreshStatus()
                maxClient.onAppBecameActive()
            case .background:
                FluxIosBackgroundKeepAlive.shared.ensureRunningInBackground()
                maxClient.onAppEnteredBackground()
                appDelegate.scheduleBackgroundRefresh()
            default:
                break
            }
        }
    }
}
