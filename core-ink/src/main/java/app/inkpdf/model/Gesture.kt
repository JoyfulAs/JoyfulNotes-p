package app.inkpdf.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Decides when two fingers mean zoom. Small changes in the finger distance are ignored, sudden
 * jumps are dropped, and once the fingers have travelled together it takes a clearer pinch.
 * [settled] is the travel, in pixels, after which the gesture counts as scrolling.
 */
class PinchFilter(private val settled: Float) {
    private var total = 1f
    private var travel = 0f

    var zooming = false
        private set

    /** Returns the zoom to apply for one frame. */
    fun zoom(frame: Float, pan: Float): Float {
        if (frame > 1.25f || frame < 0.8f) return 1f
        travel += abs(pan)
        if (zooming) return frame
        total *= frame
        val needed = if (travel > settled) 1.18f else 1.06f
        if (abs(ln(total)) > ln(needed)) zooming = true
        return 1f
    }

    companion object {
        /** How closely the page follows two fingers. */
        const val FOLLOW = 0.75f
    }
}

/** Evens out a hand-drawn line. [amount] is 0..100; the two ends stay where they are. */
fun smooth(points: List<Pt>, amount: Int): List<Pt> {
    val passes = (amount.coerceIn(0, 100) + 19) / 20
    if (passes == 0 || points.size < 3) return points
    var line = points
    repeat(passes) {
        line = List(line.size) { i ->
            if (i == 0 || i == line.lastIndex) {
                line[i]
            } else {
                val a = line[i - 1]
                val b = line[i]
                val c = line[i + 1]
                Pt((a.x + 2 * b.x + c.x) / 4, (a.y + 2 * b.y + c.y) / 4, (a.f + 2 * b.f + c.f) / 4)
            }
        }
    }
    return line
}

/** A ruler on the screen: its middle, its angle in radians and half its thickness, in pixels. */
data class Ruler(val x: Float, val y: Float, val angle: Float, val half: Float) {
    companion object {
        const val GRIP = 0.55f
    }

    /** How far a point is from the middle line; the sign says which side. */
    private fun across(px: Float, py: Float) = -(px - x) * sin(angle) + (py - y) * cos(angle)

    /** The edge (1 or -1) a stroke starting here should follow, or null if it starts away from the ruler. */
    fun edge(px: Float, py: Float, reach: Float): Int? {
        val d = across(px, py)
        return if (abs(d) > half + reach) null else if (d >= 0) 1 else -1
    }

    /** True in the middle of the ruler, where a finger moves it rather than drawing along it. */
    fun grips(px: Float, py: Float) = abs(across(px, py)) <= half * GRIP

    /** Turned by [by] radians about its own middle. */
    fun turned(by: Float) = copy(angle = angle + by)

    /** Settles on the nearest 15 degrees when within [within] degrees of it. */
    fun settled(within: Float = 3f): Ruler {
        val degrees = Math.toDegrees(angle.toDouble()).toFloat()
        val near = (degrees / 15).roundToInt() * 15f
        return if (abs(degrees - near) > within) this else copy(angle = Math.toRadians(near.toDouble()).toFloat())
    }

    /** The next of flat, diagonal, upright and the other diagonal. */
    fun nextPreset(): Ruler {
        val degrees = Math.toDegrees(angle.toDouble()).toFloat()
        val next = ((kotlin.math.floor(degrees / 45f + 0.01f).toInt() + 1) % 4 + 4) % 4 * 45
        return copy(angle = Math.toRadians(next.toDouble()).toFloat())
    }

    /** The angle as shown to the person, 0 to 179 degrees. */
    val degrees get() = ((Math.toDegrees(angle.toDouble()).roundToInt() % 180) + 180) % 180

    /** The nearest point on the given edge. */
    fun onEdge(px: Float, py: Float, side: Int): Pair<Float, Float> {
        val along = (px - x) * cos(angle) + (py - y) * sin(angle)
        val out = side * half
        return (x + along * cos(angle) - out * sin(angle)) to (y + along * sin(angle) + out * cos(angle))
    }

    /** Turned to point at (px, py), sticking to multiples of 45 degrees when close. */
    fun aimedAt(px: Float, py: Float): Ruler {
        val degrees = Math.toDegrees(atan2(py - y, px - x).toDouble()).toFloat()
        val near = (degrees / 15).roundToInt() * 15f
        val chosen = if (abs(degrees - near) < 3f) near else degrees
        return copy(angle = Math.toRadians(chosen.toDouble()).toFloat())
    }
}

/**
 * How fast a finger was moving when it lifted, in pixels per second. Only the last 100 ms count,
 * a finger that stopped before lifting gives zero, and the result is capped, so a small drag can
 * never throw the page far.
 */
class Flick(private val cap: Float = 3500f) {
    private val times = ArrayList<Long>()
    private val xs = ArrayList<Float>()
    private val ys = ArrayList<Float>()

    fun add(time: Long, x: Float, y: Float) {
        times += time
        xs += x
        ys += y
    }

    /** Returns (vx, vy). */
    fun velocity(lifted: Long): Pair<Float, Float> {
        if (times.size < 2 || lifted - times.last() > 80) return 0f to 0f
        var from = times.lastIndex - 1
        while (from > 0 && times.last() - times[from] < 50 && times.last() - times[from - 1] <= 100) from--
        if (times.last() - times[from] > 100) from = times.lastIndex - 1
        val dt = (times.last() - times[from]).coerceAtLeast(1) / 1000f
        var vx = (xs.last() - xs[from]) / dt
        var vy = (ys.last() - ys[from]) / dt
        val speed = kotlin.math.hypot(vx, vy)
        if (speed > cap) {
            vx *= cap / speed
            vy *= cap / speed
        }
        return vx to vy
    }
}
