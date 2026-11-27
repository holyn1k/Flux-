import SwiftUI
import UIKit
import AVFoundation
import Photos
import Contacts
import CoreLocation
import UserNotifications
import FluxShared

// MARK: - Flux v1.3 Official MAX Digital ID Screen (iOS)

private struct FluxDigitalIdWebLaunch: Identifiable {
    let id = UUID()
    let title: String
    let url: String
    let botId: Int64
    let chatId: Int64
}

struct FluxDigitalIdView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.colorScheme) private var colorScheme
    let palette: FluxPalette
    var onOpenChat: (FluxChatItem) -> Void = { _ in }

    @State private var idLookupQuery: String = ""
    @State private var isSearchingId: Bool = false
    @State private var foundUser: FluxUserItem? = nil
    @State private var lookupMessage: String? = nil
    @State private var copiedFeedback: Bool = false

    @State private var isResolvingOfficial: Bool = false
    @State private var statusText: String? = nil
    @State private var webLaunch: FluxDigitalIdWebLaunch? = nil
    @State private var didAutoLaunch: Bool = false

    private var userId: Int64 { maxClient.me.id }

    private var formattedId: String {
        let s = String(userId)
        guard s.count > 4 else { return s }
        var chunks: [String] = []
        var idx = s.startIndex
        while idx < s.endIndex {
            let next = s.index(idx, offsetBy: 3, limitedBy: s.endIndex) ?? s.endIndex
            chunks.append(String(s[idx..<next]))
            idx = next
        }
        return chunks.joined(separator: " ")
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                // Official MAX Digital ID (Госуслуги / Age Verification / Passport) Card
                VStack(alignment: .leading, spacing: 14) {
                    HStack(spacing: 12) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(palette.primary.opacity(0.14))
                                .frame(width: 52, height: 52)
                            Image(systemName: "person.badge.shield.checkmark.fill")
                                .font(.title2)
                                .foregroundStyle(palette.primary)
                        }

                        VStack(alignment: .leading, spacing: 3) {
                            Text("Цифровой ID MAX")
                                .font(.headline.bold())
                            Text("Официальный сервис MAX и Госуслуг для подтверждения возраста и документов")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer(minLength: 0)
                    }

                    if let statusText, !statusText.isEmpty {
                        Text(statusText)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }

                    // Primary Launch Button: Real Official MAX Digital ID Page / Mini App
                    Button {
                        launchOfficialDigitalId(isUserTap: true)
                    } label: {
                        HStack(spacing: 8) {
                            if isResolvingOfficial {
                                ProgressView()
                                    .tint(.white)
                            } else {
                                Image(systemName: "checkmark.shield.fill")
                            }
                            Text(isResolvingOfficial ? "Открытие сервиса MAX…" : "Открыть Цифровой ID MAX")
                                .font(.subheadline.weight(.semibold))
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(palette.primary, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .foregroundStyle(.white)
                    }
                    .buttonStyle(.plain)
                    .disabled(isResolvingOfficial)

                    // Direct Gosuslugi Portal Button
                    Button {
                        webLaunch = FluxDigitalIdWebLaunch(
                            title: "Госуслуги",
                            url: "https://www.gosuslugi.ru/",
                            botId: 0,
                            chatId: 0
                        )
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "building.columns.fill")
                            Text("Открыть Госуслуги")
                                .font(.subheadline.weight(.semibold))
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .foregroundStyle(palette.primary)
                    }
                    .buttonStyle(.plain)

                    // Compact Account Numeric MAX ID Pill (for sharing/lookup)
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("НОМЕР АККАУНТА MAX")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.secondary)
                            Text(userId > 0 ? "ID: \(formattedId)" : "Не получен")
                                .font(.headline.monospacedDigit().bold())
                                .foregroundStyle(palette.primary)
                        }
                        Spacer()
                        Button {
                            guard userId > 0 else { return }
                            UIPasteboard.general.string = String(userId)
                            copiedFeedback = true
                            DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                                copiedFeedback = false
                            }
                        } label: {
                            Label(copiedFeedback ? "Скопировано" : "Копировать", systemImage: copiedFeedback ? "checkmark" : "doc.on.doc")
                                .font(.caption.bold())
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(palette.primary.opacity(0.14), in: Capsule())
                                .foregroundStyle(palette.primary)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(12)
                    .background(palette.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
                .padding(18)
                .fluxCard(cornerRadius: 22)

                // Search Any Account by Digital ID
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 8) {
                        Image(systemName: "person.text.rectangle.fill")
                            .foregroundStyle(palette.primary)
                        Text("Найти аккаунт по цифровому ID")
                            .font(.headline)
                    }
                    Text("Введите числовой ID (например 12345678 или id12345678)")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    HStack(spacing: 8) {
                        TextField("Цифровой ID пользователя", text: $idLookupQuery)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled(true)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                            .onSubmit { performIdLookup() }

                        Button {
                            performIdLookup()
                        } label: {
                            if isSearchingId {
                                ProgressView()
                                    .tint(.white)
                                    .frame(width: 42, height: 42)
                                    .background(palette.primary, in: Circle())
                            } else {
                                Image(systemName: "magnifyingglass")
                                    .font(.headline)
                                    .foregroundStyle(.white)
                                    .frame(width: 42, height: 42)
                                    .background(palette.primary, in: Circle())
                            }
                        }
                        .disabled(isSearchingId || idLookupQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }

                    if let msg = lookupMessage {
                        Text(msg)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }

                    if let user = foundUser {
                        HStack(spacing: 10) {
                            FluxAvatarView(
                                urlString: user.avatarUrl,
                                initials: String(user.fullName.prefix(1)).ifEmpty("F"),
                                size: 44,
                                palette: palette,
                                isOnline: user.isOnline
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 4) {
                                    Text(user.fullName)
                                        .font(.subheadline.bold())
                                        .lineLimit(1)
                                    if user.isVerified {
                                        FluxVerifiedBadgeView(size: 13)
                                    }
                                    FluxBadgeView(
                                        userId: user.id,
                                        displayName: user.fullName,
                                        size: 15,
                                        palette: palette
                                    )
                                }
                                Text("ID: \(user.id)" + (user.username.isEmpty ? "" : " • @\(user.username)"))
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button("Написать") {
                                Task {
                                    if let cid = await maxClient.openOrCreateDialog(userId: user.id) {
                                        let chat = maxClient.chats.first(where: { $0.id == cid }) ?? FluxChatItem(
                                            id: cid,
                                            title: user.fullName,
                                            lastMessage: "",
                                            lastTimestamp: 0,
                                            unreadCount: 0,
                                            isPinned: false,
                                            isMuted: false,
                                            isGroup: false,
                                            isChannel: false,
                                            isBot: false,
                                            isSaved: false,
                                            isLastOutgoing: false,
                                            isLastRead: false,
                                            typingText: nil,
                                            avatarUrl: user.avatarUrl,
                                            peerUserId: user.id,
                                            isOnline: user.isOnline,
                                            isVerified: user.isVerified,
                                            memberCount: 2
                                        )
                                        onOpenChat(chat)
                                    }
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(palette.primary)
                        }
                        .padding(12)
                        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14))
                    }
                }
                .padding(16)
                .fluxCard(cornerRadius: 20)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
        .navigationTitle("Цифровой ID")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            if !didAutoLaunch {
                didAutoLaunch = true
                launchOfficialDigitalId(isUserTap: false)
            }
        }
        .fullScreenCover(item: $webLaunch) { launch in
            let bridgeJson = maxClient.buildMiniAppBridgeConfigJson(
                botUserId: launch.botId,
                chatId: launch.chatId,
                url: launch.url,
                isDark: colorScheme == .dark
            )
            FluxMiniAppWebViewSheet(
                title: launch.title,
                urlString: launch.url,
                bridgeConfigJson: bridgeJson,
                palette: palette,
                onOpenInAppLink: { link in
                    Task {
                        await maxClient.handleDeepLink(url: link)
                        await MainActor.run {
                            if let targetChat = maxClient.pendingDeepLinkChat {
                                maxClient.pendingDeepLinkChat = nil
                                webLaunch = nil
                                onOpenChat(targetChat)
                            }
                        }
                    }
                }
            )
        }
    }

    private func launchOfficialDigitalId(isUserTap: Bool) {
        guard !isResolvingOfficial else { return }
        isResolvingOfficial = true
        statusText = "Подключение к официальному сервису MAX…"
        Task {
            let res = await maxClient.resolveOfficialDigitalIdMiniApp()
            await MainActor.run {
                isResolvingOfficial = false
                if res.url.lowercased().hasPrefix("https://") {
                    statusText = nil
                    webLaunch = FluxDigitalIdWebLaunch(
                        title: res.title,
                        url: res.url,
                        botId: res.botId,
                        chatId: res.chatId
                    )
                } else if isUserTap {
                    statusText = nil
                    webLaunch = FluxDigitalIdWebLaunch(
                        title: "Госуслуги • Цифровой ID",
                        url: "https://www.gosuslugi.ru/",
                        botId: 0,
                        chatId: 0
                    )
                } else {
                    statusText = "Мини-приложение «Цифровой ID» доступно через официальный клиент MAX или портал Госуслуг — нажмите кнопку ниже."
                }
            }
        }
    }

    private func performIdLookup() {
        let q = idLookupQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        isSearchingId = true
        lookupMessage = nil
        foundUser = nil
        Task {
            let user = await maxClient.findUserByIdQuery(q)
            await MainActor.run {
                isSearchingId = false
                if let user {
                    foundUser = user
                } else {
                    lookupMessage = "Аккаунт с таким ID не найден. Проверьте цифры."
                }
            }
        }
    }
}

