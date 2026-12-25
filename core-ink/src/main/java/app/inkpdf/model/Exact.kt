package app.inkpdf.model

import kotlin.math.abs
import kotlin.math.sqrt

/** Answers written the way a textbook would: 3/4, √2/2, 5π/6. */
object Exact {
    /** [top] over [bottom], with [negative] in front; either line may hold √ or π. */
    data class Form(val negative: Boolean, val top: String, val bottom: String?)

    fun of(v: Double): Form? {
        if (!v.isFinite() || abs(v) > 1e6 || abs(v) < 1e-9 || v == Math.floor(v)) return null
        val size = abs(v)
        val negative = v < 0
        ratio(size, 10_000)?.let { (p, q) -> return Form(negative, "$p", "$q") }
        // Multiples of π with a small bottom.
        ratio(size / Math.PI, 360)?.let { (p, q) ->
            if (p <= 10_000) return Form(negative, if (p == 1L) "π" else "${p}π", if (q == 1L) null else "$q")
        }
        // A root: the square is a simple fraction.
        ratio(size * size, 10_000)?.let { (p, q) ->
            if (p * q > 10_000_000) return null
            // √(p/q) = √(pq)/q, with squares taken out.
            var inside = p * q
            var outside = 1L
            var k = 2L
            while (k * k <= inside) {
                while (inside % (k * k) == 0L) {
                    inside /= k * k
                    outside *= k
                }
                k++
            }
            if (inside == 1L) return null
            val common = gcd(outside, q)
            val o = outside / common
            val bottom = q / common
            if (inside > 100_000 || o > 10_000 || abs(o * sqrt(inside.toDouble()) / bottom - size) > 1e-10 * maxOf(1.0, size)) return null
            return Form(negative, (if (o == 1L) "" else "$o") + "√$inside", if (bottom == 1L) null else "$bottom")
        }
        return null
    }

    private fun ratio(v: Double, most: Long): Pair<Long, Long>? {
        var x = v
        var top = 1L
        var lastTop = 0L
        var bottom = 0L
        var lastBottom = 1L
        for (step in 0 until 30) {
            val a = Math.floor(x).toLong()
            if (a > 1_000_000_000L) return null
            val nextTop = a * top + lastTop
            val nextBottom = a * bottom + lastBottom
            if (nextBottom > most) return null
            lastTop = top
            lastBottom = bottom
            top = nextTop
            bottom = nextBottom
            if (abs(top.toDouble() / bottom - v) < 1e-12 * maxOf(1.0, v)) return if (top == 0L) null else top to bottom
            val rest = x - a
            if (rest < 1e-12) return null
            x = 1 / rest
        }
        return null
    }

    private fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)

    /** The power of ten a multiple of three, as engineers write it, moved by [shift] steps. */
    fun engineering(v: Double, shift: Int = 0): String {
        if (v == 0.0 || !v.isFinite()) return Calc.format(v)
        val power = Math.floorDiv(Math.floor(Math.log10(abs(v))).toInt(), 3) * 3 + 3 * shift
        return Calc.format(v / Math.pow(10.0, power.toDouble())) + "×10^" + power
    }

    /** Degrees, minutes and seconds. */
    fun sexagesimal(v: Double): String {
        var seconds = Math.round(abs(v) * 360000) / 100.0
        val degrees = (seconds / 3600).toLong()
        seconds -= degrees * 3600
        val minutes = (seconds / 60).toLong()
        seconds -= minutes * 60
        return (if (v < 0) "-" else "") + "$degrees°$minutes′${Calc.format(Math.round(seconds * 100) / 100.0)}″"
    }
}
