import SwiftUI
import Combine
import FluxShared

struct FluxCallOverlayView: View {
    @EnvironmentObject private var telegram: FluxTelegramClient
    let call: FluxActiveCall
    let strings: FluxStrings
    let palette: FluxPalette

    @State private var isMinimized = false
    @State private var isMuted = false
    @State private var isSpeaker = false
    @State private var showEmojiAlert = false
    @State private var elapsedSeconds = 0
    @State private var pulse = false
    @State private var rating = 5
    @State private var ratingComment = ""

    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        Group {
            if call.phase == .ended && call.needRating {
                ratingOverlay
            } else if isMinimized {
                minimizedBar
            } else {
                fullScreenCall
            }
        }
        .onReceive(timer) { _ in
            if call.phase == .active, let start = call.connectedAt {
                elapsedSeconds = max(0, Int(Date().timeIntervalSince(start)))
            }
        }
    }

    private var statusText: String {
        switch call.phase {
        case .outgoingRinging: return strings.outgoingCall
        case .incomingRinging: return strings.incomingCall
        case .exchangingKeys: return strings.exchangingKeys
        case .active: return SharedFormatting.shared.formatDuration(seconds: Int32(elapsedSeconds))
        case .hangingUp, .ended: return strings.callEnded
        }
    }

    private var minimizedBar: some View {
        VStack {
            HStack(spacing: 12) {
                Circle()
                    .fill(Color.green)
                    .frame(width: 9, height: 9)
                VStack(alignment: .leading, spacing: 1) {
                    Text(call.peerName)
                        .font(.subheadline.bold())
                        .foregroundStyle(.white)
                        .lineLimit(1)
                    Text("\(strings.returnToCall) • \(statusText)")
                        .font(.caption2)
                        .foregroundStyle(.white.opacity(0.8))
                }
                Spacer()
                Button {
                    Task {
                        await telegram.discardCall(callId: call.id, duration: elapsedSeconds, isVideo: call.isVideo)
                    }
                } label: {
                    Image(systemName: "phone.down.fill")
                        .font(.subheadline.bold())
                        .foregroundStyle(.white)
                        .frame(width: 34, height: 34)
                        .background(Color.red, in: Circle())
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(
                Capsule()
                    .fill(.ultraThinMaterial)
                    .overlay(Capsule().fill(Color.black.opacity(0.45)))
            )
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .onTapGesture {
                withAnimation(.spring()) { isMinimized = false }
            }
            Spacer()
        }
    }

    private var fullScreenCall: some View {
        ZStack {
            LinearGradient(
                colors: [
                    Color(red: 0.08, green: 0.11, blue: 0.17),
                    palette.primary.opacity(0.45),
                    Color(red: 0.07, green: 0.09, blue: 0.13)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .ignoresSafeArea()

            RadialGradient(
                colors: [palette.secondary.opacity(0.32), .clear],
                center: .center,
                startRadius: 20,
                endRadius: 340
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {
                HStack {
                    Button {
                        withAnimation(.spring()) { isMinimized = true }
                    } label: {
                        Image(systemName: "chevron.down")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .frame(width: 44, height: 44)
                            .background(Color.white.opacity(0.14), in: Circle())
                    }
                    Spacer()
                    if !call.emojis.isEmpty {
                        Button {
                            showEmojiAlert = true
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "lock.fill")
                                    .font(.caption2)
                                Text(call.emojis.joined(separator: " "))
                                    .font(.callout)
                            }
                            .foregroundStyle(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(Color.white.opacity(0.15), in: Capsule())
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 14)

                Spacer()

                ZStack {
                    if call.phase != .active {
                        Circle()
                            .stroke(palette.primary.opacity(0.35), lineWidth: 2)
                            .frame(width: 170, height: 170)
                            .scaleEffect(pulse ? 1.25 : 0.94)
                            .opacity(pulse ? 0.15 : 0.65)
                        Circle()
                            .fill(palette.primary.opacity(0.18))
                            .frame(width: 146, height: 146)
                            .scaleEffect(pulse ? 1.12 : 0.98)
                    }

                    Circle()
                        .fill(
                            LinearGradient(
                                colors: [palette.primary, palette.secondary],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .frame(width: 118, height: 118)
                        .overlay(
                            Text(String(call.peerName.prefix(1)).uppercased())
                                .font(.system(size: 46, weight: .bold, design: .rounded))
                                .foregroundStyle(.white)
                        )
                        .shadow(color: palette.primary.opacity(0.4), radius: 20, x: 0, y: 10)
                }
                .onAppear {
                    withAnimation(.easeInOut(duration: 1.35).repeatForever(autoreverses: true)) {
                        pulse = true
                    }
                }

                Spacer().frame(height: 26)

                Text(call.peerName)
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 24)

                Spacer().frame(height: 8)

                Text(statusText)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.white.opacity(0.78))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 5)
                    .background(Color.white.opacity(0.10), in: Capsule())

                Spacer()

                HStack(spacing: 24) {
                    if call.phase == .incomingRinging {
                        callControlButton(
                            icon: "phone.down.fill",
                            label: strings.declineCall,
                            bg: .red
                        ) {
                            Task { await telegram.discardCall(callId: call.id, duration: 0, isVideo: call.isVideo) }
                        }
                        callControlButton(
                            icon: "phone.fill",
                            label: strings.acceptCall,
                            bg: Color(red: 0.18, green: 0.72, blue: 0.36)
                        ) {
                            Task { await telegram.acceptCall(callId: call.id) }
                        }
                    } else {
                        callControlButton(
                            icon: isMuted ? "mic.slash.fill" : "mic.fill",
                            label: strings.muteMic,
                            bg: isMuted ? .white : Color.white.opacity(0.18),
                            fg: isMuted ? .black : .white
                        ) {
                            isMuted.toggle()
                        }
                        callControlButton(
                            icon: "speaker.wave.2.fill",
                            label: strings.speakerOn,
                            bg: isSpeaker ? .white : Color.white.opacity(0.18),
                            fg: isSpeaker ? .black : .white
                        ) {
                            isSpeaker.toggle()
                        }
                        callControlButton(
                            icon: "phone.down.fill",
                            label: strings.endCall,
                            bg: .red
                        ) {
                            Task {
                                await telegram.discardCall(callId: call.id, duration: elapsedSeconds, isVideo: call.isVideo)
                            }
                        }
                    }
                }
                .padding(.horizontal, 24)
                .padding(.vertical, 16)
                .background(Color.white.opacity(0.10), in: RoundedRectangle(cornerRadius: 32, style: .continuous))
                .padding(.horizontal, 20)
                .padding(.bottom, 30)
            }
        }
        .alert("Сквозное шифрование", isPresented: $showEmojiAlert) {
            Button(strings.close, role: .cancel) {}
        } message: {
            Text("Если эти эмодзи совпадают на экране собеседника (\(call.emojis.joined(separator: " "))), звонок защищён на 100%.")
        }
    }

    private var ratingOverlay: some View {
        ZStack {
            Color.black.opacity(0.55).ignoresSafeArea()
            VStack(spacing: 16) {
                Text(strings.rateCallTitle)
                    .font(.headline)
                HStack(spacing: 10) {
                    ForEach(1...5, id: \.self) { star in
                        Button {
                            rating = star
                        } label: {
                            Image(systemName: star <= rating ? "star.fill" : "star")
                                .font(.title2)
                                .foregroundStyle(.yellow)
                        }
                    }
                }
                TextField("Комментарий (необязательно)", text: $ratingComment)
                    .textFieldStyle(.roundedBorder)
                HStack(spacing: 12) {
                    Button(strings.close) {
                        telegram.dismissEndedCall()
                    }
                    .buttonStyle(.bordered)
                    Button(strings.save) {
                        Task { await telegram.sendCallRating(callId: call.id, rating: rating, comment: ratingComment) }
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(palette.primary)
                }
            }
            .padding(24)
            .background(Color(.systemBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .padding(.horizontal, 32)
        }
    }

    private func callControlButton(
        icon: String,
        label: String,
        bg: Color,
        fg: Color = .white,
        action: @escaping () -> Void
    ) -> some View {
        VStack(spacing: 6) {
            Button(action: action) {
                Image(systemName: icon)
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(fg)
                    .frame(width: 60, height: 60)
                    .background(bg, in: Circle())
            }
            Text(label)
                .font(.caption2)
                .foregroundStyle(.white.opacity(0.85))
                .lineLimit(1)
        }
    }
}
