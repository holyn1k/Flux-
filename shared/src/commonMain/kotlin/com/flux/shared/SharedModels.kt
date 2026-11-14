package com.flux.shared

const val DEFAULT_SUBSCRIPTION_URL = "https://mishagin-vpn.holyn1k3.workers.dev/"

enum class SharedProxyProtocol(val label: String, val directBridgeSupported: Boolean = true) {
    VLESS("VLESS", true),
    TROJAN("TROJAN", true),
    VMESS("VMESS", false),
    SHADOWSOCKS("SS", true),
    SOCKS5("SOCKS5", true),
    HTTP("HTTP", true),
    MTPROTO("MTPROTO", true),
    HYSTERIA2("HY2", false),
    TUIC("TUIC", false),
    WIREGUARD("WG", false),
    ANYTLS("ANYTLS", true),
    SSR("SSR", false),
    OTHER("PROXY", false)
}

data class SharedVpnNode(
    val id: String,
    val name: String,
    @OptIn(kotlin.experimental.ExperimentalObjCName::class)
    @property:kotlin.native.ObjCName("proxyProtocol")
    val protocol: SharedProxyProtocol,
    val host: String,
    val port: Int,
    val uuidOrPassword: String = "",
    val secret: String = "",
    val username: String = "",
    val network: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val wsPath: String = "/",
    val wsHost: String = "",
    val allowInsecure: Boolean = false,
    val alpn: String = "",
    val flow: String = "",
    val fingerprint: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val extraInfo: String = "",
    val pingMs: Int = Int.MAX_VALUE,
    val rawUri: String = ""
) {
    val isLocallyTunnelable: Boolean
        get() = when (protocol) {
            SharedProxyProtocol.MTPROTO, SharedProxyProtocol.SOCKS5, SharedProxyProtocol.HTTP -> true
            SharedProxyProtocol.VLESS, SharedProxyProtocol.TROJAN, SharedProxyProtocol.ANYTLS -> {
                val net = network.lowercase()
                val sec = security.lowercase()
                (net in listOf("", "tcp", "raw", "ws", "httpupgrade")) && sec != "reality"
            }
            SharedProxyProtocol.SHADOWSOCKS -> {
                val cipher = secret.lowercase().ifBlank { "aes-256-gcm" }
                cipher in setOf(
                    "aes-128-gcm",
                    "aes-256-gcm",
                    "chacha20-ietf-poly1305",
                    "chacha20-poly1305",
                    "2022-blake3-aes-128-gcm",
                    "2022-blake3-aes-256-gcm",
                    "none",
                    "plain"
                )
            }
            else -> false
        }
}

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
            primaryLightHex = 0xFF3E84A8,
            secondaryLightHex = 0xFF538D74,
            primaryDarkHex = 0xFF83C7E8,
            secondaryDarkHex = 0xFF88D0AF,
            stripeAHex = 0xFFD9F3E6,
            stripeBHex = 0xFFE5DEFA
        ),
        SharedAccentPalette(
            id = "ocean_sky",
            titleRu = "Морской бриз",
            titleEn = "Ocean Sky",
            primaryLightHex = 0xFF2B6CB0,
            secondaryLightHex = 0xFF319795,
            primaryDarkHex = 0xFF7CC4FA,
            secondaryDarkHex = 0xFF81E6D9,
            stripeAHex = 0xFFD6EEFC,
            stripeBHex = 0xFFDDF7F0
        ),
        SharedAccentPalette(
            id = "meadow_mint",
            titleRu = "Мятный сад",
            titleEn = "Meadow Mint",
            primaryLightHex = 0xFF2F855A,
            secondaryLightHex = 0xFF38A169,
            primaryDarkHex = 0xFF82E2AE,
            secondaryDarkHex = 0xFF9AE6B4,
            stripeAHex = 0xFFD5F5E3,
            stripeBHex = 0xFFEBF8E5
        ),
        SharedAccentPalette(
            id = "sunset_peach",
            titleRu = "Тёплый персик",
            titleEn = "Sunset Peach",
            primaryLightHex = 0xFFB85C38,
            secondaryLightHex = 0xFF9C528B,
            primaryDarkHex = 0xFFF3A683,
            secondaryDarkHex = 0xFFD4A5D9,
            stripeAHex = 0xFFFCE5D8,
            stripeBHex = 0xFFF6E0EF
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

    fun sanitizePhoneDigits(raw: String): String =
        raw.filter { it.isDigit() || it == '+' }
}

object SharedPlatform {
    val defaultSubscriptionUrl: String = DEFAULT_SUBSCRIPTION_URL
    fun label(): String = platformLabel()
}

object SharedLocalization {
    val russian: com.example.localization.AppLanguage = com.example.localization.AppLanguage.RU
    val english: com.example.localization.AppLanguage = com.example.localization.AppLanguage.EN
    fun strings(lang: com.example.localization.AppLanguage): com.example.localization.FluxStrings =
        com.example.localization.stringsFor(lang)
}

expect fun platformLabel(): String

expect fun decodeUtf8Base64(encoded: String): String?

expect fun parsePlatformJsonConfigs(jsonText: String): List<SharedVpnNode>
