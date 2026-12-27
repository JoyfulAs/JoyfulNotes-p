package app.inkpdf.ui

import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.inkpdf.AppViewModel
import app.inkpdf.ImagePage
import app.inkpdf.pdf.ImageEdit
import app.inkpdf.pdf.decodeUpright
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** A picture decoded for the screen and turned as chosen; null while it loads. */
@Composable
private fun rememberPicture(uri: Uri, turns: Int, maxSide: Int): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, uri, turns, maxSide) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeUpright({ context.contentResolver.openInputStream(uri) }, maxSide)
                    ?: return@runCatching null
                val quarter = ((turns % 4) + 4) % 4
                val shown = if (quarter == 0) bitmap else Bitmap_turned(bitmap, quarter)
                shown.asImageBitmap()
            }.getOrNull()
        }
    }
}

private fun Bitmap_turned(bitmap: android.graphics.Bitmap, quarter: Int): android.graphics.Bitmap {
    val turned = android.graphics.Bitmap.createBitmap(
        bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { setRotate(90f * quarter) }, true,
    )
    if (turned !== bitmap) bitmap.recycle()
    return turned
}

/**
 * Shows the pictures chosen for a PDF as pages. They can be moved, cut smaller, turned and removed
 * before the PDF is made, so nothing is decided until "Create PDF".
 */
@Composable
fun ImagesToPdfScreen(model: AppViewModel, addMore: () -> Unit) {
    val pages = model.imagePages
    var leaving by remember { mutableStateOf(false) }
    var cutting by remember { mutableStateOf<Int?>(null) }
    var viewing by remember { mutableStateOf<Int?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BackHandler { leaving = true }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { leaving = true }) { Icon(InkIcons.Back, tr("Back", "رجوع")) }
            Column(Modifier.weight(1f)) {
                Text(tr("Images to PDF", "صور إلى PDF"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${pages.size} " + tr("pages", "صفحة"), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            tr(
                "Tap a page to see it large and swipe through all of them before you create the PDF.",
                "اضغط صفحة لتراها كبيرة وتقلّب بينها كلها قبل إنشاء الملف.",
            ),
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp), fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyVerticalGrid(
            GridCells.Adaptive(152.dp), Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(pages, key = { index, page -> "$index-${page.uri}" }) { index, page ->
                PageCard(
                    model, page, index, pages.size, rtl,
                    cut = { cutting = index },
                    open = { viewing = index },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = addMore, enabled = !model.busy, modifier = Modifier.weight(1f)) {
                Icon(InkIcons.Add, null, Modifier.size(18.dp))
                Text(tr("Add images", "إضافة صور"), Modifier.padding(start = 6.dp))
            }
            Button(onClick = { model.runTool("") }, enabled = !model.busy && pages.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text(tr("Create PDF", "إنشاء PDF"))
            }
        }
    }

    viewing?.let { start ->
        if (pages.isEmpty()) viewing = null
        else PagePager(model, start.coerceIn(0, pages.lastIndex)) { viewing = null }
    }

    cutting?.let { index ->
        val page = pages.getOrNull(index)
        if (page == null) cutting = null
        else CropDialog(page.uri, page.edit, { model.editImage(index, it); cutting = null }) { cutting = null }
    }

    }

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(tr("Discard these pages?", "تجاهل هذه الصفحات؟")) },
            text = { Text(tr("The PDF has not been created yet.", "لم يتم إنشاء الملف بعد.")) },
            confirmButton = {
                TextButton(onClick = {
                    leaving = false
                    model.imagePages = emptyList()
                }) { Text(tr("Discard", "تجاهل")) }
            },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text(tr("Keep editing", "متابعة التحرير")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageCard(
    model: AppViewModel, page: ImagePage, index: Int, count: Int, rtl: Boolean, cut: () -> Unit, open: () -> Unit,
) {
    val picture by rememberPicture(page.uri, page.edit.turns, 600)
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).clickable(onClick = open)) {
            picture?.let { CutPicture(it, page.edit, Modifier.fillMaxSize()) }
            Box(
                Modifier.padding(6.dp).size(24.dp).clip(CircleShape).background(colors.primary),
                contentAlignment = Alignment.Center,
            ) { Text("${index + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        // In a right-to-left layout the grid runs right to left, so "earlier" is to the right.
        val earlier = if (rtl) InkIcons.Right else InkIcons.Left
        val later = if (rtl) InkIcons.Left else InkIcons.Right
        // Five buttons at Android's 48 dp minimum touch size: three fit a phone-sized card, so the rest
        // wrap onto a second row there and sit in one row on a wider card.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            @Composable
            fun action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) {
                IconButton(onClick = click, enabled = enabled && !model.busy, modifier = Modifier.size(48.dp)) {
                    Icon(icon, label, Modifier.size(22.dp))
                }
            }
            action(earlier, tr("Move earlier", "تقديم"), index > 0) { model.moveImage(index, -1) }
            action(later, tr("Move later", "تأخير"), index < count - 1) { model.moveImage(index, 1) }
            action(InkIcons.Select, tr("Cut", "قص"), click = cut)
            action(InkIcons.Redo, tr("Turn", "تدوير")) {
                model.editImage(index, page.edit.turnedClockwise())
            }
            action(InkIcons.Close, tr("Remove", "إزالة")) { model.removeImage(index) }
        }
    }
}

