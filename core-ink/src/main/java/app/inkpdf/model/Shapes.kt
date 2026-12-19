package app.inkpdf.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private fun gap(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

/** Start to end, snapped level or upright when it is already nearly so. */
fun straighten(points: List<Pt>): List<Pt> {
    val a = points.first()
    var b = points.last()
    val degrees = atan2(abs(b.y - a.y), abs(b.x - a.x)) * 180 / PI
    if (degrees < 5) b = Pt(b.x, a.y) else if (degrees > 85) b = Pt(a.x, b.y)
    return listOf(Pt(a.x, a.y), Pt(b.x, b.y))
}

/** Douglas-Peucker: the corners of a hand-drawn path. */
fun simplify(points: List<Pt>, tolerance: Float): List<Pt> {
    if (points.size < 3) return points
    var far = 0
    var best = 0f
    for (i in 1 until points.lastIndex) {
        val d = distanceToSegment(points[i], points.first(), points.last())
        if (d > best) {
            best = d
            far = i
        }
    }
    if (best <= tolerance) return listOf(points.first(), points.last())
    return simplify(points.subList(0, far + 1), tolerance).dropLast(1) +
        simplify(points.subList(far, points.size), tolerance)
}

/** A clean line, triangle, rectangle or ellipse for a rough drawing, or null to keep it as drawn. */
fun recognize(points: List<Pt>): List<Pt>? {
    if (points.size < 3) return null
    val left = points.minOf { it.x }
    val right = points.maxOf { it.x }
    val top = points.minOf { it.y }
    val bottom = points.maxOf { it.y }
    val size = hypot(right - left, bottom - top)
    if (size < 0.02f) return null
    val closed = gap(points.first(), points.last()) < size * 0.2f
    if (!closed) {
        val straight = points.all { distanceToSegment(it, points.first(), points.last()) < size * 0.07f }
        return if (straight) straighten(points) else null
    }
    // Start the loop at the point furthest from the centre, which is a corner if there are any.
    val cx = (left + right) / 2
    val cy = (top + bottom) / 2
    val start = points.indices.maxByOrNull { hypot(points[it].x - cx, points[it].y - cy) }!!
    val loop = points.drop(start) + points.take(start)
    val half = loop.size / 2
    val corners = (simplify(loop.subList(0, half + 1), size * 0.09f).dropLast(1) +
        simplify(loop.subList(half, loop.size) + loop.first(), size * 0.09f).dropLast(1))
        .map { Pt(it.x, it.y) }
    return when (corners.size) {
        3 -> corners + corners.first()
        4 -> listOf(Pt(left, top), Pt(right, top), Pt(right, bottom), Pt(left, bottom), Pt(left, top))
        else -> {
            val rx = (right - left) / 2
            val ry = (bottom - top) / 2
            List(49) { Pt(cx + rx * cos(it * PI / 24).toFloat(), cy + ry * sin(it * PI / 24).toFloat()) }
        }
    }
}
