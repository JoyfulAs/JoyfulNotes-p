package app.inkpdf.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import app.inkpdf.model.Crop
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.data.ScanImages
import app.inkpdf.model.ScanLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens the scanner's camera. The pictures stay on the phone. */
@Composable
fun rememberScanner(model: AppViewModel): () -> Unit = { model.scanning = true }

/** Dragging the four corners onto the edges of the page. */
@Composable
private fun CropDialog(page: ScanPage, close: () -> Unit, done: (Crop) -> Unit) {
    var crop by remember { mutableStateOf(page.crop) }
    val picture by produceState<ImageBitmap?>(null, page) {
        value = withContext(Dispatchers.IO) { ScanImages.load(page.file, 1200, ScanLook.ORIGINAL, page.turn)?.asImageBitmap() }
    }
    val colors = MaterialTheme.colorScheme
    var held by remember { mutableStateOf<Int?>(null) } // the corner under the finger
    val scope = rememberCoroutineScope()
    // An ordinary full screen, not a dialog window, so the buttons stay above the system bar.
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                picture?.let { image ->
                    Box(Modifier.aspectRatio(image.width.toFloat() / image.height)) {
                        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(
                            Modifier.fillMaxSize().pointerInput(page) {
                                var corner = 0
                                detectDragGestures(
                                    onDragEnd = { held = null },
                                    onDragCancel = { held = null },
                                    onDragStart = { at ->
                                        corner = (0..3).minBy { i ->
                                            val (x, y) = Crop.turned(crop.x(i), crop.y(i), page.turn)
                                            (Offset(x * size.width, y * size.height) - at).getDistanceSquared()
                                        }
                                        held = corner
                                    },
                                ) { change, amount ->
                                    change.consume()
                                    val (x, y) = Crop.turned(crop.x(corner), crop.y(corner), page.turn)
                                    val (nx, ny) = Crop.turned(
                                        (x + amount.x / size.width).coerceIn(0f, 1f),
                                        (y + amount.y / size.height).coerceIn(0f, 1f),
                                        -page.turn,
                                    )
                                    crop = crop.moved(corner, nx, ny)
                                }
                            },
                        ) {
                            val points = (0..3).map { i ->
                                val (x, y) = Crop.turned(crop.x(i), crop.y(i), page.turn)
                                Offset(x * size.width, y * size.height)
                            }
                            points.indices.forEach { drawLine(colors.primary, points[it], points[(it + 1) % 4], 2.dp.toPx()) }
                            points.forEach {
                                drawCircle(colors.primary, 12.dp.toPx(), it)
                                drawCircle(colors.onPrimary, 5.dp.toPx(), it)
                            }
                            held?.let { corner ->
                                val spot = points[corner]
                                val radius = minOf(60.dp.toPx(), size.minDimension / 3)
                                // In the top corner on the other side from the finger.
                                val middle = Offset(if (spot.x < size.width / 2) size.width - radius else radius, radius)
                                val round = Path().apply { addOval(Rect(middle, radius)) }
                                val closer = 3f
                                clipPath(round) {
                                    drawRect(Color.Black, Offset(middle.x - radius, middle.y - radius), Size(radius * 2, radius * 2))
                                    drawImage(
                                        image,
                                        dstOffset = IntOffset((middle.x - spot.x * closer).roundToInt(), (middle.y - spot.y * closer).roundToInt()),
                                        dstSize = IntSize((size.width * closer).roundToInt(), (size.height * closer).roundToInt()),
                                    )
                                    // The two edges that meet here, so they can be laid along the paper's own.
                                    for (other in listOf((corner + 1) % 4, (corner + 3) % 4)) {
                                        drawLine(colors.primary, middle, middle + (points[other] - spot) * closer, 1.5.dp.toPx())
                                    }
                                }
                                drawCircle(Color.White, radius, middle, style = Stroke(3.dp.toPx()))
                                drawCircle(colors.primary, 4.dp.toPx(), middle, style = Stroke(1.5.dp.toPx()))
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.Center) {
                TextButton({
                    scope.launch { crop = withContext(Dispatchers.IO) { ScanImages.findPage(page.file) } }
                }) { Text(tr("Find the page", "ابحث عن الصفحة")) }
                TextButton({ crop = Crop.WHOLE }) { Text(tr("Whole picture", "الصورة كلها")) }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                TextButton(close) { Text(tr("Cancel", "إلغاء")) }
                Button({ done(crop) }) { Text(tr("Done", "تم")) }
            }
        }
    }
}

/**
 * One page as it will be saved. Pinch or double tap to come close and check that the writing can be
 * read; drag to move about while close.
 */
@Composable
private fun Looking(page: ScanPage, look: ScanLook) {
    val picture by produceState<Pair<ScanPage, ImageBitmap?>?>(null, page, look) {
        value = page to withContext(Dispatchers.IO) {
            ScanImages.load(page.file, SCAN_SIDE, look, page.turn, page.crop)?.asImageBitmap()
        }
    }
    val soft by produceState(false, page.file, page.crop) {
        value = withContext(Dispatchers.IO) { ScanImages.isBlurred(page.file, page.crop) }
    }
    var zoom by remember(page) { mutableFloatStateOf(1f) }
    var moved by remember(page) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun keep(to: Offset, at: Float) = Offset(
        to.x.coerceIn(-size.width * (at - 1) / 2, size.width * (at - 1) / 2),
        to.y.coerceIn(-size.height * (at - 1) / 2, size.height * (at - 1) / 2),
    )
    val name = tr("Scan preview", "معاينة المسح")
    Box(
        Modifier.fillMaxSize().onSizeChanged { size = it }.semantics { contentDescription = name }
            .pointerInput(page) {
                detectTapGestures(onDoubleTap = { at ->
                    if (zoom > 1f) {
                        zoom = 1f
                        moved = Offset.Zero
                    } else {
                        // Comes close to the spot that was tapped.
                        zoom = 3f
                        moved = keep((Offset(size.width / 2f, size.height / 2f) - at) * 2f, 3f)
                    }
                })
            }
            .pointerInput(page) {
                detectTransformGestures { centre, pan, pinch, _ ->
                    val next = (zoom * pinch).coerceIn(1f, 8f)
                    val from = centre - Offset(size.width / 2f, size.height / 2f)
                    moved = keep((moved - from) * (next / zoom) + from + pan, next)
                    zoom = next
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        picture?.takeIf { it.first.file == page.file }?.second?.let {
            Image(
                it, null,
                Modifier.fillMaxSize().padding(12.dp).graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = moved.x
                    translationY = moved.y
                },
                contentScale = ContentScale.Fit, filterQuality = FilterQuality.High,
            )
        }
        if (picture?.first != page) CircularProgressIndicator()
        val colors = MaterialTheme.colorScheme
        Text(
            when {
                zoom > 1f -> "×" + (zoom * 10).roundToInt() / 10f
                soft -> tr("This page looks blurred. Zoom in, or take it again.", "تبدو هذه الصفحة غير واضحة. كبّرها أو التقطها من جديد.")
                else -> tr("Pinch or double tap to check it can be read", "قرّب بإصبعين أو انقر مرتين للتأكد من وضوحها")
            },
            Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(12.dp))
                .background(colors.background.copy(alpha = 0.85f)).padding(horizontal = 12.dp, vertical = 4.dp),
            fontSize = 12.sp, color = if (soft && zoom == 1f) colors.error else colors.onSurface, textAlign = TextAlign.Center,
        )
    }
}

/** Looking over the scanned pages before they become a PDF. */
@Composable
fun ScanScreen(model: AppViewModel, draft: ScanDraft) {
    var at by remember { mutableIntStateOf(0) }
    val index = at.coerceIn(0, maxOf(0, draft.pages.lastIndex))
    var leaving by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf(false) }
    val more = rememberScanner(model)
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) {
        draft.retake = null
        model.scanned(it)
    }
    val colors = MaterialTheme.colorScheme
    BackHandler { leaving = true }

    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { leaving = true }) { Icon(InkIcons.Close, tr("Discard scan", "تجاهل المسح")) }
                Text(
                    tr("Page ", "صفحة ") + "${index + 1} / ${draft.pages.size}",
                    Modifier.weight(1f), fontSize = 16.sp,
                )
                Button(onClick = { model.saveScan() }, Modifier.padding(end = 12.dp)) { Text(tr("Save PDF", "حفظ PDF")) }
            }

            val page = draft.pages.getOrNull(index)
            Box(Modifier.weight(1f).fillMaxWidth().background(colors.surfaceVariant).clipToBounds(), contentAlignment = Alignment.Center) {
                if (page != null) Looking(page, draft.look)
            }

            LazyRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(draft.pages) { i, item ->
                    val thumb by produceState<ImageBitmap?>(null, item) {
                        value = withContext(Dispatchers.IO) { ScanImages.load(item.file, 200, ScanLook.ORIGINAL, item.turn, item.crop)?.asImageBitmap() }
                    }
                    val name = tr("Scanned page ", "الصفحة الممسوحة ") + (i + 1)
                    Box(
                        Modifier.width(56.dp).aspectRatio(0.75f).clip(RoundedCornerShape(6.dp))
                            .border(2.dp, if (i == index) colors.primary else colors.outlineVariant, RoundedCornerShape(6.dp))
                            .clickable { at = i }.semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) { thumb?.let { Image(it, null, Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit) } }
                }
            }

            @Composable
            fun action(icon: ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) {
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled, onClick = click).padding(horizontal = 2.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val tint = colors.onSurface.copy(alpha = if (enabled) 1f else 0.3f)
                    Icon(icon, null, Modifier.size(22.dp), tint)
                    Text(label, fontSize = 11.sp, color = tint)
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                action(InkIcons.Camera, tr("Add", "إضافة")) { draft.retake = null; more() }
                action(InkIcons.Upload, tr("Photos", "الصور")) {
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                action(InkIcons.Redo, tr("Retake", "إعادة"), page != null) { draft.retake = index; more() }
                action(InkIcons.Crop, tr("Crop", "قص"), page != null) { cropping = true }
                action(InkIcons.Rotate, tr("Rotate", "تدوير"), page != null) { draft.turn(index) }
                action(InkIcons.Left, tr("Earlier", "للأمام"), index > 0) { draft.move(index, index - 1); at = index - 1 }
                action(InkIcons.Right, tr("Later", "للخلف"), index < draft.pages.lastIndex) { draft.move(index, index + 1); at = index + 1 }
                action(InkIcons.Trash, tr("Remove", "حذف"), draft.pages.size > 1) { draft.pages.removeAt(index) }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
                listOf(
                    ScanLook.ORIGINAL to tr("Original", "الأصلي"), ScanLook.MAGIC to tr("Magic colour", "ألوان محسّنة"),
                    ScanLook.GREY to tr("Grey", "رمادي"), ScanLook.BLACK_WHITE to tr("Black and white", "أبيض وأسود"),
                    ScanLook.LIGHTEN to tr("Lighten", "تفتيح"),
                ).forEach { (look, label) ->
                    FilterChip(draft.look == look, { draft.look = look; model.settings.scanLook = look.name }, { Text(label) })
                }
            }

            @Composable
            fun option(label: String, on: Boolean, change: (Boolean) -> Unit) = Row(
                Modifier.fillMaxWidth().clickable { change(!on) }.padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), fontSize = 13.sp)
                Switch(on, change)
            }
            option(tr("ID card: two sides on one page", "بطاقة هوية: الوجهان في صفحة واحدة"), draft.cards) { draft.cards = it }
            OutlinedTextField(
                draft.name, { draft.name = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true, label = { Text(tr("Name", "الاسم")) },
            )
        }
    }

    val cut = draft.pages.getOrNull(index)
    if (cropping && cut != null) {
        CropDialog(cut, { cropping = false }) { draft.pages[index] = cut.copy(crop = it); cropping = false }
    }

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(tr("Discard this scan?", "تجاهل هذا المسح؟")) },
            text = { Text(tr("The pictures are not saved yet.", "الصور لم تُحفظ بعد.")) },
            confirmButton = { TextButton({ leaving = false; model.dropScan() }) { Text(tr("Discard", "تجاهل")) } },
            dismissButton = { TextButton({ leaving = false }) { Text(tr("Keep", "إبقاء")) } },
        )
    }
}