// MARK: - Flux v1.3 Permissions Center Screen (iOS)

private final class FluxLocationPermissionRequester: NSObject, ObservableObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    @Published var status: CLAuthorizationStatus

    override init() {
        self.status = manager.authorizationStatus
        super.init()
        manager.delegate = self
    }

    func refresh() {
        status = manager.authorizationStatus
    }

    func requestWhenInUse() {
        manager.requestWhenInUseAuthorization()
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        DispatchQueue.main.async {
            self.status = manager.authorizationStatus
        }
    }
}

struct FluxPermissionsSettingsView: View {
    let palette: FluxPalette

    @State private var cameraStatus: AVAuthorizationStatus = AVCaptureDevice.authorizationStatus(for: .video)
    @State private var micStatus: AVAuthorizationStatus = AVCaptureDevice.authorizationStatus(for: .audio)
    @State private var notifStatus: UNAuthorizationStatus = .notDetermined
    @State private var contactsStatus: CNAuthorizationStatus = CNContactStore.authorizationStatus(for: .contacts)
    @State private var photosStatus: PHAuthorizationStatus = PHPhotoLibrary.authorizationStatus(for: .readWrite)
    @StateObject private var locationRequester = FluxLocationPermissionRequester()

    private var grantedCount: Int {
        var c = 0
        if cameraStatus == .authorized { c += 1 }
        if micStatus == .authorized { c += 1 }
        if notifStatus == .authorized || notifStatus == .provisional || notifStatus == .ephemeral { c += 1 }
        if contactsStatus == .authorized { c += 1 }
        if locationRequester.status == .authorizedWhenInUse || locationRequester.status == .authorizedAlways { c += 1 }
        if photosStatus == .authorized || photosStatus == .limited { c += 1 }
        return c
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // Summary Card
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        ZStack {
                            Circle()
                                .fill(palette.primary.opacity(0.16))
                                .frame(width: 48, height: 48)
                            Image(systemName: "checkmark.shield.fill")
                                .font(.title2)
                                .foregroundStyle(palette.primary)
                        }
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Разрешения приложения")
                                .font(.headline)
                            Text("Выдано \(grantedCount) из 6 • Запрашивайте доступы в один тап")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }

