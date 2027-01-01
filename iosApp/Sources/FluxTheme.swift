import SwiftUI
import UIKit
import FluxShared

extension Color {
    init(argbHex: Int64) {
        let u = UInt64(bitPattern: argbHex)
        let a = Double((u >> 24) & 0xFF) / 255.0
        let r = Double((u >> 16) & 0xFF) / 255.0
        let g = Double((u >> 8) & 0xFF) / 255.0
        let b = Double(u & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }

    init?(hexString: String) {
        let clean = hexString.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "#", with: "")
        guard let value = UInt64(clean, radix: 16) else { return nil }
        if clean.count == 6 {
            let r = Double((value >> 16) & 0xFF) / 255.0
            let g = Double((value >> 8) & 0xFF) / 255.0
            let b = Double(value & 0xFF) / 255.0
            self.init(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
        } else if clean.count == 8 {
            let a = Double((value >> 24) & 0xFF) / 255.0
            let r = Double((value >> 16) & 0xFF) / 255.0
            let g = Double((value >> 8) & 0xFF) / 255.0
            let b = Double(value & 0xFF) / 255.0
            self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
        } else {
            return nil
        }
    }

    func toHexString() -> String {
        let ui = UIColor(self)
        var r: CGFloat = 0
        var g: CGFloat = 0
        var b: CGFloat = 0
        var a: CGFloat = 0
        ui.getRed(&r, green: &g, blue: &b, alpha: &a)
        let ri = Int(round(max(0, min(1, r)) * 255))
        let gi = Int(round(max(0, min(1, g)) * 255))
        let bi = Int(round(max(0, min(1, b)) * 255))
        return String(format: "#%02X%02X%02X", ri, gi, bi)
    }

    func blended(over base: Color, amount: Double) -> Color {
        let a = max(0.0, min(1.0, amount))
        let fg = UIColor(self)
        let bg = UIColor(base)
        var fr: CGFloat = 0, fgG: CGFloat = 0, fb: CGFloat = 0, fa: CGFloat = 0
        var br: CGFloat = 0, bgG: CGFloat = 0, bb: CGFloat = 0, ba: CGFloat = 0
        fg.getRed(&fr, green: &fgG, blue: &fb, alpha: &fa)
        bg.getRed(&br, green: &bgG, blue: &bb, alpha: &ba)
        let r = Double(br) * (1.0 - a) + Double(fr) * a
        let g = Double(bgG) * (1.0 - a) + Double(fgG) * a
        let b = Double(bb) * (1.0 - a) + Double(fb) * a
        return Color(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
    }
}

enum FluxDesignHelper {
    static func normalizedStyle(_ raw: String) -> String {
        switch raw {
        case "old", "modern", "classic":
            return "old"
        default:
            return "new"
        }
    }

    static func isNewDesign(_ raw: String) -> Bool {
        normalizedStyle(raw) == "new"
    }

    static func tonalBackground(primary: Color, dark: Bool) -> Color {
        dark ? Color(argbHex: 0xFF0D0D14) : Color(argbHex: 0xFFF5F5FA)
    }

    static func tonalSurface(primary: Color, dark: Bool, level: Int = 1) -> Color {
        if dark {
            return level >= 2 ? Color(argbHex: 0xFF262636) : Color(argbHex: 0xFF1A1A26)
        } else {
            return level >= 2 ? Color(argbHex: 0xFFDEDEE8) : Color(argbHex: 0xFFEAEAF2)
        }
    }

    static func onPrimary(dark: Bool) -> Color {
        dark ? Color(argbHex: 0xFF232559) : .white
    }

    static func primaryContainer(dark: Bool) -> Color {
        dark ? Color(argbHex: 0xFF3A3D73) : Color(argbHex: 0xFFE1E0FF)
    }

    static func onPrimaryContainer(dark: Bool) -> Color {
        dark ? Color(argbHex: 0xFFE1E0FF) : Color(argbHex: 0xFF0E1159)
    }

    static func avatarGradient(seed: String) -> LinearGradient {
        let pairs: [(Color, Color)] = [
            (Color(argbHex: 0xFFFF845E), Color(argbHex: 0xFFD45246)),
            (Color(argbHex: 0xFFFEBB5B), Color(argbHex: 0xFFF68136)),
            (Color(argbHex: 0xFFB694F9), Color(argbHex: 0xFF6C61DF)),
            (Color(argbHex: 0xFF9AD164), Color(argbHex: 0xFF46BA43)),
            (Color(argbHex: 0xFF5BCBE3), Color(argbHex: 0xFF359AD4)),
            (Color(argbHex: 0xFF5CAFFA), Color(argbHex: 0xFF408ACF)),
            (Color(argbHex: 0xFFFF8AAC), Color(argbHex: 0xFFD95574))
        ]
        var hash: UInt64 = 5381
        for b in seed.utf8 {
            hash = ((hash << 5) &+ hash) &+ UInt64(b)
        }
        let pair = pairs[Int(hash % UInt64(pairs.count))]
        return LinearGradient(colors: [pair.0, pair.1], startPoint: .top, endPoint: .bottom)
    }

    static func notoAnimatedEmojiUrl(for emoji: String) -> String? {
        let trimmed = emoji.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let scalars = trimmed.unicodeScalars.filter { $0.value != 0xFE0F && $0.value != 0xFE0E }
        let target: [Unicode.Scalar] = scalars.isEmpty ? Array(trimmed.unicodeScalars) : Array(scalars)
        let slug = target.map { String($0.value, radix: 16).lowercased() }.joined(separator: "_")
        guard !slug.isEmpty else { return nil }
        return "https://fonts.gstatic.com/s/e/notoemoji/latest/\(slug)/lottie.json"
    }

    static func extractJumboEmojis(_ raw: String) -> [String]? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed.count <= 12 else { return nil }
        var result: [String] = []
        for ch in trimmed {
            if ch.isWhitespace { continue }
            let isEmoji = ch.unicodeScalars.contains { s in
                (0x1F300...0x1FAFF).contains(s.value) ||
                (0x2600...0x27BF).contains(s.value) ||
                (0x2300...0x23FF).contains(s.value) ||
                s.value == 0x2764 || s.value == 0x2B50
            }
            if !isEmoji { return nil }
            result.append(String(ch))
            if result.count > 4 { return nil }
        }
        return result.isEmpty ? nil : result
    }
}

final class FluxAnimojiCache {
    static let shared = FluxAnimojiCache()

