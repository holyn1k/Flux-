import SwiftUI
import UIKit
import PhotosUI
import CoreImage.CIFilterBuiltins
import FluxShared

struct FluxRootView: View {
    @EnvironmentObject private var telegram: FluxTelegramClient
    @EnvironmentObject private var vpn: FluxVpnViewModel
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
                } else if telegram.authStage != .ready {
                    AuthFlowScreen(strings: strings, palette: palette)
                } else {
                    MainShellScreen(strings: strings, palette: palette)
                }
            }

            if let call = telegram.activeCall {
                FluxCallOverlayView(call: call, strings: strings, palette: palette)
                    .transition(.opacity.combined(with: .scale(scale: 0.98)))
                    .zIndex(50)
            }
        }
        .animation(.spring(response: 0.34, dampingFraction: 0.86), value: telegram.activeCall?.id)
        .preferredColorScheme(themeMode == "dark" ? .dark : (themeMode == "light" ? .light : nil))
        .onAppear {
            vpn.attachTelegram(telegram)
            telegram.start()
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
                    .frame(height: 280)
                    .overlay(
                        VStack(spacing: 12) {
                            Spacer()
                            Image(systemName: "paperplane.circle.fill")
                                .font(.system(size: 64))
                                .foregroundStyle(palette.primary)
                            Text(strings.appName)
                                .font(.system(size: 38, weight: .bold, design: .rounded))
                            Spacer().frame(height: 16)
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

                    Text("Kotlin Multiplatform • \(SharedPlatform.shared.label())")
                        .font(.caption.monospaced())
                        .foregroundStyle(palette.secondary)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(palette.stripeA.opacity(0.35), in: Capsule())
                }
                .padding(.top, 24)

                Spacer()
            }

            Button(action: onAccept) {
                Text(strings.acceptAndContinue)
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .foregroundStyle(.white)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 32)
        }
    }
}

// MARK: - Auth Flow Screen

private struct AuthFlowScreen: View {
    @EnvironmentObject private var telegram: FluxTelegramClient
    @EnvironmentObject private var vpn: FluxVpnViewModel
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var phoneInput = ""
    @State private var codeInput = ""
    @State private var passwordInput = ""
    @State private var firstNameInput = ""
    @State private var lastNameInput = ""
    @State private var apiIdInput = ""
    @State private var apiHashInput = ""
    @State private var showVpnSheet = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    FluxStripeBackground(palette: palette)
                        .frame(height: 140)
                        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                        .overlay(
                            HStack {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(strings.appName)
                                        .font(.title.bold())
                                    Text(connectionLabel)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Button {
                                    showVpnSheet = true
                                } label: {
                                    Label("VPN", systemImage: vpn.isVpnEnabled ? "lock.shield.fill" : "shield")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .background(.ultraThinMaterial, in: Capsule())
                                }
                            }
                            .padding(20)
                        )

