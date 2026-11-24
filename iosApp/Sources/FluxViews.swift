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
    @AppStorage("flux_ios_bg_agreement_v11") private var acceptedBgAgreement: Bool = false
    @AppStorage("flux_m3_expressive") private var m3Expressive: Bool = false
    @AppStorage("flux_anim_speed") private var animSpeed: String = "slow"
    @AppStorage("flux_custom_colors_enabled") private var customColorsEnabled: Bool = false
    @AppStorage("flux_custom_primary_hex") private var customPrimaryHex: String = "#3B82F6"
    @AppStorage("flux_custom_outgoing_hex") private var customOutgoingHex: String = "#2563EB"
    @AppStorage("flux_custom_incoming_hex") private var customIncomingHex: String = "#FFFFFF"
    @AppStorage("flux_custom_wall_top_hex") private var customWallTopHex: String = "#F4F8FF"
    @AppStorage("flux_custom_wall_bottom_hex") private var customWallBottomHex: String = "#E4EEFF"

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
        FluxPalette.fromShared(
            presetId: paletteId,
            dark: effectiveDark,
            customEnabled: customColorsEnabled,
            customPrimaryHex: customPrimaryHex,
            customOutgoingHex: customOutgoingHex,
            customIncomingHex: customIncomingHex,
            customWallTopHex: customWallTopHex,
            customWallBottomHex: customWallBottomHex,
            m3Expressive: m3Expressive
        )
    }

    var body: some View {
        ZStack {
            Group {
                if !acceptedTerms {
                    WelcomeScreen(strings: strings, palette: palette, animSpeed: animSpeed) {
                        withAnimation(FluxMotion.flow(speed: animSpeed)) {
                            acceptedTerms = true
                        }
                    }
                    .transition(.opacity.combined(with: .scale(scale: 0.96)))
                } else if !acceptedBgAgreement {
                    IosNotificationAgreementScreen(palette: palette, animSpeed: animSpeed) { enableKeepAlive in
                        if enableKeepAlive {
                            FluxIosBackgroundKeepAlive.shared.requestNotificationsAndAlwaysLocation()
                        } else {
                            FluxIosBackgroundKeepAlive.shared.setEnabled(false)
                        }
                        withAnimation(FluxMotion.flow(speed: animSpeed)) {
                            acceptedBgAgreement = true
                        }
                    }
                    .transition(.opacity.combined(with: .scale(scale: 0.96)))
                } else if maxClient.authStage != .ready {
                    AuthFlowScreen(strings: strings, palette: palette, animSpeed: animSpeed)
                        .transition(.opacity.combined(with: .move(edge: .trailing)))
                } else {
                    MainShellScreen(strings: strings, palette: palette, animSpeed: animSpeed)
                        .transition(.opacity.combined(with: .scale(scale: 0.98)))
                }
            }
            .animation(FluxMotion.flow(speed: animSpeed), value: acceptedTerms)
            .animation(FluxMotion.flow(speed: animSpeed), value: acceptedBgAgreement)
            .animation(FluxMotion.flow(speed: animSpeed), value: maxClient.authStage)

            if let call = maxClient.activeCall {
                FluxCallOverlayView(call: call, strings: strings, palette: palette)
                    .transition(.opacity.combined(with: .scale(scale: 0.96)))
                    .zIndex(50)
            }
        }
        .animation(FluxMotion.spring(speed: animSpeed), value: maxClient.activeCall?.id)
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
    let animSpeed: String
    let onAccept: () -> Void

    @State private var appeared = false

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
                                .scaleEffect(appeared ? 1.0 : 0.84)
                                .opacity(appeared ? 1.0 : 0.0)
                            Text(strings.appName)
                                .font(.system(size: 40, weight: .bold, design: .rounded))
                                .offset(y: appeared ? 0 : 12)
                                .opacity(appeared ? 1.0 : 0.0)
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
                        .background(palette.primary.opacity(0.12), in: Capsule())
                }
                .padding(.top, 26)
                .offset(y: appeared ? 0 : 18)
                .opacity(appeared ? 1.0 : 0.0)

                Spacer()
            }

            Button(action: onAccept) {
                Text(strings.acceptAndContinue)
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(palette.primary, in: RoundedRectangle(cornerRadius: palette.isExpressive ? 26 : 20, style: .continuous))
                    .foregroundStyle(.white)
                    .shadow(color: palette.primary.opacity(0.28), radius: 12, x: 0, y: 6)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 32)
            .scaleEffect(appeared ? 1.0 : 0.94)
            .opacity(appeared ? 1.0 : 0.0)
        }
        .onAppear {
            withAnimation(FluxMotion.flow(speed: animSpeed)) {
                appeared = true
            }
        }
    }
}

// MARK: - Mandatory iOS-Only First-Launch Notification & Location Agreement

private struct IosNotificationAgreementScreen: View {
    let palette: FluxPalette
    let animSpeed: String
    let onFinish: (Bool) -> Void

    @State private var appeared = false

