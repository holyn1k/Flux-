import SwiftUI
import UIKit
import PhotosUI
import UniformTypeIdentifiers
import AVFoundation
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

struct ChatDetailScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_wallpaper_id") private var wallpaperId: String = "pastel_breeze"
    @AppStorage("flux_bubble_radius") private var bubbleRadius: Double = 20
    @AppStorage("flux_glass_header") private var glassHeader: Bool = true
    @AppStorage("flux_anim_speed") private var animSpeed: String = "slow"
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var colorScheme

    let chat: FluxChatItem
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var draftText = ""
    @State private var replyingTo: FluxMessageItem? = nil
    @State private var editingMessage: FluxMessageItem? = nil
    @State private var showAttachSheet = false
    @State private var showEmojiPopover = false
    @State private var showVideoNoteSheet = false
    @State private var showClearAlert = false
    @State private var mediaMode: FluxComposerMediaMode = .voice
    @State private var activeBotMiniApp: FluxBotMiniAppLaunch? = nil
    @State private var showProfilePhotosGallery = false
    @State private var profilePhotoUrls: [String] = []
    @State private var isLoadingProfilePhotos = false

    // Voice recorder state
    @StateObject private var audioRecorder = FluxIosAudioRecorder()
    @State private var isHoldingRecord = false
    @State private var isLockedRecording = false
    @State private var dragOffset = CGSize.zero

    private var messages: [FluxMessageItem] {
        maxClient.messagesByChat[chat.id] ?? []
    }

    var body: some View {
        ZStack {
            FluxWallpaperBackground(wallpaperId: wallpaperId, palette: palette)

            VStack(spacing: 0) {
                chatHeader
                if let pinned = messages.last(where: { $0.isPinned }) {
                    HStack(spacing: 8) {
                        Image(systemName: "pin.fill")
                            .font(.caption)
                            .foregroundStyle(palette.primary)
                        Text(pinned.text.isEmpty ? (pinned.mediaLabel ?? strings.photoLabel) : pinned.text)
                            .font(.caption)
                            .lineLimit(1)
                        Spacer()
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 7)
                    .background(.ultraThinMaterial)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }

                messagesScrollArea

                replyEditBanner

                if audioRecorder.isRecording || isLockedRecording {
                    lockedOrActiveRecordingBar
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                } else {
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
        }
        .navigationBarBackButtonHidden(true)
        .onAppear {
            Task { await maxClient.openChat(chat.id) }
        }
        .onDisappear {
            audioRecorder.stopAndDiscard()
            maxClient.closeChat(chat.id)
        }
        .sheet(isPresented: $showProfilePhotosGallery) {
            FluxProfilePhotosGallerySheet(
                title: chat.title,
                initials: chat.initials,
                photoUrls: profilePhotoUrls,
                isLoading: isLoadingProfilePhotos,
                palette: palette
            )
        }
        .sheet(isPresented: $showAttachSheet) {
            ChatAttachmentSheet(chatId: chat.id, strings: strings, palette: palette) {
                showAttachSheet = false
                showVideoNoteSheet = true
            }
            .environmentObject(maxClient)
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showEmojiPopover) {
            EmojiQuickPickerSheet(
                strings: strings,
                palette: palette,
                onSelectEmoji: { emoji in
                    draftText += emoji
                    showEmojiPopover = false
                },
                onSelectGif: { gif in
                    showEmojiPopover = false
                    Task { await maxClient.sendGif(chatId: chat.id, gif: gif) }
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showVideoNoteSheet) {
            VideoNotePickOrCaptureSheet(chatId: chat.id, strings: strings, palette: palette)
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
    }

    private func handleBotButtonTap(message: FluxMessageItem, button: FluxInlineButtonItem) {
        let kind = button.kind.uppercased()
        if kind == "WEB_APP" || kind == "OPEN_APP" || kind == "MINI_APP" {
            let botUid = chat.peerUserId ?? chat.id
            let targetUrl = maxClient.buildBotMiniAppUrl(
                botUserId: botUid,
                chatId: chat.id,
                rawUrl: button.url.isEmpty ? button.payload : button.url
            )
            if !targetUrl.isEmpty {
                activeBotMiniApp = FluxBotMiniAppLaunch(title: button.text.isEmpty ? chat.title : button.text, urlString: targetUrl)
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
            maxClient.sendBotCallback(chatId: chat.id, messageId: message.id, payload: payload)
        }
    }

    private var chatHeader: some View {
        FluxTranslucentHeader(palette: palette, useGlass: glassHeader) {
            HStack(spacing: 10) {
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.headline)
                        .frame(width: 36, height: 36)
                        .background(Color.primary.opacity(0.06), in: Circle())
                }
                Button {
                    if let uid = chat.peerUserId {
                        showProfilePhotosGallery = true
                        isLoadingProfilePhotos = true
                        Task {
                            let urls = await maxClient.fetchUserProfilePhotos(userId: uid)
                            await MainActor.run {
                                profilePhotoUrls = urls
                                isLoadingProfilePhotos = false
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 10) {
                        Circle()
                            .fill(palette.primary)
                            .frame(width: 38, height: 38)
                            .overlay(Text(chat.initials).font(.caption.bold()).foregroundStyle(.white))
                        VStack(alignment: .leading, spacing: 1) {
                            HStack(spacing: 4) {
                                Text(chat.title)
                                    .font(.headline)
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                if chat.isVerified {
                                    FluxVerifiedBadgeView(size: 14)
                                }
                                FluxBadgeView(
                                    userId: chat.peerUserId,
                                    displayName: chat.title,
                                    size: 17,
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
                            Text(chatHeaderSubtitle)
                                .font(.caption2)
                                .foregroundStyle(chat.typingText != nil || chat.isOnline ? palette.primary : .secondary)
                        }
                    }
                }
                .buttonStyle(.plain)
                Spacer()
                if !(chat.webAppUrl ?? "").isEmpty {
                    Button {
                        let botUid = chat.peerUserId ?? chat.id
                        let targetUrl = maxClient.buildBotMiniAppUrl(
                            botUserId: botUid,
                            chatId: chat.id,
                            rawUrl: chat.webAppUrl ?? ""
                        )
                        if !targetUrl.isEmpty {
                            activeBotMiniApp = FluxBotMiniAppLaunch(title: chat.title, urlString: targetUrl)
                        }
                    } label: {
                        Image(systemName: "square.grid.2x2.fill")
                            .font(.subheadline)
                            .foregroundStyle(palette.primary)
                            .frame(width: 36, height: 36)
                            .background(palette.primary.opacity(0.14), in: Circle())
                    }
                } else if let uid = chat.peerUserId {
                    Button {
                        Task { await maxClient.startCall(userId: uid, peerName: chat.title, isVideo: false) }
                    } label: {
                        Image(systemName: "phone.fill")
                            .font(.subheadline)
                            .foregroundStyle(palette.primary)
                            .frame(width: 36, height: 36)
                            .background(Color.primary.opacity(0.06), in: Circle())
                    }
                    Button {
                        Task { await maxClient.startCall(userId: uid, peerName: chat.title, isVideo: true) }
                    } label: {
                        Image(systemName: "video.fill")
                            .font(.subheadline)
                            .foregroundStyle(palette.primary)
                            .frame(width: 36, height: 36)
                            .background(Color.primary.opacity(0.06), in: Circle())
                    }
                }
                Menu {
                    Button(chat.isMuted ? strings.unmute : strings.mute) {
                        maxClient.toggleMute(chatId: chat.id, muted: !chat.isMuted)
                    }
                    Button("\(strings.autoDeleteTimer): 24h") {
                        maxClient.setChatAutoDelete(chatId: chat.id, ttlSeconds: 86_400)
                    }
                    Button(strings.clearHistory, role: .destructive) {
                        showClearAlert = true
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .font(.title3)
                        .foregroundStyle(palette.primary)
                        .frame(width: 34, height: 34)
                }
            }
        }
    }

    private var chatHeaderSubtitle: String {
        if let typing = chat.typingText { return typing }
        if chat.isBot { return "Бот MAX" }
        if chat.isChannel { return strings.channels }
        if chat.isGroup { return strings.groups }
        return chat.isOnline ? strings.online : strings.connected
    }

    private var messagesScrollArea: some View {
        ScrollViewReader { proxy in
            ScrollView {
                messagesLazyList
            }
            .onChange(of: messages.count) { _ in
                scrollToLatest(proxy: proxy)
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
        LazyVStack(spacing: 9) {
            ForEach(Array(messages.enumerated()), id: \.element.id) { idx, msg in
                let prevMsg: FluxMessageItem? = idx > 0 ? messages[idx - 1] : nil
                let showDate = msg.date > 0 && (prevMsg == nil || prevMsg!.date <= 0 || fluxChatDayKey(msg.date) != fluxChatDayKey(prevMsg!.date))
                if showDate {
                    FluxChatDateSeparatorPill(timestampSec: msg.date)
                }
                messageRow(for: msg)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .animation(FluxMotion.flow(speed: animSpeed), value: messages.count)
    }

    @ViewBuilder
    private func messageRow(for msg: FluxMessageItem) -> some View {
        MessageBubble(
            msg: msg,
            isBotChat: chat.isBot,
            strings: strings,
            palette: palette,
            cornerRadius: bubbleRadius,
            onReaction: { emoji in
                maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: emoji)
            },
            onBotButtonTap: { button in
                handleBotButtonTap(message: msg, button: button)
            }
        )
        .id(msg.id)
        .transition(.opacity.combined(with: .move(edge: .bottom)))
        .contextMenu {
            messageContextMenu(for: msg)
        }
    }

    @ViewBuilder
    private func messageContextMenu(for msg: FluxMessageItem) -> some View {
        Button {
            maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: "👍")
        } label: {
            Label("👍", systemImage: "hand.thumbsup")
        }
        Button {
            maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: "❤️")
        } label: {
            Label("❤️", systemImage: "heart")
        }
        Button {
            maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: "🔥")
        } label: {
            Label("🔥", systemImage: "flame")
        }
        Button {
            replyingTo = msg
            editingMessage = nil
        } label: {
            Label(strings.reply, systemImage: "arrowshape.turn.up.left")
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
        if !msg.text.isEmpty {
            Button {
                UIPasteboard.general.string = msg.text
            } label: {
                Label(strings.copyLabel, systemImage: "doc.on.doc")
            }
        }
        Button(role: .destructive) {
            Task { await maxClient.deleteMessage(chatId: chat.id, messageId: msg.id, revoke: true) }
        } label: {
            Label(strings.deleteLabel, systemImage: "trash")
        }
    }

    @ViewBuilder
    private var replyEditBanner: some View {
        if let rep = replyingTo {
            HStack {
                Label("\(strings.reply): \(rep.text.prefix(40))", systemImage: "arrowshape.turn.up.left")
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
            HStack {
                Label("\(strings.edit): \(edit.text.prefix(40))", systemImage: "pencil")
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

    private var lockedOrActiveRecordingBar: some View {
        HStack(spacing: 12) {
            Circle()
                .fill(Color.red)
                .frame(width: 10, height: 10)
            Text(SharedFormatting.shared.formatDuration(seconds: Int32(audioRecorder.elapsedSeconds)))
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
                audioRecorder.stopAndDiscard()
            }
            .foregroundStyle(.red)
            Button {
                isLockedRecording = false
                isHoldingRecord = false
                if let data = audioRecorder.stopAndReadData() {
                    Task {
                        await maxClient.sendAttachment(
                            chatId: chat.id,
                            kind: "AUDIO",
                            fileName: "voice_\(Int(Date().timeIntervalSince1970)).m4a",
                            mimeType: "audio/mp4",
                            data: data
                        )
                    }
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

    private var formattingToolbar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                formatChip(label: "B", weight: .bold, marker: "**")
                formatChip(label: "I", italic: true, marker: "*")
                formatChip(label: "U", underline: true, marker: "__")
                formatChip(label: "S", strike: true, marker: "~~")
                formatChip(label: "</>", mono: true, marker: "`")
                formatChip(label: "Спойлер", marker: "||")
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 5)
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
        marker: String
    ) -> some View {
        Button {
            toggleWrapMarker(marker)
        } label: {
            Text(label)
                .font(mono ? .caption.monospaced() : .caption.weight(weight))
                .italic(italic)
                .underline(underline)
                .strikethrough(strike)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(palette.primary.opacity(0.14), in: RoundedRectangle(cornerRadius: 9, style: .continuous))
                .foregroundStyle(palette.primary)
        }
        .buttonStyle(.plain)
    }

    private func toggleWrapMarker(_ marker: String) {
        let trimmed = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        if trimmed.hasPrefix(marker) && trimmed.hasSuffix(marker) && trimmed.count > marker.count * 2 {
            draftText = String(trimmed.dropFirst(marker.count).dropLast(marker.count))
        } else {
            draftText = "\(marker)\(trimmed)\(marker)"
        }
    }

    private var composerBar: some View {
        HStack(spacing: 8) {
            Button {
                showAttachSheet = true
            } label: {
                Image(systemName: "paperclip")
                    .font(.title3)
                    .foregroundStyle(palette.primary)
                    .frame(width: 36, height: 36)
            }

            Button {
                showEmojiPopover = true
            } label: {
                Image(systemName: "face.smiling")
                    .font(.title3)
                    .foregroundStyle(.secondary)
                    .frame(width: 34, height: 34)
            }

            TextField(strings.messagePlaceholder, text: $draftText, axis: .vertical)
                .lineLimit(1...5)
                .padding(.horizontal, 14)
                .padding(.vertical, 9)
                .background(Color(.systemBackground), in: RoundedRectangle(cornerRadius: 20))

            if !draftText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Button {
                    let text = draftText
                    let replyId = replyingTo?.id ?? 0
                    let editTarget = editingMessage
                    draftText = ""
                    replyingTo = nil
                    editingMessage = nil
                    Task {
                        if let editTarget {
                            await maxClient.editMessage(chatId: chat.id, messageId: editTarget.id, newText: text)
                        } else {
                            await maxClient.sendText(chatId: chat.id, text: text, replyToId: replyId)
                        }
                    }
                } label: {
                    Image(systemName: editingMessage != nil ? "checkmark.circle.fill" : "arrow.up.circle.fill")
                        .font(.system(size: 34))
                        .foregroundStyle(palette.primary)
                }
                .transition(.scale.combined(with: .opacity))
            } else {
                morphingMicVideoButton
                    .transition(.scale.combined(with: .opacity))
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(.ultraThinMaterial)
        .animation(FluxMotion.spring(speed: animSpeed), value: draftText.isEmpty)
    }

    private var morphingMicVideoButton: some View {
        let iconName = (mediaMode == .voice) ? "mic.fill" : "record.circle"
        return ZStack {
            Circle()
                .fill(palette.primary.opacity(0.14))
                .frame(width: 42, height: 42)
            Image(systemName: iconName)
                .font(.system(size: 19, weight: .semibold))
                .foregroundStyle(palette.primary)
                .scaleEffect(isHoldingRecord ? 1.24 : 1.0)
                .animation(FluxMotion.spring(speed: animSpeed), value: mediaMode)
                .animation(FluxMotion.spring(speed: animSpeed), value: isHoldingRecord)
        }
        .onTapGesture {
            let generator = UIImpactFeedbackGenerator(style: .light)
            generator.impactOccurred()
            withAnimation(FluxMotion.spring(speed: animSpeed)) {
                mediaMode = (mediaMode == .voice) ? .videoNote : .voice
            }
        }
        .onLongPressGesture(minimumDuration: 0.22, maximumDistance: 80, pressing: { pressing in
            if pressing && !isHoldingRecord {
                if mediaMode == .videoNote {
                    showVideoNoteSheet = true
                } else {
                    isHoldingRecord = true
                    audioRecorder.start()
                }
            } else if !pressing && isHoldingRecord && !isLockedRecording {
                isHoldingRecord = false
                if let data = audioRecorder.stopAndReadData() {
                    Task {
                        await maxClient.sendAttachment(
                            chatId: chat.id,
                            kind: "AUDIO",
                            fileName: "voice_\(Int(Date().timeIntervalSince1970)).m4a",
                            mimeType: "audio/mp4",
                            data: data
                        )
                    }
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
                        audioRecorder.stopAndDiscard()
                    }
                }
                .onEnded { _ in dragOffset = .zero }
        )
    }
}

private struct MessageBubble: View {
    let msg: FluxMessageItem
    let isBotChat: Bool
    let strings: FluxStrings
    let palette: FluxPalette
    let cornerRadius: Double
    let onReaction: (String) -> Void
    let onBotButtonTap: (FluxInlineButtonItem) -> Void

    var body: some View {
        HStack {
            if msg.isOutgoing { Spacer(minLength: 48) }
            VStack(alignment: msg.isOutgoing ? .trailing : .leading, spacing: 6) {
                bubbleCard
                if !msg.inlineButtons.isEmpty {
                    botButtonsSection
                }
            }
            if !msg.isOutgoing { Spacer(minLength: 48) }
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
            if msg.isDeletedByPeer {
                deletedBadge
            }
            if !isFramelessMedia && !msg.isOutgoing && !msg.senderName.isEmpty {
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
            if let reply = msg.replySnippet {
                Text(reply)
                    .font(.caption)
                    .lineLimit(2)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Color.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 8))
            }
            mediaBody
            if !msg.text.isEmpty {
                messageTextOrGif
            }
            if !msg.reactions.isEmpty {
                reactionsRow
            }
            if isFramelessMedia {
                HStack(spacing: 4) {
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
            }
        }
        .padding(.horizontal, isFramelessMedia ? 2 : 14)
        .padding(.vertical, isFramelessMedia ? 2 : 10)
        .background(
            isFramelessMedia ? AnyShapeStyle(Color.clear) : bubbleBackground,
            in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
        )
        .overlay(
            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                .strokeBorder((!isFramelessMedia && msg.isDeletedByPeer) ? Color.red.opacity(0.45) : Color.clear, lineWidth: 1.2)
        )
        .shadow(
            color: isFramelessMedia ? Color.clear : Color.black.opacity(msg.isOutgoing ? 0.12 : 0.05),
            radius: isFramelessMedia ? 0 : 7,
            x: 0,
            y: isFramelessMedia ? 0 : 3
        )
        .foregroundStyle(msg.isOutgoing ? Color.white : Color.primary)
        .opacity(msg.isDeletedByPeer ? 0.85 : 1.0)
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

    private var bubbleBackground: AnyShapeStyle {
        if msg.isOutgoing {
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
            if let sUrlStr = msg.stickerUrl,
               let sUrl = URL(string: sUrlStr),
               sUrlStr.hasPrefix("http"),
               !sUrlStr.lowercased().hasSuffix(".json"),
               !sUrlStr.lowercased().hasSuffix(".tgs") {
                AsyncImage(url: sUrl) { phase in
                    if let img = phase.image {
                        img.resizable()
                            .scaledToFit()
                            .frame(width: 144, height: 144)
                    } else {
                        Text(msg.mediaLabel ?? "🙂")
                            .font(.system(size: 64))
                            .frame(width: 120, height: 120)
                    }
                }
            } else {
                Text(msg.mediaLabel ?? "🙂")
                    .font(.system(size: 64))
                    .frame(width: 120, height: 120)
            }
        } else if msg.isVideoNote {
            ZStack {
                Circle()
                    .fill(Color.black.opacity(0.75))
                    .frame(width: 188, height: 188)
                Image(systemName: "play.circle.fill")
                    .font(.system(size: 46))
                    .foregroundStyle(.white.opacity(0.92))
            }
        } else if msg.mediaItems.count > 1 {
            LazyVGrid(
                columns: [GridItem(.flexible(), spacing: 3), GridItem(.flexible(), spacing: 3)],
                spacing: 3
            ) {
                ForEach(msg.mediaItems) { item in
                    ZStack {
                        if let url = URL(string: item.url), item.url.hasPrefix("http") {
                            AsyncImage(url: url) { phase in
                                if let img = phase.image {
                                    img.resizable()
                                        .scaledToFill()
                                        .frame(width: 112, height: 112)
                                        .clipped()
                                } else {
                                    Color.secondary.opacity(0.18)
                                        .frame(width: 112, height: 112)
                                }
                            }
                        } else {
                            Color.black.opacity(0.7)
                                .frame(width: 112, height: 112)
                        }
                        if item.isVideo {
                            Image(systemName: "play.circle.fill")
                                .font(.title2)
                                .foregroundStyle(.white.opacity(0.92))
                        }
                    }
                    .frame(width: 112, height: 112)
                    .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                }
            }
            .frame(maxWidth: 230)
        } else if let urlStr = msg.photoUrl, let url = URL(string: urlStr), urlStr.hasPrefix("http") {
            AsyncImage(url: url) { phase in
                if let img = phase.image {
                    img.resizable()
                        .scaledToFit()
                        .frame(maxWidth: 230, maxHeight: 260)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
        } else if let mediaLabel = msg.mediaLabel, msg.text.isEmpty {
            Text(mediaLabel)
                .font(.subheadline)
                .italic()
        }
    }

    @ViewBuilder
    private var messageTextOrGif: some View {
        if let gifUrl = FluxGifProtocol.shared.extractGifUrl(text: msg.text) {
            FluxGifBubbleView(urlString: gifUrl)
        } else if !msg.entities.isEmpty {
            Text(fluxFormatAttributedText(text: msg.text, entities: msg.entities, isOutgoing: msg.isOutgoing))
                .font(.body)
        } else {
            Text(msg.text)
                .font(.body)
        }
    }

    private var reactionsRow: some View {
        HStack(spacing: 6) {
            ForEach(msg.reactions, id: \.self) { r in
                Button {
                    onReaction(r.emoji)
                } label: {
                    Text("\(r.emoji) \(r.count)")
                        .font(.caption2.bold())
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(r.isChosen ? Color.white.opacity(0.28) : Color.primary.opacity(0.08), in: Capsule())
                }
            }
        }
    }

    private var footerRow: some View {
        HStack(spacing: 4) {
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
        VStack(spacing: 6) {
            ForEach(Array(msg.inlineButtons.enumerated()), id: \.offset) { _, row in
                botButtonsRow(row)
            }
        }
        .frame(maxWidth: 280)
    }

    private func botButtonsRow(_ row: [FluxInlineButtonItem]) -> some View {
        HStack(spacing: 6) {
            ForEach(row) { btn in
                botButtonView(btn)
            }
        }
    }

    private func botButtonView(_ btn: FluxInlineButtonItem) -> some View {
        let kind = btn.kind.uppercased()
        return Button {
            onBotButtonTap(btn)
        } label: {
            HStack(spacing: 5) {
                if kind == "WEB_APP" || kind == "OPEN_APP" {
                    Image(systemName: "app.badge.fill")
                        .font(.caption2)
                } else if kind == "URL" || kind == "LINK" {
                    Image(systemName: "arrow.up.right.square")
                        .font(.caption2)
                }
                Text(btn.text)
                    .font(.caption.bold())
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 10)
            .padding(.vertical, 9)
            .background(palette.primary.opacity(0.14), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(palette.primary.opacity(0.32), lineWidth: 0.8)
            )
            .foregroundStyle(palette.primary)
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

    final class Coordinator: NSObject, WKNavigationDelegate, WKScriptMessageHandler {
        var lastReloadToken: Int = 0
        let onOpenInAppLink: (String) -> Void
        let onClose: () -> Void

        init(onOpenInAppLink: @escaping (String) -> Void, onClose: @escaping () -> Void) {
            self.onOpenInAppLink = onOpenInAppLink
            self.onClose = onClose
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
            if isIosFluxInAppMaxLink(absStr) {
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
            } else if scheme == "mailto" || scheme == "tel" {
                UIApplication.shared.open(url)
                decisionHandler(.cancel)
            } else {
                decisionHandler(.cancel)
            }
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard let dict = message.body as? [String: Any],
                  let eventType = dict["type"] as? String else { return }
            if eventType == "WebAppClose" || eventType == "web_app_close" {
                DispatchQueue.main.async { self.onClose() }
            } else if eventType == "WebAppOpenLink" || eventType == "web_app_open_link",
                      let dataStr = dict["data"] as? String,
                      let data = dataStr.data(using: .utf8),
                      let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                      let linkStr = obj["url"] as? String {
                if isIosFluxInAppMaxLink(linkStr) {
                    DispatchQueue.main.async {
                        self.onClose()
                        self.onOpenInAppLink(linkStr)
                    }
                } else if let safeUrl = sanitizeIosMiniAppUrl(linkStr) {
                    DispatchQueue.main.async { UIApplication.shared.open(safeUrl) }
                }
            }
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(onOpenInAppLink: onOpenInAppLink, onClose: onClose)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        let controller = WKUserContentController()
        controller.add(context.coordinator, name: "WebViewHandler")

        let b64 = Data(bridgeConfigJson.utf8).base64EncodedString()
        let bridgeScript = """
        (function() {
          try {
            var cfg = {};
            try { cfg = JSON.parse(decodeURIComponent(escape(atob('\(b64)')))); } catch(e) {}
            var post = function(t, d) {
              try {
                if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.WebViewHandler) {
                  window.webkit.messageHandlers.WebViewHandler.postMessage({ type: String(t), data: typeof d === 'string' ? d : JSON.stringify(d || {}) });
                }
              } catch(e) {}
            };
            window.WebViewHandler = window.WebViewHandler || { postEvent: post };
            var api = {
              initData: cfg.initData || '',
              initDataUnsafe: { user: cfg.user, chat: cfg.chat, auth_date: cfg.auth_date || Math.floor(Date.now()/1000), start_param: cfg.start_param || '' },
              platform: 'ios',
              version: '7.10',
              colorScheme: cfg.colorScheme || 'light',
              themeParams: cfg.themeParams || {},
              isExpanded: true,
              ready: function() { post('WebAppReady', {}); },
              expand: function() { post('WebAppExpand', {}); },
              close: function() { post('WebAppClose', {}); },
              openLink: function(u) { post('WebAppOpenLink', { url: String(u || '') }); },
              openMaxLink: function(u) { post('WebAppOpenLink', { url: String(u || '') }); }
            };
            if (!window.WebApp) { window.WebApp = api; }
            window.Telegram = window.Telegram || {};
            if (!window.Telegram.WebApp) { window.Telegram.WebApp = window.WebApp; }
          } catch(e) {}
        })();
        """
        controller.addUserScript(WKUserScript(source: bridgeScript, injectionTime: .atDocumentStart, forMainFrameOnly: false))
        config.userContentController = controller

        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator
        webView.allowsBackForwardNavigationGestures = true
        webView.customUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 MaxApp/26.37.1 Flux/1.0"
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

private struct FluxMiniAppWebViewSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    let urlString: String
    let bridgeConfigJson: String
    let palette: FluxPalette
    let onOpenInAppLink: (String) -> Void
    @State private var reloadToken = 0

    var body: some View {
        NavigationStack {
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
                        Image(systemName: "exclamationmark.shield.fill")
                            .font(.largeTitle)
                            .foregroundStyle(.red)
                        Text("Поддерживаются только защищённые HTTPS-мини-приложения.")
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                    }
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        reloadToken += 1
                    } label: {
                        Image(systemName: "arrow.clockwise")
                    }
                    .foregroundStyle(palette.primary)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Закрыть") { dismiss() }
                        .foregroundStyle(palette.primary)
                }
            }
        }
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

private struct ChatAttachmentSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let chatId: Int64
    let strings: FluxStrings
    let palette: FluxPalette
    let onOpenVideoNote: () -> Void

    @State private var pickedPhotos: [PhotosPickerItem] = []

    var body: some View {
        NavigationStack {
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 14) {
                PhotosPicker(selection: $pickedPhotos, maxSelectionCount: 10, matching: .any(of: [.images, .videos])) {
                    attachTile(icon: "photo.on.rectangle.angled", title: strings.sendPhoto, color: palette.primary)
                }
                .onChange(of: pickedPhotos) { items in
                    guard !items.isEmpty else { return }
                    Task {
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

                Button {
                    onOpenVideoNote()
                } label: {
                    attachTile(icon: "record.circle", title: strings.sendVideoNote, color: Color.purple)
                }
            }
            .padding(20)
            .navigationTitle(strings.sendFile)
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func attachTile(icon: String, title: String, color: Color) -> some View {
        VStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 28))
                .foregroundStyle(.white)
                .frame(width: 58, height: 58)
                .background(color, in: Circle())
            Text(title)
                .font(.subheadline.bold())
                .foregroundStyle(.primary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 16)
        .fluxCard(cornerRadius: 18)
    }
}

private struct EmojiQuickPickerSheet: View {
    let strings: FluxStrings
    let palette: FluxPalette
    let onSelectEmoji: (String) -> Void
    let onSelectGif: (FluxGifItem) -> Void

    @State private var activeTab = 0
    private let emojis = ["😀", "😂", "❤️", "🔥", "👍", "👏", "🎉", "😍", "🤔", "🙏", "😢", "👌", "✨", "🚀", "💯", "🥳", "😎", "🤩", "🥰", "🤝", "⚡", "🎵", "🌙", "💎"]

    var body: some View {
        VStack(spacing: 12) {
            Picker("", selection: $activeTab) {
                Text(strings.emojiTab).tag(0)
                Text("GIF").tag(1)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.top, 14)

            if activeTab == 0 {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 8), spacing: 12) {
                    ForEach(emojis, id: \.self) { emoji in
                        Button {
                            onSelectEmoji(emoji)
                        } label: {
                            Text(emoji).font(.title)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 16)
                Spacer()
            } else {
                FluxGifPickerView(palette: palette, onSelect: onSelectGif)
            }
        }
    }
}

private struct VideoNotePickOrCaptureSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let chatId: Int64
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var pickedVideo: PhotosPickerItem? = nil

    var body: some View {
        NavigationStack {
            VStack(spacing: 18) {
                Image(systemName: "record.circle.fill")
                    .font(.system(size: 68))
                    .foregroundStyle(palette.primary)
                Text(strings.sendVideoNote)
                    .font(.title3.bold())
                PhotosPicker(selection: $pickedVideo, matching: .videos) {
                    Text(strings.sendVideo)
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                        .foregroundStyle(.white)
                }
                .onChange(of: pickedVideo) { item in
                    guard let item else { return }
                    Task {
                        if let data = try? await item.loadTransferable(type: Data.self) {
                            await maxClient.sendAttachment(
                                chatId: chatId,
                                kind: "VIDEO",
                                fileName: "vnote_\(Int(Date().timeIntervalSince1970)).mp4",
                                mimeType: "video/mp4",
                                data: data,
                                isVideoNote: true
                            )
                        }
                        dismiss()
                    }
                }
            }
            .padding(24)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(strings.close) { dismiss() }
                }
            }
        }
    }
}

@MainActor
private final class FluxIosAudioRecorder: ObservableObject {
    @Published var isRecording = false
    @Published var elapsedSeconds = 0

    private var recorder: AVAudioRecorder?
    private var fileUrl: URL?
    private var timer: Timer?

    func start() {
        AVAudioSession.sharedInstance().requestRecordPermission { [weak self] granted in
            guard granted else { return }
            DispatchQueue.main.async {
                self?.beginCapture()
            }
        }
    }

    private func beginCapture() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playAndRecord, mode: .default)
        try? session.setActive(true)
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("voice_\(Int(Date().timeIntervalSince1970)).m4a")
        let settings: [String: Any] = [
            AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
            AVSampleRateKey: 44100,
            AVNumberOfChannelsKey: 1,
            AVEncoderAudioQualityKey: AVAudioQuality.high.rawValue
        ]
        if let rec = try? AVAudioRecorder(url: url, settings: settings) {
            rec.record()
            recorder = rec
            fileUrl = url
            elapsedSeconds = 0
            isRecording = true
            timer?.invalidate()
            timer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
                Task { @MainActor in
                    self?.elapsedSeconds += 1
                }
            }
        }
    }

    func stopAndReadData() -> Data? {
        timer?.invalidate()
        timer = nil
        recorder?.stop()
        recorder = nil
        isRecording = false
        guard let url = fileUrl else { return nil }
        return try? Data(contentsOf: url)
    }

    func stopAndDiscard() {
        timer?.invalidate()
        timer = nil
        recorder?.stop()
        recorder = nil
        isRecording = false
        if let url = fileUrl {
            try? FileManager.default.removeItem(at: url)
        }
        fileUrl = nil
    }
}

private struct FluxProfilePhotosGallerySheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    let initials: String
    let photoUrls: [String]
    let isLoading: Bool
    let palette: FluxPalette
    @State private var selectedIndex: Int = 0

    var body: some View {
        NavigationStack {
            ZStack {
                Color.black.ignoresSafeArea()
                if isLoading && photoUrls.isEmpty {
                    ProgressView()
                        .tint(.white)
                } else if photoUrls.isEmpty {
                    VStack(spacing: 14) {
                        Circle()
                            .fill(palette.primary)
                            .frame(width: 112, height: 112)
                            .overlay(
                                Text(initials)
                                    .font(.largeTitle.bold())
                                    .foregroundStyle(.white)
                            )
                        Text("Нет фотографий профиля")
                            .font(.subheadline)
                            .foregroundStyle(.white.opacity(0.75))
                    }
                } else {
                    TabView(selection: $selectedIndex) {
                        ForEach(Array(photoUrls.enumerated()), id: \.offset) { idx, rawUrl in
                            if let url = URL(string: rawUrl) {
                                AsyncImage(url: url) { phase in
                                    switch phase {
                                    case .success(let image):
                                        image
                                            .resizable()
                                            .scaledToFit()
                                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                                    case .failure:
                                        Image(systemName: "photo")
                                            .font(.largeTitle)
                                            .foregroundStyle(.white.opacity(0.5))
                                    default:
                                        ProgressView().tint(.white)
                                    }
                                }
                                .tag(idx)
                            }
                        }
                    }
                    .tabViewStyle(.page(indexDisplayMode: .automatic))
                }
            }
            .navigationTitle(photoUrls.count > 1 ? "\(title) • \(selectedIndex + 1)/\(photoUrls.count)" : title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbarBackground(Color.black.opacity(0.7), for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Закрыть") { dismiss() }
                        .foregroundStyle(.white)
                }
            }
        }
    }
}

