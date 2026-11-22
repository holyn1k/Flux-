import Foundation
import Combine
import UIKit
import UserNotifications
import FluxShared

enum FluxAuthStage: Equatable {
    case loading
    case phoneNumber
    case verificationCode(phone: String, codeLength: Int, timeoutSeconds: Int)
    case qrCode(link: String)
    case twoFactorPassword(hint: String)
    case registration
    case ready
}

enum FluxConnectionState {
    case connecting
    case updating
    case ready
    case waitingForNetwork
}

struct FluxUserItem: Identifiable {
    let id: Int64
    let firstName: String
    let lastName: String
    let username: String
    let phone: String
    let bio: String
    let avatarUrl: String?
    let isOnline: Bool
    let isVerified: Bool

    var fullName: String {
        let joined = [firstName, lastName].filter { !$0.isEmpty }.joined(separator: " ")
        if !joined.isEmpty { return joined }
        if !username.isEmpty { return "@\(username)" }
        return "flux"
    }
}

struct FluxChatItem: Identifiable, Hashable {
    let id: Int64
    let title: String
    let lastMessage: String
    let lastTimestamp: Int64
    let unreadCount: Int
    let isPinned: Bool
    let isMuted: Bool
    let isGroup: Bool
    let isChannel: Bool
    let isBot: Bool
    let isSaved: Bool
    let isLastOutgoing: Bool
    let isLastRead: Bool
    let typingText: String?
    let avatarUrl: String?
    let peerUserId: Int64?
    let isOnline: Bool
    let isVerified: Bool
    let memberCount: Int
    var webAppUrl: String? = nil

    var initials: String {
        let parts = title.split(separator: " ").prefix(2)
        let letters = parts.compactMap { $0.first }.map { String($0).uppercased() }.joined()
        return letters.isEmpty ? "F" : letters
    }
}

struct FluxReactionItem: Hashable {
    let emoji: String
    let count: Int
    let isChosen: Bool
}

struct FluxInlineButtonItem: Hashable, Identifiable {
    let id: String
    let text: String
    let kind: String
    let payload: String
    let url: String
}

struct FluxSessionItem: Identifiable, Hashable {
    let id: Int64
    let clientName: String
    let info: String
    let location: String
    let ip: String
    let lastActiveSec: Int64
    let isCurrent: Bool
}

enum FluxTextEntityKind: Hashable {
    case bold
    case italic
    case underline
    case strikethrough
    case code
    case spoiler
    case url
}

struct FluxTextEntityItem: Hashable {
    let offset: Int
    let length: Int
    let kind: FluxTextEntityKind
    let url: String
}

struct FluxMediaItem: Hashable, Identifiable {
    let id: String
    let url: String
    let isVideo: Bool
}

struct FluxMessageItem: Identifiable {
    let id: Int64
    let chatId: Int64
    let senderId: Int64
    let senderName: String
    let isOutgoing: Bool
    let text: String
    let entities: [FluxTextEntityItem]
    let date: Int64
    let isEdited: Bool
    let isRead: Bool
    let isSending: Bool
    let isFailed: Bool
    let isPinned: Bool
    let isDeletedByPeer: Bool
    let photoUrl: String?
    let mediaItems: [FluxMediaItem]
    let stickerUrl: String?
    let isSticker: Bool
    let isVideoNote: Bool
    let replySnippet: String?
    let mediaLabel: String?
    let reactions: [FluxReactionItem]
    let inlineButtons: [[FluxInlineButtonItem]]
}

struct FluxStoryItem: Identifiable {
    let id: Int64
    let chatId: Int64
    let authorName: String
    let authorAvatarUrl: String?
    let mediaUrl: String?
    let localPath: String?
    let isVideo: Bool
    let caption: String
    let createdAtSec: Int64
    let isViewed: Bool
    var isPublishedToServer: Bool = false
}

struct FluxActiveCall: Identifiable {
    let id: String
    let peerUserId: Int64
    let peerName: String
    let peerAvatarUrl: String?
    let isOutgoing: Bool
    let isVideo: Bool
    let phase: MaxCallPhase
    let connectedAt: Date?
}

struct FluxCallHistoryItem: Identifiable {
    let id: String
    let peerUserId: Int64
    let peerName: String
    let isOutgoing: Bool
    let isVideo: Bool
    let durationSec: Int
    let timestampSec: Int64
    let isMissed: Bool
}

struct FluxChatMemberItem: Identifiable {
    var id: Int64 { user.id }
    let user: FluxUserItem
    let role: String
    let isAdmin: Bool
}

@MainActor
final class FluxMaxClient: ObservableObject {
    private let engine = MaxClientEngine()
    private var watchers: [SharedCancellable] = []
    private var started = false

