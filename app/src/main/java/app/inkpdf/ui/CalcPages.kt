package app.inkpdf.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Calc
import app.inkpdf.model.CalcError
import app.inkpdf.model.CalcTools
import app.inkpdf.model.Formula
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

class GraphState {
    var first by mutableStateOf("x^2-4")
    var second by mutableStateOf("")
    var from by mutableStateOf("0")
    var to by mutableStateOf("2")

    // The middle of the view, and how many dp one unit takes.
    var x by mutableStateOf(0.0)
    var y by mutableStateOf(0.0)
    var zoom by mutableStateOf(36.0)
    var trace by mutableStateOf<Double?>(null)
}

class SolverState {
    var kind by mutableStateOf("2") // a polynomial's degree, or "s2", "s3", "s4" equations together
    val cells = mutableStateListOf<String>().apply { repeat(20) { add("") } }
}

class MatrixState {
    var size by mutableStateOf(2)
    val a = mutableStateListOf<String>().apply { repeat(9) { add("") } }
    val b = mutableStateListOf<String>().apply { repeat(9) { add("") } }
    var work by mutableStateOf("det")
}

class DataState {
    var x by mutableStateOf("")
    var y by mutableStateOf("")
}

class UnitState {
    var kind by mutableStateOf("length")
    var from by mutableStateOf(0)
    var to by mutableStateOf(1)
    var value by mutableStateOf("1")
}

/** A number typed into a box, which may be a sum such as 1/2 or √2; null until it is one. */
private fun number(text: String): Double? = if (text.isBlank()) null else try {
    Calc.evaluate(text, AngleUnit.RAD).takeIf { it.isReal }?.re
} catch (e: CalcError) {
    null
}

private fun formula(text: String): Formula? = if (text.isBlank()) null else try {
    Calc.parse(text, AngleUnit.RAD)
} catch (e: CalcError) {
    null
}

private fun show(v: Double) = if (v.isFinite()) Calc.format(if (abs(v) < 1e-10) 0.0 else v) else "—"

@Composable
private fun Result(text: String) {
    Text(text, Modifier.fillMaxWidth(), fontSize = 17.sp, style = TextStyle(textDirection = TextDirection.Ltr))
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Scrolling(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp), content = content,
    )
}

@Composable
private fun Chips(choices: List<Pair<String, String>>, chosen: String, choose: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        choices.forEach { (id, name) -> FilterChip(chosen == id, { choose(id) }, { Text(name) }) }
    }
}

private val SECOND_CURVE = Color(0xFF2D8CF0)

private val GRAPH_KEYS = listOf(
    listOf("x", "^", "^2", "(", ")", "⌫"),
    listOf("sin", "cos", "tan", "√", "|x|", "AC"),
    listOf("7", "8", "9", "÷", "ln", "log"),
    listOf("4", "5", "6", "×", "π", "e"),
    listOf("1", "2", "3", "−", "◀", "▶"),
    listOf("0", ".", "+", "✓"),
)

/** What a graph key writes into the formula. */
private fun written(key: String) = when (key) {
    "sin", "cos", "tan", "ln", "log" -> "$key("
    "√" -> "√("
    "|x|" -> "abs("
    else -> key
}

@Composable
internal fun GraphPage(state: GraphState) {
    val typist = remember { Typist() }
    fun read(name: String) = when (name) { "f" -> state.first; "g" -> state.second; "a" -> state.from; else -> state.to }
    fun write(name: String, text: String) {
        when (name) {
            "f" -> state.first = text
            "g" -> state.second = text
            "a" -> state.from = text
            else -> state.to = text
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = (maxHeight * 0.56f / GRAPH_KEYS.size).coerceIn(24.dp, 40.dp)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { GraphView(state, typist) }
            typist.chosen?.let { name ->
                MiniKeys(GRAPH_KEYS, height) { key ->
                    if (key == "✓") typist.chosen = null else write(name, typist.press(written(key), read(name)))
                }
            }
        }
    }
}

