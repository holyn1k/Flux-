package com.flux.shared.max

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Pure Kotlin Multiplatform MessagePack codec (RFC / msgpack spec) for MAX TCP binary frames.
 */
object MaxMessagePackCodec {

    fun encodeObject(obj: JsonObject): ByteArray {
        val out = ByteBufferWriter()
        writeElement(out, obj)
        return out.toByteArray()
    }

    fun encodeMap(map: Map<String, Any?>): ByteArray {
        val out = ByteBufferWriter()
        writeDynamicMap(out, map)
        return out.toByteArray()
    }

    fun decodeObject(bytes: ByteArray): JsonObject? {
        if (bytes.isEmpty()) return JsonObject(emptyMap())
        return runCatching {
            val reader = ByteBufferReader(bytes)
            val el = readElement(reader)
            when (el) {
                is JsonObject -> el
                is JsonNull -> JsonObject(emptyMap())
                else -> null
            }
        }.getOrNull()
    }

    private fun writeDynamicMap(out: ByteBufferWriter, map: Map<*, *>) {
        val len = map.size
        when {
            len <= 15 -> out.writeByte(0x80 or len)
            len <= 0xFFFF -> {
                out.writeByte(0xDE)
                out.writeShortBE(len)
            }
            else -> {
                out.writeByte(0xDF)
                out.writeIntBE(len)
            }
        }
        for ((k, v) in map) {
            writeString(out, k?.toString().orEmpty())
            writeDynamicValue(out, v)
        }
    }

    private fun writeDynamicValue(out: ByteBufferWriter, value: Any?) {
        when (value) {
            null -> out.writeByte(0xC0)
            is JsonElement -> writeElement(out, value)
            is ByteArray -> writeBinary(out, value)
            is Boolean -> out.writeByte(if (value) 0xC3 else 0xC2)
            is Byte -> writeLong(out, value.toLong())
            is Short -> writeLong(out, value.toLong())
            is Int -> writeLong(out, value.toLong())
            is Long -> writeLong(out, value)
            is Float -> {
                out.writeByte(0xCB)
                out.writeLongBE(value.toDouble().toRawBits())
            }
            is Double -> {
                out.writeByte(0xCB)
                out.writeLongBE(value.toRawBits())
            }
            is String -> writeString(out, value)
            is Map<*, *> -> writeDynamicMap(out, value)
            is Iterable<*> -> {
                val list = value.toList()
                val len = list.size
                when {
                    len <= 15 -> out.writeByte(0x90 or len)
                    len <= 0xFFFF -> {
                        out.writeByte(0xDC)
                        out.writeShortBE(len)
                    }
                    else -> {
                        out.writeByte(0xDD)
                        out.writeIntBE(len)
                    }
                }
                for (item in list) {
                    writeDynamicValue(out, item)
                }
            }
            else -> writeString(out, value.toString())
        }
    }

    private fun writeBinary(out: ByteBufferWriter, bytes: ByteArray) {
        val len = bytes.size
        when {
            len <= 0xFF -> {
                out.writeByte(0xC4)
                out.writeByte(len)
            }
            len <= 0xFFFF -> {
                out.writeByte(0xC5)
                out.writeShortBE(len)
            }
            else -> {
                out.writeByte(0xC6)
                out.writeIntBE(len)
            }
        }
        out.writeBytes(bytes)
    }

