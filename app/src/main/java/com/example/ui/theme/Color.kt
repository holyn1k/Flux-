package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Flux signature pastel stripe colors (matching user sketches)
val FluxMintPastel = Color(0xFF9DE0B5)
val FluxLavenderPastel = Color(0xFFCBB9F0)
val FluxSkyPastel = Color(0xFFB3DCF2)

val FluxMintDark = Color(0xFF285C3F)
val FluxLavenderDark = Color(0xFF473770)
val FluxSkyDark = Color(0xFF274E66)

// Light Theme
val FluxLightPrimary = Color(0xFF2C8C5A)
val FluxLightOnPrimary = Color(0xFFFFFFFF)
val FluxLightPrimaryContainer = Color(0xFFD7F4E2)
val FluxLightOnPrimaryContainer = Color(0xFF0A3820)

val FluxLightSecondary = Color(0xFF6B52A8)
val FluxLightOnSecondary = Color(0xFFFFFFFF)
val FluxLightSecondaryContainer = Color(0xFFEDE4FF)
val FluxLightOnSecondaryContainer = Color(0xFF25144D)

val FluxLightTertiary = Color(0xFF2B74A0)
val FluxLightOnTertiary = Color(0xFFFFFFFF)
val FluxLightTertiaryContainer = Color(0xFFD6EEFC)
val FluxLightOnTertiaryContainer = Color(0xFF0B2F47)

val FluxLightBackground = Color(0xFFFAFBF9)
val FluxLightOnBackground = Color(0xFF181C20)
val FluxLightSurface = Color(0xFFFFFFFF)
val FluxLightOnSurface = Color(0xFF181C20)
val FluxLightSurfaceVariant = Color(0xFFEEF2EE)
val FluxLightOnSurfaceVariant = Color(0xFF565E66)
val FluxLightOutline = Color(0xFFD1D8D3)

// Dark Theme
val FluxDarkPrimary = Color(0xFF7DE0A4)
val FluxDarkOnPrimary = Color(0xFF07351D)
val FluxDarkPrimaryContainer = Color(0xFF184D31)
val FluxDarkOnPrimaryContainer = Color(0xFFD7F4E2)

val FluxDarkSecondary = Color(0xFFCAB7F7)
val FluxDarkOnSecondary = Color(0xFF2F1B60)
val FluxDarkSecondaryContainer = Color(0xFF47337A)
val FluxDarkOnSecondaryContainer = Color(0xFFEDE4FF)

val FluxDarkTertiary = Color(0xFF8FD0F5)
val FluxDarkOnTertiary = Color(0xFF07324C)
val FluxDarkTertiaryContainer = Color(0xFF1A4A68)
val FluxDarkOnTertiaryContainer = Color(0xFFD6EEFC)

val FluxDarkBackground = Color(0xFF101316)
val FluxDarkOnBackground = Color(0xFFEAEEF0)
val FluxDarkSurface = Color(0xFF171B20)
val FluxDarkOnSurface = Color(0xFFEAEEF0)
val FluxDarkSurfaceVariant = Color(0xFF222830)
val FluxDarkOnSurfaceVariant = Color(0xFFA0AAB3)
val FluxDarkOutline = Color(0xFF333B44)

// Accent presets for Appearance screen
enum class FluxAccentPreset(
    val id: String,
    val primaryLight: Color,
    val primaryDark: Color,
    val secondaryLight: Color,
    val secondaryDark: Color,
    val stripeA: Color,
    val stripeB: Color
) {
    FLUX_PASTEL(
        id = "flux_pastel",
        primaryLight = FluxLightPrimary,
        primaryDark = FluxDarkPrimary,
        secondaryLight = FluxLightSecondary,
        secondaryDark = FluxDarkSecondary,
        stripeA = FluxMintPastel,
        stripeB = FluxLavenderPastel
    ),
    OCEAN_BREEZE(
        id = "ocean",
        primaryLight = Color(0xFF1E78B4),
        primaryDark = Color(0xFF7AC4F5),
        secondaryLight = Color(0xFF2B9A8F),
        secondaryDark = Color(0xFF7BE0D5),
        stripeA = Color(0xFFA5DAF7),
        stripeB = Color(0xFFA5EBDC)
    ),
    LAVENDER_DREAM(
        id = "lavender",
        primaryLight = Color(0xFF6B4BB5),
        primaryDark = Color(0xFFCBB8FC),
        secondaryLight = Color(0xFFA84B8D),
        secondaryDark = Color(0xFFF4AEE0),
        stripeA = Color(0xFFD3C1FA),
        stripeB = Color(0xFFF4C4E6)
    ),
    FOREST_SAGE(
        id = "sage",
        primaryLight = Color(0xFF2D7D54),
        primaryDark = Color(0xFF83DCAD),
        secondaryLight = Color(0xFF5D7A3B),
        secondaryDark = Color(0xFFB5D68B),
        stripeA = Color(0xFFA6E3BD),
        stripeB = Color(0xFFD5EAB6)
    )
}
