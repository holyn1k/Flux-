import SwiftUI
import UIKit
import MapKit
import CoreLocation
import Contacts
import AVFoundation
import FluxShared

// MARK: - Multi-Account Slot Model & Manager (iOS Native Style)

struct FluxAccountSlot: Identifiable, Codable, Hashable {
    let id: String
    var userId: Int64
    var displayName: String
    var phone: String
    var username: String
    var avatarUrl: String?
}

struct FluxAccountsManagerView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette

    var body: some View {
        List {
            Section {
                ForEach(maxClient.accountSlots) { slot in
                    let isCurrent = slot.id == maxClient.activeAccountSlotId
                    Button {
                        if !isCurrent {
                            maxClient.switchAccount(slotId: slot.id)
                            dismiss()
                        }
                    } label: {
                        HStack(spacing: 12) {
                            FluxAvatarView(
                                urlString: slot.avatarUrl,
                                initials: String(slot.displayName.prefix(1)).isEmpty ? "F" : String(slot.displayName.prefix(1)),
                                size: 46,
                                palette: palette,
                                isOnline: isCurrent
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                Text(slot.displayName.isEmpty ? "Аккаунт MAX" : slot.displayName)
                                    .font(.subheadline.bold())
                                    .foregroundStyle(.primary)
                                let meta = [
                                    slot.phone.isEmpty ? nil : slot.phone,
                                    slot.username.isEmpty ? nil : "@\(slot.username)"
                                ].compactMap { $0 }.joined(separator: " • ")
                                if !meta.isEmpty {
                                    Text(meta)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            if isCurrent {
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.title3)
                                    .foregroundStyle(palette.primary)
                            }
                        }
                        .padding(.vertical, 3)
                    }
                    .swipeActions(edge: .trailing) {
                        if !isCurrent && maxClient.accountSlots.count > 1 {
                            Button(role: .destructive) {
                                maxClient.removeAccountSlot(slot.id)
                            } label: {
                                Label("Удалить", systemImage: "trash")
                            }
                        }
                    }
                }
            } header: {
                Text("Аккаунты MAX")
            } footer: {
                Text("Переключайтесь между несколькими аккаунтами MAX мгновенно без повторного входа.")
            }

            Section {
                Button {
                    maxClient.addNewAccountSlot()
                    dismiss()
                } label: {
                    Label("Добавить аккаунт MAX", systemImage: "person.badge.plus")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.primary)
                }
            }
        }
        .listStyle(.insetGrouped)
        .navigationTitle("Аккаунты")
        .navigationBarTitleDisplayMode(.inline)
    }
}

// MARK: - Archived Chats Screen (Telegram iOS Style)

