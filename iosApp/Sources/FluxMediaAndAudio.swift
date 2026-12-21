import SwiftUI
import UIKit
import AVFoundation
import CoreImage.CIFilterBuiltins
import AVFAudio
import Security
import FluxShared

// MARK: - MAX Media URLSession (Russian Trusted Root CA + Mobile User-Agent + Cache)

final class FluxMediaSessionDelegate: NSObject, URLSessionDelegate {
    private let russianRootCert: SecCertificate?

    override init() {
        let b64 = MaxEndpoints.shared.RUSSIAN_TRUSTED_ROOT_CA_BASE64
        if let derData = Data(base64Encoded: b64) {
            self.russianRootCert = SecCertificateCreateWithData(nil, derData as CFData)
        } else {
            self.russianRootCert = nil
        }
        super.init()
    }

    func urlSession(
        _ session: URLSession,
        didReceive challenge: URLAuthenticationChallenge,
        completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        guard challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
              let trust = challenge.protectionSpace.serverTrust else {
            completionHandler(.performDefaultHandling, nil)
            return
        }

        // First try default Apple system trust
        var err: CFError?
        if SecTrustEvaluateWithError(trust, &err) {
            completionHandler(.useCredential, URLCredential(trust: trust))
            return
        }

        // Fallback: trust Russian MinTsifry Root CA for MAX CDN hosts (oneme.ru / mycdn.me / okcdn.ru)
        let host = challenge.protectionSpace.host.lowercased()
        let isMaxCdn = host.hasSuffix("oneme.ru") ||
            host.hasSuffix("max.ru") ||
            host.hasSuffix("mycdn.me") ||
            host.hasSuffix("okcdn.ru") ||
            host.hasSuffix("ok.ru")

        if isMaxCdn, let cert = russianRootCert {
            SecTrustSetAnchorCertificates(trust, [cert] as CFArray)
            SecTrustSetAnchorCertificatesOnly(trust, false)
            var caErr: CFError?
            if SecTrustEvaluateWithError(trust, &caErr) {
                completionHandler(.useCredential, URLCredential(trust: trust))
                return
            }
        }
        completionHandler(.performDefaultHandling, nil)
    }
}

final class FluxMediaSession {
    static let shared = FluxMediaSession()

    let session: URLSession
    private let delegate = FluxMediaSessionDelegate()
    private let imageCache = NSCache<NSString, UIImage>()
    private let inFlightLock = NSLock()
    private var inFlightImages: [String: [(UIImage?) -> Void]] = [:]

    private init() {
        imageCache.countLimit = 400
        imageCache.totalCostLimit = 64 * 1024 * 1024

        let config = URLSessionConfiguration.default
        config.urlCache = URLCache(
            memoryCapacity: 64 * 1024 * 1024,
            diskCapacity: 200 * 1024 * 1024,
            diskPath: "flux_media_url_cache"
        )
        config.requestCachePolicy = .returnCacheDataElseLoad
        config.timeoutIntervalForRequest = 30
        config.timeoutIntervalForResource = 90
        config.httpAdditionalHeaders = [
            "User-Agent": MaxEndpoints.shared.DEFAULT_MOBILE_USER_AGENT
        ]
        self.session = URLSession(configuration: config, delegate: delegate, delegateQueue: nil)
    }

    func cachedImage(for urlString: String) -> UIImage? {
        imageCache.object(forKey: urlString as NSString)
    }

    func loadImage(urlString: String, completion: @escaping (UIImage?) -> Void) {
        let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            DispatchQueue.main.async { completion(nil) }
            return
        }
        if let hit = imageCache.object(forKey: trimmed as NSString) {
            DispatchQueue.main.async { completion(hit) }
            return
        }
        if !trimmed.hasPrefix("http") {
            let local = UIImage(contentsOfFile: trimmed)
            if let local {
                imageCache.setObject(local, forKey: trimmed as NSString)
            }
            DispatchQueue.main.async { completion(local) }
            return
        }
        guard let url = URL(string: trimmed) else {
            DispatchQueue.main.async { completion(nil) }
            return
        }

        inFlightLock.lock()
        if inFlightImages[trimmed] != nil {
            inFlightImages[trimmed]?.append(completion)
            inFlightLock.unlock()
            return
        }
        inFlightImages[trimmed] = [completion]
        inFlightLock.unlock()

