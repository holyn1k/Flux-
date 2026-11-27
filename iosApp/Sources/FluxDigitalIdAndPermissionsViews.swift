import SwiftUI
import UIKit
import AVFoundation
import Photos
import Contacts
import CoreLocation
import UserNotifications
import CoreImage.CIFilterBuiltins
import FluxShared

// MARK: - Flux v1.3 Digital ID Screen (iOS)

struct FluxDigitalIdView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette
    var onOpenChat: (FluxChatItem) -> Void = { _ in }

    @State private var idLookupQuery: String = ""
    @State private var isSearchingId: Bool = false
    @State private var foundUser: FluxUserItem? = nil
    @State private var lookupMessage: String? = nil
    @State private var copiedFeedback: Bool = false
    @State private var brightnessBoosted: Bool = false
    @State private var savedBrightness: CGFloat = UIScreen.main.brightness
    @State private var showShareSheet: Bool = false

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

    private var digitalIdLink: String {
        "flux://id/\(userId)"
    }

    private var shareText: String {
        "Мой цифровой ID в MAX (Flux): \(userId)\n\(digitalIdLink)"
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                // Digital ID Pass Card
                VStack(spacing: 14) {
                    HStack(spacing: 12) {
                        FluxAvatarView(
                            urlString: maxClient.me.avatarUrl,
                            initials: String(maxClient.me.firstName.prefix(1)).ifEmpty("F"),
                            size: 62,
                            palette: palette,
                            isOnline: true
                        )
                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 5) {
                                Text(maxClient.me.fullName)
                                    .font(.headline.bold())
                                    .lineLimit(1)
                                if maxClient.me.isVerified {
                                    FluxVerifiedBadgeView(size: 14)
                                }
                                FluxBadgeView(
                                    userId: maxClient.me.id,
                                    displayName: maxClient.me.fullName,
                                    size: 16,
                                    palette: palette
                                )
                            }
                            if !maxClient.me.username.isEmpty {
                                Text("@\(maxClient.me.username)")
                                    .font(.caption.weight(.medium))
                                    .foregroundStyle(palette.primary)
                            } else if !maxClient.me.phone.isEmpty {
                                Text(maxClient.me.phone)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Text("Цифровой паспорт MAX")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }

                    // Highlighted Numeric ID Pill
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("ЦИФРОВОЙ ID")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.secondary)
                            Text(userId > 0 ? "ID: \(formattedId)" : "Не получен")
                                .font(.title2.monospacedDigit().bold())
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
                    .padding(14)
                    .background(palette.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 16, style: .continuous))

                    // Scannable QR Code
                    if userId > 0, let qrImage = generateQrImage(from: digitalIdLink) {
                        VStack(spacing: 8) {
                            Image(uiImage: qrImage)
                                .interpolation(.none)
                                .resizable()
                                .scaledToFit()
                                .frame(width: 210, height: 210)
                                .padding(14)
                                .background(Color.white, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                                .shadow(color: Color.black.opacity(0.08), radius: 10, x: 0, y: 4)

                            Text(digitalIdLink)
                                .font(.caption.monospaced())
                                .foregroundStyle(.secondary)
                        }
                    }

                    // Action Buttons: Share + Max Brightness
                    HStack(spacing: 10) {
                        Button {
                            showShareSheet = true
                        } label: {
                            Label("Поделиться ID", systemImage: "square.and.arrow.up")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(palette.primary, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                .foregroundStyle(.white)
                        }
                        .buttonStyle(.plain)

                        Button {
                            toggleBrightness()
                        } label: {
                            Label(brightnessBoosted ? "Обычная" : "Яркость QR", systemImage: brightnessBoosted ? "sun.max.fill" : "sun.max")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(
                                    brightnessBoosted ? palette.primary.opacity(0.20) : Color(.secondarySystemBackground),
                                    in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                                )
                                .foregroundStyle(brightnessBoosted ? palette.primary : .primary)
                        }
                        .buttonStyle(.plain)
                    }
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
                    Text("Введите числовой ID (например 12345678, id12345678 или ссылку flux://id/...)")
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
        .onAppear {
            savedBrightness = UIScreen.main.brightness
        }
        .onDisappear {
            if brightnessBoosted {
                UIScreen.main.brightness = savedBrightness
                brightnessBoosted = false
            }
        }
        .sheet(isPresented: $showShareSheet) {
            FluxSimpleActivitySheet(items: [shareText])
        }
    }

    private func toggleBrightness() {
        if brightnessBoosted {
            UIScreen.main.brightness = savedBrightness
            brightnessBoosted = false
        } else {
            savedBrightness = UIScreen.main.brightness
            UIScreen.main.brightness = 1.0
            brightnessBoosted = true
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

    private func generateQrImage(from text: String) -> UIImage? {
        let ctx = CIContext()
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(text.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let scaled = output.transformed(by: CGAffineTransform(scaleX: 9, y: 9))
        guard let cg = ctx.createCGImage(scaled, from: scaled.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}

private struct FluxSimpleActivitySheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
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
