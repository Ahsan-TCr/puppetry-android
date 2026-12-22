package {{PACKAGE_NAME}}.utils

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor

/**
 * Pure-Kotlin QR Code encoder (Byte mode, ECC Level L, Versions 1..10)
 * producing genuinely scannable QR matrices with zero external libraries.
 */
object QrEncoder {

    private data class VersionSpec(
        val version: Int,
        val dataCodewords: Int,
        val eccPerBlock: Int,
        val group1Blocks: Int,
        val group1Data: Int,
        val group2Blocks: Int = 0,
        val group2Data: Int = 0,
        val alignmentCoords: IntArray
    )

    // ISO/IEC 18004 Level L specifications for Versions 1..10
    private val VERSION_SPECS = listOf(
        VersionSpec(1, 19, 7, 1, 19, 0, 0, intArrayOf()),
        VersionSpec(2, 34, 10, 1, 34, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 55, 15, 1, 55, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 80, 20, 1, 80, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 108, 26, 1, 108, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 136, 18, 2, 68, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 156, 20, 2, 78, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 194, 24, 2, 97, 0, 0, intArrayOf(6, 24, 42)),
        VersionSpec(9, 232, 30, 2, 116, 0, 0, intArrayOf(6, 26, 46)),
        VersionSpec(10, 274, 18, 2, 68, 2, 69, intArrayOf(6, 28, 50))
    )

    // GF(256) exp/log tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var value = 1
        for (i in 0 until 255) {
            gfExp[i] = value
            gfLog[value] = i
            value = value shl 1
            if (value and 0x100 != 0) {
                value = value xor 0x11D
            }
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    fun encode(content: String): Array<BooleanArray>? {
        val data = content.toByteArray(Charsets.UTF_8)
        if (data.isEmpty()) return null

        val spec = VERSION_SPECS.firstOrNull { spec ->
            val countBits = if (spec.version <= 9) 8 else 16
            val neededBits = 4 + countBits + data.size * 8
            neededBits <= spec.dataCodewords * 8
        } ?: return null

        val codewords = buildDataCodewords(data, spec)
        val interleaved = interleaveWithEcc(codewords, spec)
        val size = spec.version * 4 + 17

        val baseModules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFinderPatterns(baseModules, isFunction, size)
        drawTimingPatterns(baseModules, isFunction, size)
        drawAlignmentPatterns(baseModules, isFunction, spec.alignmentCoords)
        reserveFormatInfo(isFunction, size)
        if (spec.version >= 7) {
            drawVersionInfo(baseModules, isFunction, spec.version, size)
        }
        // Dark module at (4 * version + 9, 8)
        baseModules[4 * spec.version + 9][8] = true
        isFunction[4 * spec.version + 9][8] = true

        placeDataBits(baseModules, isFunction, interleaved, size)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestMatrix = baseModules

        for (mask in 0 until 8) {
            val candidate = Array(size) { r -> baseModules[r].copyOf() }
            applyMask(candidate, isFunction, mask, size)
            drawFormatInfo(candidate, mask, size)
            val penalty = computePenalty(candidate, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestMatrix = candidate
            }
        }

        // Ensure chosen mask format info is written (already done above, return matrix)
        return if (bestMask in 0..7) bestMatrix else null
    }

    fun renderBitmap(
        matrix: Array<BooleanArray>,
        pixelSize: Int = 720,
        quietZone: Int = 4,
        foregroundColor: Int = AndroidColor.BLACK,
        backgroundColor: Int = AndroidColor.WHITE,
        roundedDots: Boolean = false
    ): Bitmap {
        val count = matrix.size + quietZone * 2
        val scale = (pixelSize / count).coerceAtLeast(1)
        val outputSize = count * scale
        val bitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(outputSize * outputSize) { backgroundColor }
        val center = scale / 2f
        val radiusSq = (scale * 0.44f) * (scale * 0.44f)

        for (row in matrix.indices) {
            val rArr = matrix[row]
            for (col in rArr.indices) {
                if (rArr[col]) {
                    val startX = (col + quietZone) * scale
                    val startY = (row + quietZone) * scale
                    val inFinder = (row < 7 && col < 7) ||
                        (row < 7 && col >= matrix.size - 7) ||
                        (row >= matrix.size - 7 && col < 7)
                    for (dy in 0 until scale) {
                        val rowOffset = (startY + dy) * outputSize + startX
                        val dyf = (dy + 0.5f) - center
                        for (dx in 0 until scale) {
                            val drawPixel = if (roundedDots && !inFinder) {
                                val dxf = (dx + 0.5f) - center
                                (dxf * dxf + dyf * dyf) <= radiusSq
                            } else {
                                true
                            }
                            if (drawPixel) {
                                pixels[rowOffset + dx] = foregroundColor
                            }
                        }
                    }
                }
            }
        }
        bitmap.setPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize)
        return bitmap
    }

