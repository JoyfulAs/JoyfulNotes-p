package app.inkpdf.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Calc
import app.inkpdf.model.CalcError
import app.inkpdf.model.CalcTools
import app.inkpdf.model.Complex
import app.inkpdf.model.Exact
import app.inkpdf.model.Template
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

internal val BODY = Color(0xFF17191D)
internal val SCREEN = Color(0xFFDCE8DF)
internal val SCREEN_INK = Color(0xFF101418)
internal val KEY = Color(0xFF4A4A52)
internal val DIGIT = Color(0xFF2A2C36)
internal val SHIFTED = Color(0xFFFFC52F)
internal val ALPHAD = Color(0xFFAE94F5)
internal val CLEAR = Color(0xFFE8904C)

internal fun unitOf(model: AppViewModel) =
    AngleUnit.entries.firstOrNull { it.name == model.settings.calcUnit } ?: AngleUnit.DEG

internal val TITLES = mapOf(
    "keys" to ("Calculator" to "الآلة الحاسبة"), "modes" to ("Mode" to "الوضع"), "graph" to ("Graph" to "الرسم"),
    "solve" to ("Equations" to "المعادلات"), "matrix" to ("Matrices" to "المصفوفات"), "stats" to ("Statistics" to "الإحصاء"),
    "units" to ("Units" to "الوحدات"), "const" to ("Constants" to "الثوابت"), "si" to ("Prefixes" to "البادئات"),
    "distr" to ("Distributions" to "التوزيعات"), "complex" to ("Complex" to "الأعداد المركبة"),
    "history" to ("History" to "السجل"), "help" to ("Help" to "المساعدة"),
)

/** The pale screen: what is switched on, the line being written, and its answer with what can be done with it. */
@Composable
internal fun Screen(state: CalcState, unit: AngleUnit, modifier: Modifier, actions: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        // A low screen has smaller writing, so the line and its answer both stay in sight.
        val density = LocalDensity.current
        val scale = (maxHeight / 120.dp).coerceIn(0.6f, 1f)
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, minOf(density.fontScale, 1.2f) * scale),
            LocalAns provides Calc.format(state.ansShown),
        ) { Lines(state, unit, Modifier.fillMaxSize(), maxHeight, actions) }
    }
}

@Composable
private fun Lines(state: CalcState, unit: AngleUnit, modifier: Modifier, height: Dp, actions: @Composable () -> Unit) {
    // A low screen gives up its margins, and the room kept for an answer, to the line being written.
    val low = height < 130.dp
    Column(
        modifier.fillMaxWidth().padding(top = if (low) 4.dp else 6.dp).clip(RoundedCornerShape(12.dp)).background(SCREEN)
            .padding(horizontal = 8.dp, vertical = if (low) 4.dp else 8.dp),
    ) {
        // What is switched on, as the small words along the top of a calculator's screen.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOfNotNull(
                "S".takeIf { state.shift }, "A".takeIf { state.alpha }, "2nd".takeIf { state.second }, "hyp".takeIf { state.hyp }, state.waiting,
                "M".takeIf { state.memory != Complex(0.0) }, unit.name,
            ).forEach { Text(it, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SCREEN_INK) }
        }
        val across = rememberScrollState()
        val changes = state.changes
        LaunchedEffect(changes, across.maxValue) {
            // Keeps the cursor in sight while typing at the end.
            if (state.input.row === state.input.root && state.input.index == state.input.root.items.size) across.scrollTo(across.maxValue)
        }
        Box(Modifier.weight(1f).fillMaxWidth().horizontalScroll(across), contentAlignment = Alignment.CenterStart) {
            androidx.compose.runtime.key(changes) {
                // Powers, roots and fractions stand taller than figures: the whole line shrinks to fit, never cut.
                Box(Modifier.shrinkToFit()) {
                    MathLine(state.input.root, if (state.finished) null else state.input.row, state.input.index, 22f, SCREEN_INK)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            if (state.value != null || state.words != null) actions()
            Column(Modifier.weight(1f)) { Answer(state, height * 0.34f, keepRoom = !low) }
        }
    }
}

