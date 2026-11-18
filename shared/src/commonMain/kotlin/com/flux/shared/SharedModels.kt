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
            titleRu = "Пастель flux",
            titleEn = "flux Pastel",
            primaryLightHex = 0xFF3A86C8,
            secondaryLightHex = 0xFF4D9A7C,
            primaryDarkHex = 0xFF83C7E8,
            secondaryDarkHex = 0xFF88D0AF,
            stripeAHex = 0xFFD9F3E6,
            stripeBHex = 0xFFE8E2FA
        ),
        SharedAccentPalette(
            id = "meadow_mint",
            titleRu = "Мятное утро",
            titleEn = "Morning Mint",
            primaryLightHex = 0xFF2F855A,
            secondaryLightHex = 0xFF38A169,
            primaryDarkHex = 0xFF82E2AE,
            secondaryDarkHex = 0xFF9AE6B4,
            stripeAHex = 0xFFD9F7E6,
            stripeBHex = 0xFFECF9EB
        ),
        SharedAccentPalette(
            id = "sunset_peach",
            titleRu = "Мягкий персик",
            titleEn = "Soft Peach",
            primaryLightHex = 0xFFC06745,
            secondaryLightHex = 0xFF8D62A6,
            primaryDarkHex = 0xFFF3A683,
            secondaryDarkHex = 0xFFD4A5D9,
            stripeAHex = 0xFFFCE9DF,
            stripeBHex = 0xFFF5E5F2
        ),
        SharedAccentPalette(
            id = "lavender_sky",
            titleRu = "Лавандовое небо",
            titleEn = "Lavender Sky",
            primaryLightHex = 0xFF5D5CE0,
            secondaryLightHex = 0xFF3E92CC,
            primaryDarkHex = 0xFFABA9FF,
            secondaryDarkHex = 0xFF89CFF0,
            stripeAHex = 0xFFEAE8FF,
            stripeBHex = 0xFFE0F2FE
        ),
        SharedAccentPalette(
            id = "rose_quartz",
            titleRu = "Розовый кварц",
            titleEn = "Rose Quartz",
            primaryLightHex = 0xFFC24D78,
            secondaryLightHex = 0xFF6B7FD7,
            primaryDarkHex = 0xFFF49AB9,
            secondaryDarkHex = 0xFFA4B4F5,
            stripeAHex = 0xFFFDE8EF,
            stripeBHex = 0xFFEAEBFF
        )
    )

    val wallpapers: List<SharedWallpaperPreset> = listOf(
        SharedWallpaperPreset("pastel_breeze", "Пастельный бриз", "Pastel Breeze", 0xFFF8FAFF, 0xFFEBF7F2, 0xFFF1ECFF),
        SharedWallpaperPreset("mint_cloud", "Мятное облако", "Mint Cloud", 0xFFF2FBF7, 0xFFDCF5EA, 0xFFEBF4FF),
        SharedWallpaperPreset("lavender_mist", "Лавандовый туман", "Lavender Mist", 0xFFF7F4FF, 0xFFECE6FF, 0xFFE4F0FF),
        SharedWallpaperPreset("peach_bloom", "Персиковый рассвет", "Peach Dawn", 0xFFFFF8F4, 0xFFFDECE2, 0xFFF9E9F2),
        SharedWallpaperPreset("clean_minimal", "Чистый минимал", "Clean Minimal", 0xFFFBFBFD, 0xFFF6F7FB, 0xFFF2F4F8)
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
        val m = safe / 60
        val s = safe % 60
        val ms = if (m < 10) "0$m" else "$m"
        val ss = if (s < 10) "0$s" else "$s"
        return "$ms:$ss"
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
