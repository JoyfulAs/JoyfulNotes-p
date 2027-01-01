package app.inkpdf.ui

import app.inkpdf.Floating
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import kotlin.math.roundToInt

/** How large the window is and where it is, in dp. */
private class Frame(val x: Float, val y: Float, val wide: Float, val tall: Float, val across: Float, val down: Float)

/**
 * The calculator: a window floating over the page. It is moved by its top bar, made larger by its
 * corner, and can be put away as a small tab. The page behind stays where it was and can be written
 * on around it.
 */
@Composable
fun BoxScope.CalculatorWindow(model: AppViewModel, open: OpenBook, state: ViewerState) {
    val calc = model.calc
    BackHandler(!calc.minimized) {
        if (calc.page == "keys") model.calculator = false else calc.page = "keys"
    }
    BoxWithConstraints(Modifier.matchParentSize()) {
        val across = maxWidth.value
        val down = maxHeight.value
        // While the screen changes size it can be measured at nothing; there is no window to place then.
        if (across <= 0f || down <= 0f) return@BoxWithConstraints
        val tablet = across >= 600f && down >= 520f
        // A phone on its side: the screen stands beside the keys.
        val flat = down < 520f && across > down
        val docked = calc.docked && tablet
        val simple = model.settings.calcSimple
        // The smallest the window can be made; every key is still in sight at this size.
        val least = if (simple) 220f else 260f
        val low = if (simple) 340f else 400f
        val margin = 6f
        fun fit(v: Float, least: Float, most: Float) = v.coerceIn(minOf(least, most), most)
        val wide = if (docked) 360f else fit(
            calc.wide ?: if (flat) (if (simple) 480f else 600f) else if (calc.expanded) (if (tablet) 480f else 420f) else if (simple) 240f else 340f,
            least, across - 2 * margin,
        )
        val tall = if (docked) down else fit(
            calc.tall ?: if (flat) down - 2 * margin else if (calc.expanded) 720f else if (simple) 400f else 540f,
            low, down - 2 * margin,
        )
        // It opens low on a phone, so the top of the page stays readable, and at the side of a tablet.
        val x = if (docked) across - wide else (calc.x ?: if (tablet || flat) across - wide - 12f else (across - wide) / 2)
            .coerceIn(96f - wide, maxOf(96f - wide, across - 96f))
        val y = if (docked) 0f else (calc.y ?: if (tablet || flat) (down - tall) / 2 else down - tall - margin)
            .coerceIn(0f, maxOf(0f, down - 48f))
        val frame by rememberUpdatedState(Frame(x, y, wide, tall, across, down))
        val density = LocalDensity.current.density

        // Several movements can arrive before the next drawing, so they are added to what was last asked
        // for; taking hold brings that back to where the window really is, and letting go trims it. (What is
        // on screen may not have caught up by then, so it is not copied back.)
        fun settle() {
            if (calc.docked) return
            calc.x = frame.x
            calc.y = frame.y
        }
        fun Modifier.moves() = pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { settle() },
                onDragEnd = {
                    calc.x = calc.x?.coerceIn(96f - frame.wide, maxOf(96f - frame.wide, frame.across - 96f))
                    calc.y = calc.y?.coerceIn(0f, maxOf(0f, frame.down - 48f))
                },
            ) { change, amount ->
                change.consume()
                if (calc.docked) return@detectDragGestures
                calc.x = (calc.x ?: frame.x) + amount.x / density
                calc.y = (calc.y ?: frame.y) + amount.y / density
            }
        }
        fun Modifier.at(left: Float, top: Float) =
            absoluteOffset { IntOffset((left * density).roundToInt(), (top * density).roundToInt()) }

        // The calculator keeps its own dark face in every theme.
        val face = darkColorScheme(primary = MaterialTheme.colorScheme.primary, surface = BODY, background = BODY)
        Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
            MaterialTheme(colorScheme = face) {
                if (calc.minimized) {
                    // Docked, it rests low down, clear of the three dots.
                    val restY = if (docked) down - 130f else y
                    Minimized(model, Modifier.at(x.coerceIn(0f, maxOf(0f, across - 170f)), restY.coerceIn(0f, maxOf(0f, down - 48f))).moves())
                } else Surface(
                    Modifier.at(x, y).size(wide.dp, tall.dp)
                        // A touch on the window never reaches the page under it.
                        .pointerInput(Unit) { detectTapGestures { } },
                    RoundedCornerShape(if (docked) 0.dp else 22.dp), BODY, Color.White, shadowElevation = 16.dp,
                ) {
                    Column(Modifier.fillMaxSize()) {
                        // The simple calculator is only its keys; the tools show while one of them is open.
                        val tabbed = !simple || calc.page != "keys"
                        TopStrip(model, flat, tablet, wide, tabbed, Modifier.moves())
                        if (!flat && tabbed) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp)) { Tabs(calc) }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            if (calc.page == "keys") {
                                Keys(model, flat) { Actions(model, open, state) }
                            } else Page(model)
                        }
                        if (!flat && !docked) Grip(
                            start = {
                                settle()
                                calc.wide = frame.wide
                                calc.tall = frame.tall
                            },
                        ) { dx, dy ->
                            val wider = fit((calc.wide ?: frame.wide) + dx / density, least, across - 2 * margin)
                            val taller = fit((calc.tall ?: frame.tall) + dy / density, low, down - 2 * margin)
                            calc.wide = wider
                            calc.tall = taller
                            // Grows from its top corner, moving up only when there is no room below.
                            calc.y = minOf(calc.y ?: frame.y, down - margin - taller)
                        }
                    }
                }
            }
        }
    }
    if (calc.asking.isNotEmpty()) AskLetters(model)
}

