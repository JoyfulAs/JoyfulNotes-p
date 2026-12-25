package app.inkpdf.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.model.Template

/** A key with its main job and, above it, what SHIFT and ALPHA make of it. */
private class Key(
    val label: String, val press: () -> Unit,
    val shifted: String = "", val shift: (() -> Unit)? = null,
    val alphad: String = "", val alpha: (() -> Unit)? = null,
    val face: Color = KEY, val words: String? = null,
    /** A drawing of what the key writes, in place of letters. */
    val art: String? = null,
)

/**
 * The keys and, above or beside them, the screen. The small window has the keys used most; the large
 * one has every key.
 */
@Composable
internal fun Keys(model: AppViewModel, flat: Boolean, full: Boolean, actions: @Composable () -> Unit) {
    val state = model.calc
    val unit = unitOf(model)
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current

    fun press(key: Key) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val first = state.shift
        val second = state.alpha
        state.shift = false
        state.alpha = false
        when {
            first -> key.shift?.invoke()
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

    val shift = Key("SHIFT", {}, face = SHIFTED)
    val alpha = Key("ALPHA", {}, face = ALPHAD)
    val mode = Key("MODE", page("modes"))
    val graph = Key("GRAPH", page("graph"))
    val calc = Key("CALC", { state.ask(unit) }, "SOLVE", { state.solve(unit) }, "=", { type("=") })
    val integral = Key("∫dx", { state.template(Template.INTEGRAL) }, "d/dx", { state.template(Template.DERIVATIVE) }, words = "Integral", art = "integral")
    val inverse = Key("x⁻¹", { state.power("-1") }, "x!", { type("!", carries = true) }, "><=", page("solve"), art = "inverse")
    val logBase = Key("log□", { state.template(Template.LOG_BASE) }, "Σ", { state.template(Template.SUM) }, "Π", { state.template(Template.PRODUCT) }, words = "Log of a base", art = "logbase")

    val science = listOf(
        listOf(
            Key("▭⁄▭", { state.template(Template.FRACTION) }, "a b⁄c", { state.template(Template.MIXED) }, "÷R", { type("÷R", carries = true) }, words = "Fraction", art = "fraction"),
            Key("√▭", { state.template(Template.ROOT) }, "∛", { state.template(Template.NROOT, first = "3") }, "mod", { type(" mod ", "mod", true) }, words = "Square root", art = "root"),
            Key("x²", { state.power("2") }, "x³", { state.power("3") }, art = "square"),
            Key("x^▭", { state.template(Template.POWER, carries = true) }, "ˣ√", { state.template(Template.NROOT) }, words = "Power", art = "power"),
            Key("log", { function("log") }, "10ˣ", { type("1"); type("0"); state.template(Template.POWER) }),
            Key("ln", { function("ln") }, "eˣ", { type("e"); state.template(Template.POWER) }, "t", { letter("t") }),
        ),
        listOf(
            Key("(−)", or("A") { type("−", "-") }, "∠", { type("∠", carries = true) }, "A", { letter("A") }),
            Key("°′″", or("B") { state.degrees() }, "FACT", { state.factorise(unit) }, "B", { letter("B") }),
            Key("hyp", or("C") { state.hyp = !state.hyp }, "|x|", { state.template(Template.ABS) }, "C", { letter("C") }, face = if (state.hyp) SHIFTED else KEY),
            Key("sin", or("D") { trig("sin", false) }, "sin⁻¹", { trig("sin", true) }, "D", { letter("D") }),
            Key("cos", or("E") { trig("cos", false) }, "cos⁻¹", { trig("cos", true) }, "E", { letter("E") }),
            Key("tan", or("F") { trig("tan", false) }, "tan⁻¹", { trig("tan", true) }, "F", { letter("F") }),
        ),
        listOf(
            Key("RCL", { state.waiting = "RCL" }, "STO", { state.waiting = "STO" }, "CLRv", { state.letters.clear() }),
            Key("ENG", { state.engineering() }, "i", { type("i") }, "cot", { function("cot") }),
            Key("(", { type("(") }, "%", { type("%", carries = true) }, "cot⁻¹", { type("cot⁻¹(", "acot(") }),
            Key(")", or("x") { type(")") }, ",", { type(",") }, "x", { letter("x") }),
            Key("S⇔D", or("y") { state.toggleDecimal() }, "a b/c", { state.toggleMixed() }, "y", { letter("y") }),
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
            digit("4", "MATRIX", page("matrix")),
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
            Key("=", { state.work(unit) }, "History", page("history"), face = DIGIT),
        ),
    )

    val top = listOf(shift, alpha, calc, mode, graph, inverse, logBase, integral)
    fun tap(key: Key): () -> Unit = when (key) {
        shift -> ({ state.shift = !state.shift; state.alpha = false })
        alpha -> ({ state.alpha = !state.alpha; state.shift = false })
        else -> ({ press(key) })
    }
    fun lit(key: Key) = (key === shift && state.shift) || (key === alpha && state.alpha)

    // The small window: moving about, the functions school work needs most, then the numbers.
    val arrows = listOf(
        Key("◀", { state.move(false) }, words = tr("Left", "يسار")), Key("▲", { state.vertical(true) }, words = tr("Up", "أعلى")),
        Key("▼", { state.vertical(false) }, words = tr("Down", "أسفل")), Key("▶", { state.move(true) }, words = tr("Right", "يمين")),
    )
    val compact = listOf(
        listOf(shift, alpha) + arrows,
        listOf(science[0][0], science[0][1], science[0][2], science[0][3], science[2][2], science[2][3]),
        listOf(science[1][3], science[1][4], science[1][5], science[0][5], science[0][4], science[2][4]),
    )

    // Keys keep their places in both languages.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val tall = maxHeight
            @Composable
            fun rows(keys: List<List<Key>>, height: Dp, small: Int) {
                keys.forEachIndexed { i, row ->
                    Row(Modifier.fillMaxWidth().height(height)) {
                        row.forEach { key -> Cap(key, tap(key), lit(key), big = i >= small) }
                    }
                }
            }
            if (flat) Row(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                Screen(state, unit, Modifier.weight(0.85f).fillMaxHeight().padding(bottom = 6.dp), actions)
                Column(Modifier.weight(1.15f).padding(start = 6.dp).verticalScroll(rememberScrollState())) {
                    rows(compact + numbers, maxOf(36.dp, tall / 7), compact.size)
                }
            } else if (!full) {
                val row = maxOf(38.dp, (tall - 128.dp) / 7)
                Column(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                    Screen(state, unit, Modifier.weight(1f), actions)
                    Spacer(Modifier.height(4.dp))
                    Column(Modifier.height(minOf(row * 7, maxOf(0.dp, tall - 112.dp))).verticalScroll(rememberScrollState())) {
                        rows(compact + numbers, row, compact.size)
                    }
                }
            } else {
                val short = tall < 540.dp
                val row = if (short) 48.dp else (tall - 130.dp) / 9
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 6.dp)
                        .then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                ) {
                    Screen(state, unit, if (short) Modifier.height(124.dp) else Modifier.weight(1f), actions)
                    Spacer(Modifier.height(4.dp))
                    // SHIFT, ALPHA and the keys either side of the round pad.
                    Row(Modifier.fillMaxWidth().height(row * 2)) {
                        @Composable
                        fun RowScope.side(keys: List<Key>) = Column(Modifier.weight(2f)) {
                            keys.chunked(2).forEach { pair ->
                                Row(Modifier.weight(1f)) { pair.forEach { key -> Cap(key, tap(key), lit(key)) } }
                            }
                        }
                        side(top.take(3) + integral)
                        Pad(state, Modifier.weight(2f).fillMaxSize())
                        side(listOf(mode, graph, inverse, logBase))
                    }
                    rows(science + numbers, row, science.size)
                }
            }
        }
    }
}

