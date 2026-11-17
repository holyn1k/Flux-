import SwiftUI
import UIKit
import PhotosUI
import CoreImage.CIFilterBuiltins
import FluxShared

struct FluxRootView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"
    @AppStorage("flux_accepted_terms") private var acceptedTerms: Bool = false

    @Environment(\.colorScheme) private var systemScheme

    private var effectiveDark: Bool {
        switch themeMode {
        case "dark": return true
        case "light": return false
        default: return systemScheme == .dark
        }
    }

    private var strings: FluxStrings {
        let lang = (langCode == "en") ? SharedLocalization.shared.english : SharedLocalization.shared.russian
        return SharedLocalization.shared.strings(lang: lang)
    }

    private var palette: FluxPalette {
        FluxPalette.fromShared(presetId: paletteId, dark: effectiveDark)
    }

    var body: some View {
        ZStack {
            Group {
                if !acceptedTerms {
                    WelcomeScreen(strings: strings, palette: palette) {
                        acceptedTerms = true
                    }
                } else if maxClient.authStage != .ready {
                    AuthFlowScreen(strings: strings, palette: palette)
                } else {
                    MainShellScreen(strings: strings, palette: palette)
                }
            }

            if let call = maxClient.activeCall {
                FluxCallOverlayView(call: call, strings: strings, palette: palette)
                    .transition(.opacity.combined(with: .scale(scale: 0.98)))
                    .zIndex(50)
            }
        }
        .animation(.spring(response: 0.34, dampingFraction: 0.86), value: maxClient.activeCall?.id)
        .preferredColorScheme(themeMode == "dark" ? .dark : (themeMode == "light" ? .light : nil))
        .onAppear {
            maxClient.start()
        }
    }
}

// MARK: - Welcome Screen

private struct WelcomeScreen: View {
    let strings: FluxStrings
    let palette: FluxPalette
    let onAccept: () -> Void

    var body: some View {
        ZStack(alignment: .bottom) {
            Color(.systemBackground).ignoresSafeArea()

            VStack(spacing: 0) {
                FluxStripeBackground(palette: palette)
                    .frame(height: 290)
                    .overlay(
                        VStack(spacing: 12) {
                            Spacer()
                            Image(systemName: "bubble.left.and.text.bubble.right.fill")
                                .font(.system(size: 62))
                                .foregroundStyle(palette.primary)
                            Text(strings.appName)
                                .font(.system(size: 40, weight: .bold, design: .rounded))
                            Spacer().frame(height: 18)
                        }
                    )
                    .ignoresSafeArea(edges: .top)

                VStack(spacing: 16) {
                    Text(strings.welcomeTitle)
                        .font(.title2.bold())
                        .multilineTextAlignment(.center)
                    Text(strings.welcomeSubtitlePrefix)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 28)

                    Text("MAX • Kotlin Multiplatform • \(SharedPlatform.shared.label())")
                        .font(.caption.monospaced())
                        .foregroundStyle(palette.primary)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 7)
                        .background(palette.stripeA.opacity(0.65), in: Capsule())
                }
                .padding(.top, 26)

                Spacer()
            }

            Button(action: onAccept) {
                Text(strings.acceptAndContinue)
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                    .foregroundStyle(.white)
                    .shadow(color: palette.primary.opacity(0.28), radius: 12, x: 0, y: 6)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 32)
        }
    }
}

// MARK: - Auth Flow Screen (Phone + SMS, QR MAX, 2FA, Registration)

