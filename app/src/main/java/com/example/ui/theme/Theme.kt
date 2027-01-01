package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

@Immutable
data class FluxExtendedColors(
    val stripeMint: Color,
    val stripeLavender: Color,
    val stripeSky: Color,
    val outgoingBubble: Color,
    val outgoingBubbleText: Color,
    val incomingBubble: Color,
    val incomingBubbleText: Color,
    val unreadBadge: Color,
    val unreadBadgeText: Color,
    val onlineDot: Color,
    val verifiedBadge: Color
)

val LocalFluxColors = staticCompositionLocalOf {
    FluxExtendedColors(
        stripeMint = FluxMint,
        stripeLavender = FluxLavender,
        stripeSky = FluxSky,
        outgoingBubble = Color(0xFFD9ECFF),
        outgoingBubbleText = Color(0xFF0E2440),
        incomingBubble = Color(0xFFFFFFFF),
        incomingBubbleText = Color(0xFF121722),
        unreadBadge = FluxLightPrimary,
        unreadBadgeText = Color.White,
        onlineDot = Color(0xFF28C778),
        verifiedBadge = Color(0xFF1A73E8)
    )
}

val FluxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

val FluxExpressiveShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

enum class ChatDesignStyle(val id: String, val label: String) {
    NEW("new", "Новый"),
    OLD("old", "Старый")
}

enum class NavigationBarStyle(val id: String, val label: String) {
    RAIL("rail", "С полоской"),
    BOTTOM_BAR("bottom_bar", "Без полоски")
}

@Immutable
data class FluxVisualConfig(
    val wallpaper: FluxWallpaperPreset = FluxWallpaperPreset.PASTEL_BREEZE,
    val bubbleCornerDp: Float = 20f,
    val compactMode: Boolean = false,
    val animationsEnabled: Boolean = true,
    val glassHeaderEnabled: Boolean = true,
    val chatDesignStyle: ChatDesignStyle = ChatDesignStyle.NEW,
    val glassInterfaceEnabled: Boolean = false,
    val animationSpeed: AnimationSpeedMode = AnimationSpeedMode.SLOW_SMOOTH,
    val material3Expressive: Boolean = false,
    val customColorsEnabled: Boolean = false,
    val customPrimaryHex: Long? = null,
    val customOutgoingBubbleHex: Long? = null,
    val customIncomingBubbleHex: Long? = null,
    val customWallpaperTopHex: Long? = null,
    val customWallpaperBottomHex: Long? = null,
    val lowPerformanceMode: Boolean = false,
    val ultraOptimizationEnabled: Boolean = false
) {
    val isUltraLite: Boolean
        get() = ultraOptimizationEnabled
    val isNewDesign: Boolean
        get() = chatDesignStyle == ChatDesignStyle.NEW
    val effectiveGlassHeader: Boolean
        get() = !ultraOptimizationEnabled && glassHeaderEnabled
    val effectiveAnimationSpeed: AnimationSpeedMode
        get() = if (ultraOptimizationEnabled || !animationsEnabled) AnimationSpeedMode.OFF else animationSpeed

    val animationDurationMillis: Int
        get() = if (ultraOptimizationEnabled) 0 else effectiveAnimationSpeed.durationMs

    val springStiffness: Float
        get() = if (material3Expressive && effectiveAnimationSpeed == AnimationSpeedMode.SLOW_SMOOTH) {
            115f
        } else {
            effectiveAnimationSpeed.springStiffness
        }

    val springDamping: Float
        get() = if (material3Expressive) 0.78f else effectiveAnimationSpeed.springDamping
}

val LocalFluxVisualConfig = staticCompositionLocalOf { FluxVisualConfig() }

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

private fun contrastingTextFor(bg: Color): Color =
    if (bg.luminance() > 0.54f) Color(0xFF121722) else Color(0xFFFFFFFF)

/**
 * Alpha-composites this accent color at [amount] over [base] to build rich tonal surfaces
 * matching the new Flux design system.
 */
fun Color.blendOver(base: Color, amount: Float): Color {
    val a = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - a) + this.red * a,
        green = base.green * (1f - a) + this.green * a,
        blue = base.blue * (1f - a) + this.blue * a,
        alpha = 1f
    )
}

