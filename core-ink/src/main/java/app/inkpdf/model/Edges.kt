package app.inkpdf.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private typealias Point = Pair<Float, Float>

/**
 * The thin edges of a picture, and the four-sided shapes their straight lines can make. This finds
 * a sheet on a light table, where brightness alone cannot tell the two apart.
 */
internal class Edges private constructor(
    private val width: Int,
    private val height: Int,
    /** For each pixel on an edge, the direction across it in degrees (0..179); otherwise -1. */
    private val angle: IntArray,
    val strong: BooleanArray,
) {
    /** A straight line: all points with x·cos(theta) + y·sin(theta) = rho. */
    private class Line(val theta: Int, val rho: Int)

    private fun lines(): List<Line> {
        val reach = hypot(width.toFloat(), height.toFloat()).toInt() + 1
        val span = reach * 2 + 1
        val votes = IntArray(180 * span)
        val cosines = FloatArray(180) { cos(it * Math.PI / 180).toFloat() }
        val sines = FloatArray(180) { sin(it * Math.PI / 180).toFloat() }
        for (i in angle.indices) {
            if (angle[i] < 0) continue
            for (turn in -4..4) {
                val t = (angle[i] + turn + 180) % 180
                val rho = (i % width * cosines[t] + i / width * sines[t]).roundToInt()
                votes[t * span + rho + reach]++
            }
        }
        val least = minOf(width, height) / 8
        val found = ArrayList<Line>()
        for (at in votes.indices.filter { votes[it] > least }.sortedByDescending { votes[it] }) {
            val line = Line(at / span, at % span - reach)
            val repeated = found.any {
                val turned = abs(it.theta - line.theta)
                // 0 and 180 degrees are the same direction with the distance negated.
                if (turned <= 90) turned <= 10 && abs(it.rho - line.rho) <= 8
                else 180 - turned <= 10 && abs(it.rho + line.rho) <= 8
            }
            if (!repeated) found.add(line)
            if (found.size == 18) break
        }
        return found
    }

    private fun meet(a: Line, b: Line): Point? {
        val ta = a.theta * Math.PI / 180
        val tb = b.theta * Math.PI / 180
        val d = sin(tb - ta)
        if (abs(d) < 0.4) return null
        return ((a.rho * sin(tb) - b.rho * sin(ta)) / d).toFloat() to ((b.rho * cos(ta) - a.rho * cos(tb)) / d).toFloat()
    }

    /** Every believable shape made of two more-or-less level lines and two upright ones. */
    fun outlines(): List<List<Point>> {
        val all = lines()
        val (level, upright) = all.partition { it.theta in 45..135 }
        val out = ArrayList<List<Point>>()
        for (i in level.indices) for (j in i + 1 until level.size) {
            for (k in upright.indices) for (m in k + 1 until upright.size) {
                val y = { line: Line -> (line.rho - width / 2f * cos(line.theta * Math.PI / 180)) / sin(line.theta * Math.PI / 180) }
                val x = { line: Line -> (line.rho - height / 2f * sin(line.theta * Math.PI / 180)) / cos(line.theta * Math.PI / 180) }
                val (top, bottom) = if (y(level[i]) < y(level[j])) level[i] to level[j] else level[j] to level[i]
                val (left, right) = if (x(upright[k]) < x(upright[m])) upright[k] to upright[m] else upright[m] to upright[k]
                val corners = listOfNotNull(meet(top, left), meet(top, right), meet(bottom, right), meet(bottom, left))
                if (corners.size == 4) out.add(corners)
            }
        }
        return out
    }

    /**
     * How much [quad] looks like a sheet: its sides lie on edges, it is brighter inside than out
     * (which a frame printed on a page is not), and it is large. Null when it is not believable.
     */
    fun score(quad: List<Point>, light: IntArray): Float? {
        val slackX = width * 0.03f
        val slackY = height * 0.03f
        if (quad.any { it.first < -slackX || it.first > width + slackX || it.second < -slackY || it.second > height + slackY }) return null
        var twice = 0f
        for (i in 0..3) {
            val (ax, ay) = quad[i]
            val (bx, by) = quad[(i + 1) % 4]
            twice += ax * by - bx * ay
            val (cx, cy) = quad[(i + 2) % 4]
            val ux = ax - bx
            val uy = ay - by
            val vx = cx - bx
            val vy = cy - by
            val corner = (ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy) + 0.001f)
            if (abs(corner) > 0.66f) return null // sharper than 49 or wider than 131 degrees
        }
        val share = abs(twice) / 2 / ((width - 1f) * (height - 1f))
        if (share < 0.18f || share > 0.97f) return null
        val middleX = quad.sumOf { it.first.toDouble() }.toFloat() / 4
        val middleY = quad.sumOf { it.second.toDouble() }.toFloat() / 4

        var total = 0f
        var weakest = 1f
        var brighter = 0
        for (side in 0..3) {
            val (ax, ay) = quad[side]
            val (bx, by) = quad[(side + 1) % 4]
            val length = hypot(bx - ax, by - ay)
            if (length < 8) return null
            var nx = -(by - ay) / length
            var ny = (bx - ax) / length
            val mx = (ax + bx) / 2
            val my = (ay + by) / 2
            if (nx * (middleX - mx) + ny * (middleY - my) < 0) {
                nx = -nx
                ny = -ny
            }
            val across = ((atan2(ny, nx) * 180 / Math.PI).roundToInt() + 360) % 180
            var on = 0
            for (step in 1..30) {
                val x = ax + (bx - ax) * step / 31
                val y = ay + (by - ay) * step / 31
                fun at(dx: Float, dy: Float) =
                    (y + dy).roundToInt().coerceIn(0, height - 1) * width + (x + dx).roundToInt().coerceIn(0, width - 1)
                val hit = (-2..2).any { d ->
                    val found = angle[at(nx * d, ny * d)]
                    found >= 0 && minOf(abs(found - across), 180 - abs(found - across)) <= 20
                }
                if (hit) on++
                if (light[at(nx * 5, ny * 5)] - light[at(-nx * 5, -ny * 5)] >= 8) brighter++
            }
            val support = on / 30f
            total += support
            if (support < weakest) weakest = support
        }
        val mean = total / 4
        if (mean < 0.5f || weakest < 0.2f) return null
        return mean * mean * (0.3f + weakest) * (0.25f + 0.75f * brighter / 120f) * sqrt(share)
    }

    companion object {
        fun of(channels: List<IntArray>, width: Int, height: Int): Edges {
            val total = width * height
            val size = IntArray(total)
            val angle = IntArray(total) { -1 }
            val across = IntArray(total)
            for (y in 1 until height - 1) for (x in 1 until width - 1) {
                val i = y * width + x
                // The colour that changes most: white paper on a tan table differs chiefly in blue.
                for (v in channels) {
                    val gx = v[i - width + 1] + 2 * v[i + 1] + v[i + width + 1] - v[i - width - 1] - 2 * v[i - 1] - v[i + width - 1]
                    val gy = v[i + width - 1] + 2 * v[i + width] + v[i + width + 1] - v[i - width - 1] - 2 * v[i - width] - v[i - width + 1]
                    val g = abs(gx) + abs(gy)
                    if (g > size[i]) {
                        size[i] = g
                        across[i] = ((atan2(gy.toDouble(), gx.toDouble()) * 180 / Math.PI).roundToInt() + 360) % 180
                    }
                }
            }
            // Faint edges count in a soft picture; in a busy one only the clearer ones do.
            val sorted = size.copyOf().also { it.sort() }
            val least = sorted[(total * 0.88f).toInt()].coerceIn(24, 80)
            for (y in 1 until height - 1) for (x in 1 until width - 1) {
                val i = y * width + x
                if (size[i] < least) continue
                val step = when (across[i]) {
                    in 23..67 -> width + 1
                    in 68..112 -> width
                    in 113..157 -> width - 1
                    else -> 1
                }
                // Keep only the crest of each edge.
                if (size[i] >= size[i - step] && size[i] >= size[i + step]) angle[i] = across[i]
            }
            return Edges(width, height, angle, BooleanArray(total) { size[it] > 160 })
        }
    }
}
