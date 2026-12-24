package app.inkpdf.ui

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

@Composable
fun TopBar(
    model: AppViewModel, open: OpenBook, state: ViewerState, dark: Boolean, compact: Boolean = false,
    /** The zoom lock, which shows while the page is zoomed. */
    lock: @Composable () -> Unit = {},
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
        lock()
        IconButton(onClick = { session.finding = true }) { Icon(InkIcons.Search, tr("Search", "بحث")) }
        BookMenu(model, open, state, dark, export) { show ->
            IconButton(onClick = show) { Icon(InkIcons.More, tr("Menu", "القائمة")) }
        }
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

/** The two things left of the top bar when it is hidden: the way home and the menu. */
@Composable
fun BoxScope.FloatingTop(model: AppViewModel, open: OpenBook, state: ViewerState, dark: Boolean, export: () -> Unit) {
    @Composable
    fun round(icon: ImageVector, label: String, modifier: Modifier, click: () -> Unit) {
        Box(modifier.size(48.dp).clip(CircleShape).clickable(onClick = click), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, Modifier.size(20.dp)) }
        }
    }
    round(InkIcons.Home, tr("Back", "رجوع"), Modifier.align(Alignment.TopStart).padding(2.dp)) { model.close() }
    Box(Modifier.align(Alignment.TopEnd).padding(2.dp)) {
        BookMenu(model, open, state, dark, export) { show ->
            round(InkIcons.More, tr("Menu", "القائمة"), Modifier, show)
        }
    }
}

private class Tile(val icon: ImageVector, val label: String, val on: Boolean = false, val action: () -> Unit)

/** Everything that acts on the open book, as a sheet of labelled icons. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BookMenu(
    model: AppViewModel, open: OpenBook, state: ViewerState, dark: Boolean,
    export: () -> Unit, button: @Composable (() -> Unit) -> Unit,
) {
    val settings = model.settings
    val session = open.session
    var menu by remember { mutableStateOf(false) }
    Box { button { menu = true } }
    var choosing by remember { mutableStateOf(false) }
    if (choosing) SideChooser(model) { choosing = false }
    if (!menu) return

    val bookmarked = model.bookmarked(state.current)
    val bookmarkName = tr("Page ", "صفحة ") + (state.current + 1)
    val page = listOf(
        Tile(InkIcons.Search, tr("Search", "بحث")) { session.finding = true },
        Tile(InkIcons.Bookmark, if (bookmarked) tr("Remove bookmark", "إزالة العلامة") else tr("Bookmark", "علامة"), bookmarked) {
            model.toggleBookmark(state.current, bookmarkName)
        },
        Tile(InkIcons.Export, tr("Export PDF", "تصدير الملف"), action = export),
        Tile(InkIcons.Full, tr("Full screen", "ملء الشاشة")) { session.focus = true },
        Tile(InkIcons.Pages, tr("Side PDF", "ملف جانبي"), model.side != null) {
            if (model.side != null) model.closeSide() else choosing = true
        },
    )
    val grid = when (settings.grid) {
        "LINES" -> tr("Lines", "سطور")
        "GRID" -> tr("Squares", "مربعات")
        "DOTS" -> tr("Dots", "نقاط")
        else -> tr("No grid", "بدون شبكة")
    }
    val view = listOfNotNull(
        Tile(
            if (session.inkView == 0) InkIcons.Eye else InkIcons.EyeOff,
            when (session.inkView) {
                1 -> tr("Ink hidden", "الرسم مخفي")
                2 -> tr("Highlights only", "التظليل فقط")
                else -> tr("Show ink", "إظهار الرسم")
            },
            session.inkView != 0,
        ) { nextInkView(model, session) },
        Tile(InkIcons.Ruler, tr("Ruler", "المسطرة"), session.rulerOn) { session.rulerOn = !session.rulerOn },
        Tile(InkIcons.Lines, grid, settings.grid != "OFF") {
            val kinds = listOf("OFF", "LINES", "GRID", "DOTS")
            settings.grid = kinds[(kinds.indexOf(settings.grid) + 1) % kinds.size]
        },
        Tile(InkIcons.Highlight, tr("Reading line", "سطر القراءة"), session.readingLine) { session.readingLine = !session.readingLine },
        if (settings.shortPageBar) Tile(InkIcons.Swipe, tr("Swipe pages", "التنقل بالسحب"), settings.swipe) {
            settings.swipe = !settings.swipe
        } else null,
        if (settings.shortPageBar) Tile(InkIcons.FitPage, tr("Fit page", "ملاءمة الصفحة"), settings.fitPage) {
            settings.fitPage = !settings.fitPage
        } else null,
    )
    val words = listOf(
        Tile(InkIcons.Speaker, if (session.speaking) tr("Stop reading", "إيقاف القراءة") else tr("Read aloud", "قراءة صوتية"), session.speaking) {
            if (session.speaking) model.stopSpeaking()
            else model.speakFrom(state.current) { if (it != state.current) state.goTo(it) }
        },
        Tile(InkIcons.File, tr("Text view", "عرض نصي")) { session.textView = true },
        Tile(InkIcons.Pin, tr("Pin a part", "تثبيت جزء")) { settings.tool = Tool.PIN },
        Tile(InkIcons.Crop, tr("Copy area", "نسخ منطقة")) { settings.tool = Tool.SNIP },
        Tile(InkIcons.Sliders, tr("Settings", "الإعدادات")) { model.about = true },
    )
    // Choices that are flipped on and off keep the sheet open, so the result can be seen on the tile.
    val stays = setOf(grid)

    ModalBottomSheet(onDismissRequest = { menu = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 20.dp)) {
            listOf(page, view, words).forEachIndexed { n, tiles ->
                if (n > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                FlowRow(maxItemsInEachRow = 4, modifier = Modifier.fillMaxWidth()) {
                    tiles.forEach { tile ->
                        val colors = MaterialTheme.colorScheme
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (tile.label !in stays) menu = false
                                    tile.action()
                                }
                                .padding(vertical = 8.dp),
                            Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .background(if (tile.on) colors.primary.copy(alpha = 0.22f) else colors.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) { Icon(tile.icon, null, Modifier.size(22.dp), if (tile.on) colors.primary else colors.onSurface) }
                            Text(tile.label, fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 15.sp)
                        }
                    }
                    // Keeps a short last row in line with the ones above.
                    repeat((4 - tiles.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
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
