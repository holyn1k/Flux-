package com.flux.shared.max

import kotlinx.serialization.json.JsonObject

/**
 * Pure Kotlin Multiplatform LZ4 block decompressor for MAX TCP compressed payloads.
 * Supports both raw LZ4 block and 4-byte LE uncompressed-size prefixed LZ4 block.
 */
object MaxLz4Decompressor {
    private const val MAX_DECOMPRESSED_BYTES = 16 * 1024 * 1024

    fun decompressPayloadToObject(payloadBytes: ByteArray, compFlag: Int): JsonObject? {
        if (payloadBytes.isEmpty()) return null
        if (compFlag == 0) {
            return MaxMessagePackCodec.decodeObject(payloadBytes)
        }

        // Strategy 1: raw LZ4 block starting at byte 0 (native MAX TCP binary format)
        val outRaw = decompressRawBlock(
            src = payloadBytes,
            startOffset = 0,
            initialCapacity = (payloadBytes.size * 4).coerceIn(64, MAX_DECOMPRESSED_BYTES)
        )
        if (outRaw != null) {
            MaxMessagePackCodec.decodeObject(outRaw)?.let { return it }
        }

        // Strategy 2: 4-byte little-endian uncompressed size prefix (python lz4.block store_size=True)
        if (payloadBytes.size > 4) {
            val leSize = (payloadBytes[0].toInt() and 0xFF) or
                ((payloadBytes[1].toInt() and 0xFF) shl 8) or
                ((payloadBytes[2].toInt() and 0xFF) shl 16) or
                ((payloadBytes[3].toInt() and 0xFF) shl 24)
            if (leSize in 1..MAX_DECOMPRESSED_BYTES) {
                val outPrefixed = decompressRawBlock(payloadBytes, startOffset = 4, initialCapacity = leSize)
                if (outPrefixed != null) {
                    MaxMessagePackCodec.decodeObject(outPrefixed)?.let { return it }
                }
            }
        }

        return null
    }

    fun decompressRawBlock(
        src: ByteArray,
        startOffset: Int = 0,
        initialCapacity: Int = (src.size * 4).coerceAtLeast(64)
    ): ByteArray? {
        if (startOffset < 0 || startOffset >= src.size) return null
        var srcPos = startOffset
        var dst = ByteArray(initialCapacity.coerceIn(64, MAX_DECOMPRESSED_BYTES))
        var dstPos = 0

        fun ensureDst(extra: Int): Boolean {
            val needed = dstPos + extra
            if (needed > MAX_DECOMPRESSED_BYTES) return false
            if (needed <= dst.size) return true
            var cap = dst.size * 2
            while (cap < needed) cap *= 2
            dst = dst.copyOf(cap.coerceAtMost(MAX_DECOMPRESSED_BYTES))
            return true
        }

        while (srcPos < src.size) {
            val token = src[srcPos++].toInt() and 0xFF

            // Literals
            var literalLen = (token ushr 4) and 0x0F
            if (literalLen == 15) {
                while (srcPos < src.size) {
                    val b = src[srcPos++].toInt() and 0xFF
                    literalLen += b
                    if (b != 255) break
                }
            }
            if (literalLen < 0 || srcPos + literalLen > src.size) return null
            if (!ensureDst(literalLen)) return null
            if (literalLen > 0) {
                src.copyInto(dst, destinationOffset = dstPos, startIndex = srcPos, endIndex = srcPos + literalLen)
                srcPos += literalLen
                dstPos += literalLen
            }

            if (srcPos >= src.size) break

            // Match offset (2 bytes little-endian)
            if (srcPos + 2 > src.size) return null
            val matchOffset = (src[srcPos].toInt() and 0xFF) or ((src[srcPos + 1].toInt() and 0xFF) shl 8)
            srcPos += 2
            if (matchOffset <= 0 || matchOffset > dstPos) return null

            // Match length
            var matchLen = (token and 0x0F) + 4
            if ((token and 0x0F) == 15) {
                while (srcPos < src.size) {
                    val b = src[srcPos++].toInt() and 0xFF
                    matchLen += b
                    if (b != 255) break
                }
            }
            if (!ensureDst(matchLen)) return null

            var ref = dstPos - matchOffset
            repeat(matchLen) {
                dst[dstPos++] = dst[ref++]
            }
        }

        return dst.copyOf(dstPos)
    }
}
