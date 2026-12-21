import SwiftUI
import UIKit
import PhotosUI
import LocalAuthentication

// MARK: - App Lock Manager (Passcode + Face ID / Touch ID + Auto-Lock)

@MainActor
final class FluxAppLockManager: ObservableObject {
    static let shared = FluxAppLockManager()

    private let keyEnabled = "flux_ios_passcode_enabled"
    private let keyPin = "flux_ios_passcode_pin"
    private let keyBio = "flux_ios_biometric_enabled"
    private let keyTimeout = "flux_ios_autolock_minutes" // -1 = Сразу, 0 = Выкл, 1/5/15 мин

    @Published var isPasscodeEnabled: Bool
    @Published var isBiometricEnabled: Bool
    @Published var autoLockMinutes: Int
    @Published var isLocked: Bool = false

    private var backgroundedAt: Date? = nil

    private init() {
        let ud = UserDefaults.standard
        let enabled = ud.bool(forKey: keyEnabled)
        let pin = ud.string(forKey: keyPin) ?? ""
        self.isPasscodeEnabled = enabled && pin.count == 4
        self.isBiometricEnabled = ud.bool(forKey: keyBio)
        self.autoLockMinutes = ud.object(forKey: keyTimeout) as? Int ?? -1
        if self.isPasscodeEnabled {
            self.isLocked = true
        }
    }

    var biometricKindTitle: String {
        let ctx = LAContext()
        var err: NSError?
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err) else {
            return "Биометрия"
        }
        switch ctx.biometryType {
        case .faceID: return "Face ID"
        case .touchID: return "Touch ID"
        default: return "Биометрия"
        }
    }

    var biometricIconName: String {
        let ctx = LAContext()
        var err: NSError?
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err) else {
            return "faceid"
        }
        switch ctx.biometryType {
        case .touchID: return "touchid"
        default: return "faceid"
        }
    }

    var isBiometricAvailable: Bool {
        let ctx = LAContext()
        var err: NSError?
        return ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err)
    }

    func setPasscode(enabled: Bool, pin: String) {
        let ud = UserDefaults.standard
        if enabled && pin.count == 4 {
            ud.set(true, forKey: keyEnabled)
            ud.set(pin, forKey: keyPin)
            isPasscodeEnabled = true
        } else {
            ud.set(false, forKey: keyEnabled)
            ud.removeObject(forKey: keyPin)
            ud.set(false, forKey: keyBio)
            isPasscodeEnabled = false
            isBiometricEnabled = false
            isLocked = false
        }
    }

    func setBiometricEnabled(_ enabled: Bool) {
        UserDefaults.standard.set(enabled, forKey: keyBio)
        isBiometricEnabled = enabled
    }

    func setAutoLockMinutes(_ minutes: Int) {
        UserDefaults.standard.set(minutes, forKey: keyTimeout)
        autoLockMinutes = minutes
    }

    func verifyPin(_ pin: String) -> Bool {
        let saved = UserDefaults.standard.string(forKey: keyPin) ?? ""
        if !saved.isEmpty && pin == saved {
            isLocked = false
            return true
        }
        return false
    }

    func authenticateWithBiometrics(onResult: @escaping (Bool, String?) -> Void) {
        let ctx = LAContext()
        ctx.localizedFallbackTitle = "Ввести код-пароль"
        var err: NSError?
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err) else {
            onResult(false, err?.localizedDescription)
            return
        }
        ctx.evaluatePolicy(
            .deviceOwnerAuthenticationWithBiometrics,
            localizedReason: "Разблокировать приложение flux"
        ) { success, authError in
            DispatchQueue.main.async {
                if success {
                    self.isLocked = false
                    onResult(true, nil)
                } else {
                    onResult(false, authError?.localizedDescription)
                }
            }
        }
    }

    func onAppEnteredBackground() {
        backgroundedAt = Date()
    }

    func onAppBecameActive() {
        guard isPasscodeEnabled, let bg = backgroundedAt else {
            backgroundedAt = nil
            return
        }
        backgroundedAt = nil
        if autoLockMinutes == -1 {
            isLocked = true
        } else if autoLockMinutes > 0 {
            let elapsed = Date().timeIntervalSince(bg)
            if elapsed >= Double(autoLockMinutes * 60) {
                isLocked = true
            }
        }
    }
}

// MARK: - Full-Screen Passcode & Face ID Lock Overlay

struct FluxPasscodeLockOverlay: View {
    @ObservedObject private var lockManager = FluxAppLockManager.shared
    let palette: FluxPalette

    @State private var enteredPin = ""
    @State private var wrongAttempt = false
    @State private var bioError: String? = nil

    private let rows: [[String]] = [
        ["1", "2", "3"],
        ["4", "5", "6"],
        ["7", "8", "9"]
    ]

