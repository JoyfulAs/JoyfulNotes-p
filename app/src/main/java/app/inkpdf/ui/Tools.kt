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
    ROTATE("Rotate PDF pages", "تدوير صفحات PDF", InkIcons.Rotate, suffix = "rotated.pdf"),
    REMOVE_PAGES("Remove PDF pages", "حذف صفحات PDF", InkIcons.Close, suffix = "pages-removed.pdf"),
    EXTRACT_PAGES("Extract PDF pages", "استخراج صفحات PDF", InkIcons.Upload, suffix = "extracted.pdf"),
    ADD_IMAGE("Add image to PDF", "إضافة صورة إلى PDF", InkIcons.Picture, suffix = "with-image.pdf"),
    REARRANGE("Rearrange PDF pages", "ترتيب صفحات PDF", InkIcons.Pages);

    /** These open the file in the reader, where the feature already lives. */
    val inReader get() = suffix.isEmpty()

    /** These change a PDF and give a PDF, so several can be applied before saving once. */
    val inBench get() = !inReader && output == "application/pdf" && this != IMAGES_TO_PDF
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
    if (model.bench != null) {
        Workbench(model)
        return
    }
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

/** For the tools that make something other than a PDF: says which file, and goes. */
@Composable
private fun ToolOptions(model: AppViewModel) {
    val tool = model.tool ?: return
    val uri = model.toolInputs.firstOrNull() ?: return
    if (model.busy) return
    AlertDialog(
        onDismissRequest = { model.toolInputs = emptyList() },
        title = { Text(tr(tool.english, tool.arabic)) },
        text = { Text(remember(uri) { model.nameOf(uri) }, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        confirmButton = { TextButton(onClick = { model.runTool("") }) { Text(tr("Continue", "متابعة")) } },
        dismissButton = { TextButton(onClick = { model.toolInputs = emptyList() }) { Text(tr("Cancel", "إلغاء")) } },
    )
}

/** Once a result is ready, asks where to save it. Compress has its own preview page instead. */
@Composable
private fun ToolSaver(model: AppViewModel) {
    val result = model.toolResult ?: return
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
