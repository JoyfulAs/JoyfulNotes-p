package app.inkpdf.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.semantics.selected
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Ruler
import app.inkpdf.model.fitSizes
import app.inkpdf.pdf.Priority
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the pen bar shows for the tool in hand, and how to change it. */
class Bar(
    val sizes: List<Float>,
    val size: Float,
    val range: ClosedFloatingPointRange<Float>,
    val all: List<Int>,
    val colors: List<Int>,
    val color: Int,
    val pickSize: (Float) -> Unit,
    val resize: (Int, Float) -> Unit,
    val pickColor: (Int) -> Unit,
    val showColors: (List<Int>) -> Unit,
    /** Replaces a colour on the bar with any new colour, which joins your own colours. */
    val swap: (Int, Int) -> Unit = { _, _ -> },
)

fun barFor(settings: Settings, tool: Tool = settings.tool): Bar {
    fun sizes(saved: String, range: ClosedFloatingPointRange<Float>, store: (String) -> Unit, size: Float, pick: (Float) -> Unit,
        all: List<Int>, chosen: String, color: Int, pickColor: (Int) -> Unit, storeColors: (String) -> Unit,
        custom: String = "", storeCustom: (String) -> Unit = {}): Bar {
        val three = saved.split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 3 } ?: listOf(4f, 6f, 10f)
        val shown = colorList(chosen).filter { it in all }.ifEmpty { all.take(6) }
        return Bar(
            three, size, range, all, if (all.isEmpty()) emptyList() else shown, color, pick,
            resize = { i, value ->
                val next = fitSizes(three, i, value, range.start, range.endInclusive)
                store(next.joinToString(",") { it.roundToInt().toString() })
                // The line you are drawing with follows the size you are changing.
                if (size == three[i]) pick(next[i])
            },
            pickColor = pickColor,
            showColors = { storeColors(it.joinToString(",")) },
            swap = { old, new ->
                if (new !in all) storeCustom((colorList(custom) + new).takeLast(24).joinToString(","))
                val base = if (old in shown) shown else shown.dropLast(1) + old
                storeColors(base.map { if (it == old) new else it }.distinct().joinToString(","))
                pickColor(new)
            },
        )
    }
    val pens = (PEN_COLORS + colorList(settings.customPen)).distinct()
    val highlighters = (HIGHLIGHT_COLORS + colorList(settings.customHighlight)).distinct()
    return when {
        tool == Tool.ERASE -> sizes(
            settings.eraserSizes, 6f..48f, { settings.eraserSizes = it }, settings.eraserSize, { settings.eraserSize = it },
            emptyList(), "", 0, {}, {},
        )
        tool == Tool.PEN -> sizes(
            settings.penSizes, 1f..24f, { settings.penSizes = it }, settings.penWidth, { settings.penWidth = it },
            pens, settings.barPenColors, settings.penColor, { settings.penColor = it }, { settings.barPenColors = it },
            settings.customPen, { settings.customPen = it },
        )
        settings.highlightNib == "TAPE" -> sizes(
            settings.tapeSizes, 10f..70f, { settings.tapeSizes = it }, settings.tapeWidth, { settings.tapeWidth = it },
            highlighters, settings.barHighlightColors, settings.highlightColor, { settings.highlightColor = it },
            { settings.barHighlightColors = it },
            settings.customHighlight, { settings.customHighlight = it },
        ).let {
            // Tape covers a dragged rectangle, so it has no sizes.
            Bar(emptyList(), it.size, it.range, it.all, it.colors, it.color, it.pickSize, it.resize, it.pickColor, it.showColors, it.swap)
        }
        else -> sizes(
            settings.highlightSizes, 6f..48f, { settings.highlightSizes = it }, settings.highlightWidth,
            { settings.highlightWidth = it }, highlighters, settings.barHighlightColors, settings.highlightColor,
            { settings.highlightColor = it }, { settings.barHighlightColors = it },
            settings.customHighlight, { settings.customHighlight = it },
        )
    }
}

