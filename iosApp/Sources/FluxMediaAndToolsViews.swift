import SwiftUI
import UIKit
import MapKit
import CoreLocation
import AVFoundation
import AVKit
import Compression
import ImageIO

// =============================================================================
// 1. Animated Lottie / TGS Sticker Player (Zero-Dependency Native SwiftUI)
// =============================================================================

private final class FluxLottieCache {
    static let shared = FluxLottieCache()
    private let memory = NSCache<NSString, FluxParsedLottie>()

    private var diskDir: URL {
        let base = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        let dir = base.appendingPathComponent("flux_lottie_stickers", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    func load(urlString: String) async -> FluxParsedLottie? {
        if let cached = memory.object(forKey: urlString as NSString) {
            return cached
        }
        let hashKey = String(urlString.hashValue)
        let cacheFile = diskDir.appendingPathComponent("\(hashKey).json")
        if let localData = try? Data(contentsOf: cacheFile),
           let parsed = FluxParsedLottie.parse(jsonData: localData) {
            memory.setObject(parsed, forKey: urlString as NSString)
            return parsed
        }
        guard let url = URL(string: urlString) else { return nil }
        do {
            let (rawData, _) = try await FluxMediaSession.shared.session.data(from: url)
            guard !rawData.isEmpty else { return nil }
            let jsonData: Data
            if rawData.count >= 2 && rawData[0] == 0x1F && rawData[1] == 0x8B {
                guard let inflated = Self.gunzip(rawData) else { return nil }
                jsonData = inflated
            } else {
                jsonData = rawData
            }
            if let parsed = FluxParsedLottie.parse(jsonData: jsonData) {
                try? jsonData.write(to: cacheFile)
                memory.setObject(parsed, forKey: urlString as NSString)
                return parsed
            }
        } catch {}
        return nil
    }

    private static func gunzip(_ data: Data) -> Data? {
        guard data.count > 18, data[0] == 0x1F, data[1] == 0x8B, data[2] == 0x08 else { return nil }
        let flags = data[3]
        var offset = 10
        if (flags & 0x04) != 0 {
            guard offset + 2 <= data.count else { return nil }
            let xlen = Int(data[offset]) | (Int(data[offset + 1]) << 8)
            offset += 2 + xlen
        }
        if (flags & 0x08) != 0 {
            while offset < data.count && data[offset] != 0 { offset += 1 }
            offset += 1
        }
        if (flags & 0x10) != 0 {
            while offset < data.count && data[offset] != 0 { offset += 1 }
            offset += 1
        }
        if (flags & 0x02) != 0 {
            offset += 2
        }
        guard offset < data.count - 8 else { return nil }
        let deflateSlice = data.subdata(in: offset..<(data.count - 8))
        let dstCapacity = max(65_536, min(4_194_304, data.count * 24))
        let dstBuffer = UnsafeMutablePointer<UInt8>.allocate(capacity: dstCapacity)
        defer { dstBuffer.deallocate() }
        let decodedSize = deflateSlice.withUnsafeBytes { srcRaw -> Int in
            guard let srcPtr = srcRaw.bindMemory(to: UInt8.self).baseAddress else { return 0 }
            return compression_decode_buffer(dstBuffer, dstCapacity, srcPtr, deflateSlice.count, nil, COMPRESSION_ZLIB)
        }
        guard decodedSize > 0 else { return nil }
        return Data(bytes: dstBuffer, count: decodedSize)
    }
}

private final class FluxParsedLottie: NSObject {
    let width: Double
    let height: Double
    let ip: Double
    let op: Double
    let fr: Double
    let layers: [Layer]

    struct KeyframeVec {
        let time: Double
        let values: [Double]
    }

    struct AnimProp {
        let staticValues: [Double]
        let keyframes: [KeyframeVec]

        func value(at frame: Double) -> [Double] {
            if keyframes.isEmpty { return staticValues }
            if frame <= keyframes[0].time { return keyframes[0].values }
            if frame >= keyframes[keyframes.count - 1].time { return keyframes[keyframes.count - 1].values }
            for i in 0..<(keyframes.count - 1) {
                let a = keyframes[i]
                let b = keyframes[i + 1]
                if frame >= a.time && frame <= b.time {
                    let span = max(0.0001, b.time - a.time)
                    let t = (frame - a.time) / span
                    let n = min(a.values.count, b.values.count)
                    return (0..<n).map { idx in a.values[idx] + (b.values[idx] - a.values[idx]) * t }
                }
            }
            return keyframes.last?.values ?? staticValues
        }
    }

    struct ShapePath {
        let vertices: [CGPoint]
        let inTangents: [CGPoint]
        let outTangents: [CGPoint]
        let closed: Bool
    }

    struct ShapeItem {
        enum Kind {
            case path(ShapePath)
            case ellipse(pos: CGPoint, size: CGSize)
            case rect(pos: CGPoint, size: CGSize, radius: CGFloat)
        }
        let kind: Kind
        let fillColor: Color?
        let strokeColor: Color?
        let strokeWidth: CGFloat
    }

    struct Layer {
        let ip: Double
        let op: Double
        let position: AnimProp
        let anchor: AnimProp
        let scale: AnimProp
        let rotation: AnimProp
        let opacity: AnimProp
        let shapes: [ShapeItem]
    }

    init(width: Double, height: Double, ip: Double, op: Double, fr: Double, layers: [Layer]) {
        self.width = width
        self.height = height
        self.ip = ip
        self.op = op
        self.fr = fr
        self.layers = layers
    }

    static func parse(jsonData: Data) -> FluxParsedLottie? {
        guard let root = try? JSONSerialization.jsonObject(with: jsonData) as? [String: Any] else { return nil }
        let w = (root["w"] as? NSNumber)?.doubleValue ?? 512
        let h = (root["h"] as? NSNumber)?.doubleValue ?? 512
        let ip = (root["ip"] as? NSNumber)?.doubleValue ?? 0
        let op = (root["op"] as? NSNumber)?.doubleValue ?? 60
        let fr = max(1.0, (root["fr"] as? NSNumber)?.doubleValue ?? 30)
        let rawLayers = (root["layers"] as? [[String: Any]]) ?? []
        var parsedLayers: [Layer] = []
        for l in rawLayers.reversed() {
            let lIp = (l["ip"] as? NSNumber)?.doubleValue ?? ip
            let lOp = (l["op"] as? NSNumber)?.doubleValue ?? op
            let ks = (l["ks"] as? [String: Any]) ?? [:]
            let pos = parseAnimProp(ks["p"], fallback: [w / 2, h / 2])
            let anc = parseAnimProp(ks["a"], fallback: [0, 0])
            let scl = parseAnimProp(ks["s"], fallback: [100, 100])
            let rot = parseAnimProp(ks["r"], fallback: [0])
            let opa = parseAnimProp(ks["o"], fallback: [100])
            var shapes: [ShapeItem] = []
            if let rawShapes = l["shapes"] as? [[String: Any]] {
                extractShapes(from: rawShapes, into: &shapes)
            }
            if !shapes.isEmpty {
                parsedLayers.append(Layer(ip: lIp, op: lOp, position: pos, anchor: anc, scale: scl, rotation: rot, opacity: opa, shapes: shapes))
            }
        }
        guard !parsedLayers.isEmpty else { return nil }
        return FluxParsedLottie(width: w, height: h, ip: ip, op: op, fr: fr, layers: parsedLayers)
    }

    private static func parseDoubleArray(_ raw: Any?) -> [Double] {
        if let arr = raw as? [NSNumber] { return arr.map { $0.doubleValue } }
        if let num = raw as? NSNumber { return [num.doubleValue] }
        return []
    }

    private static func parseAnimProp(_ raw: Any?, fallback: [Double]) -> AnimProp {
        guard let dict = raw as? [String: Any] else {
            return AnimProp(staticValues: fallback, keyframes: [])
        }
        let animated = ((dict["a"] as? NSNumber)?.intValue ?? 0) == 1
        if animated, let kArr = dict["k"] as? [[String: Any]] {
            var kfs: [KeyframeVec] = []
            for kf in kArr {
                let t = (kf["t"] as? NSNumber)?.doubleValue ?? 0
                let vals = parseDoubleArray(kf["s"])
                if !vals.isEmpty {
                    kfs.append(KeyframeVec(time: t, values: vals))
                }
            }
            if !kfs.isEmpty {
                return AnimProp(staticValues: kfs[0].values, keyframes: kfs)
            }
        }
        let vals = parseDoubleArray(dict["k"])
        return AnimProp(staticValues: vals.isEmpty ? fallback : vals, keyframes: [])
    }

    private static func parseColor(_ raw: Any?) -> Color? {
        guard let dict = raw as? [String: Any] else { return nil }
        var vals = parseDoubleArray(dict["k"])
        if vals.isEmpty, let kArr = dict["k"] as? [[String: Any]], let first = kArr.first {
            vals = parseDoubleArray(first["s"])
        }
        guard vals.count >= 3 else { return nil }
        let r = vals[0] > 1.0 ? vals[0] / 255.0 : vals[0]
        let g = vals[1] > 1.0 ? vals[1] / 255.0 : vals[1]
        let b = vals[2] > 1.0 ? vals[2] / 255.0 : vals[2]
        let a = vals.count >= 4 ? (vals[3] > 1.0 ? vals[3] / 255.0 : vals[3]) : 1.0
        return Color(red: r, green: g, blue: b, opacity: a)
    }

    private static func extractShapes(from items: [[String: Any]], into out: inout [ShapeItem]) {
        var fill: Color? = nil
        var stroke: Color? = nil
        var strokeWidth: CGFloat = 2
        var geoms: [ShapeItem.Kind] = []

        for item in items {
            let ty = (item["ty"] as? String) ?? ""
            if ty == "gr", let nested = item["it"] as? [[String: Any]] {
                extractShapes(from: nested, into: &out)
            } else if ty == "fl" {
                fill = parseColor(item["c"])
            } else if ty == "st" {
                stroke = parseColor(item["c"])
                let wVals = parseAnimProp(item["w"], fallback: [2]).staticValues
                strokeWidth = CGFloat(wVals.first ?? 2)
            } else if ty == "sh", let ks = item["ks"] as? [String: Any] {
                var shapeDict = ks["k"] as? [String: Any]
                if shapeDict == nil, let kArr = ks["k"] as? [[String: Any]] {
                    shapeDict = (kArr.first?["s"] as? [[String: Any]])?.first
                }
                if let sd = shapeDict, let rawV = sd["v"] as? [[NSNumber]], !rawV.isEmpty {
                    let verts = rawV.map { CGPoint(x: $0[0].doubleValue, y: $0[1].doubleValue) }
                    let rawIn = (sd["i"] as? [[NSNumber]]) ?? []
                    let rawOut = (sd["o"] as? [[NSNumber]]) ?? []
                    let inT = rawIn.map { CGPoint(x: $0[0].doubleValue, y: $0[1].doubleValue) }
                    let outT = rawOut.map { CGPoint(x: $0[0].doubleValue, y: $0[1].doubleValue) }
                    let closed = (sd["c"] as? Bool) ?? true
                    geoms.append(.path(ShapePath(vertices: verts, inTangents: inT, outTangents: outT, closed: closed)))
                }
            } else if ty == "el" {
                let p = parseAnimProp(item["p"], fallback: [0, 0]).staticValues
                let s = parseAnimProp(item["s"], fallback: [40, 40]).staticValues
                if p.count >= 2 && s.count >= 2 {
                    geoms.append(.ellipse(pos: CGPoint(x: p[0], y: p[1]), size: CGSize(width: s[0], height: s[1])))
                }
            } else if ty == "rc" {
                let p = parseAnimProp(item["p"], fallback: [0, 0]).staticValues
                let s = parseAnimProp(item["s"], fallback: [40, 40]).staticValues
                let r = parseAnimProp(item["r"], fallback: [0]).staticValues.first ?? 0
                if p.count >= 2 && s.count >= 2 {
                    geoms.append(.rect(pos: CGPoint(x: p[0], y: p[1]), size: CGSize(width: s[0], height: s[1]), radius: CGFloat(r)))
                }
            }
        }
        for g in geoms {
            out.append(ShapeItem(kind: g, fillColor: fill, strokeColor: stroke, strokeWidth: strokeWidth))
        }
    }
}

private final class FluxDecodedAnimatedRaster: NSObject {
    let frames: [UIImage]
    let cumulativeTimes: [Double]
    let totalDuration: Double

    init(frames: [UIImage], durations: [Double]) {
        self.frames = frames
        var acc: [Double] = []
        var total = 0.0
        for d in durations {
            total += max(0.03, d)
            acc.append(total)
        }
        self.cumulativeTimes = acc
        self.totalDuration = max(0.1, total)
    }

    func frame(at elapsed: Double) -> UIImage {
        guard frames.count > 1 else { return frames.first ?? UIImage() }
        let t = elapsed.truncatingRemainder(dividingBy: totalDuration)
        for (idx, end) in cumulativeTimes.enumerated() where t <= end {
            return frames[idx]
        }
        return frames.last ?? UIImage()
    }
}

private final class FluxAnimatedRasterCache {
    static let shared = FluxAnimatedRasterCache()
    private let memory = NSCache<NSString, FluxDecodedAnimatedRaster>()

    init() {
        memory.countLimit = 48
    }

    func load(urlString: String) async -> FluxDecodedAnimatedRaster? {
        if let hit = memory.object(forKey: urlString as NSString) {
            return hit
        }
        guard let url = URL(string: urlString) else { return nil }
        do {
            let (data, _) = try await FluxMediaSession.shared.session.data(from: url)
            guard !data.isEmpty,
                  let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
            let count = CGImageSourceGetCount(source)
            guard count > 1 else { return nil }
            let maxFrames = min(count, 90)
            var images: [UIImage] = []
            var durations: [Double] = []
            images.reserveCapacity(maxFrames)
            durations.reserveCapacity(maxFrames)

            let thumbOpts: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceThumbnailMaxPixelSize: 320,
                kCGImageSourceCreateThumbnailWithTransform: true
            ]

            for i in 0..<maxFrames {
                let cgImg = CGImageSourceCreateThumbnailAtIndex(source, i, thumbOpts as CFDictionary)
                    ?? CGImageSourceCreateImageAtIndex(source, i, nil)
                guard let cgImg else { continue }
                images.append(UIImage(cgImage: cgImg))
                durations.append(Self.frameDelay(source: source, index: i))
            }
            guard images.count > 1 else { return nil }
            let decoded = FluxDecodedAnimatedRaster(frames: images, durations: durations)
            memory.setObject(decoded, forKey: urlString as NSString)
            return decoded
        } catch {
            return nil
        }
    }

    private static func frameDelay(source: CGImageSource, index: Int) -> Double {
        guard let props = CGImageSourceCopyPropertiesAtIndex(source, index, nil) as? [CFString: Any] else {
            return 0.08
        }
        if let webp = props[kCGImagePropertyWebPDictionary] as? [CFString: Any] {
            if let d = webp[kCGImagePropertyWebPUnclampedDelayTime] as? Double, d > 0.01 { return d }
            if let d = webp[kCGImagePropertyWebPDelayTime] as? Double, d > 0.01 { return d }
        }
        if let gif = props[kCGImagePropertyGIFDictionary] as? [CFString: Any] {
            if let d = gif[kCGImagePropertyGIFUnclampedDelayTime] as? Double, d > 0.01 { return d }
            if let d = gif[kCGImagePropertyGIFDelayTime] as? Double, d > 0.01 { return d }
        }
        return 0.08
    }
}

struct FluxLottieTgsStickerView: View {
    let lottieUrl: String?
    let fallbackImageUrl: String?
    let emoji: String
    let size: CGFloat