                    switch telegram.authStage {
                    case .loading:
                        ProgressView(strings.connecting)
                            .padding(.top, 40)

                    case .missingApiCredentials:
                        VStack(alignment: .leading, spacing: 14) {
                            Text(strings.missingSecretsTitle)
                                .font(.headline)
                            Text("Введите API ID и API Hash с my.telegram.org (или настройте Secrets при сборке на GitHub).")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            TextField("API ID (цифры)", text: $apiIdInput)
                                .keyboardType(.numberPad)
                                .textFieldStyle(.roundedBorder)
                            TextField("API Hash", text: $apiHashInput)
                                .autocorrectionDisabled()
                                .textInputAutocapitalization(.never)
                                .textFieldStyle(.roundedBorder)
                            Button {
                                telegram.submitApiCredentials(apiId: apiIdInput, apiHash: apiHashInput)
                            } label: {
                                Text(strings.continueAction)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 14))
                                    .foregroundStyle(.white)
                            }
                        }

                    case .phoneNumber:
                        VStack(alignment: .leading, spacing: 14) {
                            Text(strings.enterPhoneNumber)
                                .font(.title3.bold())
                            TextField("+7 999 000 00 00", text: $phoneInput)
                                .keyboardType(.phonePad)
                                .font(.title3)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                telegram.submitPhone(phoneInput)
                            } label: {
                                Text(strings.continueAction)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                            .disabled(telegram.isAuthBusy)

                            Button {
                                telegram.requestQrAuth()
                            } label: {
                                Label("Войти по QR-коду", systemImage: "qrcode")
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                            }
                        }

                    case .qrCode(let link):
                        VStack(spacing: 16) {
                            Text("Сканируйте QR в Telegram")
                                .font(.title3.bold())
                            if let qr = generateQrImage(link) {
                                Image(uiImage: qr)
                                    .interpolation(.none)
                                    .resizable()
                                    .scaledToFit()
                                    .frame(width: 220, height: 220)
                                    .padding(16)
                                    .background(Color.white, in: RoundedRectangle(cornerRadius: 20))
                            }
                            Text("Настройки -> Устройства -> Подключить устройство")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }

                    case .verificationCode(let phone):
                        VStack(alignment: .leading, spacing: 14) {
                            Text(strings.verificationCodeTitle)
                                .font(.title3.bold())
                            Text("\(strings.codeSentTo) \(phone)")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            TextField(strings.enterCodeHint, text: $codeInput)
                                .keyboardType(.numberPad)
                                .font(.title2.monospaced())
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                telegram.submitCode(codeInput)
                            } label: {
                                Text(strings.signIn)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                            Button(strings.resendCode) {
                                telegram.resendCode()
                            }
                        }

                    case .twoFactorPassword(let hint):
                        VStack(alignment: .leading, spacing: 14) {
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
                                telegram.submitPassword(passwordInput)
                            } label: {
                                Text(strings.signIn)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                        }

                    case .registration:
                        VStack(alignment: .leading, spacing: 14) {
                            Text(strings.registrationTitle)
                                .font(.title3.bold())
                            TextField(strings.firstName, text: $firstNameInput)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            TextField(strings.lastName, text: $lastNameInput)
                                .padding()
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            Button {
                                telegram.registerUser(firstName: firstNameInput, lastName: lastNameInput)
                            } label: {
                                Text(strings.continueAction)
                                    .font(.headline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 15)
                                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.white)
                            }
                        }

                    case .ready:
                        EmptyView()
                    }

                    if let err = telegram.authError {
                        Text(err)
                            .font(.footnote)
                            .foregroundStyle(.red)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(20)
            }
            .sheet(isPresented: $showVpnSheet) {
                NavigationStack {
                    VpnSettingsScreen(strings: strings, palette: palette)
                        .toolbar {
                            ToolbarItem(placement: .topBarTrailing) {
                                Button(strings.close) { showVpnSheet = false }
                            }
                        }
                }
            }
        }
    }

    private var connectionLabel: String {
        switch telegram.connectionStatus {
        case .ready: return strings.connected
        case .updating: return strings.updating
        case .waitingForNetwork: return strings.waitingNetwork
        case .connectingToProxy: return "Подключение через прокси…"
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
    @EnvironmentObject private var telegram: FluxTelegramClient
    @EnvironmentObject private var vpn: FluxVpnViewModel
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var selectedTab = 0 // 0 all, 1 channels, 2 unread
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var showSettings = false

    private var visibleChats: [FluxChatItem] {
        let base = (!searchQuery.isEmpty ? telegram.searchResults : telegram.chats)
        switch selectedTab {
        case 1: return base.filter { $0.isChannel }
        case 2: return base.filter { $0.unreadCount > 0 }
        default: return base
        }
    }

    var body: some View {
        NavigationStack {
            ZStack(alignment: .bottomTrailing) {
                VStack(spacing: 0) {
                    // Floating translucent pastel header
                    FluxTranslucentHeader(palette: palette) {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(strings.chatsAndCommunities)
                                    .font(.headline.bold())
                                HStack(spacing: 6) {
                                    Circle()
                                        .fill(telegram.connectionStatus == .ready ? palette.primary : Color.orange)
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
                            NavigationLink {
                                VpnSettingsScreen(strings: strings, palette: palette)
                            } label: {
                                Image(systemName: vpn.isVpnEnabled ? "lock.shield.fill" : "shield")
                                    .foregroundStyle(vpn.isVpnEnabled ? palette.primary : .primary)
                                    .frame(width: 38, height: 38)
                                    .background(Color.primary.opacity(0.06), in: Circle())
                            }
                        }

                        if isSearching {
                            TextField(strings.searchContacts, text: $searchQuery)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(Color(.systemBackground).opacity(0.75), in: RoundedRectangle(cornerRadius: 12))
                                .padding(.top, 8)
                                .onChange(of: searchQuery) { newValue in
                                    Task { await telegram.searchChats(newValue) }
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
                                .font(.system(size: 44))
                                .foregroundStyle(palette.primary.opacity(0.7))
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
                        List(visibleChats) { chat in
                            NavigationLink(value: chat) {
                                ChatRowView(chat: chat, palette: palette)
                            }
                            .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
                        }
                        .listStyle(.plain)
                        .refreshable {
                            await telegram.loadMainChats()
                        }
                    }
                }

                // Floating Settings Button
                Button {
                    showSettings = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "gearshape.fill")
                        Text(strings.settings)
                            .fontWeight(.semibold)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 13)
                    .background(palette.primary, in: Capsule())
                    .foregroundStyle(.white)
                    .shadow(color: Color.black.opacity(0.18), radius: 10, x: 0, y: 4)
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
        }
    }

    private var connectionText: String {
        switch telegram.connectionStatus {
        case .ready: return strings.connected
        case .updating: return strings.updating
        case .waitingForNetwork: return strings.waitingNetwork
        case .connectingToProxy: return "Proxy…"
        case .connecting: return strings.connecting
        }
    }
}

private struct ChatRowView: View {
    let chat: FluxChatItem
    let palette: FluxPalette

    var body: some View {
        HStack(spacing: 12) {
            Circle()
                .fill(
                    LinearGradient(
                        colors: [palette.primary.opacity(0.85), palette.secondary.opacity(0.85)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: 50, height: 50)
                .overlay(
                    Text(chat.initials)
                        .font(.headline.bold())
                        .foregroundStyle(.white)
                )

            VStack(alignment: .leading, spacing: 4) {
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
                            .padding(.vertical, 3)
                            .background(chat.isMuted ? Color.secondary.opacity(0.35) : palette.primary, in: Capsule())
                            .foregroundStyle(.white)
                    }
                }
            }
        }
        .padding(.vertical, 2)
    }
}

// MARK: - Chat Detail Screen

private struct ChatDetailScreen: View {
    @EnvironmentObject private var telegram: FluxTelegramClient
    let chat: FluxChatItem
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var draftText = ""
    @State private var replyingTo: FluxMessageItem? = nil
    @State private var editingMessage: FluxMessageItem? = nil
    @State private var pickedPhotoItem: PhotosPickerItem? = nil
    @Environment(\.dismiss) private var dismiss

    private var messages: [FluxMessageItem] {
        telegram.messagesByChat[chat.id] ?? []
    }

    var body: some View {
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
                        Text(chat.isChannel ? strings.channels : (chat.isGroup ? strings.groups : strings.connected))
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    if let uid = chat.peerUserId {
                        Button {
                            Task { await telegram.startCall(userId: uid, isVideo: false) }
                        } label: {
                            Image(systemName: "phone.fill")
                                .font(.subheadline)
                                .foregroundStyle(palette.primary)
                                .frame(width: 36, height: 36)
                                .background(Color.primary.opacity(0.06), in: Circle())
                        }
                        Button {
                            Task { await telegram.startCall(userId: uid, isVideo: true) }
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
                    LazyVStack(spacing: 8) {
                        ForEach(messages) { msg in
                            MessageBubble(msg: msg, strings: strings, palette: palette)
                                .id(msg.id)
                                .contextMenu {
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
                                        Task { await telegram.deleteMessage(chatId: chat.id, messageId: msg.id, revoke: true) }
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

            // Reply / Edit Banner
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
                            await telegram.sendPhoto(chatId: chat.id, imageData: data)
                        }
                        pickedPhotoItem = nil
                    }
                }

                TextField(strings.messagePlaceholder, text: $draftText, axis: .vertical)
                    .lineLimit(1...5)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 20))

                Button {
                    let text = draftText
                    let replyId = replyingTo?.id ?? 0
                    let editTarget = editingMessage
                    draftText = ""
                    replyingTo = nil
                    editingMessage = nil
                    Task {
                        if let editTarget {
                            await telegram.editMessage(chatId: chat.id, messageId: editTarget.id, newText: text)
                        } else {
                            await telegram.sendText(chatId: chat.id, text: text, replyToId: replyId)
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
        .navigationBarBackButtonHidden(true)
        .onAppear {
            Task { await telegram.openChat(chat.id) }
        }
        .onDisappear {
            telegram.closeChat(chat.id)
        }
    }
}

private struct MessageBubble: View {
    let msg: FluxMessageItem
    let strings: FluxStrings
    let palette: FluxPalette

    var body: some View {
        HStack {
            if msg.isOutgoing { Spacer(minLength: 48) }
            VStack(alignment: .leading, spacing: 4) {
                if !msg.isOutgoing && !msg.senderName.isEmpty {
                    Text(msg.senderName)
                        .font(.caption.bold())
                        .foregroundStyle(palette.primary)
                }
                if let path = msg.localPhotoPath, let img = UIImage(contentsOfFile: path) {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: 230, maxHeight: 260)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                } else if let mediaLabel = msg.mediaLabel, msg.text.isEmpty {
                    Text(mediaLabel)
                        .font(.subheadline)
                        .italic()
                }
                if !msg.text.isEmpty {
                    Text(msg.text)
                        .font(.body)
                }
                HStack(spacing: 4) {
                    if msg.isEdited {
                        Text(strings.editedLabel).font(.caption2)
                    }
                    Text(formatUnixTime(msg.date))
                        .font(.caption2)
                }
                .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.78) : Color.secondary)
                .frame(maxWidth: .infinity, alignment: .trailing)
            }
            .padding(.horizontal, 13)
            .padding(.vertical, 9)
            .background(
                msg.isOutgoing
                    ? AnyShapeStyle(LinearGradient(colors: [palette.primary, palette.secondary], startPoint: .topLeading, endPoint: .bottomTrailing))
                    : AnyShapeStyle(Color(.secondarySystemBackground)),
                in: RoundedRectangle(cornerRadius: 19, style: .continuous)
            )
            .shadow(color: Color.black.opacity(msg.isOutgoing ? 0.10 : 0.04), radius: 5, x: 0, y: 2)
            .foregroundStyle(msg.isOutgoing ? Color.white : Color.primary)
            if !msg.isOutgoing { Spacer(minLength: 48) }
        }
    }
}

// MARK: - Settings & VPN Screens

private struct SettingsScreen: View {
    @EnvironmentObject private var telegram: FluxTelegramClient
    @EnvironmentObject private var vpn: FluxVpnViewModel
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"

    let strings: FluxStrings
    let palette: FluxPalette

    var body: some View {
        List {
            Section {
                HStack(spacing: 14) {
                    Circle()
                        .fill(palette.primary)
                        .frame(width: 58, height: 58)
                        .overlay(
                            Text(String(telegram.me.firstName.prefix(1)).uppercased().ifEmpty("F"))
                                .font(.title2.bold())
                                .foregroundStyle(.white)
                        )
                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(telegram.me.firstName) \(telegram.me.lastName)".trimmingCharacters(in: .whitespaces).ifEmpty("flux"))
                            .font(.headline)
                        if !telegram.me.username.isEmpty {
                            Text("@\(telegram.me.username)")
                                .font(.subheadline)
                                .foregroundStyle(palette.primary)
                        }
                        if !telegram.me.phone.isEmpty {
                            Text("+\(telegram.me.phone)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(.vertical, 4)
            }

            Section(strings.vpnBypass) {
                NavigationLink {
                    VpnSettingsScreen(strings: strings, palette: palette)
                } label: {
                    Label {
                        VStack(alignment: .leading) {
                            Text(strings.vpnBypass)
                            Text(vpn.nodes.isEmpty ? "Подписка KMP" : "Серверов: \(vpn.nodes.count)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    } icon: {
                        Image(systemName: "lock.shield.fill")
                            .foregroundStyle(palette.primary)
                    }
                }
            }

            Section(strings.appearance) {
                Picker(strings.themeMode, selection: $themeMode) {
                    Text(strings.themeSystem).tag("system")
                    Text(strings.themeLight).tag("light")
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
                    Text("Kotlin Multiplatform + TDLib")
                        .foregroundStyle(.secondary)
                }
            }

            Section {
                Button(role: .destructive) {
                    telegram.logOut()
                } label: {
                    Text(strings.logOut)
                }
            }
        }
        .navigationTitle(strings.settings)
    }
}

struct VpnSettingsScreen: View {
    @EnvironmentObject private var vpn: FluxVpnViewModel
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var copiedNodeId: String? = nil

    var body: some View {
        List {
            Section {
                Toggle(isOn: Binding(
                    get: { vpn.isVpnEnabled },
                    set: { enabled in Task { await vpn.togglePower(enabled) } }
                )) {
                    Label {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(vpn.isVpnEnabled ? strings.vpnDisconnect : strings.vpnEnableAction)
                                .font(.headline)
                            Text(vpn.statusMessage.isEmpty ? "KMP парсер подписки + прокси TDLib" : vpn.statusMessage)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    } icon: {
                        Image(systemName: vpn.isVpnEnabled ? "power.circle.fill" : "power.circle")
                            .font(.title2)
                            .foregroundStyle(vpn.isVpnEnabled ? palette.primary : .secondary)
                    }
                }
            }

            Section(strings.vpnSubscriptionUrl) {
                TextField("https://...", text: $vpn.subscriptionUrl)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .keyboardType(.URL)
                Button {
                    Task { await vpn.refreshServers() }
                } label: {
                    HStack {
                        if vpn.isLoading { ProgressView().padding(.trailing, 6) }
                        Text(strings.vpnRefreshPing)
                    }
                }
            }

            Section(strings.vpnServersTitle) {
                if vpn.nodes.isEmpty {
                    Text(strings.vpnNoServers)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(vpn.nodes, id: \.id) { node in
                        let ping = vpn.pingsMs[node.id] ?? Int.max
                        let isSelected = vpn.activeNodeId == node.id && vpn.isVpnEnabled
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                Text(node.name)
                                    .font(.subheadline.bold())
                                Spacer()
                                if ping < Int.max {
                                    Text("\(ping) ms")
                                        .font(.caption.bold())
                                        .foregroundStyle(ping < 250 ? .green : .orange)
                                } else {
                                    Text(strings.vpnUnreachable)
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            HStack(spacing: 8) {
                                Text(node.proxyProtocol.label)
                                    .font(.caption2.bold())
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(palette.primary.opacity(0.15), in: Capsule())
                                Text("\(node.host):\(node.port)")
                                    .font(.caption.monospaced())
                                    .foregroundStyle(.secondary)
                                Spacer()
                                if node.proxyProtocol == .mtproto || node.proxyProtocol == .socks5 || node.proxyProtocol == .http {
                                    Button(isSelected ? "Активен" : "Подключить") {
                                        Task { await vpn.connect(node: node) }
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .tint(palette.primary)
                                    .controlSize(.small)
                                } else {
                                    Button(copiedNodeId == node.id ? "Скопировано" : "Копировать URI") {
                                        UIPasteboard.general.string = vpn.buildShareUri(for: node)
                                        copiedNodeId = node.id
                                    }
                                    .buttonStyle(.bordered)
                                    .controlSize(.small)
                                }
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
        }
        .navigationTitle(strings.vpnBypass)
    }
}

private func formatUnixTime(_ epoch: Int32) -> String {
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