/** The styles of a drawing tool, by the name they are saved under. */
@Composable
fun barStyles(tool: Tool): List<Pair<String, String>> = when (tool) {
    Tool.PEN -> listOf(
        "BALL" to tr("Ballpoint", "جاف"), "FOUNTAIN" to tr("Fountain", "حبر"),
        "CALLIGRAPHY" to tr("Calligraphy", "خط عربي"), "BRUSH" to tr("Brush", "فرشاة"),
        "PENCIL" to tr("Pencil", "رصاص"),
    )
    Tool.HIGHLIGHT -> listOf(
        "BALL" to tr("Highlighter", "تظليل"), "CHISEL" to tr("Chisel tip", "رأس مشطوف"), "TAPE" to tr("Tape", "شريط"),
    )
    else -> emptyList()
}

/** The floating pen bar shown while a drawing tool is chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PenBar(
    model: AppViewModel,
    open: OpenBook,
    showPage: (Int) -> Unit,
    openSettings: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** Between the two corner buttons there is less width. */
    tight: Boolean = false,
    /** Shown in the settings sheet: the real bar, with nothing that would change the page. */
    preview: Boolean = false,
) {
    val settings = model.settings
    var last by remember { mutableStateOf(Tool.PEN) }
    val drawing = settings.tool == Tool.PEN || settings.tool == Tool.HIGHLIGHT || settings.tool == Tool.ERASE
    if (drawing) last = settings.tool
    val tool = if (drawing) settings.tool else last
    // A phone held sideways, and a tablet on its side or without its top bar: smaller buttons, less of
    // the page covered.
    val phone = phoneSideways()
    val small = phone || compact
    val cell = if (phone) 34.dp else if (compact || tight) 40.dp else 44.dp
    val colors = MaterialTheme.colorScheme
    val bar = barFor(settings, tool)
    var changing by remember { mutableStateOf<Int?>(null) }
    changing?.let { old -> AddColor(old, { changing = null }) { new -> bar.swap(old, new); changing = null } }

    Surface(
        modifier.padding(horizontal = 8.dp), RoundedCornerShape(28.dp), colors.background, shadowElevation = if (phone) 3.dp else 8.dp,
    ) {
        val padding = Modifier.padding(horizontal = if (phone) 4.dp else 8.dp, vertical = if (phone) 0.dp else 2.dp)
        val buttons: @Composable () -> Unit = {
            @Composable
            @OptIn(ExperimentalFoundationApi::class)
            fun button(label: String, selected: Boolean = false, enabled: Boolean = true, hold: (() -> Unit)? = null, click: () -> Unit, content: @Composable () -> Unit) {
                Box(
                    Modifier.size(cell).clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.primary.copy(alpha = 0.22f) else Color.Transparent)
                        .combinedClickable(enabled, onClick = click, onLongClick = hold).semantics {
                            contentDescription = label
                            this.selected = selected
                        },
                    contentAlignment = Alignment.Center,
                ) { content() }
            }

            @Composable
            fun icon(image: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean = false, enabled: Boolean = true, click: () -> Unit) =
                button(label, selected, enabled, click = click) {
                    Icon(
                        image, null, Modifier.size(if (small) 18.dp else 22.dp),
                        (if (selected) colors.primary else colors.onSurfaceVariant).copy(alpha = if (enabled) 1f else 0.3f),
                    )
                }

            @Composable
            fun divider() = Box(Modifier.height(cell).padding(horizontal = if (phone) 3.dp else 6.dp), Alignment.Center) {
                Box(Modifier.width(1.dp).height(if (phone) 18.dp else 24.dp).background(colors.outlineVariant))
            }

            if (settings.barUndo) {
                icon(InkIcons.Undo, tr("Undo stroke", "تراجع عن الخط"), enabled = preview || model.canUndo) { if (!preview) model.undo()?.let(showPage) }
                icon(InkIcons.Redo, tr("Redo stroke", "إعادة الخط"), enabled = preview || model.canRedo) { if (!preview) model.redo()?.let(showPage) }
                divider()
            }
            // The bar shows the styles of the tool in hand, drawn as the line they make. Switching between
            // pen, highlighter and eraser is done on the toolbar, so the bar does not repeat those buttons.
            val sampleSize = Modifier.size(width = if (phone) 24.dp else 30.dp, height = if (small) 16.dp else 22.dp)
            val styles = barStyles(tool)
            val chosen = (if (tool == Tool.PEN) settings.barPenStyles else settings.barHighlightStyles)
                .split(",").filter { id -> styles.any { it.first == id } }
            val nibNow = if (tool == Tool.PEN) settings.penNib else settings.highlightNib
            fun useNib(nib: String) {
                if (tool == Tool.PEN) settings.penNib = nib else settings.highlightNib = nib
            }

            @Composable
            fun styleSample(nib: String) = when {
                tool == Tool.PEN -> Sample(Kind.PEN, Nib.valueOf(nib), 0x161823, if (nib == "BALL" || nib == "PENCIL") 0.1f else 0.15f, 1f, sampleSize)
                nib == "TAPE" -> Sample(Kind.TAPE, Nib.BAND, settings.highlightColor, 0.16f, 1f, sampleSize)
                else -> Sample(Kind.HIGHLIGHT, Nib.valueOf(nib), settings.highlightColor, 0.2f, 0.6f, sampleSize)
            }

            /** A line as thick, relative to the others, as the size it stands for. */
            @Composable
            fun widthLine(size: Float, on: Boolean) = Box(
                Modifier.width(if (phone) 18.dp else 24.dp).height((2 + (if (phone) 7 else 9) * size / bar.sizes.last()).dp).clip(CircleShape)
                    .background(if (on) colors.primary else colors.onSurface)
            )

            if (tool == Tool.ERASE) {
                // The eraser has no styles. These two are the way back to writing.
                icon(InkIcons.Pen, tr("Use pen", "استخدام القلم")) { settings.tool = Tool.PEN }
                icon(InkIcons.Highlight, tr("Use highlighter", "استخدام التمييز")) { settings.tool = Tool.HIGHLIGHT }
            } else if (chosen.isNotEmpty()) {
                // Your own set of styles, with the rest behind one more button.
                styles.filter { it.first in chosen || it.first == nibNow }.forEach { (nib, label) ->
                    button(label, nib == nibNow, click = { useNib(nib) }) { styleSample(nib) }
                }
                val rest = styles.filter { it.first !in chosen && it.first != nibNow }
                if (rest.isNotEmpty()) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        button(tr("More pen styles", "أنماط أخرى"), click = { menu = true }) {
                            Icon(InkIcons.Down, null, Modifier.size(18.dp), colors.onSurfaceVariant)
                        }
                        DropdownMenu(menu, { menu = false }) {
                            rest.forEach { (nib, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = { styleSample(nib) },
                                    onClick = { useNib(nib); menu = false },
                                )
                            }
                        }
                    }
                }
            } else if (settings.shortPenBar) {
                // One button for the style in use; the others are a tap away.
                var menu by remember { mutableStateOf(false) }
                Box {
                    button(tr("Pen style", "نمط القلم"), click = { menu = true }) { styleSample(nibNow) }
                    DropdownMenu(menu, { menu = false }) {
                        styles.forEach { (nib, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                leadingIcon = { styleSample(nib) },
                                trailingIcon = { if (nib == nibNow) Icon(InkIcons.Check, null) },
                                onClick = { useNib(nib); menu = false },
                            )
                        }
                    }
                }
            } else {
                styles.forEach { (nib, label) ->
                    button(label, nib == nibNow, click = { useNib(nib) }) { styleSample(nib) }
                }
            }
            if (settings.barEraser) {
                icon(InkIcons.Erase, tr("Use eraser", "استخدام الممحاة"), tool == Tool.ERASE) {
                    // A second tap goes back to the pen, so the eraser is a quick switch both ways.
                    settings.tool = if (tool == Tool.ERASE) Tool.PEN else Tool.ERASE
                }
            }
            divider()

            // Which of the three sizes has its slider open.
            var sizing by remember(tool) { mutableStateOf<Int?>(null) }

            @Composable
            fun slider(i: Int) = Box(Modifier.width(260.dp).padding(horizontal = 16.dp)) {
                Amount(tr("Size ", "مقاس ") + (i + 1), bar.sizes[i], bar.range) { bar.resize(i, it) }
            }

            if (settings.shortPenBar && bar.sizes.isNotEmpty()) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    button(tr("Line width", "سُمك الخط"), click = { menu = true }) { widthLine(bar.size, false) }
                    DropdownMenu(menu, { menu = false }) {
                        bar.sizes.forEachIndexed { i, size ->
                            DropdownMenuItem(
                                text = { Text(tr("Width ", "السُمك ") + (i + 1)) },
                                leadingIcon = { widthLine(size, false) },
                                trailingIcon = { if (bar.size == size) Icon(InkIcons.Check, null) },
                                // The menu stays open, so the size just picked can be adjusted below.
                                onClick = { bar.pickSize(size) },
                            )
                        }
                        slider(bar.sizes.indexOf(bar.size).coerceAtLeast(0))
                    }
                }
            } else {
                bar.sizes.forEachIndexed { i, size ->
                    val on = bar.size == size
                    Box {
                        // Tap to use it; tap it again, or hold, to change how thick it is.
                        button(
                            tr("Width ", "السُمك ") + (i + 1), on, hold = { bar.pickSize(size); sizing = i },
                            click = { if (on) sizing = i else bar.pickSize(size) },
                        ) { widthLine(size, on) }
                        DropdownMenu(sizing == i, { sizing = null }) { slider(i) }
                    }
                }
            }

            if (bar.colors.isNotEmpty()) {
                divider()
                // The colour in use is always on the bar.
                val room = if (!settings.shortPenBar) bar.colors.size else if (tight) 3 else 4
                val first = bar.colors.take(room)
                val shown = if (bar.color in first) first else first.dropLast(1) + bar.color
                shown.forEach { choice ->
                    val on = choice == bar.color
                    val label = tr("Bar color ", "لون الشريط ") + Integer.toHexString(choice)
                    button(label, hold = { changing = choice }, click = { bar.pickColor(choice); if (!preview) model.offerHint(Hint.COLOUR) }) {
                        Box(
                            Modifier.size(if (phone) 26.dp else if (compact) 29.dp else 34.dp).border(2.dp, if (on) colors.primary else Color.Transparent, CircleShape)
                                .padding(if (phone) 3.dp else 4.dp).background(rgb(choice), CircleShape).border(1.dp, colors.outlineVariant, CircleShape)
                        )
                    }
                }
            }
            divider()
            if (settings.barRuler) {
                icon(InkIcons.Ruler, tr("Ruler", "المسطرة"), open.session.rulerOn) { open.session.rulerOn = !open.session.rulerOn }
            }
            icon(InkIcons.Sliders, tr("Pen settings", "إعدادات القلم"), click = openSettings)
        }
        // In the settings every button must be in view, so the bar wraps there instead of scrolling.
        if (preview) FlowRow(padding, Arrangement.Center, verticalArrangement = Arrangement.Center) { buttons() }
        else Row(Modifier.horizontalScroll(rememberScrollState()).then(padding), verticalAlignment = Alignment.CenterVertically) { buttons() }
    }
}

