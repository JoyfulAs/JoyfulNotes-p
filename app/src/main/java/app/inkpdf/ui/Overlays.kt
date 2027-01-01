package app.inkpdf.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.AlertDialog
import app.inkpdf.Floating
import app.inkpdf.model.NoteType
import app.inkpdf.model.Pt
import app.inkpdf.model.Selection
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.selectionArea
import app.inkpdf.render.Painter
import kotlin.math.roundToInt

/** A band that shows which line you are on. Drag it up or down. */
@Composable
fun ReadingLine() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val limit = constraints.maxHeight.toFloat()
        var y by remember { mutableFloatStateOf(limit / 3) }
        Box(
            Modifier.offset { IntOffset(0, y.roundToInt()) }.fillMaxWidth().height(36.dp)
                .background(Color(0x33FFD60A))
        ) {
            Box(
                Modifier.align(Alignment.CenterEnd).width(44.dp).height(36.dp).background(Color(0xAAFFD60A))
                    .pointerInput(limit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            y = (y + drag.y).coerceIn(0f, maxOf(0f, limit - 36 * density))
                        }
                    }
            )
        }
    }
}

/** Pieces of pages kept floating while you read on. */
@Composable
fun Pins(model: AppViewModel, session: Session) {
    val density = LocalDensity.current.density
    session.pins.forEach { pin ->
        key(pin.id) {
            var x by remember { mutableFloatStateOf(pin.at.x) }
            var y by remember { mutableFloatStateOf(pin.at.y) }
            var width by remember { mutableFloatStateOf(pin.width) }
            if (pin.folded) {
                // A tab at the edge, one under another, until it is wanted again.
                val again = tr("Open the pinned part again", "فتح الجزء المثبت من جديد")
                val place = session.pins.filter { it.folded }.indexOf(pin)
                Box(
                    Modifier.padding(start = 8.dp, top = (72 + 52 * place).dp).size(44.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable {
                            model.openFloating(Floating.PIN) {
                                session.pins.forEach { it.folded = true }
                                pin.folded = false
                            }
                        }
                        .semantics { contentDescription = again },
                    contentAlignment = Alignment.Center,
                ) { Icon(InkIcons.Pin, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimaryContainer) }
            } else Box(
                Modifier.absoluteOffset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .width((width / density).dp)
                    .border(2.dp, MaterialTheme.colorScheme.primary)
                    .pointerInput(pin.id) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            x += drag.x
                            y += drag.y
                        }
                    }
            ) {
                Image(pin.image.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                Box(
                    Modifier.align(Alignment.TopEnd).size(28.dp).clip(CircleShape).background(Color(0xCC000000))
                        .clickable { session.pins.remove(pin) },
                    contentAlignment = Alignment.Center,
                ) { Icon(InkIcons.Close, tr("Close", "إغلاق"), Modifier.size(16.dp), Color.White) }
                Box(
                    Modifier.align(AbsoluteAlignment.BottomRight).size(28.dp).background(MaterialTheme.colorScheme.primary)
                        .pointerInput(pin.id) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                width = (width + drag.x).coerceIn(80 * density, 900 * density)
                            }
                        }
                )
            }
        }
    }
}

