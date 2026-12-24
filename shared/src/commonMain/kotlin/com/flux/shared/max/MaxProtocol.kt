package com.flux.shared.max

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object MaxEndpoints {
    const val TCP_HOST = "api2.oneme.ru"
    const val ALT_TCP_HOST = "api.oneme.ru"
    const val TCP_PORT = 443
    val TCP_FALLBACK_IPS = listOf("155.212.204.194", "155.212.204.90", "155.212.204.150")
    const val WS_URL = "wss://ws-api.oneme.ru/websocket"
    const val ALT_WS_URL = "wss://api.oneme.ru/websocket"
    val WS_FALLBACK_IPS = listOf("155.212.204.133", "155.212.204.70")
    const val ORIGIN = "https://web.max.ru"
    const val PROTOCOL_VERSION = 11
    const val TCP_PROTOCOL_VERSION = 10
    const val MOBILE_APP_VERSION = "26.37.1"
    const val MOBILE_BUILD_NUMBER = 6900
    const val ALT_MOBILE_APP_VERSION = "26.37.0"
    const val ALT_MOBILE_BUILD_NUMBER = 6886
    const val LTS_MOBILE_APP_VERSION = "26.36.2"
    const val LTS_MOBILE_BUILD_NUMBER = 6879
    const val FALLBACK_LATEST_APP_VERSION = "26.41.0"
    const val FALLBACK_LATEST_BUILD_NUMBER = 6931
    const val LEGACY_MOBILE_APP_VERSION = "26.37.1"
    const val CLASSIC_MOBILE_APP_VERSION = "26.41.0"
    const val WEB_APP_VERSION = "26.28.0"
    const val ALT_WEB_APP_VERSION = "26.8.4"
    const val PYMAX_HASHES_URL = "https://hashes.pymax.org/versions.json"
    val PYMAX_HASHES_URLS = listOf(
        "https://hashes.pymax.org/versions.json",
        "https://raw.githubusercontent.com/MaxApiTeam/PyMax/main/src/pymax/versions/versions.json"
    )
    const val DEFAULT_MOBILE_USER_AGENT =
        "OKMessages/26.37.1 (Android 15; samsung SM-S911B; ru)"
    const val DEFAULT_WEB_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36"
    const val DEFAULT_USER_AGENT = DEFAULT_MOBILE_USER_AGENT
    const val DEFAULT_CONFIG_HASH =
        "00000000-0000000000000000-00000000-0000000000000000-0000000000000000-0-0000000000000000-00000000"

    const val RUSSIAN_TRUSTED_ROOT_CA_BASE64 =
        "MIIFwjCCA6qgAwIBAgICEAAwDQYJKoZIhvcNAQELBQAwcDELMAkGA1UEBhMCUlUx" +
            "PzA9BgNVBAoMNlRoZSBNaW5pc3RyeSBvZiBEaWdpdGFsIERldmVsb3BtZW50IGFu" +
            "ZCBDb21tdW5pY2F0aW9uczEgMB4GA1UEAwwXUnVzc2lhbiBUcnVzdGVkIFJvb3Qg" +
            "Q0EwHhcNMjIwMzAxMjEwNDE1WhcNMzIwMjI3MjEwNDE1WjBwMQswCQYDVQQGEwJS" +
            "VTE/MD0GA1UECgw2VGhlIE1pbmlzdHJ5IG9mIERpZ2l0YWwgRGV2ZWxvcG1lbnQg" +
            "YW5kIENvbW11bmljYXRpb25zMSAwHgYDVQQDDBdSdXNzaWFuIFRydXN0ZWQgUm9v" +
            "dCBDQTCCAiIwDQYJKoZIhvcNAQEBBQADggIPADCCAgoCggIBAMfFOZ8pUAL3+r2n" +
            "qqE0Zp52selXsKGFYoG0GM5bwz1bSFtCt+AZQMhkWQheI3poZAToYJu69pHLKS6Q" +
            "XBiwBC1cvzYmUYKMYZC7jE5YhEU2bSL0mX7NaMxMDmH2/NwuOVRj8OImVa5s1F4U" +
            "zn4Kv3PFlDBjjSjXKVY9kmjUBsXQrIHeaqmUIsPIlNWUnimXS0I0abExqkbdrXbX" +
            "YwCOXhOO2pDUx3ckmJlCMUGacUTnylyQW2VsJIyIGA8V0xzdaeUXg0VZ6ZmNUr5Y" +
            "Ber/EAOLPb8NYpsAhJe2mXjMB/J9HNsoFMBFJ0lLOT/+dQvjbdRZoOT8eqJpWnVD" +
            "U+QL/qEZnz57N88OWM3rabJkRNdU/Z7x5SFIM9FrqtN8xewsiBWBI0K6XFuOBOTD" +
            "4V08o4TzJ8+Ccq5XlCUW2L48pZNCYuBDfBh7FxkB7qDgGDiaftEkZZfApRg2E+M9" +
            "G8wkNKTPLDc4wH0FDTijhgxR3Y4PiS1HL2Zhw7bD3CbslmEGgfnnZojNkJtcLeBH" +
            "BLa52/dSwNU4WWLubaYSiAmA9IUMX1/RpfpxOxd4Ykmhz97oFbUaDJFipIggx5sX" +
            "ePAlkTdWnv+RWBxlJwMQ25oEHmRguNYf4Zr/Rxr9cS93Y+mdXIZaBEE0KS2iLRqa" +
            "OiWBki9IMQU4phqPOBAaG7A+eP8PAgMBAAGjZjBkMB0GA1UdDgQWBBTh0YHlzlpf" +
            "BKrS6badZrHF+qwshzAfBgNVHSMEGDAWgBTh0YHlzlpfBKrS6badZrHF+qwshzAS" +
            "BgNVHRMBAf8ECDAGAQH/AgEEMA4GA1UdDwEB/wQEAwIBhjANBgkqhkiG9w0BAQsF" +
            "AAOCAgEAALIY1wkilt/urfEVM5vKzr6utOeDWCUczmWX/RX4ljpRdgF+5fAIS4vH" +
            "tmXkqpSCOVeWUrJV9QvZn6L227ZwuE15cWi8DCDal3Ue90WgAJJZMfTshN4OI8cq" +
            "W9E4EG9wglbEtMnObHlms8F3CHmrw3k6KmUkWGoa+/ENmcVl68u/cMRl1JbW2bM+" +
            "/3A+SAg2c6iPDlehczKx2oa95QW0SkPPWGuNA/CE8CpyANIhu9XFrj3RQ3EqeRcS" +
            "AQQod1RNuHpfETLU/A2gMmvn/w/sx7TB3W5BPs6rprOA37tutPq9u6FTZOcG1Oqj" +
            "C/B7yTqgI7rbyvox7DEXoX7rIiEqyNNUguTk/u3SZ4VXE2kmxdmSh3TQvybfbnXV" +
            "4JbCZVaqiZraqc7oZMnRoWrXRG3ztbnbes/9qhRGI7PqXqeKJBztxRTEVj8ONs1d" +
            "WN5szTwaPIvhkhO3CO5ErU2rVdUr89wKpNXbBODFKRtgxUT70YpmJ46VVaqdAhOZ" +
            "D9EUUn4YaeLaS8AjSF/h7UkjOibNc4qVDiPP+rkehFWM66PVnP1Msh93tc+taIfC" +
            "EYVMxjh8zNbFuoc7fzvvrFILLe7ifvEIUqSVIC/AzplM/Jxw7buXFeGP1qVCBEHq" +
            "391d/9RAfaZ12zkwFsl+IKwE/OZxW8AHa9i1p4GO0YSNuczzEm4="

    fun russianTrustedRootCaPem(): String = buildString {
        appendLine("-----BEGIN CERTIFICATE-----")
        var idx = 0
        while (idx < RUSSIAN_TRUSTED_ROOT_CA_BASE64.length) {
            val end = (idx + 64).coerceAtMost(RUSSIAN_TRUSTED_ROOT_CA_BASE64.length)
            appendLine(RUSSIAN_TRUSTED_ROOT_CA_BASE64.substring(idx, end))
            idx = end
        }
        append("-----END CERTIFICATE-----")
    }
}

