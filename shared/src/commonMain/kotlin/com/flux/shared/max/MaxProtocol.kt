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
    const val TCP_HOST = "api.oneme.ru"
    const val TCP_PORT = 443
    const val WS_URL = "wss://ws-api.oneme.ru/websocket"
    const val ORIGIN = "https://web.max.ru"
    const val PROTOCOL_VERSION = 11
    const val MOBILE_APP_VERSION = "26.28.0"
    const val MOBILE_BUILD_NUMBER = 6804
    const val WEB_APP_VERSION = "25.11.2"
    const val DEFAULT_MOBILE_USER_AGENT =
        "OKMessages/26.28.0 (Android 15; Pixel 8; ru)"
    const val DEFAULT_WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    const val DEFAULT_USER_AGENT = DEFAULT_MOBILE_USER_AGENT
}

/**
 * MAX (OneMe) protocol opcodes mapped from PyMax & OneMe ver=11 spec.
 */
object MaxOpcode {
    const val PING = 1
    const val DEBUG = 2
    const val RECONNECT = 3
    const val LOG = 5
    const val SESSION_INIT = 6

    const val PROFILE_UPDATE = 16
    const val AUTH_REQUEST = 17
    const val AUTH = 18
    const val LOGIN = 19
    const val LOGOUT = 20
    const val SYNC = 21
    const val CONFIG = 22
    const val AUTH_CONFIRM_TRACK = 23

    const val GET_CONTACTS = 32
    const val CONTACT_INFO = 33
    const val CONTACT_UPDATE = 34
    const val CONTACT_REMOVE = 35
    const val CONTACTS_PRESENCE = 36
    const val CONTACT_BLOCK = 37
    const val CONTACT_UNBLOCK = 38
    const val PUBLIC_SEARCH = 46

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
    const val CHAT_CREATE = 63

    const val MSG_SEND = 64
    const val MSG_TYPING = 65
    const val MSG_DELETE = 66
    const val MSG_EDIT = 67
    const val MSG_SEARCH = 73
    const val CHAT_PIN = 75

    const val PHOTO_UPLOAD = 80
    const val VIDEO_UPLOAD = 81
    const val AUDIO_UPLOAD = 82
    const val VIDEO_PLAY_URL = 83
    const val FILE_UPLOAD = 87
    const val FILE_DOWNLOAD_URL = 88

    const val SESSIONS_INFO = 96
    const val SESSION_CLOSE = 97

    // Real-time server push opcodes
    const val NOTIF_MESSAGE = 128
    const val NOTIF_MARK = 129
    const val NOTIF_TYPING = 130
    const val NOTIF_PRESENCE = 132
    const val NOTIF_CHAT = 135
    const val NOTIF_CALL = 137
    const val NOTIF_MSG_DELETE = 142
    const val NOTIF_REACTION = 156
    const val NOTIF_STORY = 157

    // VoIP / WebRTC call signaling tokens
    const val CALL_TOKEN = 158
    const val CALL_START = 159
    const val CALL_ANSWER = 160
    const val CALL_HANGUP = 161

    // Reactions & Bot inline callbacks
    const val MSG_REACTION_SET = 178
    const val MSG_REACTION_REMOVE = 179
    const val MSG_REACTIONS_GET = 180
    const val BOT_CALLBACK = 181

    // Stories
    const val STORIES_FEED = 201
    const val STORY_POST = 202
    const val STORY_VIEW = 203

    // Chat folders
    const val FOLDERS_GET = 272
    const val FOLDER_UPDATE = 274
    const val FOLDER_DELETE = 276

    // QR Web Auth & 2FA / Registration
    const val QR_AUTH_REQUEST = 288
    const val QR_AUTH_POLL = 289
    const val TWO_FA_AUTH = 290
    const val REGISTER_AUTH = 291
}

object MaxCmd {
    const val REQUEST = 0
    const val RESPONSE = 1
    const val ERROR = 3
}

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
    val deviceName: String = "Pixel 8",
    val headerUserAgent: String = MaxEndpoints.DEFAULT_MOBILE_USER_AGENT,
    val appVersion: String = MaxEndpoints.MOBILE_APP_VERSION,
    val buildNumber: Int = MaxEndpoints.MOBILE_BUILD_NUMBER,
    val screen: String = "xxhdpi 440dpi 1080x2400",
    val timezone: String = "Europe/Moscow"
)

object MaxPacketCodec {
    const val BINARY_HEADER_SIZE = 10
    const val MAX_BINARY_PAYLOAD_BYTES = 8 * 1024 * 1024

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun webDeviceProfile(locale: String = "ru", timezone: String = "Europe/Moscow"): MaxDeviceProfile =
        MaxDeviceProfile(
            deviceType = "WEB",
            locale = locale,
            deviceLocale = locale,
            osVersion = "Linux",
            deviceName = "Chrome",
            headerUserAgent = MaxEndpoints.DEFAULT_WEB_USER_AGENT,
            appVersion = MaxEndpoints.WEB_APP_VERSION,
            buildNumber = 0,
            screen = "1080x2400 2.0x",
            timezone = timezone
        )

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
        ver: Int = MaxEndpoints.PROTOCOL_VERSION
    ): ByteArray {
        val body = MaxMessagePackCodec.encodeObject(payload)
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
        return MaxLz4Decompressor.decompressPayloadToObject(payloadBytes, compFlag)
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

    fun buildClientHelloPayload(deviceId: String, profile: MaxDeviceProfile): JsonObject = buildJsonObject {
        put("userAgent", buildJsonObject {
            put("deviceType", JsonPrimitive(profile.deviceType))
            put("locale", JsonPrimitive(profile.locale))
            put("deviceLocale", JsonPrimitive(profile.deviceLocale))
            put("osVersion", JsonPrimitive(profile.osVersion))
            put("deviceName", JsonPrimitive(profile.deviceName))
            put("headerUserAgent", JsonPrimitive(profile.headerUserAgent))
            put("appVersion", JsonPrimitive(profile.appVersion))
            if (profile.buildNumber > 0) {
                put("buildNumber", JsonPrimitive(profile.buildNumber))
            }
            put("screen", JsonPrimitive(profile.screen))
            put("timezone", JsonPrimitive(profile.timezone))
        })
        put("deviceId", JsonPrimitive(deviceId))
    }

    fun buildLoginPayload(token: String, interactive: Boolean = true): JsonObject = buildJsonObject {
        put("interactive", JsonPrimitive(interactive))
        put("token", JsonPrimitive(token))
        put("chatsSync", JsonPrimitive(0))
        put("contactsSync", JsonPrimitive(0))
        put("presenceSync", JsonPrimitive(0))
        put("draftsSync", JsonPrimitive(0))
        put("chatsCount", JsonPrimitive(60))
    }
}

fun JsonObject.str(key: String): String? = runCatching {
    val el = this[key] ?: return null
    el.jsonPrimitive.contentOrNull
}.getOrNull()

fun JsonObject.longOrNull(key: String): Long? = runCatching {
    val el = this[key] ?: return null
    el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull()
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