@Composable
private fun GraphView(state: GraphState, typist: Typist) {
    val colors = MaterialTheme.colorScheme
    val first = remember(state.first) { formula(state.first) }
    val second = remember(state.second) { formula(state.second) }
    val a = number(state.from)
    val b = number(state.to)

    Scrolling {
        KeyField(typist, "f", "y = f(x)", state.first, Modifier.fillMaxWidth(), state.first.isNotBlank() && first == null)
        KeyField(typist, "g", "y = g(x)", state.second, Modifier.fillMaxWidth(), state.second.isNotBlank() && second == null)
        val label = tr("Graph", "الرسم البياني")
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(
                Modifier.fillMaxWidth().height(if (typist.chosen == null) 300.dp else 150.dp).clipToBounds().semantics { contentDescription = label }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            state.zoom = (state.zoom * zoom).coerceIn(0.01, 5000.0)
                            state.x -= pan.x / density / state.zoom
                            state.y += pan.y / density / state.zoom
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { state.trace = state.x + (it.x - size.width / 2) / density / state.zoom }
                    }
            ) {
                val scale = state.zoom * density
                fun across(x: Double) = (size.width / 2 + (x - state.x) * scale).toFloat()
                fun down(y: Double) = (size.height / 2 - (y - state.y) * scale).toFloat()
                // Grid lines every 1, 2 or 5 of a power of ten, about 50 dp apart.
                val wanted = 50 / state.zoom
                val power = 10.0.pow(floor(log10(wanted)))
                val step = power * listOf(1, 2, 5, 10).first { it * power >= wanted }
                val grid = colors.onSurface.copy(alpha = 0.1f)
                val axis = colors.onSurface.copy(alpha = 0.55f)
                val paint = android.graphics.Paint().apply {
                    color = colors.onSurfaceVariant.toArgb()
                    textSize = 11 * density
                    isAntiAlias = true
                }
                val left = state.x - size.width / 2 / scale
                var x = floor(left / step) * step
                val zeroDown = down(0.0).coerceIn(12 * density, size.height - 2 * density)
                while (across(x) <= size.width) {
                    drawLine(if (abs(x) < step / 2) axis else grid, Offset(across(x), 0f), Offset(across(x), size.height))
                    if (abs(x) > step / 2) drawIntoCanvas { it.nativeCanvas.drawText(show(x), across(x) + 2 * density, zeroDown - 2 * density, paint) }
                    x += step
                }
                var y = floor((state.y - size.height / 2 / scale) / step) * step
                val zeroAcross = across(0.0).coerceIn(2 * density, size.width - 30 * density)
                while (down(y) >= 0) {
                    drawLine(if (abs(y) < step / 2) axis else grid, Offset(0f, down(y)), Offset(size.width, down(y)))
                    if (abs(y) > step / 2) drawIntoCanvas { it.nativeCanvas.drawText(show(y), zeroAcross + 2 * density, down(y) - 2 * density, paint) }
                    y += step
                }
                fun curve(f: Formula, color: Color) {
                    val path = Path()
                    var drawing = false
                    var last = 0f
                    var column = 0f
                    while (column <= size.width) {
                        val value = CalcTools.value(f, left + column / scale)
                        val at = down(value)
                        // The pen lifts where there is no value, and across a jump as in 1/x.
                        if (value.isNaN() || (drawing && abs(at - last) > size.height)) drawing = false
                        if (!value.isNaN()) {
                            val kept = at.coerceIn(-size.height, 2 * size.height)
                            if (drawing) path.lineTo(column, kept) else path.moveTo(column, kept)
                            drawing = true
                            last = at
                        }
                        column += 2
                    }
                    drawPath(path, color, style = Stroke(2.5f * density))
                }
                first?.let { curve(it, colors.primary) }
                second?.let { curve(it, SECOND_CURVE) }
                state.trace?.let { t ->
                    drawLine(axis, Offset(across(t), 0f), Offset(across(t), size.height), density)
                    first?.let { CalcTools.value(it, t) }?.takeIf { !it.isNaN() }?.let { drawCircle(colors.primary, 5 * density, Offset(across(t), down(it))) }
                    second?.let { CalcTools.value(it, t) }?.takeIf { !it.isNaN() }?.let { drawCircle(SECOND_CURVE, 5 * density, Offset(across(t), down(it))) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Drag to move, pinch to zoom, tap for values. Angles are in radians.", "اسحب للتحريك، وقرّب بإصبعين، وانقر لمعرفة القيم. الزوايا بالراديان."),
                Modifier.weight(1f), fontSize = 13.sp, color = colors.onSurfaceVariant,
            )
            TextButton({ state.x = 0.0; state.y = 0.0; state.zoom = 36.0; state.trace = null }) { Text(tr("Reset", "إعادة الضبط")) }
        }
        state.trace?.let { t ->
            first?.let { Result("x = ${show(t)}   f = ${show(CalcTools.value(it, t))}   f′ = ${show(CalcTools.slope(it, t))}") }
            second?.let { Result("x = ${show(t)}   g = ${show(CalcTools.value(it, t))}   g′ = ${show(CalcTools.slope(it, t))}") }
        }
        Text(tr("Between two values of x", "بين قيمتين لـ x"), fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyField(typist, "a", "a", state.from, Modifier.weight(1f))
            KeyField(typist, "b", "b", state.to, Modifier.weight(1f))
        }
        if (first != null && a != null && b != null && a != b) {
            val low = minOf(a, b)
            val high = maxOf(a, b)
            Result("∫f dx = ${show(CalcTools.integral(first, a, b))}")
            Result("f(a) = ${show(CalcTools.value(first, a))},  f(b) = ${show(CalcTools.value(first, b))}")
            Result("f′(a) = ${show(CalcTools.slope(first, a))},  f′(b) = ${show(CalcTools.slope(first, b))}")
            val zeros = CalcTools.zeros(first, low, high)
            Result(tr("f(x) = 0 at: ", "f(x) = 0 عند: ") + zeros.joinToString { show(it) }.ifEmpty { "—" })
            val turns = CalcTools.zeros({ CalcTools.slope(first, it) }, low, high)
            Result(tr("Turning points: ", "نقاط الانقلاب: ") + turns.joinToString { "(${show(it)}, ${show(CalcTools.value(first, it))})" }.ifEmpty { "—" })
            if (second != null) {
                val meet = CalcTools.zeros({ CalcTools.value(first, it) - CalcTools.value(second, it) }, low, high)
                Result(tr("f meets g at: ", "f تقطع g عند: ") + meet.joinToString { "(${show(it)}, ${show(CalcTools.value(first, it))})" }.ifEmpty { "—" })
                Result("∫(f − g) dx = ${show(CalcTools.integral(first, a, b) - CalcTools.integral(second, a, b))}")
            }
        }
    }
}

