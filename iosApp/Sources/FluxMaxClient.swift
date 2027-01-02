import Foundation
import Combine
import SwiftUI
import UIKit
import ImageIO
import AVFoundation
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
    var isBot: Bool = false
    var profileLink: String = ""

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
    var isArchived: Bool = false
    var inviteLink: String = ""
    var folderIds: Set<String> = []
    var chatDescription: String = ""
    var draftText: String = ""
    var lastMessageId: Int64 = 0
    var isAdmin: Bool = false
    var canWrite: Bool = true
    var commentsEnabled: Bool = false
    var linkedChatId: Int64? = nil
    var isSubscribed: Bool = true
    var lastMessageThumbUrl: String? = nil
    var canCall: Bool = true

    var initials: String {
        let parts = title.split(separator: " ").prefix(2)
        let letters = parts.compactMap { $0.first }.map { String($0).uppercased() }.joined()
        return letters.isEmpty ? "F" : letters
    }
}

struct FluxMessageEditVersionItem: Identifiable, Hashable {
    var id: String { "\(timestampMs)_\(text.hashValue)" }
    let text: String
    let timestampMs: Int64
}

struct FluxIceServerItem: Hashable {
    let urls: [String]
    let username: String
    let credential: String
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
    var intent: String = "DEFAULT"
    var callbackId: String = ""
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
    case animoji
}

struct FluxTextEntityItem: Hashable {
    let offset: Int
    let length: Int
    let kind: FluxTextEntityKind
    let url: String
    var entityId: Int64 = 0
}

struct FluxMediaItem: Hashable, Identifiable {
    let id: String
    let url: String
    let isVideo: Bool
}

struct FluxPollOptionItem: Hashable, Identifiable {
    let id: Int
    let text: String
    let votes: Int
    let percent: Int
    let isChosen: Bool
}

struct FluxFolderItem: Identifiable, Hashable {
    let id: String
    let title: String
    let chatIds: Set<Int64>
}

struct FluxStickerItem: Identifiable, Hashable {
    let id: Int64
    let emoji: String
    let url: String?
    let setId: Int64
    var lottieUrl: String? = nil
    var iconUrl: String? = nil
    var lottiePlayUrl: String? = nil
    var isAnimated: Bool = false
}

struct FluxStickerSetItem: Identifiable, Hashable {
    let id: Int64
    let title: String
    let iconUrl: String?
    let stickers: [FluxStickerItem]
    var isAnimated: Bool = false
    var isInstalled: Bool = true
}

struct FluxSharedMediaItem: Identifiable, Hashable {
    let id: String
    let messageId: Int64
    let kind: String
    let url: String?
    let thumbUrl: String?
    let title: String
    let timestampSec: Int64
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
    let photoLocalPath: String?
    let mediaItems: [FluxMediaItem]
    let stickerUrl: String?
    let isSticker: Bool
    let isVideoNote: Bool
    let isAudio: Bool
    let audioId: Int64
    let audioUrl: String?
    let audioLocalPath: String?
    let audioToken: String
    let audioDurationSec: Int
    let videoId: Int64
    let videoUrl: String?
    let videoThumbUrl: String?
    let videoLocalPath: String?
    let videoToken: String
    let videoDurationSec: Int
    let pollQuestion: String?
    let pollOptions: [FluxPollOptionItem]
    let replySnippet: String?
    let mediaLabel: String?
    let reactions: [FluxReactionItem]
    let inlineButtons: [[FluxInlineButtonItem]]
    var locationLat: Double? = nil
    var locationLon: Double? = nil
    var contactName: String? = nil
    var contactPhone: String? = nil
    var contactUserId: Int64 = 0
    var forwardedFrom: String? = nil
    var forwardedFromUserId: Int64? = nil
    var pollId: Int64 = 0
    var pollIsAnonymous: Bool = true
    var senderAvatarUrl: String? = nil
    var replyToMessageId: Int64? = nil
    var timestampMs: Int64 = 0
    var isVideo: Bool = false
    var stickerSetId: Int64 = 0
    var replyCount: Int = 0
    var commentChatId: Int64? = nil
    var commentThreadId: Int64? = nil
    var editHistory: [FluxMessageEditVersionItem] = []
    var stickerLottieUrl: String? = nil
    var stickerIsAnimated: Bool = false
    var locationIsLive: Bool = false
    var locationLiveExpiresAtSec: Int64 = 0
    var locationAddress: String = ""
    var isScheduled: Bool = false
    var scheduledAtSec: Int64 = 0
    var isDocument: Bool = false
    var fileId: Int64 = 0
    var fileUrl: String? = nil
    var fileLocalPath: String? = nil
    var fileName: String = ""
    var fileSizeBytes: Int64 = 0
    var fileToken: String = ""
    var views: Int = 0
    var isSystem: Bool = false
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
    var expiresAtSec: Int64 = 0
    let isViewed: Bool
    var isPublishedToServer: Bool = false
    var authorId: Int64 = 0
    var ownerType: Int = 0
}

struct FluxArchivedStoryRecord: Codable, Identifiable {
    let id: Int64
    let authorId: Int64
    let chatId: Int64
    let authorName: String
    let authorAvatarUrl: String?
    let localFilePath: String
    let mediaUrl: String?
    let isVideo: Bool
    let caption: String
    let createdAtSec: Int64
    let expiresAtSec: Int64
    let archivedAtSec: Int64

    func toStoryItem() -> FluxStoryItem {
        let localValid = FileManager.default.fileExists(atPath: localFilePath) ? localFilePath : nil
        return FluxStoryItem(
            id: id,
            chatId: chatId != 0 ? chatId : authorId,
            authorName: authorName,
            authorAvatarUrl: authorAvatarUrl,
            mediaUrl: mediaUrl,
            localPath: localValid,
            isVideo: isVideo,
            caption: caption,
            createdAtSec: createdAtSec,
            expiresAtSec: expiresAtSec,
            isViewed: true,
            isPublishedToServer: true,
            authorId: authorId,
            ownerType: 0
        )
    }
}

private struct FluxPendingStoryRecord: Codable {
    let id: Int64
    let authorId: Int64
    let chatId: Int64
    let authorName: String
    let authorAvatarUrl: String?
    let mediaUrl: String?
    let localPath: String?
    let isVideo: Bool
    let caption: String
    let createdAtSec: Int64
    let expiresAtSec: Int64
    let firstSeenSec: Int64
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
    var iceServers: [FluxIceServerItem] = []
}

struct FluxGroupCallParticipantItem: Identifiable, Hashable {
    var id: Int64 { userId }
    let userId: Int64
    let displayName: String
    let avatarUrl: String?
    let isMuted: Bool
    let isSpeaking: Bool
    let isVideoEnabled: Bool
    let isScreenSharing: Bool
    let isHost: Bool
}

struct FluxGroupCallItem: Identifiable {
    var id: String { callId }
    let callId: String
    let chatId: Int64
    let title: String
    let joinLink: String
    let isVideo: Bool
    let isMuted: Bool
    let isCameraEnabled: Bool
    let isScreenSharing: Bool
    let isNoiseSuppressionEnabled: Bool
    let isHost: Bool
    let statusText: String
    let participants: [FluxGroupCallParticipantItem]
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
    var permissionsBitmask: Int = 0
    var customTitle: String = ""
    var isBanned: Bool = false
}

struct FluxStoryViewerItem: Identifiable, Hashable {
    var id: Int64 { userId }
    let userId: Int64
    let displayName: String
    let avatarUrl: String?
    let viewedAtSec: Int64
    let reactionEmoji: String
}

struct FluxStoryStatsItem: Equatable {
    let storyId: Int64
    let viewsCount: Int
    let reactionsCount: Int
    let viewers: [FluxStoryViewerItem]
}

struct FluxAdminPermissionsItem: Equatable {
    var canPostMessages: Bool = true
    var canDeleteMessages: Bool = true
    var canBanUsers: Bool = true
    var canPinMessages: Bool = true
    var canInviteUsers: Bool = true
    var canAddAdmins: Bool = false
    var canChangeInfo: Bool = true
    var customTitle: String = ""

    func toBitmask() -> Int {
        var mask = 0
        if canPostMessages { mask |= 1 << 0 }
        if canDeleteMessages { mask |= 1 << 1 }
        if canBanUsers { mask |= 1 << 2 }
        if canPinMessages { mask |= 1 << 3 }
        if canInviteUsers { mask |= 1 << 4 }
        if canAddAdmins { mask |= 1 << 5 }
        if canChangeInfo { mask |= 1 << 6 }
        return mask
    }

    static func fromBitmask(_ mask: Int, customTitle: String = "") -> FluxAdminPermissionsItem {
        if mask == 0 {
            return FluxAdminPermissionsItem(customTitle: customTitle)
        }
        return FluxAdminPermissionsItem(
            canPostMessages: (mask & (1 << 0)) != 0,
            canDeleteMessages: (mask & (1 << 1)) != 0,
            canBanUsers: (mask & (1 << 2)) != 0,
            canPinMessages: (mask & (1 << 3)) != 0,
            canInviteUsers: (mask & (1 << 4)) != 0,
            canAddAdmins: (mask & (1 << 5)) != 0,
            canChangeInfo: (mask & (1 << 6)) != 0,
            customTitle: customTitle
        )
    }
}

struct FluxJoinRequestItem: Identifiable {
    var id: Int64 { user.id }
    let user: FluxUserItem
    let requestedAtSec: Int64
    let note: String
}

struct FluxServerPrivacyItem: Equatable {
    var lastSeenMode: Int = 0 // 0=Все, 1=Контакты, 2=Никто
    var phoneMode: Int = 1
    var callsMode: Int = 0
    var groupsMode: Int = 1
    var findByPhone: Bool = true
    var syncedFromServer: Bool = false
}

struct FluxTwoFactorStatusItem: Equatable {
    var isEnabled: Bool = false
    var hint: String = ""
    var email: String = ""
    var minPasswordLength: Int = 6
    var isLoaded: Bool = false
}

struct FluxTwoFactorEmailStepResultItem: Equatable {
    var ok: Bool = false
    var requiresEmailCode: Bool = false
    var trackId: String = ""
    var email: String = ""
    var codeLength: Int = 6
    var errorMessage: String? = nil
}

struct FluxProfilePhotoItem: Identifiable, Hashable {
    var id: String { "\(photoId)_\(url)" }
    let photoId: Int64
    let url: String
    let isCurrent: Bool
}

struct FluxBotCommandItem: Identifiable, Hashable {
    var id: String { command }
    let command: String
    let subtitle: String
}

struct FluxLiveLocationSessionItem: Identifiable, Hashable {
    var id: String { "\(chatId)_\(messageId)" }
    let chatId: Int64
    let messageId: Int64
    let latitude: Double
    let longitude: Double
    let startedAtSec: Int64
    let expiresAtSec: Int64
    let durationMinutes: Int
}

struct FluxIosSharedPayload: Identifiable {
    let id = UUID()
    let text: String
    let urlString: String
    let imageData: Data?
    let fileData: Data?
    let fileName: String
    let mimeType: String
}

@MainActor
final class FluxMaxClient: ObservableObject {
    static let shared = FluxMaxClient()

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
    @Published var folders: [FluxFolderItem] = []
    @Published var contacts: [FluxUserItem] = []
    @Published var accountSlots: [FluxAccountSlot] = []
    @Published var activeAccountSlotId: String = "default"
    @Published var ghostReadEnabled: Bool = UserDefaults.standard.bool(forKey: "flux_ghost_read")
    @Published var hideTypingEnabled: Bool = UserDefaults.standard.bool(forKey: "flux_hide_typing")
    @Published var stickerSets: [FluxStickerSetItem] = []
    @Published var animojiSets: [FluxStickerSetItem] = []
    @Published var searchResults: [FluxChatItem] = []
    @Published var messageSearchResults: [FluxMessageItem] = []
    @Published var pendingJumpMessageId: Int64? = nil
    @Published var stories: [FluxStoryItem] = []
    @Published var sessions: [FluxSessionItem] = []
    @Published var messagesByChat: [Int64: [FluxMessageItem]] = [:]
    @Published var uploadProgressByMsgId: [Int64: Float] = [:]
    @Published var activeCall: FluxActiveCall? = nil
    @Published var activeGroupCall: FluxGroupCallItem? = nil
    @Published var callHistory: [FluxCallHistoryItem] = []
    @Published var isAuthBusy: Bool = false
    @Published var authError: String? = nil
    @Published var vpnBypassEnabled: Bool = true
    @Published var vpnActiveDetected: Bool = false
    @Published var networkRouteText: String = "Прямой маршрут"
    @Published var keepDeletedMessages: Bool = false
    @Published var keepEditHistory: Bool = true
    @Published var hideTyping: Bool = false
    @Published var ghostRead: Bool = false
    @Published var storyArchiveEnabled: Bool = false
    @Published var archivedStories: [FluxArchivedStoryRecord] = []
    private var storyArchiveTimer: Timer? = nil
    @Published var pendingDeepLinkChat: FluxChatItem? = nil
    @Published var pendingDeepLinkBanner: String? = nil
    @Published var inAppBanner: FluxInAppBannerItem? = nil
    private var inAppBannerDismissTask: Task<Void, Never>? = nil
    @Published var voiceTranscriptions: [Int64: String] = [:]
    @Published var transcribingMessageIds: Set<Int64> = []
    @Published var draftsByChat: [Int64: String] = [:]
    @Published var serverPrivacy: FluxServerPrivacyItem = FluxServerPrivacyItem()
    @Published var blockedUsers: [FluxUserItem] = []
    @Published var twoFactorStatus: FluxTwoFactorStatusItem = FluxTwoFactorStatusItem()
    @Published var ownProfilePhotos: [FluxProfilePhotoItem] = []
    @Published var scheduledMessagesByChat: [Int64: [FluxMessageItem]] = [:]
    @Published var activeLiveLocations: [FluxLiveLocationSessionItem] = []
    @Published var botCommandsByChat: [Int64: [FluxBotCommandItem]] = [:]
    @Published var pendingSharedPayload: FluxIosSharedPayload? = nil

