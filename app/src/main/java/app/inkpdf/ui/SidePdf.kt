package app.inkpdf.ui

import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.heightIn
import app.inkpdf.Floating
import androidx.compose.runtime.snapshotFlow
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
import app.inkpdf.OpenBook
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.shadow
import app.inkpdf.SideBook
import app.inkpdf.pdf.Priority

/** Where the floating window is and how its second PDF is looked at; kept while it stays open. */
class SideView {
    var opacity by mutableFloatStateOf(1f)
    var through by mutableStateOf(false) // touches go to the page underneath
    var minimized by mutableStateOf(false)
    // The floating window's place and size in dp; unset until it is moved or resized.
    var x by mutableStateOf<Float?>(null)
    var y by mutableStateOf<Float?>(null)
    var wide by mutableStateOf<Float?>(null)
    var tall by mutableStateOf<Float?>(null)
    // Where the folded pill was put; it has a place of its own, low on the screen until moved.
    var pillX by mutableStateOf<Float?>(null)
    var pillY by mutableStateOf<Float?>(null)
    var zoom by mutableFloatStateOf(1f)
    var page by mutableIntStateOf(0) // of the book being read in the window
    var underPage by mutableIntStateOf(0) // of the book underneath while the window holds the tools

    /** Solid, open and unzoomed again, where it was last left. */
    fun fresh(at: Int = 0) {
        page = at
        underPage = at
        opacity = 1f
        through = false
        minimized = false
        zoom = 1f
    }
}

private const val CLOSEST = 4f
// The least the window may be: still wide enough for its row of buttons, on the narrowest phone.
private const val NARROWEST = 300f
private const val SHORTEST = 220f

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

/** The window's place on a screen [across] by [down] dp, always wholly on it. */
private class WindowAt(val x: Float, val y: Float, val wide: Float, val tall: Float)

private fun frame(view: SideView, across: Float, down: Float): WindowAt {
    // Upright phones have no room beside the page: the window takes the width and the lower half.
    // A phone on its side has no room under it: the window takes one side and the height.
    val upright = across < 600f
    val flat = !upright && down < 440f
    val wide = (view.wide ?: when {
        upright -> across - 16f
        flat -> across * 0.48f
        else -> minOf(across * 0.62f, 560f)
    }).coerceIn(minOf(NARROWEST, across), across)
    val tall = (view.tall ?: when {
        upright -> down * 0.48f
        flat -> down - 16f
        else -> down * 0.64f
    }).coerceIn(minOf(SHORTEST, down), down)
    return WindowAt(
        (view.x ?: if (upright) (across - wide) / 2 else across - wide - 16f).coerceIn(0f, across - wide),
        (view.y ?: when {
            // Low, clear of the floating tool bar, so the top of the page stays in sight.
            upright -> down - tall - 76f
            flat -> 8f
            else -> minOf(72f, down - tall)
        }).coerceIn(0f, down - tall),
        wide, tall,
    )
}

/**
 * The page area, with the second PDF in a window floating over it. The window is either just for reading,
 * or it holds the tools: then [sheet], the page every tool works on, is drawn inside the window and the
 * other book waits underneath. [sheet] is composed in this one place either way, so it keeps its state.
 * [chrome] is the bars and buttons, which stay where they are.
 */
