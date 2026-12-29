package app.inkpdf.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel

enum class PdfTool(
    val english: String, val arabic: String, val icon: ImageVector,
    val input: String = "application/pdf", val several: Boolean = false,
    val output: String = "application/pdf", val suffix: String = "",
) {
    MERGE("Merge PDF", "دمج PDF", InkIcons.Add, several = true, suffix = "merged.pdf"),
    COMPRESS("Compress PDF", "ضغط PDF", InkIcons.FitWidth, suffix = "compressed.pdf"),
    IMAGES_TO_PDF("Images to PDF", "صور إلى PDF", InkIcons.File, input = "image/*", several = true, suffix = "images.pdf"),
    PDF_TO_IMAGES("PDF to Images", "PDF إلى صور", InkIcons.Grid, output = "application/zip", suffix = "pages.zip"),
    EXTRACT_IMAGES("Extract PDF images", "استخراج صور PDF", InkIcons.Export, output = "application/zip", suffix = "pictures.zip"),
    PROTECT("Protect PDF", "حماية PDF", InkIcons.Lock, suffix = "protected.pdf"),
    UNLOCK("Unlock PDF", "فتح قفل PDF", InkIcons.Unlock, suffix = "unlocked.pdf"),
    ROTATE("Rotate PDF pages", "تدوير صفحات PDF", InkIcons.Redo),
    REMOVE_PAGES("Remove PDF pages", "حذف صفحات PDF", InkIcons.Close, suffix = "pages-removed.pdf"),
    EXTRACT_PAGES("Extract PDF pages", "استخراج صفحات PDF", InkIcons.Upload, suffix = "extracted.pdf"),
    REARRANGE("Rearrange PDF pages", "ترتيب صفحات PDF", InkIcons.Pages);

    /** These open the file in the reader, where the feature already lives. */
    val inReader get() = suffix.isEmpty()
}

@Composable
fun ToolsScreen(model: AppViewModel) {
    // Each tool first shows the app's own file list; the system picker is the way out to cloud storage.
    var picking by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !picking) { model.closeTools() }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) {
            picking = false
            model.toolPicked(listOf(it))
        }
    }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) {
            picking = false
            model.toolPicked(it)
        }
    }
    val chosen = model.tool
    val scan = rememberScanner(model)
    if (picking && chosen != null) {
        val elsewhere = { if (chosen.several) many.launch(arrayOf(chosen.input)) else one.launch(arrayOf(chosen.input)) }
        if (chosen == PdfTool.IMAGES_TO_PDF) {
            // Pictures are chosen from a grid of the phone's photos, like a gallery.
            PhotoPicker(
                back = { picking = false },
                elsewhere = elsewhere,
                choose = {
                    picking = false
                    model.toolPicked(it)
                },
            )
        } else {
            DeviceFiles(
                model,
                back = { picking = false },
                elsewhere = elsewhere,
                extensions = setOf("pdf"),
                several = chosen.several,
                title = tr(chosen.english, chosen.arabic),
                choose = {
                    picking = false
                    model.toolPicked(it)
                },
            )
        }
        ToolOptions(model)
        ToolSaver(model)
        return
    }
    if (chosen == PdfTool.IMAGES_TO_PDF && model.imagePages.isNotEmpty()) {
        // Pictures are laid out as pages here, and nothing is made until "Create PDF".
        ImagesToPdfScreen(model, addMore = { picking = true })
        ToolSaver(model)
        return
    }
    // Compress has pages of its own, the same ones as "Compress file" in the reader.
    if (chosen == PdfTool.COMPRESS && (model.toolInputs.isNotEmpty() || model.toolResult?.compare != null)) {
        CompressTool(model)
        return
    }
    // Tiles are about 150 dp wide: two across on a phone, five or six on a tablet, never one thin row.
    Centered(BROWSE_WIDTH, Modifier.safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { model.closeTools() }) { Icon(InkIcons.Back, tr("Back", "رجوع")) }
                Text(tr("PDF tools", "أدوات PDF"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Scanning starts from the camera, not from a file, so it has its own tile.
                item {
                    ToolTile(InkIcons.Camera, tr("Scan to PDF", "مسح إلى PDF"), !model.busy) { scan() }
                }
                items(PdfTool.entries) { tool ->
                    ToolTile(tool.icon, tr(tool.english, tool.arabic), !model.busy) {
                        model.tool = tool
                        picking = true
                    }
                }
            }
        }
    }
    ToolOptions(model)
    ToolSaver(model)
}

