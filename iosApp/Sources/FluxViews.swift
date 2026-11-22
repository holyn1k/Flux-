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
                TabView(selection: $currentTab) {
                    ChatsTabView(strings: strings, palette: palette, animSpeed: animSpeed)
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

    @State private var selectedFilter = 0
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var showNewChatAlert = false
    @State private var newGroupTitle = ""
    @State private var showStoryComposer = false
    @State private var viewingStory: FluxStoryItem? = nil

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
                            withAnimation(FluxMotion.spring(speed: animSpeed)) { isSearching.toggle() }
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
                            .background(Color(.systemBackground).opacity(0.95), in: RoundedRectangle(cornerRadius: 12))
                            .padding(.top, 8)
                            .transition(.opacity.combined(with: .move(edge: .top)))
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
                            FluxStoryStripView(
                                stories: maxClient.stories,
                                meName: maxClient.me.fullName,
                                palette: palette,
                                onAddStory: { showStoryComposer = true },
                                onSelectStory: { st in viewingStory = st },
                                onRefreshStories: { maxClient.refreshStories() }
                            )
                            ForEach(visibleChats) { chat in
                                NavigationLink(value: chat) {
                                    ChatRowView(chat: chat, palette: palette, compact: compactMode)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, compactMode ? 8 : 12)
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
                            colors: [palette.primary.opacity(0.92), palette.secondary.opacity(0.88)],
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
                        HStack {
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
    }
}

// MARK: - Settings Screen (Appearance Studio + VPN Bypass + Active Devices)

private struct SettingsScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var bgKeepAlive = FluxIosBackgroundKeepAlive.shared
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"
    @AppStorage("flux_wallpaper_id") private var wallpaperId: String = "pastel_breeze"
    @AppStorage("flux_bubble_radius") private var bubbleRadius: Double = 20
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

    @State private var showProfileEdit = false
    @State private var firstName = ""
    @State private var lastName = ""
    @State private var bio = ""
    @State private var isLoadingSessions = false
    @State private var cacheSizeLabel = ""
    @State private var copiedIdNotice = false

    private func colorBinding(for storage: Binding<String>, fallback: Color) -> Binding<Color> {
        Binding<Color>(
            get: { Color(hexString: storage.wrappedValue) ?? fallback },
            set: { storage.wrappedValue = $0.toHexString() }
        )
    }

    var body: some View {
        List {
            profileSection
            iosBackgroundNotificationsSection
            privacyAndCacheSection
            vpnSection
            sessionsSection
            appearanceSection
            aboutSection
            logoutSection
        }
        .navigationTitle(strings.settings)
        .onAppear {
            bgKeepAlive.refreshStatus()
            maxClient.refreshNetworkRouteInfo()
            cacheSizeLabel = maxClient.cacheSizeDescription()
            if maxClient.sessions.isEmpty {
                Task { await maxClient.loadSessions() }
            }
        }
        .sheet(isPresented: $showProfileEdit) {
            profileEditSheet
        }
    }

    @ViewBuilder
    private var profileSection: some View {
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
                    HStack(spacing: 5) {
                        Text(maxClient.me.fullName)
                            .font(.headline)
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

            if maxClient.me.id != 0 {
                Button {
                    UIPasteboard.general.string = "\(maxClient.me.id)"
                    copiedIdNotice = true
                } label: {
                    HStack {
                        Label("ID аккаунта", systemImage: "number")
                            .font(.subheadline)
                            .foregroundStyle(.primary)
                        Spacer()
                        Text(copiedIdNotice ? "Скопировано!" : "\(maxClient.me.id)")
                            .font(.caption.monospaced())
                            .foregroundStyle(copiedIdNotice ? Color.green : palette.primary)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var iosBackgroundNotificationsSection: some View {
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
                    .font(.caption)
                Spacer()
                Text(bgKeepAlive.statusLabelRu)
                    .font(.caption)
                    .foregroundStyle(bgKeepAlive.isFullyAuthorized && bgKeepAlive.isEnabled ? Color.green : Color.orange)
                    .multilineTextAlignment(.trailing)
            }

            if bgKeepAlive.isEnabled && !bgKeepAlive.isFullyAuthorized {
                Button {
                    bgKeepAlive.openSystemAppSettings()
                } label: {
                    Label("Открыть настройки iPhone → Геолокация → Всегда", systemImage: "arrow.up.forward.app")
                        .font(.caption.bold())
                        .foregroundStyle(palette.primary)
                }
            }
        } header: {
            Text("Уведомления на iPhone")
        }
    }

    @ViewBuilder
    private var privacyAndCacheSection: some View {
        Section("Приватность и память") {
            Toggle(isOn: Binding(
                get: { maxClient.keepDeletedMessages },
                set: { maxClient.setKeepDeletedMessages($0) }
            )) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Режим удалёнок")
                        .font(.subheadline.weight(.semibold))
                    Text("Сохраняет удалённые собеседником сообщения с пометкой «Удалено»")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .tint(palette.primary)

            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Кеш приложения")
                        .font(.subheadline.weight(.semibold))
                    Text(cacheSizeLabel.isEmpty ? "Подсчёт…" : "Занято: \(cacheSizeLabel)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button("Очистить") {
                    cacheSizeLabel = maxClient.clearLocalCache()
                }
                .buttonStyle(.borderedProminent)
                .tint(palette.primary)
                .controlSize(.small)
            }
        }
    }

    @ViewBuilder
    private var vpnSection: some View {
        Section("Сеть и обход VPN") {
            Toggle(isOn: Binding(
                get: { maxClient.vpnBypassEnabled },
                set: { maxClient.setVpnBypassEnabled($0) }
            )) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Обход VPN для MAX")
                        .font(.subheadline.weight(.semibold))
                    Text("Прямой маршрут подключения без разрывов EOF")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .tint(palette.primary)

            HStack {
                Label("Текущий маршрут", systemImage: maxClient.vpnActiveDetected ? "shield.lefthalf.filled" : "network")
                    .font(.caption)
                Spacer()
                Text(maxClient.networkRouteText)
                    .font(.caption.monospaced())
                    .foregroundStyle(palette.primary)
            }
        }
    }

    @ViewBuilder
    private var sessionsSection: some View {
        Section {
            HStack {
                Text("Активные устройства MAX")
                    .font(.subheadline.bold())
                Spacer()
                Button {
                    Task {
                        isLoadingSessions = true
                        await maxClient.loadSessions()
                        isLoadingSessions = false
                    }
                } label: {
                    if isLoadingSessions {
                        ProgressView().controlSize(.small)
                    } else {
                        Label("Обновить", systemImage: "arrow.clockwise")
                            .font(.caption.bold())
                    }
                }
            }

            if maxClient.sessions.isEmpty {
                Text("Нет данных об устройствах — нажмите «Обновить»")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            } else {
                ForEach(maxClient.sessions) { session in
                    sessionRow(session)
                }

                if maxClient.sessions.contains(where: { !$0.isCurrent }) {
                    Button(role: .destructive) {
                        Task {
                            isLoadingSessions = true
                            await maxClient.closeAllOtherSessions()
                            isLoadingSessions = false
                        }
                    } label: {
                        Label("Завершить все остальные сеансы", systemImage: "hand.raised.slash.fill")
                            .font(.subheadline.weight(.semibold))
                    }
                }
            }
        } header: {
            Text("Сеансы и безопасность")
        }
    }

    @ViewBuilder
    private func sessionRow(_ session: FluxSessionItem) -> some View {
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

    @ViewBuilder
    private var appearanceSection: some View {
        Section(strings.appearance) {
            Picker(strings.themeMode, selection: $themeMode) {
                Text(strings.themeLight).tag("light")
                Text(strings.themeSystem).tag("system")
                Text(strings.themeDark).tag("dark")
            }

            Toggle("Material 3 Expressive", isOn: $m3Expressive)
                .tint(palette.primary)

            Picker("Анимации интерфейса", selection: $animSpeed) {
                Text("Медленные и плавные").tag("slow")
                Text("Обычные").tag("medium")
                Text("Выключены").tag("off")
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
                Slider(value: $bubbleRadius, in: 10...28, step: 1)
                    .tint(palette.primary)
            }

            Toggle("Студия своих цветов", isOn: $customColorsEnabled)
                .tint(palette.primary)

            if customColorsEnabled {
                customColorsControls
            }

            bubblesPreviewCard

            Toggle(strings.compactModeLabel, isOn: $compactMode)
            Toggle(strings.glassHeaderLabel, isOn: $glassHeader)

            Picker(strings.appLanguageLabel, selection: $langCode) {
                Text("Русский").tag("ru")
                Text("English").tag("en")
            }
        }
    }

    @ViewBuilder
    private var customColorsControls: some View {
        ColorPicker("Основной акцент", selection: colorBinding(for: $customPrimaryHex, fallback: .blue), supportsOpacity: false)
        ColorPicker("Исходящий пузырь", selection: colorBinding(for: $customOutgoingHex, fallback: .blue), supportsOpacity: false)
        ColorPicker("Входящий пузырь", selection: colorBinding(for: $customIncomingHex, fallback: .white), supportsOpacity: false)
        ColorPicker("Фон чата (верх)", selection: colorBinding(for: $customWallTopHex, fallback: Color(.systemGroupedBackground)), supportsOpacity: false)
        ColorPicker("Фон чата (низ)", selection: colorBinding(for: $customWallBottomHex, fallback: Color(.secondarySystemGroupedBackground)), supportsOpacity: false)

        Button("Сбросить свои цвета") {
            customPrimaryHex = "#3B82F6"
            customOutgoingHex = "#2563EB"
            customIncomingHex = "#FFFFFF"
            customWallTopHex = "#F4F8FF"
            customWallBottomHex = "#E4EEFF"
            customColorsEnabled = false
        }
        .font(.caption.bold())
        .foregroundStyle(.red)
    }

    @ViewBuilder
    private var bubblesPreviewCard: some View {
        VStack(spacing: 8) {
            HStack {
                Text("Привет! Светлая тема просто космос")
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
        .padding(.vertical, 4)
    }

    @ViewBuilder
    private var aboutSection: some View {
        Section(strings.aboutApp) {
            HStack {
                Text("Версия")
                Spacer()
                Text("1.1")
                    .font(.subheadline.bold())
                    .foregroundStyle(palette.primary)
            }
            HStack {
                Text("Идентификатор")
                Spacer()
                Text("ru.flux.app")
                    .font(.caption.monospaced())
                    .foregroundStyle(.secondary)
            }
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
    }

    @ViewBuilder
    private var logoutSection: some View {
        Section {
            Button(role: .destructive) {
                maxClient.logOut()
            } label: {
                Text(strings.logOut)
            }
        }
    }

    @ViewBuilder
    private var profileEditSheet: some View {
        NavigationStack {
            Form {
                TextField(strings.firstName, text: $firstName)
                TextField(strings.lastName, text: $lastName)
                TextField("О себе", text: $bio)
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