        var req = URLRequest(url: url)
        req.setValue(MaxEndpoints.shared.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField: "User-Agent")
        session.dataTask(with: req) { [weak self] data, resp, _ in
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 200
            let img: UIImage? = (code >= 200 && code < 300) ? data.flatMap { UIImage(data: $0) } : nil
            if let img {
                self?.imageCache.setObject(img, forKey: trimmed as NSString)
            }
            self?.inFlightLock.lock()
            let callbacks = self?.inFlightImages.removeValue(forKey: trimmed) ?? []
            self?.inFlightLock.unlock()
            DispatchQueue.main.async {
                callbacks.forEach { $0(img) }
            }
        }.resume()
    }

    func downloadData(urlString: String) async -> Data? {
        let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: trimmed) else { return nil }
        var req = URLRequest(url: url)
        req.setValue(MaxEndpoints.shared.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField: "User-Agent")
        do {
            let (data, resp) = try await session.data(for: req)
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 200
            guard code >= 200 && code < 300, !data.isEmpty else { return nil }
            return data
        } catch {
            return nil
        }
    }

    func downloadToCacheFile(
        urlString: String,
        cacheKey: String,
        fileExtension: String,
        forceRefresh: Bool = false,
        onProgress: ((Int64, Int64) -> Void)? = nil
    ) async -> URL? {
        let fm = FileManager.default
        guard let caches = fm.urls(for: .cachesDirectory, in: .userDomainMask).first else { return nil }
        let dir = caches.appendingPathComponent("flux_media_files", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        let safeKey = cacheKey.replacingOccurrences(of: "[^A-Za-z0-9_-]", with: "_", options: .regularExpression)
        let target = dir.appendingPathComponent("\(safeKey).\(fileExtension)")
        if forceRefresh {
            try? fm.removeItem(at: target)
        }
        if !forceRefresh,
           fm.fileExists(atPath: target.path),
           let attrs = try? fm.attributesOfItem(atPath: target.path),
           let size = attrs[.size] as? NSNumber,
           size.int64Value > 128 {
            return target
        }
        let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: trimmed) else { return nil }
        var req = URLRequest(url: url)
        req.setValue(MaxEndpoints.shared.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField: "User-Agent")
        let partFile = dir.appendingPathComponent("\(safeKey).\(fileExtension).part")
        try? fm.removeItem(at: partFile)
        do {
            let (asyncBytes, resp) = try await session.bytes(for: req)
            let httpResp = resp as? HTTPURLResponse
            let code = httpResp?.statusCode ?? 200
            guard code >= 200 && code < 300 else { return nil }
            let mime = (httpResp?.value(forHTTPHeaderField: "Content-Type") ?? "").lowercased()
            if mime.contains("text/html") {
                return nil
            }
            let totalBytes = max(resp.expectedContentLength, 0)
            if let onProgress {
                await MainActor.run { onProgress(0, totalBytes) }
            }
            fm.createFile(atPath: partFile.path, contents: nil)
            let handle = try FileHandle(forWritingTo: partFile)
            defer { try? handle.close() }
            var chunk = Data()
            chunk.reserveCapacity(8 * 1024)
            var downloaded: Int64 = 0
            var lastEmit = Date.distantPast
            for try await byte in asyncBytes {
                try Task.checkCancellation()
                chunk.append(byte)
                if chunk.count >= 4 * 1024 {
                    try handle.write(contentsOf: chunk)
                    downloaded += Int64(chunk.count)
                    chunk.removeAll(keepingCapacity: true)
                    let now = Date()
                    if let onProgress, now.timeIntervalSince(lastEmit) >= 0.05 {
                        lastEmit = now
                        let dlSnap = downloaded
                        await MainActor.run { onProgress(dlSnap, totalBytes) }
                    }
                }
            }
            if !chunk.isEmpty {
                try handle.write(contentsOf: chunk)
                downloaded += Int64(chunk.count)
            }
            try handle.close()
            guard downloaded > 0 else {
                try? fm.removeItem(at: partFile)
                return nil
            }
            try? fm.removeItem(at: target)
            try fm.moveItem(at: partFile, to: target)
            if let onProgress {
                let finalTotal = totalBytes > 0 ? totalBytes : downloaded
                let dlSnap = downloaded
                await MainActor.run { onProgress(dlSnap, finalTotal) }
            }
            return target
        } catch {
            try? fm.removeItem(at: partFile)
            return nil
        }
    }

    func clearAllCache() -> Int64 {
        imageCache.removeAllObjects()
        session.configuration.urlCache?.removeAllCachedResponses()
        var freed: Int64 = 0
        let fm = FileManager.default
        if let caches = fm.urls(for: .cachesDirectory, in: .userDomainMask).first {
            for folder in ["flux_media_files", "flux_stories", "flux_voice_rec"] {
                let dir = caches.appendingPathComponent(folder, isDirectory: true)
                if let items = try? fm.contentsOfDirectory(at: dir, includingPropertiesForKeys: [.fileSizeKey]) {
                    for u in items {
                        let sz = (try? u.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
                        freed += Int64(sz)
                        try? fm.removeItem(at: u)
                    }
                }
            }
        }
        return freed
    }

    func estimatedCacheBytes() -> Int64 {
        var total = Int64(session.configuration.urlCache?.currentDiskUsage ?? 0)
        let fm = FileManager.default
        if let caches = fm.urls(for: .cachesDirectory, in: .userDomainMask).first {
            for folder in ["flux_media_files", "flux_stories", "flux_voice_rec"] {
                let dir = caches.appendingPathComponent(folder, isDirectory: true)
                if let items = try? fm.contentsOfDirectory(at: dir, includingPropertiesForKeys: [.fileSizeKey]) {
                    for u in items {
                        let sz = (try? u.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
                        total += Int64(sz)
                    }
                }
            }
        }
        return total
    }
}

// MARK: - Telegram-Style Media Download Progress Manager & Ring Overlay

struct FluxMediaDownloadProgress: Equatable {
    var isDownloading: Bool = false
    var downloadedBytes: Int64 = 0
    var totalBytes: Int64 = 0
    var localPath: String? = nil

    var fraction: Double? {
        guard totalBytes > 0 else { return nil }
        return min(1.0, max(0.03, Double(downloadedBytes) / Double(totalBytes)))
    }

    var statusText: String? {
        guard isDownloading else { return nil }
        if totalBytes > 0 {
            let pct = Int(min(100, max(0, round(Double(downloadedBytes) * 100.0 / Double(totalBytes)))))
            let dlStr = ByteCountFormatter.string(fromByteCount: downloadedBytes, countStyle: .file)
            let totStr = ByteCountFormatter.string(fromByteCount: totalBytes, countStyle: .file)
            return "\(pct)% • \(dlStr) / \(totStr)"
        } else if downloadedBytes > 0 {
            let dlStr = ByteCountFormatter.string(fromByteCount: downloadedBytes, countStyle: .file)
            return "Загрузка • \(dlStr)"
        }
        return "Загрузка…"
    }
}

@MainActor
final class FluxMediaDownloadManager: ObservableObject {
    static let shared = FluxMediaDownloadManager()

    @Published var states: [Int64: FluxMediaDownloadProgress] = [:]
    private var activeTasks: [Int64: Task<URL?, Never>] = [:]

    func state(for messageId: Int64) -> FluxMediaDownloadProgress? {
        states[messageId]
    }

    func cancel(messageId: Int64) {
        activeTasks[messageId]?.cancel()
        activeTasks.removeValue(forKey: messageId)
        states.removeValue(forKey: messageId)
    }

    func startOrReuse(
        messageId: Int64,
        totalHint: Int64 = 0,
        work: @escaping (@escaping (Int64, Int64) -> Void) async -> URL?
    ) async -> URL? {
        if let existing = activeTasks[messageId] {
            return await existing.value
        }
        states[messageId] = FluxMediaDownloadProgress(
            isDownloading: true,
            downloadedBytes: 0,
            totalBytes: totalHint,
            localPath: nil
        )
        let task = Task<URL?, Never> { [weak self] in
            let url = await work { downloaded, total in
                Task { @MainActor in
                    guard let self, self.states[messageId]?.isDownloading == true else { return }
                    let effTotal = total > 0 ? total : totalHint
                    self.states[messageId] = FluxMediaDownloadProgress(
                        isDownloading: true,
                        downloadedBytes: downloaded,
                        totalBytes: effTotal,
                        localPath: nil
                    )
                }
            }
            await MainActor.run {
                guard let self else { return }
                self.activeTasks.removeValue(forKey: messageId)
                if let url {
                    let finalBytes = self.states[messageId]?.downloadedBytes ?? totalHint
                    self.states[messageId] = FluxMediaDownloadProgress(
                        isDownloading: false,
                        downloadedBytes: finalBytes,
                        totalBytes: finalBytes,
                        localPath: url.path
                    )
                } else {
                    self.states.removeValue(forKey: messageId)
                }
            }
            return url
        }
        activeTasks[messageId] = task
        return await task.value
    }
}

struct FluxTelegramDownloadBadge: View {
    let progress: FluxMediaDownloadProgress?
    var isBusy: Bool = false
    var isReady: Bool = false
    var isPlaying: Bool = false
    var size: CGFloat = 52
    var backgroundColor: Color = Color.black.opacity(0.58)
    var foregroundColor: Color = .white
    var showStatusPill: Bool = true
    var onCancel: (() -> Void)? = nil

    @State private var spinAngle: Double = 0

    var body: some View {
        let isDownloading = progress?.isDownloading == true
        let activeProgress = progress?.fraction
        let statusLabel = progress?.statusText

        let circleContent = ZStack {
            Circle()
                .fill(backgroundColor)
                .frame(width: size, height: size)

            if isDownloading || isBusy {
                Circle()
                    .stroke(foregroundColor.opacity(0.24), lineWidth: 3)
                    .frame(width: size - 6, height: size - 6)

                if let frac = activeProgress {
                    Circle()
                        .trim(from: 0, to: CGFloat(frac))
                        .stroke(foregroundColor, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                        .frame(width: size - 6, height: size - 6)
                        .rotationEffect(.degrees(-90))
                        .animation(.linear(duration: 0.1), value: frac)
                } else {
                    Circle()
                        .trim(from: 0, to: 0.30)
                        .stroke(foregroundColor, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                        .frame(width: size - 6, height: size - 6)
                        .rotationEffect(.degrees(spinAngle))
                        .onAppear {
                            spinAngle = 0
                            withAnimation(.linear(duration: 0.9).repeatForever(autoreverses: false)) {
                                spinAngle = 360
                            }
                        }
                }

                if isDownloading {
                    Image(systemName: "xmark")
                        .font(.system(size: size * 0.34, weight: .bold))
                        .foregroundStyle(foregroundColor)
                }
            } else {
                Image(systemName: !isReady ? "arrow.down" : (isPlaying ? "pause.fill" : "play.fill"))
                    .font(.system(size: size * 0.42, weight: .bold))
                    .foregroundStyle(foregroundColor)
                    .offset(x: (isReady && !isPlaying) ? 1.5 : 0)
            }
        }

        VStack(spacing: 5) {
            // CRITICAL: Only attach .onTapGesture when actively downloading AND an explicit onCancel callback was provided.
            // Attaching .onTapGesture unconditionally swallows taps when FluxTelegramDownloadBadge is inside a SwiftUI Button!
            if isDownloading, let onCancel {
                circleContent
                    .contentShape(Circle())
                    .onTapGesture { onCancel() }
            } else {
                circleContent
            }

            if showStatusPill, let statusLabel {
                Text(statusLabel)
                    .font(.system(size: 10, weight: .semibold).monospacedDigit())
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 2.5)
                    .background(Color.black.opacity(0.68), in: Capsule())
                    .lineLimit(1)
            }
        }
    }
}

// MARK: - Reusable Avatar & Remote Image Views (Replaces Broken AsyncImage Everywhere!)

struct FluxAvatarView: View {
    let urlString: String?
    let initials: String
    let size: CGFloat
    let palette: FluxPalette
    var isOnline: Bool = false
    var isSavedMessages: Bool = false

    @State private var loadedImage: UIImage? = nil
    @State private var loadedKey: String = ""

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Group {
                if let img = loadedImage {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFill()
                } else if isSavedMessages {
                    Circle()
                        .fill(
                            LinearGradient(
                                colors: [
                                    Color(red: 0.30, green: 0.66, blue: 0.96),
                                    Color(red: 0.14, green: 0.51, blue: 0.80)
                                ],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .overlay(
                            Image(systemName: "bookmark.fill")
                                .font(.system(size: max(14, size * 0.44), weight: .semibold))
                                .foregroundStyle(.white)
                        )
                } else {
                    Circle()
                        .fill(
                            LinearGradient(
                                colors: [palette.primary, palette.secondary],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .overlay(
                            Text(initials.isEmpty ? "F" : String(initials.prefix(2)).uppercased())
                                .font(.system(size: max(12, size * 0.36), weight: .bold))
                                .foregroundStyle(.white)
                        )
                }
            }
            .frame(width: size, height: size)
            .clipShape(Circle())

            if isOnline && !isSavedMessages {
                let dotSize = max(10, size * 0.25)
                Circle()
                    .fill(Color.green)
                    .frame(width: dotSize, height: dotSize)
                    .overlay(Circle().stroke(Color(.systemBackground), lineWidth: 2))
            }
        }
        .onAppear { loadIfNeeded() }
        .onChange(of: urlString) { _ in loadIfNeeded() }
    }

    private func loadIfNeeded() {
        let target = urlString?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if target.isEmpty {
            loadedImage = nil
            loadedKey = ""
            return
        }
        if target == loadedKey && loadedImage != nil { return }
        loadedKey = target
        if let hit = FluxMediaSession.shared.cachedImage(for: target) {
            loadedImage = hit
            return
        }
        FluxMediaSession.shared.loadImage(urlString: target) { img in
            if loadedKey == target {
                loadedImage = img
            }
        }
    }
}

/// Real ISO/IEC 18004 scannable QR code rendered via CoreImage CIQRCodeGenerator.
struct FluxQrCodeImage: View {
    let content: String
    var size: CGFloat = 210

    private static let ciContext = CIContext()

    private var qrUiImage: UIImage? {
        let trimmed = content.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let data = trimmed.data(using: .utf8) else { return nil }
        let filter = CIFilter.qrCodeGenerator()
        filter.message = data
        filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let scale = max(8.0, (size * UIScreen.main.scale) / max(1.0, output.extent.width))
        let transformed = output.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        guard let cgImage = Self.ciContext.createCGImage(transformed, from: transformed.extent) else { return nil }
        return UIImage(cgImage: cgImage)
    }

    var body: some View {
        Group {
            if let img = qrUiImage {
                Image(uiImage: img)
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
            } else {
                Image(systemName: "qrcode")
                    .resizable()
                    .scaledToFit()
                    .foregroundStyle(.primary)
            }
        }
        .frame(width: size, height: size)
        .padding(14)
        .background(Color.white, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}

struct FluxRemoteImageView: View {
    let urlString: String?
    var localPath: String? = nil
    var contentMode: ContentMode = .fill
    var placeholderColor: Color = Color.secondary.opacity(0.15)

    @State private var image: UIImage? = nil
    @State private var isLoading: Bool = true
    @State private var failed: Bool = false
    @State private var loadedSource: String = ""

    private var effectiveSource: String {
        if let local = localPath, !local.isEmpty, FileManager.default.fileExists(atPath: local) {
            return local
        }
        return urlString?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
    }

    var body: some View {
        ZStack {
            if let image {
                if contentMode == .fill {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                } else {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFit()
                }
            } else if isLoading {
                placeholderColor
                    .overlay(
                        FluxTelegramDownloadBadge(
                            progress: nil,
                            isBusy: true,
                            isReady: false,
                            size: 42,
                            showStatusPill: false
                        )
                    )
            } else if failed {
                placeholderColor
                    .overlay(
                        Button {
                            loadedSource = ""
                            loadImage()
                        } label: {
                            VStack(spacing: 4) {
                                Image(systemName: "arrow.clockwise.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.secondary)
                                Text("Повторить")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .buttonStyle(.plain)
                    )
            } else {
                placeholderColor
            }
        }
        .onAppear { loadImage() }
        .onChange(of: effectiveSource) { _ in loadImage() }
    }

    private func loadImage() {
        let src = effectiveSource
        guard !src.isEmpty else {
            isLoading = false
            failed = false
            image = nil
            return
        }
        if src == loadedSource && image != nil { return }
        loadedSource = src
        failed = false
        if let hit = FluxMediaSession.shared.cachedImage(for: src) {
            image = hit
            isLoading = false
            return
        }
        isLoading = true
        FluxMediaSession.shared.loadImage(urlString: src) { img in
            guard loadedSource == src else { return }
            isLoading = false
            if let img {
                image = img
                failed = false
            } else {
                failed = true
            }
        }
    }
}

// MARK: - Voice Message Player (AVAudioPlayer + AVPlayer Fallback + Komet AUDIO_PLAY 301 Resolution)

@MainActor
final class FluxVoicePlayerManager: NSObject, ObservableObject, AVAudioPlayerDelegate {
    static let shared = FluxVoicePlayerManager()

    @Published var playingMessageId: Int64? = nil
    @Published var isPlaying: Bool = false
    @Published var isBuffering: Bool = false
    @Published var progress: Double = 0.0
    @Published var currentTimeSec: Double = 0.0
    @Published var durationSec: Double = 0.0
    @Published var playbackRate: Float = 1.0
    @Published var failedMessageIds: Set<Int64> = []

    private var audioPlayer: AVAudioPlayer? = nil
    private var avPlayer: AVPlayer? = nil
    private var avEndObserver: NSObjectProtocol? = nil
    private var timer: Timer? = nil

    func togglePlay(msg: FluxMessageItem, maxClient: FluxMaxClient) {
        if playingMessageId == msg.id {
            if let player = audioPlayer {
                if player.isPlaying {
                    player.pause()
                    isPlaying = false
                    stopTimer()
                } else {
                    player.enableRate = true
                    player.rate = playbackRate
                    player.play()
                    isPlaying = true
                    startTimer()
                }
                return
            }
            if let av = avPlayer {
                if isPlaying {
                    av.pause()
                    isPlaying = false
                    stopTimer()
                } else {
                    av.play()
                    av.rate = playbackRate
                    isPlaying = true
                    startTimer()
                }
                return
            }
        }

        stop()
        failedMessageIds.remove(msg.id)
        playingMessageId = msg.id
        isBuffering = true
        durationSec = Double(max(1, msg.audioDurationSec))

        Task {
            var localUrl = await resolveLocalAudioFile(msg: msg, maxClient: maxClient, forceRefresh: false)
            guard self.playingMessageId == msg.id else { return }
            if let url = localUrl, self.startPlayback(url: url, msg: msg) {
                return
            }
            // Cached file may have been expired/corrupt or wrong format — clear cache and resolve a fresh URL once.
            if let badUrl = localUrl {
                try? FileManager.default.removeItem(at: badUrl)
            }
            localUrl = await resolveLocalAudioFile(msg: msg, maxClient: maxClient, forceRefresh: true)
            guard self.playingMessageId == msg.id else { return }
            if let url = localUrl, self.startPlayback(url: url, msg: msg) {
                return
            }
            // Last resort: try streaming directly via AVPlayer from fresh resolved URL
            if let fresh = await maxClient.resolveAudioUrl(
                chatId: msg.chatId,
                messageId: msg.id,
                audioId: msg.audioId,
                token: msg.audioToken
            ), let remoteUrl = URL(string: fresh) {
                guard self.playingMessageId == msg.id else { return }
                if self.startAvPlayerPlayback(url: remoteUrl, msg: msg) {
                    return
                }
            }
            self.isBuffering = false
            self.isPlaying = false
            self.playingMessageId = nil
            self.failedMessageIds.insert(msg.id)
        }
    }

    private func startPlayback(url: URL, msg: FluxMessageItem) -> Bool {
        let preparedUrl = ensureMatchingAudioExtension(for: url)
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default, options: [.duckOthers])
            try session.setActive(true)
            let player = try AVAudioPlayer(contentsOf: preparedUrl)
            player.delegate = self
            player.enableRate = true
            player.rate = playbackRate
            guard player.prepareToPlay() else {
                return startAvPlayerPlayback(url: preparedUrl, msg: msg)
            }
            self.audioPlayer = player
            self.durationSec = player.duration > 0 ? player.duration : Double(max(1, msg.audioDurationSec))
            self.isBuffering = false
            self.isPlaying = player.play()
            self.startTimer()
            return self.isPlaying
        } catch {
            return startAvPlayerPlayback(url: preparedUrl, msg: msg)
        }
    }

    private func startAvPlayerPlayback(url: URL, msg: FluxMessageItem) -> Bool {
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default, options: [.duckOthers])
            try session.setActive(true)
        } catch {}
        let item = AVPlayerItem(url: url)
        let av = AVPlayer(playerItem: item)
        self.avPlayer = av
        if let obs = avEndObserver {
            NotificationCenter.default.removeObserver(obs)
        }
        avEndObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                self.isPlaying = false
                self.progress = 0.0
                self.currentTimeSec = 0.0
                self.stopTimer()
                self.avPlayer?.seek(to: .zero)
            }
        }
        av.play()
        av.rate = playbackRate
        self.durationSec = Double(max(1, msg.audioDurationSec))
        self.isBuffering = false
        self.isPlaying = true
        self.startTimer()
        return true
    }

    private func ensureMatchingAudioExtension(for url: URL) -> URL {
        guard let handle = try? FileHandle(forReadingFrom: url) else { return url }
        defer { try? handle.close() }
        let header = (try? handle.read(upToCount: 16)) ?? Data()
        guard header.count >= 4 else { return url }
        let bytes = [UInt8](header)
        let detectedExt: String?
        if header.count >= 8 && bytes[4] == 0x66 && bytes[5] == 0x74 && bytes[6] == 0x79 && bytes[7] == 0x70 {
            detectedExt = "m4a" // ISO BMFF / MP4 / M4A
        } else if (bytes[0] == 0x49 && bytes[1] == 0x44 && bytes[2] == 0x33) ||
                    (bytes[0] == 0xFF && (bytes[1] & 0xE0) == 0xE0) {
            detectedExt = (bytes[0] == 0xFF && (bytes[1] == 0xF1 || bytes[1] == 0xF9)) ? "aac" : "mp3"
        } else if bytes[0] == 0x52 && bytes[1] == 0x49 && bytes[2] == 0x46 && bytes[3] == 0x46 {
            detectedExt = "wav"
        } else if bytes[0] == 0x63 && bytes[1] == 0x61 && bytes[2] == 0x66 && bytes[3] == 0x66 {
            detectedExt = "caf"
        } else {
            detectedExt = nil
        }
        guard let ext = detectedExt, url.pathExtension.lowercased() != ext else { return url }
        let renamed = url.deletingPathExtension().appendingPathExtension(ext)
        if !FileManager.default.fileExists(atPath: renamed.path) {
            try? FileManager.default.copyItem(at: url, to: renamed)
        }
        return FileManager.default.fileExists(atPath: renamed.path) ? renamed : url
    }

    func cycleRate() {
        if playbackRate < 1.25 {
            playbackRate = 1.5
        } else if playbackRate < 1.75 {
            playbackRate = 2.0
        } else {
            playbackRate = 1.0
        }
        if let player = audioPlayer, player.isPlaying {
            player.enableRate = true
            player.rate = playbackRate
        }
        if let av = avPlayer, isPlaying {
            av.rate = playbackRate
        }
    }

    func seek(to fraction: Double) {
        let clamped = min(max(fraction, 0.0), 1.0)
        if let player = audioPlayer, player.duration > 0 {
            player.currentTime = player.duration * clamped
            currentTimeSec = player.currentTime
            progress = clamped
            return
        }
        if let av = avPlayer {
            let dur = CMTimeGetSeconds(av.currentItem?.duration ?? .invalid)
            let effDur = (dur.isFinite && dur > 0) ? dur : durationSec
            guard effDur > 0 else { return }
            let target = effDur * clamped
            av.seek(to: CMTime(seconds: target, preferredTimescale: 600))
            currentTimeSec = target
            progress = clamped
        }
    }

    func stop() {
        stopTimer()
        audioPlayer?.stop()
        audioPlayer = nil
        avPlayer?.pause()
        avPlayer = nil
        if let obs = avEndObserver {
            NotificationCenter.default.removeObserver(obs)
            avEndObserver = nil
        }
        playingMessageId = nil
        isPlaying = false
        isBuffering = false
        progress = 0.0
        currentTimeSec = 0.0
    }

    private func resolveLocalAudioFile(msg: FluxMessageItem, maxClient: FluxMaxClient, forceRefresh: Bool) async -> URL? {
        if !forceRefresh, let lp = msg.audioLocalPath, !lp.isEmpty, FileManager.default.fileExists(atPath: lp) {
            return URL(fileURLWithPath: lp)
        }
        return await FluxMediaDownloadManager.shared.startOrReuse(messageId: msg.id) { onProgress in
            if !forceRefresh, let direct = msg.audioUrl, direct.hasPrefix("http") {
                if let downloaded = await FluxMediaSession.shared.downloadToCacheFile(
                    urlString: direct,
                    cacheKey: "voice_\(msg.id)",
                    fileExtension: "m4a",
                    forceRefresh: false,
                    onProgress: onProgress
                ) {
                    return downloaded
                }
            }
            // Resolve fresh audio URL via Komet AUDIO_PLAY (301) / FILE_DOWNLOAD_URL (88) / VIDEO_PLAY_URL (83)
            if let fresh = await maxClient.resolveAudioUrl(
                chatId: msg.chatId,
                messageId: msg.id,
                audioId: msg.audioId,
                token: msg.audioToken
            ) {
                return await FluxMediaSession.shared.downloadToCacheFile(
                    urlString: fresh,
                    cacheKey: "voice_\(msg.id)_resolved",
                    fileExtension: "m4a",
                    forceRefresh: forceRefresh,
                    onProgress: onProgress
                )
            }
            return nil
        }
    }

    private func startTimer() {
        stopTimer()
        timer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                if let player = self.audioPlayer {
                    self.currentTimeSec = player.currentTime
                    if player.duration > 0 {
                        self.durationSec = player.duration
                        self.progress = player.currentTime / player.duration
                    }
                } else if let av = self.avPlayer {
                    let cur = CMTimeGetSeconds(av.currentTime())
                    let dur = CMTimeGetSeconds(av.currentItem?.duration ?? .invalid)
                    if cur.isFinite && cur >= 0 {
                        self.currentTimeSec = cur
                    }
                    if dur.isFinite && dur > 0 {
                        self.durationSec = dur
                        self.progress = min(1.0, max(0.0, self.currentTimeSec / dur))
                    } else if self.durationSec > 0 {
                        self.progress = min(1.0, max(0.0, self.currentTimeSec / self.durationSec))
                    }
                }
            }
        }
    }

    private func stopTimer() {
        timer?.invalidate()
        timer = nil
    }

    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in
            self.isPlaying = false
            self.progress = 0.0
            self.currentTimeSec = 0.0
            self.stopTimer()
        }
    }
}