    @State private var parsed: FluxParsedLottie? = nil
    @State private var animatedRaster: FluxDecodedAnimatedRaster? = nil
    @State private var appearNonce: Int = 0
    @State private var startDate: Date = Date()
    @State private var isPlaying: Bool = true
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false

    private var candidateLottieUrl: String? {
        if let l = lottieUrl, !l.isEmpty {
            let low = l.lowercased()
            if low.hasSuffix(".tgs") || low.hasSuffix(".json") || low.contains("lottie") {
                return l
            }
        }
        if let u = fallbackImageUrl {
            let low = u.lowercased()
            if low.hasSuffix(".tgs") || low.hasSuffix(".json") || low.contains("lottie") {
                return u
            }
        }
        return nil
    }

    private var candidateRasterUrl: String? {
        if let u = fallbackImageUrl, u.hasPrefix("http") {
            let low = u.lowercased()
            if !low.hasSuffix(".tgs") && !low.hasSuffix(".json") {
                return u
            }
        }
        if let l = lottieUrl, l.hasPrefix("http") {
            let low = l.lowercased()
            if !low.hasSuffix(".tgs") && !low.hasSuffix(".json") && !low.contains("lottie") {
                return l
            }
        }
        return nil
    }

    var body: some View {
        ZStack {
            if let doc = parsed {
                TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: !isPlaying || ultraOptimization)) { timeline in
                    Canvas { ctx, canvasSize in
                        let duration = max(0.2, (doc.op - doc.ip) / doc.fr)
                        let rawElapsed = ultraOptimization ? 0 : max(0, timeline.date.timeIntervalSince(startDate))
                        let elapsed = rawElapsed.truncatingRemainder(dividingBy: duration)
                        let frame = doc.ip + (elapsed / duration) * (doc.op - doc.ip)
                        let scaleX = canvasSize.width / max(1, doc.width)
                        let scaleY = canvasSize.height / max(1, doc.height)
                        let fit = min(scaleX, scaleY)
                        let offsetX = (canvasSize.width - doc.width * fit) / 2
                        let offsetY = (canvasSize.height - doc.height * fit) / 2

                        for layer in doc.layers {
                            guard frame >= layer.ip && frame <= layer.op else { continue }
                            let p = layer.position.value(at: frame)
                            let a = layer.anchor.value(at: frame)
                            let s = layer.scale.value(at: frame)
                            let r = layer.rotation.value(at: frame).first ?? 0
                            let o = (layer.opacity.value(at: frame).first ?? 100) / 100.0
                            guard o > 0.01 else { continue }

                            var layerCtx = ctx
                            layerCtx.opacity = max(0, min(1, o))
                            layerCtx.translateBy(x: offsetX + (p.first ?? 0) * fit, y: offsetY + (p.count > 1 ? p[1] : 0) * fit)
                            layerCtx.rotate(by: Angle(degrees: r))
                            let sx = (s.first ?? 100) / 100.0
                            let sy = (s.count > 1 ? s[1] : 100) / 100.0
                            layerCtx.scaleBy(x: sx * fit, y: sy * fit)
                            layerCtx.translateBy(x: -(a.first ?? 0), y: -(a.count > 1 ? a[1] : 0))

                            for shape in layer.shapes {
                                let path = buildPath(shape.kind)
                                if let fill = shape.fillColor {
                                    layerCtx.fill(path, with: .color(fill))
                                }
                                if let stroke = shape.strokeColor {
                                    layerCtx.stroke(path, with: .color(stroke), lineWidth: max(1, shape.strokeWidth))
                                }
                            }
                        }
                    }
                }
                .id("lottie_\(candidateLottieUrl ?? "")_\(appearNonce)")
                .frame(width: size, height: size)
            } else if let anim = animatedRaster {
                TimelineView(.animation(minimumInterval: 1.0 / 24.0, paused: !isPlaying || ultraOptimization)) { timeline in
                    let elapsed = ultraOptimization ? 0 : max(0, timeline.date.timeIntervalSince(startDate))
                    Image(uiImage: anim.frame(at: elapsed))
                        .resizable()
                        .scaledToFit()
                        .frame(width: size, height: size)
                }
                .id("raster_\(candidateRasterUrl ?? "")_\(appearNonce)")
            } else if let img = candidateRasterUrl {
                FluxRemoteImageView(urlString: img, contentMode: .fit, placeholderColor: .clear)
                    .frame(width: size, height: size)
            } else {
                Text(emoji.isEmpty ? "🙂" : emoji)
                    .font(.system(size: size * 0.56))
                    .frame(width: size, height: size)
            }
        }
        .onAppear {
            startDate = Date()
            isPlaying = true
            appearNonce &+= 1
        }
        .onDisappear {
            isPlaying = false
        }
        .task(id: "\(candidateLottieUrl ?? "")|\(candidateRasterUrl ?? "")|\(appearNonce)") {
            if let lUrl = candidateLottieUrl, parsed == nil {
                let loaded = await FluxLottieCache.shared.load(urlString: lUrl)
                if !Task.isCancelled, let loaded {
                    parsed = loaded
                    startDate = Date()
                    return
                }
            }
            if parsed == nil, let rUrl = candidateRasterUrl, animatedRaster == nil {
                let loadedRaster = await FluxAnimatedRasterCache.shared.load(urlString: rUrl)
                if !Task.isCancelled, let loadedRaster {
                    animatedRaster = loadedRaster
                    startDate = Date()
                }
            }
        }
    }

    private func buildPath(_ kind: FluxParsedLottie.ShapeItem.Kind) -> Path {
        var path = Path()
        switch kind {
        case .ellipse(let pos, let sz):
            path.addEllipse(in: CGRect(x: pos.x - sz.width / 2, y: pos.y - sz.height / 2, width: sz.width, height: sz.height))
        case .rect(let pos, let sz, let radius):
            let rect = CGRect(x: pos.x - sz.width / 2, y: pos.y - sz.height / 2, width: sz.width, height: sz.height)
            path.addRoundedRect(in: rect, cornerSize: CGSize(width: radius, height: radius))
        case .path(let sp):
            guard let first = sp.vertices.first else { return path }
            path.move(to: first)
            let count = sp.vertices.count
            for i in 0..<(count - 1) {
                let p1 = sp.vertices[i]
                let p2 = sp.vertices[i + 1]
                let o1 = i < sp.outTangents.count ? sp.outTangents[i] : .zero
                let i2 = (i + 1) < sp.inTangents.count ? sp.inTangents[i + 1] : .zero
                path.addCurve(to: p2, control1: CGPoint(x: p1.x + o1.x, y: p1.y + o1.y), control2: CGPoint(x: p2.x + i2.x, y: p2.y + i2.y))
            }
            if sp.closed && count > 1 {
                let pLast = sp.vertices[count - 1]
                let oLast = (count - 1) < sp.outTangents.count ? sp.outTangents[count - 1] : .zero
                let iFirst = !sp.inTangents.isEmpty ? sp.inTangents[0] : .zero
                path.addCurve(to: first, control1: CGPoint(x: pLast.x + oLast.x, y: pLast.y + oLast.y), control2: CGPoint(x: first.x + iFirst.x, y: first.y + iFirst.y))
                path.closeSubpath()
            }
        }
        return path
    }
}

// =============================================================================
// 2. Sticker Catalog & Search Sheet (iOS)
// =============================================================================

