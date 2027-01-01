package app.inkpdf.ui

import app.inkpdf.model.MenuPins
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import app.inkpdf.model.clock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border

@Composable
fun TopBar(
    model: AppViewModel, open: OpenBook, state: ViewerState, dark: Boolean, compact: Boolean = false,
    export: () -> Unit,
) {
    val settings = model.settings
    val session = open.session
    Row(Modifier.fillMaxWidth().height(if (compact) 40.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { model.close() }) { Icon(InkIcons.Home, tr("Back", "رجوع")) }
        Text(
            open.book.name, Modifier.weight(1f).padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        model.focusLeft?.let {
            Text(clock(it), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
        }
        IconButton(onClick = { session.finding = true }) { Icon(InkIcons.Search, tr("Search", "بحث")) }
        IconButton(onClick = { session.wheel = true }) { Icon(InkIcons.More, tr("Menu", "القائمة")) }
    }
}

private fun nextInkView(model: AppViewModel, session: Session) {
    session.inkView = (session.inkView + 1) % 3
    model.message = when (session.inkView) {
        1 -> "Ink hidden. Drawing or erasing shows it again." to "تم إخفاء الرسم. الرسم أو المسح يُظهره مجدداً."
        2 -> "Highlights only (revision mode)" to "التظليل فقط (وضع المراجعة)"
        else -> "Ink shown." to "تم إظهار الرسم."
    }
}

/** Phones have little page to spare, so what floats over it is drawn smaller there. */
@Composable
internal fun onPhone(): Boolean = LocalConfiguration.current.smallestScreenWidthDp < 600

/** How much height one floating button takes: its touch area, which is larger than what is drawn. */
@Composable
internal fun floatingStep(): Dp = if (onPhone()) 44.dp else 48.dp

/** A small see-through disc over the page. The touch area stays large enough for a thumb. */
@Composable
internal fun FloatingButton(
    icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, click: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.size(floatingStep()).clip(CircleShape).clickable(source, null, onClick = click)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val phone = onPhone()
        Box(
            Modifier.pressScale(source).size(if (phone) 32.dp else 40.dp).clip(CircleShape)
                .background(colors.background.copy(alpha = if (phone) 0.78f else 0.9f))
                .border(1.dp, colors.onBackground.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(if (phone) 17.dp else 20.dp), if (on) colors.primary else colors.onBackground)
        }
    }
}

/** The two things left of the top bar when it is hidden: the way home and the menu. */
@Composable
fun BoxScope.FloatingTop(model: AppViewModel, open: OpenBook) {
    FloatingButton(InkIcons.Home, tr("Back", "رجوع"), Modifier.align(Alignment.TopStart).padding(2.dp)) { model.close() }
    FloatingButton(InkIcons.More, tr("Menu", "القائمة"), Modifier.align(Alignment.TopEnd).padding(2.dp)) { open.session.wheel = true }
}

internal class Tile(val id: String, val icon: ImageVector, val label: String, val on: Boolean = false, val action: () -> Unit)

/** Everything that can be done with the open book, in the groups the menu shows. */
@Composable
internal fun bookTiles(
    model: AppViewModel, open: OpenBook, state: ViewerState, export: () -> Unit, chooseSide: () -> Unit,
): List<List<Tile>> {
    val settings = model.settings
    val session = open.session
    val bookmarked = model.bookmarked(state.current)
    val bookmarkName = tr("Page ", "صفحة ") + (state.current + 1)
    val page = listOfNotNull(
        Tile("search", InkIcons.Search, tr("Search", "بحث")) { session.finding = true },
        Tile("calc", InkIcons.Calculator, tr("Calculator", "الآلة الحاسبة")) { model.openCalculator() },
        Tile("bookmark", InkIcons.Bookmark, if (bookmarked) tr("Remove bookmark", "إزالة العلامة") else tr("Bookmark", "علامة"), bookmarked) {
            model.toggleBookmark(state.current, bookmarkName)
        },
        if (!model.hasTape()) null
        else Tile("quiz", InkIcons.Quiz, tr("Self-test", "اختبر نفسك")) { model.startQuiz() },
        Tile("export", InkIcons.Export, tr("Export PDF", "تصدير الملف"), action = export),
        Tile("full", InkIcons.Full, tr("Full screen", "ملء الشاشة")) { session.focus = true },
        Tile("side", InkIcons.Pages, tr("Second PDF", "ملف ثانٍ"), model.side != null) {
            if (model.side != null) model.closeSide() else chooseSide()
        },
        // A locked file is read as it is, so there is nothing to compress.
        if (open.locked) null
        else Tile("compress", InkIcons.Compress, tr("Compress file", "ضغط الملف")) { model.startCompress() },
    )
    val grid = when (settings.grid) {
        "LINES" -> tr("Lines", "سطور")
        "GRID" -> tr("Squares", "مربعات")
        "DOTS" -> tr("Dots", "نقاط")
        else -> tr("No grid", "بدون شبكة")
    }
    val view = listOf(
        Tile(
            "ink",
            if (session.inkView == 0) InkIcons.Eye else InkIcons.EyeOff,
            when (session.inkView) {
                1 -> tr("Ink hidden", "الرسم مخفي")
                2 -> tr("Highlights only", "التظليل فقط")
                else -> tr("Show ink", "إظهار الرسم")
            },
            session.inkView != 0,
        ) { nextInkView(model, session) },
        Tile("ruler", InkIcons.Ruler, tr("Ruler", "المسطرة"), session.rulerOn) { session.rulerOn = !session.rulerOn },
        Tile("grid", InkIcons.Lines, grid, settings.grid != "OFF") {
            val kinds = listOf("OFF", "LINES", "GRID", "DOTS")
            settings.grid = kinds[(kinds.indexOf(settings.grid) + 1) % kinds.size]
        },
        Tile("line", InkIcons.Highlight, tr("Reading line", "سطر القراءة"), session.readingLine) { session.readingLine = !session.readingLine },
        Tile("swipe", InkIcons.Swipe, tr("Swipe pages", "التنقل بالسحب"), settings.swipe) {
            settings.swipe = !settings.swipe
        },
        Tile("two", InkIcons.TwoPages, tr("Two pages", "صفحتان"), settings.spread) {
            settings.spread = !settings.spread
        },
        Tile("fit", InkIcons.FitPage, tr("Fit page", "ملاءمة الصفحة"), settings.fitPage) {
            settings.fitPage = !settings.fitPage
        },
    )
    val words = listOf(
        Tile("speak", InkIcons.Speaker, if (session.speaking) tr("Stop reading", "إيقاف القراءة") else tr("Read aloud", "قراءة صوتية"), session.speaking) {
            if (session.speaking) model.stopSpeaking()
            else model.speakFrom(state.current) { if (it != state.current) state.goTo(it) }
        },
        Tile("text", InkIcons.File, tr("Text view", "عرض نصي")) { session.textView = true },
        Tile("pin", InkIcons.Pin, tr("Pin a part", "تثبيت جزء")) { settings.tool = Tool.PIN },
        Tile("copy", InkIcons.Crop, tr("Copy area", "نسخ منطقة")) { settings.tool = Tool.SNIP },
        Tile("settings", InkIcons.Sliders, tr("Settings", "الإعدادات")) { model.about = true },
    )
    val math = listOf(
        Tile("colour", InkIcons.Palette, tr("Color picker", "منتقي الألوان")) {
            session.picked = null
            session.picking = true
        },
        Tile("graph", InkIcons.Graph, tr("Graph", "الرسم البياني")) { model.openCalculator("graph") },
        Tile("convert", InkIcons.Convert, tr("Unit converter", "محول الوحدات")) { model.openCalculator("units") },
        Tile("solve", InkIcons.Solve, tr("Equation solver", "حل المعادلات")) { model.openCalculator("solve") },
        Tile("stats", InkIcons.Stats, tr("Statistics", "الإحصاء")) { model.openCalculator("stats") },
        Tile("matrix", InkIcons.Matrix, tr("Matrices", "المصفوفات")) { model.openCalculator("matrix") },
    )
    return listOf(page, view, words, math)
}

/** The buttons the person keeps outside the menu, one under another. */
@Composable
fun PinnedButtons(model: AppViewModel, open: OpenBook, state: ViewerState, export: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    if (choosing) SideChooser(model) { choosing = false }
    val pins = MenuPins.read(model.settings.pinned)
    if (pins.isEmpty()) return
    val tiles = bookTiles(model, open, state, export) { choosing = true }.flatten().associateBy { it.id }
    pins.mapNotNull { tiles[it] }.forEach { tile ->
        FloatingButton(tile.icon, tile.label, on = tile.on, click = tile.action)
    }
}

@Composable
fun FindBar(model: AppViewModel, open: OpenBook, state: ViewerState) {
    val session = open.session
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(session.hit, session.hits.isNotEmpty()) {
        session.hits.getOrNull(session.hit)?.let { hit -> hit.areas.firstOrNull()?.let { state.show(hit.page, it) } }
    }
    fun step(by: Int) {
        if (session.hits.isNotEmpty()) session.hit = (session.hit + by + session.hits.size) % session.hits.size
    }

    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            session.query, { model.search(it) },
            Modifier.weight(1f).focusRequester(focus),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                Box {
                    if (session.query.isEmpty()) {
                        Text(tr("Search in document", "ابحث في الملف"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    field()
                }
            },
        )
        val working = session.query.isNotBlank() && session.searched < open.doc.pageCount
        Text(
            when {
                session.query.isBlank() -> ""
                session.hits.isNotEmpty() -> "${session.hit + 1}/${session.hits.size}"
                working -> "${session.searched}/${open.doc.pageCount}"
                else -> tr("No matches", "لا توجد نتائج")
            },
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = { step(-1) }) { Icon(InkIcons.Up, tr("Previous match", "النتيجة السابقة")) }
        IconButton(onClick = { step(1) }) { Icon(InkIcons.Down, tr("Next match", "النتيجة التالية")) }
        IconButton(onClick = { session.listHits = true }) { Icon(InkIcons.ListAll, tr("All results", "كل النتائج")) }
        IconButton(onClick = { model.endSearch() }) { Icon(InkIcons.Close, tr("Close search", "إغلاق البحث")) }
    }

    if (session.listHits) {
        AlertDialog(
            onDismissRequest = { session.listHits = false },
            confirmButton = { TextButton(onClick = { session.listHits = false }) { Text(tr("Done", "تم")) } },
            title = { Text("${session.hits.size} " + tr("matches", "نتيجة")) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (session.hits.isEmpty()) {
                        item {
                            Text(
                                tr("No matches yet. Try another word.", "لا توجد نتائج بعد. جرّب كلمة أخرى."),
                                Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        itemsIndexed(session.hits) { n, hit ->
                            val line = session.text.ready[hit.page]?.lines?.firstOrNull { words ->
                                words.any { w -> hit.areas.any { it.top == w.area.top } }
                            }?.joinToString(" ") { it.text }.orEmpty()
                            Text(
                                tr("Page ", "صفحة ") + (hit.page + 1) + "  " + line,
                                Modifier.fillMaxWidth().clickable {
                                    session.hit = n
                                    session.listHits = false
                                }.padding(vertical = 10.dp),
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
        )
    }
}