struct FluxVoiceMessageBubble: View {
    let msg: FluxMessageItem
    let palette: FluxPalette
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var player = FluxVoicePlayerManager.shared
    @ObservedObject private var downloadManager = FluxMediaDownloadManager.shared
    @State private var transcriptExpanded: Bool = true

    private var isActive: Bool { player.playingMessageId == msg.id }

    private let bars: [CGFloat] = [
        0.35, 0.65, 0.90, 0.50, 0.78, 0.42, 0.95, 0.60, 0.85, 0.48,
        0.72, 0.36, 0.88, 0.64, 0.52, 0.92, 0.58, 0.76, 0.40, 0.68,
        0.84, 0.46, 0.70, 0.34
    ]

    private func cachedVoiceExists() -> Bool {
        if let lp = msg.audioLocalPath, !lp.isEmpty, FileManager.default.fileExists(atPath: lp) {
            return true
        }
        if let path = downloadManager.state(for: msg.id)?.localPath, FileManager.default.fileExists(atPath: path) {
            return true
        }
        if let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first {
            let dir = caches.appendingPathComponent("flux_media_files", isDirectory: true)
            for name in ["voice_\(msg.id).m4a", "voice_\(msg.id)_resolved.m4a"] {
                if FileManager.default.fileExists(atPath: dir.appendingPathComponent(name).path) {
                    return true
                }
            }
        }
        return false
    }