data class ApkBuildFingerprint(
    val appVersion: String,
    val buildNumber: Int,
    val certMetaSha256: String,
    val dexMetaSha256: String,
    val soMetaSha256: Map<String, String>
) {
    fun generateModeBytes(
        deviceId: String,
        callsSeed: Long,
        arch: String = "arm64-v8a"
    ): ByteArray {
        val seedBytes = MaxSha256.longToBigEndianBytes(callsSeed)
        val deviceBytes = deviceId.encodeToByteArray()
        val certBytes = MaxSha256.hexToBytes(certMetaSha256)
        val dexBytes = MaxSha256.hexToBytes(dexMetaSha256)
        val soHex = soMetaSha256[arch] ?: soMetaSha256["arm64-v8a"].orEmpty()
        val soBytes = MaxSha256.hexToBytes(soHex)

        val h1 = MaxSha256.digest(certBytes + seedBytes + deviceBytes)
        val h2 = MaxSha256.digest(dexBytes + seedBytes + deviceBytes)
        val h3 = MaxSha256.digest(soBytes + seedBytes + deviceBytes)
        return h1 + h2 + h3
    }
}

object ApkFingerprintCatalog {
    private val builtInEntries: Map<String, ApkBuildFingerprint> = linkedMapOf(
        "26.37.1" to ApkBuildFingerprint(
            appVersion = "26.37.1",
            buildNumber = 6900,
            certMetaSha256 = "1684414033eb263e2c615f8b7df5ed8793850a07656304997fbf07e9e21e1e93",
            dexMetaSha256 = "dfa98ab26b96aed92da79424d30b71d265a51d8df4d2278c1a53e78a877f647b",
            soMetaSha256 = mapOf(
                "arm64-v8a" to "09d48edd1d5de5ff00f8dab591b69a5f2bea41d74747a8bbede13a682d3a9aa7",
                "armeabi-v7a" to "61930b6f9dcb7f1b26b38493917957bd028584ab4927edff8264a85cf7f16303",
                "x86" to "1a676b7e2885cdb4270d97ad121cd07b463c28295602910df8d8ea406ab55403",
                "x86_64" to "7eafe59f98f49642cc786bbf9532148d2bdb20f7fe3738f2fa7b77b096a395b3"
            )
        ),
        "26.37.0" to ApkBuildFingerprint(
            appVersion = "26.37.0",
            buildNumber = 6886,
            certMetaSha256 = "1684414033eb263e2c615f8b7df5ed8793850a07656304997fbf07e9e21e1e93",
            dexMetaSha256 = "9d941aea70a93c825d979111d518c4cc5061db9ecec530407205c289f0b06f2b",
            soMetaSha256 = mapOf(
                "arm64-v8a" to "09d48edd1d5de5ff00f8dab591b69a5f2bea41d74747a8bbede13a682d3a9aa7",
                "armeabi-v7a" to "61930b6f9dcb7f1b26b38493917957bd028584ab4927edff8264a85cf7f16303",
                "x86" to "1a676b7e2885cdb4270d97ad121cd07b463c28295602910df8d8ea406ab55403",
                "x86_64" to "7eafe59f98f49642cc786bbf9532148d2bdb20f7fe3738f2fa7b77b096a395b3"
            )
        ),
        "26.36.2" to ApkBuildFingerprint(
            appVersion = "26.36.2",
            buildNumber = 6879,
            certMetaSha256 = "1684414033eb263e2c615f8b7df5ed8793850a07656304997fbf07e9e21e1e93",
            dexMetaSha256 = "3d960099bcd1b97bc21bf7826f87689a44ce0d29de5534d24ea9e0c1efc78a7f",
            soMetaSha256 = mapOf(
                "arm64-v8a" to "85ba5340d5a9e031623d938d7180ab4ad5ba1e6ed596215bd3278f71f280fa46",
                "armeabi-v7a" to "722f9e5254e247576d99f7f3c46382151bcdbdc4ef1a58d432d612d400cc7720",
                "x86" to "e22fd336b2a4bb00bdefde00f5618ae385dc73a49040aa5167b1b23f5b6fb188",
                "x86_64" to "00a641e017691534957f2b0775f4768c5f3ad2334c6c2d6c7a7b1b723ade8031"
            )
        )
    )

    const val OFFICIAL_MAX_CERT_SHA256 =
        "1684414033eb263e2c615f8b7df5ed8793850a07656304997fbf07e9e21e1e93"

    private var entries: Map<String, ApkBuildFingerprint> = builtInEntries
    var hasRemoteCatalogLoaded: Boolean = false
        private set

    fun latestEntry(): ApkBuildFingerprint =
        entries.values.maxByOrNull { it.buildNumber } ?: builtInEntries.getValue(MaxEndpoints.MOBILE_APP_VERSION)

    fun sortedNewestFirst(): List<ApkBuildFingerprint> =
        entries.values.sortedByDescending { it.buildNumber }

    fun resolveExact(appVersion: String?): ApkBuildFingerprint? =
        appVersion?.let { entries[it] }

    fun resolve(appVersion: String?): ApkBuildFingerprint =
        entries[appVersion] ?: latestEntry()

    private fun normalizeSha256(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase()?.removePrefix("0x").orEmpty()
        return if (cleaned.length == 64 && cleaned.all { it in '0'..'9' || it in 'a'..'f' }) cleaned else ""
    }

