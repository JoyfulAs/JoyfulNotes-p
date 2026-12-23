package app.inkpdf.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.inkpdf.model.Crop
import java.io.File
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.data.ScanImages
import app.inkpdf.model.ScanLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks where the page comes from: the phone's camera app or a picture already on the phone.
 * The page is then found, cut out and cleaned up by the app itself, with no connection.
 */
@Composable
fun rememberScanner(model: AppViewModel): () -> Unit {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    var shot by rememberSaveable { mutableStateOf("") }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = File(shot)
        if (taken && file.length() > 0) model.scanned(listOf(Uri.fromFile(file)))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { model.scanned(it) }
    val failed = "No camera app could be opened. Choose a photo instead." to
        "تعذر فتح تطبيق الكاميرا. اختر صورة بدلاً من ذلك."
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(tr("Scan a page", "مسح صفحة")) },
            text = { Text(tr("The pictures stay on this phone.", "تبقى الصور على هذا الهاتف.")) },
            confirmButton = {
                TextButton({
                    asking = false
                    runCatching {
                        val file = File(context.cacheDir, "shared/scan-shot.jpg")
                        file.parentFile?.mkdirs()
                        file.delete()
                        shot = file.path
                        camera.launch(FileProvider.getUriForFile(context, context.packageName + ".shared", file))
                    }.onFailure { model.message = failed }
                }) { Text(tr("Camera", "الكاميرا")) }
            },
            dismissButton = {
                TextButton({
                    asking = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(tr("Photos", "الصور")) }
            },
        )
    }
    return { asking = true }
}

/** Dragging the four corners onto the edges of the page. */
@Composable
private fun CropDialog(page: ScanPage, close: () -> Unit, done: (Crop) -> Unit) {
    var crop by remember { mutableStateOf(page.crop) }
    val picture by produceState<ImageBitmap?>(null, page) {
        value = withContext(Dispatchers.IO) { ScanImages.load(page.file, 1200, ScanLook.ORIGINAL, page.turn)?.asImageBitmap() }
    }
    val colors = MaterialTheme.colorScheme
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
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
                                        onDragStart = { at ->
                                            corner = (0..3).minBy { i ->
                                                val (x, y) = Crop.turned(crop.x(i), crop.y(i), page.turn)
                                                (Offset(x * size.width, y * size.height) - at).getDistanceSquared()
                                            }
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
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceBetween) {
                    TextButton(close) { Text(tr("Cancel", "إلغاء")) }
                    TextButton({ crop = Crop.WHOLE }) { Text(tr("Whole picture", "الصورة كلها")) }
                    Button({ done(crop) }) { Text(tr("Done", "تم")) }
                }
            }
        }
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
            Box(Modifier.weight(1f).fillMaxWidth().background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
                if (page != null) {
                    val picture by produceState<ImageBitmap?>(null, page, draft.look) {
                        value = withContext(Dispatchers.IO) {
                            ScanImages.load(page.file, 1200, draft.look, page.turn, page.crop)?.asImageBitmap()
                        }
                    }
                    picture?.let { Image(it, null, Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit) }
                }
            }

            LazyRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(draft.pages) { i, item ->
                    val thumb by produceState<ImageBitmap?>(null, item) {
                        value = withContext(Dispatchers.IO) { ScanImages.load(item.file, 200, ScanLook.ORIGINAL, item.turn, item.crop)?.asImageBitmap() }
                    }
                    val name = tr("Scanned page ", "الصفحة الممسوحة ") + (i + 1)
                    Box(
                        Modifier.width(56.dp).aspectRatio(0.75f).clip(RoundedCornerShape(6.dp))
                            .border(2.dp, if (i == index) colors.primary else colors.outline, RoundedCornerShape(6.dp))
                            .clickable { at = i }.semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) { thumb?.let { Image(it, null, Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit) } }
                }
            }

            @Composable
            fun action(icon: ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) {
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled, onClick = click).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val tint = colors.onSurface.copy(alpha = if (enabled) 1f else 0.3f)
                    Icon(icon, null, Modifier.size(22.dp), tint)
                    Text(label, fontSize = 11.sp, color = tint)
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                action(InkIcons.Camera, tr("Add", "إضافة")) { more() }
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
                ).forEach { (look, label) -> FilterChip(draft.look == look, { draft.look = look }, { Text(label) }) }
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