    var body: some View {
        let transcript = maxClient.voiceTranscriptions[msg.id]
        let isTranscribing = maxClient.transcribingMessageIds.contains(msg.id)
        let dlState = downloadManager.state(for: msg.id)
        let isDownloadingNow = dlState?.isDownloading == true || (isActive && player.isBuffering)
        let hasLocalAudio = cachedVoiceExists()
        let didFail = player.failedMessageIds.contains(msg.id)
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                Button {
                    if dlState?.isDownloading == true {
                        downloadManager.cancel(messageId: msg.id)
                        player.stop()
                    } else {
                        player.togglePlay(msg: msg, maxClient: maxClient)
                    }
                } label: {
                    FluxTelegramDownloadBadge(
                        progress: dlState,
                        isBusy: isActive && player.isBuffering,
                        isReady: hasLocalAudio || (isActive && !player.isBuffering),
                        isPlaying: isActive && player.isPlaying,
                        size: 44,
                        backgroundColor: msg.isOutgoing ? Color.white.opacity(0.24) : palette.primary.opacity(0.16),
                        foregroundColor: msg.isOutgoing ? .white : palette.primary,
                        showStatusPill: false
                    )
                }
                .buttonStyle(.plain)

                VStack(alignment: .leading, spacing: 5) {
                    GeometryReader { geo in
                        HStack(alignment: .center, spacing: 2.5) {
                            ForEach(Array(bars.enumerated()), id: \.offset) { idx, amp in
                                let ratio = Double(idx) / Double(bars.count)
                                let filled = isActive && ratio <= player.progress
                                Capsule()
                                    .fill(
                                        filled
                                            ? (msg.isOutgoing ? Color.white : palette.primary)
                                            : (msg.isOutgoing ? Color.white.opacity(0.38) : palette.primary.opacity(0.28))
                                    )
                                    .frame(width: 3, height: max(5, 22 * amp))
                            }
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                        .gesture(
                            DragGesture(minimumDistance: 0)
                                .onEnded { value in
                                    if isActive, geo.size.width > 0 {
                                        player.seek(to: Double(value.location.x / geo.size.width))
                                    } else {
                                        player.togglePlay(msg: msg, maxClient: maxClient)
                                    }
                                }
                        )
                    }
                    .frame(width: 146, height: 24)

                    HStack(spacing: 6) {
                        if let dlText = dlState?.statusText {
                            Text(dlText)
                                .font(.caption2.monospacedDigit().weight(.semibold))
                                .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.95) : palette.primary)
                                .lineLimit(1)
                        } else if isDownloadingNow {
                            Text("Загрузка…")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.95) : palette.primary)
                                .lineLimit(1)
                        } else if didFail {
                            Text("Ошибка · Нажмите снова")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(msg.isOutgoing ? Color.yellow : Color.red)
                                .lineLimit(1)
                        } else {
                            let displaySec = isActive && (player.isPlaying || player.currentTimeSec > 0)
                                ? Int(player.currentTimeSec)
                                : max(0, msg.audioDurationSec)
                            Text(String(format: "%d:%02d", displaySec / 60, displaySec % 60))
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.85) : .secondary)
                        }

                        if isActive {
                            Button {
                                player.cycleRate()
                            } label: {
                                let label = player.playbackRate == 1.5 ? "1.5×" : (player.playbackRate == 2.0 ? "2×" : "1×")
                                Text(label)
                                    .font(.system(size: 10, weight: .bold))
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(
                                        msg.isOutgoing ? Color.white.opacity(0.22) : palette.primary.opacity(0.16),
                                        in: Capsule()
                                    )
                                    .foregroundStyle(msg.isOutgoing ? .white : palette.primary)
                            }
                            .buttonStyle(.plain)
                        }

                        if let transcript, !transcript.isEmpty {
                            Button {
                                withAnimation(.easeInOut(duration: 0.18)) {
                                    transcriptExpanded.toggle()
                                }
                            } label: {
                                Text(transcriptExpanded ? "Скрыть" : "А→")
                                    .font(.system(size: 10, weight: .bold))
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(
                                        msg.isOutgoing ? Color.white.opacity(0.22) : palette.primary.opacity(0.16),
                                        in: Capsule()
                                    )
                                    .foregroundStyle(msg.isOutgoing ? .white : palette.primary)
                            }
                            .buttonStyle(.plain)
                        } else if msg.audioId > 0 {
                            Button {
                                transcriptExpanded = true
                                maxClient.requestVoiceTranscription(
                                    chatId: msg.chatId,
                                    messageId: msg.id,
                                    mediaId: msg.audioId
                                )
                            } label: {
                                if isTranscribing {
                                    ProgressView()
                                        .scaleEffect(0.65)
                                        .tint(msg.isOutgoing ? .white : palette.primary)
                                        .frame(width: 24, height: 18)
                                } else {
                                    Text("А→")
                                        .font(.system(size: 10, weight: .bold))
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(
                                            msg.isOutgoing ? Color.white.opacity(0.22) : palette.primary.opacity(0.16),
                                            in: Capsule()
                                        )
                                        .foregroundStyle(msg.isOutgoing ? .white : palette.primary)
                                }
                            }
                            .buttonStyle(.plain)
                            .disabled(isTranscribing)
                        }
                    }
                }
            }

            if let transcript, !transcript.isEmpty, transcriptExpanded {
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text("Расшифровка")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.85) : palette.primary)
                        Spacer()
                        Button("Скрыть") {
                            withAnimation(.easeInOut(duration: 0.18)) {
                                transcriptExpanded = false
                            }
                        }
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.9) : palette.primary)
                        .buttonStyle(.plain)
                    }
                    Text(transcript)
                        .font(.caption)
                        .foregroundStyle(msg.isOutgoing ? Color.white.opacity(0.95) : .primary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.horizontal, 9)
                .padding(.vertical, 6)
                .background(
                    msg.isOutgoing ? Color.white.opacity(0.16) : Color.primary.opacity(0.07),
                    in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                )
            }
        }
        .padding(.vertical, 2)
    }
}

