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
         * Looks for a sheet of paper that is brighter than what it lies on. Several ways of telling
         * paper from table are tried and the most page-like four-sided answer wins. Gives [WHOLE]
         * when nothing clear is found, so a doubtful guess never cuts anything off.
         */
        fun find(pixels: IntArray, width: Int, height: Int): Crop {
            if (width < 8 || height < 8 || pixels.size < width * height) return WHOLE
            val total = width * height
            fun part(i: Int, shift: Int) = (pixels[i] shr shift) and 255
            val light = blurred(IntArray(total) { (part(it, 16) * 3 + part(it, 8) * 6 + part(it, 0)) / 10 }, width, height)
            // Paper is nearly colourless, so this also tells it from a light but coloured table.
            val white = blurred(IntArray(total) { minOf(part(it, 16), part(it, 8), part(it, 0)) }, width, height)
            val edges = gradient(light, width, height)

            var best = WHOLE
            var bestScore = 0f
            for (channel in listOf(light, white)) {
                val (middle, gap) = split(channel) ?: continue
                if (gap < 40) continue
                for (shift in intArrayOf(0, gap / 5, -gap / 5)) {
                    for (barrier in booleanArrayOf(false, true)) {
                        // The barrier cuts the page loose from bright things that touch it.
                        val mask = BooleanArray(total) { channel[it] > middle + shift && !(barrier && edges[it] > 40) }
                        val (crop, score) = judge(mask, edges, width, height) ?: continue
                        val fair = if (barrier) score * 0.95f else score
                        if (fair > bestScore) {
                            bestScore = fair
                            best = crop
                        }
                    }
                }
            }
            return best
        }

        /** The midpoint between the dark and the bright pixels, and how far apart they are. */
        private fun split(values: IntArray): Pair<Int, Int>? {
            val count = IntArray(256)
            values.forEach { count[it]++ }
            var sum = 0.0
            for (i in 0..255) sum += i.toDouble() * count[i]
            var below = 0
            var belowSum = 0.0
            var best = 0.0
            var found: Pair<Int, Int>? = null
            for (i in 0..255) {
                below += count[i]
                belowSum += i.toDouble() * count[i]
                if (below == 0 || below == values.size) continue
                val dark = belowSum / below
                val bright = (sum - belowSum) / (values.size - below)
                val spread = below.toDouble() * (values.size - below) * (bright - dark) * (bright - dark)
                if (spread > best) {
                    best = spread
                    found = ((dark + bright) / 2).toInt() to (bright - dark).toInt()
                }
            }
            return found
        }

        private fun blurred(v: IntArray, width: Int, height: Int) = IntArray(v.size) { i ->
            val x = i % width
            val y = i / width
            var sum = 0
            for (dy in -1..1) for (dx in -1..1) {
                sum += v[(y + dy).coerceIn(0, height - 1) * width + (x + dx).coerceIn(0, width - 1)]
            }
            sum / 9
        }

        private fun gradient(v: IntArray, width: Int, height: Int) = IntArray(v.size) { i ->
            val x = i % width
            val y = i / width
            val across = v[y * width + minOf(x + 1, width - 1)] - v[y * width + maxOf(x - 1, 0)]
            val down = v[minOf(y + 1, height - 1) * width + x] - v[maxOf(y - 1, 0) * width + x]
            kotlin.math.abs(across) + kotlin.math.abs(down)
        }

        /** The four corners of the largest bright area of [mask], and how much it looks like a page. */
        private fun judge(mask: BooleanArray, edges: IntArray, width: Int, height: Int): Pair<Crop, Float>? {
            val total = width * height
            val seen = BooleanArray(total)
            val queue = IntArray(total)
            var size = 0
            var outline = emptyList<Pair<Int, Int>>()
            for (start in 0 until total) {
                if (seen[start] || !mask[start]) continue
                var head = 0
                var tail = 0
                queue[tail++] = start
                seen[start] = true
                // The first and last pixel of each row are enough to draw the hull around the area.
                val left = IntArray(height) { width }
                val right = IntArray(height) { -1 }
                fun visit(next: Int) {
                    if (!seen[next] && mask[next]) {
                        seen[next] = true
                        queue[tail++] = next
                    }
                }
                while (head < tail) {
                    val i = queue[head++]
                    val x = i % width
                    val y = i / width
                    if (x < left[y]) left[y] = x
                    if (x > right[y]) right[y] = x
                    if (x > 0) visit(i - 1)
                    if (x < width - 1) visit(i + 1)
                    if (i >= width) visit(i - width)
                    if (i + width < total) visit(i + width)
                }
                if (tail > size) {
                    size = tail
                    outline = (0 until height).filter { right[it] >= 0 }.flatMap { listOf(left[it] to it, right[it] to it) }
                }
            }
            if (size < total / 8) return null

            val hull = hull(outline).toMutableList()
            if (hull.size < 4) return null
            val hullArea = area(hull)
            // Drop the corner that matters least until four are left.
            while (hull.size > 4) {
                val n = hull.size
                val least = (0 until n).minBy { area(listOf(hull[(it + n - 1) % n], hull[it], hull[(it + 1) % n])) }
                hull.removeAt(least)
            }
            val quad = area(hull)
            val share = quad / ((width - 1f) * (height - 1f))
            if (share < 0.18f || share > 0.96f) return null
            val fill = size / quad
            if (fill < 0.65f || fill > 1.3f) return null
            val fourSided = quad / hullArea
            if (fourSided < 0.85f) return null

            // How much of the four sides lies on a visible edge.
            var on = 0
            for (side in 0..3) {
                val (ax, ay) = hull[side]
                val (bx, by) = hull[(side + 1) % 4]
                for (step in 1..30) {
                    val x = ax + (bx - ax) * step / 31
                    val y = ay + (by - ay) * step / 31
                    var strongest = 0
                    for (dy in -2..2) for (dx in -2..2) {
                        val at = (y + dy).coerceIn(0, height - 1) * width + (x + dx).coerceIn(0, width - 1)
                        if (edges[at] > strongest) strongest = edges[at]
                    }
                    if (strongest > 20) on++
                }
            }
            val support = on / 120f
            if (support < 0.35f) return null

            // Top left has the smallest x+y; the rest follow clockwise.
            val first = hull.indices.minBy { hull[it].first + hull[it].second }
            val crop = Crop(
                (0..3).flatMap {
                    val (x, y) = hull[(first + it) % 4]
                    listOf(x / (width - 1f), y / (height - 1f))
                },
            )
            val score = minOf(fill, 1 / fill) * fourSided * (0.3f + support) * kotlin.math.sqrt(share)
            return crop to score
        }

        /** The convex hull, clockwise on screen (y grows downwards). */
        private fun hull(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
            val sorted = points.distinct().sortedWith(compareBy({ it.first }, { it.second }))
            if (sorted.size < 3) return sorted
            fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>) =
                (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
            fun half(list: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
                val out = ArrayList<Pair<Int, Int>>()
                for (p in list) {
                    while (out.size >= 2 && cross(out[out.size - 2], out.last(), p) <= 0) out.removeAt(out.lastIndex)
                    out.add(p)
                }
                out.removeAt(out.lastIndex)
                return out
            }
            return half(sorted) + half(sorted.reversed())
        }

        private fun area(p: List<Pair<Int, Int>>): Float {
            var twice = 0L
            for (i in p.indices) {
                val (ax, ay) = p[i]
                val (bx, by) = p[(i + 1) % p.size]
                twice += ax.toLong() * by - bx.toLong() * ay
            }
            return kotlin.math.abs(twice) / 2f
        }
    }
}