struct FluxStickerCatalogSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let palette: FluxPalette
    let onSelectSticker: (FluxStickerItem) -> Void

    @State private var query = ""
    @State private var sets: [FluxStickerSetItem] = []
    @State private var isLoading = true
    @State private var busyIds: Set<Int64> = []

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(.secondary)
                    TextField("Поиск наборов стикеров…", text: $query)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    if !query.isEmpty {
                        Button { query = "" } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .padding(.horizontal, 16)

                if isLoading {
                    Spacer()
                    ProgressView("Загрузка каталога…")
                    Spacer()
                } else if sets.isEmpty {
                    Spacer()
                    VStack(spacing: 8) {
                        Image(systemName: "sparkles.rectangle.stack")
                            .font(.largeTitle)
                            .foregroundStyle(.secondary)
                        Text(query.isEmpty ? "Нет доступных наборов" : "По запросу ничего не найдено")
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(spacing: 12) {
                            ForEach(sets) { set in
                                let installed = set.isInstalled || maxClient.stickerSets.contains(where: { $0.id == set.id })
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack {
                                        VStack(alignment: .leading, spacing: 2) {
                                            HStack(spacing: 6) {
                                                Text(set.title.isEmpty ? "Набор #\(set.id)" : set.title)
                                                    .font(.subheadline.bold())
                                                    .lineLimit(1)
                                                if set.isAnimated {
                                                    Text("Lottie")
                                                        .font(.caption2.bold())
                                                        .padding(.horizontal, 6)
                                                        .padding(.vertical, 2)
                                                        .background(palette.primary.opacity(0.16), in: Capsule())
                                                        .foregroundStyle(palette.primary)
                                                }
                                            }
                                            Text("\(set.stickers.count) стикеров")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        Button {
                                            guard !busyIds.contains(set.id) else { return }
                                            busyIds.insert(set.id)
                                            Task {
                                                if installed {
                                                    _ = await maxClient.removeStickerSet(set.id)
                                                } else {
                                                    _ = await maxClient.addStickerSet(set.id)
                                                }
                                                busyIds.remove(set.id)
                                            }
                                        } label: {
                                            if busyIds.contains(set.id) {
                                                ProgressView()
                                                    .controlSize(.small)
                                                    .padding(.horizontal, 12)
                                            } else {
                                                Text(installed ? "Удалить" : "Добавить")
                                                    .font(.caption.bold())
                                                    .padding(.horizontal, 12)
                                                    .padding(.vertical, 6)
                                                    .background(
                                                        installed ? Color(.tertiarySystemBackground) : palette.primary,
                                                        in: Capsule()
                                                    )
                                                    .foregroundStyle(installed ? Color.primary : Color.white)
                                            }
                                        }
                                        .buttonStyle(.plain)
                                    }

                                    ScrollView(.horizontal, showsIndicators: false) {
                                        HStack(spacing: 8) {
                                            ForEach(set.stickers.prefix(8)) { st in
                                                Button {
                                                    onSelectSticker(st)
                                                    dismiss()
                                                } label: {
                                                    FluxLottieTgsStickerView(
                                                        lottieUrl: st.lottieUrl,
                                                        fallbackImageUrl: st.url,
                                                        emoji: st.emoji,
                                                        size: 62
                                                    )
                                                    .padding(4)
                                                    .background(Color(.tertiarySystemBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                                }
                                                .buttonStyle(.plain)
                                            }
                                        }
                                    }
                                }
                                .padding(12)
                                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 16)
                    }
                }
            }
            .navigationTitle("Каталог стикеров")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
            .task(id: query) {
                isLoading = true
                if !query.trimmingCharacters(in: .whitespaces).isEmpty {
                    try? await Task.sleep(nanoseconds: 250_000_000)
                }
                let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
                if q.isEmpty {
                    sets = await maxClient.fetchTrendingStickerSets()
                } else {
                    sets = await maxClient.searchStickerSets(query: q)
                }
                isLoading = false
            }
        }
    }
}

// =============================================================================
// 3. Scheduled Messages Queue Sheet (iOS)
// =============================================================================

struct FluxScheduledMessagesSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @Environment(\.dismiss) private var dismiss
    let chatId: Int64
    let palette: FluxPalette

    @State private var editingMsg: FluxMessageItem? = nil
    @State private var editText = ""
    @State private var editDate = Date().addingTimeInterval(15 * 60)

    private var queue: [FluxMessageItem] {
        maxClient.scheduledMessagesByChat[chatId] ?? []
    }

    private let dateFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "dd.MM HH:mm"
        return f
    }()

    var body: some View {
        NavigationStack {
            Group {
                if queue.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "clock.badge.checkmark")
                            .font(.system(size: 42))
                            .foregroundStyle(.secondary)
                        Text("Нет отложенных сообщений")
                            .font(.headline)
                        Text("Удерживайте кнопку отправки, чтобы запланировать сообщение на нужное время.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 32)
                    }
                } else {
                    List {
                        ForEach(queue) { msg in
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Label(
                                        msg.scheduledAtSec > 0
                                            ? dateFormatter.string(from: Date(timeIntervalSince1970: TimeInterval(msg.scheduledAtSec)))
                                            : "Запланировано",
                                        systemImage: "clock.fill"
                                    )
                                    .font(.caption.bold())
                                    .foregroundStyle(palette.primary)
                                    Spacer()
                                }
                                Text(msg.text.isEmpty ? "Вложение" : msg.text)
                                    .font(.body)
                                    .lineLimit(4)
                                HStack(spacing: 8) {
                                    Button {
                                        editingMsg = msg
                                        editText = msg.text
                                        editDate = msg.scheduledAtSec > 0
                                            ? Date(timeIntervalSince1970: TimeInterval(msg.scheduledAtSec))
                                            : Date().addingTimeInterval(15 * 60)
                                    } label: {
                                        Label("Изменить", systemImage: "pencil")
                                            .font(.caption.bold())
                                    }
                                    .buttonStyle(.bordered)

                                    Button {
                                        Task { _ = await maxClient.sendScheduledMessageNow(chatId: chatId, messageId: msg.id) }
                                    } label: {
                                        Label("Сейчас", systemImage: "paperplane.fill")
                                            .font(.caption.bold())
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .tint(palette.primary)

                                    Spacer()

                                    Button(role: .destructive) {
                                        Task { _ = await maxClient.cancelScheduledMessage(chatId: chatId, messageId: msg.id) }
                                    } label: {
                                        Image(systemName: "trash")
                                    }
                                    .buttonStyle(.borderless)
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }
            }
            .navigationTitle("Отложенные (\(queue.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                }
            }
            .onAppear {
                maxClient.refreshScheduledMessages(chatId: chatId)
            }
            .sheet(item: $editingMsg) { target in
                NavigationStack {
                    Form {
                        Section("Текст сообщения") {
                            TextEditor(text: $editText)
                                .frame(minHeight: 90)
                        }
                        Section("Время отправки") {
                            DatePicker("Когда отправить", selection: $editDate, in: Date().addingTimeInterval(60)..., displayedComponents: [.date, .hourAndMinute])
                        }
                    }
                    .navigationTitle("Редактировать")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Отмена") { editingMsg = nil }
                        }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Сохранить") {
                                let clean = editText.trimmingCharacters(in: .whitespacesAndNewlines)
                                let ms = Int64(editDate.timeIntervalSince1970 * 1000)
                                guard !clean.isEmpty else { return }
                                Task {
                                    _ = await maxClient.editScheduledMessage(
                                        chatId: chatId,
                                        messageId: target.id,
                                        newText: clean,
                                        newScheduledTimeMs: ms
                                    )
                                    editingMsg = nil
                                }
                            }
                            .disabled(editText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                        }
                    }
                }
                .presentationDetents([.medium])
            }
        }
    }
}

// =============================================================================
// 4. Bot Commands Autocomplete & Menu Sheet (iOS)
// =============================================================================

struct FluxBotCommandsDropdown: View {
    let commands: [FluxBotCommandItem]
    let draftText: String
    let palette: FluxPalette
    let onSelect: (FluxBotCommandItem) -> Void

    private var filtered: [FluxBotCommandItem] {
        let q = draftText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard q.hasPrefix("/") else { return [] }
        let stem = String(q.dropFirst())
        return Array(commands.filter {
            $0.command.lowercased().hasPrefix(q) ||
            $0.command.lowercased().contains(stem) ||
            $0.subtitle.lowercased().contains(stem)
        }.prefix(6))
    }

    var body: some View {
        if !filtered.isEmpty {
            VStack(spacing: 0) {
                ForEach(Array(filtered.enumerated()), id: \.element.id) { idx, cmd in
                    Button {
                        onSelect(cmd)
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "terminal.fill")
                                .font(.caption)
                                .foregroundStyle(palette.primary)
                            Text(cmd.command)
                                .font(.subheadline.monospaced().bold())
                                .foregroundStyle(palette.primary)
                            if !cmd.subtitle.isEmpty {
                                Text(cmd.subtitle)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 9)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    if idx < filtered.count - 1 {
                        Divider().padding(.leading, 36)
                    }
                }
            }
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(Color.primary.opacity(0.08), lineWidth: 1)
            )
            .padding(.horizontal, 10)
            .padding(.bottom, 4)
        }
    }
}

struct FluxBotCommandsMenuSheet: View {
    @Environment(\.dismiss) private var dismiss
    let botTitle: String
    let commands: [FluxBotCommandItem]
    let palette: FluxPalette
    let onSelect: (FluxBotCommandItem) -> Void

