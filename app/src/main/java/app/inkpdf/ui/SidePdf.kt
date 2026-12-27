package app.inkpdf.ui

import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.model.erasePart
import app.inkpdf.model.eraseWhole
import app.inkpdf.model.smooth
import app.inkpdf.render.Painter
import kotlin.math.ceil
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.isSpecified
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import app.inkpdf.AppViewModel
import app.inkpdf.SideBook
import app.inkpdf.pdf.Priority

/** How the second PDF is laid out; kept while it stays open. */
class SideView {
    var share by mutableFloatStateOf(0.45f) // of the screen, side by side or stacked
    var over by mutableStateOf(false) // lying over the page instead of beside it
    var opacity by mutableFloatStateOf(1f)
    var through by mutableStateOf(false) // touches go to the page underneath
    // The floating window's place and size in dp; unset until it is moved or resized.
    var x by mutableStateOf<Float?>(null)
    var y by mutableStateOf<Float?>(null)
    var wide by mutableStateOf<Float?>(null)
    var tall by mutableStateOf<Float?>(null)
    var zoom by mutableFloatStateOf(1f)
    var page by mutableIntStateOf(0)
    var writing by mutableStateOf(false) // a finger on the second PDF writes on it
    var toolBefore: Tool? = null
}

/** "Write here": the pen works on the second PDF, inside its own pane or window. */
private fun toggleWriting(model: AppViewModel, view: SideView) {
    val settings = model.settings
    if (view.writing) {
        view.toolBefore?.let { settings.tool = it }
        view.toolBefore = null
    } else {
        // Solid again, or the writing could not be seen.
        view.through = false
        view.opacity = 1f
        if (settings.tool != Tool.PEN && settings.tool != Tool.HIGHLIGHT && settings.tool != Tool.ERASE) {
            view.toolBefore = settings.tool
            settings.tool = Tool.PEN
        }
    }
    view.writing = !view.writing
}

private const val CLOSEST = 4f

/**
 * Two fingers zoom the second PDF about the point between them and move about it, whether or not one
 * finger is writing. [at] is how far it is scrolled, and [move] scrolls it and says how far it got:
 * the rest waits for the page to have grown.
 */
private fun Modifier.twoFingers(view: SideView, at: () -> Offset, move: (Offset) -> Offset) = pointerInput(view) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pinched = false
        var owed = Offset.Zero
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.count { it.pressed }
            if (down == 0) break
            if (down >= 2) {
                pinched = true
                val before = view.zoom
                view.zoom = (before * event.calculateZoom()).coerceIn(1f, CLOSEST)
                val grown = view.zoom / before - 1f
                val middle = event.calculateCentroid(useCurrent = false)
                if (middle.isSpecified) {
                    owed += (at() + owed + middle) * grown - event.calculatePan()
                    val left = owed - move(owed)
                    owed = if (grown > 0f) left else Offset.Zero
                }
            }
            // The finger left behind after a pinch must not drag the page away.
            if (pinched) event.changes.forEach { it.consume() }
        }
    }
}

/** Two taps zoom in on the place tapped, and two more show the whole width again. */
private fun Modifier.twoTaps(view: SideView, scope: CoroutineScope, at: () -> Offset, move: (Offset) -> Offset) = pointerInput(view) {
    detectTapGestures(
        onDoubleTap = { tapped ->
            val before = view.zoom
            view.zoom = if (before > 1.2f) 1f else 2.5f
            val moved = (at() + tapped) * (view.zoom / before - 1f)
            scope.launch {
                // Once the page has its new size there is room to move there.
                withFrameNanos { }
                withFrameNanos { }
                move(moved)
            }
        },
    )
}

