package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Luminous Pastel & Expressive Signature Accents
val FluxMint = Color(0xFFE4F6EE)
val FluxLavender = Color(0xFFEDE8FC)
val FluxSky = Color(0xFFE3F2FD)

val FluxDarkMint = Color(0xFF1F382F)
val FluxDarkLavender = Color(0xFF2B2542)
val FluxDarkSky = Color(0xFF1E3245)

// Light Theme — Crisp Luminous Air
val FluxLightPrimary = Color(0xFF1A73E8)
val FluxLightOnPrimary = Color(0xFFFFFFFF)
val FluxLightPrimaryContainer = Color(0xFFDCEBFF)
val FluxLightOnPrimaryContainer = Color(0xFF0A2B5C)

val FluxLightSecondary = Color(0xFF00897B)
val FluxLightOnSecondary = Color(0xFFFFFFFF)
val FluxLightSecondaryContainer = Color(0xFFD6F4EE)
val FluxLightOnSecondaryContainer = Color(0xFF063831)

val FluxLightTertiary = Color(0xFF6750A4)
val FluxLightOnTertiary = Color(0xFFFFFFFF)
val FluxLightTertiaryContainer = Color(0xFFECE4FF)
val FluxLightOnTertiaryContainer = Color(0xFF231156)

val FluxLightBackground = Color(0xFFF6F8FC)
val FluxLightOnBackground = Color(0xFF121722)
val FluxLightSurface = Color(0xFFFFFFFF)
val FluxLightOnSurface = Color(0xFF121722)
val FluxLightSurfaceVariant = Color(0xFFEEF3FB)
val FluxLightOnSurfaceVariant = Color(0xFF536075)
val FluxLightOutline = Color(0xFFDCE4F0)

// Dark Theme — Deep Slate Aurora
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
        stripeA = Color(0xFFEAF3FF),
        stripeB = Color(0xFFEBF7F3)
    ),
    M3_EXPRESSIVE(
        id = "m3_expressive",
        primaryLight = Color(0xFF5B4BDB),
        primaryDark = Color(0xFFC5B8FF),
        secondaryLight = Color(0xFF00897B),
        secondaryDark = Color(0xFF6FF7DE),
        stripeA = Color(0xFFEDE7FF),
        stripeB = Color(0xFFE0F7F4)
    ),
    OCEAN_BREEZE(
        id = "meadow_mint",
        primaryLight = Color(0xFF1E8E68),
        primaryDark = Color(0xFF82E2AE),
        secondaryLight = Color(0xFF2FA37C),
        secondaryDark = Color(0xFF9AE6B4),
        stripeA = Color(0xFFE3F9EE),
        stripeB = Color(0xFFF0FBF4)
    ),
    LAVENDER_DREAM(
        id = "sunset_peach",
        primaryLight = Color(0xFFD2623D),
        primaryDark = Color(0xFFF3A683),
        secondaryLight = Color(0xFF8E5BB4),
        secondaryDark = Color(0xFFD4A5D9),
        stripeA = Color(0xFFFFEFE6),
        stripeB = Color(0xFFF8ECF6)
    ),
    LAVENDER_SKY(
        id = "lavender_sky",
        primaryLight = Color(0xFF5A58E8),
        primaryDark = Color(0xFFABA9FF),
        secondaryLight = Color(0xFF2889D4),
        secondaryDark = Color(0xFF89CFF0),
        stripeA = Color(0xFFEEEBFF),
        stripeB = Color(0xFFE6F4FF)
    ),
    ROSE_QUARTZ(
        id = "rose_quartz",
        primaryLight = Color(0xFFD0467A),
        primaryDark = Color(0xFFF49AB9),
        secondaryLight = Color(0xFF6074D8),
        secondaryDark = Color(0xFFA4B4F5),
        stripeA = Color(0xFFFFECF2),
        stripeB = Color(0xFFEEF0FF)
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