private val POWERS = listOf("", "x", "x²", "x³", "x⁴")
private val UNKNOWNS = listOf("x", "y", "z", "w")

@Composable
internal fun SolverPage(state: SolverState) {
    val together = state.kind.startsWith("s")
    val n = state.kind.removePrefix("s").toInt()
    val typist = remember { Typist() }
    // Another kind of equation has other boxes, so the keys wait for one to be picked.
    LaunchedEffect(state.kind) { typist.chosen = null }
    Keyed(typist, { state.cells[it.toInt()] }, { name, text -> state.cells[name.toInt()] = text }) { Scrolling {
        Note(tr("One equation with powers of x", "معادلة واحدة بقوى x"))
        Chips(listOf("1" to "x", "2" to "x²", "3" to "x³", "4" to "x⁴"), state.kind) { state.kind = it }
        Note(tr("Equations solved together", "معادلات آنية"))
        Chips(listOf("s2" to "x, y", "s3" to "x, y, z", "s4" to "x, y, z, w"), state.kind) { state.kind = it }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (together) {
                    repeat(n) { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(n + 1) { c ->
                                val i = r * 5 + c
                                KeyField(typist, "$i", if (c < n) UNKNOWNS[c] else "=", state.cells[i], Modifier.weight(1f))
                            }
                        }
                    }
                    val rows = (0 until n).map { r -> (0..n).map { c -> state.cells[r * 5 + c].let { if (it.isBlank()) 0.0 else number(it) } } }
                    if ((0 until n).any { r -> (0..n).any { state.cells[r * 5 + it].isNotBlank() } } && rows.all { row -> row.all { it != null } }) {
                        val answers = CalcTools.solve(rows.map { row -> row.map { it!! } })
                        if (answers == null) Result(tr("No single answer: the equations repeat or contradict each other.", "لا يوجد حل وحيد: المعادلات متكررة أو متناقضة."))
                        else answers.forEachIndexed { i, v -> Result("${UNKNOWNS[i]} = ${show(v)}" + (Calc.fraction(v)?.let { "  ($it)" } ?: "")) }
                    }
                } else {
                    // Highest power first, as it is written.
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (n downTo 0).forEach { power ->
                            KeyField(typist, "$power", POWERS[power].ifEmpty { "c" }, state.cells[power], Modifier.weight(1f))
                        }
                    }
                    Result((n downTo 0).joinToString(" + ") { "(${state.cells[it].ifBlank { "0" }})${POWERS[it]}" } + " = 0")
                    val values = (n downTo 0).map { state.cells[it].let { t -> if (t.isBlank()) 0.0 else number(t) } }
                    if (values.all { it != null }) {
                        CalcTools.roots(values.map { it!! })?.forEachIndexed { i, z ->
                            val fraction = if (z.isReal) Calc.fraction(z.re)?.let { "  ($it)" } else null
                            Result("x${"₁₂₃₄"[i]} = ${Calc.format(z)}${fraction.orEmpty()}")
                        }
                        CalcTools.signs(values.map { it!! })?.let { (above, below) ->
                            Result("> 0:  $above")
                            Result("< 0:  $below")
                        }
                        if (n == 2 && values[0] != 0.0) {
                            val (p, q, r) = values.map { it!! }
                            Result("Δ = ${show(q * q - 4 * p * r)}")
                            Result(tr("Vertex: ", "رأس المنحنى: ") + "(${show(-q / (2 * p))}, ${show(r - q * q / (4 * p))})")
                        }
                    }
                }
            }
        }
    } }
}

