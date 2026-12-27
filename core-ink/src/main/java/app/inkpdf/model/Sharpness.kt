package app.inkpdf.model

/**
 * Tells a blurred photo from a sharp one by how fast its edges change. In a sharp picture most of the
 * step between ink and paper happens from one pixel to the next; blur spreads it over several. Judging
 * the edges alone means an emptier page is not mistaken for a softer one.
 */
object Sharpness {
    private const val REACH = 7
    private const val EDGE = 50
    private const val ENOUGH = 200

    /** Below this an outline is smeared enough to make writing hard to read. */
    const val BLURRED = 0.33f

    /** 0..1, higher is sharper; null when the picture has too few edges to judge. [grey] is 0..255. */
    fun of(grey: IntArray, width: Int, height: Int): Float? {
        val count = IntArray(101)
        var edges = 0
        fun look(start: Int, step: Int) {
            var low = 255
            var high = 0
            var jump = 0
            for (k in -REACH..REACH) {
                val v = grey[start + k * step]
                if (v < low) low = v
                if (v > high) high = v
                if (k > -REACH) jump = maxOf(jump, kotlin.math.abs(v - grey[start + (k - 1) * step]))
            }
            if (high - low < EDGE) return
            count[(jump * 100 / (high - low)).coerceIn(0, 100)]++
            edges++
        }
        // Both directions, so a shake that smears only sideways or only downwards still shows.
        var across = 0f
        var down = 0f
        for (direction in 0..1) {
            count.fill(0)
            edges = 0
            val step = if (direction == 0) 1 else width
            for (y in REACH until height - REACH step 3) {
                for (x in REACH until width - REACH step 3) look(y * width + x, step)
            }
            val found = if (edges < ENOUGH) -1f else middle(count, edges)
            if (direction == 0) across = found else down = found
        }
        return when {
            across < 0 && down < 0 -> null
            across < 0 -> down
            down < 0 -> across
            else -> minOf(across, down)
        }
    }

    /** The middle value of the edges. */
    private fun middle(count: IntArray, total: Int): Float {
        var seen = 0
        for (i in count.indices) {
            seen += count[i]
            if (seen * 2 >= total) return i / 100f
        }
        return 1f
    }
}