struct FluxArchivedChatsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette

    private var archivedChats: [FluxChatItem] {
        maxClient.chats.filter { $0.isArchived }
    }

    var body: some View {
        Group {
            if archivedChats.isEmpty {
                VStack(spacing: 12) {
                    Image(systemName: "archivebox")
                        .font(.system(size: 46))
                        .foregroundStyle(.secondary.opacity(0.7))
                    Text("Архив пуст")
                        .font(.headline)
                    Text("Свайпните или зажмите любой чат, чтобы переместить его в архив.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 36)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(.systemGroupedBackground).ignoresSafeArea())
            } else {
                List {
                    ForEach(archivedChats) { chat in
                        NavigationLink(value: chat) {
                            HStack(spacing: 12) {
                                FluxAvatarView(
                                    urlString: chat.avatarUrl,
                                    initials: chat.initials,
                                    size: 48,
                                    palette: palette,
                                    isOnline: chat.isOnline
                                )
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack {
                                        Text(chat.title)
                                            .font(.subheadline.bold())
                                            .lineLimit(1)
                                        Spacer()
                                        if chat.lastTimestamp > 0 {
                                            Text(formatUnixTime(chat.lastTimestamp))
                                                .font(.caption2)
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    HStack {
                                        Text(chat.lastMessage.isEmpty ? " " : chat.lastMessage)
                                            .font(.subheadline)
                                            .foregroundStyle(.secondary)
                                            .lineLimit(1)
                                        Spacer()
                                        if chat.unreadCount > 0 {
                                            Text("\(chat.unreadCount)")
                                                .font(.caption2.bold())
                                                .padding(.horizontal, 7)
                                                .padding(.vertical, 2)
                                                .background(Color.secondary.opacity(0.35), in: Capsule())
                                                .foregroundStyle(.white)
                                        }
                                    }
                                }
                            }
                            .padding(.vertical, 2)
                        }
                        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                            Button {
                                maxClient.toggleArchive(chatId: chat.id, archived: false)
                            } label: {
                                Label("Вернуть", systemImage: "tray.and.arrow.up.fill")
                            }
                            .tint(palette.primary)
                        }
                    }
                }
                .listStyle(.insetGrouped)
            }
        }
        .navigationTitle("Архив")
        .navigationBarTitleDisplayMode(.inline)
    }
}

// MARK: - Interactive Location Picker Sheet (MapKit + CLLocationManager)

final class FluxOneShotLocationManager: NSObject, ObservableObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    @Published var coordinate = CLLocationCoordinate2D(latitude: 55.751244, longitude: 37.618423)
    @Published var hasFix = false
    @Published var accuracy: Double = 15.0

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    func request() {
        DispatchQueue.main.async {
            self.hasFix = false
        }
        if manager.authorizationStatus == .notDetermined {
            manager.requestWhenInUseAuthorization()
        }
        manager.requestLocation()
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { return }
        DispatchQueue.main.async {
            self.coordinate = loc.coordinate
            self.accuracy = max(5.0, loc.horizontalAccuracy)
            self.hasFix = true
        }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}

struct FluxLocationPickerSheet: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var locator = FluxOneShotLocationManager()
    let palette: FluxPalette
    let onSend: (Double, Double, Double) -> Void
    var onSendLive: ((Double, Double, Int, Double, String) -> Void)? = nil

    @State private var mode = 0 // 0 = static point, 1 = live location
    @State private var liveMinutes = 60
    @State private var resolvedAddress = ""
    @State private var geocodeTask: Task<Void, Never>? = nil
    @State private var region = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 55.751244, longitude: 37.618423),
        span: MKCoordinateSpan(latitudeDelta: 0.012, longitudeDelta: 0.012)
    )

    private let liveOptions: [(Int, String)] = [
        (15, "15 мин"),
        (60, "1 час"),
        (480, "8 часов")
    ]

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ZStack {
                    Map(coordinateRegion: $region, showsUserLocation: true)
                        .ignoresSafeArea(edges: .horizontal)

                    // Center pin crosshair (Telegram iOS style)
                    VStack(spacing: 0) {
                        Image(systemName: mode == 1 ? "dot.radiowaves.left.and.right" : "mappin.circle.fill")
                            .font(.system(size: mode == 1 ? 26 : 36))
                            .foregroundStyle(mode == 1 ? .white : palette.primary)
                            .frame(width: mode == 1 ? 42 : nil, height: mode == 1 ? 42 : nil)
                            .background(
                                Circle()
                                    .fill(mode == 1 ? Color.green : Color.white)
                                    .frame(width: mode == 1 ? 42 : 24, height: mode == 1 ? 42 : 24)
                            )
                            .shadow(color: .black.opacity(0.25), radius: 5, y: 3)
                        Circle()
                            .fill(Color.black.opacity(0.28))
                            .frame(width: 8, height: 4)
                    }
                    .offset(y: -18)

                    VStack {
                        Spacer()
                        HStack {
                            Spacer()
                            Button {
                                locator.request()
                            } label: {
                                Image(systemName: "location.fill")
                                    .font(.headline)
                                    .foregroundStyle(palette.primary)
                                    .frame(width: 44, height: 44)
                                    .background(.regularMaterial, in: Circle())
                                    .shadow(color: .black.opacity(0.15), radius: 6, y: 2)
                            }
                            .padding(14)
                        }
                    }
                }
                .frame(maxHeight: .infinity)

                VStack(spacing: 12) {
                    if onSendLive != nil {
                        Picker("Режим", selection: $mode) {
                            Text("Точка на карте").tag(0)
                            Text("Живая геолокация").tag(1)
                        }
                        .pickerStyle(.segmented)
                    }

                    if mode == 1 {
                        HStack(spacing: 8) {
                            ForEach(liveOptions, id: \.0) { mins, title in
                                Button {
                                    liveMinutes = mins
                                } label: {
                                    Text(title)
                                        .font(.caption.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 8)
                                        .background(
                                            liveMinutes == mins ? Color.green : Color(.secondarySystemBackground),
                                            in: Capsule()
                                        )
                                        .foregroundStyle(liveMinutes == mins ? Color.white : Color.primary)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    HStack(spacing: 10) {
                        ZStack {
                            Circle()
                                .fill((mode == 1 ? Color.green : palette.primary).opacity(0.15))
                                .frame(width: 40, height: 40)
                            Image(systemName: mode == 1 ? "dot.radiowaves.left.and.right" : "mappin.and.ellipse")
                                .foregroundStyle(mode == 1 ? Color.green : palette.primary)
                        }
                        VStack(alignment: .leading, spacing: 2) {
                            Text(resolvedAddress.isEmpty ? (mode == 1 ? "Трансляция местоположения" : "Выбранная точка") : resolvedAddress)
                                .font(.subheadline.bold())
                                .lineLimit(2)
                            Text(String(format: "%.5f, %.5f", region.center.latitude, region.center.longitude))
                                .font(.caption.monospaced())
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }

                    Button {
                        if mode == 1, let onSendLive {
                            onSendLive(
                                region.center.latitude,
                                region.center.longitude,
                                liveMinutes,
                                locator.accuracy,
                                resolvedAddress
                            )
                        } else {
                            onSend(region.center.latitude, region.center.longitude, locator.accuracy)
                        }
                        dismiss()
                    } label: {
                        Label(
                            mode == 1 ? "Делиться геопозицией (\(liveOptions.first(where: { $0.0 == liveMinutes })?.1 ?? "\(liveMinutes) мин"))" : "Отправить эту геопозицию",
                            systemImage: mode == 1 ? "dot.radiowaves.left.and.right" : "paperplane.fill"
                        )
                        .font(.subheadline.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(mode == 1 ? Color.green : palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .foregroundStyle(.white)
                    }
                }
                .padding(16)
                .background(.ultraThinMaterial)
            }
            .navigationTitle("Геолокация")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                }
            }
            .onAppear {
                locator.request()
                scheduleReverseGeocode(lat: region.center.latitude, lon: region.center.longitude)
            }
            .onChange(of: locator.hasFix) { fixed in
                if fixed {
                    withAnimation {
                        region.center = locator.coordinate
                    }
                    scheduleReverseGeocode(lat: locator.coordinate.latitude, lon: locator.coordinate.longitude)
                }
            }
            .onChange(of: region.center.latitude) { _ in
                scheduleReverseGeocode(lat: region.center.latitude, lon: region.center.longitude)
            }
            .onChange(of: region.center.longitude) { _ in
                scheduleReverseGeocode(lat: region.center.latitude, lon: region.center.longitude)
            }
        }
    }

    private func scheduleReverseGeocode(lat: Double, lon: Double) {
        geocodeTask?.cancel()
        geocodeTask = Task {
            try? await Task.sleep(nanoseconds: 450_000_000)
            guard !Task.isCancelled else { return }
            let loc = CLLocation(latitude: lat, longitude: lon)
            if let placemark = try? await CLGeocoder().reverseGeocodeLocation(loc).first {
                let parts = [
                    placemark.thoroughfare,
                    placemark.subThoroughfare,
                    placemark.locality
                ].compactMap { $0 }.filter { !$0.isEmpty }
                let text = parts.joined(separator: ", ")
                if !Task.isCancelled && !text.isEmpty {
                    await MainActor.run {
                        resolvedAddress = text
                    }
                }
            }
        }
    }
}

// MARK: - Poll Creator Sheet (Telegram iOS Style)

struct FluxPollCreatorSheet: View {
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onCreate: (String, [String], Bool, Bool) -> Void

    @State private var question = ""
    @State private var options: [String] = ["", ""]
    @State private var isAnonymous = true
    @State private var allowMultiple = false

    private var validOptions: [String] {
        options.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
    }

    private var canSubmit: Bool {
        !question.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && validOptions.count >= 2
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Вопрос") {
                    TextField("Задайте вопрос…", text: $question, axis: .vertical)
                        .lineLimit(1...3)
                }

                Section("Варианты ответа") {
                    ForEach(options.indices, id: \.self) { idx in
                        HStack {
                            TextField("Вариант \(idx + 1)", text: $options[idx])
                            if options.count > 2 {
                                Button(role: .destructive) {
                                    options.remove(at: idx)
                                } label: {
                                    Image(systemName: "minus.circle.fill")
                                        .foregroundStyle(.red)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    if options.count < 8 {
                        Button {
                            options.append("")
                        } label: {
                            Label("Добавить вариант", systemImage: "plus.circle.fill")
                                .foregroundStyle(palette.primary)
                        }
                    }
                }

                Section("Параметры") {
                    Toggle("Анонимное голосование", isOn: $isAnonymous)
                        .tint(palette.primary)
                    Toggle("Выбор нескольких вариантов", isOn: $allowMultiple)
                        .tint(palette.primary)
                }
            }
            .navigationTitle("Новый опрос")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Создать") {
                        onCreate(question.trimmingCharacters(in: .whitespacesAndNewlines), validOptions, isAnonymous, allowMultiple)
                        dismiss()
                    }
                    .bold()
                    .disabled(!canSubmit)
                }
            }
        }
    }
}

