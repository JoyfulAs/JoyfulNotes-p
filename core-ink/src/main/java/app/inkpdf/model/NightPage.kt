package app.inkpdf.model

/**
 * Night pages: light and dark swap places while colours keep their hue, so white paper turns near
 * black, black ink near white, and red ink stays red.
 */
object NightPage {
    private const val PAPER = 20f
    private const val INK = 228f

    /** An Android colour matrix (4 rows of 5). */
    val MATRIX: FloatArray = run {
        val k = (INK - PAPER) / 255f
        val red = 2 * 0.299f
        val green = 2 * 0.587f
        val blue = 2 * 0.114f
        val add = k * 255 + PAPER
        floatArrayOf(
            k * (1 - red), k * -green, k * -blue, 0f, add,
            k * -red, k * (1 - green), k * -blue, 0f, add,
            k * -red, k * -green, k * (1 - blue), 0f, add,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /** What [argb] looks like on a night page. */
    fun of(argb: Int): Int {
        val c = floatArrayOf((argb shr 16 and 255).toFloat(), (argb shr 8 and 255).toFloat(), (argb and 255).toFloat())
        var out = argb and 0xFF000000.toInt()
        for (row in 0..2) {
            val v = MATRIX[row * 5] * c[0] + MATRIX[row * 5 + 1] * c[1] + MATRIX[row * 5 + 2] * c[2] + MATRIX[row * 5 + 4]
            out = out or (v.toInt().coerceIn(0, 255) shl (16 - 8 * row))
        }
        return out
    }
}
