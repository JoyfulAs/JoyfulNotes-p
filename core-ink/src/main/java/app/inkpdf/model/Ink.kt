package app.inkpdf.model

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * A point in page space. Both axes are fractions of the page WIDTH, so shapes never distort.
 * [f] scales the stroke width at this point (speed or pressure).
 */
data class Pt(val x: Float, val y: Float, val f: Float = 1f)

enum class Kind { PEN, HIGHLIGHT, TAPE }

/** Shape of the pen tip. BAND has flat ends and is used for highlights snapped to text. */
enum class Nib { BALL, FOUNTAIN, CALLIGRAPHY, BRUSH, PENCIL, CHISEL, BAND }

/** How the last self-test went for a strip of tape. */
const val UNTESTED = 0
const val KNEW = 1
const val MISSED = 2
const val KNEW_COLOR = 0x2E9E5B
const val MISSED_COLOR = 0xD93A3A

/** [color] is 0xRRGGBB, [width] is a fraction of the page width, [alpha] is 0..1. */
class Stroke(
    val kind: Kind,
    val color: Int,
    val width: Float,
    val alpha: Float,
    val points: List<Pt>,
    val nib: Nib = Nib.BALL,
    val grade: Int = UNTESTED,
) {
    /** The colour on screen: a tested tape turns green or red until it is cleared. */
    val paint: Int
        get() = when (grade) {
            KNEW -> KNEW_COLOR
            MISSED -> MISSED_COLOR
            else -> color
        }

    /** The space the line covers, pen width included. */
    val bounds: Area by lazy {
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        var widest = 1f
        for (p in points) {
            left = min(left, p.x)
            top = min(top, p.y)
            right = max(right, p.x)
            bottom = max(bottom, p.y)
            widest = max(widest, p.f)
        }
        // Calligraphy and chisel tips reach a little past the nominal width.
        val reach = width * widest
        Area(left - reach, top - reach, right + reach, bottom + reach)
    }

    fun withPoints(p: List<Pt>) = Stroke(kind, color, width, alpha, p, nib, grade)
    /** A colour picked by hand takes the place of a test colour. */
    fun withColor(c: Int) = Stroke(kind, c, width, alpha, points, nib)
    fun graded(g: Int) = Stroke(kind, color, width, alpha, points, nib, g)
}

fun distanceToSegment(p: Pt, a: Pt, b: Pt): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = dx * dx + dy * dy
    val t = if (len == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len).coerceIn(0f, 1f)
    return hypot(p.x - a.x - t * dx, p.y - a.y - t * dy)
}

fun Stroke.isHit(p: Pt, radius: Float): Boolean {
    if (kind == Kind.TAPE && points.size > 1) {
        val a = points.first()
        val b = points.last()
        return p.x in (min(a.x, b.x) - radius)..(max(a.x, b.x) + radius) &&
            p.y in (min(a.y, b.y) - radius)..(max(a.y, b.y) + radius)
    }
    val reach = radius + width / 2
    val b = bounds
    if (p.x < b.left - radius || p.x > b.right + radius || p.y < b.top - radius || p.y > b.bottom + radius) return false
    if (points.size == 1) return distanceToSegment(p, points[0], points[0]) <= reach
    return (1 until points.size).any { distanceToSegment(p, points[it - 1], points[it]) <= reach }
}

/** Removes every stroke the eraser touches. */
fun eraseWhole(strokes: List<Stroke>, p: Pt, radius: Float): List<Stroke> {
    if (strokes.none { it.isHit(p, radius) }) return strokes
    return strokes.filterNot { it.isHit(p, radius) }
}

/** Removes only the touched parts, splitting strokes where needed. Tape comes off whole. */
fun erasePart(strokes: List<Stroke>, p: Pt, radius: Float): List<Stroke> {
    if (strokes.none { it.isHit(p, radius) }) return strokes
    return strokes.flatMap { s ->
        if (!s.isHit(p, radius)) return@flatMap listOf(s)
        if (s.kind == Kind.TAPE) return@flatMap emptyList()
        val reach = radius + s.width / 2
        val pieces = mutableListOf<Stroke>()
        var run = mutableListOf<Pt>()
        fun flush() {
            if (run.size > 1) pieces += s.withPoints(run)
            run = mutableListOf()
        }
        for (q in densify(s.points, radius / 3)) {
            if (hypot(q.x - p.x, q.y - p.y) <= reach) flush() else run += q
        }
        flush()
        pieces
    }
}

/** Adds points so that no two neighbours are further apart than [step]. */
fun densify(points: List<Pt>, step: Float): List<Pt> {
    if (points.size < 2 || step <= 0f) return points
    val out = ArrayList<Pt>(points.size)
    out += points[0]
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val n = ceil(hypot(b.x - a.x, b.y - a.y) / step).toInt().coerceIn(1, 2000)
        for (k in 1..n) {
            val t = k.toFloat() / n
            out += Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.f + (b.f - a.f) * t)
        }
    }
    return out
}
