package app.inkpdf.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import app.inkpdf.pdf.Priority
import app.inkpdf.data.Ocr
import androidx.compose.runtime.rememberCoroutineScope
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.PageText
import app.inkpdf.model.Pt
import app.inkpdf.pdf.FieldType
import app.inkpdf.pdf.FormField

@Composable
fun Dialogs(model: AppViewModel, open: OpenBook, state: ViewerState) {
    val session = open.session
    session.draft?.let { NoteDialog(model, session, it) }
    session.field?.let { FieldDialog(model, session, it) }
    if (session.textView) TextViewer(model, open, state)
}

@Composable
private fun NoteDialog(model: AppViewModel, session: Session, draft: Draft) {
    val settings = model.settings
    val context = LocalContext.current
    var note by remember(draft) { mutableStateOf(draft.note) }
    var recording by remember(draft) { mutableStateOf(false) }

    fun record() {
        recording = model.voice.start()
        if (!recording) model.message = "Microphone not available or blocked." to "الميكروفون غير متاح أو محظور."
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) record() else model.message = "Microphone not available or blocked." to "الميكروفون غير متاح أو محظور."
    }
    fun finishRecording() {
        if (!recording) return
        recording = false
        model.voice.stop()?.let { note = note.copy(audio = it) }
    }
    fun close() {
        finishRecording()
        model.voice.stopPlaying()
        session.draft = null
    }
    fun save() {
        finishRecording()
        // Typed writing is written on the page itself; this window holds only signatures and voice.
        val usable = if (note.type == NoteType.VOICE) note.audio != null else note.lines.isNotEmpty()
        if (usable) {
            if (note.type == NoteType.SIGNATURE) settings.signature = encode(note)
            model.edit(draft.page) { marks ->
                marks.copy(notes = marks.notes.filterNot { it.id == note.id } + note)
            }
        }
        close()
    }

    AlertDialog(
        onDismissRequest = { close() },
        confirmButton = { TextButton(onClick = { save() }) { Text(tr("Done", "تم")) } },
        dismissButton = {
            TextButton(onClick = {
                if (!draft.isNew) model.edit(draft.page) { m -> m.copy(notes = m.notes.filterNot { it.id == note.id }) }
                close()
            }) { Text(if (draft.isNew) tr("Cancel", "إلغاء") else tr("Delete", "حذف")) }
        },
        title = {
            Text(if (note.type == NoteType.VOICE) tr("Voice", "صوت") else tr("Signature", "توقيع"))
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                when (note.type) {
                    NoteType.SIGNATURE -> {
                        SignaturePad(note.lines) { lines -> note = note.copy(lines = lines, ratio = 0.45f) }
                        Row {
                            TextButton(onClick = { note = note.copy(lines = emptyList()) }) { Text(tr("Clear", "مسح")) }
                            val saved = decode(settings.signature)
                            if (saved.isNotEmpty()) {
                                TextButton(onClick = { note = note.copy(lines = saved, ratio = 0.45f) }) {
                                    Text(tr("Saved signature", "التوقيع المحفوظ"))
                                }
                            }
                        }
                    }
                    NoteType.VOICE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val allowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            when {
                                recording -> finishRecording()
                                allowed -> record()
                                else -> permission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }) { Text(if (recording) tr("Stop", "إيقاف") else tr("Record", "تسجيل")) }
                        note.audio?.let { file ->
                            TextButton(onClick = { model.voice.play(file) }) { Text(tr("Play", "تشغيل")) }
                        }
                    }
                    else -> Unit
                }
            }
        },
    )
}

/** Draw with a finger; points are kept as fractions of the pad's width. */
@Composable
private fun SignaturePad(lines: List<List<Pt>>, change: (List<List<Pt>>) -> Unit) {
    var current by remember { mutableStateOf(emptyList<Pt>()) }
    val saved by androidx.compose.runtime.rememberUpdatedState(lines)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f / 0.45f).background(Color.White)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun at(p: Offset) = Pt(
                        (p.x / size.width).coerceIn(0f, 1f),
                        (p.y / size.width).coerceIn(0f, size.height.toFloat() / size.width),
                    )
                    down.consume()
                    current = listOf(at(down.position))
                    while (true) {
                        val event = awaitPointerEvent()
                        val finger = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                        current = current + at(finger.position)
                        finger.consume()
                    }
                    change(saved + listOf(current))
                    current = emptyList()
                }
            }
    ) {
        (lines + listOf(current)).forEach { line ->
            for (i in 1 until line.size) {
                drawLine(
                    Color(0xFF161823),
                    Offset(line[i - 1].x * size.width, line[i - 1].y * size.width),
                    Offset(line[i].x * size.width, line[i].y * size.width),
                    3 * density, StrokeCap.Round,
                )
            }
        }
    }
}