@Composable
fun WithSide(model: AppViewModel, modifier: Modifier, sheet: @Composable () -> Unit, chrome: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val across = maxWidth.value
        val down = maxHeight.value
        val side = model.side
        val view = model.window
        val held = model.swapped && side != null
        if (held) Waiting(side!!, view)
        val at = frame(view, across, down)
        val density = LocalDensity.current.density
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(16.dp)
        Column(
            if (!held) Modifier.fillMaxSize()
            else Modifier.absoluteOffset { IntOffset((at.x * density).roundToInt(), (at.y * density).roundToInt()) }
                .size(at.wide.dp, at.tall.dp).shadow(12.dp, shape).clip(shape)
                .background(colors.surface).border(2.dp, colors.primary, shape),
        ) {
            if (held) {
                TitleBar(model, model.open!!, at, across, down)
                Row(
                    Modifier.fillMaxWidth().height(44.dp).background(colors.primaryContainer).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tr("The tools work on this file", "الأدوات تعمل على هذا الملف"), Modifier.weight(1f),
                        fontSize = 13.sp, color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    TextButton({ model.swapSide() }) { Text(tr("Done", "تم"), fontWeight = FontWeight.Bold) }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { sheet() }
        }
        if (held) Corner(view, at, across, down)
        chrome()
        // Out of the way while the menu is open.
        if (side != null && !held && model.open?.session?.wheel != true) Reading(model, side, across, down)
    }
}

/** Moves the window: by its title bar, or by its pill when it is folded away. */
@Composable
private fun Modifier.moves(view: SideView, at: WindowAt): Modifier {
    val now by rememberUpdatedState(at)
    val density = LocalDensity.current.density
    return pointerInput(view) {
        // Several movements can arrive before the next drawing, so each adds to what was last asked for.
        detectDragGestures(onDragStart = { view.x = now.x; view.y = now.y }) { change, amount ->
            change.consume()
            view.x = (view.x ?: now.x) + amount.x / density
            view.y = (view.y ?: now.y) + amount.y / density
        }
    }
}

@Composable
private fun Modifier.pill(view: SideView, x: Float, y: Float): Modifier {
    val now by rememberUpdatedState(Offset(x, y))
    val density = LocalDensity.current.density
    return pointerInput(view) {
        detectDragGestures(onDragStart = { view.pillX = now.x; view.pillY = now.y }) { change, amount ->
            change.consume()
            view.pillX = (view.pillX ?: now.x) + amount.x / density
            view.pillY = (view.pillY ?: now.y) + amount.y / density
        }
    }
}

@Composable
private fun TitleBar(model: AppViewModel, book: OpenBook, at: WindowAt, across: Float, down: Float, page: Int? = null) {
    val view = model.window
    val colors = MaterialTheme.colorScheme
    val move = tr("Move second PDF", "تحريك الملف الثاني")
    Box(
        Modifier.fillMaxWidth().height(52.dp).background(colors.primary)
            .moves(view, at).semantics { contentDescription = move },
    ) {
        // A short handle, to say the bar can be dragged.
        Box(Modifier.align(Alignment.TopCenter).padding(top = 5.dp).size(32.dp, 3.dp).clip(CircleShape).background(colors.onPrimary.copy(alpha = 0.45f)))
        Row(Modifier.fillMaxSize().padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(model, book.book, Modifier.size(28.dp, 36.dp).clip(RoundedCornerShape(5.dp)).background(Color.White))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(book.book.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (page != null) {
                    Text(
                        tr("Page ${page + 1} of ${book.doc.pageCount}", "صفحة ${page + 1} من ${book.doc.pageCount}"),
                        fontSize = 11.sp, color = colors.onPrimary.copy(alpha = 0.8f), maxLines = 1,
                    )
                }
            }
            IconButton({
                // Folded away, the tools go back to the page that is still in sight.
                if (model.swapped) model.swapSide()
                view.minimized = true
            }) { Icon(InkIcons.Minimize, tr("Minimize second PDF", "طي الملف الثاني"), Modifier.size(18.dp), colors.onPrimary) }
            IconButton({ model.closeSide() }) { Icon(InkIcons.Close, tr("Close second PDF", "إغلاق الملف الثاني"), Modifier.size(18.dp), colors.onPrimary) }
        }
    }
}

/** The corner that sizes the window. */
@Composable
private fun Corner(view: SideView, at: WindowAt, across: Float, down: Float) {
    val now by rememberUpdatedState(at)
    val density = LocalDensity.current.density
    val colors = MaterialTheme.colorScheme
    val name = tr("Resize second PDF", "تغيير حجم الملف الثاني")
    Canvas(
        Modifier.absoluteOffset { IntOffset(((at.x + at.wide - 40f) * density).roundToInt(), ((at.y + at.tall - 40f) * density).roundToInt()) }
            .size(40.dp).semantics { contentDescription = name }
            .pointerInput(view) {
                detectDragGestures(onDragStart = { view.x = now.x; view.y = now.y; view.wide = now.wide; view.tall = now.tall }) { change, amount ->
                    change.consume()
                    view.wide = ((view.wide ?: now.wide) + amount.x / density).coerceIn(minOf(NARROWEST, across), maxOf(minOf(NARROWEST, across), across - now.x))
                    view.tall = ((view.tall ?: now.tall) + amount.y / density).coerceIn(minOf(SHORTEST, down), maxOf(minOf(SHORTEST, down), down - now.y))
                }
            },
    ) {
        drawCircle(colors.primary, 14.dp.toPx(), alpha = 0.9f)
        listOf(5.dp, 1.dp).forEach { line ->
            drawLine(colors.onPrimary, center + Offset(-3.dp.toPx(), line.toPx() + 2.dp.toPx()), center + Offset(line.toPx() + 2.dp.toPx(), -3.dp.toPx()), 2.dp.toPx())
        }
    }
}

/** One page of a waiting book with its ink, drawn as sharp as it is shown. */
@Composable
private fun Leaf(side: SideBook, index: Int, zoom: Float, modifier: Modifier) {
    var wide by remember(side) { mutableIntStateOf(0) }
    // Drawn again only at whole steps of zoom, so a pinch stays smooth.
    val sharp = ceil(zoom * 2) / 2
    val width = if (wide == 0) 0 else minOf((wide / zoom * sharp).roundToInt(), 2400)
    val image by produceState<ImageBitmap?>(null, side, index, width) {
        if (width > 0) side.open.doc.render(index, width, Priority.NEARBY)?.let { value = it.asImageBitmap() }
    }
    val label = tr("Second PDF page ", "صفحة الملف الثاني ") + (index + 1)
    Box(
        modifier.aspectRatio(1f / side.open.doc.aspects[index]).onSizeChanged { wide = it.width }.background(Color.White)
            .withMarks { side.marks[index] }.semantics { contentDescription = label },
    ) { image?.let { Image(it, null, Modifier.fillMaxWidth(), colorFilter = if (LocalNightPages.current) nightFilter else null) } }
}

/** The book underneath while the window holds the tools: it scrolls, to be read and copied from. */
@Composable
private fun Waiting(side: SideBook, view: SideView) {
    val list = rememberLazyListState(side.page)
    LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex }.collect { view.underPage = it } }
    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), list,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { items(side.open.doc.pageCount) { Leaf(side, it, 1f, Modifier.fillMaxWidth()) } }
}

