import SwiftUI
import UIKit
import PhotosUI
import CoreImage.CIFilterBuiltins
import FluxShared

struct FluxRootView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var badgeStore = FluxBadgeStore.shared
    @ObservedObject private var appLock = FluxAppLockManager.shared
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_palette_id") private var paletteId: String = "flux_pastel"
    @AppStorage("flux_accepted_terms") private var acceptedTerms: Bool = false
    @AppStorage("flux_ios_bg_agreement_v11") private var acceptedBgAgreement: Bool = false
    @AppStorage("flux_v12_setup_completed") private var postLoginSetupCompleted: Bool = false
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_nav_bar_style") private var navBarStyle: String = "bottom_bar"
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
            m3Expressive: m3Expressive,
            isNewDesign: FluxDesignHelper.isNewDesign(chatDesignStyle)
        )
    }

    @State private var isCallMinimized: Bool = false
    @State private var bannedSupportChat: FluxChatItem? = nil

    var body: some View {
        let isFullScreenCallActive = maxClient.activeCall != nil && !isCallMinimized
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
                } else if badgeStore.banned {
                    if let supportChat = bannedSupportChat {
                        ChatDetailScreen(
                            chat: supportChat,
                            strings: strings,
                            palette: palette,
                            isSupportOnlyBannedMode: true,
                            onSupportBack: { bannedSupportChat = nil }
                        )
                    } else {
                        FluxIosBannedScreen(
                            palette: palette,
                            onOpenSupport: {
                                Task {
                                    if let chat = await maxClient.openSupportChat() {
                                        bannedSupportChat = chat
                                    }
                                }
                            },
                            onCheckStatus: {
                                Task {
                                    _ = await badgeStore.refreshPublic()
                                    if maxClient.me.id != 0 {
                                        badgeStore.syncCurrentUserFlags(userId: maxClient.me.id)
                                    }
                                }
                            }
                        )
                    }
                } else if !postLoginSetupCompleted {
                    FluxIosPostLoginSetupWizard(
                        palette: palette,
                        selectedDesign: $chatDesignStyle,
                        selectedNavStyle: $navBarStyle,
                        onRequestNotifications: {
                            FluxIosBackgroundKeepAlive.shared.requestNotificationsAndAlwaysLocation()
                        },
                        onComplete: {
                            postLoginSetupCompleted = true
                        }
                    )
                } else {
                    MainShellScreen(strings: strings, palette: palette, animSpeed: animSpeed)
                        .transition(.opacity.combined(with: .scale(scale: 0.98)))
                }
            }
            .allowsHitTesting(!isFullScreenCallActive)
            .accessibilityHidden(isFullScreenCallActive)
            .animation(FluxMotion.flow(speed: animSpeed), value: acceptedTerms)
            .animation(FluxMotion.flow(speed: animSpeed), value: acceptedBgAgreement)
            .animation(FluxMotion.flow(speed: animSpeed), value: maxClient.authStage)

            if let call = maxClient.activeCall, isCallMinimized {
                FluxCallMinimizedPill(call: call, strings: strings) {
                    withAnimation(.spring()) { isCallMinimized = false }
                }
                .transition(.move(edge: .top).combined(with: .opacity))
                .zIndex(50)
            }

            if appLock.isLocked {
                FluxPasscodeLockOverlay(palette: palette)
                    .transition(.opacity)
                    .zIndex(999)
            }

            FluxInAppBannerOverlay(
                banner: maxClient.inAppBanner,
                palette: palette,
                onDismiss: { maxClient.dismissInAppBanner() }
            )
            .zIndex(1000)
        }
        .fullScreenCover(isPresented: Binding(
            get: { maxClient.activeCall != nil && !isCallMinimized },
            set: { presented in
                if !presented && maxClient.activeCall != nil {
                    isCallMinimized = true
                }
            }
        )) {
            if let call = maxClient.activeCall {
                FluxCallOverlayView(
                    call: call,
                    strings: strings,
                    palette: palette,
                    isMinimized: $isCallMinimized
                )
                .environmentObject(maxClient)
                .interactiveDismissDisabled(true)
            }
        }
        .sheet(item: Binding(
            get: { maxClient.activeGroupCall },
            set: { if $0 == nil { maxClient.leaveGroupVideoCall(endForAll: false) } }
        )) { groupCall in
            FluxGroupCallRoomView(call: groupCall, palette: palette)
                .environmentObject(maxClient)
        }
        .sheet(item: Binding(
            get: { maxClient.authStage == .ready ? maxClient.pendingSharedPayload : nil },
            set: { if $0 == nil { maxClient.pendingSharedPayload = nil } }
        )) { payload in
            FluxIosShareTargetSheet(
                payload: payload,
                palette: palette,
                onDismiss: { maxClient.pendingSharedPayload = nil },
                onSharedToChat: { targetChat in
                    maxClient.pendingSharedPayload = nil
                    maxClient.pendingDeepLinkChat = targetChat
                }
            )
            .environmentObject(maxClient)
        }
        .onChange(of: maxClient.activeCall?.id) { _ in
            isCallMinimized = false
            FluxIosWebRtcSession.shared.sync(call: maxClient.activeCall, client: maxClient)
        }
        .onChange(of: maxClient.activeCall?.phase) { _ in
            FluxIosWebRtcSession.shared.sync(call: maxClient.activeCall, client: maxClient)
        }
        .animation(FluxMotion.spring(speed: animSpeed), value: maxClient.activeCall?.id)
        .preferredColorScheme(themeMode == "dark" ? .dark : (themeMode == "light" ? .light : nil))
        .onAppear {
            chatDesignStyle = FluxDesignHelper.normalizedStyle(chatDesignStyle)
            maxClient.start()
            FluxIosWebRtcSession.shared.sync(call: maxClient.activeCall, client: maxClient)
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

    @State private var selectedCountry: FluxCountryOption = FluxCountryOption.russia
    @State private var localPhoneDigits = ""
    @State private var showCountryPicker = false
    @State private var codeInput = ""
    @State private var passwordInput = ""
    @State private var firstNameInput = ""
    @State private var lastNameInput = ""

    private var formattedLocalPhone: String {
        FluxCountryOption.formatLocalDigits(localPhoneDigits, country: selectedCountry)
    }

    private var fullE164Phone: String {
        "+\(selectedCountry.dialDigits)\(localPhoneDigits)"
    }

    private var canSubmitPhone: Bool {
        localPhoneDigits.count >= max(7, selectedCountry.maxDigits - 2) && !maxClient.isAuthBusy
    }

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
            .sheet(isPresented: $showCountryPicker) {
                FluxCountryPickerSheet(selectedCountry: $selectedCountry, palette: palette)
            }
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

                // Sleek country selector + auto "+7" phone field matching Android AuthScreens
                HStack(spacing: 0) {
                    Button {
                        showCountryPicker = true
                    } label: {
                        HStack(spacing: 5) {
                            Text(selectedCountry.flag)
                                .font(.title3)
                            Text("+\(selectedCountry.dialDigits)")
                                .font(.system(size: 18, weight: .bold).monospacedDigit())
                                .foregroundStyle(.primary)
                            Image(systemName: "chevron.down")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(.secondary)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 14)
                        .background(palette.primary.opacity(0.10), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .padding(.leading, 6)
                    .padding(.vertical, 6)

                    TextField(
                        selectedCountry.placeholder,
                        text: Binding(
                            get: { formattedLocalPhone },
                            set: { newValue in
                                handlePhoneInputChange(newValue)
                            }
                        )
                    )
                    .keyboardType(.phonePad)
                    .textContentType(.telephoneNumber)
                    .font(.system(size: 19, weight: .semibold).monospacedDigit())
                    .padding(.horizontal, 12)
                    .padding(.vertical, 14)

                    if !localPhoneDigits.isEmpty {
                        Button {
                            localPhoneDigits = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 17))
                                .foregroundStyle(.secondary.opacity(0.75))
                                .padding(.trailing, 12)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .strokeBorder(palette.primary.opacity(localPhoneDigits.isEmpty ? 0.16 : 0.48), lineWidth: 1.2)
                )

                HStack(spacing: 6) {
                    Text(selectedCountry.flag)
                    Text("\(selectedCountry.name) • +\(selectedCountry.dialDigits)\(formattedLocalPhone.isEmpty ? "" : " " + formattedLocalPhone)")
                        .font(.caption.weight(.medium).monospacedDigit())
                        .foregroundStyle(.secondary)
                    Spacer()
                }
                .padding(.horizontal, 2)

                Button {
                    maxClient.submitPhone(fullE164Phone)
                } label: {
                    HStack(spacing: 8) {
                        if maxClient.isAuthBusy {
                            ProgressView()
                                .tint(.white)
                                .scaleEffect(0.85)
                        }
                        Text(strings.continueAction)
                            .font(.headline)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 15)
                    .background(
                        canSubmitPhone ? palette.primary : palette.primary.opacity(0.42),
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous)
                    )
                    .foregroundStyle(.white)
                }
                .disabled(!canSubmitPhone)

                Button {
                    maxClient.requestQrAuth()
                } label: {
                    Label(strings.qrLoginTitle, systemImage: "qrcode")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(palette.primary.opacity(0.10), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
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

    private func handlePhoneInputChange(_ raw: String) {
        var digits = raw.filter(\.isNumber)
        // Smart paste handling for Russian numbers starting with 7/8 (+7999... or 8999...)
        if selectedCountry.dialDigits == "7" && digits.count == 11 && (digits.hasPrefix("7") || digits.hasPrefix("8")) {
            digits = String(digits.dropFirst())
        } else if digits.count > selectedCountry.maxDigits && digits.hasPrefix(selectedCountry.dialDigits) {
            digits = String(digits.dropFirst(selectedCountry.dialDigits.count))
        }
        localPhoneDigits = String(digits.prefix(selectedCountry.maxDigits))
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

private struct FluxCountryOption: Identifiable, Equatable {
    let id: String
    let flag: String
    let name: String
    let dialDigits: String
    let maxDigits: Int
    let placeholder: String

    static let russia = FluxCountryOption(id: "RU", flag: "🇷🇺", name: "Россия", dialDigits: "7", maxDigits: 10, placeholder: "(999) 123-45-67")

    static let catalog: [FluxCountryOption] = [
        .russia,
        FluxCountryOption(id: "BY", flag: "🇧🇾", name: "Беларусь", dialDigits: "375", maxDigits: 9, placeholder: "(29) 123-45-67"),
        FluxCountryOption(id: "KZ", flag: "🇰🇿", name: "Казахстан", dialDigits: "7", maxDigits: 10, placeholder: "(701) 123-45-67"),
        FluxCountryOption(id: "UZ", flag: "🇺🇿", name: "Узбекистан", dialDigits: "998", maxDigits: 9, placeholder: "90 123-45-67"),
        FluxCountryOption(id: "UA", flag: "🇺🇦", name: "Украина", dialDigits: "380", maxDigits: 9, placeholder: "(50) 123-45-67"),
        FluxCountryOption(id: "AM", flag: "🇦🇲", name: "Армения", dialDigits: "374", maxDigits: 8, placeholder: "91 123-456"),
        FluxCountryOption(id: "GE", flag: "🇬🇪", name: "Грузия", dialDigits: "995", maxDigits: 9, placeholder: "555 12-34-56"),
        FluxCountryOption(id: "AZ", flag: "🇦🇿", name: "Азербайджан", dialDigits: "994", maxDigits: 9, placeholder: "50 123-45-67"),
        FluxCountryOption(id: "KG", flag: "🇰🇬", name: "Кыргызстан", dialDigits: "996", maxDigits: 9, placeholder: "555 12-34-56"),
        FluxCountryOption(id: "TJ", flag: "🇹🇯", name: "Таджикистан", dialDigits: "992", maxDigits: 9, placeholder: "90 123-45-67"),
        FluxCountryOption(id: "TR", flag: "🇹🇷", name: "Турция", dialDigits: "90", maxDigits: 10, placeholder: "(532) 123-45-67"),
        FluxCountryOption(id: "AE", flag: "🇦🇪", name: "ОАЭ", dialDigits: "971", maxDigits: 9, placeholder: "50 123-4567"),
        FluxCountryOption(id: "DE", flag: "🇩🇪", name: "Германия", dialDigits: "49", maxDigits: 11, placeholder: "151 12345678"),
        FluxCountryOption(id: "GB", flag: "🇬🇧", name: "Великобритания", dialDigits: "44", maxDigits: 10, placeholder: "7700 900123"),
        FluxCountryOption(id: "US", flag: "🇺🇸", name: "США", dialDigits: "1", maxDigits: 10, placeholder: "(201) 555-0123")
    ]

    static func formatLocalDigits(_ digits: String, country: FluxCountryOption) -> String {
        let chars = Array(digits)
        guard !chars.isEmpty else { return "" }
        if country.dialDigits == "7" || country.dialDigits == "1" {
            var out = ""
            for (idx, ch) in chars.enumerated() {
                if idx == 0 { out.append("(") }
                out.append(ch)
                if idx == 2 && chars.count > 3 { out.append(") ") }
                else if idx == 5 && chars.count > 6 { out.append("-") }
                else if idx == 7 && chars.count > 8 { out.append("-") }
            }
            return out
        }
        var out = ""
        for (idx, ch) in chars.enumerated() {
            if idx == 2 || idx == 5 || idx == 7 { out.append(" ") }
            out.append(ch)
        }
        return out
    }
}

private struct FluxCountryPickerSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var selectedCountry: FluxCountryOption
    let palette: FluxPalette
    @State private var query = ""

    private var filtered: [FluxCountryOption] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return FluxCountryOption.catalog }
        return FluxCountryOption.catalog.filter {
            $0.name.lowercased().contains(q) || "+\($0.dialDigits)".contains(q) || $0.dialDigits.contains(q)
        }
    }

    var body: some View {
        NavigationStack {
            List(filtered) { country in
                Button {
                    selectedCountry = country
                    dismiss()
                } label: {
                    HStack(spacing: 12) {
                        Text(country.flag)
                            .font(.title2)
                        Text(country.name)
                            .font(.body.weight(.medium))
                            .foregroundStyle(.primary)
                        Spacer()
                        Text("+\(country.dialDigits)")
                            .font(.subheadline.bold().monospacedDigit())
                            .foregroundStyle(selectedCountry.id == country.id ? palette.primary : .secondary)
                        if selectedCountry.id == country.id {
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundStyle(palette.primary)
                        }
                    }
                    .padding(.vertical, 2)
                }
            }
            .searchable(text: $query, prompt: "Страна или код (+7)")
            .navigationTitle("Выберите страну")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Закрыть") { dismiss() }
                }
            }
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

// MARK: - Android-Exact Signature Diagonal-Striped Flux Edge Rail ("С полоской")

private struct FluxEdgeRailView: View {
    @Environment(\.colorScheme) private var colorScheme
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    let label: String
    let isLeftEdge: Bool
    let onTap: () -> Void

    var body: some View {
        let dark = (themeMode == "dark") || (themeMode != "light" && colorScheme == .dark)
        let railBase = dark
            ? Color(red: 0x1E / 255.0, green: 0x19 / 255.0, blue: 0x35 / 255.0)
            : Color(red: 0xE9 / 255.0, green: 0xE2 / 255.0, blue: 0xFF / 255.0)
        let stripePrimary = dark
            ? Color(red: 0x8F / 255.0, green: 0x74 / 255.0, blue: 0xF5 / 255.0).opacity(0.36)
            : Color(red: 0x7B / 255.0, green: 0x5C / 255.0, blue: 0xE6 / 255.0).opacity(0.36)
        let stripeSecondary = dark
            ? Color(red: 0x5E / 255.0, green: 0x48 / 255.0, blue: 0xB8 / 255.0).opacity(0.24)
            : Color(red: 0xAB / 255.0, green: 0x92 / 255.0, blue: 0xFF / 255.0).opacity(0.26)
        let accentBorder = dark
            ? Color(red: 0x9F / 255.0, green: 0x84 / 255.0, blue: 0xFF / 255.0).opacity(0.62)
            : Color(red: 0x7B / 255.0, green: 0x5C / 255.0, blue: 0xE6 / 255.0).opacity(0.65)
        let labelColor = dark
            ? Color(red: 0xEA / 255.0, green: 0xE2 / 255.0, blue: 0xFF / 255.0)
            : Color(red: 0x3E / 255.0, green: 0x22 / 255.0, blue: 0x8F / 255.0)

        Button(action: onTap) {
            ZStack {
                Text(label)
                    .font(.system(size: 14, weight: .bold))
                    .tracking(0.5)
                    .foregroundStyle(labelColor)
                    .fixedSize()
                    .rotationEffect(.degrees(isLeftEdge ? -90 : 90))
            }
            .frame(width: 44)
            .frame(maxHeight: .infinity)
            .background(
                Canvas { context, size in
                    context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(railBase))
                    let step: CGFloat = 24
                    let strokeW: CGFloat = step * 0.44
                    let slope: CGFloat = size.width * 0.85
                    var y: CGFloat = -size.width * 2
                    var idx = 0
                    while y < size.height + size.width * 2 {
                        var path = Path()
                        path.move(to: CGPoint(x: -4, y: y))
                        path.addLine(to: CGPoint(x: size.width + 4, y: y + slope))
                        context.stroke(
                            path,
                            with: .color(idx % 2 == 0 ? stripePrimary : stripeSecondary),
                            lineWidth: strokeW
                        )
                        y += step
                        idx += 1
                    }
                    let borderX: CGFloat = isLeftEdge ? (size.width - 0.8) : 0.8
                    var borderPath = Path()
                    borderPath.move(to: CGPoint(x: borderX, y: 0))
                    borderPath.addLine(to: CGPoint(x: borderX, y: size.height))
                    context.stroke(borderPath, with: .color(accentBorder), lineWidth: 1.6)
                }
                .ignoresSafeArea()
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

// MARK: - Android-Exact Floating Capsule Pill Bottom Bar ("Капсула")

private struct FluxFloatingPillTabBar: View {
    @Environment(\.colorScheme) private var colorScheme
    @AppStorage("flux_theme_mode") private var themeMode: String = "system"
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_liquid_glass_enabled") private var liquidGlassEnabled: Bool = true
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false
    @Namespace private var pillNamespace

    @Binding var selectedTab: Int
    let totalUnread: Int
    let palette: FluxPalette
    let strings: FluxStrings

    @State private var isPressingGlassBar: Bool = false
    @State private var dragTabFraction: CGFloat? = nil
    @State private var lastHapticTab: Int = -1

    private var tabItems: [(index: Int, title: String, icon: String, badge: Int)] {
        [
            (0, "Чаты", "bubble.left.and.bubble.right.fill", totalUnread),
            (1, strings.callsHistoryTitle, "phone.fill", 0),
            (2, "Контакты", "person.2.fill", 0),
            (3, strings.settings, "gearshape.fill", 0)
        ]
    }

    var body: some View {
        let dark = (themeMode == "dark") || (themeMode != "light" && colorScheme == .dark)
        let isNew = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let useLiquidGlass = liquidGlassEnabled && !ultraOptimization

        if useLiquidGlass {
            liquidGlassTabBar(dark: dark)
        } else {
            minimalistTabBar(dark: dark, isNew: isNew)
        }
    }

    @ViewBuilder
    private func liquidGlassTabBar(dark: Bool) -> some View {
        let items = tabItems
        let count = CGFloat(items.count)
        let highlightedIndex: Int = {
            if let frac = dragTabFraction {
                return max(0, min(items.count - 1, Int(round(frac))))
            }
            return selectedTab
        }()

        GeometryReader { geo in
            let innerPadding: CGFloat = 6
            let usableWidth = max(1, geo.size.width - innerPadding * 2)
            let slotWidth = usableWidth / count
            let currentPos = dragTabFraction ?? CGFloat(selectedTab)
            let clampedPos = max(0, min(count - 1, currentPos))
            let lensX = innerPadding + clampedPos * slotWidth

            ZStack(alignment: .leading) {
                // Interactive iOS 27 Liquid Glass magnifying lens pill
                Capsule(style: .continuous)
                    .fill(
                        LinearGradient(
                            colors: dark
                                ? [
                                    Color.white.opacity(isPressingGlassBar ? 0.28 : 0.18),
                                    palette.primary.opacity(isPressingGlassBar ? 0.34 : 0.24),
                                    Color.white.opacity(0.08)
                                ]
                                : [
                                    Color.white.opacity(isPressingGlassBar ? 0.94 : 0.86),
                                    palette.primary.opacity(isPressingGlassBar ? 0.18 : 0.12),
                                    Color.white.opacity(0.68)
                                ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .overlay(
                        Capsule(style: .continuous)
                            .strokeBorder(
                                LinearGradient(
                                    colors: dark
                                        ? [
                                            Color.white.opacity(isPressingGlassBar ? 0.68 : 0.42),
                                            palette.primary.opacity(0.42),
                                            Color.white.opacity(0.20)
                                        ]
                                        : [
                                            Color.white.opacity(1.0),
                                            palette.primary.opacity(0.28),
                                            Color.white.opacity(0.80)
                                        ],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                ),
                                lineWidth: isPressingGlassBar ? 1.4 : 1.0
                            )
                    )
                    .shadow(
                        color: (isPressingGlassBar ? palette.primary : Color.black)
                            .opacity(dark ? (isPressingGlassBar ? 0.36 : 0.24) : (isPressingGlassBar ? 0.22 : 0.08)),
                        radius: isPressingGlassBar ? 12 : 6,
                        x: 0,
                        y: isPressingGlassBar ? 4 : 2
                    )
                    .frame(width: slotWidth, height: max(1, geo.size.height - innerPadding * 2))
                    .scaleEffect(x: isPressingGlassBar ? 1.08 : 1.0, y: isPressingGlassBar ? 1.12 : 1.0)
                    .offset(x: lensX)
                    .animation(
                        dragTabFraction != nil
                            ? .interactiveSpring(response: 0.18, dampingFraction: 0.82)
                            : .spring(response: 0.32, dampingFraction: 0.78),
                        value: lensX
                    )
                    .animation(.spring(response: 0.24, dampingFraction: 0.72), value: isPressingGlassBar)

                HStack(spacing: 0) {
                    ForEach(items, id: \.index) { item in
                        let isHighlighted = highlightedIndex == item.index
                        VStack(spacing: 2.5) {
                            ZStack(alignment: .topTrailing) {
                                Image(systemName: item.icon)
                                    .font(.system(size: 19, weight: isHighlighted ? .bold : .semibold))
                                    .foregroundStyle(isHighlighted ? palette.primary : (dark ? Color.white.opacity(0.76) : Color.primary.opacity(0.72)))
                                    .frame(width: 26, height: 22)
                                    .scaleEffect(isHighlighted && isPressingGlassBar ? 1.12 : 1.0)

                                if item.badge > 0 {
                                    Text(item.badge > 99 ? "99+" : "\(item.badge)")
                                        .font(.system(size: 9.5, weight: .bold, design: .rounded))
                                        .lineLimit(1)
                                        .fixedSize()
                                        .foregroundStyle(FluxDesignHelper.onPrimary(dark: dark))
                                        .padding(.horizontal, 5)
                                        .padding(.vertical, 1.5)
                                        .background(palette.primary, in: Capsule())
                                        .offset(x: 11, y: -6)
                                }
                            }
                            Text(item.title)
                                .font(.system(size: 10.5, weight: isHighlighted ? .bold : .medium))
                                .foregroundStyle(isHighlighted ? palette.primary : (dark ? Color.white.opacity(0.74) : Color.primary.opacity(0.70)))
                                .lineLimit(1)
                                .minimumScaleFactor(0.78)
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .contentShape(Rectangle())
                        .animation(.easeOut(duration: 0.14), value: isHighlighted)
                    }
                }
                .padding(.horizontal, innerPadding)
            }
            .contentShape(Capsule(style: .continuous))
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        let rawFrac = (value.location.x - innerPadding - slotWidth * 0.5) / max(1, slotWidth)
                        let clamped = max(0, min(count - 1, rawFrac))
                        let targetIdx = max(0, min(items.count - 1, Int(round(clamped))))
                        if !isPressingGlassBar {
                            isPressingGlassBar = true
                            lastHapticTab = selectedTab
                        }
                        dragTabFraction = clamped
                        if targetIdx != lastHapticTab {
                            lastHapticTab = targetIdx
                            let feedback = UISelectionFeedbackGenerator()
                            feedback.selectionChanged()
                            if selectedTab != targetIdx {
                                selectedTab = targetIdx
                            }
                        }
                    }
                    .onEnded { value in
                        let rawFrac = (value.location.x - innerPadding - slotWidth * 0.5) / max(1, slotWidth)
                        let clamped = max(0, min(count - 1, rawFrac))
                        let targetIdx = max(0, min(items.count - 1, Int(round(clamped))))
                        withAnimation(.spring(response: 0.28, dampingFraction: 0.76)) {
                            selectedTab = targetIdx
                            dragTabFraction = nil
                            isPressingGlassBar = false
                        }
                    }
            )
        }
        .frame(height: 64)
        .fluxLiquidGlassCapsule(tint: palette.primary, isDark: dark, interactive: true, elevation: 18)
        .padding(.horizontal, 16)
        .padding(.top, 4)
        .padding(.bottom, 6)
    }

    @ViewBuilder
    private func minimalistTabBar(dark: Bool, isNew: Bool) -> some View {
        let activeColor: Color = isNew
            ? FluxDesignHelper.onPrimary(dark: dark)
            : (dark ? Color(red: 0.54, green: 0.78, blue: 0.94) : palette.primary)
        let inactiveColor: Color = isNew
            ? .primary
            : (dark ? Color(red: 0.58, green: 0.64, blue: 0.74) : Color.secondary)
        let outerFill: Color = isNew
            ? FluxDesignHelper.tonalSurface(primary: palette.primary, dark: dark, level: 2).opacity(0.95)
            : (dark ? Color(red: 0.085, green: 0.115, blue: 0.165).opacity(0.94) : Color(.systemBackground).opacity(0.92))
        let outerStroke: Color = isNew
            ? Color.clear
            : (dark ? Color.white.opacity(0.20) : Color.black.opacity(0.10))
        let activePillFill: Color = isNew
            ? palette.primary.opacity(dark ? 0.30 : 0.18)
            : (dark ? Color(red: 0.25, green: 0.39, blue: 0.49).opacity(0.62) : palette.primary.opacity(0.16))
        let activePillStroke: Color = isNew
            ? Color.clear
            : (dark ? Color.white.opacity(0.32) : palette.primary.opacity(0.40))
        let resolvedActiveColor: Color = isNew ? palette.primary : activeColor

        HStack(spacing: 4) {
            ForEach(tabItems, id: \.index) { item in
                pillTabItem(
                    index: item.index,
                    title: item.title,
                    icon: item.icon,
                    badge: item.badge,
                    activeColor: resolvedActiveColor,
                    inactiveColor: inactiveColor,
                    activePillFill: activePillFill,
                    activePillStroke: activePillStroke,
                    isDark: dark,
                    isNew: isNew
                )
            }
        }
        .padding(isNew ? 6 : 5)
        .frame(height: isNew ? 64 : nil)
        .background {
            if isNew {
                Capsule(style: .continuous)
                    .fill(outerFill)
            } else {
                Capsule(style: .continuous)
                    .fill(.ultraThinMaterial)
                    .overlay(Capsule(style: .continuous).fill(outerFill))
                    .overlay(Capsule(style: .continuous).strokeBorder(outerStroke, lineWidth: 1))
            }
        }
        .shadow(color: Color.black.opacity(dark ? 0.28 : 0.10), radius: isNew ? 8 : 14, x: 0, y: 4)
        .padding(.horizontal, 16)
        .padding(.top, 4)
        .padding(.bottom, 6)
    }

    @ViewBuilder
    private func pillTabItem(
        index: Int,
        title: String,
        icon: String,
        badge: Int,
        activeColor: Color,
        inactiveColor: Color,
        activePillFill: Color,
        activePillStroke: Color,
        isDark: Bool,
        isNew: Bool
    ) -> some View {
        let isSelected = selectedTab == index
        Button {
            withAnimation(.spring(response: 0.28, dampingFraction: 0.80)) {
                selectedTab = index
            }
        } label: {
            if isNew {
                VStack(spacing: 2) {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: icon)
                            .font(.system(size: 19, weight: .semibold))
                            .foregroundStyle(isSelected ? activeColor : inactiveColor)
                            .frame(width: 24, height: 22)

                        if badge > 0 {
                            Text(badge > 99 ? "99+" : "\(badge)")
                                .font(.system(size: 9, weight: .bold, design: .rounded))
                                .lineLimit(1)
                                .fixedSize()
                                .foregroundStyle(FluxDesignHelper.onPrimary(dark: isDark))
                                .padding(.horizontal, 4.5)
                                .padding(.vertical, 1)
                                .background(palette.primary, in: Capsule())
                                .offset(x: 9, y: -6)
                        }
                    }
                    Text(title)
                        .font(.system(size: 10.5, weight: isSelected ? .bold : .medium))
                        .foregroundStyle(isSelected ? activeColor : inactiveColor)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background {
                    if isSelected {
                        Capsule(style: .continuous)
                            .fill(activePillFill)
                            .matchedGeometryEffect(id: "flux_active_pill", in: pillNamespace)
                    }
                }
                .contentShape(Capsule())
            } else {
                VStack(spacing: 3) {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: icon)
                            .font(.system(size: 19, weight: .semibold))
                            .foregroundStyle(isSelected ? activeColor : inactiveColor)
                            .frame(width: 28, height: 22)

                        if badge > 0 {
                            Text(badge > 99 ? "99+" : "\(badge)")
                                .font(.system(size: 10, weight: .bold, design: .rounded))
                                .lineLimit(1)
                                .fixedSize()
                                .foregroundStyle(isDark ? Color(red: 0.08, green: 0.12, blue: 0.18) : .white)
                                .padding(.horizontal, 5)
                                .padding(.vertical, 1.5)
                                .background(activeColor, in: Capsule())
                                .overlay(
                                    Capsule().stroke(
                                        isDark ? Color(red: 0.085, green: 0.115, blue: 0.165) : Color(.systemBackground),
                                        lineWidth: 1.5
                                    )
                                )
                                .offset(x: 10, y: -5)
                        }
                    }
                    Text(title)
                        .font(.system(size: 11, weight: isSelected ? .semibold : .medium))
                        .foregroundStyle(isSelected ? activeColor : inactiveColor)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .background {
                    if isSelected {
                        Capsule(style: .continuous)
                            .fill(activePillFill)
                            .overlay(Capsule(style: .continuous).strokeBorder(activePillStroke, lineWidth: 1))
                            .matchedGeometryEffect(id: "flux_active_pill", in: pillNamespace)
                    }
                }
                .contentShape(Capsule())
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Main Tabbed Shell

private struct MainShellScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @AppStorage("flux_nav_bar_style") private var navBarStyle: String = "bottom_bar"
    @AppStorage("flux_bottom_bar_variant") private var bottomBarVariant: String = "pill"
    let strings: FluxStrings
    let palette: FluxPalette
    let animSpeed: String

    @State private var currentTab = 0
    @State private var pillTab = 0
    @State private var railPage = 0
    @State private var showRailContactsSheet = false
    @State private var showRailCallsSheet = false
    @State private var navPath: [FluxChatItem] = []

    var body: some View {
        NavigationStack(path: $navPath) {
            ZStack(alignment: .top) {
                let totalUnread = maxClient.chats.filter { !$0.isArchived && !$0.isMuted }.reduce(0) { $0 + $1.unreadCount }
                if navBarStyle == "rail" {
                    // Exact Android 2-page swipeable split with vertical diagonal-striped edge rails ("С полоской")
                    TabView(selection: $railPage) {
                        HStack(spacing: 0) {
                            ChatsTabView(
                                strings: strings,
                                palette: palette,
                                animSpeed: animSpeed,
                                showRailQuickActions: true,
                                onOpenContacts: { showRailContactsSheet = true },
                                onOpenCalls: { showRailCallsSheet = true }
                            ) { chat, msgId in
                                maxClient.pendingJumpMessageId = msgId
                                navPath.append(chat)
                            }
                            .frame(maxWidth: .infinity, maxHeight: .infinity)

                            FluxEdgeRailView(
                                label: strings.settings,
                                isLeftEdge: false
                            ) {
                                withAnimation(.spring(response: 0.34, dampingFraction: 0.86)) {
                                    railPage = 1
                                }
                            }
                        }
                        .tag(0)

                        HStack(spacing: 0) {
                            FluxEdgeRailView(
                                label: strings.chatsAndCommunities,
                                isLeftEdge: true
                            ) {
                                withAnimation(.spring(response: 0.34, dampingFraction: 0.86)) {
                                    railPage = 0
                                }
                            }

                            SettingsScreen(strings: strings, palette: palette, isCompactRail: true) { chat in
                                withAnimation(.spring(response: 0.34, dampingFraction: 0.86)) {
                                    railPage = 0
                                }
                                navPath.append(chat)
                            }
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                        }
                        .tag(1)
                    }
                    .tabViewStyle(.page(indexDisplayMode: .never))
                } else if bottomBarVariant == "pill" {
                    // Smooth 1:1 interactive swipe paging across all 4 tabs paired with the floating bottom pill
                    TabView(selection: $pillTab) {
                        ChatsTabView(
                            strings: strings,
                            palette: palette,
                            animSpeed: animSpeed,
                            showCallsAction: false,
                            onOpenCalls: {
                                withAnimation(.spring(response: 0.30, dampingFraction: 0.86)) {
                                    pillTab = 1
                                }
                            }
                        ) { chat, msgId in
                            maxClient.pendingJumpMessageId = msgId
                            navPath.append(chat)
                        }
                        .tag(0)

                        CallsHistoryTabView(strings: strings, palette: palette)
                            .tag(1)

                        ContactsTabView(strings: strings, palette: palette) { chat in
                            pillTab = 0
                            navPath.append(chat)
                        }
                        .tag(2)

                        SettingsScreen(strings: strings, palette: palette) { chat in
                            pillTab = 0
                            navPath.append(chat)
                        }
                        .tag(3)
                    }
                    .tabViewStyle(.page(indexDisplayMode: .never))
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .safeAreaInset(edge: .bottom, spacing: 0) {
                        FluxFloatingPillTabBar(
                            selectedTab: $pillTab,
                            totalUnread: totalUnread,
                            palette: palette,
                            strings: strings
                        )
                    }
                } else {
                    // Classic native iOS TabView bottom bar
                    TabView(selection: $currentTab) {
                        ChatsTabView(strings: strings, palette: palette, animSpeed: animSpeed) { chat, msgId in
                            maxClient.pendingJumpMessageId = msgId
                            navPath.append(chat)
                        }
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

                        ContactsTabView(strings: strings, palette: palette) { chat in
                            currentTab = 0
                            navPath.append(chat)
                        }
                        .tabItem {
                            Label("Контакты", systemImage: "person.2.fill")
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
                }

                if let banner = maxClient.pendingDeepLinkBanner {
                    Color.clear
                        .frame(width: 0, height: 0)
                        .onAppear {
                            maxClient.pendingDeepLinkBanner = nil
                            maxClient.showInAppBanner(banner)
                        }
                }
            }
            .navigationDestination(for: FluxChatItem.self) { chat in
                ChatDetailScreen(chat: chat, strings: strings, palette: palette)
            }
            .sheet(isPresented: $showRailContactsSheet) {
                NavigationStack {
                    ContactsTabView(strings: strings, palette: palette) { chat in
                        showRailContactsSheet = false
                        railPage = 0
                        navPath.append(chat)
                    }
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Закрыть") { showRailContactsSheet = false }
                        }
                    }
                }
                .environmentObject(maxClient)
            }
            .sheet(isPresented: $showRailCallsSheet) {
                NavigationStack {
                    CallsHistoryTabView(strings: strings, palette: palette)
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) {
                                Button("Закрыть") { showRailCallsSheet = false }
                            }
                        }
                }
                .environmentObject(maxClient)
            }
            .onChange(of: maxClient.pendingDeepLinkChat) { target in
                guard let target else { return }
                currentTab = 0
                pillTab = 0
                railPage = 0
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
    @Environment(\.colorScheme) private var colorScheme
    @AppStorage("flux_compact_mode") private var compactMode: Bool = false
    @AppStorage("flux_glass_header") private var glassHeader: Bool = true
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_wallpaper_id") private var wallpaperId: String = "pastel_breeze"
    @AppStorage("flux_liquid_glass_enabled") private var liquidGlassEnabled: Bool = true
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false
    let strings: FluxStrings
    let palette: FluxPalette
    let animSpeed: String
    var showRailQuickActions: Bool = false
    var showCallsAction: Bool = false
    var onOpenContacts: (() -> Void)? = nil
    var onOpenCalls: (() -> Void)? = nil
    var onOpenChatAtMessage: ((FluxChatItem, Int64) -> Void)? = nil

    @State private var selectedFilter = "all"
    @State private var searchQuery = ""
    @State private var isSearching = false
    @State private var showNewChatAlert = false
    @State private var showFabMenu = false
    @State private var newGroupTitle = ""
    @State private var showStoryComposer = false
    @State private var viewingStory: FluxStoryItem? = nil
    @State private var showFoldersSheet = false
    @State private var showAccountsSheet = false
    @State private var showConfirmMarkAllRead = false

    private var subscribedChats: [FluxChatItem] {
        maxClient.chats.filter { !($0.isChannel && !$0.isSubscribed) }
    }

    private var archivedCount: Int {
        subscribedChats.filter { $0.isArchived }.count
    }

    private var visibleChats: [FluxChatItem] {
        let base = (!searchQuery.isEmpty ? maxClient.searchResults : subscribedChats.filter { !$0.isArchived })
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
        let isNewDesign = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let isDark = colorScheme == .dark
        ZStack(alignment: .bottomTrailing) {
            if isNewDesign {
                FluxWallpaperBackground(wallpaperId: wallpaperId, palette: palette)
            } else {
                Color(.systemGroupedBackground).ignoresSafeArea()
            }

            VStack(spacing: 0) {
                FluxTranslucentHeader(palette: palette, useGlass: glassHeader) {
                    if isNewDesign {
                        HStack(spacing: 10) {
                            HStack(spacing: 6) {
                                Text("Чаты")
                                    .font(.system(size: 24, weight: .heavy, design: .rounded))
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                if maxClient.connectionStatus != .ready {
                                    Text(connectionText)
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(1)
                                }
                            }

                            Spacer(minLength: 4)

                            HStack(spacing: 4) {
                                if (showRailQuickActions || showCallsAction), let onOpenCalls {
                                    Button(action: onOpenCalls) {
                                        Image(systemName: "phone")
                                            .font(.system(size: 19, weight: .medium))
                                            .foregroundStyle(.primary)
                                            .frame(width: 40, height: 40)
                                    }
                                    .buttonStyle(.plain)
                                }
                                if showRailQuickActions, let onOpenContacts {
                                    Button(action: onOpenContacts) {
                                        Image(systemName: "person.2")
                                            .font(.system(size: 19, weight: .medium))
                                            .foregroundStyle(.primary)
                                            .frame(width: 40, height: 40)
                                    }
                                    .buttonStyle(.plain)
                                }
                                if subscribedChats.contains(where: { !$0.isArchived && $0.unreadCount > 0 }) {
                                    Button {
                                        showConfirmMarkAllRead = true
                                    } label: {
                                        Image(systemName: "checkmark.circle")
                                            .font(.system(size: 19, weight: .medium))
                                            .foregroundStyle(.primary)
                                            .frame(width: 40, height: 40)
                                    }
                                    .buttonStyle(.plain)
                                }
                                Button {
                                    withAnimation(FluxMotion.spring(speed: animSpeed)) { isSearching.toggle() }
                                    if !isSearching { searchQuery = "" }
                                } label: {
                                    Image(systemName: isSearching ? "xmark" : "magnifyingglass")
                                        .font(.system(size: 19, weight: .medium))
                                        .foregroundStyle(.primary)
                                        .frame(width: 40, height: 40)
                                }
                                .buttonStyle(.plain)
                            }
                        }

                        if isSearching {
                            HStack(spacing: 8) {
                                Image(systemName: "magnifyingglass")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                TextField("Поиск по чатам, @нику или ID", text: $searchQuery)
                                    .onChange(of: searchQuery) { newValue in
                                        Task { await maxClient.searchChats(newValue) }
                                    }
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)
                            .background(
                                FluxDesignHelper.tonalSurface(primary: palette.primary, dark: isDark, level: 2),
                                in: RoundedRectangle(cornerRadius: 28, style: .continuous)
                            )
                            .padding(.top, 8)
                            .transition(.opacity.combined(with: .move(edge: .top)))
                        }
                    } else {
                        let btnSize: CGFloat = showRailQuickActions ? 30 : 34
                        HStack(spacing: showRailQuickActions ? 6 : 8) {
                            HStack(spacing: 8) {
                                FluxAvatarView(
                                    urlString: maxClient.me.avatarUrl,
                                    initials: String(maxClient.me.firstName.prefix(1)).ifEmpty("F"),
                                    size: showRailQuickActions ? 32 : 34,
                                    palette: palette,
                                    isOnline: maxClient.connectionStatus == .ready
                                )
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(showRailQuickActions ? "Чаты" : strings.chatsAndCommunities)
                                        .font(showRailQuickActions ? .subheadline.bold() : .headline.bold())
                                        .foregroundStyle(.primary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.78)
                                    Text(connectionText)
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(1)
                                }
                                .layoutPriority(1)
                            }
                            Spacer(minLength: 4)
                            HStack(spacing: showRailQuickActions ? 5 : 7) {
                                if (showRailQuickActions || showCallsAction), let onOpenCalls {
                                    Button(action: onOpenCalls) {
                                        Image(systemName: "phone.fill")
                                            .font(.system(size: showRailQuickActions ? 13 : 15, weight: .semibold))
                                            .foregroundStyle(.primary)
                                            .frame(width: btnSize, height: btnSize)
                                            .background(Color.primary.opacity(0.06), in: Circle())
                                    }
                                    .buttonStyle(.plain)
                                }
                                if showRailQuickActions, let onOpenContacts {
                                    Button(action: onOpenContacts) {
                                        Image(systemName: "person.2.fill")
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundStyle(.primary)
                                            .frame(width: btnSize, height: btnSize)
                                            .background(Color.primary.opacity(0.06), in: Circle())
                                    }
                                    .buttonStyle(.plain)
                                }
                                if subscribedChats.contains(where: { !$0.isArchived && $0.unreadCount > 0 }) {
                                    Button {
                                        showConfirmMarkAllRead = true
                                    } label: {
                                        Image(systemName: "checkmark.circle")
                                            .font(.system(size: showRailQuickActions ? 13 : 15, weight: .semibold))
                                            .foregroundStyle(.primary)
                                            .frame(width: btnSize, height: btnSize)
                                            .background(Color.primary.opacity(0.06), in: Circle())
                                    }
                                    .buttonStyle(.plain)
                                }
                                Button {
                                    withAnimation(FluxMotion.spring(speed: animSpeed)) { isSearching.toggle() }
                                    if !isSearching { searchQuery = "" }
                                } label: {
                                    Image(systemName: isSearching ? "xmark" : "magnifyingglass")
                                        .font(.system(size: showRailQuickActions ? 13 : 15, weight: .semibold))
                                        .frame(width: btnSize, height: btnSize)
                                        .background(Color.primary.opacity(0.06), in: Circle())
                                }
                                .buttonStyle(.plain)
                                Button {
                                    showNewChatAlert = true
                                } label: {
                                    Image(systemName: "square.and.pencil")
                                        .font(.system(size: showRailQuickActions ? 13 : 15, weight: .semibold))
                                        .foregroundStyle(palette.primary)
                                        .frame(width: btnSize, height: btnSize)
                                        .background(Color.primary.opacity(0.06), in: Circle())
                                }
                                .buttonStyle(.plain)
                            }
                            .fixedSize()
                        }

                        if isSearching {
                            TextField("Поиск по чатам, @нику или ID", text: $searchQuery)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(Color(.systemBackground).opacity(0.95), in: RoundedRectangle(cornerRadius: 12))
                                .padding(.top, 8)
                                .transition(.opacity.combined(with: .move(edge: .top)))
                                .onChange(of: searchQuery) { newValue in
                                    Task { await maxClient.searchChats(newValue) }
                                }
                        }
                    }

                    // Folder & filter chips strip (underline tabs in New design, pills in Old)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: isNewDesign ? 18 : 8) {
                            folderChip(id: "all", title: strings.tabAll, count: 0, isNew: isNewDesign)
                            folderChip(
                                id: "unread",
                                title: strings.tabUnread,
                                count: subscribedChats.filter { !$0.isArchived && $0.unreadCount > 0 }.count,
                                isNew: isNewDesign
                            )
                            folderChip(id: "personal", title: "Личные", count: 0, isNew: isNewDesign)
                            folderChip(id: "groups", title: "Группы", count: 0, isNew: isNewDesign)
                            folderChip(id: "channels", title: strings.tabChannels, count: 0, isNew: isNewDesign)

                            ForEach(maxClient.folders) { folder in
                                folderChip(id: folder.id, title: folder.title, count: 0, isNew: isNewDesign)
                            }

                            Button {
                                showFoldersSheet = true
                            } label: {
                                Image(systemName: "folder.badge.plus")
                                    .font(.caption.bold())
                                    .foregroundStyle(isNewDesign ? .secondary : palette.primary)
                                    .padding(.horizontal, isNewDesign ? 6 : 10)
                                    .padding(.vertical, 6)
                                    .background(isNewDesign ? Color.clear : palette.primary.opacity(0.12), in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.top, isNewDesign ? 10 : 8)
                    }
                }

                if visibleChats.isEmpty && (searchQuery.isEmpty || maxClient.messageSearchResults.isEmpty) {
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
                        LazyVStack(spacing: isNewDesign ? 0 : (compactMode ? 6 : 10)) {
                            if !searchQuery.isEmpty && !visibleChats.isEmpty {
                                Text("Чаты и пользователи")
                                    .font(.caption.bold())
                                    .foregroundStyle(.secondary)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(.horizontal, isNewDesign ? 16 : 4)
                            }
                            FluxStoryStripView(
                                stories: maxClient.stories,
                                meName: maxClient.me.fullName,
                                palette: palette,
                                onAddStory: { showStoryComposer = true },
                                onSelectStory: { st in viewingStory = st },
                                onRefreshStories: { maxClient.refreshStories() }
                            )
                            .padding(.horizontal, isNewDesign ? 12 : 0)

                            if archivedCount > 0 && selectedFilter == "all" && searchQuery.isEmpty {
                                NavigationLink {
                                    FluxArchivedChatsView(strings: strings, palette: palette)
                                } label: {
                                    let archiveRow = HStack(spacing: 12) {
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
                                    .padding(.horizontal, isNewDesign ? 16 : 14)
                                    .padding(.vertical, 10)
                                    if isNewDesign {
                                        archiveRow
                                    } else {
                                        archiveRow.fluxCard(cornerRadius: compactMode ? 14 : 18)
                                    }
                                }
                                .buttonStyle(.plain)
                            }

                            ForEach(visibleChats) { chat in
                                let activeDraft = maxClient.draftsByChat[chat.id] ?? chat.draftText
                                NavigationLink(value: chat) {
                                    let row = ChatRowView(chat: chat, palette: palette, compact: compactMode, draftText: activeDraft)
                                        .padding(.horizontal, isNewDesign ? 16 : 14)
                                        .padding(.vertical, compactMode ? 8 : 11)
                                    if isNewDesign {
                                        row
                                    } else {
                                        row.fluxCard(cornerRadius: compactMode ? 14 : 18)
                                    }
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

                            if !searchQuery.isEmpty && !maxClient.messageSearchResults.isEmpty {
                                Text("Сообщения")
                                    .font(.caption.bold())
                                    .foregroundStyle(.secondary)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(.horizontal, 4)
                                    .padding(.top, 6)

                                ForEach(maxClient.messageSearchResults) { msg in
                                    let targetChat = maxClient.chats.first(where: { $0.id == msg.chatId })
                                        ?? FluxChatItem(
                                            id: msg.chatId,
                                            title: msg.senderName.isEmpty ? "Чат" : msg.senderName,
                                            lastMessage: msg.text,
                                            lastTimestamp: msg.date,
                                            unreadCount: 0,
                                            isPinned: false,
                                            isMuted: false,
                                            isGroup: false,
                                            isChannel: false,
                                            isBot: false,
                                            isSaved: false,
                                            isLastOutgoing: false,
                                            isLastRead: true,
                                            typingText: nil,
                                            avatarUrl: msg.senderAvatarUrl,
                                            peerUserId: msg.senderId != 0 ? msg.senderId : nil,
                                            isOnline: false,
                                            isVerified: false,
                                            memberCount: 0
                                        )
                                    Button {
                                        onOpenChatAtMessage?(targetChat, msg.id)
                                    } label: {
                                        HStack(spacing: 12) {
                                            FluxAvatarView(
                                                urlString: targetChat.avatarUrl,
                                                initials: targetChat.initials,
                                                size: 42,
                                                palette: palette,
                                                isOnline: targetChat.isOnline
                                            )
                                            VStack(alignment: .leading, spacing: 3) {
                                                HStack {
                                                    Text(targetChat.title)
                                                        .font(.subheadline.bold())
                                                        .foregroundStyle(.primary)
                                                        .lineLimit(1)
                                                    Spacer()
                                                    if msg.date > 0 {
                                                        Text(formatUnixTime(msg.date))
                                                            .font(.caption2)
                                                            .foregroundStyle(.secondary)
                                                    }
                                                }
                                                Text(msg.text.isEmpty ? (msg.mediaLabel ?? "Вложение") : msg.text)
                                                    .font(.caption)
                                                    .foregroundStyle(.secondary)
                                                    .lineLimit(2)
                                            }
                                        }
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 10)
                                        .fluxCard(cornerRadius: 16)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                        .padding(.horizontal, isNewDesign ? 0 : (showRailQuickActions ? 10 : 14))
                        .padding(.top, isNewDesign ? 4 : 12)
                        .padding(.bottom, isNewDesign ? 96 : 12)
                        .animation(FluxMotion.flow(speed: animSpeed), value: visibleChats.count)
                    }
                    .refreshable {
                        maxClient.refreshStories()
                        await maxClient.loadMainChats()
                    }
                }
            }

            if isNewDesign {
                VStack(alignment: .trailing, spacing: 10) {
                    if showFabMenu {
                        VStack(alignment: .trailing, spacing: 8) {
                            Button {
                                withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) { showFabMenu = false }
                                showNewChatAlert = true
                            } label: {
                                Label("Создать группу / канал", systemImage: "person.3.fill")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 11)
                                    .background(
                                        FluxDesignHelper.tonalSurface(primary: palette.primary, dark: isDark, level: 2),
                                        in: Capsule(style: .continuous)
                                    )
                                    .shadow(color: Color.black.opacity(isDark ? 0.32 : 0.12), radius: 8, x: 0, y: 4)
                            }
                            .buttonStyle(.plain)

                            Button {
                                withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) { showFabMenu = false }
                                let saved = maxClient.openSavedMessagesChat()
                                maxClient.pendingDeepLinkChat = saved
                            } label: {
                                Label("Избранное", systemImage: "bookmark.fill")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 11)
                                    .background(
                                        FluxDesignHelper.tonalSurface(primary: palette.primary, dark: isDark, level: 2),
                                        in: Capsule(style: .continuous)
                                    )
                                    .shadow(color: Color.black.opacity(isDark ? 0.32 : 0.12), radius: 8, x: 0, y: 4)
                            }
                            .buttonStyle(.plain)
                        }
                        .transition(.opacity.combined(with: .move(edge: .bottom)))
                    }

                    Button {
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                            showFabMenu.toggle()
                        }
                    } label: {
                        let fabIcon = Image(systemName: "plus")
                            .font(.system(size: 22, weight: .bold))
                            .foregroundStyle(liquidGlassEnabled && !ultraOptimization ? palette.primary : FluxDesignHelper.onPrimaryContainer(dark: isDark))
                            .rotationEffect(.degrees(showFabMenu ? 45 : 0))
                            .frame(width: 56, height: 56)
                        if liquidGlassEnabled && !ultraOptimization {
                            fabIcon
                                .fluxLiquidGlassCircle(tint: palette.primary, isDark: isDark, interactive: true, elevation: 14)
                        } else {
                            fabIcon
                                .background(FluxDesignHelper.primaryContainer(dark: isDark), in: Circle())
                                .shadow(color: Color.black.opacity(isDark ? 0.35 : 0.16), radius: 10, x: 0, y: 4)
                        }
                    }
                    .buttonStyle(.plain)
                }
                .padding(.trailing, 18)
                .padding(.bottom, 14)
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
            let authorKey = fluxNormalizedStoryAuthorKey(story)
            let authorStories = maxClient.stories
                .filter { fluxNormalizedStoryAuthorKey($0) == authorKey }
                .sorted { $0.createdAtSec < $1.createdAtSec }
            let currentIdx = authorStories.firstIndex(where: { $0.id == story.id }) ?? 0
            let prevStory: FluxStoryItem? = currentIdx > 0 ? authorStories[currentIdx - 1] : nil
            let nextStory: FluxStoryItem? = currentIdx + 1 < authorStories.count ? authorStories[currentIdx + 1] : nil
            let resolvedOwner = story.authorId > 0 ? story.authorId : story.chatId
            let isOwnStory = story.chatId == 0 ||
                (maxClient.me.id > 0 && (story.authorId == maxClient.me.id || story.chatId == maxClient.me.id))
            FluxStoryViewerSheet(
                story: story,
                palette: palette,
                storyIndex: currentIdx,
                totalStories: max(1, authorStories.count),
                isOwnStory: isOwnStory,
                onMarkViewed: {
                    maxClient.markStoryViewed(storyId: story.id)
                },
                onPrev: prevStory.map { prev in { viewingStory = prev } },
                onNext: nextStory.map { next in { viewingStory = next } },
                onDelete: isOwnStory ? {
                    maxClient.deleteStory(storyId: story.id)
                    viewingStory = nil
                } : nil,
                onReact: { emoji in
                    maxClient.reactToStory(
                        storyId: story.id,
                        ownerId: resolvedOwner,
                        ownerType: story.ownerType,
                        emoji: emoji
                    )
                },
                onLoadStats: {
                    await maxClient.fetchStoryStats(
                        storyId: story.id,
                        ownerId: resolvedOwner,
                        ownerType: story.ownerType
                    )
                },
                onEditCaption: { newCaption in
                    await maxClient.editStoryCaption(
                        storyId: story.id,
                        newCaption: newCaption,
                        ownerId: resolvedOwner,
                        ownerType: story.ownerType
                    )
                }
            )
        }
        .sheet(isPresented: $showNewChatAlert) {
            FluxCreateGroupChannelWizardSheet(
                palette: palette,
                initialIsChannel: false,
                onCreated: { createdId in
                    if let chat = maxClient.chats.first(where: { $0.id == createdId }) {
                        maxClient.pendingDeepLinkChat = chat
                    }
                }
            )
            .environmentObject(maxClient)
        }
        .alert("Прочитать все чаты?", isPresented: $showConfirmMarkAllRead) {
            Button("Прочитать") {
                maxClient.markAllChatsRead()
            }
            Button("Отмена", role: .cancel) {}
        } message: {
            Text("Все непрочитанные сообщения будут отмечены прочитанными.")
        }
    }

    @ViewBuilder
    private func folderChip(id: String, title: String, count: Int, isNew: Bool) -> some View {
        let selected = selectedFilter == id
        Button {
            withAnimation(FluxMotion.spring(speed: animSpeed)) {
                selectedFilter = id
            }
        } label: {
            if isNew {
                VStack(spacing: 6) {
                    HStack(spacing: 5) {
                        Text(title)
                            .font(.subheadline.weight(selected ? .bold : .medium))
                            .foregroundStyle(selected ? palette.primary : .secondary)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                        if count > 0 {
                            Text("\(count)")
                                .font(.system(size: 10.5, weight: .bold, design: .rounded))
                                .lineLimit(1)
                                .fixedSize()
                                .padding(.horizontal, 6)
                                .padding(.vertical, 1.5)
                                .background(palette.primary.opacity(selected ? 0.22 : 0.12), in: Capsule())
                                .foregroundStyle(selected ? palette.primary : .secondary)
                        }
                    }
                    Capsule(style: .continuous)
                        .fill(selected ? palette.primary : Color.clear)
                        .frame(height: 2.5)
                }
                .padding(.horizontal, 2)
                .padding(.vertical, 2)
            } else {
                HStack(spacing: 5) {
                    Text(title)
                        .font(.caption.weight(.semibold))
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                    if count > 0 {
                        Text("\(count)")
                            .font(.system(size: 10, weight: .bold, design: .rounded))
                            .lineLimit(1)
                            .fixedSize()
                            .padding(.horizontal, 5.5)
                            .padding(.vertical, 1.5)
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
    @ObservedObject private var badgeStore = FluxBadgeStore.shared
    let chat: FluxChatItem
    let palette: FluxPalette
    var compact: Bool = false
    var draftText: String = ""

    private var effectiveLastMessage: String {
        if chat.lastMessageId != 0 && badgeStore.deletedIds.contains(String(chat.lastMessageId)) {
            return "Сообщение удалено в Flux"
        }
        return chat.lastMessage.isEmpty ? " " : chat.lastMessage
    }

    var body: some View {
        HStack(spacing: 12) {
            FluxAvatarView(
                urlString: chat.avatarUrl,
                initials: chat.initials,
                size: compact ? 44 : 54,
                palette: palette,
                isOnline: chat.isBot ? false : chat.isOnline,
                isSavedMessages: chat.isSaved
            )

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
                        let isDeletedInFlux = chat.lastMessageId != 0 && badgeStore.deletedIds.contains(String(chat.lastMessageId))
                        let thumbUrl = isDeletedInFlux ? nil : chat.lastMessageThumbUrl
                        HStack(spacing: 6) {
                            if let thumbUrl, !thumbUrl.isEmpty {
                                FluxRemoteImageView(
                                    urlString: thumbUrl,
                                    localPath: nil,
                                    contentMode: .fill
                                )
                                .frame(width: 18, height: 18)
                                .clipped()
                                .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
                            }
                            Text(
                                (thumbUrl != nil && !(thumbUrl?.isEmpty ?? true))
                                    ? effectiveLastMessage
                                        .replacingOccurrences(of: "📷 ", with: "")
                                        .replacingOccurrences(of: "🎬 ", with: "")
                                        .replacingOccurrences(of: "⭕ ", with: "")
                                        .replacingOccurrences(of: "🖼 ", with: "")
                                    : effectiveLastMessage
                            )
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                        }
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

    @State private var showCreateLinkSheet = false
    @State private var showJoinLinkSheet = false
    @State private var callTitleInput = ""
    @State private var callLinkInput = ""
    @State private var isCallLinkBusy = false
    @State private var callLinkError: String? = nil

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

            // Quick actions: Create Call Link & Join by Link
            HStack(spacing: 10) {
                Button {
                    callTitleInput = ""
                    callLinkError = nil
                    showCreateLinkSheet = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "video.badge.plus")
                            .font(.title3)
                            .foregroundStyle(.white)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Создать ссылку")
                                .font(.caption.bold())
                                .foregroundStyle(.white)
                            Text("Видеоконференция")
                                .font(.caption2)
                                .foregroundStyle(.white.opacity(0.85))
                        }
                        Spacer()
                    }
                    .padding(12)
                    .background(
                        LinearGradient(colors: [palette.primary, palette.secondary], startPoint: .topLeading, endPoint: .bottomTrailing),
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous)
                    )
                }
                .buttonStyle(.plain)

                Button {
                    callLinkInput = ""
                    callLinkError = nil
                    showJoinLinkSheet = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "link.badge.plus")
                            .font(.title3)
                            .foregroundStyle(palette.primary)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Войти по ссылке")
                                .font(.caption.bold())
                                .foregroundStyle(.primary)
                            Text("max.ru/call/…")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    .padding(12)
                    .fluxCard(cornerRadius: 16)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)

            if let callLinkError, !callLinkError.isEmpty {
                Text(callLinkError)
                    .font(.caption)
                    .foregroundStyle(.red)
                    .padding(.horizontal, 16)
                    .padding(.bottom, 6)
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
        .onAppear {
            maxClient.refreshCallHistory()
        }
        .alert("Создать ссылку на звонок", isPresented: $showCreateLinkSheet) {
            TextField("Название встречи (необязательно)", text: $callTitleInput)
            Button("Создать") {
                isCallLinkBusy = true
                callLinkError = nil
                let title = callTitleInput.trimmingCharacters(in: .whitespacesAndNewlines)
                Task {
                    let (_, err) = await maxClient.createCallJoinLink(title: title, isVideo: true, chatId: 0)
                    isCallLinkBusy = false
                    if let err, !err.isEmpty { callLinkError = err }
                }
            }
            Button(strings.cancel, role: .cancel) {}
        } message: {
            Text("Будет создана комната MAX и ссылка, которой можно поделиться с участниками.")
        }
        .alert("Войти в звонок по ссылке", isPresented: $showJoinLinkSheet) {
            TextField("https://max.ru/call/…", text: $callLinkInput)
            Button("Войти") {
                let link = callLinkInput.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !link.isEmpty else { return }
                isCallLinkBusy = true
                callLinkError = nil
                Task {
                    let err = await maxClient.joinVideoCallByLink(joinLink: link, isVideo: true)
                    isCallLinkBusy = false
                    if let err, !err.isEmpty { callLinkError = err }
                }
            }
            Button(strings.cancel, role: .cancel) {}
        } message: {
            Text("Вставьте ссылку на групповой звонок MAX.")
        }
    }
}

// MARK: - Contacts Tab (Replaces QR Tab in No-Stripe Bottom Bar & Quick Access in Rail Mode)

private struct ContactsTabView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let strings: FluxStrings
    let palette: FluxPalette
    let onOpenChat: (FluxChatItem) -> Void

    @State private var searchQuery = ""
    @State private var foundUser: FluxUserItem? = nil
    @State private var isLookingUp = false
    @State private var lookupDone = false
    @State private var showPhoneContacts = false

    private var sortedContacts: [FluxUserItem] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filtered = maxClient.contacts.filter { user in
            guard !q.isEmpty else { return true }
            return user.fullName.lowercased().contains(q) ||
                user.username.lowercased().contains(q) ||
                user.phone.lowercased().contains(q) ||
                "\(user.id)".contains(q)
        }
        return filtered.sorted { lhs, rhs in
            if lhs.isOnline != rhs.isOnline { return lhs.isOnline && !rhs.isOnline }
            return lhs.fullName.localizedCaseInsensitiveCompare(rhs.fullName) == .orderedAscending
        }
    }

    private func openDialog(for user: FluxUserItem) {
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
                    isBot: user.isBot,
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

    var body: some View {
        VStack(spacing: 0) {
            FluxTranslucentHeader(palette: palette) {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 1) {
                        Text("Контакты")
                            .font(.headline.bold())
                        Text("\(maxClient.contacts.count) в MAX")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button {
                        showPhoneContacts = true
                    } label: {
                        Label("Из iPhone", systemImage: "person.crop.circle.badge.plus")
                            .font(.caption.bold())
                            .padding(.horizontal, 11)
                            .padding(.vertical, 7)
                            .background(palette.primary.opacity(0.14), in: Capsule())
                            .foregroundStyle(palette.primary)
                    }
                    .buttonStyle(.plain)
                }

                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(.secondary)
                    TextField("Имя, @ник, телефон (+7...) или ID", text: $searchQuery)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled(true)
                        .onChange(of: searchQuery) { _ in
                            lookupDone = false
                            foundUser = nil
                        }
                    if !searchQuery.isEmpty {
                        Button {
                            searchQuery = ""
                            foundUser = nil
                            lookupDone = false
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(.secondary)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(Color(.systemBackground).opacity(0.95), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .padding(.top, 8)
            }

            ScrollView {
                LazyVStack(spacing: 10) {
                    // Global phone / Digital ID lookup action whenever the user types a number or ID
                    let trimmed = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
                    if trimmed.count >= 4 {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack(spacing: 10) {
                                Image(systemName: "person.badge.magnifyingglass")
                                    .foregroundStyle(palette.primary)
                                Text("Найти в MAX по номеру или ID")
                                    .font(.subheadline.weight(.semibold))
                                Spacer()
                                Button {
                                    isLookingUp = true
                                    Task {
                                        if let byId = await maxClient.findUserByIdQuery(trimmed) {
                                            foundUser = byId
                                        } else {
                                            foundUser = await maxClient.findUserByPhone(trimmed)
                                        }
                                        isLookingUp = false
                                        lookupDone = true
                                    }
                                } label: {
                                    if isLookingUp {
                                        ProgressView().scaleEffect(0.8)
                                    } else {
                                        Text("Найти")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(palette.primary, in: Capsule())
                                            .foregroundStyle(.white)
                                    }
                                }
                                .buttonStyle(.plain)
                            }

                            if let user = foundUser {
                                contactRow(user: user)
                            } else if lookupDone {
                                Text("Пользователь не найден")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(14)
                        .fluxCard(cornerRadius: 18)
                        .padding(.horizontal, 16)
                    }

                    if sortedContacts.isEmpty {
                        VStack(spacing: 12) {
                            Image(systemName: "person.2.slash")
                                .font(.system(size: 42))
                                .foregroundStyle(palette.primary.opacity(0.7))
                            Text(searchQuery.isEmpty ? "Список контактов пуст" : "Никого не найдено")
                                .font(.headline)
                            Text("Синхронизируйте контакты из iPhone или введите номер телефона выше, чтобы начать переписку.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                                .padding(.horizontal, 28)
                            Button {
                                showPhoneContacts = true
                            } label: {
                                Label("Открыть контакты iPhone", systemImage: "person.crop.circle.badge.plus")
                                    .font(.subheadline.bold())
                                    .padding(.horizontal, 18)
                                    .padding(.vertical, 10)
                                    .background(palette.primary, in: Capsule())
                                    .foregroundStyle(.white)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.top, 52)
                    } else {
                        ForEach(sortedContacts) { user in
                            contactRow(user: user)
                                .padding(.horizontal, 16)
                        }
                    }
                }
                .padding(.vertical, 12)
            }
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
        .sheet(isPresented: $showPhoneContacts) {
            FluxPhoneContactsSheet(palette: palette) { chat in
                onOpenChat(chat)
            }
            .environmentObject(maxClient)
        }
    }

    @ViewBuilder
    private func contactRow(user: FluxUserItem) -> some View {
        HStack(spacing: 12) {
            Button {
                openDialog(for: user)
            } label: {
                HStack(spacing: 12) {
                    FluxAvatarView(
                        urlString: user.avatarUrl,
                        initials: String(user.fullName.prefix(1)).ifEmpty("F"),
                        size: 46,
                        palette: palette,
                        isOnline: user.isOnline
                    )
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 5) {
                            Text(user.fullName)
                                .font(.subheadline.bold())
                                .foregroundStyle(.primary)
                                .lineLimit(1)
                            if user.isVerified {
                                FluxVerifiedBadgeView(size: 13)
                            }
                            FluxBadgeView(
                                userId: user.id,
                                displayName: user.fullName,
                                size: 15,
                                palette: palette
                            )
                        }
                        Text(user.isOnline ? "В сети" : (!user.username.isEmpty ? "@\(user.username)" : (!user.phone.isEmpty ? user.phone : "MAX")))
                            .font(.caption)
                            .foregroundStyle(user.isOnline ? palette.primary : .secondary)
                            .lineLimit(1)
                    }
                    Spacer()
                }
            }
            .buttonStyle(.plain)

            Button {
                openDialog(for: user)
            } label: {
                Image(systemName: "bubble.left.fill")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(palette.primary)
                    .frame(width: 34, height: 34)
                    .background(palette.primary.opacity(0.12), in: Circle())
            }
            .buttonStyle(.plain)

            Button {
                Task {
                    await maxClient.startCall(userId: user.id, peerName: user.fullName, isVideo: false)
                }
            } label: {
                Image(systemName: "phone.fill")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(Color.green)
                    .frame(width: 34, height: 34)
                    .background(Color.green.opacity(0.12), in: Circle())
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .fluxCard(cornerRadius: 18)
    }
}

// MARK: - Redesigned Modern iOS Settings Screen (Clean Telegram / Apple Native Style)

struct FluxSettingsIconBadge: View {
    let icon: String
    let colors: [Color]
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"

    var body: some View {
        if FluxDesignHelper.isNewDesign(chatDesignStyle) {
            Image(systemName: icon)
                .font(.system(size: 19, weight: .medium))
                .foregroundStyle(.secondary)
                .frame(width: 28, height: 28)
        } else {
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
}

private struct SettingsScreen: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject private var bgKeepAlive = FluxIosBackgroundKeepAlive.shared
    @AppStorage("flux_language") private var langCode: String = "ru"
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"

    let strings: FluxStrings
    let palette: FluxPalette
    var isCompactRail: Bool = false
    var onOpenChat: (FluxChatItem) -> Void = { _ in }

    @State private var showProfileEdit = false
    @State private var showProfilePhotos = false
    @State private var firstName = ""
    @State private var lastName = ""
    @State private var username = ""
    @State private var bio = ""
    @State private var profileSaveError: String? = nil
    @State private var isSavingProfile = false
    @State private var cacheSizeLabel = ""
    @State private var copiedIdNotice = false
    @State private var copiedLinkNotice = false
    @State private var phoneRevealed = false
    @State private var avatarPickerItem: PhotosPickerItem? = nil
    @State private var isUploadingAvatar = false
    @State private var showProfileQrAlert = false
    @State private var showLogoutConfirm = false

    var body: some View {
        let isNewDesign = FluxDesignHelper.isNewDesign(chatDesignStyle)
        ScrollView {
            VStack(spacing: 16) {
                profileHeroCard

                // Group 1: Customization & Organization (single-account, direct Appearance link)
                settingsGroup {
                    NavigationLink {
                        FluxAppearanceSettingsView(strings: strings, palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "paintbrush.fill",
                            colors: [Color(red: 0.36, green: 0.35, blue: 0.91), Color(red: 0.56, green: 0.38, blue: 0.98)],
                            title: strings.appearance,
                            subtitle: ""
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
                        FluxSecuritySettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "lock.shield.fill",
                            colors: [Color(red: 0.24, green: 0.50, blue: 0.96), Color(red: 0.16, green: 0.34, blue: 0.88)],
                            title: "Безопасность и 2FA",
                            subtitle: FluxAppLockManager.shared.isPasscodeEnabled
                                ? "Код-пароль включён • Облачный пароль 2FA"
                                : "Код-пароль, Face ID и облачный пароль MAX"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxPrivacySettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "eye.slash.fill",
                            colors: [Color(red: 0.20, green: 0.74, blue: 0.45), Color(red: 0.10, green: 0.58, blue: 0.40)],
                            title: "Приватность MAX и удалёнки",
                            subtitle: maxClient.keepDeletedMessages ? "Режим удалёнок включён" : "Номер, онлайн, звонки, группы"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxBlockedUsersView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "hand.raised.fill",
                            colors: [Color(red: 0.92, green: 0.26, blue: 0.28), Color(red: 0.78, green: 0.16, blue: 0.22)],
                            title: "Чёрный список",
                            subtitle: maxClient.blockedUsers.isEmpty ? "Нет заблокированных" : "Заблокировано: \(maxClient.blockedUsers.count)"
                        )
                    }
                    .buttonStyle(.plain)

                    Divider().padding(.leading, 56)

                    NavigationLink {
                        FluxPermissionsSettingsView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "checkmark.shield.fill",
                            colors: [Color(red: 0.18, green: 0.68, blue: 0.92), Color(red: 0.14, green: 0.46, blue: 0.90)],
                            title: "Разрешения",
                            subtitle: "Камера, микрофон, уведомления, контакты, геолокация"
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

                    NavigationLink {
                        FluxCacheManagerView(palette: palette)
                    } label: {
                        settingsNavRow(
                            icon: "internaldrive.fill",
                            colors: [Color(red: 0.36, green: 0.78, blue: 0.68), Color(red: 0.18, green: 0.62, blue: 0.56)],
                            title: "Данные и кеш",
                            subtitle: cacheSizeLabel.isEmpty ? "Очистка по категориям" : "Занято: \(cacheSizeLabel)"
                        )
                    }
                    .buttonStyle(.plain)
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

                    NavigationLink {
                        FluxIosAboutChangelogView(palette: palette)
                    } label: {
                        HStack(spacing: 12) {
                            FluxSettingsIconBadge(
                                icon: "sparkles",
                                colors: [palette.primary, palette.secondary]
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Flux для iOS")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                Text("История версий v1.0 → v1.5 • Kotlin Multiplatform")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text("v1.5")
                                .font(.caption.bold())
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(palette.primary.opacity(0.14), in: Capsule())
                                .foregroundStyle(palette.primary)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 11)
                    }
                    .buttonStyle(.plain)
                }

                // Group 4: Separate Log Out card with confirmation
                Button(role: .destructive) {
                    showLogoutConfirm = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "rectangle.portrait.and.arrow.right")
                            .font(.subheadline.weight(.semibold))
                        Text("Выйти из аккаунта")
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(.red)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .fluxCard(cornerRadius: 18)
                }
                .buttonStyle(.plain)

                Text("flux • Версия 1.5")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .padding(.top, 2)
            }
            .padding(.horizontal, isCompactRail ? 10 : 16)
            .padding(.top, 12)
            .padding(.bottom, 30)
        }
        .background(
            (isNewDesign
                ? FluxDesignHelper.tonalBackground(primary: palette.primary, dark: colorScheme == .dark)
                : Color(.systemGroupedBackground))
            .ignoresSafeArea()
        )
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
        .sheet(isPresented: $showProfilePhotos) {
            FluxProfilePhotosSheet(palette: palette)
                .environmentObject(maxClient)
        }
        .frame(maxWidth: .infinity)
        .alert("Выйти из аккаунта", isPresented: $showLogoutConfirm) {
            Button("Отмена", role: .cancel) {}
            Button("Выйти", role: .destructive) {
                maxClient.logOut()
            }
        } message: {
            Text("Точно выйти из аккаунта?")
        }
        .sheet(isPresented: $showProfileQrAlert) {
            NavigationStack {
                let rawProfileLink = maxClient.me.profileLink.trimmingCharacters(in: .whitespacesAndNewlines)
                let uname = maxClient.me.username.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "@"))
                let phoneDigits = maxClient.me.phone.filter { $0.isNumber || $0 == "+" }
                let link: String = {
                    if rawProfileLink.hasPrefix("http://") || rawProfileLink.hasPrefix("https://") {
                        return rawProfileLink
                    }
                    if !rawProfileLink.isEmpty {
                        return "https://max.ru/\(rawProfileLink.trimmingCharacters(in: CharacterSet(charactersIn: "/")))"
                    }
                    if !uname.isEmpty {
                        return "https://max.ru/\(uname)"
                    }
                    if !phoneDigits.isEmpty {
                        return "https://max.ru/\(phoneDigits)"
                    }
                    if maxClient.me.id > 0 {
                        return "https://max.ru/u/\(maxClient.me.id)"
                    }
                    return "https://max.ru"
                }()
                VStack(spacing: 18) {
                    Spacer(minLength: 8)
                    FluxQrCodeImage(content: link, size: 220)
                        .shadow(color: Color.black.opacity(0.14), radius: 14, x: 0, y: 6)

                    VStack(spacing: 4) {
                        Text(maxClient.me.fullName)
                            .font(.title3.bold())
                        Text(link)
                            .font(.subheadline)
                            .foregroundStyle(palette.primary)
                            .multilineTextAlignment(.center)
                    }

                    HStack(spacing: 12) {
                        Button {
                            UIPasteboard.general.string = link
                            copiedLinkNotice = true
                            showProfileQrAlert = false
                        } label: {
                            Label("Скопировать", systemImage: "doc.on.doc")
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(palette.primary, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                .foregroundStyle(.white)
                        }
                        .buttonStyle(.plain)

                        ShareLink(item: link) {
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
                .navigationTitle("QR-код профиля")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("Готово") { showProfileQrAlert = false }
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }

    @ViewBuilder
    private var profileHeroCard: some View {
        let isNew = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let heroContent = VStack(spacing: 12) {
            // Top bar: frameless icons in New design, frosted capsules in Old
            HStack {
                Button {
                    showProfileQrAlert = true
                } label: {
                    let qrIcon = Image(systemName: "qrcode")
                        .font(.system(size: isNew ? 21 : 18, weight: .medium))
                        .foregroundStyle(.primary)
                        .frame(width: 44, height: 44)
                    if isNew {
                        qrIcon
                    } else {
                        qrIcon
                            .background(.ultraThinMaterial, in: Circle())
                            .overlay(Circle().stroke(Color.primary.opacity(0.12), lineWidth: 0.8))
                    }
                }
                .buttonStyle(.plain)

                Spacer()

                let trailingControls = HStack(spacing: 2) {
                    Button {
                        firstName = maxClient.me.firstName
                        lastName = maxClient.me.lastName
                        username = maxClient.me.username
                        bio = maxClient.me.bio
                        profileSaveError = nil
                        showProfileEdit = true
                    } label: {
                        Image(systemName: "pencil")
                            .font(.system(size: isNew ? 20 : 17, weight: .medium))
                            .foregroundStyle(.primary)
                            .frame(width: 42, height: 44)
                    }
                    .buttonStyle(.plain)

                    Menu {
                        Button {
                            firstName = maxClient.me.firstName
                            lastName = maxClient.me.lastName
                            username = maxClient.me.username
                            bio = maxClient.me.bio
                            profileSaveError = nil
                            showProfileEdit = true
                        } label: {
                            Label("Редактировать профиль", systemImage: "pencil")
                        }
                        Button {
                            showProfilePhotos = true
                        } label: {
                            Label("Фотографии профиля", systemImage: "photo.on.rectangle")
                        }
                        Button {
                            showProfileQrAlert = true
                        } label: {
                            Label("QR и ссылка профиля", systemImage: "qrcode")
                        }
                    } label: {
                        Image(systemName: "ellipsis")
                            .font(.system(size: isNew ? 20 : 17, weight: .semibold))
                            .rotationEffect(.degrees(90))
                            .foregroundStyle(.primary)
                            .frame(width: 40, height: 44)
                    }
                }

                if isNew {
                    trailingControls
                } else {
                    trailingControls
                        .padding(.horizontal, 4)
                        .background(.ultraThinMaterial, in: Capsule())
                        .overlay(Capsule().stroke(Color.primary.opacity(0.12), lineWidth: 0.8))
                }
            }

            if isNew {
                PhotosPicker(selection: $avatarPickerItem, matching: .images) {
                    ZStack {
                        FluxAvatarView(
                            urlString: maxClient.me.avatarUrl,
                            initials: String(maxClient.me.firstName.prefix(1)).ifEmpty("F"),
                            size: 88,
                            palette: palette,
                            isOnline: false
                        )
                        .overlay(
                            Circle()
                                .stroke(palette.primary.opacity(0.5), lineWidth: 2.5)
                        )
                        if isUploadingAvatar {
                            Circle()
                                .fill(Color.black.opacity(0.35))
                                .frame(width: 88, height: 88)
                            ProgressView().tint(.white)
                        }
                    }
                }
                .buttonStyle(.plain)
            } else {
                ZStack(alignment: .bottomTrailing) {
                    FluxAvatarView(
                        urlString: maxClient.me.avatarUrl,
                        initials: String(maxClient.me.firstName.prefix(1)).ifEmpty("F"),
                        size: 96,
                        palette: palette,
                        isOnline: false
                    )
                    .shadow(color: palette.primary.opacity(0.24), radius: 14, x: 0, y: 6)

                    PhotosPicker(selection: $avatarPickerItem, matching: .images) {
                        ZStack {
                            Circle()
                                .fill(palette.primary)
                                .frame(width: 32, height: 32)
                                .overlay(Circle().stroke(Color(.systemGroupedBackground), lineWidth: 3))
                            if isUploadingAvatar {
                                ProgressView()
                                    .tint(.white)
                                    .scaleEffect(0.65)
                            } else {
                                Image(systemName: "camera.fill")
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
            }

            VStack(spacing: 4) {
                HStack(spacing: 6) {
                    Text(maxClient.me.fullName)
                        .font(isNew ? .system(size: 22, weight: .bold, design: .rounded) : .title3.bold())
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

                if isNew {
                    if !maxClient.me.phone.isEmpty {
                        Button {
                            withAnimation(.easeInOut(duration: 0.2)) {
                                phoneRevealed.toggle()
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Text(maxClient.me.phone)
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                    .blur(radius: phoneRevealed ? 0 : 6)
                                Image(systemName: phoneRevealed ? "eye.slash" : "eye")
                                    .font(.system(size: 13))
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .buttonStyle(.plain)
                        .padding(.top, 2)
                    }

                    if !maxClient.me.username.isEmpty {
                        Text("@\(maxClient.me.username)")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                } else {
                    let metaParts = [
                        maxClient.me.phone.isEmpty ? nil : maxClient.me.phone,
                        maxClient.me.username.isEmpty ? nil : "@\(maxClient.me.username)"
                    ].compactMap { $0 }

                    if !metaParts.isEmpty {
                        Text(metaParts.joined(separator: " • "))
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }

                if !maxClient.me.bio.isEmpty {
                    Text(maxClient.me.bio)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 18)
                        .padding(.top, 2)
                }

                if !maxClient.me.username.isEmpty {
                    let link = "https://max.ru/\(maxClient.me.username)"
                    Button {
                        UIPasteboard.general.string = link
                        copiedLinkNotice = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                            copiedLinkNotice = false
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: copiedLinkNotice ? "checkmark.circle.fill" : "link")
                                .font(.system(size: 10))
                            Text(copiedLinkNotice ? "Ссылка скопирована!" : "max.ru/\(maxClient.me.username)")
                                .font(.caption2.monospaced())
                        }
                        .foregroundStyle(copiedLinkNotice ? .green : palette.primary)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(palette.primary.opacity(0.10), in: Capsule())
                    }
                    .buttonStyle(.plain)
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
            HStack(spacing: 6) {
                Button {
                    firstName = maxClient.me.firstName
                    lastName = maxClient.me.lastName
                    username = maxClient.me.username
                    bio = maxClient.me.bio
                    profileSaveError = nil
                    showProfileEdit = true
                } label: {
                    Label(isCompactRail ? "Профиль" : strings.edit, systemImage: "pencil")
                        .font(.caption.bold())
                        .lineLimit(1)
                        .minimumScaleFactor(0.72)
                        .padding(.horizontal, 6)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(
                            isNew
                                ? FluxDesignHelper.tonalSurface(primary: palette.primary, dark: colorScheme == .dark, level: 1)
                                : palette.primary.opacity(0.12),
                            in: RoundedRectangle(cornerRadius: isNew ? 16 : 13, style: .continuous)
                        )
                        .foregroundStyle(isNew ? .primary : palette.primary)
                }
                .buttonStyle(.plain)

                Button {
                    showProfilePhotos = true
                } label: {
                    Label("Фото", systemImage: "photo.on.rectangle.angled")
                        .font(.caption.bold())
                        .lineLimit(1)
                        .minimumScaleFactor(0.72)
                        .padding(.horizontal, 6)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(
                            isNew
                                ? FluxDesignHelper.tonalSurface(primary: palette.primary, dark: colorScheme == .dark, level: 1)
                                : palette.primary.opacity(0.12),
                            in: RoundedRectangle(cornerRadius: isNew ? 16 : 13, style: .continuous)
                        )
                        .foregroundStyle(isNew ? .primary : palette.primary)
                }
                .buttonStyle(.plain)

                Button {
                    let saved = maxClient.openSavedMessagesChat()
                    onOpenChat(saved)
                } label: {
                    Label("Избранное", systemImage: "bookmark.fill")
                        .font(.caption.bold())
                        .lineLimit(1)
                        .minimumScaleFactor(0.72)
                        .padding(.horizontal, 6)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(
                            isNew
                                ? FluxDesignHelper.tonalSurface(primary: palette.primary, dark: colorScheme == .dark, level: 1)
                                : palette.primary.opacity(0.12),
                            in: RoundedRectangle(cornerRadius: isNew ? 16 : 13, style: .continuous)
                        )
                        .foregroundStyle(isNew ? .primary : palette.primary)
                }
                .buttonStyle(.plain)
            }
            .padding(.top, 4)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, isNew ? 8 : 16)
        .padding(.horizontal, isNew ? 0 : (isCompactRail ? 12 : 16))

        if isNew {
            heroContent
        } else {
            heroContent.fluxCard(cornerRadius: 24)
        }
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
                Section {
                    HStack(spacing: 4) {
                        Text("max.ru/")
                            .foregroundStyle(palette.primary)
                            .font(.subheadline.monospaced())
                        TextField("username", text: $username)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled(true)
                    }
                    let cleanHandle = username.trimmingCharacters(in: .whitespacesAndNewlines)
                        .replacingOccurrences(of: "https://max.ru/", with: "")
                        .replacingOccurrences(of: "@", with: "")
                    if !cleanHandle.isEmpty {
                        let publicLink = "https://max.ru/\(cleanHandle)"
                        HStack {
                            Button {
                                UIPasteboard.general.string = publicLink
                            } label: {
                                Label("Копировать ссылку", systemImage: "doc.on.doc")
                                    .font(.caption.bold())
                            }
                            Spacer()
                            ShareLink(item: publicLink) {
                                Label("Поделиться", systemImage: "square.and.arrow.up")
                                    .font(.caption.bold())
                            }
                        }
                    }
                } header: {
                    Text("Публичная ссылка профиля")
                } footer: {
                    Text("Другие пользователи смогут найти ваш аккаунт MAX по короткой ссылке max.ru/username.")
                }
                Section("О себе") {
                    TextField("Расскажите о себе", text: $bio)
                }
                Section("Фотографии профиля") {
                    Button {
                        showProfileEdit = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            showProfilePhotos = true
                        }
                    } label: {
                        Label("Просмотр и удаление фото профиля", systemImage: "photo.on.rectangle.angled")
                    }
                }
                if let profileSaveError {
                    Section {
                        Text(profileSaveError)
                            .font(.caption)
                            .foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle(strings.profile)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button(strings.cancel) { showProfileEdit = false }
                        .disabled(isSavingProfile)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(strings.save) {
                        isSavingProfile = true
                        profileSaveError = nil
                        Task {
                            let err = await maxClient.updateProfileFull(
                                firstName: firstName,
                                lastName: lastName,
                                bio: bio,
                                username: username
                            )
                            await MainActor.run {
                                isSavingProfile = false
                                if let err {
                                    profileSaveError = err
                                } else {
                                    showProfileEdit = false
                                }
                            }
                        }
                    }
                    .bold()
                    .disabled(isSavingProfile || firstName.trimmingCharacters(in: .whitespaces).isEmpty)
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
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_nav_bar_style") private var navBarStyle: String = "bottom_bar"
    @AppStorage("flux_bottom_bar_variant") private var bottomBarVariant: String = "pill"
    @AppStorage("flux_custom_colors_enabled") private var customColorsEnabled: Bool = false
    @AppStorage("flux_custom_primary_hex") private var customPrimaryHex: String = "#3B82F6"
    @AppStorage("flux_custom_outgoing_hex") private var customOutgoingHex: String = "#2563EB"
    @AppStorage("flux_custom_incoming_hex") private var customIncomingHex: String = "#FFFFFF"
    @AppStorage("flux_custom_wall_top_hex") private var customWallTopHex: String = "#F4F8FF"
    @AppStorage("flux_custom_wall_bottom_hex") private var customWallBottomHex: String = "#E4EEFF"
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false
    @AppStorage("flux_liquid_glass_enabled") private var liquidGlassEnabled: Bool = true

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
                Toggle(isOn: $ultraOptimization) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(langCode == "ru" ? "Ультра-оптимизация (слабые устройства)" : "Ultra Optimization (Low-End Devices)")
                            .font(.subheadline.bold())
                        Text(
                            langCode == "ru"
                                ? "Отключает градиенты, тени, анимации и авто-воспроизведение стикеров для максимальной скорости"
                                : "Disables gradients, shadows, animations and sticker auto-play for maximum speed"
                        )
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)
            } header: {
                Text(langCode == "ru" ? "Производительность" : "Performance")
            }

            Section {
                let isNewPreview = FluxDesignHelper.isNewDesign(chatDesignStyle)
                let previewRadius: CGFloat = bubbleRadius
                VStack(spacing: 8) {
                    HStack {
                        Text("Привет! Обновлённый flux просто космос")
                            .font(.caption)
                            .foregroundStyle(.primary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(
                                RoundedRectangle(cornerRadius: previewRadius, style: .continuous)
                                    .fill(palette.incomingBubble)
                            )
                        Spacer()
                    }
                    HStack {
                        Spacer()
                        Text("flux • \(isNewPreview ? "Новый" : "Старый") ✨")
                            .font(.subheadline)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background {
                                if isNewPreview {
                                    RoundedRectangle(cornerRadius: previewRadius, style: .continuous)
                                        .fill(palette.primary)
                                } else {
                                    RoundedRectangle(cornerRadius: previewRadius, style: .continuous)
                                        .fill(
                                            LinearGradient(
                                                colors: [palette.outgoingBubble, palette.secondary],
                                                startPoint: .topLeading,
                                                endPoint: .bottomTrailing
                                            )
                                        )
                                }
                            }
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

            Section("Дизайн и навигация") {
                Toggle(isOn: $liquidGlassEnabled) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(langCode == "ru" ? "Стеклянный режим (iOS 27 Liquid Glass)" : "Liquid Glass Mode (iOS 27)")
                            .font(.subheadline.bold())
                        Text(
                            langCode == "ru"
                                ? "Жидкое стекло на плавающей панели вкладок с интерактивной линзой, шапке и поле ввода. Выключите для минималистичного дизайна."
                                : "Applies Liquid Glass selectively to floating tab bar lens, header and composer. Turn off for the minimalist design."
                        )
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)

                Picker(
                    "Дизайн приложения",
                    selection: Binding(
                        get: { FluxDesignHelper.normalizedStyle(chatDesignStyle) },
                        set: { chatDesignStyle = $0 }
                    )
                ) {
                    Text("Новый").tag("new")
                    Text("Старый").tag("old")
                }
                .pickerStyle(.segmented)
                .onAppear {
                    chatDesignStyle = FluxDesignHelper.normalizedStyle(chatDesignStyle)
                }

                Picker("Панель навигации", selection: $navBarStyle) {
                    Text("С полоской").tag("rail")
                    Text("Без полоски").tag("bottom_bar")
                }
                .pickerStyle(.segmented)

                if navBarStyle != "rail" {
                    Picker("Стиль нижней панели", selection: $bottomBarVariant) {
                        Text("Капсула (Android)").tag("pill")
                        Text("Обычная (iOS)").tag("classic")
                    }
                    .pickerStyle(.segmented)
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
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var bgKeepAlive = FluxIosBackgroundKeepAlive.shared
    @AppStorage("flux_notif_master") private var masterEnabled: Bool = true
    @AppStorage("flux_notif_private_enabled") private var privateEnabled: Bool = true
    @AppStorage("flux_notif_private_preview") private var privatePreview: Bool = true
    @AppStorage("flux_notif_private_sound") private var privateSound: Bool = true
    @AppStorage("flux_notif_group_enabled") private var groupEnabled: Bool = true
    @AppStorage("flux_notif_group_preview") private var groupPreview: Bool = true
    @AppStorage("flux_notif_group_sound") private var groupSound: Bool = true
    @AppStorage("flux_notif_channel_enabled") private var channelEnabled: Bool = true
    @AppStorage("flux_notif_channel_preview") private var channelPreview: Bool = true
    @AppStorage("flux_notif_channel_sound") private var channelSound: Bool = false
    @AppStorage("flux_notif_calls_enabled") private var callsEnabled: Bool = true
    @AppStorage("flux_notif_mentions_replies") private var mentionsReplies: Bool = true
    @AppStorage("flux_notif_reactions") private var reactionsEnabled: Bool = true
    let palette: FluxPalette

    private var mutedChats: [FluxChatItem] {
        maxClient.chats.filter { $0.isMuted }
    }

    var body: some View {
        Form {
            Section("Общие") {
                Toggle("Все уведомления", isOn: $masterEnabled)
                    .tint(palette.primary)
            }

            if masterEnabled {
                Section("Личные чаты") {
                    Toggle("Уведомления", isOn: $privateEnabled).tint(palette.primary)
                    Toggle("Показывать текст сообщения", isOn: $privatePreview).tint(palette.primary).disabled(!privateEnabled)
                    Toggle("Звук", isOn: $privateSound).tint(palette.primary).disabled(!privateEnabled)
                }

                Section("Группы") {
                    Toggle("Уведомления", isOn: $groupEnabled).tint(palette.primary)
                    Toggle("Показывать текст сообщения", isOn: $groupPreview).tint(palette.primary).disabled(!groupEnabled)
                    Toggle("Звук", isOn: $groupSound).tint(palette.primary).disabled(!groupEnabled)
                }

                Section("Каналы") {
                    Toggle("Уведомления", isOn: $channelEnabled).tint(palette.primary)
                    Toggle("Показывать текст поста", isOn: $channelPreview).tint(palette.primary).disabled(!channelEnabled)
                    Toggle("Звук", isOn: $channelSound).tint(palette.primary).disabled(!channelEnabled)
                }

                Section("Звонки и события") {
                    Toggle("Входящие звонки", isOn: $callsEnabled).tint(palette.primary)
                    Toggle("Упоминания (@) и ответы", isOn: $mentionsReplies).tint(palette.primary)
                    Toggle("Реакции на сообщения", isOn: $reactionsEnabled).tint(palette.primary)
                }
            }

            Section("Чаты без звука (\(mutedChats.count))") {
                if mutedChats.isEmpty {
                    Text("Нет чатов с отключёнными уведомлениями")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(mutedChats) { mChat in
                        HStack {
                            Text(mChat.title)
                                .lineLimit(1)
                            Spacer()
                            Button("Включить") {
                                maxClient.toggleMute(chatId: mChat.id, muted: false)
                            }
                            .font(.caption.bold())
                            .foregroundStyle(palette.primary)
                        }
                    }
                }
            }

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

            Section {
                Button("Сбросить настройки уведомлений", role: .destructive) {
                    masterEnabled = true
                    privateEnabled = true
                    privatePreview = true
                    privateSound = true
                    groupEnabled = true
                    groupPreview = true
                    groupSound = true
                    channelEnabled = true
                    channelPreview = true
                    channelSound = false
                    callsEnabled = true
                    mentionsReplies = true
                    reactionsEnabled = true
                }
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
    @State private var isSyncing = false

    private func updatePrivacy(_ mutate: (inout FluxServerPrivacyItem) -> Void) {
        var next = maxClient.serverPrivacy
        mutate(&next)
        maxClient.updateServerPrivacy(next)
    }

    var body: some View {
        Form {
            Section {
                Picker("Статус «был(а) в сети»", selection: Binding(
                    get: { maxClient.serverPrivacy.lastSeenMode },
                    set: { val in updatePrivacy { $0.lastSeenMode = val } }
                )) {
                    Text("Все").tag(0)
                    Text("Контакты").tag(1)
                    Text("Никто").tag(2)
                }

                Picker("Кто видит номер телефона", selection: Binding(
                    get: { maxClient.serverPrivacy.phoneMode },
                    set: { val in updatePrivacy { $0.phoneMode = val } }
                )) {
                    Text("Все").tag(0)
                    Text("Контакты").tag(1)
                    Text("Никто").tag(2)
                }

                Picker("Кто может звонить", selection: Binding(
                    get: { maxClient.serverPrivacy.callsMode },
                    set: { val in updatePrivacy { $0.callsMode = val } }
                )) {
                    Text("Все").tag(0)
                    Text("Контакты").tag(1)
                    Text("Никто").tag(2)
                }

                Picker("Приглашения в группы/каналы", selection: Binding(
                    get: { maxClient.serverPrivacy.groupsMode },
                    set: { val in updatePrivacy { $0.groupsMode = val } }
                )) {
                    Text("Все").tag(0)
                    Text("Контакты").tag(1)
                    Text("Никто").tag(2)
                }

                Toggle(isOn: Binding(
                    get: { maxClient.serverPrivacy.findByPhone },
                    set: { val in updatePrivacy { $0.findByPhone = val } }
                )) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Поиск по номеру телефона")
                            .font(.subheadline.weight(.medium))
                        Text("Разрешить находить ваш профиль MAX по номеру")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)
            } header: {
                Text("Серверные настройки MAX")
            } footer: {
                Text(maxClient.serverPrivacy.syncedFromServer ? "Синхронизировано с сервером MAX" : "Изменения сохраняются на сервере MAX")
            }

            Section("Блокировки") {
                NavigationLink {
                    FluxBlockedUsersView(palette: palette)
                } label: {
                    HStack {
                        Label("Чёрный список", systemImage: "hand.raised.fill")
                            .font(.subheadline.weight(.semibold))
                        Spacer()
                        Text("\(maxClient.blockedUsers.count)")
                            .font(.caption.bold())
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(palette.primary.opacity(0.14), in: Capsule())
                            .foregroundStyle(palette.primary)
                    }
                }
            }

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
                    get: { maxClient.keepEditHistory },
                    set: { maxClient.setKeepEditHistory($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Режим изменений (история)")
                            .font(.subheadline.weight(.semibold))
                        Text("Сохраняет все прошлые версии отредактированных сообщений — просмотр в меню сообщения")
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
                    get: { maxClient.storyArchiveEnabled },
                    set: { maxClient.setStoryArchiveEnabled($0) }
                )) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Архив историй (Публикации)")
                            .font(.subheadline.weight(.semibold))
                        Text("Локально скачивает истории за 5 минут до исчезновения и показывает во вкладке «Публикации» в профиле (очищается в «Данные и кеш»)")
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
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button {
                    Task {
                        isSyncing = true
                        await maxClient.fetchServerPrivacy()
                        await maxClient.refreshBlockedUsers()
                        isSyncing = false
                    }
                } label: {
                    if isSyncing {
                        ProgressView().controlSize(.small)
                    } else {
                        Image(systemName: "arrow.clockwise")
                    }
                }
            }
        }
        .onAppear {
            Task {
                await maxClient.fetchServerPrivacy()
                await maxClient.refreshBlockedUsers()
            }
        }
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

extension String {
    func ifEmpty(_ fallback: String) -> String {
        isEmpty ? fallback : self
    }
}

// MARK: - Flux v1.2 Banned Screen, Setup Wizard & Changelog

private struct FluxIosBannedScreen: View {
    let palette: FluxPalette
    let onOpenSupport: () -> Void
    let onCheckStatus: () -> Void

    @State private var checking = false

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color(red: 0.11, green: 0.05, blue: 0.07), Color(red: 0.04, green: 0.05, blue: 0.08)],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 16) {
                Spacer()
                ZStack {
                    Circle()
                        .fill(Color.red.opacity(0.18))
                        .frame(width: 84, height: 84)
                    Image(systemName: "hand.raised.slash.fill")
                        .font(.system(size: 38))
                        .foregroundStyle(.red)
                }
                Text("flux")
                    .font(.system(size: 32, weight: .black, design: .rounded))
                    .foregroundStyle(.white)
                VStack(spacing: 4) {
                    Text("Вы заблокированы")
                        .font(.title2.bold())
                        .foregroundStyle(.red)
                    Text("администратором")
                        .font(.headline.bold())
                        .foregroundStyle(.red.opacity(0.9))
                }
                Text("Напишите администратору, чтобы получить разблокировку")
                    .font(.subheadline)
                    .foregroundStyle(Color.white.opacity(0.75))
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 28)

                Spacer().frame(height: 12)

                Button(action: onOpenSupport) {
                    Label("Написать администратору", systemImage: "message.fill")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .foregroundStyle(.white)
                }
                .padding(.horizontal, 24)

                Button {
                    checking = true
                    onCheckStatus()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) { checking = false }
                } label: {
                    if checking {
                        ProgressView().tint(.white)
                    } else {
                        Text("Проверить статус")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(Color.white.opacity(0.88))
                    }
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
                .background(Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .padding(.horizontal, 24)

                Spacer()
            }
        }
    }
}

private struct FluxIosPostLoginSetupWizard: View {
    let palette: FluxPalette
    @Binding var selectedDesign: String
    @Binding var selectedNavStyle: String
    let onRequestNotifications: () -> Void
    let onComplete: () -> Void

    @State private var step: Int = 0

    var body: some View {
        VStack(spacing: 20) {
            HStack(spacing: 6) {
                ForEach(0..<3, id: \.self) { idx in
                    Capsule()
                        .fill(idx <= step ? palette.primary : Color.secondary.opacity(0.25))
                        .frame(height: 5)
                }
            }
            .padding(.horizontal, 24)
            .padding(.top, 20)

            Spacer(minLength: 10)

            if step == 0 {
                VStack(spacing: 14) {
                    Image(systemName: "bell.badge.fill")
                        .font(.system(size: 56))
                        .foregroundStyle(palette.primary)
                    Text("Включите уведомления")
                        .font(.title2.bold())
                    Text("Чтобы не пропускать новые сообщения, звонки и важные события MAX в реальном времени.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)
                    Button("Разрешить уведомления") {
                        onRequestNotifications()
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)
                }
            } else if step == 1 {
                let isNewSel = FluxDesignHelper.isNewDesign(selectedDesign)
                VStack(spacing: 14) {
                    Text("Выберите дизайн")
                        .font(.title2.bold())
                    VStack(spacing: 8) {
                        HStack {
                            Text("Привет! Обновлённый flux!")
                                .font(.caption)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(palette.incomingBubble, in: RoundedRectangle(cornerRadius: isNewSel ? 20 : 16))
                            Spacer()
                        }
                        HStack {
                            Spacer()
                            Text("Очень плавно и красиво ✨")
                                .font(.caption)
                                .foregroundStyle(.white)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(
                                    palette.primary,
                                    in: RoundedRectangle(cornerRadius: isNewSel ? 20 : 16)
                                )
                        }
                    }
                    .padding(14)
                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 18))
                    .padding(.horizontal, 20)

                    HStack(spacing: 10) {
                        ForEach([("new", "Новый"), ("old", "Старый")], id: \.0) { id, title in
                            let sel = FluxDesignHelper.normalizedStyle(selectedDesign) == id
                            Button {
                                selectedDesign = id
                            } label: {
                                Text(title)
                                    .font(.caption.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(
                                        sel ? palette.primary : Color(.secondarySystemBackground),
                                        in: RoundedRectangle(cornerRadius: 12)
                                    )
                                    .foregroundStyle(sel ? .white : .primary)
                            }
                        }
                    }
                    .padding(.horizontal, 20)
                }
            } else {
                VStack(spacing: 14) {
                    Text("Панель навигации")
                        .font(.title2.bold())
                    Text("Выберите удобный способ переключения между чатами и настройками.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)
                    VStack(spacing: 10) {
                        ForEach([("rail", "С полоской"), ("bottom_bar", "Без полоски (снизу)")], id: \.0) { id, title in
                            Button {
                                selectedNavStyle = id
                            } label: {
                                HStack {
                                    Text(title).font(.headline)
                                    Spacer()
                                    if selectedNavStyle == id {
                                        Image(systemName: "checkmark.circle.fill")
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                                .padding(14)
                                .background(
                                    selectedNavStyle == id ? palette.primary.opacity(0.14) : Color(.secondarySystemBackground),
                                    in: RoundedRectangle(cornerRadius: 16)
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 20)
                }
            }

            Spacer()

            Button {
                if step < 2 { step += 1 } else { onComplete() }
            } label: {
                Text(step < 2 ? "Далее" : "Начать общение")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 15)
                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .foregroundStyle(.white)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 28)
        }
        .background(Color(.systemBackground).ignoresSafeArea())
    }
}

private struct FluxIosAboutChangelogView: View {
    let palette: FluxPalette

    var body: some View {
        List {
            Section {
                VStack(alignment: .leading, spacing: 6) {
                    Text("flux v1.5")
                        .font(.title2.bold())
                        .foregroundStyle(palette.primary)
                    Text("История обновлений клиента MAX (v1.0 → v1.5)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 4)
            }
            Section("v1.5 — iOS 27 Liquid Glass, оптимизация и MAX") {
                Label("Режим iOS 27 Liquid Glass с интерактивной линзой на панели вкладок и переключением на минималистичный дизайн", systemImage: "sparkles")
                Label("Максимальная оптимизация: все 4 вкладки остаются в памяти для мгновенного переключения", systemImage: "bolt.fill")
                Label("Исправлена отправка видеокружков в официальном клиенте MAX и синхронизация закреплённых чатов", systemImage: "video.circle.fill")
                Label("Фиолетовая тема по умолчанию, корректный QR-код профиля, единое «Оформление» и подтверждение выхода", systemImage: "qrcode")
            }
            Section("v1.4 — Форматирование, медиа и MAX PMS 610") {
                Label("Исправлено отображение форматирования текста (жирный, курсив, подчёркнутый, зачёркнутый, спойлер)", systemImage: "textformat")
                Label("Корректные подписи голосовых и аудиосообщений при ответе и закреплении", systemImage: "waveform")
                Label("Обновлён реестр MAX PMS до схемы из 610 ключей (автоповтор загрузки, лимиты поиска, TTL историй, звонки)", systemImage: "slider.horizontal.3")
            }
            Section("v1.3 — Оптимизация и исправления") {
                Label("Режим с полоской 1-в-1 как на Android и 2 варианта нижней панели", systemImage: "rectangle.split.2x1")
                Label("Поиск аккаунтов по ID (в поиске и контактах)", systemImage: "person.text.rectangle")
                Label("Центр «Разрешения» для быстрого запроса камеры, микрофона и др.", systemImage: "checkmark.shield")
                Label("Убрана зеркальность фронтальной камеры в кружках и видеозвонках", systemImage: "video")
                Label("Исправлена отправка фото, сохранение удалённых сообщений и форматирование текста", systemImage: "sparkles")
                Label("Новый дизайн и глубокая оптимизация интерфейса", systemImage: "paintbrush")
            }
            Section("v1.2 — Большое обновление") {
                Label("Переход в профиль автора из заголовка пересланного сообщения", systemImage: "person.crop.circle")
                Label("Выделение сообщений + пересылка с автором или без автора", systemImage: "checkmark.circle")
                Label("Отмена голоса в опросах в меню сообщения", systemImage: "arrow.uturn.backward")
                Label("Поиск по всем чатам, пользователям MAX и по сообщениям", systemImage: "magnifyingglass")
                Label("Исправлен баг призрачного чата при открытии профиля", systemImage: "ladybug")
                Label("Система блокировок и мгновенного удаления сообщений Flux", systemImage: "shield.fill")
            }
            Section("v1.1") {
                Label("Ответ на свайп, двойной тап реакции и переход по цитатам", systemImage: "sparkles")
                Label("Расшифровка голосовых и кружков с возможностью скрыть текст", systemImage: "waveform")
                Label("Просмотр «Кто прочитал» и видеозвонки", systemImage: "eye")
            }
            Section("v1.0") {
                Label("Первый релиз Flux: чаты, папки, истории и кастомные значки", systemImage: "star.fill")
            }
        }
        .navigationTitle("О приложении")
        .navigationBarTitleDisplayMode(.inline)
    }
}