    var body: some View {
        NavigationStack {
            List {
                if commands.isEmpty {
                    Text("У этого бота пока нет списка команд")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(commands) { cmd in
                        Button {
                            onSelect(cmd)
                            dismiss()
                        } label: {
                            HStack(spacing: 12) {
                                Text(cmd.command)
                                    .font(.body.monospaced().bold())
                                    .foregroundStyle(palette.primary)
                                Text(cmd.subtitle.isEmpty ? "Выполнить команду" : cmd.subtitle)
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(2)
                                Spacer()
                            }
                            .padding(.vertical, 2)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .navigationTitle("Команды • \(botTitle)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Закрыть") { dismiss() }
                }
            }
        }
    }
}

// =============================================================================
// 5. iOS Pre-Send Photo Editor (Crop, Rotate, Draw, Text Overlay, Caption)
// =============================================================================

struct FluxPendingPhotoEditItem: Identifiable {
    let id = UUID()
    let data: Data
}

private struct FluxDrawStroke: Identifiable {
    let id = UUID()
    var points: [CGPoint]
    let color: Color
    let uiColor: UIColor
    let width: CGFloat
}

private func fluxIsFullCropRect(_ r: CGRect) -> Bool {
    r.minX <= 0.005 && r.minY <= 0.005 && r.maxX >= 0.995 && r.maxY >= 0.995
}

private struct FluxFreeformCropOverlay: View {
    @Binding var cropRect: CGRect // normalized 0...1
    let frameSize: CGSize

    private enum Handle {
        case none, topLeft, topRight, bottomLeft, bottomRight, left, right, top, bottom, move
    }

    @State private var activeHandle: Handle = .none
    @State private var dragStartRect: CGRect = .zero

    var body: some View {
        let w = max(1, frameSize.width)
        let h = max(1, frameSize.height)
        let l = cropRect.minX * w
        let t = cropRect.minY * h
        let r = cropRect.maxX * w
        let b = cropRect.maxY * h
        let cw = max(1, r - l)
        let ch = max(1, b - t)

        Canvas { ctx, size in
            let mask = Color.black.opacity(0.58)
            ctx.fill(Path(CGRect(x: 0, y: 0, width: size.width, height: t)), with: .color(mask))
            ctx.fill(Path(CGRect(x: 0, y: b, width: size.width, height: max(0, size.height - b))), with: .color(mask))
            ctx.fill(Path(CGRect(x: 0, y: t, width: l, height: ch)), with: .color(mask))
            ctx.fill(Path(CGRect(x: r, y: t, width: max(0, size.width - r), height: ch)), with: .color(mask))

            // 3x3 rule-of-thirds grid
            let gridColor = Color.white.opacity(0.36)
            for i in 1...2 {
                var vLine = Path()
                let gx = l + cw * CGFloat(i) / 3.0
                vLine.move(to: CGPoint(x: gx, y: t))
                vLine.addLine(to: CGPoint(x: gx, y: b))
                ctx.stroke(vLine, with: .color(gridColor), lineWidth: 1)

                var hLine = Path()
                let gy = t + ch * CGFloat(i) / 3.0
                hLine.move(to: CGPoint(x: l, y: gy))
                hLine.addLine(to: CGPoint(x: r, y: gy))
                ctx.stroke(hLine, with: .color(gridColor), lineWidth: 1)
            }

            // Crisp border
            ctx.stroke(Path(CGRect(x: l, y: t, width: cw, height: ch)), with: .color(.white), lineWidth: 1.8)

            // Bold L-shaped corners + edge midpoint handles
            let arm = min(22, cw * 0.3, ch * 0.3)
            let style = StrokeStyle(lineWidth: 4, lineCap: .round)
            func strokeSeg(_ p1: CGPoint, _ p2: CGPoint) {
                var p = Path()
                p.move(to: p1)
                p.addLine(to: p2)
                ctx.stroke(p, with: .color(.white), style: style)
            }
            strokeSeg(CGPoint(x: l, y: t), CGPoint(x: l + arm, y: t))
            strokeSeg(CGPoint(x: l, y: t), CGPoint(x: l, y: t + arm))
            strokeSeg(CGPoint(x: r, y: t), CGPoint(x: r - arm, y: t))
            strokeSeg(CGPoint(x: r, y: t), CGPoint(x: r, y: t + arm))
            strokeSeg(CGPoint(x: l, y: b), CGPoint(x: l + arm, y: b))
            strokeSeg(CGPoint(x: l, y: b), CGPoint(x: l, y: b - arm))
            strokeSeg(CGPoint(x: r, y: b), CGPoint(x: r - arm, y: b))
            strokeSeg(CGPoint(x: r, y: b), CGPoint(x: r, y: b - arm))

            let midArm = arm * 0.65
            let mx = (l + r) / 2
            let my = (t + b) / 2
            strokeSeg(CGPoint(x: mx - midArm / 2, y: t), CGPoint(x: mx + midArm / 2, y: t))
            strokeSeg(CGPoint(x: mx - midArm / 2, y: b), CGPoint(x: mx + midArm / 2, y: b))
            strokeSeg(CGPoint(x: l, y: my - midArm / 2), CGPoint(x: l, y: my + midArm / 2))
            strokeSeg(CGPoint(x: r, y: my - midArm / 2), CGPoint(x: r, y: my + midArm / 2))
        }
        .frame(width: w, height: h)
        .contentShape(Rectangle())
        .gesture(
            DragGesture(minimumDistance: 0, coordinateSpace: .local)
                .onChanged { val in
                    if activeHandle == .none {
                        dragStartRect = cropRect
                        let p = val.startLocation
                        let sl = dragStartRect.minX * w
                        let st = dragStartRect.minY * h
                        let sr = dragStartRect.maxX * w
                        let sb = dragStartRect.maxY * h
                        let cornerTol: CGFloat = 38
                        let edgeTol: CGFloat = 26
                        func near(_ x: CGFloat, _ y: CGFloat) -> Bool {
                            hypot(p.x - x, p.y - y) <= cornerTol
                        }
                        if near(sl, st) { activeHandle = .topLeft }
                        else if near(sr, st) { activeHandle = .topRight }
                        else if near(sl, sb) { activeHandle = .bottomLeft }
                        else if near(sr, sb) { activeHandle = .bottomRight }
                        else if abs(p.x - sl) <= edgeTol && p.y >= st && p.y <= sb { activeHandle = .left }
                        else if abs(p.x - sr) <= edgeTol && p.y >= st && p.y <= sb { activeHandle = .right }
                        else if abs(p.y - st) <= edgeTol && p.x >= sl && p.x <= sr { activeHandle = .top }
                        else if abs(p.y - sb) <= edgeTol && p.x >= sl && p.x <= sr { activeHandle = .bottom }
                        else if p.x >= sl && p.x <= sr && p.y >= st && p.y <= sb { activeHandle = .move }
                        else { activeHandle = .none }
                    }
                    guard activeHandle != .none else { return }
                    let dx = val.translation.width / w
                    let dy = val.translation.height / h
                    let minSpan: CGFloat = 0.15
                    var nl = dragStartRect.minX
                    var nt = dragStartRect.minY
                    var nr = dragStartRect.maxX
                    var nb = dragStartRect.maxY

                    switch activeHandle {
                    case .topLeft:
                        nl = min(max(0, dragStartRect.minX + dx), dragStartRect.maxX - minSpan)
                        nt = min(max(0, dragStartRect.minY + dy), dragStartRect.maxY - minSpan)
                    case .topRight:
                        nr = max(min(1, dragStartRect.maxX + dx), dragStartRect.minX + minSpan)
                        nt = min(max(0, dragStartRect.minY + dy), dragStartRect.maxY - minSpan)
                    case .bottomLeft:
                        nl = min(max(0, dragStartRect.minX + dx), dragStartRect.maxX - minSpan)
                        nb = max(min(1, dragStartRect.maxY + dy), dragStartRect.minY + minSpan)
                    case .bottomRight:
                        nr = max(min(1, dragStartRect.maxX + dx), dragStartRect.minX + minSpan)
                        nb = max(min(1, dragStartRect.maxY + dy), dragStartRect.minY + minSpan)
                    case .left:
                        nl = min(max(0, dragStartRect.minX + dx), dragStartRect.maxX - minSpan)
                    case .right:
                        nr = max(min(1, dragStartRect.maxX + dx), dragStartRect.minX + minSpan)
                    case .top:
                        nt = min(max(0, dragStartRect.minY + dy), dragStartRect.maxY - minSpan)
                    case .bottom:
                        nb = max(min(1, dragStartRect.maxY + dy), dragStartRect.minY + minSpan)
                    case .move:
                        let sw = dragStartRect.width
                        let sh = dragStartRect.height
                        nl = min(max(0, dragStartRect.minX + dx), 1 - sw)
                        nt = min(max(0, dragStartRect.minY + dy), 1 - sh)
                        nr = nl + sw
                        nb = nt + sh
                    case .none:
                        break
                    }
                    cropRect = CGRect(x: nl, y: nt, width: max(minSpan, nr - nl), height: max(minSpan, nb - nt))
                }
                .onEnded { _ in
                    activeHandle = .none
                }
        )
    }
}

struct FluxIosPhotoEditorView: View {
    @Environment(\.dismiss) private var dismiss
    let originalData: Data
    let palette: FluxPalette
    let onSend: (Data, String) -> Void

    @State private var isCropMode = false
    @State private var draftCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
    @State private var appliedCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
    @State private var rotationQuarterTurns: Int = 0
    @State private var isDrawingMode = false
    @State private var strokes: [FluxDrawStroke] = []
    @State private var currentPoints: [CGPoint] = []
    @State private var brushColorIndex = 0
    @State private var brushWidth: CGFloat = 5
    @State private var overlayText = ""
    @State private var overlayTextPos = CGPoint(x: 0.5, y: 0.5)
    @State private var showTextAlert = false
    @State private var tempTextInput = ""
    @State private var caption = ""
    @State private var canvasSize: CGSize = CGSize(width: 300, height: 300)
    @State private var cachedBaseImage: UIImage? = nil
    @State private var cachedPreviewImage: UIImage? = nil
    @State private var isExporting = false

    private let paletteColors: [(Color, UIColor)] = [
        (.red, .systemRed),
        (.yellow, .systemYellow),
        (.green, .systemGreen),
        (.blue, .systemBlue),
        (.white, .white),
        (.black, .black)
    ]

    private var previewRenderKey: String {
        let r = appliedCropRect
        return "\(rotationQuarterTurns)_\(isCropMode)_\(Int(r.minX * 1000))_\(Int(r.minY * 1000))_\(Int(r.width * 1000))_\(Int(r.height * 1000))"
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                GeometryReader { geo in
                    ZStack {
                        Color.black.ignoresSafeArea()

                        if let previewImg = cachedPreviewImage ?? cachedBaseImage {
                            let fitted = fittedImageSize(imageSize: previewImg.size, container: geo.size)
                            ZStack {
                                Image(uiImage: previewImg)
                                    .resizable()
                                    .aspectRatio(contentMode: .fit)
                                    .frame(width: fitted.width, height: fitted.height)

                                if isCropMode {
                                    FluxFreeformCropOverlay(cropRect: $draftCropRect, frameSize: fitted)
                                } else {
                                    Canvas { ctx, _ in
                                        for stroke in strokes {
                                            drawStroke(stroke.points, color: stroke.color, width: stroke.width, in: &ctx)
                                        }
                                        if !currentPoints.isEmpty {
                                            drawStroke(currentPoints, color: paletteColors[brushColorIndex].0, width: brushWidth, in: &ctx)
                                        }
                                    }
                                    .frame(width: fitted.width, height: fitted.height)
                                    .gesture(
                                        DragGesture(minimumDistance: 0)
                                            .onChanged { val in
                                                guard isDrawingMode else { return }
                                                currentPoints.append(val.location)
                                            }
                                            .onEnded { _ in
                                                guard isDrawingMode, !currentPoints.isEmpty else { return }
                                                let c = paletteColors[brushColorIndex]
                                                strokes.append(FluxDrawStroke(points: currentPoints, color: c.0, uiColor: c.1, width: brushWidth))
                                                currentPoints = []
                                            }
                                    )

                                    if !overlayText.isEmpty {
                                        Text(overlayText)
                                            .font(.title2.bold())
                                            .foregroundStyle(.white)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(Color.black.opacity(0.55), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                                            .position(x: overlayTextPos.x * fitted.width, y: overlayTextPos.y * fitted.height)
                                            .gesture(
                                                DragGesture()
                                                    .onChanged { val in
                                                        overlayTextPos = CGPoint(
                                                            x: max(0.08, min(0.92, val.location.x / max(1, fitted.width))),
                                                            y: max(0.08, min(0.92, val.location.y / max(1, fitted.height)))
                                                        )
                                                    }
                                            )
                                    }
                                }
                            }
                            .frame(width: fitted.width, height: fitted.height)
                            .clipped()
                            .onAppear { canvasSize = fitted }
                            .onChange(of: fitted) { canvasSize = $0 }
                        } else {
                            ProgressView()
                                .tint(.white)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }

                VStack(spacing: 10) {
                    if isCropMode {
                        HStack(spacing: 10) {
                            Button("Отмена") {
                                isCropMode = false
                            }
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white.opacity(0.85))
                            .buttonStyle(.plain)

                            Button("Сбросить") {
                                draftCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
                            }
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(Color.yellow)
                            .buttonStyle(.plain)

                            Spacer()

                            Button {
                                appliedCropRect = draftCropRect
                                isCropMode = false
                            } label: {
                                Label("Применить", systemImage: "checkmark")
                                    .font(.subheadline.bold())
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 8)
                                    .background(palette.primary, in: Capsule())
                                    .foregroundStyle(.white)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 14)
                    } else {
                        // Tools bar — freeform crop opens ONLY when user taps "Обрезать"
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                Button {
                                    isDrawingMode = false
                                    draftCropRect = appliedCropRect
                                    isCropMode = true
                                } label: {
                                    let cropped = !fluxIsFullCropRect(appliedCropRect)
                                    Label(cropped ? "Обрезано" : "Обрезать", systemImage: "crop")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(cropped ? palette.primary : Color.white.opacity(0.14), in: Capsule())
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)

                                if !fluxIsFullCropRect(appliedCropRect) {
                                    Button {
                                        appliedCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
                                        draftCropRect = appliedCropRect
                                    } label: {
                                        Text("Сбросить")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 7)
                                            .background(Color.red.opacity(0.32), in: Capsule())
                                            .foregroundStyle(.white)
                                    }
                                    .buttonStyle(.plain)
                                }

                                Button {
                                    rotationQuarterTurns = (rotationQuarterTurns + 1) % 4
                                    appliedCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
                                    draftCropRect = appliedCropRect
                                } label: {
                                    Label("Поворот", systemImage: "rotate.right")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(Color.white.opacity(0.14), in: Capsule())
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)

                                Button {
                                    isDrawingMode.toggle()
                                } label: {
                                    Label("Кисть", systemImage: "pencil.tip")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(isDrawingMode ? palette.primary : Color.white.opacity(0.14), in: Capsule())
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)

                                Button {
                                    tempTextInput = overlayText
                                    showTextAlert = true
                                } label: {
                                    Label("Текст", systemImage: "textformat")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(!overlayText.isEmpty ? palette.primary : Color.white.opacity(0.14), in: Capsule())
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)

                                if !strokes.isEmpty {
                                    Button {
                                        _ = strokes.popLast()
                                    } label: {
                                        Image(systemName: "arrow.uturn.backward")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 7)
                                            .background(Color.white.opacity(0.14), in: Capsule())
                                            .foregroundStyle(.white)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.horizontal, 12)
                        }
                    }

                    if isDrawingMode && !isCropMode {
                        HStack(spacing: 10) {
                            ForEach(0..<paletteColors.count, id: \.self) { idx in
                                Circle()
                                    .fill(paletteColors[idx].0)
                                    .frame(width: 24, height: 24)
                                    .overlay(
                                        Circle().stroke(Color.white, lineWidth: brushColorIndex == idx ? 2.5 : 0.8)
                                    )
                                    .onTapGesture { brushColorIndex = idx }
                            }
                            Slider(value: $brushWidth, in: 2...16)
                                .tint(.white)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(Color(red: 0.06, green: 0.06, blue: 0.06))
                    }

                    // Original 28pt rounded dark EditorBar (#1E1E1E) caption pill with 22-dash CountBadge
                    HStack(spacing: 10) {
                        TextField("Добавить подпись…", text: $caption)
                            .foregroundStyle(.white)
                        ZStack {
                            Circle()
                                .stroke(Color.white.opacity(0.82), style: StrokeStyle(lineWidth: 1.5, lineCap: .round, dash: [2.2, 2.2]))
                                .frame(width: 28, height: 28)
                            Text("1")
                                .font(.caption2.bold())
                                .foregroundStyle(.white)
                        }
                    }
                    .padding(.leading, 16)
                    .padding(.trailing, 10)
                    .frame(height: 50)
                    .background(Color(red: 0.12, green: 0.12, blue: 0.12), in: RoundedRectangle(cornerRadius: 28, style: .continuous))
                    .padding(.horizontal, 12)

                    // Original 52pt EditorBar tool pill + 52pt circular accent Send button
                    HStack(spacing: 10) {
                        HStack {
                            Button {
                                isDrawingMode = false
                                draftCropRect = appliedCropRect
                                isCropMode = true
                            } label: {
                                Image(systemName: "crop.rotate")
                                    .font(.system(size: 20, weight: .medium))
                                    .foregroundStyle(!fluxIsFullCropRect(appliedCropRect) ? palette.primary : .white)
                                    .frame(maxWidth: .infinity, minHeight: 44)
                            }
                            .buttonStyle(.plain)

                            Button {
                                isDrawingMode.toggle()
                            } label: {
                                Image(systemName: "paintbrush.pointed.fill")
                                    .font(.system(size: 20, weight: .medium))
                                    .foregroundStyle(isDrawingMode || !strokes.isEmpty ? palette.primary : .white)
                                    .frame(maxWidth: .infinity, minHeight: 44)
                            }
                            .buttonStyle(.plain)

                            Button {
                                tempTextInput = overlayText
                                showTextAlert = true
                            } label: {
                                Image(systemName: "textformat")
                                    .font(.system(size: 20, weight: .medium))
                                    .foregroundStyle(!overlayText.isEmpty ? palette.primary : .white)
                                    .frame(maxWidth: .infinity, minHeight: 44)
                            }
                            .buttonStyle(.plain)

                            Button {
                                rotationQuarterTurns = (rotationQuarterTurns + 1) % 4
                                appliedCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
                                draftCropRect = appliedCropRect
                            } label: {
                                Image(systemName: "rotate.left")
                                    .font(.system(size: 20, weight: .medium))
                                    .foregroundStyle(rotationQuarterTurns != 0 ? palette.primary : .white)
                                    .frame(maxWidth: .infinity, minHeight: 44)
                            }
                            .buttonStyle(.plain)
                        }
                        .frame(height: 52)
                        .background(Color(red: 0.12, green: 0.12, blue: 0.12), in: RoundedRectangle(cornerRadius: 28, style: .continuous))

                        Button {
                            guard !isExporting else { return }
                            isExporting = true
                            let rawData = originalData
                            let baseImg = cachedBaseImage
                            let turns = rotationQuarterTurns
                            let finalCrop = isCropMode ? draftCropRect : appliedCropRect
                            let snapshotStrokes = strokes
                            let snapshotText = overlayText
                            let snapshotTextPos = overlayTextPos
                            let snapshotCanvas = canvasSize
                            let trimmedCaption = caption.trimmingCharacters(in: .whitespacesAndNewlines)
                            Task.detached(priority: .userInitiated) {
                                let finalData = Self.exportEditedImageData(
                                    originalData: rawData,
                                    cachedBase: baseImg,
                                    quarterTurns: turns,
                                    cropRect: finalCrop,
                                    strokes: snapshotStrokes,
                                    overlayText: snapshotText,
                                    overlayTextPos: snapshotTextPos,
                                    canvasSize: snapshotCanvas
                                )
                                await MainActor.run {
                                    isExporting = false
                                    onSend(finalData, trimmedCaption)
                                    dismiss()
                                }
                            }
                        } label: {
                            Group {
                                if isExporting {
                                    ProgressView().tint(.white)
                                } else {
                                    Image(systemName: "paperplane.fill")
                                        .font(.system(size: 20, weight: .semibold))
                                        .foregroundStyle(.white)
                                }
                            }
                            .frame(width: 52, height: 52)
                            .background(palette.primary, in: Circle())
                        }
                        .disabled(isExporting)
                    }
                    .padding(.horizontal, 12)
                    .padding(.bottom, 10)
                }
                .padding(.top, 8)
                .background(Color(red: 0.04, green: 0.04, blue: 0.04))
            }
            .navigationTitle("Редактор фото")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbarBackground(Color.black.opacity(0.85), for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Отмена") { dismiss() }
                }
            }
            .alert("Текст на фото", isPresented: $showTextAlert) {
                TextField("Введите надпись", text: $tempTextInput)
                Button("Готово") { overlayText = tempTextInput.trimmingCharacters(in: .whitespacesAndNewlines) }
                Button("Убрать", role: .destructive) { overlayText = "" }
                Button("Отмена", role: .cancel) {}
            }
            .task {
                if cachedBaseImage == nil {
                    let raw = originalData
                    let decoded = await Task.detached(priority: .userInitiated) {
                        Self.downsampleImageData(raw, maxPixelSize: 1600)
                    }.value
                    cachedBaseImage = decoded
                    cachedPreviewImage = decoded
                }
            }
            .onChange(of: previewRenderKey) { _ in
                rebuildPreview()
            }
        }
    }

