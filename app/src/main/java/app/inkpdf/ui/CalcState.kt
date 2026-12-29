package app.inkpdf.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Calc
import app.inkpdf.model.CalcError
import app.inkpdf.model.CalcTools
import app.inkpdf.model.Complex
import app.inkpdf.model.Exact
import app.inkpdf.model.Item
import app.inkpdf.model.MathInput
import app.inkpdf.model.Row
import app.inkpdf.model.Template
import app.inkpdf.model.Values
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** How the answer on the screen is written; S⇔D, ENG and °′″ move between these. */
enum class Writing { EXACT, DECIMAL, MIXED, ENGINEERING, SEXAGESIMAL }

/** An earlier line of work. */
class Done(val input: MathInput, val shown: String, val value: Complex?)

val LETTERS = listOf("A", "B", "C", "D", "E", "F", "x", "y", "t")

/** What the calculator remembers while the app is running. */
class CalcState {
    var page by mutableStateOf("keys")

    val input = MathInput()
    /** Goes up whenever the input changes, so the screen is drawn again. */
    var changes by mutableStateOf(0)
        private set
    var shift by mutableStateOf(false)
    var alpha by mutableStateOf(false)
    var hyp by mutableStateOf(false)
    /** "STO" or "RCL" while a letter is awaited. */
    var waiting by mutableStateOf<String?>(null)

    var answer by mutableStateOf(Complex(0.0))
    private var before = Complex(0.0)
    var memory by mutableStateOf(Complex(0.0))
    /** What Ans was when the line was worked out, so the finished line still shows it. */
    private var usedAnswer by mutableStateOf(Complex(0.0))
    val ansShown get() = if (finished) usedAnswer else answer
    /** The keys show their second jobs and stay that way, the 2nd key. */
    var second by mutableStateOf(false)
    val letters = mutableStateMapOf<String, Complex>()

    var value by mutableStateOf<Complex?>(null)
    /** An answer that is words rather than one number, such as two roots. */
    var words by mutableStateOf<String?>(null)
    var error by mutableStateOf<CalcError.Kind?>(null)
    var writing by mutableStateOf(Writing.EXACT)
    var engineeringShift by mutableStateOf(0)
    /** Letters CALC is asking for before it works the line out. */
    var asking by mutableStateOf<List<String>>(emptyList())
    val history = mutableStateListOf<Done>()
    private var recalled = 0

    // The window's place and size over the page, in dp; unset until it is moved or resized.
    var x by mutableStateOf<Float?>(null)
    var y by mutableStateOf<Float?>(null)
    var wide by mutableStateOf<Float?>(null)
    var tall by mutableStateOf<Float?>(null)
    var expanded by mutableStateOf(false)
    var minimized by mutableStateOf(false)
    var docked by mutableStateOf(false) // down the side of a tablet

    /** A new book starts with the window where it normally opens. */
    fun forgetPlace() {
        second = false
        x = null
        y = null
        wide = null
        tall = null
        expanded = false
        minimized = false
        docked = false
        page = "keys"
    }

    val graph = GraphState()
    val solver = SolverState()
    val matrices = MatrixState()
    val data = DataState()
    val units = UnitState()

    val finished get() = value != null || words != null || error != null

    private fun changed() {
        changes++
    }

    private fun forget() {
        value = null
        words = null
        error = null
        engineeringShift = 0
    }

    /** Before a key writes: after an answer a sign carries on from it, anything else starts afresh. */
    private fun begin(carries: Boolean) {
        if (finished && error == null) {
            input.clear()
            if (carries) input.type("Ans")
        }
        forget()
    }

    fun type(shown: String, code: String = shown, carries: Boolean = false) {
        begin(carries)
        input.type(shown, code)
        changed()
    }

    fun template(kind: Template, carries: Boolean = false, first: String? = null) {
        begin(carries)
        // x² and x⁻¹ bring their power with them; a cube root brings its 3 and waits under the sign.
        input.template(kind, first.takeIf { kind == Template.POWER })
        if (first != null && kind != Template.POWER) {
            first.forEach { input.type(it.toString()) }
            input.right()
        }
        changed()
    }

    /** x² and x⁻¹: the power comes filled in. */
    fun power(of: String) = template(Template.POWER, carries = true, first = of)