// MARK: - Phone Contacts Sync & Contact Picker Sheet (CNContactStore + MAX Contacts)

struct FluxPhoneContactEntry: Identifiable, Hashable {
    let id: String
    let firstName: String
    let lastName: String
    let phone: String

    var fullName: String {
        let joined = [firstName, lastName].filter { !$0.isEmpty }.joined(separator: " ")
        return joined.isEmpty ? phone : joined
    }
}

final class FluxPhoneContactsLoader {
    static func fetch(completion: @escaping ([FluxPhoneContactEntry], Bool) -> Void) {
        let store = CNContactStore()
        store.requestAccess(for: .contacts) { granted, _ in
            guard granted else {
                DispatchQueue.main.async { completion([], false) }
                return
            }
            DispatchQueue.global(qos: .userInitiated).async {
                let keys: [CNKeyDescriptor] = [
                    CNContactGivenNameKey as CNKeyDescriptor,
                    CNContactFamilyNameKey as CNKeyDescriptor,
                    CNContactPhoneNumbersKey as CNKeyDescriptor
                ]
                var result: [FluxPhoneContactEntry] = []
                let req = CNContactFetchRequest(keysToFetch: keys)
                req.sortOrder = .givenName
                try? store.enumerateContacts(with: req) { contact, _ in
                    guard let phone = contact.phoneNumbers.first?.value.stringValue, !phone.isEmpty else { return }
                    result.append(
                        FluxPhoneContactEntry(
                            id: contact.identifier,
                            firstName: contact.givenName,
                            lastName: contact.familyName,
                            phone: phone
                        )
                    )
                }
                DispatchQueue.main.async {
                    completion(result, true)
                }
            }
        }
    }
}

