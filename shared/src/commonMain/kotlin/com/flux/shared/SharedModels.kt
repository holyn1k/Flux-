package com.flux.shared

import com.example.localization.AppLanguage
import com.example.localization.FluxStrings
import com.example.localization.stringsFor
import kotlin.experimental.ExperimentalObjCName
import kotlin.native.ObjCName

data class SharedAccentPalette(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val primaryLightHex: Long,
    val secondaryLightHex: Long,
    val primaryDarkHex: Long,
    val secondaryDarkHex: Long,
    val stripeAHex: Long,
    val stripeBHex: Long
)

object SharedThemeTokens {
    val presets: List<SharedAccentPalette> = listOf(
        SharedAccentPalette(
            id = "flux_pastel",
            titleRu = "Фиолетовая",
            titleEn = "Purple",
            primaryLightHex = 0xFF5A58E8,
            secondaryLightHex = 0xFF2889D4,
            primaryDarkHex = 0xFFABA9FF,
            secondaryDarkHex = 0xFF89CFF0,
            stripeAHex = 0xFF5A58E8,
            stripeBHex = 0xFFABA9FF
        ),
        SharedAccentPalette(
            id = "ocean_blue",
            titleRu = "Синяя",
            titleEn = "Blue",
            primaryLightHex = 0xFF1A73E8,
            secondaryLightHex = 0xFF009688,
            primaryDarkHex = 0xFF83C7E8,
            secondaryDarkHex = 0xFF88D0AF,
            stripeAHex = 0xFF1A73E8,
            stripeBHex = 0xFF83C7E8
        ),
        SharedAccentPalette(
            id = "sunset_orange",
            titleRu = "Оранжевая",
            titleEn = "Orange",
            primaryLightHex = 0xFFE86A1A,
            secondaryLightHex = 0xFFD9532F,
            primaryDarkHex = 0xFFFFB27A,
            secondaryDarkHex = 0xFFFFCC9E,
            stripeAHex = 0xFFE86A1A,
            stripeBHex = 0xFFFFB27A
        ),
        SharedAccentPalette(
            id = "m3_expressive",
            titleRu = "Material 3 Expressive",
            titleEn = "Material 3 Expressive",
            primaryLightHex = 0xFF5B4BDB,
            secondaryLightHex = 0xFF00897B,
            primaryDarkHex = 0xFFC5B8FF,
            secondaryDarkHex = 0xFF6FF7DE,
            stripeAHex = 0xFFEDE7FF,
            stripeBHex = 0xFFE0F7F4
        ),
        SharedAccentPalette(
            id = "meadow_mint",
            titleRu = "Мятное утро",
            titleEn = "Morning Mint",
            primaryLightHex = 0xFF1E8E68,
            secondaryLightHex = 0xFF2FA37C,
            primaryDarkHex = 0xFF82E2AE,
            secondaryDarkHex = 0xFF9AE6B4,
            stripeAHex = 0xFFE3F9EE,
            stripeBHex = 0xFFF0FBF4
        ),
        SharedAccentPalette(
            id = "sunset_peach",
            titleRu = "Мягкий персик",
            titleEn = "Soft Peach",
            primaryLightHex = 0xFFD2623D,
            secondaryLightHex = 0xFF8E5BB4,
            primaryDarkHex = 0xFFF3A683,
            secondaryDarkHex = 0xFFD4A5D9,
            stripeAHex = 0xFFFFEFE6,
            stripeBHex = 0xFFF8ECF6
        ),
        SharedAccentPalette(
            id = "lavender_sky",
            titleRu = "Лавандовое небо",
            titleEn = "Lavender Sky",
            primaryLightHex = 0xFF5A58E8,
            secondaryLightHex = 0xFF2889D4,
            primaryDarkHex = 0xFFABA9FF,
            secondaryDarkHex = 0xFF89CFF0,
            stripeAHex = 0xFFEEEBFF,
            stripeBHex = 0xFFE6F4FF
        ),
        SharedAccentPalette(
            id = "rose_quartz",
            titleRu = "Розовый кварц",
            titleEn = "Rose Quartz",
            primaryLightHex = 0xFFD0467A,
            secondaryLightHex = 0xFF6074D8,
            primaryDarkHex = 0xFFF49AB9,
            secondaryDarkHex = 0xFFA4B4F5,
            stripeAHex = 0xFFFFECF2,
            stripeBHex = 0xFFEEF0FF
        )
    )

    val wallpapers: List<SharedWallpaperPreset> = listOf(
        SharedWallpaperPreset("pastel_breeze", "Светлый бриз", "Airy Breeze", 0xFFF8FBFF, 0xFFF1F7FF, 0xFFF4F8FC),
        SharedWallpaperPreset("expressive_aurora", "Сияние M3E", "M3E Aurora", 0xFFF6F2FF, 0xFFEDF6FF, 0xFFEEFBF6),
        SharedWallpaperPreset("mint_cloud", "Мятное облако", "Mint Cloud", 0xFFF3FCF8, 0xFFE6F8F0, 0xFFF0F7FF),
        SharedWallpaperPreset("lavender_mist", "Лавандовый туман", "Lavender Mist", 0xFFF8F5FF, 0xFFF0EBFF, 0xFFEAF3FF),
        SharedWallpaperPreset("peach_bloom", "Персиковый рассвет", "Peach Dawn", 0xFFFFF9F5, 0xFFFDF0E8, 0xFFFBF0F6),
        SharedWallpaperPreset("clean_minimal", "Чистый белый", "Pure Light", 0xFFFFFFFF, 0xFFFAFBFD, 0xFFF5F7FA)
    )
}

data class SharedWallpaperPreset(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val topHex: Long,
    val midHex: Long,
    val bottomHex: Long
)

object SharedFormatting {
    fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        val ms = if (m < 10) "0$m" else "$m"
        val ss = if (s < 10) "0$s" else "$s"
        return if (h > 0) "$h:$ms:$ss" else "$ms:$ss"
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${((kb * 10.0).toInt() / 10.0)} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return "${((mb * 10.0).toInt() / 10.0)} MB"
        val gb = mb / 1024.0
        return "${((gb * 100.0).toInt() / 100.0)} GB"
    }

    fun sanitizePhoneDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() || it == '+' }
        return if (digits.startsWith("8") && digits.length == 11) {
            "+7${digits.drop(1)}"
        } else if (digits.isNotEmpty() && !digits.startsWith("+")) {
            "+$digits"
        } else {
            digits
        }
    }
}

object SharedPlatform {
    fun label(): String = platformLabel()
}

object SharedLocalization {
    val russian: AppLanguage = AppLanguage.RU
    val english: AppLanguage = AppLanguage.EN
    fun strings(lang: AppLanguage): FluxStrings = stringsFor(lang)
}

@OptIn(ExperimentalObjCName::class)
interface SharedCancellable {
    @ObjCName("cancel")
    fun cancel()
}

expect fun platformLabel(): String

expect fun decodeUtf8Base64(encoded: String): String?