/** The part of a picture that will become the page. */
@Composable
private fun CutPicture(shown: ImageBitmap, e: ImageEdit, modifier: Modifier) {
    Canvas(modifier) {
        val sx = (e.left * shown.width).roundToInt().coerceIn(0, shown.width - 1)
        val sy = (e.top * shown.height).roundToInt().coerceIn(0, shown.height - 1)
        val sw = ((e.right - e.left) * shown.width).roundToInt().coerceIn(1, shown.width - sx)
        val sh = ((e.bottom - e.top) * shown.height).roundToInt().coerceIn(1, shown.height - sy)
        val scale = min(size.width / sw, size.height / sh)
        val dw = (sw * scale).roundToInt().coerceAtLeast(1)
        val dh = (sh * scale).roundToInt().coerceAtLeast(1)
        drawImage(
            shown, IntOffset(sx, sy), IntSize(sw, sh),
            IntOffset(((size.width - dw) / 2).roundToInt(), ((size.height - dh) / 2).roundToInt()),
            IntSize(dw, dh),
        )
    }
}

/** One page at a time, large: swipe to look through them all and fix any before creating the PDF. */
@Composable
private fun PagePager(model: AppViewModel, start: Int, close: () -> Unit) {
    val pages = model.imagePages
    val pager = rememberPagerState(start) { model.imagePages.size }
    val scope = rememberCoroutineScope()
    val at = pager.currentPage.coerceIn(0, maxOf(0, pages.lastIndex))
    // Cutting happens on the page itself; swiping is off meanwhile, so a drag moves the box.
    var cutting by remember { mutableStateOf<CutState?>(null) }
    BackHandler { if (cutting != null) cutting = null else close() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(InkIcons.Back, tr("Back to all pages", "العودة لكل الصفحات")) }
                Text("${at + 1} / ${pages.size}", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Button(onClick = { close(); model.runTool("") }, enabled = !model.busy && cutting == null) { Text(tr("Create PDF", "إنشاء PDF")) }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = cutting == null) { i ->
                val page = model.imagePages.getOrNull(i) ?: return@HorizontalPager
                val box = cutting
                if (box != null && i == at) {
                    CropBox(page.uri, box, MaterialTheme.colorScheme.primary, Modifier.fillMaxSize())
                } else {
                    val picture by rememberPicture(page.uri, page.edit.turns, 1400)
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        picture?.let { CutPicture(it, page.edit, Modifier.fillMaxSize()) }
                    }
                }
            }
            val box = cutting
            if (box != null) {
                Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextButton(onClick = { cutting = null }) { Text(tr("Cancel", "إلغاء")) }
                    TextButton(onClick = box::reset) { Text(tr("Reset", "إعادة الضبط")) }
                    Button(onClick = { model.editImage(at, box.edit()); cutting = null }) { Text(tr("Done", "تم")) }
                }
            } else Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                val free = !model.busy && pages.isNotEmpty()
                @Composable
                fun action(icon: ImageVector, name: String, enabled: Boolean = true, click: () -> Unit) {
                    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (free && enabled) 1f else 0.3f)
                    Column(
                        Modifier.weight(1f).clickable(free && enabled, onClick = click).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(icon, null, Modifier.size(24.dp), tint)
                        Text(name, color = tint, fontSize = 11.sp, maxLines = 1)
                    }
                }
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                action(InkIcons.Select, tr("Cut", "قص")) { cutting = CutState(pages[at].edit) }
                action(InkIcons.Redo, tr("Turn", "تدوير")) { model.editImage(at, pages[at].edit.turnedClockwise()) }
                action(if (rtl) InkIcons.Right else InkIcons.Left, tr("Earlier", "تقديم"), at > 0) {
                    model.moveImage(at, -1)
                    scope.launch { pager.scrollToPage(at - 1) }
                }
                action(if (rtl) InkIcons.Left else InkIcons.Right, tr("Later", "تأخير"), at < pages.lastIndex) {
                    model.moveImage(at, 1)
                    scope.launch { pager.scrollToPage(at + 1) }
                }
                action(InkIcons.Close, tr("Remove", "إزالة")) { model.removeImage(at) }
            }
        }
    }
}