/**
 * A straight edge. A finger on its middle slides it, two fingers turn it, the blue handle aims it and
 * the angle in the middle steps through flat, diagonal and upright. Lines started by an edge follow it.
 */
@Composable
fun RulerOverlay(open: OpenBook) {
    val session = open.session
    if (!session.rulerOn) return
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val ruler = session.ruler ?: Ruler(w / 2, h / 2, 0f, 38 * density).also { session.ruler = it }
        val reach = w * 0.32f
        fun along(by: Float) = Offset(ruler.x + by * cos(ruler.angle), ruler.y + by * sin(ruler.angle))
        // How long the line being drawn is, in centimetres of this screen.
        val length = session.live?.second?.points?.takeIf { it.size > 1 }?.let { points ->
            val page = session.liveWidth
            val a = points.first()
            val b = points.last()
            hypot(b.x - a.x, b.y - a.y) * page / (density * 160f) * 2.54f
        }

        Canvas(Modifier.fillMaxSize()) {
            val normal = Offset(-sin(ruler.angle), cos(ruler.angle)) * ruler.half
            val a = along(-w * 2)
            val b = along(w * 2)
            drawLine(Color(0x2E808A9D), a, b, ruler.half * 2)
            // The middle band is where a finger takes hold.
            drawLine(Color(0x1F808A9D), a, b, ruler.half * 2 * Ruler.GRIP)
            drawLine(Color(0xE63B4252), a + normal, b + normal, 1.5f * density)
            drawLine(Color(0xE63B4252), a - normal, b - normal, 1.5f * density)
            val millimetre = density * 160f / 25.4f
            val count = (w / millimetre).toInt()
            for (i in -count..count) {
                val at = along(i * millimetre)
                val size = if (i % 10 == 0) 0.38f else if (i % 5 == 0) 0.28f else 0.18f
                drawLine(Color(0xCC3B4252), at - normal, at - normal + normal * size, density)
                drawLine(Color(0xCC3B4252), at + normal, at + normal - normal * size, density)
            }
        }

        @Composable
        fun chip(at: Offset, label: String, text: String, width: Int, click: () -> Unit) {
            Box(
                Modifier.align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset((at.x - width / 2 * density).roundToInt(), (at.y - 16 * density).roundToInt()) }
                    .size(width.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF02B3140))
                    .clickable(onClick = click).semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
        val reading = "${ruler.degrees}\u00B0" + (length?.let { "  %.1f cm".format(it) } ?: "")
        chip(Offset(ruler.x, ruler.y), tr("Ruler angle", "زاوية المسطرة"), reading, if (length == null) 64 else 124) {
            session.ruler?.let { session.ruler = it.nextPreset() }
        }
        chip(along(-reach), tr("Put the ruler away", "إخفاء المسطرة"), "\u2715", 32) { session.rulerOn = false }

        val latest by rememberUpdatedState(along(reach))
        val radius = 20 * density
        val turn = tr("Turn ruler", "تدوير المسطرة")
        Box(
            Modifier.align(AbsoluteAlignment.TopLeft)
                .absoluteOffset { IntOffset((latest.x - radius).roundToInt(), (latest.y - radius).roundToInt()) }
                .size(40.dp).clip(CircleShape).background(Color(0xEE3B82F6))
                .semantics { contentDescription = turn }
                .pointerInput(Unit) {
                    var finger = Offset.Zero
                    detectDragGestures(onDragStart = { finger = latest }) { change, amount ->
                        change.consume()
                        finger += amount
                        session.ruler?.let { session.ruler = it.aimedAt(finger.x, finger.y) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Icon(InkIcons.Rotate, null, Modifier.size(20.dp), Color.White) }
    }
}

/** A handle on the right edge for running through a long book. */
@Composable
fun BoxScope.ScrubBar(state: ViewerState, pages: Int, top: Dp = 72.dp, under: Dp = 0.dp) {
    if (pages <= 4) return
    val density = LocalDensity.current.density
    var dragging by remember { mutableStateOf(false) }
    var from = remember { 0 }
    BoxWithConstraints(
        Modifier.align(AbsoluteAlignment.CenterRight).fillMaxSize().padding(top = top, bottom = 88.dp + under),
    ) {
        val travel = constraints.maxHeight - 48 * density
        var finger by remember { mutableStateOf(0f) }
        val at = if (dragging) finger else state.current / (pages - 1f) * travel
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.align(AbsoluteAlignment.TopRight).offset { IntOffset(0, at.roundToInt()) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dragging) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.background, shadowElevation = 4.dp) {
                        Text("${state.current + 1}", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontWeight = FontWeight.SemiBold)
                    }
                }
                val label = tr("Scroll through pages", "التنقل السريع بين الصفحات")
                Box(
                    Modifier.width(40.dp).height(48.dp)
                        .semantics { contentDescription = label }
                        .pointerInput(pages, travel) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    from = state.current
                                    finger = state.current / (pages - 1f) * travel
                                    dragging = true
                                },
                                onDragEnd = {
                                    dragging = false
                                    state.record(state.current, "scrub", from)
                                },
                                onDragCancel = { dragging = false },
                            ) { change, amount ->
                                change.consume()
                                finger = (finger + amount).coerceIn(0f, travel)
                                val page = (finger / travel * (pages - 1)).roundToInt()
                                if (page != state.current) state.goTo(page)
                            }
                        },
                    contentAlignment = AbsoluteAlignment.CenterRight,
                ) {
                    Box(
                        Modifier.width(8.dp).height(48.dp).clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (dragging) 1f else 0.55f))
                    )
                }
            }
        }
    }
}

