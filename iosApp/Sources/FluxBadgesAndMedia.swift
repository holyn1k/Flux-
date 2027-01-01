import SwiftUI
import UIKit
import WebKit
import ImageIO
import AVKit
import AVFoundation
import PhotosUI
import UniformTypeIdentifiers
import FluxShared

// MARK: - Custom SVG Badges Store & Cached Offscreen Renderer

@MainActor
final class FluxBadgeStore: ObservableObject {
    static let shared = FluxBadgeStore()

    @Published private(set) var revision: Int = 0
    @Published private(set) var banned: Bool = false
    @Published private(set) var isOwner: Bool = false
    @Published private(set) var deletedIds: Set<String> = []
    @Published private(set) var supportPhone: String = ""
    @Published private(set) var supportUserId: String = ""
    private var watchers: [SharedCancellable] = []
    private var started = false
    private var currentUserId: Int64 = 0

    func start() {
        guard !started else { return }
        started = true
        FluxBadgesService.shared.startAutoRefresh()
        watchers.append(FluxBadgesService.shared.watchBadges { [weak self] rev in
            DispatchQueue.main.async {
                guard let self else { return }
                self.revision = Int(rev.int32Value)
                if self.currentUserId != 0 {
                    self.syncCurrentUserFlags(userId: self.currentUserId)
                } else {
                    let settings = FluxBadgesService.shared.supportSettings()
                    self.deletedIds = FluxBadgesService.shared.deletedMessageIds()
                    self.supportPhone = settings.supportPhone
                    self.supportUserId = settings.supportUserId
                }
            }
        })
    }

    func syncCurrentUserFlags(userId: Int64) {
        guard userId != 0 else { return }
        currentUserId = userId
        banned = FluxBadgesService.shared.isUserBanned(userId: userId)
        isOwner = FluxBadgesService.shared.isUserOwner(userId: userId)
        deletedIds = FluxBadgesService.shared.deletedMessageIds()
        let settings = FluxBadgesService.shared.supportSettings()
        supportPhone = settings.supportPhone
        supportUserId = settings.supportUserId
    }

    func isUserBanned(_ userId: Int64?) -> Bool {
        guard let uid = userId, uid != 0 else { return false }
        return FluxBadgesService.shared.isUserBanned(userId: uid)
    }

    func refreshPublic() async -> Bool {
        await withCheckedContinuation { cont in
            FluxBadgesService.shared.refreshPublicAsync { ok in
                cont.resume(returning: ok.boolValue)
            }
        }
    }

    func badge(for userId: Int64?) -> FluxResolvedBadge? {
        guard let uid = userId, uid != 0 else { return nil }
        return FluxBadgesService.shared.badgeForUserId(userId: uid)
    }
}

@MainActor
final class FluxSvgImageCache: NSObject, WKNavigationDelegate {
    static let shared = FluxSvgImageCache()

    private let cache = NSCache<NSString, UIImage>()
    private var activeWebView: WKWebView?
    private var queue: [(key: String, svg: String, completion: (UIImage?) -> Void)] = []
    private var pendingCallbacks: [String: [(UIImage?) -> Void]] = [:]
    private var currentKey: String?

    func image(for normalizedSvg: String, completion: @escaping (UIImage?) -> Void) {
        let trimmed = normalizedSvg.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            completion(nil)
            return
        }
        let cacheKey = trimmed as NSString
        if let hit = cache.object(forKey: cacheKey) {
            completion(hit)
            return
        }
        if pendingCallbacks[trimmed] != nil {
            pendingCallbacks[trimmed]?.append(completion)
            return
        }
        pendingCallbacks[trimmed] = [completion]
        queue.append((key: trimmed, svg: trimmed, completion: completion))
        if currentKey == nil {
            processNext()
        }
    }

    private func processNext() {
        guard !queue.isEmpty else {
            currentKey = nil
            return
        }
        let item = queue.removeFirst()
        currentKey = item.key

        let config = WKWebViewConfiguration()
        let webView = WKWebView(frame: CGRect(x: 0, y: 0, width: 64, height: 64), configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = .clear
        webView.scrollView.backgroundColor = .clear
        webView.navigationDelegate = self
        activeWebView = webView

        let html = """
        <!doctype html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
        <style>
        html,body{margin:0;padding:0;width:64px;height:64px;background:transparent;overflow:hidden;display:flex;align-items:center;justify-content:center;}
        svg{width:100%!important;height:100%!important;display:block;}
        </style>
        </head>
        <body>\(item.svg)</body>
        </html>
        """
        webView.loadHTMLString(html, baseURL: nil)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        guard let key = currentKey else { return }
        let snapConfig = WKSnapshotConfiguration()
        snapConfig.rect = CGRect(x: 0, y: 0, width: 64, height: 64)
        snapConfig.snapshotWidth = NSNumber(value: 64)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.04) { [weak self] in
            webView.takeSnapshot(with: snapConfig) { img, _ in
                Task { @MainActor in
                    guard let self else { return }
                    if let img {
                        self.cache.setObject(img, forKey: key as NSString)
                    }
                    let callbacks = self.pendingCallbacks.removeValue(forKey: key) ?? []
                    callbacks.forEach { $0(img) }
                    self.activeWebView = nil
                    self.currentKey = nil
                    self.processNext()
                }
            }
        }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        finishWithFailure()
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        finishWithFailure()
    }

    private func finishWithFailure() {
        if let key = currentKey {
            let callbacks = pendingCallbacks.removeValue(forKey: key) ?? []
            callbacks.forEach { $0(nil) }
        }
        activeWebView = nil
        currentKey = nil
        processNext()
    }
}

struct FluxAnimatedSvgWebView: UIViewRepresentable {
    let normalizedSvg: String

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = .clear
        webView.scrollView.backgroundColor = .clear
        webView.scrollView.isScrollEnabled = false
        webView.isUserInteractionEnabled = false
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        if context.coordinator.loadedSvg == normalizedSvg { return }
        context.coordinator.loadedSvg = normalizedSvg
        let html = """
        <!doctype html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
        <style>
        html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;overflow:hidden;display:flex;align-items:center;justify-content:center;}
        svg{width:100%!important;height:100%!important;display:block;}
        </style>
        </head>
        <body>\(normalizedSvg)</body>
        </html>
        """
        webView.loadHTMLString(html, baseURL: nil)
    }

    func makeCoordinator() -> Coordinator { Coordinator() }
    final class Coordinator { var loadedSvg: String = "" }
}

struct FluxSvgIconView: View {
    let normalizedSvg: String
    let size: CGFloat
    var isAnimated: Bool = false

    @State private var renderedImage: UIImage? = nil

    var body: some View {
        Group {
            if isAnimated {
                FluxAnimatedSvgWebView(normalizedSvg: normalizedSvg)
            } else if let img = renderedImage {
                Image(uiImage: img)
                    .resizable()
                    .interpolation(.high)
                    .scaledToFit()
            } else {
                Color.clear
            }
        }
        .frame(width: size, height: size)
        .onAppear {
            if !isAnimated { loadSvg() }
        }
        .onChange(of: normalizedSvg) { _ in
            if !isAnimated { loadSvg() }
        }
    }

    private func loadSvg() {
        FluxSvgImageCache.shared.image(for: normalizedSvg) { img in
            self.renderedImage = img
        }
    }
}

