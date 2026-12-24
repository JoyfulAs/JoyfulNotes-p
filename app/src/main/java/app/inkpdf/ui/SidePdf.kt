package app.inkpdf.ui

import androidx.compose.foundation.Image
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
    var opacity by mutableFloatStateOf(0.5f)
    var through by mutableStateOf(true) // touches go to the page underneath
    var zoom by mutableFloatStateOf(1f)
    var page by mutableIntStateOf(0)
}

/** The page area with the second PDF beside it, under it, or see-through on top of it. */
@Composable
fun WithSide(model: AppViewModel, modifier: Modifier, main: @Composable (Modifier) -> Unit) {
    val side = model.side
    if (side == null) {
        main(modifier)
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
                main(Modifier.fillMaxSize())
                OverPage(model, side)
            }
        } else if (beside) {
            Row(all) {
                main(Modifier.weight(1f - view.share).fillMaxHeight().clipToBounds())
                divider()
                Column(Modifier.weight(view.share).fillMaxHeight()) {
                    SideHeader(model, side)
                    SidePages(side, Modifier.weight(1f))
                }
            }
        } else {
            Column(all) {
                main(Modifier.weight(1f - view.share).fillMaxWidth().clipToBounds())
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
        if (!view.over) TextButton({ view.over = true }) { Text(tr("Overlay", "فوق الصفحة"), fontSize = 12.sp) }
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

/** The second PDF lying over the page. With "touch through" on, writing goes to the page below. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.OverPage(model: AppViewModel, side: SideBook) {
    val view = side.view
    val page = view.page.coerceIn(0, side.doc.pageCount - 1)
    // With no touch handler at all the finger falls through to the page.
    val touch = if (view.through) Modifier else Modifier.pointerInput(Unit) {
        detectDragGestures { change, _ -> change.consume() }
    }
    Box(Modifier.align(Alignment.Center).fillMaxSize().then(touch), contentAlignment = Alignment.TopCenter) {
        Box(if (view.through) Modifier else Modifier.verticalScroll(rememberScrollState())) {
            SidePage(side, page, Modifier.fillMaxWidth().alpha(view.opacity))
        }
    }
    Surface(
        Modifier.align(Alignment.CenterStart).padding(6.dp).width(56.dp), RoundedCornerShape(20.dp),
        MaterialTheme.colorScheme.background, shadowElevation = 6.dp,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton({ view.page = page - 1 }, enabled = page > 0) { Icon(InkIcons.Up, tr("Previous side page", "الصفحة الجانبية السابقة")) }
            Text("${page + 1}", fontSize = 12.sp)
            IconButton({ view.page = page + 1 }, enabled = page < side.doc.pageCount - 1) {
                Icon(InkIcons.Down, tr("Next side page", "الصفحة الجانبية التالية"))
            }
            TextButton({ view.opacity = (view.opacity + 0.15f).coerceAtMost(0.95f) }) { Text("◼", fontSize = 16.sp) }
            TextButton({ view.opacity = (view.opacity - 0.15f).coerceAtLeast(0.2f) }) { Text("◻", fontSize = 16.sp) }
            val through = tr("Touch through", "اللمس للصفحة")
            IconButton({ view.through = !view.through }, Modifier.semantics { contentDescription = through }) {
                Icon(InkIcons.Pen, null, tint = if (view.through) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton({ view.over = false }) { Icon(InkIcons.FitPage, tr("Put beside", "بجانب الصفحة")) }
            IconButton({ model.closeSide() }) { Icon(InkIcons.Close, tr("Close side PDF", "إغلاق الملف الجانبي")) }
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