    func showInAppBanner(_ message: String, tone: FluxInAppBannerTone? = nil, title: String? = nil) {
        let cleaned = message.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return }
        let resolvedTone = tone ?? FluxInAppBannerTone.infer(from: cleaned)
        let resolvedTitle = title ?? resolvedTone.defaultTitle
        let item = FluxInAppBannerItem(title: resolvedTitle, message: cleaned, tone: resolvedTone)
        inAppBannerDismissTask?.cancel()
        withAnimation(.spring(response: 0.36, dampingFraction: 0.78)) {
            inAppBanner = item
        }
        let feedback = UINotificationFeedbackGenerator()
        switch resolvedTone {
        case .success: feedback.notificationOccurred(.success)
        case .error: feedback.notificationOccurred(.error)
        case .warning: feedback.notificationOccurred(.warning)
        case .info: break
        }
        let targetId = item.id
        let waitNanos = UInt64(resolvedTone.durationSec * 1_000_000_000)
        inAppBannerDismissTask = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: waitNanos)
            guard !Task.isCancelled, let self, self.inAppBanner?.id == targetId else { return }
            withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                self.inAppBanner = nil
            }
        }
    }

    func dismissInAppBanner() {
        inAppBannerDismissTask?.cancel()
        inAppBannerDismissTask = nil
        withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
            inAppBanner = nil
        }
    }

    let callSignalSubject = PassthroughSubject<MaxCallSignal, Never>()

    private static let lastNotifiedTimestampsKey = "flux_ios_last_notified_ts_by_chat_v1"
    private var activeChatId: Int64? = nil
    private var bgTaskId: UIBackgroundTaskIdentifier = .invalid
    private var lastNotifiedTimestampByChat: [Int64: Int64] = [:]
    private var lastNotifiedIncomingCallId: String? = nil
    private var isInBackground: Bool = false
    private var rawFolders: [MaxFolder] = []

    deinit {
        watchers.forEach { $0.cancel() }
        watchers.removeAll()
    }

    private func loadNotifiedTimestamps() {
        guard let raw = UserDefaults.standard.dictionary(forKey: Self.lastNotifiedTimestampsKey) else { return }
        var restored: [Int64: Int64] = [:]
        for (k, v) in raw {
            if let cid = Int64(k), let ts = (v as? NSNumber)?.int64Value, ts > 0 {
                restored[cid] = ts
            }
        }
        lastNotifiedTimestampByChat = restored
    }

    private func saveNotifiedTimestamps() {
        var encoded: [String: NSNumber] = [:]
        for (cid, ts) in lastNotifiedTimestampByChat where ts > 0 {
            encoded[String(cid)] = NSNumber(value: ts)
        }
        UserDefaults.standard.set(encoded, forKey: Self.lastNotifiedTimestampsKey)
    }

    func onAppBecameActive() {
        isInBackground = false
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
        FluxIosBackgroundKeepAlive.shared.refreshStatus()
        engine.setAppInForeground(inForeground: true)
        FluxBadgesService.shared.setAppForeground(active: true)
        if case .ready = authStage {
            refreshStories()
        }
    }

    func onAppEnteredBackground() {
        isInBackground = true
        engine.setAppInForeground(inForeground: false)
        FluxBadgesService.shared.setAppForeground(active: false)
        engine.keepAliveTick()
        // Keep socket alive during the iOS background grace window (~25-30s) and continuously if location keep-alive is enabled
        if bgTaskId != .invalid {
            UIApplication.shared.endBackgroundTask(bgTaskId)
            bgTaskId = .invalid
        }
        bgTaskId = UIApplication.shared.beginBackgroundTask(withName: "FluxKeepAlive") { [weak self] in
            Task { @MainActor in
                guard let self else { return }
                if self.bgTaskId != .invalid {
                    UIApplication.shared.endBackgroundTask(self.bgTaskId)
                    self.bgTaskId = .invalid
                }
            }
        }
    }

    private func deliverLocalNotificationsIfNeeded(for updatedChats: [FluxChatItem]) {
        let defaults = UserDefaults.standard
        let masterEnabled = defaults.object(forKey: "flux_notif_master") as? Bool ?? true
        guard masterEnabled else { return }
        let nowSec = Int64(Date().timeIntervalSince1970)
        var changed = false

        for chat in updatedChats where !chat.isMuted && chat.unreadCount > 0 && !chat.isLastOutgoing {
            let lastTs = chat.lastTimestamp
            guard lastTs > 0 else { continue }
            // Avoid alerting stale historical chats (>24h old)
            if nowSec > lastTs && (nowSec - lastTs) > 86_400 { continue }
            let prevNotified = lastNotifiedTimestampByChat[chat.id] ?? 0
            let canNotifyChat = isInBackground || activeChatId != chat.id
            if lastTs > prevNotified && canNotifyChat {
                let scopePrefix = chat.isChannel ? "channel" : (chat.isGroup ? "group" : "private")
                let scopeEnabled = defaults.object(forKey: "flux_notif_\(scopePrefix)_enabled") as? Bool ?? true
                guard scopeEnabled else { continue }
                let showPreview = defaults.object(forKey: "flux_notif_\(scopePrefix)_preview") as? Bool ?? true
                let playSound = defaults.object(forKey: "flux_notif_\(scopePrefix)_sound") as? Bool ?? true

                let hideLockScreen = defaults.object(forKey: "flux_hide_lockscreen_preview") as? Bool ?? true
                lastNotifiedTimestampByChat[chat.id] = lastTs
                changed = true
                let content = UNMutableNotificationContent()
                if hideLockScreen {
                    content.title = "flux"
                    content.body = "Новое уведомление"
                } else {
                    content.title = chat.title.isEmpty ? "flux" : chat.title
                    content.body = (!showPreview || chat.lastMessage.isEmpty) ? "Новое уведомление" : chat.lastMessage
                }
                content.sound = playSound ? .default : nil
                content.categoryIdentifier = "FLUX_MESSAGE_CATEGORY"
                content.userInfo = ["chatId": chat.id]
                if #available(iOS 15.0, *) {
                    content.interruptionLevel = .active
                }
                let req = UNNotificationRequest(
                    identifier: "max_bg_\(chat.id)_\(lastTs)",
                    content: content,
                    trigger: nil
                )
                UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
            }
        }
        if changed {
            saveNotifiedTimestamps()
        }
    }

    func performBackgroundSync() async -> Bool {
        if UIApplication.shared.applicationState == .background {
            isInBackground = true
        }
        if !started {
            start()
        }
        if isInBackground {
            engine.setAppInForeground(inForeground: false)
        }
        let ok = (try? await engine.syncNowOnce().boolValue) ?? false
        try? await Task.sleep(nanoseconds: 1_500_000_000)
        deliverLocalNotificationsIfNeeded(for: chats)
        return ok
    }

    func start() {
        guard !started else { return }
        started = true
        loadNotifiedTimestamps()
        if UIApplication.shared.applicationState == .background {
            isInBackground = true
            engine.setAppInForeground(inForeground: false)
        }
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

        let savedKeepEdits = UserDefaults.standard.object(forKey: "flux_keep_edit_history") as? Bool ?? true
        keepEditHistory = savedKeepEdits
        engine.setKeepEditHistory(enabled: savedKeepEdits)

        storyArchiveEnabled = UserDefaults.standard.bool(forKey: "flux_story_archive_enabled")
        reloadArchivedStories()
        storyArchiveTimer = Timer.scheduledTimer(withTimeInterval: 60.0, repeats: true) { [weak self] _ in
            guard let self, self.storyArchiveEnabled else { return }
            let snapshot = self.stories
            Task.detached(priority: .utility) { [weak self] in
                await self?.processStoryArchive(activeStories: snapshot)
            }
        }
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
                    self.syncCurrentUserIntoActiveSlot(mapped)
                    FluxBadgesService.shared.pingUserIfNeeded(userId: mapped.id, name: mapped.fullName, phone: mapped.phone)
                    FluxBadgeStore.shared.syncCurrentUserFlags(userId: mapped.id)
                }
            }
        })

        watchers.append(engine.watchChats { [weak self] list in
            DispatchQueue.main.async {
                guard let self else { return }
                let mapped = list.map(Self.mapChat)
                let hadInitialChats = !self.chats.isEmpty
                let hadPersistedBaseline = !self.lastNotifiedTimestampByChat.isEmpty
                self.chats = mapped
                self.rebuildFolders()
                let totalUnread = mapped.filter { !$0.isMuted && !$0.isArchived }.reduce(0) { $0 + max(0, $1.unreadCount) }
                if #available(iOS 16.0, *) {
                    UNUserNotificationCenter.current().setBadgeCount(totalUnread, withCompletionHandler: nil)
                } else {
                    UIApplication.shared.applicationIconBadgeNumber = totalUnread
                }
                if (hadInitialChats || hadPersistedBaseline) && self.isInBackground {
                    self.deliverLocalNotificationsIfNeeded(for: mapped)
                } else if !hadPersistedBaseline {
                    for chat in mapped where chat.lastTimestamp > 0 {
                        self.lastNotifiedTimestampByChat[chat.id] = max(self.lastNotifiedTimestampByChat[chat.id] ?? 0, chat.lastTimestamp)
                    }
                    if !self.lastNotifiedTimestampByChat.isEmpty {
                        self.saveNotifiedTimestamps()
                    }
                }
            }
        })

        watchers.append(engine.watchFolders { [weak self] list in
            DispatchQueue.main.async {
                guard let self else { return }
                self.rawFolders = list
                self.rebuildFolders()
            }
        })

        watchers.append(engine.watchStickerSets { [weak self] list in
            DispatchQueue.main.async {
                self?.stickerSets = list.map(Self.mapStickerSet)
            }
        })

        watchers.append(engine.watchStories { [weak self] list in
            DispatchQueue.main.async {
                guard let self else { return }
                let mapped = list.filter { $0.isPublishedToServer }.map {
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
                        expiresAtSec: $0.expiresAtSec,
                        isViewed: $0.isViewed,
                        isPublishedToServer: $0.isPublishedToServer,
                        authorId: $0.authorId,
                        ownerType: Int($0.ownerType)
                    )
                }
                self.stories = mapped
                if self.storyArchiveEnabled {
                    Task.detached(priority: .utility) { [weak self] in
                        await self?.processStoryArchive(activeStories: mapped)
                    }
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
                guard let self else { return }
                if let call {
                    let connectedDate: Date? = call.connectedAtMillis > 0
                        ? Date(timeIntervalSince1970: TimeInterval(call.connectedAtMillis) / 1000.0)
                        : nil
                    let mappedIce = call.iceServers.map {
                        FluxIceServerItem(urls: $0.urls, username: $0.username, credential: $0.credential)
                    }
                    self.activeCall = FluxActiveCall(
                        id: call.callId,
                        peerUserId: call.peerUserId,
                        peerName: call.peerName,
                        peerAvatarUrl: call.peerAvatarUrl,
                        isOutgoing: call.isOutgoing,
                        isVideo: call.isVideo,
                        phase: call.phase,
                        connectedAt: connectedDate,
                        iceServers: mappedIce
                    )
                    if call.phase == .incomingRinging && self.lastNotifiedIncomingCallId != call.callId {
                        self.lastNotifiedIncomingCallId = call.callId
                        self.postIncomingCallNotification(
                            callId: call.callId,
                            peerName: call.peerName,
                            isVideo: call.isVideo
                        )
                    }
                    FluxIosCallKitManager.shared.sync(call: self.activeCall, client: self)
                } else {
                    self.activeCall = nil
                    self.lastNotifiedIncomingCallId = nil
                    FluxIosCallKitManager.shared.sync(call: nil, client: self)
                }
            }
        })

        watchers.append(engine.watchUploadProgress { [weak self] rawMap in
            DispatchQueue.main.async {
                var mapped: [Int64: Float] = [:]
                for (key, value) in rawMap {
                    mapped[key.int64Value] = value.floatValue
                }
                self?.uploadProgressByMsgId = mapped
            }
        })

        watchers.append(engine.watchActiveGroupCall { [weak self] raw in
            DispatchQueue.main.async {
                guard let self else { return }
                if let raw {
                    self.activeGroupCall = Self.mapGroupCall(raw)
                } else {
                    self.activeGroupCall = nil
                }
            }
        })

        watchers.append(engine.watchServerPrivacy { [weak self] sp in
            DispatchQueue.main.async {
                self?.serverPrivacy = FluxServerPrivacyItem(
                    lastSeenMode: Int(sp.lastSeenMode),
                    phoneMode: Int(sp.phoneMode),
                    callsMode: Int(sp.callsMode),
                    groupsMode: Int(sp.groupsMode),
                    findByPhone: sp.findByPhone,
                    syncedFromServer: sp.syncedFromServer
                )
            }
        })

        watchers.append(engine.watchBlockedUsers { [weak self] list in
            DispatchQueue.main.async {
                self?.blockedUsers = list.map(Self.mapUser)
            }
        })

        watchers.append(engine.watchTwoFactorStatus { [weak self] st in
            DispatchQueue.main.async {
                self?.twoFactorStatus = FluxTwoFactorStatusItem(
                    isEnabled: st.isEnabled,
                    hint: st.hint,
                    email: st.email,
                    minPasswordLength: Int(st.minPasswordLength),
                    isLoaded: st.isLoaded
                )
            }
        })

        watchers.append(engine.watchCallSignals { [weak self] signal in
            DispatchQueue.main.async {
                self?.callSignalSubject.send(signal)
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
                guard let self else { return }
                self.isAuthBusy = false
                self.authError = msg
                if self.authStage == .ready {
                    self.showInAppBanner(msg, tone: .error)
                }
            }
        })

        watchers.append(engine.watchVoiceTranscriptions { [weak self] rawMap in
            DispatchQueue.main.async {
                var mapped: [Int64: String] = [:]
                for (key, value) in rawMap {
                    mapped[key.int64Value] = value
                }
                self?.voiceTranscriptions = mapped
            }
        })

        watchers.append(engine.watchTranscribingIds { [weak self] rawSet in
            DispatchQueue.main.async {
                self?.transcribingMessageIds = Set(rawSet.map { $0.int64Value })
            }
        })

        watchers.append(engine.watchDraftsByChat { [weak self] rawMap in
            DispatchQueue.main.async {
                var mapped: [Int64: String] = [:]
                for (key, value) in rawMap {
                    mapped[key.int64Value] = value
                }
                self?.draftsByChat = mapped
            }
        })

        watchers.append(engine.watchIncomingAlerts { [weak self] msg in
            DispatchQueue.main.async {
                self?.postLocalNotification(msg: msg)
            }
        })

        watchers.append(engine.watchScheduledMessages { [weak self] rawMap in
            DispatchQueue.main.async {
                var mapped: [Int64: [FluxMessageItem]] = [:]
                for (key, value) in rawMap {
                    mapped[key.int64Value] = value.map(Self.mapMessage)
                }
                self?.scheduledMessagesByChat = mapped
            }
        })

        watchers.append(engine.watchActiveLiveLocations { [weak self] rawMap in
            DispatchQueue.main.async {
                let sessions: [FluxLiveLocationSessionItem] = rawMap.values.map { s in
                    FluxLiveLocationSessionItem(
                        chatId: s.chatId,
                        messageId: s.messageId,
                        latitude: s.latitude,
                        longitude: s.longitude,
                        startedAtSec: s.startedAtSec,
                        expiresAtSec: s.expiresAtSec,
                        durationMinutes: Int(s.durationMinutes)
                    )
                }.sorted { $0.startedAtSec < $1.startedAtSec }
                self?.activeLiveLocations = sessions
            }
        })

        watchers.append(engine.watchBotCommands { [weak self] rawMap in
            DispatchQueue.main.async {
                var mapped: [Int64: [FluxBotCommandItem]] = [:]
                for (key, value) in rawMap {
                    mapped[key.int64Value] = value.map { cmd in
                        FluxBotCommandItem(command: cmd.command, subtitle: cmd.descriptionText)
                    }
                }
                self?.botCommandsByChat = mapped
            }
        })

        loadSavedAccountSlots()
        engine.start(accountSlotId: activeAccountSlotId)
    }

    // MARK: - Multi-Account Slots

    private static let accountsStorageKey = "flux_ios_account_slots_v1"
    private static let activeAccountStorageKey = "flux_ios_active_account_slot_v1"

    private func loadSavedAccountSlots() {
        let savedActive = UserDefaults.standard.string(forKey: Self.activeAccountStorageKey) ?? "default"
        activeAccountSlotId = savedActive
        if let raw = UserDefaults.standard.data(forKey: Self.accountsStorageKey),
           let decoded = try? JSONDecoder().decode([FluxAccountSlot].self, from: raw),
           !decoded.isEmpty {
            accountSlots = decoded
        } else {
            accountSlots = [
                FluxAccountSlot(id: "default", userId: 0, displayName: "Основной аккаунт", phone: "", username: "", avatarUrl: nil)
            ]
        }
    }

    private func persistAccountSlots() {
        UserDefaults.standard.set(activeAccountSlotId, forKey: Self.activeAccountStorageKey)
        if let encoded = try? JSONEncoder().encode(accountSlots) {
            UserDefaults.standard.set(encoded, forKey: Self.accountsStorageKey)
        }
    }

    func syncCurrentUserIntoActiveSlot(_ user: FluxUserItem) {
        guard user.id != 0 else { return }
        if let idx = accountSlots.firstIndex(where: { $0.id == activeAccountSlotId }) {
            accountSlots[idx].userId = user.id
            accountSlots[idx].displayName = user.fullName
            accountSlots[idx].phone = user.phone
            accountSlots[idx].username = user.username
            accountSlots[idx].avatarUrl = user.avatarUrl
        } else {
            accountSlots.append(
                FluxAccountSlot(
                    id: activeAccountSlotId,
                    userId: user.id,
                    displayName: user.fullName,
                    phone: user.phone,
                    username: user.username,
                    avatarUrl: user.avatarUrl
                )
            )
        }
        persistAccountSlots()
    }

    func switchAccount(slotId: String) {
        guard slotId != activeAccountSlotId else { return }
        activeAccountSlotId = slotId
        persistAccountSlots()
        chats = []
        messagesByChat = [:]
        activeChatId = nil
        FluxBadgesService.shared.resetSessionPing()
        engine.switchAccountSlot(accountSlotId: slotId)
    }

    func addNewAccountSlot() {
        let newId = "acc_\(Int(Date().timeIntervalSince1970))"
        accountSlots.append(
            FluxAccountSlot(id: newId, userId: 0, displayName: "Новый аккаунт", phone: "", username: "", avatarUrl: nil)
        )
        activeAccountSlotId = newId
        persistAccountSlots()
        chats = []
        messagesByChat = [:]
        activeChatId = nil
        FluxBadgesService.shared.resetSessionPing()
        engine.switchAccountSlot(accountSlotId: newId)
    }

    func removeAccountSlot(_ slotId: String) {
        guard slotId != activeAccountSlotId, accountSlots.count > 1 else { return }
        accountSlots.removeAll { $0.id == slotId }
        persistAccountSlots()
    }

    private func requestLocalNotificationPermission() {
        Task {
            _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
        }
    }

    private func postLocalNotification(msg: MaxMessage) {
        let defaults = UserDefaults.standard
        let masterEnabled = defaults.object(forKey: "flux_notif_master") as? Bool ?? true
        guard masterEnabled else { return }

        let chat = chats.first(where: { $0.id == msg.chatId })
        let isMuted = chat?.isMuted ?? false
        guard !isMuted else { return }
        // Don't spam banner if the user is actively viewing this exact chat in foreground,
        // but ALWAYS notify when the app is in background or phone is locked!
        if !isInBackground && activeChatId == msg.chatId { return }

        let msgTs = msg.timestampSec > 0 ? msg.timestampSec : (msg.timestampMs / 1000)
        if msgTs > 0 {
            lastNotifiedTimestampByChat[msg.chatId] = max(lastNotifiedTimestampByChat[msg.chatId] ?? 0, msgTs)
            saveNotifiedTimestamps()
        }

        let scopePrefix: String
        if chat?.isChannel == true {
            scopePrefix = "channel"
        } else if chat?.isGroup == true {
            scopePrefix = "group"
        } else {
            scopePrefix = "private"
        }
        let scopeEnabled = defaults.object(forKey: "flux_notif_\(scopePrefix)_enabled") as? Bool ?? true
        guard scopeEnabled else { return }
        let showPreview = defaults.object(forKey: "flux_notif_\(scopePrefix)_preview") as? Bool ?? true
        let playSound = defaults.object(forKey: "flux_notif_\(scopePrefix)_sound") as? Bool ?? true

        let chatTitle = chat?.title ?? msg.senderName
        let bodyText: String
        if !showPreview {
            bodyText = "Новое сообщение"
        } else if FluxGifProtocol.shared.isGifMessage(text: msg.text) {
            bodyText = "🎞 GIF"
        } else {
            let formatted = MaxMappers.shared.formatMessagePreview(msg: msg)
            bodyText = formatted.isEmpty ? "Новое сообщение" : formatted
        }

        let hideLockScreen = defaults.object(forKey: "flux_hide_lockscreen_preview") as? Bool ?? true
        let content = UNMutableNotificationContent()
        if hideLockScreen {
            content.title = "flux"
            content.body = "Новое уведомление"
        } else {
            content.title = chatTitle.isEmpty ? "flux" : chatTitle
            if showPreview, let chat, (chat.isGroup || chat.isChannel), !msg.senderName.isEmpty {
                content.subtitle = msg.senderName
            }
            content.body = bodyText
        }
        content.sound = playSound ? .default : nil
        content.categoryIdentifier = "FLUX_MESSAGE_CATEGORY"
        content.userInfo = ["chatId": msg.chatId]
        if #available(iOS 15.0, *) {
            content.interruptionLevel = .active
        }

        let req = UNNotificationRequest(
            identifier: "max_msg_\(msg.chatId)_\(msg.id)",
            content: content,
            trigger: nil
        )
        UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
    }

    private func postIncomingCallNotification(callId: String, peerName: String, isVideo: Bool) {
        let defaults = UserDefaults.standard
        let masterEnabled = defaults.object(forKey: "flux_notif_master") as? Bool ?? true
        let callsEnabled = defaults.object(forKey: "flux_notif_calls_enabled") as? Bool ?? true
        guard masterEnabled && callsEnabled else { return }
        let hideLockScreen = defaults.object(forKey: "flux_hide_lockscreen_preview") as? Bool ?? true

        let content = UNMutableNotificationContent()
        if hideLockScreen {
            content.title = "flux"
            content.body = "Новое уведомление"
        } else {
            content.title = peerName.isEmpty ? "Входящий звонок MAX" : peerName
            content.body = isVideo ? "Входящий видеозвонок MAX" : "Входящий аудиозвонок MAX"
        }
        content.sound = .default
        if #available(iOS 15.0, *) {
            content.interruptionLevel = .timeSensitive
        }
        let req = UNNotificationRequest(
            identifier: "max_call_\(callId)",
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

    // MARK: - Privacy (Keep Deleted Messages & Edit History) & Cache Optimization

    func setKeepDeletedMessages(_ enabled: Bool) {
        keepDeletedMessages = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_keep_deleted_messages")
        UserDefaults.standard.synchronize()
        engine.setKeepDeletedMessages(enabled: enabled)
    }

    func setKeepEditHistory(_ enabled: Bool) {
        keepEditHistory = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_keep_edit_history")
        UserDefaults.standard.synchronize()
        engine.setKeepEditHistory(enabled: enabled)
    }

    func setGhostReadEnabled(_ enabled: Bool) {
        ghostReadEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_ghost_read")
    }

    func setHideTypingEnabled(_ enabled: Bool) {
        hideTypingEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_hide_typing")
    }

    func setStoryArchiveEnabled(_ enabled: Bool) {
        storyArchiveEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: "flux_story_archive_enabled")
        if enabled {
            let snapshot = stories
            Task.detached(priority: .utility) { [weak self] in
                await self?.processStoryArchive(activeStories: snapshot)
            }
        }
    }

    static func storyArchiveDirectory() -> URL {
        let base = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        let dir = base.appendingPathComponent("flux_story_archive", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    func reloadArchivedStories() {
        let dir = Self.storyArchiveDirectory()
        let indexUrl = dir.appendingPathComponent("index.json")
        guard let data = try? Data(contentsOf: indexUrl),
              let decoded = try? JSONDecoder().decode([FluxArchivedStoryRecord].self, from: data) else {
            DispatchQueue.main.async { self.archivedStories = [] }
            return
        }
        let valid = decoded
            .filter { FileManager.default.fileExists(atPath: $0.localFilePath) }
            .sorted { ($0.createdAtSec > 0 ? $0.createdAtSec : $0.archivedAtSec) > ($1.createdAtSec > 0 ? $1.createdAtSec : $1.archivedAtSec) }
        DispatchQueue.main.async {
            self.archivedStories = valid
        }
    }

    func archivedStoriesForUser(userId: Int64, chatId: Int64 = 0) -> [FluxStoryItem] {
        var targets = Set<Int64>()
        if userId != 0 { targets.insert(userId) }
        if chatId != 0 { targets.insert(chatId) }
        guard !targets.isEmpty else { return [] }
        return archivedStories
            .filter { (targets.contains($0.authorId) || targets.contains($0.chatId)) && FileManager.default.fileExists(atPath: $0.localFilePath) }
            .map { $0.toStoryItem() }
    }

    func clearStoryArchive() {
        let dir = Self.storyArchiveDirectory()
        try? FileManager.default.removeItem(at: dir)
        DispatchQueue.main.async {
            self.archivedStories = []
        }
    }

    func deleteArchivedStory(storyId: Int64) {
        let dir = Self.storyArchiveDirectory()
        let indexUrl = dir.appendingPathComponent("index.json")
        let fm = FileManager.default
        if let target = archivedStories.first(where: { $0.id == storyId }) {
            try? fm.removeItem(atPath: target.localFilePath)
        }
        let updated = archivedStories.filter { $0.id != storyId }
        if let data = try? JSONEncoder().encode(updated) {
            try? data.write(to: indexUrl, options: .atomic)
        }
        DispatchQueue.main.async {
            self.archivedStories = updated
        }
    }

    private func processStoryArchive(activeStories: [FluxStoryItem]) async {
        let nowSec = Int64(Date().timeIntervalSince1970)
        let dir = Self.storyArchiveDirectory()
        let indexUrl = dir.appendingPathComponent("index.json")
        let pendingUrl = dir.appendingPathComponent("pending.json")
        let fm = FileManager.default

        var archived: [FluxArchivedStoryRecord] = {
            guard let d = try? Data(contentsOf: indexUrl),
                  let arr = try? JSONDecoder().decode([FluxArchivedStoryRecord].self, from: d) else { return [] }
            return arr.filter { fm.fileExists(atPath: $0.localFilePath) }
        }()
        var archivedIds = Set(archived.map(\.id))

        var pendingMap: [Int64: FluxPendingStoryRecord] = {
            guard let d = try? Data(contentsOf: pendingUrl),
                  let arr = try? JSONDecoder().decode([FluxPendingStoryRecord].self, from: d) else { return [:] }
            return Dictionary(uniqueKeysWithValues: arr.map { ($0.id, $0) })
        }()

        var activeIds = Set<Int64>()
        for s in activeStories where s.id != 0 {
            activeIds.insert(s.id)
            if archivedIds.contains(s.id) {
                pendingMap.removeValue(forKey: s.id)
                continue
            }
            let createdSec = s.createdAtSec > 0 ? s.createdAtSec : nowSec
            let expiresSec = s.expiresAtSec > createdSec ? s.expiresAtSec : (createdSec + 86_400)
            let prev = pendingMap[s.id]
            pendingMap[s.id] = FluxPendingStoryRecord(
                id: s.id,
                authorId: s.authorId != 0 ? s.authorId : s.chatId,
                chatId: s.chatId != 0 ? s.chatId : s.authorId,
                authorName: s.authorName.isEmpty ? (prev?.authorName ?? "Пользователь") : s.authorName,
                authorAvatarUrl: s.authorAvatarUrl ?? prev?.authorAvatarUrl,
                mediaUrl: (s.mediaUrl?.isEmpty == false ? s.mediaUrl : nil) ?? prev?.mediaUrl,
                localPath: (s.localPath?.isEmpty == false ? s.localPath : nil) ?? prev?.localPath,
                isVideo: s.isVideo,
                caption: s.caption.isEmpty ? (prev?.caption ?? "") : s.caption,
                createdAtSec: createdSec,
                expiresAtSec: expiresSec,
                firstSeenSec: prev?.firstSeenSec ?? nowSec
            )
        }

        let leadWindowSec: Int64 = 300 // 5 minutes before expiry
        var changed = false
        var removeKeys: [Int64] = []

        for (sid, item) in pendingMap {
            if archivedIds.contains(sid) {
                removeKeys.append(sid)
                continue
            }
            let expiresSec = item.expiresAtSec > 0 ? item.expiresAtSec : (item.createdAtSec + 86_400)
            let remainingSec = expiresSec - nowSec
            let disappearedEarly = !activeStories.isEmpty && !activeIds.contains(sid)
            guard remainingSec <= leadWindowSec || disappearedEarly else { continue }

            let ext = item.isVideo ? "mp4" : "jpg"
            let destUrl = dir.appendingPathComponent("story_\(sid).\(ext)")
            var saved = fm.fileExists(atPath: destUrl.path)
            if !saved, let lp = item.localPath, fm.fileExists(atPath: lp) {
                try? fm.copyItem(atPath: lp, toPath: destUrl.path)
                saved = fm.fileExists(atPath: destUrl.path)
            }
            if !saved, let urlStr = item.mediaUrl, let url = URL(string: urlStr) {
                if let (data, resp) = try? await URLSession.shared.data(from: url),
                   let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode),
                   data.count > 128 {
                    try? data.write(to: destUrl, options: .atomic)
                    saved = fm.fileExists(atPath: destUrl.path)
                }
            }
            if saved {
                archived.insert(
                    FluxArchivedStoryRecord(
                        id: item.id,
                        authorId: item.authorId,
                        chatId: item.chatId,
                        authorName: item.authorName,
                        authorAvatarUrl: item.authorAvatarUrl,
                        localFilePath: destUrl.path,
                        mediaUrl: item.mediaUrl,
                        isVideo: item.isVideo,
                        caption: item.caption,
                        createdAtSec: item.createdAtSec,
                        expiresAtSec: expiresSec,
                        archivedAtSec: nowSec
                    ),
                    at: 0
                )
                archivedIds.insert(sid)
                removeKeys.append(sid)
                changed = true
            } else if nowSec - expiresSec > 129_600 {
                removeKeys.append(sid)
            }
        }

        for k in removeKeys { pendingMap.removeValue(forKey: k) }
        if let pData = try? JSONEncoder().encode(Array(pendingMap.values)) {
            try? pData.write(to: pendingUrl, options: .atomic)
        }
        if changed {
            var seen = Set<Int64>()
            let dedup = archived.filter { seen.insert($0.id).inserted }
                .sorted { ($0.createdAtSec > 0 ? $0.createdAtSec : $0.archivedAtSec) > ($1.createdAtSec > 0 ? $1.createdAtSec : $1.archivedAtSec) }
            if let iData = try? JSONEncoder().encode(dedup) {
                try? iData.write(to: indexUrl, options: .atomic)
            }
            await MainActor.run {
                self.archivedStories = dedup
            }
        }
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

    func sendBotCallback(chatId: Int64, messageId: Int64, payload: String, intent: String = "DEFAULT", callbackId: String = "") {
        engine.sendBotCallbackWithIntent(chatId: chatId, messageId: messageId, callbackPayload: payload, intent: intent, callbackId: callbackId)
    }

    func buildBotMiniAppUrl(botUserId: Int64, chatId: Int64, rawUrl: String) -> String {
        engine.buildBotMiniAppUrl(botUserId: botUserId, chatId: chatId, rawUrl: rawUrl)
    }

    func requestBotMiniAppUrl(botUserId: Int64, chatId: Int64, rawUrl: String, startParam: String = "") async -> String {
        await withCheckedContinuation { cont in
            engine.requestBotMiniAppUrlAsync(
                botUserId: botUserId,
                chatId: chatId,
                rawUrl: rawUrl,
                startParam: startParam,
                platform: "ios"
            ) { url in
                cont.resume(returning: url)
            }
        }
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
            let msg = err ?? "Вход по QR-коду MAX подтверждён"
            pendingDeepLinkBanner = nil
            showInAppBanner(msg, tone: err == nil ? .success : .error)
            return
        }
        if resolved.kind == "CALL_LINK" {
            let err = await joinVideoCallByLink(joinLink: resolved.url.isEmpty ? trimmed : resolved.url, isVideo: true)
            if let err, !err.isEmpty {
                pendingDeepLinkBanner = nil
                showInAppBanner(err, tone: .error)
            }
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
        try? await engine.refreshChats(force: true)
    }

    func searchChats(_ query: String) async {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty {
            searchResults = []
            messageSearchResults = []
            return
        }
        async let chatsTask: [FluxChatItem] = {
            if let res = try? await engine.searchChatsAndUsers(query: trimmed) {
                return res.map(Self.mapChat)
            }
            return []
        }()
        async let msgsTask: [FluxMessageItem] = await withCheckedContinuation { cont in
            engine.searchMessagesGlobalAsync(query: trimmed) { list in
                cont.resume(returning: list.map(Self.mapMessage))
            }
        }
        var results = await chatsTask
        let lower = trimmed.lowercased()
        let savedAliases = ["избранное", "избран", "saved", "saved messages", "заметки", "мои заметки"]
        if savedAliases.contains(where: { $0.contains(lower) || lower.contains($0) }) {
            if !results.contains(where: { $0.isSaved }) {
                if let existingSaved = chats.first(where: { $0.isSaved }) {
                    results.insert(existingSaved, at: 0)
                } else {
                    let fallbackSaved = FluxChatItem(
                        id: 0,
                        title: "Избранное",
                        lastMessage: "Личные заметки и сохранённые сообщения",
                        lastTimestamp: Int64(Date().timeIntervalSince1970),
                        unreadCount: 0,
                        isPinned: true,
                        isMuted: false,
                        isGroup: false,
                        isChannel: false,
                        isBot: false,
                        isSaved: true,
                        isLastOutgoing: false,
                        isLastRead: true,
                        typingText: nil,
                        avatarUrl: nil,
                        peerUserId: me.id > 0 ? me.id : nil,
                        isOnline: false,
                        isVerified: false,
                        memberCount: 1
                    )
                    results.insert(fallbackSaved, at: 0)
                }
            }
        }
        searchResults = results
        messageSearchResults = await msgsTask
    }

    func openChat(_ chatId: Int64) async {
        activeChatId = chatId
        engine.openChatSession(chatId: chatId)
    }

    func closeChat(_ chatId: Int64) {
        if activeChatId == chatId {
            activeChatId = nil
        }
        if !ghostReadEnabled {
            engine.markChatRead(chatId: chatId)
        }
        engine.closeChatSession()
    }

    func fetchMessageReadStatus(
        chatId: Int64,
        messageTimestampMs: Int64,
        senderId: Int64
    ) async -> (readBy: [FluxUserItem], unreadBy: [FluxUserItem]) {
        await withCheckedContinuation { cont in
            engine.fetchMessageReadStatusAsync(
                chatId: chatId,
                messageTimestampMs: messageTimestampMs,
                senderId: senderId
            ) { status in
                let read = status.readBy.map(Self.mapUser)
                let unread = status.unreadBy.map(Self.mapUser)
                cont.resume(returning: (read, unread))
            }
        }
    }

    func chatItemForUserProfile(userId: Int64, fallbackName: String, fallbackAvatarUrl: String?) -> FluxChatItem {
        if let existing = chats.first(where: { !$0.isGroup && !$0.isChannel && $0.peerUserId == userId }) {
            return existing
        }
        let knownUser = engine.userById(userId: userId)
        let displayTitle = knownUser?.fullName.isEmpty == false ? (knownUser?.fullName ?? fallbackName) : (fallbackName.isEmpty ? "Пользователь" : fallbackName)
        let avatar = knownUser?.avatarUrl ?? fallbackAvatarUrl
        return FluxChatItem(
            id: 0,
            title: displayTitle,
            lastMessage: "",
            lastTimestamp: 0,
            unreadCount: 0,
            isPinned: false,
            isMuted: false,
            isGroup: false,
            isChannel: false,
            isBot: knownUser?.isBot ?? false,
            isSaved: userId == me.id,
            isLastOutgoing: false,
            isLastRead: true,
            typingText: nil,
            avatarUrl: avatar,
            peerUserId: userId,
            isOnline: knownUser?.isOnline ?? false,
            isVerified: knownUser?.isVerified ?? false,
            memberCount: 0,
            webAppUrl: nil,
            draftText: ""
        )
    }

    private static func toKotlinEntities(_ items: [FluxTextEntityItem]) -> [MaxTextEntity] {
        items.map { item in
            let kKind: MaxTextEntityKind
            switch item.kind {
            case .bold: kKind = .bold
            case .italic: kKind = .italic
            case .underline: kKind = .underline
            case .strikethrough: kKind = .strikethrough
            case .code: kKind = .code
            case .spoiler: kKind = .spoiler
            case .url: kKind = .url
            case .animoji: kKind = .animoji
            }
            return MaxTextEntity(
                offset: Int32(item.offset),
                length: Int32(item.length),
                kind: kKind,
                url: item.url,
                entityId: item.entityId
            )
        }
    }

    func sendText(chatId: Int64, text: String, replyToId: Int64 = 0, entities: [FluxTextEntityItem] = []) async {
        if entities.isEmpty {
            engine.sendTextSimple(chatId: chatId, text: text, replyToMessageId: replyToId, silent: false)
        } else {
            engine.sendTextWithEntitiesSimple(
                chatId: chatId,
                text: text,
                entities: Self.toKotlinEntities(entities),
                replyToMessageId: replyToId,
                silent: false,
                scheduledTimeMs: 0
            )
        }
    }

    func sendTextScheduledOrSilent(
        chatId: Int64,
        text: String,
        replyToId: Int64 = 0,
        silent: Bool = false,
        scheduledTimeMs: Int64 = 0,
        entities: [FluxTextEntityItem] = []
    ) {
        if entities.isEmpty {
            engine.sendTextScheduledOrSilent(
                chatId: chatId,
                text: text,
                replyToMessageId: replyToId,
                silent: silent,
                scheduledTimeMs: scheduledTimeMs
            )
        } else {
            engine.sendTextWithEntitiesSimple(
                chatId: chatId,
                text: text,
                entities: Self.toKotlinEntities(entities),
                replyToMessageId: replyToId,
                silent: silent,
                scheduledTimeMs: scheduledTimeMs
            )
        }
    }

    func requestVoiceTranscription(chatId: Int64, messageId: Int64, mediaId: Int64) {
        engine.requestVoiceTranscription(chatId: chatId, messageId: messageId, mediaId: mediaId)
    }

    func saveDraft(chatId: Int64, text: String) {
        engine.saveChatDraft(chatId: chatId, text: text)
    }

    func updateChatDetails(chatId: Int64, title: String, description: String) {
        engine.updateChatDetails(chatId: chatId, title: title, description: description)
    }

    func addChatMember(chatId: Int64, userId: Int64) {
        engine.addChatMemberSimple(chatId: chatId, userId: userId)
    }

    func removeChatMember(chatId: Int64, userId: Int64) {
        engine.removeChatMember(chatId: chatId, userId: userId)
    }

    func setChatMemberAdmin(chatId: Int64, userId: Int64, makeAdmin: Bool) {
        engine.setChatMemberAdmin(chatId: chatId, userId: userId, makeAdmin: makeAdmin, permissions: 255)
    }

    func revokeChatInviteLink(chatId: Int64) {
        engine.revokeChatInviteLink(chatId: chatId)
    }

    func refreshChatInfo(chatId: Int64) {
        engine.refreshChatInfo(chatId: chatId)
    }

    func leaveChat(chatId: Int64) {
        engine.leaveChat(chatId: chatId)
    }

    func subscribeToChannel(chatId: Int64, inviteLink: String = "") async -> Bool {
        await withCheckedContinuation { cont in
            engine.subscribeToChannelAsync(chatId: chatId, inviteLink: inviteLink) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func unsubscribeFromChannel(chatId: Int64) async -> Bool {
        await withCheckedContinuation { cont in
            engine.unsubscribeFromChannelAsync(chatId: chatId) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func fetchChannelPostComments(channelChatId: Int64, postMessageId: Int64) async -> (threadChatId: Int64, comments: [FluxMessageItem]) {
        await withCheckedContinuation { cont in
            engine.fetchChannelPostCommentsAsync(channelChatId: channelChatId, postMessageId: postMessageId) { threadId, list in
                cont.resume(returning: (threadId.int64Value, list.map(Self.mapMessage)))
            }
        }
    }

    func sendChannelPostComment(channelChatId: Int64, postMessageId: Int64, threadChatId: Int64, text: String) async -> Bool {
        await withCheckedContinuation { cont in
            engine.sendChannelPostCommentAsync(
                channelChatId: channelChatId,
                postMessageId: postMessageId,
                threadChatId: threadChatId,
                text: text
            ) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func reactToStory(storyId: Int64, ownerId: Int64, ownerType: Int = 0, emoji: String) {
        engine.reactToStory(storyId: storyId, ownerId: ownerId, ownerType: Int32(ownerType), emoji: emoji)
    }

    func fetchPollVoters(chatId: Int64, messageId: Int64, pollId: Int64, answerId: Int) async -> [FluxUserItem] {
        await withCheckedContinuation { cont in
            engine.fetchPollVotersAsync(
                chatId: chatId,
                messageId: messageId,
                pollId: pollId,
                answerId: Int32(answerId)
            ) { users in
                cont.resume(returning: users.map(Self.mapUser))
            }
        }
    }

    func sendGif(chatId: Int64, gif: FluxGifItem) async {
        FluxGifService.shared.recordRecentGif(item: gif)
        let encoded = FluxGifProtocol.shared.encodeGifMessage(url: gif.gifUrl)
        engine.sendTextSimple(chatId: chatId, text: encoded, replyToMessageId: 0, silent: false)
    }

    // MARK: - iOS Stories

    func postPhotoStory(data: Data, caption: String) async -> Bool {
        authError = nil
        showInAppBanner("Публикация истории…", tone: .info)
        engine.keepAliveTick()
        let prepared = await Task.detached(priority: .userInitiated) {
            let norm = Self.normalizeStoryPhotoJpeg(data)
            let kBytes = Self.toKotlinBytes(norm.data)
            return (norm.data, norm.width, norm.height, kBytes)
        }.value
        engine.keepAliveTick()
        let fileName = "story_\(Int(Date().timeIntervalSince1970)).jpg"
        let localPath = persistStoryFile(data: prepared.0, fileName: fileName)
        let ok: Bool = await withCheckedContinuation { cont in
            engine.postStoryBytesWithSizeAsync(
                isVideo: false,
                fileName: fileName,
                mimeType: "image/jpeg",
                bytes: prepared.3,
                caption: caption,
                localPath: localPath,
                durationSec: 0,
                width: Int32(prepared.1),
                height: Int32(prepared.2)
            ) { posted in
                cont.resume(returning: posted != nil)
            }
        }
        if ok {
            showInAppBanner("История опубликована в MAX", tone: .success)
        }
        return ok
    }

    nonisolated private static func normalizeStoryPhotoJpeg(_ rawData: Data) -> (data: Data, width: Int, height: Int) {
        guard let image = UIImage(data: rawData) else { return (rawData, 1080, 1920) }
        let maxDim: CGFloat = 1920
        let size = image.size
        let longest = max(size.width, size.height)
        let targetSize: CGSize
        if longest > maxDim, longest > 0 {
            let scale = maxDim / longest
            targetSize = CGSize(width: max(2, floor(size.width * scale)), height: max(2, floor(size.height * scale)))
        } else {
            targetSize = CGSize(width: max(2, floor(size.width)), height: max(2, floor(size.height)))
        }
        // Even dimensions keep MAX/OneMe media transcoder happy
        let evenW = max(2, Int(targetSize.width) & ~1)
        let evenH = max(2, Int(targetSize.height) & ~1)
        let finalSize = CGSize(width: evenW, height: evenH)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: finalSize, format: format)
        let targetImage = renderer.image { ctx in
            UIColor.black.setFill()
            ctx.fill(CGRect(origin: .zero, size: finalSize))
            image.draw(in: CGRect(origin: .zero, size: finalSize))
        }
        return (targetImage.jpegData(compressionQuality: 0.88) ?? rawData, evenW, evenH)
    }

    func postVideoStory(data: Data, caption: String) async -> Bool {
        authError = nil
        showInAppBanner("Публикация видеоистории…", tone: .info)
        engine.keepAliveTick()
        let prepared = await Task.detached(priority: .userInitiated) {
            let norm = await Self.normalizeStoryVideoMp4(data)
            let kBytes = Self.toKotlinBytes(norm.data)
            return (norm.data, norm.width, norm.height, norm.durationSec, kBytes)
        }.value
        engine.keepAliveTick()
        let fileName = "story_\(Int(Date().timeIntervalSince1970)).mp4"
        let localPath = persistStoryFile(data: prepared.0, fileName: fileName)
        let ok: Bool = await withCheckedContinuation { cont in
            engine.postStoryBytesWithSizeAsync(
                isVideo: true,
                fileName: fileName,
                mimeType: "video/mp4",
                bytes: prepared.4,
                caption: caption,
                localPath: localPath,
                durationSec: Int32(max(1, prepared.3)),
                width: Int32(prepared.1),
                height: Int32(prepared.2)
            ) { posted in
                cont.resume(returning: posted != nil)
            }
        }
        if ok {
            showInAppBanner("Видеоистория опубликована в MAX", tone: .success)
        }
        return ok
    }

    nonisolated private static func normalizeStoryVideoMp4(_ rawData: Data) async -> (data: Data, width: Int, height: Int, durationSec: Int) {
        let tmpDir = FileManager.default.temporaryDirectory
        let token = UUID().uuidString
        // iOS PhotosPicker often hands back QuickTime .mov or HEVC streams; transcode to standard H.264 .mp4 for MAX.
        let srcUrl = tmpDir.appendingPathComponent("story_src_\(token).mov")
        let dstUrl = tmpDir.appendingPathComponent("story_out_\(token).mp4")
        defer {
            try? FileManager.default.removeItem(at: srcUrl)
            try? FileManager.default.removeItem(at: dstUrl)
        }
        do {
            try rawData.write(to: srcUrl, options: .atomic)
            let asset = AVURLAsset(url: srcUrl)
            let duration = CMTimeGetSeconds(asset.duration)
            let durSec = (duration.isFinite && duration > 0) ? max(1, min(60, Int(ceil(duration)))) : 15
            var width = 720
            var height = 1280
            if let track = asset.tracks(withMediaType: .video).first {
                let transformed = track.naturalSize.applying(track.preferredTransform)
                let w = Int(abs(transformed.width))
                let h = Int(abs(transformed.height))
                if w > 0, h > 0 {
                    width = max(2, w & ~1)
                    height = max(2, h & ~1)
                }
            }
            let preset = AVAssetExportSession.exportPresets(compatibleWith: asset).contains(AVAssetExportPreset1280x720)
                ? AVAssetExportPreset1280x720
                : AVAssetExportPresetHighestQuality
            if let exporter = AVAssetExportSession(asset: asset, presetName: preset) {
                exporter.outputURL = dstUrl
                exporter.outputFileType = .mp4
                exporter.shouldOptimizeForNetworkUse = true
                if duration.isFinite && duration > 60 {
                    exporter.timeRange = CMTimeRange(start: .zero, duration: CMTime(seconds: 60, preferredTimescale: 600))
                }
                let ok: Bool = await withCheckedContinuation { cont in
                    exporter.exportAsynchronously {
                        cont.resume(returning: exporter.status == .completed)
                    }
                }
                if ok, let mp4Data = try? Data(contentsOf: dstUrl), !mp4Data.isEmpty {
                    return (mp4Data, width, height, durSec)
                }
            }
            return (rawData, width, height, durSec)
        } catch {
            return (rawData, 720, 1280, 15)
        }
    }

    func markStoryViewed(storyId: Int64) {
        engine.markStoryViewed(storyId: storyId)
    }

    func deleteStory(storyId: Int64) {
        engine.deleteStory(storyId: storyId)
    }

    func fetchStoryStats(storyId: Int64, ownerId: Int64, ownerType: Int = 0) async -> FluxStoryStatsItem {
        let resolvedOwner = ownerId > 0 ? ownerId : me.id
        return await withCheckedContinuation { cont in
            engine.fetchStoryStatsAsync(
                storyId: storyId,
                ownerId: resolvedOwner,
                ownerType: Int32(ownerType)
            ) { raw in
                let viewers = raw.viewers.map {
                    FluxStoryViewerItem(
                        userId: $0.userId,
                        displayName: $0.displayName,
                        avatarUrl: $0.avatarUrl,
                        viewedAtSec: $0.viewedAtSec,
                        reactionEmoji: $0.reactionEmoji
                    )
                }
                cont.resume(returning: FluxStoryStatsItem(
                    storyId: raw.storyId,
                    viewsCount: Int(raw.viewsCount),
                    reactionsCount: Int(raw.reactionsCount),
                    viewers: viewers
                ))
            }
        }
    }

    func editStoryCaption(storyId: Int64, newCaption: String, ownerId: Int64, ownerType: Int = 0) async -> Bool {
        let resolvedOwner = ownerId > 0 ? ownerId : me.id
        return await withCheckedContinuation { cont in
            engine.editStoryAsync(
                storyId: storyId,
                newCaption: newCaption,
                ownerId: resolvedOwner,
                ownerType: Int32(ownerType)
            ) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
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

    nonisolated private static func normalizeChatPhotoJpeg(_ rawData: Data, maxPixelSize: Int = 2048) -> Data {
        guard !rawData.isEmpty else { return rawData }
        let cfData = rawData as CFData
        let srcOpts: [CFString: Any] = [kCGImageSourceShouldCache: false]
        if let src = CGImageSourceCreateWithData(cfData, srcOpts as CFDictionary) {
            let thumbOpts: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceShouldCacheImmediately: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: maxPixelSize
            ]
            if let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, thumbOpts as CFDictionary) {
                let uiImg = UIImage(cgImage: cg, scale: 1, orientation: .up)
                if let jpeg = uiImg.jpegData(compressionQuality: 0.85), !jpeg.isEmpty {
                    return jpeg
                }
            }
        }
        if let uiImg = UIImage(data: rawData), let jpeg = uiImg.jpegData(compressionQuality: 0.85), !jpeg.isEmpty {
            return jpeg
        }
        return rawData
    }

    func sendAttachment(chatId: Int64, kind: String, fileName: String, mimeType: String, data: Data, caption: String = "", isVideoNote: Bool = false) async {
        guard !data.isEmpty else { return }
        let upperKind = kind.uppercased()
        let prepared = await Task.detached(priority: .userInitiated) { () -> (KotlinByteArray, String, String) in
            if upperKind == "PHOTO" {
                let normalized = Self.normalizeChatPhotoJpeg(data, maxPixelSize: 2048)
                let safeName = fileName.lowercased().hasSuffix(".jpg") || fileName.lowercased().hasSuffix(".jpeg")
                    ? fileName
                    : "photo_\(Int(Date().timeIntervalSince1970)).jpg"
                return (Self.toKotlinBytes(normalized), safeName, "image/jpeg")
            }
            return (Self.toKotlinBytes(data), fileName, mimeType)
        }.value
        engine.sendAttachmentBytesExt(
            chatId: chatId,
            kind: kind,
            fileName: prepared.1,
            mimeType: prepared.2,
            bytes: prepared.0,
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
        let uploadItems: [MaxMediaUploadItem] = await Task.detached(priority: .userInitiated) {
            items.compactMap { item in
                guard !item.data.isEmpty else { return nil }
                let isPhoto = item.kind.uppercased() == "PHOTO"
                let finalData = isPhoto ? Self.normalizeChatPhotoJpeg(item.data, maxPixelSize: 2048) : item.data
                let finalMime = isPhoto ? "image/jpeg" : item.mimeType
                return MaxMediaUploadItem(
                    kind: item.kind,
                    fileName: item.fileName,
                    mimeType: finalMime,
                    bytes: Self.toKotlinBytes(finalData),
                    localPath: nil,
                    durationSec: 0
                )
            }
        }.value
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

    func retryFailedMessage(chatId: Int64, messageId: Int64) {
        engine.retryFailedMessage(chatId: chatId, messageId: messageId)
    }

    func cancelFailedMessage(chatId: Int64, messageId: Int64) {
        engine.cancelFailedMessage(chatId: chatId, messageId: messageId)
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

    func toggleArchive(chatId: Int64, archived: Bool) {
        engine.toggleArchiveChat(chatId: chatId, archived: archived)
    }

    func markChatRead(chatId: Int64) {
        guard !ghostReadEnabled else { return }
        engine.markChatRead(chatId: chatId)
    }

    @discardableResult
    func markAllChatsRead() -> Int {
        guard !ghostReadEnabled else { return 0 }
        return Int(engine.markAllChatsRead())
    }

    func deleteChat(chatId: Int64) {
        engine.deleteChat(chatId: chatId)
    }

    func sendLocation(chatId: Int64, latitude: Double, longitude: Double, accuracy: Double = 15.0) {
        engine.sendLocationAttachment(
            chatId: chatId,
            latitude: latitude,
            longitude: longitude,
            accuracy: accuracy,
            replyToMessageId: nil
        )
    }

    func sendContact(chatId: Int64, userId: Int64, firstName: String, lastName: String, phone: String) {
        engine.sendContactAttachment(
            chatId: chatId,
            userId: userId,
            firstName: firstName,
            lastName: lastName,
            phone: phone,
            replyToMessageId: nil
        )
    }

    func createPoll(chatId: Int64, question: String, options: [String], isAnonymous: Bool, allowMultiple: Bool) {
        engine.sendPollAttachment(
            chatId: chatId,
            question: question,
            options: options,
            isAnonymous: isAnonymous,
            allowMultiple: allowMultiple,
            replyToMessageId: nil
        )
    }

    func createGroupOrChannel(title: String, isChannel: Bool) {
        engine.createGroupOrChannel(title: title, isChannel: isChannel, memberIds: [])
    }

    func updateProfile(firstName: String, lastName: String, bio: String) {
        engine.updateProfile(firstName: firstName, lastName: lastName, bio: bio)
    }

    func updateProfileFull(firstName: String, lastName: String, bio: String, username: String?) async -> String? {
        await withCheckedContinuation { cont in
            engine.updateProfileFullAsync(
                firstName: firstName,
                lastName: lastName,
                bio: bio,
                username: username
            ) { err in
                cont.resume(returning: err)
            }
        }
    }

    func uploadProfileAvatar(data: Data) {
        let kBytes = Self.toKotlinBytes(data)
        engine.updateProfilePhotoBytes(
            fileName: "avatar_\(Int(Date().timeIntervalSince1970)).jpg",
            mimeType: "image/jpeg",
            bytes: kBytes
        )
        Task {
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            await loadOwnProfilePhotos()
        }
    }

    func loadOwnProfilePhotos() async {
        let mapped: [FluxProfilePhotoItem] = await withCheckedContinuation { cont in
            engine.fetchOwnProfilePhotosAsync { list in
                cont.resume(returning: list.map {
                    FluxProfilePhotoItem(photoId: $0.photoId, url: $0.url, isCurrent: $0.isCurrent)
                })
            }
        }
        await MainActor.run {
            self.ownProfilePhotos = mapped
        }
    }

    func deleteOwnProfilePhoto(photoId: Int64, url: String) async -> String? {
        let err: String? = await withCheckedContinuation { cont in
            engine.deleteProfilePhotoAsync(photoId: photoId, url: url) { errMsg in
                cont.resume(returning: errMsg)
            }
        }
        if err == nil {
            await loadOwnProfilePhotos()
        }
        return err
    }

    func fetchServerPrivacy() async {
        let sp: FluxServerPrivacyItem = await withCheckedContinuation { cont in
            engine.fetchServerPrivacyAsync { raw in
                cont.resume(returning: FluxServerPrivacyItem(
                    lastSeenMode: Int(raw.lastSeenMode),
                    phoneMode: Int(raw.phoneMode),
                    callsMode: Int(raw.callsMode),
                    groupsMode: Int(raw.groupsMode),
                    findByPhone: raw.findByPhone,
                    syncedFromServer: raw.syncedFromServer
                ))
            }
        }
        await MainActor.run {
            self.serverPrivacy = sp
        }
    }

    func updateServerPrivacy(_ privacy: FluxServerPrivacyItem) {
        self.serverPrivacy = privacy
        engine.updateServerPrivacy(
            lastSeenMode: Int32(privacy.lastSeenMode),
            phoneMode: Int32(privacy.phoneMode),
            callsMode: Int32(privacy.callsMode),
            groupsMode: Int32(privacy.groupsMode),
            findByPhone: privacy.findByPhone
        )
    }

    func refreshBlockedUsers() async {
        let list: [FluxUserItem] = await withCheckedContinuation { cont in
            engine.refreshBlockedUsersAsync { raw in
                cont.resume(returning: raw.map(Self.mapUser))
            }
        }
        await MainActor.run {
            self.blockedUsers = list
        }
    }

    func fetchTwoFactorStatus() async {
        let st: FluxTwoFactorStatusItem = await withCheckedContinuation { cont in
            engine.fetchTwoFactorStatusAsync { raw in
                cont.resume(returning: FluxTwoFactorStatusItem(
                    isEnabled: raw.isEnabled,
                    hint: raw.hint,
                    email: raw.email,
                    minPasswordLength: Int(raw.minPasswordLength),
                    isLoaded: raw.isLoaded
                ))
            }
        }
        await MainActor.run {
            self.twoFactorStatus = st
        }
    }

    func setTwoFactorPassword(password: String, hint: String, email: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.setTwoFactorPasswordAsync(password: password, hint: hint, email: email) { err in
                cont.resume(returning: err)
            }
        }
    }

    func startTwoFactorSetup(password: String, hint: String, email: String) async -> FluxTwoFactorEmailStepResultItem {
        await withCheckedContinuation { cont in
            engine.startTwoFactorSetupAsync(password: password, hint: hint, email: email) { res in
                cont.resume(returning: FluxTwoFactorEmailStepResultItem(
                    ok: res.ok,
                    requiresEmailCode: res.requiresEmailCode,
                    trackId: res.trackId,
                    email: res.email,
                    codeLength: Int(res.codeLength),
                    errorMessage: res.errorMessage
                ))
            }
        }
    }

    func verifyTwoFactorEmailCode(
        trackId: String,
        code: String,
        password: String,
        hint: String,
        email: String
    ) async -> String? {
        await withCheckedContinuation { cont in
            engine.verifyTwoFactorEmailCodeAsync(
                trackId: trackId,
                code: code,
                password: password,
                hint: hint,
                email: email
            ) { err in
                cont.resume(returning: err)
            }
        }
    }

    func changeTwoFactorPassword(currentPassword: String, newPassword: String, hint: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.changeTwoFactorPasswordAsync(
                currentPassword: currentPassword,
                newPassword: newPassword,
                hint: hint
            ) { err in
                cont.resume(returning: err)
            }
        }
    }

    func updateTwoFactorHint(currentPassword: String, newHint: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.updateTwoFactorHintAsync(currentPassword: currentPassword, newHint: newHint) { err in
                cont.resume(returning: err)
            }
        }
    }

    func removeTwoFactorPassword(currentPassword: String, forceReset: Bool) async -> String? {
        await withCheckedContinuation { cont in
            engine.removeTwoFactorPasswordAsync(currentPassword: currentPassword, forceReset: forceReset) { err in
                cont.resume(returning: err)
            }
        }
    }

    func sendVoiceNote(chatId: Int64, data: Data, durationSec: Int, localPath: String?) {
        let kBytes = Self.toKotlinBytes(data)
        engine.sendVoiceNoteBytes(
            chatId: chatId,
            fileName: "voice_\(Int(Date().timeIntervalSince1970)).m4a",
            mimeType: "audio/mp4",
            bytes: kBytes,
            durationSec: Int32(max(1, durationSec)),
            localPath: localPath
        )
    }

    func sendVideoNote(chatId: Int64, data: Data, durationSec: Int, localPath: String?) {
        let kBytes = Self.toKotlinBytes(data)
        engine.sendVideoNoteBytes(
            chatId: chatId,
            fileName: "vnote_\(Int(Date().timeIntervalSince1970)).mp4",
            mimeType: "video/mp4",
            bytes: kBytes,
            durationSec: Int32(max(1, durationSec)),
            localPath: localPath
        )
    }

    func resolveAudioUrl(chatId: Int64, messageId: Int64, audioId: Int64, token: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.resolveAudioPlayUrlAsync(chatId: chatId, messageId: messageId, audioId: audioId, token: token) { u in
                cont.resume(returning: u)
            }
        }
    }

    func resolveVideoUrl(chatId: Int64, messageId: Int64, videoId: Int64, token: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.resolveVideoPlayUrlAsync(chatId: chatId, messageId: messageId, videoId: videoId, token: token) { u in
                cont.resume(returning: u)
            }
        }
    }

    func resolveFileUrl(chatId: Int64, messageId: Int64, fileId: Int64, token: String) async -> String? {
        await withCheckedContinuation { cont in
            engine.resolveFileDownloadUrlAsync(chatId: chatId, messageId: messageId, fileId: fileId, token: token) { u in
                cont.resume(returning: u)
            }
        }
    }

    func downloadMessageFileForExport(_ msg: FluxMessageItem) async -> URL? {
        let fm = FileManager.default
        let exportDir = fm.temporaryDirectory.appendingPathComponent("flux_export", isDirectory: true)
        try? fm.createDirectory(at: exportDir, withIntermediateDirectories: true)

        func sanitizedFileName(_ raw: String, fallback: String) -> String {
            let invalid = CharacterSet(charactersIn: "/\\:*?\"<>|\r\n")
            let cleaned = raw.components(separatedBy: invalid).joined(separator: "_")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            return cleaned.isEmpty ? fallback : cleaned
        }

        let targetName: String = {
            if msg.isDocument {
                return sanitizedFileName(msg.fileName, fallback: "file_\(msg.id).bin")
            } else if msg.isVideo || msg.isVideoNote {
                return "flux_video_\(msg.id).mp4"
            } else if msg.isAudio {
                return "flux_audio_\(msg.id).m4a"
            } else if msg.photoUrl != nil || msg.photoLocalPath != nil {
                return "flux_photo_\(msg.id).jpg"
            } else {
                return "flux_file_\(msg.id).bin"
            }
        }()

        let destURL = exportDir.appendingPathComponent(targetName)

        // 1. Reuse existing local file if available on disk
        let localCandidates: [String?] = [msg.fileLocalPath, msg.videoLocalPath, msg.audioLocalPath, msg.photoLocalPath]
        for cand in localCandidates {
            if let path = cand, !path.isEmpty, fm.fileExists(atPath: path) {
                if path == destURL.path { return destURL }
                try? fm.removeItem(at: destURL)
                if (try? fm.copyItem(at: URL(fileURLWithPath: path), to: destURL)) != nil {
                    return destURL
                }
                return URL(fileURLWithPath: path)
            }
        }

        // 2. Resolve URL (with 1 automatic fresh-URL retry if CDN link expired HTTP 401/403/404/410)
        func candidateUrl(forceRefresh: Bool) async -> String? {
            if msg.isDocument {
                if !forceRefresh, let u = msg.fileUrl, !u.isEmpty { return u }
                if let resolved = await resolveFileUrl(chatId: msg.chatId, messageId: msg.id, fileId: msg.fileId, token: msg.fileToken),
                   !resolved.isEmpty {
                    return resolved
                }
                return msg.fileUrl
            } else if msg.isVideo || msg.isVideoNote {
                if !forceRefresh, let u = msg.videoUrl, !u.isEmpty { return u }
                if let resolved = await resolveVideoUrl(chatId: msg.chatId, messageId: msg.id, videoId: msg.videoId, token: msg.videoToken),
                   !resolved.isEmpty {
                    return resolved
                }
                return msg.videoUrl
            } else if msg.isAudio {
                if !forceRefresh, let u = msg.audioUrl, !u.isEmpty { return u }
                if let resolved = await resolveAudioUrl(chatId: msg.chatId, messageId: msg.id, audioId: msg.audioId, token: msg.audioToken),
                   !resolved.isEmpty {
                    return resolved
                }
                return msg.audioUrl
            } else if let pUrl = msg.photoUrl, !pUrl.isEmpty {
                return pUrl
            }
            return nil
        }

        for attempt in 0...1 {
            guard let urlStr = await candidateUrl(forceRefresh: attempt == 1), !urlStr.isEmpty else {
                continue
            }
            if !urlStr.lowercased().hasPrefix("http") && fm.fileExists(atPath: urlStr) {
                try? fm.removeItem(at: destURL)
                if (try? fm.copyItem(at: URL(fileURLWithPath: urlStr), to: destURL)) != nil {
                    return destURL
                }
                return URL(fileURLWithPath: urlStr)
            }
            let ext: String = {
                let pathExt = (targetName as NSString).pathExtension
                return pathExt.isEmpty ? "bin" : pathExt
            }()
            let cachedUrl = await FluxMediaDownloadManager.shared.startOrReuse(
                messageId: msg.id,
                totalHint: msg.fileSizeBytes
            ) { onProgress in
                await FluxMediaSession.shared.downloadToCacheFile(
                    urlString: urlStr,
                    cacheKey: "export_\(msg.chatId)_\(msg.id)_\(attempt)",
                    fileExtension: ext,
                    onProgress: onProgress
                )
            }
            if let cachedUrl, fm.fileExists(atPath: cachedUrl.path) {
                try? fm.removeItem(at: destURL)
                if (try? fm.copyItem(at: cachedUrl, to: destURL)) != nil {
                    return destURL
                }
                return cachedUrl
            }
            if Task.isCancelled { return nil }
        }
        return nil
    }

    var allServerAnimojis: [FluxStickerItem] {
        var seen = Set<Int64>()
        var result: [FluxStickerItem] = []
        for set in animojiSets {
            for item in set.stickers {
                if item.id != 0 && !seen.insert(item.id).inserted { continue }
                result.append(item)
            }
        }
        return result
    }

    func lookupServerAnimoji(emoji: String, entityId: Int64 = 0) -> FluxStickerItem? {
        if entityId != 0 {
            for set in animojiSets {
                if let match = set.stickers.first(where: { $0.id == entityId }) {
                    return match
                }
            }
        }
        let target = FluxAnimojiCache.normalizeEmoji(emoji)
        guard !target.isEmpty else { return nil }
        for set in animojiSets {
            if let match = set.stickers.first(where: { FluxAnimojiCache.normalizeEmoji($0.emoji) == target }) {
                return match
            }
        }
        return nil
    }

    func loadAnimojiCatalog() async {
        let sets: [MaxStickerSet] = await withCheckedContinuation { cont in
            engine.fetchAnimojiCatalogAsync { list in
                cont.resume(returning: list)
            }
        }
        let mapped = sets.map(Self.mapStickerSet)
        if !mapped.isEmpty {
            animojiSets = mapped
            FluxAnimojiCache.shared.update(from: mapped)
        }
    }

    func loadStickerSets() async {
        let sets: [MaxStickerSet] = await withCheckedContinuation { cont in
            engine.fetchStickerSetsAsync { list in
                cont.resume(returning: list)
            }
        }
        stickerSets = sets.map(Self.mapStickerSet)
        if animojiSets.isEmpty {
            await loadAnimojiCatalog()
        }
    }

    func fetchStickerSetById(_ setId: Int64) async -> FluxStickerSetItem? {
        guard setId != 0 else { return nil }
        return await withCheckedContinuation { cont in
            engine.fetchStickerSetByIdAsync(setId: setId) { raw in
                cont.resume(returning: raw.map(Self.mapStickerSet))
            }
        }
    }

    func addStickerSet(_ setId: Int64) async -> Bool {
        let ok: Bool = await withCheckedContinuation { cont in
            engine.addStickerSetAsync(setId: setId) { res in
                cont.resume(returning: res.boolValue)
            }
        }
        if ok { await loadStickerSets() }
        return ok
    }

    func removeStickerSet(_ setId: Int64) async -> Bool {
        let ok: Bool = await withCheckedContinuation { cont in
            engine.removeStickerSetAsync(setId: setId) { res in
                cont.resume(returning: res.boolValue)
            }
        }
        if ok { await loadStickerSets() }
        return ok
    }

    func sendSticker(chatId: Int64, sticker: FluxStickerItem) {
        engine.sendStickerSimple(
            chatId: chatId,
            stickerId: sticker.id,
            emoji: sticker.emoji,
            url: sticker.url,
            setId: sticker.setId
        )
    }

    func forwardMessage(fromChatId: Int64, toChatId: Int64, messageId: Int64) {
        engine.forwardMessageById(fromChatId: fromChatId, toChatId: toChatId, messageId: messageId)
    }

    func forwardMessages(fromChatId: Int64, toChatId: Int64, messageIds: [Int64], hideAuthor: Bool) {
        let kotlinList = messageIds.map { KotlinLong(value: $0) }
        engine.forwardMessagesByIds(
            fromChatId: fromChatId,
            toChatId: toChatId,
            messageIds: kotlinList,
            hideAuthor: hideAuthor
        )
    }

    func deleteMessageForFlux(chatId: Int64, message: FluxMessageItem) {
        let preview = message.text.isEmpty ? (message.mediaLabel ?? "Вложение") : message.text
        FluxBadgesService.shared.deleteMessageForFlux(
            userId: me.id,
            messageId: message.id,
            chatId: chatId,
            previewText: preview
        )
    }

    func openSupportChat() async -> FluxChatItem? {
        let settings = FluxBadgesService.shared.supportSettings()
        let cid: Int64? = await withCheckedContinuation { cont in
            engine.openSupportChatAsync(
                supportUserId: settings.supportUserId,
                supportPhone: settings.supportPhone
            ) { res in
                cont.resume(returning: res?.int64Value)
            }
        }
        guard let cid, cid != 0 else { return nil }
        if let existing = chats.first(where: { $0.id == cid }) {
            return existing
        }
        return FluxChatItem(
            id: cid,
            title: "Администратор Flux",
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
            peerUserId: Int64(settings.supportUserId),
            isOnline: false,
            isVerified: false,
            memberCount: 0
        )
    }

    func createFolder(title: String) {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        engine.createFolder(title: t)
    }

    func deleteFolder(folderId: String) {
        engine.deleteFolderById(folderId: folderId)
    }

    func blockUser(userId: Int64, block: Bool) {
        engine.blockUserById(userId: userId, block: block)
    }

    func votePoll(chatId: Int64, messageId: Int64, optionIndex: Int) {
        engine.votePollSimple(chatId: chatId, messageId: messageId, optionIndex: Int32(optionIndex))
    }

    func cancelPollVote(chatId: Int64, messageId: Int64) {
        engine.cancelPollVoteSimple(chatId: chatId, messageId: messageId)
    }

    func fetchChatMedia(chatId: Int64, attachType: String) async -> [FluxSharedMediaItem] {
        await withCheckedContinuation { cont in
            engine.fetchChatMediaAsync(chatId: chatId, attachType: attachType) { list in
                let mapped: [FluxSharedMediaItem] = list.enumerated().map { idx, item in
                    var kind = attachType.uppercased()
                    var url: String? = nil
                    var thumbUrl: String? = nil
                    var title = item.text.isEmpty ? item.senderName : item.text

                    if let photo = item.attachment as? MaxAttachmentPhoto {
                        kind = "PHOTO"
                        url = photo.url ?? photo.localPath
                        thumbUrl = photo.url ?? photo.localPath
                        if title.isEmpty { title = "Фото" }
                    } else if let video = item.attachment as? MaxAttachmentVideo {
                        kind = "VIDEO"
                        url = video.url ?? video.localPath
                        thumbUrl = video.thumbUrl ?? video.url ?? video.localPath
                        if title.isEmpty { title = video.isVideoNote ? "Видеосообщение" : "Видео" }
                    } else if let audio = item.attachment as? MaxAttachmentAudio {
                        kind = "AUDIO"
                        url = audio.url ?? audio.localPath
                        title = audio.title.isEmpty ? (audio.isVoice ? "Голосовое сообщение" : "Аудио") : audio.title
                    } else if let file = item.attachment as? MaxAttachmentFile {
                        kind = "FILE"
                        url = file.url ?? file.localPath
                        title = file.fileName.isEmpty ? "Файл" : file.fileName
                    }

                    return FluxSharedMediaItem(
                        id: "\(item.messageId)_\(idx)_\(kind)",
                        messageId: item.messageId,
                        kind: kind,
                        url: url,
                        thumbUrl: thumbUrl,
                        title: title,
                        timestampSec: item.timestampSec
                    )
                }
                cont.resume(returning: mapped)
            }
        }
    }

    func openSavedMessagesChat() -> FluxChatItem {
        if let existing = chats.first(where: { $0.isSaved || $0.id == 0 }) {
            return existing
        }
        return FluxChatItem(
            id: 0,
            title: "Избранное",
            lastMessage: "",
            lastTimestamp: 0,
            unreadCount: 0,
            isPinned: false,
            isMuted: false,
            isGroup: false,
            isChannel: false,
            isBot: false,
            isSaved: true,
            isLastOutgoing: false,
            isLastRead: false,
            typingText: nil,
            avatarUrl: me.avatarUrl,
            peerUserId: me.id,
            isOnline: true,
            isVerified: false,
            memberCount: 1
        )
    }

    // MARK: - Discovery, QR, Members, Phone Lookup

    func findUserByPhone(_ phone: String) async -> FluxUserItem? {
        await withCheckedContinuation { cont in
            engine.findUserByPhoneAsync(phone: phone) { u in
                cont.resume(returning: u.map(Self.mapUser))
            }
        }
    }

    func findUserByIdQuery(_ rawQuery: String) async -> FluxUserItem? {
        let trimmed = rawQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              let parsed = engine.parseSearchUserId(rawQuery: trimmed)?.int64Value,
              parsed > 0 else {
            return nil
        }
        return await withCheckedContinuation { cont in
            engine.findUserByIdAsync(userId: parsed) { u in
                cont.resume(returning: u.map(Self.mapUser))
            }
        }
    }

    func resolveOfficialDigitalIdMiniApp() async -> (title: String, url: String, botId: Int64, chatId: Int64) {
        await withCheckedContinuation { cont in
            engine.resolveOfficialDigitalIdMiniAppUrlAsync(platform: "ios") { link in
                let title = link.title.isEmpty ? "Цифровой ID MAX" : link.title
                let url = link.url
                cont.resume(returning: (
                    title: title,
                    url: url,
                    botId: link.userId?.int64Value ?? 0,
                    chatId: link.chatId?.int64Value ?? 0
                ))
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
                    FluxChatMemberItem(
                        user: Self.mapUser($0.user),
                        role: $0.role,
                        isAdmin: $0.isAdmin,
                        permissionsBitmask: Int($0.permissionsBitmask),
                        customTitle: $0.customTitle,
                        isBanned: $0.isBanned
                    )
                }
                cont.resume(returning: mapped)
            }
        }
    }

    func updateChatMemberAdminPermissions(
        chatId: Int64,
        userId: Int64,
        isAdmin: Bool,
        permissions: FluxAdminPermissionsItem
    ) async -> Bool {
        await withCheckedContinuation { cont in
            engine.updateChatMemberAdminPermissionsAsync(
                chatId: chatId,
                userId: userId,
                isAdmin: isAdmin,
                canPostMessages: permissions.canPostMessages,
                canDeleteMessages: permissions.canDeleteMessages,
                canBanUsers: permissions.canBanUsers,
                canPinMessages: permissions.canPinMessages,
                canInviteUsers: permissions.canInviteUsers,
                canAddAdmins: permissions.canAddAdmins,
                canChangeInfo: permissions.canChangeInfo,
                customTitle: permissions.customTitle
            ) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func fetchChatBannedMembers(_ chatId: Int64) async -> [FluxChatMemberItem] {
        await withCheckedContinuation { cont in
            engine.fetchChatBannedMembersAsync(chatId: chatId) { list in
                let mapped = list.map {
                    FluxChatMemberItem(
                        user: Self.mapUser($0.user),
                        role: $0.role,
                        isAdmin: $0.isAdmin,
                        permissionsBitmask: Int($0.permissionsBitmask),
                        customTitle: $0.customTitle,
                        isBanned: true
                    )
                }
                cont.resume(returning: mapped)
            }
        }
    }

    func banChatMember(chatId: Int64, userId: Int64, ban: Bool) async -> Bool {
        await withCheckedContinuation { cont in
            engine.banChatMemberAsync(chatId: chatId, userId: userId, ban: ban) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func fetchChatJoinRequests(_ chatId: Int64) async -> [FluxJoinRequestItem] {
        await withCheckedContinuation { cont in
            engine.fetchChatJoinRequestsAsync(chatId: chatId) { list in
                let mapped = list.map {
                    FluxJoinRequestItem(
                        user: Self.mapUser($0.user),
                        requestedAtSec: $0.requestedAtSec,
                        note: $0.note
                    )
                }
                cont.resume(returning: mapped)
            }
        }
    }

    func handleChatJoinRequest(chatId: Int64, userId: Int64, approve: Bool) async -> Bool {
        await withCheckedContinuation { cont in
            engine.handleChatJoinRequestAsync(chatId: chatId, userId: userId, approve: approve) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func createGroupOrChannelWizard(
        title: String,
        description: String,
        isChannel: Bool,
        isPublic: Bool,
        publicLink: String,
        memberIds: [Int64],
        avatarData: Data?
    ) async -> Int64? {
        let kotlinIds = memberIds.map { KotlinLong(value: $0) }
        let kotlinBytes: KotlinByteArray? = avatarData.flatMap { $0.isEmpty ? nil : Self.toKotlinBytes($0) }
        let createdId: Int64? = await withCheckedContinuation { cont in
            engine.createGroupOrChannelFullAsync(
                title: title,
                description: description,
                isChannel: isChannel,
                isPublic: isPublic,
                publicLink: publicLink,
                memberIds: kotlinIds,
                avatarFileName: kotlinBytes != nil ? "chat_avatar.jpg" : nil,
                avatarMimeType: kotlinBytes != nil ? "image/jpeg" : nil,
                avatarBytes: kotlinBytes
            ) { cid in
                cont.resume(returning: cid?.int64Value)
            }
        }
        return createdId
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

    func sendCallSignal(
        peerUserId: Int64,
        callId: String,
        kind: String,
        isVideo: Bool,
        sdp: String = "",
        iceCandidate: String = "",
        iceSdpMid: String = "",
        iceSdpMLineIndex: Int = 0
    ) {
        let sig = MaxCallSignal(
            callId: callId,
            fromUserId: me.id,
            kind: kind,
            isVideo: isVideo,
            sdp: sdp,
            iceCandidate: iceCandidate,
            iceSdpMid: iceSdpMid,
            iceSdpMLineIndex: Int32(iceSdpMLineIndex),
            callerName: me.fullName,
            iceBatch: []
        )
        engine.sendCallSignal(peerUserId: peerUserId, signal: sig)
    }

    func consumePendingOffer(callId: String) -> MaxCallSignal? {
        engine.consumePendingOffer(callId: callId)
    }

    func markCallActiveLocal() {
        engine.markCallActiveLocal()
    }

    func clearCallHistory() {
        engine.clearCallHistory()
    }

    func refreshCallHistory() {
        engine.refreshCallHistory()
    }

    // MARK: - Group Video Calls & Call Join Links

    func createCallJoinLink(title: String, isVideo: Bool = true, chatId: Int64 = 0) async -> (FluxGroupCallItem?, String?) {
        await withCheckedContinuation { cont in
            engine.createCallJoinLinkAsync(title: title, isVideo: isVideo, chatId: chatId) { raw, err in
                cont.resume(returning: (raw.map(Self.mapGroupCall), err))
            }
        }
    }

    func startGroupVideoCall(chatId: Int64, title: String, isVideo: Bool = true) async -> String? {
        let (_, err) = await createCallJoinLink(title: title, isVideo: isVideo, chatId: chatId)
        return err
    }

    func joinVideoCallByLink(joinLink: String, isVideo: Bool = true) async -> String? {
        await withCheckedContinuation { cont in
            engine.joinVideoCallByLinkAsync(joinLink: joinLink, isVideo: isVideo) { _, err in
                cont.resume(returning: err)
            }
        }
    }

    func updateGroupCallControls(
        isMuted: Bool? = nil,
        isCameraEnabled: Bool? = nil,
        isScreenSharing: Bool? = nil,
        isNoiseSuppressionEnabled: Bool? = nil
    ) {
        engine.updateGroupCallControls(
            isMuted: isMuted.map { KotlinBoolean(bool: $0) },
            isCameraEnabled: isCameraEnabled.map { KotlinBoolean(bool: $0) },
            isScreenSharing: isScreenSharing.map { KotlinBoolean(bool: $0) },
            isNoiseSuppressionEnabled: isNoiseSuppressionEnabled.map { KotlinBoolean(bool: $0) }
        )
    }

    func refreshGroupCallMembers() {
        guard let callId = activeGroupCall?.callId, !callId.isEmpty else { return }
        Task {
            try? await engine.refreshGroupCallMembers(conversationId: callId)
        }
    }

    func leaveGroupVideoCall(endForAll: Bool = false) {
        engine.leaveGroupVideoCall(endForAll: endForAll)
    }

    // MARK: - Block 3: Sticker Catalog, Scheduled Queue, Bot Commands, Live Location, Quick Reply & Share Extension

    func fetchTrendingStickerSets() async -> [FluxStickerSetItem] {
        let raw: [MaxStickerSet] = await withCheckedContinuation { cont in
            engine.fetchTrendingStickerSetsAsync { list in
                cont.resume(returning: list)
            }
        }
        return raw.map(Self.mapStickerSet)
    }

    func searchStickerSets(query: String) async -> [FluxStickerSetItem] {
        let raw: [MaxStickerSet] = await withCheckedContinuation { cont in
            engine.searchStickerSetsAsync(query: query) { list in
                cont.resume(returning: list)
            }
        }
        return raw.map(Self.mapStickerSet)
    }

    func refreshScheduledMessages(chatId: Int64) {
        engine.fetchScheduledMessagesAsync(chatId: chatId) { [weak self] list in
            let mapped = list.map(Self.mapMessage)
            DispatchQueue.main.async {
                self?.scheduledMessagesByChat[chatId] = mapped
            }
        }
    }

    func editScheduledMessage(chatId: Int64, messageId: Int64, newText: String, newScheduledTimeMs: Int64) async -> Bool {
        await withCheckedContinuation { cont in
            engine.editScheduledMessageAsync(
                chatId: chatId,
                messageId: messageId,
                newText: newText,
                newScheduledTimeMs: newScheduledTimeMs
            ) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func cancelScheduledMessage(chatId: Int64, messageId: Int64) async -> Bool {
        await withCheckedContinuation { cont in
            engine.cancelScheduledMessageAsync(chatId: chatId, messageId: messageId) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func sendScheduledMessageNow(chatId: Int64, messageId: Int64) async -> Bool {
        await withCheckedContinuation { cont in
            engine.sendScheduledMessageNowAsync(chatId: chatId, messageId: messageId) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func fetchBotCommands(chatId: Int64, botUserId: Int64? = nil) {
        _ = botUserId
        engine.fetchBotCommandsAsync(chatId: chatId) { [weak self] cmds in
            let mapped = cmds.map { FluxBotCommandItem(command: $0.command, subtitle: $0.descriptionText) }
            DispatchQueue.main.async {
                if mapped.isEmpty {
                    self?.botCommandsByChat.removeValue(forKey: chatId)
                } else {
                    self?.botCommandsByChat[chatId] = mapped
                }
            }
        }
    }

    func sendLiveLocation(
        chatId: Int64,
        latitude: Double,
        longitude: Double,
        durationMinutes: Int,
        accuracy: Double = 15.0,
        address: String = ""
    ) {
        engine.sendLiveLocation(
            chatId: chatId,
            latitude: latitude,
            longitude: longitude,
            durationMinutes: Int32(durationMinutes),
            address: address,
            accuracy: accuracy,
            replyToMessageId: nil
        )
    }

    func updateLiveLocation(
        chatId: Int64,
        messageId: Int64 = 0,
        latitude: Double,
        longitude: Double,
        accuracy: Double = 15.0,
        address: String = ""
    ) {
        _ = messageId
        _ = accuracy
        engine.updateLiveLocation(chatId: chatId, latitude: latitude, longitude: longitude, address: address)
    }

    func stopLiveLocation(chatId: Int64, messageId: Int64 = 0) {
        _ = messageId
        engine.stopLiveLocation(chatId: chatId)
    }

    func sendQuickReplyFromNotification(chatId: Int64, text: String) async -> Bool {
        await withCheckedContinuation { cont in
            engine.sendQuickReplyFromNotificationAsync(chatId: chatId, text: text) { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func consumePendingShareURL(_ url: URL) {
        if consumePendingSharePasteboardIfAny() {
            return
        }
        guard let comps = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return }
        let items = comps.queryItems ?? []
        let text = items.first(where: { $0.name == "text" })?.value ?? ""
        let urlStr = items.first(where: { $0.name == "url" })?.value ?? ""
        if !text.isEmpty || !urlStr.isEmpty {
            pendingSharedPayload = FluxIosSharedPayload(
                text: text,
                urlString: urlStr,
                imageData: nil,
                fileData: nil,
                fileName: "",
                mimeType: "text/plain"
            )
        }
    }

    @discardableResult
    func consumePendingSharePasteboardIfAny() -> Bool {
        guard let rawData = UIPasteboard.general.data(forPasteboardType: "ru.flux.share.payload"),
              let dict = (try? JSONSerialization.jsonObject(with: rawData, options: [])) as? [String: Any] else {
            return false
        }
        // Clear pasteboard item so it does not re-trigger on next foreground
        UIPasteboard.general.items = []

        let text = (dict["text"] as? String) ?? ""
        let urlStr = (dict["url"] as? String) ?? ""
        let fileName = (dict["fileName"] as? String) ?? ""
        let mimeType = (dict["mimeType"] as? String) ?? "application/octet-stream"
        let imageData = (dict["imageBase64"] as? String).flatMap { Data(base64Encoded: $0) }
        let fileData = (dict["fileBase64"] as? String).flatMap { Data(base64Encoded: $0) }

        guard !text.isEmpty || !urlStr.isEmpty || imageData != nil || fileData != nil else {
            return false
        }
        pendingSharedPayload = FluxIosSharedPayload(
            text: text,
            urlString: urlStr,
            imageData: imageData,
            fileData: fileData,
            fileName: fileName,
            mimeType: mimeType
        )
        return true
    }

    func shareIncomingPayload(toChatId chatId: Int64, payload: FluxIosSharedPayload, caption: String) async {
        let trimmedCaption = caption.trimmingCharacters(in: .whitespacesAndNewlines)
        let combinedText = [trimmedCaption, payload.text, payload.urlString]
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .reduce(into: [String]()) { acc, piece in
                if !acc.contains(piece) { acc.append(piece) }
            }
            .joined(separator: "\n")

        if let imgData = payload.imageData, !imgData.isEmpty {
            let name = payload.fileName.isEmpty ? "shared_photo_\(Int(Date().timeIntervalSince1970)).jpg" : payload.fileName
            await sendAttachment(
                chatId: chatId,
                kind: "PHOTO",
                fileName: name,
                mimeType: payload.mimeType.hasPrefix("image/") ? payload.mimeType : "image/jpeg",
                data: imgData,
                caption: combinedText
            )
            return
        }

        if let fData = payload.fileData, !fData.isEmpty {
            let kind = payload.mimeType.hasPrefix("video/") ? "VIDEO" : "FILE"
            let name = payload.fileName.isEmpty ? "shared_file_\(Int(Date().timeIntervalSince1970))" : payload.fileName
            await sendAttachment(
                chatId: chatId,
                kind: kind,
                fileName: name,
                mimeType: payload.mimeType.isEmpty ? "application/octet-stream" : payload.mimeType,
                data: fData,
                caption: combinedText
            )
            return
        }

        if !combinedText.isEmpty {
            await sendText(chatId: chatId, text: combinedText, replyToId: 0)
        }
    }

    private static func mapGroupCall(_ c: MaxGroupCall) -> FluxGroupCallItem {
        FluxGroupCallItem(
            callId: c.callId,
            chatId: c.chatId,
            title: c.title,
            joinLink: c.joinLink,
            isVideo: c.isVideo,
            isMuted: c.isMuted,
            isCameraEnabled: c.isCameraEnabled,
            isScreenSharing: c.isScreenSharing,
            isNoiseSuppressionEnabled: c.isNoiseSuppressionEnabled,
            isHost: c.isHost,
            statusText: c.statusText,
            participants: c.participants.map { p in
                FluxGroupCallParticipantItem(
                    userId: p.userId,
                    displayName: p.displayName,
                    avatarUrl: p.avatarUrl,
                    isMuted: p.isMuted,
                    isSpeaking: p.isSpeaking,
                    isVideoEnabled: p.isVideoEnabled,
                    isScreenSharing: p.isScreenSharing,
                    isHost: p.isHost
                )
            }
        )
    }

    // MARK: - Mappers

    nonisolated private static func toKotlinBytes(_ data: Data) -> KotlinByteArray {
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
            isOnline: u.isBot ? false : u.isOnline,
            isVerified: u.isVerified,
            isBot: u.isBot,
            profileLink: u.profileLink
        )
    }

    private static func mapChat(_ c: MaxChat) -> FluxChatItem {
        let isBotChat = c.kind == .bot
        return FluxChatItem(
            id: c.id,
            title: c.title,
            lastMessage: c.lastMessagePreview,
            lastTimestamp: c.lastMessageTimestampSec,
            unreadCount: Int(c.unreadCount),
            isPinned: c.isPinned,
            isMuted: c.isMuted,
            isGroup: c.kind == .group,
            isChannel: c.kind == .channel,
            isBot: isBotChat,
            isSaved: c.kind == .saved,
            isLastOutgoing: c.isLastOutgoing,
            isLastRead: c.isLastRead,
            typingText: c.typingText,
            avatarUrl: c.avatarUrl,
            peerUserId: c.peerUserId?.int64Value,
            isOnline: isBotChat ? false : c.isOnline,
            isVerified: c.isVerified,
            memberCount: Int(c.memberCount),
            webAppUrl: c.webAppUrl,
            isArchived: c.isArchived,
            inviteLink: c.inviteLink,
            folderIds: c.folderIds,
            chatDescription: c.chatDescriptionText,
            draftText: c.draftText,
            lastMessageId: c.lastMessageId,
            isAdmin: c.isAdmin,
            canWrite: c.canWrite,
            commentsEnabled: c.commentsEnabled,
            linkedChatId: c.linkedChatId?.int64Value,
            isSubscribed: c.isSubscribed,
            lastMessageThumbUrl: c.lastMessageThumbUrl,
            canCall: c.canCall
        )
    }

    private func rebuildFolders() {
        let currentChats = self.chats
        self.folders = rawFolders.map { f in
            let explicit = currentChats.filter { $0.folderIds.contains(f.id) }.map(\.id)
            let matchedIds: [Int64]
            if !explicit.isEmpty {
                matchedIds = explicit
            } else {
                matchedIds = currentChats.filter { c in
                    (c.isGroup && f.includeGroups) ||
                    (c.isChannel && f.includeChannels) ||
                    (c.isBot && f.includeBots) ||
                    (!c.isGroup && !c.isChannel && !c.isBot && f.includeContacts)
                }.map(\.id)
            }
            return FluxFolderItem(
                id: f.id,
                title: f.title,
                chatIds: Set(matchedIds)
            )
        }
    }

    private static func mapStickerSet(_ s: MaxStickerSet) -> FluxStickerSetItem {
        FluxStickerSetItem(
            id: s.id,
            title: s.title,
            iconUrl: s.stickers.first?.iconUrl ?? s.stickers.first?.url ?? s.stickers.first?.lottieUrl,
            stickers: s.stickers.map { st in
                FluxStickerItem(
                    id: st.id,
                    emoji: st.emoji,
                    url: st.url,
                    setId: s.id,
                    lottieUrl: st.lottieUrl,
                    iconUrl: st.iconUrl,
                    lottiePlayUrl: st.lottiePlayUrl,
                    isAnimated: st.isAnimated
                )
            },
            isAnimated: s.isAnimated,
            isInstalled: s.isInstalled
        )
    }

    private static func mapMessage(_ m: MaxMessage) -> FluxMessageItem {
        var photoUrl: String? = nil
        var photoLocalPath: String? = nil
        var stickerUrl: String? = nil
        var stickerLottieUrl: String? = nil
        var stickerIsAnimated = false
        var stickerSetId: Int64 = 0
        var isSticker = false
        var isVideo = false
        var isVideoNote = false
        var isAudio = false
        var audioId: Int64 = 0
        var audioUrl: String? = nil
        var audioLocalPath: String? = nil
        var audioToken = ""
        var audioDurationSec = 0
        var videoId: Int64 = 0
        var videoUrl: String? = nil
        var videoThumbUrl: String? = nil
        var videoLocalPath: String? = nil
        var videoToken = ""
        var videoDurationSec = 0
        var pollQuestion: String? = nil
        var pollOptions: [FluxPollOptionItem] = []
        var pollId: Int64 = 0
        var pollIsAnonymous = true
        var locationLat: Double? = nil
        var locationLon: Double? = nil
        var locationIsLive = false
        var locationLiveExpiresAtSec: Int64 = 0
        var locationAddress = ""
        var contactName: String? = nil
        var contactPhone: String? = nil
        var contactUserId: Int64 = 0
        var isDocument = false
        var fileId: Int64 = 0
        var fileUrl: String? = nil
        var fileLocalPath: String? = nil
        var fileName = ""
        var fileSizeBytes: Int64 = 0
        var fileToken = ""
        var mediaLabel: String? = nil
        var mediaItems: [FluxMediaItem] = []

        for (idx, att) in m.attachments.enumerated() {
            if let photo = att as? MaxAttachmentPhoto {
                let u = photo.url ?? photo.localPath
                if photoUrl == nil { photoUrl = photo.url }
                if photoLocalPath == nil { photoLocalPath = photo.localPath }
                if let u, !u.isEmpty {
                    mediaItems.append(FluxMediaItem(id: "\(m.id)_p_\(idx)", url: u, isVideo: false))
                }
            } else if let vid = att as? MaxAttachmentVideo {
                if videoId == 0 {
                    videoId = vid.videoId
                    videoUrl = vid.url
                    videoThumbUrl = vid.thumbUrl
                    videoLocalPath = vid.localPath
                    videoToken = vid.token
                    videoDurationSec = Int(vid.durationSec)
                }
                if !vid.isVideoNote {
                    isVideo = true
                    let u = vid.thumbUrl ?? vid.url ?? vid.localPath ?? ""
                    mediaItems.append(FluxMediaItem(id: "\(m.id)_v_\(idx)", url: u, isVideo: true))
                }
            }
        }

        if let first = m.attachments.first {
            if let photo = first as? MaxAttachmentPhoto {
                photoUrl = photo.url ?? photo.localPath
                photoLocalPath = photo.localPath
                mediaLabel = mediaItems.count > 1 ? "📷 Фото (\(mediaItems.count))" : "📷 Фото"
            } else if let vid = first as? MaxAttachmentVideo {
                isVideoNote = vid.isVideoNote
                isVideo = !vid.isVideoNote
                videoId = vid.videoId
                videoUrl = vid.url
                videoThumbUrl = vid.thumbUrl
                videoLocalPath = vid.localPath
                videoToken = vid.token
                videoDurationSec = Int(vid.durationSec)
                mediaLabel = vid.isVideoNote ? "⭕ Видеосообщение" : (mediaItems.count > 1 ? "🎬 Медиа (\(mediaItems.count))" : "🎬 Видео")
            } else if let aud = first as? MaxAttachmentAudio {
                isAudio = true
                audioId = aud.audioId
                audioUrl = aud.url
                audioLocalPath = aud.localPath
                audioToken = aud.token
                audioDurationSec = Int(aud.durationSec)
                mediaLabel = aud.isVoice
                    ? "🎤 Голосовое сообщение"
                    : (aud.title.isEmpty ? "🎵 Аудиосообщение" : "🎵 \(aud.title)")
            } else if let file = first as? MaxAttachmentFile {
                isDocument = true
                fileId = file.fileId
                fileUrl = file.url
                fileLocalPath = file.localPath
                fileName = file.fileName
                fileSizeBytes = file.sizeBytes
                fileToken = file.token
                mediaLabel = "📎 \(file.fileName)"
            } else if let sticker = first as? MaxAttachmentSticker {
                isSticker = true
                stickerUrl = sticker.url
                stickerLottieUrl = sticker.lottieUrl
                stickerIsAnimated = sticker.isAnimated
                stickerSetId = sticker.setId
                mediaLabel = sticker.emoji.isEmpty ? "🎨 Стикер" : sticker.emoji
            } else if let loc = first as? MaxAttachmentLocation {
                locationLat = loc.latitude
                locationLon = loc.longitude
                locationIsLive = loc.isLive
                locationLiveExpiresAtSec = loc.liveExpiresAtSec
                locationAddress = loc.address
                mediaLabel = loc.isLive ? "🟢 Живая геопозиция" : "📍 Геолокация"
            } else if let contact = first as? MaxAttachmentContact {
                contactName = contact.name
                contactPhone = contact.phone
                contactUserId = contact.userId
                mediaLabel = "👤 \(contact.name)"
            } else if let call = first as? MaxAttachmentCall {
                let durText = call.durationSec > 0 ? " (\(SharedFormatting.shared.formatDuration(seconds: call.durationSec)))" : ""
                mediaLabel = (call.isVideo ? "📹 Видеозвонок MAX" : "📞 Звонок MAX") + durText
            } else if let poll = first as? MaxAttachmentPoll {
                pollQuestion = poll.question
                pollId = poll.pollId
                pollIsAnonymous = poll.isAnonymous
                pollOptions = poll.options.map { opt in
                    FluxPollOptionItem(
                        id: Int(opt.id),
                        text: opt.text,
                        votes: Int(opt.votes),
                        percent: Int(opt.percent),
                        isChosen: opt.isChosen
                    )
                }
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
                    url: btn.url,
                    intent: btn.intent,
                    callbackId: btn.callbackId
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
            case .url, .mention: kind = .url
            case .animoji: kind = .animoji
            default: kind = .bold
            }
            return FluxTextEntityItem(
                offset: Int(e.offset),
                length: Int(e.length),
                kind: kind,
                url: e.url,
                entityId: e.entityId
            )
        }
        let mappedEdits: [FluxMessageEditVersionItem] = m.editHistory.map { ev in
            FluxMessageEditVersionItem(text: ev.text, timestampMs: ev.timestampMs)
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
            photoLocalPath: photoLocalPath,
            mediaItems: mediaItems,
            stickerUrl: stickerUrl,
            isSticker: isSticker,
            isVideoNote: isVideoNote,
            isAudio: isAudio,
            audioId: audioId,
            audioUrl: audioUrl,
            audioLocalPath: audioLocalPath,
            audioToken: audioToken,
            audioDurationSec: audioDurationSec,
            videoId: videoId,
            videoUrl: videoUrl,
            videoThumbUrl: videoThumbUrl,
            videoLocalPath: videoLocalPath,
            videoToken: videoToken,
            videoDurationSec: videoDurationSec,
            pollQuestion: pollQuestion,
            pollOptions: pollOptions,
            replySnippet: m.replyTo.map { "\($0.senderName): \($0.snippet)" },
            mediaLabel: mediaLabel,
            reactions: m.reactions.map {
                FluxReactionItem(emoji: $0.emoji, count: Int($0.count), isChosen: $0.isChosen)
            },
            inlineButtons: buttons,
            locationLat: locationLat,
            locationLon: locationLon,
            contactName: contactName,
            contactPhone: contactPhone,
            contactUserId: contactUserId,
            forwardedFrom: m.forwardedFrom,
            forwardedFromUserId: m.forwardedFromUserId?.int64Value,
            pollId: pollId,
            pollIsAnonymous: pollIsAnonymous,
            senderAvatarUrl: m.senderAvatarUrl,
            replyToMessageId: m.replyTo?.messageId,
            timestampMs: m.timestampMs,
            isVideo: isVideo,
            stickerSetId: stickerSetId,
            replyCount: Int(m.replyCount),
            commentChatId: m.commentChatId?.int64Value,
            commentThreadId: m.commentThreadId?.int64Value,
            editHistory: mappedEdits,
            stickerLottieUrl: stickerLottieUrl,
            stickerIsAnimated: stickerIsAnimated,
            locationIsLive: locationIsLive,
            locationLiveExpiresAtSec: locationLiveExpiresAtSec,
            locationAddress: locationAddress,
            isScheduled: m.isScheduled,
            scheduledAtSec: m.scheduledAtSec,
            isDocument: isDocument,
            fileId: fileId,
            fileUrl: fileUrl,
            fileLocalPath: fileLocalPath,
            fileName: fileName,
            fileSizeBytes: fileSizeBytes,
            fileToken: fileToken,
            views: Int(m.views),
            isSystem: m.isSystem
        )
    }
}