/** The bar the window is dragged by, with everything that acts on the window itself. */
@Composable
private fun TopStrip(model: AppViewModel, flat: Boolean, tablet: Boolean, wide: Float, tabbed: Boolean, drag: Modifier) {
    val calc = model.calc
    val unit = unitOf(model)
    val move = tr("Move calculator", "تحريك الآلة الحاسبة")
    Row(
        Modifier.fillMaxWidth().height(40.dp).background(DIGIT).then(drag).semantics { contentDescription = move },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val narrow = wide < 320f
        Canvas(Modifier.padding(start = if (narrow) 8.dp else 12.dp, end = 6.dp).size(14.dp, 10.dp)) {
            repeat(3) { drawLine(Color(0xFF8A8C96), Offset(0f, size.height * it / 2), Offset(size.width, size.height * it / 2), 1.5.dp.toPx()) }
        }
        val angle = tr("Angle unit", "وحدة الزاوية")
        Box(
            Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, KEY, RoundedCornerShape(10.dp))
                .clickable { model.settings.calcUnit = AngleUnit.entries[(unit.ordinal + 1) % 3].name }
                .semantics { contentDescription = angle }.padding(horizontal = 8.dp, vertical = 3.dp),
        ) { Text(unit.name, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        val simple = model.settings.calcSimple
        val kind = if (simple) tr("All keys", "كل الأزرار") else tr("Simple keys", "أزرار بسيطة")
        Box(
            Modifier.padding(start = 4.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, KEY, RoundedCornerShape(10.dp))
                .clickable {
                    model.settings.calcSimple = !simple
                    calc.shift = false
                    calc.alpha = false
                    calc.second = false
                    calc.page = "keys"
                    calc.wide = null
                    calc.tall = null
                }
                .semantics { contentDescription = kind }.padding(horizontal = 8.dp, vertical = 3.dp),
        ) { Text(if (simple) "fx" else "123", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        if (flat && tabbed) Row(Modifier.weight(1f).padding(horizontal = 6.dp)) { Tabs(calc) }
        else Box(Modifier.weight(1f))

        // The narrowest window has no room for it; SHIFT = opens the history too.
        if (!narrow) StripButton(InkIcons.History, tr("History", "السجل")) { calc.page = "history" }
        if (tablet) StripButton(InkIcons.Dock, if (calc.docked) tr("Float", "نافذة عائمة") else tr("Dock to the side", "تثبيت على الجانب")) {
            if (calc.docked) model.openFloating(Floating.CALCULATOR) { calc.docked = false }
            else calc.docked = true
        }
        if (!flat && !calc.docked) StripButton(
            if (calc.expanded) InkIcons.Shrink else InkIcons.Full,
            if (calc.expanded) tr("Make smaller", "تصغير الحجم") else tr("Make larger", "تكبير الحجم"),
        ) {
            calc.expanded = !calc.expanded
            // Back to its own place, so the new size is all on the screen.
            calc.wide = null
            calc.tall = null
            calc.x = null
            calc.y = null
        }
        StripButton(InkIcons.Minimize, tr("Minimize calculator", "طي الآلة الحاسبة")) { calc.minimized = true }
        StripButton(InkIcons.Close, tr("Close calculator", "إغلاق الآلة الحاسبة")) { model.calculator = false }
    }
}

@Composable
private fun StripButton(icon: ImageVector, name: String, click: () -> Unit) {
    Box(Modifier.size(32.dp, 40.dp).clickable(onClick = click), contentAlignment = Alignment.Center) {
        Icon(icon, name, Modifier.size(18.dp))
    }
}

/** The calculator's other tools, one tap away and never leaving the window. */
@Composable
private fun RowScope.Tabs(calc: CalcState) {
    val tabs = listOf(
        "keys" to tr("Calc", "حاسبة"), "graph" to tr("Graph", "رسم"), "units" to tr("Convert", "تحويل"),
        "solve" to tr("Solve", "حل"), "stats" to tr("Stats", "إحصاء"), "modes" to tr("More", "المزيد"),
    )
    // Matrices, constants and the rest all belong under More.
    val shown = if (tabs.any { it.first == calc.page }) calc.page else "modes"
    tabs.forEach { (id, name) ->
        val on = id == shown
        Box(
            // Room by the length of the name, so the longest one is not cut off in a small window.
            Modifier.weight(name.length + 3f).height(30.dp).padding(horizontal = 1.5.dp).clip(RoundedCornerShape(9.dp))
                .background(if (on) MaterialTheme.colorScheme.primary else KEY.copy(alpha = 0.45f))
                .clickable { calc.page = id }
                .semantics {
                    contentDescription = "Tab $name"
                    selected = on
                },
            contentAlignment = Alignment.Center,
        ) { Text(name, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false) }
    }
}

/** The corner that is pulled to resize. */
@Composable
private fun Grip(start: () -> Unit, resize: (Float, Float) -> Unit) {
    val name = tr("Resize calculator", "تغيير حجم الآلة الحاسبة")
    val latest by rememberUpdatedState(resize)
    val begin by rememberUpdatedState(start)
    Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = AbsoluteAlignment.CenterRight) {
        Canvas(
            Modifier.size(44.dp, 16.dp).semantics { contentDescription = name }.pointerInput(Unit) {
                detectDragGestures(onDragStart = { begin() }) { change, amount ->
                    change.consume()
                    latest(amount.x, amount.y)
                }
            },
        ) {
            val right = size.width - 10.dp.toPx()
            val low = size.height - 4.dp.toPx()
            listOf(10.dp, 5.dp).forEach { long: Dp ->
                drawLine(Color(0xFF9A9CA6), Offset(right - long.toPx(), low), Offset(right, low - long.toPx()), 2.dp.toPx())
            }
        }
    }
}

/** The calculator put away: a small tab showing the last answer. */
@Composable
private fun Minimized(model: AppViewModel, modifier: Modifier) {
    val calc = model.calc
    val restore = tr("Open the calculator again", "فتح الآلة الحاسبة من جديد")
    Surface(modifier, RoundedCornerShape(24.dp), BODY, Color.White, shadowElevation = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.height(48.dp).clickable { model.openFloating(Floating.CALCULATOR) { calc.minimized = false } }.semantics { contentDescription = restore }
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(InkIcons.Calculator, null, Modifier.size(20.dp))
                val last = calc.history.lastOrNull()?.shown
                if (last != null) Text(
                    "= " + if (last.length > 9) last.take(9) + "…" else last,
                    Modifier.padding(start = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
            StripButton(InkIcons.Close, tr("Close calculator", "إغلاق الآلة الحاسبة")) { model.calculator = false }
        }
    }
}

/** Beside the answer: take it away, or put it on the page. */
@Composable
private fun Actions(model: AppViewModel, open: OpenBook, state: ViewerState) {
    val calc = model.calc
    val clipboard = LocalClipboardManager.current
    Row {
        @Composable
        fun act(icon: ImageVector, name: String, click: () -> Unit) {
            Box(
                Modifier.padding(end = 4.dp).size(34.dp).clip(RoundedCornerShape(9.dp))
                    .background(SCREEN_INK.copy(alpha = 0.1f)).clickable(onClick = click),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, name, Modifier.size(18.dp), SCREEN_INK) }
        }
        act(InkIcons.Copy, tr("Copy result", "نسخ الناتج")) {
            clipboard.setText(AnnotatedString(calc.shownText()))
            model.message = "Result copied." to "تم نسخ الناتج."
        }
        act(InkIcons.Insert, tr("Insert into page", "إدراج في الصفحة")) {
            insert(model, open, state, calc.shownText())
            calc.minimized = true
        }
    }
}

/**
 * Puts [text] into what is being typed; with nothing being typed, starts a text box holding it in
 * the upper middle of what is on screen, ready to be moved or written on.
 */
private fun insert(model: AppViewModel, open: OpenBook, state: ViewerState, text: String) {
    val composing = open.session.composing
    if (composing != null) {
        val at = composing.selection
        val made = composing.note.text.replaceRange(at.min, at.max, text)
        composing.typed(TextFieldValue(made, TextRange(at.min + text.length)))
        return
    }
    val middle = state.size.width / 2f
    val high = state.size.height * 0.3f
    val page = state.pageAt(Offset(middle, high)) ?: state.current
    val box = state.boxes.getOrNull(page) ?: return
    val width = box.width * state.scale
    val paper = open.book.isNote
    val x = if (paper) 0.06f else ((middle - state.x - box.left * state.scale) / width - 0.1f).coerceIn(0.02f, 0.65f)
    val y = ((high - state.y - box.top * state.scale) / width).coerceIn(0.02f, maxOf(0.02f, box.height / box.width - 0.08f))
    model.startTyping(
        page,
        Note(
            System.currentTimeMillis(), NoteType.TEXT, x, y, if (paper) 0.88f else minOf(0.6f, 0.96f - x),
            text = text, size = 0.032f, font = model.lastFont,
        ),
    )
}
