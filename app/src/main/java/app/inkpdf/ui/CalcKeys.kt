package app.inkpdf.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.model.Calc
import app.inkpdf.model.Template

/** A key with its main job and, above it, what SHIFT and ALPHA make of it. */
private class Key(
    val label: String, val press: () -> Unit,
    val shifted: String = "", val shift: (() -> Unit)? = null,
    val alphad: String = "", val alpha: (() -> Unit)? = null,
    val face: Color = KEY, val words: String? = null,
    /** A drawing of what the key writes, in place of letters. */
    val art: String? = null,
    /** Drawings for the words above the key. */
    val shiftArt: String? = null, val alphaArt: String? = null,
    val weight: Float = 1f,
)

/**
 * Every key, or the simple keypad, under or beside the screen. The keys share whatever height there
 * is, so the window never scrolls, however small it is made.
 */
@Composable
internal fun Keys(model: AppViewModel, flat: Boolean, actions: @Composable () -> Unit) {
    val state = model.calc
    val unit = unitOf(model)
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current
    val simple = model.settings.calcSimple

    fun press(key: Key) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val second = state.alpha
        val first = !second && (state.shift || state.second)
        state.shift = false
        state.alpha = false
        when {
            first && key.shift != null -> key.shift.invoke()
            second -> key.alpha?.invoke()
            else -> key.press()
        }
    }

    fun type(shown: String, code: String = shown, carries: Boolean = false) = state.type(shown, code, carries)
    fun function(shown: String, code: String = shown) = type("$shown(", "$code(")
    fun trig(name: String, inverse: Boolean) {
        val hyper = if (state.hyp) "h" else ""
        state.hyp = false
        if (inverse) type("$name$hyper⁻¹(", "a$name$hyper(") else function(name + hyper)
    }
    fun letter(name: String) = state.letter(name, unit)
    // While STO or RCL waits, a key takes its letter without ALPHA being pressed first.
    fun or(name: String, otherwise: () -> Unit): () -> Unit = { if (state.waiting != null) letter(name) else otherwise() }
    fun page(name: String): () -> Unit = { state.page = name }

    val equals = tr("Equals", "يساوي")
    val shift = Key("SHIFT", {}, face = SHIFTED)
    val alpha = Key("ALPHA", {}, face = ALPHAD)
    val mode = Key("MODE", page("modes"))
    // Shows the second job of every key, and stays until pressed again.
    val second = Key("2nd", {}, face = if (state.second) SHIFTED else KEY)
    val calc = Key("CALC", { state.ask(unit) }, "SOLVE", { state.solve(unit) }, "=", { type("=") })
    val integral = Key("∫dx", { state.template(Template.INTEGRAL) }, "d/dx", { state.template(Template.DERIVATIVE) }, ";", { type(";") }, words = "Integral", art = "integral")
    val inverse = Key("x⁻¹", { state.power("-1") }, "x!", { type("!", carries = true) }, "><=", page("solve"), art = "inverse", shiftArt = "factorial")
    val logBase = Key("log□", { state.template(Template.LOG_BASE) }, "Σ", { state.template(Template.SUM) }, "Π", { state.template(Template.PRODUCT) }, words = "Log of a base", art = "logbase")

    val science = listOf(
        listOf(
            Key("▭⁄▭", { state.template(Template.FRACTION) }, "a b⁄c", { state.template(Template.MIXED) }, "÷R", { type("÷R", carries = true) }, words = "Fraction", art = "fraction", shiftArt = "mixed"),
            Key("√▭", { state.template(Template.ROOT) }, "∛", { state.template(Template.NROOT, first = "3") }, "mod", { type(" mod ", "mod", true) }, words = "Square root", art = "root", shiftArt = "cuberoot"),
            Key("x²", { state.power("2") }, "x³", { state.power("3") }, "x̄", { state.template(Template.RECURRING) }, art = "square", shiftArt = "cube", alphaArt = "recurring"),
            Key("x^▭", { state.template(Template.POWER, carries = true) }, "ˣ√", { state.template(Template.NROOT) }, words = "Power", art = "power", shiftArt = "xroot"),
            Key("log", { function("log") }, "10ˣ", { type("1"); type("0"); state.template(Template.POWER) }, shiftArt = "tenpower"),
            Key("ln", { function("ln") }, "eˣ", { type("e"); state.template(Template.POWER) }, "t", { letter("t") }, shiftArt = "epower"),
        ),
        listOf(
            Key("(−)", or("A") { type("−", "-") }, "∠", { type("∠", carries = true) }, "A", { letter("A") }),
            Key("°′″", or("B") { state.degrees() }, "FACT", { state.factorise(unit) }, "B", { letter("B") }),
            Key("hyp", or("C") { state.hyp = !state.hyp }, "|x|", { state.template(Template.ABS) }, "C", { letter("C") }, face = if (state.hyp) SHIFTED else KEY, shiftArt = "abs"),
            Key("sin", or("D") { trig("sin", false) }, "sin⁻¹", { trig("sin", true) }, "D", { letter("D") }),
            Key("cos", or("E") { trig("cos", false) }, "cos⁻¹", { trig("cos", true) }, "E", { letter("E") }),
            Key("tan", or("F") { trig("tan", false) }, "tan⁻¹", { trig("tan", true) }, "F", { letter("F") }),
        ),
        listOf(
            Key("RCL", { state.waiting = "RCL" }, "STO", { state.waiting = "STO" }, "CLRv", { state.letters.clear() }),
            Key("ENG", { state.engineering() }, "i", { type("i") }, "cot", { function("cot") }),
            Key("(", { type("(") }, "%", { type("%", carries = true) }, "cot⁻¹", { type("cot⁻¹(", "acot(") }),
            Key(")", or("x") { type(")") }, ",", { type(",") }, "x", { letter("x") }),
            Key("S⇔D", or("y") { state.toggleDecimal() }, "a b/c", { state.toggleMixed() }, "y", { letter("y") }, shiftArt = "tomixed"),
            Key("M+", or("M") { state.addToMemory(1.0, unit) }, "M−", { state.addToMemory(-1.0, unit) }, "M", { letter("M") }),
        ),
    )

    fun digit(d: String, shifted: String = "", shift: (() -> Unit)? = null, alphad: String = "", alpha: (() -> Unit)? = null) =
        Key(d, { type(d) }, shifted, shift, alphad, alpha, DIGIT)
    fun sign(label: String, code: String, shifted: String, shift: () -> Unit, alphad: String, alpha: () -> Unit) =
        Key(label, { type(label, code, true) }, shifted, shift, alphad, alpha, DIGIT)

    val numbers = listOf(
        listOf(
            digit("7", "CONST", page("const")),
            digit("8", "CONV", page("units"), "SI", page("si")),
            digit("9", "Limit", { state.template(Template.LIMIT) }, "∞", { type("∞") }),
            Key("⌫", { state.delete() }, face = CLEAR, words = "Delete", art = "delete"),
            Key("AC", { state.clear() }, "CLR ALL", { state.clearAll() }, face = CLEAR),
        ),
        listOf(
            Key("4", { type("4") }, "MATRIX", page("matrix"), "[::]", page("matrix"), DIGIT, alphaArt = "matrix"),
            digit("5", "VECTOR", { state.matrices.work = "vectors"; state.page = "matrix" }),
            digit("6", "FUNC", page("graph"), "HELP", page("help")),
            sign("×", "*", "nPr", { type("P", "nPr", true) }, "GCD", { function("GCD", "gcd") }),
            sign("÷", "/", "nCr", { type("C", "nCr", true) }, "LCM", { function("LCM", "lcm") }),
        ),
        listOf(
            digit("1", "STAT", page("stats")),
            digit("2", "CMPLX", page("complex")),
            digit("3", "DISTR", page("distr")),
            sign("+", "+", "Pol", { function("Pol") }, "Ceil", { function("Ceil", "ceil") }),
            sign("−", "-", "Rec", { function("Rec") }, "Floor", { function("Floor", "floor") }),
        ),
        listOf(
            digit("0", "COPY", { clipboard.setText(AnnotatedString(state.text())) }, "PASTE", {
                clipboard.getText()?.text?.trim()?.take(40)?.forEach { type(it.toString()) }
            }),
            digit(".", "Ran#", { type("Ran#") }, "RanInt", { function("RanInt") }),
            Key("Exp", { type("×10^", "*10^", true) }, "π", { type("π", "pi") }, "e", { type("e") }, DIGIT),
            Key("Ans", { type("Ans") }, alphad = "PreAns", alpha = { type("PreAns") }, face = DIGIT),
            Key("=", { state.work(unit) }, "History", page("history"), face = DIGIT, words = equals),
        ),
    )

    fun tap(key: Key): () -> Unit = when (key) {
        shift -> ({ state.shift = !state.shift; state.alpha = false })
        alpha -> ({ state.alpha = !state.alpha; state.shift = false })
        second -> ({ state.second = !state.second; state.shift = false; state.alpha = false })
        else -> ({ press(key) })
    }
    fun lit(key: Key) = (key === shift && state.shift) || (key === alpha && state.alpha) || (key === second && state.second)

    // The simple keypad is every key but 2nd, x⁻¹, the logarithms and the integral, packed closer:
    // the keys that were round the pad and the first row share the two rows at the top.
    val top = science[0]
    val leftOfPad = if (simple) listOf(shift, alpha, calc, top[0]) else listOf(shift, alpha, calc, integral)
    val rightOfPad = if (simple) listOf(mode, top[1], top[2], top[3]) else listOf(mode, second, inverse, logBase)
    val rows = (if (simple) science.drop(1) else science) + numbers
    // SHIFT, ALPHA and the keys either side of the round pad take two rows more.
    val count = rows.size + 2

    val answer = Calc.format(state.answer)
    val last = if (answer.length > 9) answer.take(8) + "…" else answer

    // Keys keep their places in both languages.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val tall = maxHeight
            val screen = (tall * 0.22f).coerceIn(if (simple) 60.dp else 72.dp, if (simple) 100.dp else 120.dp)
            val row = if (flat) (tall - 6.dp) / count else minOf((tall - screen - 4.dp) / count, if (simple) 40.dp else 56.dp)

            @Composable
            fun ColumnScope.keys() {
                Row(Modifier.fillMaxWidth().weight(2f)) {
                    @Composable
                    fun RowScope.side(keys: List<Key>) = Column(Modifier.weight(2f)) {
                        keys.chunked(2).forEach { pair ->
                            Row(Modifier.weight(1f)) { pair.forEach { key -> Cap(key, tap(key), lit(key), row, state, last, small = simple) } }
                        }
                    }
                    side(leftOfPad)
                    Pad(state, minOf(40.dp, row), Modifier.weight(2f).fillMaxSize())
                    side(rightOfPad)
                }
                rows.forEach { keys ->
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        keys.forEach { key -> Cap(key, tap(key), lit(key), row, state, last, big = keys.size == 5, small = simple) }
                    }
                }
            }

            if (flat) Row(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                Screen(state, unit, Modifier.weight(0.85f).fillMaxHeight().padding(bottom = 6.dp), actions)
                Column(Modifier.weight(1.15f).fillMaxHeight().padding(start = 6.dp, bottom = 6.dp)) { keys() }
            } else Column(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                Screen(state, unit, Modifier.weight(1f), actions)
                Spacer(Modifier.height(4.dp))
                Column(Modifier.fillMaxWidth().height(row * count)) { keys() }
            }
        }
    }
}

