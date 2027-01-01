package app.inkpdf.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.widthIn
import app.inkpdf.model.BarOrder
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import app.inkpdf.pdf.TocEntry
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.activity.compose.BackHandler
import app.inkpdf.model.MenuPins
import app.inkpdf.model.NoteType
import app.inkpdf.model.Kind
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.LazyColumn
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.inkpdf.model.PageOp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.pdf.Priority

private enum class Sheet { TOOL, PAGES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Reader(model: AppViewModel, open: OpenBook, dark: Boolean) {
    val settings = model.settings
    val configuration = LocalConfiguration.current
    // A phone on its side has little height: the tools move to a rail beside the page.
    val compactLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && configuration.screenHeightDp < 500
    val scope = rememberCoroutineScope()
    val session = open.session
    val state = remember(session) {
        ViewerState(scope, model.page).also { it.onJump = model::jumped }
    }
    var peek by remember(session) { mutableStateOf(false) }
    val focused = session.focus
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var onlyMarked by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.export(it, onlyMarked)
    }
    val imageSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { target ->
        val image = session.imageToSave
        session.imageToSave = null
        if (target != null && image != null) model.saveImage(image, target)
    }
    LaunchedEffect(session.imageToSave) {
        if (session.imageToSave != null) imageSaver.launch(open.book.name.removeSuffix(".pdf") + "-part.png")
    }
    // "Back to page" is only useful right after a jump.
    LaunchedEffect(state.backTo) {
        if (state.backTo != null) {
            delay(5_000)
            state.backTo = null
        }
    }
    BackHandler {
        when {
            session.composing != null -> model.finishTyping()
            peek -> peek = false
            session.focus -> session.focus = false
            session.finding -> model.endSearch()
            session.quiz != null -> model.endQuiz()
            session.picking -> session.picking = false
            session.held != null -> session.held = null
            session.textView -> session.textView = false
            session.textSelection != null || session.selection != null -> session.clearPicks()
            // The tools come back to the file underneath before anything closes.
            model.swapped -> model.swapSide()
            else -> model.close()
        }
    }

    // Leaving the book leaves the test, and gives the tool back.
    DisposableEffect(session) { onDispose { model.endQuiz(session) } }
    val quizzing = session.quiz != null

    val floatingTop = settings.hideTopBar
    // While a line is being drawn the floating bars step back, so the page under them shows.
    val steppedBack = Modifier.graphicsLayer { alpha = if (settings.fadeBars && session.live != null) 0.15f else 1f }