    private fun buildDataCodewords(data: ByteArray, spec: VersionSpec): IntArray {
        val bitBuf = StringBuilder()
        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bitBuf.append(if (((value ushr i) and 1) == 1) '1' else '0')
            }
        }

        // Mode indicator: Byte mode = 0100
        appendBits(0b0100, 4)
        val countBits = if (spec.version <= 9) 8 else 16
        appendBits(data.size, countBits)
        for (b in data) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        val capacityBits = spec.dataCodewords * 8
        val terminatorLen = minOf(4, capacityBits - bitBuf.length)
        repeat(terminatorLen) { bitBuf.append('0') }
        while (bitBuf.length % 8 != 0) bitBuf.append('0')

        val out = IntArray(spec.dataCodewords)
        var idx = 0
        var pos = 0
        while (pos < bitBuf.length && idx < out.size) {
            out[idx++] = bitBuf.substring(pos, pos + 8).toInt(2)
            pos += 8
        }
        val pads = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (idx < out.size) {
            out[idx++] = pads[padIdx % 2]
            padIdx++
        }
        return out
    }

    private fun interleaveWithEcc(data: IntArray, spec: VersionSpec): IntArray {
        val dataBlocks = mutableListOf<IntArray>()
        val eccBlocks = mutableListOf<IntArray>()
        val generator = rsGeneratorPoly(spec.eccPerBlock)

        var offset = 0
        repeat(spec.group1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.group1Data)
            offset += spec.group1Data
            dataBlocks.add(block)
            eccBlocks.add(rsComputeRemainder(block, generator))
        }
        repeat(spec.group2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.group2Data)
            offset += spec.group2Data
            dataBlocks.add(block)
            eccBlocks.add(rsComputeRemainder(block, generator))
        }

        val totalLen = data.size + eccBlocks.sumOf { it.size }
        val result = IntArray(totalLen)
        var outIdx = 0

        val maxDataLen = dataBlocks.maxOf { it.size }
        for (i in 0 until maxDataLen) {
            for (block in dataBlocks) {
                if (i < block.size) result[outIdx++] = block[i]
            }
        }
        for (i in 0 until spec.eccPerBlock) {
            for (ecc in eccBlocks) {
                if (i < ecc.size) result[outIdx++] = ecc[i]
            }
        }
        return result
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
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

    private fun rsComputeRemainder(data: IntArray, generator: IntArray): IntArray {
        val rem = IntArray(generator.size - 1)
        for (byte in data) {
            val factor = byte xor rem[0]
            System.arraycopy(rem, 1, rem, 0, rem.size - 1)
            rem[rem.size - 1] = 0
            for (i in rem.indices) {
                rem[i] = rem[i] xor gfMul(generator[i + 1], factor)
            }
        }
        return rem
    }

    private fun drawFinderPatterns(modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, size: Int) {
        val positions = arrayOf(0 to 0, 0 to (size - 7), (size - 7) to 0)
        for ((top, left) in positions) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val rr = top + r
                    val cc = left + c
                    if (rr !in 0 until size || cc !in 0 until size) continue
                    val inOuter = r in 0..6 && c in 0..6
                    val onBorder = r == 0 || r == 6 || c == 0 || c == 6
                    val inCenter = r in 2..4 && c in 2..4
                    modules[rr][cc] = inOuter && (onBorder || inCenter)
                    isFunc[rr][cc] = true
                }
            }
        }
    }

    private fun drawTimingPatterns(modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, size: Int) {
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            modules[6][i] = dark
            isFunc[6][i] = true
            modules[i][6] = dark
            isFunc[i][6] = true
        }
    }

    private fun drawAlignmentPatterns(
        modules: Array<BooleanArray>,
        isFunc: Array<BooleanArray>,
        coords: IntArray
    ) {
        if (coords.isEmpty()) return
        for (cy in coords) {
            for (cx in coords) {
                // Skip if overlaps finder pattern
                if (isFunc[cy][cx]) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dy), kotlin.math.abs(dx))
                        modules[cy + dy][cx + dx] = dist != 1
                        isFunc[cy + dy][cx + dx] = true
                    }
                }
            }
        }
    }

    private fun reserveFormatInfo(isFunc: Array<BooleanArray>, size: Int) {
        for (i in 0..8) {
            if (i != 6) {
                isFunc[8][i] = true
                isFunc[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunc[8][size - 1 - i] = true
            isFunc[size - 1 - i][8] = true
        }
    }

    private fun drawVersionInfo(
        modules: Array<BooleanArray>,
        isFunc: Array<BooleanArray>,
        version: Int,
        size: Int
    ) {
        var rem = version
        repeat(12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) == 1
            val a = size - 11 + (i % 3)
            val b = i / 3
            modules[a][b] = dark
            isFunc[a][b] = true
            modules[b][a] = dark
            isFunc[b][a] = true
        }
    }

    private fun placeDataBits(
        modules: Array<BooleanArray>,
        isFunc: Array<BooleanArray>,
        data: IntArray,
        size: Int
    ) {
        var bitIdx = 0
        val totalBits = data.size * 8
        var right = size - 1
        var upward = true

        while (right >= 1) {
            if (right == 6) right = 5
            for (step in 0 until size) {
                val row = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val col = right - dx
                    if (!isFunc[row][col]) {
                        val dark = if (bitIdx < totalBits) {
                            ((data[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else {
                            false
                        }
                        modules[row][col] = dark
                        bitIdx++
                    }
                }
            }
            right -= 2
            upward = !upward
        }
    }

    private fun applyMask(modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, mask: Int, size: Int) {
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (isFunc[r][c]) continue
                val invert = when (mask) {
                    0 -> (r + c) % 2 == 0
                    1 -> r % 2 == 0
                    2 -> c % 3 == 0
                    3 -> (r + c) % 3 == 0
                    4 -> ((r / 2) + (c / 3)) % 2 == 0
                    5 -> ((r * c) % 2) + ((r * c) % 3) == 0
                    6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
                    else -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
                }
                if (invert) modules[r][c] = !modules[r][c]
            }
        }
    }

    private fun drawFormatInfo(modules: Array<BooleanArray>, mask: Int, size: Int) {
        // ECC Level L format indicator = 01
        val data = (0b01 shl 3) or mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) modules[i][8] = ((bits ushr i) and 1) == 1
        modules[7][8] = ((bits ushr 6) and 1) == 1
        modules[8][8] = ((bits ushr 7) and 1) == 1
        modules[8][7] = ((bits ushr 8) and 1) == 1
        for (i in 9..14) modules[8][14 - i] = ((bits ushr i) and 1) == 1

        for (i in 0..7) modules[8][size - 1 - i] = ((bits ushr i) and 1) == 1
        for (i in 8..14) modules[size - 15 + i][8] = ((bits ushr i) and 1) == 1
    }

    private fun computePenalty(modules: Array<BooleanArray>, size: Int): Int {
        var penalty = 0
        // Rule 1: runs of 5+ same color
        for (r in 0 until size) {
            var run = 1
            for (c in 1 until size) {
                if (modules[r][c] == modules[r][c - 1]) run++ else {
                    if (run >= 5) penalty += run - 2
                    run = 1
                }
            }
            if (run >= 5) penalty += run - 2
        }
        for (c in 0 until size) {
            var run = 1
            for (r in 1 until size) {
                if (modules[r][c] == modules[r - 1][c]) run++ else {
                    if (run >= 5) penalty += run - 2
                    run = 1
                }
            }
            if (run >= 5) penalty += run - 2
        }
        // Rule 2: 2x2 blocks
        for (r in 0 until size - 1) {
            for (c in 0 until size - 1) {
                val color = modules[r][c]
                if (modules[r][c + 1] == color && modules[r + 1][c] == color && modules[r + 1][c + 1] == color) {
                    penalty += 3
                }
            }
        }
        // Rule 4: dark ratio balance
        var darkCount = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (modules[r][c]) darkCount++
            }
        }
        val pct = (darkCount * 100) / (size * size)
        penalty += (kotlin.math.abs(pct - 50) / 5) * 10
        return penalty
    }
}