    private func rebuildPreview() {
        guard let base = cachedBaseImage else { return }
        let cropToApply: CGRect? = isCropMode ? nil : (fluxIsFullCropRect(appliedCropRect) ? nil : appliedCropRect)
        if rotationQuarterTurns % 4 == 0 && cropToApply == nil {
            cachedPreviewImage = base
            return
        }
        let turns = rotationQuarterTurns
        Task.detached(priority: .userInitiated) {
            let rendered = Self.renderRotatedAndCropped(image: base, quarterTurns: turns, normalizedCrop: cropToApply)
            await MainActor.run {
                cachedPreviewImage = rendered
            }
        }
    }

    private func drawStroke(_ pts: [CGPoint], color: Color, width: CGFloat, in ctx: inout GraphicsContext) {
        guard pts.count > 1 else { return }
        var path = Path()
        path.move(to: pts[0])
        for p in pts.dropFirst() { path.addLine(to: p) }
        ctx.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round))
    }

    private func fittedImageSize(imageSize: CGSize, container: CGSize) -> CGSize {
        guard imageSize.width > 0 && imageSize.height > 0 && container.width > 0 && container.height > 0 else {
            return CGSize(width: max(100, container.width), height: max(100, container.height))
        }
        let scale = min(container.width / imageSize.width, container.height / imageSize.height)
        return CGSize(width: imageSize.width * scale, height: imageSize.height * scale)
    }

    nonisolated private static func downsampleImageData(_ data: Data, maxPixelSize: Int) -> UIImage? {
        let cfData = data as CFData
        let sourceOpts: [CFString: Any] = [kCGImageSourceShouldCache: false]
        if let src = CGImageSourceCreateWithData(cfData, sourceOpts as CFDictionary) {
            let thumbOpts: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceShouldCacheImmediately: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: maxPixelSize
            ]
            if let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, thumbOpts as CFDictionary) {
                return UIImage(cgImage: cg, scale: 1, orientation: .up)
            }
        }
        return UIImage(data: data)
    }

    nonisolated private static func renderRotatedAndCropped(image: UIImage, quarterTurns: Int, normalizedCrop: CGRect?) -> UIImage {
        let baseSize = CGSize(width: max(2, image.size.width), height: max(2, image.size.height))
        let rotSize = (quarterTurns % 2 == 1) ? CGSize(width: baseSize.height, height: baseSize.width) : baseSize
        let fmt = UIGraphicsImageRendererFormat()
        fmt.scale = 1
        fmt.opaque = true
        let renderer = UIGraphicsImageRenderer(size: rotSize, format: fmt)
        var img = renderer.image { ctx in
            UIColor.black.setFill()
            ctx.fill(CGRect(origin: .zero, size: rotSize))
            let radians = CGFloat(quarterTurns % 4) * .pi / 2
            ctx.cgContext.translateBy(x: rotSize.width / 2, y: rotSize.height / 2)
            ctx.cgContext.rotate(by: radians)
            image.draw(in: CGRect(x: -baseSize.width / 2, y: -baseSize.height / 2, width: baseSize.width, height: baseSize.height))
        }
        if let norm = normalizedCrop, !fluxIsFullCropRect(norm), let cg = img.cgImage {
            let w = CGFloat(cg.width)
            let h = CGFloat(cg.height)
            let pxRect = CGRect(
                x: max(0, min(w - 2, floor(norm.minX * w))),
                y: max(0, min(h - 2, floor(norm.minY * h))),
                width: max(2, floor(norm.width * w)),
                height: max(2, floor(norm.height * h))
            ).intersection(CGRect(x: 0, y: 0, width: w, height: h))
            if pxRect.width >= 2, pxRect.height >= 2, let cropped = cg.cropping(to: pxRect.integral) {
                img = UIImage(cgImage: cropped, scale: 1, orientation: .up)
            }
        }
        return img
    }

    nonisolated private static func exportEditedImageData(
        originalData: Data,
        cachedBase: UIImage?,
        quarterTurns: Int,
        cropRect: CGRect,
        strokes: [FluxDrawStroke],
        overlayText: String,
        overlayTextPos: CGPoint,
        canvasSize: CGSize
    ) -> Data {
        let hasEdits = (quarterTurns % 4 != 0) || !fluxIsFullCropRect(cropRect) || !strokes.isEmpty || !overlayText.isEmpty
        guard let sourceImg = downsampleImageData(originalData, maxPixelSize: 1920) ?? cachedBase else {
            return originalData
        }
        if !hasEdits {
            return sourceImg.jpegData(compressionQuality: 0.86) ?? originalData
        }
        let base = renderRotatedAndCropped(
            image: sourceImg,
            quarterTurns: quarterTurns,
            normalizedCrop: fluxIsFullCropRect(cropRect) ? nil : cropRect
        )
        let outSize = base.size
        guard outSize.width > 0 && outSize.height > 0 else {
            return sourceImg.jpegData(compressionQuality: 0.86) ?? originalData
        }
        let scaleX = outSize.width / max(1, canvasSize.width)
        let scaleY = outSize.height / max(1, canvasSize.height)

        let fmt = UIGraphicsImageRendererFormat()
        fmt.scale = 1
        fmt.opaque = true
        let renderer = UIGraphicsImageRenderer(size: outSize, format: fmt)
        let composed = renderer.image { ctx in
            UIColor.black.setFill()
            ctx.fill(CGRect(origin: .zero, size: outSize))
            base.draw(in: CGRect(origin: .zero, size: outSize))
            let cg = ctx.cgContext
            cg.setLineCap(.round)
            cg.setLineJoin(.round)
            for s in strokes where s.points.count > 1 {
                cg.setStrokeColor(s.uiColor.cgColor)
                cg.setLineWidth(s.width * max(scaleX, scaleY))
                cg.beginPath()
                cg.move(to: CGPoint(x: s.points[0].x * scaleX, y: s.points[0].y * scaleY))
                for p in s.points.dropFirst() {
                    cg.addLine(to: CGPoint(x: p.x * scaleX, y: p.y * scaleY))
                }
                cg.strokePath()
            }
            if !overlayText.isEmpty {
                let fontSize = max(24, outSize.width * 0.065)
                let attrs: [NSAttributedString.Key: Any] = [
                    .font: UIFont.boldSystemFont(ofSize: fontSize),
                    .foregroundColor: UIColor.white
                ]
                let ns = overlayText as NSString
                let sz = ns.size(withAttributes: attrs)
                let center = CGPoint(x: overlayTextPos.x * outSize.width, y: overlayTextPos.y * outSize.height)
                let bgRect = CGRect(x: center.x - sz.width / 2 - 14, y: center.y - sz.height / 2 - 8, width: sz.width + 28, height: sz.height + 16)
                UIColor.black.withAlphaComponent(0.55).setFill()
                UIBezierPath(roundedRect: bgRect, cornerRadius: 12).fill()
                ns.draw(at: CGPoint(x: center.x - sz.width / 2, y: center.y - sz.height / 2), withAttributes: attrs)
            }
        }
        return composed.jpegData(compressionQuality: 0.86) ?? originalData
    }
}