@Composable
fun FluxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: FluxAccentPreset = FluxAccentPreset.FLUX_PASTEL,
    visualConfig: FluxVisualConfig = FluxVisualConfig(),
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val isNewDesign = visualConfig.isNewDesign
    val isExpressive = visualConfig.material3Expressive || accentPreset == FluxAccentPreset.M3_EXPRESSIVE
    val customPrimary = if (visualConfig.customColorsEnabled) {
        visualConfig.customPrimaryHex?.let { Color(it.toInt()) }
    } else null

    val useOriginalPeriwinkleDefault = isNewDesign && customPrimary == null && accentPreset == FluxAccentPreset.FLUX_PASTEL
    val dynamicScheme = remember(context, darkTheme, useOriginalPeriwinkleDefault) {
        if (useOriginalPeriwinkleDefault && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            runCatching {
                if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(context)
                else androidx.compose.material3.dynamicLightColorScheme(context)
            }.getOrNull()
        } else null
    }
    val effectivePrimary = customPrimary ?: dynamicScheme?.primary ?: when {
        useOriginalPeriwinkleDefault && darkTheme -> Color(0xFFC1C4FF)
        useOriginalPeriwinkleDefault && !darkTheme -> Color(0xFF5256A9)
        darkTheme -> accentPreset.primaryDark
        else -> accentPreset.primaryLight
    }
    val effectiveOnPrimary = when {
        dynamicScheme != null -> dynamicScheme.onPrimary
        useOriginalPeriwinkleDefault && darkTheme -> Color(0xFF232559)
        useOriginalPeriwinkleDefault && !darkTheme -> Color(0xFFFFFFFF)
        else -> contrastingTextFor(effectivePrimary)
    }
    val effectivePrimaryContainer = when {
        dynamicScheme != null -> dynamicScheme.primaryContainer
        useOriginalPeriwinkleDefault && darkTheme -> Color(0xFF3A3D73)
        useOriginalPeriwinkleDefault && !darkTheme -> Color(0xFFE1E0FF)
        isNewDesign && darkTheme -> effectivePrimary.blendOver(Color(0xFF12121C), 0.30f)
        isNewDesign && !darkTheme -> effectivePrimary.blendOver(Color(0xFFFFFFFF), 0.16f)
        darkTheme -> effectivePrimary.copy(alpha = 0.24f)
        isExpressive -> effectivePrimary.copy(alpha = 0.16f)
        else -> effectivePrimary.copy(alpha = 0.14f)
    }
    val effectiveOnPrimaryContainer = when {
        dynamicScheme != null -> dynamicScheme.onPrimaryContainer
        useOriginalPeriwinkleDefault && darkTheme -> Color(0xFFE1E0FF)
        useOriginalPeriwinkleDefault && !darkTheme -> Color(0xFF0E1159)
        isNewDesign && darkTheme -> effectivePrimary.blendOver(Color(0xFFFFFFFF), 0.24f)
        isNewDesign && !darkTheme -> effectivePrimary.blendOver(Color(0xFF0A0D18), 0.45f)
        darkTheme -> Color(0xFFEDF4FF)
        else -> Color(0xFF102444)
    }

    val colorScheme = remember(
        darkTheme,
        isNewDesign,
        useOriginalPeriwinkleDefault,
        accentPreset,
        isExpressive,
        effectivePrimary,
        effectiveOnPrimary,
        effectivePrimaryContainer,
        effectiveOnPrimaryContainer
    ) {
        if (isNewDesign) {
            if (darkTheme) {
                val baseBg = effectivePrimary.blendOver(Color(0xFF0D0D14), 0.05f)
                val surfLow = effectivePrimary.blendOver(Color(0xFF13131E), 0.06f)
                val surfContainer = effectivePrimary.blendOver(Color(0xFF171723), 0.07f)
                val surfHigh = effectivePrimary.blendOver(Color(0xFF1A1A26), 0.08f)
                val surfHighest = effectivePrimary.blendOver(Color(0xFF262636), 0.12f)
                darkColorScheme(
                    primary = effectivePrimary,
                    onPrimary = effectiveOnPrimary,
                    primaryContainer = effectivePrimaryContainer,
                    onPrimaryContainer = effectiveOnPrimaryContainer,
                    secondary = if (useOriginalPeriwinkleDefault) Color(0xFFC5C4DD) else accentPreset.secondaryDark,
                    onSecondary = if (useOriginalPeriwinkleDefault) Color(0xFF2E2F42) else FluxDarkOnSecondary,
                    secondaryContainer = effectivePrimary.blendOver(Color(0xFF1B1E2E), 0.18f),
                    onSecondaryContainer = Color(0xFFE4E7F5),
                    tertiary = if (isExpressive) Color(0xFFFFB4DC) else FluxDarkTertiary,
                    onTertiary = FluxDarkOnTertiary,
                    tertiaryContainer = if (isExpressive) Color(0xFF472546) else FluxDarkTertiaryContainer,
                    onTertiaryContainer = FluxDarkOnTertiaryContainer,
                    background = baseBg,
                    onBackground = Color(0xFFE5E1E9),
                    surface = baseBg,
                    onSurface = Color(0xFFE5E1E9),
                    surfaceVariant = surfHighest,
                    onSurfaceVariant = Color(0xFFC7C5D0),
                    surfaceContainerLowest = Color(0xFF090910),
                    surfaceContainerLow = surfLow,
                    surfaceContainer = surfContainer,
                    surfaceContainerHigh = surfHigh,
                    surfaceContainerHighest = surfHighest,
                    outline = Color(0xFF918F9A),
                    outlineVariant = Color(0xFF46464F)
                )
            } else {
                val baseBg = effectivePrimary.blendOver(Color(0xFFF5F5FA), 0.06f)
                val surfLow = effectivePrimary.blendOver(Color(0xFFF0F0F7), 0.06f)
                val surfContainer = effectivePrimary.blendOver(Color(0xFFECECF4), 0.07f)
                val surfHigh = effectivePrimary.blendOver(Color(0xFFEAEAF2), 0.08f)
                val surfHighest = effectivePrimary.blendOver(Color(0xFFDEDEE8), 0.11f)
                lightColorScheme(
                    primary = effectivePrimary,
                    onPrimary = effectiveOnPrimary,
                    primaryContainer = effectivePrimaryContainer,
                    onPrimaryContainer = effectiveOnPrimaryContainer,
                    secondary = if (useOriginalPeriwinkleDefault) Color(0xFF5C5D72) else accentPreset.secondaryLight,
                    onSecondary = if (useOriginalPeriwinkleDefault) Color(0xFFFFFFFF) else FluxLightOnSecondary,
                    secondaryContainer = effectivePrimary.blendOver(Color(0xFFEAEBF5), 0.12f),
                    onSecondaryContainer = Color(0xFF161A2A),
                    tertiary = if (isExpressive) Color(0xFFA03D8C) else FluxLightTertiary,
                    onTertiary = FluxLightOnTertiary,
                    tertiaryContainer = if (isExpressive) Color(0xFFFFE1F4) else FluxLightTertiaryContainer,
                    onTertiaryContainer = FluxLightOnTertiaryContainer,
                    background = baseBg,
                    onBackground = Color(0xFF1B1B21),
                    surface = baseBg,
                    onSurface = Color(0xFF1B1B21),
                    surfaceVariant = surfHighest,
                    onSurfaceVariant = Color(0xFF46464F),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = surfLow,
                    surfaceContainer = surfContainer,
                    surfaceContainerHigh = surfHigh,
                    surfaceContainerHighest = surfHighest,
                    outline = Color(0xFF777680),
                    outlineVariant = Color(0xFFC7C5D0)
                )
            }
        } else if (darkTheme) {
            darkColorScheme(
                primary = effectivePrimary,
                onPrimary = effectiveOnPrimary,
                primaryContainer = effectivePrimaryContainer,
                onPrimaryContainer = effectiveOnPrimaryContainer,
                secondary = accentPreset.secondaryDark,
                onSecondary = FluxDarkOnSecondary,
                secondaryContainer = FluxDarkSecondaryContainer,
                onSecondaryContainer = FluxDarkOnSecondaryContainer,
                tertiary = if (isExpressive) Color(0xFFFFB4DC) else FluxDarkTertiary,
                onTertiary = FluxDarkOnTertiary,
                tertiaryContainer = if (isExpressive) Color(0xFF472546) else FluxDarkTertiaryContainer,
                onTertiaryContainer = FluxDarkOnTertiaryContainer,
                background = if (isExpressive) Color(0xFF10101A) else FluxDarkBackground,
                onBackground = FluxDarkOnBackground,
                surface = if (isExpressive) Color(0xFF181826) else FluxDarkSurface,
                onSurface = FluxDarkOnSurface,
                surfaceVariant = if (isExpressive) Color(0xFF25243A) else FluxDarkSurfaceVariant,
                onSurfaceVariant = FluxDarkOnSurfaceVariant,
                outline = FluxDarkOutline
            )
        } else {
            lightColorScheme(
                primary = effectivePrimary,
                onPrimary = effectiveOnPrimary,
                primaryContainer = effectivePrimaryContainer,
                onPrimaryContainer = effectiveOnPrimaryContainer,
                secondary = accentPreset.secondaryLight,
                onSecondary = FluxLightOnSecondary,
                secondaryContainer = FluxLightSecondaryContainer,
                onSecondaryContainer = FluxLightOnSecondaryContainer,
                tertiary = if (isExpressive) Color(0xFFA03D8C) else FluxLightTertiary,
                onTertiary = FluxLightOnTertiary,
                tertiaryContainer = if (isExpressive) Color(0xFFFFE1F4) else FluxLightTertiaryContainer,
                onTertiaryContainer = FluxLightOnTertiaryContainer,
                background = if (isExpressive) Color(0xFFECE9FA) else FluxLightBackground,
                onBackground = FluxLightOnBackground,
                surface = FluxLightSurface,
                onSurface = FluxLightOnSurface,
                surfaceVariant = if (isExpressive) Color(0xFFE1DCF6) else FluxLightSurfaceVariant,
                onSurfaceVariant = FluxLightOnSurfaceVariant,
                outline = if (isExpressive) Color(0xFFC2B9E4) else FluxLightOutline
            )
        }
    }

    val defaultOutBubble = if (isNewDesign) {
        if (darkTheme) effectivePrimaryContainer
        else effectivePrimary
    } else if (darkTheme) {
        if (isExpressive) Color(0xFF2B2752) else Color(0xFF1F3854)
    } else {
        if (isExpressive) Color(0xFFE2DBFF) else Color(0xFFD3E9FF)
    }
    val defaultInBubble = if (isNewDesign) {
        if (darkTheme) effectivePrimary.blendOver(Color(0xFF1A1A26), 0.08f)
        else effectivePrimary.blendOver(Color(0xFFEAEAF2), 0.08f)
    } else if (darkTheme) {
        if (isExpressive) Color(0xFF1F1E2F) else Color(0xFF1E232D)
    } else {
        Color(0xFFFFFFFF)
    }

    val outBubble = if (visualConfig.customColorsEnabled) {
        visualConfig.customOutgoingBubbleHex?.let { Color(it.toInt()) } ?: defaultOutBubble
    } else defaultOutBubble

    val inBubble = if (visualConfig.customColorsEnabled) {
        visualConfig.customIncomingBubbleHex?.let { Color(it.toInt()) } ?: defaultInBubble
    } else defaultInBubble

    val extendedColors = remember(
        darkTheme,
        isNewDesign,
        accentPreset,
        outBubble,
        inBubble,
        effectivePrimary,
        effectiveOnPrimary
    ) {
        FluxExtendedColors(
            stripeMint = if (darkTheme) accentPreset.stripeA.copy(alpha = 0.28f) else accentPreset.stripeA,
            stripeLavender = if (darkTheme) accentPreset.stripeB.copy(alpha = 0.28f) else accentPreset.stripeB,
            stripeSky = if (darkTheme) FluxDarkSky else FluxSky,
            outgoingBubble = outBubble,
            outgoingBubbleText = if (isNewDesign && darkTheme && !visualConfig.customColorsEnabled) {
                effectiveOnPrimaryContainer
            } else {
                contrastingTextFor(outBubble)
            },
            incomingBubble = inBubble,
            incomingBubbleText = contrastingTextFor(inBubble),
            unreadBadge = effectivePrimary,
            unreadBadgeText = effectiveOnPrimary,
            onlineDot = if (darkTheme) Color(0xFF4BE088) else Color(0xFF22C573),
            verifiedBadge = if (darkTheme) Color(0xFF7CC4FF) else Color(0xFF1A73E8)
        )
    }

    CompositionLocalProvider(
        LocalFluxColors provides extendedColors,
        LocalFluxVisualConfig provides visualConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (isNewDesign) FluxNewTypography else FluxTypography,
            shapes = if (isExpressive || isNewDesign) FluxExpressiveShapes else FluxShapes,
            content = content
        )
    }
}