    @Published var authStage: FluxAuthStage = .loading
    @Published var connectionStatus: FluxConnectionState = .connecting
    @Published var me: FluxUserItem = FluxUserItem(
        id: 0,
        firstName: "",
        lastName: "",
        username: "",
        phone: "",
        bio: "",
        avatarUrl: nil,
        isOnline: false,
        isVerified: false
    )
    @Published var chats: [FluxChatItem] = []
    @Published var searchResults: [FluxChatItem] = []
    @Published var stories: [FluxStoryItem] = []
    @Published var contacts: [FluxUserItem] = []
    @Published var sessions: [FluxSessionItem] = []
    @Published var messagesByChat: [Int64: [FluxMessageItem]] = [:]
    @Published var activeCall: FluxActiveCall? = nil
    @Published var callHistory: [FluxCallHistoryItem] = []
    @Published var isAuthBusy: Bool = false
    @Published var authError: String? = nil
    @Published var vpnBypassEnabled: Bool = true
    @Published var vpnActiveDetected: Bool = false
    @Published var networkRouteText: String = "Прямой маршрут"
    @Published var keepDeletedMessages: Bool = false
    @Published var pendingDeepLinkChat: FluxChatItem? = nil
    @Published var pendingDeepLinkBanner: String? = nil

    private var activeChatId: Int64? = nil
    private var bgTaskId: UIBackgroundTaskIdentifier = .invalid
    private var lastNotifiedTimestampByChat: [Int64: Int64] = [:]
    private var isInBackground: Bool = false

    deinit {
        watchers.forEach { $0.cancel() }
        watchers.removeAll()
    }

    func onAppBecameActive() {
        isInBackground = false
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
        FluxIosBackgroundKeepAlive.shared.refreshStatus()
        engine.setAppInForeground(inForeground: true)
    }

    func onAppEnteredBackground() {
        isInBackground = true
        engine.setAppInForeground(inForeground: false)
        // Keep socket alive during the iOS background grace window (~25-30s) and continuously if location keep-alive is enabled
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
        bgTaskId = UIApplication.shared.beginBackgroundTask(withName: "FluxKeepAlive") { [weak self] in
            guard let self else { return }
            if self.bgTaskId != .invalid {
                UIApplication.shared.endBackgroundTask(self.bgTaskId)
                self.bgTaskId = .invalid
            }
        }
    }

    private func deliverLocalNotificationsIfNeeded(for updatedChats: [FluxChatItem]) {
        for chat in updatedChats where !chat.isMuted && chat.unreadCount > 0 && !chat.isLastOutgoing {
            let lastTs = chat.lastTimestamp
            let prevNotified = lastNotifiedTimestampByChat[chat.id] ?? 0
            if lastTs > prevNotified && activeChatId != chat.id {
                lastNotifiedTimestampByChat[chat.id] = lastTs
                let content = UNMutableNotificationContent()
                content.title = chat.title.isEmpty ? "flux" : chat.title
                content.body = chat.lastMessage.isEmpty ? "Новое сообщение в MAX" : chat.lastMessage
                content.sound = .default
                let req = UNNotificationRequest(
                    identifier: "max_bg_\(chat.id)_\(lastTs)",
                    content: content,
                    trigger: nil
                )
                UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
            }
        }
    }

    func performBackgroundSync() async -> Bool {
        if !started {
            start()
        }
        let ok = (try? await engine.syncNowOnce().boolValue) ?? false
        try? await Task.sleep(nanoseconds: 1_500_000_000)
        for chat in chats where !chat.isMuted && chat.unreadCount > 0 && !chat.isLastOutgoing {
            let lastTs = chat.lastTimestamp
            let prevNotified = lastNotifiedTimestampByChat[chat.id] ?? 0
            if lastTs > prevNotified && activeChatId != chat.id {
                lastNotifiedTimestampByChat[chat.id] = lastTs
                let content = UNMutableNotificationContent()
                content.title = chat.title.isEmpty ? "flux" : chat.title
                content.body = chat.lastMessage.isEmpty ? "Новое сообщение в MAX" : chat.lastMessage
                content.sound = .default
                let req = UNNotificationRequest(
                    identifier: "max_bg_\(chat.id)_\(lastTs)",
                    content: content,
                    trigger: nil
                )
                try? await UNUserNotificationCenter.current().add(req)
            }
        }
        return ok
    }

