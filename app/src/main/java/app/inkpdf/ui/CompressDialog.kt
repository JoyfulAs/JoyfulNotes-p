package app.inkpdf.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.Squeeze
import app.inkpdf.pdf.CompressLevel
import app.inkpdf.pdf.PdfDoc
import app.inkpdf.pdf.Priority
import java.util.Locale

/** "Compress file": pick how hard, watch it work, look at the result, then decide what to do with it. */
@Composable
fun CompressDialog(model: AppViewModel, open: OpenBook) {
    val stage = model.squeeze ?: return
    CompressPage(tr("Compress file", "ضغط الملف"), open.book.name, model::dropCompress) {
        when (stage) {
            is Squeeze.Choosing -> {
                val file = open.book.id
                val size = remember(file) { model.openBookSize() }
                val guess by produceState<Guess>(Guess.Working, file) { value = Guess.of(model.estimateOpenBook()) }
                Levels(size, guess, stage.error, model::runCompress)
            }
            is Squeeze.Working -> Waiting(model.squeezed, model::dropCompress)
            is Squeeze.Ready -> Result(model, open, stage)
        }
    }
}

/** The page both ways of compressing are shown on. */
@Composable
fun CompressPage(title: String, name: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // A page, not a dialog window: a window of its own was cut off under the status bar.
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(InkIcons.Close, tr("Close without saving", "إغلاق بدون حفظ")) }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                    Text(
                        name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
            }
            content()
        }
    }
}

/** The guess of the sizes, while it is worked out and after. */
sealed class Guess {
    object Working : Guess()
    object Unknown : Guess()
    class Sizes(val of: Map<CompressLevel, Long>) : Guess()

    companion object {
        fun of(sizes: Map<CompressLevel, Long>?) = if (sizes == null) Unknown else Sizes(sizes)
    }
}

/** A size in megabytes, with more figures for small files so that they do not all read 0.0. */
fun megabytes(bytes: Long): String {
    val mb = bytes / 1_000_000.0
    return String.format(Locale.US, if (mb < 1) "%.2f MB" else "%.1f MB", mb)
}

@Composable
private fun levelName(level: CompressLevel) = when (level) {
    CompressLevel.LIGHT -> tr("Light", "خفيف")
    CompressLevel.RECOMMENDED -> tr("Recommended", "الموصى به")
    CompressLevel.SMALLEST -> tr("Smallest", "أصغر حجم")
    CompressLevel.MAXIMUM -> tr("Maximum", "أقصى ضغط")
}

@Composable
private fun levelSays(level: CompressLevel) = when (level) {
    CompressLevel.LIGHT -> tr("Pictures stay sharp. Saves the least.", "تبقى الصور حادة. أقل توفير.")
    CompressLevel.RECOMMENDED -> tr("Good to read and much smaller, for most files.", "واضح للقراءة وأصغر بكثير، يناسب أغلب الملفات.")
    CompressLevel.SMALLEST -> tr("Pictures get softer. Text stays sharp.", "تصبح الصور أنعم. يبقى النص حاداً.")
    CompressLevel.MAXIMUM -> tr(
        "Heavy pages become pictures: their text can no longer be selected or searched.",
        "تتحول الصفحات الثقيلة إلى صور: لا يمكن بعدها تحديد نصها أو البحث فيه.",
    )
}