/** A key: the two small words, then the button. */
@Composable
private fun RowScope.Cap(key: Key, click: () -> Unit, lit: Boolean = false, big: Boolean = false) {
    Column(Modifier.weight(1f).fillMaxSize().padding(horizontal = 2.dp)) {
        Row(Modifier.fillMaxWidth().height(13.dp), Arrangement.Center, Alignment.CenterVertically) {
            Text(key.shifted, fontSize = 9.sp, lineHeight = 10.sp, color = SHIFTED, maxLines = 1, softWrap = false)
            if (key.shifted.isNotEmpty() && key.alphad.isNotEmpty()) Spacer(Modifier.width(3.dp))
            Text(key.alphad, fontSize = 9.sp, lineHeight = 10.sp, color = ALPHAD, maxLines = 1, softWrap = false)
        }
        val face = key.face
        val name = key.words
        val ink = if (face == SHIFTED || face == ALPHAD) Color(0xFF17191D) else Color.White
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = 2.dp).clip(RoundedCornerShape(10.dp)).background(face)
                .then(if (lit) Modifier.border(3.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier)
                .clickable(onClick = click)
                .then(if (name != null) Modifier.semantics { contentDescription = name } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (key.art != null) KeyArt(key.art, ink)
            else Text(key.label, maxLines = 1, softWrap = false, fontSize = if (big) 19.sp else 13.sp, color = ink)
        }
    }
}