private struct AuthFlowScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var phoneInput = ""
    @State private var codeInput = ""
    @State private var passwordInput = ""
    @State private var firstNameInput = ""
    @State private var lastNameInput = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    FluxStripeBackground(palette: palette)
                        .frame(height: 136)
                        .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
                        .overlay(
                            HStack {
                                VStack(alignment: .leading, spacing: 5) {
                                    Text(strings.appName)
                                        .font(.title.bold())
                                    HStack(spacing: 6) {
                                        Circle()
                                            .fill(maxClient.connectionStatus == .ready ? Color.green : palette.primary)
                                            .frame(width: 8, height: 8)
                                        Text(connectionLabel)
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                Image(systemName: "wave.3.right.circle.fill")
                                    .font(.system(size: 38))
                                    .foregroundStyle(palette.primary)
                            }
                            .padding(20)
                        )
                        .shadow(color: Color.black.opacity(0.05), radius: 14, x: 0, y: 6)

                    VStack(alignment: .leading, spacing: 14) {
                        switch maxClient.authStage {
                        case .loading:
                            HStack {
                                Spacer()
                                ProgressView(strings.connecting)
                                    .padding(.vertical, 28)
                                Spacer()
                            }

                        case .phoneNumber:
                            Text(strings.enterPhoneNumber)
                                .font(.title3.bold())
                            TextField("+7 999 000 00 00", text: $phoneInput)
                                .keyboardType(.phonePad)
                                .font(.title3)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                maxClient.submitPhone(phoneInput)
                            } label: {
                                Text(strings.continueAction)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                            .disabled(maxClient.isAuthBusy)

                            Button {
                                maxClient.requestQrAuth()
                            } label: {
                                Label(strings.qrLoginTitle, systemImage: "qrcode")
                                    .font(.subheadline.weight(.semibold))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                                    .background(palette.primary.opacity(0.10), in: RoundedRectangle(cornerRadius: 14))
                            }
                            .disabled(maxClient.isAuthBusy)

                        case .qrCode(let link):
                            VStack(spacing: 16) {
                                Text(strings.qrLoginTitle)
                                    .font(.title3.bold())
                                    .multilineTextAlignment(.center)
                                if let qr = generateQrImage(link) {
                                    Image(uiImage: qr)
                                        .interpolation(.none)
                                        .resizable()
                                        .scaledToFit()
                                        .frame(width: 220, height: 220)
                                        .padding(14)
                                        .background(Color.white, in: RoundedRectangle(cornerRadius: 20))
                                        .shadow(color: Color.black.opacity(0.06), radius: 10, x: 0, y: 4)
                                }
                                Text(strings.qrLoginHint)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .multilineTextAlignment(.center)
                                HStack(spacing: 12) {
                                    Button(strings.qrRefresh) {
                                        maxClient.requestQrAuth()
                                    }
                                    .buttonStyle(.bordered)
                                    Button(strings.changeNumber) {
                                        maxClient.switchToPhoneAuth()
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .tint(palette.primary)
                                }
                            }
                            .frame(maxWidth: .infinity)

                        case .verificationCode(let phone, let codeLength, _):
                            Text(strings.verificationCodeTitle)
                                .font(.title3.bold())
                            Text("\(strings.codeSentTo) \(phone)")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            TextField("\(strings.enterCodeHint) (\(codeLength))", text: $codeInput)
                                .keyboardType(.numberPad)
                                .font(.title2.monospaced())
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                maxClient.submitCode(codeInput)
                            } label: {
                                Text(strings.signIn)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                            .disabled(maxClient.isAuthBusy)

                            HStack {
                                Button(strings.resendCode) {
                                    maxClient.resendCode()
                                }
                                Spacer()
                                Button(strings.changeNumber) {
                                    maxClient.switchToPhoneAuth()
                                }
                            }
                            .font(.subheadline)

                        case .twoFactorPassword(let hint):
                            Text(strings.twoFaTitle)
                                .font(.title3.bold())
                            if !hint.isEmpty {
                                Text("\(strings.passwordHintPrefix) \(hint)")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                            SecureField(strings.enterPassword, text: $passwordInput)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                maxClient.submitPassword(passwordInput)
                            } label: {
                                Text(strings.signIn)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                            .disabled(maxClient.isAuthBusy)

                        case .registration:
                            Text(strings.registrationTitle)
                                .font(.title3.bold())
                            TextField(strings.firstName, text: $firstNameInput)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            TextField(strings.lastName, text: $lastNameInput)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                maxClient.registerUser(firstName: firstNameInput, lastName: lastNameInput)
                            } label: {
                                Text(strings.continueAction)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                            .disabled(maxClient.isAuthBusy || firstNameInput.trimmingCharacters(in: .whitespaces).isEmpty)

                        case .ready:
                            EmptyView()
                        }

                        if let err = maxClient.authError {
                            Text(err)
                                .font(.footnote)
                                .foregroundStyle(.red)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                    .padding(20)
                    .fluxCard(cornerRadius: 20)
                }
                .padding(18)
            }
            .background(Color(.systemGroupedBackground).ignoresSafeArea())
        }
    }

    private var connectionLabel: String {
        switch maxClient.connectionStatus {
        case .ready: return strings.connected
        case .updating: return strings.updating
        case .waitingForNetwork: return strings.waitingNetwork
        case .connecting: return strings.connecting
        }
    }

    private func generateQrImage(_ string: String) -> UIImage? {
        let context = CIContext()
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(string.utf8)
        guard let output = filter.outputImage else { return nil }
        let scaled = output.transformed(by: CGAffineTransform(scaleX: 8, y: 8))
        guard let cg = context.createCGImage(scaled, from: scaled.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}

// MARK: - Main Chats + Settings Shell

private struct MainShellScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.colorScheme) private var colorScheme
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var selectedTab = 0 // 0 all, 1 channels, 2 unread
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var showSettings = false
    @State private var showNewChatAlert = false
    @State private var newGroupTitle = ""
    @State private var newIsChannel = false

    private var visibleChats: [FluxChatItem] {
        let base = (!searchQuery.isEmpty ? maxClient.searchResults : maxClient.chats)
        switch selectedTab {
        case 1: return base.filter { $0.isChannel }
        case 2: return base.filter { $0.unreadCount > 0 }
        default: return base
        }
    }

    var body: some View {
        NavigationStack {
            ZStack(alignment: .bottomTrailing) {
                Color(.systemGroupedBackground)
                    .ignoresSafeArea()

                VStack(spacing: 0) {
                    // Floating translucent soft cloud header
                    FluxTranslucentHeader(palette: palette) {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(strings.chatsAndCommunities)
                                    .font(.headline.bold())
                                HStack(spacing: 6) {
                                    Circle()
                                        .fill(maxClient.connectionStatus == .ready ? palette.primary : Color.orange)
                                        .frame(width: 7, height: 7)
                                    Text(connectionText)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            Button {
                                withAnimation(.spring()) { isSearching.toggle() }
                                if !isSearching { searchQuery = "" }
                            } label: {
                                Image(systemName: isSearching ? "xmark" : "magnifyingglass")
                                    .frame(width: 38, height: 38)
                                    .background(Color.primary.opacity(0.06), in: Circle())
                            }
                            Button {
                                showNewChatAlert = true
                            } label: {
                                Image(systemName: "square.and.pencil")
                                    .foregroundStyle(palette.primary)
                                    .frame(width: 38, height: 38)
                                    .background(Color.primary.opacity(0.06), in: Circle())
                            }
                        }

                        if isSearching {
                            TextField(strings.searchContacts, text: $searchQuery)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(Color(.systemBackground).opacity(0.85), in: RoundedRectangle(cornerRadius: 12))
                                .padding(.top, 8)
                                .onChange(of: searchQuery) { newValue in
                                    Task { await maxClient.searchChats(newValue) }
                                }
                        }

                        Picker("", selection: $selectedTab) {
                            Text(strings.tabAll).tag(0)
                            Text(strings.tabChannels).tag(1)
                            Text(strings.tabUnread).tag(2)
                        }
                        .pickerStyle(.segmented)
                        .padding(.top, 8)
                    }

                    if visibleChats.isEmpty {
                        VStack(spacing: 10) {
                            Spacer()
                            Image(systemName: "bubble.left.and.bubble.right")
                                .font(.system(size: 46))
                                .foregroundStyle(palette.primary.opacity(0.75))
                            Text(strings.noChatsTitle)
                                .font(.headline)
                            Text(selectedTab == 2 ? strings.noUnreadSubtitle : (selectedTab == 1 ? strings.noChannelsSubtitle : strings.noChatsSubtitle))
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                                .padding(.horizontal, 36)
                            Spacer()
                        }
                    } else {
                        ScrollView {
                            LazyVStack(spacing: 10) {
                                ForEach(visibleChats) { chat in
                                    NavigationLink(value: chat) {
                                        ChatRowView(chat: chat, palette: palette)
                                            .padding(.horizontal, 14)
                                            .padding(.vertical, 12)
                                            .fluxCard(cornerRadius: 18)
                                    }
                                    .buttonStyle(.plain)
                                    .contextMenu {
                                        Button {
                                            maxClient.togglePin(chatId: chat.id, pinned: !chat.isPinned)
                                        } label: {
                                            Label(chat.isPinned ? strings.unpin : strings.pin, systemImage: "pin")
                                        }
                                        Button {
                                            maxClient.toggleMute(chatId: chat.id, muted: !chat.isMuted)
                                        } label: {
                                            Label(chat.isMuted ? strings.unmute : strings.mute, systemImage: chat.isMuted ? "bell" : "bell.slash")
                                        }
                                    }
                                }
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .padding(.bottom, 72)
                        }
                        .refreshable {
                            await maxClient.loadMainChats()
                        }
                    }
                }

                // Floating Settings Pill
                Button {
                    showSettings = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "gearshape.fill")
                        Text(strings.settings)
                            .fontWeight(.semibold)
                    }
                    .padding(.horizontal, 18)
                    .padding(.vertical, 13)
                    .background(palette.primary, in: Capsule())
                    .foregroundStyle(.white)
                    .shadow(color: palette.primary.opacity(0.32), radius: 12, x: 0, y: 5)
                }
                .padding(.trailing, 20)
                .padding(.bottom, 24)
            }
            .navigationDestination(for: FluxChatItem.self) { chat in
                ChatDetailScreen(chat: chat, strings: strings, palette: palette)
            }
            .navigationDestination(isPresented: $showSettings) {
                SettingsScreen(strings: strings, palette: palette)
            }
            .alert(newIsChannel ? strings.newChannel : strings.newGroup, isPresented: $showNewChatAlert) {
                TextField("Название", text: $newGroupTitle)
                Button("Создать группу") {
                    if !newGroupTitle.trimmingCharacters(in: .whitespaces).isEmpty {
                        maxClient.createGroupOrChannel(title: newGroupTitle, isChannel: false)
                        newGroupTitle = ""
                    }
                }
                Button("Создать канал") {
                    if !newGroupTitle.trimmingCharacters(in: .whitespaces).isEmpty {
                        maxClient.createGroupOrChannel(title: newGroupTitle, isChannel: true)
                        newGroupTitle = ""
                    }
                }
                Button(strings.cancel, role: .cancel) {
                    newGroupTitle = ""
                }
            }
        }
    }

    private var connectionText: String {
        switch maxClient.connectionStatus {
        case .ready: return strings.connected
        case .updating: return strings.updating
        case .waitingForNetwork: return strings.waitingNetwork
        case .connecting: return strings.connecting
        }
    }
}