struct FluxBadgeView: View {
    @ObservedObject private var store = FluxBadgeStore.shared

    let userId: Int64?
    let displayName: String
    var size: CGFloat = 17
    let palette: FluxPalette

    @State private var showModal = false

    var body: some View {
        let _ = store.revision
        if let badge = store.badge(for: userId) {
            let hasText = !badge.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            if hasText {
                FluxSvgIconView(normalizedSvg: badge.normalizedSvg, size: size, isAnimated: badge.isAnimated)
                    .contentShape(Rectangle())
                    .highPriorityGesture(
                        TapGesture().onEnded {
                            showModal = true
                        }
                    )
                    .sheet(isPresented: $showModal) {
                        FluxBadgeDetailSheet(
                            badge: badge,
                            displayName: displayName,
                            palette: palette
                        )
                        .presentationDetents([.height(310)])
                        .presentationDragIndicator(.visible)
                    }
            } else {
                FluxSvgIconView(normalizedSvg: badge.normalizedSvg, size: size, isAnimated: badge.isAnimated)
            }
        }
    }
}

private struct FluxBadgeDetailSheet: View {
    @Environment(\.dismiss) private var dismiss
    let badge: FluxResolvedBadge
    let displayName: String
    let palette: FluxPalette

    var body: some View {
        VStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(palette.primary.opacity(0.14))
                    .frame(width: 72, height: 72)
                FluxSvgIconView(normalizedSvg: badge.normalizedSvg, size: 48, isAnimated: badge.isAnimated)
            }
            .padding(.top, 12)

            let title = displayName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? (badge.name.isEmpty ? "Особый статус Flux" : badge.name)
                : displayName

            Text(title)
                .font(.title3.bold())
                .multilineTextAlignment(.center)

            if !badge.name.isEmpty && badge.name.lowercased() != title.lowercased() {
                Text(badge.name)
                    .font(.caption.bold())
                    .foregroundStyle(palette.primary)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 4)
                    .background(palette.primary.opacity(0.14), in: Capsule())
            }

            ScrollView {
                Text(badge.text.trimmingCharacters(in: .whitespacesAndNewlines))
                    .font(.body)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 16)
            }
            .frame(maxHeight: 100)

            Button {
                dismiss()
            } label: {
                Text("Понятно")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(palette.primary, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .foregroundStyle(.white)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 12)
        }
    }
}

// MARK: - Animated GIF Renderer (ImageIO) & Flux GIF Picker

final class FluxGifImageCache {
    static let shared = FluxGifImageCache()
    private let cache = NSCache<NSString, UIImage>()

    func loadAnimatedGif(urlString: String, completion: @escaping (UIImage?) -> Void) {
        let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
        let key = trimmed as NSString
        if let hit = cache.object(forKey: key) {
            DispatchQueue.main.async { completion(hit) }
            return
        }
        guard let url = URL(string: trimmed) else {
            DispatchQueue.main.async { completion(nil) }
            return
        }
        var req = URLRequest(url: url)
        req.timeoutInterval = 20
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148", forHTTPHeaderField: "User-Agent")
        FluxMediaSession.shared.session.dataTask(with: req) { [weak self] data, resp, _ in
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 200
            guard code >= 200 && code < 300, let data, !data.isEmpty,
                  let img = Self.decodeAnimatedGif(data: data) else {
                DispatchQueue.main.async { completion(nil) }
                return
            }
            self?.cache.setObject(img, forKey: key)
            DispatchQueue.main.async { completion(img) }
        }.resume()
    }

    private static func decodeAnimatedGif(data: Data) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else {
            return UIImage(data: data)
        }
        let count = CGImageSourceGetCount(source)
        if count <= 1 {
            return UIImage(data: data)
        }
        var frames: [UIImage] = []
        var totalDuration: Double = 0
        let maxFrames = min(count, 48)
        let step = max(1, count / maxFrames)
        let thumbOpts: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceThumbnailMaxPixelSize: 360,
            kCGImageSourceCreateThumbnailWithTransform: true
        ]
        var idx = 0
        while idx < count {
            if let cg = CGImageSourceCreateThumbnailAtIndex(source, idx, thumbOpts as CFDictionary)
                ?? CGImageSourceCreateImageAtIndex(source, idx, nil) {
                frames.append(UIImage(cgImage: cg))
                totalDuration += frameDelay(source: source, index: idx) * Double(step)
            }
            idx += step
        }
        if frames.isEmpty { return UIImage(data: data) }
        return UIImage.animatedImage(with: frames, duration: max(totalDuration, 0.25))
    }

    private static func frameDelay(source: CGImageSource, index: Int) -> Double {
        guard let props = CGImageSourceCopyPropertiesAtIndex(source, index, nil) as? [CFString: Any] else {
            return 0.1
        }
        if let gifProps = props[kCGImagePropertyGIFDictionary] as? [CFString: Any] {
            let unclamped = gifProps[kCGImagePropertyGIFUnclampedDelayTime] as? Double
            let clamped = gifProps[kCGImagePropertyGIFDelayTime] as? Double
            let delay = unclamped ?? clamped ?? 0.1
            return delay < 0.02 ? 0.1 : delay
        }
        if let webpProps = props[kCGImagePropertyWebPDictionary] as? [CFString: Any] {
            let unclamped = webpProps[kCGImagePropertyWebPUnclampedDelayTime] as? Double
            let clamped = webpProps[kCGImagePropertyWebPDelayTime] as? Double
            let delay = unclamped ?? clamped ?? 0.1
            return delay < 0.02 ? 0.1 : delay
        }
        return 0.1
    }
}

struct FluxAnimatedGifImageView: UIViewRepresentable {
    let urlString: String

    func makeUIView(context: Context) -> UIImageView {
        let iv = UIImageView()
        iv.contentMode = .scaleAspectFill
        iv.clipsToBounds = true
        iv.isUserInteractionEnabled = false
        iv.backgroundColor = UIColor.secondarySystemBackground
        iv.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        iv.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
        iv.setContentHuggingPriority(.defaultLow, for: .horizontal)
        iv.setContentHuggingPriority(.defaultLow, for: .vertical)
        return iv
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UIImageView, context: Context) -> CGSize? {
        CGSize(width: proposal.width ?? 120, height: proposal.height ?? 100)
    }

    func updateUIView(_ uiView: UIImageView, context: Context) {
        if context.coordinator.loadedUrl == urlString { return }
        context.coordinator.loadedUrl = urlString
        uiView.image = nil
        FluxGifImageCache.shared.loadAnimatedGif(urlString: urlString) { img in
            guard context.coordinator.loadedUrl == urlString else { return }
            uiView.image = img
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator()
    }

    final class Coordinator {
        var loadedUrl: String = ""
    }
}

struct FluxGifBubbleView: View {
    let urlString: String

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            FluxAnimatedGifImageView(urlString: urlString)
                .frame(width: 224, height: 176)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            Text("GIF")
                .font(.system(size: 10, weight: .bold))
                .foregroundStyle(.white)
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(Color.black.opacity(0.58), in: RoundedRectangle(cornerRadius: 7))
                .padding(7)
        }
        .frame(width: 224, height: 176)
    }
}

struct FluxGifPickerView: View {
    let palette: FluxPalette
    let onSelect: (FluxGifItem) -> Void

    @State private var query = ""
    @State private var selectedCategory = "trending"
    @State private var gifs: [FluxGifItem] = []
    @State private var isLoading = true

