import SwiftUI

@main
struct FluxApp: App {
    @StateObject private var telegram = FluxTelegramClient()
    @StateObject private var vpn = FluxVpnViewModel()

    var body: some Scene {
        WindowGroup {
            FluxRootView()
                .environmentObject(telegram)
                .environmentObject(vpn)
        }
    }
}