    var body: some View {
        ZStack {
            Color(.systemBackground).ignoresSafeArea()

            VStack(spacing: 22) {
                Spacer()

                ZStack {
                    Circle()
                        .fill(palette.primary.opacity(0.14))
                        .frame(width: 72, height: 72)
                    Image(systemName: "lock.fill")
                        .font(.system(size: 30, weight: .semibold))
                        .foregroundStyle(palette.primary)
                }

                VStack(spacing: 6) {
                    Text("Введите код-пароль")
                        .font(.title2.bold())
                    Text(wrongAttempt ? "Неверный код-пароль" : (bioError ?? "Доступ к приложению flux защищён"))
                        .font(.subheadline)
                        .foregroundStyle(wrongAttempt ? .red : .secondary)
                        .multilineTextAlignment(.center)
                }

                HStack(spacing: 18) {
                    ForEach(0..<4, id: \.self) { idx in
                        Circle()
                            .fill(
                                wrongAttempt
                                    ? Color.red
                                    : (idx < enteredPin.count ? palette.primary : Color.secondary.opacity(0.28))
                            )
                            .frame(width: 15, height: 15)
                            .animation(.easeOut(duration: 0.16), value: enteredPin.count)
                    }
                }
                .padding(.vertical, 10)

                VStack(spacing: 14) {
                    ForEach(rows, id: \.self) { row in
                        HStack(spacing: 24) {
                            ForEach(row, id: \.self) { digit in
                                keypadDigitButton(digit)
                            }
                        }
                    }

                    HStack(spacing: 24) {
                        if lockManager.isBiometricEnabled && lockManager.isBiometricAvailable {
                            Button {
                                triggerBiometrics()
                            } label: {
                                ZStack {
                                    Circle()
                                        .fill(palette.primary.opacity(0.14))
                                        .frame(width: 74, height: 74)
                                    Image(systemName: lockManager.biometricIconName)
                                        .font(.system(size: 28))
                                        .foregroundStyle(palette.primary)
                                }
                            }
                            .buttonStyle(.plain)
                        } else {
                            Color.clear.frame(width: 74, height: 74)
                        }

                        keypadDigitButton("0")

                        Button {
                            if !enteredPin.isEmpty {
                                enteredPin.removeLast()
                                wrongAttempt = false
                            }
                        } label: {
                            ZStack {
                                Circle()
                                    .fill(Color.clear)
                                    .frame(width: 74, height: 74)
                                Image(systemName: "delete.left")
                                    .font(.system(size: 24))
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }

                Spacer()
            }
            .padding(.horizontal, 28)
        }
        .onAppear {
            if lockManager.isBiometricEnabled && lockManager.isBiometricAvailable {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    triggerBiometrics()
                }
            }
        }
    }

    private func keypadDigitButton(_ digit: String) -> some View {
        Button {
            appendDigit(digit)
        } label: {
            ZStack {
                Circle()
                    .fill(Color(.secondarySystemBackground))
                    .frame(width: 74, height: 74)
                Text(digit)
                    .font(.system(size: 28, weight: .semibold, design: .rounded))
                    .foregroundStyle(.primary)
            }
        }
        .buttonStyle(.plain)
    }

    private func appendDigit(_ d: String) {
        guard enteredPin.count < 4 else { return }
        wrongAttempt = false
        bioError = nil
        enteredPin.append(d)
        if enteredPin.count == 4 {
            if !lockManager.verifyPin(enteredPin) {
                wrongAttempt = true
                let gen = UINotificationFeedbackGenerator()
                gen.notificationOccurred(.error)
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) {
                    enteredPin = ""
                }
            }
        }
    }

    private func triggerBiometrics() {
        bioError = nil
        lockManager.authenticateWithBiometrics { ok, err in
            if !ok, let err, !err.isEmpty {
                bioError = err
            }
        }
    }
}

// MARK: - Security Settings Screen (Passcode + Face ID + 2FA + Blacklist)

struct FluxSecuritySettingsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var lockManager = FluxAppLockManager.shared
    let palette: FluxPalette

    @State private var showPinSetupSheet = false
    @State private var newPin = ""
    @State private var confirmPin = ""
    @State private var pinError: String? = nil