    var body: some View {
        ZStack {
            Color(.systemBackground).ignoresSafeArea()

            ScrollView {
                VStack(spacing: 18) {
                    ZStack {
                        Circle()
                            .fill(palette.primary.opacity(0.15))
                            .frame(width: 84, height: 84)
                        Image(systemName: "bell.badge.fill")
                            .font(.system(size: 38))
                            .foregroundStyle(palette.primary)
                    }
                    .padding(.top, 28)

                    Text("Пользовательское соглашение (iPhone)")
                        .font(.title2.bold())
                        .multilineTextAlignment(.center)

                    VStack(alignment: .leading, spacing: 12) {
                        HStack(alignment: .top, spacing: 10) {
                            Image(systemName: "exclamationmark.triangle.fill")
                                .foregroundStyle(.orange)
                                .font(.title3)
                            Text("РАЗРЕШИТЕ ПОСТОЯННЫЙ ДОСТУП К ГЕОЛОКАЦИИ («ВСЕГДА») ДЛЯ УВЕДОМЛЕНИЙ, ИНАЧЕ ВЫ НЕ СМОЖЕТЕ ПОЛУЧАТЬ УВЕДОМЛЕНИЯ!")
                                .font(.subheadline.bold())
                                .foregroundStyle(.primary)
                        }

                        Divider()

                        Text("Почему это нужно на iPhone:")
                            .font(.subheadline.bold())

                        Text("• iOS автоматически останавливает сетевое соединение с MAX, когда приложение свёрнуто.\n• Чтобы Flux мог доставлять уведомления о новых сообщениях в фоне, используется геолокация с минимальной точностью (3 км).\n• Ваши координаты никуда не передаются, не сохраняются и не используются для отслеживания.\n• В статус-баре iPhone может отображаться синяя стрелка/индикатор геолокации.\n• Вы всегда сможете включить или отключить этот режим позже в Настройках приложения.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .padding(16)
                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .strokeBorder(palette.primary.opacity(0.35), lineWidth: 1.2)
                    )

                    VStack(spacing: 10) {
                        Button {
                            onFinish(true)
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "location.fill")
                                Text("Принять и разрешить («Всегда»)")
                                    .font(.headline)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 15)
                            .background(palette.primary, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .foregroundStyle(.white)
                            .shadow(color: palette.primary.opacity(0.25), radius: 10, x: 0, y: 5)
                        }

                        Button {
                            onFinish(false)
                        } label: {
                            Text("Продолжить без фоновых уведомлений")
                                .font(.subheadline.weight(.medium))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.top, 6)
                    .padding(.bottom, 24)
                }
                .padding(.horizontal, 22)
                .opacity(appeared ? 1.0 : 0.0)
                .offset(y: appeared ? 0 : 14)
            }
        }
        .onAppear {
            withAnimation(FluxMotion.flow(speed: animSpeed)) {
                appeared = true
            }
        }
    }
}

// MARK: - Segmented OTP Digit Boxes (Persistent Single Focus, Never Dismisses Keyboard)

private struct SegmentedOtpInput: View {
    @Binding var code: String
    let length: Int
    let palette: FluxPalette
    let animSpeed: String
    let onComplete: (String) -> Void

    @FocusState private var isOtpFocused: Bool

    private var sanitizedDigits: String {
        String(code.filter { $0.isNumber }.prefix(max(4, min(length, 8))))
    }

