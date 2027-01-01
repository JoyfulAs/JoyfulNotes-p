package app.inkpdf.ui

import androidx.compose.foundation.verticalScroll
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.TableSession
import app.inkpdf.data.writeTablePdf
import app.inkpdf.model.Column as Field
import app.inkpdf.model.ColumnType
import app.inkpdf.model.Look
import app.inkpdf.model.Record
import app.inkpdf.model.Table
import app.inkpdf.model.TableView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** What the screen is doing with one table, apart from the records themselves. */
private class TableState {
    var search by mutableStateOf("")
    var searching by mutableStateOf(false)
    var filter by mutableStateOf<Pair<Int, String>?>(null)
    var cell by mutableStateOf<Pair<Int, Int>?>(null) // record and column being typed into
    var record by mutableStateOf<Int?>(null) // the record opened on its own
    var column by mutableStateOf<Pair<Field?, Int?>?>(null) // a column to edit, or one to add after
    var tour by mutableStateOf(false) // the walk-through
    var columns by mutableStateOf(false) // choosing a column to rename or change
    var colouring by mutableStateOf(false) // choosing the table's colour

    fun showEverything() {
        search = ""
        searching = false
        filter = null
    }
}

/** A structured note: one set of records, shown as a grid, a list, groups or the printed page. */
@Composable
fun TableScreen(model: AppViewModel, session: TableSession) {
    val table = session.table
    val state = remember(session) { TableState().apply { tour = !model.settings.tableTourSeen } }
    val remind = rememberReminders(model, session)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val view = if (table.view != TableView.AUTO) table.view else if (tablet) TableView.TABLE else TableView.LIST

    val filter = state.filter?.takeIf { table.column(it.first) != null }
    val look = Look(state.search, filter?.first, filter?.second.orEmpty())
    // The order is worked out when the question changes, not while a cell is being typed into,
    // so a record does not jump away from under the fingers.
    val order = remember(session, table.sortBy, table.ascending, look, table.rows.map { it.id }, table.columns.map { it.id to it.type }) {
        table.shown(look).map { it.id }
    }
    val rows = remember(order, table.rows) {
        val byId = table.rows.associateBy { it.id }
        order.mapNotNull { byId[it] }
    }
    val duplicates = remember(table) { if (table.checks) table.duplicates() else emptySet() }
    val incomplete = remember(table) { if (table.checks) table.incomplete() else emptySet() }
    fun flag(id: Int): Pair<Boolean, Boolean> = (id in duplicates) to (id in incomplete)

    fun add() {
        state.showEverything()
        val id = session.table.next
        val next = session.table.addRow()
        if (next === session.table) return
        session.change(next)
        if (view == TableView.TABLE) {
            val first = next.columns.first()
            if (first.type == ColumnType.TEXT || first.type == ColumnType.NUMBER) state.cell = id to first.id
            scope.launch {
                delay(50)
                list.animateScrollToItem(next.rows.lastIndex)
            }
        } else {
            state.record = id
        }
    }

    BackHandler {
        when {
            state.cell != null -> state.cell = null
            state.searching -> state.showEverything()
            else -> model.closeTable()
        }
    }

    Tinted(table.tint) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        TopRow(model, session, state, look)
        ViewSwitch(view) {
            state.cell = null
            session.arrange(session.table.copy(view = it))
        }
        // Said once, while there is still nothing filled in, then it gets out of the way.
        if ((view == TableView.TABLE || view == TableView.LIST) && table.rows.isNotEmpty() &&
            table.rows.all { row -> table.columns.all { row[it.id].isEmpty() } }
        ) {
            Text(
                if (view == TableView.TABLE) tr("Tap a box to type. Tap a column title to change it.", "اضغط على خانة للكتابة. اضغط على عنوان العمود لتغييره.")
                else tr("Tap a card to fill it in.", "اضغط على بطاقة لملئها."),
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), textAlign = TextAlign.Center,
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.searching) SearchPill(state.search, tr("Search the table", "ابحث في الجدول"), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            state.search = it
        }
        Narrowed(session, state)
        // Offered once there is a date to be reminded of, and only for lists that can be ticked off.
        if (!table.remind && !model.settings.remindAsked && table.columns.any { it.tick } && table.due().isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Remind you on the day something is due?", "هل نذكّرك في يوم استحقاق كل شيء؟"), Modifier.weight(1f), fontSize = 13.sp)
                TextButton({ model.settings.remindAsked = true }) { Text(tr("No", "لا")) }
                TextButton({ remind(true) }) { Text(tr("Remind me", "ذكّرني"), fontWeight = FontWeight.Bold) }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (view) {
                TableView.PREVIEW -> Preview(model, session, look)
                TableView.GROUPS -> Groups(session, state, rows, ::flag)
                TableView.LIST, TableView.AUTO -> Centered(READABLE_WIDTH) { Records(session, state, rows, list, ::flag) }
                TableView.TABLE -> Grid(session, state, rows, list, ::flag)
            }
            if (rows.isEmpty() && view != TableView.PREVIEW) {
                Text(
                    if (table.rows.isEmpty()) tr("No rows yet. Tap Add row.", "لا توجد صفوف بعد. اضغط «أضف صفاً».")
                    else tr("Nothing matches.", "لا توجد نتائج."),
                    Modifier.align(Alignment.Center).padding(32.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
        if (state.tour && view != TableView.PREVIEW && state.record == null) {
            TableTour(table, view == TableView.TABLE) {
                state.tour = false
                model.settings.tableTourSeen = true
            }
        }
        if (view == TableView.LIST || view == TableView.AUTO || view == TableView.GROUPS) TotalsStrip(table, rows, look.narrowed)
        if (view != TableView.PREVIEW) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(
                    if (look.narrowed) "${rows.size} / ${table.rows.size}" else tr("Rows: ", "الصفوف: ") + table.rows.size,
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                )
                OutlinedButton(
                    onClick = { state.column = null to null }, Modifier.padding(end = 8.dp),
                    enabled = table.columns.size < Table.MOST_COLUMNS, shape = RoundedCornerShape(14.dp),
                ) { Text(tr("Add column", "أضف عموداً"), maxLines = 1) }
                Button(onClick = ::add, enabled = table.rows.size < Table.MOST_ROWS, shape = RoundedCornerShape(14.dp)) {
                    Icon(InkIcons.Add, null, Modifier.size(18.dp))
                    Text(tr("Add row", "أضف صفاً"), Modifier.padding(start = 6.dp), maxLines = 1)
                }
            }
        }
    }

    if (state.columns) AlertDialog(
        onDismissRequest = { state.columns = false },
        title = { Text(tr("Which column?", "أي عمود؟")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                table.columns.forEach { column ->
                    Text(
                        column.name, Modifier.fillMaxWidth().clickable { state.columns = false; state.column = column to null }.padding(vertical = 14.dp),
                        fontSize = 16.sp,
                    )
                }
            }
        },
        confirmButton = { TextButton({ state.columns = false }) { Text(tr("Cancel", "إلغاء")) } },
    )
    state.record?.let { id ->
        RecordSheet(session, id, order, show = { state.showEverything(); state.record = it }) { state.record = null }
    }
    state.column?.let { (edit, after) -> ColumnDialog(session, edit, after) { state.column = null } }
    if (state.colouring) ColourDialog(table.tint, { session.arrange(session.table.copy(tint = it)) }) { state.colouring = false }
    }
}

