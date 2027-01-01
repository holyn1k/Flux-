package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Luminous Pastel & Expressive Signature Accents
val FluxMint = Color(0xFFC3ECD9)
val FluxLavender = Color(0xFFD5C4FF)
val FluxSky = Color(0xFFCDE6FF)
val FluxRailPurpleLight = Color(0xFF7B5CE6)
val FluxRailLavenderLight = Color(0xFFAB92FF)
val FluxRailBaseLight = Color(0xFFE9E2FF)
val FluxRailBaseDark = Color(0xFF211C38)
val FluxRailPurpleDark = Color(0xFF9F84FF)

val FluxDarkMint = Color(0xFF1F382F)
val FluxDarkLavender = Color(0xFF2B2542)
val FluxDarkSky = Color(0xFF1E3245)

// Light Theme — Periwinkle Purple (Default)
val FluxLightPrimary = Color(0xFF5A58E8)
val FluxLightOnPrimary = Color(0xFFFFFFFF)
val FluxLightPrimaryContainer = Color(0xFFE1E0FF)
val FluxLightOnPrimaryContainer = Color(0xFF0E1159)

val FluxLightSecondary = Color(0xFF2889D4)
val FluxLightOnSecondary = Color(0xFFFFFFFF)
val FluxLightSecondaryContainer = Color(0xFFD6ECFF)
val FluxLightOnSecondaryContainer = Color(0xFF062C47)

val FluxLightTertiary = Color(0xFF6B4CE6)
val FluxLightOnTertiary = Color(0xFFFFFFFF)
val FluxLightTertiaryContainer = Color(0xFFE5DBFF)
val FluxLightOnTertiaryContainer = Color(0xFF241060)

val FluxLightBackground = Color(0xFFEBEEF7)
val FluxLightOnBackground = Color(0xFF111624)
val FluxLightSurface = Color(0xFFFFFFFF)
val FluxLightOnSurface = Color(0xFF111624)
val FluxLightSurfaceVariant = Color(0xFFE0E5F5)
val FluxLightOnSurfaceVariant = Color(0xFF47546B)
val FluxLightOutline = Color(0xFFBCC5DF)

// Dark Theme — Deep Slate Periwinkle Purple (Default)
val FluxDarkPrimary = Color(0xFFABA9FF)
val FluxDarkOnPrimary = Color(0xFF1B1D4E)
val FluxDarkPrimaryContainer = Color(0xFF34366B)
val FluxDarkOnPrimaryContainer = Color(0xFFE3E2FF)

val FluxDarkSecondary = Color(0xFF88D0AF)
val FluxDarkOnSecondary = Color(0xFF093625)
val FluxDarkSecondaryContainer = Color(0xFF1B4A37)
val FluxDarkOnSecondaryContainer = Color(0xFFD5EFE3)

val FluxDarkTertiary = Color(0xFFC4B6F0)
val FluxDarkOnTertiary = Color(0xFF271B57)
val FluxDarkTertiaryContainer = Color(0xFF3B2E73)
val FluxDarkOnTertiaryContainer = Color(0xFFEBE4FA)

val FluxDarkBackground = Color(0xFF0F1218)
val FluxDarkOnBackground = Color(0xFFEAF0F8)
val FluxDarkSurface = Color(0xFF171C24)
val FluxDarkOnSurface = Color(0xFFEAF0F8)
val FluxDarkSurfaceVariant = Color(0xFF222835)
val FluxDarkOnSurfaceVariant = Color(0xFF9EAAC0)
val FluxDarkOutline = Color(0xFF323B4D)