/**
 * The second PDF in its window for reading: moved by its top bar, sized by its corner, folded into a pill.
 * It can be made see-through and let touches pass, to write on the page while reading it through the window.
 */
@Composable
private fun Reading(model: AppViewModel, side: SideBook, across: Float, down: Float) {
    val view = model.window
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    val count = side.open.doc.pageCount
    val page = view.page.coerceIn(0, count - 1)
    if (view.minimized) {
        // It rests low at the side, above the tool bar, until it is moved.
        val x = (view.pillX ?: 16f).coerceIn(0f, maxOf(0f, across - 240f))
        val y = (view.pillY ?: (down - 140f)).coerceIn(0f, maxOf(0f, down - 48f))
        val move = tr("Move second PDF", "تحريك الملف الثاني")
        Surface(
            Modifier.absoluteOffset { IntOffset((x * density).roundToInt(), (y * density).roundToInt()) }
                .pill(view, x, y).semantics { contentDescription = move },
            RoundedCornerShape(24.dp), colors.primaryContainer, shadowElevation = 6.dp,
        ) {
            val back = tr("Open the second PDF again", "فتح الملف الثاني من جديد")
            Row(Modifier.width(240.dp).height(48.dp).clickable { model.openFloating(Floating.SIDE) { view.minimized = false } }, verticalAlignment = Alignment.CenterVertically) {
                Icon(InkIcons.Pages, back, Modifier.padding(start = 14.dp).size(20.dp), colors.onPrimaryContainer)
                Text(
                    side.open.book.name, Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = 13.sp,
                    color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton({ model.closeSide() }) { Icon(InkIcons.Close, tr("Close second PDF", "إغلاق الملف الثاني"), Modifier.size(18.dp)) }
            }
        }
        return
    }
    val at = frame(view, across, down)
    val shape = RoundedCornerShape(20.dp)
    // Only the bars and the corner take touches while touches pass through, so this Column takes none.
    Column(
        Modifier.absoluteOffset { IntOffset((at.x * density).roundToInt(), (at.y * density).roundToInt()) }
            .size(at.wide.dp, at.tall.dp)
            // No shadow under a window that is being looked through.
            .shadow(if (view.through || view.opacity < 1f) 0.dp else 14.dp, shape)
            .clip(shape).border(1.5.dp, colors.primary.copy(alpha = 0.55f), shape),
    ) {
        TitleBar(model, side.open, at, across, down, page)
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(colors.surface).padding(horizontal = 6.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            @Composable
            fun tool(name: String, modifier: Modifier, enabled: Boolean = true, click: () -> Unit, face: @Composable () -> Unit) {
                Box(
                    modifier.clip(CircleShape).clickable(enabled, onClick = click).alpha(if (enabled) 1f else 0.3f)
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) { face() }
            }
            Row(Modifier.clip(CircleShape).background(colors.surfaceVariant), verticalAlignment = Alignment.CenterVertically) {
                tool(tr("Previous page of second PDF", "الصفحة السابقة من الملف الثاني"), Modifier.size(32.dp, 40.dp), page > 0, { view.page = page - 1 }) { Icon(InkIcons.Up, null, Modifier.size(18.dp)) }
                Text("${page + 1} / $count", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                tool(tr("Next page of second PDF", "الصفحة التالية من الملف الثاني"), Modifier.size(32.dp, 40.dp), page < count - 1, { view.page = page + 1 }) { Icon(InkIcons.Down, null, Modifier.size(18.dp)) }
            }
            Box(
                Modifier.weight(1f).height(40.dp).clip(CircleShape).background(colors.primaryContainer)
                    .clickable {
                        // The tools start on the page being looked at.
                        model.swapSide(page)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("Use tools here", "استخدم الأدوات هنا"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onPrimaryContainer, maxLines = 1)
            }
            // One button: each tap is fainter, and after the faintest it is solid again.
            tool(
                tr("See-through", "الشفافية"),
                Modifier.size(40.dp).background(if (view.opacity < 1f) colors.primaryContainer else colors.surfaceVariant, CircleShape),
                click = { view.opacity = if (view.opacity > 0.3f) view.opacity - 0.25f else 1f },
            ) { Text("${(view.opacity * 100).roundToInt()}%", fontSize = 11.sp, maxLines = 1) }
            tool(
                tr("Touch through", "اللمس للصفحة"),
                Modifier.size(40.dp).background(if (view.through) colors.primary else colors.surfaceVariant, CircleShape),
                click = {
                    view.through = !view.through
                    // See-through to write under it, solid again to read it.
                    if (view.through && view.opacity > 0.7f) view.opacity = 0.5f else if (!view.through) view.opacity = 1f
                },
            ) { Icon(InkIcons.Eye, null, Modifier.size(18.dp), if (view.through) colors.onPrimary else colors.onSurfaceVariant) }
        }
        val scroll = rememberScrollState()
        val sideways = rememberScrollState()
        LaunchedEffect(page) { scroll.scrollTo(0) }
        val scope = rememberCoroutineScope()
        val place = { Offset(sideways.value.toFloat(), scroll.value.toFloat()) }
        val drag = { by: Offset -> Offset(sideways.dispatchRawDelta(by.x), scroll.dispatchRawDelta(by.y)) }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().alpha(view.opacity)
                .background(if (view.through) Color.Transparent else colors.surfaceVariant)
                .padding(horizontal = 8.dp).clipToBounds(),
        ) {
            val sheet = maxWidth * view.zoom
            if (view.through) {
                Leaf(side, page, 1f, Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true))
            } else {
                // A page has no left or right of its own; kept left to right so fingers move it the same way in Arabic.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        Modifier.fillMaxSize().padding(vertical = 8.dp)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .twoFingers(view, place, drag).twoTaps(view, scope, place, drag)
                            .verticalScroll(scroll).horizontalScroll(sideways),
                    ) { Leaf(side, page, view.zoom, Modifier.width(sheet)) }
                }
            }
        }
    }
    Corner(view, at, across, down)
}

