package com.flux.shared

import com.example.localization.AppLanguage
import com.example.localization.stringsFor
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxCmd
import com.flux.shared.max.MaxDeviceProfile
import com.flux.shared.max.MaxEndpoints
import com.flux.shared.max.MaxLz4Decompressor
import com.flux.shared.max.MaxMappers
import com.flux.shared.max.MaxMessagePackCodec
import com.flux.shared.max.MaxOpcode
import com.flux.shared.max.MaxPacketCodec
import com.flux.shared.max.intOrNull
import com.flux.shared.max.longOrNull
import com.flux.shared.max.obj
import com.flux.shared.max.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MaxProtocolTest {
    @Test
    fun packetCodecRoundTripAndClientHello() {
        val hello = MaxPacketCodec.buildClientHelloPayload("dev-uuid-123", MaxDeviceProfile())
        val raw = MaxPacketCodec.encodeFrame(seq = 4, opcode = MaxOpcode.SESSION_INIT, payload = hello)
        val decoded = MaxPacketCodec.decodeFrame(raw)
        assertNotNull(decoded)
        assertEquals(MaxEndpoints.PROTOCOL_VERSION, decoded.ver)
        assertEquals(MaxCmd.REQUEST, decoded.cmd)
        assertEquals(4, decoded.seq)
        assertEquals(MaxOpcode.SESSION_INIT, decoded.opcode)
        assertEquals("ANDROID", decoded.payload.obj("userAgent")?.str("deviceType"))
        assertEquals(MaxEndpoints.MOBILE_BUILD_NUMBER, decoded.payload.obj("userAgent")?.intOrNull("buildNumber"))
    }

    @Test
    fun messagePackRoundTripSupportsNestedTypesAndInts() {
        val sample = buildJsonObject {
            put("phone", JsonPrimitive("+79991112233"))
            put("type", JsonPrimitive("START_AUTH"))
            put("negativeSmall", JsonPrimitive(-5))
            put("negativeInt", JsonPrimitive(-40_000))
            put("bigLong", JsonPrimitive(1_730_000_000_123L))
            put("flag", JsonPrimitive(true))
            put("empty", JsonNull)
            put("tags", buildJsonArray {
                add(JsonPrimitive("ru"))
                add(JsonPrimitive(42))
            })
            put("nested", buildJsonObject {
                put("buildNumber", JsonPrimitive(6804))
            })
        }
        val encoded = MaxMessagePackCodec.encodeObject(sample)
        val decoded = MaxMessagePackCodec.decodeObject(encoded)
        assertNotNull(decoded)
        assertEquals("+79991112233", decoded.str("phone"))
        assertEquals("START_AUTH", decoded.str("type"))
        assertEquals(-5, decoded.intOrNull("negativeSmall"))
        assertEquals(-40_000, decoded.intOrNull("negativeInt"))
        assertEquals(1_730_000_000_123L, decoded.longOrNull("bigLong"))
        assertEquals(true, decoded["flag"] == JsonPrimitive(true))
        assertEquals(6804, decoded.obj("nested")?.intOrNull("buildNumber"))
        assertEquals(2, (decoded["tags"] as? JsonArray)?.size)
    }

    @Test
    fun binaryFrameHeaderAndPayloadRoundTrip() {
        val payload = buildJsonObject {
            put("phone", JsonPrimitive("+79391079444"))
            put("type", JsonPrimitive("START_AUTH"))
            put("language", JsonPrimitive("ru"))
        }
        val frameBytes = MaxPacketCodec.encodeBinaryFrame(
            seq = 0x0105,
            opcode = MaxOpcode.AUTH_REQUEST,
            payload = payload,
            cmd = MaxCmd.REQUEST
        )
        assertEquals(11, frameBytes[0].toInt() and 0xFF)
        assertEquals(MaxCmd.REQUEST, frameBytes[1].toInt() and 0xFF)
        assertEquals(0x01, frameBytes[2].toInt() and 0xFF)
        assertEquals(0x05, frameBytes[3].toInt() and 0xFF)
        assertEquals(0x00, frameBytes[4].toInt() and 0xFF)
        assertEquals(MaxOpcode.AUTH_REQUEST, frameBytes[5].toInt() and 0xFF)

        val hdr = MaxPacketCodec.decodeBinaryHeader(frameBytes)
        assertNotNull(hdr)
        assertEquals(11, hdr.ver)
        assertEquals(MaxCmd.REQUEST, hdr.cmd)
        assertEquals(0x0105, hdr.seq)
        assertEquals(MaxOpcode.AUTH_REQUEST, hdr.opcode)
        assertEquals(0, hdr.compFlag)
        assertEquals(frameBytes.size - 10, hdr.payloadLength)

        val decoded = MaxPacketCodec.decodeBinaryFrame(frameBytes)
        assertNotNull(decoded)
        assertEquals(MaxOpcode.AUTH_REQUEST, decoded.opcode)
        assertEquals("+79391079444", decoded.payload.str("phone"))
        assertEquals("START_AUTH", decoded.payload.str("type"))
    }

    @Test
    fun lz4DecompressorDecodesRawAndSizePrefixedMsgPackPayloads() {
        // MessagePack map: {"a": "AAAAAAAAAAAAAAAAAAAA"} (3 + 1 + 1 + 1 + 20 = 26 bytes)
        val obj = buildJsonObject {
            put("a", JsonPrimitive("AAAAAAAAAAAAAAAAAAAA"))
        }
        val msgPack = MaxMessagePackCodec.encodeObject(obj)
        assertEquals(24, msgPack.size)

        // Craft valid LZ4 raw block:
        // Header literals = msgPack[0..4] (0x81, 0xA1, 'a', 0xB4, 'A') = 5 literals
        // Match offset = 1 (repeat 'A'), match length = 19 -> token low nibble = 19 - 4 = 15 + 0x00 ext
        // Wait: to end cleanly after match, we usually leave final literals (at least 1 literal or end of block after match).
        // Let's make last literal 'B': {"a": "AAAAAAAAAAAAAAAAAAAB"} (size = 25)
        val objWithTail = buildJsonObject {
            put("a", JsonPrimitive("AAAAAAAAAAAAAAAAAAAB"))
        }
        val targetBytes = MaxMessagePackCodec.encodeObject(objWithTail)
        val rawLz4 = byteArrayOf(
            ((5 shl 4) or 14).toByte(), // 5 literals, matchLen = 14 + 4 = 18
            targetBytes[0], targetBytes[1], targetBytes[2], targetBytes[3], targetBytes[4],
            0x01, 0x00, // offset = 1 LE -> copies 18 'A's (total 19 'A's)
            (1 shl 4).toByte(), // 1 final literal
            'B'.code.toByte()
        )

        val decodedRaw = MaxLz4Decompressor.decompressPayloadToObject(rawLz4, compFlag = 1)
        assertNotNull(decodedRaw)
        assertEquals("AAAAAAAAAAAAAAAAAAAB", decodedRaw.str("a"))

        // 4-byte LE uncompressed size prefix + rawLz4
        val len = targetBytes.size
        val prefixed = byteArrayOf(
            (len and 0xFF).toByte(),
            ((len ushr 8) and 0xFF).toByte(),
            ((len ushr 16) and 0xFF).toByte(),
            ((len ushr 24) and 0xFF).toByte()
        ) + rawLz4

        val decodedPrefixed = MaxLz4Decompressor.decompressPayloadToObject(prefixed, compFlag = 1)
        assertNotNull(decodedPrefixed)
        assertEquals("AAAAAAAAAAAAAAAAAAAB", decodedPrefixed.str("a"))
    }

    @Test
    fun parseUserAndChatAndMessage() {
        val userJson = buildJsonObject {
            put("id", JsonPrimitive(101L))
            put("names", buildJsonArray {
                add(buildJsonObject {
                    put("firstName", JsonPrimitive("Алексей"))
                    put("lastName", JsonPrimitive("Смирнов"))
                })
            })
            put("phone", JsonPrimitive("79991112233"))
        }
        val user = MaxMappers.parseUser(userJson)
        assertNotNull(user)
        assertEquals("Алексей Смирнов", user.fullName)
        assertEquals("+79991112233", user.phone)

        val chatJson = buildJsonObject {
            put("id", JsonPrimitive(5001L))
            put("type", JsonPrimitive("DIALOG"))
            put("participants", buildJsonObject {
                put("10", JsonPrimitive(0))
                put("101", JsonPrimitive(0))
            })
            put("newMessages", JsonPrimitive(3))
            put("lastMessage", buildJsonObject {
                put("id", JsonPrimitive(9001L))
                put("sender", JsonPrimitive(101L))
                put("time", JsonPrimitive(1_730_000_000_000L))
                put("text", JsonPrimitive("Привет в MAX!"))
            })
        }
        val chat = MaxMappers.parseChat(chatJson, myUserId = 10L, usersById = mapOf(101L to user))
        assertNotNull(chat)
        assertEquals(MaxChatKind.DIALOG, chat.kind)
        assertEquals("Алексей Смирнов", chat.title)
        assertEquals(3, chat.unreadCount)
        assertEquals("Привет в MAX!", chat.lastMessagePreview)
        assertEquals(1_730_000_000L, chat.lastMessageTimestampSec)
    }

    @Test
    fun formattingAndLocalizationWorkForMax() {
        assertEquals("+79990001122", SharedFormatting.sanitizePhoneDigits("8 (999) 000-11-22"))
        assertEquals("02:05", SharedFormatting.formatDuration(125))
        val ru = stringsFor(AppLanguage.RU)
        assertEquals("flux", ru.appName)
        assertTrue(ru.qrLoginTitle.contains("QR"))
    }
}
