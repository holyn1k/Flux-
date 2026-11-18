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
    ),
    LAVENDER_SKY(
        id = "lavender_sky",
        primaryLight = Color(0xFF5D5CE0),
        primaryDark = Color(0xFFABA9FF),
        secondaryLight = Color(0xFF3E92CC),
        secondaryDark = Color(0xFF89CFF0),
        stripeA = Color(0xFFEAE8FF),
        stripeB = Color(0xFFE0F2FE)
    ),
    ROSE_QUARTZ(
        id = "rose_quartz",
        primaryLight = Color(0xFFC24D78),
        primaryDark = Color(0xFFF49AB9),
        secondaryLight = Color(0xFF6B7FD7),
        secondaryDark = Color(0xFFA4B4F5),
        stripeA = Color(0xFFFDE8EF),
        stripeB = Color(0xFFEAEBFF)
    )
}

enum class FluxWallpaperPreset(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val lightColors: List<Color>,
    val darkColors: List<Color>
) {
    PASTEL_BREEZE(
        id = "pastel_breeze",
        titleRu = "Пастельный бриз",
        titleEn = "Pastel Breeze",
        lightColors = listOf(Color(0xFFF8FAFF), Color(0xFFEBF7F2), Color(0xFFF1ECFF)),
        darkColors = listOf(Color(0xFF101318), Color(0xFF142228), Color(0xFF1A172B))
    ),
    MINT_CLOUD(
        id = "mint_cloud",
        titleRu = "Мятное облако",
        titleEn = "Mint Cloud",
        lightColors = listOf(Color(0xFFF2FBF7), Color(0xFFDCF5EA), Color(0xFFEBF4FF)),
        darkColors = listOf(Color(0xFF0E1614), Color(0xFF132620), Color(0xFF121C29))
    ),
    LAVENDER_MIST(
        id = "lavender_mist",
        titleRu = "Лавандовый туман",
        titleEn = "Lavender Mist",
        lightColors = listOf(Color(0xFFF7F4FF), Color(0xFFECE6FF), Color(0xFFE4F0FF)),
        darkColors = listOf(Color(0xFF12111D), Color(0xFF1D1A34), Color(0xFF121C2A))
    ),
    PEACH_BLOOM(
        id = "peach_bloom",
        titleRu = "Персиковый рассвет",
        titleEn = "Peach Dawn",
        lightColors = listOf(Color(0xFFFFF8F4), Color(0xFFFDECE2), Color(0xFFF9E9F2)),
        darkColors = listOf(Color(0xFF191315), Color(0xFF281B1A), Color(0xFF211726))
    ),
    CLEAN_MINIMAL(
        id = "clean_minimal",
        titleRu = "Чистый минимал",
        titleEn = "Clean Minimal",
        lightColors = listOf(Color(0xFFFCFCFE), Color(0xFFF7F8FC), Color(0xFFFCFCFE)),
        darkColors = listOf(Color(0xFF101318), Color(0xFF131720), Color(0xFF101318))
    )
}