/** Choosing the second PDF by its cover. Tables are left out: they are filled in, not read beside a page. */
@Composable
fun SideChooser(model: AppViewModel, close: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val books = remember(model.recent) {
        model.recent.orEmpty().filter { it.id != model.open?.book?.id && it.id != model.side?.open?.book?.id && !model.isTable(it) }
    }
    var query by remember { mutableStateOf("") }
    val shown = books.filter { it.name.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = close,
        title = {
            Column {
                Text(tr("Open a second PDF", "فتح ملف ثانٍ"))
                if (books.isNotEmpty()) {
                    Text(tr("It opens in a window over this page.", "يُفتح في نافذة فوق هذه الصفحة."), fontSize = 13.sp, color = colors.onSurfaceVariant)
                }
            }
        },
        text = {
            if (books.isEmpty()) {
                Text(tr("Add another PDF to your library first.", "أضف ملفًا آخر إلى مكتبتك أولًا."))
            } else {
                Column {
                    // Only worth the room once the shelf is long.
                    if (books.size > 6) {
                        OutlinedTextField(
                            query, { query = it }, Modifier.fillMaxWidth().padding(bottom = 10.dp), singleLine = true,
                            shape = CircleShape, placeholder = { Text(tr("Find by name", "ابحث بالاسم")) },
                        )
                    }
                    LazyVerticalGrid(
                        GridCells.Adaptive(104.dp), Modifier.heightIn(max = 420.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(shown, key = { it.id }) { book ->
                            Column(
                                Modifier.clip(RoundedCornerShape(12.dp))
                                    .clickable { close(); model.openFloating(Floating.SIDE) { model.openSide(book) } }.padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Cover(
                                    model, book,
                                    Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(10.dp))
                                        .background(Color.White).border(1.dp, colors.outlineVariant, RoundedCornerShape(10.dp)),
                                )
                                Text(book.name, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (book.pages > 0) {
                                    Text(tr("${book.pages} pages", "عدد الصفحات: ${book.pages}"), fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text(tr("Cancel", "إلغاء")) } },
    )
}
