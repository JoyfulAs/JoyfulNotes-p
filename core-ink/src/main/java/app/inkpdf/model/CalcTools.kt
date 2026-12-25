package app.inkpdf.model

import kotlin.math.abs
import kotlin.math.sqrt

/** Equations, calculus, matrices and statistics for the calculator. */
object CalcTools {
    /**
     * The roots of a polynomial given from its highest power down, so [1, -3, 2] is x² - 3x + 2.
     * Null when every number is zero or only the constant is left.
     */
    fun roots(coefficients: List<Double>): List<Complex>? {
        val c = coefficients.dropWhile { it == 0.0 }
        val degree = c.size - 1
        if (degree < 1) return null
        if (degree == 1) return listOf(Complex(-c[1] / c[0]))
        if (degree == 2) {
            val (a, b, k) = c
            val d = b * b - 4 * a * k
            if (d < 0) {
                val re = 0.0 - b / (2 * a)
                val im = sqrt(-d) / (2 * abs(a))
                return listOf(Complex(re, im), Complex(re, -im))
            }
            // Written so that nearly equal numbers are never subtracted.
            val q = -(b + Math.copySign(sqrt(d), b)) / 2
            if (q == 0.0) return listOf(Complex(0.0), Complex(0.0))
            return listOf(Complex(q / a), Complex(k / q)).sortedByDescending { it.re }
        }
        // Higher powers: move all the guesses together until they settle (Durand–Kerner).
        val monic = c.map { it / c[0] }
        var guess = List(degree) { k ->
            var made = Complex.ONE
            repeat(k + 1) { made *= Complex(0.4, 0.9) }
            made
        }
        fun value(z: Complex) = monic.fold(Complex(0.0)) { total, k -> total * z + Complex(k) }
        repeat(500) {
            guess = guess.mapIndexed { i, z ->
                var bottom = Complex.ONE
                guess.forEachIndexed { j, other -> if (i != j) bottom *= z - other }
                if (bottom.modulus == 0.0) z + Complex(1e-6, 1e-6) else z - value(z) / bottom
            }
        }
        return guess.map { z ->
            val scale = maxOf(1.0, z.modulus)
            var re = z.re
            var im = if (abs(z.im) < 1e-6 * scale) 0.0 else z.im
            if (abs(re) < 1e-9 * scale) re = 0.0
            val whole = Math.rint(re)
            if (im == 0.0 && abs(re - whole) < 1e-4 && value(Complex(whole)).modulus < 1e-9) re = whole
            if (abs(im) < 1e-9 * scale) im = 0.0
            Complex(re, im)
        }.sortedWith(compareByDescending<Complex> { it.isReal }.thenByDescending { it.re }.thenByDescending { it.im })
    }

    /** Where a polynomial is above zero and where below, as intervals of x such as "x < 1, x > 2". */
    fun signs(coefficients: List<Double>): Pair<String, String>? {
        val c = coefficients.dropWhile { it == 0.0 }
        val all = roots(c) ?: return null
        val cuts = ArrayList<Double>()
        all.filter { it.isReal }.map { it.re }.sorted().forEach { if (cuts.none { k -> abs(k - it) < 1e-6 }) cuts.add(it) }
        fun value(x: Double) = c.fold(0.0) { total, k -> total * x + k }
        val above = ArrayList<String>()
        val below = ArrayList<String>()
        for (i in 0..cuts.size) {
            val low = cuts.getOrNull(i - 1)
            val high = cuts.getOrNull(i)
            val probe = when {
                low == null && high == null -> 0.0
                low == null -> high!! - 1
                high == null -> low + 1
                else -> (low + high) / 2
            }
            val name = when {
                low == null && high == null -> "x ∈ ℝ"
                low == null -> "x < ${Calc.format(high!!)}"
                high == null -> "x > ${Calc.format(low)}"
                else -> "${Calc.format(low)} < x < ${Calc.format(high)}"
            }
            if (value(probe) > 0) above.add(name) else below.add(name)
        }
        return above.joinToString().ifEmpty { "∅" } to below.joinToString().ifEmpty { "∅" }
    }

