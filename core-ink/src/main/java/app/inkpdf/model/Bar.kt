package app.inkpdf.model

import kotlin.math.roundToInt

/**
 * The three sizes on the pen bar. Each one is at least as big as the one before it and at most
 * twice as big. Changing [index] to [value] keeps the sizes before it and moves the ones after.
 */
fun fitSizes(sizes: List<Float>, index: Int, value: Float, min: Float, max: Float): List<Float> {
    val out = sizes.toMutableList()
    for (i in out.indices) {
        val low = if (i == 0) min else out[i - 1]
        val high = if (i == 0) max else minOf(max, out[i - 1] * 2)
        val wanted = if (i == index) value else out[i]
        out[i] = wanted.roundToInt().toFloat().coerceIn(low, high)
    }
    return out
}

/** What a quick tap with several fingers means. */
enum class TapAction { UNDO, REDO }

/**
 * [fingers] is the most fingers that touched, [travel] how far they moved in pixels, [zoom] how
 * much their spread changed, and [slop] the travel a still finger may wobble.
 */
fun fingerTap(fingers: Int, millis: Long, travel: Float, zoom: Float, slop: Float): TapAction? = when {
    millis >= 350 || travel >= slop * 2 || zoom !in 0.9f..1.1f -> null
    fingers == 2 -> TapAction.UNDO
    fingers == 3 -> TapAction.REDO
    else -> null
}

/** The lighter colour behind the stripes of a tape. Both are solid, so the answer stays hidden. */
fun tapeBase(color: Int): Int {
    fun lift(shift: Int): Int {
        val c = color shr shift and 255
        return (c + (255 - c) * 0.35f).roundToInt() shl shift
    }
    return lift(16) or lift(8) or lift(0)
}