private struct ChatRowView: View {
    let chat: FluxChatItem
    let palette: FluxPalette

    var body: some View {
        HStack(spacing: 12) {
            ZStack(alignment: .bottomTrailing) {
                Circle()
                    .fill(
                        LinearGradient(
                            colors: [palette.primary.opacity(0.9), palette.secondary.opacity(0.9)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .frame(width: 52, height: 52)
                    .overlay(
                        Text(chat.initials)
                            .font(.headline.bold())
                            .foregroundStyle(.white)
                    )
                if chat.isOnline {
                    Circle()
                        .fill(Color.green)
                        .frame(width: 13, height: 13)
                        .overlay(Circle().stroke(Color.white, lineWidth: 2))
                }
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    if chat.isPinned {
                        Image(systemName: "pin.fill")
                            .font(.caption2)
                            .foregroundStyle(palette.primary)
                    }
                    Text(chat.title)
                        .font(.subheadline.bold())
                        .lineLimit(1)
                    Spacer()
                    if chat.isLastOutgoing {
                        Image(systemName: chat.isLastRead ? "checkmark.circle.fill" : "checkmark")
                            .font(.caption2)
                            .foregroundStyle(palette.primary)
                    }
                    if chat.lastTimestamp > 0 {
                        Text(formatUnixTime(chat.lastTimestamp))
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
                HStack {
                    Text(chat.typingText ?? (chat.lastMessage.isEmpty ? " " : chat.lastMessage))
                        .font(.subheadline)
                        .foregroundStyle(chat.typingText != nil ? palette.primary : .secondary)
                        .lineLimit(1)
                    Spacer()
                    if chat.unreadCount > 0 {
                        Text("\(chat.unreadCount)")
                            .font(.caption2.bold())
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(chat.isMuted ? Color.secondary.opacity(0.35) : palette.primary, in: Capsule())
                            .foregroundStyle(.white)
                    }
                }
            }
        }
    }
}

// MARK: - Chat Detail Screen

private struct ChatDetailScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.colorScheme) private var colorScheme
    let chat: FluxChatItem
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var draftText = ""
    @State private var replyingTo: FluxMessageItem? = nil
    @State private var editingMessage: FluxMessageItem? = nil
    @State private var pickedPhotoItem: PhotosPickerItem? = nil
    @Environment(\.dismiss) private var dismiss

    private var messages: [FluxMessageItem] {
        maxClient.messagesByChat[chat.id] ?? []
    }

    var body: some View {
        ZStack {
            Color(.systemGroupedBackground)
                .ignoresSafeArea()

            VStack(spacing: 0) {
                FluxTranslucentHeader(palette: palette) {
                    HStack(spacing: 12) {
                        Button {
                            dismiss()
                        } label: {
                            Image(systemName: "chevron.left")
                                .font(.headline)
                                .frame(width: 36, height: 36)
                                .background(Color.primary.opacity(0.06), in: Circle())
                        }
                        Circle()
                            .fill(palette.primary)
                            .frame(width: 38, height: 38)
                            .overlay(Text(chat.initials).font(.caption.bold()).foregroundStyle(.white))
                        VStack(alignment: .leading, spacing: 1) {
                            Text(chat.title)
                                .font(.headline)
                                .lineLimit(1)
                            Text(chat.typingText ?? (chat.isChannel ? strings.channels : (chat.isGroup ? strings.groups : (chat.isOnline ? strings.online : strings.connected))))
                                .font(.caption2)
                                .foregroundStyle(chat.typingText != nil || chat.isOnline ? palette.primary : .secondary)
                        }
                        Spacer()
                        if let uid = chat.peerUserId {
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
                    }
                }

                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 9) {
                            ForEach(messages) { msg in
                                MessageBubble(
                                    msg: msg,
                                    strings: strings,
                                    palette: palette,
                                    onReaction: { emoji in
                                        maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: emoji)
                                    }
                                )
                                .id(msg.id)
                                .contextMenu {
                                    Button {
                                        maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: "👍")
                                    } label: {
                                        Label("👍 Реакция", systemImage: "hand.thumbsup")
                                    }
                                    Button {
                                        maxClient.toggleReaction(chatId: chat.id, messageId: msg.id, emoji: "❤️")
                                    } label: {
                                        Label("❤️ Реакция", systemImage: "heart")
                                    }
                                    Button {
                                        replyingTo = msg
                                        editingMessage = nil
                                    } label: {
                                        Label(strings.reply, systemImage: "arrowshape.turn.up.left")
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
                                            Label(strings.copy, systemImage: "doc.on.doc")
                                        }
                                    }
                                    Button(role: .destructive) {
                                        Task { await maxClient.deleteMessage(chatId: chat.id, messageId: msg.id, revoke: true) }
                                    } label: {
                                        Label(strings.delete, systemImage: "trash")
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                    }
                    .onChange(of: messages.count) { _ in
                        if let last = messages.last {
                            withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                        }
                    }
                }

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
                }

                // Composer
                HStack(spacing: 10) {
                    PhotosPicker(selection: $pickedPhotoItem, matching: .images) {
                        Image(systemName: "photo.on.rectangle.angled")
                            .font(.title3)
                            .foregroundStyle(palette.primary)
                    }
                    .onChange(of: pickedPhotoItem) { newItem in
                        guard let newItem else { return }
                        Task {
                            if let data = try? await newItem.loadTransferable(type: Data.self) {
                                await maxClient.sendPhoto(chatId: chat.id, imageData: data)
                            }
                            pickedPhotoItem = nil
                        }
                    }

                    TextField(strings.messagePlaceholder, text: $draftText, axis: .vertical)
                        .lineLimit(1...5)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 9)
                        .background(Color(.systemBackground), in: RoundedRectangle(cornerRadius: 20))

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
                            .font(.system(size: 32))
                            .foregroundStyle(palette.primary)
                    }
                    .disabled(draftText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(.ultraThinMaterial)
            }
        }
        .navigationBarBackButtonHidden(true)
        .onAppear {
            Task { await maxClient.openChat(chat.id) }
        }
        .onDisappear {
            maxClient.closeChat(chat.id)
        }
    }
}

