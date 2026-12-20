package app.inkpdf.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.BuildConfig
import app.inkpdf.R
import app.inkpdf.data.Book
import app.inkpdf.model.streak
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Calendar

@Composable
fun Home(model: AppViewModel, dark: Boolean, choose: () -> Unit, elsewhere: () -> Unit) {
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) model.backUp(it)
    }
    val loader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.restoreBackup(it)
    }
    val backUp = { saver.launch("joyfulnotes-backup.json") }
    val restore = { loader.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    var newNoteOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Header(model, dark, backUp, restore)
        HorizontalDivider()
        // Nothing is shown until the books are read, so the welcome page never flashes past.
        val books = model.recent ?: return@Column
        if (books.isEmpty()) {
            Welcome(model, choose, elsewhere) { newNoteOpen = true }
        } else {
            Shelf(model, books, choose, elsewhere, backUp) { newNoteOpen = true }
        }
    }
    if (newNoteOpen) {
        NewNoteDialog(
            dismiss = { newNoteOpen = false },
            create = { title, template, color, widthPt, heightPt ->
                newNoteOpen = false
                model.createNote(title, template, color, widthPt, heightPt)
            },
        )
    }
}

/** Logo on one side; full screen, settings and light or dark on the other. */
@Composable
private fun Header(model: AppViewModel, dark: Boolean, backUp: () -> Unit, restore: () -> Unit) {
    val settings = model.settings
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(if (dark) R.drawable.logo_night else R.drawable.logo_day), "JoyfulNotes", Modifier.height(26.dp))
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { model.showTools = true }) {
            Icon(InkIcons.Tools, tr("PDF tools", "أدوات PDF"))
        }
        IconButton(onClick = { settings.fullScreen = !settings.fullScreen }) {
            Icon(InkIcons.Full, tr("Full screen", "ملء الشاشة"))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(InkIcons.Sliders, tr("Settings", "الإعدادات")) }
            DropdownMenu(menu, { menu = false }) {
                @Composable
                fun switch(label: String, on: Boolean, change: (Boolean) -> Unit) = DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = { if (on) Icon(InkIcons.Check, null) },
                    onClick = { change(!on) },
                )
                DropdownMenuItem(
                    text = { Text(tr("About and tutorial", "عن التطبيق والشرح")) },
                    onClick = { menu = false; model.about = true },
                )
                DropdownMenuItem(
                    text = { Text(tr("Back up everything", "نسخ احتياطي لكل شيء")) },
                    onClick = { menu = false; backUp() },
                )
                DropdownMenuItem(
                    text = { Text(tr("Restore a backup", "استعادة نسخة احتياطية")) },
                    onClick = { menu = false; restore() },
                )
                DropdownMenuItem(
                    text = { Text(tr("Check for updates", "البحث عن تحديث")) },
                    onClick = { menu = false; model.checkForUpdate() },
                )
                DropdownMenuItem(text = { Text(tr("عربي", "English")) }, onClick = { menu = false; settings.arabic = !settings.arabic })
                switch(tr("Palm guard", "حماية راحة اليد"), settings.palmGuard) { settings.palmGuard = it }
                switch(tr("Low-latency ink", "رسم منخفض التأخير"), settings.lowLatency) { settings.lowLatency = it }
                switch(tr("Hold to snap shapes", "تثبيت الأشكال بالضغط المطول"), settings.holdToSnap) { settings.holdToSnap = it }
            }
        }
        IconButton(onClick = { settings.theme = if (dark) "light" else "dark" }) {
            Icon(if (dark) InkIcons.Sun else InkIcons.Moon, tr("Switch light or dark mode", "تبديل الوضع الفاتح والداكن"))
        }
    }
    model.update?.let { UpdateDialog(model, it) }
}

