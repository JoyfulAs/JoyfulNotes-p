package app.inkpdf.ui

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.render.Painter
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ToolSettings(settings: Settings, test: (() -> Unit)? = null, preview: @Composable () -> Unit = {}) {
    var customizing by remember { mutableStateOf(false) }
    // The bar itself stays at the head of the sheet, so each choice below shows at once.
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), Alignment.Center) { preview() }
    // Arranging the bar has the sheet to itself, so every choice sits right under the bar it changes.
    if (customizing) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Your bar, as it is now", "شريطك كما هو الآن"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                TextButton({ customizing = false }) { Text(tr("Back to pen settings", "العودة لإعدادات القلم")) }
            }
            BarSettings(settings)
        }
        return
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        when (settings.tool) {
            Tool.PEN -> Pen(settings) { customizing = true }
            Tool.HIGHLIGHT -> Highlighter(settings, test) { customizing = true }
            Tool.ERASE -> {
                Text(tr("Eraser", "الممحاة"), fontWeight = FontWeight.SemiBold)
                Chips(
                    listOf(false to tr("Whole line", "الخط كاملاً"), true to tr("Part of a line", "جزء من الخط")),
                    settings.erasePartOnly,
                ) { settings.erasePartOnly = it }
                Amount(tr("Size", "الحجم"), settings.eraserSize, 6f..48f) { settings.eraserSize = it }
                Toggle(tr("Erase highlighter only", "امسح التظليل فقط"), settings.eraseHighlightOnly) { settings.eraseHighlightOnly = it }
                Customize { customizing = true }
            }
            else -> Unit
        }
    }
}

@Composable
private fun Pen(settings: Settings, customize: () -> Unit) {
    Text(tr("Pen", "القلم"), fontWeight = FontWeight.SemiBold)
    Styles(
        listOf(
            "BALL" to tr("Ballpoint", "جاف"), "FOUNTAIN" to tr("Fountain", "حبر"),
            "CALLIGRAPHY" to tr("Calligraphy", "خط عربي"), "BRUSH" to tr("Brush", "فرشاة"),
            "PENCIL" to tr("Pencil", "رصاص"),
        ),
        settings.penNib, { settings.penNib = it },
    ) { Sample(Kind.PEN, Nib.valueOf(it), 0x161823, if (it == "BALL" || it == "PENCIL") 0.06f else 0.1f, 1f) }
    Swatches(PEN_COLORS, settings.customPen, { settings.customPen = it }, settings.penColor) { settings.penColor = it }
    Amount(tr("Width", "السُمك"), settings.penWidth, 1f..24f) { settings.penWidth = it }
    Amount(tr("Opacity", "الشفافية"), settings.penOpacity, 10f..100f) { settings.penOpacity = it }
    Presets(
        settings.penPresets, "${settings.penNib},${settings.penColor},${settings.penWidth.roundToInt()},${settings.penOpacity.roundToInt()}",
        { settings.penPresets = it },
    ) { nib, color, width, opacity ->
        settings.penNib = nib
        settings.penColor = color
        settings.penWidth = width
        settings.penOpacity = opacity
    }
    Amount(tr("Smoothing", "التنعيم"), settings.smoothing, 0f..100f) { settings.smoothing = it }
    Toggle(tr("Straighten lines", "تقويم الخطوط"), settings.straighten) { settings.straighten = it }
    Toggle(tr("Hold to snap shapes", "تثبيت الأشكال بالضغط المطول"), settings.holdToSnap) { settings.holdToSnap = it }
    Customize(customize)
}