private fun encode(note: Note) = note.lines.joinToString(";") { line -> line.joinToString(" ") { "${it.x},${it.y}" } }

private fun decode(text: String): List<List<Pt>> = runCatching {
    text.split(";").filter { it.isNotBlank() }.map { line ->
        line.split(" ").map { val (x, y) = it.split(","); Pt(x.toFloat(), y.toFloat()) }
    }
}.getOrDefault(emptyList())

@Composable
private fun FieldDialog(model: AppViewModel, session: Session, field: FormField) {
    var value by remember(field) { mutableStateOf(field.value) }
    fun done(result: String) {
        session.field = null
        model.setField(field, result)
    }
    AlertDialog(
        onDismissRequest = { session.field = null },
        confirmButton = {
            TextButton(onClick = {
                done(if (field.type == FieldType.CHECK) (if (field.value.isEmpty()) "on" else "") else value)
            }) {
                Text(
                    if (field.type != FieldType.CHECK) tr("Done", "تم")
                    else if (field.value.isEmpty()) tr("Tick", "تحديد") else tr("Untick", "إلغاء التحديد")
                )
            }
        },
        dismissButton = { TextButton(onClick = { session.field = null }) { Text(tr("Cancel", "إلغاء")) } },
        title = { Text(field.name) },
        text = {
            when (field.type) {
                FieldType.TEXT -> OutlinedTextField(
                    value, { value = it }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(textDirection = TextDirection.Content),
                )
                FieldType.PICK -> Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    field.options.forEach { option ->
                        Row(Modifier.fillMaxWidth().clickable { value = option }.padding(vertical = 10.dp)) {
                            Text(option, Modifier.weight(1f))
                            if (option == value) Icon(InkIcons.Check, null)
                        }
                    }
                }
                FieldType.CHECK -> Unit
            }
        },
    )
}

/** The page's words as plain text that wraps to the screen. */
@Composable
private fun TextViewer(model: AppViewModel, open: OpenBook, state: ViewerState) {
    val settings = model.settings
    val text by produceState<PageText?>(null, open, state.current) {
        value = null
        value = open.session.text.page(state.current)
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open.session.textView = false }) { Icon(InkIcons.Close, tr("Close", "إغلاق")) }
                Text("${state.current + 1} / ${open.doc.pageCount}", Modifier.weight(1f))
                TextButton(onClick = { settings.textSize = (settings.textSize - 2).coerceAtLeast(12f) }) { Text("A−") }
                TextButton(onClick = { settings.textSize = (settings.textSize + 2).coerceAtMost(40f) }) { Text("A+") }
                IconButton(onClick = { state.goTo(state.current - 1) }) { Icon(InkIcons.Left, tr("Previous page", "الصفحة السابقة")) }
                IconButton(onClick = { state.goTo(state.current + 1) }) { Icon(InkIcons.Right, tr("Next page", "الصفحة التالية")) }
            }
            val page = text
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            // Words read from the picture of a scanned page; kept while that page is shown.
            var read by remember(open, state.current) { mutableStateOf<String?>(null) }
            var reading by remember(open, state.current) { mutableStateOf(false) }
            if (page != null && page.isEmpty && read == null) {
                val at = state.current
                Button(
                    onClick = {
                        reading = true
                        scope.launch {
                            val found = runCatching {
                                val picture = open.doc.render(at, 2000, Priority.VISIBLE)!!
                                withContext(Dispatchers.IO) { Ocr.read(context.applicationContext, picture) }
                            }.getOrNull()
                            reading = false
                            if (found.isNullOrEmpty()) {
                                model.message = "No words could be read from this page." to "تعذرت قراءة أي كلمات من هذه الصفحة."
                            } else read = found
                        }
                    },
                    Modifier.padding(horizontal = 20.dp), enabled = !reading,
                ) {
                    Text(if (reading) tr("Reading…", "جارٍ القراءة…") else tr("Read the words from the picture", "اقرأ الكلمات من الصورة"))
                }
            }
            SelectionContainer {
                Text(
                    when {
                        read != null -> read.orEmpty()
                        page == null -> tr("Working…", "جارٍ العمل…")
                        page.isEmpty -> tr(
                            "No selectable text on this page (it may be a scan).",
                            "لا يوجد نص قابل للتحديد في هذه الصفحة (ربما هي صورة ممسوحة).",
                        )
                        else -> page.text()
                    },
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    fontSize = settings.textSize.sp, lineHeight = (settings.textSize * 1.6f).sp,
                    style = TextStyle(textDirection = TextDirection.Content),
                )
            }
        }
    }
}