/** The page area with the second PDF beside it, under it, or in a window floating over it. */
@Composable
fun WithSide(model: AppViewModel, modifier: Modifier, main: @Composable (Modifier) -> Unit) {
    // The page is composed in this one place whether or not a second PDF is open, so it keeps its state.
    // Moving it between places left it deaf to the menu once the second PDF was closed.
    var size by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(modifier.onSizeChanged { size = it }) {
        val side = model.side
        val tool = model.settings.tool
        LaunchedEffect(side, tool) {
            val view = side?.view ?: return@LaunchedEffect
            if (view.writing && tool != Tool.PEN && tool != Tool.HIGHLIGHT && tool != Tool.ERASE) {
                view.writing = false
                view.toolBefore = null
            }
        }
        val beside = maxWidth > maxHeight || maxWidth >= 600.dp
        val docked = side?.takeIf { !it.view.over }
        // What the page and the second PDF share once the divider has its strip.
        val room = (if (beside) maxWidth else maxHeight) - 18.dp
        main(
            when {
                docked == null -> Modifier.fillMaxSize()
                beside -> Modifier.width(room * (1f - docked.view.share)).fillMaxHeight().clipToBounds()
                else -> Modifier.height(room * (1f - docked.view.share)).fillMaxWidth().clipToBounds()
            },
        )
        if (side == null) return@BoxWithConstraints
        val view = side.view
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val divider: @Composable () -> Unit = {
            val name = tr("Resize", "تغيير المقاس")
            Box(
                (if (beside) Modifier.width(18.dp).fillMaxHeight() else Modifier.height(18.dp).fillMaxWidth())
                    .background(MaterialTheme.colorScheme.surfaceVariant).semantics { contentDescription = name }
                    .pointerInput(beside, rtl) {
                        detectDragGestures { change, amount ->
                            change.consume()
                            // The pane is at the right or bottom edge, so dragging towards the start widens it.
                            val moved = if (beside) amount.x / size.width else amount.y / size.height
                            val toStart = if (beside && rtl) -moved else moved
                            view.share = (view.share - toStart).coerceIn(0.2f, 0.75f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    (if (beside) Modifier.size(4.dp, 36.dp) else Modifier.size(36.dp, 4.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
            }
        }
        if (view.over) {
            // Out of the way while the menu is open.
            if (model.open?.session?.wheel != true) Floating(model, side)
        } else if (beside) {
            Row(Modifier.align(Alignment.TopEnd).width(18.dp + room * view.share).fillMaxHeight()) {
                divider()
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    SideHeader(model, side)
                    SidePages(model, side, Modifier.weight(1f))
                }
            }
        } else {
            Column(Modifier.align(Alignment.BottomStart).height(18.dp + room * view.share).fillMaxWidth()) {
                divider()
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    SideHeader(model, side)
                    SidePages(model, side, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SideHeader(model: AppViewModel, side: SideBook) {
    val view = side.view
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), verticalAlignment = Alignment.CenterVertically) {
        Text(side.name, Modifier.weight(1f).padding(start = 10.dp), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Filled while the pen is working on this side, so the two states cannot be mistaken.
        TextButton(
            { toggleWriting(model, view) },
            colors = if (view.writing) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.textButtonColors(),
        ) {
            Text(if (view.writing) tr("Done", "تم") else tr("Write here", "اكتب هنا"), fontSize = 12.sp)
        }
        if (view.writing) IconButton({ model.undoSide(side) }, enabled = side.undone.isNotEmpty()) {
            Icon(InkIcons.Undo, tr("Undo side writing", "تراجع عن الكتابة الجانبية"), Modifier.size(18.dp))
        }
        if (!view.over) TextButton({ view.over = true }) { Text(tr("Float", "نافذة عائمة"), fontSize = 12.sp) }
        IconButton({ model.closeSide() }) { Icon(InkIcons.Close, tr("Close side PDF", "إغلاق الملف الجانبي"), Modifier.size(18.dp)) }
    }
}

/** One page of the second PDF with its ink, as wide as asked. */
@Composable
private fun SidePage(model: AppViewModel, side: SideBook, index: Int, modifier: Modifier) {
    // Drawn again only at whole steps of zoom, so a pinch stays smooth.
    val sharp = ceil(side.view.zoom * 2) / 2
    val image by produceState<ImageBitmap?>(null, side, index, sharp) {
        value = side.doc.render(index, (900 * sharp).toInt(), Priority.THUMBNAIL)?.asImageBitmap()
    }
    var live by remember(side, index) { mutableStateOf<Stroke?>(null) }
    val label = tr("Side page ", "الصفحة الجانبية ") + (index + 1)
    Box(
        modifier.aspectRatio(1f / side.doc.aspects[index]).background(Color.White).withMarks { side.marks[index] }
            .drawWithContent {
                drawContent()
                live?.let { stroke -> drawIntoCanvas { Painter.stroke(it.nativeCanvas, stroke, size.width, cache = false) } }
            }
            .then(if (side.view.writing) Modifier.writes(model, side, index) { live = it } else Modifier)
            .semantics { contentDescription = label },
    ) { image?.let { Image(it, null, Modifier.fillMaxWidth(), colorFilter = if (LocalNightPages.current) nightFilter else null) } }
}

/** One finger or the pen draws or rubs out, with the colours and widths of the pen bar. */
private fun Modifier.writes(model: AppViewModel, side: SideBook, index: Int, live: (Stroke?) -> Unit) = pointerInput(side, index) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val settings = model.settings
        if (settings.penOnly && down.type == PointerType.Touch) return@awaitEachGesture
        val width = size.width.toFloat()
        fun at(p: Offset) = Pt((p.x / width).coerceIn(0f, 1f), (p.y / width).coerceIn(0f, size.height / width))
        val rubbing = settings.tool == Tool.ERASE || down.type == PointerType.Eraser
        val tape = settings.tool == Tool.HIGHLIGHT && settings.highlightNib == "TAPE"
        val highlight = settings.tool == Tool.HIGHLIGHT && !tape
        val points = arrayListOf(at(down.position))
        val before = side.marks[index] ?: PageMarks()
        var left = before.strokes
        fun stroke() = Stroke(
            if (highlight) Kind.HIGHLIGHT else if (tape) Kind.TAPE else Kind.PEN,
            if (highlight || tape) settings.highlightColor else settings.penColor,
            (if (highlight) settings.highlightWidth else if (tape) settings.tapeWidth else settings.penWidth) / 600f,
            if (highlight) settings.highlightOpacity / 100f else if (tape) 1f else settings.penOpacity / 100f,
            if (tape) listOf(points.first(), points.last()) else smooth(ArrayList(points), settings.smoothing.toInt()),
            if (tape) Nib.BAND else Nib.valueOf(if (highlight) settings.highlightNib else settings.penNib),
        )
        fun rub(p: Pt) {
            val radius = settings.eraserSize * density / width
            left = if (settings.erasePartOnly) erasePart(left, p, radius) else eraseWhole(left, p, radius)
            if (left !== before.strokes) side.marks[index] = before.copy(strokes = left)
        }
        if (rubbing) rub(points[0])
        down.consume()
        var cancelled = false
        while (true) {
            val event = awaitPointerEvent()
            // A second finger means zooming, not writing.
            if (event.changes.count { it.pressed } > 1) {
                cancelled = true
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val p = at(change.position)
            points += p
            if (rubbing) rub(p) else live(stroke())
            change.consume()
        }
        live(null)
        if (rubbing) {
            side.marks[index] = before
            if (!cancelled && left !== before.strokes) model.writeSide(side, index, before.copy(strokes = left))
        } else if (!cancelled && !(tape && points.size < 2)) {
            model.writeSide(side, index, before.copy(strokes = before.strokes + stroke()))
        }
    }
}

@Composable
private fun SidePages(model: AppViewModel, side: SideBook, modifier: Modifier) {
    val across = rememberScrollState()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val at = { Offset(across.value.toFloat(), list.firstVisibleItemScrollOffset.toFloat()) }
    val move = { by: Offset -> Offset(across.dispatchRawDelta(by.x), list.dispatchRawDelta(by.y)) }
    // A page has no left or right of its own; kept left to right so fingers move it the same way in Arabic.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).clipToBounds()
                .twoFingers(side.view, at, move)
                .then(if (side.view.writing) Modifier else Modifier.twoTaps(side.view, scope, at, move)),
        ) {
            val wide = maxWidth * side.view.zoom
            Box(Modifier.horizontalScroll(across)) {
                LazyColumn(Modifier.width(wide).fillMaxHeight(), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(side.doc.pageCount) { SidePage(model, side, it, Modifier.fillMaxWidth()) }
                }
            }
        }
    }
}

/**
 * The second PDF in a window over the page: moved by its top bar, sized by its corner. It can be made
 * see-through and let touches pass, to write on the page while reading it through the window.
 */
@Composable
private fun Floating(model: AppViewModel, side: SideBook) {
    val view = side.view
    val page = view.page.coerceIn(0, side.doc.pageCount - 1)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        val across = maxWidth.value
        val down = maxHeight.value
        val wide = (view.wide ?: minOf(across * 0.86f, 420f)).coerceIn(minOf(300f, across), across)
        val tall = (view.tall ?: (down * 0.6f)).coerceIn(minOf(240f, down), down)
        // Always wholly on the screen, whichever way the phone is turned.
        val x = (view.x ?: ((across - wide) / 2)).coerceIn(0f, across - wide)
        val y = (view.y ?: minOf(56f, down - tall)).coerceIn(0f, down - tall)
        val frame by rememberUpdatedState(floatArrayOf(x, y, wide, tall, across, down))
        val density = LocalDensity.current.density
        fun settle() {
            view.x = frame[0]
            view.y = frame[1]
            view.wide = frame[2]
            view.tall = frame[3]
        }
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(16.dp)
        // Only the bars and the corner take touches while touches pass through, so this Column takes none.
        Column(
            Modifier.absoluteOffset { IntOffset((x * density).roundToInt(), (y * density).roundToInt()) }
                .size(wide.dp, tall.dp).clip(shape).border(1.dp, colors.outlineVariant, shape),
        ) {
            val move = tr("Move side PDF", "تحريك الملف الجانبي")
            Row(
                Modifier.fillMaxWidth().height(40.dp).background(colors.surfaceVariant)
                    .pointerInput(side) {
                        // Everything can arrive before the next drawing, so letting go only trims what was asked
                        // for; copying what is on screen would throw the movement away.
                        fun trim() {
                            view.x = view.x?.coerceIn(0f, maxOf(0f, frame[4] - frame[2]))
                            view.y = view.y?.coerceIn(0f, maxOf(0f, frame[5] - frame[3]))
                        }
                        detectDragGestures(onDragStart = { settle() }, onDragEnd = { trim() }) { change, amount ->
                            change.consume()
                            view.x = (view.x ?: frame[0]) + amount.x / density
                            view.y = (view.y ?: frame[1]) + amount.y / density
                        }
                    }
                    .semantics { contentDescription = move },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(side.name, Modifier.weight(1f).padding(start = 12.dp), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${page + 1} / ${side.doc.pageCount}", Modifier.padding(horizontal = 8.dp), fontSize = 12.sp)
                IconButton({ view.over = false }) { Icon(InkIcons.Dock, tr("Put beside", "بجانب الصفحة"), Modifier.size(18.dp)) }
                IconButton({ model.closeSide() }) { Icon(InkIcons.Close, tr("Close side PDF", "إغلاق الملف الجانبي"), Modifier.size(18.dp)) }
            }
            Row(
                Modifier.fillMaxWidth().height(40.dp).background(colors.background),
                Arrangement.SpaceEvenly, Alignment.CenterVertically,
            ) {
                @Composable
                fun tool(name: String, enabled: Boolean = true, click: () -> Unit, face: @Composable () -> Unit) {
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable(enabled, onClick = click).alpha(if (enabled) 1f else 0.3f)
                            .semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) { face() }
                }
                tool(tr("Previous side page", "الصفحة الجانبية السابقة"), page > 0, { view.page = page - 1 }) { Icon(InkIcons.Up, null, Modifier.size(20.dp)) }
                tool(tr("Next side page", "الصفحة الجانبية التالية"), page < side.doc.pageCount - 1, { view.page = page + 1 }) { Icon(InkIcons.Down, null, Modifier.size(20.dp)) }
                Box(
                    Modifier.weight(2f).fillMaxHeight().clickable { toggleWriting(model, view) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (view.writing) tr("Done", "تم") else tr("Write here", "اكتب هنا"),
                        Modifier.clip(CircleShape).background(if (view.writing) colors.primaryContainer else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        fontSize = 13.sp, color = if (view.writing) colors.onPrimaryContainer else colors.primary, maxLines = 1,
                    )
                }
                if (view.writing) {
                    tool(tr("Undo side writing", "تراجع عن الكتابة الجانبية"), side.undone.isNotEmpty(), { model.undoSide(side) }) {
                        Icon(InkIcons.Undo, null, Modifier.size(20.dp))
                    }
                } else {
                    // One button: each tap is fainter, and after the faintest it is solid again.
                    tool(tr("See-through", "الشفافية"), click = { view.opacity = if (view.opacity > 0.3f) view.opacity - 0.25f else 1f }) {
                        Text("${(view.opacity * 100).roundToInt()}%", fontSize = 13.sp, maxLines = 1)
                    }
                    tool(tr("Touch through", "اللمس للصفحة"), click = {
                        view.through = !view.through
                        // See-through to write under it, solid again to read it.
                        if (view.through && view.opacity > 0.7f) view.opacity = 0.5f else if (!view.through) view.opacity = 1f
                    }) { Icon(InkIcons.Eye, null, Modifier.size(18.dp), if (view.through) colors.primary else colors.onSurfaceVariant) }
                }
            }
            val scroll = rememberScrollState()
            val sideways = rememberScrollState()
            LaunchedEffect(page) { scroll.scrollTo(0) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val scope = rememberCoroutineScope()
                val at = { Offset(sideways.value.toFloat(), scroll.value.toFloat()) }
                val drag = { by: Offset -> Offset(sideways.dispatchRawDelta(by.x), scroll.dispatchRawDelta(by.y)) }
                BoxWithConstraints(Modifier.fillMaxSize().alpha(view.opacity).clipToBounds()) {
                    val sheet = maxWidth * view.zoom
                    if (view.through) {
                        SidePage(model, side, page, Modifier.fillMaxWidth())
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Box(
                                Modifier.fillMaxSize().background(colors.surfaceVariant)
                                    .pointerInput(Unit) { detectTapGestures { } }
                                    .twoFingers(view, at, drag)
                                    .then(if (view.writing) Modifier else Modifier.twoTaps(view, scope, at, drag))
                                    .verticalScroll(scroll).horizontalScroll(sideways),
                            ) { SidePage(model, side, page, Modifier.width(sheet)) }
                        }
                    }
                }
                val size = tr("Resize side PDF", "تغيير حجم الملف الجانبي")
                Canvas(
                    Modifier.align(AbsoluteAlignment.BottomRight).size(40.dp).semantics { contentDescription = size }
                        .pointerInput(side) {
                            detectDragGestures(onDragStart = { settle() }) { change, amount ->
                                change.consume()
                                view.wide = ((view.wide ?: frame[2]) + amount.x / density).coerceIn(minOf(300f, across), across - frame[0])
                                    .coerceAtLeast(minOf(300f, across))
                                view.tall = ((view.tall ?: frame[3]) + amount.y / density).coerceAtLeast(minOf(240f, down))
                                    .coerceAtMost(down)
                            }
                        },
                ) {
                    drawCircle(colors.primary, 14.dp.toPx(), alpha = 0.9f)
                    listOf(5.dp, 1.dp).forEach { at ->
                        drawLine(colors.onPrimary, center + Offset(-3.dp.toPx(), at.toPx() + 2.dp.toPx()), center + Offset(at.toPx() + 2.dp.toPx(), -3.dp.toPx()), 2.dp.toPx())
                    }
                }
            }
        }
    }
}

/** Choosing which book to put beside this one. */
@Composable
fun SideChooser(model: AppViewModel, close: () -> Unit) {
    val books = model.recent.orEmpty().filter { it.id != model.open?.book?.id }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Open beside", "فتح بجانب")) },
        text = {
            if (books.isEmpty()) {
                Text(tr("Add another PDF to your library first.", "أضف ملفًا آخر إلى مكتبتك أولًا."))
            } else {
                LazyColumn {
                    items(books.size) { i ->
                        Text(
                            books[i].name, Modifier.fillMaxWidth().clickable { model.openSide(books[i]); close() }.padding(vertical = 12.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text(tr("Cancel", "إلغاء")) } },
    )
}