@Composable
private fun Highlighter(settings: Settings, test: (() -> Unit)?, customize: () -> Unit) {
    Text(tr("Highlighter", "قلم التمييز"), fontWeight = FontWeight.SemiBold)
    Styles(
        listOf("BALL" to tr("Highlighter", "تظليل"), "CHISEL" to tr("Chisel tip", "رأس مشطوف"), "TAPE" to tr("Tape", "شريط")),
        settings.highlightNib, { settings.highlightNib = it },
    ) {
        when (it) {
            "TAPE" -> Sample(Kind.TAPE, Nib.BAND, settings.highlightColor, 0.16f, 1f)
            else -> Sample(Kind.HIGHLIGHT, Nib.valueOf(it), settings.highlightColor, 0.13f, 0.6f)
        }
    }
    Swatches(HIGHLIGHT_COLORS, settings.customHighlight, { settings.customHighlight = it }, settings.highlightColor) {
        settings.highlightColor = it
    }
    if (settings.highlightNib == "TAPE") {
        Text(
            tr(
                "Drag a rectangle over an answer to cover it. Tap the tape to show the answer, and tap again to cover it.",
                "اسحب مستطيلاً فوق الإجابة لتغطيتها. اضغط الشريط لإظهار الإجابة واضغط مرة أخرى لتغطيتها.",
            ),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (test != null) {
            FilledTonalButton(onClick = test, Modifier.fillMaxWidth()) { Text(tr("Test yourself on the tapes", "اختبر نفسك على الأشرطة")) }
        }
        Customize(customize)
        return
    }
    Amount(tr("Width", "السُمك"), settings.highlightWidth, 6f..48f) { settings.highlightWidth = it }
    Amount(tr("Opacity", "الشفافية"), settings.highlightOpacity, 10f..100f) { settings.highlightOpacity = it }
    Chips(
        listOf(
            "NORMAL" to tr("Normal", "عادي"), "UNDERLINE" to tr("Underline", "خط تحت النص"),
            "STRIKE" to tr("Strikethrough", "شطب"),
        ),
        settings.highlightStyle,
    ) { settings.highlightStyle = it }
    Toggle(tr("Snap highlights to text", "التصاق التظليل بالنص"), settings.snapToText) { settings.snapToText = it }
    Presets(
        settings.highlightPresets,
        "${settings.highlightNib},${settings.highlightColor},${settings.highlightWidth.roundToInt()},${settings.highlightOpacity.roundToInt()}",
        { settings.highlightPresets = it },
    ) { nib, color, width, opacity ->
        settings.highlightNib = nib
        settings.highlightColor = color
        settings.highlightWidth = width
        settings.highlightOpacity = opacity
    }
    Customize(customize)
}

@Composable
private fun <T> Chips(choices: List<Pair<T, String>>, selected: T, pick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        choices.forEach { (value, label) -> FilterChip(value == selected, { pick(value) }, { Text(label) }) }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    FilterChip(on, { change(!on) }, { Text(label) }, leadingIcon = { if (on) Icon(InkIcons.Check, null) })
}

/** Pen tips shown as pictures of the line they make. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Styles(
    choices: List<Pair<String, String>>,
    selected: String,
    pick: (String) -> Unit,
    sample: @Composable (String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        choices.forEach { (value, label) ->
            val on = value == selected
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier.width(86.dp).clip(shape)
                    .border(2.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable { pick(value) }.padding(8.dp),
                Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
            ) {
                sample(value)
                Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun Sample(
    kind: Kind, nib: Nib, color: Int, width: Float, opacity: Float,
    modifier: Modifier = Modifier.fillMaxWidth().height(28.dp),
) {
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(Color.White)) {
        val middle = size.height / 2
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            if (kind == Kind.TAPE) {
                // Drawn as if on a wider page, so the stripes are big enough to see.
                val page = size.width * 6
                val half = size.height * 0.36f
                val points = listOf(Pt(0.015f, (middle - half) / page), Pt(0.152f, (middle + half) / page))
                Painter.stroke(canvas, Stroke(kind, color, 0.01f, 1f, points, nib), page, cache = false)
            } else {
                val points = List(40) { i ->
                    val t = i / 39f
                    val speed = if (nib == Nib.FOUNTAIN || nib == Nib.BRUSH) 0.3f + sin(t * PI).toFloat() else 1f
                    val y = middle - sin(t * 2 * PI).toFloat() * middle * 0.45f
                    Pt(0.1f + t * 0.8f, y / size.width, speed)
                }
                Painter.stroke(canvas, Stroke(kind, color, width, opacity, points, nib), size.width, cache = false)
            }
        }
    }
}

@Composable
private fun Customize(open: () -> Unit) {
    FilterChip(false, open, { Text(tr("Customize the top bar", "تخصيص الشريط العلوي")) })
}

/** The pen bar is yours: its sizes, colours and buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarSettings(settings: Settings) {
    val bar = barFor(settings)
    val styles = barStyles(settings.tool)
    if (styles.isNotEmpty()) {
        val pen = settings.tool == Tool.PEN
        val chosen = (if (pen) settings.barPenStyles else settings.barHighlightStyles).split(",").filter { it.isNotEmpty() }
        Text(
            tr(
                "Styles on the bar. Pick the ones you switch between; with none picked the bar decides.",
                "الأنماط في الشريط. اختر ما تبدّل بينه؛ وإن لم تختر شيئاً يقرر الشريط.",
            ),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            styles.forEach { (id, label) ->
                FilterChip(id in chosen, {
                    val next = (if (id in chosen) chosen - id else chosen + id).joinToString(",")
                    if (pen) settings.barPenStyles = next else settings.barHighlightStyles = next
                }, { Text(label) })
            }
        }
    }
    if (bar.sizes.isNotEmpty()) {
        Text(
            tr(
                "The three sizes. Each one can be at most twice the one before it.",
                "المقاسات الثلاثة. كل مقاس لا يزيد عن ضعف الذي قبله.",
            ),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        bar.sizes.forEachIndexed { i, size ->
            Amount(tr("Size ", "مقاس ") + (i + 1), size, bar.range) { bar.resize(i, it) }
        }
    }
    if (bar.colors.isNotEmpty()) {
        Text(tr("Colors on the bar (up to 8). Hold a color on the bar to change it to any color.", "ألوان الشريط (حتى 8). اضغط مطولاً على لون في الشريط لتغييره إلى أي لون."), fontSize = 13.sp)
        val name = tr("Show color ", "إظهار اللون ")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            bar.all.forEach { c ->
                Dot(c, c in bar.colors, name + Integer.toHexString(c)) {
                    bar.showColors(if (c in bar.colors) bar.colors - c else (bar.colors + c).takeLast(8))
                }
            }
        }
    }
    Text(tr("Buttons on the bar", "أزرار الشريط"), fontSize = 13.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Toggle(tr("Undo and redo", "تراجع وإعادة"), settings.barUndo) { settings.barUndo = it }
        Toggle(tr("Eraser", "الممحاة"), settings.barEraser) { settings.barEraser = it }
        Toggle(tr("Ruler", "المسطرة"), settings.barRuler) { settings.barRuler = it }
    }
}

/** Saved pens: tap to use, hold to remove. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Presets(
    saved: String,
    current: String,
    store: (String) -> Unit,
    use: (String, Int, Float, Float) -> Unit,
) {
    val list = saved.split(";").filter { it.split(",").size == 4 }
    Text(tr("Presets: tap to use, hold to remove", "المحفوظات: اضغط للاستخدام، اضغط مطولاً للحذف"), fontSize = 13.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        list.forEach { preset ->
            val (nib, color, width, opacity) = preset.split(",")
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or color.toInt()))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .combinedClickable(
                        onClick = { use(nib, color.toInt(), width.toFloat(), opacity.toFloat()) },
                        onLongClick = { store(list.filter { it != preset }.joinToString(";")) },
                    ),
                contentAlignment = Alignment.Center,
            ) { Text(width, fontSize = 11.sp, color = Color.Gray) }
        }
        TextButton(onClick = { store((list - current + current).takeLast(12).joinToString(";")) }) {
            Text(tr("Save current", "حفظ الحالي"))
        }
    }
}

@Composable
fun Amount(label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value, { change(it.roundToInt().toFloat()) }, Modifier.weight(1f), valueRange = range)
        Text(value.roundToInt().toString(), Modifier.width(36.dp), fontSize = 13.sp, textAlign = TextAlign.End)
    }
}