    var body: some View {
        Form {
            Section("Облачный пароль MAX (2FA)") {
                NavigationLink {
                    FluxTwoFactorSettingsView(palette: palette)
                } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "key.icloud.fill")
                            .font(.title3)
                            .foregroundStyle(palette.primary)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Двухфакторная защита (2FA)")
                                .font(.subheadline.weight(.semibold))
                            Text(
                                maxClient.twoFactorStatus.isEnabled
                                    ? (maxClient.twoFactorStatus.hint.isEmpty ? "Включена" : "Включена • Подсказка: \(maxClient.twoFactorStatus.hint)")
                                    : "Установка, смена, подсказка и сброс"
                            )
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        }
                    }
                }
            }

            Section("Защита входа в приложение") {
                Toggle(isOn: Binding(
                    get: { lockManager.isPasscodeEnabled },
                    set: { enable in
                        if enable {
                            newPin = ""
                            confirmPin = ""
                            pinError = nil
                            showPinSetupSheet = true
                        } else {
                            lockManager.setPasscode(enabled: false, pin: "")
                        }
                    }
                )) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Код-пароль на вход")
                            .font(.subheadline.weight(.semibold))
                        Text("Запрашивать 4-значный PIN при открытии flux")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .tint(palette.primary)

                if lockManager.isPasscodeEnabled {
                    Button("Сменить 4-значный код-пароль") {
                        newPin = ""
                        confirmPin = ""
                        pinError = nil
                        showPinSetupSheet = true
                    }
                    .foregroundStyle(palette.primary)

                    if lockManager.isBiometricAvailable {
                        Toggle(isOn: Binding(
                            get: { lockManager.isBiometricEnabled },
                            set: { lockManager.setBiometricEnabled($0) }
                        )) {
                            Label("Разблокировка по \(lockManager.biometricKindTitle)", systemImage: lockManager.biometricIconName)
                                .font(.subheadline.weight(.medium))
                        }
                        .tint(palette.primary)
                    }

                    Picker("Автоблокировка", selection: Binding(
                        get: { lockManager.autoLockMinutes },
                        set: { lockManager.setAutoLockMinutes($0) }
                    )) {
                        Text("Сразу").tag(-1)
                        Text("Через 1 мин").tag(1)
                        Text("Через 5 мин").tag(5)
                        Text("Через 15 мин").tag(15)
                        Text("Выключена").tag(0)
                    }
                }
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
        }
        .navigationTitle("Безопасность и 2FA")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            Task {
                await maxClient.fetchTwoFactorStatus()
                await maxClient.refreshBlockedUsers()
            }
        }
        .sheet(isPresented: $showPinSetupSheet) {
            NavigationStack {
                Form {
                    Section("Задайте 4-значный PIN") {
                        SecureField("Новый код (4 цифры)", text: $newPin)
                            .keyboardType(.numberPad)
                            .onChange(of: newPin) { val in
                                newPin = String(val.filter(\.isNumber).prefix(4))
                            }
                        SecureField("Повторите код", text: $confirmPin)
                            .keyboardType(.numberPad)
                            .onChange(of: confirmPin) { val in
                                confirmPin = String(val.filter(\.isNumber).prefix(4))
                            }
                    }
                    if let pinError {
                        Section {
                            Text(pinError)
                                .font(.caption)
                                .foregroundStyle(.red)
                        }
                    }
                }
                .navigationTitle("Код-пароль")
                .toolbar {
                    ToolbarItem(placement: .navigationBarLeading) {
                        Button("Отмена") { showPinSetupSheet = false }
                    }
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("Сохранить") {
                            guard newPin.count == 4 else {
                                pinError = "Введите ровно 4 цифры"
                                return
                            }
                            guard newPin == confirmPin else {
                                pinError = "Коды не совпадают"
                                return
                            }
                            lockManager.setPasscode(enabled: true, pin: newPin)
                            showPinSetupSheet = false
                        }
                        .bold()
                    }
                }
            }
        }
    }
}

// MARK: - Two-Factor Cloud Password (2FA) Management View