/** Result of "Check for updates". Downloading opens the browser; the app never installs anything itself. */
@Composable
private fun UpdateDialog(model: AppViewModel, state: app.inkpdf.data.UpdateState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val close = { model.update = null }
    AlertDialog(
        onDismissRequest = close,
        title = {
            Text(
                when (state) {
                    is app.inkpdf.data.UpdateState.Checking -> tr("Checking for updates", "جارٍ البحث عن تحديث")
                    is app.inkpdf.data.UpdateState.Newer -> tr("An update is available", "يتوفر تحديث")
                    is app.inkpdf.data.UpdateState.Current -> tr("You are up to date", "التطبيق محدّث")
                    is app.inkpdf.data.UpdateState.Failed -> tr("Could not check", "تعذر البحث")
                },
            )
        },
        text = {
            Text(
                when (state) {
                    is app.inkpdf.data.UpdateState.Checking -> tr("Asking for the newest version…", "جارٍ السؤال عن أحدث إصدار…")
                    is app.inkpdf.data.UpdateState.Newer -> tr(
                        "Version ${state.release.version} is ready. You have ${BuildConfig.VERSION_NAME}. Back up first if you are unsure; installing it keeps your notes.",
                        "الإصدار ${state.release.version} جاهز. لديك ${BuildConfig.VERSION_NAME}. خذ نسخة احتياطية أولاً إن لم تكن متأكداً؛ التثبيت يحتفظ بملاحظاتك.",
                    )
                    is app.inkpdf.data.UpdateState.Current -> tr(
                        "JoyfulNotes ${state.installed} is the newest version.",
                        "JoyfulNotes ${state.installed} هو أحدث إصدار.",
                    )
                    is app.inkpdf.data.UpdateState.Failed -> tr(
                        "Check your connection and try again. (${state.reason})",
                        "تحقق من الاتصال وحاول مرة أخرى. (${state.reason})",
                    )
                },
            )
        },
        confirmButton = {
            if (state is app.inkpdf.data.UpdateState.Newer) {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(state.release.apkUrl)),
                        )
                    }
                    close()
                }) { Text(tr("Download", "تنزيل")) }
            } else if (state !is app.inkpdf.data.UpdateState.Checking) {
                TextButton(onClick = close) { Text(tr("OK", "حسناً")) }
            }
        },
        dismissButton = {
            if (state is app.inkpdf.data.UpdateState.Newer) TextButton(onClick = close) { Text(tr("Later", "لاحقاً")) }
        },
    )
}

@Composable
private fun MoreButton(model: AppViewModel, elsewhere: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable { menu = true },
            contentAlignment = Alignment.Center,
        ) { Icon(InkIcons.Dots, tr("More", "المزيد")) }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(tr("عربي", "English")) },
                onClick = { menu = false; model.settings.arabic = !model.settings.arabic },
            )
            DropdownMenuItem(
                text = { Text(tr("Open from cloud or another app", "فتح من السحابة أو تطبيق آخر")) },
                onClick = { menu = false; elsewhere() },
            )
        }
    }
}

/** The start screen before any book has been added. */
@Composable
private fun Welcome(model: AppViewModel, choose: () -> Unit, elsewhere: () -> Unit, newNote: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // On a tablet the welcome page stays a phone-sized column in the middle, not buttons across the screen.
    Centered(560.dp) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            val first = tr("Read and\nannotate ", "اقرأ ملفات PDF\nوعلّق ")
            val last = tr("PDFs", "عليها")
            Text(
                buildAnnotatedString {
                    append(first)
                    withStyle(SpanStyle(color = accent)) { append(last) }
                    append(".")
                },
                Modifier.weight(1f), fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold,
            )
            MoreButton(model, elsewhere)
        }
        Text(
            tr(
                "Open a PDF, write or draw on any page, and export a copy that includes your marks. Files and notes stay on this device.",
                "افتح ملف PDF واكتب أو ارسم على أي صفحة، ثم صدّر نسخة تتضمن علاماتك. تبقى الملفات والملاحظات على جهازك.",
            ),
            color = muted, fontSize = 16.sp, lineHeight = 24.sp,
        )
        Tip(InkIcons.Pen, tr("Write or draw on any page", "اكتب أو ارسم على أي صفحة"))
        Tip(InkIcons.Highlight, tr("Highlight, cover answers with tape, add notes", "ظلّل، وغطِّ الإجابات بالشريط، وأضف ملاحظات"))
        Tip(InkIcons.Export, tr("Export a copy with your marks included", "صدّر نسخة تتضمن علاماتك"))
        Button(onClick = choose, Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(16.dp)) {
            Icon(InkIcons.Upload, null)
            Spacer(Modifier.width(12.dp))
            Text(tr("Choose a PDF", "اختر ملف PDF"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(onClick = newNote, Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
            Icon(InkIcons.Add, null)
            Spacer(Modifier.width(10.dp))
            Text(tr("New Note", "ملاحظة جديدة"))
        }
        Version(model)
    }
    }
}