// MARK: - Circular Video Note (Кружок) Inline Player

private struct FluxAVPlayerLayerView: UIViewRepresentable {
    let player: AVPlayer

    func makeUIView(context: Context) -> PlayerContainerView {
        let view = PlayerContainerView()
        view.playerLayer.player = player
        view.playerLayer.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ uiView: PlayerContainerView, context: Context) {
        if uiView.playerLayer.player !== player {
            uiView.playerLayer.player = player
        }
    }

    final class PlayerContainerView: UIView {
        override class var layerClass: AnyClass { AVPlayerLayer.self }
        var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    }
}

struct FluxVideoNoteBubble: View {
    let msg: FluxMessageItem
    let palette: FluxPalette
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var downloadManager = FluxMediaDownloadManager.shared

    @State private var avPlayer: AVPlayer? = nil
    @State private var isPlaying: Bool = false
    @State private var isLoading: Bool = false
    @State private var isMuted: Bool = false
    @State private var errorHint: String? = nil
    @State private var transcriptExpanded: Bool = true
    @State private var endObserver: NSObjectProtocol? = nil

    var body: some View {
        let transcript = maxClient.voiceTranscriptions[msg.id]
        let isTranscribing = maxClient.transcribingMessageIds.contains(msg.id)
        let dlState = downloadManager.state(for: msg.id)
        let hasLocalVideo = avPlayer != nil ||
            (msg.videoLocalPath.map { !$0.isEmpty && FileManager.default.fileExists(atPath: $0) } ?? false) ||
            (dlState?.localPath.map { FileManager.default.fileExists(atPath: $0) } ?? false)
        VStack(alignment: .center, spacing: 6) {
            ZStack {
                Circle()
                    .fill(Color.black.opacity(0.85))
                    .frame(width: 196, height: 196)

                if let player = avPlayer {
                    FluxAVPlayerLayerView(player: player)
                        .frame(width: 196, height: 196)
                        .clipShape(Circle())
                } else if let thumb = msg.videoThumbUrl ?? msg.photoUrl, !thumb.isEmpty {
                    FluxRemoteImageView(urlString: thumb, contentMode: .fill)
                        .frame(width: 196, height: 196)
                        .clipShape(Circle())
                }

                if isLoading || dlState?.isDownloading == true || !isPlaying {
                    Circle()
                        .fill(Color.black.opacity(isLoading || dlState?.isDownloading == true ? 0.35 : 0.24))
                        .frame(width: 196, height: 196)
                    FluxTelegramDownloadBadge(
                        progress: dlState,
                        isBusy: isLoading,
                        isReady: hasLocalVideo,
                        isPlaying: isPlaying,
                        size: 56,
                        showStatusPill: true,
                        onCancel: {
                            downloadManager.cancel(messageId: msg.id)
                            isLoading = false
                        }
                    )
                }

                VStack {
                    Spacer()
                    HStack {
                        if msg.videoDurationSec > 0 {
                            Text(String(format: "%d:%02d", msg.videoDurationSec / 60, msg.videoDurationSec % 60))
                                .font(.system(size: 11, weight: .bold).monospacedDigit())
                                .foregroundStyle(.white)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(Color.black.opacity(0.55), in: Capsule())
                        }
                        Spacer()
                        if isPlaying {
                            Image(systemName: isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                                .font(.caption2.bold())
                                .foregroundStyle(.white)
                                .padding(6)
                                .background(Color.black.opacity(0.55), in: Circle())
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 12)
                }
                .frame(width: 196, height: 196)
            }
            .overlay(
                Circle()
                    .strokeBorder(
                        LinearGradient(
                            colors: [palette.primary.opacity(0.85), palette.secondary.opacity(0.85)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        ),
                        lineWidth: isPlaying ? 3.0 : 1.5
                    )
            )
            .onTapGesture {
                togglePlayback()
            }

            if let transcript, !transcript.isEmpty {
                Button {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        transcriptExpanded.toggle()
                    }
                } label: {
                    Text(transcriptExpanded ? "Скрыть расшифровку" : "Показать расшифровку (А→)")
                        .font(.system(size: 11, weight: .bold))
                        .padding(.horizontal, 9)
                        .padding(.vertical, 4)
                        .background(Color(.secondarySystemBackground).opacity(0.9), in: Capsule())
                        .foregroundStyle(palette.primary)
                }
                .buttonStyle(.plain)

                if transcriptExpanded {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text("Расшифровка")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(palette.primary)
                            Spacer()
                            Button("Скрыть") {
                                withAnimation(.easeInOut(duration: 0.18)) {
                                    transcriptExpanded = false
                                }
                            }
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(palette.primary)
                            .buttonStyle(.plain)
                        }
                        Text(transcript)
                            .font(.caption)
                            .foregroundStyle(.primary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: 220, alignment: .leading)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 7)
                    .background(Color(.secondarySystemBackground).opacity(0.95), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
            } else if msg.videoId > 0 {
                Button {
                    transcriptExpanded = true
                    maxClient.requestVoiceTranscription(
                        chatId: msg.chatId,
                        messageId: msg.id,
                        mediaId: msg.videoId
                    )
                } label: {
                    if isTranscribing {
                        ProgressView()
                            .scaleEffect(0.7)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(Color(.secondarySystemBackground).opacity(0.9), in: Capsule())
                    } else {
                        Text("А→")
                            .font(.system(size: 11, weight: .bold))
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(Color(.secondarySystemBackground).opacity(0.9), in: Capsule())
                            .foregroundStyle(palette.primary)
                    }
                }
                .buttonStyle(.plain)
                .disabled(isTranscribing)
            }
        }
        .onDisappear {
            avPlayer?.pause()
            isPlaying = false
            if let obs = endObserver {
                NotificationCenter.default.removeObserver(obs)
                endObserver = nil
            }
        }
    }

    private func togglePlayback() {
        if let player = avPlayer {
            if isPlaying {
                player.pause()
                isPlaying = false
            } else {
                try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
                try? AVAudioSession.sharedInstance().setActive(true)
                player.isMuted = false
                isMuted = false
                if let item = player.currentItem,
                   item.duration.isNumeric,
                   item.duration.seconds > 0,
                   item.currentTime().seconds >= max(0, item.duration.seconds - 0.15) {
                    player.seek(to: .zero)
                }
                player.play()
                isPlaying = true
            }
            return
        }

        if downloadManager.state(for: msg.id)?.isDownloading == true {
            downloadManager.cancel(messageId: msg.id)
            isLoading = false
            return
        }

        isLoading = true
        errorHint = nil
        Task {
            let localUrl = await resolveVideoFile()
            isLoading = false
            guard let localUrl else {
                errorHint = "Не удалось загрузить кружок"
                return
            }
            try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
            try? AVAudioSession.sharedInstance().setActive(true)
            let p = AVPlayer(url: localUrl)
            p.actionAtItemEnd = .pause
            if let old = endObserver {
                NotificationCenter.default.removeObserver(old)
            }
            endObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: p.currentItem,
                queue: .main
            ) { _ in
                p.pause()
                p.seek(to: .zero)
                self.isPlaying = false
            }
            avPlayer = p
            p.play()
            isPlaying = true
        }
    }

    private func resolveVideoFile() async -> URL? {
        if let lp = msg.videoLocalPath, !lp.isEmpty, FileManager.default.fileExists(atPath: lp) {
            return URL(fileURLWithPath: lp)
        }
        return await FluxMediaDownloadManager.shared.startOrReuse(messageId: msg.id) { onProgress in
            if let direct = msg.videoUrl, direct.hasPrefix("http") {
                if let file = await FluxMediaSession.shared.downloadToCacheFile(
                    urlString: direct,
                    cacheKey: "vnote_\(msg.id)",
                    fileExtension: "mp4",
                    onProgress: onProgress
                ) {
                    return file
                }
            }
            if let fresh = await maxClient.resolveVideoUrl(
                chatId: msg.chatId,
                messageId: msg.id,
                videoId: msg.videoId,
                token: msg.videoToken
            ) {
                if let file = await FluxMediaSession.shared.downloadToCacheFile(
                    urlString: fresh,
                    cacheKey: "vnote_\(msg.id)_res",
                    fileExtension: "mp4",
                    onProgress: onProgress
                ) {
                    return file
                }
                return URL(string: fresh)
            }
            return nil
        }
    }
}

// MARK: - Voice Recorder Controller (Real AAC .m4a Recording)

@MainActor
final class FluxVoiceRecorderController: ObservableObject {
    @Published var isRecording: Bool = false
    @Published var elapsedSec: Int = 0
    @Published var amplitude: CGFloat = 0.2

