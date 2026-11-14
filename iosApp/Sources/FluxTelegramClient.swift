import Foundation
import UIKit
import UserNotifications
import TDLibFramework
import FluxShared

enum FluxAuthStage: Equatable {
    case loading
    case missingApiCredentials
    case phoneNumber
    case qrCode(link: String)
    case verificationCode(phone: String)
    case twoFactorPassword(hint: String)
    case registration
    case ready
}

enum FluxConnectionStatus: Equatable {
    case connecting
    case connectingToProxy
    case updating
    case ready
    case waitingForNetwork
}

struct FluxChatItem: Identifiable, Hashable {
    let id: Int64
    var title: String
    var lastMessage: String
    var lastTimestamp: Int32
    var unreadCount: Int
    var isPinned: Bool
    var isChannel: Bool
    var isGroup: Bool
    var isBot: Bool
    var isMuted: Bool
    var peerUserId: Int64?
    var order: Int64

    var initials: String {
        let words = title.split(separator: " ").prefix(2)
        let chars = words.compactMap { $0.first }
        return chars.isEmpty ? "F" : String(chars).uppercased()
    }
}

enum FluxCallPhase: Equatable {
    case outgoingRinging
    case incomingRinging
    case exchangingKeys
    case active
    case hangingUp
    case ended
}

struct FluxActiveCall: Identifiable, Equatable {
    let id: Int
    let userId: Int64
    var peerName: String
    var isOutgoing: Bool
    var isVideo: Bool
    var phase: FluxCallPhase
    var emojis: [String] = []
    var connectedAt: Date? = nil
    var needRating: Bool = false
}

struct FluxMessageItem: Identifiable, Hashable {
    let id: Int64
    let chatId: Int64
    let senderName: String
    let isOutgoing: Bool
    let text: String
    let date: Int32
    let isEdited: Bool
    let mediaLabel: String?
    let localPhotoPath: String?
    let replyToMessageId: Int64
}

struct FluxUserProfile {
    var id: Int64 = 0
    var firstName: String = ""
    var lastName: String = ""
    var username: String = ""
    var phone: String = ""
    var bio: String = ""
}

final class TdJsonBridge: @unchecked Sendable {
    static let shared = TdJsonBridge()

    private let lock = NSLock()
    private var pending: [String: CheckedContinuation<[String: Any], Error>] = [:]
    private var started = false
    private var updateHandler: ((Data) -> Void)?
    private(set) var clientId: Int32 = 0

    func start(onUpdate: @escaping (Data) -> Void) {
        lock.lock()
        self.updateHandler = onUpdate
        if started {
            lock.unlock()
            return
        }
        started = true
        lock.unlock()

        if let logReq = encodeJson(["@type": "setLogVerbosityLevel", "new_verbosity_level": 1]) {
            _ = td_execute(logReq)
        }
        clientId = td_create_client_id()

        DispatchQueue.global(qos: .userInitiated).async {
            while true {
                guard let cStr = td_receive(0.5) else { continue }
                let str = String(cString: cStr)
                guard let data = str.data(using: .utf8),
                      let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
                    continue
                }
                if let extra = obj["@extra"] as? String {
                    self.lock.lock()
                    let cont = self.pending.removeValue(forKey: extra)
                    self.lock.unlock()
                    if let cont = cont {
                        if (obj["@type"] as? String) == "error" {
                            let code = obj["code"] as? Int ?? -1
                            let msg = obj["message"] as? String ?? "TDLib error"
                            cont.resume(throwing: NSError(domain: "TDLib", code: code, userInfo: [NSLocalizedDescriptionKey: msg]))
                        } else {
                            cont.resume(returning: obj)
                        }
                        continue
                    }
                }
                self.updateHandler?(data)
            }
        }
    }

    func send(_ payload: [String: Any]) async throws -> [String: Any] {
        var req = payload
        let reqId = UUID().uuidString
        req["@extra"] = reqId
        guard let json = encodeJson(req) else {
            throw NSError(domain: "TDLib", code: -2, userInfo: [NSLocalizedDescriptionKey: "JSON serialization error"])
        }
        return try await withCheckedThrowingContinuation { cont in
            lock.lock()
            pending[reqId] = cont
            lock.unlock()
            td_send(clientId, json)
        }
    }

    func sendFireAndForget(_ payload: [String: Any]) {
        guard let json = encodeJson(payload) else { return }
        td_send(clientId, json)
    }

    private func encodeJson(_ dict: [String: Any]) -> String? {
        guard let data = try? JSONSerialization.data(withJSONObject: dict) else { return nil }
        return String(data: data, encoding: .utf8)
    }
}