/** Tapping the version five times opens the jump log. */
@Composable
private fun Version(model: AppViewModel) {
    var taps by remember { mutableIntStateOf(0) }
    Text(
        tr("Version ", "الإصدار ") + "v" + BuildConfig.VERSION_NAME, Modifier.fillMaxWidth().clickable { taps++ },
        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center,
    )
    if (taps >= 5) JumpLogDialog(model) { taps = 0 }
}

@Composable
private fun Tip(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.width(16.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The library: search, continue reading, then every book. */
@Composable
private fun Shelf(model: AppViewModel, books: List<Book>, choose: () -> Unit, elsewhere: () -> Unit, backUp: () -> Unit, newNote: () -> Unit) {
    val settings = model.settings
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") } // all, starred, notes, or "f:" + folder
    var confirmClearImports by remember { mutableStateOf(false) }

    val folders = books.map { it.folder }.filter { it.isNotEmpty() }.distinct().sorted()
    val shown = books.filter {
        it.name.contains(query.trim(), ignoreCase = true) && when (filter) {
            "starred" -> it.starred
            "notes" -> it.marked
            "all" -> true
            else -> "f:" + it.folder == filter
        }
    }.let { list ->
        when (settings.sort) {
            "name" -> list.sortedBy { it.name.lowercase() }
            "size" -> list.sortedByDescending { it.size }
            "progress" -> list.sortedByDescending { if (it.pages > 0) (it.page + 1f) / it.pages else 0f }
            else -> list
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Columns follow the screen: a phone keeps two covers (or one row), a tablet shows more.
        // Very wide screens keep the content in a 1200 dp column instead of stretching it.
        val columns = if (settings.gridView) maxOf((maxWidth / 200.dp).toInt(), 2) else maxOf((maxWidth / 600.dp).toInt(), 1)
        val side = maxOf((maxWidth - 1200.dp) / 2, 20.dp)
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = side, end = side, top = 12.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SearchPill(query, tr("Search your books", "ابحث في كتبك"), Modifier.weight(1f)) { query = it }
                    OutlinedButton(onClick = newNote, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text(tr("New note", "ملاحظة"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Spacer(Modifier.width(4.dp))
                    MoreButton(model, elsewhere)
                }
            }
            if (query.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) { ContinueCard(model, books.first()) }
                item(span = { GridItemSpan(maxLineSpan) }) { StudyCard(model) }
                if (books.any { it.marked }) {
                    item(span = { GridItemSpan(maxLineSpan) }) { BackupReminder(model, backUp) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(
                        tr("Library", "المكتبة") + " (${shown.size})",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold,
                    )
                    val sortName = when (settings.sort) {
                        "name" -> tr("Name", "الاسم")
                        "size" -> tr("Size", "الحجم")
                        "progress" -> tr("Progress", "التقدم")
                        else -> tr("Recent", "الأحدث")
                    }
                    Chip(tr("Sort: ", "الترتيب: ") + sortName, false) {
                        settings.sort = when (settings.sort) {
                            "recent" -> "name"
                            "name" -> "size"
                            "size" -> "progress"
                            else -> "recent"
                        }
                    }
                    IconChip(InkIcons.ListAll, tr("List view", "عرض قائمة"), !settings.gridView) { settings.gridView = false }
                    IconChip(InkIcons.Grid, tr("Grid view", "عرض شبكة"), settings.gridView) { settings.gridView = true }
                    Chip(tr("Clear imported PDFs", "إزالة ملفات PDF المستوردة"), false) {
                        confirmClearImports = true
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    Chip(tr("All", "الكل"), filter == "all") { filter = "all" }
                    Chip(tr("Starred", "المميزة"), filter == "starred") { filter = "starred" }
                    Chip(tr("Has notes", "بها ملاحظات"), filter == "notes") { filter = "notes" }
                    folders.forEach { name -> Chip(name, filter == "f:$name") { filter = "f:$name" } }
                }
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val emptyTitle = when {
                            query.isNotBlank() -> tr("No books match your search", "لا توجد كتب تطابق بحثك")
                            filter == "starred" -> tr("No starred books yet", "لا توجد كتب مميزة بعد")
                            filter == "notes" -> tr("No books with notes", "لا توجد كتب بها ملاحظات")
                            filter.startsWith("f:") -> tr("This folder is empty", "هذا المجلد فارغ")
                            else -> tr("No books found", "لم يتم العثور على كتب")
                        }
                        Text(emptyTitle, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Text(
                            when {
                                query.isNotBlank() -> tr("Try another title or clear the search.", "جرّب عنواناً آخر أو امسح البحث.")
                                filter == "starred" -> tr("Star a book from its options to find it here.", "أضف كتاباً إلى المميزة من خياراته ليظهر هنا.")
                                filter == "notes" -> tr("Books with saved notes and marks appear here.", "تظهر هنا الكتب التي تحتوي على ملاحظات أو علامات محفوظة.")
                                filter.startsWith("f:") -> tr("Move a book into this folder from its options.", "انقل كتاباً إلى هذا المجلد من خياراته.")
                                else -> tr("Add a PDF to get started.", "أضف ملف PDF للبدء.")
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (query.isNotBlank() || filter != "all") {
                            TextButton(onClick = { query = ""; filter = "all" }) {
                                Text(tr("Clear search and filters", "مسح البحث والتصفية"))
                            }
                        } else {
                            TextButton(onClick = choose) { Text(tr("Add a PDF", "إضافة PDF")) }
                        }
                    }
                }
            }
            items(shown, key = { it.id }) { BookCard(model, it, folders, settings.gridView) }
            item(span = { GridItemSpan(maxLineSpan) }) { Version(model) }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            FloatingActionButton(onClick = choose, modifier = Modifier.size(64.dp), shape = CircleShape, containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White) {
                Icon(InkIcons.Add, tr("Add a PDF", "إضافة PDF"), Modifier.size(30.dp))
            }
        }
    }
    if (confirmClearImports) {
        AlertDialog(
            onDismissRequest = { confirmClearImports = false },
            title = { Text(tr("Clear imported PDFs?", "إزالة ملفات PDF المستوردة؟")) },
            text = {
                Text(
                    tr(
                        "Imported PDFs will be removed from this shelf. Their original files and saved ink are kept, and app-created notes are not affected.",
                        "ستُزال ملفات PDF المستوردة من هذه المكتبة. ستظل ملفاتك الأصلية وحبرك المحفوظ موجودة، ولن تتأثر الملاحظات التي أنشأتها داخل التطبيق.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearImports = false
                    model.clearAll()
                }) { Text(tr("Clear imported PDFs", "إزالة ملفات PDF المستوردة")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearImports = false }) { Text(tr("Cancel", "إلغاء")) }
            },
        )
    }
}

/** A note is created as a PDF and is opened by the same reader as imported documents. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun NewNoteDialog(
    dismiss: () -> Unit,
    create: (String, String, Int, Float, Float) -> Unit,
) {
    val untitled = tr("Untitled note", "ملاحظة بلا عنوان")
    var title by remember { mutableStateOf(untitled) }
    var template by remember { mutableStateOf("blank") }
    var pageSize by remember { mutableStateOf("A4") }
    var customWidth by remember { mutableStateOf("210") }
    var customHeight by remember { mutableStateOf("297") }
    var background by remember { mutableIntStateOf(0xFFFFFF) }
    var customHex by remember { mutableStateOf("FFF3D6") }
    var customColor by remember { mutableStateOf(false) }

    val widthMm = when (pageSize) {
        "A4" -> 210f
        "Letter" -> 215.9f
        else -> customWidth.toFloatOrNull()
    }
    val heightMm = when (pageSize) {
        "A4" -> 297f
        "Letter" -> 279.4f
        else -> customHeight.toFloatOrNull()
    }
    val validSize = widthMm != null && heightMm != null &&
        widthMm in 80f..508f && heightMm in 80f..508f
    val parsedHex = app.inkpdf.model.parseHexColor(customHex)
    val validColor = !customColor || (parsedHex != null && parsedHex in 0..0xFFFFFF)

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("New Note", "ملاحظة جديدة"), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it.take(120) },
                    label = { Text(tr("File name", "اسم الملف")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(tr("Page type", "نوع الصفحة"), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(template == "blank", { template = "blank" }, { Text(tr("Blank", "فارغة")) })
                    FilterChip(template == "lined", { template = "lined" }, { Text(tr("Lined", "مسطرة")) })
                }
                Text(tr("Page size", "حجم الصفحة"), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A4", "Letter", "Custom").forEach { size ->
                        FilterChip(pageSize == size, { pageSize = size }, { Text(tr(size, if (size == "Custom") "مخصص" else size)) })
                    }
                }
                if (pageSize == "Custom") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            customWidth, { customWidth = it.filter { ch -> ch.isDigit() || ch == '.' }.take(7) },
                            Modifier.weight(1f), label = { Text(tr("Width (mm)", "العرض (مم)")) }, singleLine = true,
                        )
                        OutlinedTextField(
                            customHeight, { customHeight = it.filter { ch -> ch.isDigit() || ch == '.' }.take(7) },
                            Modifier.weight(1f), label = { Text(tr("Height (mm)", "الارتفاع (مم)")) }, singleLine = true,
                        )
                    }
                }
                Text(tr("Background color", "لون الخلفية"), fontWeight = FontWeight.SemiBold)
                val swatches = listOf(
                    tr("White", "أبيض") to 0xFFFFFF,
                    tr("Cream", "كريمي") to 0xF7F1E8,
                    tr("Light yellow", "أصفر فاتح") to 0xFFF4CC,
                    tr("Dark", "داكن") to 0x202124,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    swatches.forEach { (label, rgb) ->
                        FilterChip(!customColor && background == rgb, {
                            background = rgb
                            customColor = false
                        }, { Text(label, fontSize = 11.sp) })
                    }
                    FilterChip(customColor, { customColor = true }, { Text(tr("Custom", "مخصص")) })
                }
                if (customColor) {
                    OutlinedTextField(
                        customHex,
                        {
                            customHex = it.filter { ch -> ch.isDigit() || ch.lowercaseChar() in 'a'..'f' }.take(6)
                            app.inkpdf.model.parseHexColor(customHex)?.let { background = it }
                        },
                        label = { Text(tr("Hex color", "رمز اللون")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = !validColor,
                    )
                }
                if (!validSize) Text(tr("Enter a page size between 80 and 508 mm.", "أدخل حجماً بين 80 و508 مم."), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val w = widthMm ?: return@TextButton
                    val h = heightMm ?: return@TextButton
                    val chosenColor = if (customColor) parsedHex ?: background else background
                    create(title, template, chosenColor, w / 25.4f * 72f, h / 25.4f * 72f)
                },
                enabled = title.isNotBlank() && validSize && validColor,
            ) { Text(tr("Create", "إنشاء")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "إلغاء")) } },
    )
}

@Composable
fun SearchPill(value: String, hint: String, modifier: Modifier, change: (String) -> Unit) {
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = change,
        modifier = modifier.height(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).padding(start = 14.dp, end = 6.dp),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(InkIcons.Search, tr("Search", "بحث"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    field()
                }
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            change("")
                            focus.clearFocus()
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(InkIcons.Close, tr("Clear search", "مسح البحث"))
                    }
                }
            }
        },
    )
}

@Composable
private fun Chip(label: String, on: Boolean, click: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.heightIn(min = 44.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(if (on) 2.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .clickable(onClick = click).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun IconChip(icon: ImageVector, label: String, on: Boolean, click: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.size(44.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(if (on) 2.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .clickable(onClick = click),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label) }
}

@Composable
private fun Cover(model: AppViewModel, book: Book, modifier: Modifier) {
    val image by produceState<ImageBitmap?>(null, book.id) { value = model.cover(book)?.asImageBitmap() }
    Box(modifier, contentAlignment = Alignment.Center) {
        image?.let { Image(it, null, Modifier.fillMaxSize()) }
            ?: Icon(InkIcons.File, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ContinueCard(model: AppViewModel, book: Book) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { model.reopen(book) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(model, book, Modifier.width(96.dp).height(136.dp).clip(RoundedCornerShape(12.dp)).background(Color.White))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Text(
                tr("CONTINUE READING", "متابعة القراءة"), color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
            Text(book.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (book.pages > 0) {
                Text(
                    tr("Page ${book.page + 1} of ${book.pages}", "صفحة ${book.page + 1} من ${book.pages}"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                )
                LinearProgressIndicator(
                    progress = { (book.page + 1f) / book.pages },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.outline,
                )
            }
            Button(onClick = { model.reopen(book) }, shape = RoundedCornerShape(14.dp)) {
                Text(tr("Resume", "استئناف"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Time and pages today, and the days in a row with at least five minutes. */
@Composable
private fun StudyCard(model: AppViewModel) {
    val today = model.today()
    val minutes = (model.studySeconds[today] ?: 0) / 60
    val pages = model.studyPages[today] ?: 0
    val days = streak(model.studySeconds, today)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("STUDY TODAY", "الدراسة اليوم"), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                tr("$minutes min  ·  $pages pages", "$minutes دقيقة  ·  $pages صفحة"),
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("$days", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(tr("day streak", "أيام متتالية"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

/** Offered when there is ink and no recent backup; later means in three days. */
@Composable
private fun BackupReminder(model: AppViewModel, backUp: () -> Unit) {
    val settings = model.settings
    val today = model.today().toInt()
    if (today < settings.remindAfter || (settings.lastBackup != 0 && today - settings.lastBackup < 7)) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (settings.lastBackup == 0) tr("Your drawings are not backed up yet.", "رسوماتك ليس لها نسخة احتياطية بعد.")
            else tr("Your last backup is ${today - settings.lastBackup} days old.", "عمر آخر نسخة احتياطية ${today - settings.lastBackup} يوماً."),
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = backUp, shape = RoundedCornerShape(14.dp)) { Text(tr("Back up now", "انسخ الآن")) }
            TextButton(onClick = { settings.remindAfter = today + 3 }) { Text(tr("Later", "لاحقاً")) }
        }
    }
}

@Composable
private fun age(time: Long): String {
    fun day(millis: Long) = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 12)
    }.timeInMillis
    val now = System.currentTimeMillis()
    val minutes = (now - time) / 60_000
    val days = Math.round((day(now) - day(time)) / 86_400_000.0)
    return when {
        minutes < 1 -> tr("just now", "الآن")
        minutes < 60 -> tr("$minutes min ago", "منذ $minutes دقيقة")
        days <= 0 -> tr("${minutes / 60} h ago", "منذ ${minutes / 60} ساعة")
        days == 1L -> tr("yesterday", "أمس")
        else -> tr("${days}d ago", "منذ $days يوم")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(model: AppViewModel, book: Book, folders: List<String>, grid: Boolean) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var filing by remember { mutableStateOf(false) }
    var erasing by remember { mutableStateOf(false) }
    val options = tr("Book options", "خيارات الكتاب")
    val info = (if (book.pages > 0) "${book.pages} " + tr("p", "ص") + " · " else "") + age(book.opened)
    val open = Modifier.combinedClickable(onClick = { model.reopen(book) }, onLongClick = { menu = true })
    val card = MaterialTheme.colorScheme.surfaceVariant

    @Composable
    fun Picture(modifier: Modifier) {
        Box(modifier.clip(RoundedCornerShape(14.dp)).background(card).then(open)) {
            Cover(model, book, Modifier.fillMaxSize().padding(if (grid) 16.dp else 4.dp))
            if (book.marked) {
                Box(
                    Modifier.padding(4.dp).size(26.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xCC121212)),
                    contentAlignment = Alignment.Center,
                ) { Icon(InkIcons.Pen, tr("Has notes", "بها ملاحظات"), Modifier.size(15.dp), Color.White) }
            }
        }
    }

    @Composable
    fun Words(modifier: Modifier) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).then(open)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (book.starred) {
                        Icon(InkIcons.Star, tr("Starred", "المميزة"), Modifier.padding(end = 4.dp).size(14.dp), MaterialTheme.colorScheme.primary)
                    }
                    Text(book.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (book.isNote) {
                        Box(
                            Modifier.padding(start = 7.dp).clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Text(tr("NOTE", "ملاحظة"), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Text(info, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                if (book.pages > 0) {
                    LinearProgressIndicator(
                        progress = { (book.page + 1f) / book.pages },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp),
                        trackColor = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(InkIcons.More, options) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Rename", "إعادة تسمية")) }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (book.starred) tr("Remove from starred", "إزالة من المميزة")
                                else tr("Add to starred", "إضافة إلى المميزة")
                            )
                        },
                        onClick = { menu = false; model.update(book.copy(starred = !book.starred)) },
                    )
                    DropdownMenuItem(text = { Text(tr("Folder", "المجلد")) }, onClick = { menu = false; filing = true })
                    if (!book.isNote) {
                        DropdownMenuItem(
                            text = { Text(tr("Remove from list", "إزالة من القائمة")) },
                            onClick = { menu = false; model.remove(book) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(tr("Delete record", "حذف السجل")) },
                        onClick = { menu = false; erasing = true },
                    )
                }
            }
        }
    }

    if (grid) {
        Column {
            Picture(Modifier.fillMaxWidth().aspectRatio(1f))
            Words(Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(Modifier.width(56.dp).height(76.dp))
            Spacer(Modifier.width(12.dp))
            Words(Modifier.weight(1f))
        }
    }

    if (erasing) {
        AlertDialog(
            onDismissRequest = { erasing = false },
            title = { Text(book.name) },
            text = {
                Text(
                    if (book.isNote) {
                        tr(
                            "Delete this note PDF, its pages, drawings and saved data? This cannot be undone.",
                            "هل تحذف ملف الملاحظة وصفحاته ورسوماته وبياناته المحفوظة؟ لا يمكن التراجع عن ذلك.",
                        )
                    } else {
                        tr(
                            "Delete the drawings, notes and place saved for this book? This cannot be undone. Your original file is not touched.",
                            "هل تحذف الرسومات والملاحظات وموضع القراءة لهذا الكتاب؟ لا يمكن التراجع. ملفك الأصلي لا يتأثر.",
                        )
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    erasing = false
                    model.erase(book)
                }) { Text(tr("Delete", "حذف")) }
            },
            dismissButton = { TextButton(onClick = { erasing = false }) { Text(tr("Cancel", "إلغاء")) } },
        )
    }
    if (renaming) {
        AskName(tr("Rename", "إعادة تسمية"), book.name, { renaming = false }) { name ->
            renaming = false
            if (name.isNotBlank()) model.update(book.copy(name = name.trim()))
        }
    }
    if (filing) {
        AskName(tr("Folder", "المجلد"), book.folder, { filing = false }, folders) { name ->
            filing = false
            model.update(book.copy(folder = name.trim()))
        }
    }
}

@Composable
private fun AskName(
    title: String,
    start: String,
    dismiss: () -> Unit,
    choices: List<String> = emptyList(),
    done: (String) -> Unit,
) {
    var text by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(onClick = { done(text) }) { Text(tr("Done", "تم")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "إلغاء")) } },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(title) },
                    modifier = Modifier.fillMaxWidth(),
                )
                choices.forEach { name ->
                    Text(name, Modifier.fillMaxWidth().clickable { done(name) }.padding(vertical = 10.dp))
                }
                if (choices.isNotEmpty()) TextButton(onClick = { done("") }) { Text(tr("No folder", "بدون مجلد")) }
            }
        },
    )
}