    val composing = session.composing
    val direction = LocalLayoutDirection.current
    val place = barPlace(settings)
    val atSide = place != "BOTTOM"
    val floatingBar = !atSide && settings.floatingBar && !focused && composing == null && !quizzing
    val room = if (floatingBar) FLOATING_ROOM else 0.dp
    // In the floating window the bars are not over the page.
    state.under = if (model.swapped) 0f else with(LocalDensity.current) { room.toPx() }
    val page: @Composable (Modifier) -> Unit = { outer -> Column(outer) {
        if (!focused && !compactLandscape && composing == null && !session.finding && !model.swapped) TabStrip(model, open)
        if (focused) Unit
        else if (session.finding) {
            FindBar(model, open, state)
        } else if (!floatingTop) {
            TopBar(model, open, state, dark, compactLandscape) {
                model.exportAsking = true
            }
        }

        val sheetOfPaper: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                PageView(model, open, state)
                if (session.readingLine) ReadingLine()
                RulerOverlay(open)
                Pins(model, session)
                HeldMenu(model, open)
                if (composing != null) TypingBox(composing, state, settings.pageTone == "NIGHT")
                Eyedropper(model, open)
            }
        }
        // The tool bar at a side keeps its room while you type or take a test, so the page does not move.
        val rail: @Composable () -> Unit = {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                if (composing != null || quizzing) Spacer(Modifier.width(SIDE_BAR))
                else Toolbar(
                    model, openSheet = { sheet = it }, showPage = { if (it != state.current) state.goTo(it) },
                    vertical = true, floating = true, modifier = steppedBack,
                )
            }
        }
        // Under the top bar, except on a phone held sideways, where the bar stands the whole height.
        val railHere = atSide && !focused && !compactLandscape
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row(Modifier.weight(1f).fillMaxWidth()) {
        if (railHere && place == "LEFT") rail()
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
        WithSide(model, Modifier.weight(1f).fillMaxHeight(), sheetOfPaper) {
            if (composing != null) {
                TypingBar(model, composing, Modifier.align(Alignment.BottomCenter))
            } else if (focused) {
                // The one thing left on screen: a dot that brings the controls back.
                val restore = tr("Show controls", "إظهار الأدوات")
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(48.dp).clip(CircleShape)
                        .clickable { session.focus = false }.semantics { contentDescription = restore },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))) }
                if (state.zoomed) {
                    Box(Modifier.align(Alignment.TopStart).padding(4.dp)) { LockButton(model) }
                }
            } else {
                // The buttons kept outside the menu stand under its three dots, with the zoom lock below them.
                val outside = if (session.finding) 0
                else MenuPins.read(settings.pinned).size + if (state.zoomed) 1 else 0
                val step = floatingStep()
                val outsideTop = if (floatingTop) step + 4.dp else if (compactLandscape) 52.dp else 64.dp
                // In English they share the right edge with the page scroller, which starts below them.
                ScrubBar(
                    state, open.doc.pageCount,
                    if (outside == 0 || settings.arabic) 72.dp else maxOf(72.dp, outsideTop + step * outside),
                    room,
                )
                if (floatingTop && !session.finding) {
                    FloatingTop(model, open)
                }
                if (!session.finding) Column(
                    Modifier.align(Alignment.TopEnd).padding(top = outsideTop, end = 4.dp).then(steppedBack),
                ) {
                    PinnedButtons(model, open, state) { model.exportAsking = true }
                    if (state.zoomed) LockButton(model)
                }
                val drawing = settings.tool == Tool.PEN || settings.tool == Tool.HIGHLIGHT || settings.tool == Tool.ERASE
                androidx.compose.animation.AnimatedVisibility(
                    drawing,
                    Modifier.align(Alignment.TopCenter)
                        .padding(horizontal = if (floatingTop) 44.dp else 0.dp)
                        .padding(top = if (compactLandscape) 2.dp else 4.dp)
                        .then(steppedBack),
                    enter = fadeIn(tween(160, easing = EaseOut)) + slideInVertically(tween(160, easing = EaseOut)) { -it / 4 },
                    exit = fadeOut(tween(100)),
                ) {
                    PenBar(
                        model, open, { if (it != state.current) state.goTo(it) }, { sheet = Sheet.TOOL },
                        compact = compactLandscape,
                        tight = floatingTop,
                    )
                }
                model.hint?.let {
                    // Under the pen bar, clear of the writing below.
                    HintCard(it, Modifier.align(Alignment.TopCenter).padding(top = if (compactLandscape) 56.dp else 68.dp), model::closeHint)
                }
                if (quizzing) QuizPanel(
                    model, open, state,
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = if (compactLandscape) 4.dp else 12.dp),
                )
                // The colour picker's card takes this place while a colour is being picked.
                else if (!session.picking) Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = room + if (compactLandscape) 4.dp else 8.dp).then(steppedBack),
                    Arrangement.spacedBy(if (compactLandscape) 4.dp else 8.dp), Alignment.CenterHorizontally,
                ) {
                    PickBar(model, open)
                    // At the end of a note, one tap gives more paper.
                    if (open.book.isNote && state.current + state.step > open.doc.pageCount - 1) {
                        FilledTonalButton(onClick = { model.addNotePage() }) { Text(tr("New page", "صفحة جديدة")) }
                    }
                    state.backTo?.let { page ->
                        FilledTonalButton(onClick = {
                            state.backTo = null
                            state.jump(page, BACK)
                        }) { Text(tr("Back to page ", "العودة إلى صفحة ") + (page + 1)) }
                    }
                    if (peek) PeekStrip(open, state.current, model.rtl) {
                        peek = false
                        state.jump(it, "peek")
                    }
                    Pill(model, open, state, Modifier, compactLandscape) { peek = !peek }
                }
                if (floatingBar) Toolbar(
                    model, openSheet = { sheet = it }, showPage = { if (it != state.current) state.goTo(it) },
                    compact = compactLandscape, floating = true,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (compactLandscape) 2.dp else 6.dp).then(steppedBack),
                )
            }
            if (!focused && composing == null && !session.finding && !quizzing) WheelMenu(model, open, state) { model.exportAsking = true }
            if (model.calculator) CalculatorWindow(model, open, state)
        }
        }
        if (railHere && place == "RIGHT") rail()
        } }

        if (!atSide && !focused && !compactLandscape && composing == null && !floatingBar && !quizzing) {
            Toolbar(model, openSheet = { sheet = it }, showPage = { if (it != state.current) state.goTo(it) })
        }
    } }
    if (compactLandscape && !focused && (atSide || (composing == null && !floatingBar && !quizzing))) {
        // With the bar at the foot, a phone held sideways has it at the right instead.
        val side = if (atSide) place else "RIGHT"
        val tools: @Composable () -> Unit = {
            if (composing != null || quizzing) Spacer(Modifier.width(SIDE_BAR))
            else Toolbar(
                model, openSheet = { sheet = it }, showPage = { if (it != state.current) state.goTo(it) },
                compact = true, vertical = true, floating = true, modifier = steppedBack,
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.safeDrawingPadding()) {
                if (side == "LEFT") CompositionLocalProvider(LocalLayoutDirection provides direction) { tools() }
                CompositionLocalProvider(LocalLayoutDirection provides direction) { page(Modifier.weight(1f)) }
                if (side == "RIGHT") CompositionLocalProvider(LocalLayoutDirection provides direction) { tools() }
            }
        }
    } else page(Modifier.safeDrawingPadding())

    FloatWarning(model)

    sheet?.let { which ->
        ModalBottomSheet(
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = which == Sheet.PAGES),
            // Four pages to a row need more width on a tablet than a sheet takes by itself.
            sheetMaxWidth = if (which == Sheet.PAGES) PAGES_WIDTH else BottomSheetDefaults.SheetMaxWidth,
            onDismissRequest = { sheet = null },
        ) {
            when (which) {
                Sheet.TOOL -> ToolSettings(
                    settings,
                    test = if (!model.hasTape()) null else {
                        {
                            sheet = null
                            model.startQuiz()
                        }
                    },
                ) {
                    PenBar(
                        model, open, {}, {},
                        compact = compactLandscape, tight = floatingTop, preview = true,
                    )
                }
                Sheet.PAGES -> Pages(model, open, state.current, {
                    sheet = null
                    model.editingPages = true
                }) {
                    state.jump(it, "pages")
                    sheet = null
                }
            }
        }
    }
    Dialogs(model, open, state)
    CompressDialog(model, open)
    ShareDialog(model, open)
    if (model.editingPages) PageEditor(model, open, { model.editingPages = false }) { state.jump(it, "page-editor") }
    if (model.exportAsking) {
        ExportDialog(
            model, open, { model.exportAsking = false },
            save = { only ->
                onlyMarked = only
                model.exportAsking = false
                exporter.launch(open.book.name.removeSuffix(".pdf") + ".pdf")
            },
        )
    }
}