    private let columns = [
        GridItem(.flexible(), spacing: 6),
        GridItem(.flexible(), spacing: 6),
        GridItem(.flexible(), spacing: 6)
    ]

    var body: some View {
        VStack(spacing: 8) {
            TextField("Поиск GIF или вставьте ссылку .gif", text: $query)
                .textFieldStyle(.plain)
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                .padding(.horizontal, 14)
                .onSubmit { loadGifs() }
                .onChange(of: query) { _ in loadGifs() }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(FluxGifService.shared.categories, id: \.id) { cat in
                        let active = query.isEmpty && selectedCategory == cat.id
                        Button {
                            query = ""
                            selectedCategory = cat.id
                            loadGifs()
                        } label: {
                            Text(cat.labelRu)
                                .font(.caption.bold())
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(
                                    active ? palette.primary : Color(.secondarySystemBackground),
                                    in: Capsule()
                                )
                                .foregroundStyle(active ? Color.white : Color.primary)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 14)
            }

            if isLoading {
                Spacer()
                ProgressView()
                Spacer()
            } else if gifs.isEmpty {
                Spacer()
                Text("GIF не найдены — попробуйте другой запрос")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
            } else {
                ScrollView {
                    LazyVGrid(columns: columns, spacing: 6) {
                        ForEach(gifs, id: \.gifUrl) { gif in
                            ZStack(alignment: .bottomTrailing) {
                                FluxAnimatedGifImageView(urlString: gif.previewUrl.isEmpty ? gif.gifUrl : gif.previewUrl)
                                    .frame(minWidth: 0, maxWidth: .infinity)
                                    .frame(height: 94)
                                    .clipped()
                                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                Text("GIF")
                                    .font(.system(size: 8, weight: .bold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(Color.black.opacity(0.58), in: RoundedRectangle(cornerRadius: 4))
                                    .padding(4)
                            }
                            .frame(height: 94)
                            .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .onTapGesture {
                                onSelect(gif)
                            }
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.bottom, 12)
                }
            }
        }
        .onAppear {
            loadGifs()
        }
    }

    private func loadGifs() {
        isLoading = true
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if !q.isEmpty {
            FluxGifService.shared.searchAsync(query: q) { list in
                DispatchQueue.main.async {
                    self.gifs = list
                    self.isLoading = false
                }
            }
        } else if selectedCategory == "trending" {
            FluxGifService.shared.fetchTrendingAsync { list in
                DispatchQueue.main.async {
                    self.gifs = list
                    self.isLoading = false
                }
            }
        } else {
            FluxGifService.shared.fetchCategoryAsync(categoryId: selectedCategory) { list in
                DispatchQueue.main.async {
                    self.gifs = list
                    self.isLoading = false
                }
            }
        }
    }
}

// MARK: - iOS Stories Strip, Composer & Viewer

func fluxNormalizedStoryAuthorKey(_ st: FluxStoryItem) -> String {
    if st.authorId > 0 { return "u:\(st.authorId)" }
    if st.chatId != 0 { return "c:\(st.chatId)" }
    let trimmed = st.authorName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    if !trimmed.isEmpty { return "n:\(trimmed)" }
    return "s:\(st.id)"
}

private struct FluxAuthorStoryGroup: Identifiable {
    let id: String
    let authorName: String
    let authorAvatarUrl: String?
    let stories: [FluxStoryItem]

    var firstToOpen: FluxStoryItem {
        stories.first(where: { !$0.isViewed }) ?? stories[0]
    }
}

struct FluxStoryStripView: View {
    let stories: [FluxStoryItem]
    let meName: String
    let palette: FluxPalette
    let onAddStory: () -> Void
    let onSelectStory: (FluxStoryItem) -> Void
    var onRefreshStories: (() -> Void)? = nil

    private var groupedAuthors: [FluxAuthorStoryGroup] {
        var order: [String] = []
        var map: [String: [FluxStoryItem]] = [:]
        for st in stories {
            let key = fluxNormalizedStoryAuthorKey(st)
            if map[key] == nil {
                order.append(key)
                map[key] = [st]
            } else {
                map[key]?.append(st)
            }
        }
        return order.compactMap { key in
            guard let rawList = map[key], !rawList.isEmpty else { return nil }
            let list = rawList.sorted { $0.createdAtSec < $1.createdAtSec }
            let name = list.first(where: { !$0.authorName.isEmpty })?.authorName ?? meName
            let avatar = list.first(where: { !($0.authorAvatarUrl ?? "").isEmpty })?.authorAvatarUrl
                ?? list.first(where: { !$0.isVideo && !($0.mediaUrl ?? "").isEmpty })?.mediaUrl
            return FluxAuthorStoryGroup(
                id: key,
                authorName: name,
                authorAvatarUrl: avatar,
                stories: list
            )
        }
    }

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 12) {
                addStoryBubble
                ForEach(groupedAuthors) { group in
                    storyGroupBubble(group)
                }
                if let onRefreshStories {
                    Button(action: onRefreshStories) {
                        VStack(spacing: 4) {
                            Circle()
                                .fill(Color(.secondarySystemBackground))
                                .frame(width: 56, height: 56)
                                .overlay(
                                    Image(systemName: "arrow.clockwise")
                                        .font(.headline)
                                        .foregroundStyle(.secondary)
                                )
                            Text("Обнов.")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                                .frame(width: 56)
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
        }
    }

    private var addStoryBubble: some View {
        Button(action: onAddStory) {
            VStack(spacing: 6) {
                ZStack(alignment: .bottomTrailing) {
                    ZStack {
                        FluxAvatarView(
                            urlString: nil,
                            initials: String(meName.prefix(1)).uppercased(),
                            size: 52,
                            palette: palette
                        )
                    }
                    .frame(width: 62, height: 62)

                    // Original 24pt rounded-square '+' badge with 2pt surface border
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .fill(palette.primary)
                        .frame(width: 24, height: 24)
                        .overlay(
                            Image(systemName: "plus")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(.white)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 8, style: .continuous)
                                .stroke(Color(.systemBackground), lineWidth: 2)
                        )
                }
                Text("Добавить")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(palette.primary)
                    .lineLimit(1)
                    .frame(width: 66)
            }
        }
        .buttonStyle(.plain)
    }

    private func storyGroupBubble(_ group: FluxAuthorStoryGroup) -> some View {
        let hasUnread = group.stories.contains(where: { !$0.isViewed })
        return Button {
            onSelectStory(group.firstToOpen)
        } label: {
            VStack(spacing: 6) {
                ZStack {
                    segmentedRing(stories: group.stories)
                        .frame(width: 62, height: 62)

                    FluxAvatarView(
                        urlString: group.authorAvatarUrl,
                        initials: String(group.authorName.prefix(1)).uppercased(),
                        size: 52,
                        palette: palette
                    )
                    .frame(width: 52, height: 52)
                    .clipShape(Circle())
                }
                Text(group.authorName.isEmpty ? meName : group.authorName.components(separatedBy: " ").first ?? group.authorName)
                    .font(.caption.weight(hasUnread ? .medium : .regular))
                    .foregroundStyle(hasUnread ? .primary : .secondary)
                    .lineLimit(1)
                    .frame(width: 66)
            }
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private func segmentedRing(stories: [FluxStoryItem]) -> some View {
        let count = max(1, stories.count)
        let unreadStyle = AnyShapeStyle(palette.primary)
        let readStyle = AnyShapeStyle(Color.secondary.opacity(0.32))
        if count == 1 {
            let viewed = stories.first?.isViewed ?? false
            Circle()
                .strokeBorder(viewed ? readStyle : unreadStyle, lineWidth: 2.5)
        } else {
            let gap: CGFloat = min(0.045, 0.28 / CGFloat(count))
            let segLen = max(0.02, (1.0 / CGFloat(count)) - gap)
            ZStack {
                ForEach(Array(stories.enumerated()), id: \.element.id) { idx, st in
                    let start = CGFloat(idx) / CGFloat(count) + gap * 0.5
                    let end = min(1.0, start + segLen)
                    Circle()
                        .trim(from: start, to: end)
                        .stroke(
                            st.isViewed ? readStyle : unreadStyle,
                            style: StrokeStyle(lineWidth: 2.5, lineCap: .round)
                        )
                        .rotationEffect(.degrees(-90))
                }
            }
            .padding(1.3)
        }
    }
}

struct FluxPickedMovieFile: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(contentType: .movie) { movie in
            SentTransferredFile(movie.url)
        } importing: { received in
            let copy = FileManager.default.temporaryDirectory
                .appendingPathComponent("flux_story_vid_\(UUID().uuidString).mp4")
            try? FileManager.default.removeItem(at: copy)
            try FileManager.default.copyItem(at: received.file, to: copy)
            return Self(url: copy)
        }
    }
}

final class FluxStoryCameraController: NSObject, ObservableObject, AVCapturePhotoCaptureDelegate, AVCaptureFileOutputRecordingDelegate {
    let session = AVCaptureSession()
    private let photoOutput = AVCapturePhotoOutput()
    private let movieOutput = AVCaptureMovieFileOutput()
    private let sessionQueue = DispatchQueue(label: "ru.flux.story.camera")
    private var currentPosition: AVCaptureDevice.Position = .back
    private var photoCallback: ((Data?) -> Void)?
    private var videoCallback: ((Data?) -> Void)?

    @Published var isAuthorized = false
    @Published var isRecording = false
    @Published var isFront = false
    @Published var torchOn = false
    @Published var errorMessage: String? = nil

    func start() {
        let status = AVCaptureDevice.authorizationStatus(for: .video)
        switch status {
        case .authorized:
            DispatchQueue.main.async { self.isAuthorized = true }
            configureSession()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                DispatchQueue.main.async { self?.isAuthorized = granted }
                if granted { self?.configureSession() }
            }
        default:
            DispatchQueue.main.async {
                self.isAuthorized = false
                self.errorMessage = "Разрешите доступ к камере в Настройках"
            }
        }
    }

    func stop() {
        sessionQueue.async { [weak self] in
            guard let self else { return }
            if self.movieOutput.isRecording { self.movieOutput.stopRecording() }
            if self.session.isRunning { self.session.stopRunning() }
        }
    }

    private func configureSession() {
        sessionQueue.async { [weak self] in
            guard let self else { return }
            self.session.beginConfiguration()
            self.session.sessionPreset = .high
            for input in self.session.inputs { self.session.removeInput(input) }
            guard let videoDevice = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: self.currentPosition)
                ?? AVCaptureDevice.default(for: .video),
                  let videoInput = try? AVCaptureDeviceInput(device: videoDevice),
                  self.session.canAddInput(videoInput) else {
                self.session.commitConfiguration()
                DispatchQueue.main.async { self.errorMessage = "Камера недоступна на этом устройстве" }
                return
            }
            self.session.addInput(videoInput)
            if let audioDevice = AVCaptureDevice.default(for: .audio),
               let audioInput = try? AVCaptureDeviceInput(device: audioDevice),
               self.session.canAddInput(audioInput) {
                self.session.addInput(audioInput)
            }
            if !self.session.outputs.contains(self.photoOutput), self.session.canAddOutput(self.photoOutput) {
                self.session.addOutput(self.photoOutput)
            }
            if !self.session.outputs.contains(self.movieOutput), self.session.canAddOutput(self.movieOutput) {
                self.session.addOutput(self.movieOutput)
            }
            self.session.commitConfiguration()
            if !self.session.isRunning {
                self.session.startRunning()
            }
            DispatchQueue.main.async {
                self.isFront = (self.currentPosition == .front)
                self.errorMessage = nil
            }
        }
    }

    func flipCamera() {
        currentPosition = (currentPosition == .back) ? .front : .back
        configureSession()
    }

    func toggleTorch() {
        sessionQueue.async { [weak self] in
            guard let self,
                  let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: self.currentPosition),
                  device.hasTorch else { return }
            try? device.lockForConfiguration()
            let next = device.torchMode != .on
            device.torchMode = next ? .on : .off
            device.unlockForConfiguration()
            DispatchQueue.main.async { self.torchOn = next }
        }
    }