    private var recorder: AVAudioRecorder? = nil
    private var outputUrl: URL? = nil
    private var timer: Timer? = nil
    private var startDate: Date? = nil
    private var startToken: UUID? = nil

    nonisolated private static func requestRecordPermissionAsync() async -> Bool {
        if #available(iOS 17.0, *) {
            return await AVAudioApplication.requestRecordPermission()
        } else {
            return await withCheckedContinuation { cont in
                AVAudioSession.sharedInstance().requestRecordPermission { granted in
                    cont.resume(returning: granted)
                }
            }
        }
    }

    func startRecording(onPermissionDenied: @escaping () -> Void) {
        let token = UUID()
        startToken = token
        Task { @MainActor [weak self] in
            let granted = await Self.requestRecordPermissionAsync()
            guard let self, self.startToken == token else { return }
            guard granted else {
                self.startToken = nil
                onPermissionDenied()
                return
            }
            self.beginSessionRecording(token: token)
        }
    }

    private func beginSessionRecording(token: UUID) {
        guard startToken == token else { return }
        // Stop any active voice playback before switching audio session category to playAndRecord.
        FluxVoicePlayerManager.shared.stop()
        do {
            let session = AVAudioSession.sharedInstance()
            do {
                try session.setCategory(
                    .playAndRecord,
                    mode: .default,
                    options: [.defaultToSpeaker, .allowBluetooth]
                )
            } catch {
                try session.setCategory(
                    .playAndRecord,
                    mode: .default,
                    options: [.defaultToSpeaker]
                )
            }
            try session.setActive(true)

            let baseDir = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
                ?? FileManager.default.temporaryDirectory
            let dir = baseDir.appendingPathComponent("flux_voice_rec", isDirectory: true)
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            let url = dir.appendingPathComponent("voice_\(Int(Date().timeIntervalSince1970 * 1000)).m4a")

            let candidateSettings: [[String: Any]] = [
                [
                    AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
                    AVSampleRateKey: 44100.0,
                    AVNumberOfChannelsKey: 1,
                    AVEncoderAudioQualityKey: AVAudioQuality.high.rawValue,
                    AVEncoderBitRateKey: 64000
                ],
                [
                    AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
                    AVSampleRateKey: 16000.0,
                    AVNumberOfChannelsKey: 1,
                    AVEncoderAudioQualityKey: AVAudioQuality.medium.rawValue,
                    AVEncoderBitRateKey: 32000
                ]
            ]

            var startedRec: AVAudioRecorder? = nil
            for settings in candidateSettings {
                if FileManager.default.fileExists(atPath: url.path) {
                    try? FileManager.default.removeItem(at: url)
                }
                if let candidate = try? AVAudioRecorder(url: url, settings: settings) {
                    candidate.isMeteringEnabled = true
                    if candidate.prepareToRecord(), candidate.record() {
                        startedRec = candidate
                        break
                    }
                }
            }

            guard let rec = startedRec else {
                cancelRecording()
                return
            }

            recorder = rec
            outputUrl = url
            startDate = Date()
            elapsedSec = 0
            amplitude = 0.2
            isRecording = true

            timer?.invalidate()
            timer = Timer.scheduledTimer(withTimeInterval: 0.12, repeats: true) { [weak self] _ in
                Task { @MainActor [weak self] in
                    guard let self, let r = self.recorder, r.isRecording else { return }
                    r.updateMeters()
                    let db = r.averagePower(forChannel: 0)
                    let norm = max(0.1, min(1.0, (db + 50.0) / 50.0))
                    self.amplitude = CGFloat(norm)
                    if let s = self.startDate {
                        self.elapsedSec = max(0, Int(Date().timeIntervalSince(s)))
                    }
                }
            }
        } catch {
            cancelRecording()
        }
    }