    private fun writeElement(out: ByteBufferWriter, element: JsonElement) {
        when (element) {
            is JsonNull -> out.writeByte(0xC0)
            is JsonPrimitive -> writePrimitive(out, element)
            is JsonArray -> writeArray(out, element)
            is JsonObject -> {
                val binB64 = if (element.size == 1) {
                    (element["\$bin"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                } else null
                if (binB64 != null) {
                    writeBinary(out, decodeBase64(binB64))
                } else {
                    writeMap(out, element)
                }
            }
        }
    }

    private fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val table = IntArray(128) { -1 }
        for (i in 0 until 26) table['A'.code + i] = i
        for (i in 0 until 26) table['a'.code + i] = 26 + i
        for (i in 0 until 10) table['0'.code + i] = 52 + i
        table['+'.code] = 62
        table['/'.code] = 63
        table['-'.code] = 62
        table['_'.code] = 63
        val out = ByteArray((clean.length * 3) / 4 + 3)
        var outPos = 0
        var buf = 0
        var bits = 0
        for (ch in clean) {
            if (ch == '=') break
            val code = ch.code
            val v = if (code in 0..127) table[code] else -1
            if (v < 0) continue
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outPos++] = ((buf shr bits) and 0xFF).toByte()
            }
        }
        return out.copyOf(outPos)
    }

    private fun writePrimitive(out: ByteBufferWriter, prim: JsonPrimitive) {
        if (prim.isString) {
            writeString(out, prim.content)
            return
        }
        val b = prim.booleanOrNull
        if (b != null) {
            out.writeByte(if (b) 0xC3 else 0xC2)
            return
        }
        val l = prim.longOrNull
        if (l != null) {
            writeLong(out, l)
            return
        }
        val d = prim.doubleOrNull
        if (d != null) {
            out.writeByte(0xCB)
            out.writeLongBE(d.toRawBits())
            return
        }
        if (prim.content == "null") {
            out.writeByte(0xC0)
        } else {
            writeString(out, prim.content)
        }
    }

    private fun writeLong(out: ByteBufferWriter, v: Long) {
        when {
            v in 0L..127L -> out.writeByte(v.toInt())
            v in -32L..-1L -> out.writeByte(v.toInt() and 0xFF)
            v in 128L..0xFFL -> {
                out.writeByte(0xCC)
                out.writeByte(v.toInt())
            }
            v in 0x100L..0xFFFFL -> {
                out.writeByte(0xCD)
                out.writeShortBE(v.toInt())
            }
            v in 0x10000L..0xFFFFFFFFL -> {
                out.writeByte(0xCE)
                out.writeIntBE(v.toInt())
            }
            v in -128L..-33L -> {
                out.writeByte(0xD0)
                out.writeByte(v.toInt() and 0xFF)
            }
            v in -32768L..-129L -> {
                out.writeByte(0xD1)
                out.writeShortBE(v.toInt())
            }
            v in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() -> {
                out.writeByte(0xD2)
                out.writeIntBE(v.toInt())
            }
            else -> {
                out.writeByte(0xD3)
                out.writeLongBE(v)
            }
        }
    }

    private fun writeString(out: ByteBufferWriter, s: String) {
        val utf8 = s.encodeToByteArray()
        val len = utf8.size
        when {
            len <= 31 -> out.writeByte(0xA0 or len)
            len <= 0xFF -> {
                out.writeByte(0xD9)
                out.writeByte(len)
            }
            len <= 0xFFFF -> {
                out.writeByte(0xDA)
                out.writeShortBE(len)
            }
            else -> {
                out.writeByte(0xDB)
                out.writeIntBE(len)
            }
        }
        out.writeBytes(utf8)
    }

    private fun writeArray(out: ByteBufferWriter, arr: JsonArray) {
        val len = arr.size
        when {
            len <= 15 -> out.writeByte(0x90 or len)
            len <= 0xFFFF -> {
                out.writeByte(0xDC)
                out.writeShortBE(len)
            }
            else -> {
                out.writeByte(0xDD)
                out.writeIntBE(len)
            }
        }
        for (item in arr) {
            writeElement(out, item)
        }
    }

    private fun writeMap(out: ByteBufferWriter, obj: JsonObject) {
        val len = obj.size
        when {
            len <= 15 -> out.writeByte(0x80 or len)
            len <= 0xFFFF -> {
                out.writeByte(0xDE)
                out.writeShortBE(len)
            }
            else -> {
                out.writeByte(0xDF)
                out.writeIntBE(len)
            }
        }
        for ((k, v) in obj) {
            writeString(out, k)
            writeElement(out, v)
        }
    }

    private fun readElement(reader: ByteBufferReader): JsonElement {
        val tag = reader.readUByte()
        return when {
            tag <= 0x7F -> JsonPrimitive(tag)
            tag in 0x80..0x8F -> readMapEntries(reader, tag and 0x0F)
            tag in 0x90..0x9F -> readArrayItems(reader, tag and 0x0F)
            tag in 0xA0..0xBF -> JsonPrimitive(reader.readUtf8(tag and 0x1F))
            tag == 0xC0 -> JsonNull
            tag == 0xC2 -> JsonPrimitive(false)
            tag == 0xC3 -> JsonPrimitive(true)
            tag == 0xC4 -> {
                val len = reader.readUByte()
                JsonPrimitive(reader.readBytesAsHexOrUtf8(len))
            }
            tag == 0xC5 -> {
                val len = reader.readUShortBE()
                JsonPrimitive(reader.readBytesAsHexOrUtf8(len))
            }
            tag == 0xC6 -> {
                val len = reader.readUIntBE().toInt()
                JsonPrimitive(reader.readBytesAsHexOrUtf8(len))
            }
            tag == 0xC7 -> {
                val len = reader.readUByte()
                reader.skip(1 + len)
                JsonNull
            }
            tag == 0xC8 -> {
                val len = reader.readUShortBE()
                reader.skip(1 + len)
                JsonNull
            }
            tag == 0xC9 -> {
                val len = reader.readUIntBE().toInt()
                reader.skip(1 + len)
                JsonNull
            }
            tag == 0xCA -> {
                val bits = reader.readIntBE()
                JsonPrimitive(Float.fromBits(bits).toDouble())
            }
            tag == 0xCB -> {
                val bits = reader.readLongBE()
                JsonPrimitive(Double.fromBits(bits))
            }
            tag == 0xCC -> JsonPrimitive(reader.readUByte())
            tag == 0xCD -> JsonPrimitive(reader.readUShortBE())
            tag == 0xCE -> JsonPrimitive(reader.readUIntBE())
            tag == 0xCF -> {
                val v = reader.readLongBE()
                if (v >= 0L) JsonPrimitive(v) else JsonPrimitive(v.toULong().toString())
            }
            tag == 0xD0 -> JsonPrimitive(reader.readByte().toInt())
            tag == 0xD1 -> JsonPrimitive(reader.readShortBE().toInt())
            tag == 0xD2 -> JsonPrimitive(reader.readIntBE())
            tag == 0xD3 -> JsonPrimitive(reader.readLongBE())
            tag == 0xD4 -> {
                reader.skip(2)
                JsonNull
            }
            tag == 0xD5 -> {
                reader.skip(3)
                JsonNull
            }
            tag == 0xD6 -> {
                reader.skip(5)
                JsonNull
            }
            tag == 0xD7 -> {
                reader.skip(9)
                JsonNull
            }
            tag == 0xD8 -> {
                reader.skip(17)
                JsonNull
            }
            tag == 0xD9 -> JsonPrimitive(reader.readUtf8(reader.readUByte()))
            tag == 0xDA -> JsonPrimitive(reader.readUtf8(reader.readUShortBE()))
            tag == 0xDB -> JsonPrimitive(reader.readUtf8(reader.readUIntBE().toInt()))
            tag == 0xDC -> readArrayItems(reader, reader.readUShortBE())
            tag == 0xDD -> readArrayItems(reader, reader.readUIntBE().toInt())
            tag == 0xDE -> readMapEntries(reader, reader.readUShortBE())
            tag == 0xDF -> readMapEntries(reader, reader.readUIntBE().toInt())
            tag >= 0xE0 -> JsonPrimitive(tag - 256)
            else -> error("Unsupported MessagePack tag: 0x${tag.toString(16)}")
        }
    }

    private fun readArrayItems(reader: ByteBufferReader, count: Int): JsonArray {
        require(count in 0..2_000_000) { "Invalid array length: $count" }
        val list = ArrayList<JsonElement>(count.coerceAtMost(256))
        repeat(count) {
            list.add(readElement(reader))
        }
        return JsonArray(list)
    }

    private fun readMapEntries(reader: ByteBufferReader, count: Int): JsonObject {
        require(count in 0..2_000_000) { "Invalid map length: $count" }
        val map = LinkedHashMap<String, JsonElement>(count.coerceAtMost(256))
        repeat(count) {
            val rawKey = readElement(reader)
            val keyStr = when (rawKey) {
                is JsonPrimitive -> rawKey.content
                else -> rawKey.toString()
            }
            val value = readElement(reader)
            map[keyStr] = value
        }
        return JsonObject(map)
    }
}

