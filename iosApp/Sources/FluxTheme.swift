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
        if dark {
            return primary.blended(over: Color(red: 0.055, green: 0.063, blue: 0.086), amount: 0.05)
        } else {
            return primary.blended(over: Color(red: 0.961, green: 0.969, blue: 0.984), amount: 0.04)
        }
    }

    static func tonalSurface(primary: Color, dark: Bool, level: Int = 1) -> Color {
        if dark {
            let base = Color(red: 0.090, green: 0.102, blue: 0.133)
            let lift = min(0.18, 0.07 + Double(level) * 0.03)
            return primary.blended(over: base, amount: lift)
        } else {
            let base = Color.white
            let tint = min(0.12, 0.03 + Double(level) * 0.025)
            return primary.blended(over: base, amount: tint)
        }
    }

    static func avatarGradient(seed: String) -> LinearGradient {
        let pairs: [(Color, Color)] = [
            (Color(red: 1.00, green: 0.42, blue: 0.42), Color(red: 0.93, green: 0.32, blue: 0.33)),
            (Color(red: 1.00, green: 0.62, blue: 0.26), Color(red: 0.93, green: 0.35, blue: 0.14)),
            (Color(red: 0.61, green: 0.35, blue: 0.71), Color(red: 0.44, green: 0.35, blue: 0.89)),
            (Color(red: 0.18, green: 0.84, blue: 0.45), Color(red: 0.12, green: 0.56, blue: 1.00)),
            (Color(red: 0.00, green: 0.82, blue: 0.83), Color(red: 0.04, green: 0.74, blue: 0.89)),
            (Color(red: 0.33, green: 0.63, blue: 1.00), Color(red: 0.18, green: 0.53, blue: 0.87)),
            (Color(red: 1.00, green: 0.42, blue: 0.51), Color(red: 0.77, green: 0.27, blue: 0.41))
        ]
        var hash: UInt64 = 5381
        for b in seed.utf8 {
            hash = ((hash << 5) &+ hash) &+ UInt64(b)
        }
        let pair = pairs[Int(hash % UInt64(pairs.count))]
        return LinearGradient(colors: [pair.0, pair.1], startPoint: .topLeading, endPoint: .bottomTrailing)
    }

    static func notoAnimatedEmojiUrl(for emoji: String) -> String? {
        let trimmed = emoji.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let scalars = trimmed.unicodeScalars.filter { $0.value != 0xFE0F && $0.value != 0xFE0E }
        let target = scalars.isEmpty ? Array(trimmed.unicodeScalars) : scalars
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
            if result.count > 3 { return nil }
        }
        return result.isEmpty ? nil : result
    }
}

struct FluxAnimatedEmojiView: View {
    let emoji: String
    let size: CGFloat
    @AppStorage("flux_ultra_optimization") private var ultraOptimization: Bool = false

    var body: some View {
        if ultraOptimization {
            Text(emoji)
                .font(.system(size: size * 0.82))
                .frame(width: size, height: size)
        } else if let lottieUrl = FluxDesignHelper.notoAnimatedEmojiUrl(for: emoji) {
            FluxLottieTgsStickerView(
                lottieUrl: lottieUrl,
                fallbackImageUrl: nil,
                emoji: emoji,
                size: size
            )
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
        m3Expressive: Bool = false
    ) -> FluxPalette {
        let presets = SharedThemeTokens.shared.presets
        let match = presets.first(where: { $0.id == presetId }) ?? presets.first!
        let basePrimary = Color(argbHex: dark ? match.primaryDarkHex : match.primaryLightHex)
        let baseSecondary = Color(argbHex: dark ? match.secondaryDarkHex : match.secondaryLightHex)

        let resolvedPrimary = customEnabled ? (Color(hexString: customPrimaryHex) ?? basePrimary) : basePrimary
        let resolvedOutgoing = customEnabled ? (Color(hexString: customOutgoingHex) ?? resolvedPrimary) : resolvedPrimary
        let resolvedIncoming = customEnabled
            ? (Color(hexString: customIncomingHex) ?? (dark ? Color(.secondarySystemBackground) : Color(.systemBackground)))
            : (dark ? Color(.secondarySystemBackground) : Color(.systemBackground))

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
            if ultraOptimization {
                if ignoreSafeArea {
                    tonalBg.ignoresSafeArea()
                } else {
                    tonalBg
                }
            } else {
                let bg = ZStack {
                    tonalBg
                    RadialGradient(
                        colors: [palette.primary.opacity(isDark ? 0.08 : 0.06), Color.clear],
                        center: UnitPoint(x: 0.22, y: 0.14),
                        startRadius: 10,
                        endRadius: 340
                    )
                }
                if ignoreSafeArea {
                    bg.ignoresSafeArea()
                } else {
                    bg
                }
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
    @ViewBuilder let content: () -> Content

    var body: some View {
        let isDark = colorScheme == .dark
        let isNew = FluxDesignHelper.isNewDesign(chatDesignStyle)
        let effectiveBlur = !ultraOptimization && !isNew && useGlass
        VStack(spacing: 0) {
            content()
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 10)
        }
        .background(
            ZStack {
                if isNew {
                    Rectangle().fill(FluxDesignHelper.tonalBackground(primary: palette.primary, dark: isDark).opacity(0.96))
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
            dividerLine(isDark: isDark, isNew: isNew),
            alignment: .bottom
        )
    }

    private func dividerLine(isDark: Bool, isNew: Bool) -> some View {
        let lineHeight: CGFloat = isNew ? 0.5 : 0.33
        let lineColor: Color = isDark ? Color.white.opacity(0.10) : Color.black.opacity(0.08)
        return Rectangle()
            .frame(height: lineHeight)
            .foregroundStyle(lineColor)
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
            ? (isDark ? Color(red: 0.106, green: 0.118, blue: 0.153) : Color.white)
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
}