struct FluxContactPickerSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onSendContact: (Int64, String, String, String) -> Void

    @State private var tab = 0
    @State private var query = ""
    @State private var phoneContacts: [FluxPhoneContactEntry] = []
    @State private var permissionDenied = false
    @State private var isLoadingPhone = false

    private var filteredMax: [FluxUserItem] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return maxClient.contacts }
        return maxClient.contacts.filter {
            $0.fullName.lowercased().contains(q) || $0.phone.lowercased().contains(q) || $0.username.lowercased().contains(q)
        }
    }

    private var filteredPhone: [FluxPhoneContactEntry] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return phoneContacts }
        return phoneContacts.filter {
            $0.fullName.lowercased().contains(q) || $0.phone.lowercased().contains(q)
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("", selection: $tab) {
                    Text("Контакты MAX").tag(0)
                    Text("Телефонная книга").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)

                List {
                    if tab == 0 {
                        if filteredMax.isEmpty {
                            Text("Нет контактов MAX")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        } else {
                            ForEach(filteredMax) { user in
                                Button {
                                    onSendContact(user.id, user.firstName, user.lastName, user.phone)
                                    dismiss()
                                } label: {
                                    HStack(spacing: 12) {
                                        FluxAvatarView(urlString: user.avatarUrl, initials: String(user.fullName.prefix(1)), size: 40, palette: palette, isOnline: user.isOnline)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(user.fullName).font(.subheadline.bold()).foregroundStyle(.primary)
                                            if !user.phone.isEmpty {
                                                Text(user.phone).font(.caption).foregroundStyle(.secondary)
                                            }
                                        }
                                        Spacer()
                                        Image(systemName: "paperplane.circle.fill")
                                            .font(.title3)
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                            }
                        }
                    } else {
                        if isLoadingPhone {
                            HStack {
                                ProgressView()
                                Text("Загрузка контактов iPhone…").font(.caption).foregroundStyle(.secondary)
                            }
                        } else if permissionDenied {
                            Text("Разрешите доступ к контактам в Настройках iPhone.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        } else if filteredPhone.isEmpty {
                            Text("Контакты с номерами не найдены")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        } else {
                            ForEach(filteredPhone) { c in
                                Button {
                                    onSendContact(0, c.firstName, c.lastName, c.phone)
                                    dismiss()
                                } label: {
                                    HStack(spacing: 12) {
                                        FluxAvatarView(urlString: nil, initials: String(c.fullName.prefix(1)), size: 40, palette: palette)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(c.fullName).font(.subheadline.bold()).foregroundStyle(.primary)
                                            Text(c.phone).font(.caption).foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        Image(systemName: "paperplane.circle.fill")
                                            .font(.title3)
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                .listStyle(.insetGrouped)
            }
            .searchable(text: $query, prompt: "Поиск контакта")
            .navigationTitle("Отправить контакт")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                }
            }
            .onChange(of: tab) { newTab in
                if newTab == 1 && phoneContacts.isEmpty && !permissionDenied {
                    isLoadingPhone = true
                    FluxPhoneContactsLoader.fetch { list, ok in
                        isLoadingPhone = false
                        permissionDenied = !ok
                        phoneContacts = list
                    }
                }
            }
        }
    }
}

struct FluxPhoneContactsSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onOpenChat: (FluxChatItem) -> Void

    @State private var tab = 0
    @State private var query = ""
    @State private var phoneContacts: [FluxPhoneContactEntry] = []
    @State private var permissionDenied = false
    @State private var isLoading = false
    @State private var statusBanner: String? = nil

    private var filteredMax: [FluxUserItem] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return maxClient.contacts }
        return maxClient.contacts.filter { $0.fullName.lowercased().contains(q) || $0.phone.lowercased().contains(q) }
    }

    private var filteredPhone: [FluxPhoneContactEntry] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return phoneContacts }
        return phoneContacts.filter { $0.fullName.lowercased().contains(q) || $0.phone.lowercased().contains(q) }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("", selection: $tab) {
                    Text("В MAX (\(maxClient.contacts.count))").tag(0)
                    Text("Из iPhone").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)

                if let statusBanner {
                    Text(statusBanner)
                        .font(.caption.bold())
                        .foregroundStyle(palette.primary)
                        .padding(.vertical, 6)
                }

                List {
                    if tab == 0 {
                        ForEach(filteredMax) { user in
                            Button {
                                Task {
                                    if let cid = await maxClient.openOrCreateDialog(userId: user.id) {
                                        let chat = maxClient.chats.first(where: { $0.id == cid }) ?? FluxChatItem(
                                            id: cid, title: user.fullName, lastMessage: "", lastTimestamp: 0,
                                            unreadCount: 0, isPinned: false, isMuted: false, isGroup: false,
                                            isChannel: false, isBot: false, isSaved: false, isLastOutgoing: false,
                                            isLastRead: false, typingText: nil, avatarUrl: user.avatarUrl,
                                            peerUserId: user.id, isOnline: user.isOnline, isVerified: user.isVerified,
                                            memberCount: 2
                                        )
                                        dismiss()
                                        onOpenChat(chat)
                                    }
                                }
                            } label: {
                                HStack(spacing: 12) {
                                    FluxAvatarView(urlString: user.avatarUrl, initials: String(user.fullName.prefix(1)), size: 42, palette: palette, isOnline: user.isOnline)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(user.fullName).font(.subheadline.bold()).foregroundStyle(.primary)
                                        Text(user.isOnline ? "В сети" : (user.username.isEmpty ? user.phone : "@\(user.username)"))
                                            .font(.caption)
                                            .foregroundStyle(user.isOnline ? palette.primary : .secondary)
                                    }
                                    Spacer()
                                    Image(systemName: "bubble.left.fill")
                                        .foregroundStyle(palette.primary)
                                }
                            }
                        }
                    } else {
                        if isLoading {
                            ProgressView("Читаем контакты iPhone…")
                        } else if permissionDenied {
                            Text("Разрешите доступ к контактам в Настройках iPhone, чтобы находить друзей в MAX.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        } else {
                            ForEach(filteredPhone) { c in
                                Button {
                                    statusBanner = "Ищем \(c.fullName) в MAX…"
                                    Task {
                                        if let found = await maxClient.findUserByPhone(c.phone),
                                           let cid = await maxClient.openOrCreateDialog(userId: found.id) {
                                            let chat = maxClient.chats.first(where: { $0.id == cid }) ?? FluxChatItem(
                                                id: cid, title: found.fullName, lastMessage: "", lastTimestamp: 0,
                                                unreadCount: 0, isPinned: false, isMuted: false, isGroup: false,
                                                isChannel: false, isBot: false, isSaved: false, isLastOutgoing: false,
                                                isLastRead: false, typingText: nil, avatarUrl: found.avatarUrl,
                                                peerUserId: found.id, isOnline: found.isOnline, isVerified: found.isVerified,
                                                memberCount: 2
                                            )
                                            dismiss()
                                            onOpenChat(chat)
                                        } else {
                                            statusBanner = "\(c.fullName) не найден в MAX"
                                        }
                                    }
                                } label: {
                                    HStack(spacing: 12) {
                                        FluxAvatarView(urlString: nil, initials: String(c.fullName.prefix(1)), size: 40, palette: palette)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(c.fullName).font(.subheadline.bold()).foregroundStyle(.primary)
                                            Text(c.phone).font(.caption).foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        Text("Найти")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 5)
                                            .background(palette.primary.opacity(0.14), in: Capsule())
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                .listStyle(.insetGrouped)
            }
            .searchable(text: $query, prompt: "Имя или номер телефона")
            .navigationTitle("Контакты")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
            .onChange(of: tab) { newTab in
                if newTab == 1 && phoneContacts.isEmpty && !permissionDenied {
                    isLoading = true
                    FluxPhoneContactsLoader.fetch { list, ok in
                        isLoading = false
                        permissionDenied = !ok
                        phoneContacts = list
                    }
                }
            }
        }
    }
}

// MARK: - Live Camera QR Code Scanner (AVCaptureSession)

private struct FluxQrCameraRepresentable: UIViewControllerRepresentable {
    @Binding var isTorchOn: Bool
    let onDetected: (String) -> Void

    func makeUIViewController(context: Context) -> FluxQrCameraController {
        let vc = FluxQrCameraController()
        vc.onDetected = onDetected
        return vc
    }

    func updateUIViewController(_ uiViewController: FluxQrCameraController, context: Context) {
        uiViewController.setTorch(isTorchOn)
    }
}

private final class FluxQrCameraController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    private let session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer?
    private var didEmit = false
    var onDetected: ((String) -> Void)?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black

        guard let device = AVCaptureDevice.default(for: .video),
              let input = try? AVCaptureDeviceInput(device: device),
              session.canAddInput(input) else { return }

        session.addInput(input)
        let output = AVCaptureMetadataOutput()
        if session.canAddOutput(output) {
            session.addOutput(output)
            output.setMetadataObjectsDelegate(self, queue: .main)
            output.metadataObjectTypes = [.qr]
        }

        let preview = AVCaptureVideoPreviewLayer(session: session)
        preview.videoGravity = .resizeAspectFill
        preview.frame = view.bounds
        view.layer.addSublayer(preview)
        previewLayer = preview

        DispatchQueue.global(qos: .userInitiated).async { [weak self] in
            self?.session.startRunning()
        }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.bounds
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        setTorch(false)
        DispatchQueue.global(qos: .userInitiated).async { [weak self] in
            self?.session.stopRunning()
        }
    }

    func setTorch(_ on: Bool) {
        guard let device = AVCaptureDevice.default(for: .video), device.hasTorch else { return }
        try? device.lockForConfiguration()
        device.torchMode = on ? .on : .off
        device.unlockForConfiguration()
    }

    func metadataOutput(
        _ output: AVCaptureMetadataOutput,
        didOutput metadataObjects: [AVMetadataObject],
        from connection: AVCaptureConnection
    ) {
        guard !didEmit,
              let obj = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
              let str = obj.stringValue, !str.isEmpty else { return }
        didEmit = true
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        onDetected?(str)
    }
}

