package app.inkpdf.model

import kotlin.math.abs

/** The four corners of a page in a picture, as fractions: top left, top right, bottom right, bottom left. */
data class Crop(val points: List<Float>) {
    val isWhole get() = this == WHOLE

    fun x(corner: Int) = points[corner * 2]
    fun y(corner: Int) = points[corner * 2 + 1]

    /** The share of the picture inside the four corners. */
    fun area(): Float = abs((0..3).sumOf { (x(it) * y((it + 1) % 4) - x((it + 1) % 4) * y(it)).toDouble() }).toFloat() / 2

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

        /** Sizes looked at: writing and ruled lines melt away in a small copy and the sheet is left. */
        private val SIZES = intArrayOf(200, 240, 320)

        /**
         * Looks for a sheet of paper that is brighter than what it lies on. Several ways of telling
         * paper from table are tried at a few sizes. The largest believable answer wins, because a box
         * printed on a page is otherwise taken for the page. Gives [WHOLE] when nothing clear is found,
         * so a doubtful guess never cuts anything off.
         */
        fun find(pixels: IntArray, width: Int, height: Int): Crop {
            if (width < 8 || height < 8 || pixels.size < width * height) return WHOLE
            val longest = maxOf(width, height)
            if (longest <= SIZES.first()) return findAt(pixels, width, height)
            return SIZES.map { minOf(it, longest) }.distinct().map { side ->
                if (side == longest) return@map findAt(pixels, width, height)
                val w = maxOf(8, width * side / longest)
                val h = maxOf(8, height * side / longest)
                findAt(shrunk(pixels, width, height, w, h), w, h)
            }.filterNot { it.isWhole }.maxByOrNull { it.area() } ?: WHOLE
        }

        /** A smaller copy, each pixel the average of those it covers. */
        private fun shrunk(pixels: IntArray, width: Int, height: Int, w: Int, h: Int) = IntArray(w * h) { i ->
            val x0 = (i % w) * width / w
            val x1 = maxOf(x0 + 1, (i % w + 1) * width / w)
            val y0 = (i / w) * height / h
            val y1 = maxOf(y0 + 1, (i / w + 1) * height / h)
            var r = 0
            var g = 0
            var b = 0
            for (y in y0 until y1) for (x in x0 until x1) {
                val p = pixels[y * width + x]
                r += p shr 16 and 255
                g += p shr 8 and 255
                b += p and 255
            }
            val n = (x1 - x0) * (y1 - y0)
            (r / n shl 16) or (g / n shl 8) or (b / n)
        }

        private fun findAt(pixels: IntArray, width: Int, height: Int): Crop {
            val total = width * height
            fun part(i: Int, shift: Int) = (pixels[i] shr shift) and 255
            fun part(c: Int) = IntArray(total) { (pixels[it] shr (16 - c * 8)) and 255 }
            val channels = List(3) { blurred(blurred(part(it), width, height), width, height) }
            val light = IntArray(total) { (channels[0][it] * 3 + channels[1][it] * 6 + channels[2][it]) / 10 }
            // Paper is nearly colourless, so this also tells it from a light but coloured table.
            val white = IntArray(total) { minOf(channels[0][it], channels[1][it], channels[2][it]) }
            val edges = Edges.of(channels, width, height)

            val found = ArrayList<List<Pair<Float, Float>>>()
            for (channel in listOf(light, white)) {
                val (middle, gap) = split(channel) ?: continue
                if (gap < 40) continue
                for (shift in intArrayOf(0, gap / 5, -gap / 5)) {
                    for (barrier in booleanArrayOf(false, true)) {
                        // The barrier cuts the page loose from bright things that touch it.
                        val mask = BooleanArray(total) { channel[it] > middle + shift && !(barrier && edges.strong[it]) }
                        judge(mask, width, height)?.let { found.add(it) }
                    }
                }
            }
            found.addAll(edges.outlines())

            var best: List<Pair<Float, Float>>? = null
            var bestScore = 0f
            for (quad in found) {
                val score = edges.score(quad, light) ?: continue
                if (score > bestScore) {
                    bestScore = score
                    best = quad
                }
            }
            val quad = best ?: return WHOLE
            // Top left has the smallest x+y; the rest follow clockwise.
            val first = quad.indices.minBy { quad[it].first + quad[it].second }
            return Crop(
                (0..3).flatMap {
                    val (x, y) = quad[(first + it) % 4]
                    listOf((x / (width - 1f)).coerceIn(0f, 1f), (y / (height - 1f)).coerceIn(0f, 1f))
                },
            )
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

        /** The four corners of the largest bright area of [mask], if it is four-sided. */
        private fun judge(mask: BooleanArray, width: Int, height: Int): List<Pair<Float, Float>>? {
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
            val fill = size / quad
            if (fill < 0.65f || fill > 1.3f || quad / hullArea < 0.85f) return null
            return hull.map { it.first.toFloat() to it.second.toFloat() }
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
            return abs(twice) / 2f
        }
    }
}