    /** A letter key: stores into it, recalls it or writes it. */
    fun letter(name: String, unit: AngleUnit) {
        when (waiting) {
            "STO" -> {
                val made = if (finished) value else work(unit)
                if (made != null) {
                    if (name == "M") memory = made else letters[name] = made
                    words = "${Calc.format(made)} → $name"
                    value = null
                }
            }
            "RCL" -> {
                val held = if (name == "M") memory else letters[name] ?: Complex(0.0)
                type(name)
                words = null
                value = held
            }
            else -> type(name)
        }
        waiting = null
    }

    fun delete() {
        if (finished) forget() else input.delete()
        changed()
    }

    fun move(right: Boolean) {
        if (finished) {
            forget()
            if (!right) input.toEnd()
        } else if (right) input.right() else input.left()
        changed()
    }

    fun vertical(up: Boolean) {
        if (!finished && input.vertical(up)) {
            changed()
            return
        }
        // Outside a fraction, up and down step through earlier work.
        if (history.isEmpty()) return
        recalled = (recalled + if (up) 1 else -1).coerceIn(1, history.size)
        bring(history[history.size - recalled])
    }

    fun bring(done: Done) {
        val copy = done.input.copy()
        input.clear()
        input.root.items.addAll(copy.root.items)
        input.root.items.forEach { if (it is Item.Box) { it.home = input.root; it.rows.forEach { r -> r.owner = it } } }
        input.toEnd()
        forget()
        changed()
    }

    fun clear() {
        input.clear()
        forget()
        waiting = null
        recalled = 0
        changed()
    }

    fun clearAll() {
        clear()
        history.clear()
        letters.clear()
        memory = Complex(0.0)
        answer = Complex(0.0)
        before = Complex(0.0)
    }

    private fun values() = Values(answer = answer, memory = memory, letters = letters.toMap(), before = before)

    private fun keep(shown: String, made: Complex?) {
        history.add(Done(input.copy(), shown, made))
        if (history.size > 30) history.removeAt(0)
        recalled = 0
    }

    private fun take(made: Complex) {
        before = answer
        answer = made
        value = made
        keep(Calc.format(made), made)
    }

    private fun say(text: String) {
        words = text
        keep(text, null)
    }

    /** The = key. Returns the answer when there is one number. */
    fun work(unit: AngleUnit): Complex? {
        if (input.isEmpty) return null
        val code = input.code()
        forget()
        usedAnswer = answer
        writing = Writing.EXACT
        return try {
            val pair = Regex("^(Pol|Rec)\\((.*)\\)$").find(code)
            when {
                ";" in code -> several(code, unit)
                pair != null -> polar(pair.groupValues[1] == "Pol", pair.groupValues[2], unit)
                "÷R" in code -> {
                    val (a, b) = code.split("÷R", limit = 2).map { Calc.evaluate(it, unit, values()).re }
                    if (b == 0.0) throw CalcError(CalcError.Kind.DIVIDE_BY_ZERO)
                    val q = kotlin.math.floor(a / b)
                    say("Q = ${Calc.format(q)}   R = ${Calc.format(a - b * q)}")
                }
                "=" in code -> solve(unit)
                else -> take(Calc.evaluate(code, unit, values()))
            }
            value
        } catch (e: CalcError) {
            error = e.kind
            null
        }
    }

    /** Lines parted by ; are worked out one after another, each able to use the Ans before it. */
    private fun several(code: String, unit: AngleUnit) {
        val made = code.split(";").filter { it.isNotBlank() }.map { part ->
            Calc.evaluate(part, unit, values()).also {
                before = answer
                answer = it
            }
        }
        if (made.isEmpty()) throw CalcError(CalcError.Kind.SYNTAX)
        say(made.joinToString("  ;  ") { Calc.format(it) })
    }

    private fun polar(toPolar: Boolean, inside: String, unit: AngleUnit) {
        var depth = 0
        var comma = -1
        inside.forEachIndexed { i, c ->
            if (c == '(') depth++ else if (c == ')') depth-- else if (c == ',' && depth == 0) comma = i
        }
        if (comma < 0) throw CalcError(CalcError.Kind.SYNTAX)
        val a = Calc.evaluate(inside.substring(0, comma), unit, values()).re
        val b = Calc.evaluate(inside.substring(comma + 1), unit, values()).re
        val turn = unit.perTurn / (2 * Math.PI)
        val (x, y) = if (toPolar) hypot(a, b) to atan2(b, a) * turn
        else Calc.tidy(Complex(a * kotlin.math.cos(b / turn), a * kotlin.math.sin(b / turn))).let { it.re to it.im }
        letters["x"] = Complex(x)
        letters["y"] = Complex(y)
        say(if (toPolar) "r = ${Calc.format(x)}   θ = ${Calc.format(y)}" else "x = ${Calc.format(x)}   y = ${Calc.format(y)}")
    }