@MainActor
final class FluxTelegramClient: ObservableObject {
    @Published var authStage: FluxAuthStage = .loading
    @Published var connectionStatus: FluxConnectionStatus = .connecting
    @Published var authError: String? = nil
    @Published var isAuthBusy: Bool = false

    @Published var me = FluxUserProfile()
    @Published var chats: [FluxChatItem] = []
    @Published var messagesByChat: [Int64: [FluxMessageItem]] = [:]
    @Published var searchResults: [FluxChatItem] = []
    @Published var activeCall: FluxActiveCall? = nil

    @Published var customApiId: String {
        didSet { UserDefaults.standard.set(customApiId, forKey: "flux_tg_api_id") }
    }
    @Published var customApiHash: String {
        didSet { UserDefaults.standard.set(customApiHash, forKey: "flux_tg_api_hash") }
    }

    private var rawChats: [Int64: [String: Any]] = [:]
    private var usersCache: [Int64: [String: Any]] = [:]
    private var activeOpenChatId: Int64? = nil
    private var tdParametersSent = false

    init() {
        self.customApiId = UserDefaults.standard.string(forKey: "flux_tg_api_id") ?? ""
        self.customApiHash = UserDefaults.standard.string(forKey: "flux_tg_api_hash") ?? ""
    }