    func start() {
        guard !started else { return }
        started = true
        requestLocalNotificationPermission()
        FluxBadgeStore.shared.start()

        FluxIosBackgroundKeepAlive.shared.onHeartbeat = { [weak self] in
            guard let self else { return }
            self.engine.keepAliveTick()
            if self.isInBackground {
                self.deliverLocalNotificationsIfNeeded(for: self.chats)
            }
        }
        FluxIosBackgroundKeepAlive.shared.refreshStatus()

        let savedBypass = UserDefaults.standard.object(forKey: "flux_vpn_bypass") as? Bool ?? true
        vpnBypassEnabled = savedBypass
        engine.setVpnBypassEnabled(enabled: savedBypass)

        let savedKeepDeleted = UserDefaults.standard.bool(forKey: "flux_keep_deleted_messages")
        keepDeletedMessages = savedKeepDeleted
        engine.setKeepDeletedMessages(enabled: savedKeepDeleted)
        refreshNetworkRouteInfo()

        watchers.append(engine.watchAuthStage { [weak self] stage in
            DispatchQueue.main.async {
                guard let self else { return }
                self.isAuthBusy = false
                self.authError = nil
                self.authStage = Self.mapAuthStage(stage)
                if self.authStage == .ready {
                    Task { await self.loadSessions() }
                }
            }
        })

        watchers.append(engine.watchConnectionStatus { [weak self] status in
            DispatchQueue.main.async {
                self?.connectionStatus = Self.mapConnectionStatus(status)
                self?.refreshNetworkRouteInfo()
            }
        })

        watchers.append(engine.watchCurrentUser { [weak self] user in
            DispatchQueue.main.async {
                guard let self, let user else { return }
                let mapped = Self.mapUser(user)
                self.me = mapped
                if mapped.id != 0 {
                    FluxBadgesService.shared.pingUserIfNeeded(userId: mapped.id, name: mapped.fullName)
                }
            }
        })

        watchers.append(engine.watchChats { [weak self] list in
            DispatchQueue.main.async {
                guard let self else { return }
                let mapped = list.map(Self.mapChat)
                let hadInitialChats = !self.chats.isEmpty
                self.chats = mapped
                if hadInitialChats && self.isInBackground {
                    self.deliverLocalNotificationsIfNeeded(for: mapped)
                } else if !hadInitialChats {
                    for chat in mapped where chat.lastTimestamp > 0 {
                        self.lastNotifiedTimestampByChat[chat.id] = max(self.lastNotifiedTimestampByChat[chat.id] ?? 0, chat.lastTimestamp)
                    }
                }
            }
        })

        watchers.append(engine.watchStories { [weak self] list in
            DispatchQueue.main.async {
                self?.stories = list.map {
                    FluxStoryItem(
                        id: $0.id,
                        chatId: $0.chatId,
                        authorName: $0.authorName,
                        authorAvatarUrl: $0.authorAvatarUrl,
                        mediaUrl: $0.mediaUrl,
                        localPath: $0.localPath,
                        isVideo: $0.isVideo,
                        caption: $0.caption,
                        createdAtSec: $0.createdAtSec,
                        isViewed: $0.isViewed,
                        isPublishedToServer: $0.isPublishedToServer
                    )
                }
            }
        })

        watchers.append(engine.watchContacts { [weak self] list in
            DispatchQueue.main.async {
                self?.contacts = list.map(Self.mapUser)
            }
        })

        watchers.append(engine.watchMessagesByChat { [weak self] rawMap in
            DispatchQueue.main.async {
                var mapped: [Int64: [FluxMessageItem]] = [:]
                for (key, value) in rawMap {
                    mapped[key.int64Value] = value.map(Self.mapMessage)
                }
                self?.messagesByChat = mapped
            }
        })

        watchers.append(engine.watchActiveCall { [weak self] call in
            DispatchQueue.main.async {
                if let call {
                    let connectedDate: Date? = call.connectedAtMillis > 0
                        ? Date(timeIntervalSince1970: TimeInterval(call.connectedAtMillis) / 1000.0)
                        : nil
                    self?.activeCall = FluxActiveCall(
                        id: call.callId,
                        peerUserId: call.peerUserId,
                        peerName: call.peerName,
                        peerAvatarUrl: call.peerAvatarUrl,
                        isOutgoing: call.isOutgoing,
                        isVideo: call.isVideo,
                        phase: call.phase,
                        connectedAt: connectedDate
                    )
                } else {
                    self?.activeCall = nil
                }
            }
        })

        watchers.append(engine.watchCallHistory { [weak self] list in
            DispatchQueue.main.async {
                self?.callHistory = list.map {
                    FluxCallHistoryItem(
                        id: $0.id,
                        peerUserId: $0.peerUserId,
                        peerName: $0.peerName,
                        isOutgoing: $0.isOutgoing,
                        isVideo: $0.isVideo,
                        durationSec: Int($0.durationSec),
                        timestampSec: $0.timestampSec,
                        isMissed: $0.isMissed
                    )
                }
            }
        })

        watchers.append(engine.watchErrors { [weak self] msg in
            DispatchQueue.main.async {
                self?.isAuthBusy = false
                self?.authError = msg
            }
        })

        watchers.append(engine.watchIncomingAlerts { [weak self] msg in
            DispatchQueue.main.async {
                self?.postLocalNotification(msg: msg)
            }
        })

        engine.start(accountSlotId: "default")
    }

