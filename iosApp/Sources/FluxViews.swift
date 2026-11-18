import SwiftUI
import UIKit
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

// MARK: - Segmented OTP Digit Boxes (Persistent Single Focus, Never Dismisses Keyboard)

private struct SegmentedOtpInput: View {
    @Binding var code: String
    let length: Int
    let palette: FluxPalette
    let onComplete: (String) -> Void

    @FocusState private var isOtpFocused: Bool

    private var sanitizedDigits: String {
        String(code.filter { $0.isNumber }.prefix(max(4, min(length, 8))))
    }

    var body: some View {
        let count = max(4, min(length, 8))
        let chars = Array(sanitizedDigits)
        ZStack {
            // Single hidden persistent capturing TextField so focus NEVER leaves on digit entry
            TextField("", text: $code)
                .keyboardType(.numberPad)
                .textContentType(.oneTimeCode)
                .focused($isOtpFocused)
                .frame(width: 1, height: 1)
                .opacity(0.01)
                .onChange(of: code) { newValue in
                    let digitsOnly = String(newValue.filter { $0.isNumber }.prefix(count))
                    if digitsOnly != newValue {
                        code = digitsOnly
                    }
                    if digitsOnly.count == count {
                        onComplete(digitsOnly)
                    }
                }

            HStack(spacing: 8) {
                ForEach(0..<count, id: \.self) { index in
                    let isFilled = index < chars.count
                    let isActive = isOtpFocused && (index == min(chars.count, count - 1))
                    let digitStr = isFilled ? String(chars[index]) : ""

                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(isFilled ? palette.primary.opacity(0.10) : Color(.secondarySystemBackground))
                        .frame(height: 54)
                        .frame(maxWidth: .infinity)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .strokeBorder(
                                    isActive ? palette.primary : (isFilled ? palette.primary.opacity(0.55) : Color.primary.opacity(0.12)),
                                    lineWidth: isActive ? 2.0 : 1.2
                                )
                        )
                        .overlay(
                            Text(digitStr)
                                .font(.title2.bold())
                                .monospacedDigit()
                                .foregroundStyle(.primary)
                                .scaleEffect(isFilled ? 1.0 : 0.7)
                                .animation(.spring(response: 0.22, dampingFraction: 0.72), value: isFilled)
                        )
                }
            }
            .contentShape(Rectangle())
            .onTapGesture {
                isOtpFocused = true
            }
        }
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                isOtpFocused = true
            }
        }
    }
}

// MARK: - Auth Flow Screen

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

                    authCardContent
                        .padding(20)
                        .fluxCard(cornerRadius: 22)
                }
                .padding(18)
            }
            .background(Color(.systemGroupedBackground).ignoresSafeArea())
        }
    }

    @ViewBuilder
    private var authCardContent: some View {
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
                SegmentedOtpInput(code: $codeInput, length: codeLength, palette: palette) { completed in
                    maxClient.submitCode(completed)
                }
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
                .disabled(maxClient.isAuthBusy || codeInput.count < 4)

                HStack {
                    Button(strings.resendCode) {
                        codeInput = ""
                        maxClient.resendCode()
                    }
                    Spacer()
                    Button(strings.changeNumber) {
                        codeInput = ""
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
    }

    private var connectionLabel: String {
        switch maxClient.connectionStatus {
        case .ready: return strings.connected
        case .updating: return strings.updating
        case .waitingForNetwork: return strings.waitingNetwork
        case .connecting: return strings.connecting
        }
    }
}

func generateQrImage(_ string: String) -> UIImage? {
    let context = CIContext()
    let filter = CIFilter.qrCodeGenerator()
    filter.message = Data(string.utf8)
    guard let output = filter.outputImage else { return nil }
    let scaled = output.transformed(by: CGAffineTransform(scaleX: 8, y: 8))
    guard let cg = context.createCGImage(scaled, from: scaled.extent) else { return nil }
    return UIImage(cgImage: cg)
}

// MARK: - Main Tabbed Shell

private struct MainShellScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var currentTab = 0
    @State private var navPath: [FluxChatItem] = []

    var body: some View {
        NavigationStack(path: $navPath) {
            TabView(selection: $currentTab) {
                ChatsTabView(strings: strings, palette: palette)
                    .tabItem {
                        Label(strings.chatsAndCommunities, systemImage: "bubble.left.and.bubble.right.fill")
                    }
                    .tag(0)

                CallsHistoryTabView(strings: strings, palette: palette)
                    .tabItem {
                        Label(strings.callsHistoryTitle, systemImage: "phone.fill")
                    }
                    .tag(1)

                DiscoveryQrTabView(strings: strings, palette: palette) { chat in
                    navPath.append(chat)
                }
                .tabItem {
                    Label(strings.discoveryTitle, systemImage: "qrcode.viewfinder")
                }
                .tag(2)

                SettingsScreen(strings: strings, palette: palette)
                    .tabItem {
                        Label(strings.settings, systemImage: "gearshape.fill")
                    }
                    .tag(3)
            }
            .tint(palette.primary)
            .navigationDestination(for: FluxChatItem.self) { chat in
                ChatDetailScreen(chat: chat, strings: strings, palette: palette)
            }
        }
    }
}