    struct Entry {
        let id: Int64
        let emoji: String
        let lottieUrl: String?
        let lottiePlayUrl: String?
        let iconUrl: String?
    }

    private let lock = NSLock()
    private var byId: [Int64: Entry] = [:]
    private var byEmoji: [String: Entry] = [:]

    private init() {}

    static func normalizeEmoji(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        let filtered = trimmed.unicodeScalars.filter { $0.value != 0xFE0F && $0.value != 0xFE0E }
        return filtered.isEmpty ? trimmed : String(String.UnicodeScalarView(filtered))
    }

    func update(from sets: [FluxStickerSetItem]) {
        var nextById: [Int64: Entry] = [:]
        var nextByEmoji: [String: Entry] = [:]
        for set in sets {
            for item in set.stickers {
                let entry = Entry(
                    id: item.id,
                    emoji: item.emoji,
                    lottieUrl: item.lottieUrl,
                    lottiePlayUrl: item.lottiePlayUrl,
                    iconUrl: item.iconUrl ?? item.url
                )
                if item.id != 0 {
                    nextById[item.id] = entry
                }
                let norm = Self.normalizeEmoji(item.emoji)
                if !norm.isEmpty && nextByEmoji[norm] == nil {
                    nextByEmoji[norm] = entry
                }
            }
        }
        lock.lock()
        byId = nextById
        byEmoji = nextByEmoji
        lock.unlock()
    }

    func resolve(emoji: String, entityId: Int64 = 0) -> Entry? {
        lock.lock()
        defer { lock.unlock() }
        if entityId != 0, let found = byId[entityId] {
            return found
        }
        let norm = Self.normalizeEmoji(emoji)
        if !norm.isEmpty, let found = byEmoji[norm] {
            return found
        }
        return nil
    }
}

struct FluxAnimatedEmojiView: View {
    let emoji: String
    let size: CGFloat
    var explicitLottieUrl: String? = nil
    var entityId: Int64 = 0
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false