    func capturePhoto(completion: @escaping (Data?) -> Void) {
        sessionQueue.async { [weak self] in
            guard let self, self.session.isRunning else {
                DispatchQueue.main.async { completion(nil) }
                return
            }
            self.photoCallback = completion
            let settings = AVCapturePhotoSettings()
            self.photoOutput.capturePhoto(with: settings, delegate: self)
        }
    }

    func toggleVideoRecording(completion: @escaping (Data?) -> Void) {
        sessionQueue.async { [weak self] in
            guard let self, self.session.isRunning else {
                DispatchQueue.main.async { completion(nil) }
                return
            }
            if self.movieOutput.isRecording {
                self.movieOutput.stopRecording()
            } else {
                self.videoCallback = completion
                let url = FileManager.default.temporaryDirectory.appendingPathComponent("story_cam_\(Int(Date().timeIntervalSince1970)).mov")
                try? FileManager.default.removeItem(at: url)
                self.movieOutput.startRecording(to: url, recordingDelegate: self)
                DispatchQueue.main.async { self.isRecording = true }
            }
        }
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        let data = photo.fileDataRepresentation()
        let cb = photoCallback
        photoCallback = nil
        DispatchQueue.main.async { cb?(data) }
    }

    func fileOutput(_ output: AVCaptureFileOutput, didFinishRecordingTo outputFileURL: URL, from connections: [AVCaptureConnection], error: Error?) {
        let data = (error == nil) ? (try? Data(contentsOf: outputFileURL)) : nil
        let cb = videoCallback
        videoCallback = nil
        DispatchQueue.main.async {
            self.isRecording = false
            cb?(data)
        }
    }
}

struct FluxStoryCameraPreviewView: UIViewRepresentable {
    let session: AVCaptureSession

    final class PreviewUIView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }

    func makeUIView(context: Context) -> PreviewUIView {
        let view = PreviewUIView()
        view.backgroundColor = .black
        view.previewLayer.videoGravity = .resizeAspectFill
        view.previewLayer.session = session
        return view
    }

    func updateUIView(_ uiView: PreviewUIView, context: Context) {
        if uiView.previewLayer.session !== session {
            uiView.previewLayer.session = session
        }
    }
}