    func stopAndCollect() -> (data: Data, durationSec: Int, localPath: String)? {
        startToken = nil
        timer?.invalidate()
        timer = nil
        let elapsedExact = startDate.map { Date().timeIntervalSince($0) } ?? Double(elapsedSec)
        let dur = max(1, Int(ceil(elapsedExact)))
        let wasRecording = recorder != nil && isRecording
        recorder?.stop()
        recorder = nil
        startDate = nil
        isRecording = false
        elapsedSec = 0
        amplitude = 0.2
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)

        guard wasRecording,
              elapsedExact >= 0.25,
              let url = outputUrl,
              let data = try? Data(contentsOf: url),
              data.count > 128 else {
            if let url = outputUrl {
                try? FileManager.default.removeItem(at: url)
            }
            outputUrl = nil
            return nil
        }
        outputUrl = nil
        return (data, dur, url.path)
    }

    func cancelRecording() {
        startToken = nil
        timer?.invalidate()
        timer = nil
        recorder?.stop()
        recorder = nil
        startDate = nil
        if let url = outputUrl {
            try? FileManager.default.removeItem(at: url)
        }
        outputUrl = nil
        isRecording = false
        elapsedSec = 0
        amplitude = 0.2
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

// MARK: - Circular Video Note (Кружок) Camera Recorder Sheet

final class FluxCircleCameraController: NSObject, ObservableObject, AVCaptureFileOutputRecordingDelegate {
    @Published var isRecording: Bool = false
    @Published var elapsedSec: Int = 0
    @Published var isFrontCamera: Bool = true
    @Published var permissionError: String? = nil

    let session = AVCaptureSession()
    private let movieOutput = AVCaptureMovieFileOutput()
    private let sessionQueue = DispatchQueue(label: "flux.vnote.camera")
    private var timer: Timer? = nil
    private var onFinished: ((Data, Int, String) -> Void)? = nil
    private var recordedDuration: Int = 1

    func startSession() {
        AVCaptureDevice.requestAccess(for: .video) { [weak self] videoOk in
            AVCaptureDevice.requestAccess(for: .audio) { audioOk in
                DispatchQueue.main.async {
                    if !videoOk || !audioOk {
                        self?.permissionError = "Разрешите доступ к камере и микрофону в Настройках iPhone"
                        return
                    }
                    self?.configureSession(front: true)
                }
            }
        }
    }

    private func configureSession(front: Bool) {
        sessionQueue.async { [weak self] in
            guard let self else { return }
            self.session.beginConfiguration()
            self.session.sessionPreset = .vga640x480
            for inp in self.session.inputs { self.session.removeInput(inp) }
            for out in self.session.outputs { self.session.removeOutput(out) }

            let pos: AVCaptureDevice.Position = front ? .front : .back
            if let cam = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: pos),
               let vIn = try? AVCaptureDeviceInput(device: cam),
               self.session.canAddInput(vIn) {
                self.session.addInput(vIn)
            }
            if let mic = AVCaptureDevice.default(for: .audio),
               let aIn = try? AVCaptureDeviceInput(device: mic),
               self.session.canAddInput(aIn) {
                self.session.addInput(aIn)
            }
            if self.session.canAddOutput(self.movieOutput) {
                self.session.addOutput(self.movieOutput)
                self.movieOutput.maxRecordedDuration = CMTime(seconds: 60, preferredTimescale: 600)
                if let conn = self.movieOutput.connection(with: .video) {
                    if conn.isVideoOrientationSupported {
                        conn.videoOrientation = .portrait
                    }
                    if conn.isVideoMirroringSupported {
                        conn.automaticallyAdjustsVideoMirroring = false
                        conn.isVideoMirrored = front
                    }
                }
            }
            self.session.commitConfiguration()
            if !self.session.isRunning {
                self.session.startRunning()
            }
        }
    }

    func flipCamera() {
        guard !isRecording else { return }
        isFrontCamera.toggle()
        configureSession(front: isFrontCamera)
    }

    func startRecording(onFinished: @escaping (Data, Int, String) -> Void) {
        self.onFinished = onFinished
        let dir = FileManager.default.temporaryDirectory
        let outUrl = dir.appendingPathComponent("flux_vnote_\(Int(Date().timeIntervalSince1970)).mp4")
        try? FileManager.default.removeItem(at: outUrl)

        DispatchQueue.main.async {
            self.isRecording = true
            self.elapsedSec = 0
            self.timer?.invalidate()
            self.timer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
                guard let self else { return }
                self.elapsedSec += 1
                self.recordedDuration = max(1, self.elapsedSec)
                if self.elapsedSec >= 60 {
                    self.stopRecording()
                }
            }
        }
        sessionQueue.async { [weak self] in
            self?.movieOutput.startRecording(to: outUrl, recordingDelegate: self!)
        }
    }

    func stopRecording() {
        DispatchQueue.main.async {
            self.timer?.invalidate()
            self.timer = nil
            self.recordedDuration = max(1, self.elapsedSec)
        }
        sessionQueue.async { [weak self] in
            if self?.movieOutput.isRecording == true {
                self?.movieOutput.stopRecording()
            }
        }
    }

    func stopSession() {
        timer?.invalidate()
        timer = nil
        sessionQueue.async { [weak self] in
            if self?.movieOutput.isRecording == true {
                self?.movieOutput.stopRecording()
            }
            if self?.session.isRunning == true {
                self?.session.stopRunning()
            }
        }
    }

    func fileOutput(
        _ output: AVCaptureFileOutput,
        didFinishRecordingTo outputFileURL: URL,
        from connections: [AVCaptureConnection],
        error: Error?
    ) {
        let dur = max(1, recordedDuration)
        let data = try? Data(contentsOf: outputFileURL)
        DispatchQueue.main.async {
            self.isRecording = false
            self.timer?.invalidate()
            self.timer = nil
            if let data, !data.isEmpty {
                self.onFinished?(data, dur, outputFileURL.path)
            }
        }
    }
}

