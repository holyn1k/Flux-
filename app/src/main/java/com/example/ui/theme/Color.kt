package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Original Flux Pastel Signature Accents
val FluxMint = Color(0xFFD9F3E6)
val FluxLavender = Color(0xFFE8E2FA)
val FluxSky = Color(0xFFD9EEFA)

val FluxDarkMint = Color(0xFF1F382F)
val FluxDarkLavender = Color(0xFF2B2542)
val FluxDarkSky = Color(0xFF1E3245)

// Light Theme — Flux Pastel
val FluxLightPrimary = Color(0xFF3A86C8)
val FluxLightOnPrimary = Color(0xFFFFFFFF)
val FluxLightPrimaryContainer = Color(0xFFD8ECFF)
val FluxLightOnPrimaryContainer = Color(0xFF0A2E52)

val FluxLightSecondary = Color(0xFF4D9A7C)
val FluxLightOnSecondary = Color(0xFFFFFFFF)
val FluxLightSecondaryContainer = Color(0xFFD5EFE3)
val FluxLightOnSecondaryContainer = Color(0xFF0D3828)

val FluxLightTertiary = Color(0xFF7D69B8)
val FluxLightOnTertiary = Color(0xFFFFFFFF)
val FluxLightTertiaryContainer = Color(0xFFEBE4FA)
val FluxLightOnTertiaryContainer = Color(0xFF261A52)

val FluxLightBackground = Color(0xFFFCFCFE)
val FluxLightOnBackground = Color(0xFF151921)
val FluxLightSurface = Color(0xFFFFFFFF)
val FluxLightOnSurface = Color(0xFF151921)
val FluxLightSurfaceVariant = Color(0xFFF2F5FA)
val FluxLightOnSurfaceVariant = Color(0xFF566070)
val FluxLightOutline = Color(0xFFDDE3EC)

// Dark Theme — Flux Pastel Dark
val FluxDarkPrimary = Color(0xFF83C7E8)
val FluxDarkOnPrimary = Color(0xFF082947)
val FluxDarkPrimaryContainer = Color(0xFF1A3F61)
val FluxDarkOnPrimaryContainer = Color(0xFFD8ECFF)

val FluxDarkSecondary = Color(0xFF88D0AF)
val FluxDarkOnSecondary = Color(0xFF093625)
val FluxDarkSecondaryContainer = Color(0xFF1B4A37)
val FluxDarkOnSecondaryContainer = Color(0xFFD5EFE3)

val FluxDarkTertiary = Color(0xFFC4B6F0)
val FluxDarkOnTertiary = Color(0xFF271B57)
val FluxDarkTertiaryContainer = Color(0xFF3B2E73)
val FluxDarkOnTertiaryContainer = Color(0xFFEBE4FA)

val FluxDarkBackground = Color(0xFF101318)
val FluxDarkOnBackground = Color(0xFFE8EDF5)
val FluxDarkSurface = Color(0xFF171B22)
val FluxDarkOnSurface = Color(0xFFE8EDF5)
val FluxDarkSurfaceVariant = Color(0xFF212631)
val FluxDarkOnSurfaceVariant = Color(0xFF9EA8B8)
val FluxDarkOutline = Color(0xFF313949)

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
        stripeA = FluxMint,
        stripeB = FluxLavender
    ),
    OCEAN_BREEZE(
        id = "meadow_mint",
        primaryLight = Color(0xFF2F855A),
        primaryDark = Color(0xFF82E2AE),
        secondaryLight = Color(0xFF38A169),
        secondaryDark = Color(0xFF9AE6B4),
        stripeA = Color(0xFFD9F7E6),
        stripeB = Color(0xFFECF9EB)
    ),
    LAVENDER_DREAM(
        id = "sunset_peach",
        primaryLight = Color(0xFFC06745),
        primaryDark = Color(0xFFF3A683),
        secondaryLight = Color(0xFF8D62A6),
        secondaryDark = Color(0xFFD4A5D9),
        stripeA = Color(0xFFFCE9DF),
        stripeB = Color(0xFFF5E5F2)
    )
}