    var body: some View {
        let serverEntry = FluxAnimojiCache.shared.resolve(emoji: emoji, entityId: entityId)
        let primaryLottie: String? = {
            if let explicit = explicitLottieUrl, !explicit.isEmpty { return explicit }
            if let sLottie = serverEntry?.lottieUrl, !sLottie.isEmpty { return sLottie }
            if let sPlay = serverEntry?.lottiePlayUrl, !sPlay.isEmpty { return sPlay }
            return FluxDesignHelper.notoAnimatedEmojiUrl(for: emoji)
        }()
        let fallbackIcon: String? = serverEntry?.iconUrl

        if ultraOptimization {
            if let fallbackIcon, let iconUrl = URL(string: fallbackIcon) {
                AsyncImage(url: iconUrl) { phase in
                    if case .success(let img) = phase {
                        img.resizable().scaledToFit()
                    } else {
                        Text(emoji).font(.system(size: size * 0.82))
                    }
                }
                .frame(width: size, height: size)
            } else {
                Text(emoji)
                    .font(.system(size: size * 0.82))
                    .frame(width: size, height: size)
            }
        } else if let lottieUrl = primaryLottie {
            FluxLottieTgsStickerView(
                lottieUrl: lottieUrl,
                fallbackImageUrl: fallbackIcon,
                emoji: emoji,
                size: size
            )
            .frame(width: size, height: size)
        } else if let fallbackIcon, let iconUrl = URL(string: fallbackIcon) {
            AsyncImage(url: iconUrl) { phase in
                if case .success(let img) = phase {
                    img.resizable().scaledToFit()
                } else {
                    Text(emoji).font(.system(size: size * 0.82))
                }
            }
            .frame(width: size, height: size)
        } else {
            Text(emoji)
                .font(.system(size: size * 0.82))
                .frame(width: size, height: size)
        }
    }
}

enum FluxMotion {
    static var isUltraOptimization: Bool {
        UserDefaults.standard.bool(forKey: "flux_ultra_optimization")
    }

    static func flow(speed: String = UserDefaults.standard.string(forKey: "flux_anim_speed") ?? "slow") -> Animation? {
        if isUltraOptimization { return nil }
        switch speed {
        case "off":
            return nil
        case "medium":
            return .easeInOut(duration: 0.34)
        default:
            return .easeInOut(duration: 0.68)
        }
    }

    static func spring(speed: String = UserDefaults.standard.string(forKey: "flux_anim_speed") ?? "slow") -> Animation? {
        if isUltraOptimization { return nil }
        switch speed {
        case "off":
            return nil
        case "medium":
            return .spring(response: 0.36, dampingFraction: 0.82)
        default:
            return .spring(response: 0.72, dampingFraction: 0.84)
        }
    }
}

struct FluxPalette {
    let id: String
    let primary: Color
    let secondary: Color
    let stripeA: Color
    let stripeB: Color
    let outgoingBubble: Color
    let incomingBubble: Color
    let wallpaperTop: Color?
    let wallpaperBottom: Color?
    let isExpressive: Bool
    let isCustom: Bool

    static func fromShared(
        presetId: String,
        dark: Bool,
        customEnabled: Bool = false,
        customPrimaryHex: String = "#3B82F6",
        customOutgoingHex: String = "#2563EB",
        customIncomingHex: String = "#FFFFFF",
        customWallTopHex: String = "#F4F8FF",
        customWallBottomHex: String = "#E4EEFF",
        m3Expressive: Bool = false,
        isNewDesign: Bool = true
    ) -> FluxPalette {
        let presets = SharedThemeTokens.shared.presets
        let match = presets.first(where: { $0.id == presetId }) ?? presets.first!
        let basePrimary = Color(argbHex: dark ? match.primaryDarkHex : match.primaryLightHex)
        let baseSecondary = Color(argbHex: dark ? match.secondaryDarkHex : match.secondaryLightHex)

        let resolvedPrimary = customEnabled ? (Color(hexString: customPrimaryHex) ?? basePrimary) : basePrimary
        let resolvedOutgoing: Color = {
            if customEnabled {
                return Color(hexString: customOutgoingHex) ?? resolvedPrimary
            }
            if isNewDesign && dark {
                return FluxDesignHelper.tonalSurface(primary: resolvedPrimary, dark: true, level: 2)
            }
            return resolvedPrimary
        }()
        let resolvedIncoming: Color = {
            if customEnabled {
                return Color(hexString: customIncomingHex) ?? (dark ? Color(.secondarySystemBackground) : Color(.systemBackground))
            }
            if isNewDesign {
                return FluxDesignHelper.tonalSurface(primary: resolvedPrimary, dark: dark, level: 1)
            }
            return dark ? Color(.secondarySystemBackground) : Color(.systemBackground)
        }()

        let resolvedWallTop = customEnabled ? Color(hexString: customWallTopHex) : nil
        let resolvedWallBottom = customEnabled ? Color(hexString: customWallBottomHex) : nil

        return FluxPalette(
            id: match.id,
            primary: resolvedPrimary,
            secondary: customEnabled ? resolvedPrimary.opacity(0.82) : baseSecondary,
            stripeA: customEnabled ? resolvedPrimary.opacity(0.24) : Color(argbHex: match.stripeAHex),
            stripeB: customEnabled ? resolvedOutgoing.opacity(0.18) : Color(argbHex: match.stripeBHex),
            outgoingBubble: resolvedOutgoing,
            incomingBubble: resolvedIncoming,
            wallpaperTop: resolvedWallTop,
            wallpaperBottom: resolvedWallBottom,
            isExpressive: m3Expressive,
            isCustom: customEnabled
        )
    }
}

struct FluxScallopCookieShape: Shape {
    var lobes: Int = 8
    var amplitude: CGFloat = 0.085