@Composable
private fun Grid(typist: Typist, cells: List<String>, size: Int, name: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(size) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(size) { c ->
                    val i = r * 3 + c
                    KeyField(typist, "$name$i", "$name${r + 1}${c + 1}", cells[i], Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MatrixResult(m: List<List<Double>>) {
    m.forEach { row ->
        Text("[ " + row.joinToString("    ") { show(it) } + " ]", fontFamily = FontFamily.Monospace, style = TextStyle(textDirection = TextDirection.Ltr))
    }
}

@Composable
internal fun MatrixPage(state: MatrixState) {
    val size = state.size
    fun read(cells: List<String>): List<List<Double>>? {
        val rows = (0 until size).map { r -> (0 until size).map { c -> cells[r * 3 + c].let { if (it.isBlank()) 0.0 else number(it) } } }
        return if (rows.all { row -> row.all { it != null } }) rows.map { row -> row.map { it!! } } else null
    }
    val two = state.work in listOf("+", "−", "×", "vectors")
    val typist = remember { Typist() }
    LaunchedEffect(state.work, size) { typist.chosen = null }
    // A box is named by its matrix and its place: a4, b0.
    fun cells(name: String) = if (name[0] == 'a') state.a else state.b
    Keyed(typist, { cells(it)[it.drop(1).toInt()] }, { name, text -> cells(name)[name.drop(1).toInt()] = text }) { Scrolling {
        Chips(listOf("2" to "2×2", "3" to "3×3"), size.toString()) { state.size = it.toInt() }
        Chips(
            listOf(
                "det" to tr("Determinant", "المحدد"), "inverse" to tr("Inverse", "المعكوس"), "transpose" to tr("Transpose", "المدوّر"),
                "+" to "A + B", "−" to "A − B", "×" to "A × B", "vectors" to tr("Vectors", "المتجهات"),
            ),
            state.work,
        ) { state.work = it }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.work == "vectors") {
                    listOf(state.a to "a", state.b to "b").forEach { (cells, name) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(size) { c -> KeyField(typist, "$name$c", "$name ${UNKNOWNS[c]}", cells[c], Modifier.weight(1f)) }
                        }
                    }
                } else {
                    Grid(typist, state.a, size, "a")
                    if (two) Grid(typist, state.b, size, "b")
                }
                val a = read(state.a)
                val b = read(state.b)
                // Nothing is worked out until something has been typed.
                if (a != null && b != null && state.a.any { it.isNotBlank() }) when (state.work) {
                    "det" -> Result("det A = ${show(CalcTools.determinant(a))}")
                    "inverse" -> CalcTools.inverse(a)?.let { MatrixResult(it) } ?: Result(tr("No inverse: the determinant is 0.", "لا يوجد معكوس: المحدد يساوي صفراً."))
                    "transpose" -> MatrixResult(CalcTools.transpose(a))
                    "+" -> MatrixResult(CalcTools.add(a, b))
                    "−" -> MatrixResult(CalcTools.add(a, b, -1.0))
                    "×" -> MatrixResult(CalcTools.multiply(a, b))
                    else -> {
                        val u = a[0]
                        val v = b[0]
                        val dot = CalcTools.dot(u, v)
                        val lu = kotlin.math.sqrt(CalcTools.dot(u, u))
                        val lv = kotlin.math.sqrt(CalcTools.dot(v, v))
                        Result("|a| = ${show(lu)}   |b| = ${show(lv)}")
                        Result("a · b = ${show(dot)}")
                        val three = { w: List<Double> -> if (w.size == 3) w else w + 0.0 }
                        Result("a × b = (${CalcTools.cross(three(u), three(v)).joinToString { show(it) }})")
                        if (lu > 0 && lv > 0) Result("θ = ${show(Math.toDegrees(kotlin.math.acos((dot / lu / lv).coerceIn(-1.0, 1.0))))}°")
                    }
                }
            }
        }
    } }
}

