package app.inkpdf.model

/** How a photographed page is cleaned up. Works on ARGB pixels so it can be tested anywhere. */
enum class ScanLook { ORIGINAL, MAGIC, GREY, BLACK_WHITE, LIGHTEN }

object Scans {
    private fun luma(c: Int) = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** A new array with [look] applied; the input is left as it was. */
    fun apply(pixels: IntArray, width: Int, height: Int, look: ScanLook): IntArray {
        require(pixels.size == width * height)
        return when (look) {
            ScanLook.ORIGINAL -> pixels.copyOf()
            ScanLook.GREY -> sharpened(IntArray(pixels.size) { grey(luma(pixels[it])) }, width, height)
            ScanLook.LIGHTEN -> {
                val curve = IntArray(256) { (Math.pow(it / 255.0, 0.65) * 255 + 0.5).toInt().coerceIn(0, 255) }
                IntArray(pixels.size) {
                    val c = pixels[it]
                    (0xFF shl 24) or (curve[(c shr 16) and 255] shl 16) or (curve[(c shr 8) and 255] shl 8) or curve[c and 255]
                }
            }
            ScanLook.MAGIC -> sharpened(magic(pixels, width, height), width, height)
            ScanLook.BLACK_WHITE -> blackWhite(pixels, width, height)
        }
    }

    /** Makes the edges of letters crisper: each pixel is pushed away from the average around it. */
    fun sharpened(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = pixels.copyOf()
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            val i = y * width + x
            var made = 0xFF shl 24
            for (shift in intArrayOf(16, 8, 0)) {
                val v = pixels[i] shr shift and 255
                val around = (
                    (pixels[i - 1] shr shift and 255) + (pixels[i + 1] shr shift and 255) +
                        (pixels[i - width] shr shift and 255) + (pixels[i + width] shr shift and 255)
                    ) / 4
                made = made or ((v + (v - around) / 2).coerceIn(0, 255) shl shift)
            }
            out[i] = made
        }
        return out
    }

    /**
     * Evens out the light: the paper's brightness is estimated tile by tile and everything is
     * scaled so that the paper becomes white, with a little more contrast for the writing.
     */
    private fun magic(pixels: IntArray, width: Int, height: Int): IntArray {
        val tile = maxOf(8, maxOf(width, height) / 32)
        val across = (width + tile - 1) / tile
        val down = (height + tile - 1) / tile
        val paper = FloatArray(across * down)
        val histogram = IntArray(256)
        for (ty in 0 until down) for (tx in 0 until across) {
            histogram.fill(0)
            var count = 0
            for (y in ty * tile until minOf(height, (ty + 1) * tile)) {
                for (x in tx * tile until minOf(width, (tx + 1) * tile)) {
                    histogram[luma(pixels[y * width + x])]++
                    count++
                }
            }
            // The brightness that one pixel in eight is above: paper, not glare and not ink.
            var above = 0
            var level = 255
            while (level > 0 && above + histogram[level] <= count / 8) above += histogram[level--]
            // A tile that is nearly all dark is a picture or a border, not shaded paper.
            paper[ty * across + tx] = maxOf(level, 80).toFloat()
        }
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            val fy = ((y + 0.5f) / tile - 0.5f).coerceIn(0f, down - 1f)
            val y0 = fy.toInt()
            val y1 = minOf(down - 1, y0 + 1)
            for (x in 0 until width) {
                val fx = ((x + 0.5f) / tile - 0.5f).coerceIn(0f, across - 1f)
                val x0 = fx.toInt()
                val x1 = minOf(across - 1, x0 + 1)
                val top = paper[y0 * across + x0] + (paper[y0 * across + x1] - paper[y0 * across + x0]) * (fx - x0)
                val low = paper[y1 * across + x0] + (paper[y1 * across + x1] - paper[y1 * across + x0]) * (fx - x0)
                val scale = 255f / (top + (low - top) * (fy - y0))
                val c = pixels[y * width + x]
                fun fix(v: Int) = ((v * scale - 40f) * (255f / 200f)).toInt().coerceIn(0, 255)
                out[y * width + x] = (0xFF shl 24) or (fix((c shr 16) and 255) shl 16) or
                    (fix((c shr 8) and 255) shl 8) or fix(c and 255)
            }
        }
        return out
    }

    /** Each pixel is compared with the average around it, so shadows do not turn into black. */
    private fun blackWhite(pixels: IntArray, width: Int, height: Int): IntArray {
        val sums = LongArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var row = 0L
            for (x in 0 until width) {
                row += luma(pixels[y * width + x])
                sums[(y + 1) * (width + 1) + x + 1] = sums[y * (width + 1) + x + 1] + row
            }
        }
        val reach = maxOf(8, maxOf(width, height) / 40)
        return IntArray(pixels.size) {
            val x = it % width
            val y = it / width
            val x0 = maxOf(0, x - reach)
            val x1 = minOf(width, x + reach + 1)
            val y0 = maxOf(0, y - reach)
            val y1 = minOf(height, y + reach + 1)
            val total = sums[y1 * (width + 1) + x1] - sums[y0 * (width + 1) + x1] -
                sums[y1 * (width + 1) + x0] + sums[y0 * (width + 1) + x0]
            val mean = total / ((x1 - x0) * (y1 - y0))
            val v = luma(pixels[it])
            // Solid dark areas stay dark even though they match their surroundings.
            grey(if (v < 70 || v * 100 < mean * 88) 0 else 255)
        }
    }
}