    /** Finds the x that makes both sides equal, or the line zero when there is no = sign. */
    fun solve(unit: AngleUnit) {
        if (input.isEmpty) return
        val sides = input.code().split("=")
        forget()
        usedAnswer = answer
        try {
            if (sides.size > 2) throw CalcError(CalcError.Kind.SYNTAX)
            val left = Calc.parse(sides[0], unit)
            val right = sides.getOrNull(1)?.let { Calc.parse(it, unit) }
            val held = values()
            val gap = { x: Double ->
                try {
                    val d = left.at(held.at(x)) - (right?.at(held.at(x)) ?: Complex(0.0))
                    if (abs(d.im) < 1e-9 && d.re.isFinite()) d.re else Double.NaN
                } catch (e: CalcError) {
                    Double.NaN
                }
            }
            var found = emptyList<Double>()
            // Near zero first, where school answers are, then further out.
            for (reach in listOf(10.0, 200.0, 10_000.0)) {
                found = CalcTools.zeros(gap, -reach, reach, 6)
                if (found.isNotEmpty()) break
            }
            if (found.isEmpty()) throw CalcError(CalcError.Kind.MATH)
            val rounded = found.map { if (abs(it - Math.rint(it)) < 1e-9) Math.rint(it) else it }
            letters["x"] = Complex(rounded.first())
            if (rounded.size == 1) take(Complex(rounded.first()))
            else say("x = " + rounded.joinToString("  ,  ") { Calc.format(it) })
        } catch (e: CalcError) {
            error = e.kind
        }
    }

    /** The CALC key: asks for the letters in the line, then works it out. */
    fun ask(unit: AngleUnit) {
        val used = LinkedHashSet<String>()
        fun look(row: Row) {
            row.items.forEach {
                when (it) {
                    is Item.Symbol -> if (it.code in LETTERS) used.add(it.code)
                    is Item.Box -> it.rows.forEach(::look)
                }
            }
        }
        look(input.root)
        if (used.isEmpty()) work(unit) else asking = used.toList()
    }

    fun addToMemory(sign: Double, unit: AngleUnit) {
        val made = if (finished) value else work(unit)
        if (made != null) memory += made * Complex(sign)
    }

    fun factorise(unit: AngleUnit) {
        val made = (if (finished) value else work(unit)) ?: return
        val parts = if (made.isReal) CalcTools.factors(made.re) else null
        if (parts == null) error = CalcError.Kind.MATH else words = parts
        value = null
    }

    /** °′″: writes the next mark of an angle, or rewrites the answer as degrees. */
    fun degrees() {
        if (value != null) {
            writing = if (writing == Writing.SEXAGESIMAL) Writing.DECIMAL else Writing.SEXAGESIMAL
            return
        }
        // Which mark comes next depends on the marks since the last sign.
        var mark = "°"
        for (i in input.index - 1 downTo 0) {
            val code = (input.row.items[i] as? Item.Symbol)?.code ?: break
            if (code == "°") mark = "′" else if (code == "′") mark = "″"
            if (code in listOf("°", "′", "″") || !(code[0].isDigit() || code == ".")) break
        }
        type(mark)
    }

    fun engineering() {
        if (writing == Writing.ENGINEERING) engineeringShift -= 1 else writing = Writing.ENGINEERING
    }

    fun toggleDecimal() {
        writing = if (writing == Writing.EXACT && value?.let { it.isReal && Exact.of(it.re) != null } == true) Writing.DECIMAL else Writing.EXACT
    }

    fun toggleMixed() {
        writing = if (writing == Writing.MIXED) Writing.EXACT else Writing.MIXED
    }

    /** The answer as one line of text, for copying. */
    fun text(): String = words ?: value?.let { Calc.format(it) }.orEmpty()

    /** The answer as the screen has it, so a fraction stays a fraction when it goes onto the page. */
    fun shownText(): String {
        val number = value
        if (words != null || number == null || !number.isReal) return text()
        val exact = if (writing == Writing.EXACT || writing == Writing.MIXED) Exact.of(number.re) else null
        return when {
            exact != null -> (if (exact.negative) "−" else "") + exact.top + exact.bottom?.let { "/$it" }.orEmpty()
            writing == Writing.ENGINEERING -> Exact.engineering(number.re, engineeringShift)
            writing == Writing.SEXAGESIMAL -> Exact.sexagesimal(number.re)
            else -> text()
        }
    }
}