@Composable
fun Levels(size: Long?, guess: Guess, error: Pair<String, String>?, go: (CompressLevel) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var chosen by remember { mutableStateOf(CompressLevel.RECOMMENDED) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
    ) {
        error?.let { Explain(tr(it.first, it.second)) }
        if (size != null) {
            Text(tr("Size now: ", "الحجم الحالي: ") + megabytes(size), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
        CompressLevel.entries.forEach { level ->
            val on = chosen == level
            Column(
                Modifier.widthLimit().clip(RoundedCornerShape(16.dp))
                    .background(if (on) colors.primaryContainer else colors.surfaceVariant)
                    .border(2.dp, if (on) colors.primary else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { chosen = level }.padding(16.dp),
            ) {
                val ink = if (on) colors.onPrimaryContainer else colors.onSurfaceVariant
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(levelName(level), Modifier.weight(1f), color = ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        when (guess) {
                            Guess.Working -> tr("Estimating…", "جارٍ التقدير…")
                            Guess.Unknown -> ""
                            is Guess.Sizes -> {
                                val after = guess.of.getValue(level)
                                if (size != null && after > size * 97 / 100) tr("Hardly smaller", "لن يصغر تقريباً")
                                else tr("about ", "حوالي ") + megabytes(after)
                            }
                        },
                        color = ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    )
                }
                Text(levelSays(level), color = ink, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Button({ go(chosen) }, Modifier.widthLimit().heightIn(min = 52.dp)) {
            Text(tr("Compress", "ضغط"), fontSize = 16.sp)
        }
        Text(
            tr(
                "Sizes are a guess. Nothing changes until you have seen the result.",
                "الأحجام تقديرية. لن يتغير شيء قبل أن ترى النتيجة.",
            ),
            color = colors.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
    }
}

/** As wide as the screen on a phone, and not stretched across a tablet. */
private fun Modifier.widthLimit() = widthIn(max = 520.dp).fillMaxWidth()

@Composable
fun Waiting(done: Float, cancel: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(tr("Compressing…", "جارٍ الضغط…"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
        Text("${(done * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (cancel != null) TextButton(cancel) { Text(tr("Cancel", "إلغاء")) }
    }
}

/** The new size over the pages themselves, with the old pages a tap away. */
@Composable
fun ColumnScope.Compared(sizeBefore: Long, sizeAfter: Long, beforeDoc: PdfDoc, afterDoc: PdfDoc) {
    val percent = (100 - sizeAfter * 100 / sizeBefore.coerceAtLeast(1)).toInt()
    var old by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }

    Text(
        "${megabytes(sizeBefore)} → ${megabytes(sizeAfter)}  (" + tr("$percent% smaller", "أصغر بنسبة $percent%") + ")",
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        FilterChip(!old, { old = false }, { Text(tr("Compressed", "بعد الضغط")) })
        FilterChip(old, { old = true }, { Text(tr("Before", "قبل الضغط")) })
    }
    Preview(if (old) beforeDoc else afterDoc, zoomed, Modifier.weight(1f).fillMaxWidth()) { zoomed = !zoomed }
    Text(
        tr("Tap a page to look closer.", "اضغط على صفحة لتكبيرها."),
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center,
    )
}

@Composable
private fun ColumnScope.Result(model: AppViewModel, open: OpenBook, ready: Squeeze.Ready) {
    var armed by remember { mutableStateOf<String?>(null) }

    Compared(ready.sizeBefore, ready.sizeAfter, ready.before, ready.after)
    Column(
        Modifier.fillMaxWidth().animateContentSize(tween(180, easing = EaseOut)).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        val suffix = tr("compressed", "مضغوط")
        if (armed != "copy") Button(
            { if (armed == "keep") model.keepCompressed() else armed = "keep" },
            Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(if (armed == "keep") tr("Confirm?", "تأكيد؟") else tr("Keep compressed", "الاحتفاظ بالمضغوط"), fontSize = 16.sp) }
        if (armed != "keep") OutlinedButton(
            { if (armed == "copy") model.saveCompressedCopy(suffix) else armed = "copy" },
            Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(if (armed == "copy") tr("Confirm?", "تأكيد؟") else tr("Save as a copy", "حفظ كنسخة"), fontSize = 16.sp) }
        val choice = armed
        if (choice != null) {
            val pictured = if (ready.pagesAsPictures == 0) "" else tr(
                " Some pages became pictures, so their text can no longer be selected.",
                " تحولت بعض الصفحات إلى صور، فلا يمكن تحديد نصها.",
            )
            Explain(
                if (choice == "keep") tr(
                    "“${open.book.name}” keeps its name and becomes the compressed version. The version from before is deleted from JoyfulNotes for good. Your writing and bookmarks stay. Copies elsewhere on your phone are not touched.",
                    "يبقى «${open.book.name}» باسمه ويصبح النسخة المضغوطة. تُحذف النسخة السابقة من JoyfulNotes نهائياً. تبقى كتاباتك وعلاماتك. لا تُمس النسخ الأخرى على هاتفك.",
                ) + pictured
                else tr(
                    "A second file is added to your library, with your writing and bookmarks. This one stays as it is.",
                    "يُضاف ملف ثانٍ إلى مكتبتك مع كتاباتك وعلاماتك. ويبقى هذا كما هو.",
                ) + pictured,
            )
            TextButton({ armed = null }) { Text(tr("Back", "رجوع")) }
        } else TextButton(model::dropCompress) { Text(tr("Discard", "تجاهل")) }
    }
}

/** The pages one under another; a tap switches between the whole width and a closer look. */
@Composable
private fun Preview(doc: PdfDoc, zoomed: Boolean, modifier: Modifier, zoom: () -> Unit) {
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        val wide = maxWidth * if (zoomed) 2.5f else 1f
        val pixels = with(LocalDensity.current) { wide.roundToPx() }.coerceAtMost(2600)
        val name = tr("Preview page ", "معاينة الصفحة ")
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            LazyColumn(
                Modifier.width(wide), contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(doc.pageCount) { i ->
                    val image by produceState<ImageBitmap?>(null, doc, i, pixels) {
                        value = doc.render(i, pixels, Priority.VISIBLE)?.asImageBitmap()
                    }
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f / doc.aspects[i]).background(Color.White)
                            .clickable(onClick = zoom).semantics { contentDescription = name + (i + 1) },
                    ) { image?.let { Image(it, null, Modifier.fillMaxWidth()) } }
                }
            }
        }
    }
}