    var body: some View {
        let count = max(4, min(length, 8))
        let chars = Array(sanitizedDigits)
        ZStack {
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

                    RoundedRectangle(cornerRadius: palette.isExpressive ? 18 : 14, style: .continuous)
                        .fill(isFilled ? palette.primary.opacity(0.11) : Color(.secondarySystemBackground))
                        .frame(height: 54)
                        .frame(maxWidth: .infinity)
                        .overlay(
                            RoundedRectangle(cornerRadius: palette.isExpressive ? 18 : 14, style: .continuous)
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
                                .scaleEffect(isFilled ? 1.0 : 0.72)
                                .animation(FluxMotion.spring(speed: animSpeed), value: isFilled)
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
    let animSpeed: String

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
                        .clipShape(RoundedRectangle(cornerRadius: palette.isExpressive ? 30 : 26, style: .continuous))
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
                        .animation(FluxMotion.flow(speed: animSpeed), value: maxClient.authStage)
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
                SegmentedOtpInput(code: $codeInput, length: codeLength, palette: palette, animSpeed: animSpeed) { completed in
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
    let animSpeed: String

    @State private var currentTab = 0
    @State private var navPath: [FluxChatItem] = []

    var body: some View {
        NavigationStack(path: $navPath) {
            ZStack(alignment: .top) {
                let totalUnread = maxClient.chats.filter { !$0.isArchived && !$0.isMuted }.reduce(0) { $0 + $1.unreadCount }
                TabView(selection: $currentTab) {
                    ChatsTabView(strings: strings, palette: palette, animSpeed: animSpeed)
                        .tabItem {
                            Label(strings.chatsAndCommunities, systemImage: "bubble.left.and.bubble.right.fill")
                        }
                        .badge(totalUnread > 0 ? totalUnread : 0)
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

                    SettingsScreen(strings: strings, palette: palette) { chat in
                        currentTab = 0
                        navPath.append(chat)
                    }
                    .tabItem {
                        Label(strings.settings, systemImage: "gearshape.fill")
                    }
                    .tag(3)
                }
                .tint(palette.primary)

                if let banner = maxClient.pendingDeepLinkBanner {
                    HStack(spacing: 10) {
                        Image(systemName: "link.circle.fill")
                            .foregroundStyle(palette.primary)
                        Text(banner)
                            .font(.caption.bold())
                            .lineLimit(2)
                        Spacer()
                        Button {
                            withAnimation(FluxMotion.flow(speed: animSpeed)) {
                                maxClient.pendingDeepLinkBanner = nil
                            }
                        } label: {
                            Image(systemName: "xmark")
                                .font(.caption.bold())
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .fluxCard(cornerRadius: 16)
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
            .animation(FluxMotion.flow(speed: animSpeed), value: maxClient.pendingDeepLinkBanner)
            .navigationDestination(for: FluxChatItem.self) { chat in
                ChatDetailScreen(chat: chat, strings: strings, palette: palette)
            }
            .onChange(of: maxClient.pendingDeepLinkChat) { target in
                guard let target else { return }
                currentTab = 0
                if navPath.last?.id != target.id {
                    navPath.append(target)
                }
                maxClient.pendingDeepLinkChat = nil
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
    let animSpeed: String

    @State private var selectedFilter = "all"
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var showNewChatAlert = false
    @State private var newGroupTitle = ""
    @State private var showStoryComposer = false
    @State private var viewingStory: FluxStoryItem? = nil
    @State private var showFoldersSheet = false
    @State private var showAccountsSheet = false

    private var archivedCount: Int {
        maxClient.chats.filter { $0.isArchived }.count
    }

    private var visibleChats: [FluxChatItem] {
        let base = (!searchQuery.isEmpty ? maxClient.searchResults : maxClient.chats.filter { !$0.isArchived })
        switch selectedFilter {
        case "all": return base
        case "personal": return base.filter { !$0.isGroup && !$0.isChannel }
        case "channels": return base.filter { $0.isChannel }
        case "groups": return base.filter { $0.isGroup && !$0.isChannel }
        case "unread": return base.filter { $0.unreadCount > 0 }
        default:
            if let folder = maxClient.folders.first(where: { $0.id == selectedFilter }) {
                return base.filter { folder.chatIds.contains($0.id) }
            }
            return base
        }
    }

    var body: some View {
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()

            VStack(spacing: 0) {
                FluxTranslucentHeader(palette: palette, useGlass: glassHeader) {
                    HStack(spacing: 12) {
                        Button {
                            showAccountsSheet = true
                        } label: {
                            HStack(spacing: 9) {
                                FluxAvatarView(
                                    urlString: maxClient.me.avatarUrl,
                                    initials: String(maxClient.me.firstName.prefix(1)).ifEmpty("F"),
                                    size: 34,
                                    palette: palette,
                                    isOnline: maxClient.connectionStatus == .ready
                                )
                                VStack(alignment: .leading, spacing: 1) {
                                    HStack(spacing: 4) {
                                        Text(strings.chatsAndCommunities)
                                            .font(.headline.bold())
                                            .foregroundStyle(.primary)
                                        if maxClient.accountSlots.count > 1 {
                                            Image(systemName: "chevron.down.circle.fill")
                                                .font(.caption)
                                                .foregroundStyle(palette.primary)
                                        }
                                    }
                                    Text(connectionText)
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                        Spacer()
                        Button {
                            withAnimation(FluxMotion.spring(speed: animSpeed)) { isSearching.toggle() }
                            if !isSearching { searchQuery = "" }
                        } label: {
                            Image(systemName: isSearching ? "xmark" : "magnifyingglass")
                                .frame(width: 36, height: 36)
                                .background(Color.primary.opacity(0.06), in: Circle())
                        }
                        Button {
                            showNewChatAlert = true
                        } label: {
                            Image(systemName: "square.and.pencil")
                                .foregroundStyle(palette.primary)
                                .frame(width: 36, height: 36)
                                .background(Color.primary.opacity(0.06), in: Circle())
                        }
                    }

                    if isSearching {
                        TextField(strings.searchContacts, text: $searchQuery)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(Color(.systemBackground).opacity(0.95), in: RoundedRectangle(cornerRadius: 12))
                            .padding(.top, 8)
                            .transition(.opacity.combined(with: .move(edge: .top)))
                            .onChange(of: searchQuery) { newValue in
                                Task { await maxClient.searchChats(newValue) }
                            }
                    }

                    // Folder & filter chips strip (Android parity + custom MAX folders)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            folderChip(id: "all", title: strings.tabAll, count: 0)
                            folderChip(
                                id: "unread",
                                title: strings.tabUnread,
                                count: maxClient.chats.filter { $0.unreadCount > 0 }.count
                            )
                            folderChip(id: "personal", title: "Личные", count: 0)
                            folderChip(id: "groups", title: "Группы", count: 0)
                            folderChip(id: "channels", title: strings.tabChannels, count: 0)

                            ForEach(maxClient.folders) { folder in
                                folderChip(id: folder.id, title: folder.title, count: 0)
                            }

                            Button {
                                showFoldersSheet = true
                            } label: {
                                Image(systemName: "folder.badge.plus")
                                    .font(.caption.bold())
                                    .foregroundStyle(palette.primary)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(palette.primary.opacity(0.12), in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.top, 8)
                    }
                }

                if visibleChats.isEmpty {
                    VStack(spacing: 10) {
                        Spacer()
                        Image(systemName: "bubble.left.and.bubble.right")
                            .font(.system(size: 46))
                            .foregroundStyle(palette.primary.opacity(0.75))
                        Text(strings.noChatsTitle)
                            .font(.headline)
                        Text(selectedFilter == "unread" ? strings.noUnreadSubtitle : (selectedFilter == "channels" ? strings.noChannelsSubtitle : strings.noChatsSubtitle))
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 36)
                        Spacer()
                    }
                } else {
                    ScrollView {
                        LazyVStack(spacing: compactMode ? 6 : 10) {
                            FluxStoryStripView(
                                stories: maxClient.stories,
                                meName: maxClient.me.fullName,
                                palette: palette,
                                onAddStory: { showStoryComposer = true },
                                onSelectStory: { st in viewingStory = st },
                                onRefreshStories: { maxClient.refreshStories() }
                            )

                            if archivedCount > 0 && selectedFilter == "all" && searchQuery.isEmpty {
                                NavigationLink {
                                    FluxArchivedChatsView(strings: strings, palette: palette)
                                } label: {
                                    HStack(spacing: 12) {
                                        Circle()
                                            .fill(Color.secondary.opacity(0.18))
                                            .frame(width: compactMode ? 40 : 48, height: compactMode ? 40 : 48)
                                            .overlay(
                                                Image(systemName: "archivebox.fill")
                                                    .foregroundStyle(.secondary)
                                            )
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text("Архив чатов")
                                                .font(.subheadline.bold())
                                                .foregroundStyle(.primary)
                                            Text("Скрытых чатов: \(archivedCount)")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        Image(systemName: "chevron.right")
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(.tertiary)
                                    }
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .fluxCard(cornerRadius: compactMode ? 14 : 18)
                                }
                                .buttonStyle(.plain)
                            }

                            ForEach(visibleChats) { chat in
                                let activeDraft = maxClient.draftsByChat[chat.id] ?? chat.draftText
                                NavigationLink(value: chat) {
                                    ChatRowView(chat: chat, palette: palette, compact: compactMode, draftText: activeDraft)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, compactMode ? 8 : 11)
                                        .fluxCard(cornerRadius: compactMode ? 14 : 18)
                                }
                                .buttonStyle(.plain)
                                .transition(.opacity.combined(with: .move(edge: .bottom)))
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
                                    if chat.unreadCount > 0 {
                                        Button {
                                            maxClient.markChatRead(chatId: chat.id)
                                        } label: {
                                            Label("Отметить прочитанным", systemImage: "checkmark.message")
                                        }
                                    }
                                    Button {
                                        maxClient.toggleArchive(chatId: chat.id, archived: !chat.isArchived)
                                    } label: {
                                        Label(chat.isArchived ? "Убрать из архива" : "В архив", systemImage: "archivebox")
                                    }
                                    Divider()
                                    Button(role: .destructive) {
                                        if chat.isGroup || chat.isChannel {
                                            maxClient.leaveChat(chatId: chat.id)
                                        } else {
                                            maxClient.deleteChat(chatId: chat.id)
                                        }
                                    } label: {
                                        Label(
                                            (chat.isGroup || chat.isChannel) ? "Покинуть чат" : "Удалить чат",
                                            systemImage: (chat.isGroup || chat.isChannel) ? "rectangle.portrait.and.arrow.right" : "trash"
                                        )
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                        .animation(FluxMotion.flow(speed: animSpeed), value: visibleChats.count)
                    }
                    .refreshable {
                        maxClient.refreshStories()
                        await maxClient.loadMainChats()
                    }
                }
            }
        }
        .sheet(isPresented: $showStoryComposer) {
            FluxStoryComposerSheet(palette: palette)
                .environmentObject(maxClient)
        }
        .sheet(isPresented: $showAccountsSheet) {
            NavigationStack {
                FluxAccountsManagerView(palette: palette)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Готово") { showAccountsSheet = false }
                        }
                    }
            }
            .environmentObject(maxClient)
        }
        .sheet(isPresented: $showFoldersSheet) {
            NavigationStack {
                FluxFoldersSettingsView(palette: palette)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button("Готово") { showFoldersSheet = false }
                        }
                    }
            }
            .environmentObject(maxClient)
        }
        .fullScreenCover(item: $viewingStory) { story in
            let allStories = maxClient.stories
            let currentIdx = allStories.firstIndex(where: { $0.id == story.id })
            let prevStory: FluxStoryItem? = (currentIdx != nil && currentIdx! > 0) ? allStories[currentIdx! - 1] : nil
            let nextStory: FluxStoryItem? = (currentIdx != nil && currentIdx! + 1 < allStories.count) ? allStories[currentIdx! + 1] : nil
            FluxStoryViewerSheet(
                story: story,
                palette: palette,
                onMarkViewed: {
                    maxClient.markStoryViewed(storyId: story.id)
                },
                onPrev: prevStory.map { prev in { viewingStory = prev } },
                onNext: nextStory.map { next in { viewingStory = next } },
                onDelete: {
                    maxClient.deleteStory(storyId: story.id)
                    viewingStory = nil
                },
                onReact: { emoji in
                    let owner = story.authorId > 0 ? story.authorId : story.chatId
                    maxClient.reactToStory(
                        storyId: story.id,
                        ownerId: owner,
                        ownerType: story.ownerType,
                        emoji: emoji
                    )
                }
            )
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

    @ViewBuilder
    private func folderChip(id: String, title: String, count: Int) -> some View {
        let selected = selectedFilter == id
        Button {
            withAnimation(FluxMotion.spring(speed: animSpeed)) {
                selectedFilter = id
            }
        } label: {
            HStack(spacing: 5) {
                Text(title)
                    .font(.caption.weight(.semibold))
                if count > 0 {
                    Text("\(count)")
                        .font(.system(size: 10, weight: .bold))
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(selected ? Color.white.opacity(0.25) : palette.primary.opacity(0.18), in: Capsule())
                }
            }
            .foregroundStyle(selected ? .white : .primary)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(
                selected ? palette.primary : Color.primary.opacity(0.07),
                in: Capsule()
            )
        }
        .buttonStyle(.plain)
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
    var draftText: String = ""

    var body: some View {
        HStack(spacing: 12) {
            if chat.isSaved {
                Circle()
                    .fill(
                        LinearGradient(
                            colors: [palette.primary, palette.secondary],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .frame(width: compact ? 44 : 54, height: compact ? 44 : 54)
                    .overlay(
                        Image(systemName: "bookmark.fill")
                            .font(.system(size: compact ? 18 : 22, weight: .semibold))
                            .foregroundStyle(.white)
                    )
            } else {
                FluxAvatarView(
                    urlString: chat.avatarUrl,
                    initials: chat.initials,
                    size: compact ? 44 : 54,
                    palette: palette,
                    isOnline: chat.isOnline
                )
            }

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 5) {
                    if chat.isPinned {
                        Image(systemName: "pin.fill")
                            .font(.caption2)
                            .foregroundStyle(palette.primary)
                    }
                    Text(chat.title)
                        .font(.subheadline.bold())
                        .lineLimit(1)
                    if chat.isVerified {
                        FluxVerifiedBadgeView(size: 13)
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
                            .background(palette.primary.opacity(0.14), in: Capsule())
                            .foregroundStyle(palette.primary)
                    }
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
                    if let typing = chat.typingText, !typing.isEmpty {
                        Text(typing)
                            .font(.subheadline)
                            .foregroundStyle(palette.primary)
                            .lineLimit(1)
                    } else if !draftText.isEmpty {
                        HStack(spacing: 4) {
                            Text("Черновик:")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.red)
                            Text(draftText)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    } else {
                        Text(chat.lastMessage.isEmpty ? " " : chat.lastMessage)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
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
                    Image(systemName: "phone.fill")
                        .font(.system(size: 44))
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
    @State private var directLinkInput = ""
    @State private var showQrScanner = false
    @State private var showPhoneContacts = false

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                FluxTranslucentHeader(palette: palette) {
                    HStack {
                        Text(strings.discoveryTitle)
                            .font(.headline.bold())
                        Spacer()
                        Button {
                            showQrScanner = true
                        } label: {
                            Label("Сканер", systemImage: "qrcode.viewfinder")
                                .font(.caption.bold())
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(palette.primary.opacity(0.14), in: Capsule())
                                .foregroundStyle(palette.primary)
                        }
                        .buttonStyle(.plain)
                    }
                }

                // Quick iOS action pills: Scan QR & Phone Contacts Sync
                HStack(spacing: 12) {
                    Button {
                        showQrScanner = true
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "camera.viewfinder")
                                .font(.title3)
                                .foregroundStyle(palette.primary)
                            VStack(alignment: .leading, spacing: 1) {
                                Text("Сканировать QR")
                                    .font(.caption.bold())
                                    .foregroundStyle(.primary)
                                Text("Камерой iPhone")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                        }
                        .padding(14)
                        .fluxCard(cornerRadius: 18)
                    }
                    .buttonStyle(.plain)

                    Button {
                        showPhoneContacts = true
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "person.2.fill")
                                .font(.title3)
                                .foregroundStyle(Color.green)
                            VStack(alignment: .leading, spacing: 1) {
                                Text("Контакты")
                                    .font(.caption.bold())
                                    .foregroundStyle(.primary)
                                Text("MAX и iPhone")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                        }
                        .padding(14)
                        .fluxCard(cornerRadius: 18)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)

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
                    HStack(spacing: 5) {
                        Text(maxClient.me.fullName)
                            .font(.subheadline.bold())
                        if maxClient.me.isVerified {
                            FluxVerifiedBadgeView(size: 14)
                        }
                        FluxBadgeView(
                            userId: maxClient.me.id,
                            displayName: maxClient.me.fullName,
                            size: 17,
                            palette: palette
                        )
                    }
                }
                .frame(maxWidth: .infinity)
                .padding(18)
                .fluxCard(cornerRadius: 20)
                .padding(.horizontal, 16)

                // Direct max.ru link opener
                VStack(alignment: .leading, spacing: 10) {
                    Text("Прямая ссылка MAX (max.ru)")
                        .font(.headline)
                    HStack {
                        TextField("https://max.ru/...", text: $directLinkInput)
                            .autocapitalization(.none)
                            .disableAutocorrection(true)
                            .padding(12)
                            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14))
                        Button {
                            Task {
                                await maxClient.handleDeepLink(url: directLinkInput)
                                directLinkInput = ""
                            }
                        } label: {
                            Image(systemName: "arrow.right")
                                .font(.headline)
                                .foregroundStyle(.white)
                                .padding(12)
                                .background(palette.primary, in: Circle())
                        }
                    }
                }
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
                        HStack(spacing: 10) {
                            FluxAvatarView(
                                urlString: user.avatarUrl,
                                initials: String(user.fullName.prefix(1)),
                                size: 42,
                                palette: palette,
                                isOnline: user.isOnline
                            )
                            HStack(spacing: 5) {
                                Text(user.fullName)
                                    .font(.subheadline.bold())
                                if user.isVerified {
                                    FluxVerifiedBadgeView(size: 13)
                                }
                                FluxBadgeView(
                                    userId: user.id,
                                    displayName: user.fullName,
                                    size: 16,
                                    palette: palette
                                )
                            }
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
                                            isVerified: user.isVerified,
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
        .fullScreenCover(isPresented: $showQrScanner) {
            FluxQrScannerSheet(palette: palette) { scanned in
                if scanned.lowercased().contains("auth") || scanned.lowercased().contains("qr") {
                    qrApproveInput = scanned
                    Task {
                        let err = await maxClient.approveQrLogin(scanned)
                        qrApproveStatus = err ?? strings.qrApprovedSuccess
                    }
                } else {
                    Task { await maxClient.handleDeepLink(url: scanned) }
                }
            }
        }
        .sheet(isPresented: $showPhoneContacts) {
            FluxPhoneContactsSheet(palette: palette) { chat in
                onOpenChat(chat)
            }
            .environmentObject(maxClient)
        }
    }
}

// MARK: - Redesigned Modern iOS Settings Screen (Clean Telegram / Apple Native Style)

private struct FluxSettingsIconBadge: View {
    let icon: String
    let colors: [Color]

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: colors,
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: 30, height: 30)
            Image(systemName: icon)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(.white)
        }
    }
}

private struct SettingsScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var bgKeepAlive = FluxIosBackgroundKeepAlive.shared
    @AppStorage("flux_language") private var langCode: String = "ru"

    let strings: FluxStrings
    let palette: FluxPalette
    var onOpenChat: (FluxChatItem) -> Void = { _ in }

    @State private var showProfileEdit = false
    @State private var firstName = ""
    @State private var lastName = ""
    @State private var bio = ""
    @State private var cacheSizeLabel = ""
    @State private var copiedIdNotice = false
    @State private var avatarPickerItem: PhotosPickerItem? = nil
    @State private var isUploadingAvatar = false

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                profileHeroCard

                // Group 1: Accounts, Customization & Organization
                settingsGroup {
                    NavigationLink {
                        FluxAccountsManagerView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "person.2.crop.square.stack.fill",
                            colors: [Color(red: 0.24, green: 0.64, blue: 0.98), Color(red: 0.16, green: 0.44, blue: 0.94)],
                            title: "Аккаунты MAX",
                            subtitle: maxClient.accountSlots.count > 1 ? "Подключено: \(maxClient.accountSlots.count)" : "Мультиаккаунт и добавление слота"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxAppearanceSettingsView(strings: strings, palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "paintbrush.fill",
                            colors: [Color(red: 0.32, green: 0.56, blue: 0.98), Color(red: 0.54, green: 0.36, blue: 0.98)],
                            title: strings.appearance,
                            subtitle: "Темы, цвета, шрифт, обои, пузыри"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxFoldersSettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "folder.fill",
                            colors: [Color(red: 0.16, green: 0.72, blue: 0.95), Color(red: 0.12, green: 0.52, blue: 0.92)],
                            title: "Папки с чатами",
                            subtitle: maxClient.folders.isEmpty ? "Организуйте ваши чаты" : "Папок: \(maxClient.folders.count)"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxNotificationsSettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "bell.badge.fill",
                            colors: [Color(red: 0.98, green: 0.32, blue: 0.32), Color(red: 0.98, green: 0.52, blue: 0.24)],
                            title: "Уведомления на iPhone",
                            subtitle: bgKeepAlive.isEnabled && bgKeepAlive.isFullyAuthorized ? "Фон активен" : bgKeepAlive.statusLabelRu
                        )
                    }
                    .buttonStyle(.plain)
                }

                // Group 2: Privacy, Security, Network, Storage
                settingsGroup {
                    NavigationLink {
                        FluxPrivacySettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "eye.slash.fill",
                            colors: [Color(red: 0.20, green: 0.74, blue: 0.45), Color(red: 0.10, green: 0.58, blue: 0.40)],
                            title: "Приватность и удалёнки",
                            subtitle: maxClient.keepDeletedMessages ? "Режим удалёнок включён" : "Стандартная приватность"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxNetworkSettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "network.badge.shield.half.filled",
                            colors: [Color(red: 0.98, green: 0.62, blue: 0.14), Color(red: 0.92, green: 0.44, blue: 0.16)],
                            title: "Сеть и обход VPN",
                            subtitle: maxClient.vpnBypassEnabled ? "Обход активен" : maxClient.networkRouteText
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxDevicesSettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "laptopcomputer.and.iphone",
                            colors: [Color(red: 0.42, green: 0.46, blue: 0.96), Color(red: 0.28, green: 0.34, blue: 0.86)],
                            title: "Активные устройства",
                            subtitle: maxClient.sessions.isEmpty ? "Сеансы MAX" : "Устройств: \(maxClient.sessions.count)"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    HStack(spacing: 12) {
                        FluxSettingsIconBadge(
                            icon: "internaldrive.fill",
                            colors: [Color(red: 0.36, green: 0.78, blue: 0.68), Color(red: 0.18, green: 0.62, blue: 0.56)]
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Данные и кеш")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Text(cacheSizeLabel.isEmpty ? "Подсчёт…" : "Занято: \(cacheSizeLabel)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Button("Очистить") {
                            cacheSizeLabel = maxClient.clearLocalCache()
                        }
                        .font(.caption.bold())
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(palette.primary.opacity(0.14), in: Capsule())
                        .foregroundStyle(palette.primary)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
                }

                // Group 3: Language & About
                settingsGroup {
                    HStack(spacing: 12) {
                        FluxSettingsIconBadge(
                            icon: "globe",
                            colors: [Color(red: 0.58, green: 0.40, blue: 0.94), Color(red: 0.42, green: 0.28, blue: 0.84)]
                        )
                        Text(strings.appLanguageLabel)
                            .font(.subheadline.weight(.semibold))
                        Spacer()
                        Picker("", selection: $langCode) {
                            Text("Русский").tag("ru")
                            Text("English").tag("en")
                        }
                        .pickerStyle(.menu)
                        .tint(palette.primary)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)

                    Divider().padding(.leading, 56)

                    HStack(spacing: 12) {
                        FluxSettingsIconBadge(
                            icon: "sparkles",
                            colors: [palette.primary, palette.secondary]
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Flux для iOS")
                                .font(.subheadline.weight(.semibold))
                            Text("ru.flux.app • Kotlin Multiplatform")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text("v1.1")
                            .font(.caption.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(palette.primary.opacity(0.14), in: Capsule())
                            .foregroundStyle(palette.primary)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
                }

                // Log Out Button
                Button(role: .destructive) {
                    maxClient.logOut()
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "rectangle.portrait.and.arrow.right")
                            .font(.subheadline.weight(.semibold))
                        Text(strings.logOut)
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(.red)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .fluxCard(cornerRadius: 18)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 30)
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
        .navigationTitle(strings.settings)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            bgKeepAlive.refreshStatus()
            maxClient.refreshNetworkRouteInfo()
            cacheSizeLabel = maxClient.cacheSizeDescription()
            if maxClient.sessions.isEmpty {
                Task { await maxClient.loadSessions() }
            }
        }
        .onChange(of: avatarPickerItem) { item in
            guard let item else { return }
            isUploadingAvatar = true
            Task {
                if let raw = try? await item.loadTransferable(type: Data.self) {
                    let jpeg: Data
                    if let uiImg = UIImage(data: raw), let compressed = uiImg.jpegData(compressionQuality: 0.85) {
                        jpeg = compressed
                    } else {
                        jpeg = raw
                    }
                    maxClient.uploadProfileAvatar(data: jpeg)
                }
                await MainActor.run {
                    isUploadingAvatar = false
                    avatarPickerItem = nil
                }
            }
        }
        .sheet(isPresented: $showProfileEdit) {
            profileEditSheet
        }
    }

    @ViewBuilder
    private var profileHeroCard: some View {
        VStack(spacing: 12) {
            ZStack(alignment: .bottomTrailing) {
                FluxAvatarView(
                    urlString: maxClient.me.avatarUrl,
                    initials: String(maxClient.me.firstName.prefix(1)).ifEmpty("F"),
                    size: 92,
                    palette: palette,
                    isOnline: true
                )
                .shadow(color: palette.primary.opacity(0.28), radius: 14, x: 0, y: 6)

                PhotosPicker(selection: $avatarPickerItem, matching: .images) {
                    ZStack {
                        Circle()
                            .fill(palette.primary)
                            .frame(width: 30, height: 30)
                            .overlay(Circle().stroke(Color(.systemBackground), lineWidth: 2.5))
                        if isUploadingAvatar {
                            ProgressView()
                                .tint(.white)
                                .scaleEffect(0.65)
                        } else {
                            Image(systemName: "camera.fill")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(.white)
                        }
                    }
                }
                .buttonStyle(.plain)
            }

            VStack(spacing: 4) {
                HStack(spacing: 6) {
                    Text(maxClient.me.fullName)
                        .font(.title3.bold())
                    if maxClient.me.isVerified {
                        FluxVerifiedBadgeView(size: 16)
                    }
                    FluxBadgeView(
                        userId: maxClient.me.id,
                        displayName: maxClient.me.fullName,
                        size: 18,
                        palette: palette
                    )
                }

                let metaParts = [
                    maxClient.me.phone.isEmpty ? nil : maxClient.me.phone,
                    maxClient.me.username.isEmpty ? nil : "@\(maxClient.me.username)"
                ].compactMap { $0 }

                if !metaParts.isEmpty {
                    Text(metaParts.joined(separator: " • "))
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }

                if !maxClient.me.bio.isEmpty {
                    Text(maxClient.me.bio)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 18)
                        .padding(.top, 2)
                }

                if maxClient.me.id != 0 {
                    Button {
                        UIPasteboard.general.string = "\(maxClient.me.id)"
                        copiedIdNotice = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                            copiedIdNotice = false
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: copiedIdNotice ? "checkmark.circle.fill" : "doc.on.doc")
                                .font(.system(size: 10))
                            Text(copiedIdNotice ? "ID скопирован!" : "ID: \(maxClient.me.id)")
                                .font(.caption2.monospaced())
                        }
                        .foregroundStyle(copiedIdNotice ? .green : palette.primary)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(palette.primary.opacity(0.10), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 3)
                }
            }

            // Quick Actions Row
            HStack(spacing: 10) {
                Button {
                    firstName = maxClient.me.firstName
                    lastName = maxClient.me.lastName
                    bio = maxClient.me.bio
                    showProfileEdit = true
                } label: {
                    Label(strings.edit, systemImage: "pencil")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(palette.primary.opacity(0.12), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
                        .foregroundStyle(palette.primary)
                }
                .buttonStyle(.plain)

                Button {
                    let saved = maxClient.openSavedMessagesChat()
                    onOpenChat(saved)
                } label: {
                    Label("Избранное", systemImage: "bookmark.fill")
                        .font(.caption.bold())
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(palette.primary.opacity(0.12), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
                        .foregroundStyle(palette.primary)
                }
                .buttonStyle(.plain)
            }
            .padding(.top, 4)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 18)
        .padding(.horizontal, 16)
        .fluxCard(cornerRadius: 24)
    }

    @ViewBuilder
    private func settingsGroup<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        VStack(spacing: 0) {
            content()
        }
        .fluxCard(cornerRadius: 20)
    }

    @ViewBuilder
    private func settingsNavRow(icon: String, colors: [Color], title: String, subtitle: String) -> some View {
        HStack(spacing: 12) {
            FluxSettingsIconBadge(icon: icon, colors: colors)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer()
            Image(systemName: "chevron.right")
                .font(.caption.weight(.semibold))
                .foregroundStyle(.tertiary)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 11)
        .contentShape(Rectangle())
    }

    @ViewBuilder
    private var profileEditSheet: some View {
        NavigationStack {
            Form {
                Section("Личные данные") {
                    TextField(strings.firstName, text: $firstName)
                    TextField(strings.lastName, text: $lastName)
                }
                Section("О себе") {
                    TextField("Расскажите о себе", text: $bio)
                }
            }
            .navigationTitle(strings.profile)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button(strings.cancel) { showProfileEdit = false }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(strings.save) {
                        maxClient.updateProfile(firstName: firstName, lastName: lastName, bio: bio)
                        showProfileEdit = false
                    }
                    .bold()
                }
            }
        }
    }
}

// MARK: - Settings Sub-Screens

private struct FluxAppearanceSettingsView: View {
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"
    @AppStorage("flux_wallpaper_id") private var wallpaperId: String = "pastel_breeze"
    @AppStorage("flux_bubble_radius") private var bubbleRadius: Double = 20
    @AppStorage("flux_font_scale") private var fontScale: Double = 1.0
    @AppStorage("flux_compact_mode") private var compactMode: Bool = false
    @AppStorage("flux_glass_header") private var glassHeader: Bool = true
    @AppStorage("flux_m3_expressive") private var m3Expressive: Bool = false
    @AppStorage("flux_anim_speed") private var animSpeed: String = "slow"
    @AppStorage("flux_custom_colors_enabled") private var customColorsEnabled: Bool = false
    @AppStorage("flux_custom_primary_hex") private var customPrimaryHex: String = "#3B82F6"
    @AppStorage("flux_custom_outgoing_hex") private var customOutgoingHex: String = "#2563EB"
    @AppStorage("flux_custom_incoming_hex") private var customIncomingHex: String = "#FFFFFF"
    @AppStorage("flux_custom_wall_top_hex") private var customWallTopHex: String = "#F4F8FF"
    @AppStorage("flux_custom_wall_bottom_hex") private var customWallBottomHex: String = "#E4EEFF"

    let strings: FluxStrings
    let palette: FluxPalette

    private func colorBinding(for storage: Binding<String>, fallback: Color) -> Binding<Color> {
        Binding<Color>(
            get: { Color(hexString: storage.wrappedValue) ?? fallback },
            set: { storage.wrappedValue = $0.toHexString() }
        )
    }

    var body: some View {
        Form {
            Section {
                VStack(spacing: 8) {
                    HStack {
                        Text("Привет! Обновлённый Flux просто космос")
                            .font(.caption)
                            .foregroundStyle(.primary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(
                                palette.incomingBubble,
                                in: RoundedRectangle(cornerRadius: bubbleRadius, style: .continuous)
                            )
                        Spacer()
                    }
                    HStack {
                        Spacer()
                        Text("flux • MAX ✨")
                            .font(.subheadline)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(
                                LinearGradient(
                                    colors: [palette.outgoingBubble, palette.secondary],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                ),
                                in: RoundedRectangle(cornerRadius: bubbleRadius, style: .continuous)
                            )
                    }
                }
                .padding(12)
                .background(
                    FluxWallpaperBackground(wallpaperId: wallpaperId, palette: palette, ignoreSafeArea: false)
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                )
            } header: {
                Text("Предпросмотр чата")
            }

            Section("Тема и палитра") {
                Picker(strings.themeMode, selection: $themeMode) {
                    Text(strings.themeLight).tag("light")
                    Text(strings.themeSystem).tag("system")
                    Text(strings.themeDark).tag("dark")
                }
                .pickerStyle(.segmented)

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
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(.secondary)
                    }
                    Slider(value: $bubbleRadius, in: 10...28, step: 1)
                        .tint(palette.primary)
                }

                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("Размер текста сообщений")
                        Spacer()
                        Text("\(Int(round(fontScale * 100)))%")
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(.secondary)
                    }
                    Slider(value: $fontScale, in: 0.85...1.35, step: 0.05)
                        .tint(palette.primary)
                }
            }

            Section("Стиль и анимации") {
                Toggle("Material 3 Expressive", isOn: $m3Expressive)
                    .tint(palette.primary)
                Toggle(strings.compactModeLabel, isOn: $compactMode)
                    .tint(palette.primary)
                Toggle(strings.glassHeaderLabel, isOn: $glassHeader)
                    .tint(palette.primary)
                Picker("Анимации интерфейса", selection: $animSpeed) {
                    Text("Плавные").tag("slow")
                    Text("Обычные").tag("medium")
                    Text("Выключены").tag("off")
                }
            }

            Section("Студия своих цветов") {
                Toggle("Включить свои цвета", isOn: $customColorsEnabled)
                    .tint(palette.primary)
                if customColorsEnabled {
                    ColorPicker("Основной акцент", selection: colorBinding(for: $customPrimaryHex, fallback: .blue), supportsOpacity: false)
                    ColorPicker("Исходящий пузырь", selection: colorBinding(for: $customOutgoingHex, fallback: .blue), supportsOpacity: false)
                    ColorPicker("Входящий пузырь", selection: colorBinding(for: $customIncomingHex, fallback: .white), supportsOpacity: false)
                    ColorPicker("Фон чата (верх)", selection: colorBinding(for: $customWallTopHex, fallback: Color(.systemGroupedBackground)), supportsOpacity: false)
                    ColorPicker("Фон чата (низ)", selection: colorBinding(for: $customWallBottomHex, fallback: Color(.secondarySystemGroupedBackground)), supportsOpacity: false)
                    Button("Сбросить свои цвета", role: .destructive) {
                        customPrimaryHex = "#3B82F6"
                        customOutgoingHex = "#2563EB"
                        customIncomingHex = "#FFFFFF"
                        customWallTopHex = "#F4F8FF"
                        customWallBottomHex = "#E4EEFF"
                        customColorsEnabled = false
                    }
                }
            }
        }
        .navigationTitle(strings.appearance)
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct FluxFoldersSettingsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette

    @State private var newFolderTitle = ""

    var body: some View {
        Form {
            Section("Новая папка") {
                HStack {
                    TextField("Название папки (напр. Работа)", text: $newFolderTitle)
                    Button("Создать") {
                        let clean = newFolderTitle.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !clean.isEmpty else { return }
                        maxClient.createFolder(title: clean)
                        newFolderTitle = ""
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(palette.primary)
                    .disabled(newFolderTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }

            Section("Ваши папки MAX") {
                if maxClient.folders.isEmpty {
                    Text("У вас пока нет пользовательских папок. Создайте первую выше!")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(maxClient.folders) { folder in
                        HStack {
                            Image(systemName: "folder.fill")
                                .foregroundStyle(palette.primary)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(folder.title)
                                    .font(.subheadline.bold())
                                Text("Чатов: \(folder.chatIds.count)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button(role: .destructive) {
                                maxClient.deleteFolder(folderId: folder.id)
                            } label: {
                                Image(systemName: "trash")
                                    .foregroundStyle(.red)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
        .navigationTitle("Папки с чатами")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct FluxNotificationsSettingsView: View {
    @ObservedObject private var bgKeepAlive = FluxIosBackgroundKeepAlive.shared
    let palette: FluxPalette

    var body: some View {
        Form {
            Section {
                Toggle(isOn: Binding(
                    get: { bgKeepAlive.isEnabled },
                    set: { bgKeepAlive.setEnabled($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Фоновые уведомления (геолокация)")
                            .font(.subheadline.weight(.semibold))
                        Text("Держит соединение MAX в фоне с точностью 3 км. Координаты никуда не передаются.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)

                HStack {
                    Label("Статус доступа", systemImage: bgKeepAlive.isFullyAuthorized && bgKeepAlive.isEnabled ? "checkmark.circle.fill" : "location.circle")
                        .font(.subheadline)
                    Spacer()
                    Text(bgKeepAlive.statusLabelRu)
                        .font(.caption.bold())
                        .foregroundStyle(bgKeepAlive.isFullyAuthorized && bgKeepAlive.isEnabled ? Color.green : Color.orange)
                        .multilineTextAlignment(.trailing)
                }

                if bgKeepAlive.isEnabled && !bgKeepAlive.isFullyAuthorized {
                    Button {
                        bgKeepAlive.openSystemAppSettings()
                    } label: {
                        Label("Открыть настройки iPhone → Геолокация → Всегда", systemImage: "arrow.up.forward.app")
                            .font(.subheadline.bold())
                            .foregroundStyle(palette.primary)
                    }
                }
            } header: {
                Text("Push и фоновое соединение")
            }
        }
        .navigationTitle("Уведомления")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { bgKeepAlive.refreshStatus() }
    }
}

private struct FluxPrivacySettingsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette

    var body: some View {
        Form {
            Section("Мод-функции приватности") {
                Toggle(isOn: Binding(
                    get: { maxClient.keepDeletedMessages },
                    set: { maxClient.setKeepDeletedMessages($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Режим удалёнок")
                            .font(.subheadline.weight(.semibold))
                        Text("Сохраняет удалённые собеседником сообщения в чате с пометкой «Удалено»")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)

                Toggle(isOn: Binding(
                    get: { maxClient.ghostReadEnabled },
                    set: { maxClient.setGhostReadEnabled($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Невидимка (не читать сообщения)")
                            .font(.subheadline.weight(.semibold))
                        Text("Не отправляет собеседнику отметку о прочтении при открытии чата")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)

                Toggle(isOn: Binding(
                    get: { maxClient.hideTypingEnabled },
                    set: { maxClient.setHideTypingEnabled($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Скрыть статус «печатает…»")
                            .font(.subheadline.weight(.semibold))
                        Text("Собеседники не увидят, когда вы набираете сообщение")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)
            }
        }
        .navigationTitle("Приватность")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct FluxNetworkSettingsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette

    var body: some View {
        Form {
            Section("Обход VPN") {
                Toggle(isOn: Binding(
                    get: { maxClient.vpnBypassEnabled },
                    set: { maxClient.setVpnBypassEnabled($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Обход VPN для MAX")
                            .font(.subheadline.weight(.semibold))
                        Text("Прямой маршрут подключения к серверам MAX без разрывов EOF")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)

                HStack {
                    Label("Текущий маршрут", systemImage: maxClient.vpnActiveDetected ? "shield.lefthalf.filled" : "network")
                        .font(.subheadline)
                    Spacer()
                    Text(maxClient.networkRouteText)
                        .font(.caption.monospaced())
                        .foregroundStyle(palette.primary)
                }
            }
        }
        .navigationTitle("Сеть и VPN")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { maxClient.refreshNetworkRouteInfo() }
    }
}

private struct FluxDevicesSettingsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette
    @State private var isLoading = false

    var body: some View {
        Form {
            Section {
                if maxClient.sessions.isEmpty {
                    Text("Нет данных об устройствах — нажмите «Обновить»")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(maxClient.sessions) { session in
                        HStack(alignment: .top, spacing: 10) {
                            Image(systemName: session.isCurrent ? "iphone.radiowaves.left.and.right" : "desktopcomputer")
                                .foregroundStyle(session.isCurrent ? palette.primary : .secondary)
                                .frame(width: 24, height: 24)
                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: 6) {
                                    Text(session.clientName)
                                        .font(.subheadline.bold())
                                    if session.isCurrent {
                                        Text("Текущее")
                                            .font(.system(size: 10, weight: .bold))
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(palette.primary.opacity(0.16), in: Capsule())
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                                if !session.info.isEmpty {
                                    Text(session.info)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                let meta = [session.location, session.ip].filter { !$0.isEmpty }.joined(separator: " • ")
                                if !meta.isEmpty {
                                    Text(meta)
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            if !session.isCurrent {
                                Button(role: .destructive) {
                                    maxClient.closeSession(id: session.id)
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .foregroundStyle(.red.opacity(0.85))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }
            } header: {
                Text("Активные сеансы MAX")
            }

            if maxClient.sessions.contains(where: { !$0.isCurrent }) {
                Section {
                    Button(role: .destructive) {
                        Task {
                            isLoading = true
                            await maxClient.closeAllOtherSessions()
                            isLoading = false
                        }
                    } label: {
                        Label("Завершить все остальные сеансы", systemImage: "hand.raised.slash.fill")
                            .font(.subheadline.weight(.semibold))
                    }
                }
            }
        }
        .navigationTitle("Устройства")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button {
                    Task {
                        isLoading = true
                        await maxClient.loadSessions()
                        isLoading = false
                    }
                } label: {
                    if isLoading {
                        ProgressView().controlSize(.small)
                    } else {
                        Image(systemName: "arrow.clockwise")
                    }
                }
            }
        }
        .onAppear {
            if maxClient.sessions.isEmpty {
                Task {
                    isLoading = true
                    await maxClient.loadSessions()
                    isLoading = false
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