private fun list(text: String): List<Double>? {
    val parts = text.split(',', ' ', ';', '\n', '،').filter { it.isNotBlank() }
    val made = parts.map { number(it) }
    return if (made.all { it != null }) made.map { it!! } else null
}

@Composable
internal fun DataPage(state: DataState) {
    val typist = remember { Typist() }
    Keyed(
        typist, { if (it == "x") state.x else state.y }, { name, text -> if (name == "x") state.x = text else state.y = text },
        LIST_KEYS,
    ) { Scrolling {
        Note(tr("Type the values with commas between them. Add y to fit a straight line.", "اكتب القيم وبينها فواصل. أضف y لإيجاد خط الانحدار."))
        val x = list(state.x)
        val y = list(state.y)
        KeyField(typist, "x", "x", state.x, Modifier.fillMaxWidth(), lines = 4, wrong = x == null)
        KeyField(typist, "y", "y", state.y, Modifier.fillMaxWidth(), lines = 4, wrong = y == null)
        CalcTools.stats(x.orEmpty())?.let { s ->
            Result("n = ${s.count}")
            Result("Σx = ${show(s.sum)}      Σx² = ${show(s.squares)}")
            Result(tr("Mean x̄ = ", "المتوسط x̄ = ") + show(s.mean))
            Result(tr("Median = ", "الوسيط = ") + show(s.median))
            Result("min = ${show(s.lowest)}      max = ${show(s.highest)}")
            Result("σ = ${show(s.spread)}      σ² = ${show(s.spread * s.spread)}")
            s.sampleSpread?.let { Result("s = ${show(it)}      s² = ${show(it * it)}") }
        }
        if (!y.isNullOrEmpty()) {
            val line = CalcTools.regression(x.orEmpty(), y)
            if (line == null) Result(tr("x and y need the same number of values, two at least.", "يجب أن يكون لـ x و y العدد نفسه من القيم، اثنتان على الأقل."))
            else {
                Result("y = ${show(line.a)} + (${show(line.b)})x")
                Result("r = ${show(line.r)}")
            }
        }
    } }
}

