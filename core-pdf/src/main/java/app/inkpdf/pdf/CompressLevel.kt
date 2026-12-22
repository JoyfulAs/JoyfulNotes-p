package app.inkpdf.pdf

import kotlin.math.roundToInt

/**
 * How hard Compress PDF squeezes a file. LIGHT, RECOMMENDED and SMALLEST only re-encode the pictures
 * inside it: text, fonts and vector drawing are never touched, so words stay sharp and selectable.
 * MAXIMUM squeezes pictures hardest, drops hidden leftovers, and also turns a page into one picture
 * when that makes it smaller ([pageSide] is the long edge of that picture in pixels; black-and-white
 * pages are kept sharper, at one bit per pixel). The text on those pages can no longer be selected.
 */
enum class CompressLevel(val longSide: Int, val quality: Int, val pageSide: Int = 0) {
    LIGHT(2000, 75),
    RECOMMENDED(1400, 55),
    SMALLEST(1000, 40),
    MAXIMUM(900, 35, pageSide = 1100);

    val rasterizes: Boolean get() = pageSide > 0
}

/** What a compress run did, so that the result can say why a file did or did not shrink. */
class CompressReport(
    /** Pictures inside the file that the run looked at. */
    val pictures: Int,
    /** Of those, the ones that were made smaller. */
    val shrunk: Int,
    /** Of those, the ones left as they were (print-style CMYK, masks, already small, unreadable). */
    val skipped: Int,
    /** Pages that were turned into pictures (MAXIMUM only). */
    val pagesAsPictures: Int,
    val pages: Int,
)

/** The width and height a picture keeps when its long edge is limited to [longSide]; smaller pictures stay as they are. */
fun fitLongSide(width: Int, height: Int, longSide: Int): IntArray {
    val long = maxOf(width, height)
    if (long <= longSide || long <= 0) return intArrayOf(width, height)
    val scale = longSide.toDouble() / long
    return intArrayOf(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1),
    )
}

/** What a tool did to the size of a file, in bytes. */
class Savings(val before: Long, val after: Long) {
    val saved: Long get() = (before - after).coerceAtLeast(0L)
    val percent: Int get() = if (before <= 0L) 0 else (saved * 100 / before).toInt()
}
