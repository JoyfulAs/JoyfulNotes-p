package app.inkpdf.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings as AndroidSettings
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.inkpdf.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private class PdfFile(val file: File, val size: Long, val changed: Long)

private fun allowed(context: Context) =
    if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

/** Every file with one of these extensions on the phone and its memory card, newest first. */
private fun findFiles(context: Context, extensions: Set<String>): List<PdfFile> {
    val roots = context.getExternalFilesDirs(null).filterNotNull()
        .map { File(it.path.substringBefore("/Android/")) }.distinct()
    return roots.flatMap { root ->
        root.walkTopDown()
            .onEnter { folder ->
                !folder.name.startsWith(".") &&
                    // App-private folders; Android/media stays, as chat apps keep documents there.
                    !(folder.parentFile?.name == "Android" && (folder.name == "data" || folder.name == "obb"))
            }
            .filter { it.isFile && it.extension.lowercase() in extensions }
            .map { PdfFile(it, it.length(), it.lastModified()) }
            .toList()
    }.sortedByDescending { it.changed }
}

/**
 * The app's own file chooser. By default it lists PDFs and opens the one you tap. A tool can instead ask
 * for other kinds of file and, with [several], for more than one: [choose] then gets them in the order
 * they were ticked.
 */
@Composable
fun DeviceFiles(
    model: AppViewModel, back: () -> Unit, elsewhere: () -> Unit,
    extensions: Set<String> = setOf("pdf"), several: Boolean = false, title: String? = null,
    choose: ((List<Uri>) -> Unit)? = null,
) {
    val context = LocalContext.current
    val ticked = remember { mutableStateListOf<String>() }
    var granted by remember { mutableStateOf(allowed(context)) }
    var visit by remember { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    LifecycleResumeEffect(Unit) {
        granted = allowed(context)
        visit++
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    BackHandler(onBack = back)

    fun ask() {
        if (Build.VERSION.SDK_INT >= 30) {
            val own = Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName))
            runCatching { context.startActivity(own) }.onFailure {
                runCatching { context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    .onFailure { elsewhere() }
            }
        } else {
            permission.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    // File rows stay a readable width on a tablet.
    Centered(READABLE_WIDTH, Modifier.safeDrawingPadding()) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(InkIcons.Left, tr("Back", "رجوع")) }
            SearchPill(query, if (extensions == setOf("pdf")) tr("Search PDFs", "ابحث في ملفات PDF") else tr("Search files", "ابحث في الملفات"), Modifier.weight(1f)) { query = it }
        }

        if (!granted) {
            Column(
                Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Text(
                    if (extensions == setOf("pdf")) {
                        tr(
                            "Allow access so JoyfulNotes can list PDF files stored on this device. You can choose a file manually instead.",
                            "اسمح بالوصول حتى يعرض JoyfulNotes ملفات PDF الموجودة على هذا الجهاز. ويمكنك اختيار ملف يدوياً بدلاً من ذلك.",
                        )
                    } else {
                        tr(
                            "Allow access so JoyfulNotes can list the files needed for this tool. You can choose files manually instead.",
                            "اسمح بالوصول حتى يعرض JoyfulNotes الملفات التي تحتاجها هذه الأداة. ويمكنك اختيار الملفات يدوياً بدلاً من ذلك.",
                        )
                    },
                    textAlign = TextAlign.Center,
                )
                Button(onClick = { ask() }) { Text(tr("Allow", "سماح")) }
                TextButton(onClick = elsewhere) { Text(tr("Pick a file myself", "اختيار ملف يدوياً")) }
            }
            return@Column
        }

        val files by produceState<List<PdfFile>?>(null, visit) {
            value = withContext(Dispatchers.IO) { findFiles(context, extensions) }
        }
        val all = files
        if (all == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val normalizedQuery = query.trim()
        val shown = all.filter {
            normalizedQuery.isEmpty() ||
                it.file.name.contains(normalizedQuery, ignoreCase = true) ||
                it.file.parentFile?.name?.contains(normalizedQuery, ignoreCase = true) == true
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    val kind = if (extensions == setOf("pdf")) tr("PDF files", "ملف PDF") else tr("files", "ملف")
                    Text(
                        (title?.let { "$it · " } ?: "") + "${shown.size} " + kind, Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(onClick = elsewhere) { Text(tr("Cloud or other app", "السحابة أو تطبيق آخر")) }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            if (normalizedQuery.isEmpty()) {
                                tr("No matching files found on this device.", "لم يتم العثور على ملفات مناسبة على هذا الجهاز.")
                            } else {
                                tr("No files or folders match \"$normalizedQuery\".", "لا توجد ملفات أو مجلدات تطابق \"$normalizedQuery\".")
                            },
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        )
                        Text(
                            if (normalizedQuery.isEmpty()) {
                                tr("Try choosing a file from another app or cloud storage.", "جرّب اختيار ملف من تطبيق آخر أو من التخزين السحابي.")
                            } else {
                                tr("Try another name, or clear the search to see all files.", "جرّب اسماً آخر أو امسح البحث لعرض كل الملفات.")
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center, fontSize = 13.sp,
                        )
                        if (normalizedQuery.isNotEmpty()) {
                            TextButton(onClick = { query = "" }) { Text(tr("Clear search", "مسح البحث")) }
                        }
                    }
                }
            } else {
                items(shown, key = { it.file.path }) { pdf ->
                    val order = ticked.indexOf(pdf.file.path)
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            when {
                                choose == null -> model.import(Uri.fromFile(pdf.file))
                                !several -> choose?.invoke(listOf(Uri.fromFile(pdf.file)))
                                order >= 0 -> ticked.remove(pdf.file.path)
                                else -> ticked.add(pdf.file.path)
                            }
                        }.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (order >= 0) Text("${order + 1}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            else Text(pdf.file.extension.uppercase().take(4), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pdf.file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(
                                    pdf.file.parentFile?.name.orEmpty(),
                                    Formatter.formatShortFileSize(context, pdf.size),
                                    DateFormat.getDateFormat(context).format(pdf.changed),
                                ).joinToString(" · "),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (order >= 0) Icon(InkIcons.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        if (choose != null && several) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (ticked.isNotEmpty()) {
                    TextButton(onClick = { ticked.clear() }) { Text(tr("Clear selection", "مسح التحديد")) }
                }
                Button(
                    onClick = { choose(ticked.map { Uri.fromFile(File(it)) }) },
                    enabled = ticked.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) { Text(tr("Continue", "متابعة") + if (ticked.isEmpty()) "" else " (${ticked.size})") }
            }
        }
    }
    }
}