@Composable
private fun ToolTile(icon: ImageVector, label: String, enabled: Boolean, click: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    // Presses in quickly and springs back: 4% smaller, 120 ms, ease-out.
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(120), label = "tile")
    Column(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .heightIn(min = 124.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(interactionSource = touch, indication = LocalIndication.current, enabled = enabled, onClick = click)
            .padding(12.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(36.dp), MaterialTheme.colorScheme.primary)
        Text(label, Modifier.padding(top = 10.dp), fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
    }
}

/** Asks for whatever the chosen tool needs besides its files. */
@Composable
private fun ToolOptions(model: AppViewModel) {
    val tool = model.tool ?: return
    val inputs = model.toolInputs
    if (inputs.isEmpty() || model.busy || tool == PdfTool.COMPRESS) return
    var text by remember(tool, inputs) { mutableStateOf("") }
    val pages = tool == PdfTool.REMOVE_PAGES || tool == PdfTool.EXTRACT_PAGES
    val password = tool == PdfTool.PROTECT || tool == PdfTool.UNLOCK
    AlertDialog(
        onDismissRequest = { model.toolInputs = emptyList() },
        title = { Text(tr(tool.english, tool.arabic)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (tool.several && inputs.isNotEmpty()) {
                    Text(
                        tr("File order", "ترتيب الملفات"),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        tr(
                            "Files are combined from top to bottom. Use the arrows to reorder them.",
                            "سيتم دمج الملفات من الأعلى إلى الأسفل. استخدم الأسهم لتغيير ترتيبها.",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                inputs.forEachIndexed { index, uri ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}",
                            Modifier.padding(end = 8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(model.nameOf(uri), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (tool.several && inputs.size > 1) {
                            IconButton(onClick = { model.moveInput(index, -1) }, enabled = index > 0) {
                                Icon(InkIcons.Up, tr("Move up", "تحريك لأعلى"))
                            }
                            IconButton(onClick = { model.moveInput(index, 1) }, enabled = index < inputs.lastIndex) {
                                Icon(InkIcons.Down, tr("Move down", "تحريك لأسفل"))
                            }
                            IconButton(onClick = {
                                model.toolInputs = inputs.filterIndexed { fileIndex, _ -> fileIndex != index }
                            }) {
                                Icon(InkIcons.Close, tr("Remove file", "إزالة الملف"))
                            }
                        }
                    }
                }
                if (tool == PdfTool.MERGE && inputs.size < 2) {
                    Text(tr("Choose at least two PDFs.", "اختر ملفين على الأقل."),
                        color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                if (pages) {
                    OutlinedTextField(
                        text, { text = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
                        label = { Text(tr("Pages, for example 1-3, 5", "الصفحات، مثلاً 1-3, 5")) },
                    )
                }
                if (password) {
                    OutlinedTextField(
                        text, { text = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
                        label = { Text(tr("Password", "كلمة المرور")) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { model.runTool(text) },
                enabled = when {
                    tool == PdfTool.MERGE -> inputs.size >= 2
                    pages -> text.isNotBlank()
                    tool == PdfTool.PROTECT -> text.isNotEmpty()
                    else -> true
                },
            ) { Text(tr("Continue", "متابعة")) }
        },
        dismissButton = { TextButton(onClick = { model.toolInputs = emptyList() }) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/** Choosing how hard, waiting, and the preview of what came out. */
@Composable
private fun CompressTool(model: AppViewModel) {
    val result = model.toolResult?.takeIf { it.compare != null }
    val uri = model.toolInputs.firstOrNull()
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        // Backing out of "where to save" returns to the preview instead of throwing the file away.
        if (it != null) model.saveToolResult(it)
    }
    val name = result?.name ?: uri?.let { remember(it) { model.nameOf(it) } }.orEmpty()
    val close: () -> Unit = {
        model.toolInputs = emptyList()
        if (result != null) model.saveToolResult(null)
    }
    CompressPage(tr("Compress PDF", "ضغط PDF"), name, { if (!model.busy) close() }) {
        val compare = result?.compare
        when {
            model.busy -> Waiting(model.progress ?: 0f, null)
            result != null && compare != null -> {
                Compared(result.before, result.after, compare.first, compare.second)
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
                ) {
                    val pictured = result.report?.pagesAsPictures ?: 0
                    if (pictured > 0) {
                        Explain(
                            tr(
                                "Some pages became pictures, so their text can no longer be selected.",
                                "تحولت بعض الصفحات إلى صور، فلا يمكن تحديد نصها.",
                            ),
                        )
                    }
                    Button({ saver.launch(result.name) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(tr("Save compressed PDF", "حفظ الملف المضغوط"), fontSize = 16.sp)
                    }
                    TextButton(close) { Text(tr("Discard", "تجاهل")) }
                }
            }
            uri != null -> {
                val size = remember(uri) { model.sizeOf(uri) }
                val guess by produceState<Guess>(Guess.Working, uri) { value = Guess.of(model.estimateCompress(uri)) }
                Levels(size, guess, null) { model.runTool(it.name) }
            }
        }
    }
}

/** Once a result is ready, asks where to save it. Compress has its own preview page instead. */
@Composable
private fun ToolSaver(model: AppViewModel) {
    val result = model.toolResult ?: return
    if (result.compare != null) return
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(result.tool.output)) {
        model.saveToolResult(it)
    }
    LaunchedEffect(result) {
        if (!result.asked) {
            result.asked = true
            saver.launch(result.name)
        }
    }
}
