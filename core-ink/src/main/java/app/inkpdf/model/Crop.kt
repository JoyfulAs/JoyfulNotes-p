package app.inkpdf.model

/** The four corners of a page in a picture, as fractions: top left, top right, bottom right, bottom left. */
data class Crop(val points: List<Float>) {
    val isWhole get() = this == WHOLE

    fun x(corner: Int) = points[corner * 2]
    fun y(corner: Int) = points[corner * 2 + 1]

    fun moved(corner: Int, x: Float, y: Float): Crop = Crop(
        points.toMutableList().also {
            it[corner * 2] = x.coerceIn(0f, 1f)
            it[corner * 2 + 1] = y.coerceIn(0f, 1f)
        },
    )

    companion object {
        val WHOLE = Crop(listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f))

        /** Where a point lands after [turns] clockwise quarter turns of the picture. */
        fun turned(x: Float, y: Float, turns: Int): Pair<Float, Float> = when (((turns % 4) + 4) % 4) {
            1 -> 1f - y to x
            2 -> 1f - x to 1f - y
            3 -> y to 1f - x
            else -> x to y
        }

        /**
         * Looks for a sheet of paper that is brighter than what it lies on. Gives [WHOLE] when
         * nothing clear is found, so a doubtful guess never cuts anything off.
         */
        fun find(pixels: IntArray, width: Int, height: Int): Crop {
            if (width < 8 || height < 8 || pixels.size < width * height) return WHOLE
            val light = IntArray(width * height) {
                val c = pixels[it]
                (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10
            }
            val count = IntArray(256)
            light.forEach { count[it]++ }
            val total = light.size
            var sum = 0.0
            for (i in 0..255) sum += i.toDouble() * count[i]
            var below = 0
            var belowSum = 0.0
            var best = 0.0
            var cut = -1
            var gap = 0.0
            for (i in 0..255) {
                below += count[i]
                belowSum += i.toDouble() * count[i]
                if (below == 0 || below == total) continue
                val dark = belowSum / below
                val bright = (sum - belowSum) / (total - below)
                val spread = below.toDouble() * (total - below) * (bright - dark) * (bright - dark)
                if (spread > best) {
                    best = spread
                    cut = i
                    gap = bright - dark
                }
            }
            if (cut < 0 || gap < 40) return WHOLE

            // The largest joined-up bright area.
            val seen = BooleanArray(total)
            val queue = IntArray(total)
            var size = 0
            var corners = IntArray(4)
            for (start in 0 until total) {
                if (seen[start] || light[start] <= cut) continue
                var head = 0
                var tail = 0
                queue[tail++] = start
                seen[start] = true
                val ends = IntArray(4) { start }
                fun sumOf(i: Int) = i % width + i / width
                fun differenceOf(i: Int) = i % width - i / width
                fun visit(next: Int) {
                    if (!seen[next] && light[next] > cut) {
                        seen[next] = true
                        queue[tail++] = next
                    }
                }
                while (head < tail) {
                    val i = queue[head++]
                    if (sumOf(i) < sumOf(ends[0])) ends[0] = i
                    if (differenceOf(i) > differenceOf(ends[1])) ends[1] = i
                    if (sumOf(i) > sumOf(ends[2])) ends[2] = i
                    if (differenceOf(i) < differenceOf(ends[3])) ends[3] = i
                    if (i % width > 0) visit(i - 1)
                    if (i % width < width - 1) visit(i + 1)
                    if (i >= width) visit(i - width)
                    if (i + width < total) visit(i + width)
                }
                if (tail > size) {
                    size = tail
                    corners = ends
                }
            }
            if (size < total / 5) return WHOLE
            val found = Crop(
                corners.flatMap { listOf((it % width) / (width - 1f), (it / width) / (height - 1f)) },
            )
            // The four corners must enclose roughly what was found, and leave something to cut.
            var area = 0f
            for (a in 0..3) {
                val b = (a + 1) % 4
                area += found.x(a) * found.y(b) - found.x(b) * found.y(a)
            }
            area /= 2
            val filled = size.toFloat() / total
            return if (area < 0.2f || area > 0.96f || area > filled * 1.35f || area < filled * 0.75f) WHOLE else found
        }
    }
}