    /**
     * Parses remote PyMax-compatible `versions.json` catalog and merges valid APK hash entries.
     * Supports camelCase and snake_case keys (`buildNumber`/`build_number`/`version_code`),
     * flat or nested `hashes`/`fingerprint`/`meta`/`android` objects, `{ "versions": { ... } }`,
     * top-level version maps, and JSON arrays.
     */
    fun mergeFromVersionsJson(rawJson: String): Int {
        if (rawJson.isBlank()) return 0
        return runCatching {
            val root = MaxPacketCodec.json.parseToJsonElement(rawJson)
            val parsed = LinkedHashMap<String, ApkBuildFingerprint>()
            val rootObj = root as? JsonObject
            val rootDefaultCert = normalizeSha256(
                rootObj?.str("certMetaSha256")
                    ?: rootObj?.str("cert_meta_sha256")
                    ?: rootObj?.str("certSha256")
                    ?: rootObj?.str("cert_sha256")
                    ?: rootObj?.str("cert")
            ).ifBlank { OFFICIAL_MAX_CERT_SHA256 }

            val ignoredKeys = setOf("latest", "updated_at", "updatedAt", "schema", "meta", "metadata", "default", "cert")

            fun parseItem(versionHint: String?, obj: JsonObject) {
                val hint = versionHint?.takeUnless { it.lowercase() in ignoredKeys }
                val version = (
                    obj.str("appVersion")
                        ?: obj.str("app_version")
                        ?: obj.str("version")
                        ?: obj.str("versionName")
                        ?: obj.str("version_name")
                        ?: hint
                    )?.trim().orEmpty()
                val nested = obj.obj("hashes")
                    ?: obj.obj("fingerprint")
                    ?: obj.obj("fingerprints")
                    ?: obj.obj("meta")
                    ?: obj.obj("android")
                val build = obj.intOrNull("buildNumber")
                    ?: obj.intOrNull("build_number")
                    ?: obj.intOrNull("build")
                    ?: obj.intOrNull("versionCode")
                    ?: obj.intOrNull("version_code")
                    ?: obj.intOrNull("code")
                    ?: nested?.intOrNull("buildNumber")
                    ?: nested?.intOrNull("build_number")
                    ?: nested?.intOrNull("versionCode")
                    ?: nested?.intOrNull("version_code")
                    ?: 0
                val cert = normalizeSha256(
                    obj.str("certMetaSha256")
                        ?: obj.str("cert_meta_sha256")
                        ?: obj.str("certSha256")
                        ?: obj.str("cert_sha256")
                        ?: obj.str("certHash")
                        ?: obj.str("cert_hash")
                        ?: obj.str("cert")
                        ?: nested?.str("certMetaSha256")
                        ?: nested?.str("cert_meta_sha256")
                        ?: nested?.str("certSha256")
                        ?: nested?.str("cert_sha256")
                        ?: nested?.str("cert")
                ).ifBlank { rootDefaultCert }
                val dex = normalizeSha256(
                    obj.str("dexMetaSha256")
                        ?: obj.str("dex_meta_sha256")
                        ?: obj.str("dexSha256")
                        ?: obj.str("dex_sha256")
                        ?: obj.str("dexHash")
                        ?: obj.str("dex_hash")
                        ?: obj.str("dex")
                        ?: nested?.str("dexMetaSha256")
                        ?: nested?.str("dex_meta_sha256")
                        ?: nested?.str("dexSha256")
                        ?: nested?.str("dex_sha256")
                        ?: nested?.str("dex")
                )
                val soObj = obj.obj("soMetaSha256")
                    ?: obj.obj("so_meta_sha256")
                    ?: obj.obj("soSha256")
                    ?: obj.obj("so_sha256")
                    ?: obj.obj("soHashes")
                    ?: obj.obj("so_hashes")
                    ?: obj.obj("so")
                    ?: obj.obj("libs")
                    ?: obj.obj("abis")
                    ?: obj.obj("arches")
                    ?: nested?.obj("soMetaSha256")
                    ?: nested?.obj("so_meta_sha256")
                    ?: nested?.obj("soSha256")
                    ?: nested?.obj("so_sha256")
                    ?: nested?.obj("so")
                    ?: nested?.obj("libs")
                val soMap = LinkedHashMap<String, String>()
                soObj?.forEach { (archKey, el) ->
                    val hash = normalizeSha256(runCatching { el.jsonPrimitive.contentOrNull }.getOrNull())
                    if (hash.isNotEmpty()) {
                        soMap[archKey] = hash
                    }
                }
                if (version.isNotBlank() && build > 0 && cert.length == 64 && dex.length == 64 && soMap.isNotEmpty()) {
                    parsed[version] = ApkBuildFingerprint(
                        appVersion = version,
                        buildNumber = build,
                        certMetaSha256 = cert,
                        dexMetaSha256 = dex,
                        soMetaSha256 = soMap
                    )
                }
            }

            when (root) {
                is JsonObject -> {
                    val arr = root.arr("versions")
                    if (arr != null) {
                        arr.forEach { el -> el.asObjOrNull()?.let { parseItem(null, it) } }
                    } else {
                        val container = root.obj("versions") ?: root.obj("android") ?: root
                        container.forEach { (k, v) ->
                            v.asObjOrNull()?.let { parseItem(k, it) }
                        }
                    }
                }
                is JsonArray -> {
                    root.forEach { el -> el.asObjOrNull()?.let { parseItem(null, it) } }
                }
                else -> Unit
            }

            if (parsed.isNotEmpty()) {
                val merged = LinkedHashMap<String, ApkBuildFingerprint>(builtInEntries)
                merged.putAll(entries)
                merged.putAll(parsed)
                entries = merged
                hasRemoteCatalogLoaded = true
            }
            parsed.size
        }.getOrDefault(0)
    }
}

enum class MaxTransportKind {
    TCP_BINARY,
    WEBSOCKET_WEB
}

enum class MaxConnectionProtocolMode(val id: String) {
    LEGACY_V12("legacy_v12"),
    MODERN_V13("modern_v13");

    companion object {
        fun fromId(raw: String?): MaxConnectionProtocolMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LEGACY_V12
    }
}

data class MaxConnectionMethod(
    val id: String,
    val transportKind: MaxTransportKind,
    val label: String,
    val profileOverride: MaxDeviceProfile? = null,
    val host: String = MaxEndpoints.TCP_HOST,
    val wsUrl: String = MaxEndpoints.WS_URL,
    val binaryProtocolVersion: Int = MaxEndpoints.PROTOCOL_VERSION
)

/**
 * MAX (OneMe) protocol opcodes mapped from PyMax & OneMe ver=10/11 spec.
 */
object MaxOpcode {
    const val PING = 1
    const val DEBUG = 2
    const val RECONNECT = 3
    const val LOG = 5
    const val SESSION_INIT = 6
    const val LOGIN2 = 8

    const val PROFILE_UPDATE = 16
    const val AUTH_REQUEST = 17
    const val AUTH = 18
    const val LOGIN = 19
    const val LOGOUT = 20
    const val SYNC = 21
    const val CONFIG = 22
    const val AUTH_CONFIRM = 23
    const val AUTH_CONFIRM_TRACK = 23
    const val ASSETS_GET = 26
    const val ASSETS_SYNC = 27
    const val ASSETS_UPDATE = 27
    const val ASSETS_GET_BY_IDS = 28
    const val ASSETS_ADD = 29
    const val ASSETS_REMOVE = 259
    const val ASSETS_MOVE = 260
    const val ASSETS_LIST_MODIFY = 261

    const val CONTACT_INFO_BATCH = 32
    const val GET_CONTACTS = 32
    const val CONTACT_INFO = 33
    const val CONTACT_UPDATE = 34
    const val CONTACT_REMOVE = 35
    const val CONTACTS_PRESENCE = 36
    const val CONTACT_BLOCK = 37
    const val CONTACT_UNBLOCK = 38
    const val CONTACT_PHOTOS = 39
    const val REMOVE_CONTACT_PHOTO = 43
    const val CONTACT_INFO_BY_PHONE = 46