                    HStack(spacing: 10) {
                        Button {
                            requestAllCore()
                        } label: {
                            Label("Запросить основные", systemImage: "hand.tap.fill")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(palette.primary, in: RoundedRectangle(cornerRadius: 12))
                                .foregroundStyle(.white)
                        }
                        .buttonStyle(.plain)

                        Button {
                            openSystemSettings()
                        } label: {
                            Label("Настройки iPhone", systemImage: "gearshape.fill")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                                .foregroundStyle(.primary)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
                .fluxCard(cornerRadius: 20)

                // Individual Permission Rows
                VStack(spacing: 10) {
                    permissionRow(
                        icon: "camera.fill",
                        colors: [.blue, .indigo],
                        title: "Камера",
                        description: "Видеокружки, видеозвонки, фото, истории и сканер QR",
                        isGranted: cameraStatus == .authorized,
                        isDenied: cameraStatus == .denied || cameraStatus == .restricted
                    ) {
                        if cameraStatus == .denied || cameraStatus == .restricted {
                            openSystemSettings()
                        } else {
                            AVCaptureDevice.requestAccess(for: .video) { _ in
                                DispatchQueue.main.async { refreshStatuses() }
                            }
                        }
                    }

                    permissionRow(
                        icon: "mic.fill",
                        colors: [.orange, .pink],
                        title: "Микрофон",
                        description: "Голосовые сообщения, видеокружки и аудио/видеозвонки",
                        isGranted: micStatus == .authorized,
                        isDenied: micStatus == .denied || micStatus == .restricted
                    ) {
                        if micStatus == .denied || micStatus == .restricted {
                            openSystemSettings()
                        } else {
                            AVCaptureDevice.requestAccess(for: .audio) { _ in
                                DispatchQueue.main.async { refreshStatuses() }
                            }
                        }
                    }

                    permissionRow(
                        icon: "bell.badge.fill",
                        colors: [.red, .orange],
                        title: "Уведомления",
                        description: "Новые сообщения, звонки и ответы в реальном времени",
                        isGranted: notifStatus == .authorized || notifStatus == .provisional || notifStatus == .ephemeral,
                        isDenied: notifStatus == .denied
                    ) {
                        if notifStatus == .denied {
                            openSystemSettings()
                        } else {
                            UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { _, _ in
                                DispatchQueue.main.async { refreshStatuses() }
                            }
                        }
                    }

                    permissionRow(
                        icon: "person.2.fill",
                        colors: [.green, .teal],
                        title: "Контакты",
                        description: "Поиск друзей из телефонной книги в MAX",
                        isGranted: contactsStatus == .authorized,
                        isDenied: contactsStatus == .denied || contactsStatus == .restricted
                    ) {
                        if contactsStatus == .denied || contactsStatus == .restricted {
                            openSystemSettings()
                        } else {
                            CNContactStore().requestAccess(for: .contacts) { _, _ in
                                DispatchQueue.main.async { refreshStatuses() }
                            }
                        }
                    }

                    permissionRow(
                        icon: "location.fill",
                        colors: [.cyan, .blue],
                        title: "Геолокация",
                        description: "Отправка точки на карте, живая геопозиция и фоновые пуши",
                        isGranted: locationRequester.status == .authorizedWhenInUse || locationRequester.status == .authorizedAlways,
                        isDenied: locationRequester.status == .denied || locationRequester.status == .restricted
                    ) {
                        if locationRequester.status == .denied || locationRequester.status == .restricted {
                            openSystemSettings()
                        } else {
                            locationRequester.requestWhenInUse()
                        }
                    }

                    permissionRow(
                        icon: "photo.on.rectangle.angled",
                        colors: [.purple, .pink],
                        title: "Фото и видео",
                        description: "Сохранение медиа в галерею и публикация фото/историй",
                        isGranted: photosStatus == .authorized || photosStatus == .limited,
                        isDenied: photosStatus == .denied || photosStatus == .restricted
                    ) {
                        if photosStatus == .denied || photosStatus == .restricted {
                            openSystemSettings()
                        } else {
                            PHPhotoLibrary.requestAuthorization(for: .readWrite) { _ in
                                DispatchQueue.main.async { refreshStatuses() }
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
        .navigationTitle("Разрешения")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            refreshStatuses()
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
            refreshStatuses()
        }
    }

    @ViewBuilder
    private func permissionRow(
        icon: String,
        colors: [Color],
        title: String,
        description: String,
        isGranted: Bool,
        isDenied: Bool,
        onAction: @escaping () -> Void
    ) -> some View {
        HStack(spacing: 12) {
            FluxSettingsIconBadge(icon: icon, colors: colors)
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                Text(description)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 8)
            if isGranted {
                Label("Выдано", systemImage: "checkmark.circle.fill")
                    .font(.caption.bold())
                    .foregroundStyle(.green)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(Color.green.opacity(0.14), in: Capsule())
            } else {
                Button(isDenied ? "Настройки" : "Разрешить") {
                    onAction()
                }
                .font(.caption.bold())
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(isDenied ? Color.orange.opacity(0.16) : palette.primary, in: Capsule())
                .foregroundStyle(isDenied ? Color.orange : Color.white)
                .buttonStyle(.plain)
            }
        }
        .padding(14)
        .fluxCard(cornerRadius: 18)
    }

    private func refreshStatuses() {
        cameraStatus = AVCaptureDevice.authorizationStatus(for: .video)
        micStatus = AVCaptureDevice.authorizationStatus(for: .audio)
        contactsStatus = CNContactStore.authorizationStatus(for: .contacts)
        photosStatus = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        locationRequester.refresh()
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            DispatchQueue.main.async {
                notifStatus = settings.authorizationStatus
            }
        }
    }

    private func requestAllCore() {
        Task {
            if cameraStatus == .notDetermined {
                _ = await AVCaptureDevice.requestAccess(for: .video)
            }
            if micStatus == .notDetermined {
                _ = await AVCaptureDevice.requestAccess(for: .audio)
            }
            if notifStatus == .notDetermined {
                _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound])
            }
            if contactsStatus == .notDetermined {
                _ = try? await CNContactStore().requestAccess(for: .contacts)
            }
            if photosStatus == .notDetermined {
                _ = await PHPhotoLibrary.requestAuthorization(for: .readWrite)
            }
            await MainActor.run {
                if locationRequester.status == .notDetermined {
                    locationRequester.requestWhenInUse()
                }
                refreshStatuses()
            }
        }
    }

    private func openSystemSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        }
    }
}