    /** Solves equations given as rows of coefficients followed by the answer; null without one solution. */
    fun solve(rows: List<List<Double>>): List<Double>? {
        val n = rows.size
        val m = rows.map { it.toDoubleArray() }.toMutableList()
        for (col in 0 until n) {
            val pivot = (col until n).maxBy { abs(m[it][col]) }
            if (abs(m[pivot][col]) < 1e-10) return null
            m[col] = m[pivot].also { m[pivot] = m[col] }
            for (r in 0 until n) {
                if (r == col) continue
                val k = m[r][col] / m[col][col]
                for (i in col..n) m[r][i] -= k * m[col][i]
            }
        }
        return List(n) { m[it][n] / m[it][it] }
    }

    fun determinant(a: List<List<Double>>): Double = when (a.size) {
        1 -> a[0][0]
        2 -> a[0][0] * a[1][1] - a[0][1] * a[1][0]
        else -> a[0].indices.sumOf { col ->
            val smaller = a.drop(1).map { row -> row.filterIndexed { i, _ -> i != col } }
            (if (col % 2 == 0) 1 else -1) * a[0][col] * determinant(smaller)
        }
    }

    fun transpose(a: List<List<Double>>) = a[0].indices.map { col -> a.map { it[col] } }

    fun add(a: List<List<Double>>, b: List<List<Double>>, times: Double = 1.0) =
        a.indices.map { r -> a[r].indices.map { c -> a[r][c] + times * b[r][c] } }

    fun multiply(a: List<List<Double>>, b: List<List<Double>>) =
        a.map { row -> b[0].indices.map { c -> row.indices.sumOf { row[it] * b[it][c] } } }

    /** Null when the determinant is zero. */
    fun inverse(a: List<List<Double>>): List<List<Double>>? {
        val n = a.size
        val columns = (0 until n).map { c -> solve(a.mapIndexed { r, row -> row + if (r == c) 1.0 else 0.0 }) ?: return null }
        return transpose(columns)
    }

    fun dot(a: List<Double>, b: List<Double>) = a.indices.sumOf { a[it] * b[it] }