    const val CHAT_INFO = 48
    const val CHAT_HISTORY = 49
    const val CHAT_MARK_READ = 50
    const val CHAT_MEDIA = 51
    const val CHAT_DELETE = 52
    const val GET_CHATS = 53
    const val CHAT_CLEAR = 54
    const val CHAT_UPDATE = 55
    const val CHAT_JOIN = 57
    const val CHAT_LEAVE = 58
    const val CHAT_MEMBERS = 59
    const val PUBLIC_SEARCH = 60
    const val CHAT_CREATE = 63

    const val MSG_SEND = 64
    const val MSG_TYPING = 65
    const val MSG_DELETE = 66
    const val MSG_EDIT = 67
    const val MSG_GET = 71
    const val MSG_SEARCH = 73
    const val CHAT_SUBSCRIBE = 75
    const val CHAT_MEMBERS_UPDATE = 77
    const val CHAT_PIN_SET_VISIBILITY = 86
    const val CHAT_PIN = CHAT_UPDATE // 55: MAX pins/unpins messages via CHAT_UPDATE (pinMessageId)

    // Calls & Video (verified from Komet opcode_map)
    const val VIDEO_CHAT_START = 76
    const val VIDEO_CHAT_START_ACTIVE = 78
    const val VIDEO_CHAT_HISTORY = 79
    const val VIDEO_CHAT_CREATE_JOIN_LINK = 84
    const val GET_INBOUND_CALLS = 103
    const val VIDEO_CHAT_DELETE_HISTORY = 164
    const val VIDEO_CHAT_JOIN_BY_LINK = 166
    const val VIDEO_CHAT_MEMBERS = 195

    const val PHOTO_UPLOAD = 80
    const val STICKER_UPLOAD = 81
    const val AUDIO_UPLOAD_ALT = 81
    const val VIDEO_UPLOAD = 82
    const val AUDIO_UPLOAD = 82
    const val VIDEO_PLAY_URL = 83
    const val FILE_UPLOAD = 87
    const val FILE_DOWNLOAD_URL = 88
    const val LINK_INFO = 89
    const val AUDIO_TRANSCRIPTION = 202
    const val AUDIO_PLAY = 301

    const val SESSIONS_INFO = 96
    const val SESSION_CLOSE = 97
    const val AUTH_2FA_DETAILS = 104
    const val AUTH_2FA_CREATE = 105
    const val AUTH_2FA_CHANGE = 106
    const val AUTH_VALIDATE_PASSWORD = 107
    const val AUTH_2FA_REMOVE = 108
    const val AUTH_LOGIN_CHECK_PASSWORD = 115

    // Real-time server push opcodes (verified against MAX/OneMe wire protocol)
    const val NOTIF_MESSAGE = 128
    const val NOTIF_TYPING = 129
    const val NOTIF_MARK = 130
    const val NOTIF_CONTACT = 131
    const val NOTIF_PRESENCE = 132
    const val NOTIF_CONFIG = 134
    const val NOTIF_CHAT = 135
    const val NOTIF_ATTACH = 136
    const val NOTIF_CALL = 137
    const val NOTIF_MSG_DELETE = 142
    const val NOTIF_CALLBACK_ANSWER = 143
    const val NOTIF_ASSETS_UPDATE = 150
    const val NOTIF_DRAFT = 152
    const val NOTIF_DRAFT_DISCARD = 153
    const val NOTIF_MSG_REACTIONS_CHANGED = 155
    const val NOTIF_REACTION = 156
    const val NOTIF_STORY = 157
    const val NOTIF_FOLDERS = 277
    const val NOTIF_TRANSCRIPTION_RESULT = 293

    // Legacy VoIP fallback opcodes
    const val CALL_TOKEN = 158
    const val CALL_START = 159
    const val CALL_ANSWER = 160
    const val CALL_HANGUP = 161

    // Polls, Reactions & Bot inline callbacks / Mini Apps
    const val WEB_APP_INFO = 160
    const val DRAFT_SAVE = 176
    const val DRAFT_DISCARD = 177
    const val MSG_REACTION_SET = 178
    const val MSG_REACTION_REMOVE = 179
    const val MSG_REACTIONS_GET = 180
    const val MSG_GET_DETAILED_REACTIONS = 181
    const val BOT_CALLBACK = 118
    const val MSG_SEND_CALLBACK = 118
    const val POLL_VOTE = 304
    const val POLL_VOTERS_LIST = 305
    const val POLL_GET_UPDATES = 306
    const val POLL_RETRACT = 307
    const val POLL_CANCEL_VOTE = 308

    // Stories (verified from Komet opcode_map)
    const val STORIES_LIST = 208
    const val STORIES_LIST_BY_OWNER = 209
    const val STORIES_GET_BY_OWNER = 210
    const val STORIES_GET_STATS = 211
    const val STORIES_GET_DETAILED_STATS = 212
    const val STORIES_REACT = 213
    const val STORIES_MARK = 214
    const val STORIES_SEND = 215
    const val NOTIF_STORIES_UPDATE = 216
    const val STORIES_EDIT = 217
    const val STORIES_DELETE = 218
    const val STORIES_GET_BY_STORY_ID = 220

    // Legacy stories aliases
    const val STORIES_FEED = 208
    const val STORY_POST = 215
    const val STORY_VIEW = 214

    // Chat folders
    const val FOLDERS_GET = 272
    const val FOLDER_UPDATE = 274
    const val FOLDER_DELETE = 276

    // QR Web Auth & 2FA / Registration
    const val QR_AUTH_REQUEST = 288
    const val QR_AUTH_POLL = 289
    const val AUTH_QR_APPROVE = 290
    const val LOGIN_BY_QR = 291
    const val TWO_FA_AUTH = 115
    const val REGISTER_AUTH = 23
}

object MaxCmd {
    const val REQUEST = 0
    const val RESPONSE = 1
    const val ERROR = 3
}

class MaxProtocolException(
    val errorCode: String,
    val localizedText: String,
    val opcode: Int,
    val serverMessage: String = ""
) : IllegalStateException(
    localizedText.ifBlank { serverMessage.ifBlank { errorCode.ifBlank { "Ошибка MAX ($opcode)" } } }
)

data class MaxBinaryHeader(
    val ver: Int,
    val cmd: Int,
    val seq: Int,
    val opcode: Int,
    val compFlag: Int,
    val payloadLength: Int
)

@Serializable
data class MaxFrame(
    val ver: Int = MaxEndpoints.PROTOCOL_VERSION,
    val cmd: Int = MaxCmd.REQUEST,
    val seq: Int = 0,
    val opcode: Int = 0,
    val payload: JsonObject = JsonObject(emptyMap())
)