struct FluxTwoFactorSettingsView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette

    private enum ActiveModal: String, Identifiable {
        case enable, change, hint, disable, reset
        var id: String { rawValue }
    }

    @State private var activeModal: ActiveModal? = nil
    @State private var currentPass = ""
    @State private var newPass = ""
    @State private var confirmPass = ""
    @State private var hintText = ""
    @State private var emailText = ""
    @State private var isBusy = false
    @State private var statusBanner: String? = nil
    @State private var errorMsg: String? = nil

    var body: some View {
        Form {
            Section {
                VStack(spacing: 10) {
                    Image(systemName: maxClient.twoFactorStatus.isEnabled ? "checkmark.shield.fill" : "shield.lefthalf.filled")
                        .font(.system(size: 42))
                        .foregroundStyle(maxClient.twoFactorStatus.isEnabled ? .green : palette.primary)
                    Text(maxClient.twoFactorStatus.isEnabled ? "Двухфакторная защита включена" : "Облачный пароль не установлен")
                        .font(.headline)
                    Text("Облачный пароль MAX запрашивается при входе с нового устройства дополнительно к SMS-коду.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                    if maxClient.twoFactorStatus.isEnabled && !maxClient.twoFactorStatus.hint.isEmpty {
                        Text("Подсказка: \(maxClient.twoFactorStatus.hint)")
                            .font(.caption.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(palette.primary.opacity(0.14), in: Capsule())
                            .foregroundStyle(palette.primary)
                    }
                    if maxClient.twoFactorStatus.isEnabled && !maxClient.twoFactorStatus.email.isEmpty {
                        Text("Почта: \(maxClient.twoFactorStatus.email)")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
            }

            if let statusBanner {
                Section {
                    Text(statusBanner)
                        .font(.caption)
                        .foregroundStyle(.green)
                }
            }

            Section("Управление 2FA") {
                if !maxClient.twoFactorStatus.isEnabled {
                    NavigationLink {
                        FluxCloudPasswordSetupView(palette: palette) {
                            statusBanner = "Облачный пароль установлен"
                            Task { await maxClient.fetchTwoFactorStatus() }
                        }
                        .environmentObject(maxClient)
                    } label: {
                        Label("Установить облачный пароль", systemImage: "key.fill")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.primary)
                    }
                } else {
                    Button {
                        openModal(.change)
                    } label: {
                        Label("Сменить облачный пароль", systemImage: "key.fill")
                    }

                    Button {
                        openModal(.hint)
                    } label: {
                        Label("Изменить подсказку", systemImage: "text.bubble")
                    }

                    Button(role: .destructive) {
                        openModal(.disable)
                    } label: {
                        Label("Отключить облачный пароль", systemImage: "trash")
                    }

                    Button(role: .destructive) {
                        openModal(.reset)
                    } label: {
                        Label("Забыли пароль? Сбросить 2FA", systemImage: "arrow.counterclockwise")
                    }
                }
            }
        }
        .navigationTitle("Облачный пароль 2FA")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button {
                    Task { await maxClient.fetchTwoFactorStatus() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                }
            }
        }
        .onAppear {
            Task { await maxClient.fetchTwoFactorStatus() }
        }
        .sheet(item: $activeModal) { modal in
            NavigationStack {
                Form {
                    if modal == .reset {
                        Section {
                            Text("Запрос на сброс 2FA будет отправлен на сервер MAX. В целях безопасности сервер может применить задержку.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    } else {
                        if modal == .change || modal == .hint || modal == .disable {
                            Section("Текущий пароль") {
                                SecureField("Введите текущий пароль", text: $currentPass)
                            }
                        }
                        if modal == .enable || modal == .change {
                            Section("Новый пароль (мин. \(maxClient.twoFactorStatus.minPasswordLength) симв.)") {
                                SecureField("Новый облачный пароль", text: $newPass)
                                SecureField("Повторите пароль", text: $confirmPass)
                            }
                        }
                        if modal == .enable || modal == .change || modal == .hint {
                            Section("Подсказка") {
                                TextField("Подсказка (необязательно)", text: $hintText)
                            }
                        }
                        if modal == .enable {
                            Section("Восстановление") {
                                TextField("Email для восстановления (необяз.)", text: $emailText)
                                    .keyboardType(.emailAddress)
                                    .textInputAutocapitalization(.never)
                            }
                        }
                    }

                    if let errorMsg {
                        Section {
                            Text(errorMsg)
                                .font(.caption)
                                .foregroundStyle(.red)
                        }
                    }
                }
                .navigationTitle(modalTitle(modal))
                .toolbar {
                    ToolbarItem(placement: .navigationBarLeading) {
                        Button("Отмена") { activeModal = nil }
                            .disabled(isBusy)
                    }
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button(modal == .reset ? "Сбросить" : (modal == .disable ? "Отключить" : "Сохранить")) {
                            submit(modal)
                        }
                        .bold()
                        .disabled(isBusy)
                    }
                }
            }
        }
    }

    private func modalTitle(_ m: ActiveModal) -> String {
        switch m {
        case .enable: return "Новый пароль 2FA"
        case .change: return "Смена пароля 2FA"
        case .hint: return "Подсказка 2FA"
        case .disable: return "Отключение 2FA"
        case .reset: return "Сброс 2FA"
        }
    }

    private func openModal(_ m: ActiveModal) {
        currentPass = ""
        newPass = ""
        confirmPass = ""
        hintText = maxClient.twoFactorStatus.hint
        emailText = maxClient.twoFactorStatus.email
        errorMsg = nil
        activeModal = m
    }

    private func submit(_ m: ActiveModal) {
        if (m == .enable || m == .change) && newPass != confirmPass {
            errorMsg = "Пароли не совпадают"
            return
        }
        isBusy = true
        errorMsg = nil
        Task {
            let err: String?
            switch m {
            case .enable:
                err = await maxClient.setTwoFactorPassword(password: newPass, hint: hintText, email: emailText)
            case .change:
                err = await maxClient.changeTwoFactorPassword(currentPassword: currentPass, newPassword: newPass, hint: hintText)
            case .hint:
                err = await maxClient.updateTwoFactorHint(currentPassword: currentPass, newHint: hintText)
            case .disable:
                err = await maxClient.removeTwoFactorPassword(currentPassword: currentPass, forceReset: false)
            case .reset:
                err = await maxClient.removeTwoFactorPassword(currentPassword: "", forceReset: true)
            }
            await MainActor.run {
                isBusy = false
                if let err {
                    errorMsg = err
                } else {
                    statusBanner = "Настройки 2FA обновлены"
                    activeModal = nil
                }
            }
        }
    }
}

private struct FluxCloudPasswordSetupView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onFinished: () -> Void

    private enum WizardStep: Int, CaseIterable {
        case password = 0
        case confirmPassword = 1
        case hint = 2
        case email = 3
        case emailCode = 4
    }

    @State private var step: WizardStep = .password
    @State private var password = ""
    @State private var confirmPassword = ""
    @State private var hint = ""
    @State private var email = ""
    @State private var emailCode = ""
    @State private var pendingTrackId = ""
    @State private var expectedCodeLength = 6
    @State private var showPassword = false
    @State private var isBusy = false
    @State private var errorMsg: String? = nil
    @State private var resendCooldown = 0

    private var minLen: Int {
        max(6, maxClient.twoFactorStatus.minPasswordLength)
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                VStack(spacing: 8) {
                    HStack(spacing: 6) {
                        ForEach(WizardStep.allCases, id: \.rawValue) { s in
                            Capsule()
                                .fill(s.rawValue <= step.rawValue ? palette.primary : Color.secondary.opacity(0.22))
                                .frame(height: 4)
                        }
                    }
                    Text("Шаг \(step.rawValue + 1) из \(WizardStep.allCases.count)")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(.secondary)
                }

                ZStack {
                    Circle()
                        .fill(palette.primary.opacity(0.14))
                        .frame(width: 74, height: 74)
                    Image(systemName: stepIcon)
                        .font(.system(size: 32, weight: .semibold))
                        .foregroundStyle(palette.primary)
                }
                .padding(.top, 4)

                VStack(spacing: 8) {
                    Text(stepTitle)
                        .font(.title3.bold())
                        .multilineTextAlignment(.center)
                    Text(stepSubtitle)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(.horizontal, 8)

                stepInputField

                if let errorMsg, !errorMsg.isEmpty {
                    Text(errorMsg)
                        .font(.caption)
                        .foregroundStyle(.red)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: .infinity)
                }

                stepActionButtons
            }
            .padding(20)
        }
        .navigationTitle("Облачный пароль")
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(step != .password)
        .toolbar {
            if step != .password {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        goBackStep()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                            Text("Назад")
                        }
                    }
                    .disabled(isBusy)
                }
            }
        }
        .onAppear {
            if email.isEmpty {
                email = maxClient.twoFactorStatus.email
            }
        }
        .task(id: resendCooldown) {
            guard resendCooldown > 0 else { return }
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            if resendCooldown > 0 {
                resendCooldown -= 1
            }
        }
    }

    private var stepIcon: String {
        switch step {
        case .password: return "lock.fill"
        case .confirmPassword: return "key.fill"
        case .hint: return "text.bubble.fill"
        case .email: return "envelope.badge.fill"
        case .emailCode: return "checkmark.shield.fill"
        }
    }

    private var stepTitle: String {
        switch step {
        case .password: return "Придумайте облачный пароль"
        case .confirmPassword: return "Повторите пароль"
        case .hint: return "Подсказка для пароля"
        case .email: return "Почта для восстановления"
        case .emailCode: return "Введите код с почты"
        }
    }

    private var stepSubtitle: String {
        switch step {
        case .password:
            return "Пароль будет запрашиваться при входе в MAX с нового устройства. Минимум \(minLen) символов."
        case .confirmPassword:
            return "Введите придуманный облачный пароль ещё раз, чтобы исключить опечатку."
        case .hint:
            return "Подсказка поможет вспомнить пароль, если вы его забудете. Не указывайте сам пароль."
        case .email:
            return "Мы отправим код подтверждения на указанный адрес. Почта понадобится для сброса пароля при утере."
        case .emailCode:
            return "Мы отправили \(expectedCodeLength)-значный код подтверждения на \(email.isEmpty ? "вашу почту" : email)."
        }
    }

    @ViewBuilder
    private var stepInputField: some View {
        switch step {
        case .password:
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    if showPassword {
                        TextField("Облачный пароль", text: $password)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                    } else {
                        SecureField("Облачный пароль", text: $password)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                    }
                    Button {
                        showPassword.toggle()
                    } label: {
                        Image(systemName: showPassword ? "eye.slash" : "eye")
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                }
                .padding(14)
                .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .onChange(of: password) { _ in errorMsg = nil }

                Text("Символов: \(password.count) / мин. \(minLen)")
                    .font(.caption)
                    .foregroundStyle(password.count >= minLen ? palette.primary : .secondary)
            }

        case .confirmPassword:
            HStack {
                if showPassword {
                    TextField("Повторите пароль", text: $confirmPassword)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                } else {
                    SecureField("Повторите пароль", text: $confirmPassword)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                }
                Button {
                    showPassword.toggle()
                } label: {
                    Image(systemName: showPassword ? "eye.slash" : "eye")
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
            }
            .padding(14)
            .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .onChange(of: confirmPassword) { _ in errorMsg = nil }

        case .hint:
            TextField("Подсказка (необязательно)", text: $hint)
                .padding(14)
                .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .onChange(of: hint) { _ in errorMsg = nil }

        case .email:
            TextField("name@example.com", text: $email)
                .keyboardType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .padding(14)
                .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .onChange(of: email) { _ in errorMsg = nil }

        case .emailCode:
            TextField(String(repeating: "0", count: expectedCodeLength), text: $emailCode)
                .keyboardType(.numberPad)
                .multilineTextAlignment(.center)
                .font(.title2.bold().monospacedDigit())
                .padding(14)
                .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .onChange(of: emailCode) { newValue in
                    let digits = newValue.filter(\.isNumber)
                    if digits != newValue || digits.count > expectedCodeLength {
                        emailCode = String(digits.prefix(expectedCodeLength))
                    }
                    errorMsg = nil
                }
        }
    }

    @ViewBuilder
    private var stepActionButtons: some View {
        VStack(spacing: 10) {
            switch step {
            case .password:
                Button {
                    if password.count < minLen {
                        errorMsg = "Пароль должен содержать минимум \(minLen) символов"
                        return
                    }
                    confirmPassword = ""
                    errorMsg = nil
                    withAnimation { step = .confirmPassword }
                } label: {
                    Text("Продолжить")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .foregroundStyle(.white)
                }

            case .confirmPassword:
                Button {
                    if confirmPassword != password {
                        errorMsg = "Пароли не совпадают"
                        return
                    }
                    errorMsg = nil
                    withAnimation { step = .hint }
                } label: {
                    Text("Продолжить")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .foregroundStyle(.white)
                }

            case .hint:
                Button {
                    let trimmed = hint.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !trimmed.isEmpty && trimmed == password {
                        errorMsg = "Подсказка не должна совпадать с паролем"
                        return
                    }
                    errorMsg = nil
                    withAnimation { step = .email }
                } label: {
                    Text("Продолжить")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .foregroundStyle(.white)
                }
                Button("Пропустить") {
                    hint = ""
                    errorMsg = nil
                    withAnimation { step = .email }
                }
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.secondary)
                .padding(.top, 4)

            case .email:
                Button {
                    let trimmed = email.trimmingCharacters(in: .whitespacesAndNewlines)
                    if trimmed.isEmpty {
                        errorMsg = "Укажите почту или нажмите «Установить без почты»"
                        return
                    }
                    submitEmailStep(trimmed)
                } label: {
                    Group {
                        if isBusy {
                            ProgressView().tint(.white)
                        } else {
                            Text("Отправить код на почту").font(.headline)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .foregroundStyle(.white)
                }
                .disabled(isBusy)

                Button("Установить без почты") {
                    submitEmailStep("")
                }
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.secondary)
                .disabled(isBusy)
                .padding(.top, 4)

            case .emailCode:
                Button {
                    verifyCodeStep()
                } label: {
                    Group {
                        if isBusy {
                            ProgressView().tint(.white)
                        } else {
                            Text("Подтвердить и включить 2FA").font(.headline)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(
                        emailCode.count >= 4 ? palette.primary : palette.primary.opacity(0.45),
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous)
                    )
                    .foregroundStyle(.white)
                }
                .disabled(isBusy || emailCode.count < 4)

                Button(resendCooldown > 0 ? "Отправить код повторно (\(resendCooldown)с)" : "Отправить код повторно") {
                    submitEmailStep(email)
                }
                .font(.subheadline.weight(.medium))
                .foregroundStyle(resendCooldown > 0 ? .secondary : palette.primary)
                .disabled(isBusy || resendCooldown > 0)
                .padding(.top, 4)
            }
        }
    }

    private func goBackStep() {
        guard !isBusy else { return }
        errorMsg = nil
        withAnimation {
            switch step {
            case .password: dismiss()
            case .confirmPassword: step = .password
            case .hint: step = .confirmPassword
            case .email: step = .hint
            case .emailCode: step = .email
            }
        }
    }

    private func submitEmailStep(_ targetEmail: String) {
        guard !isBusy else { return }
        let cleanEmail = targetEmail.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanEmail.isEmpty && (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            errorMsg = "Введите корректный адрес электронной почты"
            return
        }
        isBusy = true
        errorMsg = nil
        Task {
            let res = await maxClient.startTwoFactorSetup(
                password: password,
                hint: hint.trimmingCharacters(in: .whitespacesAndNewlines),
                email: cleanEmail
            )
            await MainActor.run {
                isBusy = false
                if !res.ok {
                    errorMsg = res.errorMessage ?? "Не удалось установить облачный пароль"
                } else if res.requiresEmailCode {
                    pendingTrackId = res.trackId
                    expectedCodeLength = min(max(res.codeLength, 4), 8)
                    email = res.email.isEmpty ? cleanEmail : res.email
                    emailCode = ""
                    resendCooldown = 60
                    withAnimation { step = .emailCode }
                } else {
                    onFinished()
                    dismiss()
                }
            }
        }
    }

    private func verifyCodeStep() {
        guard !isBusy else { return }
        isBusy = true
        errorMsg = nil
        Task {
            let err = await maxClient.verifyTwoFactorEmailCode(
                trackId: pendingTrackId,
                code: emailCode.trimmingCharacters(in: .whitespacesAndNewlines),
                password: password,
                hint: hint.trimmingCharacters(in: .whitespacesAndNewlines),
                email: email.trimmingCharacters(in: .whitespacesAndNewlines)
            )
            await MainActor.run {
                isBusy = false
                if let err {
                    errorMsg = err
                } else {
                    onFinished()
                    dismiss()
                }
            }
        }
    }
}