private struct MessageBubble: View {
    let msg: FluxMessageItem
    let strings: FluxStrings
    let palette: FluxPalette
    let onReaction: (String) -> Void

    var body: some View {
        HStack {
            if msg.isOutgoing { Spacer(minLength: 48) }
            VStack(alignment: .leading, spacing: 5) {
                if !msg.isOutgoing && !msg.senderName.isEmpty {
                    Text(msg.senderName)
                        .font(.caption.bold())
                        .foregroundStyle(palette.primary)
                }
                if let reply = msg.replySnippet {
                    Text(reply)
                        .font(.caption)
                        .lineLimit(2)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 8))
                }
                if let urlStr = msg.photoUrl, let url = URL(string: urlStr), urlStr.hasPrefix("http") {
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
                if !msg.text.isEmpty {
                    Text(msg.text)
                        .font(.body)
                }
                if !msg.reactions.isEmpty {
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
                HStack(spacing: 4) {
                    if msg.isEdited {
                        Text(strings.editedLabel).font(.caption2)
                    }
                    Text(formatUnixTime(msg.date))
                        .font(.caption2)
                    if msg.isOutgoing {
                        Image(systemName: msg.isFailed ? "exclamationmark.circle" : (msg.isSending ? "clock" : (msg.isRead ? "checkmark.circle.fill" : "checkmark")))
                            .font(.caption2)
                    }
                }
                .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.80) : Color.secondary)
                .frame(maxWidth: .infinity, alignment: .trailing)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(
                msg.isOutgoing
                    ? AnyShapeStyle(LinearGradient(colors: [palette.primary, palette.secondary], startPoint: .topLeading, endPoint: .bottomTrailing))
                    : AnyShapeStyle(Color(.systemBackground)),
                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
            )
            .shadow(color: Color.black.opacity(msg.isOutgoing ? 0.12 : 0.05), radius: 7, x: 0, y: 3)
            .foregroundStyle(msg.isOutgoing ? Color.white : Color.primary)
            if !msg.isOutgoing { Spacer(minLength: 48) }
        }
    }
}