data class MaxDeviceProfile(
    val deviceType: String = "ANDROID",
    val locale: String = "ru",
    val deviceLocale: String = "ru",
    val osVersion: String = "Android 15",
    val deviceName: String = "samsung SM-S911B",
    val headerUserAgent: String = MaxEndpoints.DEFAULT_MOBILE_USER_AGENT,
    val appVersion: String = MaxEndpoints.MOBILE_APP_VERSION,
    val buildNumber: Int = MaxEndpoints.MOBILE_BUILD_NUMBER,
    val screen: String = "xxhdpi 480dpi 1080x2340",
    val timezone: String = "Europe/Moscow",
    val pushDeviceType: String = "GCM",
    val arch: String = "arm64-v8a"
)

object MaxPacketCodec {
    const val BINARY_HEADER_SIZE = 10
    const val MAX_BINARY_PAYLOAD_BYTES = 8 * 1024 * 1024

    var platformBinaryFallbackDecoder: ((ByteArray, Int) -> JsonObject?)? = null

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun webDeviceProfile(
        locale: String = "ru",
        timezone: String = "Europe/Moscow",
        appVersion: String = MaxEndpoints.WEB_APP_VERSION
    ): MaxDeviceProfile =
        MaxDeviceProfile(
            deviceType = "WEB",
            locale = locale,
            deviceLocale = locale,
            osVersion = "Linux",
            deviceName = "Chrome",
            headerUserAgent = MaxEndpoints.DEFAULT_WEB_USER_AGENT,
            appVersion = appVersion,
            buildNumber = 0,
            screen = "1080x1920 1.0x",
            timezone = timezone,
            pushDeviceType = "",
            arch = ""
        )

    fun desktopDeviceProfile(
        locale: String = "ru",
        timezone: String = "Europe/Moscow",
        appVersion: String = MaxEndpoints.MOBILE_APP_VERSION,
        buildNumber: Int = MaxEndpoints.MOBILE_BUILD_NUMBER
    ): MaxDeviceProfile =
        MaxDeviceProfile(
            deviceType = "DESKTOP",
            locale = locale,
            deviceLocale = locale,
            osVersion = "Windows 11",
            deviceName = "Chrome",
            headerUserAgent = MaxEndpoints.DEFAULT_WEB_USER_AGENT,
            appVersion = appVersion,
            buildNumber = buildNumber,
            screen = "1920x1080 2.0x",
            timezone = timezone,
            pushDeviceType = "",
            arch = ""
        )

