import SwiftUI
import UIKit
import Photos
import PhotosUI
import LocalAuthentication
import UniformTypeIdentifiers
import AVFoundation
import AVKit
import WebKit
import FluxShared

enum FluxComposerMediaMode {
    case voice
    case videoNote
}

struct FluxBotMiniAppLaunch: Identifiable {
    let id = UUID()
    let title: String
    let urlString: String
}

struct FluxLightboxPayload: Identifiable {
    let id = UUID()
    let urls: [String]
    let initialIndex: Int
}

struct FluxStickerPackLaunch: Identifiable {
    let id: Int64
}

struct ChatDetailScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_wallpaper_id") private var wallpaperId: String = "pastel_breeze"
    @AppStorage("flux_bubble_radius") private var bubbleRadius: Double = 20
    @AppStorage("flux_glass_header") private var glassHeader: Bool = true
    @AppStorage("flux_anim_speed") private var animSpeed: String = "slow"
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_liquid_glass_enabled") private var liquidGlassEnabled: Bool = true
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject private var badgeStore = FluxBadgeStore.shared

    let chat: FluxChatItem
    let strings: FluxStrings
    let palette: FluxPalette
    var isSupportOnlyBannedMode: Bool = false
    var onSupportBack: (() -> Void)? = nil

    @State private var draftText = ""
    @State private var activeDraftStyles: Set<FluxTextEntityKind> = []
    @State private var pendingAnimojiEntities: [FluxTextEntityItem] = []
    @State private var replyingTo: FluxMessageItem? = nil
    @State private var editingMessage: FluxMessageItem? = nil
    @State private var forwardingMessages: [FluxMessageItem] = []
    @State private var selectedMessageIds: Set<Int64> = []
    @State private var lightboxPayload: FluxLightboxPayload? = nil
    @State private var showAttachSheet = false
    @State private var showEmojiPopover = false
    @State private var showVideoNoteSheet = false
    @State private var showLocationSheet = false
    @State private var showContactSheet = false
    @State private var showPollSheet = false
    @State private var showFileImporter = false
    @State private var showClearAlert = false
    @State private var isSearchingMessages = false
    @State private var chatSearchQuery = ""
    @State private var mediaMode: FluxComposerMediaMode = .voice
    @State private var activeBotMiniApp: FluxBotMiniAppLaunch? = nil
    @State private var showProfileDetail = false
    @State private var groupMembers: [FluxChatMemberItem] = []
    @State private var draftSaveTask: Task<Void, Never>? = nil
    @State private var pollVotersTitle: String? = nil
    @State private var pollVotersList: [FluxUserItem] = []
    @State private var isLoadingPollVoters = false
    @State private var doubleTapHeartMessageId: Int64? = nil
    @State private var highlightedMessageId: Int64? = nil
    @State private var jumpTargetMessageId: Int64? = nil
    @State private var readStatusMessage: FluxMessageItem? = nil
    @State private var readStatusReadBy: [FluxUserItem] = []
    @State private var readStatusUnreadBy: [FluxUserItem] = []
    @State private var isLoadingReadStatus = false
    @State private var selectedSenderProfileChat: FluxChatItem? = nil
    @State private var editHistoryMessage: FluxMessageItem? = nil
    @State private var playingVideoMessage: FluxMessageItem? = nil
    @State private var stickerPackLaunch: FluxStickerPackLaunch? = nil
    @State private var commentsPostMessage: FluxMessageItem? = nil
    @State private var showStickerCatalog = false
    @State private var showScheduledQueue = false
    @State private var showBotCommandsSheet = false
    @State private var viewingLocation: FluxViewingLocationItem? = nil
    @State private var pendingPhotoEdit: FluxPendingPhotoEditItem? = nil
    @State private var pendingVideoEdit: FluxPendingVideoEditItem? = nil
    @State private var exportingFileItem: FluxExportedFileItem? = nil
    @State private var isExportingFile: Bool = false
    @State private var swipeBackOffset: CGFloat = 0
    @State private var swipeBlockedByOwnBubble: Bool = false
    @State private var initialUnreadSnapshot: Int = 0
    @State private var hasAppliedInitialUnreadScroll: Bool = false
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false

    private func isExportableMessage(_ msg: FluxMessageItem) -> Bool {
        msg.isDocument ||
            msg.photoUrl != nil ||
            msg.photoLocalPath != nil ||
            msg.isVideo ||
            msg.isVideoNote ||
            msg.isAudio
    }

    private func exportMessageFile(_ msg: FluxMessageItem) {
        if FluxMediaDownloadManager.shared.state(for: msg.id)?.isDownloading == true {
            FluxMediaDownloadManager.shared.cancel(messageId: msg.id)
            return
        }
        isExportingFile = true
        Task {
            let localUrl = await maxClient.downloadMessageFileForExport(msg)
            await MainActor.run {
                isExportingFile = false
                if let localUrl {
                    exportingFileItem = FluxExportedFileItem(url: localUrl)
                }
            }
        }
    }

    private var liveChat: FluxChatItem {
        maxClient.chats.first(where: { $0.id == chat.id }) ?? chat
    }

    // Voice recorder state (real AAC .m4a with real durationSec + localPath)
    @StateObject private var audioRecorder = FluxVoiceRecorderController()
    @State private var isHoldingRecord = false
    @State private var isLockedRecording = false
    @State private var dragOffset = CGSize.zero

    private var mentionQuery: String? {
        guard chat.isGroup || chat.isChannel else { return nil }
        guard let lastToken = draftText.split(whereSeparator: { $0.isWhitespace }).last,
              lastToken.hasPrefix("@") else { return nil }
        return String(lastToken.dropFirst()).lowercased()
    }

    private var mentionSuggestions: [FluxUserItem] {
        guard let q = mentionQuery else { return [] }
        let pool: [FluxUserItem] = groupMembers.isEmpty ? maxClient.contacts : groupMembers.map(\.user)
        return pool.filter { u in
            u.id != maxClient.me.id &&
                (q.isEmpty || u.fullName.lowercased().contains(q) || u.username.lowercased().contains(q))
        }.prefix(8).map { $0 }
    }

    private var allMessages: [FluxMessageItem] {
        let deleted = badgeStore.deletedIds
        let raw = maxClient.messagesByChat[chat.id] ?? []
        if deleted.isEmpty { return raw }
        return raw.filter { !deleted.contains(String($0.id)) }
    }

    private var messages: [FluxMessageItem] {
        let q = chatSearchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard isSearchingMessages && !q.isEmpty else { return allMessages }
        return allMessages.filter {
            $0.text.lowercased().contains(q) ||
            $0.senderName.lowercased().contains(q) ||
            ($0.mediaLabel?.lowercased().contains(q) ?? false)
        }
    }

    var body: some View {
        ZStack {
            FluxWallpaperBackground(wallpaperId: wallpaperId, palette: palette)

            VStack(spacing: 0) {
                chatHeader
                if isSearchingMessages {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .foregroundStyle(.secondary)
                        TextField("Поиск по сообщениям…", text: $chatSearchQuery)
                            .textFieldStyle(.plain)
                        if !chatSearchQuery.isEmpty {
                            Button { chatSearchQuery = "" } label: {
                                Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                            }
                        }
                        Button("Готово") {
                            chatSearchQuery = ""
                            isSearchingMessages = false
                        }
                        .font(.caption.bold())
                        .foregroundStyle(palette.primary)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(.ultraThinMaterial)
                }
                let pinnedList = allMessages.filter { $0.isPinned }
                if let pinned = pinnedList.last {
                    let pinnedPreview: String = {
                        if !pinned.text.isEmpty { return pinned.text }
                        if let label = pinned.mediaLabel, !label.isEmpty { return label }
                        if pinned.isAudio { return "Голосовое сообщение" }
                        if pinned.isVideoNote { return "Видеосообщение" }
                        if pinned.isVideo { return "Видео" }
                        if pinned.isDocument { return pinned.fileName.isEmpty ? "Файл" : pinned.fileName }
                        return strings.photoLabel
                    }()
                    let pinnedThumbUrl = pinned.photoUrl ?? pinned.videoThumbUrl ?? pinned.stickerUrl
                    let barSegments = min(max(pinnedList.count, 1), 4)

                    HStack(spacing: 10) {
                        Button {
                            jumpTargetMessageId = pinned.id
                        } label: {
                            HStack(spacing: 10) {
                                VStack(spacing: 2) {
                                    ForEach(0..<barSegments, id: \.self) { segIdx in
                                        RoundedRectangle(cornerRadius: 2, style: .continuous)
                                            .fill(
                                                segIdx == barSegments - 1
                                                    ? palette.primary
                                                    : palette.primary.opacity(0.32)
                                            )
                                            .frame(width: 2.5)
                                    }
                                }
                                .frame(height: 32)

                                if let thumb = pinnedThumbUrl, !thumb.isEmpty {
                                    FluxRemoteImageView(
                                        urlString: thumb,
                                        localPath: pinned.photoLocalPath,
                                        contentMode: .fill
                                    )
                                    .frame(width: 34, height: 34)
                                    .clipped()
                                    .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))
                                }

                                VStack(alignment: .leading, spacing: 1) {
                                    Text(
                                        pinnedList.count > 1
                                            ? "Закреплённое сообщение #\(pinnedList.count)"
                                            : "Закреплённое сообщение"
                                    )
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(palette.primary)
                                    .lineLimit(1)
                                    Text(pinnedPreview)
                                        .font(.caption)
                                        .foregroundStyle(.primary.opacity(0.88))
                                        .lineLimit(1)
                                }
                                Spacer(minLength: 4)
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)

                        Button {
                            maxClient.pinMessage(chatId: chat.id, messageId: pinned.id, pin: false)
                        } label: {
                            Image(systemName: "xmark")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                                .frame(width: 32, height: 32)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.leading, 12)
                    .padding(.trailing, 6)
                    .padding(.vertical, 8)
                    .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .stroke(Color.primary.opacity(0.10), lineWidth: 0.7)
                    )
                    .padding(.horizontal, 12)
                    .padding(.top, 4)
                    .padding(.bottom, 2)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }

                if let liveSession = maxClient.activeLiveLocations.first(where: { $0.chatId == chat.id }) {
                    FluxActiveLiveLocationBanner(session: liveSession) {
                        maxClient.stopLiveLocation(chatId: chat.id, messageId: liveSession.messageId)
                    }
                    .environmentObject(maxClient)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }

                messagesScrollArea

                replyEditBanner

                if liveChat.isChannel && (!liveChat.canWrite || !liveChat.isSubscribed) && !isSupportOnlyBannedMode {
                    channelSubscriberMuteBar
                } else if isLockedRecording {
                    lockedOrActiveRecordingBar
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                } else {
                    if !mentionSuggestions.isEmpty {
                        mentionSuggestionsStrip
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                    if !draftText.isEmpty {
                        formattingToolbar
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                    composerBar
                        .transition(.opacity)
                }
            }
            .animation(FluxMotion.flow(speed: animSpeed), value: audioRecorder.isRecording)
            .animation(FluxMotion.flow(speed: animSpeed), value: replyingTo?.id)
            .animation(FluxMotion.flow(speed: animSpeed), value: editingMessage?.id)
            .offset(x: swipeBackOffset)

            if swipeBackOffset > 12 {
                let progress = min(1.0, max(0.0, swipeBackOffset / 88.0))
                HStack {
                    ZStack {
                        Circle()
                            .fill(palette.primary.opacity(0.92))
                            .frame(width: 40, height: 40)
                        Image(systemName: "chevron.left")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundStyle(.white)
                    }
                    .padding(.leading, 12)
                    .scaleEffect(0.75 + 0.25 * progress)
                    .opacity(progress)
                    Spacer()
                }
                .allowsHitTesting(false)
            }

            if isExportingFile {
                VStack(spacing: 8) {
                    ProgressView()
                        .tint(.white)
                    Text("Сохранение файла…")
                        .font(.caption.bold())
                        .foregroundStyle(.white)
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .background(Color.black.opacity(0.75), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .clipped()
        .simultaneousGesture(
            DragGesture(minimumDistance: 18, coordinateSpace: .local)
                .onChanged { value in
                    guard value.startLocation.x <= 48,
                          !swipeBlockedByOwnBubble,
                          !isSupportOnlyBannedMode,
                          selectedMessageIds.isEmpty,
                          !audioRecorder.isRecording else { return }
                    let dx = value.translation.width
                    let dy = abs(value.translation.height)
                    if dx > 12 && dx > dy * 1.4 {
                        swipeBackOffset = min(220, max(0, dx - 10))
                    }
                }
                .onEnded { value in
                    let shouldExit = !swipeBlockedByOwnBubble &&
                        !isSupportOnlyBannedMode &&
                        selectedMessageIds.isEmpty &&
                        !audioRecorder.isRecording &&
                        (swipeBackOffset >= 88 || (value.predictedEndTranslation.width > 160 && value.translation.width > 42 && abs(value.translation.height) < 60))
                    swipeBlockedByOwnBubble = false
                    if shouldExit {
                        let gen = UIImpactFeedbackGenerator(style: .light)
                        gen.impactOccurred()
                        dismiss()
                    } else if ultraOptimization {
                        swipeBackOffset = 0
                    } else {
                        withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                            swipeBackOffset = 0
                        }
                    }
                }
        )
        .sheet(item: $exportingFileItem) { item in
            FluxFileActivitySheet(fileURL: item.url)
        }
        .navigationBarBackButtonHidden(true)
        .onAppear {
            let savedDraft = maxClient.draftsByChat[chat.id] ?? chat.draftText
            if draftText.isEmpty && !savedDraft.isEmpty {
                draftText = savedDraft
            }
            if let pendingJump = maxClient.pendingJumpMessageId, pendingJump != 0 {
                maxClient.pendingJumpMessageId = nil
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                    jumpTargetMessageId = pendingJump
                }
            }
            Task {
                await maxClient.openChat(chat.id)
                maxClient.refreshScheduledMessages(chatId: chat.id)
                maxClient.fetchBotCommands(chatId: chat.id, botUserId: chat.peerUserId)
                if chat.isGroup || chat.isChannel {
                    groupMembers = await maxClient.loadChatMembers(chat.id)
                }
            }
        }
        .onChange(of: draftText) { newValue in
            guard editingMessage == nil else { return }
            draftSaveTask?.cancel()
            draftSaveTask = Task {
                try? await Task.sleep(nanoseconds: 1_200_000_000)
                if !Task.isCancelled {
                    maxClient.saveDraft(chatId: chat.id, text: newValue)
                }
            }
        }
        .onDisappear {
            draftSaveTask?.cancel()
            if editingMessage == nil {
                maxClient.saveDraft(chatId: chat.id, text: draftText)
            }
            audioRecorder.cancelRecording()
            maxClient.closeChat(chat.id)
        }
        .sheet(isPresented: $showProfileDetail) {
            FluxProfileDetailSheet(chat: chat, strings: strings, palette: palette)
                .environmentObject(maxClient)
        }
        .sheet(item: $selectedSenderProfileChat) { targetChat in
            FluxProfileDetailSheet(
                chat: targetChat,
                strings: strings,
                palette: palette,
                onOpenChat: { opened in
                    maxClient.pendingDeepLinkChat = opened
                }
            )
            .environmentObject(maxClient)
        }
        .sheet(item: $readStatusMessage) { _ in
            NavigationStack {
                List {
                    if isLoadingReadStatus {
                        HStack {
                            Spacer()
                            ProgressView("Загрузка…")
                            Spacer()
                        }
                        .padding(.vertical, 20)
                    } else {
                        Section("Прочитали (\(readStatusReadBy.count))") {
                            if readStatusReadBy.isEmpty {
                                Text("Пока никто не прочитал")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            } else {
                                ForEach(readStatusReadBy) { user in
                                    Button {
                                        readStatusMessage = nil
                                        selectedSenderProfileChat = maxClient.chatItemForUserProfile(
                                            userId: user.id,
                                            fallbackName: user.fullName,
                                            fallbackAvatarUrl: user.avatarUrl
                                        )
                                    } label: {
                                        HStack(spacing: 10) {
                                            FluxAvatarView(
                                                urlString: user.avatarUrl,
                                                initials: String(user.fullName.prefix(1)),
                                                size: 36,
                                                palette: palette,
                                                isOnline: user.isBot ? false : user.isOnline
                                            )
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(user.fullName)
                                                    .font(.subheadline.weight(.medium))
                                                    .foregroundStyle(.primary)
                                                if !user.isBot && user.isOnline {
                                                    Text(strings.online)
                                                        .font(.caption2)
                                                        .foregroundStyle(palette.primary)
                                                }
                                            }
                                            Spacer()
                                            Image(systemName: "checkmark.circle.fill")
                                                .foregroundStyle(palette.primary)
                                        }
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                        Section("Не прочитали (\(readStatusUnreadBy.count))") {
                            if readStatusUnreadBy.isEmpty {
                                Text("Все участники прочитали сообщение")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            } else {
                                ForEach(readStatusUnreadBy) { user in
                                    Button {
                                        readStatusMessage = nil
                                        selectedSenderProfileChat = maxClient.chatItemForUserProfile(
                                            userId: user.id,
                                            fallbackName: user.fullName,
                                            fallbackAvatarUrl: user.avatarUrl
                                        )
                                    } label: {
                                        HStack(spacing: 10) {
                                            FluxAvatarView(
                                                urlString: user.avatarUrl,
                                                initials: String(user.fullName.prefix(1)),
                                                size: 36,
                                                palette: palette,
                                                isOnline: user.isBot ? false : user.isOnline
                                            )
                                            Text(user.fullName)
                                                .font(.subheadline.weight(.medium))
                                                .foregroundStyle(.primary)
                                            Spacer()
                                            Image(systemName: "clock")
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }
                .navigationTitle("Кто прочитал")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("Готово") { readStatusMessage = nil }
                    }
                }
            }
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showAttachSheet) {
            ChatAttachmentSheet(
                chatId: chat.id,
                strings: strings,
                palette: palette,
                onOpenVideoNote: {
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { showVideoNoteSheet = true }
                },
                onOpenFile: {
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { showFileImporter = true }
                },
                onOpenLocation: {
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { showLocationSheet = true }
                },
                onOpenContact: {
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { showContactSheet = true }
                },
                onOpenPoll: {
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { showPollSheet = true }
                },
                onEditSinglePhoto: { data in
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.28) {
                        pendingPhotoEdit = FluxPendingPhotoEditItem(data: data)
                    }
                },
                onEditSingleVideo: { fileUrl in
                    showAttachSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.28) {
                        pendingVideoEdit = FluxPendingVideoEditItem(fileURL: fileUrl)
                    }
                }
            )
            .environmentObject(maxClient)
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showLocationSheet) {
            FluxLocationPickerSheet(
                palette: palette,
                onSend: { lat, lon, acc in
                    maxClient.sendLocation(chatId: chat.id, latitude: lat, longitude: lon, accuracy: acc)
                },
                onSendLive: { lat, lon, mins, acc, addr in
                    maxClient.sendLiveLocation(chatId: chat.id, latitude: lat, longitude: lon, durationMinutes: mins, accuracy: acc, address: addr)
                }
            )
        }
        .sheet(isPresented: $showContactSheet) {
            FluxContactPickerSheet(palette: palette) { uid, first, last, phone in
                maxClient.sendContact(chatId: chat.id, userId: uid, firstName: first, lastName: last, phone: phone)
            }
            .environmentObject(maxClient)
        }
        .sheet(isPresented: $showPollSheet) {
            FluxPollCreatorSheet(palette: palette) { q, opts, anon, multi in
                maxClient.createPoll(chatId: chat.id, question: q, options: opts, isAnonymous: anon, allowMultiple: multi)
            }
        }
        .fileImporter(isPresented: $showFileImporter, allowedContentTypes: [.item], allowsMultipleSelection: false) { result in
            if case .success(let urls) = result, let fileUrl = urls.first {
                let accessed = fileUrl.startAccessingSecurityScopedResource()
                defer { if accessed { fileUrl.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: fileUrl), !data.isEmpty {
                    let name = fileUrl.lastPathComponent
                    let ext = fileUrl.pathExtension
                    let detectedMime = (!ext.isEmpty ? UTType(filenameExtension: ext)?.preferredMIMEType : nil) ?? "application/octet-stream"
                    Task {
                        await maxClient.sendAttachment(
                            chatId: chat.id,
                            kind: "FILE",
                            fileName: name,
                            mimeType: detectedMime,
                            data: data
                        )
                    }
                }
            }
        }
        .sheet(isPresented: $showEmojiPopover) {
            EmojiQuickPickerSheet(
                strings: strings,
                palette: palette,
                onSelectEmoji: { emoji in
                    let startOffset = draftText.utf16.count
                    draftText += emoji
                    if let serverAnimoji = maxClient.lookupServerAnimoji(emoji: emoji) {
                        let url = serverAnimoji.lottieUrl ?? serverAnimoji.lottiePlayUrl ?? serverAnimoji.iconUrl ?? ""
                        pendingAnimojiEntities.append(
                            FluxTextEntityItem(
                                offset: startOffset,
                                length: emoji.utf16.count,
                                kind: .animoji,
                                url: url,
                                entityId: serverAnimoji.id
                            )
                        )
                    }
                    showEmojiPopover = false
                },
                onSelectAnimoji: { item in
                    let glyph = item.emoji.isEmpty ? "✨" : item.emoji
                    let startOffset = draftText.utf16.count
                    draftText += glyph
                    let url = item.lottieUrl ?? item.lottiePlayUrl ?? item.iconUrl ?? ""
                    pendingAnimojiEntities.append(
                        FluxTextEntityItem(
                            offset: startOffset,
                            length: glyph.utf16.count,
                            kind: .animoji,
                            url: url,
                            entityId: item.id
                        )
                    )
                    showEmojiPopover = false
                },
                onSelectSticker: { sticker in
                    showEmojiPopover = false
                    maxClient.sendSticker(chatId: chat.id, sticker: sticker)
                },
                onSelectGif: { gif in
                    showEmojiPopover = false
                    Task { await maxClient.sendGif(chatId: chat.id, gif: gif) }
                },
                onOpenStickerCatalog: {
                    showEmojiPopover = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { showStickerCatalog = true }
                }
            )
            .environmentObject(maxClient)
            .presentationDetents([.medium, .large])
        }
        .onChange(of: draftText) { newText in
            if newText.isEmpty && !pendingAnimojiEntities.isEmpty {
                pendingAnimojiEntities.removeAll()
            }
        }
        .task(id: chat.id) {
            if maxClient.animojiSets.isEmpty {
                await maxClient.loadAnimojiCatalog()
            }
        }
        .sheet(isPresented: $showStickerCatalog) {
            FluxStickerCatalogSheet(palette: palette) { sticker in
                maxClient.sendSticker(chatId: chat.id, sticker: sticker)
            }
            .environmentObject(maxClient)
            .presentationDetents([.large])
        }
        .sheet(isPresented: $showScheduledQueue) {
            FluxScheduledMessagesSheet(chatId: chat.id, palette: palette)
                .environmentObject(maxClient)
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showBotCommandsSheet) {
            FluxBotCommandsMenuSheet(
                botTitle: liveChat.title,
                commands: maxClient.botCommandsByChat[chat.id] ?? [],
                palette: palette
            ) { cmd in
                let repId = replyingTo?.id ?? 0
                replyingTo = nil
                Task { await maxClient.sendText(chatId: chat.id, text: cmd.command, replyToId: repId) }
            }
            .presentationDetents([.medium, .large])
        }
        .sheet(item: $viewingLocation) { locItem in
            FluxLocationMapViewerSheet(item: locItem, palette: palette)
        }
        .fullScreenCover(item: $pendingPhotoEdit) { item in
            FluxIosPhotoEditorView(originalData: item.data, palette: palette) { editedData, caption in
                let ts = Int(Date().timeIntervalSince1970)
                Task {
                    await maxClient.sendAttachment(
                        chatId: chat.id,
                        kind: "PHOTO",
                        fileName: "photo_\(ts).jpg",
                        mimeType: "image/jpeg",
                        data: editedData,
                        caption: caption
                    )
                }
            }
        }
        .fullScreenCover(item: $pendingVideoEdit) { item in
            FluxIosVideoEditorView(videoURL: item.fileURL, palette: palette) { videoData, _, caption in
                let ts = Int(Date().timeIntervalSince1970)
                Task {
                    await maxClient.sendAttachment(
                        chatId: chat.id,
                        kind: "VIDEO",
                        fileName: "vid_\(ts).mp4",
                        mimeType: "video/mp4",
                        data: videoData,
                        caption: caption
                    )
                }
            }
        }
        .sheet(isPresented: $showVideoNoteSheet) {
            FluxVideoNoteRecorderSheet(palette: palette) { data, dur, path in
                maxClient.sendVideoNote(chatId: chat.id, data: data, durationSec: dur, localPath: path)
            }
        }
        .sheet(isPresented: Binding(
            get: { !forwardingMessages.isEmpty },
            set: { if !$0 { forwardingMessages = [] } }
        )) {
            FluxForwardPickerSheet(
                sourceChatId: chat.id,
                messages: forwardingMessages,
                palette: palette,
                onForwarded: { selectedMessageIds = [] }
            )
            .environmentObject(maxClient)
        }
        .fullScreenCover(item: $lightboxPayload) { payload in
            FluxPhotoLightboxSheet(urls: payload.urls, initialIndex: payload.initialIndex)
        }
        .fullScreenCover(item: $playingVideoMessage) { vidMsg in
            FluxVideoPlayerSheet(msg: vidMsg, palette: palette)
                .environmentObject(maxClient)
        }
        .sheet(item: $editHistoryMessage) { targetMsg in
            FluxEditHistorySheet(msg: targetMsg, palette: palette)
        }
        .sheet(item: $stickerPackLaunch) { req in
            FluxStickerPackPreviewSheet(
                setId: req.id,
                palette: palette,
                onSendSticker: { sticker in
                    maxClient.sendSticker(chatId: chat.id, sticker: sticker)
                }
            )
            .environmentObject(maxClient)
        }
        .sheet(item: $commentsPostMessage) { postMsg in
            FluxChannelCommentsSheet(
                channelChatId: chat.id,
                postMessage: postMsg,
                palette: palette
            )
            .environmentObject(maxClient)
        }
        .sheet(item: $activeBotMiniApp) { launch in
            let bridgeJson = maxClient.buildMiniAppBridgeConfigJson(
                botUserId: chat.peerUserId ?? chat.id,
                chatId: chat.id,
                url: launch.urlString,
                isDark: colorScheme == .dark
            )
            FluxMiniAppWebViewSheet(
                title: launch.title,
                urlString: launch.urlString,
                bridgeConfigJson: bridgeJson,
                palette: palette,
                onOpenInAppLink: { link in
                    activeBotMiniApp = nil
                    Task { await maxClient.handleDeepLink(url: link) }
                }
            )
        }
        .alert(strings.clearHistoryConfirm, isPresented: $showClearAlert) {
            Button(strings.clearHistory, role: .destructive) {
                maxClient.clearChatHistory(chatId: chat.id, forAll: false)
            }
            Button(strings.cancel, role: .cancel) {}
        }
        .sheet(isPresented: Binding(
            get: { pollVotersTitle != nil },
            set: { if !$0 { pollVotersTitle = nil; pollVotersList = [] } }
        )) {
            NavigationStack {
                Group {
                    if isLoadingPollVoters {
                        ProgressView("Загрузка проголосовавших…")
                    } else if pollVotersList.isEmpty {
                        Text("Список проголосовавших пуст")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    } else {
                        List(pollVotersList) { user in
                            HStack(spacing: 12) {
                                FluxAvatarView(
                                    urlString: user.avatarUrl,
                                    initials: String(user.fullName.prefix(1)),
                                    size: 38,
                                    palette: palette,
                                    isOnline: user.isBot ? false : user.isOnline
                                )
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(user.fullName).font(.subheadline.bold())
                                    if !user.username.isEmpty {
                                        Text("@\(user.username)").font(.caption).foregroundStyle(palette.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                .navigationTitle(pollVotersTitle ?? "Голосовали")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("Готово") { pollVotersTitle = nil }
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }

    private func handleBotButtonTap(message: FluxMessageItem, button: FluxInlineButtonItem) {
        let kind = button.kind.uppercased()
        if kind == "WEB_APP" || kind == "OPEN_APP" || kind == "MINI_APP" {
            let botUid = chat.peerUserId ?? chat.id
            let raw = button.url.isEmpty ? button.payload : button.url
            let title = button.text.isEmpty ? chat.title : button.text
            Task {
                var targetUrl = await maxClient.requestBotMiniAppUrl(
                    botUserId: botUid,
                    chatId: chat.id,
                    rawUrl: raw
                )
                if targetUrl.isEmpty {
                    targetUrl = maxClient.buildBotMiniAppUrl(botUserId: botUid, chatId: chat.id, rawUrl: raw)
                }
                if !targetUrl.isEmpty {
                    activeBotMiniApp = FluxBotMiniAppLaunch(title: title, urlString: targetUrl)
                }
            }
        } else if kind == "URL" || kind == "LINK" || !button.url.isEmpty {
            let raw = button.url.isEmpty ? button.payload : button.url
            let lower = raw.lowercased()
            if lower.contains("max.ru") || lower.hasPrefix("max://") || lower.hasPrefix("flux://") {
                Task { await maxClient.handleDeepLink(url: raw) }
            } else if let url = URL(string: raw) {
                openURL(url)
            }
        } else {
            let payload = button.payload.isEmpty ? button.text : button.payload
            maxClient.sendBotCallback(chatId: chat.id, messageId: message.id, payload: payload, intent: button.intent, callbackId: button.callbackId)
        }
    }

    private var chatHeader: some View {
        Group {
            if !selectedMessageIds.isEmpty {
                FluxTranslucentHeader(palette: palette, useGlass: true) {
                    HStack(spacing: 12) {
                        Button {
                            selectedMessageIds = []
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 16, weight: .medium))
                                .frame(width: 36, height: 36)
                        }
                        Text("Выбрано: \(selectedMessageIds.count)")
                            .font(.headline)
                        Spacer()
                        Button {
                            let chosen = allMessages.filter { selectedMessageIds.contains($0.id) }
                            if !chosen.isEmpty {
                                forwardingMessages = chosen
                            }
                        } label: {
                            Image(systemName: "arrowshape.turn.up.right")
                                .font(.system(size: 17, weight: .medium))
                                .foregroundStyle(palette.primary)
                        }
                        Button {
                            let joined = allMessages
                                .filter { selectedMessageIds.contains($0.id) && !$0.text.isEmpty }
                                .map(\.text)
                                .joined(separator: "\n")
                            if !joined.isEmpty {
                                UIPasteboard.general.string = joined
                            }
                            selectedMessageIds = []
                        } label: {
                            Image(systemName: "doc.on.doc")
                                .font(.system(size: 17, weight: .medium))
                        }
                        Button(role: .destructive) {
                            let ids = Array(selectedMessageIds)
                            selectedMessageIds = []
                            Task {
                                for mid in ids {
                                    await maxClient.deleteMessage(chatId: chat.id, messageId: mid, revoke: false)
                                }
                            }
                        } label: {
                            Image(systemName: "trash")
                                .font(.system(size: 17, weight: .medium))
                                .foregroundStyle(.red)
                        }
                    }
                }
            } else {
                // Floating Liquid-Glass Chat Top Bar (Back circle + Profile pill + Actions pill)
                HStack(spacing: 8) {
                    Button {
                        if isSupportOnlyBannedMode {
                            onSupportBack?()
                        } else {
                            dismiss()
                        }
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(.primary)
                            .frame(width: 44, height: 44)
                            .background(.ultraThinMaterial, in: Circle())
                            .overlay(
                                Circle().stroke(Color.primary.opacity(0.12), lineWidth: 0.8)
                            )
                            .shadow(color: Color.black.opacity(0.08), radius: 6, x: 0, y: 2)
                    }
                    .buttonStyle(.plain)

                    Button {
                        if !isSupportOnlyBannedMode {
                            showProfileDetail = true
                        }
                    } label: {
                        HStack(spacing: 10) {
                            FluxAvatarView(
                                urlString: chat.avatarUrl,
                                initials: chat.initials,
                                size: 36,
                                palette: palette,
                                isOnline: chat.isBot ? false : chat.isOnline,
                                isSavedMessages: chat.isSaved
                            )
                            VStack(alignment: .leading, spacing: 1) {
                                HStack(spacing: 4) {
                                    Text(isSupportOnlyBannedMode ? "Администратор Flux" : chat.title)
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.primary)
                                        .lineLimit(1)
                                    if chat.isVerified {
                                        FluxVerifiedBadgeView(size: 14)
                                    }
                                    FluxBadgeView(
                                        userId: chat.peerUserId,
                                        displayName: chat.title,
                                        size: 16,
                                        palette: palette
                                    )
                                    if chat.isBot {
                                        Text("BOT")
                                            .font(.system(size: 9, weight: .bold))
                                            .padding(.horizontal, 5)
                                            .padding(.vertical, 1)
                                            .background(palette.primary.opacity(0.16), in: Capsule())
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                                HStack(spacing: 6) {
                                    Text(isSupportOnlyBannedMode ? "Поддержка разблокировки" : chatHeaderSubtitle)
                                        .font(.caption2)
                                        .foregroundStyle(chat.typingText != nil || (!chat.isBot && chat.isOnline) ? palette.primary : .secondary)
                                        .lineLimit(1)
                                    if !isSupportOnlyBannedMode && badgeStore.isUserBanned(chat.peerUserId) {
                                        Text("Заблокирован")
                                            .font(.system(size: 9, weight: .bold))
                                            .foregroundStyle(.red)
                                            .padding(.horizontal, 5)
                                            .padding(.vertical, 1)
                                            .background(Color.red.opacity(0.14), in: Capsule())
                                    }
                                }
                            }
                            Spacer(minLength: 0)
                        }
                        .padding(.leading, 6)
                        .padding(.trailing, 12)
                        .frame(height: 44)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(
                            Capsule().stroke(Color.primary.opacity(0.12), lineWidth: 0.8)
                        )
                        .shadow(color: Color.black.opacity(0.08), radius: 6, x: 0, y: 2)
                    }
                    .buttonStyle(.plain)

                    if !isSupportOnlyBannedMode {
                        HStack(spacing: 2) {
                            if !(chat.webAppUrl ?? "").isEmpty {
                                Button {
                                    let botUid = chat.peerUserId ?? chat.id
                                    let raw = chat.webAppUrl ?? ""
                                    Task {
                                        var targetUrl = await maxClient.requestBotMiniAppUrl(
                                            botUserId: botUid,
                                            chatId: chat.id,
                                            rawUrl: raw
                                        )
                                        if targetUrl.isEmpty {
                                            targetUrl = maxClient.buildBotMiniAppUrl(
                                                botUserId: botUid,
                                                chatId: chat.id,
                                                rawUrl: raw
                                            )
                                        }
                                        if !targetUrl.isEmpty {
                                            activeBotMiniApp = FluxBotMiniAppLaunch(title: chat.title, urlString: targetUrl)
                                        }
                                    }
                                } label: {
                                    Image(systemName: "square.grid.2x2")
                                        .font(.system(size: 16, weight: .medium))
                                        .foregroundStyle(palette.primary)
                                        .frame(width: 38, height: 42)
                                }
                                .buttonStyle(.plain)
                            } else if let uid = liveChat.peerUserId, !liveChat.isBot && liveChat.canCall {
                                Button {
                                    Task { await maxClient.startCall(userId: uid, peerName: liveChat.title, isVideo: false) }
                                } label: {
                                    Image(systemName: "phone")
                                        .font(.system(size: 16, weight: .medium))
                                        .foregroundStyle(.primary)
                                        .frame(width: 36, height: 42)
                                }
                                .buttonStyle(.plain)
                                Button {
                                    Task { await maxClient.startCall(userId: uid, peerName: liveChat.title, isVideo: true) }
                                } label: {
                                    Image(systemName: "video")
                                        .font(.system(size: 16, weight: .medium))
                                        .foregroundStyle(.primary)
                                        .frame(width: 36, height: 42)
                                }
                                .buttonStyle(.plain)
                            } else if liveChat.isGroup && !liveChat.isChannel && liveChat.isSubscribed && liveChat.canCall {
                                Button {
                                    Task {
                                        if let err = await maxClient.startGroupVideoCall(chatId: liveChat.id, title: liveChat.title, isVideo: true),
                                           !err.isEmpty {
                                            maxClient.pendingDeepLinkBanner = err
                                        }
                                    }
                                } label: {
                                    Image(systemName: "video.badge.plus")
                                        .font(.system(size: 16, weight: .medium))
                                        .foregroundStyle(.primary)
                                        .frame(width: 38, height: 42)
                                }
                                .buttonStyle(.plain)
                            }
                            Menu {
                                Button {
                                    showProfileDetail = true
                                } label: {
                                    Label("Профиль и медиа", systemImage: "person.crop.circle")
                                }
                                Button {
                                    withAnimation { isSearchingMessages.toggle() }
                                } label: {
                                    Label("Поиск по чату", systemImage: "magnifyingglass")
                                }
                                Button {
                                    showScheduledQueue = true
                                } label: {
                                    let schedCount = (maxClient.scheduledMessagesByChat[chat.id] ?? []).count
                                    Label(
                                        schedCount > 0 ? "Отложенные (\(schedCount))" : "Отложенные сообщения",
                                        systemImage: "clock"
                                    )
                                }
                                Button {
                                    maxClient.toggleMute(chatId: liveChat.id, muted: !liveChat.isMuted)
                                } label: {
                                    Label(
                                        liveChat.isMuted ? strings.unmute : strings.mute,
                                        systemImage: liveChat.isMuted ? "bell" : "bell.slash"
                                    )
                                }
                                if liveChat.isChannel {
                                    if liveChat.isSubscribed {
                                        Button(role: .destructive) {
                                            Task { _ = await maxClient.unsubscribeFromChannel(chatId: liveChat.id) }
                                        } label: {
                                            Label("Отписаться от канала", systemImage: "xmark.circle")
                                        }
                                    } else {
                                        Button {
                                            Task { _ = await maxClient.subscribeToChannel(chatId: liveChat.id, inviteLink: liveChat.inviteLink) }
                                        } label: {
                                            Label("Подписаться на канал", systemImage: "plus.circle")
                                        }
                                    }
                                }
                                Button {
                                    maxClient.setChatAutoDelete(chatId: chat.id, ttlSeconds: 86_400)
                                } label: {
                                    Label("\(strings.autoDeleteTimer): 24h", systemImage: "timer")
                                }
                                Divider()
                                Button(role: .destructive) {
                                    showClearAlert = true
                                } label: {
                                    Label(strings.clearHistory, systemImage: "trash")
                                }
                            } label: {
                                Image(systemName: "ellipsis")
                                    .font(.system(size: 16, weight: .semibold))
                                    .rotationEffect(.degrees(90))
                                    .foregroundStyle(.primary)
                                    .frame(width: 34, height: 42)
                            }
                        }
                        .padding(.horizontal, 4)
                        .frame(height: 44)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(
                            Capsule().stroke(Color.primary.opacity(0.12), lineWidth: 0.8)
                        )
                        .shadow(color: Color.black.opacity(0.08), radius: 6, x: 0, y: 2)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(
                    LinearGradient(
                        colors: [Color.black.opacity(0.16), Color.clear],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                    .allowsHitTesting(false)
                )
            }
        }
    }

    private var chatHeaderSubtitle: String {
        if let typing = liveChat.typingText { return typing }
        if liveChat.isBot { return "Бот" }
        if liveChat.isChannel {
            let subs = liveChat.memberCount > 0 ? "\(liveChat.memberCount) подп." : strings.channels
            return liveChat.isSubscribed ? "\(subs) • Вы подписаны" : subs
        }
        if liveChat.isGroup { return strings.groups }
        return liveChat.isOnline ? strings.online : strings.connected
    }

    private var firstUnreadMessageId: Int64? {
        guard initialUnreadSnapshot > 0, !messages.isEmpty else { return nil }
        let tail = Array(messages.suffix(min(initialUnreadSnapshot, messages.count)))
        return tail.first(where: { !$0.isOutgoing })?.id ?? tail.first?.id
    }

    private var messagesScrollArea: some View {
        ScrollViewReader { proxy in
            ScrollView {
                messagesLazyList
            }
            .onAppear {
                if initialUnreadSnapshot == 0 && liveChat.unreadCount > 0 {
                    initialUnreadSnapshot = liveChat.unreadCount
                }
                if !hasAppliedInitialUnreadScroll {
                    if let unreadId = firstUnreadMessageId {
                        hasAppliedInitialUnreadScroll = true
                        proxy.scrollTo(unreadId, anchor: .top)
                    } else if !messages.isEmpty {
                        hasAppliedInitialUnreadScroll = true
                        scrollToLatest(proxy: proxy)
                    }
                }
            }
            .onChange(of: messages.count) { _ in
                if !hasAppliedInitialUnreadScroll {
                    if let unreadId = firstUnreadMessageId {
                        hasAppliedInitialUnreadScroll = true
                        proxy.scrollTo(unreadId, anchor: .top)
                        return
                    } else if !messages.isEmpty {
                        hasAppliedInitialUnreadScroll = true
                    }
                }
                scrollToLatest(proxy: proxy)
            }
            .onChange(of: messages.last?.id) { _ in
                if hasAppliedInitialUnreadScroll {
                    scrollToLatest(proxy: proxy)
                }
            }
            .onChange(of: jumpTargetMessageId) { targetId in
                guard let targetId else { return }
                jumpTargetMessageId = nil
                withAnimation(FluxMotion.flow(speed: animSpeed)) {
                    proxy.scrollTo(targetId, anchor: .center)
                    highlightedMessageId = targetId
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.7) {
                    if highlightedMessageId == targetId {
                        withAnimation(.easeOut(duration: 0.25)) {
                            highlightedMessageId = nil
                        }
                    }
                }
            }
        }
    }

    private func scrollToLatest(proxy: ScrollViewProxy) {
        guard let last = messages.last else { return }
        withAnimation(FluxMotion.flow(speed: animSpeed)) {
            proxy.scrollTo(last.id, anchor: .bottom)
        }
    }

    private var messagesLazyList: some View {
        let unreadBoundaryId = firstUnreadMessageId
        let lastMsgId = messages.last?.id
        return LazyVStack(spacing: 9) {
            ForEach(Array(messages.enumerated()), id: \.element.id) { idx, msg in
                let prevMsg: FluxMessageItem? = idx > 0 ? messages[idx - 1] : nil
                let showDate = msg.date > 0 && (prevMsg == nil || prevMsg!.date <= 0 || fluxChatDayKey(msg.date) != fluxChatDayKey(prevMsg!.date))
                if showDate {
                    FluxChatDateSeparatorPill(timestampSec: msg.date)
                }
                if let unreadBoundaryId, msg.id == unreadBoundaryId {
                    HStack {
                        Spacer()
                        Text("Непрочитанные сообщения")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(palette.primary)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 5)
                            .background(palette.primary.opacity(0.14), in: Capsule())
                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
                if msg.isSystem || isIosLegacySystemMessage(msg) {
                    FluxChatSystemMessagePill(text: msg.text.isEmpty ? "Системное событие" : msg.text)
                } else {
                    messageRow(for: msg)
                        .onAppear {
                            if msg.id == lastMsgId && (hasAppliedInitialUnreadScroll || initialUnreadSnapshot == 0) {
                                maxClient.markChatRead(chatId: chat.id)
                            }
                        }
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .animation(FluxMotion.flow(speed: animSpeed), value: messages.count)
    }

    @ViewBuilder
    private func messageRow(for msg: FluxMessageItem) -> some View {
        let isSelecting = !selectedMessageIds.isEmpty
        let isSelected = selectedMessageIds.contains(msg.id)
        HStack(alignment: .center, spacing: 8) {
            if isSelecting {
                Button {
                    if isSelected { selectedMessageIds.remove(msg.id) }
                    else { selectedMessageIds.insert(msg.id) }
                } label: {
                    Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(isSelected ? palette.primary : .secondary)
                }
                .buttonStyle(.plain)
            }
            ZStack(alignment: msg.isOutgoing ? .leading : .trailing) {
                MessageBubble(
                    msg: msg,
                    isBotChat: liveChat.isBot,
                    isChannelChat: liveChat.isChannel,
                    channelCommentsEnabled: liveChat.commentsEnabled || liveChat.linkedChatId != nil,
                    isHighlighted: highlightedMessageId == msg.id,
                    uploadProgress: maxClient.uploadProgressByMsgId[msg.id],
                    strings: strings,
                    palette: palette,
                    cornerRadius: bubbleRadius,
                    onReaction: { emoji in
                        maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: emoji)
                    },
                    onBotButtonTap: { button in
                        handleBotButtonTap(message: msg, button: button)
                    },
                    onOpenPhotos: { urls, idx in
                        lightboxPayload = FluxLightboxPayload(urls: urls, initialIndex: idx)
                    },
                    onOpenVideo: {
                        playingVideoMessage = msg
                    },
                    onOpenStickerPack: { setId in
                        if setId != 0 {
                            stickerPackLaunch = FluxStickerPackLaunch(id: setId)
                        }
                    },
                    onOpenComments: {
                        commentsPostMessage = msg
                    },
                    onVotePoll: { optIdx in
                        maxClient.votePoll(chatId: chat.id, messageId: msg.id, optionIndex: optIdx)
                    },
                    onShowPollVoters: { opt in
                        pollVotersTitle = opt.text
                        pollVotersList = []
                        isLoadingPollVoters = true
                        Task {
                            pollVotersList = await maxClient.fetchPollVoters(
                                chatId: chat.id,
                                messageId: msg.id,
                                pollId: msg.pollId,
                                answerId: opt.id
                            )
                            isLoadingPollVoters = false
                        }
                    },
                    onJumpToMessage: { targetId in
                        jumpTargetMessageId = targetId
                    },
                    onOpenSenderProfile: { senderId in
                        guard senderId != 0 && !isSupportOnlyBannedMode else { return }
                        selectedSenderProfileChat = maxClient.chatItemForUserProfile(
                            userId: senderId,
                            fallbackName: msg.senderName,
                            fallbackAvatarUrl: msg.senderAvatarUrl
                        )
                    },
                    onOpenLocation: { locItem in
                        viewingLocation = locItem
                    },
                    onSaveFile: isExportableMessage(msg) ? {
                        exportMessageFile(msg)
                    } : nil,
                    onOwnBubbleRightSwipeChanged: { blocked in
                        swipeBlockedByOwnBubble = blocked
                        if blocked && swipeBackOffset > 0 {
                            swipeBackOffset = 0
                        }
                    },
                    onRetryFailed: {
                        maxClient.retryFailedMessage(chatId: chat.id, messageId: msg.id)
                    },
                    onCancelFailed: {
                        maxClient.cancelFailedMessage(chatId: chat.id, messageId: msg.id)
                    }
                )
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
                .onTapGesture {
                    if isSelecting {
                        if isSelected { selectedMessageIds.remove(msg.id) }
                        else { selectedMessageIds.insert(msg.id) }
                    }
                }
                .onTapGesture(count: 2) {
                    if isSelecting {
                        if isSelected { selectedMessageIds.remove(msg.id) }
                        else { selectedMessageIds.insert(msg.id) }
                        return
                    }
                    let gen = UIImpactFeedbackGenerator(style: .medium)
                    gen.impactOccurred()
                    let alreadyChosen = msg.reactions.contains { $0.emoji == "❤️" && $0.isChosen }
                    maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: "❤️")
                    if !alreadyChosen {
                        withAnimation(.spring(response: 0.28, dampingFraction: 0.55)) {
                            doubleTapHeartMessageId = msg.id
                        }
                        let targetId = msg.id
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.65) {
                            if doubleTapHeartMessageId == targetId {
                                withAnimation(.easeOut(duration: 0.22)) {
                                    doubleTapHeartMessageId = nil
                                }
                            }
                        }
                    }
                }

                if doubleTapHeartMessageId == msg.id {
                    Text("❤️")
                        .font(.system(size: 30))
                        .padding(.horizontal, 12)
                        .transition(.scale.combined(with: .opacity))
                        .allowsHitTesting(false)
                }
            }
        }
        .frame(maxWidth: .infinity)
        .background(
            isSelected
                ? palette.primary.opacity(0.20)
                : (highlightedMessageId == msg.id ? palette.primary.opacity(0.16) : Color.clear),
            in: RoundedRectangle(cornerRadius: 14, style: .continuous)
        )
        .id(msg.id)
        .transition(.opacity.combined(with: .move(edge: .bottom)))
        .contextMenu {
            messageContextMenu(for: msg)
        }
    }

    @ViewBuilder
    private func messageContextMenu(for msg: FluxMessageItem) -> some View {
        if msg.isOutgoing && msg.isFailed {
            Button {
                maxClient.retryFailedMessage(chatId: chat.id, messageId: msg.id)
            } label: {
                Label("Повторить отправку", systemImage: "arrow.clockwise")
            }
            Button(role: .destructive) {
                maxClient.cancelFailedMessage(chatId: chat.id, messageId: msg.id)
            } label: {
                Label("Отменить отправку", systemImage: "xmark.circle")
            }
            Divider()
        }
        let quickEmojis: [String] = {
            let serverQuick = maxClient.allServerAnimojis.prefix(6).compactMap { $0.emoji.isEmpty ? nil : $0.emoji }
            return serverQuick.isEmpty ? ["👍", "❤️", "🔥", "😂", "😮", "😢"] : Array(serverQuick)
        }()
        ForEach(quickEmojis, id: \.self) { emoji in
            Button {
                maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: emoji)
            } label: {
                Text("Реакция \(emoji)")
            }
        }
        Divider()
        Button {
            replyingTo = msg
            editingMessage = nil
        } label: {
            Label(strings.reply, systemImage: "arrowshape.turn.up.left")
        }
        Button {
            selectedMessageIds.insert(msg.id)
        } label: {
            Label("Выделить", systemImage: "checkmark.circle")
        }
        if !msg.pollOptions.isEmpty && msg.pollOptions.contains(where: { $0.isChosen }) {
            Button {
                maxClient.cancelPollVote(chatId: chat.id, messageId: msg.id)
            } label: {
                Label("Отменить голос", systemImage: "arrow.uturn.backward")
            }
        }
        Button {
            readStatusMessage = msg
            readStatusReadBy = []
            readStatusUnreadBy = []
            isLoadingReadStatus = true
            Task {
                let tsMs = msg.timestampMs > 0 ? msg.timestampMs : (msg.date * 1000)
                let res = await maxClient.fetchMessageReadStatus(
                    chatId: chat.id,
                    messageTimestampMs: tsMs,
                    senderId: msg.senderId
                )
                readStatusReadBy = res.readBy
                readStatusUnreadBy = res.unreadBy
                isLoadingReadStatus = false
            }
        } label: {
            Label("Кто прочитал", systemImage: "eye")
        }
        Button {
            forwardingMessages = [msg]
        } label: {
            Label("Переслать", systemImage: "arrowshape.turn.up.right")
        }
        Button {
            maxClient.pinMessage(chatId: chat.id, messageId: msg.id, pin: !msg.isPinned)
        } label: {
            Label(msg.isPinned ? strings.unpin : strings.pin, systemImage: "pin")
        }
        if msg.isOutgoing && !msg.text.isEmpty {
            Button {
                editingMessage = msg
                replyingTo = nil
                draftText = msg.text
            } label: {
                Label(strings.edit, systemImage: "pencil")
            }
        }
        if msg.isEdited || !msg.editHistory.isEmpty {
            Button {
                editHistoryMessage = msg
            } label: {
                Label("История изменений", systemImage: "clock.arrow.circlepath")
            }
        }
        if isExportableMessage(msg) {
            Button {
                exportMessageFile(msg)
            } label: {
                Label("Сохранить файл", systemImage: "square.and.arrow.down")
            }
        }
        if !msg.text.isEmpty {
            Button {
                UIPasteboard.general.string = msg.text
            } label: {
                Label(strings.copyLabel, systemImage: "doc.on.doc")
            }
        }
        Divider()
        if badgeStore.isOwner {
            Button(role: .destructive) {
                maxClient.deleteMessageForFlux(chatId: chat.id, message: msg)
                if msg.isOutgoing {
                    Task { await maxClient.deleteMessage(chatId: chat.id, messageId: msg.id, revoke: true) }
                }
            } label: {
                Label("Удалить для Flux", systemImage: "trash.slash.fill")
            }
        }
        if msg.isOutgoing || liveChat.isAdmin {
            Button(role: .destructive) {
                Task { await maxClient.deleteMessage(chatId: chat.id, messageId: msg.id, revoke: true) }
            } label: {
                Label("Удалить у всех", systemImage: "trash.fill")
            }
        }
    }

    private var channelSubscriberMuteBar: some View {
        Group {
            if !liveChat.isSubscribed {
                Button {
                    Task {
                        _ = await maxClient.subscribeToChannel(chatId: liveChat.id, inviteLink: liveChat.inviteLink)
                    }
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "plus.circle.fill")
                            .font(.subheadline.weight(.semibold))
                        Text("Подписаться")
                            .font(.subheadline.weight(.bold))
                    }
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(palette.primary, in: Capsule())
                    .shadow(color: palette.primary.opacity(0.32), radius: 10, x: 0, y: 4)
                }
                .buttonStyle(.plain)
            } else {
                HStack(spacing: 10) {
                    Button {
                        maxClient.toggleMute(chatId: liveChat.id, muted: !liveChat.isMuted)
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: liveChat.isMuted ? "bell.fill" : "bell.slash.fill")
                                .font(.subheadline.weight(.semibold))
                            Text(liveChat.isMuted ? "Включить звук" : "Выключить звук")
                                .font(.subheadline.weight(.semibold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(palette.primary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(Capsule().stroke(Color.primary.opacity(0.14), lineWidth: 0.8))
                        .shadow(color: Color.black.opacity(0.10), radius: 8, x: 0, y: 3)
                    }
                    .buttonStyle(.plain)

                    if !liveChat.canWrite {
                        Button(role: .destructive) {
                            Task {
                                _ = await maxClient.unsubscribeFromChannel(chatId: liveChat.id)
                            }
                        } label: {
                            Text("Отписаться")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.red)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 12)
                                .background(.ultraThinMaterial, in: Capsule())
                                .overlay(Capsule().stroke(Color.red.opacity(0.28), lineWidth: 0.8))
                                .shadow(color: Color.black.opacity(0.08), radius: 6, x: 0, y: 2)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(Color.clear)
    }

    @ViewBuilder
    private var replyEditBanner: some View {
        if let rep = replyingTo {
            let repSnippet = rep.text.isEmpty
                ? (rep.mediaLabel
                    ?? (rep.isAudio ? "🎤 Голосовое сообщение"
                        : rep.isVideoNote ? "⭕ Видеосообщение"
                        : rep.isVideo ? "🎬 Видео"
                        : rep.isDocument ? "📎 \(rep.fileName.isEmpty ? "Файл" : rep.fileName)"
                        : "Вложение"))
                : String(rep.text.prefix(40))
            HStack {
                Label("\(strings.reply): \(repSnippet)", systemImage: "arrowshape.turn.up.left")
                    .font(.caption)
                    .lineLimit(1)
                Spacer()
                Button { replyingTo = nil } label: { Image(systemName: "xmark.circle.fill") }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 6)
            .background(.ultraThinMaterial)
            .transition(.move(edge: .bottom).combined(with: .opacity))
        } else if let edit = editingMessage {
            let editSnippet = edit.text.isEmpty ? (edit.mediaLabel ?? "Вложение") : String(edit.text.prefix(40))
            HStack {
                Label("\(strings.edit): \(editSnippet)", systemImage: "pencil")
                    .font(.caption)
                    .lineLimit(1)
                Spacer()
                Button {
                    editingMessage = nil
                    draftText = ""
                } label: { Image(systemName: "xmark.circle.fill") }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 6)
            .background(.ultraThinMaterial)
            .transition(.move(edge: .bottom).combined(with: .opacity))
        }
    }

    private func formatVoiceTimer(_ seconds: Int) -> String {
        let clamped = max(0, seconds)
        return String(format: "%02d:%02d", clamped / 60, clamped % 60)
    }

    private var lockedOrActiveRecordingBar: some View {
        HStack(spacing: 12) {
            Circle()
                .fill(Color.red)
                .frame(width: 10, height: 10)
            Text(formatVoiceTimer(audioRecorder.elapsedSec))
                .font(.headline)
                .monospacedDigit()
                .foregroundStyle(.red)
            Text(isLockedRecording ? strings.recordingLockedLabel : strings.slideToCancelHint)
                .font(.caption)
                .foregroundStyle(.secondary)
            Spacer()
            Button(strings.cancel) {
                isLockedRecording = false
                isHoldingRecord = false
                audioRecorder.cancelRecording()
            }
            .foregroundStyle(.red)
            Button {
                isLockedRecording = false
                isHoldingRecord = false
                if let rec = audioRecorder.stopAndCollect() {
                    maxClient.sendVoiceNote(chatId: chat.id, data: rec.data, durationSec: rec.durationSec, localPath: rec.localPath)
                }
            } label: {
                Image(systemName: "arrow.up.circle.fill")
                    .font(.system(size: 32))
                    .foregroundStyle(palette.primary)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(.ultraThinMaterial)
    }

    private var mentionSuggestionsStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(mentionSuggestions) { user in
                    Button {
                        applyMention(user)
                    } label: {
                        HStack(spacing: 6) {
                            FluxAvatarView(
                                urlString: user.avatarUrl,
                                initials: String(user.fullName.prefix(1)),
                                size: 22,
                                palette: palette
                            )
                            Text(user.username.isEmpty ? user.fullName : "@\(user.username)")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.primary)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(palette.primary.opacity(0.14), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
        }
        .background(.ultraThinMaterial)
    }

    private func applyMention(_ user: FluxUserItem) {
        let handle = user.username.isEmpty ? user.firstName : user.username
        if let atRange = draftText.range(of: "@", options: .backwards) {
            draftText.replaceSubrange(atRange.lowerBound..<draftText.endIndex, with: "@\(handle) ")
        } else {
            draftText += "@\(handle) "
        }
    }

    private func buildActiveDraftEntities(for text: String) -> [FluxTextEntityItem] {
        let utf16Len = text.utf16.count
        guard utf16Len > 0 else { return [] }
        var result: [FluxTextEntityItem] = []
        if !activeDraftStyles.isEmpty {
            let orderedKinds: [FluxTextEntityKind] = [.bold, .italic, .underline, .strikethrough, .code, .spoiler]
            for kind in orderedKinds where activeDraftStyles.contains(kind) {
                result.append(FluxTextEntityItem(offset: 0, length: utf16Len, kind: kind, url: ""))
            }
        }
        let validAnimoji = pendingAnimojiEntities.filter {
            $0.offset >= 0 && $0.length > 0 && ($0.offset + $0.length) <= utf16Len
        }
        if !validAnimoji.isEmpty {
            result.append(contentsOf: validAnimoji)
        } else if let standalone = FluxDesignHelper.extractJumboEmojis(text), !maxClient.animojiSets.isEmpty {
            var cursor = 0
            for ch in text {
                let s = String(ch)
                let len = s.utf16.count
                if !ch.isWhitespace, let match = maxClient.lookupServerAnimoji(emoji: s) {
                    let url = match.lottieUrl ?? match.lottiePlayUrl ?? match.iconUrl ?? ""
                    result.append(FluxTextEntityItem(offset: cursor, length: len, kind: .animoji, url: url, entityId: match.id))
                }
                cursor += len
            }
            _ = standalone
        }
        return result
    }

    private func sendCurrentDraft(silent: Bool = false, scheduledTimeMs: Int64 = 0) {
        let text = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        let entitiesToSend = buildActiveDraftEntities(for: text)
        let replyId = replyingTo?.id ?? 0
        let editTarget = editingMessage
        draftText = ""
        activeDraftStyles.removeAll()
        pendingAnimojiEntities.removeAll()
        replyingTo = nil
        editingMessage = nil
        draftSaveTask?.cancel()
        maxClient.saveDraft(chatId: chat.id, text: "")
        if let editTarget {
            Task {
                await maxClient.editMessage(chatId: chat.id, messageId: editTarget.id, newText: text)
            }
        } else if silent || scheduledTimeMs > 0 {
            maxClient.sendTextScheduledOrSilent(
                chatId: chat.id,
                text: text,
                replyToId: replyId,
                silent: silent,
                scheduledTimeMs: scheduledTimeMs,
                entities: entitiesToSend
            )
        } else {
            Task {
                await maxClient.sendText(chatId: chat.id, text: text, replyToId: replyId, entities: entitiesToSend)
            }
        }
    }

    private var formattingToolbar: some View {
        VStack(alignment: .leading, spacing: 4) {
            if !activeDraftStyles.isEmpty {
                let previewText = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
                if !previewText.isEmpty {
                    HStack(spacing: 8) {
                        Text(
                            fluxFormatAttributedText(
                                text: previewText,
                                entities: buildActiveDraftEntities(for: previewText),
                                isOutgoing: false,
                                fontSize: 14,
                                revealedSpoilers: true
                            )
                        )
                        .lineLimit(2)
                        .foregroundStyle(.primary)
                        Spacer(minLength: 4)
                        Button {
                            activeDraftStyles.removeAll()
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 5)
                    .background(palette.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .padding(.horizontal, 12)
                    .padding(.top, 5)
                }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    formatChip(label: "B", weight: .bold, kind: .bold)
                    formatChip(label: "I", italic: true, kind: .italic)
                    formatChip(label: "U", underline: true, kind: .underline)
                    formatChip(label: "S", strike: true, kind: .strikethrough)
                    formatChip(label: "</>", mono: true, kind: .code)
                    formatChip(label: "Спойлер", kind: .spoiler)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 5)
            }
        }
        .background(.ultraThinMaterial)
    }

    private func formatChip(
        label: String,
        weight: Font.Weight = .semibold,
        italic: Bool = false,
        underline: Bool = false,
        strike: Bool = false,
        mono: Bool = false,
        kind: FluxTextEntityKind
    ) -> some View {
        let isActive = activeDraftStyles.contains(kind)
        return Button {
            if isActive {
                activeDraftStyles.remove(kind)
            } else {
                activeDraftStyles.insert(kind)
            }
            let gen = UIImpactFeedbackGenerator(style: .light)
            gen.impactOccurred()
        } label: {
            Text(label)
                .font(mono ? .caption.monospaced() : .caption.weight(weight))
                .italic(italic)
                .underline(underline)
                .strikethrough(strike)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(
                    isActive ? palette.primary : palette.primary.opacity(0.14),
                    in: RoundedRectangle(cornerRadius: 9, style: .continuous)
                )
                .foregroundStyle(isActive ? Color.white : palette.primary)
        }
        .buttonStyle(.plain)
    }

    private var composerBar: some View {
        let schedQueue = maxClient.scheduledMessagesByChat[chat.id] ?? []
        let activeHoldVoice = isHoldingRecord || audioRecorder.isRecording
        let isNew = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let isDark = colorScheme == .dark
        let useLiquidGlass = liquidGlassEnabled && !ultraOptimization
        let composerFill = FluxDesignHelper.tonalSurface(primary: palette.primary, dark: isDark, level: 2)
        return HStack(spacing: 8) {
            if activeHoldVoice {
                let recRow = HStack(spacing: 10) {
                    Circle()
                        .fill(Color.red)
                        .frame(width: 10, height: 10)
                        .scaleEffect(0.85 + 0.35 * audioRecorder.amplitude)
                    Text(formatVoiceTimer(audioRecorder.elapsedSec))
                        .font(.headline)
                        .monospacedDigit()
                        .foregroundStyle(.red)
                    Spacer(minLength: 4)
                    Text(strings.slideToCancelHint)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .offset(x: min(0, dragOffset.width * 0.4))
                }
                .padding(.horizontal, 14)
                .frame(maxWidth: .infinity, minHeight: 46)
                if useLiquidGlass {
                    recRow
                        .fluxLiquidGlassCapsule(tint: .red, isDark: isDark, interactive: false, elevation: 10)
                } else if isNew {
                    recRow
                        .background(composerFill, in: Capsule())
                } else {
                    recRow
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(Capsule().stroke(Color.primary.opacity(0.10), lineWidth: 0.8))
                }
            } else {
                let inputCapsule = HStack(spacing: 4) {
                    Button {
                        showAttachSheet = true
                    } label: {
                        Image(systemName: "paperclip")
                            .font(.system(size: 19, weight: .medium))
                            .foregroundStyle(.secondary)
                            .frame(width: 36, height: 36)
                    }
                    .buttonStyle(.plain)

                    if !schedQueue.isEmpty {
                        Button {
                            showScheduledQueue = true
                        } label: {
                            Image(systemName: "clock.badge.checkmark")
                                .font(.system(size: 16, weight: .medium))
                                .foregroundStyle(palette.primary)
                                .frame(width: 30, height: 30)
                        }
                        .buttonStyle(.plain)
                    }

                    TextField(strings.messagePlaceholder, text: $draftText, axis: .vertical)
                        .lineLimit(1...5)
                        .padding(.vertical, 10)

                    Button {
                        showEmojiPopover = true
                    } label: {
                        Image(systemName: "face.smiling")
                            .font(.system(size: 19, weight: .medium))
                            .foregroundStyle(.secondary)
                            .frame(width: 34, height: 34)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 8)

                if useLiquidGlass {
                    inputCapsule
                        .fluxLiquidGlassRounded(cornerRadius: 24, tint: palette.primary, isDark: isDark, interactive: false, elevation: 10)
                } else if isNew {
                    inputCapsule
                        .background(composerFill, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                } else {
                    inputCapsule
                        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 24, style: .continuous)
                                .stroke(Color.primary.opacity(0.12), lineWidth: 0.8)
                        )
                }
            }

            if !activeHoldVoice && !draftText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Button {
                    sendCurrentDraft()
                } label: {
                    if isNew {
                        ZStack {
                            FluxScallopCookieShape()
                                .fill(palette.primary)
                                .frame(width: 48, height: 48)
                            Image(systemName: editingMessage != nil ? "checkmark" : "paperplane.fill")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundStyle(FluxDesignHelper.onPrimary(dark: isDark))
                        }
                    } else {
                        Image(systemName: editingMessage != nil ? "checkmark.circle.fill" : "arrow.up.circle.fill")
                            .font(.system(size: 36))
                            .foregroundStyle(palette.primary)
                    }
                }
                .buttonStyle(.plain)
                .contextMenu {
                    if editingMessage == nil {
                        Button {
                            sendCurrentDraft(silent: true)
                        } label: {
                            Label("Отправить без звука", systemImage: "bell.slash")
                        }
                        Divider()
                        Button {
                            let ms = Int64(Date().timeIntervalSince1970 * 1000) + 15 * 60 * 1000
                            sendCurrentDraft(scheduledTimeMs: ms)
                        } label: {
                            Label("Отложить на 15 мин", systemImage: "clock")
                        }
                        Button {
                            let ms = Int64(Date().timeIntervalSince1970 * 1000) + 60 * 60 * 1000
                            sendCurrentDraft(scheduledTimeMs: ms)
                        } label: {
                            Label("Отложить на 1 час", systemImage: "clock.badge")
                        }
                        Button {
                            let ms = Int64(Date().timeIntervalSince1970 * 1000) + 3 * 60 * 60 * 1000
                            sendCurrentDraft(scheduledTimeMs: ms)
                        } label: {
                            Label("Отложить на 3 часа", systemImage: "clock.arrow.circlepath")
                        }
                        Button {
                            let ms = Int64(Date().timeIntervalSince1970 * 1000) + 24 * 60 * 60 * 1000
                            sendCurrentDraft(scheduledTimeMs: ms)
                        } label: {
                            Label("Завтра в это время", systemImage: "calendar.badge.clock")
                        }
                    }
                }
                .transition(.scale.combined(with: .opacity))
            } else {
                morphingMicVideoButton
                    .transition(.scale.combined(with: .opacity))
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .animation(FluxMotion.spring(speed: animSpeed), value: draftText.isEmpty)
    }

    private var morphingMicVideoButton: some View {
        let iconName = (mediaMode == .voice) ? "mic.fill" : "record.circle"
        let isNew = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let isDark = colorScheme == .dark
        let useLiquidGlass = liquidGlassEnabled && !ultraOptimization
        return ZStack {
            if useLiquidGlass {
                Image(systemName: iconName)
                    .font(.system(size: 19, weight: .semibold))
                    .foregroundStyle(isHoldingRecord ? Color.red : palette.primary)
                    .scaleEffect(isHoldingRecord ? 1.20 : 1.0)
                    .frame(width: 48, height: 48)
                    .fluxLiquidGlassCircle(tint: isHoldingRecord ? .red : palette.primary, isDark: isDark, interactive: true, elevation: 10)
                    .animation(FluxMotion.spring(speed: animSpeed), value: mediaMode)
                    .animation(FluxMotion.spring(speed: animSpeed), value: isHoldingRecord)
            } else if isNew {
                RoundedRectangle(cornerRadius: isHoldingRecord ? 24 : 16, style: .continuous)
                    .fill(isHoldingRecord ? Color.red : palette.primary)
                    .frame(width: 48, height: 48)
                Image(systemName: iconName)
                    .font(.system(size: 19, weight: .semibold))
                    .foregroundStyle(isHoldingRecord ? Color.white : FluxDesignHelper.onPrimary(dark: isDark))
                    .scaleEffect(isHoldingRecord ? 1.18 : 1.0)
                    .animation(FluxMotion.spring(speed: animSpeed), value: mediaMode)
                    .animation(FluxMotion.spring(speed: animSpeed), value: isHoldingRecord)
            } else {
                Circle()
                    .fill(.ultraThinMaterial)
                    .frame(width: 44, height: 44)
                    .overlay(Circle().stroke(Color.primary.opacity(0.12), lineWidth: 0.8))
                Image(systemName: (mediaMode == .voice) ? "mic" : "record.circle")
                    .font(.system(size: 19, weight: .medium))
                    .foregroundStyle(isHoldingRecord ? palette.primary : .primary)
                    .scaleEffect(isHoldingRecord ? 1.24 : 1.0)
                    .animation(FluxMotion.spring(speed: animSpeed), value: mediaMode)
                    .animation(FluxMotion.spring(speed: animSpeed), value: isHoldingRecord)
            }
        }
        .onTapGesture {
            let generator = UIImpactFeedbackGenerator(style: .light)
            generator.impactOccurred()
            withAnimation(FluxMotion.spring(speed: animSpeed)) {
                mediaMode = (mediaMode == .voice) ? .videoNote : .voice
            }
        }
        .onLongPressGesture(minimumDuration: 0.20, maximumDistance: 80, pressing: { pressing in
            if pressing && !isHoldingRecord {
                if mediaMode == .videoNote {
                    showVideoNoteSheet = true
                } else {
                    isHoldingRecord = true
                    audioRecorder.startRecording {
                        isHoldingRecord = false
                        maxClient.showInAppBanner(
                            "Разрешите доступ к микрофону в Настройках iPhone, чтобы записывать голосовые сообщения.",
                            tone: .warning,
                            title: "Доступ к микрофону"
                        )
                    }
                }
            } else if !pressing && isHoldingRecord && !isLockedRecording {
                isHoldingRecord = false
                if let rec = audioRecorder.stopAndCollect() {
                    maxClient.sendVoiceNote(chatId: chat.id, data: rec.data, durationSec: rec.durationSec, localPath: rec.localPath)
                }
            }
        }, perform: {})
        .simultaneousGesture(
            DragGesture(minimumDistance: 12)
                .onChanged { value in
                    guard isHoldingRecord else { return }
                    dragOffset = value.translation
                    if value.translation.height < -60 {
                        isLockedRecording = true
                        isHoldingRecord = false
                    } else if value.translation.width < -90 {
                        isHoldingRecord = false
                        isLockedRecording = false
                        audioRecorder.cancelRecording()
                    }
                }
                .onEnded { _ in dragOffset = .zero }
        )
    }
}

private struct MessageBubble: View {
    let msg: FluxMessageItem
    let isBotChat: Bool
    var isChannelChat: Bool = false
    var channelCommentsEnabled: Bool = false
    var isHighlighted: Bool = false
    var uploadProgress: Float? = nil
    let strings: FluxStrings
    let palette: FluxPalette
    let cornerRadius: Double
    let onReaction: (String) -> Void
    let onBotButtonTap: (FluxInlineButtonItem) -> Void
    let onOpenPhotos: ([String], Int) -> Void
    var onOpenVideo: (() -> Void)? = nil
    var onOpenStickerPack: ((Int64) -> Void)? = nil
    var onOpenComments: (() -> Void)? = nil
    let onVotePoll: (Int) -> Void
    var onShowPollVoters: ((FluxPollOptionItem) -> Void)? = nil
    var onJumpToMessage: ((Int64) -> Void)? = nil
    var onOpenSenderProfile: ((Int64) -> Void)? = nil
    var onOpenLocation: ((FluxViewingLocationItem) -> Void)? = nil
    var onSaveFile: (() -> Void)? = nil
    var onOwnBubbleRightSwipeChanged: ((Bool) -> Void)? = nil
    var onRetryFailed: (() -> Void)? = nil
    var onCancelFailed: (() -> Void)? = nil

    @ObservedObject private var downloadManager = FluxMediaDownloadManager.shared
    @State private var revealedSpoilers = false

    var body: some View {
        HStack(alignment: .bottom, spacing: 6) {
            if msg.isOutgoing {
                Spacer(minLength: msg.isFailed ? 14 : 48)
                if msg.isFailed {
                    Button {
                        let gen = UIImpactFeedbackGenerator(style: .light)
                        gen.impactOccurred()
                        onRetryFailed?()
                    } label: {
                        ZStack {
                            Circle()
                                .fill(Color.red)
                                .frame(width: 30, height: 30)
                                .shadow(color: Color.red.opacity(0.28), radius: 3, x: 0, y: 1)
                            Image(systemName: "exclamationmark")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(.white)
                        }
                        .frame(width: 44, height: 44)
                        .contentShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Ошибка отправки — нажмите для повтора или удерживайте для отмены")
                    .contextMenu {
                        Button {
                            onRetryFailed?()
                        } label: {
                            Label("Повторить отправку", systemImage: "arrow.clockwise")
                        }
                        Button(role: .destructive) {
                            onCancelFailed?()
                        } label: {
                            Label("Отменить отправку", systemImage: "xmark.circle")
                        }
                    }
                }
            } else {
                Button {
                    onOpenSenderProfile?(msg.senderId)
                } label: {
                    FluxAvatarView(
                        urlString: msg.senderAvatarUrl,
                        initials: String((msg.senderName.isEmpty ? "?" : msg.senderName).prefix(1)),
                        size: 32,
                        palette: palette
                    )
                }
                .buttonStyle(.plain)
            }
            VStack(alignment: msg.isOutgoing ? .trailing : .leading, spacing: 6) {
                if msg.isOutgoing {
                    bubbleCard
                        .highPriorityGesture(
                            DragGesture(minimumDistance: 10, coordinateSpace: .local)
                                .onChanged { value in
                                    if value.translation.width > 6 && value.translation.width > abs(value.translation.height) {
                                        onOwnBubbleRightSwipeChanged?(true)
                                    }
                                }
                                .onEnded { _ in
                                    onOwnBubbleRightSwipeChanged?(false)
                                }
                        )
                } else {
                    bubbleCard
                }
                if !msg.inlineButtons.isEmpty {
                    botButtonsSection
                }
            }
            if !msg.isOutgoing { Spacer(minLength: 40) }
        }
    }

    private var isFramelessMedia: Bool {
        (msg.isSticker || msg.isVideoNote) &&
            msg.text.isEmpty &&
            msg.replySnippet == nil &&
            !msg.isDeletedByPeer &&
            msg.inlineButtons.isEmpty
    }

    private var bubbleCard: some View {
        VStack(alignment: .leading, spacing: 5) {
            if msg.isDeletedByPeer && !isNewDesign {
                deletedBadge
            }
            if !isFramelessMedia && !msg.isOutgoing && !msg.senderName.isEmpty {
                Button {
                    onOpenSenderProfile?(msg.senderId)
                } label: {
                    HStack(spacing: 4) {
                        Text(msg.senderName)
                            .font(.caption.bold())
                            .foregroundStyle(palette.primary)
                        FluxBadgeView(
                            userId: msg.senderId != 0 ? msg.senderId : nil,
                            displayName: msg.senderName,
                            size: 15,
                            palette: palette
                        )
                    }
                }
                .buttonStyle(.plain)
            }
            if let forwarded = msg.forwardedFrom, !forwarded.isEmpty {
                let fwdUid = msg.forwardedFromUserId ?? 0
                Button {
                    if fwdUid != 0 {
                        onOpenSenderProfile?(fwdUid)
                    }
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "arrowshape.turn.up.right.fill")
                            .font(.caption2)
                        Text("\(strings.forwardedFrom) \(forwarded)")
                            .font(.caption2.weight(.semibold))
                            .underline(fwdUid != 0)
                            .lineLimit(1)
                    }
                    .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.92) : palette.primary)
                }
                .buttonStyle(.plain)
                .disabled(fwdUid == 0)
            }
            if let reply = msg.replySnippet {
                Button {
                    if let targetId = msg.replyToMessageId, targetId != 0 {
                        onJumpToMessage?(targetId)
                    }
                } label: {
                    HStack(spacing: 6) {
                        Capsule()
                            .fill(msg.isOutgoing ? Color.white.opacity(0.85) : palette.primary)
                            .frame(width: 3, height: 24)
                        Text(reply)
                            .font(.caption)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 5)
                    .background(Color.primary.opacity(0.09), in: RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)
            }
            mediaBody
            if (msg.isSending || uploadProgress != nil) &&
                (msg.mediaLabel != nil || msg.photoUrl != nil || msg.photoLocalPath != nil || msg.isVideo || msg.isVideoNote || msg.isAudio) {
                let clamped = Double(min(1.0, max(0.0, uploadProgress ?? 0)))
                let pct = Int(round(clamped * 100.0))
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        ProgressView()
                            .scaleEffect(0.72)
                            .tint(msg.isOutgoing ? .white : palette.primary)
                        Text(uploadProgress != nil ? "Отправка \(pct)%" : "Отправка…")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.92) : palette.primary)
                    }
                    if uploadProgress != nil {
                        ProgressView(value: clamped, total: 1.0)
                            .tint(msg.isOutgoing ? .white : palette.primary)
                    }
                }
                .padding(.top, 2)
            }
            if !msg.text.isEmpty {
                messageTextOrGif
            }
            if !msg.reactions.isEmpty {
                reactionsRow
            }
            if isFramelessMedia {
                HStack(spacing: 4) {
                    if isNewDesign && msg.isDeletedByPeer {
                        Image(systemName: "trash")
                            .font(.system(size: 10))
                    }
                    if isChannelChat && msg.views > 0 {
                        Image(systemName: "eye.fill")
                            .font(.system(size: 9))
                        Text(formatIosChannelViews(msg.views))
                            .font(.caption2)
                        Text("·")
                            .font(.caption2)
                    }
                    Text(formatUnixTime(msg.date))
                        .font(.caption2)
                    if msg.isOutgoing {
                        Image(systemName: outgoingStatusIcon)
                            .font(.caption2)
                    }
                }
                .foregroundStyle(Color.white.opacity(0.92))
                .padding(.horizontal, 7)
                .padding(.vertical, 2)
                .background(Color.black.opacity(0.50), in: Capsule())
                .frame(maxWidth: .infinity, alignment: .trailing)
            } else {
                footerRow
                if isChannelChat && (channelCommentsEnabled || msg.replyCount > 0 || msg.commentChatId != nil || msg.commentThreadId != nil) {
                    Divider()
                        .background(msg.isOutgoing ? Color.white.opacity(0.22) : Color.primary.opacity(0.12))
                        .padding(.top, 4)
                    Button {
                        onOpenComments?()
                    } label: {
                        HStack(spacing: 7) {
                            Image(systemName: "bubble.left.and.bubble.right.fill")
                                .font(.caption)
                            Text(msg.replyCount > 0 ? "Комментарии · \(msg.replyCount)" : "Написать комментарий")
                                .font(.caption.weight(.semibold))
                                .lineLimit(1)
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption2.weight(.semibold))
                                .opacity(0.78)
                        }
                        .foregroundStyle(msg.isOutgoing ? Color.white : palette.primary)
                        .padding(.top, 6)
                        .padding(.bottom, 2)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(.horizontal, isFramelessMedia ? 2 : 14)
        .padding(.vertical, isFramelessMedia ? 2 : 10)
        .background(
            isFramelessMedia ? AnyShapeStyle(Color.clear) : bubbleBackground,
            in: RoundedRectangle(cornerRadius: effectiveBubbleRadius, style: .continuous)
        )
        .overlay(
            RoundedRectangle(cornerRadius: effectiveBubbleRadius, style: .continuous)
                .strokeBorder(bubbleBorderColor, lineWidth: bubbleBorderWidth)
        )
        .shadow(
            color: bubbleShadowColor,
            radius: bubbleShadowRadius,
            x: 0,
            y: bubbleShadowY
        )
        .foregroundStyle(msg.isOutgoing ? Color.white : Color.primary)
        .opacity(msg.isDeletedByPeer ? (isNewDesign ? 0.72 : 0.85) : 1.0)
    }

    private var deletedBadge: some View {
        HStack(spacing: 4) {
            Image(systemName: "trash.slash.fill")
                .font(.caption2)
            Text("Удалено")
                .font(.caption2.bold())
        }
        .foregroundStyle(msg.isOutgoing ? Color.white : Color.red)
        .padding(.horizontal, 7)
        .padding(.vertical, 2)
        .background(
            (msg.isOutgoing ? Color.red.opacity(0.45) : Color.red.opacity(0.14)),
            in: Capsule()
        )
    }

    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false

    private var isNewDesign: Bool {
        FluxDesignHelper.isNewDesign(chatDesignStyle)
    }

    private struct JumboAnimojiRun: Identifiable {
        let id: String
        let emoji: String
        let lottieUrl: String?
        let entityId: Int64
    }

    private var jumboAnimojiRuns: [JumboAnimojiRun]? {
        guard !msg.isSticker, !msg.isVideo, !msg.isVideoNote, !msg.isAudio,
              msg.photoUrl == nil, msg.photoLocalPath == nil,
              msg.mediaItems.isEmpty, msg.replySnippet == nil,
              !msg.isDeletedByPeer else {
            return nil
        }
        let animojiEntities = msg.entities
            .filter { $0.kind == .animoji && $0.length > 0 }
            .sorted { $0.offset < $1.offset }
        if !animojiEntities.isEmpty && animojiEntities.count <= 4 {
            let utf16 = msg.text.utf16
            var covered = Set<Int>()
            var runs: [JumboAnimojiRun] = []
            for (idx, ent) in animojiEntities.enumerated() {
                let start = max(0, min(ent.offset, utf16.count))
                let end = max(start, min(ent.offset + ent.length, utf16.count))
                guard end > start,
                      let sIdx = utf16.index(utf16.startIndex, offsetBy: start, limitedBy: utf16.endIndex),
                      let eIdx = utf16.index(utf16.startIndex, offsetBy: end, limitedBy: utf16.endIndex) else { continue }
                for p in start..<end { covered.insert(p) }
                let glyph = String(utf16[sIdx..<eIdx]) ?? "✨"
                runs.append(JumboAnimojiRun(
                    id: "\(idx)_\(ent.entityId)_\(start)",
                    emoji: glyph,
                    lottieUrl: ent.url.isEmpty ? nil : ent.url,
                    entityId: ent.entityId
                ))
            }
            var onlyWhitespaceOutside = true
            for (pos, codeUnit) in utf16.enumerated() where !covered.contains(pos) {
                if let scalar = UnicodeScalar(codeUnit), !CharacterSet.whitespacesAndNewlines.contains(scalar) {
                    onlyWhitespaceOutside = false
                    break
                }
            }
            if onlyWhitespaceOutside && !runs.isEmpty {
                return runs
            }
        }
        guard msg.entities.isEmpty, let emojis = FluxDesignHelper.extractJumboEmojis(msg.text) else {
            return nil
        }
        return emojis.enumerated().map { idx, em in
            JumboAnimojiRun(id: "e_\(idx)_\(em)", emoji: em, lottieUrl: nil, entityId: 0)
        }
    }

    private var jumboEmojis: [String]? {
        jumboAnimojiRuns?.map(\.emoji)
    }

    private var effectiveBubbleRadius: Double {
        isNewDesign ? max(18, min(24, cornerRadius)) : cornerRadius
    }

    private var bubbleBorderColor: Color {
        if !isFramelessMedia && msg.isFailed {
            return Color.red.opacity(0.65)
        }
        if !isFramelessMedia && msg.isDeletedByPeer && !isNewDesign {
            return Color.red.opacity(0.50)
        }
        return Color.clear
    }

    private var bubbleBorderWidth: CGFloat {
        if !isFramelessMedia && (msg.isFailed || (msg.isDeletedByPeer && !isNewDesign)) { return 1.2 }
        return 0
    }

    private var bubbleShadowColor: Color {
        if isFramelessMedia || ultraOptimization || isNewDesign || jumboEmojis != nil { return Color.clear }
        return Color.black.opacity(msg.isOutgoing ? 0.14 : 0.06)
    }

    private var bubbleShadowRadius: CGFloat {
        (isFramelessMedia || ultraOptimization || isNewDesign || jumboEmojis != nil) ? 0 : 7
    }

    private var bubbleShadowY: CGFloat {
        (isFramelessMedia || ultraOptimization || isNewDesign || jumboEmojis != nil) ? 0 : 3
    }

    private var bubbleBackground: AnyShapeStyle {
        if jumboEmojis != nil {
            return AnyShapeStyle(Color.clear)
        }
        if msg.isOutgoing {
            if ultraOptimization || isNewDesign {
                return AnyShapeStyle(palette.primary)
            }
            return AnyShapeStyle(
                LinearGradient(
                    colors: [palette.outgoingBubble, palette.secondary],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            )
        } else {
            return AnyShapeStyle(palette.incomingBubble)
        }
    }

    @ViewBuilder
    private var mediaBody: some View {
        if FluxGifProtocol.shared.extractGifUrl(text: msg.text) != nil {
            EmptyView()
        } else if msg.isSticker {
            FluxLottieTgsStickerView(
                lottieUrl: msg.stickerLottieUrl,
                fallbackImageUrl: msg.stickerUrl,
                emoji: msg.mediaLabel ?? "🙂",
                size: 148
            )
            .contentShape(Rectangle())
            .onTapGesture {
                if msg.stickerSetId != 0 {
                    onOpenStickerPack?(msg.stickerSetId)
                }
            }
        } else if msg.isVideoNote {
            FluxVideoNoteBubble(msg: msg, palette: palette)
        } else if msg.isVideo && msg.mediaItems.count <= 1 {
            let dlState = downloadManager.state(for: msg.id)
            let isVideoCached = (msg.videoLocalPath != nil && !(msg.videoLocalPath?.isEmpty ?? true) && FileManager.default.fileExists(atPath: msg.videoLocalPath!)) || (dlState?.localPath != nil)
            Button {
                if dlState?.isDownloading == true {
                    downloadManager.cancel(messageId: msg.id)
                } else {
                    onOpenVideo?()
                }
            } label: {
                ZStack {
                    if let thumb = msg.videoThumbUrl, !thumb.isEmpty {
                        FluxRemoteImageView(urlString: thumb, contentMode: .fill, placeholderColor: Color.black.opacity(0.75))
                            .frame(width: 236, height: 176)
                            .clipped()
                    } else {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(
                                LinearGradient(
                                    colors: [Color(red: 0.11, green: 0.14, blue: 0.22), Color(red: 0.18, green: 0.21, blue: 0.30)],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                )
                            )
                            .frame(width: 236, height: 176)
                    }

                    FluxTelegramDownloadBadge(
                        progress: dlState,
                        isBusy: false,
                        isReady: isVideoCached || (dlState == nil),
                        isPlaying: false,
                        size: 54,
                        backgroundColor: Color.black.opacity(0.58),
                        foregroundColor: .white,
                        showStatusPill: true,
                        onCancel: {
                            downloadManager.cancel(messageId: msg.id)
                        }
                    )

                    VStack {
                        HStack {
                            Label(
                                msg.videoDurationSec > 0
                                    ? SharedFormatting.shared.formatDuration(seconds: Int32(msg.videoDurationSec))
                                    : "Видео",
                                systemImage: "video.fill"
                            )
                            .font(.caption2.bold())
                            .monospacedDigit()
                            .foregroundStyle(.white)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(Color.black.opacity(0.62), in: Capsule())
                            Spacer()
                        }
                        Spacer()
                    }
                    .padding(8)
                }
                .frame(width: 236, height: 176)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .contentShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            }
            .buttonStyle(.plain)
        } else if msg.isAudio {
            FluxVoiceMessageBubble(msg: msg, palette: palette)
        } else if let pollQ = msg.pollQuestion, !msg.pollOptions.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 6) {
                    Image(systemName: "chart.bar.fill")
                        .font(.caption)
                    Text(pollQ)
                        .font(.subheadline.bold())
                }
                let totalVotes = msg.pollOptions.reduce(0) { $0 + $1.votes }
                ForEach(msg.pollOptions) { opt in
                    let pct = opt.percent > 0 ? opt.percent : (totalVotes > 0 ? Int(round(Double(opt.votes) * 100.0 / Double(totalVotes))) : 0)
                    Button {
                        onVotePoll(opt.id)
                    } label: {
                        VStack(alignment: .leading, spacing: 4) {
                            HStack {
                                Image(systemName: opt.isChosen ? "checkmark.circle.fill" : "circle")
                                    .font(.caption)
                                Text(opt.text)
                                    .font(.subheadline)
                                Spacer()
                                Text("\(pct)%")
                                    .font(.caption2.bold())
                            }
                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    Capsule()
                                        .fill(msg.isOutgoing ? Color.white.opacity(0.18) : palette.primary.opacity(0.14))
                                    Capsule()
                                        .fill(msg.isOutgoing ? Color.white.opacity(0.85) : palette.primary)
                                        .frame(width: max(0, geo.size.width * CGFloat(min(100, max(0, pct))) / 100.0))
                                }
                            }
                            .frame(height: 4)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(
                            (msg.isOutgoing ? Color.white.opacity(opt.isChosen ? 0.28 : 0.14) : palette.primary.opacity(opt.isChosen ? 0.22 : 0.10)),
                            in: RoundedRectangle(cornerRadius: 10)
                        )
                    }
                    .buttonStyle(.plain)
                    if !msg.pollIsAnonymous && msg.pollId > 0 && opt.votes > 0, let onShowPollVoters {
                        Button {
                            onShowPollVoters(opt)
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "person.2.fill")
                                    .font(.caption2)
                                Text("Кто голосовал (\(opt.votes))")
                                    .font(.caption2.weight(.semibold))
                            }
                            .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.88) : palette.primary)
                            .padding(.leading, 4)
                        }
                        .buttonStyle(.plain)
                    }
                }
                Text("\(totalVotes) \(strings.votesLabel)")
                    .font(.caption2)
                    .opacity(0.75)
            }
            .frame(minWidth: 210)
        } else if msg.mediaItems.count > 1 {
            let allUrls = msg.mediaItems.map { $0.url }.filter { !$0.isEmpty }
            LazyVGrid(
                columns: [GridItem(.flexible(), spacing: 3), GridItem(.flexible(), spacing: 3)],
                spacing: 3
            ) {
                ForEach(Array(msg.mediaItems.enumerated()), id: \.element.id) { idx, item in
                    ZStack {
                        FluxRemoteImageView(urlString: item.url, contentMode: .fill)
                            .frame(width: 112, height: 112)
                            .clipped()
                        if item.isVideo {
                            Image(systemName: "play.circle.fill")
                                .font(.title2)
                                .foregroundStyle(.white.opacity(0.92))
                        }
                    }
                    .frame(width: 112, height: 112)
                    .clipped()
                    .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                    .contentShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                    .onTapGesture {
                        if !allUrls.isEmpty {
                            onOpenPhotos(allUrls, idx)
                        }
                    }
                }
            }
            .frame(maxWidth: 230)
            .clipped()
        } else if (msg.photoUrl != nil && !(msg.photoUrl?.isEmpty ?? true)) || (msg.photoLocalPath != nil && !(msg.photoLocalPath?.isEmpty ?? true)) {
            let targetSrc = msg.photoUrl ?? msg.photoLocalPath ?? ""
            FluxRemoteImageView(
                urlString: msg.photoUrl,
                localPath: msg.photoLocalPath,
                contentMode: .fill
            )
            .frame(width: 230, height: 220)
            .clipped()
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .contentShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .onTapGesture {
                if !targetSrc.isEmpty {
                    onOpenPhotos([targetSrc], 0)
                }
            }
        } else if let lat = msg.locationLat, let lon = msg.locationLon {
            FluxLocationMessageCard(
                lat: lat,
                lon: lon,
                isOutgoing: msg.isOutgoing,
                palette: palette,
                isLive: msg.locationIsLive,
                liveExpiresAtSec: msg.locationLiveExpiresAtSec,
                address: msg.locationAddress,
                onOpenMap: {
                    onOpenLocation?(
                        FluxViewingLocationItem(
                            latitude: lat,
                            longitude: lon,
                            isLive: msg.locationIsLive,
                            address: msg.locationAddress
                        )
                    )
                }
            )
        } else if let cName = msg.contactName, !cName.isEmpty {
            FluxContactMessageCard(
                name: cName,
                phone: msg.contactPhone ?? "",
                userId: msg.contactUserId,
                isOutgoing: msg.isOutgoing,
                palette: palette
            )
        } else if msg.isDocument {
            let docDl = downloadManager.state(for: msg.id)
            let isDocDownloading = docDl?.isDownloading == true
            let isDocReady = (msg.fileLocalPath != nil && !(msg.fileLocalPath?.isEmpty ?? true)) || (docDl?.localPath != nil)
            Button {
                if isDocDownloading {
                    downloadManager.cancel(messageId: msg.id)
                } else {
                    onSaveFile?()
                }
            } label: {
                HStack(spacing: 10) {
                    if isDocDownloading {
                        FluxTelegramDownloadBadge(
                            progress: docDl,
                            isBusy: false,
                            isReady: false,
                            isPlaying: false,
                            size: 40,
                            backgroundColor: msg.isOutgoing ? Color.white.opacity(0.24) : palette.primary.opacity(0.16),
                            foregroundColor: msg.isOutgoing ? .white : palette.primary,
                            showStatusPill: false,
                            onCancel: {
                                downloadManager.cancel(messageId: msg.id)
                            }
                        )
                    } else {
                        ZStack {
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(msg.isOutgoing ? Color.white.opacity(0.22) : palette.primary.opacity(0.14))
                                .frame(width: 40, height: 40)
                            Image(systemName: isDocReady ? "doc.fill" : "arrow.down.doc.fill")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundStyle(msg.isOutgoing ? .white : palette.primary)
                        }
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(msg.fileName.isEmpty ? "Файл" : msg.fileName)
                            .font(.subheadline.weight(.semibold))
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                        if let statusText = docDl?.statusText {
                            Text(statusText)
                                .font(.caption2.weight(.semibold).monospacedDigit())
                                .opacity(0.92)
                                .lineLimit(1)
                        } else {
                            HStack(spacing: 6) {
                                if msg.fileSizeBytes > 0 {
                                    Text(ByteCountFormatter.string(fromByteCount: msg.fileSizeBytes, countStyle: .file))
                                        .font(.caption2)
                                        .opacity(0.8)
                                }
                                Text(isDocReady ? "Открыть" : "Скачать")
                                    .font(.caption2.bold())
                                    .opacity(0.9)
                            }
                        }
                    }
                    Spacer(minLength: 4)
                    if !isDocDownloading {
                        Image(systemName: isDocReady ? "square.and.arrow.up.circle.fill" : "arrow.down.circle.fill")
                            .font(.title3)
                            .foregroundStyle(msg.isOutgoing ? .white.opacity(0.92) : palette.primary)
                    }
                }
                .padding(.vertical, 4)
                .frame(minWidth: 190)
            }
            .buttonStyle(.plain)
        } else if let mediaLabel = msg.mediaLabel, msg.text.isEmpty {
            Text(mediaLabel)
                .font(.subheadline)
                .italic()
        }
    }

    @AppStorage("flux_font_scale") private var fontScale: Double = 1.0

    @ViewBuilder
    private var messageTextOrGif: some View {
        let scaledSize = max(13, min(24, 16.0 * fontScale))
        if let gifUrl = FluxGifProtocol.shared.extractGifUrl(text: msg.text) {
            FluxGifBubbleView(urlString: gifUrl)
        } else if let runs = jumboAnimojiRuns {
            let glyphSize: CGFloat = {
                switch runs.count {
                case 1: return 96
                case 2: return 76
                case 3: return 64
                default: return 56
                }
            }()
            HStack(spacing: 2) {
                ForEach(runs) { run in
                    FluxAnimatedEmojiView(
                        emoji: run.emoji,
                        size: glyphSize,
                        explicitLottieUrl: run.lottieUrl,
                        entityId: run.entityId
                    )
                }
            }
            .padding(.vertical, 2)
        } else {
            let hasSpoiler = msg.entities.contains { $0.kind == .spoiler } || msg.text.contains("||")
            Text(
                fluxFormatAttributedText(
                    text: msg.text,
                    entities: msg.entities,
                    isOutgoing: msg.isOutgoing,
                    fontSize: scaledSize,
                    revealedSpoilers: revealedSpoilers
                )
            )
            .onTapGesture {
                if hasSpoiler {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        revealedSpoilers.toggle()
                    }
                }
            }
        }
    }

    private var reactionsRow: some View {
        HStack(spacing: 6) {
            ForEach(msg.reactions, id: \.self) { r in
                Button {
                    onReaction(r.emoji)
                } label: {
                    HStack(spacing: 4) {
                        FluxAnimatedEmojiView(emoji: r.emoji, size: 17)
                        Text("\(r.count)")
                            .font(.caption2.bold())
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(r.isChosen ? Color.white.opacity(0.28) : Color.primary.opacity(0.08), in: Capsule())
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var footerRow: some View {
        HStack(spacing: 4) {
            if isNewDesign && msg.isDeletedByPeer {
                Image(systemName: "trash")
                    .font(.system(size: 10))
            }
            if isChannelChat && msg.views > 0 {
                Image(systemName: "eye.fill")
                    .font(.system(size: 10))
                Text(formatIosChannelViews(msg.views))
                    .font(.caption2)
                Spacer().frame(width: 2)
            }
            if msg.isPinned {
                Image(systemName: "pin.fill").font(.caption2)
            }
            if msg.isEdited {
                Text(strings.editedLabel).font(.caption2)
            }
            Text(formatUnixTime(msg.date))
                .font(.caption2)
            if msg.isOutgoing {
                Image(systemName: outgoingStatusIcon)
                    .font(.caption2)
                    .foregroundStyle(msg.isFailed ? Color.red : Color.white.opacity(0.85))
            }
        }
        .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.80) : Color.secondary)
        .frame(maxWidth: .infinity, alignment: .trailing)
    }

    private var outgoingStatusIcon: String {
        if msg.isFailed { return "exclamationmark.circle" }
        if msg.isSending { return "clock" }
        return msg.isRead ? "checkmark.circle.fill" : "checkmark"
    }

    private var botButtonsSection: some View {
        VStack(spacing: 4) {
            ForEach(Array(msg.inlineButtons.enumerated()), id: \.offset) { rowIdx, row in
                botButtonsRow(row, isLastRow: rowIdx == msg.inlineButtons.count - 1)
            }
        }
        .frame(maxWidth: 296)
    }

    private func botButtonsRow(_ row: [FluxInlineButtonItem], isLastRow: Bool) -> some View {
        HStack(spacing: 4) {
            ForEach(Array(row.enumerated()), id: \.element.id) { colIdx, btn in
                botButtonView(
                    btn,
                    isBottomLeading: isLastRow && colIdx == 0,
                    isBottomTrailing: isLastRow && colIdx == row.count - 1
                )
            }
        }
    }

    private func botButtonView(
        _ btn: FluxInlineButtonItem,
        isBottomLeading: Bool,
        isBottomTrailing: Bool
    ) -> some View {
        let kind = btn.kind.uppercased()
        let cornerRadius: CGFloat = (isBottomLeading || isBottomTrailing) ? 14 : 10
        return Button {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            onBotButtonTap(btn)
        } label: {
            ZStack(alignment: .topTrailing) {
                HStack(spacing: 5) {
                    if kind == "WEB_APP" || kind == "OPEN_APP" {
                        Image(systemName: "app.badge.fill")
                            .font(.caption2)
                            .foregroundStyle(palette.primary)
                    }
                    Text(btn.text)
                        .font(.subheadline.weight(.semibold))
                        .multilineTextAlignment(.center)
                        .lineLimit(2)
                }
                .frame(maxWidth: .infinity, minHeight: 42)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)

                if kind == "URL" || kind == "LINK" {
                    Image(systemName: "arrow.up.right")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundStyle(Color.secondary.opacity(0.8))
                        .padding(.top, 6)
                        .padding(.trailing, 7)
                } else if kind == "WEB_APP" || kind == "OPEN_APP" {
                    Circle()
                        .fill(palette.primary.opacity(0.85))
                        .frame(width: 6, height: 6)
                        .padding(.top, 6)
                        .padding(.trailing, 7)
                }
            }
            .background(Color(.secondarySystemBackground).opacity(0.92), in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(Color.secondary.opacity(0.22), lineWidth: 0.75)
            )
            .foregroundStyle(Color.primary)
        }
        .buttonStyle(.plain)
    }
}

private func sanitizeIosMiniAppUrl(_ raw: String) -> URL? {
    let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
    guard !trimmed.isEmpty, let parsed = URL(string: trimmed), let scheme = parsed.scheme?.lowercased() else {
        return nil
    }
    if scheme == "https", parsed.host != nil {
        return parsed
    }
    if scheme == "http", parsed.host != nil {
        let upgraded = "https://" + String(trimmed.dropFirst(7))
        return URL(string: upgraded)
    }
    return nil
}

private func isIosFluxInAppMaxLink(_ raw: String) -> Bool {
    let lower = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    if lower.contains("webappdata=") { return false }
    return lower.hasPrefix("https://max.ru/") ||
        lower.hasPrefix("http://max.ru/") ||
        lower.hasPrefix("https://www.max.ru/") ||
        lower.hasPrefix("https://web.max.ru/") ||
        lower.hasPrefix("max://") ||
        lower.hasPrefix("flux://")
}

private struct FluxMiniAppWebView: UIViewRepresentable {
    let urlString: String
    let bridgeConfigJson: String
    let reloadToken: Int
    let onOpenInAppLink: (String) -> Void
    let onClose: () -> Void

    final class Coordinator: NSObject, WKNavigationDelegate, WKScriptMessageHandler, UIGestureRecognizerDelegate {
        var lastReloadToken: Int = 0
        let openedAt = Date()
        var hasLoadedMainPage: Bool = false
        var hasUserInteracted: Bool = false
        weak var webView: WKWebView?
        let bridgeConfigDict: [String: Any]
        let onOpenInAppLink: (String) -> Void
        let onClose: () -> Void

        init(bridgeConfigJson: String, onOpenInAppLink: @escaping (String) -> Void, onClose: @escaping () -> Void) {
            if let data = bridgeConfigJson.data(using: .utf8),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                self.bridgeConfigDict = obj
            } else {
                self.bridgeConfigDict = [:]
            }
            self.onOpenInAppLink = onOpenInAppLink
            self.onClose = onClose
        }

        private var sessionDeviceId: String {
            (bridgeConfigDict["device_id"] as? String)
                ?? (bridgeConfigDict["deviceId"] as? String)
                ?? ""
        }

        private var themeParamsDict: [String: Any] {
            (bridgeConfigDict["themeParams"] as? [String: Any]) ?? [:]
        }

        private func storageOriginKey() -> String {
            webView?.url?.host ?? "default"
        }

        private func dispatchEvent(_ eventName: String, payload: [String: Any]) {
            guard let wv = webView else { return }
            let jsonStr: String
            if let data = try? JSONSerialization.data(withJSONObject: payload),
               let str = String(data: data, encoding: .utf8) {
                jsonStr = str
            } else {
                jsonStr = "{}"
            }
            let escapedEv = eventName.replacingOccurrences(of: "'", with: "\\'")
            let js = "(function(){try{var d=\(jsonStr);if(window.WebView&&typeof window.WebView.receiveEvent==='function'){window.WebView.receiveEvent('\(escapedEv)',d);}if(window.WebApp&&typeof window.WebApp.receiveEvent==='function'&&window.WebApp!==window.WebView){window.WebApp.receiveEvent('\(escapedEv)',d);}try{window.dispatchEvent(new CustomEvent('\(escapedEv)',{detail:d}));}catch(_e){}}catch(e){}})();"
            DispatchQueue.main.async {
                wv.evaluateJavaScript(js, completionHandler: nil)
            }
        }

        private func attachRequestId(from source: [String: Any]?, to target: inout [String: Any]) {
            let reqId = (source?["req_id"] as? String)
                ?? (source?["requestId"] as? String)
                ?? (source?["request_id"] as? String)
            if let reqId, !reqId.isEmpty {
                target["req_id"] = reqId
                target["requestId"] = reqId
                target["request_id"] = reqId
            }
        }

        @objc func handleWebViewInteraction() {
            hasUserInteracted = true
        }

        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
            true
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            hasLoadedMainPage = true
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            guard let url = navigationAction.request.url, let scheme = url.scheme?.lowercased() else {
                decisionHandler(.cancel)
                return
            }
            let absStr = url.absoluteString
            let lower = absStr.lowercased()
            let isUserLinkClick = navigationAction.navigationType == .linkActivated
            let isAuthOrMiniAppBootstrap = lower.contains("webappdata=") ||
                lower.contains("startapp=") ||
                lower.contains("/auth") ||
                lower.contains("oauth") ||
                lower.contains("esia") ||
                lower.contains("gosuslugi") ||
                lower.contains("digital-id") ||
                lower.contains("digitalid")
            if isUserLinkClick && isIosFluxInAppMaxLink(absStr) && !isAuthOrMiniAppBootstrap {
                DispatchQueue.main.async {
                    self.onClose()
                    self.onOpenInAppLink(absStr)
                }
                decisionHandler(.cancel)
                return
            }
            if scheme == "https" {
                decisionHandler(.allow)
            } else if scheme == "http" {
                if let upgraded = sanitizeIosMiniAppUrl(absStr) {
                    webView.load(URLRequest(url: upgraded))
                }
                decisionHandler(.cancel)
            } else if scheme == "max" || scheme == "oneme" {
                let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
                let embedded = ["url", "link", "redirect", "redirect_uri", "callback"].compactMap { key in
                    comps?.queryItems?.first(where: { $0.name == key })?.value
                }.compactMap { sanitizeIosMiniAppUrl($0) }.first
                if let embedded {
                    webView.load(URLRequest(url: embedded))
                } else if isUserLinkClick || hasUserInteracted {
                    DispatchQueue.main.async {
                        self.onClose()
                        self.onOpenInAppLink(absStr)
                    }
                }
                decisionHandler(.cancel)
            } else if scheme == "mailto" || scheme == "tel" || scheme == "gosuslugi" || scheme == "esia" {
                UIApplication.shared.open(url)
                decisionHandler(.cancel)
            } else {
                decisionHandler(.cancel)
            }
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard let dict = message.body as? [String: Any],
                  let eventType = dict["type"] as? String else { return }
            let dataStr = (dict["data"] as? String) ?? ""
            let parsed: [String: Any]? = {
                guard !dataStr.isEmpty, let d = dataStr.data(using: .utf8) else { return nil }
                return try? JSONSerialization.jsonObject(with: d) as? [String: Any]
            }()
            let defaults = UserDefaults.standard

            switch eventType {
            case "WebAppReady", "web_app_ready":
                dispatchEvent("theme_changed", payload: ["theme_params": themeParamsDict])
                let h = max(320, Int(webView?.bounds.height ?? 680))
                let w = max(320, Int(webView?.bounds.width ?? 390))
                dispatchEvent("viewport_changed", payload: [
                    "height": h,
                    "width": w,
                    "is_expanded": true,
                    "is_state_stable": true
                ])
            case "WebAppRequestTheme", "web_app_request_theme":
                var out: [String: Any] = ["theme_params": themeParamsDict]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("theme_changed", payload: out)
            case "WebAppRequestViewport", "web_app_request_viewport",
                 "WebAppExpand", "web_app_expand",
                 "WebAppGetViewportSize", "web_app_get_viewport_size", "get_viewport_size":
                let h = max(320, Int(webView?.bounds.height ?? 680))
                let w = max(320, Int(webView?.bounds.width ?? 390))
                var out: [String: Any] = [
                    "height": h,
                    "width": w,
                    "is_expanded": true,
                    "is_state_stable": true
                ]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("viewport_changed", payload: out)
            case "WebAppRequestSafeArea", "web_app_request_safe_area":
                var out: [String: Any] = ["top": 0, "bottom": 0, "left": 0, "right": 0]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("safe_area_changed", payload: out)
            case "WebAppRequestContentSafeArea", "web_app_request_content_safe_area":
                var out: [String: Any] = ["top": 0, "bottom": 0, "left": 0, "right": 0]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("content_safe_area_changed", payload: out)
            case "WebAppSetupClosingBehavior", "web_app_setup_closing_behavior":
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("closing_behavior_changed", payload: out)
            case "WebAppSetupScreenCaptureBehavior", "web_app_setup_screen_capture_behavior":
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("screen_capture_behavior_changed", payload: out)
            case "WebAppDeviceStorageSaveKey", "web_app_device_storage_save_key",
                 "WebAppSecureStorageSaveKey", "web_app_secure_storage_save_key":
                let key = (parsed?["key"] as? String) ?? ""
                let isSec = eventType.lowercased().contains("secure")
                let fullKey = "max_wa_\(isSec ? "sec" : "dev")_\(storageOriginKey())_\(key)"
                if !key.isEmpty {
                    if let val = parsed?["value"] as? String {
                        defaults.set(val, forKey: fullKey)
                    } else if parsed?["value"] == nil || parsed?["value"] is NSNull {
                        defaults.removeObject(forKey: fullKey)
                    } else if let valObj = parsed?["value"] {
                        defaults.set("\(valObj)", forKey: fullKey)
                    }
                }
                var out: [String: Any] = ["status": "ok", "key": key]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent(isSec ? "secure_storage_key_saved" : "device_storage_key_saved", payload: out)
            case "WebAppDeviceStorageGetKey", "web_app_device_storage_get_key",
                 "WebAppSecureStorageGetKey", "web_app_secure_storage_get_key":
                let key = (parsed?["key"] as? String) ?? ""
                let isSec = eventType.lowercased().contains("secure")
                let fullKey = "max_wa_\(isSec ? "sec" : "dev")_\(storageOriginKey())_\(key)"
                let stored: Any = (!key.isEmpty ? defaults.string(forKey: fullKey) : nil) ?? NSNull()
                var out: [String: Any] = ["key": key, "value": stored]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent(isSec ? "secure_storage_key_received" : "device_storage_key_received", payload: out)
            case "WebAppDeviceStorageClear", "web_app_device_storage_clear",
                 "WebAppSecureStorageClear", "web_app_secure_storage_clear":
                let isSec = eventType.lowercased().contains("secure")
                let prefix = "max_wa_\(isSec ? "sec" : "dev")_\(storageOriginKey())_"
                for k in defaults.dictionaryRepresentation().keys where k.hasPrefix(prefix) {
                    defaults.removeObject(forKey: k)
                }
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent(isSec ? "secure_storage_cleared" : "device_storage_cleared", payload: out)
            case "WebAppGetAppInfo", "web_app_get_app_info":
                let ver = (bridgeConfigDict["version"] as? String) ?? "26.37.1"
                var out: [String: Any] = [
                    "platform": "ios",
                    "version": ver,
                    "app_version": ver,
                    "bundle_id": "ru.oneme.app",
                    "device_id": sessionDeviceId
                ]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("app_info_received", payload: out)
            case "WebAppBiometryInit", "web_app_biometry_init",
                 "WebAppBiometryGetInfo", "web_app_biometry_get_info":
                let bioCtx = LAContext()
                var err: NSError?
                let avail = bioCtx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err)
                let bioType: String = {
                    guard avail else { return "unknown" }
                    switch bioCtx.biometryType {
                    case .faceID: return "face"
                    case .touchID: return "finger"
                    default: return "unknown"
                    }
                }()
                let origin = storageOriginKey()
                let reqFlag = defaults.bool(forKey: "max_bio_req_\(origin)")
                let grantFlag = defaults.object(forKey: "max_bio_grant_\(origin)") as? Bool ?? avail
                let hasTok = !(defaults.string(forKey: "max_bio_tok_\(origin)") ?? "").isEmpty
                var out: [String: Any] = [
                    "isInited": true,
                    "available": avail,
                    "isBiometricAvailable": avail,
                    "biometric_type": bioType,
                    "biometricType": bioType,
                    "type": bioType,
                    "access_requested": reqFlag,
                    "isAccessRequested": reqFlag,
                    "access_granted": avail && grantFlag,
                    "isAccessGranted": avail && grantFlag,
                    "token_saved": hasTok,
                    "isBiometricTokenSaved": hasTok,
                    "device_id": sessionDeviceId,
                    "deviceId": sessionDeviceId
                ]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("biometry_info_received", payload: out)
            case "WebAppBiometryRequestAccess", "web_app_biometry_request_access":
                let bioCtx = LAContext()
                var err: NSError?
                let avail = bioCtx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err)
                let origin = storageOriginKey()
                defaults.set(true, forKey: "max_bio_req_\(origin)")
                defaults.set(avail, forKey: "max_bio_grant_\(origin)")
                let bioType: String = avail ? (bioCtx.biometryType == .faceID ? "face" : "finger") : "unknown"
                var out: [String: Any] = [
                    "isInited": true,
                    "available": avail,
                    "isBiometricAvailable": avail,
                    "biometric_type": bioType,
                    "biometricType": bioType,
                    "type": bioType,
                    "access_requested": true,
                    "isAccessRequested": true,
                    "access_granted": avail,
                    "isAccessGranted": avail,
                    "status": avail ? "authorized" : "failed",
                    "device_id": sessionDeviceId,
                    "deviceId": sessionDeviceId
                ]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("biometry_info_received", payload: out)
            case "WebAppBiometryRequestAuth", "web_app_biometry_request_auth":
                let bioCtx = LAContext()
                var err: NSError?
                let origin = storageOriginKey()
                let savedTok = defaults.string(forKey: "max_bio_tok_\(origin)") ?? ""
                let policy: LAPolicy = bioCtx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err)
                    ? .deviceOwnerAuthenticationWithBiometrics
                    : .deviceOwnerAuthentication
                if bioCtx.canEvaluatePolicy(policy, error: &err) {
                    let reason = (parsed?["reason"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                        ?? "Подтвердите личность для Цифрового ID"
                    bioCtx.evaluatePolicy(policy, localizedReason: reason) { [weak self] success, _ in
                        guard let self else { return }
                        var out: [String: Any] = [
                            "status": success ? "authorized" : "failed",
                            "isAuthorized": success,
                            "token": success ? savedTok : "",
                            "device_id": self.sessionDeviceId,
                            "deviceId": self.sessionDeviceId
                        ]
                        self.attachRequestId(from: parsed, to: &out)
                        self.dispatchEvent("biometry_auth_requested", payload: out)
                    }
                } else {
                    var out: [String: Any] = ["status": "failed", "isAuthorized": false, "available": false, "device_id": sessionDeviceId, "deviceId": sessionDeviceId]
                    attachRequestId(from: parsed, to: &out)
                    dispatchEvent("biometry_auth_requested", payload: out)
                }
            case "WebAppNfcIsAvailable", "web_app_nfc_is_available":
                var out: [String: Any] = ["available": false, "isAvailable": false, "enabled": false, "isEnabled": false]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("nfc_availability_received", payload: out)
            case "WebAppNfcStartScan", "web_app_nfc_start_scan":
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("nfc_scan_started", payload: out)
            case "WebAppNfcStopScan", "web_app_nfc_stop_scan":
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("nfc_scan_stopped", payload: out)
            case "WebAppSetScreenBrightness", "web_app_set_screen_brightness":
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("screen_brightness_changed", payload: out)
            case "WebAppBiometryUpdateToken", "web_app_biometry_update_token":
                let origin = storageOriginKey()
                let tok = (parsed?["token"] as? String) ?? ""
                if tok.isEmpty {
                    defaults.removeObject(forKey: "max_bio_tok_\(origin)")
                } else {
                    defaults.set(tok, forKey: "max_bio_tok_\(origin)")
                }
                var out: [String: Any] = ["status": tok.isEmpty ? "removed" : "updated"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("biometry_token_updated", payload: out)
            case "WebAppBiometryOpenSettings", "web_app_biometry_open_settings":
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    DispatchQueue.main.async { UIApplication.shared.open(url) }
                }
                var out: [String: Any] = ["status": "ok"]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("biometry_settings_opened", payload: out)
            case "WebAppVerifyMobileId", "web_app_verify_mobile_id", "verify_mobile_id":
                var out: [String: Any] = ["status": "ok", "device_id": sessionDeviceId]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("mobile_id_verified", payload: out)
            case "WebAppRequestPhone", "web_app_request_phone":
                let userPhone = ((bridgeConfigDict["user"] as? [String: Any])?["phone"] as? String) ?? ""
                var out: [String: Any] = userPhone.isEmpty
                    ? ["status": "cancelled"]
                    : ["status": "sent", "phone": userPhone]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent("phone_requested", payload: out)
            case "WebAppHapticFeedback", "web_app_trigger_haptic_feedback":
                DispatchQueue.main.async {
                    let gen = UIImpactFeedbackGenerator(style: .light)
                    gen.impactOccurred()
                }
            case "WebAppCopyText", "web_app_copy_text":
                if let copyStr = parsed?["text"] as? String, !copyStr.isEmpty {
                    DispatchQueue.main.async { UIPasteboard.general.string = copyStr }
                }
            case "WebAppClose", "web_app_close":
                let elapsed = Date().timeIntervalSince(openedAt)
                if hasLoadedMainPage && hasUserInteracted && elapsed > 1.2 {
                    DispatchQueue.main.async { self.onClose() }
                }
            case "WebAppOpenMaxLink", "web_app_open_max_link",
                 "WebAppOpenLink", "web_app_open_link":
                let rawUrl = (parsed?["url"] as? String) ?? {
                    if let p = parsed?["path"] as? String, p.hasPrefix("/") { return "https://max.ru\(p)" }
                    return ""
                }()
                guard !rawUrl.isEmpty else { return }
                let low = rawUrl.lowercased()
                let isAuthFlow = low.contains("esia") || low.contains("gosuslugi") || low.contains("digital-id") || low.contains("digitalid") || low.contains("oauth")
                if isAuthFlow, let safeUrl = sanitizeIosMiniAppUrl(rawUrl) {
                    DispatchQueue.main.async { self.webView?.load(URLRequest(url: safeUrl)) }
                } else if isIosFluxInAppMaxLink(rawUrl) {
                    if hasUserInteracted {
                        DispatchQueue.main.async {
                            self.onClose()
                            self.onOpenInAppLink(rawUrl)
                        }
                    }
                } else if let safeUrl = sanitizeIosMiniAppUrl(rawUrl) {
                    DispatchQueue.main.async { UIApplication.shared.open(safeUrl) }
                }
            case "WebAppDeviceStorageRemoveKey", "web_app_device_storage_remove_key",
                 "WebAppSecureStorageRemoveKey", "web_app_secure_storage_remove_key":
                let key = (parsed?["key"] as? String) ?? ""
                let isSec = eventType.lowercased().contains("secure")
                if !key.isEmpty {
                    let fullKey = "max_wa_\(isSec ? "sec" : "dev")_\(storageOriginKey())_\(key)"
                    defaults.removeObject(forKey: fullKey)
                }
                var out: [String: Any] = ["status": "ok", "key": key]
                attachRequestId(from: parsed, to: &out)
                dispatchEvent(isSec ? "secure_storage_key_removed" : "device_storage_key_removed", payload: out)
            default:
                if let parsed = parsed,
                   parsed["requestId"] != nil || parsed["req_id"] != nil || parsed["request_id"] != nil {
                    var out: [String: Any] = ["status": "ok"]
                    attachRequestId(from: parsed, to: &out)
                    dispatchEvent("custom_method_invoked", payload: out)
                }
            }
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(bridgeConfigJson: bridgeConfigJson, onOpenInAppLink: onOpenInAppLink, onClose: onClose)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        let controller = WKUserContentController()
        controller.add(context.coordinator, name: "WebViewHandler")

        let spoofedVersion: String = {
            if let data = bridgeConfigJson.data(using: .utf8),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let v = obj["version"] as? String, !v.isEmpty {
                return v
            }
            return "26.37.1"
        }()

        let b64 = Data(bridgeConfigJson.utf8).base64EncodedString()
        let startHandlerScript = """
        (function() {
          try {
            if (!window.WebViewHandler) {
              window.WebViewHandler = {
                postEvent: function(t, d) {
                  try {
                    if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.WebViewHandler) {
                      window.webkit.messageHandlers.WebViewHandler.postMessage({ type: String(t), data: typeof d === 'string' ? d : JSON.stringify(d || {}) });
                    }
                  } catch(e) {}
                }
              };
            }
          } catch(e) {}
        })();
        """
        let fallbackScript = """
        (function() {
          try {
            if (window.WebApp) {
              if (!window.MaxWebApp) { window.MaxWebApp = window.WebApp; }
              return;
            }
            var cfg = {};
            try { cfg = JSON.parse(decodeURIComponent(escape(atob('\(b64)')))); } catch(e) {}
            var post = function(t, d) {
              try {
                if (window.WebViewHandler && window.WebViewHandler.postEvent) {
                  window.WebViewHandler.postEvent(String(t), typeof d === 'string' ? d : JSON.stringify(d || {}));
                }
              } catch(e) {}
            };
            var listeners = {};
            if (!window.WebView) {
              window.WebView = {
                _handlers: {},
                receiveEvent: function(ev, payload) {
                  var parsed = typeof payload === 'string' ? (function(){try{return JSON.parse(payload);}catch(e){return {};}})() : (payload || {});
                  var arr = this._handlers[ev] || [];
                  for (var i = 0; i < arr.length; i++) { try { arr[i](ev, parsed); } catch(e) {} }
                  var l = listeners[ev] || [];
                  for (var j = 0; j < l.length; j++) { try { l[j](parsed); } catch(e) {} }
                },
                onEvent: function(ev, cb) { this._handlers[ev] = this._handlers[ev] || []; this._handlers[ev].push(cb); },
                offEvent: function(ev, cb) { this._handlers[ev] = (this._handlers[ev] || []).filter(function(f){ return f !== cb; }); },
                postEvent: function(ev, cb, data) { post(ev, data); if (typeof cb === 'function') cb(); }
              };
            }
            var storage = {
              setItem: function(k, v, cb) { try { localStorage.setItem('max_wa_' + k, String(v)); if (cb) cb(null, true); } catch(e) { if (cb) cb(e); } },
              getItem: function(k, cb) { try { var v = localStorage.getItem('max_wa_' + k); if (cb) cb(null, v); return v; } catch(e) { if (cb) cb(e); return null; } },
              removeItem: function(k, cb) { try { localStorage.removeItem('max_wa_' + k); if (cb) cb(null, true); } catch(e) { if (cb) cb(e); } }
            };
            var canonicalInit = cfg.initDataRaw || cfg.initData || '';
            var devId = cfg.device_id || cfg.deviceId || '';
            var api = {
              initData: canonicalInit,
              initDataRaw: canonicalInit,
              initDataUnsafe: { user: cfg.user, chat: cfg.chat, auth_date: cfg.auth_date || Math.floor(Date.now()/1000), start_param: cfg.start_param || '' },
              deviceId: devId,
              platform: 'ios',
              version: cfg.version || '\(spoofedVersion)',
              colorScheme: cfg.colorScheme || 'light',
              themeParams: cfg.themeParams || {},
              isExpanded: true,
              viewportHeight: window.innerHeight,
              viewportStableHeight: window.innerHeight,
              ready: function() { post('WebAppReady', {}); },
              expand: function() { post('WebAppExpand', {}); },
              close: function() { post('WebAppClose', {}); },
              openLink: function(u) { post('WebAppOpenLink', { url: String(u || '') }); },
              openMaxLink: function(u) { post('WebAppOpenMaxLink', { url: String(u || '') }); },
              shareContent: function(d) { post('WebAppShare', d || {}); },
              onEvent: function(ev, cb) { listeners[ev] = listeners[ev] || []; listeners[ev].push(cb); },
              offEvent: function(ev, cb) { listeners[ev] = (listeners[ev] || []).filter(function(f){ return f !== cb; }); },
              DeviceStorage: storage,
              SecureStorage: storage,
              CloudStorage: storage,
              BiometricManager: {
                isInited: false, isBiometricAvailable: false, biometricType: 'unknown',
                isAccessRequested: false, isAccessGranted: false, isBiometricTokenSaved: false,
                deviceId: devId,
                init: function(cb) { post('WebAppBiometryInit', {}); if (cb) cb(); return this; },
                requestAccess: function(p, cb) { post('WebAppBiometryRequestAccess', p || {}); if (cb) cb(true); return this; },
                authenticate: function(p, cb) { post('WebAppBiometryRequestAuth', p || {}); if (cb) cb(true); return this; }
              },
              BackButton: { isVisible: false, show: function(){ post('WebAppSetupBackButton', { is_visible: true }); }, hide: function(){ post('WebAppSetupBackButton', { is_visible: false }); }, onClick: function(cb){ listeners.backButtonClicked = listeners.backButtonClicked || []; listeners.backButtonClicked.push(cb); }, offClick: function(){} },
              MainButton: { text: '', isVisible: false, show: function(){}, hide: function(){}, setText: function(){}, onClick: function(){}, offClick: function(){} },
              HapticFeedback: {
                impactOccurred: function(s){ post('WebAppHapticFeedback', { type: 'impact', impact_style: s || 'medium' }); },
                notificationOccurred: function(t){ post('WebAppHapticFeedback', { type: 'notification', notification_type: t || 'success' }); },
                selectionChanged: function(){ post('WebAppHapticFeedback', { type: 'selection_change' }); }
              }
            };
            window.WebApp = api;
            window.MaxWebApp = api;
          } catch(e) {}
        })();
        """
        controller.addUserScript(WKUserScript(source: startHandlerScript, injectionTime: .atDocumentStart, forMainFrameOnly: false))
        controller.addUserScript(WKUserScript(source: fallbackScript, injectionTime: .atDocumentEnd, forMainFrameOnly: false))
        config.userContentController = controller

        let webView = WKWebView(frame: .zero, configuration: config)
        context.coordinator.webView = webView
        webView.navigationDelegate = context.coordinator
        webView.allowsBackForwardNavigationGestures = true
        let interactionTap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleWebViewInteraction))
        interactionTap.cancelsTouchesInView = false
        interactionTap.delegate = context.coordinator
        webView.addGestureRecognizer(interactionTap)
        // Spoof official iOS MAX WebView User-Agent (no third-party client identifiers)
        webView.customUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 MaxApp/\(spoofedVersion)"
        if let safeUrl = sanitizeIosMiniAppUrl(urlString) {
            webView.load(URLRequest(url: safeUrl))
        }
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        if context.coordinator.lastReloadToken != reloadToken {
            context.coordinator.lastReloadToken = reloadToken
            uiView.reload()
        }
    }

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: "WebViewHandler")
        uiView.stopLoading()
    }
}

struct FluxMiniAppWebViewSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    let urlString: String
    let bridgeConfigJson: String
    let palette: FluxPalette
    let onOpenInAppLink: (String) -> Void
    @State private var reloadToken = 0

    private var hostLabel: String {
        URL(string: urlString)?.host ?? ""
    }

    var body: some View {
        VStack(spacing: 0) {
            // Sleek Telegram-style Mini App grabber + compact translucent header
            VStack(spacing: 6) {
                Capsule()
                    .fill(Color.secondary.opacity(0.35))
                    .frame(width: 38, height: 4)
                    .padding(.top, 8)

                HStack(spacing: 8) {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(.primary)
                            .frame(width: 34, height: 34)
                            .background(Color.primary.opacity(0.08), in: Circle())
                    }
                    .buttonStyle(.plain)

                    VStack(alignment: .leading, spacing: 1) {
                        Text(title.isEmpty ? "Мини-приложение" : title)
                            .font(.subheadline.weight(.bold))
                            .lineLimit(1)
                        if !hostLabel.isEmpty {
                            HStack(spacing: 3) {
                                Image(systemName: "lock.fill")
                                    .font(.system(size: 9))
                                    .foregroundStyle(palette.primary)
                                Text(hostLabel)
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                        }
                    }
                    Spacer()

                    Button {
                        reloadToken += 1
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(.primary)
                            .frame(width: 34, height: 34)
                            .background(Color.primary.opacity(0.08), in: Circle())
                    }
                    .buttonStyle(.plain)

                    if let safeUrl = sanitizeIosMiniAppUrl(urlString) {
                        Button {
                            UIApplication.shared.open(safeUrl)
                        } label: {
                            Image(systemName: "safari")
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundStyle(palette.primary)
                                .frame(width: 34, height: 34)
                                .background(palette.primary.opacity(0.12), in: Circle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 8)
            }
            .background(.ultraThinMaterial)

            Divider()

            Group {
                if sanitizeIosMiniAppUrl(urlString) != nil {
                    FluxMiniAppWebView(
                        urlString: urlString,
                        bridgeConfigJson: bridgeConfigJson,
                        reloadToken: reloadToken,
                        onOpenInAppLink: onOpenInAppLink,
                        onClose: { dismiss() }
                    )
                    .ignoresSafeArea(edges: .bottom)
                } else {
                    VStack(spacing: 12) {
                        Spacer()
                        Image(systemName: "exclamationmark.shield.fill")
                            .font(.largeTitle)
                            .foregroundStyle(.red)
                        Text("Поддерживаются только защищённые HTTPS-мини-приложения.")
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                        Spacer()
                    }
                }
            }
        }
        .background(Color(.systemBackground))
        .presentationDragIndicator(.hidden)
    }
}

private func fluxChatDayKey(_ epochSec: Int64) -> Int {
    let date = Date(timeIntervalSince1970: TimeInterval(epochSec))
    let comps = Calendar.current.dateComponents([.year, .day, .month], from: date)
    return (comps.year ?? 0) * 10000 + (comps.month ?? 0) * 100 + (comps.day ?? 0)
}

private func formatIosChatDateDivider(_ epochSec: Int64) -> String {
    let date = Date(timeIntervalSince1970: TimeInterval(epochSec))
    let cal = Calendar.current
    if cal.isDateInToday(date) { return "Сегодня" }
    if cal.isDateInYesterday(date) { return "Вчера" }
    let monthsRu = [
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    ]
    let comps = cal.dateComponents([.year, .month, .day], from: date)
    let nowYear = cal.component(.year, from: Date())
    let day = comps.day ?? 1
    let monthIdx = max(0, min(11, (comps.month ?? 1) - 1))
    let year = comps.year ?? nowYear
    return year == nowYear ? "\(day) \(monthsRu[monthIdx])" : "\(day) \(monthsRu[monthIdx]) \(year)"
}

private struct FluxChatDateSeparatorPill: View {
    let timestampSec: Int64

    var body: some View {
        Text(formatIosChatDateDivider(timestampSec))
            .font(.caption.weight(.medium))
            .foregroundStyle(.secondary)
            .padding(.horizontal, 12)
            .padding(.vertical, 4)
            .background(.ultraThinMaterial, in: Capsule())
            .padding(.vertical, 6)
    }
}

private struct FluxChatSystemMessagePill: View {
    let text: String

    var body: some View {
        Text(text)
            .font(.caption.weight(.medium))
            .foregroundStyle(.secondary)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 14)
            .padding(.vertical, 5)
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .padding(.horizontal, 24)
            .padding(.vertical, 4)
    }
}

private func isIosLegacySystemMessage(_ msg: FluxMessageItem) -> Bool {
    guard msg.mediaItems.isEmpty,
          msg.photoUrl == nil,
          msg.photoLocalPath == nil,
          !msg.isSticker,
          !msg.isAudio,
          !msg.isVideo,
          !msg.isVideoNote,
          !msg.isDocument,
          msg.pollQuestion == nil,
          msg.locationLat == nil,
          msg.contactName == nil
    else { return false }
    let t = msg.text.trimmingCharacters(in: .whitespacesAndNewlines)
    if t.isEmpty { return false }
    let prefixes = [
        "📌 Закреплено сообщение",
        "Сообщение закреплено",
        "Сообщение откреплено",
        "Чат создан",
        "Канал создан",
        "Название изменено",
        "Фото чата изменено",
        "Участник присоединился",
        "Участник покинул чат",
        "Пользователь добавлен",
        "Пользователь удалён",
        "Вы закрепили сообщение",
        "Вы открепили сообщение"
    ]
    return prefixes.contains { t.hasPrefix($0) }
}

private func formatIosChannelViews(_ count: Int) -> String {
    if count >= 1_000_000 {
        let m = Double(count) / 1_000_000.0
        return String(format: "%.1fM", m).replacingOccurrences(of: ".0M", with: "M")
    }
    if count >= 1_000 {
        let k = Double(count) / 1_000.0
        return String(format: "%.1fK", k).replacingOccurrences(of: ".0K", with: "K")
    }
    return "\(count)"
}

private struct ChatAttachmentSheet: View {
    private enum AttachTab: Int, CaseIterable {
        case gallery = 0, file = 1, location = 2, poll = 3, contact = 4

        var title: String {
            switch self {
            case .gallery: return "Галерея"
            case .file: return "Файл"
            case .location: return "Место"
            case .poll: return "Опрос"
            case .contact: return "Контакт"
            }
        }

        var icon: String {
            switch self {
            case .gallery: return "photo.on.rectangle.angled"
            case .file: return "doc.fill"
            case .location: return "location.fill"
            case .poll: return "chart.bar.fill"
            case .contact: return "person.crop.circle.fill"
            }
        }
    }

    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let chatId: Int64
    let strings: FluxStrings
    let palette: FluxPalette
    let onOpenVideoNote: () -> Void
    let onOpenFile: () -> Void
    let onOpenLocation: () -> Void
    let onOpenContact: () -> Void
    let onOpenPoll: () -> Void
    var onEditSinglePhoto: ((Data) -> Void)? = nil
    var onEditSingleVideo: ((URL) -> Void)? = nil

    @State private var activeTab: AttachTab = .gallery
    @State private var pickedPhotos: [PhotosPickerItem] = []
    @State private var recentAssets: [PHAsset] = []
    @State private var selectedAssetIds: [String] = []
    @State private var galleryCaption = ""
    @State private var isSendingGallery = false
    @State private var photoAuthStatus: PHAuthorizationStatus = PHPhotoLibrary.authorizationStatus(for: .readWrite)
    @State private var pollQuestion = ""
    @State private var pollOptions: [String] = ["", ""]
    @State private var pollAnonymous = true
    @State private var pollMultiple = false
    @State private var showPollComposer = false
    @State private var contactSearch = ""

    private func loadRecentLibraryAssets() {
        let status = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        photoAuthStatus = status
        if status == .notDetermined {
            PHPhotoLibrary.requestAuthorization(for: .readWrite) { newStatus in
                DispatchQueue.main.async {
                    self.photoAuthStatus = newStatus
                    if newStatus == .authorized || newStatus == .limited {
                        self.fetchAssetsFromPhotoLibrary()
                    }
                }
            }
        } else if status == .authorized || status == .limited {
            fetchAssetsFromPhotoLibrary()
        }
    }

    private func fetchAssetsFromPhotoLibrary() {
        let opts = PHFetchOptions()
        opts.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]
        opts.fetchLimit = 48
        let result = PHAsset.fetchAssets(with: opts)
        var loaded: [PHAsset] = []
        result.enumerateObjects { asset, _, _ in
            if asset.mediaType == .image || asset.mediaType == .video {
                loaded.append(asset)
            }
        }
        recentAssets = loaded
    }

    private var filteredContacts: [FluxUserItem] {
        let q = contactSearch.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return maxClient.contacts }
        return maxClient.contacts.filter {
            $0.fullName.lowercased().contains(q) ||
            $0.username.lowercased().contains(q) ||
            $0.phone.lowercased().contains(q)
        }
    }

    private func sendSelectedAssets() {
        guard !isSendingGallery, !selectedAssetIds.isEmpty else { return }
        isSendingGallery = true
        let chosenAssets = selectedAssetIds.compactMap { id in
            recentAssets.first(where: { $0.localIdentifier == id })
        }
        let cap = galleryCaption.trimmingCharacters(in: .whitespacesAndNewlines)
        Task {
            var payload: [(kind: String, fileName: String, mimeType: String, data: Data)] = []
            let ts = Int(Date().timeIntervalSince1970)
            for (idx, asset) in chosenAssets.enumerated() {
                if asset.mediaType == .video {
                    if let url = await fluxLoadVideoURL(for: asset),
                       let data = try? Data(contentsOf: url), !data.isEmpty {
                        payload.append((kind: "VIDEO", fileName: "vid_\(ts)_\(idx).mp4", mimeType: "video/mp4", data: data))
                    }
                } else if let data = await fluxLoadPhotoData(for: asset), !data.isEmpty {
                    payload.append((kind: "PHOTO", fileName: "img_\(ts)_\(idx).jpg", mimeType: "image/jpeg", data: data))
                }
            }
            if payload.count == 1, let first = payload.first {
                await maxClient.sendAttachment(
                    chatId: chatId,
                    kind: first.kind,
                    fileName: first.fileName,
                    mimeType: first.mimeType,
                    data: first.data,
                    caption: cap
                )
            } else if payload.count > 1 {
                await maxClient.sendMediaAlbum(chatId: chatId, items: payload, caption: cap)
            }
            isSendingGallery = false
            selectedAssetIds = []
            galleryCaption = ""
            dismiss()
        }
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            VStack(spacing: 0) {
                // Original 40x4 centered grabber pill
                Capsule()
                    .fill(Color.secondary.opacity(0.35))
                    .frame(width: 40, height: 4)
                    .padding(.top, 10)
                    .padding(.bottom, 8)

                // In-place content switcher matching original 5-page AttachmentSheet
                Group {
                    switch activeTab {
                    case .gallery:
                        ScrollView {
                            let gridCols = [
                                GridItem(.flexible(), spacing: 2),
                                GridItem(.flexible(), spacing: 2),
                                GridItem(.flexible(), spacing: 2)
                            ]
                            LazyVGrid(columns: gridCols, spacing: 2) {
                                PhotosPicker(selection: $pickedPhotos, maxSelectionCount: 10, matching: .any(of: [.images, .videos])) {
                                    VStack(spacing: 8) {
                                        Circle()
                                            .fill(Color.white.opacity(0.14))
                                            .frame(width: 46, height: 46)
                                            .overlay(
                                                Image(systemName: "camera.fill")
                                                    .font(.system(size: 20, weight: .semibold))
                                                    .foregroundStyle(.white)
                                            )
                                        Text("Все фото")
                                            .font(.caption.weight(.medium))
                                            .foregroundStyle(.white.opacity(0.9))
                                    }
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 118)
                                    .background(Color(red: 0.10, green: 0.11, blue: 0.13))
                                    .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
                                }
                                .buttonStyle(.plain)
                                .onChange(of: pickedPhotos) { items in
                                    guard !items.isEmpty else { return }
                                    Task {
                                        if items.count == 1, let single = items.first {
                                            let isMovie = single.supportedContentTypes.contains(where: { $0.conforms(to: .movie) })
                                            if isMovie, let mov = try? await single.loadTransferable(type: FluxPickedMovieFile.self),
                                               let onEditSingleVideo {
                                                pickedPhotos = []
                                                onEditSingleVideo(mov.url)
                                                return
                                            } else if !isMovie, let data = try? await single.loadTransferable(type: Data.self),
                                                      !data.isEmpty, let onEditSinglePhoto {
                                                pickedPhotos = []
                                                onEditSinglePhoto(data)
                                                return
                                            }
                                        }
                                        var payload: [(kind: String, fileName: String, mimeType: String, data: Data)] = []
                                        let ts = Int(Date().timeIntervalSince1970)
                                        for (idx, item) in items.enumerated() {
                                            let isMovie = item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) })
                                            if isMovie, let mov = try? await item.loadTransferable(type: FluxPickedMovieFile.self),
                                               let data = try? Data(contentsOf: mov.url), !data.isEmpty {
                                                payload.append((kind: "VIDEO", fileName: "vid_\(ts)_\(idx).mp4", mimeType: "video/mp4", data: data))
                                            } else if let data = try? await item.loadTransferable(type: Data.self), !data.isEmpty {
                                                payload.append((kind: "PHOTO", fileName: "img_\(ts)_\(idx).jpg", mimeType: "image/jpeg", data: data))
                                            }
                                        }
                                        if payload.count == 1, let first = payload.first {
                                            await maxClient.sendAttachment(
                                                chatId: chatId,
                                                kind: first.kind,
                                                fileName: first.fileName,
                                                mimeType: first.mimeType,
                                                data: first.data
                                            )
                                        } else if payload.count > 1 {
                                            await maxClient.sendMediaAlbum(chatId: chatId, items: payload)
                                        }
                                        pickedPhotos = []
                                        dismiss()
                                    }
                                }

                                ForEach(recentAssets, id: \.localIdentifier) { asset in
                                    let selIdx = selectedAssetIds.firstIndex(of: asset.localIdentifier)
                                    FluxPHAssetGridCell(
                                        asset: asset,
                                        selectionIndex: selIdx,
                                        accent: palette.primary
                                    ) {
                                        withAnimation(.easeInOut(duration: 0.15)) {
                                            if let idx = selIdx {
                                                selectedAssetIds.remove(at: idx)
                                            } else if selectedAssetIds.count < 10 {
                                                selectedAssetIds.append(asset.localIdentifier)
                                            }
                                        }
                                    }
                                    .scaleEffect(selIdx != nil ? 0.88 : 1.0)
                                }
                            }
                            .padding(.horizontal, 2)
                            .padding(.bottom, 96)

                            if recentAssets.isEmpty && (photoAuthStatus == .denied || photoAuthStatus == .restricted) {
                                VStack(spacing: 8) {
                                    Text("Разрешите доступ к Фото для просмотра галереи в скрепке или нажмите «Все фото».")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .multilineTextAlignment(.center)
                                    Button("Открыть настройки Фото") {
                                        if let url = URL(string: UIApplication.openSettingsURLString) {
                                            UIApplication.shared.open(url)
                                        }
                                    }
                                    .font(.caption.bold())
                                    .foregroundStyle(palette.primary)
                                }
                                .padding(.horizontal, 18)
                                .padding(.vertical, 12)
                            }
                        }
                        .onAppear { loadRecentLibraryAssets() }

                    case .file:
                        attachActionPage(
                            icon: "doc.fill",
                            title: "Отправить файл",
                            subtitle: "Документ, архив, фото без сжатия или любой файл из iCloud Drive",
                            buttonLabel: "Выбрать файл",
                            action: onOpenFile
                        )

                    case .location:
                        attachActionPage(
                            icon: "location.fill",
                            title: "Геопозиция",
                            subtitle: "Отправьте текущее местоположение или выберите точку на карте",
                            buttonLabel: "Выбрать на карте",
                            action: onOpenLocation
                        )

                    case .poll:
                        if showPollComposer {
                            ScrollView {
                                VStack(alignment: .leading, spacing: 12) {
                                    HStack {
                                        Button {
                                            withAnimation { showPollComposer = false }
                                        } label: {
                                            Image(systemName: "xmark")
                                                .font(.headline)
                                                .foregroundStyle(.primary)
                                                .frame(width: 36, height: 36)
                                        }
                                        Spacer()
                                        Text("Создать опрос")
                                            .font(.headline.weight(.semibold))
                                        Spacer()
                                        let validOpts = pollOptions.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
                                        let canSend = !pollQuestion.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && validOpts.count >= 2
                                        Button("Создать") {
                                            maxClient.createPoll(
                                                chatId: chatId,
                                                question: pollQuestion.trimmingCharacters(in: .whitespacesAndNewlines),
                                                options: validOpts,
                                                isAnonymous: pollAnonymous,
                                                allowMultiple: pollMultiple
                                            )
                                            dismiss()
                                        }
                                        .font(.subheadline.weight(.semibold))
                                        .disabled(!canSend)
                                    }

                                    Text("ВОПРОС")
                                        .font(.caption.bold())
                                        .foregroundStyle(palette.primary)
                                    TextField("Задайте вопрос…", text: $pollQuestion)
                                        .padding(13)
                                        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))

                                    Text("ВАРИАНТЫ ОТВЕТА")
                                        .font(.caption.bold())
                                        .foregroundStyle(palette.primary)
                                        .padding(.top, 4)

                                    ForEach(pollOptions.indices, id: \.self) { idx in
                                        HStack(spacing: 8) {
                                            TextField("Вариант \(idx + 1)", text: $pollOptions[idx])
                                                .padding(12)
                                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                            if pollOptions.count > 2 {
                                                Button {
                                                    pollOptions.remove(at: idx)
                                                } label: {
                                                    Image(systemName: "xmark")
                                                        .font(.caption.bold())
                                                        .foregroundStyle(.secondary)
                                                        .frame(width: 32, height: 32)
                                                }
                                                .buttonStyle(.plain)
                                            }
                                        }
                                    }

                                    if pollOptions.count < 10 {
                                        Button {
                                            pollOptions.append("")
                                        } label: {
                                            Label("Добавить вариант", systemImage: "plus")
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(palette.primary)
                                        }
                                        .buttonStyle(.plain)
                                    }

                                    Divider().padding(.vertical, 4)
                                    Toggle("Несколько ответов", isOn: $pollMultiple).tint(palette.primary)
                                    Toggle("Анонимное голосование", isOn: $pollAnonymous).tint(palette.primary)
                                }
                                .padding(.horizontal, 16)
                                .padding(.bottom, 96)
                            }
                        } else {
                            attachActionPage(
                                icon: "chart.bar.fill",
                                title: "Создать опрос",
                                subtitle: "Задайте вопрос и добавьте варианты ответа для участников",
                                buttonLabel: "Создать опрос"
                            ) {
                                withAnimation { showPollComposer = true }
                            }
                        }

                    case .contact:
                        VStack(spacing: 8) {
                            HStack(spacing: 10) {
                                Image(systemName: "magnifyingglass")
                                    .foregroundStyle(.secondary)
                                TextField("Поиск контактов…", text: $contactSearch)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 11)
                            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            .padding(.horizontal, 16)
                            .padding(.top, 6)

                            if filteredContacts.isEmpty {
                                Spacer()
                                VStack(spacing: 8) {
                                    Text("Контакты не найдены")
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                    Button("Открыть список контактов") { onOpenContact() }
                                        .font(.caption.bold())
                                        .foregroundStyle(palette.primary)
                                }
                                Spacer(minLength: 90)
                            } else {
                                List(filteredContacts) { user in
                                    Button {
                                        maxClient.sendContact(
                                            chatId: chatId,
                                            userId: user.id,
                                            firstName: user.firstName,
                                            lastName: user.lastName,
                                            phone: user.phone
                                        )
                                        dismiss()
                                    } label: {
                                        HStack(spacing: 12) {
                                            FluxAvatarView(urlString: user.avatarUrl, initials: String(user.fullName.prefix(1)), size: 44, palette: palette)
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(user.fullName)
                                                    .font(.body.weight(.medium))
                                                    .foregroundStyle(.primary)
                                                if !user.phone.isEmpty {
                                                    Text(user.phone)
                                                        .font(.caption)
                                                        .foregroundStyle(.secondary)
                                                }
                                            }
                                            Spacer()
                                        }
                                        .padding(.vertical, 3)
                                    }
                                }
                                .listStyle(.plain)
                                .safeAreaInset(edge: .bottom) { Spacer().frame(height: 82) }
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }

            // Floating bottom bar: SlidingPillNav <-> Selection CaptionBar + circular 52pt SendButton
            if activeTab == .gallery && !selectedAssetIds.isEmpty {
                HStack(spacing: 10) {
                    TextField("Добавить подпись…", text: $galleryCaption)
                        .padding(.horizontal, 18)
                        .frame(height: 52)
                        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 26, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 26, style: .continuous)
                                .stroke(Color.primary.opacity(0.12), lineWidth: 0.6)
                        )

                    Button(action: sendSelectedAssets) {
                        ZStack(alignment: .topTrailing) {
                            Circle()
                                .fill(palette.primary)
                                .frame(width: 52, height: 52)
                                .overlay(
                                    Group {
                                        if isSendingGallery {
                                            ProgressView().tint(.white)
                                        } else {
                                            Image(systemName: "paperplane.fill")
                                                .font(.system(size: 19, weight: .semibold))
                                                .foregroundStyle(.white)
                                        }
                                    }
                                )
                            if selectedAssetIds.count > 1 {
                                Text("\(selectedAssetIds.count)")
                                    .font(.system(size: 10, weight: .bold))
                                    .foregroundStyle(palette.primary)
                                    .frame(width: 18, height: 18)
                                    .background(Color.white, in: Circle())
                                    .offset(x: 2, y: -2)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 12)
            } else {
                HStack(spacing: 2) {
                    ForEach(AttachTab.allCases, id: \.rawValue) { tab in
                        let selected = activeTab == tab
                        Button {
                            withAnimation(.spring(response: 0.28, dampingFraction: 0.84)) {
                                activeTab = tab
                            }
                        } label: {
                            VStack(spacing: 3) {
                                Image(systemName: tab.icon)
                                    .font(.system(size: 17, weight: .semibold))
                                Text(tab.title)
                                    .font(.system(size: 10, weight: selected ? .semibold : .medium))
                                    .lineLimit(1)
                            }
                            .foregroundStyle(selected ? palette.primary : .secondary)
                            .frame(maxWidth: .infinity)
                            .frame(height: 56)
                            .background(selected ? palette.primary.opacity(0.16) : Color.clear, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(4)
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(Capsule().stroke(Color.primary.opacity(0.10), lineWidth: 0.5))
                .shadow(color: .black.opacity(0.14), radius: 10, y: 4)
                .padding(.horizontal, 16)
                .padding(.bottom, 12)
            }
        }
    }

    private func attachActionPage(
        icon: String,
        title: String,
        subtitle: String,
        buttonLabel: String,
        action: @escaping () -> Void
    ) -> some View {
        VStack(spacing: 14) {
            Spacer()
            Circle()
                .fill(palette.primary.opacity(0.16))
                .frame(width: 72, height: 72)
                .overlay(
                    Image(systemName: icon)
                        .font(.system(size: 30, weight: .semibold))
                        .foregroundStyle(palette.primary)
                )
            Text(title)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(.primary)
            Text(subtitle)
                .font(.system(size: 13))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
            Button(action: action) {
                Text(buttonLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 26)
                    .frame(height: 46)
                    .background(palette.primary, in: Capsule())
            }
            .buttonStyle(.plain)
            .padding(.top, 6)
            Spacer(minLength: 96)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct FluxPHAssetGridCell: View {
    let asset: PHAsset
    let selectionIndex: Int?
    let accent: Color
    let onTap: () -> Void

    @State private var thumbnail: UIImage? = nil

    private var durationLabel: String? {
        guard asset.mediaType == .video else { return nil }
        let sec = max(0, Int(asset.duration.rounded()))
        return String(format: "%d:%02d", sec / 60, sec % 60)
    }

    var body: some View {
        Button(action: onTap) {
            ZStack {
                if let thumbnail {
                    Image(uiImage: thumbnail)
                        .resizable()
                        .scaledToFill()
                } else {
                    Color(.secondarySystemBackground)
                }

                if selectionIndex != nil {
                    Color.black.opacity(0.20)
                }

                // Video duration badge (bottom-left)
                if let durationLabel {
                    VStack {
                        Spacer()
                        HStack {
                            HStack(spacing: 3) {
                                Image(systemName: "play.fill")
                                    .font(.system(size: 8, weight: .bold))
                                Text(durationLabel)
                                    .font(.system(size: 10, weight: .semibold, design: .monospaced))
                            }
                            .foregroundStyle(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Color.black.opacity(0.62), in: Capsule())
                            Spacer()
                        }
                        .padding(5)
                    }
                }

                // Telegram-style circular selection badge (top-right)
                VStack {
                    HStack {
                        Spacer()
                        ZStack {
                            Circle()
                                .fill(selectionIndex != nil ? accent : Color.black.opacity(0.32))
                                .frame(width: 24, height: 24)
                            Circle()
                                .stroke(Color.white, lineWidth: 1.6)
                                .frame(width: 24, height: 24)
                            if let idx = selectionIndex {
                                Text("\(idx + 1)")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                    }
                    .padding(6)
                    Spacer()
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: 112)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(selectionIndex != nil ? accent : Color.clear, lineWidth: 2.2)
            )
        }
        .buttonStyle(.plain)
        .onAppear {
            guard thumbnail == nil else { return }
            let opts = PHImageRequestOptions()
            opts.deliveryMode = .opportunistic
            opts.resizeMode = .fast
            opts.isNetworkAccessAllowed = true
            PHCachingImageManager.default().requestImage(
                for: asset,
                targetSize: CGSize(width: 300, height: 300),
                contentMode: .aspectFill,
                options: opts
            ) { img, _ in
                if let img {
                    DispatchQueue.main.async {
                        self.thumbnail = img
                    }
                }
            }
        }
    }
}

private func fluxLoadPhotoData(for asset: PHAsset) async -> Data? {
    await withCheckedContinuation { continuation in
        let opts = PHImageRequestOptions()
        opts.deliveryMode = .highQualityFormat
        opts.isNetworkAccessAllowed = true
        opts.isSynchronous = false
        var didResume = false
        PHImageManager.default().requestImageDataAndOrientation(for: asset, options: opts) { data, _, _, info in
            let isDegraded = (info?[PHImageResultIsDegradedKey] as? Bool) ?? false
            guard !isDegraded, !didResume else { return }
            didResume = true
            continuation.resume(returning: data)
        }
    }
}

private func fluxLoadVideoURL(for asset: PHAsset) async -> URL? {
    await withCheckedContinuation { continuation in
        let opts = PHVideoRequestOptions()
        opts.deliveryMode = .mediumQualityFormat
        opts.isNetworkAccessAllowed = true
        var didResume = false
        PHImageManager.default().requestAVAsset(forVideo: asset, options: opts) { avAsset, _, _ in
            guard !didResume else { return }
            didResume = true
            if let urlAsset = avAsset as? AVURLAsset {
                continuation.resume(returning: urlAsset.url)
            } else {
                continuation.resume(returning: nil)
            }
        }
    }
}

private struct EmojiQuickPickerSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette
    let onSelectEmoji: (String) -> Void
    var onSelectAnimoji: ((FluxStickerItem) -> Void)? = nil
    let onSelectSticker: (FluxStickerItem) -> Void
    let onSelectGif: (FluxGifItem) -> Void
    var onOpenStickerCatalog: (() -> Void)? = nil

    @State private var activeTab = 0
    @State private var selectedPackId: Int64 = 0
    @State private var isLoadingStickers = false
    @State private var isLoadingAnimoji = false

    private let fallbackEmojis = [
        "😀", "😂", "❤️", "🔥", "👍", "👏", "🎉", "😍",
        "🤔", "🙏", "😢", "👌", "✨", "🚀", "💯", "🥳",
        "😎", "🤩", "🥰", "🤝", "⚡", "🎵", "🌙", "💎",
        "😭", "😡", "🤯", "🫡", "🫶", "😈", "💀", "👑"
    ]

    var body: some View {
        VStack(spacing: 10) {
            Picker("", selection: $activeTab) {
                Text(strings.emojiTab).tag(0)
                Text("Стикеры").tag(1)
                Text("GIF").tag(2)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.top, 14)

            if activeTab == 0 {
                let serverAnimojis = maxClient.allServerAnimojis
                ScrollView {
                    VStack(alignment: .leading, spacing: 10) {
                        if !serverAnimojis.isEmpty {
                            Text("Анимированные (\(serverAnimojis.count))")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                                .padding(.horizontal, 16)

                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 48), spacing: 10)], spacing: 10) {
                                ForEach(serverAnimojis) { item in
                                    Button {
                                        if let onSelectAnimoji {
                                            onSelectAnimoji(item)
                                        } else {
                                            onSelectEmoji(item.emoji.isEmpty ? "✨" : item.emoji)
                                        }
                                    } label: {
                                        FluxAnimatedEmojiView(
                                            emoji: item.emoji.isEmpty ? "✨" : item.emoji,
                                            size: 38,
                                            explicitLottieUrl: item.lottieUrl ?? item.lottiePlayUrl,
                                            entityId: item.id
                                        )
                                        .frame(width: 48, height: 48)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.horizontal, 14)
                        } else if isLoadingAnimoji {
                            HStack(spacing: 8) {
                                ProgressView()
                                Text("Загрузка анимированных эмодзи MAX…")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .padding(.horizontal, 16)
                            .padding(.top, 4)
                        }

                        Text("Базовые эмодзи")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                            .padding(.horizontal, 16)
                            .padding(.top, serverAnimojis.isEmpty ? 0 : 6)

                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 48), spacing: 10)], spacing: 10) {
                            ForEach(fallbackEmojis, id: \.self) { emoji in
                                Button {
                                    onSelectEmoji(emoji)
                                } label: {
                                    FluxAnimatedEmojiView(emoji: emoji, size: 36)
                                        .frame(width: 48, height: 48)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.bottom, 8)
                    }
                    .padding(.vertical, 6)
                }
            } else if activeTab == 1 {
                stickersTabView
            } else {
                FluxGifPickerView(palette: palette, onSelect: onSelectGif)
            }
        }
        .onAppear {
            if maxClient.animojiSets.isEmpty && !isLoadingAnimoji {
                isLoadingAnimoji = true
                Task {
                    await maxClient.loadAnimojiCatalog()
                    isLoadingAnimoji = false
                }
            }
        }
        .onChange(of: activeTab) { tab in
            if tab == 1 && maxClient.stickerSets.isEmpty && !isLoadingStickers {
                isLoadingStickers = true
                Task {
                    await maxClient.loadStickerSets()
                    isLoadingStickers = false
                    if selectedPackId == 0, let first = maxClient.stickerSets.first {
                        selectedPackId = first.id
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var stickersTabView: some View {
        if isLoadingStickers && maxClient.stickerSets.isEmpty {
            Spacer()
            ProgressView("Загрузка стикеров MAX…")
            Spacer()
        } else if maxClient.stickerSets.isEmpty {
            Spacer()
            VStack(spacing: 10) {
                Image(systemName: "face.smiling")
                    .font(.largeTitle)
                    .foregroundStyle(.secondary)
                Text("Стикеры ещё не загружены")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                Button("Обновить наборы") {
                    isLoadingStickers = true
                    Task {
                        await maxClient.loadStickerSets()
                        isLoadingStickers = false
                        selectedPackId = maxClient.stickerSets.first?.id ?? 0
                    }
                }
                .buttonStyle(.borderedProminent)
                .tint(palette.primary)
            }
            Spacer()
        } else {
            let activeSet = maxClient.stickerSets.first(where: { $0.id == selectedPackId }) ?? maxClient.stickerSets.first
            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    if let onOpenStickerCatalog {
                        Button {
                            onOpenStickerCatalog()
                        } label: {
                            Label("Каталог", systemImage: "magnifyingglass")
                                .font(.caption.bold())
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(palette.primary.opacity(0.16), in: Capsule())
                                .foregroundStyle(palette.primary)
                        }
                        .buttonStyle(.plain)
                    }
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(maxClient.stickerSets) { pack in
                                let selected = pack.id == activeSet?.id
                                Button {
                                    selectedPackId = pack.id
                                } label: {
                                    Text(pack.title.isEmpty ? "Набор" : pack.title)
                                        .font(.caption.bold())
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(selected ? palette.primary : Color(.secondarySystemBackground), in: Capsule())
                                        .foregroundStyle(selected ? Color.white : Color.primary)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(.horizontal, 14)

                if let pack = activeSet {
                    ScrollView {
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 10) {
                            ForEach(pack.stickers) { st in
                                Button {
                                    onSelectSticker(st)
                                } label: {
                                    FluxLottieTgsStickerView(
                                        lottieUrl: st.lottieUrl,
                                        fallbackImageUrl: st.url,
                                        emoji: st.emoji,
                                        size: 72
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.bottom, 12)
                    }
                }
            }
        }
    }
}

private struct FluxForwardPickerSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let sourceChatId: Int64
    let messages: [FluxMessageItem]
    let palette: FluxPalette
    var onForwarded: (() -> Void)? = nil

    @State private var query = ""
    @State private var hideAuthor = false

    private var filtered: [FluxChatItem] {
        let sorted = maxClient.chats.sorted { a, b in
            if a.isSaved != b.isSaved { return a.isSaved }
            return a.lastTimestamp > b.lastTimestamp
        }
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return sorted }
        return sorted.filter {
            $0.title.lowercased().contains(q) ||
            ($0.isSaved && ("избранное".contains(q) || "saved".contains(q) || "заметки".contains(q)))
        }
    }

    var body: some View {
        NavigationStack {
            List(filtered) { target in
                Button {
                    let ids = messages.map(\.id)
                    maxClient.forwardMessages(
                        fromChatId: sourceChatId,
                        toChatId: target.id,
                        messageIds: ids,
                        hideAuthor: hideAuthor
                    )
                    onForwarded?()
                    dismiss()
                } label: {
                    HStack(spacing: 12) {
                        FluxAvatarView(
                            urlString: target.avatarUrl,
                            initials: target.initials,
                            size: 42,
                            palette: palette,
                            isOnline: target.isBot ? false : target.isOnline,
                            isSavedMessages: target.isSaved
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text(target.title)
                                .font(.subheadline.bold())
                                .foregroundStyle(.primary)
                            if target.isSaved {
                                Text("Личные заметки")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        Spacer()
                        Image(systemName: "arrowshape.turn.up.right.fill")
                            .foregroundStyle(palette.primary)
                    }
                }
            }
            .listStyle(.plain)
            .safeAreaInset(edge: .bottom) {
                HStack(spacing: 8) {
                    Button {
                        withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                            hideAuthor = false
                        }
                    } label: {
                        Text("С автором")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(!hideAuthor ? palette.primary : Color.clear, in: Capsule())
                            .foregroundStyle(!hideAuthor ? .white : .primary)
                    }
                    .buttonStyle(.plain)

                    Button {
                        withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                            hideAuthor = true
                        }
                    } label: {
                        Text("Без автора")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(hideAuthor ? palette.primary : Color.clear, in: Capsule())
                            .foregroundStyle(hideAuthor ? .white : .primary)
                    }
                    .buttonStyle(.plain)
                }
                .padding(5)
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(Capsule().stroke(Color.primary.opacity(0.12), lineWidth: 0.8))
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
            }
            .searchable(text: $query, prompt: "Поиск чата или Избранное")
            .navigationTitle(messages.count > 1 ? "Переслать (\(messages.count))" : "Переслать сообщение")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") { dismiss() }
                }
            }
        }
    }
}

struct FluxProfileDetailSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let chat: FluxChatItem
    let strings: FluxStrings
    let palette: FluxPalette
    var onOpenChat: ((FluxChatItem) -> Void)? = nil

    @State private var photoUrls: [String] = []
    @State private var selectedPhotoIndex = 0
    @State private var selectedTab = 0 // 0=Медиа, 1=Участники (группы) / Публикации (пользователи), 2=Аудио
    @State private var mediaSubTab = 0 // 0=Фото и видео, 1=Документы
    @State private var sharedPhotos: [FluxSharedMediaItem] = []
    @State private var sharedVideos: [FluxSharedMediaItem] = []
    @State private var sharedFiles: [FluxSharedMediaItem] = []
    @State private var sharedAudio: [FluxSharedMediaItem] = []
    @State private var members: [FluxChatMemberItem] = []
    @State private var isLoadingMedia = false
    @State private var lightbox: FluxLightboxPayload? = nil
    @State private var isBlocked = false
    @State private var showAdminSheet = false
    @State private var showEditChatSheet = false
    @State private var editTitle = ""
    @State private var editDescription = ""
    @State private var showAddMemberSheet = false
    @State private var editingAdminMember: FluxChatMemberItem? = nil
    @State private var showJoinRequestsSheet = false
    @State private var showBanListSheet = false
    @State private var isHeroExpanded = false
    @State private var showProfileQrSheet = false
    @State private var viewingArchivedStoryIndex: Int? = nil

    private var liveChat: FluxChatItem {
        maxClient.chats.first(where: { $0.id == chat.id }) ?? chat
    }

    private var peerUser: FluxUserItem? {
        guard let uid = liveChat.peerUserId else { return nil }
        return maxClient.contacts.first(where: { $0.id == uid })
    }

    private var userArchivedStories: [FluxStoryItem] {
        guard !liveChat.isGroup && !liveChat.isChannel && !liveChat.isBot else { return [] }
        let uid = liveChat.peerUserId ?? 0
        return maxClient.archivedStoriesForUser(userId: uid, chatId: liveChat.id)
    }

    private var showPublicationsTab: Bool {
        !liveChat.isGroup && !liveChat.isChannel && !liveChat.isBot &&
            (maxClient.storyArchiveEnabled || !userArchivedStories.isEmpty)
    }

    private func memberRoleDisplay(_ m: FluxChatMemberItem) -> (label: String, isElevated: Bool) {
        let up = m.role.uppercased()
        if up == "OWNER" || up == "CREATOR" {
            return ("Владелец", true)
        }
        if up == "ADMIN" || m.isAdmin || m.permissionsBitmask != 0 {
            let title = m.customTitle.trimmingCharacters(in: .whitespacesAndNewlines)
            return (title.isEmpty ? "Администратор" : title, true)
        }
        if up == "BOT" || m.user.isBot {
            return ("Бот", false)
        }
        return ("Участник", false)
    }

    private var profileQrUrl: String {
        if !liveChat.inviteLink.isEmpty { return liveChat.inviteLink }
        if let u = peerUser, !u.username.isEmpty { return "https://max.ru/\(u.username)" }
        if let u = peerUser, !u.phone.isEmpty { return "https://max.ru/\(u.phone.filter { $0.isNumber || $0 == "+" })" }
        return "https://max.ru/id\(liveChat.peerUserId ?? liveChat.id)"
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    let heroPhoto = photoUrls.first ?? chat.avatarUrl
                    let hasPhoto = (heroPhoto ?? "").hasPrefix("http")
                    let profileSubtitle: String = {
                        if liveChat.isBot { return "Бот" }
                        if liveChat.isChannel {
                            let base = "Подписчиков: \(max(liveChat.memberCount, members.count))"
                            return liveChat.isSubscribed ? "\(base) • Вы подписаны" : base
                        }
                        if liveChat.isGroup { return "Участников: \(max(liveChat.memberCount, members.count))" }
                        return liveChat.isOnline ? "В сети" : "MAX"
                    }()

                    // Clean Circle <-> Full-Bleed Square Expandable Hero (no ugly behind-avatar box)
                    if isHeroExpanded && hasPhoto {
                        ZStack(alignment: .bottom) {
                            if photoUrls.count > 1 {
                                TabView(selection: $selectedPhotoIndex) {
                                    ForEach(Array(photoUrls.enumerated()), id: \.offset) { idx, u in
                                        FluxRemoteImageView(urlString: u, contentMode: .fill)
                                            .frame(height: 360)
                                            .clipped()
                                            .onTapGesture { lightbox = FluxLightboxPayload(urls: photoUrls, initialIndex: idx) }
                                            .tag(idx)
                                    }
                                }
                                .frame(height: 360)
                                .tabViewStyle(.page(indexDisplayMode: .automatic))
                            } else if let first = heroPhoto {
                                FluxRemoteImageView(urlString: first, contentMode: .fill)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 360)
                                    .clipped()
                                    .onTapGesture { lightbox = FluxLightboxPayload(urls: [first], initialIndex: 0) }
                            }

                            LinearGradient(
                                colors: [Color.clear, Color.black.opacity(0.72)],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                            .frame(height: 140)
                            .allowsHitTesting(false)

                            HStack(alignment: .bottom) {
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack(spacing: 6) {
                                        Text(chat.title)
                                            .font(.title2.bold())
                                            .foregroundStyle(.white)
                                        if chat.isVerified { FluxVerifiedBadgeView(size: 16) }
                                        FluxBadgeView(userId: chat.peerUserId, displayName: chat.title, size: 19, palette: palette)
                                    }
                                    Text(profileSubtitle)
                                        .font(.caption)
                                        .foregroundStyle(Color.white.opacity(0.86))
                                }
                                Spacer()
                                Button {
                                    withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                                        isHeroExpanded = false
                                    }
                                } label: {
                                    Text("Свернуть")
                                        .font(.caption.bold())
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(Color.black.opacity(0.45), in: Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                            .padding(.horizontal, 16)
                            .padding(.bottom, 14)
                        }
                    } else {
                        VStack(spacing: 12) {
                            FluxAvatarView(
                                urlString: heroPhoto,
                                initials: chat.initials,
                                size: 108,
                                palette: palette,
                                isOnline: chat.isBot ? false : chat.isOnline,
                                isSavedMessages: chat.isSaved
                            )
                            .onTapGesture {
                                if hasPhoto {
                                    withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                                        isHeroExpanded = true
                                    }
                                }
                            }

                            VStack(spacing: 4) {
                                HStack(spacing: 6) {
                                    Text(chat.title)
                                        .font(.title2.bold())
                                    if chat.isVerified { FluxVerifiedBadgeView(size: 16) }
                                    FluxBadgeView(userId: chat.peerUserId, displayName: chat.title, size: 19, palette: palette)
                                }
                                if FluxBadgeStore.shared.isUserBanned(chat.peerUserId) {
                                    Label("Заблокирован в Flux", systemImage: "hand.raised.fill")
                                        .font(.caption.bold())
                                        .foregroundStyle(.red)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 3)
                                        .background(Color.red.opacity(0.14), in: Capsule())
                                }
                                if let u = peerUser, !u.username.isEmpty {
                                    Button {
                                        showProfileQrSheet = true
                                    } label: {
                                        HStack(spacing: 4) {
                                            Text("@\(u.username)")
                                                .font(.subheadline)
                                                .foregroundStyle(palette.primary)
                                            Image(systemName: "qrcode")
                                                .font(.caption)
                                                .foregroundStyle(palette.primary)
                                        }
                                    }
                                    .buttonStyle(.plain)
                                }
                                Text(profileSubtitle)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .padding(.horizontal, 16)
                        }
                        .padding(.top, 16)
                    }

                    // Quick Action Buttons (clean: no admin clutter in public profile!)
                    HStack(spacing: 12) {
                        if let uid = chat.peerUserId, !chat.isGroup && !chat.isChannel {
                            if chat.id == 0 {
                                profileActionPill(icon: "message.fill", title: "Написать") {
                                    Task {
                                        if let cid = await maxClient.openOrCreateDialog(userId: uid) {
                                            let opened = maxClient.chats.first(where: { $0.id == cid }) ?? FluxChatItem(
                                                id: cid,
                                                title: chat.title,
                                                lastMessage: "",
                                                lastTimestamp: 0,
                                                unreadCount: 0,
                                                isPinned: false,
                                                isMuted: false,
                                                isGroup: false,
                                                isChannel: false,
                                                isBot: chat.isBot,
                                                isSaved: false,
                                                isLastOutgoing: false,
                                                isLastRead: true,
                                                typingText: nil,
                                                avatarUrl: chat.avatarUrl,
                                                peerUserId: uid,
                                                isOnline: chat.isBot ? false : chat.isOnline,
                                                isVerified: chat.isVerified,
                                                memberCount: 0
                                            )
                                            dismiss()
                                            onOpenChat?(opened)
                                        }
                                    }
                                }
                            }
                            profileActionPill(icon: "phone.fill", title: "Звонок") {
                                dismiss()
                                Task { await maxClient.startCall(userId: uid, peerName: chat.title, isVideo: false) }
                            }
                            profileActionPill(icon: "video.fill", title: "Видео") {
                                dismiss()
                                Task { await maxClient.startCall(userId: uid, peerName: chat.title, isVideo: true) }
                            }
                        }
                        if chat.id != 0 {
                            profileActionPill(icon: liveChat.isMuted ? "bell.fill" : "bell.slash.fill", title: liveChat.isMuted ? "Вкл. звук" : "Без звука") {
                                maxClient.toggleMute(chatId: chat.id, muted: !liveChat.isMuted)
                            }
                        }
                        if let uid = chat.peerUserId, !chat.isGroup && !chat.isChannel {
                            profileActionPill(icon: isBlocked ? "hand.raised.slash.fill" : "hand.raised.fill", title: isBlocked ? "Разблок." : "Блок", destructive: !isBlocked) {
                                isBlocked.toggle()
                                maxClient.blockUser(userId: uid, block: isBlocked)
                            }
                        }
                    }
                    .padding(.horizontal, 16)

                    // Dedicated Administration entry card — visible ONLY to admins/owners
                    if liveChat.isAdmin && (liveChat.isGroup || liveChat.isChannel) {
                        Button {
                            showAdminSheet = true
                        } label: {
                            HStack(spacing: 12) {
                                ZStack {
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(palette.primary.opacity(0.16))
                                        .frame(width: 40, height: 40)
                                    Image(systemName: "shield.lefthalf.filled")
                                        .font(.system(size: 18, weight: .semibold))
                                        .foregroundStyle(palette.primary)
                                }
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Администрирование")
                                        .font(.subheadline.bold())
                                        .foregroundStyle(.primary)
                                    Text(liveChat.isChannel ? "Управление каналом, подписчиками и правами" : "Настройки группы, участники, заявки и бан-лист")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(1)
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.caption.bold())
                                    .foregroundStyle(.secondary)
                            }
                            .padding(14)
                            .fluxCard(cornerRadius: 18)
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 16)
                    }

                    // Info Card (Bio / Phone / Invite Link / Chat Actions)
                    VStack(alignment: .leading, spacing: 12) {
                        if let u = peerUser, !u.phone.isEmpty {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(u.phone).font(.body)
                                Text("Телефон").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        if let u = peerUser, !u.bio.isEmpty {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(u.bio).font(.body)
                                Text("О себе").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        if (liveChat.isGroup || liveChat.isChannel) && !liveChat.chatDescription.isEmpty {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(liveChat.chatDescription).font(.body)
                                Text("Описание").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        if !liveChat.inviteLink.isEmpty {
                            HStack(spacing: 12) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(liveChat.inviteLink)
                                        .font(.caption.monospaced())
                                        .foregroundStyle(palette.primary)
                                        .lineLimit(1)
                                    Text("Ссылка")
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Button {
                                    UIPasteboard.general.string = liveChat.inviteLink
                                } label: {
                                    Image(systemName: "doc.on.doc")
                                        .foregroundStyle(palette.primary)
                                }
                                if let url = URL(string: liveChat.inviteLink) {
                                    ShareLink(item: url) {
                                        Image(systemName: "square.and.arrow.up")
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                            }
                        }
                        if chat.id != 0 {
                            Divider()
                            HStack(spacing: 12) {
                                Button {
                                    maxClient.toggleArchive(chatId: chat.id, archived: !chat.isArchived)
                                    dismiss()
                                } label: {
                                    Label(chat.isArchived ? "Из архива" : "В архив", systemImage: "archivebox")
                                        .font(.caption.bold())
                                        .foregroundStyle(palette.primary)
                                }
                                Spacer()
                                Button(role: .destructive) {
                                    maxClient.clearChatHistory(chatId: chat.id, forAll: false)
                                    dismiss()
                                } label: {
                                    Label("Очистить", systemImage: "xmark.bin.fill")
                                        .font(.caption.bold())
                                }
                                if liveChat.isChannel && !liveChat.isSubscribed {
                                    Button {
                                        Task { _ = await maxClient.subscribeToChannel(chatId: liveChat.id, inviteLink: liveChat.inviteLink) }
                                    } label: {
                                        Label("Подписаться", systemImage: "plus.circle.fill")
                                            .font(.caption.bold())
                                            .foregroundStyle(palette.primary)
                                    }
                                } else {
                                    Button(role: .destructive) {
                                        if liveChat.isChannel {
                                            Task { _ = await maxClient.unsubscribeFromChannel(chatId: liveChat.id) }
                                        } else if liveChat.isGroup {
                                            maxClient.leaveChat(chatId: liveChat.id)
                                            dismiss()
                                        } else {
                                            maxClient.deleteChat(chatId: liveChat.id)
                                            dismiss()
                                        }
                                    } label: {
                                        Label(
                                            liveChat.isChannel ? "Отписаться" : (liveChat.isGroup ? "Покинуть" : "Удалить"),
                                            systemImage: (liveChat.isGroup || liveChat.isChannel) ? "rectangle.portrait.and.arrow.right" : "trash"
                                        )
                                        .font(.caption.bold())
                                    }
                                }
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .fluxCard(cornerRadius: 18)
                    .padding(.horizontal, 16)

                    // Unified Profile Tabs:
                    // Tab 0 EVERYWHERE = "Медиа" (Фото и видео + Документы)
                    // Tab 1 in Groups ONLY = "Участники" (read-only clean list)
                    // Tab 1 in Users (non-bot) = "Публикации" (local story archive)
                    // Channels: NO "Участники" tab in general profile!
                    // Tab 2 = "Аудио"
                    Picker("", selection: $selectedTab) {
                        Text("Медиа").tag(0)
                        if liveChat.isGroup && !liveChat.isChannel {
                            Text("Участники").tag(1)
                        } else if showPublicationsTab {
                            Text("Публикации").tag(1)
                        }
                        Text("Аудио").tag(2)
                    }
                    .pickerStyle(.segmented)
                    .padding(.horizontal, 16)

                    sharedTabContent
                        .padding(.horizontal, 16)
                        .padding(.bottom, 24)
                }
            }
            .background(Color(.systemGroupedBackground).ignoresSafeArea())
            .navigationTitle("Информация")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        showProfileQrSheet = true
                    } label: {
                        Image(systemName: "qrcode")
                            .foregroundStyle(palette.primary)
                    }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                        .foregroundStyle(palette.primary)
                }
            }
            .sheet(isPresented: $showAdminSheet) {
                adminPanelSheet
            }
            .sheet(isPresented: $showProfileQrSheet) {
                NavigationStack {
                    VStack(spacing: 18) {
                        Spacer(minLength: 8)
                        FluxQrCodeImage(content: profileQrUrl, size: 220)
                            .shadow(color: Color.black.opacity(0.14), radius: 14, x: 0, y: 6)
                        VStack(spacing: 4) {
                            Text(chat.title)
                                .font(.title3.bold())
                            Text(profileQrUrl)
                                .font(.subheadline)
                                .foregroundStyle(palette.primary)
                                .multilineTextAlignment(.center)
                        }
                        HStack(spacing: 12) {
                            Button {
                                UIPasteboard.general.string = profileQrUrl
                                showProfileQrSheet = false
                            } label: {
                                Label("Скопировать", systemImage: "doc.on.doc")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                    .foregroundStyle(.white)
                            }
                            .buttonStyle(.plain)

                            ShareLink(item: profileQrUrl) {
                                Label("Поделиться", systemImage: "square.and.arrow.up")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                                    .background(palette.primary.opacity(0.14), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                    .foregroundStyle(palette.primary)
                            }
                        }
                        .padding(.horizontal, 20)
                        Spacer()
                    }
                    .padding()
                    .navigationTitle("QR-код")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Готово") { showProfileQrSheet = false }
                        }
                    }
                }
                .presentationDetents([.medium])
            }
            .fullScreenCover(item: $lightbox) { payload in
                FluxPhotoLightboxSheet(urls: payload.urls, initialIndex: payload.initialIndex)
            }
            .fullScreenCover(isPresented: Binding(
                get: { viewingArchivedStoryIndex != nil },
                set: { if !$0 { viewingArchivedStoryIndex = nil } }
            )) {
                let pubs = userArchivedStories
                if let idx = viewingArchivedStoryIndex, pubs.indices.contains(idx) {
                    let story = pubs[idx]
                    FluxStoryViewerSheet(
                        story: story,
                        palette: palette,
                        storyIndex: idx,
                        totalStories: pubs.count,
                        isOwnStory: false,
                        onMarkViewed: {},
                        onPrev: idx > 0 ? { viewingArchivedStoryIndex = idx - 1 } : nil,
                        onNext: idx < pubs.count - 1 ? { viewingArchivedStoryIndex = idx + 1 } : nil,
                        onDelete: {
                            maxClient.deleteArchivedStory(storyId: story.id)
                            viewingArchivedStoryIndex = nil
                        }
                    )
                }
            }
            .sheet(isPresented: $showEditChatSheet) {
                NavigationStack {
                    Form {
                        Section("Название") {
                            TextField("Название чата", text: $editTitle)
                        }
                        Section("Описание") {
                            TextField("Описание чата", text: $editDescription, axis: .vertical)
                                .lineLimit(2...5)
                        }
                    }
                    .navigationTitle(chat.isChannel ? "Редактировать канал" : "Редактировать группу")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarLeading) {
                            Button("Отмена") { showEditChatSheet = false }
                        }
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Сохранить") {
                                maxClient.updateChatDetails(chatId: chat.id, title: editTitle, description: editDescription)
                                showEditChatSheet = false
                            }
                            .disabled(editTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                            .foregroundStyle(palette.primary)
                        }
                    }
                }
                .presentationDetents([.medium])
            }
            .sheet(isPresented: $showAddMemberSheet) {
                NavigationStack {
                    let existingIds = Set(members.map(\.user.id))
                    let candidates = maxClient.contacts.filter { !existingIds.contains($0.id) }
                    Group {
                        if candidates.isEmpty {
                            Text("Все ваши контакты уже в этом чате")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .padding(24)
                        } else {
                            List(candidates) { contact in
                                Button {
                                    maxClient.addChatMember(chatId: chat.id, userId: contact.id)
                                    showAddMemberSheet = false
                                    Task {
                                        try? await Task.sleep(nanoseconds: 600_000_000)
                                        members = await maxClient.loadChatMembers(chat.id)
                                    }
                                } label: {
                                    HStack(spacing: 12) {
                                        FluxAvatarView(
                                            urlString: contact.avatarUrl,
                                            initials: String(contact.fullName.prefix(1)),
                                            size: 38,
                                            palette: palette,
                                            isOnline: contact.isBot ? false : contact.isOnline
                                        )
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(contact.fullName).font(.subheadline.bold()).foregroundStyle(.primary)
                                            if !contact.username.isEmpty {
                                                Text("@\(contact.username)").font(.caption).foregroundStyle(palette.primary)
                                            }
                                        }
                                        Spacer()
                                        Image(systemName: "plus.circle.fill")
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                            }
                        }
                    }
                    .navigationTitle("Добавить участника")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Закрыть") { showAddMemberSheet = false }
                        }
                    }
                }
                .presentationDetents([.medium, .large])
            }
            .sheet(item: $editingAdminMember) { targetMember in
                FluxAdminPermissionsSheet(
                    member: targetMember,
                    isChannel: liveChat.isChannel,
                    palette: palette,
                    onSave: { isAdmin, perms in
                        _ = await maxClient.updateChatMemberAdminPermissions(
                            chatId: chat.id,
                            userId: targetMember.user.id,
                            isAdmin: isAdmin,
                            permissions: perms
                        )
                        members = await maxClient.loadChatMembers(chat.id)
                    }
                )
                .presentationDetents([.medium, .large])
            }
            .sheet(isPresented: $showJoinRequestsSheet) {
                FluxChatJoinRequestsSheet(
                    chatId: chat.id,
                    palette: palette,
                    onLoadRequests: {
                        await maxClient.fetchChatJoinRequests(chat.id)
                    },
                    onHandleRequest: { uid, approve in
                        let ok = await maxClient.handleChatJoinRequest(chatId: chat.id, userId: uid, approve: approve)
                        if approve {
                            members = await maxClient.loadChatMembers(chat.id)
                        }
                        return ok
                    }
                )
                .presentationDetents([.medium, .large])
            }
            .sheet(isPresented: $showBanListSheet) {
                FluxChatBanListSheet(
                    chatId: chat.id,
                    palette: palette,
                    onLoadBanned: {
                        await maxClient.fetchChatBannedMembers(chat.id)
                    },
                    onUnbanUser: { uid in
                        await maxClient.banChatMember(chatId: chat.id, userId: uid, ban: false)
                    }
                )
                .presentationDetents([.medium, .large])
            }
            .task {
                if let uid = chat.peerUserId {
                    let urls = await maxClient.fetchUserProfilePhotos(userId: uid)
                    if !urls.isEmpty { photoUrls = urls }
                }
                if chat.id != 0 {
                    maxClient.refreshChatInfo(chatId: chat.id)
                    if chat.isGroup || (chat.isChannel && liveChat.isAdmin) {
                        members = await maxClient.loadChatMembers(chat.id)
                    }
                    isLoadingMedia = true
                    async let photosTask = maxClient.fetchChatMedia(chatId: chat.id, attachType: "PHOTO")
                    async let videosTask = maxClient.fetchChatMedia(chatId: chat.id, attachType: "VIDEO")
                    sharedPhotos = await photosTask
                    sharedVideos = await videosTask
                    isLoadingMedia = false
                }
            }
            .onChange(of: selectedTab) { tab in
                guard chat.id != 0 else { return }
                Task {
                    if tab == 2 && sharedAudio.isEmpty {
                        sharedAudio = await maxClient.fetchChatMedia(chatId: chat.id, attachType: "AUDIO")
                    } else if tab == 1 && liveChat.isGroup && members.isEmpty {
                        members = await maxClient.loadChatMembers(chat.id)
                    }
                }
            }
            .onChange(of: mediaSubTab) { sub in
                guard chat.id != 0 else { return }
                if sub == 1 && sharedFiles.isEmpty {
                    Task {
                        sharedFiles = await maxClient.fetchChatMedia(chatId: chat.id, attachType: "FILE")
                    }
                }
            }
        }
    }

    private func profileActionPill(icon: String, title: String, destructive: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 19, weight: .medium))
                Text(title)
                    .font(.caption2.weight(.semibold))
                    .lineLimit(1)
            }
            .foregroundStyle(destructive ? Color.red : palette.primary)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 13)
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(Color.primary.opacity(0.10), lineWidth: 0.8)
            )
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private var adminPanelSheet: some View {
        NavigationStack {
            List {
                Section("Основные настройки") {
                    Button {
                        showAdminSheet = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            editTitle = liveChat.title
                            editDescription = liveChat.chatDescription
                            showEditChatSheet = true
                        }
                    } label: {
                        Label(liveChat.isChannel ? "Редактировать канал" : "Редактировать группу", systemImage: "pencil")
                    }

                    Button {
                        maxClient.revokeChatInviteLink(chatId: liveChat.id)
                    } label: {
                        Label(
                            liveChat.inviteLink.isEmpty ? "Создать пригласительную ссылку" : "Обновить пригласительную ссылку",
                            systemImage: "arrow.triangle.2.circlepath"
                        )
                    }

                    Button {
                        showAdminSheet = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            showJoinRequestsSheet = true
                        }
                    } label: {
                        Label("Заявки на вступление", systemImage: "person.badge.clock")
                    }

                    Button {
                        showAdminSheet = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            showBanListSheet = true
                        }
                    } label: {
                        Label("Чёрный список", systemImage: "hand.raised.fill")
                            .foregroundStyle(.red)
                    }

                    Button {
                        showAdminSheet = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            showAddMemberSheet = true
                        }
                    } label: {
                        Label(liveChat.isChannel ? "Добавить подписчика" : "Добавить участника", systemImage: "person.badge.plus")
                    }
                }

                Section(liveChat.isChannel ? "Подписчики и администраторы (\(members.count))" : "Участники и права (\(members.count))") {
                    if members.isEmpty {
                        Text("Список пуст")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(members) { m in
                            let roleInfo = memberRoleDisplay(m)
                            let isOwnerRole = m.role.uppercased() == "OWNER" || m.role.uppercased() == "CREATOR"
                            HStack(spacing: 12) {
                                FluxAvatarView(
                                    urlString: m.user.avatarUrl,
                                    initials: String(m.user.fullName.prefix(1)),
                                    size: 38,
                                    palette: palette,
                                    isOnline: m.user.isBot ? false : m.user.isOnline
                                )
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(m.user.fullName)
                                        .font(.subheadline.bold())
                                    Text(roleInfo.label)
                                        .font(.caption2.weight(roleInfo.isElevated ? .semibold : .regular))
                                        .foregroundStyle(roleInfo.isElevated ? palette.primary : .secondary)
                                }
                                Spacer()
                                if m.user.id != maxClient.me.id && !isOwnerRole {
                                    Menu {
                                        Button {
                                            showAdminSheet = false
                                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                                                editingAdminMember = m
                                            }
                                        } label: {
                                            Label("Настроить права админа", systemImage: "slider.horizontal.3")
                                        }
                                        Button {
                                            let makeAdmin = !m.isAdmin
                                            maxClient.setChatMemberAdmin(chatId: chat.id, userId: m.user.id, makeAdmin: makeAdmin)
                                            Task {
                                                try? await Task.sleep(nanoseconds: 550_000_000)
                                                members = await maxClient.loadChatMembers(chat.id)
                                            }
                                        } label: {
                                            Label(
                                                m.isAdmin ? "Снять с админов" : "Назначить админом",
                                                systemImage: m.isAdmin ? "person.badge.minus" : "crown.fill"
                                            )
                                        }
                                        Button(role: .destructive) {
                                            Task {
                                                _ = await maxClient.banChatMember(chatId: chat.id, userId: m.user.id, ban: true)
                                                members.removeAll { $0.user.id == m.user.id }
                                            }
                                        } label: {
                                            Label("Заблокировать", systemImage: "hand.raised.fill")
                                        }
                                        Button(role: .destructive) {
                                            maxClient.removeChatMember(chatId: chat.id, userId: m.user.id)
                                            members.removeAll { $0.user.id == m.user.id }
                                        } label: {
                                            Label("Удалить из чата", systemImage: "person.fill.xmark")
                                        }
                                    } label: {
                                        Image(systemName: "ellipsis.circle")
                                            .font(.title3)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("Администрирование")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { showAdminSheet = false }
                        .foregroundStyle(palette.primary)
                }
            }
            .task {
                if members.isEmpty {
                    members = await maxClient.loadChatMembers(chat.id)
                }
            }
        }
    }

    @ViewBuilder
    private var sharedTabContent: some View {
        if selectedTab == 0 {
            // Unified "Медиа" tab (Фото и видео + Документы)
            VStack(spacing: 12) {
                HStack(spacing: 8) {
                    Button {
                        mediaSubTab = 0
                    } label: {
                        Text("Фото и видео")
                            .font(.caption.bold())
                            .padding(.horizontal, 14)
                            .padding(.vertical, 7)
                            .background(mediaSubTab == 0 ? palette.primary : Color.secondary.opacity(0.14), in: Capsule())
                            .foregroundStyle(mediaSubTab == 0 ? .white : .primary)
                    }
                    .buttonStyle(.plain)

                    Button {
                        mediaSubTab = 1
                    } label: {
                        Text("Документы")
                            .font(.caption.bold())
                            .padding(.horizontal, 14)
                            .padding(.vertical, 7)
                            .background(mediaSubTab == 1 ? palette.primary : Color.secondary.opacity(0.14), in: Capsule())
                            .foregroundStyle(mediaSubTab == 1 ? .white : .primary)
                    }
                    .buttonStyle(.plain)

                    Spacer()
                }

                if mediaSubTab == 0 {
                    let combined = (sharedPhotos + sharedVideos).sorted { $0.timestampSec > $1.timestampSec }
                    if isLoadingMedia && combined.isEmpty {
                        ProgressView().padding(24)
                    } else if combined.isEmpty {
                        Text("Нет фото и видео").font(.caption).foregroundStyle(.secondary).padding(24)
                    } else {
                        let photoUrlsOnly = sharedPhotos.compactMap { $0.url ?? $0.thumbUrl }.filter { !$0.isEmpty }
                        LazyVGrid(columns: [GridItem(.flexible(), spacing: 4), GridItem(.flexible(), spacing: 4), GridItem(.flexible(), spacing: 4)], spacing: 4) {
                            ForEach(combined) { item in
                                let isVideo = sharedVideos.contains(where: { $0.id == item.id })
                                ZStack {
                                    FluxRemoteImageView(urlString: item.thumbUrl ?? item.url, contentMode: .fill)
                                        .frame(height: 108)
                                        .clipped()
                                    if isVideo {
                                        Image(systemName: "play.circle.fill")
                                            .font(.title2)
                                            .foregroundStyle(.white.opacity(0.9))
                                    }
                                }
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                                .onTapGesture {
                                    if !isVideo, let target = item.url ?? item.thumbUrl,
                                       let idx = photoUrlsOnly.firstIndex(of: target) {
                                        lightbox = FluxLightboxPayload(urls: photoUrlsOnly, initialIndex: idx)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if sharedFiles.isEmpty {
                        Text("Нет документов").font(.caption).foregroundStyle(.secondary).padding(24)
                    } else {
                        VStack(spacing: 8) {
                            ForEach(sharedFiles) { item in
                                HStack(spacing: 12) {
                                    Image(systemName: "doc.fill").foregroundStyle(palette.primary)
                                    Text(item.title.isEmpty ? "Документ" : item.title).font(.subheadline).lineLimit(1)
                                    Spacer()
                                    Text(formatUnixTime(item.timestampSec)).font(.caption2).foregroundStyle(.secondary)
                                }
                                .padding(12)
                                .fluxCard(cornerRadius: 14)
                            }
                        }
                    }
                }
            }
        } else if selectedTab == 1 && liveChat.isGroup && !liveChat.isChannel {
            // Clean read-only group Members list with Russian roles
            if members.isEmpty {
                Text("Нет участников").font(.caption).foregroundStyle(.secondary).padding(24)
            } else {
                VStack(spacing: 8) {
                    ForEach(members) { m in
                        let roleInfo = memberRoleDisplay(m)
                        HStack(spacing: 12) {
                            FluxAvatarView(
                                urlString: m.user.avatarUrl,
                                initials: String(m.user.fullName.prefix(1)),
                                size: 40,
                                palette: palette,
                                isOnline: m.user.isBot ? false : m.user.isOnline
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                Text(m.user.fullName).font(.subheadline.bold())
                                Text(roleInfo.label)
                                    .font(.caption2.weight(roleInfo.isElevated ? .semibold : .regular))
                                    .foregroundStyle(roleInfo.isElevated ? palette.primary : .secondary)
                            }
                            Spacer()
                        }
                        .padding(12)
                        .fluxCard(cornerRadius: 14)
                    }
                }
            }
        } else if selectedTab == 1 && showPublicationsTab {
            // User "Публикации" tab (locally archived stories)
            let pubs = userArchivedStories
            if pubs.isEmpty {
                VStack(spacing: 6) {
                    Image(systemName: "photo.stack")
                        .font(.title2)
                        .foregroundStyle(.secondary)
                    Text("Публикаций пока нет")
                        .font(.subheadline.bold())
                    Text("Истории сохраняются локально за 5 минут до истечения срока, пока включён архив в настройках приватности.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(24)
            } else {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 6), GridItem(.flexible(), spacing: 6), GridItem(.flexible(), spacing: 6)], spacing: 6) {
                    ForEach(Array(pubs.enumerated()), id: \.element.id) { idx, st in
                        ZStack(alignment: .bottomLeading) {
                            if let localPath = st.localPath, let uiImg = UIImage(contentsOfFile: localPath) {
                                Image(uiImage: uiImg)
                                    .resizable()
                                    .scaledToFill()
                                    .frame(height: 148)
                                    .clipped()
                            } else {
                                FluxRemoteImageView(urlString: st.mediaUrl, contentMode: .fill)
                                    .frame(height: 148)
                                    .clipped()
                            }

                            LinearGradient(
                                colors: [Color.clear, Color.black.opacity(0.65)],
                                startPoint: .center,
                                endPoint: .bottom
                            )

                            HStack(spacing: 4) {
                                if st.isVideo {
                                    Image(systemName: "play.fill")
                                        .font(.caption2)
                                        .foregroundStyle(.white)
                                }
                                Text(formatUnixTime(st.createdAtSec))
                                    .font(.caption2.bold())
                                    .foregroundStyle(.white)
                                    .lineLimit(1)
                            }
                            .padding(6)
                        }
                        .frame(height: 148)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .onTapGesture {
                            viewingArchivedStoryIndex = idx
                        }
                    }
                }
            }
        } else {
            // Audio tab
            if sharedAudio.isEmpty {
                Text("Нет общих аудио").font(.caption).foregroundStyle(.secondary).padding(24)
            } else {
                VStack(spacing: 8) {
                    ForEach(sharedAudio) { item in
                        HStack(spacing: 12) {
                            Image(systemName: "waveform").foregroundStyle(palette.primary)
                            Text(item.title.isEmpty ? "Голосовое сообщение" : item.title).font(.subheadline).lineLimit(1)
                            Spacer()
                            Text(formatUnixTime(item.timestampSec)).font(.caption2).foregroundStyle(.secondary)
                        }
                        .padding(12)
                        .fluxCard(cornerRadius: 14)
                    }
                }
            }
        }
    }
}

// MARK: - Edit History Sheet (iOS Parity)

private struct FluxEditHistorySheet: View {
    @Environment(\.dismiss) private var dismiss
    let msg: FluxMessageItem
    let palette: FluxPalette

    private func formatEditTimestamp(_ ms: Int64) -> String {
        guard ms > 0 else { return "" }
        let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000.0)
        let f = DateFormatter()
        f.dateFormat = "dd.MM HH:mm"
        return f.string(from: date)
    }

    var body: some View {
        NavigationStack {
            List {
                Section("Текущая версия") {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(msg.text.isEmpty ? (msg.mediaLabel ?? "Вложение") : msg.text)
                            .font(.body)
                        Text(formatUnixTime(msg.date))
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.vertical, 4)
                }

                Section("Предыдущие версии (\(msg.editHistory.count))") {
                    if msg.editHistory.isEmpty {
                        Text("История прошлых версий этого сообщения не сохранилась (сообщение изменено до включения режима изменений).")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(msg.editHistory.reversed()) { ver in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(ver.text)
                                    .font(.body)
                                Text(formatEditTimestamp(ver.timestampMs))
                                    .font(.caption2)
                                    .foregroundStyle(palette.primary)
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }
            }
            .navigationTitle("История изменений")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                        .foregroundStyle(palette.primary)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

// MARK: - Fullscreen Video Player Sheet (iOS Parity — Proper Aspect Ratio + Speed/Seek/Loop)

private struct FluxAspectVideoPlayerRepresentable: UIViewControllerRepresentable {
    let player: AVPlayer
    let fillMode: Bool

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let vc = AVPlayerViewController()
        vc.player = player
        vc.showsPlaybackControls = true
        vc.allowsPictureInPicturePlayback = true
        vc.videoGravity = fillMode ? .resizeAspectFill : .resizeAspect
        return vc
    }

    func updateUIViewController(_ uiViewController: AVPlayerViewController, context: Context) {
        if uiViewController.player !== player {
            uiViewController.player = player
        }
        let targetGravity: AVLayerVideoGravity = fillMode ? .resizeAspectFill : .resizeAspect
        if uiViewController.videoGravity != targetGravity {
            uiViewController.videoGravity = targetGravity
        }
    }
}

private struct FluxVideoPlayerSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let msg: FluxMessageItem
    let palette: FluxPalette

    @ObservedObject private var downloadManager = FluxMediaDownloadManager.shared
    @State private var player: AVPlayer? = nil
    @State private var errorText: String? = nil
    @State private var isLoading = true
    @State private var playbackSpeed: Float = 1.0
    @State private var isMuted: Bool = false
    @State private var isLooping: Bool = false
    @State private var fillCrop: Bool = false
    @State private var showControlsBar: Bool = true
    @State private var endObserver: NSObjectProtocol? = nil

    private let speedOptions: [Float] = [0.5, 0.75, 1.0, 1.25, 1.5, 2.0]

    private func speedLabel(_ speed: Float) -> String {
        if abs(speed - 1.0) < 0.01 { return "1x" }
        if abs(speed - 2.0) < 0.01 { return "2x" }
        if abs(speed - 0.5) < 0.01 { return "0.5x" }
        if abs(speed - 1.5) < 0.01 { return "1.5x" }
        return String(format: "%.2gx", speed)
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            if let player {
                FluxAspectVideoPlayerRepresentable(player: player, fillMode: fillCrop)
                    .ignoresSafeArea()
            } else if isLoading {
                let dlState = downloadManager.state(for: msg.id)
                VStack(spacing: 12) {
                    FluxTelegramDownloadBadge(
                        progress: dlState,
                        isBusy: dlState?.isDownloading != true,
                        isReady: false,
                        isPlaying: false,
                        size: 64,
                        backgroundColor: Color.white.opacity(0.16),
                        foregroundColor: .white,
                        showStatusPill: true,
                        onCancel: {
                            downloadManager.cancel(messageId: msg.id)
                            dismiss()
                        }
                    )
                    if dlState?.statusText == nil {
                        Text("Загрузка видео…")
                            .font(.caption)
                            .foregroundStyle(.white.opacity(0.8))
                    }
                }
            } else {
                VStack(spacing: 12) {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.largeTitle)
                        .foregroundStyle(.orange)
                    Text(errorText ?? "Не удалось воспроизвести видео")
                        .font(.subheadline)
                        .foregroundStyle(.white)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)
                }
            }

            VStack(spacing: 0) {
                // Top Bar: Pro Player Tools + Close
                HStack(spacing: 10) {
                    if player != nil {
                        Button {
                            withAnimation(.easeInOut(duration: 0.18)) {
                                showControlsBar.toggle()
                            }
                        } label: {
                            HStack(spacing: 5) {
                                Image(systemName: "speedometer")
                                    .font(.caption.bold())
                                Text(speedLabel(playbackSpeed))
                                    .font(.caption.bold().monospacedDigit())
                            }
                            .foregroundStyle(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(Color.black.opacity(0.62), in: Capsule())
                        }
                        .buttonStyle(.plain)

                        Button {
                            fillCrop.toggle()
                        } label: {
                            Image(systemName: fillCrop ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right")
                                .font(.subheadline.bold())
                                .foregroundStyle(.white)
                                .frame(width: 38, height: 38)
                                .background(Color.black.opacity(0.62), in: Circle())
                        }
                        .buttonStyle(.plain)

                        Button {
                            isMuted.toggle()
                            player?.isMuted = isMuted
                        } label: {
                            Image(systemName: isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                                .font(.subheadline.bold())
                                .foregroundStyle(.white)
                                .frame(width: 38, height: 38)
                                .background(Color.black.opacity(0.62), in: Circle())
                        }
                        .buttonStyle(.plain)

                        Button {
                            isLooping.toggle()
                        } label: {
                            Image(systemName: "repeat")
                                .font(.subheadline.bold())
                                .foregroundStyle(isLooping ? palette.primary : .white)
                                .frame(width: 38, height: 38)
                                .background(
                                    isLooping ? Color.white.opacity(0.92) : Color.black.opacity(0.62),
                                    in: Circle()
                                )
                        }
                        .buttonStyle(.plain)
                    }

                    Spacer()

                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .frame(width: 40, height: 40)
                            .background(Color.black.opacity(0.62), in: Circle())
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 14)
                .padding(.horizontal, 16)

                // Speed & Quick ±10s Seek Pill Bar (Positioned neatly below top controls so AVPlayerViewController's bottom scrubber stays unobstructed)
                if let p = player, showControlsBar {
                    VStack(spacing: 8) {
                        HStack(spacing: 8) {
                            Button {
                                seekBy(seconds: -10, player: p)
                            } label: {
                                Label("-10с", systemImage: "gobackward.10")
                                    .font(.caption.bold())
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(Color.white.opacity(0.16), in: Capsule())
                            }
                            .buttonStyle(.plain)

                            Button {
                                seekBy(seconds: 10, player: p)
                            } label: {
                                Label("+10с", systemImage: "goforward.10")
                                    .font(.caption.bold())
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(Color.white.opacity(0.16), in: Capsule())
                            }
                            .buttonStyle(.plain)

                            Spacer()

                            Text(fillCrop ? "Заполнение" : "Оригинал")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.white.opacity(0.75))
                        }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(speedOptions, id: \.self) { sp in
                                    let active = abs(playbackSpeed - sp) < 0.01
                                    Button {
                                        applySpeed(sp, player: p)
                                    } label: {
                                        Text(speedLabel(sp))
                                            .font(.caption.bold().monospacedDigit())
                                            .foregroundStyle(active ? .white : .white.opacity(0.85))
                                            .padding(.horizontal, 11)
                                            .padding(.vertical, 6)
                                            .background(
                                                active ? palette.primary : Color.white.opacity(0.15),
                                                in: Capsule()
                                            )
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(Color.black.opacity(0.58), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .padding(.horizontal, 16)
                    .padding(.top, 10)
                }

                Spacer()
            }
        }
        .task {
            await loadVideo()
        }
        .onDisappear {
            if let obs = endObserver {
                NotificationCenter.default.removeObserver(obs)
                endObserver = nil
            }
            player?.pause()
            player = nil
        }
    }

    private func applySpeed(_ speed: Float, player p: AVPlayer) {
        playbackSpeed = speed
        p.defaultRate = speed
        if p.timeControlStatus == .playing || p.rate > 0 {
            p.rate = speed
        }
    }

    private func seekBy(seconds delta: Double, player p: AVPlayer) {
        let cur = CMTimeGetSeconds(p.currentTime())
        let dur = p.currentItem.map { CMTimeGetSeconds($0.duration) } ?? 0
        var target = max(0, cur + delta)
        if dur.isFinite && dur > 0 {
            target = min(dur, target)
        }
        p.seek(to: CMTime(seconds: target, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
    }

    private func configurePlayer(_ p: AVPlayer) {
        p.isMuted = isMuted
        p.defaultRate = playbackSpeed
        if let obs = endObserver {
            NotificationCenter.default.removeObserver(obs)
            endObserver = nil
        }
        if let item = p.currentItem {
            endObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: item,
                queue: .main
            ) { _ in
                if isLooping {
                    p.seek(to: .zero)
                    p.playImmediately(atRate: playbackSpeed)
                }
            }
        }
        player = p
        isLoading = false
        p.playImmediately(atRate: playbackSpeed)
    }

    private func loadVideo() async {
        isLoading = true
        errorText = nil
        if let local = msg.videoLocalPath, !local.isEmpty, FileManager.default.fileExists(atPath: local) {
            let p = AVPlayer(url: URL(fileURLWithPath: local))
            configurePlayer(p)
            return
        }

        var remoteUrl = msg.videoUrl ?? ""
        if remoteUrl.isEmpty || !remoteUrl.hasPrefix("http") {
            if let resolved = await maxClient.resolveVideoUrl(
                chatId: msg.chatId,
                messageId: msg.id,
                videoId: msg.videoId,
                token: msg.videoToken
            ), !resolved.isEmpty {
                remoteUrl = resolved
            }
        }

        guard !remoteUrl.isEmpty else {
            isLoading = false
            errorText = "Ссылка на видео недоступна"
            return
        }

        let urlToLoad = remoteUrl
        let cached = await FluxMediaDownloadManager.shared.startOrReuse(
            messageId: msg.id,
            totalHint: msg.fileSizeBytes
        ) { onProgress in
            await FluxMediaSession.shared.downloadToCacheFile(
                urlString: urlToLoad,
                cacheKey: "vid_\(msg.chatId)_\(msg.id)_\(msg.videoId)",
                fileExtension: "mp4",
                onProgress: onProgress
            )
        }
        if let cached {
            let p = AVPlayer(url: cached)
            configurePlayer(p)
        } else if Task.isCancelled {
            isLoading = false
        } else if let direct = URL(string: remoteUrl) {
            let p = AVPlayer(url: direct)
            configurePlayer(p)
        } else {
            isLoading = false
            errorText = "Некорректная ссылка на видео"
        }
    }
}

// MARK: - Sticker Pack Preview & Save/Remove Sheet (iOS Parity)

private struct FluxStickerPackPreviewSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let setId: Int64
    let palette: FluxPalette
    let onSendSticker: (FluxStickerItem) -> Void

    @State private var pack: FluxStickerSetItem? = nil
    @State private var isLoading = true
    @State private var isSaving = false

    private var isSavedInMyPacks: Bool {
        maxClient.stickerSets.contains(where: { $0.id == setId })
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                if isLoading {
                    Spacer()
                    ProgressView("Загрузка набора стикеров…")
                    Spacer()
                } else if let pack, !pack.stickers.isEmpty {
                    ScrollView {
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4), spacing: 12) {
                            ForEach(pack.stickers) { st in
                                Button {
                                    onSendSticker(st)
                                    dismiss()
                                } label: {
                                    if let u = st.url, u.hasPrefix("http"),
                                       !u.lowercased().hasSuffix(".json"), !u.lowercased().hasSuffix(".tgs") {
                                        FluxRemoteImageView(urlString: u, contentMode: .fit, placeholderColor: .clear)
                                            .frame(width: 74, height: 74)
                                    } else {
                                        Text(st.emoji.isEmpty ? "🙂" : st.emoji)
                                            .font(.system(size: 42))
                                            .frame(width: 74, height: 74)
                                    }
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 8)
                    }

                    Button {
                        isSaving = true
                        Task {
                            if isSavedInMyPacks {
                                _ = await maxClient.removeStickerSet(setId)
                            } else {
                                _ = await maxClient.addStickerSet(setId)
                            }
                            isSaving = false
                        }
                    } label: {
                        HStack(spacing: 8) {
                            if isSaving {
                                ProgressView().tint(.white)
                            }
                            Image(systemName: isSavedInMyPacks ? "trash" : "plus.circle.fill")
                            Text(isSavedInMyPacks ? "Удалить набор" : "Добавить набор (\(pack.stickers.count))")
                                .font(.headline)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(isSavedInMyPacks ? Color.red : palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .foregroundStyle(.white)
                    }
                    .disabled(isSaving)
                    .padding(.horizontal, 16)
                    .padding(.bottom, 12)
                } else {
                    Spacer()
                    Text("Не удалось загрузить набор стикеров")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    Spacer()
                }
            }
            .navigationTitle(pack?.title.isEmpty == false ? (pack?.title ?? "Стикеры") : "Набор стикеров")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Закрыть") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .task {
            isLoading = true
            if let cached = maxClient.stickerSets.first(where: { $0.id == setId }) {
                pack = cached
                isLoading = false
            }
            if let fetched = await maxClient.fetchStickerSetById(setId) {
                pack = fetched
            }
            isLoading = false
        }
    }
}

// MARK: - Channel Post Comments Sheet (iOS Parity)

private struct FluxChannelCommentsSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let channelChatId: Int64
    let postMessage: FluxMessageItem
    let palette: FluxPalette

    @State private var threadChatId: Int64 = 0
    @State private var comments: [FluxMessageItem] = []
    @State private var isLoading = true
    @State private var commentText = ""
    @State private var isSending = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // Original post header snippet
                VStack(alignment: .leading, spacing: 4) {
                    Text(postMessage.text.isEmpty ? (postMessage.mediaLabel ?? "Пост канала") : postMessage.text)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(3)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(Color(.secondarySystemBackground))

                if isLoading {
                    Spacer()
                    ProgressView("Загрузка комментариев…")
                    Spacer()
                } else if comments.isEmpty {
                    Spacer()
                    VStack(spacing: 8) {
                        Image(systemName: "bubble.left.and.bubble.right")
                            .font(.largeTitle)
                            .foregroundStyle(.secondary)
                        Text("Комментариев пока нет")
                            .font(.subheadline.bold())
                        Text("Напишите первый комментарий ниже")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 10) {
                            ForEach(comments) { c in
                                HStack(alignment: .top, spacing: 10) {
                                    FluxAvatarView(
                                        urlString: c.senderAvatarUrl,
                                        initials: String((c.senderName.isEmpty ? "?" : c.senderName).prefix(1)),
                                        size: 32,
                                        palette: palette
                                    )
                                    VStack(alignment: .leading, spacing: 3) {
                                        HStack {
                                            Text(c.senderName.isEmpty ? "Участник" : c.senderName)
                                                .font(.caption.bold())
                                                .foregroundStyle(palette.primary)
                                            Spacer()
                                            Text(formatUnixTime(c.date))
                                                .font(.caption2)
                                                .foregroundStyle(.secondary)
                                        }
                                        Text(c.text.isEmpty ? (c.mediaLabel ?? "Вложение") : c.text)
                                            .font(.subheadline)
                                            .foregroundStyle(.primary)
                                    }
                                    .padding(10)
                                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                }
                            }
                        }
                        .padding(14)
                    }
                }

                Divider()
                HStack(spacing: 10) {
                    TextField("Написать комментарий…", text: $commentText, axis: .vertical)
                        .lineLimit(1...4)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 18))

                    Button {
                        let clean = commentText.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !clean.isEmpty, !isSending else { return }
                        isSending = true
                        commentText = ""
                        Task {
                            let ok = await maxClient.sendChannelPostComment(
                                channelChatId: channelChatId,
                                postMessageId: postMessage.id,
                                threadChatId: threadChatId != 0 ? threadChatId : channelChatId,
                                text: clean
                            )
                            if ok {
                                try? await Task.sleep(nanoseconds: 450_000_000)
                                await reloadComments()
                            }
                            isSending = false
                        }
                    } label: {
                        Image(systemName: "arrow.up.circle.fill")
                            .font(.system(size: 32))
                            .foregroundStyle(commentText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.secondary : palette.primary)
                    }
                    .disabled(commentText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isSending)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(.systemBackground))
            }
            .navigationTitle("Комментарии (\(comments.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .task {
            await reloadComments()
        }
    }

    private func reloadComments() async {
        isLoading = comments.isEmpty
        let res = await maxClient.fetchChannelPostComments(
            channelChatId: channelChatId,
            postMessageId: postMessage.id
        )
        threadChatId = res.threadChatId
        comments = res.comments
        isLoading = false
    }
}

private struct FluxExportedFileItem: Identifiable {
    let id = UUID()
    let url: URL
}

private struct FluxFileActivitySheet: UIViewControllerRepresentable {
    let fileURL: URL

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [fileURL], applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}