struct FluxQrScannerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onScanned: (String) -> Void
    @State private var torchOn = false

    var body: some View {
        ZStack {
            FluxQrCameraRepresentable(isTorchOn: $torchOn) { value in
                onScanned(value)
                dismiss()
            }
            .ignoresSafeArea()

            VStack {
                HStack {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.headline.bold())
                            .foregroundStyle(.white)
                            .frame(width: 40, height: 40)
                            .background(.ultraThinMaterial, in: Circle())
                    }
                    Spacer()
                    Button {
                        torchOn.toggle()
                    } label: {
                        Image(systemName: torchOn ? "flashlight.on.fill" : "flashlight.off.fill")
                            .font(.headline)
                            .foregroundStyle(torchOn ? .yellow : .white)
                            .frame(width: 40, height: 40)
                            .background(.ultraThinMaterial, in: Circle())
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)

                Spacer()

                RoundedRectangle(cornerRadius: 28, style: .continuous)
                    .strokeBorder(palette.primary, lineWidth: 3)
                    .frame(width: 240, height: 240)
                    .shadow(color: palette.primary.opacity(0.6), radius: 12)

                Text("Наведите камеру на QR-код MAX")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(0.55), in: Capsule())
                    .padding(.top, 20)

                Spacer()
            }
        }
    }
}

