package com.flux.shared

import com.example.localization.AppLanguage
import com.example.localization.stringsFor
import com.flux.shared.max.ApkFingerprintCatalog
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxCmd
import com.flux.shared.max.MaxDeviceProfile
import com.flux.shared.max.MaxEndpoints
import com.flux.shared.max.MaxLz4Decompressor
import com.flux.shared.max.MaxMappers
import com.flux.shared.max.MaxMessagePackCodec
import com.flux.shared.max.MaxOpcode
import com.flux.shared.max.MaxPacketCodec
import com.flux.shared.max.MaxSha256
import com.flux.shared.max.MaxTransportKind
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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MaxProtocolTest {
    @Test
    fun packetCodecRoundTripAndClientHello() {
        val hello = MaxPacketCodec.buildClientHelloPayload("0123456789abcdef", MaxDeviceProfile())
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
                put("buildNumber", JsonPrimitive(6900))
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
        assertEquals(6900, decoded.obj("nested")?.intOrNull("buildNumber"))
        assertEquals(2, (decoded["tags"] as? JsonArray)?.size)
    }

    @Test
    fun sha256VectorsAndApkFingerprintModeEncodingMatchSpec() {
        val emptyHex = MaxSha256.digest(ByteArray(0)).joinToString("") {
            (it.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", emptyHex)

        val abcHex = MaxSha256.digest("abc".encodeToByteArray()).joinToString("") {
            (it.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", abcHex)

        val beBytes = MaxSha256.longToBigEndianBytes(0x0102030405060708L)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), beBytes)

        val fp = ApkFingerprintCatalog.resolve("26.37.1")
        val mode1 = fp.generateModeBytes("0123456789abcdef", 5385877024575153439L, "arm64-v8a")
        val mode2 = fp.generateModeBytes("0123456789abcdef", 5385877024575153439L, "arm64-v8a")
        assertEquals(96, mode1.size)
        assertContentEquals(mode1, mode2)

        val msgPack = MaxMessagePackCodec.encodeMap(
            MaxPacketCodec.buildRequestCodeMap(
                phone = "+79991112233",
                type = "START_AUTH",
                mode = mode1
            )
        )
        var hasBin8Mode = false
        for (i in 0 until msgPack.size - 10) {
            if ((msgPack[i].toInt() and 0xFF) == 0xC4 && (msgPack[i + 1].toInt() and 0xFF) == 0x60) {
                if (msgPack.copyOfRange(i + 2, i + 10).contentEquals(mode1.copyOfRange(0, 8))) {
                    hasBin8Mode = true
                    break
                }
            }
        }
        assertTrue(hasBin8Mode, "Expected MessagePack bin8 (0xC4 0x60) encoding for mode bytes")
    }

    @Test
    fun opcodesAndPayloadsMatchPyMaxSpec() {
        assertEquals(291, MaxOpcode.LOGIN_BY_QR)
        assertEquals(115, MaxOpcode.AUTH_LOGIN_CHECK_PASSWORD)
        assertEquals(115, MaxOpcode.TWO_FA_AUTH)
        assertEquals(23, MaxOpcode.AUTH_CONFIRM)
        assertEquals(60, MaxOpcode.PUBLIC_SEARCH)
        assertEquals(10, MaxEndpoints.TCP_PROTOCOL_VERSION)

        val hsMap = MaxPacketCodec.buildMobileHandshakeMap(
            deviceId = "0123456789abcdef",
            mtInstanceId = "fedcba9876543210",
            clientSessionId = 1_730_000_000_042L,
            profile = MaxDeviceProfile()
        )
        assertEquals("fedcba9876543210", hsMap["mt_instanceid"])
        assertEquals(1_730_000_000_042L, hsMap["clientSessionId"])
        assertEquals("0123456789abcdef", hsMap["deviceId"])

        val webHs = MaxPacketCodec.buildWebHandshakeMap("0123456789abcdef", MaxPacketCodec.webDeviceProfile())
        assertEquals("0123456789abcdef", webHs["deviceId"])

        val webSync = MaxPacketCodec.buildWebSyncMap(token = "tok")
        assertEquals(40, webSync["chatsCount"])
        assertEquals(-1L, webSync["chatsSync"])

        val mobileSync = MaxPacketCodec.buildMobileSyncMap(
            token = "tok",
            profile = MaxDeviceProfile(),
            chatCacheFingerprint = ByteArray(96)
        )
        assertEquals("tok", mobileSync["token"])
        assertEquals(0L, mobileSync["chatsSync"])
        assertEquals(0L, mobileSync["contactsSync"])
        assertEquals(40, mobileSync["chatsCount"])
        assertTrue(!mobileSync.containsKey("userAgent"), "LOGIN payload must not duplicate userAgent from SESSION_INIT")
        assertTrue(!mobileSync.containsKey("exp"), "LOGIN payload must not send synthetic exp blobs")
        assertTrue(!mobileSync.containsKey("configHash"), "LOGIN payload must omit placeholder configHash")
        assertTrue(mobileSync["chatCacheFingerprint"] is ByteArray)

        val mobileSyncWithHash = MaxPacketCodec.buildMobileSyncMap(
            token = "tok",
            profile = MaxDeviceProfile(),
            chatCacheFingerprint = null,
            configHash = "real-server-hash-123"
        )
        assertEquals("real-server-hash-123", mobileSyncWithHash["configHash"])
        assertTrue(!mobileSyncWithHash.containsKey("chatCacheFingerprint"))

        val legacyLogin = MaxPacketCodec.buildLoginPayload(token = "tok")
        assertEquals(0, legacyLogin.intOrNull("chatsSync"))
        assertEquals(0, legacyLogin.intOrNull("contactsSync"))

        val pem = MaxEndpoints.russianTrustedRootCaPem()
        assertTrue(pem.startsWith("-----BEGIN CERTIFICATE-----"))
        assertTrue(pem.endsWith("-----END CERTIFICATE-----"))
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
        assertEquals(MaxEndpoints.TCP_PROTOCOL_VERSION, frameBytes[0].toInt() and 0xFF)
        assertEquals(MaxCmd.REQUEST, frameBytes[1].toInt() and 0xFF)
        assertEquals(0x01, frameBytes[2].toInt() and 0xFF)
        assertEquals(0x05, frameBytes[3].toInt() and 0xFF)
        assertEquals(0x00, frameBytes[4].toInt() and 0xFF)
        assertEquals(MaxOpcode.AUTH_REQUEST, frameBytes[5].toInt() and 0xFF)

        val hdr = MaxPacketCodec.decodeBinaryHeader(frameBytes)
        assertNotNull(hdr)
        assertEquals(MaxEndpoints.TCP_PROTOCOL_VERSION, hdr.ver)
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
        val obj = buildJsonObject {
            put("a", JsonPrimitive("AAAAAAAAAAAAAAAAAAAA"))
        }
        val msgPack = MaxMessagePackCodec.encodeObject(obj)
        assertEquals(24, msgPack.size)

        val objWithTail = buildJsonObject {
            put("a", JsonPrimitive("AAAAAAAAAAAAAAAAAAAB"))
        }
        val targetBytes = MaxMessagePackCodec.encodeObject(objWithTail)
        val rawLz4 = byteArrayOf(
            ((5 shl 4) or 14).toByte(),
            targetBytes[0], targetBytes[1], targetBytes[2], targetBytes[3], targetBytes[4],
            0x01, 0x00,
            (1 shl 4).toByte(),
            'B'.code.toByte()
        )

        val decodedRaw = MaxLz4Decompressor.decompressPayloadToObject(rawLz4, compFlag = 1)
        assertNotNull(decodedRaw)
        assertEquals("AAAAAAAAAAAAAAAAAAAB", decodedRaw.str("a"))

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

    @Test
    fun negotiationMethodsOrderAndFallbackIpsAreConfigured() {
        assertEquals(
            com.flux.shared.max.MaxConnectionProtocolMode.LEGACY_V12,
            com.flux.shared.max.MaxConnectionProtocolMode.fromId(null)
        )
        val androidMethods = MaxPacketCodec.buildNegotiationMethods(MaxDeviceProfile(deviceType = "ANDROID"))
        assertEquals(6, androidMethods.size)
        assertEquals("tcp_api1_v10_primary", androidMethods.first().id)
        assertEquals(MaxEndpoints.ALT_TCP_HOST, androidMethods.first().host)
        assertTrue(androidMethods.all { it.transportKind == MaxTransportKind.TCP_BINARY })
        assertTrue(androidMethods.all { it.binaryProtocolVersion == MaxEndpoints.TCP_PROTOCOL_VERSION })
        assertTrue(androidMethods.any { it.host == MaxEndpoints.TCP_HOST })
        assertTrue(androidMethods.any { it.profileOverride?.appVersion == MaxEndpoints.ALT_MOBILE_APP_VERSION })
        assertTrue(androidMethods.any { it.profileOverride?.appVersion == MaxEndpoints.LTS_MOBILE_APP_VERSION })

        val legacyMethods = MaxPacketCodec.buildLegacyNegotiationMethods(MaxDeviceProfile(deviceType = "ANDROID"))
        assertEquals(3, legacyMethods.size)
        assertEquals("legacy_tcp_api1_v10", legacyMethods.first().id)
        assertEquals(MaxEndpoints.ALT_TCP_HOST, legacyMethods.first().host)
        assertTrue(legacyMethods.all { it.binaryProtocolVersion == MaxEndpoints.TCP_PROTOCOL_VERSION })
        assertTrue((legacyMethods.first().profileOverride?.buildNumber ?: 0) >= MaxEndpoints.MOBILE_BUILD_NUMBER)
        assertEquals("", legacyMethods.first().profileOverride?.pushDeviceType)
        assertEquals("", legacyMethods.first().profileOverride?.arch)
        assertTrue(legacyMethods.all { it.transportKind == MaxTransportKind.TCP_BINARY })

        val authMethods = MaxPacketCodec.buildAuthNegotiationMethods(MaxDeviceProfile(deviceType = "ANDROID"))
        assertTrue(authMethods.size >= 5)
        assertEquals("auth_tcp_api1_v10_signed", authMethods.first().id)
        assertEquals(MaxEndpoints.ALT_TCP_HOST, authMethods.first().host)
        assertTrue(authMethods.all { it.transportKind == MaxTransportKind.TCP_BINARY })
        assertTrue(authMethods.any { it.profileOverride?.deviceType == "DESKTOP" })

        val reqWithoutMode = MaxPacketCodec.buildRequestCodeMap(phone = "+79991112233", mode = null)
        assertTrue(!reqWithoutMode.containsKey("mode"))
        assertEquals(null, ApkFingerprintCatalog.resolveExact("99.99.99"))

        val iosMethods = MaxPacketCodec.buildNegotiationMethods(MaxDeviceProfile(deviceType = "IOS"))
        assertEquals(6, iosMethods.size)
        assertEquals("tcp_api1_v10_primary", iosMethods.first().id)
        assertEquals(MaxEndpoints.ALT_TCP_HOST, iosMethods.first().host)
        assertEquals("ANDROID", iosMethods.first().profileOverride?.deviceType)

        val qrMethods = MaxPacketCodec.buildQrNegotiationMethods(MaxDeviceProfile())
        assertEquals("qr_ws_web_primary", qrMethods.first().id)
        assertEquals(MaxTransportKind.WEBSOCKET_WEB, qrMethods.first().transportKind)
        assertTrue(qrMethods.any { it.id == "qr_tcp_desktop_v11" })

        val uint64SeedObj = buildJsonObject {
            put("callsSeed", JsonPrimitive("18446744073709551615"))
        }
        assertEquals(-1L, uint64SeedObj.longOrNull("callsSeed"))

        val fakeHash = "a".repeat(64)
        val mergedSnake = ApkFingerprintCatalog.mergeFromVersionsJson(
            """
            {
              "latest": "26.42.0",
              "versions": {
                "26.42.0": {
                  "build_number": 6945,
                  "dex_meta_sha256": "$fakeHash",
                  "so_meta_sha256": { "arm64-v8a": "$fakeHash" }
                }
              }
            }
            """.trimIndent()
        )
        assertEquals(1, mergedSnake)
        assertEquals(6945, ApkFingerprintCatalog.resolveExact("26.42.0")?.buildNumber)
        assertEquals(ApkFingerprintCatalog.OFFICIAL_MAX_CERT_SHA256, ApkFingerprintCatalog.resolveExact("26.42.0")?.certMetaSha256)

        val mergedCamel = ApkFingerprintCatalog.mergeFromVersionsJson(
            """
            {
              "versions": {
                "26.99.0": {
                  "buildNumber": 7100,
                  "certMetaSha256": "$fakeHash",
                  "dexMetaSha256": "$fakeHash",
                  "soMetaSha256": { "arm64-v8a": "$fakeHash" }
                }
              }
            }
            """.trimIndent()
        )
        assertEquals(1, mergedCamel)
        assertEquals(7100, ApkFingerprintCatalog.resolve("26.99.0").buildNumber)
        assertTrue(ApkFingerprintCatalog.hasRemoteCatalogLoaded)

        assertTrue(MaxEndpoints.TCP_FALLBACK_IPS.isNotEmpty())
        assertTrue(MaxEndpoints.WS_FALLBACK_IPS.isNotEmpty())
    }

    @Test
    fun verifiedBadgesSessionsAndBotWebAppButtonsParseCorrectly() {
        val verifiedUserJson = buildJsonObject {
            put("id", JsonPrimitive(777L))
            put("names", buildJsonArray {
                add(buildJsonObject { put("firstName", JsonPrimitive("MAX Official")) })
            })
            put("options", buildJsonArray {
                add(JsonPrimitive("OFFICIAL"))
                add(JsonPrimitive("BOT"))
            })
        }
        val parsedUser = MaxMappers.parseUser(verifiedUserJson)
        assertNotNull(parsedUser)
        assertTrue(parsedUser.isVerified)
        assertTrue(parsedUser.isBot)

        val botMsgJson = buildJsonObject {
            put("id", JsonPrimitive(901L))
            put("sender", JsonPrimitive(777L))
            put("time", JsonPrimitive(1_730_000_000_000L))
            put("text", JsonPrimitive("Выберите действие"))
            put("attaches", buildJsonArray {
                add(buildJsonObject {
                    put("_type", JsonPrimitive("INLINE_KEYBOARD"))
                    put("keyboard", buildJsonObject {
                        put("buttons", buildJsonArray {
                            add(buildJsonArray {
                                add(buildJsonObject {
                                    put("text", JsonPrimitive("Открыть Mini App"))
                                    put("type", JsonPrimitive("OPEN_APP"))
                                    put("url", JsonPrimitive("https://miniapp.example.com/start"))
                                })
                            })
                        })
                    })
                })
            })
        }
        val parsedMsg = MaxMappers.parseMessage(botMsgJson, fallbackChatId = 55L, myUserId = 10L, usersById = mapOf(777L to parsedUser))
        assertNotNull(parsedMsg)
        assertEquals(1, parsedMsg.inlineButtons.size)
        assertEquals("WEB_APP", parsedMsg.inlineButtons.first().first().type)
        assertEquals("https://miniapp.example.com/start", parsedMsg.inlineButtons.first().first().url)

        val sessionJson = buildJsonObject {
            put("id", JsonPrimitive(42L))
            put("client", JsonPrimitive("flux Android"))
            put("info", JsonPrimitive("Android 15 · MAX 26.40.0"))
            put("location", JsonPrimitive("Moscow, RU"))
            put("ip", JsonPrimitive("185.12.34.56"))
            put("current", JsonPrimitive(true))
        }
        val parsedSession = MaxMappers.parseSession(sessionJson)
        assertNotNull(parsedSession)
        assertEquals("185.12.34.56", parsedSession.ip)
        assertTrue(parsedSession.isCurrent)
    }

    @Test
    fun appearanceTokensLocalizationAndCallRecordSerializationWork() {
        assertTrue(SharedThemeTokens.presets.size >= 5)
        assertTrue(SharedThemeTokens.presets.any { it.id == "lavender_sky" })
        assertTrue(SharedThemeTokens.presets.any { it.id == "rose_quartz" })
        assertTrue(SharedThemeTokens.presets.any { it.id == "m3_expressive" })
        assertTrue(SharedThemeTokens.wallpapers.size >= 5)

        val ru = stringsFor(AppLanguage.RU)
        val en = stringsFor(AppLanguage.EN)
        assertTrue(ru.callsHistoryTitle.isNotBlank())
        assertTrue(en.callsHistoryTitle.isNotBlank())
        assertTrue(ru.discoveryTitle.isNotBlank())
        assertTrue(en.discoveryTitle.isNotBlank())
        assertTrue(ru.sharedMediaTitle.isNotBlank())
        assertTrue(en.sharedMediaTitle.isNotBlank())
        assertTrue(ru.backgroundSyncLabel.isNotBlank())
        assertTrue(en.backgroundSyncLabel.isNotBlank())

        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val record = com.flux.shared.max.MaxCallRecord(
            id = "call_1",
            peerUserId = 42L,
            peerName = "Анна",
            peerAvatarUrl = null,
            isVideo = true,
            isOutgoing = true,
            isMissed = false,
            durationSec = 95,
            timestampSec = 1730000100L
        )
        val encoded = json.encodeToString(com.flux.shared.max.MaxCallRecord.serializer(), record)
        val decoded = json.decodeFromString(com.flux.shared.max.MaxCallRecord.serializer(), encoded)
        assertEquals(record, decoded)
    }

    @Test
    fun botsStayOfflineAndChannelSubscriptionAndCallbacksParseCorrectly() {
        val botJson = buildJsonObject {
            put("id", JsonPrimitive(888L))
            put("names", buildJsonArray {
                add(buildJsonObject { put("firstName", JsonPrimitive("Tapbox Bot")) })
            })
            put("options", buildJsonArray { add(JsonPrimitive("BOT")) })
            put("online", JsonPrimitive(true))
            put("lastSeen", JsonPrimitive(1_730_000_000_000L))
        }
        val botUser = MaxMappers.parseUser(botJson)
        assertNotNull(botUser)
        assertTrue(botUser.isBot)
        assertEquals(false, botUser.isOnline)
        assertEquals(0L, botUser.lastSeenSeconds)

        val botDialogJson = buildJsonObject {
            put("id", JsonPrimitive(8880L))
            put("type", JsonPrimitive("DIALOG"))
            put("participants", buildJsonObject {
                put("10", JsonPrimitive(0))
                put("888", JsonPrimitive(0))
            })
            put("online", JsonPrimitive(true))
        }
        val botDialog = MaxMappers.parseChat(botDialogJson, myUserId = 10L, usersById = mapOf(888L to botUser))
        assertNotNull(botDialog)
        assertEquals(MaxChatKind.BOT, botDialog.kind)
        assertEquals(false, botDialog.isOnline)

        val leftChannelJson = buildJsonObject {
            put("id", JsonPrimitive(-777L))
            put("type", JsonPrimitive("CHANNEL"))
            put("title", JsonPrimitive("Preview Channel"))
            put("status", JsonPrimitive("LEFT"))
        }
        val leftChannel = MaxMappers.parseChat(leftChannelJson, myUserId = 10L, usersById = emptyMap())
        assertNotNull(leftChannel)
        assertEquals(MaxChatKind.CHANNEL, leftChannel.kind)
        assertEquals(false, leftChannel.isSubscribed)

        val activeChannelJson = buildJsonObject {
            put("id", JsonPrimitive(-778L))
            put("type", JsonPrimitive("CHANNEL"))
            put("title", JsonPrimitive("Subscribed Channel"))
            put("status", JsonPrimitive("ACTIVE"))
        }
        val activeChannel = MaxMappers.parseChat(activeChannelJson, myUserId = 10L, usersById = emptyMap())
        assertNotNull(activeChannel)
        assertEquals(true, activeChannel.isSubscribed)

        val callbackAndForwardJson = buildJsonObject {
            put("id", JsonPrimitive(99001L))
            put("sender", JsonPrimitive(888L))
            put("time", JsonPrimitive(1_730_000_100_000L))
            put("text", JsonPrimitive("Комментарии к посту"))
            put("link", buildJsonObject {
                put("type", JsonPrimitive("FORWARD"))
                put("chatId", JsonPrimitive(-778L))
                put("message", buildJsonObject {
                    put("id", JsonPrimitive(554433L))
                    put("sender", JsonPrimitive(-778L))
                    put("text", JsonPrimitive("Оригинальный пост"))
                })
            })
            put("attaches", buildJsonArray {
                add(buildJsonObject {
                    put("_type", JsonPrimitive("INLINE_KEYBOARD"))
                    put("keyboard", buildJsonObject {
                        put("buttons", buildJsonArray {
                            add(buildJsonArray {
                                add(buildJsonObject {
                                    put("text", JsonPrimitive("Комментарии"))
                                    put("type", JsonPrimitive("CALLBACK"))
                                    put("payload", JsonPrimitive("comments_menu"))
                                    put("intent", JsonPrimitive("POSITIVE"))
                                    put("botId", JsonPrimitive(888L))
                                })
                            })
                        })
                    })
                })
            })
        }
        val parsedMsg = MaxMappers.parseMessage(
            callbackAndForwardJson,
            fallbackChatId = 8880L,
            myUserId = 10L,
            usersById = mapOf(888L to botUser)
        )
        assertNotNull(parsedMsg)
        assertEquals(-778L, parsedMsg.forwardedFromChatId)
        assertEquals(554433L, parsedMsg.forwardedFromMessageId)
        assertEquals(1, parsedMsg.inlineButtons.size)
        val btn = parsedMsg.inlineButtons.first().first()
        assertEquals("CALLBACK", btn.type)
        assertEquals("comments_menu", btn.payload)
        assertEquals("POSITIVE", btn.intent)
    }
}