    fun buildQrNegotiationMethods(nativeProfile: MaxDeviceProfile): List<MaxConnectionMethod> = listOf(
        MaxConnectionMethod(
            id = "qr_ws_web_primary",
            transportKind = MaxTransportKind.WEBSOCKET_WEB,
            label = "WebSocket WEB (${MaxEndpoints.WEB_APP_VERSION})",
            profileOverride = webDeviceProfile(nativeProfile.locale, nativeProfile.timezone, MaxEndpoints.WEB_APP_VERSION),
            wsUrl = MaxEndpoints.WS_URL
        ),
        MaxConnectionMethod(
            id = "qr_ws_api_alt",
            transportKind = MaxTransportKind.WEBSOCKET_WEB,
            label = "WebSocket api.oneme.ru (${MaxEndpoints.WEB_APP_VERSION})",
            profileOverride = webDeviceProfile(nativeProfile.locale, nativeProfile.timezone, MaxEndpoints.WEB_APP_VERSION),
            wsUrl = MaxEndpoints.ALT_WS_URL
        ),
        MaxConnectionMethod(
            id = "qr_ws_web_alt",
            transportKind = MaxTransportKind.WEBSOCKET_WEB,
            label = "WebSocket WEB (${MaxEndpoints.ALT_WEB_APP_VERSION})",
            profileOverride = webDeviceProfile(nativeProfile.locale, nativeProfile.timezone, MaxEndpoints.ALT_WEB_APP_VERSION),
            wsUrl = MaxEndpoints.WS_URL
        ),
        MaxConnectionMethod(
            id = "qr_tcp_desktop_v11",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP Desktop v11 (${MaxEndpoints.MOBILE_APP_VERSION})",
            profileOverride = desktopDeviceProfile(nativeProfile.locale, nativeProfile.timezone),
            host = MaxEndpoints.TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.PROTOCOL_VERSION
        ),
        MaxConnectionMethod(
            id = "qr_tcp_desktop_v10",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP Desktop v10 (${MaxEndpoints.MOBILE_APP_VERSION})",
            profileOverride = desktopDeviceProfile(nativeProfile.locale, nativeProfile.timezone),
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
    )

    fun legacyDeviceProfile(
        nativeProfile: MaxDeviceProfile,
        appVersion: String = ApkFingerprintCatalog.latestEntry().appVersion,
        buildNumber: Int = ApkFingerprintCatalog.latestEntry().buildNumber
    ): MaxDeviceProfile = if (nativeProfile.deviceType == "ANDROID") {
        nativeProfile.copy(
            appVersion = appVersion,
            buildNumber = buildNumber,
            pushDeviceType = "",
            arch = "",
            headerUserAgent = "OKMessages/$appVersion (${nativeProfile.osVersion}; ${nativeProfile.deviceName}; ${nativeProfile.locale})"
        )
    } else {
        MaxDeviceProfile(
            deviceType = "ANDROID",
            locale = nativeProfile.locale,
            deviceLocale = nativeProfile.deviceLocale,
            osVersion = "Android 15",
            deviceName = "samsung SM-S911B",
            headerUserAgent = "OKMessages/$appVersion (Android 15; samsung SM-S911B; ${nativeProfile.locale})",
            appVersion = appVersion,
            buildNumber = buildNumber,
            screen = "xxhdpi 480dpi 1080x2340",
            timezone = nativeProfile.timezone,
            pushDeviceType = "",
            arch = ""
        )
    }

    private fun buildAndroidProfileForFingerprint(
        nativeProfile: MaxDeviceProfile,
        appVersion: String,
        buildNumber: Int
    ): MaxDeviceProfile = if (nativeProfile.deviceType == "ANDROID") {
        nativeProfile.copy(
            appVersion = appVersion,
            buildNumber = buildNumber,
            pushDeviceType = "GCM",
            arch = nativeProfile.arch.ifBlank { "arm64-v8a" },
            headerUserAgent = "OKMessages/$appVersion (${nativeProfile.osVersion}; ${nativeProfile.deviceName}; ${nativeProfile.locale})"
        )
    } else {
        MaxDeviceProfile(
            deviceType = "ANDROID",
            locale = nativeProfile.locale,
            deviceLocale = nativeProfile.deviceLocale,
            osVersion = "Android 15",
            deviceName = "samsung SM-S911B",
            headerUserAgent = "OKMessages/$appVersion (Android 15; samsung SM-S911B; ${nativeProfile.locale})",
            appVersion = appVersion,
            buildNumber = buildNumber,
            screen = "xxhdpi 480dpi 1080x2340",
            timezone = nativeProfile.timezone,
            pushDeviceType = "GCM",
            arch = "arm64-v8a"
        )
    }

    fun buildNegotiationMethods(nativeProfile: MaxDeviceProfile): List<MaxConnectionMethod> {
        val newest = ApkFingerprintCatalog.sortedNewestFirst()
        val latestFp = newest.firstOrNull() ?: ApkFingerprintCatalog.latestEntry()
        val secondFp = newest.getOrNull(1)
        val thirdFp = newest.getOrNull(2)
        val primaryAndroid = buildAndroidProfileForFingerprint(
            nativeProfile = nativeProfile,
            appVersion = latestFp.appVersion,
            buildNumber = latestFp.buildNumber
        )
        val altAndroid = buildAndroidProfileForFingerprint(
            nativeProfile = nativeProfile,
            appVersion = secondFp?.appVersion ?: MaxEndpoints.ALT_MOBILE_APP_VERSION,
            buildNumber = secondFp?.buildNumber ?: MaxEndpoints.ALT_MOBILE_BUILD_NUMBER
        )
        val ltsAndroid = buildAndroidProfileForFingerprint(
            nativeProfile = nativeProfile,
            appVersion = thirdFp?.appVersion ?: MaxEndpoints.LTS_MOBILE_APP_VERSION,
            buildNumber = thirdFp?.buildNumber ?: MaxEndpoints.LTS_MOBILE_BUILD_NUMBER
        )
        val highestVersion = if (latestFp.buildNumber >= MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER) {
            latestFp.appVersion
        } else {
            MaxEndpoints.FALLBACK_LATEST_APP_VERSION
        }
        val highestBuild = maxOf(latestFp.buildNumber, MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER)
        val bumpedAndroid = buildAndroidProfileForFingerprint(
            nativeProfile = nativeProfile,
            appVersion = highestVersion,
            buildNumber = highestBuild
        )
        // Always prioritize api.oneme.ru:443 with native TCP binary ver=10 (ver=11 is WebSocket JSON
        // and causes disconnects on binary TCP), falling back to api2.oneme.ru:443 ver=10.
        val tcpApi1V10Primary = MaxConnectionMethod(
            id = "tcp_api1_v10_primary",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${primaryAndroid.appVersion})",
            profileOverride = primaryAndroid,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val tcpApi2V10Primary = MaxConnectionMethod(
            id = "tcp_api2_v10_primary",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP v10 ${MaxEndpoints.TCP_HOST} (${primaryAndroid.appVersion})",
            profileOverride = primaryAndroid,
            host = MaxEndpoints.TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val tcpApi1V10Latest = MaxConnectionMethod(
            id = "tcp_api1_v10_latest",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${bumpedAndroid.appVersion})",
            profileOverride = bumpedAndroid,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val tcpApi1V10Alt = MaxConnectionMethod(
            id = "tcp_api1_v10_alt",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${altAndroid.appVersion})",
            profileOverride = altAndroid,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val tcpApi2V10Alt = MaxConnectionMethod(
            id = "tcp_api2_v10",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP v10 ${MaxEndpoints.TCP_HOST} (${altAndroid.appVersion})",
            profileOverride = altAndroid,
            host = MaxEndpoints.TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val tcpApi1V10Lts = MaxConnectionMethod(
            id = "tcp_api1_v10",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${ltsAndroid.appVersion})",
            profileOverride = ltsAndroid,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        return listOf(
            tcpApi1V10Primary,
            tcpApi2V10Primary,
            tcpApi1V10Latest,
            tcpApi1V10Alt,
            tcpApi2V10Alt,
            tcpApi1V10Lts
        )
    }

    /**
     * Dedicated pure-TCP auth route sequence for SMS phone login (`AUTH_REQUEST`, opcode 17):
     * tries api.oneme.ru first (global CA, zero MinTsifry TLS stalls), then api2.oneme.ru,
     * followed by the higher Android build (`26.41.0`) and Desktop TCP (`DESKTOP`) so login
     * never gets stuck on "Приложение устарело, пожалуйста, обновитесь".
     */
    fun buildAuthNegotiationMethods(nativeProfile: MaxDeviceProfile): List<MaxConnectionMethod> {
        val latestFp = ApkFingerprintCatalog.latestEntry()
        val primaryAndroid = buildAndroidProfileForFingerprint(
            nativeProfile = nativeProfile,
            appVersion = latestFp.appVersion,
            buildNumber = latestFp.buildNumber
        )
        val highestVersion = if (latestFp.buildNumber >= MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER) {
            latestFp.appVersion
        } else {
            MaxEndpoints.FALLBACK_LATEST_APP_VERSION
        }
        val highestBuild = maxOf(latestFp.buildNumber, MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER)
        val desktopProfile = desktopDeviceProfile(
            locale = nativeProfile.locale,
            timezone = nativeProfile.timezone,
            appVersion = highestVersion,
            buildNumber = highestBuild
        )

        val methods = mutableListOf(
            MaxConnectionMethod(
                id = "auth_tcp_api1_v10_signed",
                transportKind = MaxTransportKind.TCP_BINARY,
                label = "Auth TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${primaryAndroid.appVersion})",
                profileOverride = primaryAndroid,
                host = MaxEndpoints.ALT_TCP_HOST,
                binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
            ),
            MaxConnectionMethod(
                id = "auth_tcp_api2_v10_signed",
                transportKind = MaxTransportKind.TCP_BINARY,
                label = "Auth TCP v10 ${MaxEndpoints.TCP_HOST} (${primaryAndroid.appVersion})",
                profileOverride = primaryAndroid,
                host = MaxEndpoints.TCP_HOST,
                binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
            )
        )
        if (latestFp.buildNumber < MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER) {
            val bumpedAndroid = buildAndroidProfileForFingerprint(
                nativeProfile = nativeProfile,
                appVersion = MaxEndpoints.FALLBACK_LATEST_APP_VERSION,
                buildNumber = MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER
            )
            methods += MaxConnectionMethod(
                id = "auth_tcp_api1_v10_latest",
                transportKind = MaxTransportKind.TCP_BINARY,
                label = "Auth TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${bumpedAndroid.appVersion})",
                profileOverride = bumpedAndroid,
                host = MaxEndpoints.ALT_TCP_HOST,
                binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
            )
            methods += MaxConnectionMethod(
                id = "auth_tcp_api2_v10_latest",
                transportKind = MaxTransportKind.TCP_BINARY,
                label = "Auth TCP v10 ${MaxEndpoints.TCP_HOST} (${bumpedAndroid.appVersion})",
                profileOverride = bumpedAndroid,
                host = MaxEndpoints.TCP_HOST,
                binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
            )
        }
        methods += MaxConnectionMethod(
            id = "auth_tcp_desktop_v10",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "Auth TCP Desktop v10 ($highestVersion)",
            profileOverride = desktopProfile,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        methods += MaxConnectionMethod(
            id = "auth_tcp_desktop_v11",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "Auth TCP Desktop v11 ($highestVersion)",
            profileOverride = desktopProfile,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.PROTOCOL_VERSION
        )
        return methods
    }

    /**
     * Classic 1.1 / 1.2 pure TCP wire protocol: clean simple `SESSION_INIT` & `LOGIN` (no `LOGIN2`,
     * `exp`, or `chatCacheFingerprint`) strictly on TCP v10 (`api.oneme.ru` first, `api2.oneme.ru`
     * fallback), using a current accepted MAX version so the server never rejects it as outdated.
     */
    fun buildLegacyNegotiationMethods(nativeProfile: MaxDeviceProfile): List<MaxConnectionMethod> {
        val latestFp = ApkFingerprintCatalog.latestEntry()
        val legacyAndroid = legacyDeviceProfile(
            nativeProfile = nativeProfile,
            appVersion = latestFp.appVersion,
            buildNumber = latestFp.buildNumber
        )
        val fallbackVersion = if (latestFp.buildNumber >= MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER) {
            latestFp.appVersion
        } else {
            MaxEndpoints.FALLBACK_LATEST_APP_VERSION
        }
        val fallbackBuild = maxOf(latestFp.buildNumber, MaxEndpoints.FALLBACK_LATEST_BUILD_NUMBER)
        val classicAndroid = legacyDeviceProfile(
            nativeProfile = nativeProfile,
            appVersion = fallbackVersion,
            buildNumber = fallbackBuild
        )
        val legacyTcpV10 = MaxConnectionMethod(
            id = "legacy_tcp_api1_v10",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "Legacy TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${legacyAndroid.appVersion})",
            profileOverride = legacyAndroid,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val legacyTcpClassic = MaxConnectionMethod(
            id = "legacy_tcp_api1_classic",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "Legacy TCP v10 ${MaxEndpoints.ALT_TCP_HOST} (${classicAndroid.appVersion})",
            profileOverride = classicAndroid,
            host = MaxEndpoints.ALT_TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        val legacyTcpApi2V10 = MaxConnectionMethod(
            id = "legacy_tcp_api2_v10",
            transportKind = MaxTransportKind.TCP_BINARY,
            label = "Legacy TCP v10 ${MaxEndpoints.TCP_HOST} (${legacyAndroid.appVersion})",
            profileOverride = legacyAndroid,
            host = MaxEndpoints.TCP_HOST,
            binaryProtocolVersion = MaxEndpoints.TCP_PROTOCOL_VERSION
        )
        return listOf(legacyTcpV10, legacyTcpClassic, legacyTcpApi2V10)
    }

    fun encodeFrame(seq: Int, opcode: Int, payload: JsonObject, cmd: Int = MaxCmd.REQUEST): String {
        val frame = MaxFrame(
            ver = MaxEndpoints.PROTOCOL_VERSION,
            cmd = cmd,
            seq = seq,
            opcode = opcode,
            payload = payload
        )
        return json.encodeToString(MaxFrame.serializer(), frame)
    }

    fun decodeFrame(raw: String): MaxFrame? = runCatching {
        json.decodeFromString(MaxFrame.serializer(), raw)
    }.getOrNull()

    fun encodeBinaryFrame(
        seq: Int,
        opcode: Int,
        payload: JsonObject,
        cmd: Int = MaxCmd.REQUEST,
        ver: Int = MaxEndpoints.TCP_PROTOCOL_VERSION
    ): ByteArray = packBinaryHeaderAndBody(
        seq = seq,
        opcode = opcode,
        body = MaxMessagePackCodec.encodeObject(payload),
        cmd = cmd,
        ver = ver
    )

    fun encodeBinaryMapFrame(
        seq: Int,
        opcode: Int,
        payload: Map<String, Any?>,
        cmd: Int = MaxCmd.REQUEST,
        ver: Int = MaxEndpoints.TCP_PROTOCOL_VERSION
    ): ByteArray = packBinaryHeaderAndBody(
        seq = seq,
        opcode = opcode,
        body = MaxMessagePackCodec.encodeMap(payload),
        cmd = cmd,
        ver = ver
    )

    private fun packBinaryHeaderAndBody(
        seq: Int,
        opcode: Int,
        body: ByteArray,
        cmd: Int,
        ver: Int
    ): ByteArray {
        val out = ByteArray(BINARY_HEADER_SIZE + body.size)
        val safeSeq = seq and 0xFFFF
        val packedLen = body.size and 0x00FFFFFF
        out[0] = (ver and 0xFF).toByte()
        out[1] = (cmd and 0xFF).toByte()
        out[2] = ((safeSeq ushr 8) and 0xFF).toByte()
        out[3] = (safeSeq and 0xFF).toByte()
        out[4] = ((opcode ushr 8) and 0xFF).toByte()
        out[5] = (opcode and 0xFF).toByte()
        out[6] = ((packedLen ushr 24) and 0xFF).toByte()
        out[7] = ((packedLen ushr 16) and 0xFF).toByte()
        out[8] = ((packedLen ushr 8) and 0xFF).toByte()
        out[9] = (packedLen and 0xFF).toByte()
        if (body.isNotEmpty()) {
            body.copyInto(out, destinationOffset = BINARY_HEADER_SIZE)
        }
        return out
    }

    fun decodeBinaryHeader(header: ByteArray): MaxBinaryHeader? {
        if (header.size < BINARY_HEADER_SIZE) return null
        val ver = header[0].toInt() and 0xFF
        val cmd = header[1].toInt() and 0xFF
        val seq = ((header[2].toInt() and 0xFF) shl 8) or (header[3].toInt() and 0xFF)
        val opcode = ((header[4].toInt() and 0xFF) shl 8) or (header[5].toInt() and 0xFF)
        val packedLen = ((header[6].toInt() and 0xFF) shl 24) or
            ((header[7].toInt() and 0xFF) shl 16) or
            ((header[8].toInt() and 0xFF) shl 8) or
            (header[9].toInt() and 0xFF)
        val compFlag = (packedLen ushr 24) and 0xFF
        val payloadLength = packedLen and 0x00FFFFFF
        if (payloadLength < 0 || payloadLength > MAX_BINARY_PAYLOAD_BYTES) return null
        return MaxBinaryHeader(
            ver = ver,
            cmd = cmd,
            seq = seq,
            opcode = opcode,
            compFlag = compFlag,
            payloadLength = payloadLength
        )
    }

    fun decodeBinaryPayload(payloadBytes: ByteArray, compFlag: Int): JsonObject? {
        if (payloadBytes.isEmpty()) return JsonObject(emptyMap())
        MaxLz4Decompressor.decompressPayloadToObject(payloadBytes, compFlag)?.let { return it }
        return platformBinaryFallbackDecoder?.invoke(payloadBytes, compFlag)
    }

    fun decodeBinaryFrame(frameBytes: ByteArray): MaxFrame? {
        val hdr = decodeBinaryHeader(frameBytes) ?: return null
        if (frameBytes.size < BINARY_HEADER_SIZE + hdr.payloadLength) return null
        val body = frameBytes.copyOfRange(BINARY_HEADER_SIZE, BINARY_HEADER_SIZE + hdr.payloadLength)
        val payload = decodeBinaryPayload(body, hdr.compFlag) ?: return null
        return MaxFrame(
            ver = hdr.ver,
            cmd = hdr.cmd,
            seq = hdr.seq,
            opcode = hdr.opcode,
            payload = payload
        )
    }

    fun buildMobileUserAgentMap(profile: MaxDeviceProfile): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        map["deviceType"] = profile.deviceType
        map["appVersion"] = profile.appVersion
        map["osVersion"] = profile.osVersion
        map["timezone"] = profile.timezone
        map["screen"] = profile.screen
        if (profile.pushDeviceType.isNotBlank()) {
            map["pushDeviceType"] = profile.pushDeviceType
        }
        if (profile.arch.isNotBlank()) {
            map["arch"] = profile.arch
        }
        map["locale"] = profile.locale
        if (profile.buildNumber > 0) {
            map["buildNumber"] = profile.buildNumber
        }
        map["deviceName"] = profile.deviceName
        map["deviceLocale"] = profile.deviceLocale
        return map
    }

    fun buildMobileHandshakeMap(
        deviceId: String,
        mtInstanceId: String,
        clientSessionId: Long,
        profile: MaxDeviceProfile
    ): Map<String, Any?> = mapOf(
        "mt_instanceid" to mtInstanceId,
        "userAgent" to buildMobileUserAgentMap(profile),
        "clientSessionId" to clientSessionId,
        "deviceId" to deviceId
    )

    fun buildMobileHandshakeMap(
        deviceId: String,
        mtInstanceId: String,
        clientSessionId: Int,
        profile: MaxDeviceProfile
    ): Map<String, Any?> = buildMobileHandshakeMap(
        deviceId = deviceId,
        mtInstanceId = mtInstanceId,
        clientSessionId = clientSessionId.toLong(),
        profile = profile
    )

    fun buildWebHandshakeMap(
        deviceId: String,
        profile: MaxDeviceProfile
    ): Map<String, Any?> = mapOf(
        "userAgent" to mapOf(
            "deviceType" to profile.deviceType,
            "locale" to profile.locale,
            "deviceLocale" to profile.deviceLocale,
            "osVersion" to profile.osVersion,
            "deviceName" to profile.deviceName,
            "headerUserAgent" to profile.headerUserAgent,
            "appVersion" to profile.appVersion,
            "screen" to profile.screen,
            "timezone" to profile.timezone
        ),
        "deviceId" to deviceId
    )

    fun buildClientHelloPayload(deviceId: String, profile: MaxDeviceProfile): JsonObject = buildJsonObject {
        put("userAgent", buildJsonObject {
            put("deviceType", JsonPrimitive(profile.deviceType))
            put("locale", JsonPrimitive(profile.locale))
            put("deviceLocale", JsonPrimitive(profile.deviceLocale))
            put("osVersion", JsonPrimitive(profile.osVersion))
            put("deviceName", JsonPrimitive(profile.deviceName))
            if (profile.deviceType == "WEB" || profile.deviceType == "DESKTOP") {
                put("headerUserAgent", JsonPrimitive(profile.headerUserAgent))
            }
            if (profile.pushDeviceType.isNotBlank()) {
                put("pushDeviceType", JsonPrimitive(profile.pushDeviceType))
            }
            if (profile.arch.isNotBlank()) {
                put("arch", JsonPrimitive(profile.arch))
            }
            put("appVersion", JsonPrimitive(profile.appVersion))
            if (profile.buildNumber > 0) {
                put("buildNumber", JsonPrimitive(profile.buildNumber))
            }
            put("screen", JsonPrimitive(profile.screen))
            put("timezone", JsonPrimitive(profile.timezone))
        })
        put("deviceId", JsonPrimitive(deviceId))
    }

    fun buildRequestCodeMap(
        phone: String,
        type: String = "START_AUTH",
        token: String? = null,
        mode: ByteArray? = null
    ): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        map["phone"] = phone
        map["type"] = type
        if (!token.isNullOrBlank()) {
            map["token"] = token
        }
        if (mode != null && mode.isNotEmpty()) {
            map["mode"] = mode
        }
        return map
    }

    fun buildMobileSyncMap(
        token: String,
        profile: MaxDeviceProfile,
        chatCacheFingerprint: ByteArray?,
        interactive: Boolean = true,
        chatsSync: Long = 0L,
        contactsSync: Long = 0L,
        draftsSync: Long = 0L,
        presenceSync: Long = 0L,
        chatsCount: Int = 40,
        configHash: String? = null
    ): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        map["token"] = token
        if (chatCacheFingerprint != null && chatCacheFingerprint.isNotEmpty()) {
            map["chatCacheFingerprint"] = chatCacheFingerprint
        }
        map["chatsSync"] = chatsSync
        map["contactsSync"] = contactsSync
        map["draftsSync"] = draftsSync
        map["interactive"] = interactive
        map["presenceSync"] = presenceSync
        map["chatsCount"] = chatsCount
        if (!configHash.isNullOrBlank() && configHash != MaxEndpoints.DEFAULT_CONFIG_HASH) {
            map["configHash"] = configHash
        }
        return map
    }

    fun buildWebSyncMap(
        token: String,
        interactive: Boolean = true,
        chatsCount: Int = 40,
        chatsSync: Long = -1L,
        contactsSync: Long = -1L,
        presenceSync: Long = -1L,
        draftsSync: Long = -1L
    ): Map<String, Any?> = mapOf(
        "token" to token,
        "chatsCount" to chatsCount,
        "interactive" to interactive,
        "chatsSync" to chatsSync,
        "contactsSync" to contactsSync,
        "presenceSync" to presenceSync,
        "draftsSync" to draftsSync
    )

    fun buildLoginPayload(token: String, interactive: Boolean = true): JsonObject = buildJsonObject {
        put("interactive", JsonPrimitive(interactive))
        put("token", JsonPrimitive(token))
        put("chatsSync", JsonPrimitive(0))
        put("contactsSync", JsonPrimitive(0))
        put("presenceSync", JsonPrimitive(0))
        put("draftsSync", JsonPrimitive(0))
        put("chatsCount", JsonPrimitive(40))
    }
}

fun JsonObject.str(key: String): String? = runCatching {
    val el = this[key] ?: return null
    el.jsonPrimitive.contentOrNull
}.getOrNull()

fun JsonObject.longOrNull(key: String): Long? = runCatching {
    val el = this[key] ?: return null
    val prim = el.jsonPrimitive
    prim.longOrNull
        ?: prim.contentOrNull?.toLongOrNull()
        ?: prim.contentOrNull?.toULongOrNull()?.toLong()
}.getOrNull()

fun JsonObject.intOrNull(key: String): Int? = runCatching {
    val el = this[key] ?: return null
    el.jsonPrimitive.intOrNull ?: el.jsonPrimitive.contentOrNull?.toIntOrNull()
}.getOrNull()

fun JsonObject.doubleOrNull(key: String): Double? = runCatching {
    val el = this[key] ?: return null
    el.jsonPrimitive.doubleOrNull ?: el.jsonPrimitive.contentOrNull?.toDoubleOrNull()
}.getOrNull()

fun JsonObject.boolOrNull(key: String): Boolean? = runCatching {
    val el = this[key] ?: return null
    el.jsonPrimitive.booleanOrNull
}.getOrNull()

fun JsonObject.obj(key: String): JsonObject? = runCatching {
    this[key] as? JsonObject ?: this[key]?.jsonObject
}.getOrNull()

fun JsonObject.arr(key: String): JsonArray? = runCatching {
    this[key] as? JsonArray ?: this[key]?.jsonArray
}.getOrNull()

fun JsonElement.asObjOrNull(): JsonObject? = this as? JsonObject