/**
 * A key: the two small words or drawings, then the button. Where the keys are too low for both, the
 * button itself shows the second job while SHIFT, ALPHA or 2nd is on.
 */
@Composable
private fun RowScope.Cap(
    key: Key, click: () -> Unit, lit: Boolean, row: Dp, state: CalcState, answer: String, big: Boolean = false,
    /** No words above the key; SHIFT and ALPHA show them on the key itself. */
    small: Boolean = false,
) {
    val density = LocalDensity.current
    fun size(of: Dp) = with(density) { of.toSp() } // the phone's text size must not push words off a key
    val words = !small && row >= 30.dp
    Column(Modifier.weight(key.weight).fillMaxSize().padding(horizontal = 2.5.dp)) {
        // (Unnamed to screen readers: a drawn 3 must not pass for the 3 key.)
        if (words) Row(Modifier.fillMaxWidth().height(13.dp).clearAndSetSemantics {}, Arrangement.Center, Alignment.CenterVertically) {
            val both = key.shifted.isNotEmpty() && key.alphad.isNotEmpty()
            if (key.shiftArt != null) KeyArt(key.shiftArt, SHIFTED, 0.55f)
            else Text(key.shifted, fontSize = size(9.dp), lineHeight = size(10.dp), color = SHIFTED, maxLines = 1, softWrap = false)
            if (both) Spacer(Modifier.width(3.dp))
            if (key.alphaArt != null) KeyArt(key.alphaArt, ALPHAD, 0.55f)
            else Text(key.alphad, fontSize = size(9.dp), lineHeight = size(10.dp), color = ALPHAD, maxLines = 1, softWrap = false)
        }
        // What the face shows when the words above have no room, or 2nd is holding.
        val alphaFace = !words && state.alpha && key.alphad.isNotEmpty()
        val shiftFace = !alphaFace && key.shifted.isNotEmpty() && (state.second || (!words && state.shift))
        val face = key.face
        val name = key.words
        val ink = when {
            alphaFace -> ALPHAD
            shiftFace -> SHIFTED
            face == SHIFTED || face == ALPHAD -> Color(0xFF17191D)
            else -> Color.White
        }
        val art = when { alphaFace -> key.alphaArt; shiftFace -> key.shiftArt; else -> key.art }
        val label = when { alphaFace -> key.alphad; shiftFace -> key.shifted; else -> key.label }
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = 2.dp).clip(RoundedCornerShape(12.dp)).background(face)
                .then(if (lit) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier)
                .clickable(onClick = click)
                .then((name ?: label.takeIf { art != null })?.let { said -> Modifier.semantics { contentDescription = said } } ?: Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val scale = (row / 36.dp).coerceIn(0.65f, 1.15f)
            val letters = size(if (big) (row * 0.42f).coerceIn(12.dp, 22.dp) else (row * 0.34f).coerceIn(10.dp, 14.dp))
            when {
                art != null -> Box(Modifier.clearAndSetSemantics {}) { KeyArt(art, ink, scale) }
                label == "Ans" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Both lines are sized from the button itself, so the answer is never cut off.
                    val high = row - (if (words) 13.dp else 0.dp) - 2.dp
                    val name = size((high * 0.46f).coerceAtMost(18.dp))
                    Text("Ans", fontSize = name, lineHeight = name, color = ink, maxLines = 1)
                    // The last answer, so it is known before it is used.
                    val under = size((high * 0.34f).coerceAtMost(12.dp))
                    Text(answer, fontSize = under, lineHeight = under, color = ink.copy(alpha = 0.75f), maxLines = 1, softWrap = false)
                }
                // Larger figures are drawn light; small words keep their weight so they stay readable.
                else -> Text(
                    label, maxLines = 1, softWrap = false, fontSize = letters, color = ink,
                    fontWeight = if (big) FontWeight.Light else FontWeight.Normal,
                )
            }
        }
    }
}