    private func requestLocalNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
    }

    private func postLocalNotification(msg: MaxMessage) {
        let chat = chats.first(where: { $0.id == msg.chatId })
        let isMuted = chat?.isMuted ?? false
        guard !isMuted else { return }
        // Don't spam banner if the user is actively viewing this exact chat in foreground
        if activeChatId == msg.chatId { return }

        let chatTitle = chat?.title ?? msg.senderName
        let bodyText: String
        if FluxGifProtocol.shared.isGifMessage(text: msg.text) {
            bodyText = "🎞 GIF"
        } else if !msg.text.isEmpty {
            bodyText = msg.text
        } else {
            bodyText = "Новое вложение в MAX"
        }

        let content = UNMutableNotificationContent()
        content.title = chatTitle.isEmpty ? "flux" : chatTitle
        if let chat, (chat.isGroup || chat.isChannel), !msg.senderName.isEmpty {
            content.subtitle = msg.senderName
        }
        content.body = bodyText
        content.sound = .default

        let req = UNNotificationRequest(
            identifier: "max_msg_\(msg.chatId)_\(msg.id)",
            content: content,
            trigger: nil
        )
        UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
    }

    // MARK: - VPN Bypass & Network Route

    func setVpnBypassEnabled(_ enabled: Bool) {
        vpnBypassEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_vpn_bypass")
        engine.setVpnBypassEnabled(enabled: enabled)
        refreshNetworkRouteInfo()
    }

    func refreshNetworkRouteInfo() {
        vpnActiveDetected = engine.isVpnActive()
        networkRouteText = engine.networkRouteLabel()
    }

    // MARK: - Privacy (Keep Deleted Messages) & Cache Optimization

    func setKeepDeletedMessages(_ enabled: Bool) {
        keepDeletedMessages = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_keep_deleted_messages")
        engine.setKeepDeletedMessages(enabled: enabled)
    }

    func cacheSizeDescription() -> String {
        var totalBytes: Int64 = Int64(URLCache.shared.currentDiskUsage + URLCache.shared.currentMemoryUsage)
        let fm = FileManager.default
        let tmpDir = fm.temporaryDirectory
        if let items = try? fm.contentsOfDirectory(at: tmpDir, includingPropertiesForKeys: [.fileSizeKey], options: []) {
            for url in items {
                if let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize {
                    totalBytes += Int64(size)
                }
            }
        }
        return ByteCountFormatter.string(fromByteCount: totalBytes, countStyle: .file)
    }

    func clearLocalCache() -> String {
        URLCache.shared.removeAllCachedResponses()
        let fm = FileManager.default
        let tmpDir = fm.temporaryDirectory
        if let items = try? fm.contentsOfDirectory(at: tmpDir, includingPropertiesForKeys: nil, options: []) {
            for url in items {
                try? fm.removeItem(at: url)
            }
        }
        engine.trimMemoryCaches()
        return cacheSizeDescription()
    }

    // MARK: - Active Devices / Sessions

    func loadSessions() async {
        let list: [FluxSessionItem] = await withCheckedContinuation { cont in
            engine.loadSessionsAsync { raw in
                let mapped = raw.map {
                    FluxSessionItem(
                        id: $0.id,
                        clientName: $0.clientName,
                        info: $0.info,
                        location: $0.location,
                        ip: $0.ip,
                        lastActiveSec: $0.lastActiveSec,
                        isCurrent: $0.isCurrent
                    )
                }
                cont.resume(returning: mapped)
            }
        }
        sessions = list
    }

    func closeSession(id: Int64) {
        engine.closeSession(sessionId: id)
        sessions.removeAll { $0.id == id && !$0.isCurrent }
        Task {
            try? await Task.sleep(nanoseconds: 500_000_000)
            await loadSessions()
        }
    }

    func closeAllOtherSessions() async {
        let _: Bool = await withCheckedContinuation { cont in
            engine.closeAllOtherSessionsAsync { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
        await loadSessions()
    }

    // MARK: - Bot Inline Buttons & Bot-Only Mini Apps

    func sendBotCallback(chatId: Int64, messageId: Int64, payload: String) {
        engine.sendBotCallback(chatId: chatId, messageId: messageId, callbackPayload: payload)
    }

    func buildBotMiniAppUrl(botUserId: Int64, chatId: Int64, rawUrl: String) -> String {
        engine.buildBotMiniAppUrl(botUserId: botUserId, chatId: chatId, rawUrl: rawUrl)
    }

    func buildMiniAppBridgeConfigJson(botUserId: Int64, chatId: Int64, url: String, isDark: Bool) -> String {
        engine.buildMiniAppBridgeConfigJson(
            botUserId: botUserId,
            chatId: chatId,
            url: url,
            isDark: isDark,
            platform: "ios",
            primaryHex: "#6750A4",
            bgHex: isDark ? "#121318" : "#FFFFFF",
            secondaryBgHex: isDark ? "#1C1E26" : "#F4F5F8",
            textHex: isDark ? "#F3F4F8" : "#121318"
        )
    }

    // MARK: - Direct max.ru / max:// / flux:// Deep Links

    func handleDeepLink(url: String) async {
        let trimmed = url.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let resolved: MaxResolvedLink? = await withCheckedContinuation { cont in
            engine.resolveMaxDeepLinkAsync(rawUrl: trimmed) { res in
                cont.resume(returning: res)
            }
        }
        guard let resolved else { return }
        if resolved.kind == "QR" {
            let err = await approveQrLogin(resolved.url.isEmpty ? trimmed : resolved.url)
            pendingDeepLinkBanner = err ?? "Вход по QR-коду MAX подтверждён"
            return
        }
        if let cid = resolved.chatId?.int64Value {
            if let existing = chats.first(where: { $0.id == cid }) {
                pendingDeepLinkChat = existing
            } else {
                pendingDeepLinkChat = FluxChatItem(
                    id: cid,
                    title: resolved.title.isEmpty ? "Чат MAX" : resolved.title,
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
                    avatarUrl: nil,
                    peerUserId: resolved.userId?.int64Value,
                    isOnline: false,
                    isVerified: false,
                    memberCount: 2
                )
            }
        }
    }

    // MARK: - Auth

    func submitPhone(_ phone: String) {
        isAuthBusy = true
        authError = nil
        engine.requestSmsCode(phoneNumber: phone)
    }

    func requestQrAuth() {
        isAuthBusy = true
        authError = nil
        engine.startQrAuth()
    }

    func switchToPhoneAuth() {
        isAuthBusy = false
        authError = nil
        engine.switchToPhoneAuth()
    }

    func submitCode(_ code: String) {
        isAuthBusy = true
        authError = nil
        engine.submitSmsCode(code: code)
    }

    func resendCode() {
        isAuthBusy = true
        authError = nil
        engine.resendSmsCode()
    }

    func submitPassword(_ password: String) {
        isAuthBusy = true
        authError = nil
        engine.submitTwoFactorPassword(password: password)
    }

    func registerUser(firstName: String, lastName: String) {
        isAuthBusy = true
        authError = nil
        engine.submitRegistration(firstName: firstName, lastName: lastName)
    }

    func logOut() {
        FluxBadgesService.shared.resetSessionPing()
        engine.logout()
    }

    // MARK: - Chats & Messages

    func loadMainChats() async {
        try? await engine.refreshChats()
    }

    func searchChats(_ query: String) async {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty {
            searchResults = []
            return
        }
        if let res = try? await engine.searchChatsAndUsers(query: trimmed) {
            searchResults = res.map(Self.mapChat)
        }
    }

    func openChat(_ chatId: Int64) async {
        activeChatId = chatId
        engine.openChatSession(chatId: chatId)
    }

    func closeChat(_ chatId: Int64) {
        if activeChatId == chatId {
            activeChatId = nil
        }
        engine.closeChatSession()
    }

    func sendText(chatId: Int64, text: String, replyToId: Int64 = 0) async {
        engine.sendTextSimple(chatId: chatId, text: text, replyToMessageId: replyToId, silent: false)
    }

    func sendGif(chatId: Int64, gif: FluxGifItem) async {
        FluxGifService.shared.recordRecentGif(item: gif)
        let encoded = FluxGifProtocol.shared.encodeGifMessage(url: gif.gifUrl)
        engine.sendTextSimple(chatId: chatId, text: encoded, replyToMessageId: 0, silent: false)
    }

    // MARK: - iOS Stories

    func postPhotoStory(data: Data, caption: String) async -> Bool {
        let fileName = "story_\(Int(Date().timeIntervalSince1970)).jpg"
        let localPath = persistStoryFile(data: data, fileName: fileName)
        let kBytes = Self.toKotlinBytes(data)
        return await withCheckedContinuation { cont in
            engine.postStoryBytesAsync(
                isVideo: false,
                fileName: fileName,
                mimeType: "image/jpeg",
                bytes: kBytes,
                caption: caption,
                localPath: localPath,
                durationSec: 0
            ) { posted in
                cont.resume(returning: posted != nil)
            }
        }
    }

    func postVideoStory(data: Data, caption: String) async -> Bool {
        let fileName = "story_\(Int(Date().timeIntervalSince1970)).mp4"
        let localPath = persistStoryFile(data: data, fileName: fileName)
        let kBytes = Self.toKotlinBytes(data)
        return await withCheckedContinuation { cont in
            engine.postStoryBytesAsync(
                isVideo: true,
                fileName: fileName,
                mimeType: "video/mp4",
                bytes: kBytes,
                caption: caption,
                localPath: localPath,
                durationSec: 15
            ) { posted in
                cont.resume(returning: posted != nil)
            }
        }
    }

    func markStoryViewed(storyId: Int64) {
        engine.markStoryViewed(storyId: storyId)
    }

    func deleteStory(storyId: Int64) {
        engine.deleteStory(storyId: storyId)
    }

    func refreshStories() {
        engine.refreshStoriesAsync(onDone: nil)
    }

    private func persistStoryFile(data: Data, fileName: String) -> String? {
        let fm = FileManager.default
        guard let caches = fm.urls(for: .cachesDirectory, in: .userDomainMask).first else { return nil }
        let dir = caches.appendingPathComponent("flux_stories", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        let target = dir.appendingPathComponent(fileName)
        do {
            try data.write(to: target)
            return target.path
        } catch {
            return nil
        }
    }

    func sendAttachment(chatId: Int64, kind: String, fileName: String, mimeType: String, data: Data, caption: String = "", isVideoNote: Bool = false) async {
        let kBytes = Self.toKotlinBytes(data)
        engine.sendAttachmentBytesExt(
            chatId: chatId,
            kind: kind,
            fileName: fileName,
            mimeType: mimeType,
            bytes: kBytes,
            caption: caption,
            isVideoNote: isVideoNote,
            replyToMessageId: nil
        )
    }

    func sendMediaAlbum(
        chatId: Int64,
        items: [(kind: String, fileName: String, mimeType: String, data: Data)],
        caption: String = ""
    ) async {
        let uploadItems: [MaxMediaUploadItem] = items.compactMap { item in
            guard !item.data.isEmpty else { return nil }
            return MaxMediaUploadItem(
                kind: item.kind,
                fileName: item.fileName,
                mimeType: item.mimeType,
                bytes: Self.toKotlinBytes(item.data),
                localPath: nil,
                durationSec: 0
            )
        }
        guard !uploadItems.isEmpty else { return }
        engine.sendMediaAlbumBytes(
            chatId: chatId,
            items: uploadItems,
            caption: caption,
            replyToMessageId: nil
        )
    }

    func fetchUserProfilePhotos(userId: Int64) async -> [String] {
        guard userId > 0 else { return [] }
        return await withCheckedContinuation { cont in
            engine.fetchUserProfilePhotosAsync(userId: userId) { urls in
                cont.resume(returning: urls)
            }
        }
    }

    func sendPhoto(chatId: Int64, imageData: Data, caption: String = "") async {
        await sendAttachment(
            chatId: chatId,
            kind: "PHOTO",
            fileName: "photo_\(Int(Date().timeIntervalSince1970)).jpg",
            mimeType: "image/jpeg",
            data: imageData,
            caption: caption,
            isVideoNote: false
        )
    }

    func editMessage(chatId: Int64, messageId: Int64, newText: String) async {
        engine.editMessage(chatId: chatId, messageId: messageId, newText: newText)
    }

    func deleteMessage(chatId: Int64, messageId: Int64, revoke: Bool) async {
        engine.deleteSingleMessage(chatId: chatId, messageId: messageId, forMe: !revoke)
    }

    func pinMessage(chatId: Int64, messageId: Int64, pin: Bool = true) {
        engine.pinMessage(chatId: chatId, messageId: messageId, pin: pin)
    }

    func clearChatHistory(chatId: Int64, forAll: Bool = false) {
        engine.clearChatHistory(chatId: chatId, forAll: forAll)
    }

    func setChatAutoDelete(chatId: Int64, ttlSeconds: Int32) {
        engine.setChatAutoDelete(chatId: chatId, ttlSeconds: ttlSeconds)
    }

    func toggleReaction(chatId: Int64, messageId: Int64, emoji: String) {
        engine.toggleReaction(chatId: chatId, messageId: messageId, emoji: emoji)
    }

    func togglePin(chatId: Int64, pinned: Bool) {
        engine.togglePinChat(chatId: chatId, pinned: pinned)
    }

    func toggleMute(chatId: Int64, muted: Bool) {
        engine.toggleMuteChat(chatId: chatId, muted: muted)
    }

    func createGroupOrChannel(title: String, isChannel: Bool) {
        engine.createGroupOrChannel(title: title, isChannel: isChannel, memberIds: [])
    }

    func updateProfile(firstName: String, lastName: String, bio: String) {
        engine.updateProfile(firstName: firstName, lastName: lastName, bio: bio)
    }

    // MARK: - Discovery, QR, Members, Phone Lookup

    func findUserByPhone(_ phone: String) async -> FluxUserItem? {
        await withCheckedContinuation { cont in
            engine.findUserByPhoneAsync(phone: phone) { u in
                cont.resume(returning: u.map(Self.mapUser))
            }
        }
    }

    func openOrCreateDialog(userId: Int64) async -> Int64? {
        await withCheckedContinuation { cont in
            engine.openOrCreateDialogAsync(userId: userId) { cid in
                cont.resume(returning: cid?.int64Value)
            }
        }
    }

    func approveQrLogin(_ linkOrToken: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.approveQrLoginAsync(qrLinkOrToken: linkOrToken) { err in
                cont.resume(returning: err)
            }
        }
    }

    func loadChatMembers(_ chatId: Int64) async -> [FluxChatMemberItem] {
        await withCheckedContinuation { cont in
            engine.loadChatMembers(chatId: chatId) { list in
                let mapped = list.map {
                    FluxChatMemberItem(user: Self.mapUser($0.user), role: $0.role, isAdmin: $0.isAdmin)
                }
                cont.resume(returning: mapped)
            }
        }
    }

    // MARK: - Calls

    func startCall(userId: Int64, peerName: String, isVideo: Bool) async {
        let chat = chats.first(where: { $0.peerUserId == userId })
        engine.startCall(
            peerUserId: userId,
            peerName: peerName,
            peerAvatarUrl: chat?.avatarUrl,
            isVideo: isVideo
        )
    }

    func acceptCall() async {
        engine.acceptIncomingCall()
    }

    func endCall() async {
        engine.endCall()
    }

    func clearCallHistory() {
        engine.clearCallHistory()
    }

    // MARK: - Mappers

    private static func toKotlinBytes(_ data: Data) -> KotlinByteArray {
        let kBytes = KotlinByteArray(size: Int32(data.count))
        data.withUnsafeBytes { rawBuf in
            let ptr = rawBuf.bindMemory(to: Int8.self)
            for i in 0..<data.count {
                kBytes.set(index: Int32(i), value: ptr[i])
            }
        }
        return kBytes
    }

    private static func mapAuthStage(_ stage: MaxAuthStage) -> FluxAuthStage {
        if stage is MaxAuthStageLoading {
            return .loading
        } else if stage is MaxAuthStageWaitPhoneNumber {
            return .phoneNumber
        } else if let sms = stage as? MaxAuthStageWaitSmsCode {
            return .verificationCode(
                phone: sms.phone,
                codeLength: Int(sms.codeLength),
                timeoutSeconds: Int(sms.timeoutSeconds)
            )
        } else if let qr = stage as? MaxAuthStageWaitQrCode {
            return .qrCode(link: qr.qrLink)
        } else if let twoFa = stage as? MaxAuthStageWaitTwoFactor {
            return .twoFactorPassword(hint: twoFa.hint)
        } else if stage is MaxAuthStageWaitRegistration {
            return .registration
        } else if stage is MaxAuthStageReady {
            return .ready
        }
        return .loading
    }

    private static func mapConnectionStatus(_ status: MaxConnectionStatus) -> FluxConnectionState {
        switch status {
        case .connecting: return .connecting
        case .syncing: return .updating
        case .ready: return .ready
        case .reconnecting: return .waitingForNetwork
        default: return .connecting
        }
    }

    private static func mapUser(_ u: MaxUser) -> FluxUserItem {
        FluxUserItem(
            id: u.id,
            firstName: u.firstName,
            lastName: u.lastName,
            username: u.username,
            phone: u.phone,
            bio: u.bio,
            avatarUrl: u.avatarUrl,
            isOnline: u.isOnline,
            isVerified: u.isVerified
        )
    }

    private static func mapChat(_ c: MaxChat) -> FluxChatItem {
        FluxChatItem(
            id: c.id,
            title: c.title,
            lastMessage: c.lastMessagePreview,
            lastTimestamp: c.lastMessageTimestampSec,
            unreadCount: Int(c.unreadCount),
            isPinned: c.isPinned,
            isMuted: c.isMuted,
            isGroup: c.kind == .group,
            isChannel: c.kind == .channel,
            isBot: c.kind == .bot,
            isSaved: c.kind == .saved,
            isLastOutgoing: c.isLastOutgoing,
            isLastRead: c.isLastRead,
            typingText: c.typingText,
            avatarUrl: c.avatarUrl,
            peerUserId: c.peerUserId?.int64Value,
            isOnline: c.isOnline,
            isVerified: c.isVerified,
            memberCount: Int(c.memberCount),
            webAppUrl: c.webAppUrl
        )
    }

    private static func mapMessage(_ m: MaxMessage) -> FluxMessageItem {
        var photoUrl: String? = nil
        var stickerUrl: String? = nil
        var isSticker = false
        var isVideoNote = false
        var mediaLabel: String? = nil
        var mediaItems: [FluxMediaItem] = []

        for (idx, att) in m.attachments.enumerated() {
            if let photo = att as? MaxAttachmentPhoto {
                let u = photo.url ?? photo.localPath
                if photoUrl == nil { photoUrl = u }
                if let u, !u.isEmpty {
                    mediaItems.append(FluxMediaItem(id: "\(m.id)_p_\(idx)", url: u, isVideo: false))
                }
            } else if let vid = att as? MaxAttachmentVideo {
                if !vid.isVideoNote {
                    let u = vid.thumbnailUrl ?? vid.url ?? vid.localPath ?? ""
                    mediaItems.append(FluxMediaItem(id: "\(m.id)_v_\(idx)", url: u, isVideo: true))
                }
            }
        }

        if let first = m.attachments.first {
            if let photo = first as? MaxAttachmentPhoto {
                photoUrl = photo.url ?? photo.localPath
                mediaLabel = mediaItems.count > 1 ? "📷 Фото (\(mediaItems.count))" : "📷 Фото"
            } else if let vid = first as? MaxAttachmentVideo {
                isVideoNote = vid.isVideoNote
                mediaLabel = vid.isVideoNote ? "⭕ Видеосообщение" : (mediaItems.count > 1 ? "🎬 Медиа (\(mediaItems.count))" : "🎬 Видео")
            } else if first is MaxAttachmentAudio {
                mediaLabel = "🎤 Голосовое сообщение"
            } else if let file = first as? MaxAttachmentFile {
                mediaLabel = "📎 \(file.fileName)"
            } else if let sticker = first as? MaxAttachmentSticker {
                isSticker = true
                stickerUrl = sticker.url
                mediaLabel = sticker.emoji.isEmpty ? "🎨 Стикер" : sticker.emoji
            } else if first is MaxAttachmentLocation {
                mediaLabel = "📍 Геолокация"
            } else if let contact = first as? MaxAttachmentContact {
                mediaLabel = "👤 \(contact.name)"
            } else if let call = first as? MaxAttachmentCall {
                mediaLabel = call.isVideo ? "📹 Видеозвонок MAX" : "📞 Звонок MAX"
            } else if let poll = first as? MaxAttachmentPoll {
                mediaLabel = "📊 Опрос: \(poll.question)"
            }
        }
        let buttons: [[FluxInlineButtonItem]] = m.inlineButtons.enumerated().map { rowIdx, row in
            row.enumerated().map { colIdx, btn in
                FluxInlineButtonItem(
                    id: "\(m.id)_\(rowIdx)_\(colIdx)_\(btn.text)",
                    text: btn.text,
                    kind: btn.type,
                    payload: btn.payload,
                    url: btn.url
                )
            }
        }
        let mappedEntities: [FluxTextEntityItem] = m.entities.map { e in
            let kind: FluxTextEntityKind
            switch e.kind {
            case .bold: kind = .bold
            case .italic: kind = .italic
            case .underline: kind = .underline
            case .strikethrough: kind = .strikethrough
            case .code: kind = .code
            case .spoiler: kind = .spoiler
            case .url: kind = .url
            default: kind = .bold
            }
            return FluxTextEntityItem(
                offset: Int(e.offset),
                length: Int(e.length),
                kind: kind,
                url: e.url
            )
        }
        return FluxMessageItem(
            id: m.id,
            chatId: m.chatId,
            senderId: m.senderId,
            senderName: m.senderName,
            isOutgoing: m.isOutgoing,
            text: m.text,
            entities: mappedEntities,
            date: m.timestampSec,
            isEdited: m.isEdited,
            isRead: m.isRead,
            isSending: m.isSending,
            isFailed: m.isFailed,
            isPinned: m.isPinned,
            isDeletedByPeer: m.isDeletedByPeer,
            photoUrl: photoUrl,
            mediaItems: mediaItems,
            stickerUrl: stickerUrl,
            isSticker: isSticker,
            isVideoNote: isVideoNote,
            replySnippet: m.replyTo.map { "\($0.senderName): \($0.snippet)" },
            mediaLabel: mediaLabel,
            reactions: m.reactions.map {
                FluxReactionItem(emoji: $0.emoji, count: Int($0.count), isChosen: $0.isChosen)
            },
            inlineButtons: buttons
        )
    }
}
