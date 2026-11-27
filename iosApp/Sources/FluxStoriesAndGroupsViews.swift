import SwiftUI
import PhotosUI

// MARK: - Story Views & Reactions Stats Sheet

struct FluxStoryStatsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let storyId: Int64
    let palette: FluxPalette
    let onLoadStats: () async -> FluxStoryStatsItem

    @State private var loading = true
    @State private var stats = FluxStoryStatsItem(storyId: 0, viewsCount: 0, reactionsCount: 0, viewers: [])

    private var groupedReactions: [(String, Int)] {
        var counts: [String: Int] = [:]
        for v in stats.viewers where !v.reactionEmoji.isEmpty {
            counts[v.reactionEmoji, default: 0] += 1
        }
        return counts.sorted { $0.value > $1.value }
    }

    var body: some View {
        NavigationStack {
            Group {
                if loading {
                    VStack {
                        Spacer()
                        ProgressView("Загрузка статистики...")
                        Spacer()
                    }
                } else {
                    List {
                        Section {
                            HStack(spacing: 12) {
                                statTile(
                                    icon: "eye.fill",
                                    count: stats.viewsCount,
                                    label: "Просмотры",
                                    tint: palette.primary
                                )
                                statTile(
                                    icon: "heart.fill",
                                    count: stats.reactionsCount,
                                    label: "Реакции",
                                    tint: .pink
                                )
                            }
                            .listRowInsets(EdgeInsets(top: 8, leading: 12, bottom: 8, trailing: 12))
                            .listRowBackground(Color.clear)

                            if !groupedReactions.isEmpty {
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 8) {
                                        ForEach(groupedReactions, id: \.0) { item in
                                            Text("\(item.0) \(item.1)")
                                                .font(.subheadline.weight(.semibold))
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 6)
                                                .background(palette.primary.opacity(0.14), in: Capsule())
                                        }
                                    }
                                    .padding(.vertical, 4)
                                }
                                .listRowBackground(Color.clear)
                            }
                        }

                        Section("Кто посмотрел (\(stats.viewers.count))") {
                            if stats.viewers.isEmpty {
                                Text("Пока нет просмотров")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            } else {
                                ForEach(stats.viewers) { viewer in
                                    HStack(spacing: 12) {
                                        FluxAvatarView(
                                            urlString: viewer.avatarUrl,
                                            initials: String(viewer.displayName.prefix(1)).uppercased(),
                                            size: 40,
                                            palette: palette
                                        )
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(viewer.displayName)
                                                .font(.subheadline.weight(.semibold))
                                                .lineLimit(1)
                                            if viewer.viewedAtSec > 0 {
                                                Text(formatUnixTime(viewer.viewedAtSec))
                                                    .font(.caption2)
                                                    .foregroundStyle(.secondary)
                                            }
                                        }
                                        Spacer()
                                        if !viewer.reactionEmoji.isEmpty {
                                            Text(viewer.reactionEmoji)
                                                .font(.title3)
                                                .padding(.horizontal, 8)
                                                .padding(.vertical, 4)
                                                .background(palette.primary.opacity(0.12), in: Capsule())
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("Статистика истории")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
            .task(id: storyId) {
                loading = true
                stats = await onLoadStats()
                loading = false
            }
        }
    }

    private func statTile(icon: String, count: Int, label: String, tint: Color) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon)
                .font(.title3)
                .foregroundStyle(tint)
                .frame(width: 36, height: 36)
                .background(tint.opacity(0.14), in: Circle())
            VStack(alignment: .leading, spacing: 2) {
                Text("\(count)")
                    .font(.title3.bold())
                Text(label)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer()
        }
        .padding(12)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 16))
    }
}

// MARK: - Edit Story Caption Sheet

struct FluxEditStorySheet: View {
    @Environment(\.dismiss) private var dismiss
    let initialCaption: String
    let palette: FluxPalette
    let onSave: (String) async -> Bool

    @State private var captionText: String
    @State private var saving = false

