package app.inkpdf.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/** A complex number. Most answers have no imaginary part and are shown as ordinary numbers. */
data class Complex(val re: Double, val im: Double = 0.0) {
    val isReal get() = im == 0.0
    val isFinite get() = re.isFinite() && im.isFinite()
    val modulus get() = hypot(re, im)

    operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
    operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
    // Taken from zero, because a minus zero would send sqrt(-4) to the wrong side.
    operator fun unaryMinus() = Complex(0.0 - re, 0.0 - im)
    operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)
    operator fun div(o: Complex): Complex {
        if (o.re == 0.0 && o.im == 0.0) throw CalcError(CalcError.Kind.DIVIDE_BY_ZERO)
        if (isReal && o.isReal) return Complex(re / o.re)
        val d = o.re * o.re + o.im * o.im
        return Complex((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d)
    }

    companion object {
        val I = Complex(0.0, 1.0)
        val ONE = Complex(1.0)
    }
}

/** Why something could not be worked out. */
class CalcError(val kind: Kind) : Exception(kind.name) {
    enum class Kind { SYNTAX, DIVIDE_BY_ZERO, MATH }
}

/** The unit angles are given and returned in; [perTurn] of them make a full circle. */
enum class AngleUnit(val perTurn: Double) { DEG(360.0), RAD(2 * Math.PI), GRAD(400.0) }

/** What the letters in an expression stand for while it is worked out. */
data class Values(
    val x: Double = 0.0, val answer: Complex = Complex(0.0), val memory: Complex = Complex(0.0),
    /** The stored letters A to F, y and t; and x when an expression is not being worked over x. */
    val letters: Map<String, Complex> = emptyMap(),
    val before: Complex = Complex(0.0),
    /** True while a graph, sum or integral is running x through its values. */
    val running: Boolean = false,
) {
    fun at(x: Double) = copy(x = x, running = true)
}

/** An expression that has been read and can be worked out again and again, as a graph needs. */
fun interface Formula {
    fun at(values: Values): Complex
}

/**
 * Reads school mathematics as it is written: 2π, 3(x+1), -2^2 = -4, 5!, 20%. Brackets left open at the
 * end are closed. The functions it knows are listed in [call].
 */
object Calc {
    fun parse(text: String, unit: AngleUnit = AngleUnit.DEG): Formula {
        val reader = Reader(tokens(text), unit)
        val formula = reader.sum()
        if (!reader.done()) throw CalcError(CalcError.Kind.SYNTAX)
        return formula
    }

    fun evaluate(text: String, unit: AngleUnit = AngleUnit.DEG, values: Values = Values()): Complex =
        tidy(parse(text, unit).at(values))

    /** Removes the dust left by rounding, so sin(180) is 0, and refuses what has no value. */
    fun tidy(z: Complex): Complex {
        if (!z.isFinite) throw CalcError(CalcError.Kind.MATH)
        val scale = maxOf(1.0, z.modulus)
        fun clean(v: Double) = if (abs(v) < 1e-12 * scale) 0.0 else v
        return Complex(clean(z.re), clean(z.im))
    }

    private val NAMES = listOf(
        "asinh", "acosh", "atanh", "asin", "acos", "atan", "sinh", "cosh", "tanh", "sin", "cos", "tan",
        "logb", "log", "ln", "sqrt", "cbrt", "root", "abs", "exp", "arg", "conj", "nCr", "nPr", "gcd", "lcm",
        "acot", "cot", "floor", "ceil", "diff", "int", "sum", "prod", "lim", "mod", "RanInt", "Ran#",
        "PreAns", "Ans", "pi", "inf", "M", "e", "i", "x", "y", "t", "A", "B", "C", "D", "E", "F",
    )