/** Drag the edges or corners of the box to cut the picture; drag inside it to move it. */
@Composable
private fun CropDialog(uri: Uri, edit: ImageEdit, apply: (ImageEdit) -> Unit, dismiss: () -> Unit) {
    val cut = remember { CutState(edit) }

    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = dismiss) { Text(tr("Cancel", "إلغاء"), color = Color.White) }
                    Text(
                        tr("Cut the page", "قص الصفحة"), Modifier.weight(1f), color = Color.White,
                        fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    TextButton(onClick = { apply(cut.edit()) }) { Text(tr("Done", "تم")) }
                }
                CropBox(uri, cut, Color.White, Modifier.weight(1f).fillMaxWidth())
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                    OutlinedButton(onClick = cut::reset) { Text(tr("Reset", "إعادة الضبط"), color = Color.White) }
                }
            }
        }
    }
}

/** The box being dragged over a picture, as fractions of it. */
private class CutState(private val from: ImageEdit) {
    var l by mutableFloatStateOf(from.left)
    var t by mutableFloatStateOf(from.top)
    var r by mutableFloatStateOf(from.right)
    var b by mutableFloatStateOf(from.bottom)

    fun edit() = ImageEdit(l, t, r, b, from.turns)

    fun reset() {
        l = 0f
        t = 0f
        r = 1f
        b = 1f
    }

    val turns get() = from.turns
}