struct FluxStoryComposerSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette

    @StateObject private var camera = FluxStoryCameraController()
    @State private var selectedItem: PhotosPickerItem? = nil
    @State private var selectedImageData: Data? = nil
    @State private var selectedVideoData: Data? = nil
    @State private var caption = ""
    @State private var audience = "everyone"
    @State private var lifetimeHours = 24
    @State private var showPublishSheet = false
    @State private var captureMode = 0 // 0 = Фото, 1 = Видео
    @State private var isPublishing = false
    @State private var statusMessage: String? = nil

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            VStack(spacing: 10) {
                // 14pt rounded live camera viewfinder / story editor stage
                ZStack {
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(Color(red: 0.09, green: 0.10, blue: 0.13))

                    if let data = selectedImageData, let uiImage = UIImage(data: data) {
                        Image(uiImage: uiImage)
                            .resizable()
                            .scaledToFill()
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    } else if selectedVideoData != nil {
                        VStack(spacing: 10) {
                            Image(systemName: "video.circle.fill")
                                .font(.system(size: 56))
                                .foregroundStyle(palette.primary)
                            Text("Видео готово к публикации")
                                .font(.headline)
                                .foregroundStyle(.white)
                        }
                    } else if camera.isAuthorized {
                        FluxStoryCameraPreviewView(session: camera.session)
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                            .onTapGesture(count: 2) {
                                if !camera.isRecording { camera.flipCamera() }
                            }
                    } else {
                        VStack(spacing: 12) {
                            Circle()
                                .fill(Color.white.opacity(0.10))
                                .frame(width: 72, height: 72)
                                .overlay(
                                    Image(systemName: "camera.fill")
                                        .font(.system(size: 28, weight: .semibold))
                                        .foregroundStyle(.white)
                                )
                            Text(camera.errorMessage ?? "Откройте доступ к камере")
                                .font(.headline)
                                .foregroundStyle(.white)
                            Text("Вы также можете выбрать фото или видео из галереи внизу")
                                .font(.caption)
                                .foregroundStyle(.white.opacity(0.6))
                        }
                    }

                    // Top Controls (Close + Flash + Replace)
                    VStack {
                        HStack {
                            Button {
                                camera.stop()
                                dismiss()
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.headline)
                                    .foregroundStyle(.white)
                                    .frame(width: 40, height: 40)
                                    .background(Color.black.opacity(0.45), in: Circle())
                            }
                            Spacer()
                            if !canPublish && camera.isAuthorized {
                                Button { camera.toggleTorch() } label: {
                                    Image(systemName: camera.torchOn ? "bolt.fill" : "bolt.slash.fill")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.white)
                                        .frame(width: 40, height: 40)
                                        .background(camera.torchOn ? palette.primary : Color.black.opacity(0.45), in: Circle())
                                }
                            } else if canPublish {
                                Button {
                                    selectedImageData = nil
                                    selectedVideoData = nil
                                } label: {
                                    Image(systemName: "arrow.uturn.backward")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.white)
                                        .frame(width: 40, height: 40)
                                        .background(Color.black.opacity(0.45), in: Circle())
                                }
                            }
                        }
                        .padding(12)
                        Spacer()

                        // Bottom live capture shutter row
                        if !canPublish {
                            HStack {
                                PhotosPicker(selection: $selectedItem, matching: .any(of: [.images, .videos])) {
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(Color.black.opacity(0.45))
                                        .frame(width: 48, height: 48)
                                        .overlay(
                                            Image(systemName: "photo.on.rectangle.angled")
                                                .foregroundStyle(.white)
                                        )
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                                .stroke(Color.white.opacity(0.70), lineWidth: 1.5)
                                        )
                                }
                                Spacer()
                                Button {
                                    if captureMode == 1 {
                                        camera.toggleVideoRecording { data in
                                            if let data { selectedVideoData = data }
                                        }
                                    } else {
                                        camera.capturePhoto { data in
                                            if let data { selectedImageData = data }
                                        }
                                    }
                                } label: {
                                    ZStack {
                                        Circle()
                                            .stroke(Color.white, lineWidth: 3)
                                            .frame(width: 72, height: 72)
                                        RoundedRectangle(cornerRadius: camera.isRecording ? 8 : 27, style: .continuous)
                                            .fill(captureMode == 1 ? Color(red: 1.0, green: 0.27, blue: 0.29) : Color.white)
                                            .frame(width: camera.isRecording ? 30 : 54, height: camera.isRecording ? 30 : 54)
                                            .animation(.easeInOut(duration: 0.18), value: camera.isRecording)
                                    }
                                }
                                .buttonStyle(.plain)
                                Spacer()
                                Button {
                                    if !camera.isRecording { camera.flipCamera() }
                                } label: {
                                    Image(systemName: "arrow.triangle.2.circlepath.camera")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.white)
                                        .frame(width: 48, height: 48)
                                        .background(Color.black.opacity(0.45), in: Circle())
                                }
                                .buttonStyle(.plain)
                            }
                            .padding(.horizontal, 24)
                            .padding(.bottom, 22)
                        }
                    }
                }
                .clipped()
                .onAppear { camera.start() }
                .onDisappear { camera.stop() }
                .onChange(of: selectedItem) { item in
                    guard let item else { return }
                    Task {
                        statusMessage = nil
                        selectedImageData = nil
                        selectedVideoData = nil
                        let isVid = item.supportedContentTypes.contains { $0.conforms(to: .movie) || $0.conforms(to: .video) }
                        if isVid {
                            if let movie = try? await item.loadTransferable(type: FluxPickedMovieFile.self),
                               let data = try? Data(contentsOf: movie.url) {
                                selectedVideoData = data
                            } else if let data = try? await item.loadTransferable(type: Data.self) {
                                selectedVideoData = data
                            }
                        } else if let data = try? await item.loadTransferable(type: Data.self) {
                            selectedImageData = data
                        }
                    }
                }

                // Bottom bar: Photo/Video tabs OR StoryEditor "Далее ->" bar
                if canPublish {
                    HStack {
                        TextField("Подпись к истории…", text: $caption)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .frame(height: 46)
                            .background(Color.white.opacity(0.10), in: Capsule())

                        Button {
                            showPublishSheet = true
                        } label: {
                            HStack(spacing: 6) {
                                Text("Далее")
                                    .font(.subheadline.weight(.semibold))
                                Image(systemName: "arrow.right")
                                    .font(.subheadline.weight(.semibold))
                            }
                            .foregroundStyle(.white)
                            .padding(.horizontal, 20)
                            .frame(height: 46)
                            .background(palette.primary, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.horizontal, 12)
                    .padding(.bottom, 8)
                } else {
                    HStack(spacing: 24) {
                        ForEach([(0, "Фото"), (1, "Видео")], id: \.0) { idx, label in
                            Button {
                                captureMode = idx
                            } label: {
                                Text(label)
                                    .font(.subheadline.weight(captureMode == idx ? .semibold : .regular))
                                    .foregroundStyle(captureMode == idx ? .white : .white.opacity(0.5))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 10)
                }
            }
            .padding(.horizontal, 8)
            .padding(.top, 8)
        }
        .sheet(isPresented: $showPublishSheet) {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("Поделиться историей")
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(.white)
                    Spacer()
                    Button { showPublishSheet = false } label: {
                        Image(systemName: "xmark")
                            .foregroundStyle(.white.opacity(0.7))
                    }
                }

                Text("Кто может видеть историю")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.white.opacity(0.6))

                ForEach([("everyone", "globe", "Все", "Любой пользователь"), ("contacts", "person.2.fill", "Контакты", "Только ваши контакты")], id: \.0) { id, icon, title, sub in
                    Button {
                        audience = id
                    } label: {
                        HStack(spacing: 12) {
                            Circle()
                                .fill(palette.primary.opacity(0.22))
                                .frame(width: 40, height: 40)
                                .overlay(Image(systemName: icon).foregroundStyle(palette.primary))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(title).font(.subheadline.weight(.medium)).foregroundStyle(.white)
                                Text(sub).font(.caption).foregroundStyle(.white.opacity(0.6))
                            }
                            Spacer()
                            Image(systemName: audience == id ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(audience == id ? palette.primary : .white.opacity(0.4))
                        }
                    }
                    .buttonStyle(.plain)
                }

                Divider().overlay(Color.white.opacity(0.12))

                HStack(spacing: 8) {
                    ForEach([6, 12, 24, 48], id: \.self) { hrs in
                        Button {
                            lifetimeHours = hrs
                        } label: {
                            Text("\(hrs) ч")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 40)
                                .background(lifetimeHours == hrs ? palette.primary : Color.white.opacity(0.10), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }

                if let statusMessage {
                    Text(statusMessage).font(.caption).foregroundStyle(.red)
                }

                Button(action: publishStory) {
                    HStack(spacing: 8) {
                        if isPublishing { ProgressView().tint(.white) }
                        Text(isPublishing ? "Публикация…" : "Опубликовать")
                            .font(.headline)
                    }
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 48)
                    .background(palette.primary, in: Capsule())
                }
                .disabled(isPublishing)
                .buttonStyle(.plain)
            }
            .padding(20)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .background(Color(red: 0.10, green: 0.11, blue: 0.13).ignoresSafeArea())
            .presentationDetents([.medium])
            .presentationDragIndicator(.visible)
        }
    }

    private var canPublish: Bool {
        selectedImageData != nil || selectedVideoData != nil
    }

    private func publishStory() {
        isPublishing = true
        statusMessage = nil
        maxClient.authError = nil
        Task {
            let ok: Bool
            if let vid = selectedVideoData {
                ok = await maxClient.postVideoStory(data: vid, caption: caption)
            } else if let img = selectedImageData {
                ok = await maxClient.postPhotoStory(data: img, caption: caption)
            } else {
                ok = false
            }
            isPublishing = false
            if ok {
                showPublishSheet = false
                dismiss()
            } else {
                statusMessage = maxClient.authError ?? "Не удалось опубликовать историю"
            }
        }
    }
}