// MARK: - Message Bubble Cards for Location & Contact Attachments

struct FluxLocationMessageCard: View {
    let lat: Double
    let lon: Double
    let isOutgoing: Bool
    let palette: FluxPalette
    var isLive: Bool = false
    var liveExpiresAtSec: Int64 = 0
    var address: String = ""
    var onOpenMap: (() -> Void)? = nil
    @Environment(\.openURL) private var openURL

    private var isLiveActive: Bool {
        guard isLive else { return false }
        let now = Int64(Date().timeIntervalSince1970)
        return liveExpiresAtSec == 0 || liveExpiresAtSec > now
    }

    private var liveBadgeText: String {
        let now = Int64(Date().timeIntervalSince1970)
        let remMin = max(1, (liveExpiresAtSec - now) / 60)
        return liveExpiresAtSec > now ? "LIVE • \(remMin) мин" : "LIVE"
    }

    var body: some View {
        Button {
            if let onOpenMap {
                onOpenMap()
            } else if let url = URL(string: "http://maps.apple.com/?ll=\(lat),\(lon)&q=MAX%20Location") {
                openURL(url)
            }
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                ZStack(alignment: .topLeading) {
                    ZStack {
                        LinearGradient(
                            colors: isLiveActive
                                ? [Color.green.opacity(isOutgoing ? 0.36 : 0.22), Color.teal.opacity(isOutgoing ? 0.24 : 0.14)]
                                : (isOutgoing
                                    ? [Color.white.opacity(0.22), Color.white.opacity(0.10)]
                                    : [palette.primary.opacity(0.18), palette.secondary.opacity(0.12)]),
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                        .frame(width: 224, height: 112)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                        VStack(spacing: 4) {
                            Image(systemName: isLiveActive ? "dot.radiowaves.left.and.right" : "mappin.circle.fill")
                                .font(.system(size: isLiveActive ? 28 : 32))
                                .foregroundStyle(isLiveActive ? Color.green : (isOutgoing ? .white : palette.primary))
                            Text(isLiveActive ? "Живая геопозиция" : "Открыть на карте")
                                .font(.caption.bold())
                                .foregroundStyle(isOutgoing ? .white : .primary)
                        }
                    }

                    if isLiveActive {
                        HStack(spacing: 4) {
                            Circle()
                                .fill(Color.white)
                                .frame(width: 6, height: 6)
                            Text(liveBadgeText)
                                .font(.caption2.bold())
                                .foregroundStyle(.white)
                        }
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(Color.green, in: Capsule())
                        .padding(8)
                    }
                }

                if !address.isEmpty {
                    Text(address)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(isOutgoing ? Color.white.opacity(0.95) : .primary)
                        .lineLimit(2)
                        .frame(maxWidth: 224, alignment: .leading)
                }

                Text(String(format: "📍 %.5f, %.5f", lat, lon))
                    .font(.caption2.monospaced())
                    .foregroundStyle(isOutgoing ? Color.white.opacity(0.85) : .secondary)
            }
        }
        .buttonStyle(.plain)
    }
}

