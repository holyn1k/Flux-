import SwiftUI
import UIKit
import UserNotifications

final class FluxIosAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        let center = UNUserNotificationCenter.current()
        center.delegate = self
        center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
        return true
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
    @StateObject private var maxClient = FluxMaxClient()

    var body: some Scene {
        WindowGroup {
            FluxRootView()
                .environmentObject(maxClient)
                .onOpenURL { url in
                    Task {
                        await maxClient.handleDeepLink(url: url.absoluteString)
                    }
                }
        }
    }
}