    func start() {
        requestNotificationPermission()
        TdJsonBridge.shared.start { [weak self] data in
            Task { @MainActor [weak self] in
                guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return }
                self?.handleUpdate(obj)
            }
        }
        TdJsonBridge.shared.sendFireAndForget(["@type": "getAuthorizationState"])
    }

    func resolvedCredentials() -> (Int, String)? {
        let info = Bundle.main.infoDictionary ?? [:]
        let plistId = (info["TELEGRAM_API_ID"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let plistHash = (info["TELEGRAM_API_HASH"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if let id = Int(plistId), id > 0, !plistHash.isEmpty, !plistHash.contains("$(") {
            return (id, plistHash)
        }
        if let id = Int(customApiId.trimmingCharacters(in: .whitespacesAndNewlines)),
           id > 0,
           !customApiHash.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return (id, customApiHash.trimmingCharacters(in: .whitespacesAndNewlines))
        }
        return nil
    }

    func submitApiCredentials(apiId: String, apiHash: String) {
        self.customApiId = apiId.trimmingCharacters(in: .whitespacesAndNewlines)
        self.customApiHash = apiHash.trimmingCharacters(in: .whitespacesAndNewlines)
        self.authError = nil
        Task { await sendTdlibParametersIfReady() }
    }

    private func sendTdlibParametersIfReady() async {
        guard let (apiId, apiHash) = resolvedCredentials() else {
            authStage = .missingApiCredentials
            return
        }
        guard !tdParametersSent else { return }
        tdParametersSent = true

        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let dbDir = docs.appendingPathComponent("flux_tdlib_db").path
        let filesDir = docs.appendingPathComponent("flux_tdlib_files").path
        let langCode = Locale.current.language.languageCode?.identifier ?? "ru"

        do {
            _ = try await TdJsonBridge.shared.send([
                "@type": "setTdlibParameters",
                "use_test_dc": false,
                "database_directory": dbDir,
                "files_directory": filesDir,
                "use_file_database": true,
                "use_chat_info_database": true,
                "use_message_database": true,
                "use_secret_chats": true,
                "api_id": apiId,
                "api_hash": apiHash,
                "system_language_code": langCode,
                "device_model": UIDevice.current.model,
                "system_version": UIDevice.current.systemVersion,
                "application_version": "1.0.0",
                "enable_storage_optimizer": true
            ])
        } catch {
            tdParametersSent = false
            authError = error.localizedDescription
        }
    }

    private func handleUpdate(_ obj: [String: Any]) {
        let type = obj["@type"] as? String ?? ""
        switch type {
        case "updateAuthorizationState":
            if let state = obj["authorization_state"] as? [String: Any] {
                handleAuthState(state)
            }
        case "updateConnectionState":
            if let state = obj["state"] as? [String: Any] {
                switch state["@type"] as? String {
                case "connectionStateReady": connectionStatus = .ready
                case "connectionStateUpdating": connectionStatus = .updating
                case "connectionStateConnectingToProxy": connectionStatus = .connectingToProxy
                case "connectionStateWaitingForNetwork": connectionStatus = .waitingForNetwork
                default: connectionStatus = .connecting
                }
            }
        case "updateUser":
            if let user = obj["user"] as? [String: Any], let id = user["id"] as? Int64 {
                usersCache[id] = user
                if id == me.id {
                    updateMyProfile(from: user)
                }
            }
        case "updateNewChat":
            if let chat = obj["chat"] as? [String: Any], let id = chat["id"] as? Int64 {
                rawChats[id] = chat
                rebuildChatList()
            }
        case "updateChatTitle":
            if let id = obj["chat_id"] as? Int64, let title = obj["title"] as? String {
                rawChats[id]?["title"] = title
                rebuildChatList()
            }
        case "updateChatLastMessage":
            if let id = obj["chat_id"] as? Int64 {
                if let msg = obj["last_message"] as? [String: Any] {
                    rawChats[id]?["last_message"] = msg
                }
                if let positions = obj["positions"] as? [[String: Any]] {
                    rawChats[id]?["positions"] = positions
                }
                rebuildChatList()
            }
        case "updateChatPosition":
            if let id = obj["chat_id"] as? Int64, let pos = obj["position"] as? [String: Any] {
                var list = (rawChats[id]?["positions"] as? [[String: Any]]) ?? []
                list.removeAll { (($0["list"] as? [String: Any])?["@type"] as? String) == ((pos["list"] as? [String: Any])?["@type"] as? String) }
                list.append(pos)
                rawChats[id]?["positions"] = list
                rebuildChatList()
            }
        case "updateChatReadInbox":
            if let id = obj["chat_id"] as? Int64, let unread = obj["unread_count"] as? Int {
                rawChats[id]?["unread_count"] = unread
                rebuildChatList()
            }
        case "updateNewMessage":
            if let msg = obj["message"] as? [String: Any] {
                handleIncomingMessage(msg)
            }
        case "updateMessageContent":
            if let chatId = obj["chat_id"] as? Int64, let msgId = obj["message_id"] as? Int64,
               let newContent = obj["new_content"] as? [String: Any] {
                updateMessageContent(chatId: chatId, messageId: msgId, content: newContent)
            }
        case "updateDeleteMessages":
            if let chatId = obj["chat_id"] as? Int64,
               let ids = obj["message_ids"] as? [Int64],
               (obj["is_permanent"] as? Bool ?? false) || (obj["from_cache"] as? Bool == false) {
                let idSet = Set(ids)
                messagesByChat[chatId]?.removeAll { idSet.contains($0.id) }
            }
        case "updateCall":
            if let callObj = obj["call"] as? [String: Any] {
                handleCallUpdate(callObj)
            }
        default:
            break
        }
    }

    private func handleAuthState(_ state: [String: Any]) {
        isAuthBusy = false
        let type = state["@type"] as? String ?? ""
        switch type {
        case "authorizationStateWaitTdlibParameters":
            Task { await sendTdlibParametersIfReady() }
        case "authorizationStateWaitPhoneNumber":
            authError = nil
            authStage = .phoneNumber
        case "authorizationStateWaitOtherDeviceConfirmation":
            let link = state["link"] as? String ?? ""
            authStage = .qrCode(link: link)
        case "authorizationStateWaitCode":
            let info = state["code_info"] as? [String: Any]
            let phone = info?["phone_number"] as? String ?? ""
            authError = nil
            authStage = .verificationCode(phone: phone)
        case "authorizationStateWaitPassword":
            let hint = state["password_hint"] as? String ?? ""
            authError = nil
            authStage = .twoFactorPassword(hint: hint)
        case "authorizationStateWaitRegistration":
            authError = nil
            authStage = .registration
        case "authorizationStateReady":
            authError = nil
            authStage = .ready
            Task {
                await refreshMe()
                await loadMainChats()
            }
        case "authorizationStateClosed":
            tdParametersSent = false
            authStage = .loading
            TdJsonBridge.shared.sendFireAndForget(["@type": "getAuthorizationState"])
        default:
            break
        }
    }

    // MARK: - Auth Actions

    func submitPhone(_ phone: String) {
        let cleaned = SharedFormatting.shared.sanitizePhoneDigits(raw: phone)
        guard !cleaned.isEmpty else { return }
        isAuthBusy = true
        authError = nil
        Task {
            do {
                _ = try await TdJsonBridge.shared.send([
                    "@type": "setAuthenticationPhoneNumber",
                    "phone_number": cleaned
                ])
            } catch {
                authError = error.localizedDescription
                isAuthBusy = false
            }
        }
    }

    func requestQrAuth() {
        isAuthBusy = true
        authError = nil
        Task {
            do {
                let emptyUsers: [Int64] = []
                let payload: [String: Any] = [
                    "@type": "requestQrCodeAuthentication",
                    "other_user_ids": emptyUsers
                ]
                _ = try await TdJsonBridge.shared.send(payload)
            } catch {
                authError = error.localizedDescription
                isAuthBusy = false
            }
        }
    }

    func submitCode(_ code: String) {
        let clean = code.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        isAuthBusy = true
        authError = nil
        Task {
            do {
                _ = try await TdJsonBridge.shared.send([
                    "@type": "checkAuthenticationCode",
                    "code": clean
                ])
            } catch {
                authError = error.localizedDescription
                isAuthBusy = false
            }
        }
    }

    func resendCode() {
        Task {
            _ = try? await TdJsonBridge.shared.send(["@type": "resendAuthenticationCode"])
        }
    }

    func submitPassword(_ password: String) {
        guard !password.isEmpty else { return }
        isAuthBusy = true
        authError = nil
        Task {
            do {
                _ = try await TdJsonBridge.shared.send([
                    "@type": "checkAuthenticationPassword",
                    "password": password
                ])
            } catch {
                authError = error.localizedDescription
                isAuthBusy = false
            }
        }
    }

    func registerUser(firstName: String, lastName: String) {
        let fn = firstName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !fn.isEmpty else { return }
        isAuthBusy = true
        authError = nil
        Task {
            do {
                _ = try await TdJsonBridge.shared.send([
                    "@type": "registerUser",
                    "first_name": fn,
                    "last_name": lastName.trimmingCharacters(in: .whitespacesAndNewlines),
                    "disable_notification": false
                ])
            } catch {
                authError = error.localizedDescription
                isAuthBusy = false
            }
        }
    }

    func logOut() {
        Task {
            _ = try? await TdJsonBridge.shared.send(["@type": "logOut"])
            rawChats.removeAll()
            chats.removeAll()
            messagesByChat.removeAll()
        }
    }

    // MARK: - Profile & Chats

    func refreshMe() async {
        if let user = try? await TdJsonBridge.shared.send(["@type": "getMe"]) {
            updateMyProfile(from: user)
        }
    }

    private func updateMyProfile(from user: [String: Any]) {
        let id = user["id"] as? Int64 ?? 0
        let first = user["first_name"] as? String ?? ""
        let last = user["last_name"] as? String ?? ""
        let usernames = user["usernames"] as? [String: Any]
        let activeUsername = (usernames?["editable_username"] as? String)
            ?? ((usernames?["active_usernames"] as? [String])?.first ?? "")
        let phone = user["phone_number"] as? String ?? ""
        me = FluxUserProfile(id: id, firstName: first, lastName: last, username: activeUsername, phone: phone, bio: me.bio)
    }

    func loadMainChats() async {
        _ = try? await TdJsonBridge.shared.send([
            "@type": "loadChats",
            "chat_list": ["@type": "chatListMain"],
            "limit": 40
        ])
        if let res = try? await TdJsonBridge.shared.send([
            "@type": "getChats",
            "chat_list": ["@type": "chatListMain"],
            "limit": 40
        ]), let ids = res["chat_ids"] as? [Int64] {
            for cid in ids where rawChats[cid] == nil {
                if let chat = try? await TdJsonBridge.shared.send(["@type": "getChat", "chat_id": cid]) {
                    rawChats[cid] = chat
                }
            }
            rebuildChatList()
        }
    }

    func searchChats(_ query: String) async {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            searchResults = []
            return
        }
        var foundIds: [Int64] = []
        if let local = try? await TdJsonBridge.shared.send([
            "@type": "searchChats",
            "query": trimmed,
            "limit": 20
        ]), let ids = local["chat_ids"] as? [Int64] {
            foundIds.append(contentsOf: ids)
        }
        if let global = try? await TdJsonBridge.shared.send([
            "@type": "searchPublicChats",
            "query": trimmed
        ]), let ids = global["chat_ids"] as? [Int64] {
            for id in ids where !foundIds.contains(id) {
                foundIds.append(id)
            }
        }
        var items: [FluxChatItem] = []
        for id in foundIds {
            if rawChats[id] == nil, let chat = try? await TdJsonBridge.shared.send(["@type": "getChat", "chat_id": id]) {
                rawChats[id] = chat
            }
            if let chat = rawChats[id] {
                items.append(mapChat(chat))
            }
        }
        searchResults = items
    }

    func openChat(_ chatId: Int64) async {
        activeOpenChatId = chatId
        _ = try? await TdJsonBridge.shared.send(["@type": "openChat", "chat_id": chatId])
        await loadHistory(chatId: chatId)
        if let msgs = messagesByChat[chatId], !msgs.isEmpty {
            _ = try? await TdJsonBridge.shared.send([
                "@type": "viewMessages",
                "chat_id": chatId,
                "message_ids": msgs.map { $0.id },
                "force_read": true
            ])
        }
    }

    func closeChat(_ chatId: Int64) {
        if activeOpenChatId == chatId { activeOpenChatId = nil }
        TdJsonBridge.shared.sendFireAndForget(["@type": "closeChat", "chat_id": chatId])
    }

    func loadHistory(chatId: Int64) async {
        guard let res = try? await TdJsonBridge.shared.send([
            "@type": "getChatHistory",
            "chat_id": chatId,
            "from_message_id": 0,
            "offset": 0,
            "limit": 50,
            "only_local": false
        ]), let rawMsgs = res["messages"] as? [[String: Any]] else { return }

        let mapped = rawMsgs.map { mapMessage($0) }.sorted { $0.id < $1.id }
        messagesByChat[chatId] = mapped
    }

    func sendText(chatId: Int64, text: String, replyToId: Int64 = 0) async {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let emptyEntities: [[String: Any]] = []
        let formatted: [String: Any] = [
            "@type": "formattedText",
            "text": trimmed,
            "entities": emptyEntities
        ]
        var payload: [String: Any] = [
            "@type": "sendMessage",
            "chat_id": chatId,
            "input_message_content": [
                "@type": "inputMessageText",
                "text": formatted
            ] as [String: Any]
        ]
        if replyToId != 0 {
            let replyDict: [String: Any] = [
                "@type": "inputMessageReplyToMessage",
                "message_id": replyToId
            ]
            payload["reply_to"] = replyDict
        }
        if let sent = try? await TdJsonBridge.shared.send(payload) {
            appendOrUpdateMessage(mapMessage(sent))
        }
    }

    func sendPhoto(chatId: Int64, imageData: Data, caption: String = "") async {
        let tempUrl = FileManager.default.temporaryDirectory
            .appendingPathComponent("flux_photo_\(UUID().uuidString).jpg")
        do {
            try imageData.write(to: tempUrl)
            let emptyEntities: [[String: Any]] = []
            let captionText: [String: Any] = [
                "@type": "formattedText",
                "text": caption,
                "entities": emptyEntities
            ]
            let photoFile: [String: Any] = [
                "@type": "inputFileLocal",
                "path": tempUrl.path
            ]
            let content: [String: Any] = [
                "@type": "inputMessagePhoto",
                "photo": photoFile,
                "caption": captionText
            ]
            let sent = try await TdJsonBridge.shared.send([
                "@type": "sendMessage",
                "chat_id": chatId,
                "input_message_content": content
            ])
            appendOrUpdateMessage(mapMessage(sent))
        } catch {
            authError = error.localizedDescription
        }
    }

    func editMessage(chatId: Int64, messageId: Int64, newText: String) async {
        let trimmed = newText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let emptyEntities: [[String: Any]] = []
        let formatted: [String: Any] = [
            "@type": "formattedText",
            "text": trimmed,
            "entities": emptyEntities
        ]
        let content: [String: Any] = [
            "@type": "inputMessageText",
            "text": formatted
        ]
        _ = try? await TdJsonBridge.shared.send([
            "@type": "editMessageText",
            "chat_id": chatId,
            "message_id": messageId,
            "input_message_content": content
        ])
    }

    func deleteMessage(chatId: Int64, messageId: Int64, revoke: Bool) async {
        _ = try? await TdJsonBridge.shared.send([
            "@type": "deleteMessages",
            "chat_id": chatId,
            "message_ids": [messageId],
            "revoke": revoke
        ])
        messagesByChat[chatId]?.removeAll { $0.id == messageId }
    }

    // MARK: - TDLib VoIP Call Signaling

    private func callProtocolPayload() -> [String: Any] {
        [
            "@type": "callProtocol",
            "udp_p2p": true,
            "udp_reflector": true,
            "min_layer": 65,
            "max_layer": 92,
            "library_versions": ["2.4.4", "4.0.0", "5.0.0"]
        ]
    }

    func startCall(userId: Int64, isVideo: Bool) async {
        do {
            _ = try await TdJsonBridge.shared.send([
                "@type": "createCall",
                "user_id": userId,
                "protocol": callProtocolPayload(),
                "is_video": isVideo
            ])
        } catch {
            authError = error.localizedDescription
        }
    }

    func acceptCall(callId: Int) async {
        do {
            _ = try await TdJsonBridge.shared.send([
                "@type": "acceptCall",
                "call_id": callId,
                "protocol": callProtocolPayload()
            ])
        } catch {
            authError = error.localizedDescription
        }
    }

    func discardCall(callId: Int, duration: Int, isVideo: Bool) async {
        _ = try? await TdJsonBridge.shared.send([
            "@type": "discardCall",
            "call_id": callId,
            "is_disconnected": false,
            "duration": max(0, duration),
            "is_video": isVideo,
            "connection_id": Int64(0)
        ])
        if activeCall?.needRating != true {
            activeCall = nil
        }
    }

    func sendCallRating(callId: Int, rating: Int, comment: String) async {
        let emptyProblems: [[String: Any]] = []
        _ = try? await TdJsonBridge.shared.send([
            "@type": "sendCallRating",
            "call_id": callId,
            "rating": min(5, max(1, rating)),
            "comment": comment,
            "problems": emptyProblems
        ])
        activeCall = nil
    }

    func dismissEndedCall() {
        activeCall = nil
    }

    private func handleCallUpdate(_ call: [String: Any]) {
        let callId = call["id"] as? Int ?? 0
        let userId = call["user_id"] as? Int64 ?? 0
        let isOutgoing = call["is_outgoing"] as? Bool ?? false
        let isVideo = call["is_video"] as? Bool ?? false
        let state = call["state"] as? [String: Any] ?? [:]
        let stateType = state["@type"] as? String ?? ""

        let peerName: String = {
            if let user = usersCache[userId] {
                let first = user["first_name"] as? String ?? ""
                let last = user["last_name"] as? String ?? ""
                let combined = "\(first) \(last)".trimmingCharacters(in: .whitespaces)
                if !combined.isEmpty { return combined }
            }
            if let matchingChat = chats.first(where: { $0.peerUserId == userId }) {
                return matchingChat.title
            }
            return "Telegram User"
        }()

        let prev = activeCall

        switch stateType {
        case "callStatePending":
            activeCall = FluxActiveCall(
                id: callId,
                userId: userId,
                peerName: peerName,
                isOutgoing: isOutgoing,
                isVideo: isVideo,
                phase: isOutgoing ? .outgoingRinging : .incomingRinging
            )
            if !isOutgoing {
                triggerLocalNotification(title: peerName, body: isVideo ? "Входящий видеозвонок" : "Входящий звонок")
            }
        case "callStateExchangingKeys":
            activeCall = FluxActiveCall(
                id: callId,
                userId: userId,
                peerName: peerName,
                isOutgoing: isOutgoing,
                isVideo: isVideo,
                phase: .exchangingKeys
            )
        case "callStateReady":
            let emojis = state["emojis"] as? [String] ?? []
            let connectedAt = (prev?.id == callId ? prev?.connectedAt : nil) ?? Date()
            activeCall = FluxActiveCall(
                id: callId,
                userId: userId,
                peerName: peerName,
                isOutgoing: isOutgoing,
                isVideo: isVideo,
                phase: .active,
                emojis: emojis,
                connectedAt: connectedAt
            )
        case "callStateHangingUp":
            activeCall = FluxActiveCall(
                id: callId,
                userId: userId,
                peerName: peerName,
                isOutgoing: isOutgoing,
                isVideo: isVideo,
                phase: .hangingUp,
                emojis: prev?.emojis ?? [],
                connectedAt: prev?.connectedAt
            )
        case "callStateDiscarded":
            let needRating = state["need_rating"] as? Bool ?? false
            if needRating {
                activeCall = FluxActiveCall(
                    id: callId,
                    userId: userId,
                    peerName: peerName,
                    isOutgoing: isOutgoing,
                    isVideo: isVideo,
                    phase: .ended,
                    emojis: prev?.emojis ?? [],
                    connectedAt: prev?.connectedAt,
                    needRating: true
                )
            } else {
                activeCall = nil
            }
        case "callStateError":
            let errObj = state["error"] as? [String: Any]
            authError = errObj?["message"] as? String ?? "Ошибка звонка"
            activeCall = nil
        default:
            break
        }
    }

    // MARK: - TDLib Native Proxy Integration (called from VPN ViewModel)

    func enableTdProxy(node: SharedVpnNode) async -> Bool {
        let proxyType: [String: Any]
        switch node.proxyProtocol {
        case .mtproto:
            proxyType = ["@type": "proxyTypeMtproto", "secret": node.secret]
        case .socks5:
            proxyType = ["@type": "proxyTypeSocks5", "username": node.username, "password": node.uuidOrPassword]
        case .http:
            proxyType = ["@type": "proxyTypeHttp", "username": node.username, "password": node.uuidOrPassword, "http_only": false]
        default:
            return false
        }
        do {
            _ = try await TdJsonBridge.shared.send([
                "@type": "addProxy",
                "server": node.host,
                "port": Int(node.port),
                "enable": true,
                "type": proxyType
            ])
            return true
        } catch {
            return false
        }
    }

    func disableTdProxies() async {
        _ = try? await TdJsonBridge.shared.send(["@type": "disableProxy"])
    }

    // MARK: - Mapping Helpers

    private func rebuildChatList() {
        var mapped: [FluxChatItem] = []
        for (_, chat) in rawChats {
            let positions = chat["positions"] as? [[String: Any]] ?? []
            let mainPos = positions.first { (($0["list"] as? [String: Any])?["@type"] as? String) == "chatListMain" }
            guard let orderStr = mainPos?["order"] as? String, let order = Int64(orderStr), order > 0 else {
                continue
            }
            mapped.append(mapChat(chat, order: order, isPinned: (mainPos?["is_pinned"] as? Bool) ?? false))
        }
        mapped.sort { a, b in
            if a.order != b.order { return a.order > b.order }
            return a.id > b.id
        }
        self.chats = mapped
    }

    private func mapChat(_ chat: [String: Any], order: Int64 = 0, isPinned: Bool = false) -> FluxChatItem {
        let id = chat["id"] as? Int64 ?? 0
        let title = chat["title"] as? String ?? "Chat"
        let unread = chat["unread_count"] as? Int ?? 0
        let notif = chat["notification_settings"] as? [String: Any]
        let isMuted = (notif?["mute_for"] as? Int ?? 0) > 0
        let chatType = chat["type"] as? [String: Any]
        let typeName = chatType?["@type"] as? String ?? ""
        let isChannel = (typeName == "chatTypeSupergroup") && ((chatType?["is_channel"] as? Bool) ?? false)
        let isGroup = (typeName == "chatTypeBasicGroup") || (typeName == "chatTypeSupergroup" && !isChannel)
        let peerUserId: Int64? = (typeName == "chatTypePrivate" || typeName == "chatTypeSecret")
            ? (chatType?["user_id"] as? Int64)
            : nil

        var lastPreview = ""
        var lastDate: Int32 = 0
        if let lastMsg = chat["last_message"] as? [String: Any] {
            lastDate = Int32(lastMsg["date"] as? Int ?? 0)
            lastPreview = extractPreviewText(lastMsg["content"] as? [String: Any])
        }

        return FluxChatItem(
            id: id,
            title: title,
            lastMessage: lastPreview,
            lastTimestamp: lastDate,
            unreadCount: unread,
            isPinned: isPinned,
            isChannel: isChannel,
            isGroup: isGroup,
            isBot: false,
            isMuted: isMuted,
            peerUserId: peerUserId,
            order: order
        )
    }

    private func handleIncomingMessage(_ msg: [String: Any]) {
        let item = mapMessage(msg)
        appendOrUpdateMessage(item)
        if !item.isOutgoing && activeOpenChatId != item.chatId {
            let chatTitle = rawChats[item.chatId]?["title"] as? String ?? item.senderName
            triggerLocalNotification(title: chatTitle, body: item.text.isEmpty ? (item.mediaLabel ?? "Новое сообщение") : item.text)
        }
    }

    private func appendOrUpdateMessage(_ item: FluxMessageItem) {
        var list = messagesByChat[item.chatId] ?? []
        if let idx = list.firstIndex(where: { $0.id == item.id }) {
            list[idx] = item
        } else {
            list.append(item)
            list.sort { $0.id < $1.id }
        }
        messagesByChat[item.chatId] = list
    }

    private func updateMessageContent(chatId: Int64, messageId: Int64, content: [String: Any]) {
        guard var list = messagesByChat[chatId],
              let idx = list.firstIndex(where: { $0.id == messageId }) else { return }
        let old = list[idx]
        let text = extractFullText(content)
        list[idx] = FluxMessageItem(
            id: old.id,
            chatId: old.chatId,
            senderName: old.senderName,
            isOutgoing: old.isOutgoing,
            text: text,
            date: old.date,
            isEdited: true,
            mediaLabel: old.mediaLabel,
            localPhotoPath: old.localPhotoPath,
            replyToMessageId: old.replyToMessageId
        )
        messagesByChat[chatId] = list
    }

    private func mapMessage(_ msg: [String: Any]) -> FluxMessageItem {
        let id = msg["id"] as? Int64 ?? 0
        let chatId = msg["chat_id"] as? Int64 ?? 0
        let isOutgoing = msg["is_outgoing"] as? Bool ?? false
        let date = Int32(msg["date"] as? Int ?? 0)
        let isEdited = (msg["edit_date"] as? Int ?? 0) > 0
        let content = msg["content"] as? [String: Any]
        let replyTo = msg["reply_to"] as? [String: Any]
        let replyId = replyTo?["message_id"] as? Int64 ?? 0

        var senderName = isOutgoing ? "Вы" : ""
        if !isOutgoing, let senderId = msg["sender_id"] as? [String: Any] {
            if let uid = senderId["user_id"] as? Int64, let user = usersCache[uid] {
                let first = user["first_name"] as? String ?? ""
                let last = user["last_name"] as? String ?? ""
                senderName = "\(first) \(last)".trimmingCharacters(in: .whitespaces)
            }
        }

        let (mediaLabel, photoPath) = extractMediaInfo(content)
        return FluxMessageItem(
            id: id,
            chatId: chatId,
            senderName: senderName,
            isOutgoing: isOutgoing,
            text: extractFullText(content),
            date: date,
            isEdited: isEdited,
            mediaLabel: mediaLabel,
            localPhotoPath: photoPath,
            replyToMessageId: replyId
        )
    }

    private func extractFullText(_ content: [String: Any]?) -> String {
        guard let content else { return "" }
        if let txt = (content["text"] as? [String: Any])?["text"] as? String { return txt }
        if let cap = (content["caption"] as? [String: Any])?["text"] as? String { return cap }
        return ""
    }

    private func extractPreviewText(_ content: [String: Any]?) -> String {
        let text = extractFullText(content)
        if !text.isEmpty { return text }
        let (label, _) = extractMediaInfo(content)
        return label ?? ""
    }

    private func extractMediaInfo(_ content: [String: Any]?) -> (String?, String?) {
        guard let content else { return (nil, nil) }
        switch content["@type"] as? String ?? "" {
        case "messagePhoto":
            let photo = content["photo"] as? [String: Any]
            let sizes = photo?["sizes"] as? [[String: Any]]
            let file = sizes?.last?["photo"] as? [String: Any]
            let local = file?["local"] as? [String: Any]
            let path = (local?["is_downloading_completed"] as? Bool == true) ? (local?["path"] as? String) : nil
            return ("📷 Фото", path)
        case "messageVideo": return ("🎬 Видео", nil)
        case "messageVoiceNote": return ("🎤 Голосовое сообщение", nil)
        case "messageVideoNote": return ("⭕ Видеокружок", nil)
        case "messageDocument": return ("📎 Файл", nil)
        case "messageSticker":
            let emoji = (content["sticker"] as? [String: Any])?["emoji"] as? String ?? ""
            return ("\(emoji) Стикер".trimmingCharacters(in: .whitespaces), nil)
        case "messagePoll": return ("📊 Опрос", nil)
        case "messageCall": return ("📞 Звонок", nil)
        case "messageAnimation": return ("GIF", nil)
        default: return (nil, nil)
        }
    }

    private func requestNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
    }

    private func triggerLocalNotification(title: String, body: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        let req = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(req)
    }
}