@Composable
private fun ColumnScope.Answer(state: CalcState, most: Dp, keepRoom: Boolean) {
    val label = tr("Answer", "الإجابة")
    val wrong = state.error
    val words = state.words
    val value = state.value
    var spoken = ""
    Box(Modifier.align(Alignment.End).heightIn(max = most).horizontalScroll(rememberScrollState())) {
        Box(Modifier.shrinkToFit()) { when {
            wrong != null -> Text(
                when (wrong) {
                    CalcError.Kind.SYNTAX -> tr("Syntax error: check what you typed", "خطأ في الكتابة: راجع ما كتبته")
                    CalcError.Kind.DIVIDE_BY_ZERO -> tr("Cannot divide by zero", "لا يمكن القسمة على صفر")
                    CalcError.Kind.MATH -> tr("No answer here", "لا توجد إجابة هنا")
                },
                fontSize = 15.sp, color = Color(0xFFB3261E),
            )
            words != null -> {
                spoken = words
                Text(words, fontSize = 20.sp, color = SCREEN_INK, fontWeight = FontWeight.SemiBold)
            }
            value != null -> {
                spoken = Calc.format(value)
                Value(value, state)
            }
            else -> if (keepRoom) Text("", fontSize = 30.sp)
        } }
        Box(Modifier.size(1.dp).semantics { contentDescription = "$label $spoken" })
    }
}

/** Draws what is taller than its place smaller, whole, instead of squeezing or cutting it. */
private fun Modifier.shrinkToFit() = layout { measurable, constraints ->
    val whole = measurable.measure(Constraints())
    val scale = if (constraints.hasBoundedHeight && whole.height > constraints.maxHeight) {
        constraints.maxHeight.toFloat() / whole.height
    } else 1f
    layout((whole.width * scale).roundToInt(), (whole.height * scale).roundToInt()) {
        whole.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** A number as the chosen writing has it: a stacked fraction, a root, degrees, or plain figures. */
@Composable
private fun Value(value: Complex, state: CalcState) {
    @Composable
    fun plain(text: String) = Text(text, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = SCREEN_INK, maxLines = 1, softWrap = false, textAlign = TextAlign.End)
    if (!value.isReal) return plain(Calc.format(value))
    val v = value.re
    @Composable
    fun fraction(form: Exact.Form, whole: String = "") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (form.negative) plain("−")
            if (whole.isNotEmpty()) plain(whole)
            val bottom = form.bottom
            if (bottom == null) plain(form.top)
            else Stacked(SCREEN_INK, { Text(form.top, fontSize = 20.sp, color = SCREEN_INK) }, { Text(bottom, fontSize = 20.sp, color = SCREEN_INK) })
        }
    }
    when (state.writing) {
        Writing.EXACT -> Exact.of(v)?.let { fraction(it) } ?: plain(Calc.format(v))
        Writing.DECIMAL -> plain(Calc.format(v))
        Writing.MIXED -> {
            val part = Exact.of(abs(v) - floor(abs(v)))
            if (abs(v) >= 1 && part != null && part.bottom != null) fraction(part.copy(negative = v < 0), Calc.format(floor(abs(v))))
            else Exact.of(v)?.let { fraction(it) } ?: plain(Calc.format(v))
        }
        Writing.ENGINEERING -> plain(Exact.engineering(v, state.engineeringShift))
        Writing.SEXAGESIMAL -> plain(Exact.sexagesimal(v))
    }
}

private val LETTER_KEYS = listOf(
    listOf("7", "8", "9", "÷", "⌫"),
    listOf("4", "5", "6", "×", "AC"),
    listOf("1", "2", "3", "−", "√"),
    listOf("0", ".", "◀", "▶", "✓"),
)