/** The whole picture with a box whose edges and corners can be dragged; drag inside it to move it. */
@Composable
private fun CropBox(uri: Uri, cut: CutState, line: Color, modifier: Modifier) {
    val picture by rememberPicture(uri, cut.turns, 1400)
    var area by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    Box(modifier.padding(16.dp).onSizeChanged { area = it }) {
        val image = picture
        if (image != null && area.width > 0 && area.height > 0) {
            val scale = min(area.width / image.width.toFloat(), area.height / image.height.toFloat())
            val dw = image.width * scale
            val dh = image.height * scale
            val ox = (area.width - dw) / 2f
            val oy = (area.height - dh) / 2f
            val tolerance = with(density) { 36.dp.toPx() }
            val minimum = 0.08f
            Canvas(
                Modifier.fillMaxSize().pointerInput(image, area, cut) {
                    // 1 left, 2 top, 4 right, 8 bottom, 16 the whole box.
                    var edges = 0
                    detectDragGestures(
                        onDragStart = { p ->
                            val left = ox + cut.l * dw
                            val right = ox + cut.r * dw
                            val top = oy + cut.t * dh
                            val bottom = oy + cut.b * dh
                            val insideX = p.x in (left - tolerance)..(right + tolerance)
                            val insideY = p.y in (top - tolerance)..(bottom + tolerance)
                            var found = 0
                            if (insideY && abs(p.x - left) < tolerance) found = found or 1
                            if (insideX && abs(p.y - top) < tolerance) found = found or 2
                            if (insideY && abs(p.x - right) < tolerance) found = found or 4
                            if (insideX && abs(p.y - bottom) < tolerance) found = found or 8
                            // A small box can have both sides in reach: take the nearer one.
                            if (found and 1 != 0 && found and 4 != 0) {
                                found = found and (if (abs(p.x - left) <= abs(p.x - right)) 4.inv() else 1.inv())
                            }
                            if (found and 2 != 0 && found and 8 != 0) {
                                found = found and (if (abs(p.y - top) <= abs(p.y - bottom)) 8.inv() else 2.inv())
                            }
                            if (found == 0 && p.x in left..right && p.y in top..bottom) found = 16
                            edges = found
                        },
                        onDragEnd = { edges = 0 },
                        onDragCancel = { edges = 0 },
                    ) { change, drag ->
                        change.consume()
                        val dx = drag.x / dw
                        val dy = drag.y / dh
                        if (edges == 16) {
                            val w = cut.r - cut.l
                            val h = cut.b - cut.t
                            val nl = (cut.l + dx).coerceIn(0f, 1f - w)
                            val nt = (cut.t + dy).coerceIn(0f, 1f - h)
                            cut.l = nl
                            cut.r = nl + w
                            cut.t = nt
                            cut.b = nt + h
                        } else {
                            if (edges and 1 != 0) cut.l = (cut.l + dx).coerceIn(0f, cut.r - minimum)
                            if (edges and 4 != 0) cut.r = (cut.r + dx).coerceIn(cut.l + minimum, 1f)
                            if (edges and 2 != 0) cut.t = (cut.t + dy).coerceIn(0f, cut.b - minimum)
                            if (edges and 8 != 0) cut.b = (cut.b + dy).coerceIn(cut.t + minimum, 1f)
                        }
                    }
                },
            ) {
                drawImage(
                    image, IntOffset.Zero, IntSize(image.width, image.height),
                    IntOffset(ox.roundToInt(), oy.roundToInt()), IntSize(dw.roundToInt(), dh.roundToInt()),
                )
                val shade = Color.Black.copy(alpha = 0.6f)
                val bl = ox + cut.l * dw
                val br = ox + cut.r * dw
                val bt = oy + cut.t * dh
                val bb = oy + cut.b * dh
                drawRect(shade, Offset(ox, oy), Size(dw, bt - oy))
                drawRect(shade, Offset(ox, bb), Size(dw, oy + dh - bb))
                drawRect(shade, Offset(ox, bt), Size(bl - ox, bb - bt))
                drawRect(shade, Offset(br, bt), Size(ox + dw - br, bb - bt))
                drawRect(line, Offset(bl, bt), Size(br - bl, bb - bt), style = Stroke(2.dp.toPx()))
                val corner = 7.dp.toPx()
                listOf(Offset(bl, bt), Offset(br, bt), Offset(bl, bb), Offset(br, bb)).forEach {
                    drawCircle(line, corner, it)
                    drawCircle(colors.primary, corner - 2.dp.toPx(), it)
                }
            }
        }
    }
}
