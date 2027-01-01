package app.inkpdf.model

import kotlin.math.max
import kotlin.math.min

/** A page rectangle in world units (screen pixels at zoom 1). */
data class Box(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height
}

/**
 * Lays out pages. [aspects] are height / width. In scroll mode pages are stacked. In swipe mode each
 * page gets a slot as wide as the view; right-to-left books put page 1 on the right.
 */
fun layoutPages(
    aspects: List<Float>,
    viewW: Float,
    viewH: Float,
    swipe: Boolean,
    fitPage: Boolean,
    rtl: Boolean,
    gap: Float,
    spread: Boolean = false,
): List<Box> {
    if (spread) return layoutSpread(aspects, viewW, viewH, swipe, fitPage, rtl, gap)
    var y = 0f
    return aspects.mapIndexed { i, a ->
        val w = if (fitPage) min(viewW, viewH / a) else viewW
        val h = w * a
        if (swipe) {
            val slot = (if (rtl) -i else i) * viewW
            Box(slot + (viewW - w) / 2, max(0f, (viewH - h) / 2), w, h)
        } else {
            Box((viewW - w) / 2, y, w, h).also { y += h + gap }
        }
    }
}

/**
 * Two pages side by side, meeting in the middle like an open book; [gap] is only between one pair and
 * the next. The first page of each pair is on the right in right-to-left books.
 */
private fun layoutSpread(
    aspects: List<Float>,
    viewW: Float,
    viewH: Float,
    swipe: Boolean,
    fitPage: Boolean,
    rtl: Boolean,
    gap: Float,
): List<Box> {
    val half = viewW / 2
    var y = 0f
    return aspects.chunked(2).flatMapIndexed { row, pair ->
        val widths = pair.map { if (fitPage) min(half, viewH / it) else half }
        val height = pair.indices.maxOf { widths[it] * pair[it] }
        val slot = if (swipe) (if (rtl) -row else row) * viewW else 0f
        val top = if (swipe) max(0f, (viewH - height) / 2) else y
        y += height + gap
        pair.indices.map { n ->
            val onLeft = (n == 0) != rtl
            // Each page reaches the spine, down the middle of the view.
            val left = slot + if (onLeft) half - widths[n] else half
            Box(left, top, widths[n], widths[n] * pair[n])
        }
    }
}

/**
 * Keeps one axis of the camera inside the content. screen = world * scale + offset.
 * Content smaller than the view is centred.
 */
fun clampAxis(offset: Float, scale: Float, start: Float, end: Float, view: Float): Float {
    val size = (end - start) * scale
    return if (size <= view) (view - size) / 2 - start * scale
    else offset.coerceIn(view - end * scale, -start * scale)
}

/**
 * Maps a point of the page as displayed (u, v are 0..1 from the top left) to PDF user space,
 * taking the crop box (x0, y0, w, h) and the page's /Rotate value into account.
 */
fun toPdfSpace(u: Float, v: Float, x0: Float, y0: Float, w: Float, h: Float, rotation: Int): Pt =
    when (((rotation % 360) + 360) % 360) {
        90 -> Pt(x0 + v * w, y0 + u * h)
        180 -> Pt(x0 + (1 - u) * w, y0 + v * h)
        270 -> Pt(x0 + (1 - v) * w, y0 + (1 - u) * h)
        else -> Pt(x0 + u * w, y0 + (1 - v) * h)
    }

/** The reverse of [toPdfSpace]: PDF user space back to (u, v) on the displayed page. */
fun fromPdfSpace(px: Float, py: Float, x0: Float, y0: Float, w: Float, h: Float, rotation: Int): Pt =
    when (((rotation % 360) + 360) % 360) {
        90 -> Pt((py - y0) / h, (px - x0) / w)
        180 -> Pt(1 - (px - x0) / w, (py - y0) / h)
        270 -> Pt(1 - (py - y0) / h, 1 - (px - x0) / w)
        else -> Pt((px - x0) / w, 1 - (py - y0) / h)
    }