/** An open box standing for a number still to be typed, drawn as finely as the signs around it. */
@Composable
private fun Slot(ink: Color, wide: Float, tall: Float, modifier: Modifier = Modifier) {
    val soft = RoundedCornerShape((minOf(wide, tall) * 0.22f).dp)
    Box(modifier.size(wide.dp, tall.dp).border(1.1.dp, ink.copy(alpha = 0.85f), soft))
}

/** One fine upright or level stroke with round ends. */
@Composable
private fun Rule(ink: Color, wide: Float, tall: Float) {
    Box(Modifier.size(wide.dp, tall.dp).clip(RoundedCornerShape(1.dp)).background(ink))
}

@Composable
private fun Mark(text: String, ink: Color, size: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val at = with(density) { size.dp.toSp() }
    Text(text, modifier, color = ink, fontSize = at, lineHeight = at, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
}

/** The keys that write a shape show the shape, as on a school calculator. [s] sizes the drawing. */
@Composable
internal fun KeyArt(kind: String, ink: Color, s: Float) {
    @Composable
    fun over() {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((2 * s).dp)) {
            Slot(ink, 8 * s, 7 * s)
            Rule(ink, 13 * s, 1.1f * s)
            Slot(ink, 8 * s, 7 * s)
        }
    }
    @Composable
    fun rooted() {
        Canvas(Modifier.size((24 * s).dp, (20 * s).dp)) {
            val unit = size.width / 24
            radical(ink, 11 * unit, 1.25f * unit)
            drawRoundRect(
                ink.copy(alpha = 0.85f), Offset(12.5f * unit, 6.5f * unit), Size(7.5f * unit, 10.5f * unit),
                CornerRadius(1.6f * unit), style = Stroke(1.1.dp.toPx()),
            )
        }
    }
    val high = Modifier.padding(bottom = (9 * s).dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((1.5f * s).dp)) {
        when (kind) {
            "fraction" -> over()
            "mixed" -> {
                Slot(ink, 7 * s, 8 * s)
                over()
            }
            "tomixed" -> {
                over()
                Mark("→", ink, 13 * s)
                Slot(ink, 7 * s, 8 * s)
                over()
            }
            "root" -> rooted()
            "cuberoot" -> {
                Mark("3", ink, 10 * s, high)
                rooted()
            }
            "xroot" -> {
                Slot(ink, 6 * s, 6 * s, high)
                rooted()
            }
            "square", "inverse", "cube" -> {
                if (kind == "cube") Slot(ink, 10 * s, 12 * s) else Mark("x", ink, 17 * s)
                Mark(if (kind == "square") "2" else if (kind == "cube") "3" else "−1", ink, 11 * s, high)
            }
            "power" -> {
                Slot(ink, 9 * s, 11 * s)
                Slot(ink, 7 * s, 8 * s, high)
            }
            "tenpower" -> {
                Mark("10", ink, 13 * s)
                Slot(ink, 7 * s, 7 * s, high)
            }
            "epower" -> {
                Mark("e", ink, 15 * s)
                Slot(ink, 7 * s, 7 * s, high)
            }
            "recurring" -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((2 * s).dp)) {
                Rule(ink, 15 * s, 1.2f * s)
                Slot(ink, 10 * s, 12 * s)
            }
            "abs" -> {
                Rule(ink, 1.2f * s, 16 * s)
                Slot(ink, 8 * s, 10 * s)
                Rule(ink, 1.2f * s, 16 * s)
            }
            "factorial" -> {
                Slot(ink, 8 * s, 11 * s)
                Mark("!", ink, 15 * s)
            }
            "matrix" -> {
                Mark("[", ink, 16 * s)
                Column(verticalArrangement = Arrangement.spacedBy((2 * s).dp)) {
                    repeat(2) {
                        Row(horizontalArrangement = Arrangement.spacedBy((2 * s).dp)) { repeat(2) { Slot(ink, 5 * s, 5 * s) } }
                    }
                }
                Mark("]", ink, 16 * s)
            }
            "logbase" -> {
                Mark("log", ink, 12 * s)
                Slot(ink, 6 * s, 7 * s, Modifier.padding(top = (8 * s).dp))
                Slot(ink, 8 * s, 10 * s, Modifier.padding(start = (2 * s).dp))
            }
            "integral" -> {
                Mark("∫", ink, 19 * s)
                Slot(ink, 8 * s, 9 * s)
                Mark("dx", ink, 11 * s)
            }
            // The key that takes back one thing: the outline of an arrow-shaped key with a fine cross in it.
            "delete" -> Canvas(Modifier.size((26 * s).dp, (18 * s).dp)) {
                val unit = size.width / 26
                val line = Stroke(1.5f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val shape = Path().apply {
                    moveTo(1.5f * unit, size.height / 2)
                    lineTo(8.5f * unit, 1.5f * unit)
                    lineTo(size.width - 1.5f * unit, 1.5f * unit)
                    lineTo(size.width - 1.5f * unit, size.height - 1.5f * unit)
                    lineTo(8.5f * unit, size.height - 1.5f * unit)
                    close()
                }
                drawPath(shape, ink, style = line)
                val x = 16f * unit
                val y = size.height / 2
                val arm = 3.2f * unit
                drawLine(ink, Offset(x - arm, y - arm), Offset(x + arm, y + arm), 1.5f * unit, StrokeCap.Round)
                drawLine(ink, Offset(x + arm, y - arm), Offset(x - arm, y + arm), 1.5f * unit, StrokeCap.Round)
            }
            // The cursor arrows and the tick, as strokes rather than filled shapes.
            "up", "down", "left", "right", "check" -> Canvas(Modifier.size((14 * s).dp, (14 * s).dp)) {
                val unit = size.width / 14
                val points = when (kind) {
                    "up" -> listOf(3f to 9f, 7f to 5f, 11f to 9f)
                    "down" -> listOf(3f to 5f, 7f to 9f, 11f to 5f)
                    "left" -> listOf(9f to 3f, 5f to 7f, 9f to 11f)
                    "right" -> listOf(5f to 3f, 9f to 7f, 5f to 11f)
                    else -> listOf(2f to 7.5f, 5.5f to 11f, 12f to 3.5f)
                }
                val path = Path().apply {
                    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * unit, y * unit) else lineTo(x * unit, y * unit) }
                }
                drawPath(path, ink, style = Stroke(1.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** The round pad that moves the cursor, crossed into its four directions. */
@Composable
private fun Pad(state: CalcState, reach: Dp, modifier: Modifier) {
    Box(modifier.padding(3.dp).clip(RoundedCornerShape(26.dp)).background(KEY)) {
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * 0.07f
            val y = size.height * 0.07f
            drawLine(BODY, Offset(x, y), Offset(size.width - x, size.height - y), 1.dp.toPx())
            drawLine(BODY, Offset(size.width - x, y), Offset(x, size.height - y), 1.dp.toPx())
        }
        @Composable
        fun BoxScope.side(at: Alignment, mark: String, name: String, click: () -> Unit) {
            Box(
                Modifier.align(at).size(reach).clip(RoundedCornerShape(20.dp)).clickable(onClick = click)
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { KeyArt(mark, Color(0xFFD0D0D4), (reach.value / 36f).coerceIn(0.7f, 1.2f)) }
        }
        side(Alignment.TopCenter, "up", tr("Up", "أعلى")) { state.vertical(true) }
        side(Alignment.BottomCenter, "down", tr("Down", "أسفل")) { state.vertical(false) }
        side(Alignment.CenterStart, "left", tr("Left", "يسار")) { state.move(false) }
        side(Alignment.CenterEnd, "right", tr("Right", "يمين")) { state.move(true) }
        Box(Modifier.align(Alignment.Center).size(minOf(16.dp, reach / 2)).clip(RoundedCornerShape(8.dp)).background(BODY))
    }
}
