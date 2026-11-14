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
        stripeMint = FluxMintPastel,
        stripeLavender = FluxLavenderPastel,
        stripeSky = FluxSkyPastel,
        outgoingBubble = Color(0xFFDDF4E5),
        outgoingBubbleText = Color(0xFF13261B),
        incomingBubble = Color(0xFFFFFFFF),
        incomingBubbleText = Color(0xFF181C20),
        unreadBadge = FluxLightPrimary,
        unreadBadgeText = Color.White,
        onlineDot = Color(0xFF2CC46C)
    )
}

val FluxShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun FluxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: FluxAccentPreset = FluxAccentPreset.FLUX_PASTEL,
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
            stripeMint = accentPreset.stripeA.copy(alpha = 0.28f),
            stripeLavender = accentPreset.stripeB.copy(alpha = 0.28f),
            stripeSky = FluxSkyDark,
            outgoingBubble = Color(0xFF1F4732),
            outgoingBubbleText = Color(0xFFE7F7ED),
            incomingBubble = Color(0xFF1E242B),
            incomingBubbleText = Color(0xFFEAEEF0),
            unreadBadge = accentPreset.primaryDark,
            unreadBadgeText = Color(0xFF0A2416),
            onlineDot = Color(0xFF4BE088)
        )
    } else {
        FluxExtendedColors(
            stripeMint = accentPreset.stripeA,
            stripeLavender = accentPreset.stripeB,
            stripeSky = FluxSkyPastel,
            outgoingBubble = Color(0xFFDDF4E5),
            outgoingBubbleText = Color(0xFF12281B),
            incomingBubble = Color(0xFFFFFFFF),
            incomingBubbleText = Color(0xFF181C20),
            unreadBadge = accentPreset.primaryLight,
            unreadBadgeText = Color.White,
            onlineDot = Color(0xFF28B865)
        )
    }

    CompositionLocalProvider(LocalFluxColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FluxTypography,
            shapes = FluxShapes,
            content = content
        )
    }
}
