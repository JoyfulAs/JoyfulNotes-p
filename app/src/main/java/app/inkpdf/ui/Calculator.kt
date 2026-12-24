package app.inkpdf.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Calc
import app.inkpdf.model.CalcError
import app.inkpdf.model.Complex
import app.inkpdf.model.Values

/** What the calculator remembers while the app is running. */
class CalcState {
    var page by mutableStateOf("calc")

    var typed by mutableStateOf("")
    var cursor by mutableStateOf(0)
    var second by mutableStateOf(false)
    var answer by mutableStateOf(Complex(0.0))
    var memory by mutableStateOf(Complex(0.0))
    var shown by mutableStateOf<Complex?>(null)
    var error by mutableStateOf<CalcError.Kind?>(null)
    var asFraction by mutableStateOf(false)
    val history = mutableStateListOf<Pair<String, String>>()

    val graph = GraphState()
    val solver = SolverState()
    val matrices = MatrixState()
    val data = DataState()
    val units = UnitState()

    fun values() = Values(answer = answer, memory = memory)

    fun put(text: String) {
        // After an answer, a sign carries on from it and a number starts afresh.
        if (shown != null) {
            typed = if (text in CARRY_ON) "Ans" else ""
            cursor = typed.length
        }
        shown = null
        error = null
        typed = typed.substring(0, cursor) + text + typed.substring(cursor)
        cursor += text.length
    }

    fun back() {
        shown = null
        error = null
        if (cursor == 0) return
        val before = typed.substring(0, cursor)
        // A function goes in one press, name and bracket together.
        val cut = WORDS.firstOrNull { before.endsWith(it) }?.length ?: 1
        typed = before.dropLast(cut) + typed.substring(cursor)
        cursor -= cut
    }

    fun move(by: Int) {
        shown = null
        cursor = (cursor + by).coerceIn(0, typed.length)
    }

    fun clear() {
        typed = ""
        cursor = 0
        shown = null
        error = null
    }

    fun work(unit: AngleUnit): Complex? {
        if (typed.isBlank()) return null
        return try {
            val made = Calc.evaluate(typed, unit, values())
            answer = made
            shown = made
            error = null
            history.add(typed to Calc.format(made))
            if (history.size > 30) history.removeAt(0)
            made
        } catch (e: CalcError) {
            error = e.kind
            null
        }
    }

    private companion object {
        val CARRY_ON = setOf("+", "−", "×", "÷", "^", "^2", "^3", "^(-1)", "!", "%")
        val WORDS = listOf(
            "asinh(", "acosh(", "atanh(", "asin(", "acos(", "atan(", "sinh(", "cosh(", "tanh(", "sin(", "cos(", "tan(",
            "logb(", "log(", "ln(", "root(", "abs(", "arg(", "conj(", "nCr(", "nPr(", "gcd(", "lcm(", "√(", "∛(", "Ans",
        )
    }
}

private val PAGES = listOf(
    "calc" to ("Calculator" to "الآلة"), "graph" to ("Graph" to "الرسم"), "solve" to ("Equations" to "المعادلات"),
    "matrix" to ("Matrices" to "المصفوفات"), "stats" to ("Statistics" to "الإحصاء"), "units" to ("Units" to "الوحدات"),
)

/** A scientific calculator with what a final school year asks for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Calculator(model: AppViewModel) {
    val state = model.calc
    BackHandler { model.calculator = false }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Centered(READABLE_WIDTH, Modifier.safeDrawingPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { model.calculator = false }) {
                        Icon(InkIcons.Back, tr("Close calculator", "إغلاق الآلة الحاسبة"))
                    }
                    // Two rows on a phone, so every part is in sight without scrolling.
                    FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), maxItemsInEachRow = 3) {
                        PAGES.forEach { (id, name) ->
                            FilterChip(state.page == id, { state.page = id }, {
                                Text(tr(name.first, name.second), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
                            }, Modifier.weight(1f))
                        }
                    }
                }
                when (state.page) {
                    "graph" -> GraphPage(state.graph)
                    "solve" -> SolverPage(state.solver)
                    "matrix" -> MatrixPage(state.matrices)
                    "stats" -> DataPage(state.data)
                    "units" -> UnitPage(state.units)
                    else -> KeysPage(model)
                }
            }
        }
    }
}

/** A key: what it says, what it types, and how it looks. */
private class Key(val label: String, val types: String = label, val strong: Boolean = false, val run: (() -> Unit)? = null)

