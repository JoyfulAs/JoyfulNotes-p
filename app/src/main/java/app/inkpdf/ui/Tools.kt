package app.inkpdf.ui

import android.text.format.Formatter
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import app.inkpdf.ToolResult
import app.inkpdf.pdf.CompressLevel
import app.inkpdf.pdf.Savings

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
    if (inputs.isEmpty() || model.busy) return
    var text by remember(tool, inputs) { mutableStateOf("") }
    var level by remember(tool, inputs) { mutableStateOf(CompressLevel.RECOMMENDED) }
    val context = LocalContext.current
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
                if (tool == PdfTool.COMPRESS) {
                    val size = remember(inputs) { model.sizeOf(inputs.first()) }
                    if (size != null) {
                        Text(
                            tr("Size now: ", "الحجم الحالي: ") + Formatter.formatFileSize(context, size),
                            Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold,
                        )
                    }
                    CompressLevel.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clickable { level = option }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = level == option, onClick = { level = option })
                            Column(Modifier.padding(start = 4.dp)) {
                                Text(levelName(option))
                                Text(levelHint(option), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        if (level == CompressLevel.MAXIMUM) {
                            tr(
                                "Pages with little picture weight keep their real text. Bookmarks and links are lost.",
                                "الصفحات قليلة الصور تحتفظ بنصها الحقيقي. تضيع الإشارات المرجعية والروابط.",
                            )
                        } else {
                            tr(
                                "Only the pictures get smaller. Text stays sharp and searchable.",
                                "الصور فقط تصبح أصغر. النص يبقى واضحاً وقابلاً للبحث.",
                            )
                        },
                        Modifier.padding(top = 8.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                onClick = { model.runTool(if (tool == PdfTool.COMPRESS) level.name else text) },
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

@Composable
private fun levelName(level: CompressLevel) = when (level) {
    CompressLevel.LIGHT -> tr("Light", "خفيف")
    CompressLevel.RECOMMENDED -> tr("Recommended", "موصى به")
    CompressLevel.SMALLEST -> tr("Smaller", "أصغر")
    CompressLevel.MAXIMUM -> tr("Maximum", "أقصى ضغط")
}

@Composable
private fun levelHint(level: CompressLevel) = when (level) {
    CompressLevel.LIGHT -> tr("Pictures stay very sharp", "تبقى الصور شديدة الوضوح")
    CompressLevel.RECOMMENDED -> tr("Much smaller, still clear on screen", "أصغر بكثير وواضحة على الشاشة")
    CompressLevel.SMALLEST -> tr("Pictures a little softer; text stays real", "الصور أقل حدة قليلاً والنص يبقى حقيقياً")
    CompressLevel.MAXIMUM -> tr(
        "Smallest file. Takes longer. Some pages become pictures, so their text cannot be selected",
        "أصغر ملف ويستغرق وقتاً أطول. قد تصبح بعض الصفحات صوراً فلا يمكن تحديد نصها",
    )
}

/** Once a result is ready, asks where to save it. Compress first shows how much smaller the file became. */
@Composable
private fun ToolSaver(model: AppViewModel) {
    val result = model.toolResult ?: return
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(result.tool.output)) {
        model.saveToolResult(it)
    }
    val summary = result.tool == PdfTool.COMPRESS && result.before > 0L
    var ready by remember(result) { mutableStateOf(!summary) }
    LaunchedEffect(result, ready) {
        if (ready && !result.asked) {
            result.asked = true
            saver.launch(result.name)
        }
    }
    if (!ready) {
        CompressSummary(result, save = { ready = true }, discard = { model.saveToolResult(null) })
    }
}

@Composable
private fun CompressSummary(result: ToolResult, save: () -> Unit, discard: () -> Unit) {
    val context = LocalContext.current
    val saving = Savings(result.before, result.after)
    AlertDialog(
        onDismissRequest = discard,
        title = { Text(tr("Compressed", "تم الضغط")) },
        text = {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Text(
                    tr("Before: ", "قبل: ") + Formatter.formatFileSize(context, result.before),
                    fontSize = 18.sp, textAlign = TextAlign.Center,
                )
                Text(
                    tr("After: ", "بعد: ") + Formatter.formatFileSize(context, result.after),
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                Text(
                    tr("Reduced by ", "تم تقليل ") + Formatter.formatFileSize(context, saving.saved) + " (${saving.percent}%)",
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
                val report = result.report
                if (report != null && report.pagesAsPictures > 0) {
                    Text(
                        tr(
                            "${report.pagesAsPictures} of ${report.pages} pages became pictures. The other pages keep their real text.",
                            "${report.pagesAsPictures} من ${report.pages} صفحة أصبحت صوراً. بقية الصفحات تحتفظ بنصها الحقيقي.",
                        ),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        tr("Your text is untouched. Only pictures were made smaller.", "النص لم يتغير. الصور فقط أصبحت أصغر."),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    if (report != null) {
                        Text(
                            tr(
                                "Pictures made smaller: ${report.shrunk} of ${report.pictures}.",
                                "الصور التي صغّرناها: ${report.shrunk} من ${report.pictures}.",
                            ),
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        )
                        if (report.skipped > 0) {
                            Text(
                                tr(
                                    "${report.skipped} could not be made smaller (for example print-style CMYK pictures). Try Maximum for the smallest file.",
                                    "تعذّر تصغير ${report.skipped} (مثل صور CMYK المخصصة للطباعة). جرّب أقصى ضغط للحصول على أصغر ملف.",
                                ),
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = save) { Text(tr("Save", "حفظ")) } },
        dismissButton = { TextButton(onClick = discard) { Text(tr("Discard", "تجاهل")) } },
    )
}
