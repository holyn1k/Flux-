import SwiftUI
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
}

struct FluxPalette {
    let id: String
    let primary: Color
    let secondary: Color
    let stripeA: Color
    let stripeB: Color

    static func fromShared(presetId: String, dark: Bool) -> FluxPalette {
        let presets = SharedThemeTokens.shared.presets
        let match = presets.first(where: { $0.id == presetId }) ?? presets.first!
        return FluxPalette(
            id: match.id,
            primary: Color(argbHex: dark ? match.primaryDarkHex : match.primaryLightHex),
            secondary: Color(argbHex: dark ? match.secondaryDarkHex : match.secondaryLightHex),
            stripeA: Color(argbHex: match.stripeAHex),
            stripeB: Color(argbHex: match.stripeBHex)
        )
    }
}

struct FluxStripeBackground: View {
    let palette: FluxPalette
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let isDark = colorScheme == .dark
        LinearGradient(
            colors: [
                palette.stripeA.opacity(isDark ? 0.24 : 0.72),
                palette.stripeB.opacity(isDark ? 0.22 : 0.68),
                palette.stripeA.opacity(isDark ? 0.16 : 0.50)
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
        .overlay(
            Canvas { ctx, size in
                let step: CGFloat = 26
                var x: CGFloat = -size.height
                var idx = 0
                while x < size.width + size.height {
                    var path = Path()
                    path.move(to: CGPoint(x: x, y: size.height))
                    path.addLine(to: CGPoint(x: x + size.height * 0.85, y: 0))
                    path.addLine(to: CGPoint(x: x + size.height * 0.85 + 10, y: 0))
                    path.addLine(to: CGPoint(x: x + 10, y: size.height))
                    path.closeSubpath()
                    let c = (idx % 2 == 0 ? palette.stripeA : palette.stripeB)
                    ctx.fill(path, with: .color(c.opacity(isDark ? 0.14 : 0.28)))
                    x += step
                    idx += 1
                }
            }
        )
    }
}

struct FluxTranslucentHeader<Content: View>: View {
    let palette: FluxPalette
    @Environment(\.colorScheme) private var colorScheme
    @ViewBuilder let content: () -> Content

    var body: some View {
        let isDark = colorScheme == .dark
        VStack(spacing: 0) {
            content()
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 12)
        }
        .background(
            ZStack {
                Rectangle().fill(.ultraThinMaterial)
                FluxStripeBackground(palette: palette)
                    .opacity(isDark ? 0.35 : 0.45)
                LinearGradient(
                    colors: [
                        Color.white.opacity(isDark ? 0.08 : 0.38),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
            }
        )
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .strokeBorder(
                    LinearGradient(
                        colors: [
                            Color.white.opacity(isDark ? 0.16 : 0.65),
                            Color.primary.opacity(0.06)
                        ],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    lineWidth: 0.9
                )
        )
        .shadow(color: Color.black.opacity(isDark ? 0.28 : 0.07), radius: 14, x: 0, y: 6)
        .padding(.horizontal, 12)
        .padding(.top, 4)
    }
}
