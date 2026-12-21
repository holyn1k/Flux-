package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code generator (Byte mode, Error Correction Level M, Versions 1..8)
 * with zero external library dependencies. Produces real, camera-scannable QR matrices for URLs,
 * usernames, invite links, and phone handles up to 152 UTF-8 bytes.
 */
object FluxQrEncoder {
    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1DataCw: Int,
        val g2Blocks: Int,
        val g2DataCw: Int,
        val alignments: IntArray
    )

    // ISO/IEC 18004 Error Correction Level M tables (Versions 1..8)
    private val specs = arrayOf(
        VersionSpec(1, 21, 16, 10, 1, 16, 0, 0, intArrayOf()),
        VersionSpec(2, 25, 28, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 29, 44, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 33, 64, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 37, 86, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 41, 108, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 45, 124, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 49, 154, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42))
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var v = 1
        for (i in 0 until 255) {
            gfExp[i] = v
            gfLog[v] = i
            v = v shl 1
            if ((v and 0x100) != 0) v = v xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsCompute(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGenerator(ecLen)
        val rem = IntArray(ecLen)
        for (d in data) {
            val factor = d xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecLen) {
                    rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
                }
            }
        }
        return rem
    }

    fun encode(text: String): Array<BooleanArray> {
        val raw = text.trim().ifEmpty { "https://max.ru" }.encodeToByteArray()
        val payload = if (raw.size > 152) raw.copyOf(152) else raw
        val spec = specs.firstOrNull { payload.size + 2 <= it.dataCodewords } ?: specs.last()

        // 1. Build bit stream: Byte mode (0100), 8-bit char count, data bytes, terminator, pad bytes
        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }
        appendBits(0b0100, 4)
        appendBits(payload.size, 8)
        for (b in payload) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        val capBits = spec.dataCodewords * 8
        val term = minOf(4, capBits - bits.size)
        repeat(term) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < capBits) {
            appendBits(padBytes[padIdx and 1], 8)
            padIdx++
        }

        val dataCw = IntArray(spec.dataCodewords) { idx ->
            var byteVal = 0
            for (b in 0 until 8) {
                byteVal = (byteVal shl 1) or bits[idx * 8 + b]
            }
            byteVal
        }

        // 2. Split into RS blocks and interleave data + EC codewords
        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var offset = 0
        repeat(spec.g1Blocks) {
            val blk = dataCw.copyOfRange(offset, offset + spec.g1DataCw)
            offset += spec.g1DataCw
            dataBlocks.add(blk)
            ecBlocks.add(rsCompute(blk, spec.ecPerBlock))
        }
        repeat(spec.g2Blocks) {
            val blk = dataCw.copyOfRange(offset, offset + spec.g2DataCw)
            offset += spec.g2DataCw
            dataBlocks.add(blk)
            ecBlocks.add(rsCompute(blk, spec.ecPerBlock))
        }

        val finalBits = ArrayList<Int>((spec.dataCodewords + ecBlocks.size * spec.ecPerBlock) * 8)
        val maxDataLen = maxOf(spec.g1DataCw, spec.g2DataCw)
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) {
                if (i < blk.size) {
                    val v = blk[i]
                    for (b in 7 downTo 0) finalBits.add((v ushr b) and 1)
                }
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) {
                val v = ec[i]
                for (b in 7 downTo 0) finalBits.add((v ushr b) and 1)
            }
        }

        // 3. Draw function patterns
        val n = spec.size
        val modules = Array(n) { BooleanArray(n) }
        val isFunction = Array(n) { BooleanArray(n) }

        fun setFn(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until n && c in 0 until n) {
                modules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        fun drawFinder(row: Int, col: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = row + dr
                    val c = col + dc
                    if (r !in 0 until n || c !in 0 until n) continue
                    val dark = dr in 0..6 && dc in 0..6 && (
                        dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4)
                    )
                    setFn(r, c, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, n - 7)
        drawFinder(n - 7, 0)

        // Timing patterns
        for (i in 8 until n - 8) {
            setFn(6, i, i % 2 == 0)
            setFn(i, 6, i % 2 == 0)
        }

        // Alignment patterns
        val aligns = spec.alignments
        for (rCenter in aligns) {
            for (cCenter in aligns) {
                val overlapsFinder =
                    (rCenter == 6 && cCenter == 6) ||
                        (rCenter == 6 && cCenter == n - 7) ||
                        (rCenter == n - 7 && cCenter == 6)
                if (overlapsFinder) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val d = maxOf(abs(dr), abs(dc))
                        setFn(rCenter + dr, cCenter + dc, d != 1)
                    }
                }
            }
        }

        // Reserve format info areas + dark module
        for (i in 0..8) {
            if (i != 6) {
                setFn(8, i, false)
                setFn(i, 8, false)
            }
        }
        for (i in n - 8 until n) {
            setFn(8, i, false)
            setFn(i, 8, false)
        }
        setFn(n - 8, 8, true)

        // Version info for Version >= 7
        if (spec.version >= 7) {
            val vBits = computeVersionBits(spec.version)
            for (i in 0 until 18) {
                val bit = ((vBits ushr i) and 1) != 0
                val a = n - 11 + (i % 3)
                val b = i / 3
                setFn(a, b, bit)
                setFn(b, a, bit)
            }
        }

        // 4. Place data bits in zig-zag columns
        var bitIdx = 0
        var upward = true
        var col = n - 1
        while (col >= 1) {
            if (col == 6) col--
            for (step in 0 until n) {
                val r = if (upward) n - 1 - step else step
                for (dc in 0..1) {
                    val c = col - dc
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < finalBits.size) finalBits[bitIdx++] == 1 else false
                        modules[r][c] = bit
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // 5. Choose best mask (0..7)
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestMatrix = modules
        for (mask in 0..7) {
            val candidate = Array(n) { r ->
                BooleanArray(n) { c ->
                    val v = modules[r][c]
                    if (!isFunction[r][c] && maskBit(mask, r, c)) !v else v
                }
            }
            applyFormatBits(candidate, mask)
            val penalty = evaluatePenalty(candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestMatrix = candidate
            }
        }
        applyFormatBits(bestMatrix, bestMask)
        return bestMatrix
    }

    private fun maskBit(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> (r / 2 + c / 3) % 2 == 0
        5 -> (r * c) % 2 + (r * c) % 3 == 0
        6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
        else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
    }

    private fun computeFormatBits(mask: Int): Int {
        // Error Correction Level M = 00
        val data = (0b00 shl 3) or (mask and 0x7)
        var rem = data shl 10
        for (i in 14 downTo 10) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (0x537 shl (i - 10))
            }
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun computeVersionBits(version: Int): Int {
        var rem = version shl 12
        for (i in 17 downTo 12) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (0x1F25 shl (i - 12))
            }
        }
        return (version shl 12) or rem
    }

    private fun applyFormatBits(matrix: Array<BooleanArray>, mask: Int) {
        val n = matrix.size
        val bits = computeFormatBits(mask)
        for (i in 0..5) matrix[8][i] = ((bits ushr i) and 1) != 0
        matrix[8][7] = ((bits ushr 6) and 1) != 0
        matrix[8][8] = ((bits ushr 7) and 1) != 0
        matrix[7][8] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) matrix[14 - i][8] = ((bits ushr i) and 1) != 0

        for (i in 0..7) matrix[n - 1 - i][8] = ((bits ushr i) and 1) != 0
        for (i in 8..14) matrix[8][n - 15 + i] = ((bits ushr i) and 1) != 0
        matrix[n - 8][8] = true
    }

    private fun evaluatePenalty(m: Array<BooleanArray>): Int {
        val n = m.size
        var penalty = 0
        // Rule 1: adjacent runs in rows & cols
        for (r in 0 until n) {
            var runColor = m[r][0]
            var runLen = 1
            for (c in 1 until n) {
                if (m[r][c] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = m[r][c]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (c in 0 until n) {
            var runColor = m[0][c]
            var runLen = 1
            for (r in 1 until n) {
                if (m[r][c] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = m[r][c]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        // Rule 2: 2x2 blocks
        for (r in 0 until n - 1) {
            for (c in 0 until n - 1) {
                val v = m[r][c]
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) {
                    penalty += 3
                }
            }
        }
        // Rule 4: dark ratio balance
        var darkCount = 0
        for (r in 0 until n) for (c in 0 until n) if (m[r][c]) darkCount++
        val pct = (darkCount * 100) / (n * n)
        penalty += (abs(pct - 50) / 5) * 10
        return penalty
    }
}

@Composable
fun FluxQrCodeView(
    content: String,
    modifier: Modifier = Modifier,
    foregroundColor: Color = Color(0xFF101828),
    backgroundColor: Color = Color.White
) {
    val matrix = remember(content) { FluxQrEncoder.encode(content) }
    Box(modifier = modifier.background(backgroundColor)) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val count = matrix.size
            if (count <= 0) return@Canvas
            val quiet = 2
            val total = count + quiet * 2
            val cell = minOf(size.width, size.height) / total.toFloat()
            val offsetX = (size.width - cell * total) / 2f
            val offsetY = (size.height - cell * total) / 2f
            val moduleCorner = CornerRadius(cell * 0.28f, cell * 0.28f)

            for (r in 0 until count) {
                for (c in 0 until count) {
                    if (matrix[r][c]) {
                        val isFinder = (r < 7 && c < 7) || (r < 7 && c >= count - 7) || (r >= count - 7 && c < 7)
                        val pad = if (isFinder) 0f else cell * 0.04f
                        val drawSize = cell - pad * 2f
                        drawRoundRect(
                            color = foregroundColor,
                            topLeft = Offset(
                                offsetX + (c + quiet) * cell + pad,
                                offsetY + (r + quiet) * cell + pad
                            ),
                            size = Size(drawSize, drawSize),
                            cornerRadius = if (isFinder) CornerRadius(cell * 0.14f, cell * 0.14f) else moduleCorner
                        )
                    }
                }
            }
        }
    }
}
