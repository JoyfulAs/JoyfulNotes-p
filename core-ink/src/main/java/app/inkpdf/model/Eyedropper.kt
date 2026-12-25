package app.inkpdf.model

/**
 * The colour a fingertip means at ([x], [y]) of a picture: the ink or print within [radius] of it
 * rather than the paper around it, as a finger never lands exactly on a thin stroke. With nothing
 * but paper there, the colour of the paper under the finger. Returns 0xRRGGBB.
 */
fun colourAt(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, radius: Int): Int {
    if (width <= 0 || height <= 0) return 0xFFFFFF
    val cx = x.coerceIn(0, width - 1)
    val cy = y.coerceIn(0, height - 1)
    // Sums by rough shade: weight, red, green, blue.
    val shades = HashMap<Int, LongArray>()
    var marked = 0
    var seen = 0
    for (j in maxOf(0, cy - radius)..minOf(height - 1, cy + radius)) {
        for (i in maxOf(0, cx - radius)..minOf(width - 1, cx + radius)) {
            if ((i - cx) * (i - cx) + (j - cy) * (j - cy) > radius * radius) continue
            seen++
            val p = pixels[j * width + i]
            val r = p shr 16 and 255
            val g = p shr 8 and 255
            val b = p and 255
            val fromWhite = 255 - minOf(r, g, b)
            if (fromWhite <= 20) continue
            marked++
            // The faded rim of a letter counts for much less than its solid middle.
            val weight = (fromWhite * fromWhite).toLong()
            val sum = shades.getOrPut((r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)) { LongArray(4) }
            sum[0] += weight
            sum[1] += r * weight
            sum[2] += g * weight
            sum[3] += b * weight
        }
    }
    val best = shades.values.maxByOrNull { it[0] }
    if (best == null || marked * 50 < seen) return pixels[cy * width + cx] and 0xFFFFFF
    return ((best[1] / best[0]).toInt() shl 16) or ((best[2] / best[0]).toInt() shl 8) or (best[3] / best[0]).toInt()
}
