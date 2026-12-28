package app.inkpdf.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.Reminders
import app.inkpdf.TableSession
import app.inkpdf.model.Column as Field
import app.inkpdf.model.Record
import app.inkpdf.model.Table

/**
 * One quick pen stroke through ticked-off words. It is drawn when the tick is made; words already
 * done when the screen opens are simply shown struck.
 */
@Composable
fun Modifier.struck(on: Boolean, layout: TextLayoutResult?, color: Color): Modifier {
    val drawn by animateFloatAsState(if (on) 1f else 0f, tween(if (on) 240 else 120, easing = EaseOut), label = "strike")
    return drawWithContent {
        drawContent()
        val text = layout ?: return@drawWithContent
        if (drawn == 0f) return@drawWithContent
        val widths = List(text.lineCount) { text.getLineRight(it) - text.getLineLeft(it) }
        // The stroke runs through one line after another, as a hand would.
        var left = widths.sum() * drawn
        val lean = 1.dp.toPx()
        for (line in 0 until text.lineCount) {
            if (left <= 0f) break
            val length = minOf(left, widths[line])
            left -= length
            val y = (text.getLineTop(line) + text.getLineBottom(line)) / 2
            val rtl = layoutDirection == LayoutDirection.Rtl
            val start = if (rtl) text.getLineRight(line) else text.getLineLeft(line)
            val end = start + if (rtl) -length else length
            drawLine(color, Offset(start, y + lean), Offset(end, y - lean), 1.8.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** A yes-or-no value as a box. The whole of its space can be tapped. */
@Composable
fun TickBox(ticked: Boolean, label: String, modifier: Modifier = Modifier, change: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.toggleable(ticked, role = Role.Checkbox) {
            if (it) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            change(it)
        }.semantics { contentDescription = label },
        Alignment.Center,
    ) {
        val shape = RoundedCornerShape(7.dp)
        Box(
            Modifier.size(24.dp).clip(shape).background(if (ticked) colors.primary else Color.Transparent)
                .border(2.dp, if (ticked) colors.primary else colors.outline, shape),
            Alignment.Center,
        ) { if (ticked) Icon(InkIcons.Check, null, Modifier.size(18.dp), colors.onPrimary) }
    }
}

/** What each summed column adds up to, or null for the others. */
private fun totals(table: Table, rows: List<Record>): Map<Int, String> =
    table.columns.filter { it.summed }.mapNotNull { c -> table.total(c.id, rows)?.let { c.id to Table.written(it) } }.toMap()

/** The last line of the grid: each total stands under its own column and slides with it. */
@Composable
fun TotalsRow(table: Table, rows: List<Record>, narrowed: Boolean, held: List<Field>, loose: List<Field>, side: ScrollState, numberWidth: androidx.compose.ui.unit.Dp) {
    val sums = remember(table.columns, rows) { totals(table, rows) }
    if (table.columns.none { it.summed }) return
    val colors = MaterialTheme.colorScheme
    val word = if (narrowed) tr("Shown", "المعروض") else tr("Total", "المجموع")

    @Composable
    fun box(column: Field, first: Boolean) {
        val sum = sums[column.id]
        val text = sum ?: if (column.summed) "0" else if (first) word else ""
        val said = if (column.summed) "$word, ${column.name}: $text" else text
        Box(
            Modifier.width(column.width.dp).fillMaxHeight().padding(horizontal = 10.dp).semantics { contentDescription = said },
            if (column.summed) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurface) }
    }

    Row(Modifier.fillMaxWidth().height(44.dp).background(colors.surfaceVariant)) {
        Box(Modifier.width(numberWidth).fillMaxHeight(), Alignment.Center) { Text("Σ", fontSize = 16.sp, color = colors.primary) }
        held.forEach { box(it, it.id == table.columns.first().id) }
        Row(Modifier.weight(1f).horizontalScroll(side)) {
            loose.forEach { box(it, it.id == table.columns.first().id) }
        }
    }
}

/** The totals for the cards and groups, where there are no columns to stand under. */
@Composable
fun TotalsStrip(table: Table, rows: List<Record>, narrowed: Boolean) {
    val sums = remember(table.columns, rows) { totals(table, rows) }
    if (sums.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.surfaceVariant).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.spacedBy(24.dp), Alignment.CenterVertically,
    ) {
        Text(if (narrowed) tr("Total of shown", "مجموع المعروض") else tr("Total", "المجموع"), fontSize = 13.sp, color = colors.onSurfaceVariant)
        table.columns.forEach { column ->
            val sum = sums[column.id] ?: return@forEach
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(column.name, fontSize = 13.sp, color = colors.onSurfaceVariant)
                Text(sum, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
            }
        }
    }
}

/** What the walk-through remembers about the table as it was when a step began. */
private class Start(table: Table) {
    val rows = table.rows.size
    val filled = table.rows.sumOf { it.cells.size }
    val columns = table.columns.map { it.name to it.type }
}

private class Step(val title: String, val body: String, val done: ((Start, Table) -> Boolean)?)

/**
 * A walk-through done on the table itself. It sits under the table and never covers it, and each
 * step notices when the thing it asks for has been done.
 */
@Composable
fun TableTour(table: Table, grid: Boolean, close: () -> Unit) {
    val tick = table.columns.any { it.tick }
    val sum = table.columns.any { it.summed }
    val steps = listOfNotNull(
        Step(
            tr("1. A row is one thing", "١. الصف شيء واحد"),
            tr("One expense, one task, one person. Tap Add row.", "مصروف واحد أو مهمة أو شخص. اضغط «أضف صفاً»."),
        ) { start, now -> now.rows.size > start.rows },
        Step(
            tr("Fill it in", "املأه"),
            if (grid) tr("Tap any empty box and type. A date box opens a calendar.", "اضغط أي خانة فارغة واكتب. خانة التاريخ تفتح التقويم.")
            else tr("Tap a card, type in its fields, then tap Done.", "اضغط على بطاقة، واكتب في خاناتها، ثم اضغط تم."),
        ) { start, now -> now.rows.sumOf { it.cells.size } > start.filled },
        Step(
            tr("A column is a question", "العمود سؤال"),
            if (grid) tr("Its title is at the top, such as Amount. Tap a title, choose Rename or change column, type a new name and Save.", "عنوانه في الأعلى مثل «المبلغ». اضغط العنوان، واختر «تسمية أو تعديل العمود»، واكتب الاسم الجديد ثم حفظ.")
            else tr("To rename one, open the three dots at the top and choose Rename or change columns.", "لتغيير اسم عمود افتح النقاط الثلاث في الأعلى واختر «تسمية أو تعديل الأعمدة»."),
        ) { start, now -> now.columns.map { it.name to it.type } != start.columns },
        if (sum) Step(
            tr("It adds up for you", "الجمع تلقائي"),
            tr("Number columns are added at the bottom as you type. No formulas needed.", "أعمدة الأرقام تُجمع في الأسفل أثناء الكتابة، دون أي معادلات."),
            null,
        ) else null,
        if (tick) Step(
            tr("Tick it off", "علّم ما انتهى"),
            tr("Tap the box in the Done column and watch it cross off.", "اضغط المربع في عمود «تمت؟» ليُشطب."),
            null,
        ) else null,
        Step(
            tr("Nothing to fear", "لا تقلق"),
            tr("The curved arrow at the top undoes. The share button makes a PDF to send or print.", "السهم المنحني في الأعلى للتراجع. وزر المشاركة يصنع ملف PDF للإرسال أو الطباعة."),
            null,
        ),
    )
    var at by remember { mutableIntStateOf(0) }
    val index = at.coerceAtMost(steps.lastIndex)
    val step = steps[index]
    val start = remember(index) { Start(table) }
    val done = step.done?.invoke(start, table) == true
    val last = index == steps.lastIndex
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.primaryContainer)
                .padding(start = 16.dp, end = 8.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.title, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                IconButton(close) { Icon(InkIcons.Close, tr("Close the walk-through", "إغلاق الشرح"), Modifier.size(18.dp), colors.onPrimaryContainer) }
            }
            Text(step.body, Modifier.padding(end = 8.dp), fontSize = 14.sp, lineHeight = 20.sp, color = colors.onPrimaryContainer)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (done) tr("Well done.", "أحسنت.") else "${index + 1} / ${steps.size}",
                    Modifier.weight(1f), fontSize = 13.sp, textAlign = TextAlign.Start,
                    fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal, color = colors.onPrimaryContainer,
                )
                if (index > 0) TextButton({ at = index - 1 }) { Text(tr("Back", "رجوع"), color = colors.onPrimaryContainer) }
                Button({ if (last) close() else at = index + 1 }, shape = RoundedCornerShape(12.dp)) {
                    Text(if (last) tr("Finish", "إنهاء") else tr("Next", "التالي"))
                }
            }
        }
    }
}

/**
 * Turns reminders for this table on or off, asking Android for permission to notify when it is
 * first needed.
 */
@Composable
fun rememberReminders(model: AppViewModel, session: TableSession): (Boolean) -> Unit {
    val context = LocalContext.current
    fun set(on: Boolean) {
        session.arrange(session.table.copy(remind = on))
        model.remindersChanged(on)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) set(true)
        else model.message = "Allow notifications for JoyfulNotes to be reminded." to "اسمح بإشعارات JoyfulNotes لتصلك التذكيرات."
    }
    return { on ->
        model.settings.remindAsked = true
        if (on && !Reminders.allowed(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else set(on)
    }
}