// =============================================================================
// 6. iOS Pre-Send Video Editor (Trim + Freeform Crop + Quality + Mute + Caption)
// =============================================================================

struct FluxPendingVideoEditItem: Identifiable {
    let id = UUID()
    let fileURL: URL
}

struct FluxIosVideoEditorView: View {
    @Environment(\.dismiss) private var dismiss
    let videoURL: URL
    let palette: FluxPalette
    let onSend: (Data, Int, String) -> Void

    private enum QualityPreset: String, CaseIterable {
        case original = "Оригинал"
        case p720 = "720p"
        case p480 = "480p"

        var avPreset: String {
            switch self {
            case .original: return AVAssetExportPresetHighestQuality
            case .p720: return AVAssetExportPreset1280x720
            case .p480: return AVAssetExportPreset640x480
            }
        }
    }

    @State private var player: AVPlayer? = nil
    @State private var totalDuration: Double = 1.0
    @State private var videoDisplaySize: CGSize = CGSize(width: 720, height: 1280)
    @State private var startSec: Double = 0.0
    @State private var endSec: Double = 1.0
    @State private var quality: QualityPreset = .p720
    @State private var muteAudio = false
    @State private var isCropMode = false
    @State private var draftCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
    @State private var appliedCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
    @State private var caption = ""
    @State private var isExporting = false
    @State private var exportError: String? = nil

    private func fittedVideoSize(in container: CGSize) -> CGSize {
        guard videoDisplaySize.width > 0, videoDisplaySize.height > 0, container.width > 0, container.height > 0 else {
            return CGSize(width: max(100, container.width), height: max(100, container.height))
        }
        let scale = min(container.width / videoDisplaySize.width, container.height / videoDisplaySize.height)
        return CGSize(width: videoDisplaySize.width * scale, height: videoDisplaySize.height * scale)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                GeometryReader { geo in
                    let fitted = fittedVideoSize(in: geo.size)
                    ZStack {
                        Color.black
                        if let player {
                            ZStack {
                                VideoPlayer(player: player)
                                    .frame(width: fitted.width, height: fitted.height)
                                    .allowsHitTesting(!isCropMode)

                                if isCropMode {
                                    FluxFreeformCropOverlay(cropRect: $draftCropRect, frameSize: fitted)
                                } else if !fluxIsFullCropRect(appliedCropRect) {
                                    Canvas { ctx, size in
                                        let l = appliedCropRect.minX * size.width
                                        let t = appliedCropRect.minY * size.height
                                        let r = appliedCropRect.maxX * size.width
                                        let b = appliedCropRect.maxY * size.height
                                        let mask = Color.black.opacity(0.62)
                                        ctx.fill(Path(CGRect(x: 0, y: 0, width: size.width, height: t)), with: .color(mask))
                                        ctx.fill(Path(CGRect(x: 0, y: b, width: size.width, height: max(0, size.height - b))), with: .color(mask))
                                        ctx.fill(Path(CGRect(x: 0, y: t, width: l, height: max(0, b - t))), with: .color(mask))
                                        ctx.fill(Path(CGRect(x: r, y: t, width: max(0, size.width - r), height: max(0, b - t))), with: .color(mask))
                                        ctx.stroke(Path(CGRect(x: l, y: t, width: max(1, r - l), height: max(1, b - t))), with: .color(.white.opacity(0.85)), lineWidth: 1.5)
                                    }
                                    .frame(width: fitted.width, height: fitted.height)
                                    .allowsHitTesting(false)
                                }
                            }
                            .frame(width: fitted.width, height: fitted.height)
                        } else {
                            ProgressView().tint(.white)
                        }
                        if isExporting {
                            Color.black.opacity(0.6)
                            VStack(spacing: 10) {
                                ProgressView().tint(.white).scaleEffect(1.2)
                                Text("Обработка и обрезка видео…")
                                    .font(.subheadline.bold())
                                    .foregroundStyle(.white)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }

                VStack(spacing: 12) {
                    if let err = exportError {
                        Text(err).font(.caption).foregroundStyle(.red)
                    }

                    if isCropMode {
                        HStack(spacing: 10) {
                            Button("Отмена") {
                                isCropMode = false
                            }
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white.opacity(0.85))
                            .buttonStyle(.plain)

                            Button("Сбросить") {
                                draftCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
                            }
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(Color.yellow)
                            .buttonStyle(.plain)

                            Spacer()

                            Button {
                                appliedCropRect = draftCropRect
                                isCropMode = false
                            } label: {
                                Label("Применить", systemImage: "checkmark")
                                    .font(.subheadline.bold())
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 8)
                                    .background(palette.primary, in: Capsule())
                                    .foregroundStyle(.white)
                            }
                            .buttonStyle(.plain)
                        }
                    } else {
                        HStack {
                            Text("Длина: \(formatSec(startSec)) — \(formatSec(endSec))")
                                .font(.caption.monospaced().bold())
                                .foregroundStyle(.white)
                            Spacer()
                            Text("Итого: \(formatSec(max(0.5, endSec - startSec)))")
                                .font(.caption.monospaced())
                                .foregroundStyle(.white.opacity(0.75))
                        }

                        VStack(spacing: 6) {
                            HStack {
                                Text("Начало").font(.caption2).foregroundStyle(.white.opacity(0.7)).frame(width: 48, alignment: .leading)
                                Slider(value: $startSec, in: 0...max(0.5, endSec - 0.5))
                                    .tint(palette.primary)
                                    .onChange(of: startSec) { s in
                                        player?.seek(to: CMTime(seconds: s, preferredTimescale: 600))
                                    }
                            }
                            HStack {
                                Text("Конец").font(.caption2).foregroundStyle(.white.opacity(0.7)).frame(width: 48, alignment: .leading)
                                Slider(value: $endSec, in: min(totalDuration, startSec + 0.5)...max(totalDuration, startSec + 0.6))
                                    .tint(palette.primary)
                            }
                        }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                Button {
                                    draftCropRect = appliedCropRect
                                    isCropMode = true
                                } label: {
                                    let cropped = !fluxIsFullCropRect(appliedCropRect)
                                    Label(cropped ? "Кадр обрезан" : "Обрезать", systemImage: "crop")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 11)
                                        .padding(.vertical, 6)
                                        .background(cropped ? palette.primary : Color.white.opacity(0.14), in: Capsule())
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)

                                if !fluxIsFullCropRect(appliedCropRect) {
                                    Button {
                                        appliedCropRect = CGRect(x: 0, y: 0, width: 1, height: 1)
                                        draftCropRect = appliedCropRect
                                    } label: {
                                        Text("Сброс")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(Color.red.opacity(0.32), in: Capsule())
                                            .foregroundStyle(.white)
                                    }
                                    .buttonStyle(.plain)
                                }

                                ForEach(QualityPreset.allCases, id: \.self) { q in
                                    Button {
                                        quality = q
                                    } label: {
                                        Text(q.rawValue)
                                            .font(.caption.bold())
                                            .padding(.horizontal, 11)
                                            .padding(.vertical, 6)
                                            .background(quality == q ? palette.primary : Color.white.opacity(0.14), in: Capsule())
                                            .foregroundStyle(.white)
                                    }
                                    .buttonStyle(.plain)
                                }

                                Button {
                                    muteAudio.toggle()
                                    player?.isMuted = muteAudio
                                } label: {
                                    Label(muteAudio ? "Без звука" : "Со звуком", systemImage: muteAudio ? "speaker.slash.fill" : "speaker.wave.2.fill")
                                        .font(.caption.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(muteAudio ? Color.red.opacity(0.8) : Color.white.opacity(0.14), in: Capsule())
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    HStack(spacing: 10) {
                        TextField("Подпись к видео…", text: $caption)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(Color.white.opacity(0.14), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                            .foregroundStyle(.white)

                        Button {
                            Task { await exportAndSend() }
                        } label: {
                            Image(systemName: "paperplane.fill")
                                .font(.headline)
                                .foregroundStyle(.white)
                                .frame(width: 44, height: 44)
                                .background(palette.primary, in: Circle())
                        }
                        .disabled(isExporting)
                    }
                }
                .padding(14)
                .background(Color.black.opacity(0.92))
            }
            .navigationTitle("Редактор видео")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbarBackground(Color.black.opacity(0.85), for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Отмена") {
                        player?.pause()
                        dismiss()
                    }
                }
            }
            .task {
                let asset = AVURLAsset(url: videoURL)
                let dur = (try? await asset.load(.duration).seconds) ?? 1.0
                let safeDur = max(1.0, dur.isFinite ? dur : 1.0)
                totalDuration = safeDur
                startSec = 0
                endSec = safeDur
                if let vTrack = try? await asset.loadTracks(withMediaType: .video).first {
                    let nat = (try? await vTrack.load(.naturalSize)) ?? CGSize(width: 720, height: 1280)
                    let tr = (try? await vTrack.load(.preferredTransform)) ?? .identity
                    let transformed = CGRect(origin: .zero, size: nat).applying(tr)
                    if transformed.width > 0 && transformed.height > 0 {
                        videoDisplaySize = CGSize(width: abs(transformed.width), height: abs(transformed.height))
                    }
                }
                let p = AVPlayer(url: videoURL)
                player = p
                p.play()
            }
            .onDisappear {
                player?.pause()
            }
        }
    }