// MARK: - Dedicated Blacklist View

struct FluxBlockedUsersView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette

    @State private var searchText = ""
    @State private var showAddContactSheet = false
    @State private var isRefreshing = false

    private var filteredBlocked: [FluxUserItem] {
        let q = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return maxClient.blockedUsers }
        return maxClient.blockedUsers.filter {
            $0.fullName.lowercased().contains(q)
                || $0.username.lowercased().contains(q)
                || $0.phone.contains(q)
                || "\($0.id)".contains(q)
        }
    }

    var body: some View {
        List {
            Section {
                Text("Заблокированные пользователи не смогут писать вам сообщения и звонить в MAX.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            if filteredBlocked.isEmpty {
                Section {
                    VStack(spacing: 10) {
                        Image(systemName: "checkmark.shield")
                            .font(.system(size: 38))
                            .foregroundStyle(palette.primary.opacity(0.65))
                        Text(maxClient.blockedUsers.isEmpty ? "Чёрный список пуст" : "Никого не найдено")
                            .font(.subheadline.weight(.semibold))
                        Text("Нажмите «+» сверху, чтобы заблокировать контакт")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 24)
                }
            } else {
                Section("Заблокированные (\(filteredBlocked.count))") {
                    ForEach(filteredBlocked) { user in
                        HStack(spacing: 12) {
                            FluxAvatarView(
                                urlString: user.avatarUrl,
                                initials: String(user.fullName.prefix(1)),
                                size: 42,
                                palette: palette,
                                isOnline: false
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                Text(user.fullName)
                                    .font(.subheadline.weight(.semibold))
                                Text(user.username.isEmpty ? "ID: \(user.id)" : "@\(user.username)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button("Разблокировать") {
                                maxClient.blockUser(userId: user.id, block: false)
                            }
                            .font(.caption.bold())
                            .buttonStyle(.bordered)
                            .tint(palette.primary)
                        }
                        .padding(.vertical, 2)
                    }
                }
            }
        }
        .searchable(text: $searchText, prompt: "Поиск в чёрном списке")
        .navigationTitle("Чёрный список")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                Button {
                    showAddContactSheet = true
                } label: {
                    Image(systemName: "person.fill.xmark")
                }
                Button {
                    Task {
                        isRefreshing = true
                        await maxClient.refreshBlockedUsers()
                        isRefreshing = false
                    }
                } label: {
                    if isRefreshing {
                        ProgressView().controlSize(.small)
                    } else {
                        Image(systemName: "arrow.clockwise")
                    }
                }
            }
        }
        .onAppear {
            Task { await maxClient.refreshBlockedUsers() }
        }
        .sheet(isPresented: $showAddContactSheet) {
            NavigationStack {
                let blockedSet = Set(maxClient.blockedUsers.map(\.id))
                let candidates = maxClient.contacts.filter { $0.id > 0 && !blockedSet.contains($0.id) }
                List(candidates) { contact in
                    Button {
                        maxClient.blockUser(userId: contact.id, block: true)
                        showAddContactSheet = false
                    } label: {
                        HStack(spacing: 10) {
                            FluxAvatarView(
                                urlString: contact.avatarUrl,
                                initials: String(contact.fullName.prefix(1)),
                                size: 36,
                                palette: palette,
                                isOnline: contact.isOnline
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                Text(contact.fullName)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                if !contact.phone.isEmpty {
                                    Text(contact.phone)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            Image(systemName: "hand.raised.fill")
                                .foregroundStyle(.red)
                        }
                    }
                }
                .navigationTitle("Заблокировать контакт")
                .toolbar {
                    ToolbarItem(placement: .navigationBarLeading) {
                        Button("Закрыть") { showAddContactSheet = false }
                    }
                }
            }
        }
    }
}

// MARK: - Profile Photos Gallery & Deletion Sheet

struct FluxProfilePhotosSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let palette: FluxPalette
    @Environment(\.dismiss) private var dismiss

    @State private var pickerItem: PhotosPickerItem? = nil
    @State private var isUploading = false
    @State private var deletingUrl: String? = nil
    @State private var confirmDeleteItem: FluxProfilePhotoItem? = nil
    @State private var previewItem: FluxProfilePhotoItem? = nil
    @State private var errorText: String? = nil

    private let columns = [
        GridItem(.flexible(), spacing: 8),
        GridItem(.flexible(), spacing: 8),
        GridItem(.flexible(), spacing: 8)
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    if let errorText {
                        Text(errorText)
                            .font(.caption)
                            .foregroundStyle(.red)
                            .padding(.horizontal)
                    }

                    if maxClient.ownProfilePhotos.isEmpty {
                        VStack(spacing: 12) {
                            Image(systemName: "photo.on.rectangle.angled")
                                .font(.system(size: 46))
                                .foregroundStyle(.secondary.opacity(0.6))
                            Text("Нет загруженных фотографий профиля")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            PhotosPicker(selection: $pickerItem, matching: .images) {
                                Label("Загрузить фото", systemImage: "camera.fill")
                                    .font(.subheadline.bold())
                                    .padding(.horizontal, 18)
                                    .padding(.vertical, 10)
                                    .background(palette.primary, in: Capsule())
                                    .foregroundStyle(.white)
                            }
                        }
                        .padding(.top, 60)
                    } else {
                        LazyVGrid(columns: columns, spacing: 8) {
                            ForEach(maxClient.ownProfilePhotos) { photo in
                                ZStack(alignment: .topTrailing) {
                                    AsyncImage(url: URL(string: photo.url)) { phase in
                                        switch phase {
                                        case .success(let img):
                                            img.resizable().scaledToFill()
                                        default:
                                            Color(.secondarySystemBackground)
                                                .overlay(ProgressView().controlSize(.small))
                                        }
                                    }
                                    .frame(minWidth: 0, maxWidth: .infinity)
                                    .aspectRatio(1, contentMode: .fill)
                                    .clipped()
                                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                    .onTapGesture {
                                        previewItem = photo
                                    }

                                    if photo.isCurrent {
                                        Text("Текущее")
                                            .font(.system(size: 10, weight: .bold))
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(palette.primary, in: Capsule())
                                            .foregroundStyle(.white)
                                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
                                            .padding(5)
                                    }

                                    Button {
                                        confirmDeleteItem = photo
                                    } label: {
                                        ZStack {
                                            Circle()
                                                .fill(Color.black.opacity(0.65))
                                                .frame(width: 28, height: 28)
                                            if deletingUrl == photo.url {
                                                ProgressView().tint(.white).scaleEffect(0.65)
                                            } else {
                                                Image(systemName: "trash.fill")
                                                    .font(.system(size: 12))
                                                    .foregroundStyle(.white)
                                            }
                                        }
                                    }
                                    .buttonStyle(.plain)
                                    .padding(5)
                                    .disabled(deletingUrl != nil)
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                    }
                }
                .padding(.vertical, 14)
            }
            .navigationTitle("Фото профиля (\(maxClient.ownProfilePhotos.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Закрыть") { dismiss() }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    PhotosPicker(selection: $pickerItem, matching: .images) {
                        if isUploading {
                            ProgressView().controlSize(.small)
                        } else {
                            Image(systemName: "plus.circle.fill")
                                .foregroundStyle(palette.primary)
                        }
                    }
                }
            }
            .onAppear {
                Task { await maxClient.loadOwnProfilePhotos() }
            }
            .onChange(of: pickerItem) { item in
                guard let item else { return }
                isUploading = true
                Task {
                    if let raw = try? await item.loadTransferable(type: Data.self) {
                        let jpeg = UIImage(data: raw)?.jpegData(compressionQuality: 0.85) ?? raw
                        maxClient.uploadProfileAvatar(data: jpeg)
                    }
                    await MainActor.run {
                        isUploading = false
                        pickerItem = nil
                    }
                }
            }
            .alert(
                "Удалить фотографию?",
                isPresented: Binding(
                    get: { confirmDeleteItem != nil },
                    set: { if !$0 { confirmDeleteItem = nil } }
                ),
                presenting: confirmDeleteItem
            ) { photo in
                Button("Удалить", role: .destructive) {
                    Task {
                        deletingUrl = photo.url
                        errorText = await maxClient.deleteOwnProfilePhoto(photoId: photo.photoId, url: photo.url)
                        deletingUrl = nil
                    }
                }
                Button("Отмена", role: .cancel) {}
            } message: { photo in
                Text(
                    photo.isCurrent
                        ? "Это ваше текущее фото профиля. После удаления установится предыдущее фото."
                        : "Удалить это старое фото профиля из аккаунта MAX?"
                )
            }
            .fullScreenCover(item: $previewItem) { photo in
                ZStack(alignment: .top) {
                    Color.black.ignoresSafeArea()
                    AsyncImage(url: URL(string: photo.url)) { phase in
                        switch phase {
                        case .success(let img):
                            img.resizable().scaledToFit()
                        default:
                            ProgressView().tint(.white)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                    HStack {
                        Button {
                            previewItem = nil
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.title2)
                                .foregroundStyle(.white)
                        }
                        Spacer()
                        Button {
                            confirmDeleteItem = photo
                            previewItem = nil
                        } label: {
                            Label("Удалить", systemImage: "trash")
                                .font(.subheadline.bold())
                                .foregroundStyle(.red)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(Color.black.opacity(0.6), in: Capsule())
                        }
                    }
                    .padding()
                }
            }
        }
    }
}