    func path(in rect: CGRect) -> Path {
        let cx = rect.midX
        let cy = rect.midY
        let baseRadius = min(rect.width, rect.height) * 0.5 * (1.0 - amplitude)
        let steps = 120
        var path = Path()
        for i in 0...steps {
            let theta = (CGFloat(i) / CGFloat(steps)) * .pi * 2.0
            let r = baseRadius * (1.0 + amplitude * cos(CGFloat(lobes) * theta))
            let x = cx + r * cos(theta)
            let y = cy + r * sin(theta)
            if i == 0 {
                path.move(to: CGPoint(x: x, y: y))
            } else {
                path.addLine(to: CGPoint(x: x, y: y))
            }
        }
        path.closeSubpath()
        return path
    }
}

struct FluxWallpaperBackground: View {
    let wallpaperId: String
    let palette: FluxPalette
    var ignoreSafeArea: Bool = true
    @Environment(\.colorScheme) private var colorScheme
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"

    var body: some View {
        let isDark = colorScheme == .dark
        let presets = SharedThemeTokens.shared.wallpapers
        let wp = presets.first(where: { $0.id == wallpaperId }) ?? presets.first!

        if FluxDesignHelper.isNewDesign(chatDesignStyle) && !palette.isCustom {
            let tonalBg = FluxDesignHelper.tonalBackground(primary: palette.primary, dark: isDark)
            if ignoreSafeArea {
                tonalBg.ignoresSafeArea()
            } else {
                tonalBg
            }
        } else if ultraOptimization {
            let solid = isDark ? Color(.systemGroupedBackground) : Color(argbHex: wp.topHex)
            if ignoreSafeArea {
                solid.ignoresSafeArea()
            } else {
                solid
            }
        } else {
            let gradient: LinearGradient = {
                if palette.isCustom, let top = palette.wallpaperTop, let bottom = palette.wallpaperBottom {
                    return LinearGradient(
                        colors: isDark
                            ? [Color(.systemGroupedBackground), top.opacity(0.26), bottom.opacity(0.22)]
                            : [top, top.opacity(0.86), bottom],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                } else if isDark {
                    return LinearGradient(
                        colors: [
                            Color(.systemGroupedBackground),
                            palette.primary.opacity(0.14),
                            palette.secondary.opacity(0.10),
                            Color(.systemGroupedBackground)
                        ],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                } else {
                    return LinearGradient(
                        colors: [
                            Color(argbHex: wp.topHex),
                            Color(argbHex: wp.midHex),
                            Color(argbHex: wp.bottomHex)
                        ],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                }
            }()

            if ignoreSafeArea {
                gradient.ignoresSafeArea()
            } else {
                gradient
            }
        }
    }
}

struct FluxStripeBackground: View {
    let palette: FluxPalette
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let isDark = colorScheme == .dark
        GeometryReader { geo in
            ZStack {
                LinearGradient(
                    colors: isDark
                        ? [Color(red: 0.13, green: 0.11, blue: 0.22), palette.stripeA.opacity(0.28)]
                        : [Color(red: 0.91, green: 0.89, blue: 1.0), Color(red: 0.84, green: 0.78, blue: 1.0).opacity(0.62)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )

                Canvas { context, size in
                    let step: CGFloat = 28
                    let bandWidth: CGFloat = 11
                    var x = -size.height
                    var idx = 0
                    while x < size.width + size.height {
                        var path = Path()
                        path.move(to: CGPoint(x: x, y: size.height + 8))
                        path.addLine(to: CGPoint(x: x + size.height * 0.9, y: -8))
                        let color = (idx % 2 == 0)
                            ? Color(red: 0.48, green: 0.36, blue: 0.90).opacity(isDark ? 0.34 : 0.32)
                            : Color(red: 0.67, green: 0.57, blue: 1.0).opacity(isDark ? 0.22 : 0.24)
                        context.stroke(path, with: .color(color), lineWidth: bandWidth)
                        x += step
                        idx += 1
                    }
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .clipped()
        }
    }
}

struct FluxTranslucentHeader<Content: View>: View {
    let palette: FluxPalette
    var useGlass: Bool = true
    @Environment(\.colorScheme) private var colorScheme
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false
    @AppStorage("flux_liquid_glass_enabled") private var liquidGlassEnabled: Bool = true
    @ViewBuilder let content: () -> Content

    var body: some View {
        let isDark = colorScheme == .dark
        let isNew = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let useLiquidGlass = liquidGlassEnabled && !ultraOptimization && useGlass
        let effectiveBlur = !ultraOptimization && !isNew && useGlass
        VStack(spacing: 0) {
            content()
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 10)
        }
        .background(
            ZStack {
                if useLiquidGlass {
                    Rectangle().fill(.ultraThinMaterial)
                    LinearGradient(
                        colors: isDark
                            ? [Color(argbHex: 0xFF141422).opacity(0.62), palette.primary.opacity(0.08)]
                            : [Color.white.opacity(0.76), palette.primary.opacity(0.04)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                } else if isNew {
                    Rectangle().fill(FluxDesignHelper.tonalBackground(primary: palette.primary, dark: isDark))
                } else if effectiveBlur {
                    Rectangle().fill(.ultraThinMaterial)
                    if isDark {
                        LinearGradient(
                            colors: [
                                Color.black.opacity(0.28),
                                palette.primary.opacity(0.08)
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    } else {
                        LinearGradient(
                            colors: [
                                Color.white.opacity(0.80),
                                palette.primary.opacity(0.03)
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    }
                } else {
                    Rectangle().fill(Color(.systemBackground))
                }
            }
        )
        .overlay(
            dividerLine(isDark: isDark, isNew: isNew, useLiquidGlass: useLiquidGlass),
            alignment: .bottom
        )
    }

    @ViewBuilder
    private func dividerLine(isDark: Bool, isNew: Bool, useLiquidGlass: Bool) -> some View {
        if useLiquidGlass {
            LinearGradient(
                colors: [
                    Color.clear,
                    isDark ? Color.white.opacity(0.20) : Color.white.opacity(0.75),
                    Color.clear
                ],
                startPoint: .leading,
                endPoint: .trailing
            )
            .frame(height: 0.6)
        } else if isNew {
            EmptyView()
        } else {
            let lineColor: Color = isDark ? Color.white.opacity(0.10) : Color.black.opacity(0.08)
            Rectangle()
                .frame(height: 0.33)
                .foregroundStyle(lineColor)
        }
    }
}

/// iOS 26 / iOS 27 Liquid Glass surface for selective floating chrome (tab bar, composer capsule, floating buttons).
/// Uses native `.glassEffect(...)` on iOS 26+ and a luminous specular refraction glass fallback on iOS 16–18.
struct FluxLiquidGlassChromeModifier<S: InsettableShape>: ViewModifier {
    let shape: S
    let tint: Color
    let isDark: Bool
    var interactive: Bool = true
    var elevation: CGFloat = 14

    func body(content: Content) -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            content
                .glassEffect(interactive ? .regular.interactive() : .regular, in: shape)
        } else {
            fallbackGlass(content)
        }
        #else
        fallbackGlass(content)
        #endif
    }

    @ViewBuilder
    private func fallbackGlass(_ content: Content) -> some View {
        content
            .background {
                ZStack {
                    shape.fill(.ultraThinMaterial)
                    shape.fill(
                        LinearGradient(
                            colors: isDark
                                ? [
                                    Color.white.opacity(0.14),
                                    Color(argbHex: 0xFF191928).opacity(0.46),
                                    tint.opacity(0.10)
                                ]
                                : [
                                    Color.white.opacity(0.74),
                                    Color.white.opacity(0.42),
                                    tint.opacity(0.07)
                                ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    // Specular Fresnel refraction rim (top bright highlight + bottom subtle caustic)
                    shape.strokeBorder(
                        LinearGradient(
                            colors: isDark
                                ? [
                                    Color.white.opacity(0.44),
                                    Color.white.opacity(0.10),
                                    tint.opacity(0.24),
                                    Color.white.opacity(0.26)
                                ]
                                : [
                                    Color.white.opacity(0.95),
                                    Color.white.opacity(0.35),
                                    Color.black.opacity(0.06),
                                    Color.white.opacity(0.72)
                                ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        ),
                        lineWidth: 1.15
                    )
                }
            }
            .shadow(color: Color.black.opacity(isDark ? 0.42 : 0.14), radius: elevation, x: 0, y: 6)
    }
}

struct FluxCardModifier: ViewModifier {
    @Environment(\.colorScheme) private var colorScheme
    @AppStorage("flux_m3_expressive") private var m3Expressive: Bool = false
    @AppStorage("flux_chat_design_style") private var chatDesignStyle: String = "new"
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false
    var cornerRadius: CGFloat = 18

    func body(content: Content) -> some View {
        let isDark: Bool = colorScheme == .dark
        let isNew: Bool = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let radius: CGFloat = isNew ? max(cornerRadius, 20) : (m3Expressive ? max(cornerRadius, 24) : cornerRadius)
        let borderColor: Color = isNew
            ? Color.clear
            : (isDark ? Color.white.opacity(0.07) : Color.black.opacity(0.04))
        let borderWidth: CGFloat = isNew ? 0 : 0.5
        let shadowColor: Color = (ultraOptimization || isNew) ? Color.clear : Color.black.opacity(isDark ? 0.16 : 0.04)
        let shadowRadius: CGFloat = (ultraOptimization || isNew) ? 0 : (m3Expressive ? 12 : 6)
        let shadowY: CGFloat = (ultraOptimization || isNew) ? 0 : (m3Expressive ? 5 : 2)

        content
            .background(cardBackground(isDark: isDark, isNew: isNew, radius: radius))
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .strokeBorder(borderColor, lineWidth: borderWidth)
            )
            .shadow(color: shadowColor, radius: shadowRadius, x: 0, y: shadowY)
    }

    @ViewBuilder
    private func cardBackground(isDark: Bool, isNew: Bool, radius: CGFloat) -> some View {
        let bg: Color = isNew
            ? FluxDesignHelper.tonalSurface(primary: .clear, dark: isDark, level: 1)
            : (isDark ? Color(.secondarySystemGroupedBackground) : Color(.systemBackground))
        RoundedRectangle(cornerRadius: radius, style: .continuous)
            .fill(bg)
    }
}

struct FluxVerifiedBadgeView: View {
    var size: CGFloat = 14
    var tint: Color = Color(red: 0.12, green: 0.56, blue: 0.98)

    var body: some View {
        Image(systemName: "checkmark.seal.fill")
            .font(.system(size: size, weight: .semibold))
            .foregroundStyle(tint)
            .accessibilityLabel("Подтвержденный аккаунт MAX")
    }
}

extension View {
    func fluxCard(cornerRadius: CGFloat = 18) -> some View {
        modifier(FluxCardModifier(cornerRadius: cornerRadius))
    }

    func fluxLiquidGlassCapsule(tint: Color, isDark: Bool, interactive: Bool = true, elevation: CGFloat = 16) -> some View {
        modifier(FluxLiquidGlassChromeModifier(shape: Capsule(style: .continuous), tint: tint, isDark: isDark, interactive: interactive, elevation: elevation))
    }

    func fluxLiquidGlassCircle(tint: Color, isDark: Bool, interactive: Bool = true, elevation: CGFloat = 12) -> some View {
        modifier(FluxLiquidGlassChromeModifier(shape: Circle(), tint: tint, isDark: isDark, interactive: interactive, elevation: elevation))
    }

    func fluxLiquidGlassRounded(cornerRadius: CGFloat = 24, tint: Color, isDark: Bool, interactive: Bool = true, elevation: CGFloat = 10) -> some View {
        modifier(FluxLiquidGlassChromeModifier(shape: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous), tint: tint, isDark: isDark, interactive: interactive, elevation: elevation))
    }
}
