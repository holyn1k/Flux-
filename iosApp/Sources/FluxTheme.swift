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

struct FluxWallpaperBackground: View {
    let wallpaperId: String
    let palette: FluxPalette
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let isDark = colorScheme == .dark
        let presets = SharedThemeTokens.shared.wallpapers
        let wp = presets.first(where: { $0.id == wallpaperId }) ?? presets.first!
        if isDark {
            LinearGradient(
                colors: [
                    Color(.systemGroupedBackground),
                    palette.primary.opacity(0.14),
                    palette.secondary.opacity(0.10),
                    Color(.systemGroupedBackground)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .ignoresSafeArea()
        } else {
            LinearGradient(
                colors: [
                    Color(argbHex: wp.topHex),
                    Color(argbHex: wp.midHex),
                    Color(argbHex: wp.bottomHex)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .ignoresSafeArea()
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
                    colors: [
                        palette.stripeA.opacity(isDark ? 0.22 : 0.76),
                        palette.stripeB.opacity(isDark ? 0.22 : 0.76)
                    ],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )

                Canvas { context, size in
                    let step: CGFloat = 28
                    let bandWidth: CGFloat = 12
                    var x = -size.height
                    var idx = 0
                    while x < size.width + size.height {
                        var path = Path()
                        path.move(to: CGPoint(x: x, y: size.height + 8))
                        path.addLine(to: CGPoint(x: x + size.height * 0.9, y: -8))
                        let color = (idx % 2 == 0)
                            ? palette.stripeA.opacity(isDark ? 0.24 : 0.65)
                            : palette.stripeB.opacity(isDark ? 0.24 : 0.65)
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
    @ViewBuilder let content: () -> Content

    var body: some View {
        let isDark = colorScheme == .dark
        VStack(spacing: 0) {
            content()
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 10)
        }
        .background(
            ZStack {
                if useGlass {
                    Rectangle().fill(.ultraThinMaterial)
                    FluxStripeBackground(palette: palette)
                        .opacity(isDark ? 0.20 : 0.34)
                } else {
                    Rectangle().fill(Color(.systemBackground))
                }
            }
        )
        .overlay(
            Rectangle()
                .frame(height: 0.6)
                .foregroundStyle(Color.primary.opacity(0.08)),
            alignment: .bottom
        )
    }
}

struct FluxCardModifier: ViewModifier {
    @Environment(\.colorScheme) private var colorScheme
    var cornerRadius: CGFloat = 18

    func body(content: Content) -> some View {
        let isDark = colorScheme == .dark
        content
            .background(
                isDark ? Color(.secondarySystemBackground) : Color(.systemBackground),
                in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(Color.primary.opacity(isDark ? 0.12 : 0.08), lineWidth: 0.8)
            )
            .shadow(color: Color.black.opacity(isDark ? 0.16 : 0.04), radius: 8, x: 0, y: 3)
    }
}

extension View {
    func fluxCard(cornerRadius: CGFloat = 18) -> some View {
        modifier(FluxCardModifier(cornerRadius: cornerRadius))
    }
}