@Composable
private fun TopRow(model: AppViewModel, session: TableSession, state: TableState, look: Look) {
    val context = LocalContext.current
    val remind = rememberReminders(model, session)
    val screen = LocalConfiguration.current.screenWidthDp
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.saveTablePdf(look, it)
    }
    var name by remember(session) { mutableStateOf(session.title) }
    var sharing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    val table = session.table
    val rtl = LocalArabic.current
    val title = tr("Table name", "اسم الجدول")

    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = model::closeTable) {
            Icon(InkIcons.Back, tr("Back to your books", "العودة إلى كتبك"), Modifier.graphicsLayer { scaleX = if (rtl) -1f else 1f })
        }
        BasicTextField(
            name, { name = it.take(120); model.renameTable(name) },
            Modifier.weight(1f).padding(horizontal = 4.dp).semantics { contentDescription = title },
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        )
        IconButton(onClick = session::undo, enabled = session.canUndo) { Icon(InkIcons.Undo, tr("Undo", "تراجع")) }
        IconButton(onClick = { if (state.searching) state.showEverything() else state.searching = true }) {
            Icon(InkIcons.Search, tr("Search the table", "ابحث في الجدول"))
        }
        Box {
            IconButton(onClick = { sharing = true }) { Icon(InkIcons.Export, tr("Share or print", "مشاركة أو طباعة")) }
            DropdownMenu(sharing, { sharing = false }) {
                Item(tr("Share PDF", "مشاركة PDF")) {
                    sharing = false
                    model.shareTablePdf(look) { uri, file -> sharePdf(context, uri, file) }
                }
                Item(tr("Save PDF", "حفظ PDF")) {
                    sharing = false
                    saver.launch(session.title + ".pdf")
                }
                Item(tr("See the pages first", "عاين الصفحات أولاً")) {
                    sharing = false
                    state.cell = null
                    session.arrange(table.copy(view = TableView.PREVIEW))
                }
                Item(tr("Print", "طباعة")) {
                    sharing = false
                    model.tablePdf(look) { file, fileName -> printPdf(context, file, fileName) }
                }
            }
        }
        Box {
            IconButton(onClick = { menu = "top" }) { Icon(InkIcons.More, tr("Table options", "خيارات الجدول")) }
            DropdownMenu(menu != null, { menu = null }) {
                when (menu) {
                    "top" -> {
                        Item(tr("Show me how", "علّمني الطريقة")) {
                            menu = null
                            state.tour = true
                            if (table.view == TableView.GROUPS || table.view == TableView.PREVIEW) session.arrange(table.copy(view = TableView.AUTO))
                        }
                        Item(tr("Rename or change columns…", "تسمية أو تعديل الأعمدة…")) { menu = null; state.columns = true }
                        Item(tr("Table colour…", "لون الجدول…")) { menu = null; state.colouring = true }
                        Item(tr("Fit columns to the screen", "ضبط الأعمدة على الشاشة")) {
                            menu = null
                            session.arrange(table.fitted(screen - NUMBER.value.toInt()).copy(view = TableView.TABLE))
                        }
                        if (table.columns.any { it.type == ColumnType.DATE }) {
                            Item((if (table.remind) "✓ " else "") + tr("Remind me on due dates", "ذكّرني في المواعيد")) {
                                menu = null
                                remind(!table.remind)
                            }
                        }
                        Item(tr("Put in order by…", "رتّب حسب…")) { menu = "sort" }
                        Item(tr("Show only…", "اعرض فقط…")) { menu = "filter" }
                        Item(tr("Group together by…", "جمّع حسب…")) { menu = "group" }
                        Item((if (table.checks) "✓ " else "") + tr("Point out repeats and blanks", "أظهر المكرر والفارغ")) {
                            menu = null
                            session.arrange(table.copy(checks = !table.checks))
                        }
                        Item(tr("Paper: ", "الورق: ") + if (table.letter) "Letter" else "A4") {
                            session.arrange(table.copy(letter = !table.letter))
                        }
                    }
                    "sort" -> {
                        Item(tr("No sorting", "بدون ترتيب")) { menu = null; session.arrange(table.copy(sortBy = null)) }
                        table.columns.forEach { column ->
                            Item(column.name) {
                                menu = null
                                // Choosing the same column again turns the order round.
                                session.arrange(table.copy(sortBy = column.id, ascending = table.sortBy != column.id || !table.ascending))
                            }
                        }
                    }
                    "group" -> {
                        table.columns.forEach { column ->
                            Item(column.name) {
                                menu = null
                                session.arrange(table.copy(groupBy = column.id, view = TableView.GROUPS))
                            }
                        }
                    }
                    "filter" -> table.columns.forEach { column -> Item(column.name) { menu = "filter:${column.id}" } }
                    else -> {
                        val column = menu?.substringAfter(':')?.toIntOrNull() ?: 0
                        table.values(column).take(60).forEach { value ->
                            Item(value.ifEmpty { tr("(empty)", "(فارغ)") }) {
                                menu = null
                                state.filter = column to value
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Item(text: String, enabled: Boolean = true, click: () -> Unit) =
    DropdownMenuItem({ Text(text, maxLines = 2) }, click, enabled = enabled)

@Composable
private fun ViewSwitch(view: TableView, choose: (TableView) -> Unit) {
    // Two ways to fill it in and a look at the printed pages. Groups are a place you visit and come back from.
    if (view == TableView.GROUPS) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Grouped", "مجمّعة"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = { choose(TableView.AUTO) }) { Text(tr("Back to editing", "العودة إلى التعديل")) }
        }
        return
    }
    val names = listOf(
        TableView.TABLE to tr("Table", "جدول"), TableView.LIST to tr("Cards", "بطاقات"),
        TableView.PREVIEW to tr("Preview", "معاينة"),
    )
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Alignment.Center) {
        Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp),
        ) {
            names.forEach { (each, label) ->
                val on = view == each
                Box(
                    Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(11.dp))
                        .background(if (on) MaterialTheme.colorScheme.background else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { choose(each) },
                    Alignment.Center,
                ) {
                    Text(
                        label, fontSize = 13.sp, maxLines = 1,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Says what is sorting or filtering the records, each with its way out. */
@Composable
private fun Narrowed(session: TableSession, state: TableState) {
    val table = session.table
    val sorted = table.column(table.sortBy)
    val filtered = table.column(state.filter?.first)
    // Grouping also shapes the printed pages, so it stays in sight after leaving the groups.
    val grouped = table.column(table.groupBy)
    if (sorted == null && filtered == null && grouped == null) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
        if (sorted != null) Tag(sorted.name + if (table.ascending) " ↑" else " ↓") { session.arrange(table.copy(sortBy = null)) }
        if (grouped != null) Tag(tr("Grouped by ", "مجمّعة حسب ") + grouped.name) {
            session.arrange(table.copy(groupBy = null, view = if (table.view == TableView.GROUPS) TableView.AUTO else table.view))
        }
        if (filtered != null) Tag(filtered.name + ": " + state.filter?.second.orEmpty().ifEmpty { "—" }) { state.filter = null }
    }
}

@Composable
private fun Tag(text: String, remove: () -> Unit) {
    val drop = tr("Remove", "إزالة") + " " + text
    OutlinedButton(onClick = remove, Modifier.semantics { contentDescription = drop }, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Text(text, fontSize = 13.sp)
        Icon(InkIcons.Close, null, Modifier.padding(start = 6.dp).size(14.dp))
    }
}

/** The spreadsheet: numbers and names stay put, the other columns slide sideways together. */
@Composable
private fun Grid(
    session: TableSession, state: TableState, rows: List<Record>, list: LazyListState, flag: (Int) -> Pair<Boolean, Boolean>,
) {
    val table = session.table
    val side = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A very wide first column would leave no room to slide the rest, so it slides too.
        val frozen = if (table.columns.first().width.dp < maxWidth * 0.45f) 1 else 0
        val held = table.columns.take(frozen)
        val loose = table.columns.drop(frozen)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(44.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.width(NUMBER).fillMaxHeight().ruled(), Alignment.Center) { Text("#", fontSize = 12.sp) }
                held.forEach { Heading(session, state, it) }
                Row(Modifier.weight(1f).horizontalScroll(side)) {
                    loose.forEach { Heading(session, state, it) }
                    val add = tr("Add column", "أضف عموداً")
                    Box(
                        Modifier.width(56.dp).fillMaxHeight().clickable { state.column = null to null }.semantics { contentDescription = add },
                        Alignment.Center,
                    ) { Icon(InkIcons.Add, null, Modifier.size(20.dp)) }
                }
            }
            LazyColumn(Modifier.weight(1f), state = list) {
                items(rows, key = { it.id }) { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        RowNumber(session, state, row, table.number(row.id), flag(row.id))
                        held.forEach { Cell(session, state, row, it, side) }
                        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(side)) {
                            loose.forEach { Cell(session, state, row, it, side) }
                        }
                    }
                }
            }
            TotalsRow(table, rows, state.search.isNotBlank() || state.filter != null, held, loose, side, NUMBER)
        }
    }
}

private val NUMBER = 44.dp

@Composable
private fun Modifier.ruled() = border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Heading(session: TableSession, state: TableState, column: Field) {
    var menu by remember { mutableStateOf<String?>(null) }
    val table = session.table
    val density = LocalDensity.current.density
    val way = rememberUpdatedState(if (LocalArabic.current) -1f else 1f)
    val label = tr("Column", "العمود") + " " + column.name
    val resize = tr("Resize", "تغيير العرض") + " " + column.name
    Box(Modifier.width(column.width.dp).fillMaxHeight().ruled()) {
        Row(
            Modifier.fillMaxSize().combinedClickable(onLongClick = { state.colouring = true }) { menu = "top" }.semantics { contentDescription = label }.padding(start = 10.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(column.name, Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Says the title can be tapped, and which way the column is in order.
            Text(
                if (table.sortBy != column.id) "▾" else if (table.ascending) "↑" else "↓",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The edge of the heading is dragged to make the column wider or narrower.
        Box(
            Modifier.align(Alignment.CenterEnd).width(18.dp).fillMaxHeight().semantics { contentDescription = resize }
                .pointerInput(column.id) {
                    var width = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { width = session.table.column(column.id)?.width?.toFloat() ?: 140f },
                    ) { change, moved ->
                        change.consume()
                        width = (width + way.value * moved / density).coerceIn(Table.NARROWEST.toFloat(), Table.WIDEST.toFloat())
                        session.table.column(column.id)?.let { session.arrange(session.table.change(it.copy(width = width.toInt()))) }
                    }
                },
            Alignment.CenterEnd,
        ) { Box(Modifier.width(3.dp).height(18.dp).background(MaterialTheme.colorScheme.outlineVariant)) }
        DropdownMenu(menu != null, { menu = null }) {
            if (menu == "filter") {
                table.values(column.id).take(60).forEach { value ->
                    Item(value.ifEmpty { tr("(empty)", "(فارغ)") }) { menu = null; state.filter = column.id to value }
                }
            } else {
                Item(tr("Rename or change column", "تسمية أو تعديل العمود")) { menu = null; state.column = column to null }
                Item(tr("Order: A to Z, small first", "رتّب من الأصغر للأكبر")) { menu = null; session.arrange(table.copy(sortBy = column.id, ascending = true)) }
                Item(tr("Order: Z to A, big first", "رتّب من الأكبر للأصغر")) { menu = null; session.arrange(table.copy(sortBy = column.id, ascending = false)) }
                Item(tr("Show only…", "اعرض فقط…")) { menu = "filter" }
                Item(tr("Group by this", "جمّع حسب هذا")) { menu = null; session.arrange(table.copy(groupBy = column.id, view = TableView.GROUPS)) }
                Item(tr("Move earlier", "انقل للخلف"), table.columns.first().id != column.id) { menu = null; session.change(table.moveColumn(column.id, -1)) }
                Item(tr("Move later", "انقل للأمام"), table.columns.last().id != column.id) { menu = null; session.change(table.moveColumn(column.id, 1)) }
                Item(tr("Add a column after", "أضف عموداً بعده")) { menu = null; state.column = null to column.id }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowNumber(session: TableSession, state: TableState, row: Record, number: Int, flags: Pair<Boolean, Boolean>) {
    var menu by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val table = session.table
    val label = tr("Row", "الصف") + " " + number
    // Moving means nothing while something else decides the order.
    val free = table.sortBy == null && state.filter == null && state.search.isBlank()
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.width(NUMBER).fillMaxHeight().heightIn(min = 44.dp).ruled()
            .background(if (flags.first) colors.errorContainer else colors.background)
            .combinedClickable(onLongClick = { state.colouring = true }) { menu = true; sure = false }.semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Text(
            "$number" + if (flags.second) " •" else "", fontSize = 12.sp,
            color = if (flags.second) colors.primary else colors.onSurfaceVariant,
        )
        DropdownMenu(menu, { menu = false }) {
            Item(tr("Fill in this row", "املأ هذا الصف")) { menu = false; state.cell = null; state.record = row.id }
            Item(tr("Insert above", "أدرج فوقه"), free) {
                menu = false
                session.change(table.addRow(table.rows.indexOfFirst { it.id == row.id }))
            }
            Item(tr("Insert below", "أدرج تحته"), free) {
                menu = false
                session.change(table.addRow(table.rows.indexOfFirst { it.id == row.id } + 1))
            }
            Item(tr("Duplicate", "تكرار")) { menu = false; session.change(table.duplicateRow(row.id)) }
            Item(tr("Move up", "انقل لأعلى"), free) { menu = false; session.change(table.moveRow(row.id, -1)) }
            Item(tr("Move down", "انقل لأسفل"), free) { menu = false; session.change(table.moveRow(row.id, 1)) }
            Item(if (sure) tr("Confirm?", "تأكيد؟") else tr("Delete", "حذف")) {
                if (sure) { menu = false; state.cell = null; session.change(table.removeRow(row.id)) } else sure = true
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cell(session: TableSession, state: TableState, row: Record, column: Field, side: ScrollState) {
    val value = row[column.id]
    val mine = row.id to column.id
    val editing = state.cell == mine
    val wrong = !Table.fits(column, value)
    val colors = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    val number = column.type == ColumnType.NUMBER
    val label = column.name + ", " + tr("row", "صف") + " " + session.table.number(row.id)
    val style = TextStyle(
        color = if (wrong) colors.error else colors.onBackground, fontSize = 14.sp,
        textAlign = if (number) TextAlign.End else TextAlign.Start,
    )
    Box(
        Modifier.width(column.width.dp).fillMaxHeight().heightIn(min = 44.dp).ruled()
            .then(if (editing) Modifier.border(2.dp, colors.primary) else Modifier)
            .combinedClickable(enabled = !editing, onLongClick = { state.colouring = true }) {
                if (column.type == ColumnType.TEXT || number) state.cell = mine
                else { state.cell = null; picking = true }
            }
            .semantics { contentDescription = label }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        Alignment.CenterStart,
    ) {
        if (column.tick && !wrong) {
            TickBox(column.ticked(value), label, Modifier.matchParentSize()) {
                state.cell = null
                session.change(session.table.set(row.id, column.id, column.choices[if (it) 0 else 1]))
            }
        } else if (editing) {
            var typed by remember(mine) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
            // Undo changes the record from outside; the field follows.
            if (typed.text != value) typed = TextFieldValue(value, TextRange(value.length))
            val focus = remember { FocusRequester() }
            var had by remember { mutableStateOf(false) }
            LaunchedEffect(mine) { focus.requestFocus() }
            // Next goes along the record, then down to the start of the following one.
            fun next() {
                val table = session.table
                val typable = table.columns.filter { it.type == ColumnType.TEXT || it.type == ColumnType.NUMBER }
                val after = typable.getOrNull(typable.indexOfFirst { it.id == column.id } + 1)
                val below = table.rows.getOrNull(table.rows.indexOfFirst { it.id == row.id } + 1)
                state.cell = when {
                    after != null -> row.id to after.id
                    below != null -> below.id to typable.first().id
                    else -> null
                }
            }
            BasicTextField(
                typed,
                {
                    typed = it.copy(text = it.text.take(Table.MOST_LETTERS))
                    session.change(session.table.set(row.id, column.id, typed.text), mine)
                },
                Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged {
                    if (it.isFocused) had = true
                    else if (had && state.cell == mine) state.cell = null
                },
                textStyle = style,
                cursorBrush = SolidColor(colors.primary),
                singleLine = number,
                keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { next() }),
            )
        } else {
            var shaped by remember { mutableStateOf<TextLayoutResult?>(null) }
            val struck = column.id == session.table.naming.id && session.table.done(row)
            Text(
                value, Modifier.fillMaxWidth().struck(struck, shaped, colors.onSurfaceVariant),
                style = if (struck) style.copy(color = colors.onSurfaceVariant) else style,
                maxLines = 4, overflow = TextOverflow.Ellipsis, onTextLayout = { shaped = it },
            )
        }
        if (column.type == ColumnType.CHOICE) DropdownMenu(picking, { picking = false }) {
            column.choices.forEach { choice ->
                Item(choice) { picking = false; session.change(session.table.set(row.id, column.id, choice)) }
            }
            Item(tr("Clear", "مسح")) { picking = false; session.change(session.table.set(row.id, column.id, "")) }
        }
    }
    if (picking && column.type == ColumnType.DATE) PickDate(value, { picking = false }) {
        session.change(session.table.set(row.id, column.id, it))
    }
}

/** A record as an entry to read: its first column as the name, the rest under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Entry(session: TableSession, row: Record, flags: Pair<Boolean, Boolean>, hold: () -> Unit, open: () -> Unit) {
    val table = session.table
    val colors = MaterialTheme.colorScheme
    val first = table.columns.first()
    val number = table.number(row.id)
    val tick = table.columns.firstOrNull { it.tick }
    val done = table.done(row)
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = hold, onClick = open)) {
    if (tick != null) {
        val label = tick.name + ", " + tr("row", "صف") + " " + number
        TickBox(tick.ticked(row[tick.id]), label, Modifier.padding(start = 8.dp).size(48.dp)) {
            session.change(session.table.set(row.id, tick.id, tick.choices[if (it) 0 else 1]))
        }
    }
    Column(
        Modifier.weight(1f).padding(start = if (tick == null) 20.dp else 4.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        var shaped by remember { mutableStateOf<TextLayoutResult?>(null) }
        Text(
            row[first.id].ifEmpty { tr("Row", "صف") + " $number" }, Modifier.struck(done, shaped, colors.onSurfaceVariant),
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (done) colors.onSurfaceVariant else colors.onBackground,
            onTextLayout = { shaped = it },
        )
        table.columns.drop(1).filter { it.id != tick?.id }.forEach { column ->
            val value = row[column.id]
            if (value.isNotEmpty()) Row(Modifier.fillMaxWidth()) {
                Text(column.name, Modifier.widthIn(min = 72.dp, max = 120.dp).padding(end = 10.dp), fontSize = 13.sp, color = colors.onSurfaceVariant)
                Text(value, Modifier.weight(1f), fontSize = 14.sp, color = if (Table.fits(column, value)) colors.onBackground else colors.error)
            }
        }
        if (table.columns.all { row[it.id].isEmpty() }) Text(tr("Tap to fill in: ", "اضغط للملء: ") + table.columns.joinToString(" · ") { it.name }, fontSize = 13.sp, color = colors.onSurfaceVariant)
        if (flags.first) Text(tr("Duplicate", "مكرر"), fontSize = 12.sp, color = colors.error)
        if (flags.second) Text(tr("Incomplete", "ناقص"), fontSize = 12.sp, color = colors.primary)
    }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
private fun Records(
    session: TableSession, state: TableState, rows: List<Record>, list: LazyListState, flag: (Int) -> Pair<Boolean, Boolean>,
) {
    LazyColumn(Modifier.fillMaxSize(), state = list) {
        items(rows, key = { it.id }) { row -> Entry(session, row, flag(row.id), { state.colouring = true }) { state.record = row.id } }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Groups(session: TableSession, state: TableState, rows: List<Record>, flag: (Int) -> Pair<Boolean, Boolean>) {
    val table = session.table
    val by = table.column(table.groupBy)
    Centered(READABLE_WIDTH) {
        if (by == null) {
            Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                Text(tr("Group by which column?", "جمّع حسب أي عمود؟"), textAlign = TextAlign.Center)
                table.columns.forEach { column ->
                    OutlinedButton(onClick = { session.arrange(table.copy(groupBy = column.id)) }) { Text(column.name) }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                table.groups(rows, by.id).forEach { (value, held) ->
                    stickyHeader(key = "group $value") {
                        Text(
                            by.name + ": " + value.ifEmpty { "—" } + "  (" + held.size + ")" +
                                table.columns.filter { it.summed }.joinToString("") { c ->
                                    table.total(c.id, held)?.let { "  ·  " + c.name + ": " + Table.written(it) }.orEmpty()
                                },
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 20.dp, vertical = 8.dp),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    items(held, key = { it.id }) { row -> Entry(session, row, flag(row.id), { state.colouring = true }) { state.record = row.id } }
                }
            }
        }
    }
}

private const val PREVIEW_PAGES = 10

/** The pages exactly as they will be shared or printed. */
@Composable
private fun Preview(model: AppViewModel, session: TableSession, look: Look) {
    val context = LocalContext.current
    val table = session.table
    val arabic = LocalArabic.current
    var close by remember { mutableStateOf(false) } // tapping a page brings it nearer
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)) {
        val full = maxWidth
        val across = minOf(full, PAGES_WIDTH) - 24.dp
        // Drawn half as sharp again as it first shows, so it holds up when brought nearer.
        val wide = with(LocalDensity.current) { (across.toPx() * 1.5f).toInt() }.coerceIn(1, 1600)
        val pages by produceState<Pair<List<Bitmap>, Int>?>(null, table, look, session.title, arabic, wide) {
            delay(200)
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(context.cacheDir, "table-preview.pdf")
                    val count = writeTablePdf(file, session.title, table, arabic, look)
                    PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                        List(minOf(pdf.pageCount, PREVIEW_PAGES)) { index ->
                            pdf.openPage(index).use { page ->
                                val bitmap = Bitmap.createBitmap(wide, wide * page.height / page.width, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmap
                            }
                        } to count
                    }
                }.getOrNull()
            }
        }
        val made = pages
        if (made == null) {
            Text(tr("Making the pages…", "جارٍ إعداد الصفحات…"), Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val page = tr("Page", "صفحة")
            val width = if (close) across * 2.2f else across
            Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            LazyColumn(
                Modifier.width(maxOf(full, width + 24.dp)).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(made.first.size) { index ->
                    Image(
                        made.first[index].asImageBitmap(), "$page ${index + 1}",
                        Modifier.width(width).clickable { close = !close }, contentScale = ContentScale.FillWidth,
                    )
                }
                if (made.second > made.first.size) item {
                    Text(tr("Pages in the PDF: ", "صفحات الملف: ") + made.second, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            }
        }
    }
}

private fun sharePdf(context: Context, uri: android.net.Uri, name: String) {
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TITLE, name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(name, uri)
    context.startActivity(Intent.createChooser(send, name))
}

/** Hands the finished PDF to Android's print screen. */
private fun printPdf(context: Context, file: File, name: String) {
    val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    manager.print(name, object : PrintDocumentAdapter() {
        override fun onLayout(
            old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal?,
            callback: LayoutResultCallback, extras: Bundle?,
        ) {
            if (cancel?.isCanceled == true) callback.onLayoutCancelled()
            else callback.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
        }

        override fun onWrite(
            pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancel: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            try {
                file.inputStream().use { input -> FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) } }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }
    }, null)
}