    private func formatSec(_ sec: Double) -> String {
        let total = max(0, Int(sec.rounded()))
        return String(format: "%02d:%02d", total / 60, total % 60)
    }

    private func exportAndSend() async {
        isExporting = true
        exportError = nil
        player?.pause()
        let outUrl = FileManager.default.temporaryDirectory.appendingPathComponent("flux_trim_\(UUID().uuidString).mp4")
        try? FileManager.default.removeItem(at: outUrl)

        let asset = AVURLAsset(url: videoURL)
        let timeRange = CMTimeRange(
            start: CMTime(seconds: startSec, preferredTimescale: 600),
            end: CMTime(seconds: endSec, preferredTimescale: 600)
        )

        let finalCrop = isCropMode ? draftCropRect : appliedCropRect
        let hasCrop = !fluxIsFullCropRect(finalCrop)

        let exportAsset: AVAsset
        var videoComposition: AVMutableVideoComposition? = nil

        if muteAudio || hasCrop {
            let comp = AVMutableComposition()
            if let vTrack = try? await asset.loadTracks(withMediaType: .video).first,
               let compVideo = comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid) {
                try? compVideo.insertTimeRange(timeRange, of: vTrack, at: .zero)
                let prefTransform = (try? await vTrack.load(.preferredTransform)) ?? .identity
                if hasCrop {
                    let natSize = (try? await vTrack.load(.naturalSize)) ?? videoDisplaySize
                    let orientedBounds = CGRect(origin: .zero, size: natSize).applying(prefTransform)
                    let baseW = max(16, abs(orientedBounds.width))
                    let baseH = max(16, abs(orientedBounds.height))
                    let normalizedBase = prefTransform.concatenating(
                        CGAffineTransform(translationX: -orientedBounds.origin.x, y: -orientedBounds.origin.y)
                    )
                    let cropX = floor(finalCrop.minX * baseW)
                    let cropY = floor(finalCrop.minY * baseH)
                    let cropW = CGFloat(max(16, Int(floor(finalCrop.width * baseW)) & ~1))
                    let cropH = CGFloat(max(16, Int(floor(finalCrop.height * baseH)) & ~1))
                    let finalTransform = normalizedBase.concatenating(
                        CGAffineTransform(translationX: -cropX, y: -cropY)
                    )

                    let vc = AVMutableVideoComposition()
                    vc.renderSize = CGSize(width: cropW, height: cropH)
                    vc.frameDuration = CMTime(value: 1, timescale: 30)
                    let instruction = AVMutableVideoCompositionInstruction()
                    instruction.timeRange = CMTimeRange(start: .zero, duration: timeRange.duration)
                    let layerInstruction = AVMutableVideoCompositionLayerInstruction(assetTrack: compVideo)
                    layerInstruction.setTransform(finalTransform, at: .zero)
                    instruction.layerInstructions = [layerInstruction]
                    vc.instructions = [instruction]
                    videoComposition = vc
                } else {
                    compVideo.preferredTransform = prefTransform
                }
            }
            if !muteAudio,
               let aTrack = try? await asset.loadTracks(withMediaType: .audio).first,
               let compAudio = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid) {
                try? compAudio.insertTimeRange(timeRange, of: aTrack, at: .zero)
            }
            exportAsset = comp
        } else {
            exportAsset = asset
        }

        let desiredPreset = (videoComposition != nil) ? AVAssetExportPresetHighestQuality : quality.avPreset
        let preset = AVAssetExportSession.exportPresets(compatibleWith: exportAsset).contains(desiredPreset)
            ? desiredPreset
            : AVAssetExportPresetHighestQuality

        guard let session = AVAssetExportSession(asset: exportAsset, presetName: preset) else {
            if let raw = try? Data(contentsOf: videoURL), !raw.isEmpty {
                onSend(raw, Int(max(1, endSec - startSec)), caption.trimmingCharacters(in: .whitespacesAndNewlines))
                dismiss()
            } else {
                exportError = "Не удалось подготовить видео"
                isExporting = false
            }
            return
        }
        session.outputURL = outUrl
        session.outputFileType = .mp4
        session.shouldOptimizeForNetworkUse = true
        if let vc = videoComposition {
            session.videoComposition = vc
        }
        if !muteAudio && !hasCrop {
            session.timeRange = timeRange
        }

        await withCheckedContinuation { (cont: CheckedContinuation<Void, Never>) in
            session.exportAsynchronously { cont.resume() }
        }

        if session.status == .completed, let data = try? Data(contentsOf: outUrl), !data.isEmpty {
            try? FileManager.default.removeItem(at: outUrl)
            onSend(data, Int(max(1, endSec - startSec)), caption.trimmingCharacters(in: .whitespacesAndNewlines))
            dismiss()
        } else if let fallbackData = try? Data(contentsOf: videoURL), !fallbackData.isEmpty {
            onSend(fallbackData, Int(max(1, endSec - startSec)), caption.trimmingCharacters(in: .whitespacesAndNewlines))
            dismiss()
        } else {
            exportError = session.error?.localizedDescription ?? "Ошибка экспорта видео"
            isExporting = false
        }
    }
}

// =============================================================================
// 7. Active Live Location Banner + Interactive Map Viewer Sheet (iOS)
// =============================================================================

struct FluxActiveLiveLocationBanner: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let session: FluxLiveLocationSessionItem
    let onStop: () -> Void

    @StateObject private var locator = FluxOneShotLocationManager()
    @State private var nowSec: Int64 = Int64(Date().timeIntervalSince1970)

    private let timer = Timer.publish(every: 20, on: .main, in: .common).autoconnect()

    var body: some View {
        let minsLeft = max(1, (session.expiresAtSec - nowSec) / 60)
        HStack(spacing: 10) {
            Circle()
                .fill(Color.green)
                .frame(width: 10, height: 10)
            VStack(alignment: .leading, spacing: 2) {
                Text("Трансляция живой геопозиции")
                    .font(.caption.bold())
                    .foregroundStyle(.green)
                Text("Осталось ~ \(minsLeft) мин • \(String(format: "%.4f, %.4f", session.latitude, session.longitude))")
                    .font(.caption2.monospaced())
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Button(role: .destructive) {
                onStop()
            } label: {
                Label("Стоп", systemImage: "stop.fill")
                    .font(.caption.bold())
            }
            .buttonStyle(.bordered)
            .tint(.red)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(Color.green.opacity(0.12))
        .onReceive(timer) { _ in
            nowSec = Int64(Date().timeIntervalSince1970)
            if nowSec >= session.expiresAtSec {
                onStop()
            } else {
                locator.request()
            }
        }
        .onChange(of: locator.hasFix) { fixed in
            if fixed {
                maxClient.updateLiveLocation(
                    chatId: session.chatId,
                    messageId: session.messageId,
                    latitude: locator.coordinate.latitude,
                    longitude: locator.coordinate.longitude,
                    accuracy: locator.accuracy
                )
            }
        }
    }
}

struct FluxViewingLocationItem: Identifiable {
    let id = UUID()
    let latitude: Double
    let longitude: Double
    let isLive: Bool
    let address: String
}

private struct FluxMapPinAnnotation: Identifiable {
    let id = UUID()
    let coordinate: CLLocationCoordinate2D
}

struct FluxLocationMapViewerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let item: FluxViewingLocationItem
    let palette: FluxPalette

    @State private var region: MKCoordinateRegion

    init(item: FluxViewingLocationItem, palette: FluxPalette) {
        self.item = item
        self.palette = palette
        _region = State(initialValue: MKCoordinateRegion(
            center: CLLocationCoordinate2D(latitude: item.latitude, longitude: item.longitude),
            span: MKCoordinateSpan(latitudeDelta: 0.01, longitudeDelta: 0.01)
        ))
    }

    var body: some View {
        NavigationStack {
            Map(coordinateRegion: $region, annotationItems: [FluxMapPinAnnotation(coordinate: CLLocationCoordinate2D(latitude: item.latitude, longitude: item.longitude))]) { pin in
                MapMarker(coordinate: pin.coordinate, tint: item.isLive ? .green : palette.primary)
            }
            .ignoresSafeArea(edges: .bottom)
            .navigationTitle(item.isLive ? "Живая геопозиция" : "Геопозиция")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Закрыть") { dismiss() }
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button {
                        let placemark = MKPlacemark(coordinate: CLLocationCoordinate2D(latitude: item.latitude, longitude: item.longitude))
                        let mapItem = MKMapItem(placemark: placemark)
                        mapItem.name = item.address.isEmpty ? "Точка из Flux" : item.address
                        mapItem.openInMaps()
                    } label: {
                        Image(systemName: "map.fill")
                    }
                }
            }
        }
    }
}

// =============================================================================
// 8. Selective Cache Manager View (iOS — 5 Categories + Segmented Bar)
// =============================================================================

private enum FluxIosCacheCategory: String, CaseIterable, Identifiable {
    case photos
    case videos
    case audio
    case files
    case storyArchive
    case stickersOther

    var id: String { rawValue }

    var title: String {
        switch self {
        case .photos: return "Фото и аватары"
        case .videos: return "Видео и кружки"
        case .audio: return "Голосовые и аудио"
        case .files: return "Документы и загрузки"
        case .storyArchive: return "Архив историй (Публикации)"
        case .stickersOther: return "Стикеры и прочее"
        }
    }

    var icon: String {
        switch self {
        case .photos: return "photo.fill"
        case .videos: return "video.fill"
        case .audio: return "waveform"
        case .files: return "doc.fill"
        case .storyArchive: return "clock.arrow.circlepath"
        case .stickersOther: return "face.smiling"
        }
    }

    var color: Color {
        switch self {
        case .photos: return Color(red: 0.23, green: 0.51, blue: 0.96)
        case .videos: return Color(red: 0.55, green: 0.36, blue: 0.96)
        case .audio: return Color(red: 0.06, green: 0.72, blue: 0.50)
        case .files: return Color(red: 0.96, green: 0.62, blue: 0.05)
        case .storyArchive: return Color(red: 0.02, green: 0.71, blue: 0.83)
        case .stickersOther: return Color(red: 0.92, green: 0.28, blue: 0.60)
        }
    }
}

struct FluxCacheManagerView: View {
    @EnvironmentObject var maxClient: FluxMaxClient
    let palette: FluxPalette

    @State private var bytesByCat: [FluxIosCacheCategory: Int64] = [:]
    @State private var countByCat: [FluxIosCacheCategory: Int] = [:]
    @State private var selected: Set<FluxIosCacheCategory> = Set(FluxIosCacheCategory.allCases)
    @State private var isScanning = true
    @State private var isClearing = false
    @State private var statusMessage: String? = nil

    private var totalBytes: Int64 {
        bytesByCat.values.reduce(0, +)
    }

    private var selectedBytes: Int64 {
        selected.reduce(0) { $0 + (bytesByCat[$1] ?? 0) }
    }