private struct FluxCameraPreviewView: UIViewRepresentable {
    let session: AVCaptureSession

    func makeUIView(context: Context) -> PreviewView {
        let v = PreviewView()
        v.previewLayer.session = session
        v.previewLayer.videoGravity = .resizeAspectFill
        return v
    }

    func updateUIView(_ uiView: PreviewView, context: Context) {
        if uiView.previewLayer.session !== session {
            uiView.previewLayer.session = session
        }
    }

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }
}

struct FluxVideoNoteRecorderSheet: View {
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onRecorded: (Data, Int, String) -> Void

    @StateObject private var camera = FluxCircleCameraController()

    var body: some View {
        NavigationStack {
            VStack(spacing: 24) {
                Spacer()

                if let err = camera.permissionError {
                    VStack(spacing: 12) {
                        Image(systemName: "video.slash.fill")
                            .font(.system(size: 48))
                            .foregroundStyle(.secondary)
                        Text(err)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                    }
                } else {
                    ZStack {
                        FluxCameraPreviewView(session: camera.session)
                            .frame(width: 268, height: 268)
                            .clipShape(Circle())
                            .overlay(
                                Circle()
                                    .strokeBorder(
                                        camera.isRecording ? Color.red : palette.primary,
                                        lineWidth: camera.isRecording ? 4.5 : 3.0
                                    )
                            )
                            .shadow(color: palette.primary.opacity(0.28), radius: 16, y: 6)

                        if camera.isRecording {
                            VStack {
                                HStack(spacing: 6) {
                                    Circle()
                                        .fill(Color.red)
                                        .frame(width: 9, height: 9)
                                    Text(String(format: "%d:%02d", camera.elapsedSec / 60, camera.elapsedSec % 60))
                                        .font(.caption.bold().monospacedDigit())
                                        .foregroundStyle(.white)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(Color.black.opacity(0.6), in: Capsule())
                                .padding(.top, 14)
                                Spacer()
                            }
                            .frame(width: 268, height: 268)
                        }
                    }

                    Text(camera.isRecording ? "Идёт запись кружка…" : "Нажмите кнопку ниже для записи видеокружка")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)

                    HStack(spacing: 36) {
                        Button {
                            camera.flipCamera()
                        } label: {
                            Image(systemName: "arrow.triangle.2.circlepath.camera.fill")
                                .font(.title2)
                                .frame(width: 52, height: 52)
                                .background(Color(.secondarySystemBackground), in: Circle())
                                .foregroundStyle(.primary)
                        }
                        .disabled(camera.isRecording)

                        Button {
                            if camera.isRecording {
                                camera.stopRecording()
                            } else {
                                camera.startRecording { data, dur, path in
                                    onRecorded(data, dur, path)
                                    dismiss()
                                }
                            }
                        } label: {
                            ZStack {
                                Circle()
                                    .strokeBorder(camera.isRecording ? Color.red : palette.primary, lineWidth: 4)
                                    .frame(width: 76, height: 76)
                                if camera.isRecording {
                                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                                        .fill(Color.red)
                                        .frame(width: 30, height: 30)
                                } else {
                                    Circle()
                                        .fill(Color.red)
                                        .frame(width: 60, height: 60)
                                }
                            }
                        }

                        Color.clear.frame(width: 52, height: 52)
                    }
                }

                Spacer()
            }
            .padding()
            .navigationTitle("Видеокружок")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") {
                        camera.stopSession()
                        dismiss()
                    }
                }
            }
            .onAppear { camera.startSession() }
            .onDisappear { camera.stopSession() }
        }
    }
}

// MARK: - Full-Screen Photo Lightbox Viewer

struct FluxPhotoLightboxSheet: View {
    @Environment(\.dismiss) private var dismiss
    let urls: [String]
    let initialIndex: Int

    @State private var currentIndex: Int
    @State private var savedBanner: String? = nil

    init(urls: [String], initialIndex: Int = 0) {
        self.urls = urls
        self.initialIndex = initialIndex
        _currentIndex = State(initialValue: min(max(0, initialIndex), max(0, urls.count - 1)))
    }

    var body: some View {
        ZStack(alignment: .top) {
            Color.black.ignoresSafeArea()

            TabView(selection: $currentIndex) {
                ForEach(Array(urls.enumerated()), id: \.offset) { idx, urlStr in
                    FluxRemoteImageView(urlString: urlStr, contentMode: .fit, placeholderColor: .black)
                        .tag(idx)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: urls.count > 1 ? .automatic : .never))

            HStack {
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.headline.bold())
                        .foregroundStyle(.white)
                        .frame(width: 38, height: 38)
                        .background(Color.black.opacity(0.55), in: Circle())
                }
                Spacer()
                if urls.count > 1 {
                    Text("\(currentIndex + 1) / \(urls.count)")
                        .font(.subheadline.bold())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color.black.opacity(0.55), in: Capsule())
                }
                Spacer()
                Button {
                    saveCurrentPhoto()
                } label: {
                    Image(systemName: "square.and.arrow.down")
                        .font(.headline.bold())
                        .foregroundStyle(.white)
                        .frame(width: 38, height: 38)
                        .background(Color.black.opacity(0.55), in: Circle())
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 14)

            if let savedBanner {
                VStack {
                    Spacer()
                    Text(savedBanner)
                        .font(.subheadline.bold())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(Color.black.opacity(0.75), in: Capsule())
                        .padding(.bottom, 32)
                }
            }
        }
    }

    private func saveCurrentPhoto() {
        guard urls.indices.contains(currentIndex) else { return }
        let u = urls[currentIndex]
        FluxMediaSession.shared.loadImage(urlString: u) { img in
            guard let img else { return }
            UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
            savedBanner = "Сохранено в Фото"
            DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) {
                savedBanner = nil
            }
        }
    }
}
