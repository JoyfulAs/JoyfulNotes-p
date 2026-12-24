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
    fun slope(formula: Formula, x: Double): Double {
        val h = 1e-5 * maxOf(1.0, abs(x))
        return (value(formula, x - 2 * h) - 8 * value(formula, x - h) + 8 * value(formula, x + h) -
            value(formula, x + 2 * h)) / (12 * h)
    }

    /** The area under the curve from [a] to [b] by Simpson's rule; NaN if it has a gap there. */
    fun integral(formula: Formula, a: Double, b: Double): Double {
        val steps = 2000
        val h = (b - a) / steps
        var total = value(formula, a) + value(formula, b)
        for (i in 1 until steps) total += value(formula, a + i * h) * if (i % 2 == 1) 4 else 2
        return total * h / 3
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
}