struct FluxContactMessageCard: View {
    let name: String
    let phone: String
    let userId: Int64
    let isOutgoing: Bool
    let palette: FluxPalette
    var onOpenUser: ((Int64) -> Void)? = nil

    var body: some View {
        HStack(spacing: 10) {
            Circle()
                .fill(isOutgoing ? Color.white.opacity(0.24) : palette.primary.opacity(0.16))
                .frame(width: 42, height: 42)
                .overlay(
                    Image(systemName: "person.crop.circle.fill")
                        .font(.title3)
                        .foregroundStyle(isOutgoing ? .white : palette.primary)
                )

            VStack(alignment: .leading, spacing: 2) {
                Text(name.isEmpty ? "Контакт" : name)
                    .font(.subheadline.bold())
                    .foregroundStyle(isOutgoing ? .white : .primary)
                if !phone.isEmpty {
                    Text(phone)
                        .font(.caption)
                        .foregroundStyle(isOutgoing ? Color.white.opacity(0.82) : .secondary)
                }
            }

            if userId > 0, let onOpenUser {
                Spacer(minLength: 6)
                Button {
                    onOpenUser(userId)
                } label: {
                    Image(systemName: "bubble.left.fill")
                        .font(.caption.bold())
                        .padding(8)
                        .background(isOutgoing ? Color.white.opacity(0.24) : palette.primary.opacity(0.16), in: Circle())
                        .foregroundStyle(isOutgoing ? .white : palette.primary)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.vertical, 4)
        .frame(minWidth: 190, alignment: .leading)
    }
}