@Composable
private fun KeysPage(model: AppViewModel) {
    val state = model.calc
    val settings = model.settings
    val unit = AngleUnit.entries.firstOrNull { it.name == settings.calcUnit } ?: AngleUnit.DEG
    val colors = MaterialTheme.colorScheme
    val two = state.second

    fun f(name: String) = Key(name, "$name(")
    fun memory(sign: Double) {
        val made = state.work(unit) ?: return
        state.memory += made * Complex(sign)
    }

    val rows = listOf(
        listOf(
            Key("2nd", strong = two) { state.second = !two },
            Key(unit.name) { settings.calcUnit = AngleUnit.entries[(unit.ordinal + 1) % 3].name },
            Key("a/b", strong = state.asFraction) { state.asFraction = !state.asFraction },
            Key("◀") { state.move(-1) },
            Key("▶") { state.move(1) },
        ),
        if (two) listOf(f("asin"), f("acos"), f("atan"), Key("eˣ", "e^"), Key("10ˣ", "10^"))
        else listOf(f("sin"), f("cos"), f("tan"), f("ln"), f("log")),
        if (two) listOf(Key("∛", "∛("), Key("x³", "^3"), f("root"), f("logb"), Key("%"))
        else listOf(Key("√", "√("), Key("x²", "^2"), Key("xʸ", "^"), Key("1/x", "^(-1)"), Key("n!", "!")),
        if (two) listOf(f("sinh"), f("cosh"), f("tanh"), f("abs"), f("arg"))
        else listOf(f("nCr"), f("nPr"), Key("π"), Key("e"), Key("i")),
        if (two) listOf(Key("MC") { state.memory = Complex(0.0) }, Key("M−") { memory(-1.0) }, f("gcd"), f("lcm"), f("conj"))
        else listOf(Key("M+") { memory(1.0) }, Key("MR", "M"), Key("("), Key(")"), Key(",")),
        listOf(Key("7"), Key("8"), Key("9"), Key("⌫") { state.back() }, Key("AC") { state.clear() }),
        listOf(Key("4"), Key("5"), Key("6"), Key("×"), Key("÷")),
        listOf(Key("1"), Key("2"), Key("3"), Key("+"), Key("−")),
        listOf(Key("0"), Key("."), Key("E"), Key("Ans"), Key("=", strong = true) { state.work(unit) }),
    )

    // Mathematics is written left to right in both languages.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // On a short screen the whole page scrolls; otherwise the keys share the room.
            val short = maxHeight < 560.dp
            Column(
                Modifier.fillMaxSize().padding(horizontal = 8.dp).then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                Arrangement.spacedBy(5.dp),
            ) {
                Display(state, if (short) Modifier.height(130.dp) else Modifier.weight(2.6f))
                rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().then(if (short) Modifier.height(40.dp) else Modifier.weight(1f).heightIn(min = 36.dp)),
                        Arrangement.spacedBy(5.dp),
                    ) {
                        row.forEach { key ->
                            val digit = key.label.length == 1 && key.label[0] in "0123456789."
                            Box(
                                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(12.dp))
                                    .background(if (key.strong) colors.primary else if (digit) colors.surfaceVariant else colors.surface)
                                    .clickable { key.run?.invoke() ?: state.put(key.types) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    key.label, fontSize = if (digit) 22.sp else 16.sp, maxLines = 1,
                                    fontWeight = if (digit) FontWeight.Medium else FontWeight.Normal,
                                    color = if (key.strong) colors.onPrimary else colors.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Display(state: CalcState, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val history = rememberScrollState()
    LaunchedEffect(state.history.size, history.maxValue) { history.scrollTo(history.maxValue) }
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        // Earlier work; a tap puts its answer back into what is being typed.
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(history), horizontalAlignment = Alignment.End) {
            state.history.forEach { (asked, got) ->
                Text(
                    "$asked = $got", Modifier.clickable { state.put(if (got.startsWith("-") || "i" in got) "($got)" else got) }.padding(vertical = 2.dp),
                    fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.End,
                )
            }
        }
        val typed = state.typed
        val line = buildAnnotatedString {
            append(typed.substring(0, state.cursor))
            withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.Light)) { append("|") }
            append(typed.substring(state.cursor))
        }
        Text(
            line, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            fontSize = 24.sp, maxLines = 1,
        )
        val answer = state.shown
        val wrong = state.error
        val text = when {
            wrong != null -> when (wrong) {
                CalcError.Kind.SYNTAX -> tr("Check what you typed", "راجع ما كتبته")
                CalcError.Kind.DIVIDE_BY_ZERO -> tr("Cannot divide by zero", "لا يمكن القسمة على صفر")
                CalcError.Kind.MATH -> tr("No answer here", "لا توجد إجابة هنا")
            }
            answer == null -> ""
            state.asFraction && answer.isReal -> Calc.fraction(answer.re) ?: Calc.format(answer)
            else -> Calc.format(answer)
        }
        val label = tr("Answer", "الإجابة")
        Text(
            text, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).semantics { contentDescription = "$label $text" },
            fontSize = if (wrong != null) 18.sp else 32.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            textAlign = TextAlign.End, color = if (wrong != null) colors.error else Color.Unspecified,
        )
    }
}