/** Asked before a second floating window: only one is open at a time. */
@Composable
fun FloatWarning(model: AppViewModel) {
    val ask = model.floatAsk ?: return
    @Composable
    fun name(which: Floating) = when (which) {
        Floating.CALCULATOR -> tr("the calculator", "الآلة الحاسبة")
        Floating.SIDE -> tr("the second PDF", "الملف الثاني")
        Floating.PIN -> tr("the pinned part", "الجزء المثبت")
    }
    val next = name(ask.next)
    // Two pins are the same kind of window, and need telling apart.
    val now = if (ask.now == ask.next) tr("the one already open", "النافذة المفتوحة") else name(ask.now)
    val title = tr("One floating window at a time", "نافذة عائمة واحدة في كل مرة")
    AlertDialog(
        onDismissRequest = { model.floatAsk = null },
        title = { Text(title) },
        text = { Text(tr("Opening $next will minimize $now.", "فتح $next سيطوي $now.")) },
        confirmButton = { TextButton({ model.confirmFloat() }) { Text(tr("Open and minimize", "افتح واطوِ الأخرى")) } },
        dismissButton = { TextButton({ model.floatAsk = null }) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/** Actions for selected text or selected drawings. */
@Composable
fun PickBar(model: AppViewModel, open: OpenBook) {
    val session = open.session
    val context = LocalContext.current
    val text = session.textSelection
    val selection = session.selection
    if (text == null && selection == null && !session.speaking) return

    Surface(
        Modifier.padding(horizontal = 8.dp), RoundedCornerShape(24.dp),
        MaterialTheme.colorScheme.background, shadowElevation = 6.dp,
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.Start, Alignment.CenterVertically) {
            if (session.speaking) TextButton(onClick = { model.stopSpeaking() }) { Text(tr("Stop reading", "إيقاف القراءة")) }
            if (text != null) {
                fun picked() = session.text.ready[text.page]?.text(text.from, text.to).orEmpty()
                val copied = "Copied." to "تم النسخ."
                TextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("JoyfulNotes", picked()))
                    model.message = copied
                    session.textSelection = null
                }) { Text(tr("Copy", "نسخ")) }
                TextButton(onClick = {
                    val last = session.text.ready[text.page]?.words?.lastIndex ?: 0
                    session.textSelection = text.copy(from = 0, to = last)
                }) { Text(tr("Whole page", "الصفحة كلها")) }
                TextButton(onClick = { model.speak(picked()) }) { Text(tr("Read aloud", "قراءة")) }
                TextButton(onClick = { session.textSelection = null }) { Text(tr("Done", "تم")) }
            }
            if (selection != null) {
                TextButton(onClick = {
                    model.edit(selection.page) { marks ->
                        marks.copy(
                            strokes = marks.strokes.filterIndexed { i, _ -> i !in selection.strokes },
                            notes = marks.notes.filterNot { it.id in selection.notes },
                        )
                    }
                    session.selection = null
                }) { Text(tr("Delete", "حذف")) }
                TextButton(onClick = {
                    val marks = model.marksOf(selection.page)
                    val step = 0.03f
                    val strokes = marks.strokes.filterIndexed { i, _ -> i in selection.strokes }
                        .map { s -> s.withPoints(s.points.map { Pt(it.x + step, it.y + step, it.f) }) }
                    val stamp = System.currentTimeMillis()
                    // A voice note owns its recording, so it is not copied.
                    val notes = marks.notes.filter { it.id in selection.notes && (it.audio == null || it.type == NoteType.IMAGE) }
                        .mapIndexed { i, n -> n.copy(id = stamp + i, x = n.x + step, y = n.y + step) }
                    model.edit(selection.page) { it.copy(strokes = it.strokes + strokes, notes = it.notes + notes) }
                    // The copy is what stays selected, ready to be dragged into place.
                    session.selection = Selection(
                        selection.page,
                        (marks.strokes.size until marks.strokes.size + strokes.size).toSet(),
                        notes.map { it.id }.toSet(),
                    ).takeUnless { it.isEmpty }
                }) { Text(tr("Duplicate", "تكرار")) }
                (PEN_COLORS + colorList(model.settings.customPen)).forEach { color ->
                    Box(
                        Modifier.padding(horizontal = 4.dp).size(28.dp).clip(CircleShape)
                            .background(Color(0xFF000000.toInt() or color))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable {
                                model.edit(selection.page) { marks ->
                                    marks.copy(
                                        strokes = marks.strokes.mapIndexed { i, s ->
                                            if (i in selection.strokes) s.withColor(color) else s
                                        },
                                        notes = marks.notes.map { if (it.id in selection.notes) it.copy(color = color) else it },
                                    )
                                }
                            }
                    )
                }
                TextButton(onClick = {
                    val marks = model.marksOf(selection.page)
                    selectionArea(marks, selection, Painter::area)?.let { area ->
                        model.capture(selection.page, area) { session.shared = it }
                    }
                }) { Text(tr("Copy as image", "نسخ كصورة")) }
                TextButton(onClick = { session.selection = null }) { Text(tr("Done", "تم")) }
            }
        }
    }
}