/** Keeps the page at this zoom while you scroll and write. */
@Composable
private fun LockButton(model: AppViewModel) {
    val on = model.settings.zoomLock
    val label = if (on) tr("Unlock zoom", "فتح قفل التكبير") else tr("Lock zoom", "قفل التكبير")
    FloatingButton(if (on) InkIcons.Lock else InkIcons.Unlock, label, on = on) { model.settings.zoomLock = !on }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pill(model: AppViewModel, open: OpenBook, state: ViewerState, modifier: Modifier, compact: Boolean, peek: () -> Unit) {
    val phone = onPhone()
    val cell = Modifier.size(if (compact || phone) 36.dp else 44.dp)
    val settings = model.settings
    var keypad by remember { mutableStateOf(false) }
    if (keypad) {
        PageKeypad(open.doc.pageCount, state.current, { keypad = false }) {
            keypad = false
            state.jump(it, "number")
        }
    }
    val pagesAside = tr("Show one or two pages", "صفحة واحدة أو صفحتان")
    val rtlBook = model.rtl
    val previous = tr("Previous page", "الصفحة السابقة")
    val next = tr("Next page", "الصفحة التالية")
    val pageNumber = tr("Page number", "رقم الصفحة")
    val mode = tr("Switch between swipe and scroll view", "التبديل بين السحب والتمرير")
    val fit = tr("Switch between fit page and fit width", "التبديل بين ملاءمة الصفحة وملاءمة العرض")

    Surface(
        modifier, shape = RoundedCornerShape(28.dp), shadowElevation = if (phone) 3.dp else 6.dp,
        color = MaterialTheme.colorScheme.background.copy(alpha = if (phone) 0.9f else 1f),
    ) {
        // The arrows are physical: in a right-to-left book the left arrow goes forward.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { state.goTo(state.current + if (rtlBook) state.step else -state.step) }, modifier = cell) {
                    Icon(InkIcons.Left, if (rtlBook) next else previous)
                }
                // Tap the number for the number pad; hold it to see the pages around.
                Text(
                    // Two pages at once are named together, as "3-4".
                    if (state.step == 2 && state.current - state.current % 2 + 2 <= open.doc.pageCount) {
                        (state.current - state.current % 2).let { "${it + 1}-${it + 2}" }
                    } else (state.current + 1).toString(),
                    Modifier.widthIn(min = if (phone) 32.dp else 44.dp)
                        .combinedClickable(onLongClick = peek, onClick = { keypad = true })
                        .semantics { contentDescription = pageNumber },
                    fontSize = if (phone) 14.sp else 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
                Text(
                    "/ ${open.doc.pageCount}", fontSize = if (phone) 12.sp else 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { state.goTo(state.current + if (rtlBook) -state.step else state.step) }, modifier = cell) {
                    Icon(InkIcons.Right, if (rtlBook) previous else next)
                }
                if (!settings.shortPageBar) IconButton(onClick = { settings.swipe = !settings.swipe }, modifier = cell) {
                    Icon(if (settings.swipe) InkIcons.Swipe else InkIcons.Scroll, mode)
                }
                if (!settings.shortPageBar) IconButton(onClick = { settings.fitPage = !settings.fitPage }, modifier = cell) {
                    Icon(if (settings.fitPage) InkIcons.FitPage else InkIcons.FitWidth, fit)
                }
                // A phone's bar has no room to spare: two pages is in the menu there.
                if (!phone || settings.spread) IconButton(onClick = { settings.spread = !settings.spread }, modifier = cell) {
                    Icon(InkIcons.TwoPages, pagesAside, tint = if (settings.spread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private val BAR_NIGHT = Color(0xF2171B26)
private val BAR_PICKED = Color(0xFF8E2238)

/** The width of the tool bar when it stands at a side. */
private val SIDE_BAR = 54.dp

/** A phone held sideways: there is width to spare and little height. */
@Composable
internal fun phoneSideways(): Boolean =
    onPhone() && LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

/**
 * Where the tool bar goes: "LEFT", "RIGHT" or "BOTTOM". A phone keeps it at the foot while upright and
 * stands it at a side, the left one unless the right was picked, when turned sideways. A tablet keeps
 * it at the foot unless a side was asked for. Left and right are the screen's own, in either language.
 */
@Composable
internal fun barPlace(settings: Settings): String {
    val side = settings.barSide.takeIf { it == "LEFT" || it == "RIGHT" }
    return when {
        onPhone() -> if (phoneSideways()) side ?: "LEFT" else "BOTTOM"
        else -> side ?: "BOTTOM"
    }
}

/** The height the floating bottom bar takes from the foot of the page. */
val FLOATING_ROOM = 58.dp

@Composable
private fun Toolbar(
    model: AppViewModel, openSheet: (Sheet) -> Unit, showPage: (Int) -> Unit,
    compact: Boolean = false, vertical: Boolean = false,
    /** A dark pill over the page instead of a strip under it. */
    floating: Boolean = false, modifier: Modifier = Modifier,
) {
    val settings = model.settings

    // Tapping the tool that is already chosen opens its settings.
    fun choose(tool: Tool) {
        if (settings.tool == tool && tool != Tool.READ) openSheet(Sheet.TOOL) else settings.tool = tool
    }

    val cells = mutableMapOf<String, @Composable (Modifier) -> Unit>()
    // Cleared when the bar at a side is too short for a name under each tool.
    var named = true
    fun item(icon: ImageVector, label: String, selected: Boolean, enabled: Boolean = true, dot: Int? = null, width: Float = 0f, click: () -> Unit) {
        val cell: @Composable (Modifier) -> Unit = { modifier ->
            val colors = MaterialTheme.colorScheme
            val alpha = if (enabled) 1f else 0.3f
            val fill = if (floating) BAR_PICKED else colors.primaryContainer
            val face = when {
                floating -> Color.White
                selected -> colors.primary
                else -> colors.onSurfaceVariant
            }
            val words = when {
                floating -> Color.White
                selected -> colors.onBackground
                else -> colors.onSurfaceVariant
            }
            Column(
                modifier.clip(RoundedCornerShape(if (floating) 18.dp else 12.dp))
                    .background(if (selected) fill else Color.Transparent)
                    .clickable(enabled, onClick = click)
                    .semantics {
                        this.selected = selected
                        if (!named) contentDescription = label
                    },
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(icon, null, Modifier.size(if (compact) 19.dp else if (floating) 20.dp else 22.dp), tint = face.copy(alpha = alpha))
                    if (dot != null) {
                        Box(
                            Modifier.align(Alignment.TopEnd).size((6 + 8 * width.coerceIn(0f, 1f)).dp).clip(CircleShape)
                                .background(Color(0xFF000000.toInt() or dot))
                                .border(1.dp, if (floating) Color.White.copy(alpha = 0.6f) else colors.outlineVariant, CircleShape)
                        )
                    }
                }
                if (named) Text(
                    label, fontSize = if (compact || floating) 8.5.sp else 9.sp, maxLines = 1, softWrap = false,
                    color = words.copy(alpha = alpha),
                )
            }
        }
        cells[BarOrder.DEFAULT[cells.size]] = cell
    }

    item(InkIcons.Read, tr("Read", "قراءة"), settings.tool == Tool.READ) { choose(Tool.READ) }
    item(InkIcons.Pen, tr("Pen", "قلم"), settings.tool == Tool.PEN, dot = settings.penColor, width = settings.penWidth / 24) { choose(Tool.PEN) }
    val tape = settings.highlightNib == "TAPE"
    item(
        InkIcons.Highlight, tr("Highlight", "تمييز"), settings.tool == Tool.HIGHLIGHT,
        dot = settings.highlightColor,
        width = if (tape) 0f else settings.highlightWidth / 48,
    ) { choose(Tool.HIGHLIGHT) }
    item(InkIcons.Erase, tr("Erase", "ممحاة"), settings.tool == Tool.ERASE) { choose(Tool.ERASE) }
    item(InkIcons.Text, tr("Type", "كتابة"), settings.tool == Tool.NOTE) { settings.tool = Tool.NOTE }
    item(InkIcons.Select, tr("Select", "تحديد"), settings.tool == Tool.SELECT) { settings.tool = Tool.SELECT }
    item(InkIcons.Undo, tr("Undo", "تراجع"), false, enabled = model.canUndo) { model.undo()?.let(showPage) }
    item(InkIcons.Redo, tr("Redo", "إعادة"), false, enabled = model.canRedo) { model.redo()?.let(showPage) }
    item(InkIcons.Pages, tr("Pages", "الصفحات"), false) { openSheet(Sheet.PAGES) }

    // Made in the usual order above, shown in the chosen one.
    val shown = BarOrder.read(settings.toolOrder).mapNotNull { cells[it] }
    val rim = Brush.verticalGradient(listOf(Color(0xFFD5D9E4), Color(0xFF5A6173)))
    if (vertical) {
        BoxWithConstraints(modifier.fillMaxHeight().width(SIDE_BAR).padding(horizontal = 3.dp, vertical = 4.dp), Alignment.Center) {
            val cell = ((maxHeight - 8.dp) / shown.size).coerceIn(32.dp, 52.dp)
            named = cell >= 38.dp
            val pill = RoundedCornerShape(22.dp)
            Column(
                Modifier.fillMaxWidth().clip(pill).background(BAR_NIGHT).border(1.5.dp, rim, pill)
                    // Very short screens scroll the last tools into reach.
                    .verticalScroll(rememberScrollState()).padding(vertical = 4.dp, horizontal = 2.dp),
            ) {
                shown.forEach { it(Modifier.fillMaxWidth().height(cell)) }
            }
        }
    } else if (floating) {
        val pill = RoundedCornerShape(26.dp)
        Row(
            // No wider than a hand reaches across a tablet.
            modifier.padding(horizontal = 8.dp).widthIn(max = 540.dp).fillMaxWidth()
                .shadow(10.dp, pill).clip(pill).background(BAR_NIGHT)
                .border(1.5.dp, rim, pill)
                // A touch between two buttons must not mark the page underneath.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(4.dp),
        ) {
            shown.forEach { it(Modifier.weight(1f).height(if (compact) 40.dp else 44.dp)) }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
            shown.forEach { it(Modifier.weight(1f).height(48.dp)) }
        }
    }
}

/** Everything for finding a page, in a pop-up. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pages(model: AppViewModel, open: OpenBook, current: Int, edit: () -> Unit, pick: (Int) -> Unit) {
    var tab by remember(open) { mutableStateOf("pages") }
    var held by remember(open) { mutableStateOf<Int?>(null) }
    var deleting by remember(open) { mutableStateOf<Int?>(null) }
    val colors = MaterialTheme.colorScheme
    val pageCount = open.doc.pageCount
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.72f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Page ", "صفحة ") + "${current + 1} / $pageCount", Modifier.weight(1f),
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                )
                // Says which way the book reads; a tap changes it.
                var turning by remember(open) { mutableStateOf(false) }
                if (turning) AlertDialog(
                    onDismissRequest = { turning = false },
                    title = {
                        Text(
                            if (model.rtl) tr("Read from left to right?", "القراءة من اليسار إلى اليمين؟")
                            else tr("Read from right to left?", "القراءة من اليمين إلى اليسار؟")
                        )
                    },
                    text = {
                        Text(
                            tr(
                                "The book's name may not match what is inside. Change this only if the pages read the other way.",
                                "قد لا يطابق اسم الكتاب ما في داخله. غيّر هذا فقط إذا كانت الصفحات تُقرأ بالاتجاه الآخر.",
                            )
                        )
                    },
                    confirmButton = {
                        TextButton({ turning = false; model.setDirection(!model.rtl) }) { Text(tr("Change", "غيّر")) }
                    },
                    dismissButton = { TextButton({ turning = false }) { Text(tr("Keep", "أبقِ")) } },
                )
                TextButton({ turning = true }) {
                    Text(if (model.rtl) tr("Right to left ⇄", "من اليمين ⇄") else tr("Left to right ⇄", "من اليسار ⇄"), maxLines = 1)
                }
                if (!open.locked) {
                    FilledTonalButton(onClick = edit) {
                        Icon(InkIcons.Pages, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Edit pages", "تحرير الصفحات"))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
                listOf(
                    "pages" to tr("Pages", "الصفحات"), "contents" to tr("Contents", "المحتويات"),
                    "bookmarks" to tr("Bookmarks", "العلامات"),
                ).forEach { (id, name) ->
                    FilterChip(tab == id, { tab = id }, {
                        Text(name, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
                    }, Modifier.weight(1f))
                }
            }
            if (tab == "pages") Text(
                if (open.locked) tr("Tap a page to go to it.", "اضغط صفحة للانتقال إليها.")
                else tr("Tap a page to go to it. To add, turn, move or delete, use Edit pages.", "اضغط صفحة للانتقال إليها. للإضافة أو التدوير أو النقل أو الحذف استخدم «تحرير الصفحات»."),
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                fontSize = 13.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant,
            )
            if (tab != "pages") {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                    if (tab == "contents") ContentsList(open, pick) else BookmarkList(model, current, pick)
                }
                return@Column
            }
            LazyVerticalGrid(
                pageColumns(),
                Modifier.weight(1f).fillMaxWidth(),
                state = rememberLazyGridState(current),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items((0 until pageCount).toList(), key = { it }) { i ->
                    val image by produceState<ImageBitmap?>(null, open, i) {
                        value = open.doc.render(i, 360, Priority.THUMBNAIL)?.asImageBitmap()
                    }
                    val selected = i == current
                    val label = tr("Page ", "صفحة ") + (i + 1)
                    Column(
                        Modifier.fillMaxWidth()
                            .combinedClickable(onLongClick = { if (model.isAddedPage(i)) held = i }) { pick(i) }
                            .semantics(mergeDescendants = true) { contentDescription = label },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f / open.doc.aspects[i])
                                .border(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.6f),
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(2.dp).clip(RoundedCornerShape(5.dp)).background(Color.White)
                                .withMarks { model.marks[i] },
                        ) {
                            image?.let { Image(it, null, Modifier.fillMaxWidth()) }
                            if (model.bookmarked(i)) Icon(
                                InkIcons.Star, tr("Bookmarked", "عليها علامة"),
                                Modifier.align(Alignment.TopEnd).padding(2.dp).size(18.dp), tint = Color(0xFFB7791F),
                            )
                            // One tap asks "Confirm?" in place; the next one deletes.
                            DropdownMenu(held == i, {
                                held = null
                                deleting = null
                            }) {
                                val armed = deleting == i
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (armed) tr("Confirm?", "تأكيد؟") else tr("Delete", "حذف"),
                                            color = if (armed) colors.error else colors.onSurface,
                                            fontWeight = if (armed) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    leadingIcon = { Icon(InkIcons.Trash, null, tint = if (armed) colors.error else colors.onSurfaceVariant) },
                                    onClick = {
                                        if (!armed) deleting = i
                                        else {
                                            held = null
                                            deleting = null
                                            model.editPages(PageOp.Delete(i))
                                        }
                                    },
                                )
                                if (armed) Text(
                                    pageGoes(i), Modifier.widthIn(max = 220.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 12.sp, lineHeight = 16.sp, color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            if (selected) "${i + 1} · " + tr("here", "هنا") else "${i + 1}",
                            fontSize = 13.sp, maxLines = 1,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
            }
    }
}

/** The contents list written into the PDF, indented by level. */
@Composable
private fun ContentsList(open: OpenBook, pick: (Int) -> Unit) {
    val entries by produceState<List<TocEntry>?>(null, open) { value = open.doc.contents() }
    val list = entries
    when {
        list == null -> Text(tr("Reading the contents...", "جارٍ قراءة المحتويات..."), Modifier.padding(vertical = 24.dp))
        list.isEmpty() -> Text(
            tr("This file has no contents list.", "لا توجد قائمة محتويات في هذا الملف."),
            Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else -> LazyColumn(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            items(list.size) { i ->
                val entry = list[i]
                Row(
                    Modifier.fillMaxWidth().clickable { pick(entry.page) }
                        .padding(start = (entry.depth * 16).dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Text(
                        entry.title.ifEmpty { tr("Page ", "صفحة ") + (entry.page + 1) }, Modifier.weight(1f),
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (entry.depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Text("${entry.page + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Named places in the book; one button marks or unmarks the page you are on. */
@Composable
private fun BookmarkList(model: AppViewModel, current: Int, pick: (Int) -> Unit) {
    var renaming by remember { mutableStateOf<Int?>(null) }
    val name = tr("Page ", "صفحة ") + (current + 1)
    FilledTonalButton(onClick = { model.toggleBookmark(current, name) }, Modifier.padding(top = 8.dp)) {
        Text(
            if (model.bookmarked(current)) tr("Remove the bookmark of this page", "إزالة علامة هذه الصفحة")
            else tr("Bookmark this page", "وضع علامة على هذه الصفحة")
        )
    }
    if (model.bookmarks.isEmpty()) {
        Text(
            tr("No bookmarks yet. The button above keeps your place on this page.", "لا توجد علامات بعد. الزر أعلاه يحفظ مكانك في هذه الصفحة."),
            Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    LazyColumn(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        items(model.bookmarks.size) { i ->
            val b = model.bookmarks[i]
            Row(Modifier.fillMaxWidth().clickable { pick(b.page) }, verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${b.page + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ renaming = b.page }) { Text(tr("Rename", "إعادة تسمية")) }
                TextButton({ model.toggleBookmark(b.page, b.name) }) { Text(tr("Delete", "حذف")) }
            }
        }
    }
    renaming?.let { page ->
        var text by remember(page) { mutableStateOf(model.bookmarks.firstOrNull { it.page == page }?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(tr("Rename", "إعادة تسمية")) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = {
                TextButton({
                    model.renameBookmark(page, text)
                    renaming = null
                }) { Text(tr("Done", "تم")) }
            },
            dismissButton = { TextButton({ renaming = null }) { Text(tr("Cancel", "إلغاء")) } },
        )
    }
}

/** Where to send the exported PDF, and whether to keep only the pages with ink. */
@Composable
private fun ExportDialog(model: AppViewModel, open: OpenBook, dismiss: () -> Unit, save: (Boolean) -> Unit) {
    var only by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val markedCount = model.marks.values.count { !it.isEmpty }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Export PDF", "تصدير الملف")) },
        text = {
            Column {
                Text(
                    tr("Your ink goes with the PDF, and can still be erased where it is opened.", "تنتقل كتابتك مع الملف، ويمكن مسحها حيث يُفتح."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    FilterChip(!only, { only = false }, { Text(tr("All pages", "كل الصفحات")) })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(only, { only = true }, { Text(tr("Only pages with ink ($markedCount)", "الصفحات المكتوب عليها فقط ($markedCount)")) })
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    model.exportAsking = false
                    model.shareExport(only) { uri, name ->
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("application/pdf").putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            .putExtra(android.content.Intent.EXTRA_TITLE, name)
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        send.clipData = android.content.ClipData.newRawUri("JoyfulNotes", uri)
                        runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
                    }
                }) { Text(tr("Share", "مشاركة")) }
                TextButton(onClick = { save(only) }) { Text(tr("Save to a folder", "حفظ في مجلد")) }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/** The icon and name of a bottom bar tool, for the settings that order them. */
@Composable
fun barTool(id: String): Pair<ImageVector, String> = when (id) {
    "read" -> InkIcons.Read to tr("Read", "قراءة")
    "pen" -> InkIcons.Pen to tr("Pen", "قلم")
    "highlight" -> InkIcons.Highlight to tr("Highlight", "تمييز")
    "erase" -> InkIcons.Erase to tr("Erase", "ممحاة")
    "type" -> InkIcons.Text to tr("Type", "كتابة")
    "select" -> InkIcons.Select to tr("Select", "تحديد")
    "undo" -> InkIcons.Undo to tr("Undo", "تراجع")
    "redo" -> InkIcons.Redo to tr("Redo", "إعادة")
    else -> InkIcons.Pages to tr("Pages", "الصفحات")
}
