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
        )
    )
}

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