enum class AnimationSpeedMode(val id: String, val durationMs: Int, val springStiffness: Float, val springDamping: Float) {
    SLOW_SMOOTH("slow_smooth", 680, 130f, 0.84f),
    MEDIUM("medium", 340, 280f, 0.82f),
    OFF("off", 0, 10000f, 1.0f)
}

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
        stripeA = Color(0xFF5A58E8),
        stripeB = Color(0xFFABA9FF)
    ),
    OCEAN_BLUE(
        id = "ocean_blue",
        primaryLight = Color(0xFF1A73E8),
        primaryDark = Color(0xFF83C7E8),
        secondaryLight = Color(0xFF00897B),
        secondaryDark = Color(0xFF88D0AF),
        stripeA = Color(0xFF1A73E8),
        stripeB = Color(0xFF83C7E8)
    ),
    SUNSET_ORANGE(
        id = "sunset_orange",
        primaryLight = Color(0xFFE86A1A),
        primaryDark = Color(0xFFFFB27A),
        secondaryLight = Color(0xFFD9532F),
        secondaryDark = Color(0xFFFFCC9E),
        stripeA = Color(0xFFE86A1A),
        stripeB = Color(0xFFFFB27A)
    ),
    M3_EXPRESSIVE(
        id = "m3_expressive",
        primaryLight = Color(0xFF5B4BDB),
        primaryDark = Color(0xFFC5B8FF),
        secondaryLight = Color(0xFF00897B),
        secondaryDark = Color(0xFF6FF7DE),
        stripeA = Color(0xFFC9B4FF),
        stripeB = Color(0xFFB3E8E2)
    ),
    OCEAN_BREEZE(
        id = "meadow_mint",
        primaryLight = Color(0xFF1E8E68),
        primaryDark = Color(0xFF82E2AE),
        secondaryLight = Color(0xFF2FA37C),
        secondaryDark = Color(0xFF9AE6B4),
        stripeA = Color(0xFFB9EBD4),
        stripeB = Color(0xFFCDBEFF)
    ),
    LAVENDER_DREAM(
        id = "sunset_peach",
        primaryLight = Color(0xFFD2623D),
        primaryDark = Color(0xFFF3A683),
        secondaryLight = Color(0xFF8E5BB4),
        secondaryDark = Color(0xFFD4A5D9),
        stripeA = Color(0xFFF8CFB8),
        stripeB = Color(0xFFD8B8F2)
    ),
    LAVENDER_SKY(
        id = "lavender_sky",
        primaryLight = Color(0xFF5A58E8),
        primaryDark = Color(0xFFABA9FF),
        secondaryLight = Color(0xFF2889D4),
        secondaryDark = Color(0xFF89CFF0),
        stripeA = Color(0xFFC7C2FF),
        stripeB = Color(0xFFB7DCFF)
    ),
    ROSE_QUARTZ(
        id = "rose_quartz",
        primaryLight = Color(0xFFD0467A),
        primaryDark = Color(0xFFF49AB9),
        secondaryLight = Color(0xFF6074D8),
        secondaryDark = Color(0xFFA4B4F5),
        stripeA = Color(0xFFF7BDD3),
        stripeB = Color(0xFFC8CEFF)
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
        titleRu = "Светлый бриз",
        titleEn = "Airy Breeze",
        lightColors = listOf(Color(0xFFF8FBFF), Color(0xFFF1F7FF), Color(0xFFF4F8FC)),
        darkColors = listOf(Color(0xFF0F1218), Color(0xFF14212C), Color(0xFF18172B))
    ),
    EXPRESSIVE_AURORA(
        id = "expressive_aurora",
        titleRu = "Сияние M3E",
        titleEn = "M3E Aurora",
        lightColors = listOf(Color(0xFFF6F2FF), Color(0xFFEDF6FF), Color(0xFFEEFBF6)),
        darkColors = listOf(Color(0xFF131122), Color(0xFF191C34), Color(0xFF112428))
    ),
    MINT_CLOUD(
        id = "mint_cloud",
        titleRu = "Мятное облако",
        titleEn = "Mint Cloud",
        lightColors = listOf(Color(0xFFF3FCF8), Color(0xFFE6F8F0), Color(0xFFF0F7FF)),
        darkColors = listOf(Color(0xFF0E1614), Color(0xFF132620), Color(0xFF121C29))
    ),
    LAVENDER_MIST(
        id = "lavender_mist",
        titleRu = "Лавандовый туман",
        titleEn = "Lavender Mist",
        lightColors = listOf(Color(0xFFF8F5FF), Color(0xFFF0EBFF), Color(0xFFEAF3FF)),
        darkColors = listOf(Color(0xFF12111D), Color(0xFF1D1A34), Color(0xFF121C2A))
    ),
    PEACH_BLOOM(
        id = "peach_bloom",
        titleRu = "Персиковый рассвет",
        titleEn = "Peach Dawn",
        lightColors = listOf(Color(0xFFFFF9F5), Color(0xFFFDF0E8), Color(0xFFFBF0F6)),
        darkColors = listOf(Color(0xFF191315), Color(0xFF281B1A), Color(0xFF211726))
    ),
    CLEAN_MINIMAL(
        id = "clean_minimal",
        titleRu = "Чистый белый",
        titleEn = "Pure Light",
        lightColors = listOf(Color(0xFFFFFFFF), Color(0xFFFAFBFD), Color(0xFFF5F7FA)),
        darkColors = listOf(Color(0xFF0F1218), Color(0xFF131822), Color(0xFF0F1218))
    )
}
