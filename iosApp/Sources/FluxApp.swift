import SwiftUI

@main
struct FluxApp: App {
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