private struct ChatsTabView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_compact_mode") private var compactMode: Bool = false
    @AppStorage("flux_glass_header") private var glassHeader: Bool = true
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var selectedFilter = 0
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var showNewChatAlert = false
    @State private var newGroupTitle = ""

    private var visibleChats: [FluxChatItem] {
        let base = (!searchQuery.isEmpty ? maxClient.searchResults : maxClient.chats)
        switch selectedFilter {
        case 1: return base.filter { $0.isChannel }
        case 2: return base.filter { $0.unreadCount > 0 }
        default: return base
        }
    }

    var body: some View {
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()

            VStack(spacing: 0) {
                FluxTranslucentHeader(palette: palette, useGlass: glassHeader) {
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
                            withAnimation(.spring(response: 0.28, dampingFraction: 0.8)) { isSearching.toggle() }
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
                            .background(Color(.systemBackground).opacity(0.9), in: RoundedRectangle(cornerRadius: 12))
                            .padding(.top, 8)
                            .onChange(of: searchQuery) { newValue in
                                Task { await maxClient.searchChats(newValue) }
                            }
                    }

                    Picker("", selection: $selectedFilter) {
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
                        Text(selectedFilter == 2 ? strings.noUnreadSubtitle : (selectedFilter == 1 ? strings.noChannelsSubtitle : strings.noChatsSubtitle))
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 36)
                        Spacer()
                    }
                } else {
                    ScrollView {
                        LazyVStack(spacing: compactMode ? 6 : 10) {
                            ForEach(visibleChats) { chat in
                                NavigationLink(value: chat) {
                                    ChatRowView(chat: chat, palette: palette, compact: compactMode)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, compactMode ? 8 : 12)
                                        .fluxCard(cornerRadius: compactMode ? 14 : 18)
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
                    }
                    .refreshable {
                        await maxClient.loadMainChats()
                    }
                }
            }
        }
        .alert(strings.newChat, isPresented: $showNewChatAlert) {
            TextField("Название", text: $newGroupTitle)
            Button(strings.newGroup) {
                if !newGroupTitle.trimmingCharacters(in: .whitespaces).isEmpty {
                    maxClient.createGroupOrChannel(title: newGroupTitle, isChannel: false)
                    newGroupTitle = ""
                }
            }
            Button(strings.newChannel) {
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
    var compact: Bool = false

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
                    .frame(width: compact ? 42 : 52, height: compact ? 42 : 52)
                    .overlay(
                        Text(chat.initials)
                            .font((compact ? Font.subheadline : Font.headline).bold())
                            .foregroundStyle(.white)
                    )
                if chat.isOnline {
                    Circle()
                        .fill(Color.green)
                        .frame(width: 12, height: 12)
                        .overlay(Circle().stroke(Color.white, lineWidth: 2))
                }
            }

            VStack(alignment: .leading, spacing: 3) {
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

// MARK: - Calls History Tab

private struct CallsHistoryTabView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette

    var body: some View {
        VStack(spacing: 0) {
            FluxTranslucentHeader(palette: palette) {
                HStack {
                    Text(strings.callsHistoryTitle)
                        .font(.headline.bold())
                    Spacer()
                    if !maxClient.callHistory.isEmpty {
                        Button(strings.clearHistory) {
                            maxClient.clearCallHistory()
                        }
                        .font(.caption.bold())
                        .foregroundStyle(.red)
                    }
                }
            }

            if maxClient.callHistory.isEmpty {
                VStack(spacing: 12) {
                    Spacer()
                    Image(systemName: "phone.badge.waveform")
                        .font(.system(size: 46))
                        .foregroundStyle(palette.primary.opacity(0.75))
                    Text(strings.noCallsYet)
                        .font(.headline)
                        .foregroundStyle(.secondary)
                    Spacer()
                }
            } else {
                List(maxClient.callHistory) { rec in
                    HStack(spacing: 12) {
                        Circle()
                            .fill(rec.isMissed ? Color.red.opacity(0.15) : palette.primary.opacity(0.15))
                            .frame(width: 44, height: 44)
                            .overlay(
                                Image(systemName: rec.isVideo ? "video.fill" : (rec.isOutgoing ? "phone.arrow.up.right" : "phone.arrow.down.left"))
                                    .foregroundStyle(rec.isMissed ? Color.red : palette.primary)
                            )
                        VStack(alignment: .leading, spacing: 3) {
                            Text(rec.peerName)
                                .font(.subheadline.bold())
                            Text("\(formatUnixTime(rec.timestampSec)) • \(rec.durationSec > 0 ? SharedFormatting.shared.formatDuration(seconds: Int32(rec.durationSec)) : (rec.isMissed ? "Пропущен" : ""))")
                                .font(.caption)
                                .foregroundStyle(rec.isMissed ? .red : .secondary)
                        }
                        Spacer()
                        Button {
                            Task { await maxClient.startCall(userId: rec.peerUserId, peerName: rec.peerName, isVideo: rec.isVideo) }
                        } label: {
                            Image(systemName: rec.isVideo ? "video.fill" : "phone.fill")
                                .foregroundStyle(palette.primary)
                                .padding(10)
                                .background(palette.primary.opacity(0.12), in: Circle())
                        }
                    }
                }
                .listStyle(.insetGrouped)
            }
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
    }
}

// MARK: - Discovery & MAX QR Tab

private struct DiscoveryQrTabView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette
    let onOpenChat: (FluxChatItem) -> Void

    @State private var phoneQuery = ""
    @State private var foundUser: FluxUserItem? = nil
    @State private var lookupDone = false
    @State private var qrApproveInput = ""
    @State private var qrApproveStatus: String? = nil

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                FluxTranslucentHeader(palette: palette) {
                    HStack {
                        Text(strings.discoveryTitle)
                            .font(.headline.bold())
                        Spacer()
                    }
                }

                // My MAX QR Card
                VStack(spacing: 12) {
                    Text(strings.myQrCard)
                        .font(.headline)
                    let qrPayload = maxClient.me.username.isEmpty
                        ? "https://max.ru/u/\(maxClient.me.id)"
                        : "https://max.ru/\(maxClient.me.username)"
                    if let img = generateQrImage(qrPayload) {
                        Image(uiImage: img)
                            .interpolation(.none)
                            .resizable()
                            .scaledToFit()
                            .frame(width: 170, height: 170)
                            .padding(10)
                            .background(Color.white, in: RoundedRectangle(cornerRadius: 18))
                    }
                    Text(maxClient.me.fullName)
                        .font(.subheadline.bold())
                }
                .frame(maxWidth: .infinity)
                .padding(18)
                .fluxCard(cornerRadius: 20)
                .padding(.horizontal, 16)

                // Find by phone
                VStack(alignment: .leading, spacing: 10) {
                    Text(strings.findByPhone)
                        .font(.headline)
                    HStack {
                        TextField(strings.phoneLookupHint, text: $phoneQuery)
                            .keyboardType(.phonePad)
                            .padding(12)
                            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14))
                        Button {
                            Task {
                                foundUser = await maxClient.findUserByPhone(phoneQuery)
                                lookupDone = true
                            }
                        } label: {
                            Image(systemName: "magnifyingglass")
                                .font(.headline)
                                .foregroundStyle(.white)
                                .padding(12)
                                .background(palette.primary, in: Circle())
                        }
                    }
                    if let user = foundUser {
                        HStack {
                            Text(user.fullName)
                                .font(.subheadline.bold())
                            Spacer()
                            Button(strings.writeMessage) {
                                Task {
                                    if let cid = await maxClient.openOrCreateDialog(userId: user.id) {
                                        let chat = maxClient.chats.first(where: { $0.id == cid }) ?? FluxChatItem(
                                            id: cid,
                                            title: user.fullName,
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
                                            avatarUrl: user.avatarUrl,
                                            peerUserId: user.id,
                                            isOnline: user.isOnline,
                                            memberCount: 2
                                        )
                                        onOpenChat(chat)
                                    }
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(palette.primary)
                        }
                        .padding(.top, 4)
                    } else if lookupDone {
                        Text("Пользователь не найден")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(18)
                .fluxCard(cornerRadius: 20)
                .padding(.horizontal, 16)

                // Approve QR login on Desktop/Web
                VStack(alignment: .leading, spacing: 10) {
                    Text(strings.scanOrApproveQr)
                        .font(.headline)
                    TextField(strings.qrLinkPlaceholder, text: $qrApproveInput)
                        .padding(12)
                        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14))
                    Button {
                        Task {
                            let err = await maxClient.approveQrLogin(qrApproveInput)
                            qrApproveStatus = err ?? strings.qrApprovedSuccess
                        }
                    } label: {
                        Text(strings.approveQrAction)
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(palette.primary, in: RoundedRectangle(cornerRadius: 14))
                            .foregroundStyle(.white)
                    }
                    if let status = qrApproveStatus {
                        Text(status)
                            .font(.caption)
                            .foregroundStyle(status == strings.qrApprovedSuccess ? Color.green : Color.red)
                    }
                }
                .padding(18)
                .fluxCard(cornerRadius: 20)
                .padding(.horizontal, 16)
            }
            .padding(.bottom, 24)
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
    }
}