// MARK: - Settings Screen

private struct SettingsScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"

    let strings: FluxStrings
    let palette: FluxPalette

    @State private var showProfileEdit = false
    @State private var firstName = ""
    @State private var lastName = ""
    @State private var bio = ""

    var body: some View {
        List {
            Section {
                HStack(spacing: 14) {
                    Circle()
                        .fill(palette.primary)
                        .frame(width: 58, height: 58)
                        .overlay(
                            Text(String(maxClient.me.firstName.prefix(1)).uppercased().ifEmpty("F"))
                                .font(.title2.bold())
                                .foregroundStyle(.white)
                        )
                    VStack(alignment: .leading, spacing: 2) {
                        Text(maxClient.me.fullName)
                            .font(.headline)
                        if !maxClient.me.username.isEmpty {
                            Text("@\(maxClient.me.username)")
                                .font(.subheadline)
                                .foregroundStyle(palette.primary)
                        }
                        if !maxClient.me.phone.isEmpty {
                            Text(maxClient.me.phone)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    Button(strings.edit) {
                        firstName = maxClient.me.firstName
                        lastName = maxClient.me.lastName
                        bio = maxClient.me.bio
                        showProfileEdit = true
                    }
                    .font(.caption.bold())
                }
                .padding(.vertical, 4)
            }

            Section(strings.appearance) {
                Picker(strings.themeMode, selection: $themeMode) {
                    Text(strings.themeLight).tag("light")
                    Text(strings.themeSystem).tag("system")
                    Text(strings.themeDark).tag("dark")
                }

                Picker(strings.accentColor, selection: $paletteId) {
                    ForEach(SharedThemeTokens.shared.presets, id: \.id) { preset in
                        Text(langCode == "en" ? preset.titleEn : preset.titleRu).tag(preset.id)
                    }
                }

                Picker(strings.appLanguageLabel, selection: $langCode) {
                    Text("Русский").tag("ru")
                    Text("English").tag("en")
                }
            }

            Section(strings.aboutApp) {
                HStack {
                    Text("Платформа")
                    Spacer()
                    Text(SharedPlatform.shared.label())
                        .foregroundStyle(.secondary)
                }
                HStack {
                    Text("Ядро")
                    Spacer()
                    Text("Kotlin Multiplatform + MAX TLS")
                        .foregroundStyle(.secondary)
                }
            }

            Section {
                Button(role: .destructive) {
                    maxClient.logOut()
                } label: {
                    Text(strings.logOut)
                }
            }
        }
        .navigationTitle(strings.settings)
        .sheet(isPresented: $showProfileEdit) {
            NavigationStack {
                Form {
                    TextField(strings.firstName, text: $firstName)
                    TextField(strings.lastName, text: $lastName)
                    TextField("О себе", text: $bio)
                }
                .navigationTitle(strings.profile)
                .toolbar {
                    ToolbarItem(placement: .topBarLeading) {
                        Button(strings.cancel) { showProfileEdit = false }
                    }
                    ToolbarItem(placement: .topBarTrailing) {
                        Button(strings.save) {
                            maxClient.updateProfile(firstName: firstName, lastName: lastName, bio: bio)
                            showProfileEdit = false
                        }
                    }
                }
            }
        }
    }
}

private func formatUnixTime(_ epoch: Int64) -> String {
    guard epoch > 0 else { return "" }
    let date = Date(timeIntervalSince1970: TimeInterval(epoch))
    let formatter = DateFormatter()
    formatter.dateFormat = "HH:mm"
    return formatter.string(from: date)
}

private extension String {
    func ifEmpty(_ fallback: String) -> String {
        isEmpty ? fallback : self
    }
}