private class ByteBufferWriter(initialCapacity: Int = 256) {
    private var buf = ByteArray(initialCapacity)
    private var size = 0

    private fun ensure(extra: Int) {
        val needed = size + extra
        if (needed <= buf.size) return
        var newCap = buf.size * 2
        while (newCap < needed) newCap *= 2
        buf = buf.copyOf(newCap)
    }

    fun writeByte(v: Int) {
        ensure(1)
        buf[size++] = v.toByte()
    }

    fun writeShortBE(v: Int) {
        ensure(2)
        buf[size++] = ((v ushr 8) and 0xFF).toByte()
        buf[size++] = (v and 0xFF).toByte()
    }

    fun writeIntBE(v: Int) {
        ensure(4)
        buf[size++] = ((v ushr 24) and 0xFF).toByte()
        buf[size++] = ((v ushr 16) and 0xFF).toByte()
        buf[size++] = ((v ushr 8) and 0xFF).toByte()
        buf[size++] = (v and 0xFF).toByte()
    }

    fun writeLongBE(v: Long) {
        ensure(8)
        for (shift in 56 downTo 0 step 8) {
            buf[size++] = ((v ushr shift) and 0xFFL).toByte()
        }
    }

    fun writeBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        ensure(bytes.size)
        bytes.copyInto(buf, destinationOffset = size)
        size += bytes.size
    }

    fun toByteArray(): ByteArray = buf.copyOf(size)
}