/** Small pictures of the pages around this one. */
@Composable
fun PeekStrip(open: OpenBook, current: Int, rtl: Boolean, pick: (Int) -> Unit) {
    val first = (current - 5).coerceAtLeast(0)
    val last = (current + 5).coerceAtMost(open.doc.pageCount - 1)
    Surface(
        Modifier.padding(horizontal = 8.dp), RoundedCornerShape(16.dp),
        MaterialTheme.colorScheme.background, shadowElevation = 6.dp,
    ) {
        LazyRow(
            Modifier.padding(8.dp),
            state = rememberLazyListState((current - first - 2).coerceAtLeast(0)),
            reverseLayout = rtl,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items((first..last).toList()) { i ->
                val image by produceState<ImageBitmap?>(null, open, i) {
                    value = open.doc.render(i, 200, Priority.THUMBNAIL)?.asImageBitmap()
                }
                Column(Modifier.width(72.dp).clickable { pick(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f / open.doc.aspects[i])
                            .border(2.dp, if (i == current) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .padding(2.dp).background(Color.White)
                    ) { image?.let { Image(it, null, Modifier.fillMaxWidth()) } }
                    Text("${i + 1}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** What to do with a picture of part of a page. */
@Composable
fun ShareDialog(model: AppViewModel, open: OpenBook) {
    val session = open.session
    val image = session.shared ?: return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { session.shared = null },
        title = { Text(tr("Copied area", "المنطقة المحددة")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(image.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 280.dp))
                // With two files open, the piece can go straight across to the other one.
                if (model.side != null) FilledTonalButton(
                    onClick = {
                        model.sendAcross(image)
                        session.shared = null
                    },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(tr("Put on the other file", "ضعها على الملف الآخر")) }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    model.shareable(image) { uri ->
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("image/png").putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        send.clipData = android.content.ClipData.newRawUri("JoyfulNotes", uri)
                        runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
                    }
                    session.shared = null
                }) { Text(tr("Share", "مشاركة")) }
                val copied = "Copied." to "تم النسخ."
                TextButton(onClick = {
                    model.shareable(image) { uri ->
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newUri(context.contentResolver, "JoyfulNotes", uri))
                        model.message = copied
                    }
                    session.shared = null
                }) { Text(tr("Copy", "نسخ")) }
                TextButton(onClick = {
                    session.imageToSave = image
                    session.shared = null
                }) { Text(tr("Save", "حفظ")) }
            }
        },
    )
}

/** The hidden record of long jumps. */
@Composable
fun JumpLogDialog(model: AppViewModel, close: () -> Unit) {
    var jumps by remember { mutableStateOf(model.jumps()) }
    val clipboard = LocalClipboardManager.current
    val lines = jumps.map {
        DateFormat.format("yyyy-MM-dd HH:mm:ss", it.time).toString() + "  " + it.book + "  " +
            (it.from + 1) + " > " + (it.to + 1) + "  " + it.context
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Jump log", "سجل التنقل")) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                if (lines.isEmpty()) item { Text(tr("No long jumps yet.", "لا يوجد تنقل بعد.")) }
                items(lines) { Text(it, Modifier.padding(vertical = 4.dp), fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(tr("Done", "تم")) } },
        dismissButton = {
            Row {
                TextButton(onClick = { clipboard.setText(AnnotatedString(lines.joinToString("\n"))) }) { Text(tr("Copy", "نسخ")) }
                TextButton(onClick = {
                    model.clearJumps()
                    jumps = emptyList()
                }) { Text(tr("Clear", "مسح")) }
            }
        },
    )
}