    private fun tokens(text: String): List<String> {
        val s = text.replace('×', '*').replace('÷', '/').replace('−', '-').replace("π", "pi")
            .replace("√", "sqrt").replace("∛", "cbrt").replace("∞", "inf").replace('٫', '.').replace('،', ',')
            // An Arabic keyboard may type its own digits.
            .map { if (it in '٠'..'٩' || it in '۰'..'۹') Character.getNumericValue(it).digitToChar() else it }
            .joinToString("")
        val out = ArrayList<String>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    var j = i
                    while (j < s.length && (s[j].isDigit() || s[j] == '.')) j++
                    // 2E5 is a power of ten; a lone E is not a number.
                    if (j < s.length && s[j] == 'E') {
                        var k = j + 1
                        if (k < s.length && (s[k] == '+' || s[k] == '-')) k++
                        if (k < s.length && s[k].isDigit()) {
                            while (k < s.length && s[k].isDigit()) k++
                            j = k
                        }
                    }
                    out += s.substring(i, j)
                    i = j
                }
                c in "+-*/^!%(),∠°′″" -> {
                    out += c.toString()
                    i++
                }
                else -> {
                    val name = NAMES.firstOrNull { s.startsWith(it, i) } ?: throw CalcError(CalcError.Kind.SYNTAX)
                    out += name
                    i += name.length
                }
            }
        }
        return out
    }

    private class Reader(private val tokens: List<String>, private val unit: AngleUnit) {
        private var at = 0
        private var depth = 0

        fun done() = at >= tokens.size
        private fun peek() = tokens.getOrNull(at)
        private fun take(token: String): Boolean {
            if (peek() != token) return false
            at++
            return true
        }

        fun sum(): Formula {
            var left = product()
            while (true) {
                val a = left
                left = when {
                    take("+") -> product().let { b -> Formula { a.at(it) + b.at(it) } }
                    take("-") -> product().let { b -> Formula { a.at(it) - b.at(it) } }
                    else -> return left
                }
            }
        }

        private fun product(): Formula {
            var left = signed()
            while (true) {
                val a = left
                left = when {
                    take("*") -> signed().let { b -> Formula { a.at(it) * b.at(it) } }
                    take("/") -> signed().let { b -> Formula { a.at(it) / b.at(it) } }
                    take("mod") -> signed().let { b -> Formula { remainder(a.at(it), b.at(it)) } }
                    // Written between its two numbers, as in 5C2; with a bracket it is read as a function.
                    (peek() == "nCr" || peek() == "nPr") && tokens.getOrNull(at + 1) != "(" -> {
                        val name = tokens[at++]
                        val b = signed()
                        Formula {
                            val n = whole(a.at(it), 0, 1_000_000)
                            val r = whole(b.at(it), 0, 1_000_000)
                            Complex(if (name == "nCr") choose(n, r) else arrange(n, r))
                        }
                    }
                    // Side by side means times: 2π, 3(4), (1+x)(1-x).
                    startsValue(peek()) -> signed().let { b -> Formula { a.at(it) * b.at(it) } }
                    else -> return left
                }
            }
        }

        private fun startsValue(t: String?) = t != null && (t == "(" || t.first().isLetterOrDigit() || t.first() == '.')

        private fun signed(): Formula {
            // Guards against a very long run of brackets or signs.
            if (++depth > 200) throw CalcError(CalcError.Kind.SYNTAX)
            val made = when {
                take("-") -> signed().let { a -> Formula { -a.at(it) } }
                take("+") -> signed()
                else -> powered()
            }
            depth--
            return made
        }

        private fun powered(): Formula {
            val base = followed()
            if (take("∠")) {
                val angle = signed()
                return Formula {
                    val r = toRadians(angle.at(it)).re
                    base.at(it) * Complex(cos(r), sin(r))
                }
            }
            if (!take("^")) return base
            val exponent = signed()
            return Formula { power(base.at(it), exponent.at(it)) }
        }

        private fun followed(): Formula {
            var value = primary()
            while (true) {
                val a = value
                value = when {
                    // Degrees, then optionally minutes and seconds.
                    take("°") -> {
                        var made = a
                        for ((mark, part) in listOf("′" to 60.0, "″" to 3600.0)) {
                            val t = peek() ?: break
                            if (!t.first().isDigit() || tokens.getOrNull(at + 1) != mark) continue
                            at += 2
                            val more = t.toDouble() / part
                            val so = made
                            made = Formula { so.at(it) + Complex(more) }
                        }
                        made
                    }
                    take("!") -> Formula { Complex(factorial(a.at(it))) }
                    take("%") -> Formula { a.at(it) * Complex(0.01) }
                    else -> return value
                }
            }
        }

        private fun primary(): Formula {
            val token = peek() ?: throw CalcError(CalcError.Kind.SYNTAX)
            at++
            if (token.first().isDigit() || token.first() == '.') {
                val number = token.toDoubleOrNull() ?: throw CalcError(CalcError.Kind.SYNTAX)
                return Formula { Complex(number) }
            }
            return when (token) {
                "(" -> sum().also { close() }
                "pi" -> Formula { Complex(Math.PI) }
                "e" -> Formula { Complex(Math.E) }
                "i" -> Formula { Complex.I }
                "x" -> Formula { if (it.running) Complex(it.x) else it.letters["x"] ?: Complex(it.x) }
                "y", "t", "A", "B", "C", "D", "E", "F" -> Formula { it.letters[token] ?: Complex(0.0) }
                "PreAns" -> Formula { it.before }
                "Ran#" -> Formula { Complex(Math.floor(Math.random() * 1000) / 1000) }
                "inf" -> Formula { Complex(INFINITE) }
                "Ans" -> Formula { it.answer }
                "M" -> Formula { it.memory }
                else -> {
                    if (!token.first().isLetter() || !take("(")) throw CalcError(CalcError.Kind.SYNTAX)
                    val inputs = ArrayList<Formula>()
                    do inputs.add(sum()) while (take(","))
                    close()
                    val wanted = when (token) {
                        in TWO -> 2
                        in THREE -> 3
                        else -> 1
                    }
                    if (inputs.size != wanted) throw CalcError(CalcError.Kind.SYNTAX)
                    when (token) {
                        // These run x through values, so their first part is kept as a formula.
                        "diff", "int", "sum", "prod", "lim" -> Formula { values -> over(token, inputs, values) }
                        else -> Formula { values -> call(token, inputs.map { it.at(values) }) }
                    }
                }
            }
        }

        private fun close() {
            if (!take(")") && !done() && peek() != ",") throw CalcError(CalcError.Kind.SYNTAX)
        }

        private fun over(name: String, inputs: List<Formula>, values: Values): Complex {
            val body = inputs[0]
            fun value(x: Double) = real(body.at(values.at(x)))
            val a = real(inputs[1].at(values))
            val made = when (name) {
                "diff" -> CalcTools.slope(::value, a)
                "int" -> CalcTools.integral(::value, a, real(inputs[2].at(values)))
                "lim" -> CalcTools.limit(::value, a)
                else -> {
                    val from = whole(Complex(a), -MANY, MANY)
                    val to = whole(inputs[2].at(values), -MANY, MANY)
                    if (to - from > 100_000) throw CalcError(CalcError.Kind.MATH)
                    var total = Complex(if (name == "sum") 0.0 else 1.0)
                    for (k in from..to) {
                        val term = body.at(values.at(k.toDouble()))
                        total = if (name == "sum") total + term else total * term
                    }
                    return total
                }
            }
            if (!made.isFinite()) throw CalcError(CalcError.Kind.MATH)
            return Complex(made)
        }

        private fun toRadians(z: Complex) = z * Complex(2 * Math.PI / unit.perTurn)
        private fun fromRadians(v: Double) = Complex(v * unit.perTurn / (2 * Math.PI))

        private fun call(name: String, a: List<Complex>): Complex {
            val z = a[0]
            return when (name) {
                "sin" -> toRadians(z).let { Complex(sin(it.re) * cosh(it.im), cos(it.re) * sinh(it.im)) }
                "cos" -> toRadians(z).let { Complex(cos(it.re) * cosh(it.im), -sin(it.re) * sinh(it.im)) }
                "tan" -> {
                    val r = toRadians(z)
                    val s = Complex(sin(r.re) * cosh(r.im), cos(r.re) * sinh(r.im))
                    val c = Complex(cos(r.re) * cosh(r.im), -sin(r.re) * sinh(r.im))
                    if (c.modulus < 1e-12) throw CalcError(CalcError.Kind.MATH)
                    s / c
                }
                "asin" -> fromRadians(kotlin.math.asin(within(z, -1.0, 1.0)))
                "acos" -> fromRadians(kotlin.math.acos(within(z, -1.0, 1.0)))
                "atan" -> fromRadians(kotlin.math.atan(real(z)))
                "cot" -> {
                    val r = real(toRadians(z))
                    if (abs(sin(r)) < 1e-12) throw CalcError(CalcError.Kind.MATH)
                    Complex(cos(r) / sin(r))
                }
                "acot" -> fromRadians(Math.PI / 2 - kotlin.math.atan(real(z)))
                "floor" -> Complex(floor(real(z) + 1e-12))
                "ceil" -> Complex(kotlin.math.ceil(real(z) - 1e-12))
                "mod" -> remainder(z, a[1])
                "RanInt" -> {
                    val low = whole(z, -MANY, MANY)
                    val high = whole(a[1], -MANY, MANY)
                    if (high < low) throw CalcError(CalcError.Kind.MATH)
                    Complex(Math.floor(low + Math.random() * (high - low + 1)))
                }
                "sinh" -> Complex(sinh(real(z)))
                "cosh" -> Complex(cosh(real(z)))
                "tanh" -> Complex(kotlin.math.tanh(real(z)))
                "asinh" -> Complex(real(z).let { ln(it + sqrt(it * it + 1)) })
                "acosh" -> Complex(within(z, 1.0, Double.MAX_VALUE).let { ln(it + sqrt(it * it - 1)) })
                "atanh" -> Complex(within(z, -1.0, 1.0).let { 0.5 * ln((1 + it) / (1 - it)) })
                "ln" -> log(z)
                "log" -> log(z) / Complex(ln(10.0))
                "logb" -> log(a[1]) / log(z)
                "exp" -> power(Complex(Math.E), z)
                "sqrt" -> root(z, 2)
                "cbrt" -> root(z, 3)
                "root" -> root(a[1], whole(z, 1, 1000).toInt())
                "abs" -> Complex(z.modulus)
                "arg" -> fromRadians(atan2(z.im, z.re))
                "conj" -> Complex(z.re, -z.im)
                "nCr" -> Complex(choose(whole(z, 0, 1_000_000), whole(a[1], 0, 1_000_000)))
                "nPr" -> Complex(arrange(whole(z, 0, 1_000_000), whole(a[1], 0, 1_000_000)))
                "gcd" -> Complex(gcd(whole(z, -MANY, MANY), whole(a[1], -MANY, MANY)).toDouble())
                "lcm" -> {
                    val p = whole(z, -MANY, MANY)
                    val q = whole(a[1], -MANY, MANY)
                    Complex(if (p == 0L || q == 0L) 0.0 else abs(p.toDouble() / gcd(p, q) * q))
                }
                else -> throw CalcError(CalcError.Kind.SYNTAX)
            }
        }
    }

    private val TWO = setOf("logb", "root", "nCr", "nPr", "gcd", "lcm", "diff", "lim", "RanInt")
    private val THREE = setOf("int", "sum", "prod")

    /** Stands for ∞ in a limit. */
    const val INFINITE = 1e300

    private fun remainder(a: Complex, b: Complex): Complex {
        val p = real(a)
        val q = real(b)
        if (q == 0.0) throw CalcError(CalcError.Kind.DIVIDE_BY_ZERO)
        return Complex(p - q * floor(p / q))
    }
    private const val MANY = 1_000_000_000_000L

    private fun real(z: Complex): Double {
        if (abs(z.im) > 1e-12) throw CalcError(CalcError.Kind.MATH)
        return z.re
    }

    private fun within(z: Complex, low: Double, high: Double): Double {
        val v = real(z)
        if (v < low - 1e-12 || v > high + 1e-12) throw CalcError(CalcError.Kind.MATH)
        return v.coerceIn(low, high)
    }

    private fun whole(z: Complex, low: Long, high: Long): Long {
        val v = real(z)
        val n = Math.round(v)
        if (abs(v - n) > 1e-9 || n < low || n > high) throw CalcError(CalcError.Kind.MATH)
        return n
    }

    private fun log(z: Complex): Complex {
        if (z.modulus == 0.0) throw CalcError(CalcError.Kind.MATH)
        return Complex(ln(z.modulus), atan2(z.im, z.re))
    }

    /** The real root where a school book expects one (the cube root of -8 is -2), else the principal one. */
    private fun root(z: Complex, n: Int): Complex {
        if (z.modulus == 0.0) return Complex(0.0)
        if (z.isReal && (z.re > 0 || n % 2 == 1)) {
            val size = if (n == 2) sqrt(abs(z.re)) else if (n == 3) Math.cbrt(abs(z.re)) else Math.pow(abs(z.re), 1.0 / n)
            val near = Math.rint(size)
            val exact = if (Math.pow(near, n.toDouble()) == abs(z.re)) near else size
            return Complex(if (z.re < 0) -exact else exact)
        }
        val size = Math.pow(z.modulus, 1.0 / n)
        val angle = atan2(z.im, z.re) / n
        return Complex(size * cos(angle), size * sin(angle))
    }

    private fun power(base: Complex, exponent: Complex): Complex {
        if (base.modulus == 0.0) {
            if (exponent.re <= 0) {
                if (exponent.modulus == 0.0) return Complex.ONE
                throw CalcError(CalcError.Kind.DIVIDE_BY_ZERO)
            }
            return Complex(0.0)
        }
        if (base.isReal && exponent.isReal && (base.re > 0 || exponent.re == floor(exponent.re))) {
            return Complex(Math.pow(base.re, exponent.re))
        }
        // Whole powers of complex numbers by repeated multiplying, which keeps i^2 exactly -1.
        if (exponent.isReal && exponent.re == floor(exponent.re) && abs(exponent.re) <= 64) {
            var made = Complex.ONE
            repeat(abs(exponent.re).toInt()) { made *= base }
            return if (exponent.re < 0) Complex.ONE / made else made
        }
        val l = log(base) * exponent
        val size = exp(l.re)
        return Complex(size * cos(l.im), size * sin(l.im))
    }

    private fun factorial(z: Complex): Double {
        val n = whole(z, 0, 170)
        return (2..n).fold(1.0) { total, k -> total * k }
    }

    private fun choose(n: Long, r: Long): Double {
        if (r > n) throw CalcError(CalcError.Kind.MATH)
        var made = 1.0
        for (k in 1..minOf(r, n - r)) {
            made = made * (n - k + 1) / k
            if (!made.isFinite()) throw CalcError(CalcError.Kind.MATH)
        }
        return Math.rint(made)
    }

    private fun arrange(n: Long, r: Long): Double {
        if (r > n) throw CalcError(CalcError.Kind.MATH)
        var made = 1.0
        for (k in 0 until r) {
            made *= (n - k)
            if (!made.isFinite()) throw CalcError(CalcError.Kind.MATH)
        }
        return made
    }

    private tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) abs(a) else gcd(b, a % b)

    /** A number with up to ten figures; very large and very small ones as powers of ten. */
    fun format(v: Double): String {
        if (v == 0.0) return "0"
        val size = abs(v)
        val rounded = java.math.BigDecimal(v).round(java.math.MathContext(10)).stripTrailingZeros()
        return if (size >= 1e10 || size < 1e-7) {
            val power = rounded.precision() - rounded.scale() - 1
            rounded.movePointLeft(power).stripTrailingZeros().toPlainString() + "E" + power
        } else rounded.toPlainString()
    }

    fun format(z: Complex): String {
        if (z.isReal) return format(z.re)
        val imaginary = when (abs(z.im)) {
            1.0 -> "i"
            else -> format(abs(z.im)) + "i"
        }
        if (z.re == 0.0) return if (z.im < 0) "-$imaginary" else imaginary
        return format(z.re) + (if (z.im < 0) "-" else "+") + imaginary
    }

    /** [v] as a fraction with a modest denominator, or null when it is whole or not such a fraction. */
    fun fraction(v: Double): String? {
        if (!v.isFinite() || abs(v) > 1e9 || v == floor(v)) return null
        var x = abs(v)
        var top = 1L
        var lastTop = 0L
        var bottom = 0L
        var lastBottom = 1L
        for (step in 0 until 30) {
            val a = floor(x).toLong()
            val nextTop = a * top + lastTop
            val nextBottom = a * bottom + lastBottom
            if (nextBottom > 10_000) return null
            lastTop = top
            lastBottom = bottom
            top = nextTop
            bottom = nextBottom
            if (abs(top.toDouble() / bottom - abs(v)) < 1e-12 * maxOf(1.0, abs(v))) {
                return (if (v < 0) "-" else "") + "$top/$bottom"
            }
            val rest = x - a
            if (rest < 1e-12) return null
            x = 1 / rest
        }
        return null
    }
}
