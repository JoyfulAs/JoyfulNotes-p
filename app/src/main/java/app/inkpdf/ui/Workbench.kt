package app.inkpdf.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import android.net.Uri
import kotlinx.coroutines.NonCancellable
import app.inkpdf.pdf.PasswordRequired
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.Bench
import app.inkpdf.pdf.PdfDoc
import app.inkpdf.pdf.PdfTools
import app.inkpdf.pdf.Priority
import app.inkpdf.pdf.decodeUpright
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The open file, or null while it opens or when it is locked and the password is not known. */
@Composable
private fun openPdf(model: AppViewModel, file: File, password: String?): PdfDoc? {
    val context = LocalContext.current
    val doc by produceState<PdfDoc?>(null, file, password) {
        val opened = withContext(Dispatchers.IO) { runCatching { PdfDoc.open(context, file, password) }.getOrNull() }
        value = opened
        awaitDispose {
            value = null
            opened?.let(model::closeDoc)
        }
    }
    return doc
}

/**
 * A PDF being changed: what it is, what has been done to it, what else can be done, and saving.
 * Any number of changes, looked at first, saved once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Workbench(model: AppViewModel) {
    val bench = model.bench ?: return
    val colors = MaterialTheme.colorScheme
    val doc = openPdf(model, bench.current, bench.password)
    var asking by remember { mutableStateOf<PdfTool?>(null) }
    var looking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<File?>(null) }
    var picking by remember { mutableStateOf<PdfTool?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val pictures = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            picture = withContext(Dispatchers.IO) { runCatching { model.fetch(uri) }.getOrNull() }
        }
    }
    val others = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) model.benchMerge = listOf(bench.source) + it
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.benchSave(it)
    }

    fun start(tool: PdfTool) {
        when (tool) {
            PdfTool.ADD_IMAGE -> pictures.launch(arrayOf("image/*"))
            PdfTool.MERGE -> others.launch(arrayOf("application/pdf"))
            PdfTool.REMOVE_PAGES, PdfTool.EXTRACT_PAGES, PdfTool.ROTATE -> picking = tool
            else -> asking = tool
        }
    }
    // The tool tapped on the way in asks its question straight away.
    LaunchedEffect(model.benchAsk) {
        val tool = model.benchAsk ?: return@LaunchedEffect
        model.benchAsk = null
        when {
            tool == PdfTool.MERGE && model.benchMerge.size > 1 -> Unit // its files are listed already
            bench.shut && tool != PdfTool.UNLOCK -> asking = PdfTool.UNLOCK
            else -> start(tool)
        }
    }
    val leave = { if (bench.steps.isEmpty()) model.benchClose() else leaving = true }
    BackHandler(enabled = !model.busy, onBack = leave)

    // A page over this one takes its place, so nothing underneath can be reached through it.
    val merging = model.benchMerge.size > 1 && !bench.shut
    val covered = asking == PdfTool.COMPRESS || merging || (doc != null && (looking || picture != null || picking != null))
    if (!covered) Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = leave) { Icon(InkIcons.Back, tr("Back", "رجوع")) }
                Column(Modifier.weight(1f)) {
                    Text(tr("PDF tools", "أدوات PDF"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(bench.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = colors.onSurfaceVariant)
                }
            }
            Column(
                Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                // The file as it is now.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceVariant).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val cover by produceState<ImageBitmap?>(null, doc) { value = doc?.render(0, 240, Priority.VISIBLE)?.asImageBitmap() }
                    Box(
                        Modifier.width(76.dp).height(100.dp).clip(RoundedCornerShape(8.dp)).background(Color.White),
                        Alignment.Center,
                    ) {
                        val image = cover
                        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        else if (bench.shut) Icon(InkIcons.Lock, null, tint = Color.Gray)
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp), Arrangement.spacedBy(6.dp)) {
                        val size = remember(bench.current) { megabytes(bench.current.length()) }
                        val pages = doc?.pageCount
                        Text(
                            if (pages == null) size else tr("$pages ${if (pages == 1) "page" else "pages"} · $size", "$pages صفحة · $size"),
                            fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        )
                        OutlinedButton({ looking = true }, enabled = doc != null) { Text(tr("Preview", "معاينة")) }
                    }
                }
                if (bench.steps.isNotEmpty()) {
                    Text(tr("Changes", "التغييرات"), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    bench.steps.forEachIndexed { i, step ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(colors.primary), Alignment.Center) {
                                Text("${i + 1}", color = colors.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(tr(step.label.first, step.label.second), Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = 14.sp)
                            if (i == bench.steps.lastIndex) TextButton({ model.benchUndo() }) { Text(tr("Undo", "تراجع")) }
                        }
                    }
                }
                Text(
                    if (bench.shut) tr("This file is locked. Unlock it to change it.", "الملف مقفل. افتح القفل لتغييره.")
                    else tr("Add a change", "أضف تغييراً"),
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                )
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 3,
                ) {
                    listOf(
                        Change(PdfTool.ADD_IMAGE, InkIcons.Picture, tr("Add image", "إضافة صورة")),
                        Change(PdfTool.COMPRESS, InkIcons.Compress, tr("Compress", "ضغط")),
                        Change(PdfTool.ROTATE, InkIcons.Rotate, tr("Rotate", "تدوير")),
                        Change(PdfTool.MERGE, InkIcons.Add, tr("Add PDF", "إضافة PDF")),
                        Change(PdfTool.REMOVE_PAGES, InkIcons.Trash, tr("Remove pages", "حذف صفحات")),
                        Change(PdfTool.EXTRACT_PAGES, InkIcons.Upload, tr("Keep pages", "إبقاء صفحات")),
                        Change(PdfTool.PROTECT, InkIcons.Lock, tr("Lock", "قفل")),
                        Change(PdfTool.UNLOCK, InkIcons.Unlock, tr("Unlock", "فتح القفل")),
                    ).forEach { change ->
                        val on = !model.busy && if (change.tool == PdfTool.UNLOCK) bench.shut else !bench.shut
                        val ink = colors.onSurface.copy(alpha = if (on) 1f else 0.35f)
                        Column(
                            Modifier.weight(1f).heightIn(min = 84.dp).clip(RoundedCornerShape(16.dp))
                                .background(colors.surfaceVariant.copy(alpha = if (on) 1f else 0.5f))
                                .clickable(enabled = on) { start(change.tool) }.padding(8.dp),
                            Arrangement.Center, Alignment.CenterHorizontally,
                        ) {
                            Icon(change.icon, null, Modifier.size(26.dp), if (on) colors.primary else ink)
                            Text(change.name, Modifier.padding(top = 6.dp), color = ink, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                    // Keeps the last row's tiles the same width as the rest.
                    Box(Modifier.weight(1f))
                }
            }
            Button(
                { saving = true },
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(16.dp).heightIn(min = 54.dp),
                enabled = bench.steps.isNotEmpty() && !model.busy,
            ) { Text(tr("Save", "حفظ"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        }
    }

    if (saving) SaveChoice(bench, { saving = false }, {
        saving = false
        saver.launch(bench.name.replace(Regex("(?i)\\.pdf$"), "") + " (edited).pdf")
    }) {
        saving = false
        model.benchReplace()
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(tr("Leave without saving?", "الخروج دون حفظ؟")) },
        text = { Text(tr("The changes will be lost. The file stays as it was.", "ستضيع التغييرات. يبقى الملف كما كان.")) },
        confirmButton = { TextButton({ leaving = false; model.benchClose() }) { Text(tr("Leave", "خروج")) } },
        dismissButton = { TextButton({ leaving = false }) { Text(tr("Stay", "البقاء")) } },
    )
    asking?.let { Question(model, bench, it) { asking = null } }
    if (merging) MergePreview(model, bench, doc)
    if (looking && doc != null) {
        var zoomed by remember { mutableStateOf(false) }
        CompressPage(tr("Preview", "معاينة"), bench.name, { looking = false }) {
            Preview(doc, zoomed, Modifier.weight(1f).fillMaxWidth()) { zoomed = !zoomed }
            Button({ looking = false }, Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp)) {
                Text(tr("Back to the changes", "العودة إلى التغييرات"))
            }
        }
    }
    val pages = picking
    if (pages != null && doc != null) PickPages(model, bench, doc, pages) { picking = null }
    val chosen = picture
    if (chosen != null && doc != null) PlaceImage(model, doc, chosen) { picture = null }
}

private class Change(val tool: PdfTool, val icon: ImageVector, val name: String)

/** A new file beside the old one, or the old one's place, asked about once more as it cannot be undone. */
@Composable
private fun SaveChoice(bench: Bench, dismiss: () -> Unit, asNew: () -> Unit, replace: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (sure) tr("Replace the old file?", "استبدال الملف القديم؟") else tr("Save", "حفظ")) },
        text = {
            if (sure) Text(
                tr(
                    "“${bench.name}” will be replaced by the changed one, under the same name. The old one is deleted and cannot be brought back.",
                    "سيحل الملف المعدل محل «${bench.name}» بالاسم نفسه. يُحذف القديم ولا يمكن استرجاعه.",
                )
            ) else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Button(asNew, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(tr("Save as a new file", "حفظ كملف جديد")) }
                FilledTonalButton({ sure = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(tr("Same name, delete the old one", "بالاسم نفسه وحذف القديم"), textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = { if (sure) TextButton(replace) { Text(tr("Replace", "استبدال")) } },
        dismissButton = { TextButton(dismiss) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/** What a change needs to know before it is made. */
@Composable
private fun Question(model: AppViewModel, bench: Bench, tool: PdfTool, dismiss: () -> Unit) {
    if (tool == PdfTool.COMPRESS) {
        CompressPage(tr("Compress PDF", "ضغط PDF"), bench.name, dismiss) {
            Levels(bench.current.length(), null) { level ->
                dismiss()
                model.benchApply("Compressed" to "مضغوط") { input, out, progress -> PdfTools.compress(input, out, level, progress) }
            }
        }
        return
    }
    var text by remember(tool) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr(tool.english, tool.arabic)) },
        text = {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr("Password", "كلمة المرور")) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        },
        confirmButton = {
            TextButton(
                enabled = tool == PdfTool.UNLOCK || text.isNotBlank(),
                onClick = {
                    dismiss()
                    val typed = text
                    when (tool) {
                        PdfTool.PROTECT -> model.benchApply("Locked with a password" to "مقفل بكلمة مرور", password = typed) { input, out, _ ->
                            PdfTools.protect(input, typed, out)
                        }
                        PdfTool.UNLOCK -> model.benchApply("Unlocked" to "فُتح القفل") { input, out, _ -> PdfTools.unlock(input, typed, out) }
                        else -> Unit
                    }
                },
            ) { Text(tr("Apply", "تطبيق")) }
        },
        dismissButton = { TextButton(dismiss) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/**
 * Every page as a picture, to choose which to delete or keep, or to turn each the way it should be,
 * with the button that does it underneath. Nothing happens until that button.
 */
@Composable
private fun PickPages(model: AppViewModel, bench: Bench, doc: PdfDoc, tool: PdfTool, done: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rotating = tool == PdfTool.ROTATE
    val deleting = tool == PdfTool.REMOVE_PAGES
    var picked by remember(doc) { mutableStateOf(emptySet<Int>()) }
    var turns by remember(doc) { mutableStateOf(emptyMap<Int, Int>()) }
    fun turn(page: Int) {
        val to = ((turns[page] ?: 0) + 90) % 360
        turns = if (to == 0) turns - page else turns + (page to to)
    }
    val red = Color(0xFFD32F2F)

    CompressPage(tr(tool.english, tool.arabic), bench.name, done) {
        Text(
            when {
                rotating -> tr("Tap a page to turn it.", "اضغط على صفحة لتدويرها.")
                deleting -> tr("Tap the pages to delete.", "اضغط على الصفحات التي تريد حذفها.")
                else -> tr("Tap the pages to keep.", "اضغط على الصفحات التي تريد إبقاءها.")
            },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(doc.pageCount) { i ->
                val on = if (rotating) i in turns else i in picked
                val mark = if (deleting) red else colors.primary
                val label = tr("Page ${i + 1}", "صفحة ${i + 1}")
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (on) mark.copy(alpha = 0.14f) else colors.surfaceVariant)
                        .border(2.dp, if (on) mark else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable {
                            if (rotating) turn(i) else picked = if (i in picked) picked - i else picked + i
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = label
                            selected = on
                        }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) {
                        PageThumb(doc, i, Modifier.graphicsLayer { rotationZ = (turns[i] ?: 0).toFloat() })
                        if (on && !rotating) Box(
                            Modifier.align(Alignment.TopEnd).size(26.dp).clip(RoundedCornerShape(13.dp)).background(mark),
                            Alignment.Center,
                        ) { Icon(if (deleting) InkIcons.Trash else InkIcons.Check, null, Modifier.size(16.dp), tint = Color.White) }
                    }
                    Text("${i + 1}", Modifier.padding(top = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (rotating) TextButton(
            { repeat(doc.pageCount) { turn(it) } }, Modifier.align(Alignment.CenterHorizontally),
        ) { Text(tr("Turn all", "تدوير الكل")) }
        val count = if (rotating) turns.size else picked.size
        Button(
            {
                done()
                if (rotating) {
                    val chosen = turns
                    model.benchApply(
                        (if (count == 1) "Turned 1 page" else "Turned $count pages") to "تدوير الصفحات: $count",
                    ) { input, out, _ -> PdfTools.rotate(input, chosen, out) }
                } else {
                    val list = picked.sorted().joinToString(",") { "${it + 1}" }
                    val words = if (count == 1) "1 page" else "$count pages"
                    if (deleting) model.benchApply("Deleted $words" to "حذف الصفحات: $count") { input, out, _ ->
                        PdfTools.removePages(input, list, out)
                    } else model.benchApply("Kept only $words" to "إبقاء الصفحات: $count") { input, out, _ ->
                        PdfTools.extractPages(input, list, out)
                    }
                }
            },
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 54.dp),
            // At least one page has to be left.
            enabled = count > 0 && !(deleting && count == doc.pageCount),
            colors = if (deleting) ButtonDefaults.buttonColors(containerColor = red, contentColor = Color.White)
            else ButtonDefaults.buttonColors(),
        ) {
            Text(
                when {
                    rotating -> tr("Save the turns ($count)", "تطبيق التدوير ($count)")
                    deleting -> tr("Delete pages ($count)", "حذف الصفحات ($count)")
                    else -> tr("Keep pages ($count)", "إبقاء الصفحات ($count)")
                },
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** One page, small, keeping its shape inside whatever square it is given. */
@Composable
private fun PageThumb(doc: PdfDoc, page: Int, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, doc, page) {
        value = doc.render(page, 240, Priority.VISIBLE)?.asImageBitmap()
    }
    val tall = doc.aspects[page]
    Box(
        modifier.then(if (tall >= 1f) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
            .aspectRatio(1f / tall, matchHeightConstraintsFirst = tall >= 1f).background(Color.White),
    ) { image?.let { Image(it, null, Modifier.fillMaxSize()) } }
}

/** A file waiting to be joined: a copy of it and, unless it is locked or unreadable, the open pages. */
private class Joining(val file: File?, val doc: PdfDoc?, val locked: Boolean = false)

/**
 * The joined file before it is made: every page in the order it will have, under the file it comes from.
 * Files are moved or left out here, and nothing is joined until the button.
 */
@Composable
private fun MergePreview(model: AppViewModel, bench: Bench, open: PdfDoc?) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val files = model.benchMerge
    val loaded = remember { mutableStateMapOf<Uri, Joining>() }
    var joining by remember { mutableStateOf(false) }
    var closer by remember { mutableStateOf<Pair<PdfDoc, Int>?>(null) }

    // The file being worked on is already open; the others are copied in and opened one by one.
    LaunchedEffect(Unit) {
        model.benchMerge.filter { it != bench.source }.distinct().forEach { uri ->
            loaded[uri] = withContext(NonCancellable + Dispatchers.IO) {
                val file = runCatching { model.fetch(uri) }.getOrNull()
                if (file == null) Joining(null, null)
                else try {
                    Joining(file, PdfDoc.open(context, file))
                } catch (e: PasswordRequired) {
                    Joining(file, null, locked = true)
                } catch (e: Throwable) {
                    Joining(file, null)
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            loaded.values.forEach {
                it.doc?.let(model::closeDoc)
                if (!joining) it.file?.delete()
            }
        }
    }

    val docs = files.map { if (it == bench.source) open else loaded[it]?.doc }
    val total = docs.sumOf { it?.pageCount ?: 0 }
    val ready = files.size > 1 && docs.all { it != null }
    fun move(at: Int, by: Int) {
        val list = files.toMutableList()
        list.add(at + by, list.removeAt(at))
        model.benchMerge = list
    }
    fun join() {
        val chosen = files
        val copies = loaded.mapValues { it.value.file }
        joining = true
        model.benchMerge = emptyList()
        val added = chosen.size - 1
        model.benchApply("Joined $added more" to "دمج $added ملفات أخرى") { current, out, _ ->
            val inputs = chosen.map { if (it == bench.source) current else copies[it] ?: model.fetch(it) }
            PdfTools.merge(inputs, out)
            inputs.filter { it != current }.forEach { it.delete() }
        }
    }

    CompressPage(tr("Merge preview", "معاينة الدمج"), bench.name, { model.benchMerge = emptyList() }) {
        val big = closer
        if (big != null) {
            BackHandler { closer = null }
            Box(
                Modifier.weight(1f).fillMaxWidth().background(colors.surfaceVariant).clickable { closer = null }.padding(12.dp),
                Alignment.Center,
            ) {
                val image by produceState<ImageBitmap?>(null, big) {
                    value = big.first.render(big.second, 1400, Priority.VISIBLE)?.asImageBitmap()
                }
                image?.let { Image(it, tr("Close the page", "إغلاق الصفحة"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
        } else {
            Text(
                tr("This is how the joined file will look.", "هكذا سيبدو الملف بعد الدمج."),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            LazyVerticalGrid(
                GridCells.Adaptive(96.dp), Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                var before = 0
                files.forEachIndexed { i, uri ->
                    val doc = docs[i]
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val name = if (uri == bench.source) bench.name else remember(uri) { model.nameOf(uri) }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.primaryContainer)
                                .padding(start = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(
                                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = colors.onPrimaryContainer, fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    when {
                                        doc != null -> tr(
                                            if (doc.pageCount == 1) "1 page" else "${doc.pageCount} pages",
                                            "${doc.pageCount} صفحة",
                                        )
                                        loaded[uri]?.locked == true -> tr("Locked: unlock it first, or leave it out", "مقفل: افتح قفله أولاً أو استبعده")
                                        loaded[uri] != null -> tr("Cannot be read: leave it out", "تعذرت قراءته: استبعده")
                                        else -> tr("Opening…", "جارٍ الفتح…")
                                    },
                                    color = colors.onPrimaryContainer, fontSize = 13.sp,
                                )
                            }
                            IconButton({ move(i, -1) }, enabled = i > 0) { Icon(InkIcons.Up, tr("Move up", "تحريك لأعلى")) }
                            IconButton({ move(i, 1) }, enabled = i < files.lastIndex) { Icon(InkIcons.Down, tr("Move down", "تحريك لأسفل")) }
                            // The file being worked on stays, and there is nothing to join with fewer than two.
                            if (uri != bench.source && files.size > 2) IconButton({
                                model.benchMerge = files.toMutableList().apply { removeAt(i) }
                            }) { Icon(InkIcons.Close, tr("Leave this file out", "استبعاد هذا الملف")) }
                        }
                    }
                    if (doc != null) {
                        val first = before
                        items(doc.pageCount) { page ->
                            val label = tr("Joined page ${first + page + 1}", "الصفحة ${first + page + 1} بعد الدمج")
                            Column(
                                Modifier.clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant)
                                    .clickable { closer = doc to page }
                                    .semantics(mergeDescendants = true) { contentDescription = label }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) { PageThumb(doc, page) }
                                Text("${first + page + 1}", Modifier.padding(top = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        before += doc.pageCount
                    }
                }
            }
        }
        Button(
            ::join,
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 54.dp),
            enabled = ready && !model.busy,
        ) {
            Text(
                if (ready) tr("Join ($total pages)", "دمج ($total صفحة)") else tr("Join", "دمج"),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Drag the picture to where it goes on a page, and size it; or make it a page and say where it goes. */
@Composable
private fun PlaceImage(model: AppViewModel, doc: PdfDoc, picture: File, done: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, picture) {
        value = withContext(Dispatchers.IO) { runCatching { decodeUpright({ picture.inputStream() }, 1000)?.asImageBitmap() }.getOrNull() }
    }
    var page by remember { mutableStateOf(0) }
    var width by remember { mutableStateOf(0.4f) }
    var x by remember { mutableStateOf(0.3f) }
    var y by remember { mutableStateOf(0.3f) }
    var own by remember { mutableStateOf(false) }
    // Where a page of its own goes: before the page now at this place; 0 makes it the first.
    var slot by remember { mutableStateOf(0) }
    val shape = image?.let { it.height.toFloat() / it.width } ?: 1f
    // In page widths: how tall the page is, and how large the picture can be and still fit.
    val tall = doc.aspects[page]
    val largest = minOf(1f, tall / shape)
    val wide = width.coerceAtMost(largest)
    val left = x.coerceIn(0f, 1f - wide)
    val top = y.coerceIn(0f, (tall - wide * shape).coerceAtLeast(0f))
    val colors = MaterialTheme.colorScheme

    CompressPage(tr("Add image", "إضافة صورة"), tr("Drag it where you want it", "اسحبها إلى حيث تريد"), done) {
        if (own) Arrange(doc, image, slot, Modifier.weight(1f).fillMaxWidth()) { slot = it }
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(colors.surfaceVariant).padding(12.dp), Alignment.Center) {
            val room = minOf(maxWidth, maxHeight / tall)
            val px = with(LocalDensity.current) { room.toPx() }
            val sheet by produceState<ImageBitmap?>(null, doc, page, px) {
                value = doc.render(page, px.toInt().coerceIn(1, 1600), Priority.VISIBLE)?.asImageBitmap()
            }
            // Places on a page are counted from its left in either language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.width(room).aspectRatio(1f / tall).background(Color.White)) {
                    sheet?.let { Image(it, null, Modifier.fillMaxSize()) }
                    val shown = image
                    if (shown != null) {
                        val label = tr("Image on the page", "الصورة على الصفحة")
                        Image(
                            shown, null,
                            Modifier.offset(room * left, room * top).width(room * wide).aspectRatio(1f / shape)
                                .border(2.dp, colors.primary)
                                .semantics { contentDescription = label }
                                .pointerInput(px, page, wide) {
                                    detectDragGestures(
                                        // Start from where it is shown, not from a value left off the page.
                                        onDragStart = {
                                            x = x.coerceIn(0f, 1f - wide)
                                            y = y.coerceIn(0f, (doc.aspects[page] - wide * shape).coerceAtLeast(0f))
                                        },
                                    ) { change, by ->
                                        change.consume()
                                        x = (x + by.x / px).coerceIn(0f, 1f - wide)
                                        y = (y + by.y / px).coerceIn(0f, (doc.aspects[page] - wide * shape).coerceAtLeast(0f))
                                    }
                                },
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            if (!own) Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ page-- }, enabled = page > 0) { Icon(InkIcons.Left, tr("Previous page", "الصفحة السابقة")) }
                Text(tr("Page ${page + 1} of ${doc.pageCount}", "صفحة ${page + 1} من ${doc.pageCount}"))
                IconButton({ page++ }, enabled = page < doc.pageCount - 1) { Icon(InkIcons.Right, tr("Next page", "الصفحة التالية")) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!own, { own = false }, { Text(tr("On this page", "على هذه الصفحة")) })
                // It starts where you are standing, and can be moved from there.
                FilterChip(own, { if (!own) slot = page; own = true }, { Text(tr("As its own page", "كصفحة مستقلة")) })
            }
            if (!own) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Size", "الحجم"), Modifier.padding(end = 10.dp))
                Slider(wide, { width = it }, Modifier.weight(1f), valueRange = minOf(0.08f, largest)..largest)
            }
            Button(
                {
                    val at = if (own) slot else page
                    val (px0, py0, w0) = Triple(left, top, wide)
                    val alone = own
                    done()
                    model.benchApply(
                        if (alone) "Added a picture as page ${at + 1}" to "إضافة صورة كصفحة ${at + 1}"
                        else "Added an image on page ${at + 1}" to "إضافة صورة في صفحة ${at + 1}",
                    ) { input, out, _ ->
                        PdfTools.addImage(input, picture, at, px0, py0, w0, alone, out)
                    }
                },
                Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(min = 52.dp),
                enabled = image != null,
            ) { Text(if (own) tr("Put it here as page ${slot + 1}", "ضعها هنا كصفحة ${slot + 1}") else tr("Add it", "أضفها"), fontSize = 16.sp) }
        }
    }
}

/** The pages in a row with the new picture among them: tap a page to take its place, or step along. */
@Composable
private fun Arrange(doc: PdfDoc, picture: ImageBitmap?, slot: Int, modifier: Modifier, move: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val row = rememberLazyListState()
    LaunchedEffect(slot) { row.animateScrollToItem((slot - 1).coerceAtLeast(0)) }
    Column(
        modifier.background(colors.surfaceVariant),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(tr("It will be page ${slot + 1} of ${doc.pageCount + 1}", "ستكون الصفحة ${slot + 1} من ${doc.pageCount + 1}"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(
            Modifier.fillMaxWidth(), row, contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            items(doc.pageCount + 1) { i ->
                val new = i == slot
                val label = if (new) tr("The new page", "الصفحة الجديدة") else tr("Put it at ${i + 1}", "ضعها في ${i + 1}")
                Column(
                    Modifier.width(112.dp).clip(RoundedCornerShape(12.dp))
                        .border(3.dp, if (new) colors.primary else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable(enabled = !new) { move(i) }
                        .semantics(mergeDescendants = true) { contentDescription = label }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.75f), Alignment.Center) {
                        // Pages after the new one have moved along by one.
                        if (!new) PageThumb(doc, if (i < slot) i else i - 1)
                        else if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                    Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ move(slot - 1) }, enabled = slot > 0) { Text(tr("Move earlier", "قدّمها")) }
            OutlinedButton({ move(slot + 1) }, enabled = slot < doc.pageCount) { Text(tr("Move later", "أخّرها")) }
        }
    }
}
