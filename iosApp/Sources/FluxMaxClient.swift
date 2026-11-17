import Foundation
import Combine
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
    let memberCount: Int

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

struct FluxMessageItem: Identifiable {
    let id: Int64
    let chatId: Int64
    let senderId: Int64
    let senderName: String
    let isOutgoing: Bool
    let text: String
    let date: Int64
    let isEdited: Bool
    let isRead: Bool
    let isSending: Bool
    let isFailed: Bool
    let photoUrl: String?
    let replySnippet: String?
    let mediaLabel: String?
    let reactions: [FluxReactionItem]
}

struct FluxStoryItem: Identifiable {
    let id: Int64
    let chatId: Int64
    let authorName: String
    let mediaUrl: String?
    let caption: String
    let isViewed: Bool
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
        isOnline: false
    )
    @Published var chats: [FluxChatItem] = []
    @Published var searchResults: [FluxChatItem] = []
    @Published var stories: [FluxStoryItem] = []
    @Published var contacts: [FluxUserItem] = []
    @Published var messagesByChat: [Int64: [FluxMessageItem]] = [:]
    @Published var activeCall: FluxActiveCall? = nil
    @Published var isAuthBusy: Bool = false
    @Published var authError: String? = nil

    deinit {
        watchers.forEach { $0.cancel() }
        watchers.removeAll()
    }

    func start() {
        guard !started else { return }
        started = true
        requestLocalNotificationPermission()

        watchers.append(engine.watchAuthStage { [weak self] stage in
            DispatchQueue.main.async {
                guard let self else { return }
                self.isAuthBusy = false
                self.authError = nil
                self.authStage = Self.mapAuthStage(stage)
            }
        })

        watchers.append(engine.watchConnectionStatus { [weak self] status in
            DispatchQueue.main.async {
                self?.connectionStatus = Self.mapConnectionStatus(status)
            }
        })

        watchers.append(engine.watchCurrentUser { [weak self] user in
            DispatchQueue.main.async {
                guard let self, let user else { return }
                self.me = Self.mapUser(user)
            }
        })

        watchers.append(engine.watchChats { [weak self] list in
            DispatchQueue.main.async {
                self?.chats = list.map(Self.mapChat)
            }
        })

        watchers.append(engine.watchStories { [weak self] list in
            DispatchQueue.main.async {
                self?.stories = list.map {
                    FluxStoryItem(
                        id: $0.id,
                        chatId: $0.chatId,
                        authorName: $0.authorName,
                        mediaUrl: $0.mediaUrl,
                        caption: $0.caption,
                        isViewed: $0.isViewed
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
        let chatTitle = chats.first(where: { $0.id == msg.chatId })?.title ?? msg.senderName
        let isMuted = chats.first(where: { $0.id == msg.chatId })?.isMuted ?? false
        guard !isMuted else { return }

        let content = UNMutableNotificationContent()
        content.title = chatTitle.isEmpty ? "flux" : chatTitle
        content.body = msg.text.isEmpty ? "Новое вложение в MAX" : msg.text
        content.sound = .default

        let req = UNNotificationRequest(
            identifier: "max_msg_\(msg.chatId)_\(msg.id)",
            content: content,
            trigger: nil
        )
        UNUserNotificationCenter.current().add(req)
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
        engine.setOpenChat(chatId: KotlinLong(value: chatId))
    }

    func closeChat(_ chatId: Int64) {
        engine.setOpenChat(chatId: nil)
    }

    func sendText(chatId: Int64, text: String, replyToId: Int64 = 0) async {
        let replyArg: KotlinLong? = replyToId > 0 ? KotlinLong(value: replyToId) : nil
        engine.sendTextMessage(chatId: chatId, text: text, replyToMessageId: replyArg, silent: false)
    }

    func sendPhoto(chatId: Int64, imageData: Data, caption: String = "") async {
        let kBytes = KotlinByteArray(size: Int32(imageData.count))
        imageData.withUnsafeBytes { rawBuf in
            let ptr = rawBuf.bindMemory(to: Int8.self)
            for i in 0..<imageData.count {
                kBytes.set(index: Int32(i), value: ptr[i])
            }
        }
        engine.sendAttachmentBytes(
            chatId: chatId,
            kind: "PHOTO",
            fileName: "photo_\(Int(Date().timeIntervalSince1970)).jpg",
            mimeType: "image/jpeg",
            bytes: kBytes,
            caption: caption
        )
    }

    func editMessage(chatId: Int64, messageId: Int64, newText: String) async {
        engine.editMessage(chatId: chatId, messageId: messageId, newText: newText)
    }

    func deleteMessage(chatId: Int64, messageId: Int64, revoke: Bool) async {
        engine.deleteMessages(chatId: chatId, messageIds: [KotlinLong(value: messageId)], forMe: !revoke)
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

    // MARK: - Mappers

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
            isOnline: u.isOnline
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
            memberCount: Int(c.memberCount)
        )
    }

    private static func mapMessage(_ m: MaxMessage) -> FluxMessageItem {
        var photoUrl: String? = nil
        var mediaLabel: String? = nil
        if let first = m.attachments.first {
            if let photo = first as? MaxAttachmentPhoto {
                photoUrl = photo.url ?? photo.localPath
                mediaLabel = "📷 Фото"
            } else if first is MaxAttachmentVideo {
                mediaLabel = "🎬 Видео"
            } else if first is MaxAttachmentAudio {
                mediaLabel = "🎤 Голосовое сообщение"
            } else if let file = first as? MaxAttachmentFile {
                mediaLabel = "📎 \(file.fileName)"
            } else if let sticker = first as? MaxAttachmentSticker {
                mediaLabel = sticker.emoji.isEmpty ? "🎨 Стикер" : sticker.emoji
            } else if first is MaxAttachmentLocation {
                mediaLabel = "📍 Геолокация"
            } else if let contact = first as? MaxAttachmentContact {
                mediaLabel = "👤 \(contact.name)"
            } else if let call = first as? MaxAttachmentCall {
                mediaLabel = call.isVideo ? "📹 Видеозвонок MAX" : "📞 Звонок MAX"
            }
        }
        return FluxMessageItem(
            id: m.id,
            chatId: m.chatId,
            senderId: m.senderId,
            senderName: m.senderName,
            isOutgoing: m.isOutgoing,
            text: m.text,
            date: m.timestampSec,
            isEdited: m.isEdited,
            isRead: m.isRead,
            isSending: m.isSending,
            isFailed: m.isFailed,
            photoUrl: photoUrl,
            replySnippet: m.replyTo.map { "\($0.senderName): \($0.snippet)" },
            mediaLabel: mediaLabel,
            reactions: m.reactions.map {
                FluxReactionItem(emoji: $0.emoji, count: Int($0.count), isChosen: $0.isChosen)
            }
        )
    }
}