private class ByteBufferReader(private val data: ByteArray) {
    private var pos = 0

    fun remaining(): Int = data.size - pos

    fun readByte(): Byte {
        require(pos < data.size) { "Unexpected EOF" }
        return data[pos++]
    }

    fun readUByte(): Int = readByte().toInt() and 0xFF

    fun readShortBE(): Short {
        val hi = readUByte()
        val lo = readUByte()
        return ((hi shl 8) or lo).toShort()
    }

    fun readUShortBE(): Int = readShortBE().toInt() and 0xFFFF

    fun readIntBE(): Int {
        val b0 = readUByte()
        val b1 = readUByte()
        val b2 = readUByte()
        val b3 = readUByte()
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    fun readUIntBE(): Long = readIntBE().toLong() and 0xFFFFFFFFL

    fun readLongBE(): Long {
        var res = 0L
        repeat(8) {
            res = (res shl 8) or readUByte().toLong()
        }
        return res
    }

    fun readUtf8(length: Int): String {
        require(length >= 0 && pos + length <= data.size) { "Invalid UTF-8 length: $length" }
        val s = data.decodeToString(startIndex = pos, endIndex = pos + length)
        pos += length
        return s
    }

    fun readBytesAsHexOrUtf8(length: Int): String {
        require(length >= 0 && pos + length <= data.size) { "Invalid bin length: $length" }
        val slice = data.copyOfRange(pos, pos + length)
        pos += length
        return slice.joinToString("") { b ->
            val v = b.toInt() and 0xFF
            v.toString(16).padStart(2, '0')
        }
    }

    fun skip(length: Int) {
        require(length >= 0 && pos + length <= data.size) { "Invalid skip length: $length" }
        pos += length
    }
}