/** An empty place in a drawing on a key: where the numbers will go. */
@Composable
private fun Slot(ink: Color, wide: Int = 8, tall: Int = 9, modifier: Modifier = Modifier) {
    Box(modifier.size(wide.dp, tall.dp).border(1.dp, ink))
}

@Composable
private fun Mark(text: String, ink: Color, size: Int = 15, modifier: Modifier = Modifier) {
    Text(text, modifier, color = ink, fontSize = size.sp, lineHeight = (size + 2).sp, maxLines = 1, softWrap = false)
}

/** The keys that write a shape show the shape, as on a school calculator. */
@Composable
private fun KeyArt(kind: String, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        when (kind) {
            "fraction" -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Slot(ink, 9, 7)
                Box(Modifier.size(15.dp, 1.5.dp).background(ink))
                Slot(ink, 9, 7)
            }
            "root" -> {
                Mark("√", ink, 18)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.size(12.dp, 1.5.dp).background(ink))
                    Slot(ink, 9, 10, Modifier.padding(start = 1.dp))
                }
            }
            "square", "inverse" -> {
                Mark("x", ink, 16)
                Mark(if (kind == "square") "2" else "−1", ink, 10, Modifier.padding(bottom = 8.dp))
            }
            "power" -> {
                Mark("x", ink, 16)
                Slot(ink, 7, 7, Modifier.padding(bottom = 8.dp))
            }
            "logbase" -> {
                Mark("log", ink, 12)
                Slot(ink, 6, 6, Modifier.padding(top = 8.dp))
                Slot(ink, 8, 10, Modifier.padding(start = 2.dp))
            }
            "integral" -> {
                Mark("∫", ink, 19)
                Slot(ink)
                Mark("dx", ink, 11)
            }
            // The key that takes back one thing: a flag with a cross in it.
            "delete" -> Canvas(Modifier.size(26.dp, 16.dp)) {
                val w = size.width
                val h = size.height
                val flag = Path().apply {
                    moveTo(0f, h / 2)
                    lineTo(w * 0.3f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h)
                    lineTo(w * 0.3f, h)
                    close()
                }
                drawPath(flag, ink, style = Stroke(1.6.dp.toPx()))
                drawLine(ink, Offset(w * 0.48f, h * 0.27f), Offset(w * 0.8f, h * 0.73f), 1.6.dp.toPx())
                drawLine(ink, Offset(w * 0.8f, h * 0.27f), Offset(w * 0.48f, h * 0.73f), 1.6.dp.toPx())
            }
        }
    }
}

/** The round pad that moves the cursor. */
@Composable
private fun Pad(state: CalcState, modifier: Modifier) {
    Box(modifier.padding(4.dp).clip(RoundedCornerShape(28.dp)).background(KEY)) {
        @Composable
        fun BoxScope.side(at: Alignment, mark: String, name: String, click: () -> Unit) {
            Box(
                Modifier.align(at).size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = click)
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { Text(mark, fontSize = 18.sp, color = Color(0xFFD0D0D4)) }
        }
        side(Alignment.TopCenter, "▲", tr("Up", "أعلى")) { state.vertical(true) }
        side(Alignment.BottomCenter, "▼", tr("Down", "أسفل")) { state.vertical(false) }
        side(Alignment.CenterStart, "◀", tr("Left", "يسار")) { state.move(false) }
        side(Alignment.CenterEnd, "▶", tr("Right", "يمين")) { state.move(true) }
        Box(Modifier.align(Alignment.Center).size(16.dp).clip(RoundedCornerShape(8.dp)).background(BODY))
    }
}