struct FluxStoryViewerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let story: FluxStoryItem
    let palette: FluxPalette
    var storyIndex: Int = 0
    var totalStories: Int = 1
    var isOwnStory: Bool = false
    let onMarkViewed: () -> Void
    var onPrev: (() -> Void)? = nil
    var onNext: (() -> Void)? = nil
    var onDelete: (() -> Void)? = nil
    var onReact: ((String) -> Void)? = nil
    var onLoadStats: (() async -> FluxStoryStatsItem)? = nil
    var onEditCaption: ((String) async -> Bool)? = nil

    @State private var progress: CGFloat = 0.0
    @State private var videoPlayer: AVPlayer? = nil
    @State private var liked: Bool = false
    @State private var replyText: String = ""
    @State private var dragOffsetY: CGFloat = 0
    @State private var showStatsSheet: Bool = false
    @State private var showEditSheet: Bool = false
    @State private var liveCaption: String = ""

    var body: some View {
        VStack(spacing: 0) {
            // 9:16 Rounded Story Card (16pt corners) with vertical drag-down dismiss
            ZStack(alignment: .top) {
                Color(red: 0.06, green: 0.06, blue: 0.08)

                storyMediaContent
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                HStack(spacing: 0) {
                    Color.clear
                        .contentShape(Rectangle())
                        .onTapGesture {
                            if let onPrev { onPrev() }
                        }
                    Color.clear
                        .contentShape(Rectangle())
                        .onTapGesture {
                            if let onNext { onNext() } else { dismiss() }
                        }
                }
                .padding(.top, 96)

                // Top dark gradient scrim + 4pt pill progress bars + 36pt avatar header
                VStack(spacing: 10) {
                    HStack(spacing: 4) {
                        ForEach(0..<max(1, totalStories), id: \.self) { segIdx in
                            GeometryReader { geo in
                                let fillFraction: CGFloat = segIdx < storyIndex ? 1.0 : (segIdx == storyIndex ? min(max(progress, 0), 1) : 0.0)
                                ZStack(alignment: .leading) {
                                    Capsule().fill(Color.white.opacity(0.35))
                                    Capsule()
                                        .fill(Color.white)
                                        .frame(width: geo.size.width * fillFraction)
                                }
                            }
                            .frame(height: 4)
                        }
                    }
                    .frame(height: 4)

                    HStack(spacing: 10) {
                        FluxAvatarView(
                            urlString: story.authorAvatarUrl,
                            initials: String(story.authorName.prefix(1)).uppercased(),
                            size: 36,
                            palette: palette
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 5) {
                                Text(story.authorName)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.white)
                                FluxBadgeView(
                                    userId: story.chatId > 0 ? story.chatId : nil,
                                    displayName: story.authorName,
                                    size: 16,
                                    palette: palette
                                )
                            }
                            if story.createdAtSec > 0 {
                                Text(formatUnixTime(story.createdAtSec))
                                    .font(.caption2)
                                    .foregroundStyle(.white.opacity(0.72))
                            }
                        }
                        Spacer()
                        if isOwnStory, onEditCaption != nil {
                            Button {
                                videoPlayer?.pause()
                                showEditSheet = true
                            } label: {
                                Image(systemName: "pencil")
                                    .font(.subheadline)
                                    .foregroundStyle(.white)
                                    .frame(width: 36, height: 36)
                                    .background(Color.black.opacity(0.42), in: Circle())
                            }
                        }
                        if let onDelete {
                            Button {
                                onDelete()
                                dismiss()
                            } label: {
                                Image(systemName: "trash")
                                    .font(.subheadline)
                                    .foregroundStyle(.white)
                                    .frame(width: 36, height: 36)
                                    .background(Color.black.opacity(0.42), in: Circle())
                            }
                        }
                        Button { dismiss() } label: {
                            Image(systemName: "xmark")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(width: 36, height: 36)
                                .background(Color.black.opacity(0.42), in: Circle())
                        }
                    }
                }
                .padding(.horizontal, 14)
                .padding(.top, 12)
                .padding(.bottom, 22)
                .background(
                    LinearGradient(
                        colors: [Color.black.opacity(0.84), Color.black.opacity(0.48), .clear],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )

                // Caption overlay at bottom of 9:16 card
                let shownCaption = liveCaption.isEmpty ? story.caption : liveCaption
                if !shownCaption.isEmpty {
                    VStack {
                        Spacer()
                        Text(shownCaption)
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(.white)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 14)
                            .frame(maxWidth: .infinity)
                            .background(
                                LinearGradient(
                                    colors: [.clear, Color.black.opacity(0.78)],
                                    startPoint: .top,
                                    endPoint: .bottom
                                )
                            )
                    }
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .padding(.horizontal, 4)
            .padding(.top, 4)
            .offset(y: dragOffsetY)
            .scaleEffect(max(0.86, 1.0 - dragOffsetY / 1600.0))
            .gesture(
                DragGesture()
                    .onChanged { val in
                        if val.translation.height > 0 { dragOffsetY = val.translation.height }
                    }
                    .onEnded { val in
                        if val.translation.height > 140 {
                            dismiss()
                        } else {
                            withAnimation(.spring()) { dragOffsetY = 0 }
                        }
                    }
            )

            // Bottom Bar below 9:16 card: Own StoryStatsBar OR Reply Pill + Heart
            Group {
                if isOwnStory, onLoadStats != nil {
                    HStack(spacing: 10) {
                        Button {
                            videoPlayer?.pause()
                            showStatsSheet = true
                        } label: {
                            Label("Просмотры", systemImage: "eye.fill")
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 46)
                                .background(palette.primary.opacity(0.24), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                        .buttonStyle(.plain)

                        Button {
                            videoPlayer?.pause()
                            showStatsSheet = true
                        } label: {
                            Label("Реакции", systemImage: "heart.fill")
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 46)
                                .background(palette.primary.opacity(0.24), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                } else {
                    HStack(spacing: 10) {
                        TextField("Ответить…", text: $replyText)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 16)
                            .frame(height: 46)
                            .background(Color.white.opacity(0.11), in: Capsule())

                        Button {
                            liked.toggle()
                            let gen = UIImpactFeedbackGenerator(style: .medium)
                            gen.impactOccurred()
                            onReact?(liked ? "❤️" : "")
                        } label: {
                            Image(systemName: liked ? "heart.fill" : "heart")
                                .font(.system(size: 20, weight: .medium))
                                .foregroundStyle(liked ? Color(red: 1.0, green: 0.30, blue: 0.40) : .white)
                                .frame(width: 46, height: 46)
                                .background(liked ? Color(red: 1.0, green: 0.30, blue: 0.40).opacity(0.22) : Color.white.opacity(0.11), in: Circle())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(Color(red: 0.06, green: 0.06, blue: 0.08))
        }
        .background(Color.black.ignoresSafeArea())
        .id(story.id)
        .onAppear {
            liked = false
            replyText = ""
            liveCaption = story.caption
            startStoryPlayback()
        }
        .onChange(of: story.id) { _ in
            liked = false
            replyText = ""
            liveCaption = story.caption
            startStoryPlayback()
        }
        .onDisappear {
            videoPlayer?.pause()
            videoPlayer = nil
        }
        .sheet(isPresented: $showStatsSheet, onDismiss: { videoPlayer?.play() }) {
            if let onLoadStats {
                FluxStoryStatsSheet(
                    storyId: story.id,
                    palette: palette,
                    onLoadStats: onLoadStats
                )
                .presentationDetents([.medium, .large])
            }
        }
        .sheet(isPresented: $showEditSheet, onDismiss: { videoPlayer?.play() }) {
            if let onEditCaption {
                FluxEditStorySheet(
                    initialCaption: liveCaption.isEmpty ? story.caption : liveCaption,
                    palette: palette,
                    onSave: { updated in
                        let ok = await onEditCaption(updated)
                        if ok { liveCaption = updated }
                        return ok
                    }
                )
                .presentationDetents([.medium])
            }
        }
    }

    private func startStoryPlayback() {
        onMarkViewed()
        videoPlayer?.pause()
        videoPlayer = nil
        progress = 0.0
        if story.isVideo {
            if let local = story.localPath, FileManager.default.fileExists(atPath: local) {
                let player = AVPlayer(url: URL(fileURLWithPath: local))
                videoPlayer = player
                player.play()
            } else if let remote = story.mediaUrl, !remote.isEmpty {
                Task {
                    if let cached = await FluxMediaSession.shared.downloadToCacheFile(
                        urlString: remote,
                        cacheKey: "story_\(story.id)",
                        fileExtension: "mp4"
                    ) {
                        await MainActor.run {
                            let player = AVPlayer(url: cached)
                            self.videoPlayer = player
                            player.play()
                        }
                    } else if let url = URL(string: remote) {
                        await MainActor.run {
                            let player = AVPlayer(url: url)
                            self.videoPlayer = player
                            player.play()
                        }
                    }
                }
            }
        }
        let duration = story.isVideo ? 15.0 : 7.0
        withAnimation(.linear(duration: duration)) {
            progress = 1.0
        }
    }

    @ViewBuilder
    private var storyMediaContent: some View {
        if story.isVideo, let player = videoPlayer {
            VideoPlayer(player: player)
                .ignoresSafeArea()
        } else if story.isVideo {
            ProgressView().tint(.white)
        } else if (story.localPath != nil && !(story.localPath?.isEmpty ?? true)) || (story.mediaUrl != nil && !(story.mediaUrl?.isEmpty ?? true)) {
            FluxRemoteImageView(
                urlString: story.mediaUrl,
                localPath: story.localPath,
                contentMode: .fit,
                placeholderColor: .black
            )
        } else {
            Image(systemName: "sparkles")
                .font(.system(size: 56))
                .foregroundStyle(.white.opacity(0.75))
        }
    }
}

// MARK: - Rich AttributedString Formatter for iOS MessageBubble

func fluxFormatAttributedText(
    text: String,
    entities: [FluxTextEntityItem],
    isOutgoing: Bool,
    fontSize: CGFloat = 16,
    revealedSpoilers: Bool = false
) -> AttributedString {
    let baseFont = Font.system(size: fontSize)
    var effectiveText = text
    var effectiveEntities = entities

    // Fallback: if message arrived with raw markdown markers and no parsed entities, parse cleanly on iOS too.
    if effectiveEntities.isEmpty && !text.isEmpty && FluxGifProtocol.shared.extractGifUrl(text: text) == nil {
        let parsed = MaxMappers.shared.parseMarkdownEntities(rawText: text)
        if let clean = parsed.first as? String,
           let rawList = parsed.second as? [MaxTextEntity],
           !rawList.isEmpty {
            effectiveText = clean
            effectiveEntities = rawList.map { e in
                let k: FluxTextEntityKind
                switch e.kind {
                case .bold: k = .bold
                case .italic: k = .italic
                case .underline: k = .underline
                case .strikethrough: k = .strikethrough
                case .code: k = .code
                case .spoiler: k = .spoiler
                case .url: k = .url
                case .animoji: k = .animoji
                default: k = .bold
                }
                return FluxTextEntityItem(offset: Int(e.offset), length: Int(e.length), kind: k, url: e.url, entityId: e.entityId)
            }
        }
    }

    var attr = AttributedString(effectiveText)
    attr.font = baseFont
    guard !effectiveEntities.isEmpty else { return attr }

    let utf16 = effectiveText.utf16
    let totalCount = utf16.count
    guard totalCount > 0 else { return attr }

    // Collect all boundary offsets so overlapping styles (e.g. Bold + Italic + Underline) combine cleanly.
    var boundaries = Set<Int>([0, totalCount])
    for entity in effectiveEntities {
        let s = max(0, min(entity.offset, totalCount))
        let e = max(s, min(entity.offset + entity.length, totalCount))
        if e > s {
            boundaries.insert(s)
            boundaries.insert(e)
        }
    }
    let sortedBounds = boundaries.sorted()

    for idx in 0..<(sortedBounds.count - 1) {
        let segStart = sortedBounds[idx]
        let segEnd = sortedBounds[idx + 1]
        guard segEnd > segStart else { continue }

        let active = effectiveEntities.filter { entity in
            let s = max(0, min(entity.offset, totalCount))
            let e = max(s, min(entity.offset + entity.length, totalCount))
            return s <= segStart && e >= segEnd
        }
        guard !active.isEmpty else { continue }

        guard let startIdx = utf16.index(utf16.startIndex, offsetBy: segStart, limitedBy: utf16.endIndex),
              let endIdx = utf16.index(utf16.startIndex, offsetBy: segEnd, limitedBy: utf16.endIndex),
              let strStart = String.Index(startIdx, within: effectiveText),
              let strEnd = String.Index(endIdx, within: effectiveText),
              let attrStart = AttributedString.Index(strStart, within: attr),
              let attrEnd = AttributedString.Index(strEnd, within: attr) else {
            continue
        }

        let range = attrStart..<attrEnd
        let isBold = active.contains { $0.kind == .bold }
        let isItalic = active.contains { $0.kind == .italic }
        let isUnderline = active.contains { $0.kind == .underline }
        let isStrike = active.contains { $0.kind == .strikethrough }
        let isCode = active.contains { $0.kind == .code }
        let isSpoiler = active.contains { $0.kind == .spoiler }
        let urlEntity = active.first { $0.kind == .url }

        var segFont = Font.system(
            size: isCode ? max(12, fontSize - 1) : fontSize,
            weight: isBold ? .bold : .regular,
            design: isCode ? .monospaced : .default
        )
        if isItalic {
            segFont = segFont.italic()
        }
        attr[range].font = segFont

        if isUnderline || urlEntity != nil {
            attr[range].underlineStyle = .single
        }
        if isStrike {
            attr[range].strikethroughStyle = .single
        }
        if isCode {
            attr[range].backgroundColor = isOutgoing ? Color.white.opacity(0.18) : Color.primary.opacity(0.08)
        }
        if isSpoiler {
            if revealedSpoilers {
                attr[range].backgroundColor = isOutgoing ? Color.white.opacity(0.16) : Color.primary.opacity(0.09)
            } else {
                // True spoiler mask until tapped: hide glyph ink inside a solid tinted bar
                attr[range].foregroundColor = .clear
                attr[range].backgroundColor = isOutgoing ? Color.white.opacity(0.45) : Color.secondary.opacity(0.45)
            }
        }
        if let urlEntity {
            let rawUrl = urlEntity.url.isEmpty ? String(effectiveText[strStart..<strEnd]) : urlEntity.url
            if let url = URL(string: rawUrl) {
                attr[range].link = url
            }
        }
    }
    return attr
}

// MARK: - Built-In In-App Notification Banner (Replaces Raw System Alerts/Toasts)

enum FluxInAppBannerTone: Equatable {
    case success
    case error
    case warning
    case info

    static func infer(from text: String) -> FluxInAppBannerTone {
        let low = text.lowercased()
        if low.contains("ошибк") ||
            low.contains("отклонил") ||
            low.contains("не удалось") ||
            low.contains("не найден") ||
            low.contains("нет подключения") ||
            low.contains("прервано") ||
            low.contains("ограничил") ||
            low.contains("сбой") ||
            low.contains("неверн") ||
            low.contains("failed") ||
            low.contains("error") ||
            low.contains("denied") ||
            low.contains("forbidden") {
            return .error
        }
        if low.contains("удерживайте") ||
            low.contains("слишком") ||
            low.contains("разрешите") ||
            low.contains("доступ") ||
            low.contains("отмен") ||
            low.contains("лимит") ||
            low.contains("подождите") {
            return .warning
        }
        if low.contains("опубликована") ||
            low.contains("сохранен") ||
            low.contains("скопирован") ||
            low.contains("подтвержд") ||
            low.contains("успешн") ||
            low.contains("подписались") ||
            low.contains("отправлен") ||
            low.contains("обновлен") ||
            low.contains("удален") ||
            low.contains("создан") ||
            low.contains("готово") ||
            low.contains("saved") ||
            low.contains("copied") {
            return .success
        }
        return .info
    }

    var defaultTitle: String {
        switch self {
        case .success: return "Готово"
        case .error: return "Ошибка"
        case .warning: return "Внимание"
        case .info: return "Flux"
        }
    }

    var symbolName: String {
        switch self {
        case .success: return "checkmark.circle.fill"
        case .error: return "xmark.octagon.fill"
        case .warning: return "exclamationmark.triangle.fill"
        case .info: return "bell.badge.fill"
        }
    }

    var durationSec: Double {
        switch self {
        case .error: return 4.6
        case .warning: return 3.6
        case .success: return 2.9
        case .info: return 2.8
        }
    }
}

struct FluxInAppBannerItem: Identifiable, Equatable {
    let id = UUID()
    let title: String
    let message: String
    let tone: FluxInAppBannerTone
}

struct FluxInAppBannerOverlay: View {
    let banner: FluxInAppBannerItem?
    let palette: FluxPalette
    let onDismiss: () -> Void

    @State private var dragOffsetY: CGFloat = 0

    private func accentColor(for tone: FluxInAppBannerTone) -> Color {
        switch tone {
        case .success: return Color(red: 0.16, green: 0.72, blue: 0.44)
        case .error: return Color(red: 0.90, green: 0.28, blue: 0.30)
        case .warning: return Color(red: 0.93, green: 0.62, blue: 0.14)
        case .info: return palette.primary
        }
    }

    var body: some View {
        VStack {
            if let item = banner {
                let accent = accentColor(for: item.tone)
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(accent.opacity(0.18))
                            .frame(width: 36, height: 36)
                        Image(systemName: item.tone.symbolName)
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(accent)
                    }

                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.title)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(accent)
                            .lineLimit(1)
                        Text(item.message)
                            .font(.subheadline)
                            .foregroundStyle(.primary)
                            .lineLimit(3)
                            .fixedSize(horizontal: false, vertical: true)
                    }

                    Spacer(minLength: 4)

                    Button {
                        withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) {
                            onDismiss()
                        }
                    } label: {
                        Image(systemName: "xmark")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.secondary)
                            .frame(width: 36, height: 36)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Закрыть уведомление")
                }
                .padding(.leading, 14)
                .padding(.trailing, 8)
                .padding(.vertical, 11)
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .strokeBorder(
                            LinearGradient(
                                colors: [accent.opacity(0.55), Color.white.opacity(0.22)],
                                startPoint: .leading,
                                endPoint: .trailing
                            ),
                            lineWidth: 1
                        )
                )
                .shadow(color: Color.black.opacity(0.18), radius: 14, x: 0, y: 8)
                .frame(maxWidth: 500)
                .padding(.horizontal, 14)
                .padding(.top, 8)
                .offset(y: dragOffsetY)
                .gesture(
                    DragGesture(minimumDistance: 8)
                        .onChanged { value in
                            dragOffsetY = min(14, value.translation.height)
                        }
                        .onEnded { value in
                            if value.translation.height < -28 {
                                withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
                                    onDismiss()
                                }
                            }
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                                dragOffsetY = 0
                            }
                        }
                )
                .onTapGesture {
                    withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
                        onDismiss()
                    }
                }
                .transition(.move(edge: .top).combined(with: .opacity).combined(with: .scale(scale: 0.94)))
                .id(item.id)
            }
            Spacer(minLength: 0)
        }
        .animation(.spring(response: 0.38, dampingFraction: 0.78), value: banner)
    }
}