    init(initialCaption: String, palette: FluxPalette, onSave: @escaping (String) async -> Bool) {
        self.initialCaption = initialCaption
        self.palette = palette
        self.onSave = onSave
        _captionText = State(initialValue: initialCaption)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Подпись к истории") {
                    TextField("Введите подпись...", text: $captionText, axis: .vertical)
                        .lineLimit(3...6)
                }
            }
            .navigationTitle("Редактировать историю")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                        .disabled(saving)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(saving ? "Сохранение..." : "Сохранить") {
                        Task {
                            saving = true
                            _ = await onSave(captionText.trimmingCharacters(in: .whitespacesAndNewlines))
                            saving = false
                            dismiss()
                        }
                    }
                    .disabled(saving)
                    .foregroundStyle(palette.primary)
                }
            }
        }
    }
}

// MARK: - Granular Admin Permissions Editor Sheet

struct FluxAdminPermissionsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let member: FluxChatMemberItem
    let isChannel: Bool
    let palette: FluxPalette
    let onSave: (Bool, FluxAdminPermissionsItem) async -> Void

    @State private var perms: FluxAdminPermissionsItem
    @State private var saving = false

    init(
        member: FluxChatMemberItem,
        isChannel: Bool,
        palette: FluxPalette,
        onSave: @escaping (Bool, FluxAdminPermissionsItem) async -> Void
    ) {
        self.member = member
        self.isChannel = isChannel
        self.palette = palette
        self.onSave = onSave
        if member.permissionsBitmask != 0 {
            _perms = State(initialValue: FluxAdminPermissionsItem.fromBitmask(member.permissionsBitmask, customTitle: member.customTitle))
        } else {
            _perms = State(initialValue: FluxAdminPermissionsItem(customTitle: member.customTitle))
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack(spacing: 12) {
                        FluxAvatarView(
                            urlString: member.user.avatarUrl,
                            initials: String(member.user.fullName.prefix(1)).uppercased(),
                            size: 46,
                            palette: palette,
                            isOnline: member.user.isOnline
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text(member.user.fullName)
                                .font(.headline)
                            Text(member.isAdmin ? "Администратор" : "Участник")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    TextField("Должность (например: Модератор)", text: $perms.customTitle)
                }

                Section("Права администратора") {
                    Toggle(isChannel ? "Публикация постов" : "Публикация сообщений", isOn: $perms.canPostMessages)
                    Toggle("Удаление сообщений", isOn: $perms.canDeleteMessages)
                    Toggle("Блокировка участников", isOn: $perms.canBanUsers)
                    Toggle("Закрепление сообщений", isOn: $perms.canPinMessages)
                    Toggle("Приглашение участников", isOn: $perms.canInviteUsers)
                    Toggle("Изменение профиля чата", isOn: $perms.canChangeInfo)
                    Toggle("Добавление администраторов", isOn: $perms.canAddAdmins)
                }
                .tint(palette.primary)

                if member.isAdmin {
                    Section {
                        Button(role: .destructive) {
                            Task {
                                saving = true
                                await onSave(false, FluxAdminPermissionsItem())
                                saving = false
                                dismiss()
                            }
                        } label: {
                            HStack {
                                Spacer()
                                Label("Снять с должности администратора", systemImage: "person.badge.minus")
                                Spacer()
                            }
                        }
                        .disabled(saving)
                    }
                }
            }
            .navigationTitle("Права админа")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                        .disabled(saving)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(saving ? "..." : "Сохранить") {
                        Task {
                            saving = true
                            var clean = perms
                            clean.customTitle = String(perms.customTitle.trimmingCharacters(in: .whitespacesAndNewlines).prefix(24))
                            await onSave(true, clean)
                            saving = false
                            dismiss()
                        }
                    }
                    .disabled(saving)
                    .foregroundStyle(palette.primary)
                }
            }
        }
    }
}

// MARK: - Chat Join Requests Sheet

