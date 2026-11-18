package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
    val onlineDot: Color
)

val LocalFluxColors = staticCompositionLocalOf {
    FluxExtendedColors(
        stripeMint = FluxMint,
        stripeLavender = FluxLavender,
        stripeSky = FluxSky,
        outgoingBubble = Color(0xFFE3F2FD),
        outgoingBubbleText = Color(0xFF10243A),
        incomingBubble = Color(0xFFFFFFFF),
        incomingBubbleText = Color(0xFF151921),
        unreadBadge = FluxLightPrimary,
        unreadBadgeText = Color.White,
        onlineDot = Color(0xFF28C778)
    )
}

val FluxShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

data class FluxVisualConfig(
    val wallpaper: FluxWallpaperPreset = FluxWallpaperPreset.PASTEL_BREEZE,
    val bubbleCornerDp: Float = 20f,
    val compactMode: Boolean = false,
    val animationsEnabled: Boolean = true,
    val glassHeaderEnabled: Boolean = true
)

val LocalFluxVisualConfig = staticCompositionLocalOf { FluxVisualConfig() }

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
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

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = accentPreset.primaryDark,
            onPrimary = FluxDarkOnPrimary,
            primaryContainer = FluxDarkPrimaryContainer,
            onPrimaryContainer = FluxDarkOnPrimaryContainer,
            secondary = accentPreset.secondaryDark,
            onSecondary = FluxDarkOnSecondary,
            secondaryContainer = FluxDarkSecondaryContainer,
            onSecondaryContainer = FluxDarkOnSecondaryContainer,
            tertiary = FluxDarkTertiary,
            onTertiary = FluxDarkOnTertiary,
            tertiaryContainer = FluxDarkTertiaryContainer,
            onTertiaryContainer = FluxDarkOnTertiaryContainer,
            background = FluxDarkBackground,
            onBackground = FluxDarkOnBackground,
            surface = FluxDarkSurface,
            onSurface = FluxDarkOnSurface,
            surfaceVariant = FluxDarkSurfaceVariant,
            onSurfaceVariant = FluxDarkOnSurfaceVariant,
            outline = FluxDarkOutline
        )
    } else {
        lightColorScheme(
            primary = accentPreset.primaryLight,
            onPrimary = FluxLightOnPrimary,
            primaryContainer = FluxLightPrimaryContainer,
            onPrimaryContainer = FluxLightOnPrimaryContainer,
            secondary = accentPreset.secondaryLight,
            onSecondary = FluxLightOnSecondary,
            secondaryContainer = FluxLightSecondaryContainer,
            onSecondaryContainer = FluxLightOnSecondaryContainer,
            tertiary = FluxLightTertiary,
            onTertiary = FluxLightOnTertiary,
            tertiaryContainer = FluxLightTertiaryContainer,
            onTertiaryContainer = FluxLightOnTertiaryContainer,
            background = FluxLightBackground,
            onBackground = FluxLightOnBackground,
            surface = FluxLightSurface,
            onSurface = FluxLightOnSurface,
            surfaceVariant = FluxLightSurfaceVariant,
            onSurfaceVariant = FluxLightOnSurfaceVariant,
            outline = FluxLightOutline
        )
    }

    val extendedColors = if (darkTheme) {
        FluxExtendedColors(
            stripeMint = accentPreset.stripeA.copy(alpha = 0.24f),
            stripeLavender = accentPreset.stripeB.copy(alpha = 0.24f),
            stripeSky = FluxDarkSky,
            outgoingBubble = Color(0xFF1F3854),
            outgoingBubbleText = Color(0xFFE9F2FF),
            incomingBubble = Color(0xFF1E232D),
            incomingBubbleText = Color(0xFFE8EDF5),
            unreadBadge = accentPreset.primaryDark,
            unreadBadgeText = Color(0xFF082947),
            onlineDot = Color(0xFF4BE088)
        )
    } else {
        FluxExtendedColors(
            stripeMint = accentPreset.stripeA,
            stripeLavender = accentPreset.stripeB,
            stripeSky = FluxSky,
            outgoingBubble = Color(0xFFE3F2FD),
            outgoingBubbleText = Color(0xFF10243A),
            incomingBubble = Color(0xFFFFFFFF),
            incomingBubbleText = Color(0xFF151921),
            unreadBadge = accentPreset.primaryLight,
            unreadBadgeText = Color.White,
            onlineDot = Color(0xFF28C778)
        )
    }

    CompositionLocalProvider(
        LocalFluxColors provides extendedColors,
        LocalFluxVisualConfig provides visualConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FluxTypography,
            shapes = FluxShapes,
            content = content
        )
    }
}