    fun cross(a: List<Double>, b: List<Double>) = listOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0],
    )

    /** A real value of [formula] at [x], or NaN where it has none. */
    fun value(formula: Formula, x: Double): Double = try {
        val z = formula.at(Values(x = x))
        if (z.isFinite && abs(z.im) < 1e-9 * maxOf(1.0, abs(z.re))) z.re else Double.NaN
    } catch (e: CalcError) {
        Double.NaN
    }

    /** The slope of the curve at [x], in the units of x. */
    fun slope(formula: Formula, x: Double): Double = slope({ value(formula, it) }, x)

    fun slope(f: (Double) -> Double, x: Double): Double {
        val h = 1e-4 * maxOf(1.0, abs(x))
        return (f(x - 2 * h) - 8 * f(x - h) + 8 * f(x + h) - f(x + 2 * h)) / (12 * h)
    }

    /** The area under the curve from [a] to [b] by Simpson's rule; NaN if it has a gap there. */
    fun integral(formula: Formula, a: Double, b: Double): Double = integral({ value(formula, it) }, a, b)

    fun integral(f: (Double) -> Double, a: Double, b: Double): Double {
        val steps = 2000
        val h = (b - a) / steps
        var total = f(a) + f(b)
        for (i in 1 until steps) total += f(a + i * h) * if (i % 2 == 1) 4 else 2
        return total * h / 3
    }

    /** What [f] closes in on at [a], from both sides; NaN when the two disagree or nothing settles. */
    fun limit(f: (Double) -> Double, a: Double): Double {
        fun toward(point: (Int) -> Double): Double {
            var last = Double.NaN
            var best = Double.NaN
            var gap = Double.MAX_VALUE
            for (k in 2..9) {
                val v = f(point(k))
                if (!v.isFinite()) continue
                // The nearest pair wins: going further only adds rounding noise.
                if (!last.isNaN() && abs(v - last) < gap) {
                    gap = abs(v - last)
                    best = v
                }
                last = v
            }
            return if (gap <= 1e-4 * maxOf(1.0, abs(best))) best else Double.NaN
        }
        val made = if (abs(a) >= Calc.INFINITE) toward { Math.copySign(Math.pow(10.0, it.toDouble()), a) }
        else {
            val h = maxOf(1.0, abs(a))
            val above = toward { a + h * Math.pow(10.0, -it.toDouble()) }
            val below = toward { a - h * Math.pow(10.0, -it.toDouble()) }
            if (abs(above - below) <= 1e-3 * maxOf(1.0, abs(above))) (above + below) / 2 else Double.NaN
        }
        // Tidies what is plainly a whole number or a simple fraction.
        val near = Math.rint(made * 10000) / 10000
        return if (abs(near - made) < 2e-6 * maxOf(1.0, abs(made))) near else made
    }

    /** The prime factors of a whole number above one, as 2²×3; null for anything else. */
    fun factors(v: Double): String? {
        if (v < 2 || v > 1e12 || v != Math.floor(v)) return null
        var n = v.toLong()
        val parts = ArrayList<String>()
        var p = 2L
        while (n > 1) {
            if (p * p > n) p = n
            var times = 0
            while (n % p == 0L) {
                n /= p
                times++
            }
            if (times > 0) parts.add(if (times == 1) "$p" else "$p^$times")
            p++
        }
        return parts.joinToString("×")
    }

    /** Chance of at most [x] in a normal distribution with mean [mean] and deviation [sd]. */
    fun normal(x: Double, mean: Double, sd: Double): Double {
        if (sd <= 0) return Double.NaN
        val z = (x - mean) / sd
        if (z < -8) return 0.0
        if (z > 8) return 1.0
        return 0.5 + integral({ kotlin.math.exp(-it * it / 2) }, 0.0, z) / sqrt(2 * Math.PI)
    }

    /** Chance of exactly [k] successes in [n] tries, each with chance [p]. */
    fun binomial(k: Int, n: Int, p: Double): Double {
        if (k < 0 || k > n || n > 100_000 || p < 0 || p > 1) return Double.NaN
        if (p == 0.0) return if (k == 0) 1.0 else 0.0
        if (p == 1.0) return if (k == n) 1.0 else 0.0
        var log = k * kotlin.math.ln(p) + (n - k) * kotlin.math.ln(1 - p)
        for (i in 1..k) log += kotlin.math.ln((n - k + i).toDouble() / i)
        return kotlin.math.exp(log)
    }

    /** Chance of exactly [k] events when [mean] are expected. */
    fun poisson(k: Int, mean: Double): Double {
        if (k < 0 || k > 100_000 || mean <= 0) return Double.NaN
        var log = k * kotlin.math.ln(mean) - mean
        for (i in 2..k) log -= kotlin.math.ln(i.toDouble())
        return kotlin.math.exp(log)
    }

    data class Stats(
        val count: Int, val sum: Double, val squares: Double, val mean: Double, val median: Double,
        val lowest: Double, val highest: Double,
        /** Of the whole population, and estimated from a sample (null for a single number). */
        val spread: Double, val sampleSpread: Double?,
    )

    fun stats(data: List<Double>): Stats? {
        if (data.isEmpty()) return null
        val n = data.size
        val sorted = data.sorted()
        val mean = data.sum() / n
        val away = data.sumOf { (it - mean) * (it - mean) }
        return Stats(
            n, data.sum(), data.sumOf { it * it }, mean,
            (sorted[(n - 1) / 2] + sorted[n / 2]) / 2, sorted.first(), sorted.last(),
            sqrt(away / n), if (n > 1) sqrt(away / (n - 1)) else null,
        )
    }

    /** The best straight line y = a + bx, and how closely the points follow it (r). */
    data class Line(val a: Double, val b: Double, val r: Double)

    fun regression(x: List<Double>, y: List<Double>): Line? {
        if (x.size != y.size || x.size < 2) return null
        val mx = x.sum() / x.size
        val my = y.sum() / y.size
        val xx = x.sumOf { (it - mx) * (it - mx) }
        val yy = y.sumOf { (it - my) * (it - my) }
        val xy = x.indices.sumOf { (x[it] - mx) * (y[it] - my) }
        if (xx == 0.0) return null
        val b = xy / xx
        return Line(my - b * mx, b, if (yy == 0.0) 0.0 else xy / sqrt(xx * yy))
    }

    /** Where the curve meets zero between [a] and [b]: sign changes, narrowed down by halving. */
    fun zeros(formula: Formula, a: Double, b: Double, most: Int = 12): List<Double> = zeros({ value(formula, it) }, a, b, most)

    fun zeros(f: (Double) -> Double, a: Double, b: Double, most: Int = 12): List<Double> {
        val steps = 2000
        val h = (b - a) / steps
        val found = ArrayList<Double>()
        fun keep(x: Double) {
            val clean = if (abs(x) < 1e-9) 0.0 else x
            if (found.none { abs(it - clean) < abs(h) }) found.add(clean)
        }
        var x = a
        var y = f(x)
        for (i in 1..steps) {
            if (found.size >= most) break
            val next = a + i * h
            val value = f(next)
            if (y == 0.0) keep(x)
            else if (value != 0.0 && y * value < 0) {
                var low = x
                var high = next
                repeat(60) {
                    val middle = (low + high) / 2
                    if (f(low) * f(middle) <= 0) high = middle else low = middle
                }
                // A sign change across a break, as in 1/x, is not a meeting with zero.
                val at = (low + high) / 2
                if (abs(f(at)) < 1e-6) keep(at)
            }
            x = next
            y = value
        }
        if (y == 0.0 && found.size < most) keep(x)
        return found
    }

    /** A unit is worth [size] of its kind's base unit, counted from [zero] (only temperature needs it). */
    data class Measure(val name: String, val size: Double, val zero: Double = 0.0)

    val MEASURES: Map<String, List<Measure>> = mapOf(
        "length" to listOf(
            Measure("m", 1.0), Measure("km", 1000.0), Measure("cm", 0.01), Measure("mm", 0.001),
            Measure("µm", 1e-6), Measure("nm", 1e-9), Measure("in", 0.0254), Measure("ft", 0.3048), Measure("mi", 1609.344),
        ),
        "mass" to listOf(
            Measure("kg", 1.0), Measure("g", 0.001), Measure("mg", 1e-6), Measure("t", 1000.0),
            Measure("lb", 0.45359237), Measure("u", 1.66053906660e-27),
        ),
        "time" to listOf(Measure("s", 1.0), Measure("ms", 0.001), Measure("min", 60.0), Measure("h", 3600.0), Measure("day", 86400.0)),
        "temperature" to listOf(Measure("K", 1.0), Measure("°C", 1.0, 273.15), Measure("°F", 5.0 / 9, 459.67)),
        "speed" to listOf(Measure("m/s", 1.0), Measure("km/h", 1 / 3.6), Measure("mph", 0.44704)),
        "area" to listOf(Measure("m²", 1.0), Measure("cm²", 1e-4), Measure("mm²", 1e-6), Measure("km²", 1e6)),
        "volume" to listOf(Measure("m³", 1.0), Measure("L", 0.001), Measure("mL", 1e-6), Measure("cm³", 1e-6)),
        "energy" to listOf(
            Measure("J", 1.0), Measure("kJ", 1000.0), Measure("cal", 4.184), Measure("kWh", 3.6e6),
            Measure("eV", 1.602176634e-19),
        ),
        "pressure" to listOf(Measure("Pa", 1.0), Measure("kPa", 1000.0), Measure("atm", 101325.0), Measure("mmHg", 133.322387415), Measure("bar", 1e5)),
        "angle" to listOf(Measure("rad", 1.0), Measure("°", Math.PI / 180), Measure("grad", Math.PI / 200), Measure("turn", 2 * Math.PI)),
    )

    /** For temperature [zero] is added before scaling: °F is (F + 459.67) × 5/9 kelvin. */
    fun convert(value: Double, from: Measure, to: Measure): Double = (value + from.zero) * from.size / to.size - to.zero
}