    var body: some View {
        List {
            Section {
                VStack(spacing: 14) {
                    ZStack {
                        Circle()
                            .stroke(Color.secondary.opacity(0.16), lineWidth: 18)
                            .frame(width: 156, height: 156)

                        if totalBytes > 0 {
                            let slices: [(cat: FluxIosCacheCategory, start: Double, end: Double)] = {
                                var running = 0.0
                                let total = Double(max(1, totalBytes))
                                return FluxIosCacheCategory.allCases.compactMap { cat in
                                    let b = bytesByCat[cat] ?? 0
                                    guard b > 0 else { return nil }
                                    let frac = Double(b) / total
                                    let start = running
                                    running = min(1.0, running + frac)
                                    return (cat, start, running)
                                }
                            }()
                            ForEach(Array(slices.enumerated()), id: \.offset) { _, slice in
                                Circle()
                                    .trim(from: slice.start, to: max(slice.start + 0.004, slice.end - 0.008))
                                    .stroke(
                                        slice.cat.color,
                                        style: StrokeStyle(lineWidth: 18, lineCap: .round)
                                    )
                                    .rotationEffect(.degrees(-90))
                                    .frame(width: 156, height: 156)
                            }
                        }

                        VStack(spacing: 2) {
                            Text(isScanning ? "…" : formatBytes(totalBytes))
                                .font(.title3.bold().monospacedDigit())
                            Text("Занято Flux")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 6)

                    if let msg = statusMessage {
                        Text(msg)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.green)
                    }
                }
                .padding(.vertical, 8)
            }

            Section("Категории файлов") {
                ForEach(FluxIosCacheCategory.allCases) { cat in
                    let isOn = selected.contains(cat)
                    let bytes = bytesByCat[cat] ?? 0
                    let files = countByCat[cat] ?? 0
                    Button {
                        if isOn { selected.remove(cat) } else { selected.insert(cat) }
                    } label: {
                        HStack(spacing: 12) {
                            Image(systemName: isOn ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(isOn ? cat.color : .secondary)
                                .font(.title3)
                            Image(systemName: cat.icon)
                                .foregroundStyle(cat.color)
                                .frame(width: 24)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(cat.title)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                Text("\(files) файлов")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text(formatBytes(bytes))
                                .font(.subheadline.monospacedDigit().bold())
                                .foregroundStyle(.secondary)
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }

            Section {
                Button {
                    Task { await clearSelected(categories: selected) }
                } label: {
                    HStack {
                        Spacer()
                        if isClearing {
                            ProgressView()
                        } else {
                            Label("Очистить выбранное (\(formatBytes(selectedBytes)))", systemImage: "trash")
                                .font(.subheadline.bold())
                        }
                        Spacer()
                    }
                }
                .disabled(isClearing || selected.isEmpty)

                Button(role: .destructive) {
                    Task { await clearSelected(categories: Set(FluxIosCacheCategory.allCases)) }
                } label: {
                    HStack {
                        Spacer()
                        Text("Очистить весь кэш")
                            .font(.subheadline.bold())
                        Spacer()
                    }
                }
                .disabled(isClearing)
            }
        }
        .navigationTitle("Данные и кеш")
        .navigationBarTitleDisplayMode(.inline)
        .task { await scanCache() }
    }

    private func classify(url: URL) -> FluxIosCacheCategory {
        let lowPath = url.path.lowercased()
        let ext = url.pathExtension.lowercased()
        if lowPath.contains("flux_story_archive") {
            return .storyArchive
        }
        if lowPath.contains("flux_lottie_stickers") || ext == "tgs" || ext == "json" || ext == "webp" {
            return .stickersOther
        }
        if ["jpg", "jpeg", "png", "heic", "gif", "bmp"].contains(ext) { return .photos }
        if ["mp4", "mov", "m4v", "mkv", "webm"].contains(ext) { return .videos }
        if ["m4a", "mp3", "ogg", "opus", "wav", "aac"].contains(ext) { return .audio }
        if ["pdf", "zip", "rar", "7z", "doc", "docx", "xls", "xlsx", "txt", "apk", "ipa"].contains(ext) { return .files }
        return .stickersOther
    }

    private func cacheDirectories() -> [URL] {
        var dirs: [URL] = [FileManager.default.temporaryDirectory]
        if let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first {
            dirs.append(caches)
        }
        return dirs
    }

    private func scanCache() async {
        isScanning = true
        let dirs = cacheDirectories()
        let result = await Task.detached(priority: .utility) { () -> ([FluxIosCacheCategory: Int64], [FluxIosCacheCategory: Int]) in
            var bytes: [FluxIosCacheCategory: Int64] = [:]
            var counts: [FluxIosCacheCategory: Int] = [:]
            let fm = FileManager.default
            for dir in dirs {
                guard let enumerator = fm.enumerator(at: dir, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey], options: [.skipsHiddenFiles]) else { continue }
                for case let fileURL as URL in enumerator {
                    guard let values = try? fileURL.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey]),
                          values.isRegularFile == true else { continue }
                    let sz = Int64(values.fileSize ?? 0)
                    let lowPath = fileURL.path.lowercased()
                    let ext = fileURL.pathExtension.lowercased()
                    let cat: FluxIosCacheCategory
                    if lowPath.contains("flux_story_archive") {
                        cat = .storyArchive
                    } else if lowPath.contains("flux_lottie_stickers") || ext == "tgs" || ext == "json" || ext == "webp" {
                        cat = .stickersOther
                    } else if ["jpg", "jpeg", "png", "heic", "gif", "bmp"].contains(ext) {
                        cat = .photos
                    } else if ["mp4", "mov", "m4v", "mkv", "webm"].contains(ext) {
                        cat = .videos
                    } else if ["m4a", "mp3", "ogg", "opus", "wav", "aac"].contains(ext) {
                        cat = .audio
                    } else if ["pdf", "zip", "rar", "7z", "doc", "docx", "xls", "xlsx", "txt", "apk", "ipa"].contains(ext) {
                        cat = .files
                    } else {
                        cat = .stickersOther
                    }
                    bytes[cat, default: 0] += sz
                    counts[cat, default: 0] += 1
                }
            }
            let urlCacheDisk = Int64(URLCache.shared.currentDiskUsage)
            if urlCacheDisk > 0 {
                bytes[.photos, default: 0] += urlCacheDisk
            }
            return (bytes, counts)
        }.value
        bytesByCat = result.0
        countByCat = result.1
        isScanning = false
    }

    private func clearSelected(categories: Set<FluxIosCacheCategory>) async {
        isClearing = true
        let dirs = cacheDirectories()
        let clearedBytes = await Task.detached(priority: .utility) { () -> Int64 in
            var freed: Int64 = 0
            let fm = FileManager.default
            for dir in dirs {
                guard let enumerator = fm.enumerator(at: dir, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey], options: [.skipsHiddenFiles]) else { continue }
                for case let fileURL as URL in enumerator {
                    guard let values = try? fileURL.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey]),
                          values.isRegularFile == true else { continue }
                    let lowPath = fileURL.path.lowercased()
                    let ext = fileURL.pathExtension.lowercased()
                    let cat: FluxIosCacheCategory
                    if lowPath.contains("flux_story_archive") {
                        cat = .storyArchive
                    } else if lowPath.contains("flux_lottie_stickers") || ext == "tgs" || ext == "json" || ext == "webp" {
                        cat = .stickersOther
                    } else if ["jpg", "jpeg", "png", "heic", "gif", "bmp"].contains(ext) {
                        cat = .photos
                    } else if ["mp4", "mov", "m4v", "mkv", "webm"].contains(ext) {
                        cat = .videos
                    } else if ["m4a", "mp3", "ogg", "opus", "wav", "aac"].contains(ext) {
                        cat = .audio
                    } else if ["pdf", "zip", "rar", "7z", "doc", "docx", "xls", "xlsx", "txt", "apk", "ipa"].contains(ext) {
                        cat = .files
                    } else {
                        cat = .stickersOther
                    }
                    if categories.contains(cat) {
                        let sz = Int64(values.fileSize ?? 0)
                        if (try? fm.removeItem(at: fileURL)) != nil {
                            freed += sz
                        }
                    }
                }
            }
            if categories.contains(.photos) || categories.count == FluxIosCacheCategory.allCases.count {
                freed += Int64(URLCache.shared.currentDiskUsage)
                URLCache.shared.removeAllCachedResponses()
            }
            return freed
        }.value
        if categories.contains(.storyArchive) || categories.count == FluxIosCacheCategory.allCases.count {
            maxClient.clearStoryArchive()
        }
        statusMessage = "Очищено \(formatBytes(clearedBytes))"
        isClearing = false
        await scanCache()
    }

    private func formatBytes(_ bytes: Int64) -> String {
        if bytes < 1024 { return "\(bytes) Б" }
        let kb = Double(bytes) / 1024.0
        if kb < 1024 { return String(format: "%.1f КБ", kb) }
        let mb = kb / 1024.0
        if mb < 1024 { return String(format: "%.1f МБ", mb) }
        return String(format: "%.2f ГБ", mb / 1024.0)
    }
}

// =============================================================================
// 9. iOS Share Target Sheet ("Поделиться в Flux")
// =============================================================================

struct FluxIosShareTargetSheet: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let payload: FluxIosSharedPayload
    let palette: FluxPalette
    let onDismiss: () -> Void
    let onSharedToChat: (FluxChatItem) -> Void

    @State private var search = ""
    @State private var caption = ""
    @State private var isSending = false

    private var filteredChats: [FluxChatItem] {
        let q = search.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return maxClient.chats }
        return maxClient.chats.filter { $0.title.lowercased().contains(q) }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                HStack(spacing: 12) {
                    if let imgData = payload.imageData, let ui = UIImage(data: imgData) {
                        Image(uiImage: ui)
                            .resizable()
                            .scaledToFill()
                            .frame(width: 48, height: 48)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    } else {
                        Image(systemName: payload.fileData != nil ? "doc.fill" : "link")
                            .font(.title2)
                            .foregroundStyle(palette.primary)
                            .frame(width: 48, height: 48)
                            .background(palette.primary.opacity(0.14), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(payload.imageData != nil ? "Изображение" : (!payload.fileName.isEmpty ? payload.fileName : "Текст / ссылка"))
                            .font(.subheadline.bold())
                            .lineLimit(1)
                        Text([payload.text, payload.urlString].filter { !$0.isEmpty }.joined(separator: " "))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)
                    }
                    Spacer()
                }
                .padding(12)
                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .padding(.horizontal, 16)

                TextField("Комментарий (необязательно)…", text: $caption)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .padding(.horizontal, 16)

                TextField("Поиск чата…", text: $search)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .padding(.horizontal, 16)

                List(filteredChats) { chat in
                    Button {
                        guard !isSending else { return }
                        isSending = true
                        Task {
                            await maxClient.shareIncomingPayload(toChatId: chat.id, payload: payload, caption: caption)
                            isSending = false
                            onSharedToChat(chat)
                        }
                    } label: {
                        HStack(spacing: 12) {
                            FluxAvatarView(
                                urlString: chat.avatarUrl,
                                initials: String((chat.title.isEmpty ? "?" : chat.title).prefix(1)),
                                size: 40,
                                palette: palette
                            )
                            VStack(alignment: .leading, spacing: 2) {
                                Text(chat.title)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                if !chat.lastMessage.isEmpty {
                                    Text(chat.lastMessage)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(1)
                                }
                            }
                            Spacer()
                            Image(systemName: "paperplane.fill")
                                .foregroundStyle(palette.primary)
                        }
                    }
                    .buttonStyle(.plain)
                }
                .listStyle(.plain)
            }
            .navigationTitle("Поделиться в Flux")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Отмена") { onDismiss() }
                }
            }
            .onAppear {
                if caption.isEmpty && !payload.text.isEmpty && payload.imageData == nil && payload.fileData == nil {
                    caption = [payload.text, payload.urlString].filter { !$0.isEmpty }.joined(separator: "\n")
                }
            }
        }
    }
}