internal val CONSTANTS = listOf(
    "c = 2.99792458E8 m/s", "g = 9.80665 m/s²", "G = 6.6743E-11 N·m²/kg²", "h = 6.62607015E-34 J·s",
    "e = 1.602176634E-19 C", "mₑ = 9.1093837E-31 kg", "mₚ = 1.67262192E-27 kg", "mₙ = 1.67492750E-27 kg",
    "N_A = 6.02214076E23 /mol", "k_B = 1.380649E-23 J/K", "R = 8.314462618 J/(mol·K)", "F = 96485.33212 C/mol",
    "ε₀ = 8.8541878128E-12 F/m", "μ₀ = 1.25663706212E-6 T·m/A", "k = 8.9875517923E9 N·m²/C²",
)

private val UNIT_KEYS = listOf(
    listOf("7", "8", "9", "⌫", "AC"),
    listOf("4", "5", "6", "÷", "⇅"),
    listOf("1", "2", "3", "−", "π"),
    listOf("0", ".", "◀", "▶", "✓"),
)

@Composable
internal fun UnitPage(state: UnitState) {
    val typist = remember { Typist().apply { pick("value", state.value, replace = true) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = (maxHeight * 0.46f / UNIT_KEYS.size).coerceIn(24.dp, 44.dp)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { UnitView(state, typist) }
            if (typist.chosen != null) MiniKeys(UNIT_KEYS, height) { key ->
                when (key) {
                    "✓" -> typist.chosen = null
                    // The other way round.
                    "⇅" -> {
                        val from = state.from
                        state.from = state.to
                        state.to = from
                    }
                    else -> state.value = typist.press(key, state.value)
                }
            }
        }
    }
}

@Composable
private fun UnitView(state: UnitState, typist: Typist) {
    val names = listOf(
        "length" to tr("Length", "الطول"), "mass" to tr("Mass", "الكتلة"), "time" to tr("Time", "الزمن"),
        "temperature" to tr("Temperature", "الحرارة"), "speed" to tr("Speed", "السرعة"), "area" to tr("Area", "المساحة"),
        "volume" to tr("Volume", "الحجم"), "energy" to tr("Energy", "الطاقة"), "pressure" to tr("Pressure", "الضغط"),
        "angle" to tr("Angle", "الزاوية"),
    )
    val units = CalcTools.MEASURES.getValue(state.kind)
    val from = units[state.from.coerceIn(units.indices)]
    val to = units[state.to.coerceIn(units.indices)]
    Scrolling {
        Chips(names, state.kind) {
            state.kind = it
            state.from = 0
            state.to = 1
        }
        KeyField(typist, "value", tr("Value", "القيمة"), state.value, Modifier.fillMaxWidth(), replace = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column {
                Chips(units.mapIndexed { i, u -> "$i" to u.name }, units.indexOf(from).toString()) { state.from = it.toInt() }
                Text("↓", fontSize = 20.sp)
                Chips(units.mapIndexed { i, u -> "$i" to u.name }, units.indexOf(to).toString()) { state.to = it.toInt() }
            }
        }
        number(state.value)?.let { Result("${show(it)} ${from.name} = ${show(CalcTools.convert(it, from, to))} ${to.name}") }
        Spacer(Modifier.height(8.dp).width(1.dp))
        Text(tr("Constants", "الثوابت"), fontWeight = FontWeight.SemiBold)
        CONSTANTS.forEach { Result(it) }
    }
}
