package app.inkpdf.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.movableContentOf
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
}

/** The page area with the second PDF beside it, under it, or in a window floating over it. */
@Composable
fun WithSide(model: AppViewModel, modifier: Modifier, main: @Composable (Modifier) -> Unit) {
    // The page keeps its place on screen and its state however the second PDF is shown.
    val latest by rememberUpdatedState(main)
    val page = remember { movableContentOf<Modifier> { latest(it) } }
    val side = model.side
    if (side == null) {
        page(modifier)
        return
    }
    val view = side.view
    BoxWithConstraints(modifier) {
        val beside = maxWidth > maxHeight || maxWidth >= 600.dp
        var size by remember { mutableStateOf(IntSize.Zero) }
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
                        .background(MaterialTheme.colorScheme.outline, CircleShape),
                )
            }
        }
        val all = Modifier.fillMaxSize().onSizeChanged { size = it }
        if (view.over) {
            Box(all) {
                page(Modifier.fillMaxSize())
                // Out of the way while the menu is open.
                if (model.open?.session?.wheel != true) Floating(model, side)
            }
        } else if (beside) {
            Row(all) {
                page(Modifier.weight(1f - view.share).fillMaxHeight().clipToBounds())
                divider()
                Column(Modifier.weight(view.share).fillMaxHeight()) {
                    SideHeader(model, side)
                    SidePages(side, Modifier.weight(1f))
                }
            }
        } else {
            Column(all) {
                page(Modifier.weight(1f - view.share).fillMaxWidth().clipToBounds())
                divider()
                Column(Modifier.weight(view.share).fillMaxWidth()) {
                    SideHeader(model, side)
                    SidePages(side, Modifier.weight(1f))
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
        TextButton({ view.zoom = (view.zoom - 0.5f).coerceAtLeast(1f) }, enabled = view.zoom > 1f) { Text("−", fontSize = 20.sp) }
        TextButton({ view.zoom = (view.zoom + 0.5f).coerceAtMost(3f) }, enabled = view.zoom < 3f) { Text("+", fontSize = 20.sp) }
        if (!view.over) TextButton({ view.over = true }) { Text(tr("Float", "نافذة عائمة"), fontSize = 12.sp) }
        IconButton({ model.closeSide() }) { Icon(InkIcons.Close, tr("Close side PDF", "إغلاق الملف الجانبي"), Modifier.size(18.dp)) }
    }
}

/** One page of the second PDF with its ink, as wide as asked. */
@Composable
private fun SidePage(side: SideBook, index: Int, modifier: Modifier) {
    val image by produceState<ImageBitmap?>(null, side, index, side.view.zoom) {
        value = side.doc.render(index, (900 * side.view.zoom).toInt(), Priority.THUMBNAIL)?.asImageBitmap()
    }
    val label = tr("Side page ", "الصفحة الجانبية ") + (index + 1)
    Box(
        modifier.aspectRatio(1f / side.doc.aspects[index]).background(Color.White).withMarks { side.marks[index] }
            .semantics { contentDescription = label },
    ) { image?.let { Image(it, null, Modifier.fillMaxWidth(), colorFilter = if (LocalNightPages.current) nightFilter else null) } }
}

@Composable
private fun SidePages(side: SideBook, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).clipToBounds()) {
        val wide = maxWidth * side.view.zoom
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            LazyColumn(Modifier.width(wide).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(side.doc.pageCount) { SidePage(side, it, Modifier.fillMaxWidth()) }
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
                .size(wide.dp, tall.dp).clip(shape).border(1.dp, colors.outline, shape),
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
                tool(tr("Smaller writing", "تصغير الكتابة"), view.zoom > 1f, { view.zoom = (view.zoom - 0.5f).coerceAtLeast(1f) }) { Text("−", fontSize = 20.sp) }
                tool(tr("Larger writing", "تكبير الكتابة"), view.zoom < 3f, { view.zoom = (view.zoom + 0.5f).coerceAtMost(3f) }) { Text("+", fontSize = 20.sp) }
                tool(tr("Fainter", "أكثر شفافية"), view.opacity > 0.25f, { view.opacity = (view.opacity - 0.15f).coerceAtLeast(0.2f) }) { Text("◻", fontSize = 16.sp) }
                tool(tr("Stronger", "أقل شفافية"), view.opacity < 1f, { view.opacity = (view.opacity + 0.15f).coerceAtMost(1f) }) { Text("◼", fontSize = 16.sp) }
                tool(tr("Touch through", "اللمس للصفحة"), click = {
                    view.through = !view.through
                    // See-through to write under it, solid again to read it.
                    if (view.through && view.opacity > 0.7f) view.opacity = 0.5f else if (!view.through) view.opacity = 1f
                }) { Icon(InkIcons.Pen, null, Modifier.size(18.dp), if (view.through) colors.primary else colors.onSurfaceVariant) }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(page) { scroll.scrollTo(0) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                BoxWithConstraints(Modifier.fillMaxSize().alpha(view.opacity).clipToBounds()) {
                    val sheet = maxWidth * view.zoom
                    if (view.through) {
                        SidePage(side, page, Modifier.fillMaxWidth())
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(colors.surfaceVariant)
                                .pointerInput(Unit) { detectTapGestures { } }
                                .verticalScroll(scroll).horizontalScroll(rememberScrollState()),
                        ) { SidePage(side, page, Modifier.width(sheet)) }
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
