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
        let replyAction = UNTextInputNotificationAction(
            identifier: "FLUX_REPLY_ACTION",
            title: "Ответить",
            options: [],
            textInputButtonTitle: "Отправить",
            textInputPlaceholder: "Сообщение…"
        )
        let markReadAction = UNNotificationAction(
            identifier: "FLUX_MARK_READ_ACTION",
            title: "Прочитано",
            options: []
        )
        let messageCategory = UNNotificationCategory(
            identifier: "FLUX_MESSAGE_CATEGORY",
            actions: [replyAction, markReadAction],
            intentIdentifiers: [],
            options: []
        )
        center.setNotificationCategories([messageCategory])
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

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let userInfo = response.notification.request.content.userInfo
        let chatId: Int64 = (userInfo["chatId"] as? Int64)
            ?? (userInfo["chatId"] as? NSNumber)?.int64Value
            ?? (userInfo["chatId"] as? Int).map { Int64($0) }
            ?? 0

        if response.actionIdentifier == "FLUX_REPLY_ACTION",
           let textResponse = response as? UNTextInputNotificationResponse {
            let replyText = textResponse.userText.trimmingCharacters(in: .whitespacesAndNewlines)
            if chatId != 0 && !replyText.isEmpty {
                Task { @MainActor in
                    _ = await self.maxClient?.sendQuickReplyFromNotification(chatId: chatId, text: replyText)
                    completionHandler()
                }
                return
            }
        } else if response.actionIdentifier == "FLUX_MARK_READ_ACTION", chatId != 0 {
            Task { @MainActor in
                self.maxClient?.markChatRead(chatId: chatId)
                completionHandler()
            }
            return
        }
        completionHandler()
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
                    maxClient.consumePendingSharePasteboardIfAny()
                }
                .onOpenURL { url in
                    if url.scheme?.lowercased() == "flux", url.host?.lowercased() == "share" {
                        maxClient.consumePendingShareURL(url)
                    } else {
                        Task {
                            await maxClient.handleDeepLink(url: url.absoluteString)
                        }
                    }
                }
        }
        .onChange(of: scenePhase) { newPhase in
            switch newPhase {
            case .active:
                FluxIosBackgroundKeepAlive.shared.refreshStatus()
                maxClient.onAppBecameActive()
                FluxAppLockManager.shared.onAppBecameActive()
                maxClient.consumePendingSharePasteboardIfAny()
            case .background:
                FluxIosBackgroundKeepAlive.shared.ensureRunningInBackground()
                maxClient.onAppEnteredBackground()
                FluxAppLockManager.shared.onAppEnteredBackground()
                appDelegate.scheduleBackgroundRefresh()
            default:
                break
            }
        }
    }
}