struct FluxChatJoinRequestsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let chatId: Int64
    let palette: FluxPalette
    let onLoadRequests: () async -> [FluxJoinRequestItem]
    let onHandleRequest: (Int64, Bool) async -> Bool

    @State private var loading = true
    @State private var requests: [FluxJoinRequestItem] = []
    @State private var busyUserId: Int64? = nil

    var body: some View {
        NavigationStack {
            Group {
                if loading {
                    VStack {
                        Spacer()
                        ProgressView("Загрузка заявок...")
                        Spacer()
                    }
                } else if requests.isEmpty {
                    VStack(spacing: 12) {
                        Spacer()
                        Image(systemName: "person.badge.clock")
                            .font(.system(size: 42))
                            .foregroundStyle(.secondary)
                        Text("Активных заявок на вступление нет")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                        Spacer()
                    }
                } else {
                    List {
                        ForEach(requests) { req in
                            VStack(alignment: .leading, spacing: 10) {
                                HStack(spacing: 12) {
                                    FluxAvatarView(
                                        urlString: req.user.avatarUrl,
                                        initials: String(req.user.fullName.prefix(1)).uppercased(),
                                        size: 42,
                                        palette: palette
                                    )
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(req.user.fullName)
                                            .font(.subheadline.bold())
                                        if !req.note.isEmpty {
                                            Text(req.note)
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                                .lineLimit(2)
                                        } else if !req.user.username.isEmpty {
                                            Text("@\(req.user.username)")
                                                .font(.caption)
                                                .foregroundStyle(palette.primary)
                                        }
                                    }
                                    Spacer()
                                    if req.requestedAtSec > 0 {
                                        Text(formatUnixTime(req.requestedAtSec))
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                HStack(spacing: 10) {
                                    Button {
                                        Task {
                                            busyUserId = req.user.id
                                            _ = await onHandleRequest(req.user.id, true)
                                            requests.removeAll { $0.user.id == req.user.id }
                                            busyUserId = nil
                                        }
                                    } label: {
                                        Label("Принять", systemImage: "checkmark")
                                            .font(.subheadline.bold())
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 8)
                                            .background(palette.primary, in: RoundedRectangle(cornerRadius: 10))
                                            .foregroundStyle(.white)
                                    }
                                    .buttonStyle(.plain)
                                    .disabled(busyUserId == req.user.id)

                                    Button {
                                        Task {
                                            busyUserId = req.user.id
                                            _ = await onHandleRequest(req.user.id, false)
                                            requests.removeAll { $0.user.id == req.user.id }
                                            busyUserId = nil
                                        }
                                    } label: {
                                        Label("Отклонить", systemImage: "xmark")
                                            .font(.subheadline.bold())
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 8)
                                            .background(Color.red.opacity(0.14), in: RoundedRectangle(cornerRadius: 10))
                                            .foregroundStyle(.red)
                                    }
                                    .buttonStyle(.plain)
                                    .disabled(busyUserId == req.user.id)
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("Заявки на вступление")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
            .task(id: chatId) {
                loading = true
                requests = await onLoadRequests()
                loading = false
            }
        }
    }
}

// MARK: - Chat Ban List Sheet

struct FluxChatBanListSheet: View {
    @Environment(\.dismiss) private var dismiss
    let chatId: Int64
    let palette: FluxPalette
    let onLoadBanned: () async -> [FluxChatMemberItem]
    let onUnbanUser: (Int64) async -> Bool

    @State private var loading = true
    @State private var banned: [FluxChatMemberItem] = []
    @State private var busyUserId: Int64? = nil

    var body: some View {
        NavigationStack {
            Group {
                if loading {
                    VStack {
                        Spacer()
                        ProgressView("Загрузка чёрного списка...")
                        Spacer()
                    }
                } else if banned.isEmpty {
                    VStack(spacing: 12) {
                        Spacer()
                        Image(systemName: "hand.raised.slash")
                            .font(.system(size: 42))
                            .foregroundStyle(.secondary)
                        Text("В чёрном списке чата никого нет")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                        Spacer()
                    }
                } else {
                    List {
                        ForEach(banned) { member in
                            HStack(spacing: 12) {
                                FluxAvatarView(
                                    urlString: member.user.avatarUrl,
                                    initials: String(member.user.fullName.prefix(1)).uppercased(),
                                    size: 40,
                                    palette: palette
                                )
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(member.user.fullName)
                                        .font(.subheadline.bold())
                                    Text("Заблокирован в чате")
                                        .font(.caption2)
                                        .foregroundStyle(.red)
                                }
                                Spacer()
                                Button("Разбанить") {
                                    Task {
                                        busyUserId = member.user.id
                                        _ = await onUnbanUser(member.user.id)
                                        banned.removeAll { $0.user.id == member.user.id }
                                        busyUserId = nil
                                    }
                                }
                                .buttonStyle(.bordered)
                                .tint(palette.primary)
                                .disabled(busyUserId == member.user.id)
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("Чёрный список чата")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
            .task(id: chatId) {
                loading = true
                banned = await onLoadBanned()
                loading = false
            }
        }
    }
}

// MARK: - Unified Create Group / Channel Wizard Sheet

struct FluxCreateGroupChannelWizardSheet: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette
    var initialIsChannel: Bool = false
    var onCreated: ((Int64) -> Void)? = nil

    @State private var isChannel: Bool
    @State private var isPublic: Bool
    @State private var title: String = ""
    @State private var chatDescription: String = ""
    @State private var publicSlug: String = ""
    @State private var searchQuery: String = ""
    @State private var selectedMemberIds: Set<Int64> = []
    @State private var avatarPickerItem: PhotosPickerItem? = nil
    @State private var avatarData: Data? = nil
    @State private var creating: Bool = false
    @State private var errorMessage: String? = nil

    init(palette: FluxPalette, initialIsChannel: Bool = false, onCreated: ((Int64) -> Void)? = nil) {
        self.palette = palette
        self.initialIsChannel = initialIsChannel
        self.onCreated = onCreated
        _isChannel = State(initialValue: initialIsChannel)
        _isPublic = State(initialValue: initialIsChannel)
    }

    private var filteredContacts: [FluxUserItem] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return maxClient.contacts }
        return maxClient.contacts.filter {
            $0.fullName.lowercased().contains(q) ||
                $0.username.lowercased().contains(q) ||
                $0.phone.lowercased().contains(q)
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Формат") {
                    Picker("Тип", selection: $isChannel) {
                        Label("Группа", systemImage: "person.3.fill").tag(false)
                        Label("Канал", systemImage: "megaphone.fill").tag(true)
                    }
                    .pickerStyle(.segmented)
                }

                Section("Профиль") {
                    HStack(spacing: 14) {
                        PhotosPicker(selection: $avatarPickerItem, matching: .images) {
                            ZStack {
                                if let avatarData, let uiImage = UIImage(data: avatarData) {
                                    Image(uiImage: uiImage)
                                        .resizable()
                                        .scaledToFill()
                                        .frame(width: 64, height: 64)
                                        .clipShape(Circle())
                                } else {
                                    Circle()
                                        .fill(palette.primary.opacity(0.14))
                                        .frame(width: 64, height: 64)
                                        .overlay(
                                            Image(systemName: "camera.fill")
                                                .font(.title3)
                                                .foregroundStyle(palette.primary)
                                        )
                                }
                            }
                        }
                        .buttonStyle(.plain)

                        VStack(alignment: .leading, spacing: 8) {
                            TextField(isChannel ? "Название канала" : "Название группы", text: $title)
                                .font(.headline)
                            TextField("Описание (необязательно)", text: $chatDescription, axis: .vertical)
                                .lineLimit(2...4)
                                .font(.subheadline)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Section("Тип доступа") {
                    Picker("Доступ", selection: $isPublic) {
                        Text("Публичный").tag(true)
                        Text("Частный").tag(false)
                    }
                    .pickerStyle(.segmented)

                    if isPublic {
                        HStack(spacing: 4) {
                            Text("max.ru/")
                                .font(.subheadline.monospaced())
                                .foregroundStyle(.secondary)
                            TextField("ссылка (необязательно)", text: $publicSlug)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                        }
                    } else {
                        Text("Вступить можно только по приглашению или приватной ссылке.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }

                Section("Начальные участники (\(selectedMemberIds.count))") {
                    TextField("Поиск контактов", text: $searchQuery)

                    if !selectedMemberIds.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(Array(selectedMemberIds), id: \.self) { uid in
                                    let name = maxClient.contacts.first(where: { $0.id == uid })?.fullName ?? "ID \(uid)"
                                    Button {
                                        selectedMemberIds.remove(uid)
                                    } label: {
                                        HStack(spacing: 4) {
                                            Text(name)
                                                .font(.caption.weight(.semibold))
                                                .lineLimit(1)
                                            Image(systemName: "xmark.circle.fill")
                                                .font(.caption2)
                                        }
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(palette.primary.opacity(0.16), in: Capsule())
                                        .foregroundStyle(palette.primary)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.vertical, 2)
                        }
                    }

                    if filteredContacts.isEmpty {
                        Text("Контакты не найдены")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(filteredContacts) { contact in
                            let selected = selectedMemberIds.contains(contact.id)
                            Button {
                                if selected {
                                    selectedMemberIds.remove(contact.id)
                                } else {
                                    selectedMemberIds.insert(contact.id)
                                }
                            } label: {
                                HStack(spacing: 10) {
                                    FluxAvatarView(
                                        urlString: contact.avatarUrl,
                                        initials: String(contact.fullName.prefix(1)).uppercased(),
                                        size: 36,
                                        palette: palette,
                                        isOnline: contact.isOnline
                                    )
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(contact.fullName)
                                            .font(.subheadline.weight(.medium))
                                            .foregroundStyle(.primary)
                                        if !contact.username.isEmpty {
                                            Text("@\(contact.username)")
                                                .font(.caption2)
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    Spacer()
                                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                                        .foregroundStyle(selected ? palette.primary : .secondary)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                if let errorMessage, !errorMessage.isEmpty {
                    Section {
                        Text(errorMessage)
                            .font(.caption)
                            .foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle(isChannel ? "Создать канал" : "Создать группу")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                        .disabled(creating)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(creating ? "..." : "Создать") {
                        Task { await submitCreate() }
                    }
                    .disabled(creating || title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    .foregroundStyle(palette.primary)
                }
            }
            .onChange(of: avatarPickerItem) { newItem in
                guard let newItem else { return }
                Task {
                    if let raw = try? await newItem.loadTransferable(type: Data.self) {
                        if let img = UIImage(data: raw), let jpeg = img.jpegData(compressionQuality: 0.85) {
                            avatarData = jpeg
                        } else {
                            avatarData = raw
                        }
                    }
                }
            }
        }
    }

    private func submitCreate() async {
        creating = true
        errorMessage = nil
        let cleanSlug = publicSlug.filter { $0.isLetter || $0.isNumber || $0 == "_" }
        let createdId = await maxClient.createGroupOrChannelWizard(
            title: title.trimmingCharacters(in: .whitespacesAndNewlines),
            description: chatDescription.trimmingCharacters(in: .whitespacesAndNewlines),
            isChannel: isChannel,
            isPublic: isPublic,
            publicLink: isPublic ? cleanSlug : "",
            memberIds: Array(selectedMemberIds),
            avatarData: avatarData
        )
        creating = false
        if let createdId, createdId != 0 {
            dismiss()
            onCreated?(createdId)
        } else {
            errorMessage = "Не удалось создать \(isChannel ? "канал" : "группу"). Попробуйте ещё раз."
        }
    }
}