// MARK: - Settings Screen (Expanded Appearance Studio)

private struct SettingsScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"
    @AppStorage("flux_wallpaper_id") private var wallpaperId: String = "pastel_breeze"
    @AppStorage("flux_bubble_radius") private var bubbleRadius: Double = 20
    @AppStorage("flux_compact_mode") private var compactMode: Bool = false
    @AppStorage("flux_glass_header") private var glassHeader: Bool = true
    @AppStorage("flux_animations_enabled") private var animationsEnabled: Bool = true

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

                Picker(strings.chatWallpaperLabel, selection: $wallpaperId) {
                    ForEach(SharedThemeTokens.shared.wallpapers, id: \.id) { wp in
                        Text(langCode == "en" ? wp.titleEn : wp.titleRu).tag(wp.id)
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(strings.bubbleRoundnessLabel)
                        Spacer()
                        Text("\(Int(bubbleRadius)) pt")
                            .font(.caption)
                            .monospacedDigit()
                            .foregroundStyle(.secondary)
                    }
                    Slider(value: $bubbleRadius, in: 10...26, step: 1)
                        .tint(palette.primary)
                }

                // Live Preview Bubble
                HStack {
                    Spacer()
                    Text("flux • MAX ✨")
                        .font(.subheadline)
                        .foregroundStyle(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 9)
                        .background(
                            LinearGradient(colors: [palette.primary, palette.secondary], startPoint: .topLeading, endPoint: .bottomTrailing),
                            in: RoundedRectangle(cornerRadius: bubbleRadius, style: .continuous)
                        )
                }
                .padding(.vertical, 4)

                Toggle(strings.compactModeLabel, isOn: $compactMode)
                Toggle(strings.glassHeaderLabel, isOn: $glassHeader)
                Toggle(strings.animationsEnabledLabel, isOn: $animationsEnabled)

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

func formatUnixTime(_ epoch: Int64) -> String {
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