/** CALC: a value for each letter in the line. */
@Composable
internal fun AskLetters(model: AppViewModel) {
    val state = model.calc
    val typed = remember(state.asking) { state.asking.associateWith { mutableStateOf("") } }
    // The first letter is ready to be typed with the calculator's keys, under the boxes.
    val typist = remember(state.asking) { Typist().apply { state.asking.firstOrNull()?.let { pick(it, "") } } }
    AlertDialog(
        onDismissRequest = { state.asking = emptyList() },
        title = { Text("CALC") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                typed.forEach { (name, text) -> KeyField(typist, name, "$name =", text.value, Modifier.fillMaxWidth()) }
                typist.chosen?.let { name ->
                    MiniKeys(LETTER_KEYS, 36.dp) { key ->
                        val text = typed[name]
                        if (key == "✓") typist.chosen = null
                        else if (text != null) text.value = typist.press(if (key == "√") "√(" else key, text.value)
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                typed.forEach { (name, text) ->
                    val made = runCatching { Calc.evaluate(text.value, unitOf(model)) }.getOrNull()
                    if (made != null) state.letters[name] = made
                }
                state.asking = emptyList()
                state.work(unitOf(model))
            }) { Text(tr("Work it out", "احسب")) }
        },
        dismissButton = { TextButton({ state.asking = emptyList() }) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/** A line of a list; tapping it does something. */
@Composable
private fun Line(text: String, click: (() -> Unit)? = null) {
    Text(
        text, Modifier.fillMaxWidth().then(if (click != null) Modifier.clickable(onClick = click) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
        fontSize = 15.sp,
    )
}

@Composable
private fun Listing(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 4.dp), content = content)
}

@Composable
internal fun Page(model: AppViewModel) {
    val state = model.calc
    fun insert(shown: String, code: String = shown) {
        state.page = "keys"
        state.type(shown, code)
    }
    when (state.page) {
        "graph" -> GraphPage(state.graph)
        "solve" -> SolverPage(state.solver)
        "matrix" -> MatrixPage(state.matrices)
        "stats" -> DataPage(state.data)
        "units" -> UnitPage(state.units)
        "modes" -> Listing {
            listOf("keys", "graph", "solve", "matrix", "stats", "distr", "complex", "units", "const", "history", "help").forEach { id ->
                val name = TITLES.getValue(id)
                Line(tr(name.first, name.second)) { state.page = id }
            }
        }
        "const" -> Listing {
            CONSTANTS.forEach { text ->
                // "c = 2.99792458E8 m/s": the number goes into the line.
                Line(text) { insert(text.substringBefore(" ="), "(" + text.substringAfter("= ").substringBefore(' ') + ")") }
            }
        }
        "si" -> Listing {
            listOf("T" to 12, "G" to 9, "M" to 6, "k" to 3, "c" to -2, "m" to -3, "µ" to -6, "n" to -9, "p" to -12).forEach { (name, power) ->
                Line("$name   ×10^$power") { insert("×10^$power ", "*10^($power)") }
            }
        }
        "history" -> Listing {
            if (state.history.isEmpty()) Line(tr("Nothing worked out yet.", "لم تُحسب أي عملية بعد."))
            state.history.asReversed().forEach { done ->
                Column(Modifier.fillMaxWidth().clickable { state.bring(done); state.page = "keys" }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(Modifier.horizontalScroll(rememberScrollState())) { MathLine(done.input.root, null, 0, 16f, Color.White) }
                        Text("= ${done.shown}", Modifier.fillMaxWidth(), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        "complex" -> Listing {
            val z = state.answer
            Line(tr("Type i with SHIFT ENG and ∠ with SHIFT (−). The last answer:", "اكتب i بـ SHIFT ENG و ∠ بـ SHIFT (−). الإجابة الأخيرة:"))
            Line("z = ${Calc.format(z)}")
            Line("|z| = ${Calc.format(z.modulus)}")
            val angle = kotlin.math.atan2(z.im, z.re)
            Line("arg z = ${Calc.format(angle * unitOf(model).perTurn / (2 * Math.PI))} ${unitOf(model).name}")
            Line("z̄ = ${Calc.format(Complex(z.re, 0.0 - z.im))}")
            Line("z² = ${Calc.format(z * z)}")
        }
        "distr" -> Distributions()
        else -> Listing {
            listOf(
                "SHIFT / ALPHA" to tr("press first for the yellow or purple word above a key", "اضغطه أولاً للكلمة الصفراء أو البنفسجية فوق الزر"),
                "▲▼◀▶" to tr("move inside fractions and roots; ▲ also brings back earlier work", "للتحرك داخل الكسور والجذور، و▲ يعيد العمليات السابقة"),
                "CALC" to tr("asks for A, B, x… and works the line out", "يطلب قيم A و B و x… ثم يحسب"),
                "SOLVE" to tr("finds x; write = with ALPHA CALC", "يوجد x، واكتب = بـ ALPHA CALC"),
                "STO / RCL" to tr("then a letter key, to keep or bring back a number", "ثم زر الحرف لحفظ عدد أو استرجاعه"),
                "S⇔D" to tr("fraction or root ⇔ decimal", "كسر أو جذر ⇔ عشري"),
                "∫ Σ Π lim" to tr("use x as their letter", "تستخدم الحرف x"),
            ).forEach { (key, what) -> Line("$key — $what") }
        }
    }
}

@Composable
private fun Distributions() {
    var kind by remember { mutableStateOf("normal") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var third by remember { mutableStateOf("") }
    val typist = remember { Typist() }
    fun read(name: String) = when (name) { "0" -> first; "1" -> second; else -> third }
    fun write(name: String, text: String) {
        when (name) {
            "0" -> first = text
            "1" -> second = text
            else -> third = text
        }
    }
    fun number(text: String) = runCatching { Calc.evaluate(text).re }.getOrNull()
    Keyed(typist, ::read, ::write) { Listing {
        Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
            listOf("normal" to tr("Normal", "الطبيعي"), "binomial" to tr("Binomial", "ذو الحدين"), "poisson" to tr("Poisson", "بواسون")).forEach { (id, name) ->
                TextButton({ kind = id; first = ""; second = ""; third = ""; typist.chosen = null }) { Text(name, fontWeight = if (kind == id) FontWeight.Bold else FontWeight.Normal) }
            }
        }
        val names = when (kind) {
            "normal" -> listOf("x", "μ", "σ")
            "binomial" -> listOf("k", "n", "p")
            else -> listOf("k", "λ")
        }
        names.forEachIndexed { i, name ->
            val text = listOf(first, second, third)[i]
            KeyField(typist, "$i", name, text, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp))
        }
        val a = number(first)
        val b = number(second)
        val c = number(third)
        if (kind == "normal" && a != null && b != null && c != null) {
            val below = CalcTools.normal(a, b, c)
            if (below.isFinite()) {
                Line("P(X ≤ $first) = ${Calc.format(below)}")
                Line("P(X > $first) = ${Calc.format(1 - below)}")
            }
        }
        if (a != null && b != null && a == floor(a) && a >= 0) {
            val k = a.toInt().coerceAtMost(100_000)
            val exact = when {
                kind == "binomial" && c != null -> { j: Int -> CalcTools.binomial(j, b.toInt(), c) }
                kind == "poisson" -> { j: Int -> CalcTools.poisson(j, b) }
                else -> null
            }
            if (exact != null && exact(k).isFinite()) {
                Line("P(X = $k) = ${Calc.format(exact(k))}")
                Line("P(X ≤ $k) = ${Calc.format((0..k).sumOf { j -> exact(j).takeIf { it.isFinite() } ?: 0.0 })}")
            }
        }
    } }
}
