package app.inkpdf

import app.inkpdf.model.namedInArabic
import app.inkpdf.model.Selection
import app.inkpdf.model.UNTESTED
import app.inkpdf.model.TapeQuiz
import app.inkpdf.model.Stroke
import app.inkpdf.model.MISSED
import app.inkpdf.model.Kind
import app.inkpdf.model.KNEW
import app.inkpdf.model.Table
import app.inkpdf.model.Look
import app.inkpdf.model.Column
import app.inkpdf.model.ColumnType
import app.inkpdf.data.writeTablePdf
import app.inkpdf.ui.CalcState
import app.inkpdf.model.Crop
import android.app.Application
import android.net.Uri
import android.os.SystemClock
import app.inkpdf.model.PageOp
import app.inkpdf.model.PageRef
import app.inkpdf.model.Pages
import java.time.LocalDate
import androidx.core.content.FileProvider
import app.inkpdf.data.Jump
import app.inkpdf.data.JumpLog
import android.content.Intent
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.inkpdf.data.Book
import app.inkpdf.data.BookmarkEntity
import app.inkpdf.data.Library
import app.inkpdf.data.WebImport
import app.inkpdf.model.History
import app.inkpdf.audio.Speaker
import app.inkpdf.audio.Voice
import app.inkpdf.model.Area
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.ui.Hint
import app.inkpdf.ui.Composing
import app.inkpdf.ui.Draft
import app.inkpdf.ui.SCAN_SIDE
import app.inkpdf.ui.ScanDraft
import app.inkpdf.ui.ScanPage
import app.inkpdf.data.ScanImages
import app.inkpdf.model.ScanLook
import app.inkpdf.pdf.ScanPdf
import app.inkpdf.pdf.ScanSheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import app.inkpdf.render.Painter
import app.inkpdf.pdf.FormField
import app.inkpdf.pdf.TextLayer
import app.inkpdf.pdf.fillForm
import app.inkpdf.pdf.readFields
import app.inkpdf.ui.Hit
import app.inkpdf.ui.Session
import app.inkpdf.ui.SideView
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.inkpdf.pdf.PasswordRequired
import app.inkpdf.pdf.PdfDoc
import app.inkpdf.pdf.Priority
import app.inkpdf.pdf.exportWithInk
import app.inkpdf.ui.Settings
import app.inkpdf.ui.PdfTool
import app.inkpdf.ui.Tool
import app.inkpdf.data.PhoneCopy
import app.inkpdf.model.isOnPhone
import app.inkpdf.pdf.ImageEdit
import app.inkpdf.pdf.CompressLevel
import app.inkpdf.pdf.CompressReport
import app.inkpdf.pdf.PdfTools
import app.inkpdf.pdf.pinPaperSizes
import app.inkpdf.pdf.ToolError
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.collect
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

private const val SNIP_SIDE = 1400f

enum class Floating { CALCULATOR, SIDE, PIN }

class OpenBook(val book: Book, val doc: PdfDoc, val session: Session, val locked: Boolean = false)

/**
 * A second book kept open beside the one the tools are working on: what it needs to take over the tools
 * and give them back exactly as they were.
 */
class SideBook(
    val open: OpenBook, val marks: Map<Int, PageMarks>, val history: History,
    val bookmarks: List<BookmarkEntity>, val page: Int, val rtl: Boolean,
)

/** One picture on its way to becoming a page, with how it is to be cut and turned. */
data class ImagePage(val uri: Uri, val edit: ImageEdit = ImageEdit())

/** A title in English and Arabic, and the name or place it went to. */
class Done(val title: Pair<String, String>, val detail: String)

/** One change made in the PDF tools: what it was, and the file as it is after it. */
class BenchStep(val label: Pair<String, String>, val file: File, val password: String?)

/**
 * A PDF being worked on in the tools. [source] is where it came from and [original] a copy of it as
 * it was; each change makes a new file, and nothing is written back until it is saved.
 */
class Bench(
    val source: Uri, val name: String, val original: File, val locked: Boolean,
    val steps: List<BenchStep> = emptyList(),
) {
    val current get() = steps.lastOrNull()?.file ?: original
    /** The password of a change that locked the file, so it can still be shown. */
    val password get() = steps.lastOrNull()?.password
    /** A file that arrived locked, or was locked here, takes no other change until unlocked. */
    val shut get() = if (steps.isEmpty()) locked else password != null
    fun with(steps: List<BenchStep>) = Bench(source, name, original, locked, steps)
}

/** A finished PDF tool result waiting to be saved. */
class ToolResult(
    val tool: PdfTool, val file: File, val name: String, val before: Long = 0L, val after: Long = 0L,
) {
    var asked = false
}

/** A locked PDF waiting for its password. */
class PasswordRequest(val book: Book, val wrong: Boolean)

/** A big buffer makes copying large PDFs several times faster than the default 8 KB. */
private const val COPY_BUFFER = 256 * 1024

/** Seconds between two entries of the study log. */
private const val TICK = 5

private const val MAX_TABS = 8

@HiltViewModel
class AppViewModel @Inject constructor(
    app: Application,
    private val library: Library,
    private val web: WebImport,
    val settings: Settings,
) : AndroidViewModel(app) {
    private val jumpLog = JumpLog(app)

    /** The books on the start screen; null until they have been read. */
    var recent by mutableStateOf<List<Book>?>(null)
        private set
    var open by mutableStateOf<OpenBook?>(null)
        private set
    private var working by mutableStateOf(false)
    var busy: Boolean
        get() = working
        set(value) {
            working = value
            if (!value) progress = null
        }

    /** How much of the job in hand is done, from 0 to 1; null when that cannot be measured. */
    var progress by mutableStateOf<Float?>(null)
        private set

    /** May be called from a background thread. It only moves forward, a whole percent at a time. */
    private fun report(done: Float) {
        val at = (done.coerceIn(0f, 1f) * 100).toInt() / 100f
        if (at > (progress ?: -1f)) progress = at
    }

    /** Copies everything, saying how far it has got as the part of the bar from [start] to [end]. */
    private fun copy(input: java.io.InputStream, out: java.io.OutputStream, total: Long, start: Float = 0f, end: Float = 1f) {
        val buffer = ByteArray(COPY_BUFFER)
        var done = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            done += n
            if (total > 0) report(start + (end - start) * done / total)
        }
    }
    var message by mutableStateOf<Pair<String, String>?>(null) // English, Arabic
    /** Something was just written to the phone: said large, so it is not missed. */
    var done by mutableStateOf<Done?>(null)

    private fun saved(english: String, arabic: String, detail: String = "") {
        done = Done(english to arabic, detail)
    }
    var hint by mutableStateOf<Hint?>(null)
        private set
    var rtl by mutableStateOf(false)
        private set
    var page by mutableIntStateOf(0)
        private set

    val marks = mutableStateMapOf<Int, PageMarks>()
    val voice = Voice(app)
    private val speech = lazy { Speaker(getApplication<Application>()) }
    private val speaker get() = speech.value
    var about by mutableStateOf(false)
    var calculator by mutableStateOf(false)
    val calc = CalcState() // kept while the calculator is closed
    /** Why a gadget could not be put in the circle or kept outside, to say under the wheel. */
    var circleFull by mutableStateOf<Pair<String, String>?>(null)

    // ---- One floating window at a time ----

    /** Waiting for a yes: opening [next] will put [now] away. */
    class FloatAsk(val next: Floating, val now: Floating, val go: () -> Unit)

    var floatAsk by mutableStateOf<FloatAsk?>(null)

    private fun floatingBesides(next: Floating): Floating? {
        val pins = open?.session?.pins.orEmpty()
        return when {
            next != Floating.CALCULATOR && calculator && !calc.minimized && !calc.docked -> Floating.CALCULATOR
            // A pin made inside the tools window lives in it, so the two count as one.
            next != Floating.SIDE && !(next == Floating.PIN && swapped) && side != null && (swapped || !window.minimized) -> Floating.SIDE
            !(next != Floating.PIN && swapped) && pins.any { !it.folded } -> Floating.PIN
            else -> null
        }
    }

    /** Runs [go], which opens a floating window; asks first when another one is open. */
    fun openFloating(next: Floating, go: () -> Unit) {
        val now = floatingBesides(next)
        if (now == null) go() else floatAsk = FloatAsk(next, now, go)
    }

    fun confirmFloat() {
        val ask = floatAsk ?: return
        floatAsk = null
        if (busy || squeeze != null) return
        // More than one may be in the way after switching books, so each is put away in turn.
        var guard = 3
        while (guard-- > 0) {
            when (floatingBesides(ask.next) ?: break) {
                Floating.CALCULATOR -> calc.minimized = true
                Floating.SIDE -> {
                    if (swapped) swapSide()
                    window.minimized = true
                }
                Floating.PIN -> open?.session?.pins?.forEach { it.folded = true }
            }
        }
        ask.go()
    }

    /** The calculator opens on its keys, unless one of its other tools was asked for. */
    fun openCalculator(page: String = "keys") = openFloating(Floating.CALCULATOR) {
        calc.page = page
        calc.minimized = false
        calculator = true
    }

    /** The "Check for updates" dialog; null when it is closed. */

    /** A newer release found by the daily check, waiting behind the button on the home screen. */
    var scanning by mutableStateOf(false) // the scanner's camera is open
    var scan by mutableStateOf<ScanDraft?>(null)
    var passwordRequest by mutableStateOf<PasswordRequest?>(null)
    private var searchJob: Job? = null
    private var history = History()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    /** Seconds read and pages seen, by day. */
    var studySeconds by mutableStateOf(emptyMap<Long, Int>())
        private set
    var studyPages by mutableStateOf(emptyMap<Long, Int>())
        private set
    var editingPages by mutableStateOf(false)

    /** The structured note on screen, if that is what is open. */
    var table by mutableStateOf<TableSession?>(null)
        private set

    /** Seconds left on the focus timer; null when it is not running. */
    var focusLeft by mutableStateOf<Int?>(null)
        private set
    /** True once a timer has run out, until the next one starts. */
    var focusDone by mutableStateOf(false)
        private set
    private var focusJob: Job? = null

    fun startFocus(minutes: Int) {
        focusJob?.cancel()
        // Counted against the clock, so time spent in the background still passes.
        val end = SystemClock.elapsedRealtime() + minutes * 60_000L
        focusLeft = minutes * 60
        focusDone = false
        focusJob = viewModelScope.launch {
            while (true) {
                val left = ((end - SystemClock.elapsedRealtime() + 999) / 1000).toInt()
                if (left <= 0) break
                focusLeft = left
                delay(500)
            }
            focusLeft = null
            focusDone = true
            message = "Focus time is up. Take a short break." to "انتهى وقت التركيز. خذ استراحة قصيرة."
        }
    }

    fun stopFocus() {
        focusJob?.cancel()
        focusLeft = null
    }
    var bookmarks by mutableStateOf(emptyList<BookmarkEntity>())
        private set
    var exportAsking by mutableStateOf(false)

    private var lastInput = 0L
    private var awake = false

    init {
        viewModelScope.launch { library.shelf().collect { recent = it } }
        viewModelScope.launch { library.studyDays().collect { studySeconds = it } }
        viewModelScope.launch { library.studyPages().collect { studyPages = it } }
        // Reading time: a book is open, the screen is on and there was input lately.
        viewModelScope.launch {
            while (true) {
                delay(TICK * 1000L)
                val current = open ?: continue
                if (awake && SystemClock.elapsedRealtime() - lastInput < 90_000) {
                    library.study(today(), TICK, current.book.id, page)
                }
            }
        }
    }

    fun today() = LocalDate.now().toEpochDay()

    fun touched() {
        lastInput = SystemClock.elapsedRealtime()
    }

    fun awake(value: Boolean) {
        awake = value
        if (value) touched()
    }

    private val scanFolder get() = File(getApplication<Application>().cacheDir, "scan")

    /**
     * Keeps copies of the pictures and looks for the page in each, unless [known] says that [seen] is
     * already where it is.
     */
    fun scanned(pictures: List<Uri>, seen: Crop = Crop.WHOLE, known: Boolean = false, done: () -> Unit = {}) {
        if (pictures.isEmpty()) return
        viewModelScope.launch {
            try {
                val first = scan == null
                val files = withContext(Dispatchers.IO) {
                    if (first) scanFolder.deleteRecursively()
                    scanFolder.mkdirs()
                    pictures.map { uri ->
                        val file = File.createTempFile("page", ".jpg", scanFolder)
                        getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                            file.outputStream().use { input.copyTo(it) }
                        }
                        // If the photo itself shows no page, keep the outline seen in the viewfinder.
                        ScanPage(file, crop = if (known) seen else ScanImages.findPage(file).takeUnless { it.isWhole } ?: seen)
                    }
                }
                val draft = scan ?: ScanDraft("Scan " + LocalDate.now()).also { made ->
                    made.look = ScanLook.entries.firstOrNull { it.name == settings.scanLook } ?: ScanLook.ORIGINAL
                }
                val again = draft.retake
                if (again != null && again in draft.pages.indices) {
                    // One picture to replace one page: the camera has done its job.
                    draft.pages[again] = files.first()
                    draft.retake = null
                    scanning = false
                } else draft.pages.addAll(files)
                scan = draft
            } catch (e: Exception) {
                message = "The scanned pictures could not be read." to "تعذرت قراءة الصور الممسوحة."
            } finally {
                done()
            }
        }
    }

    fun dropScan() {
        scan = null
        viewModelScope.launch(Dispatchers.IO) { scanFolder.deleteRecursively() }
    }

    /** Turns the scanned pictures into a PDF on the shelf and opens it. */
    fun saveScan() {
        val draft = scan ?: return
        if (busy || draft.pages.isEmpty()) return
        val pages = draft.pages.toList()
        val look = draft.look
        val cards = draft.cards
        val name = draft.name
        busy = true
        viewModelScope.launch {
            try {
                val book = withContext(Dispatchers.IO) {
                    val sheets = pages.mapIndexed { i, page ->
                        report(0.85f * i / pages.size)
                        val bitmap = ScanImages.load(page.file, SCAN_SIDE, look, page.turn, page.crop) ?: error("Unreadable picture")
                        val cleaned = File(scanFolder, "clean-$i.jpg")
                        cleaned.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        bitmap.recycle()
                        ScanSheet(cleaned, emptyList(), look == ScanLook.BLACK_WHITE)
                    }
                    val target = File(scanFolder, "scan.pdf")
                    report(0.85f)
                    ScanPdf.write(sheets, target, cards)
                    report(0.95f)
                    library.addScan(target, name)
                }
                busy = false
                dropScan()
                closeTools()
                load { book }
            } catch (e: Throwable) {
                busy = false
                message = "Could not save the scan." to "تعذر حفظ المسح."
            }
        }
    }

    fun backUp(target: Uri) {
        flush()
        busy = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { library.backUp(target, settings.snapshot()) }
                settings.lastBackup = today().toInt()
                saved("Backup saved", "تم حفظ النسخة الاحتياطية")
            } catch (e: Throwable) {
                message = "The backup could not be saved." to "تعذر حفظ النسخة الاحتياطية."
            }
            busy = false
        }
    }

    private val folderCopy = Mutex()

    /** A folder was picked for automatic backups: keep the permission and make the first copy now. */
    fun chooseBackupFolder(folder: Uri) {
        val resolver = getApplication<Application>().contentResolver
        val rights = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(folder, rights) }
        settings.backupFolder = folder.toString()
        autoBackUp(say = true)
    }

    fun autoBackUp(say: Boolean = false) {
        val folder = settings.backupFolder
        if (folder.isEmpty()) return
        flush()
        viewModelScope.launch {
            val ok = withContext(NonCancellable + Dispatchers.IO) {
                folderCopy.withLock { runCatching { library.backUpToFolder(Uri.parse(folder), settings.snapshot()) }.isSuccess }
            }
            settings.backupFailed = !ok
            if (ok) settings.lastBackup = today().toInt()
            if (say) message = if (ok) "Automatic backup is on. A copy is in that folder now." to "النسخ التلقائي يعمل. توجد نسخة في المجلد الآن."
            else "Could not write to that folder. Choose another one." to "تعذرت الكتابة في المجلد. اختر مجلداً آخر."
        }
    }

    /** The app is going out of sight: the moment to copy the work and set tomorrow's alarm. */
    fun leaving() {
        library.refreshReminders()
        autoBackUp()
    }

    fun remindersChanged(on: Boolean) {
        Reminders.language(getApplication(), settings.arabic)
        library.refreshReminders()
        if (on) message = "You will be told at 9 in the morning on due days." to "سنذكّرك الساعة ٩ صباحاً في أيام الاستحقاق."
    }

    fun restoreBackup(source: Uri) {
        busy = true
        viewModelScope.launch {
            message = try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(source)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                }
                if (web.looksWeb(text)) {
                    // A backup of the web version: its ink is matched to books by file name.
                    val report = withContext(Dispatchers.IO) { web.import(text) }
                    report.theme?.let { settings.theme = it }
                    report.language?.let { settings.arabic = it == "ar" }
                    "From the web backup: ink put on ${report.applied} books. ${report.waiting} more get theirs when you add a PDF with the same file name." to
                        "من نسخة الويب: وُضعت الكتابة على ${report.applied} كتاب. ويحصل ${report.waiting} كتاب آخر عليها عند إضافة ملف PDF بنفس الاسم."
                } else {
                    settings.restore(withContext(Dispatchers.IO) { library.restore(source) })
                    "Restored. Books you have not added yet show up when you add their files." to
                        "تمت الاستعادة. تظهر الكتب غير المضافة عند إضافة ملفاتها."
                }
            } catch (e: Throwable) {
                "That is not a JoyfulNotes backup." to "هذا ليس ملف نسخة احتياطية من JoyfulNotes."
            }
            library.refreshReminders()
            busy = false
        }
    }

    fun bookmarked(page: Int) = bookmarks.any { it.page == page }

    /** Adds or removes the bookmark of a page. */
    fun toggleBookmark(page: Int, name: String) {
        val id = open?.book?.id ?: return
        if (bookmarked(page)) {
            bookmarks = bookmarks.filter { it.page != page }
            library.unbookmark(id, page)
        } else {
            val entity = BookmarkEntity(id, page, name, System.currentTimeMillis())
            bookmarks = (bookmarks + entity).sortedBy { it.page }
            library.bookmark(entity)
        }
    }

    fun renameBookmark(page: Int, name: String) {
        val old = bookmarks.firstOrNull { it.page == page } ?: return
        val entity = BookmarkEntity(old.bookId, page, name.trim().ifEmpty { old.name }, old.added)
        bookmarks = bookmarks.map { if (it.page == page) entity else it }
        library.bookmark(entity)
    }

    // PDF tools. Kept here so a configuration change does not drop a job halfway.
    var showTools by mutableStateOf(false)
    var tool by mutableStateOf<PdfTool?>(null)
    var toolInputs by mutableStateOf(emptyList<Uri>())
    var toolResult by mutableStateOf<ToolResult?>(null)
        private set

    /** The pages of the PDF being made from pictures, in order. Kept until the PDF is saved. */
    var imagePages by mutableStateOf(emptyList<ImagePage>())

    fun closeTools() {
        showTools = false
        if (bench != null) benchClose()
        tool = null
        toolInputs = emptyList()
        imagePages = emptyList()
    }

    fun addImages(uris: List<Uri>) {
        imagePages = imagePages + uris.map { ImagePage(it) }
    }

    fun moveImage(index: Int, by: Int) {
        val list = imagePages.toMutableList()
        if (index !in list.indices || index + by !in list.indices) return
        list.add(index + by, list.removeAt(index))
        imagePages = list
    }

    fun removeImage(index: Int) {
        imagePages = imagePages.filterIndexed { i, _ -> i != index }
    }

    fun editImage(index: Int, edit: ImageEdit) {
        imagePages = imagePages.mapIndexed { i, page -> if (i == index) page.copy(edit = edit) else page }
    }

    fun toolPicked(uris: List<Uri>) {
        val chosen = tool ?: return
        if (chosen == PdfTool.IMAGES_TO_PDF) {
            addImages(uris)
            return
        }
        if (chosen.inBench) {
            openBench(uris, chosen)
            return
        }
        if (!chosen.inReader) {
            toolInputs = uris
            return
        }
        if (busy) return
        closeTools()
        when (chosen) {
            PdfTool.ROTATE, PdfTool.REARRANGE -> load(editPagesAfter = true) { library.import(uris.first()) }
            else -> import(uris.first())
        }
    }

    var bench by mutableStateOf<Bench?>(null)
    /** The change the tool that was tapped asks about first; the screen clears it once shown. */
    var benchAsk by mutableStateOf<PdfTool?>(null)
    var benchMerge by mutableStateOf(emptyList<Uri>())

    private fun benchFolder() = File(getApplication<Application>().cacheDir, "bench")

    /** Copies [uri] into the workspace. Called off the main thread. */
    fun fetch(uri: Uri): File {
        val file = File(benchFolder(), "in-${System.nanoTime()}")
        getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { input.copyTo(it, COPY_BUFFER) }
        }
        return file
    }

    private fun openBench(uris: List<Uri>, chosen: PdfTool) {
        if (busy || uris.isEmpty()) return
        busy = true
        viewModelScope.launch {
            try {
                val made = withContext(Dispatchers.IO) {
                    benchFolder().deleteRecursively()
                    check(benchFolder().mkdirs())
                    val file = fetch(uris.first())
                    val locked = try {
                        PdfDoc.open(getApplication<Application>(), file).close()
                        false
                    } catch (e: PasswordRequired) {
                        true
                    }
                    Bench(uris.first(), nameOf(uris.first()), file, locked)
                }
                bench = made
                benchMerge = if (chosen == PdfTool.MERGE) uris else emptyList()
                benchAsk = chosen
            } catch (e: Throwable) {
                message = "Could not open that file. Is it a valid PDF?" to "تعذّرت قراءة هذا الملف."
            } finally {
                busy = false
            }
        }
    }

    /** Makes one change. [work] reads the file as it is now and writes the changed one. */
    fun benchApply(label: Pair<String, String>, password: String? = null, work: (File, File, (Float) -> Unit) -> Unit) {
        val now = bench ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            val out = File(benchFolder(), "step-${System.nanoTime()}.pdf")
            try {
                withContext(Dispatchers.IO) { work(now.current, out, ::report) }
                if (bench === now) bench = now.with(now.steps + BenchStep(label, out, password))
            } catch (e: ToolError) {
                out.delete()
                message = e.english to e.arabic
            } catch (e: Throwable) { // includes running out of memory on very large files
                out.delete()
                message = "That did not work. The file may be damaged or too large." to
                    "لم ينجح ذلك. قد يكون الملف تالفاً أو كبيراً جداً."
            } finally {
                busy = false
            }
        }
    }

    fun benchUndo() {
        val now = bench ?: return
        val last = now.steps.lastOrNull() ?: return
        last.file.delete()
        bench = now.with(now.steps.dropLast(1))
    }

    fun benchClose() {
        bench = null
        benchAsk = null
        benchMerge = emptyList()
        viewModelScope.launch(Dispatchers.IO) { benchFolder().deleteRecursively() }
    }

    fun closeDoc(doc: PdfDoc) {
        viewModelScope.launch { doc.close() }
    }

    /** Saves the changed file somewhere new, leaving the old one as it is. */
    fun benchSave(target: Uri) = benchWrite(
        onDone = { saved("Saved as a new file", "حُفظ كملف جديد", nameOf(target)) },
    ) { now, resolver ->
        resolver.openOutputStream(target, "wt")!!.use { out -> now.current.inputStream().use { it.copyTo(out, COPY_BUFFER) } }
    }

    /** Puts the changed file where the old one was, under the same name. */
    fun benchReplace() = benchWrite(
        onDone = { saved("Saved over the old file", "حُفظ مكان الملف القديم", bench?.name.orEmpty()) },
        failed = "Could not replace that file. Save it as a new file instead." to
            "تعذر استبدال الملف. احفظه كملف جديد.",
    ) { now, resolver ->
        try {
            resolver.openOutputStream(now.source, "wt")!!.use { out -> now.current.inputStream().use { it.copyTo(out, COPY_BUFFER) } }
        } catch (e: Throwable) {
            // Half a file is worse than none of the change: put the old one back.
            runCatching {
                resolver.openOutputStream(now.source, "wt")!!.use { out -> now.original.inputStream().use { it.copyTo(out) } }
            }
            throw e
        }
    }

    private fun benchWrite(
        onDone: () -> Unit,
        failed: Pair<String, String> = "The file could not be saved." to "تعذر حفظ الملف.",
        write: (Bench, android.content.ContentResolver) -> Unit,
    ) {
        val now = bench ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            val ok = withContext(NonCancellable + Dispatchers.IO) {
                runCatching { write(now, getApplication<Application>().contentResolver) }.isSuccess
            }
            busy = false
            if (ok) {
                onDone()
                benchClose()
            } else message = failed
        }
    }

    fun nameOf(uri: Uri): String = runCatching {
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "file"

    /** The size of a file in bytes, or null when the file does not say. */
    fun sizeOf(uri: Uri): Long? = runCatching {
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    }.getOrNull() ?: runCatching { uri.path?.let { File(it) }?.takeIf { it.isFile }?.length() }.getOrNull()

    fun moveInput(index: Int, by: Int) {
        val list = toolInputs.toMutableList()
        if (index !in list.indices || index + by !in list.indices) return
        list.add(index + by, list.removeAt(index))
        toolInputs = list
    }

    fun runTool(text: String) {
        val chosen = tool ?: return
        val pictures = imagePages
        val uris = if (chosen == PdfTool.IMAGES_TO_PDF) pictures.map { it.uri } else toolInputs
        if (uris.isEmpty() || busy) return
        busy = true
        viewModelScope.launch {
            val context = getApplication<Application>()
            val folder = File(context.cacheDir, "tools")
            try {
                val result = withContext(Dispatchers.IO) {
                    folder.deleteRecursively()
                    check(folder.mkdirs())
                    // Fetching the files is the first tenth of the bar, the work itself the rest.
                    val files = uris.mapIndexed { i, uri ->
                        File(folder, "in-$i").also { file ->
                            val size = runCatching { context.contentResolver.openFileDescriptor(uri, "r")!!.use { it.statSize } }.getOrDefault(-1L)
                            context.contentResolver.openInputStream(uri)!!.use { input ->
                                file.outputStream().use { copy(input, it, size, 0.1f * i / uris.size, 0.1f * (i + 1) / uris.size) }
                            }
                        }
                    }
                    val work = { done: Float -> report(0.1f + 0.9f * done) }
                    val out = File(folder, "out")
                    val first = files.first()
                    val sizeBefore = first.length()
                    when (chosen) {
                        PdfTool.IMAGES_TO_PDF -> PdfTools.imagesToPdf(files, out, pictures.map { it.edit }, work)
                        PdfTool.PDF_TO_IMAGES -> PdfTools.pdfToImages(first, out, work)
                        PdfTool.EXTRACT_IMAGES -> PdfTools.extractImages(first, out, work)
                        else -> error("Not a file tool")
                    }
                    files.forEach { it.delete() }
                    val base = nameOf(uris.first()).substringBeforeLast('.')
                    ToolResult(chosen, out, "$base-${chosen.suffix}", sizeBefore, out.length())
                }
                toolInputs = emptyList()
                toolResult = result
            } catch (e: ToolError) {
                message = e.english to e.arabic
            } catch (e: Throwable) { // includes running out of memory on very large files
                message = "That did not work. The file may be damaged or too large." to
                    "لم ينجح ذلك. قد يكون الملف تالفاً أو كبيراً جداً."
            } finally {
                busy = false
            }
        }
    }

    fun openBookSize(): Long? = open?.book?.id?.let { library.file(it).length() }

    var squeeze by mutableStateOf<Squeeze?>(null)
        private set
    private var squeezeJob: Job? = null

    /** How far the compression is, from 0 to 1. */
    var squeezed by mutableStateOf(0f)
        private set

    private fun squeezeFolder() = File(getApplication<Application>().cacheDir, "squeeze")

    fun startCompress() {
        val current = open ?: return
        if (current.locked || busy || squeeze != null) return
        finishTyping()
        stopSpeaking()
        squeeze = Squeeze.Choosing()
    }

    /** Compresses a copy to one side; the book itself is not touched until it is kept. */
    fun runCompress(level: CompressLevel) {
        val current = open ?: return
        if (squeeze !is Squeeze.Choosing) return
        val id = current.book.id
        squeezed = 0f
        squeeze = Squeeze.Working(level)
        squeezeJob = viewModelScope.launch {
            var made: Squeeze.Ready? = null
            try {
                withContext(Dispatchers.IO) {
                    val folder = squeezeFolder()
                    folder.deleteRecursively()
                    check(folder.mkdirs())
                    val source = library.file(id)
                    val out = File(folder, "$id-${System.nanoTime()}.pdf")
                    val report = PdfTools.compress(source, out, level) {
                        ensureActive() // this is where Cancel takes hold
                        squeezed = it
                    }
                    val before = PdfDoc.open(getApplication<Application>(), source)
                    val after = PdfDoc.open(getApplication<Application>(), out)
                    made = Squeeze.Ready(level, out, before, after, source.length(), out.length(), report.pagesAsPictures)
                }
                squeeze = made
            } catch (e: CancellationException) {
                made?.let { release(it) }
                throw e
            } catch (e: ToolError) {
                squeeze = Squeeze.Choosing(e.english to e.arabic)
            } catch (e: Throwable) { // includes running out of memory on very large files
                squeeze = Squeeze.Choosing(
                    "That did not work. The file may be damaged or too large." to
                        "لم ينجح ذلك. قد يكون الملف تالفاً أو كبيراً جداً.",
                )
            }
        }
    }

    private fun release(ready: Squeeze.Ready) {
        viewModelScope.launch {
            ready.before.close()
            ready.after.close()
        }
    }

    /** Leaves "Compress file"; whatever was made is thrown away and the book stays as it was. */
    fun dropCompress() {
        squeezeJob?.cancel()
        (squeeze as? Squeeze.Ready)?.let {
            release(it)
            it.file.delete()
        }
        squeeze = null
    }

    /** The compressed file takes the place of the one in the app, under the same name. */
    fun keepCompressed() {
        val current = open ?: return
        val ready = squeeze as? Squeeze.Ready ?: return
        if (busy) return
        busy = true
        squeeze = null
        release(ready)
        flush() // the page being read is saved before the book is opened again
        val id = current.book.id
        viewModelScope.launch {
            var done = false
            try {
                withContext(Dispatchers.IO) { library.replaceWithCompressed(id, ready.file) }
                done = true
            } catch (e: Throwable) {
                message = "Could not save the compressed file. Your file is unchanged." to
                    "تعذر حفظ الملف المضغوط. ملفك لم يتغير."
            } finally {
                ready.file.delete()
                busy = false
            }
            if (done) {
                saved("Compressed and saved", "تم الضغط والحفظ")
                load { checkNotNull(library.book(id)) }
            }
        }
    }

    /** The compressed file goes on the shelf beside this one, which stays as it is. */
    fun saveCompressedCopy(suffix: String) {
        val current = open ?: return
        val ready = squeeze as? Squeeze.Ready ?: return
        if (busy) return
        busy = true
        squeeze = null
        release(ready)
        flush()
        viewModelScope.launch {
            try {
                val copy = withContext(Dispatchers.IO) { library.addCompressedCopy(current.book.id, ready.file, suffix) }
                saved("Saved in your library", "حُفظ في مكتبتك", copy.name)
            } catch (e: Throwable) {
                message = "Could not save the copy." to "تعذر حفظ النسخة."
            } finally {
                ready.file.delete()
                busy = false
            }
        }
    }

    fun saveToolResult(target: Uri?) {
        val result = toolResult ?: return
        toolResult = null
        val context = getApplication<Application>()
        if (target == null) {
            result.file.delete()
            return
        }
        busy = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(target, "wt")!!.use { out ->
                        result.file.inputStream().use { copy(it, out, result.file.length()) }
                    }
                }.onFailure { runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) } }
                    .isSuccess.also { result.file.delete() }
            }
            if (ok && result.tool == PdfTool.IMAGES_TO_PDF) imagePages = emptyList()
            if (ok) saved("File saved", "تم حفظ الملف") else message = "The file could not be saved." to "تعذر حفظ الملف."
            busy = false
        }
    }

    /** Adds a page like the last one to the end of a note, and goes to it. */
    fun addNotePage() {
        val current = open ?: return
        val plan = runCatching { Pages.decode(current.book.plan) }.getOrNull()
        val last = plan?.lastOrNull()?.takeIf { it.source in PageRef.PAPERS }
        val count = current.doc.pageCount
        arrange(goTo = count) { PageOp.Add(count, listOf(last?.copy(turn = 0) ?: PageRef(PageRef.BLANK))) }
    }

    /** True for a page added in JoyfulNotes, which may be taken out again. */
    fun isAddedPage(index: Int): Boolean {
        val current = open ?: return false
        if (current.locked || current.book.plan.isEmpty()) return false
        return runCatching { Pages.canDelete(Pages.decode(current.book.plan), index) }.getOrDefault(false)
    }

    /** Changes the pages of the open book. The file you added is never touched. */
    fun editPages(op: PageOp) = arrange { op }

    fun addPdfPages(at: Int, uri: Uri) = arrange { id ->
        val (name, count) = library.addPdf(id, uri)
        PageOp.Add(at, List(count) { PageRef(name, it) })
    }

    private fun arrange(goTo: Int? = null, make: (String) -> PageOp) {
        finishTyping()
        val current = open ?: return
        if (current.locked || busy) return
        val id = current.book.id
        val aspects = current.doc.aspects
        busy = true
        searchJob?.cancel()
        stopSpeaking()
        viewModelScope.launch {
            try {
                val made = withContext(Dispatchers.IO) { make(id) }
                // The book can be closed while this waits. Closing clears the marks in memory, so
                // carrying on would save that empty set over the book's ink.
                if (open?.session !== current.session) return@launch
                if (made is PageOp.Delete && aspects.size <= 1) return@launch
                val before = current.book.plan.ifEmpty { Pages.encode(Pages.original(aspects.size)) }
                val (currentPlan, op) = withContext(Dispatchers.IO) {
                    // Sizes come from the open file, so it is not read again just to measure it.
                    val (sized, change) = sizedFrom(current.doc, Pages.decode(before), made)
                    pinPaperSizes(sized, change) { library.base(id, current.book.plan) }
                }
                if (open?.session !== current.session) return@launch
                // Protect source PDF pages at the model boundary as well as in the UI.
                if (op is PageOp.Delete && !Pages.canDelete(currentPlan, op.page)) {
                    message = "Only pages added in JoyfulNotes can be deleted." to "يمكن حذف الصفحات المضافة داخل JoyfulNotes فقط."
                    return@launch
                }
                val plan = Pages.apply(currentPlan, op)
                val moved = Pages.remap(marks.toMap(), op) { aspects[it] }
                val at = (goTo ?: Pages.follow(page, op) ?: page).coerceIn(0, plan.lastIndex)
                val encoded = Pages.encode(plan)
                // A bookmark goes with its page; one on a deleted page goes too.
                val shifted = bookmarks.mapNotNull { b -> Pages.follow(b.page, op)?.let { BookmarkEntity(b.bookId, it, b.name, b.added) } }
                val (doc, fields) = withContext(Dispatchers.IO) {
                    library.arrange(id, encoded, plan.size, at, moved, shifted)
                    // Blank paper brings no form fields: a file without any still has none, unread.
                    val imports = op is PageOp.Add && op.pages.any { it.source !in PageRef.PAPERS }
                    val found = if (current.session.fields.isEmpty() && !imports) emptyList() else fieldsOf(id, encoded)
                    if (found.isNotEmpty()) runCatching { writeFilled(id, encoded, library.formValues(id)) }
                    PdfDoc.open(getApplication<Application>(), library.current(id, encoded)) to found
                }
                // Left the book while the pages were being saved: the change is stored, do not reopen it.
                if (open?.session !== current.session) {
                    doc.close()
                    return@launch
                }
                marks.clear()
                marks.putAll(moved)
                bookmarks = shifted.sortedBy { it.page }
                // Steps before a page change refer to the old pages.
                history.clear()
                refreshHistory()
                page = at
                val session = Session(TextLayer(doc))
                session.fields = fields
                open = OpenBook(current.book.copy(plan = encoded, pages = plan.size), doc, session)
                current.doc.close()
            } catch (e: Throwable) {
                message = "Could not change the pages of this file." to "تعذر تغيير صفحات هذا الملف."
            } finally {
                busy = false
            }
        }
    }

    /** Gives paper pages still without a size the one they, or the page before a new one, are shown at. */
    private fun sizedFrom(doc: PdfDoc, plan: List<PageRef>, op: PageOp): Pair<List<PageRef>, PageOp> {
        fun sized(ref: PageRef, page: Int, turn: Int): PageRef {
            if (ref.source !in PageRef.PAPERS || (ref.widthPt > 0f && ref.heightPt > 0f)) return ref
            val (wide, high) = doc.size(page) ?: return ref
            val (w, h) = if (turn % 2 == 0) wide to high else high to wide
            return if (w in 1f..1440f && h in 1f..1440f) ref.copy(widthPt = w, heightPt = h) else ref
        }
        val pinned = plan.mapIndexed { i, ref -> sized(ref, i, ref.turn) }
        val next = if (op is PageOp.Add) {
            op.copy(pages = op.pages.map { sized(it, (op.at - 1).coerceIn(0, plan.lastIndex), 0) })
        } else op
        return pinned to next
    }

    fun createNote(title: String, template: String, backgroundArgb: Int, widthPt: Float, heightPt: Float) =
        load { library.createNote(title, template, backgroundArgb, widthPt, heightPt) }

    fun import(uri: Uri) = load { library.import(uri, ::report) }

    fun reopen(book: Book) = load {
        library.opened(book.id)
        book
    }

    fun unlock(password: String) {
        val request = passwordRequest ?: return
        passwordRequest = null
        load(password) { request.book }
    }

    private fun load(password: String? = null, editPagesAfter: Boolean = false, find: suspend () -> Book) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            var found: Book? = null
            try {
                val book = withContext(Dispatchers.IO) { web.apply(find()) }
                found = book
                // A structured note opens on its records, not on the pages printed from them.
                val records = withContext(Dispatchers.IO) { library.table(book.id) }
                if (records != null) {
                    close()
                    library.opened(book.id)
                    table = TableSession(book, records) { library.saveTable(book.id, it) }
                    return@launch
                }
                val doc: PdfDoc
                val saved: Map<Int, PageMarks>
                val marked: List<BookmarkEntity>
                withContext(Dispatchers.IO) {
                    doc = PdfDoc.open(getApplication<Application>(), library.current(book.id, book.plan), password)
                    saved = library.loadMarks(book.id)
                    marked = library.bookmarks(book.id)
                }
                close()
                marks.putAll(saved)
                bookmarks = marked
                rtl = direction(book)
                page = book.page.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
                val session = Session(TextLayer(doc))
                val counted = book.copy(pages = doc.pageCount)
                library.opened(book.id, doc.pageCount)
                // Each book comes back the way it was being viewed.
                book.swipe?.let { settings.swipe = it }
                book.fitPage?.let { settings.fitPage = it }
                open = OpenBook(counted, doc, session, locked = password != null)
                keepTab(book.id)
                editingPages = editPagesAfter && password == null
                // Locked files are read as they are: no form filling or export.
                if (password == null) findFields(book, session)
            } catch (e: PasswordRequired) {
                passwordRequest = found?.let { PasswordRequest(it, e.wrong) }
            } catch (e: Exception) {
                message = "Could not open that file. Is it a valid PDF?" to "تعذّرت قراءة هذا الملف."
            } finally {
                busy = false
            }
        }
    }

    /**
     * Looking for form fields means reading the whole file, so it waits until the book is on screen.
     * A file once found to have none is not read again.
     */
    private fun findFields(book: Book, session: Session) = viewModelScope.launch {
        val found = withContext(Dispatchers.IO) {
            runCatching {
                if (library.hasNoForm(book.id, book.plan)) return@runCatching null
                val fields = fieldsOf(book.id, book.plan)
                if (fields.isEmpty()) {
                    library.noteNoForm(book.id, book.plan)
                    return@runCatching null
                }
                // The first time, the file is shown again with its fields drawn in.
                val redrawn = !library.filled(book.id).exists() &&
                    runCatching { writeFilled(book.id, book.plan, library.formValues(book.id)) }.isSuccess
                fields to if (redrawn) PdfDoc.open(getApplication<Application>(), library.filled(book.id)) else null
            }.getOrNull()
        } ?: return@launch
        val (fields, doc) = found
        val current = open
        if (current == null || current.session !== session) {
            doc?.close()
            return@launch
        }
        session.fields = fields
        if (doc != null) {
            session.text.doc = doc
            open = OpenBook(current.book, doc, session, locked = current.locked)
            current.doc.close()
        }
    }

    private fun tabIds() = settings.tabs.split(',').filter { it.isNotEmpty() }

    private fun keepTab(id: String) {
        // Without tabs only the book in hand is remembered, so switching them on starts clean.
        val ids = if (settings.multiTabs) tabIds() else emptyList()
        if (!settings.multiTabs) settings.tabs = id
        else if (id !in ids) settings.tabs = (ids + id).takeLast(MAX_TABS).joinToString(",")
    }

    /** The open books that are still on the shelf. */
    fun tabs(): List<Book> = tabIds().mapNotNull { id ->
        open?.book?.takeIf { it.id == id } ?: recent?.firstOrNull { it.id == id }
    }

    var side by mutableStateOf<SideBook?>(null)
        private set
    /** The tools are on the book in the floating window; [side] then holds the one underneath. */
    var swapped by mutableStateOf(false)
        private set
    val window = SideView()

    fun openSide(book: Book) {
        val shown = open ?: return
        viewModelScope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    val fields = if (library.hasNoForm(book.id, book.plan)) emptyList() else fieldsOf(book.id, book.plan)
                    if (fields.isEmpty()) library.noteNoForm(book.id, book.plan)
                    if (fields.isNotEmpty() && !library.filled(book.id).exists()) {
                        runCatching { writeFilled(book.id, book.plan, library.formValues(book.id)) }
                    }
                    val doc = PdfDoc.open(getApplication<Application>(), library.current(book.id, book.plan), null)
                    val session = Session(TextLayer(doc))
                    session.fields = fields
                    SideBook(
                        OpenBook(book.copy(pages = doc.pageCount), doc, session), library.loadMarks(book.id), History(),
                        library.bookmarks(book.id), book.page.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0)), direction(book),
                    )
                }
                // The first book may have been closed, or the tools handed over, while this one was opening.
                if (open !== shown) {
                    found.open.doc.close()
                    return@launch
                }
                closeSide()
                window.fresh(found.page)
                side = found
            } catch (e: PasswordRequired) {
                message = "A locked PDF cannot be opened as a second file." to "لا يمكن فتح ملف محمي كملف ثانٍ."
            } catch (e: Exception) {
                message = "Could not open that file. Is it a valid PDF?" to "تعذّرت قراءة هذا الملف."
            }
        }
    }

    /**
     * Hands every tool to the other open book: the one that was being worked on waits, with its undo
     * steps and place, until the tools come back.
     */
    fun swapSide(at: Int? = null) {
        val other = side ?: return
        val current = open ?: return
        if (busy || squeeze != null) return
        endSearch()
        stopSpeaking()
        current.session.apply {
            clearPicks()
            picking = false
            held = null
            wheel = false
            focus = false
            textView = false
        }
        flush()
        copyOnLeaving(current)
        val mine = SideBook(current, marks.toMap(), history, bookmarks, page, rtl)
        marks.clear()
        marks.putAll(other.marks)
        history = other.history
        bookmarks = other.bookmarks
        rtl = other.rtl
        page = at ?: other.page
        open = other.open
        side = mine
        swapped = !swapped
        window.fresh(mine.page)
        calc.minimized = true
        open?.session?.pins?.forEach { it.folded = true }
        refreshHistory()
    }

    /** Puts a piece cut from this file onto the other open one, and hands the tools to it. */
    fun sendAcross(image: Bitmap) {
        val other = side ?: return
        val current = open ?: return
        if (busy || squeeze != null) return
        val id = System.currentTimeMillis()
        val name = "snip-$id.jpg"
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val folder = File(getApplication<Application>().filesDir, "snips").apply { mkdirs() }
                    val shrink = minOf(1f, SNIP_SIDE / maxOf(image.width, image.height).toFloat())
                    val small = if (shrink == 1f) image else Bitmap.createScaledBitmap(
                        image, (image.width * shrink).toInt().coerceAtLeast(1), (image.height * shrink).toInt().coerceAtLeast(1), true,
                    )
                    File(folder, name).outputStream().use { check(small.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
                }.isSuccess
            }
            if (side !== other || open !== current) return@launch
            if (!saved) {
                message = "Could not save that piece. Is the phone full?" to "تعذّر حفظ القطعة. هل ذاكرة الهاتف ممتلئة؟"
                return@launch
            }
            val target = if (swapped) window.underPage else window.page
            swapSide(target)
            val session = open?.session ?: return@launch
            if (session === current.session) return@launch
            val ratio = image.height / image.width.toFloat()
            // Six tenths of the page wide, less if that would make it very tall.
            val wide = minOf(0.6f, 0.7f / ratio)
            val note = Note(id, NoteType.IMAGE, x = (1f - wide) / 2, y = 0.08f, w = wide, ratio = ratio, audio = name)
            edit(page) { it.copy(notes = it.notes + note) }
            settings.tool = Tool.SELECT
            session.selection = Selection(page, emptySet(), setOf(id))
            message = "Placed on the other file. Drag it where you want it." to "وُضعت على الملف الآخر. اسحبها إلى حيث تريد."
        }
    }

    fun closeSide() {
        if (swapped && open != null) swapSide()
        dropSide()
    }

    private fun dropSide() {
        val old = side ?: return
        side = null
        swapped = false
        viewModelScope.launch { old.open.doc.close() }
    }

    fun openTab(book: Book) = load { book }

    fun closeTab(book: Book) {
        val shown = tabs()
        val at = shown.indexOfFirst { it.id == book.id }
        settings.tabs = tabIds().filter { it != book.id }.joinToString(",")
        if (open?.book?.id != book.id) return
        val next = shown.getOrNull(at + 1) ?: shown.getOrNull(at - 1)
        if (next != null) openTab(next) else close()
    }

    /** A new table: the columns of the chosen kind, and a few empty rows ready to type into. */
    fun createTable(title: String, letter: Boolean, kind: String) = load {
        val arabic = settings.arabic
        fun say(english: String, other: String) = if (arabic) other else english
        fun words(name: String, width: Int) = Triple(name, ColumnType.TEXT, width)
        val yesNo = listOf(say("Yes", "نعم"), say("No", "لا"))
        val columns = when (kind) {
            "expenses" -> listOf(
                // Narrow enough that all three are in sight on a phone, so no title is cut in half.
                words(say("Item", "البند"), 118), Triple(say("Amount", "المبلغ"), ColumnType.NUMBER, 90),
                Triple(say("Date", "التاريخ"), ColumnType.DATE, 108),
            )
            "tasks" -> listOf(
                words(say("Task", "المهمة"), 138), Triple(say("Done?", "تمت؟"), ColumnType.CHOICE, 72),
                Triple(say("Due", "الموعد"), ColumnType.DATE, 106),
            )
            "contacts" -> listOf(words(say("Name", "الاسم"), 150), words(say("Phone", "الهاتف"), 140), words(say("Notes", "ملاحظات"), 180))
            "study" -> listOf(
                words(say("Subject", "المادة"), 138), Triple(say("Date", "التاريخ"), ColumnType.DATE, 106),
                Triple(say("Done?", "تمت؟"), ColumnType.CHOICE, 72),
            )
            else -> listOf(words(say("Name", "الاسم"), 150), words(say("Notes", "ملاحظات"), 200))
        }
        var start = Table(emptyList(), letter = letter)
        columns.forEach { (name, type, width) ->
            start = start.addColumn(name, type, choices = if (type == ColumnType.CHOICE) yesNo else emptyList())
            start = start.change(start.columns.last().copy(width = width))
        }
        repeat(3) { start = start.addRow() }
        library.createTable(title, start, arabic)
    }

    fun renameTable(name: String) {
        val session = table ?: return
        val book = recent?.firstOrNull { it.id == session.id } ?: return
        val clean = name.replace('/', '-').replace('\\', '-').take(120)
        if (clean.isBlank() || clean == session.title) return
        session.name = "$clean.pdf"
        session.stale = true
        library.describe(book.copy(name = session.name))
    }

    fun closeTable() {
        val session = table ?: return
        printTable(session)
        library.refreshReminders()
        table = null
    }

    /** Brings the PDF on the shelf (its cover, sharing, backup) up to date. */
    private fun printTable(session: TableSession) {
        if (!session.stale) return
        session.stale = false
        library.printTable(session.id, session.title, session.table, settings.arabic)
    }

    /** Makes a PDF of what is shown, then hands it over; [use] runs on the screen's thread. */
    fun tablePdf(look: Look, use: suspend (File, String) -> Unit) {
        val session = table ?: return
        val data = session.table
        val arabic = settings.arabic
        val context = getApplication<Application>()
        busy = true
        viewModelScope.launch {
            try {
                val name = session.title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").ifBlank { "Table" } + ".pdf"
                val file = withContext(Dispatchers.IO) {
                    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
                    folder.listFiles()?.forEach { it.delete() }
                    File(folder, name).also { writeTablePdf(it, session.title, data, arabic, look) }
                }
                use(file, name)
            } catch (e: Throwable) {
                message = "Export failed." to "فشل التصدير."
            }
            busy = false
        }
    }

    fun saveTablePdf(look: Look, target: Uri) = tablePdf(look) { file, _ ->
        withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openOutputStream(target, "wt")!!.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
        }
        saved("PDF saved", "تم حفظ الملف")
    }

    fun shareTablePdf(look: Look, use: (Uri, String) -> Unit) = tablePdf(look) { file, name ->
        val context = getApplication<Application>()
        use(FileProvider.getUriForFile(context, context.packageName + ".shared", file), name)
    }

    fun close() {
        closeTable()
        dropCompress()
        editingPages = false
        val current = open ?: return
        calculator = false
        calc.forgetPlace()
        flush()
        copyOnLeaving(current)
        searchJob?.cancel()
        stopSpeaking()
        voice.release()
        // Both books are saved already; only the one in hand needed its last copy.
        dropSide()
        open = null
        marks.clear()
        history.clear()
        refreshHistory()
        viewModelScope.launch { current.doc.close() }
    }

    fun remove(book: Book) = library.remove(book.id)
    fun erase(book: Book) = library.erase(book.id)
    // Clearing recent imports must never hide app-created notes without a restore screen.
    fun clearAll() = recent.orEmpty().filterNot { it.isNote }.forEach { library.remove(it.id) }
    fun update(book: Book) = library.describe(book)

    fun coverFile(book: Book) = library.cover(book.id)
    fun isTable(book: Book) = library.isTable(book.id)

    /** A small picture of the first page for the library. */
    suspend fun cover(book: Book): Bitmap? = withContext(Dispatchers.IO) {
        val file = library.cover(book.id)
        if (file.exists()) return@withContext BitmapFactory.decodeFile(file.path)
        runCatching {
            val doc = PdfDoc.open(getApplication<Application>(), library.current(book.id, book.plan))
            val image = doc.render(0, 320, Priority.THUMBNAIL)
            doc.close()
            image?.also { bitmap -> file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        }.getOrNull()
    }

    fun onPage(index: Int) {
        page = index
    }

    /**
     * Which way a book reads: what was picked by hand, or else right to left when it is named in Arabic.
     * A saved "right to left" from before picks were remembered is kept.
     */
    private fun direction(book: Book): Boolean =
        if ("|${book.id}|" in settings.directionPicked) book.rtl else book.rtl || namedInArabic(book.name)

    fun setDirection(value: Boolean) {
        rtl = value
        open?.book?.id?.let { if ("|$it|" !in settings.directionPicked) settings.directionPicked += "$it|" }
        flush()
    }

    fun marksOf(pageIndex: Int) = marks[pageIndex] ?: PageMarks()

    /** Records one finished change to a page. */
    fun commit(pageIndex: Int, before: PageMarks, after: PageMarks) {
        marks[pageIndex] = after
        history.push(pageIndex, before, after)
        refreshHistory()
        save(pageIndex, after)
        keepOnPhone()
    }

    fun edit(pageIndex: Int, change: (PageMarks) -> PageMarks) {
        val before = marksOf(pageIndex)
        commit(pageIndex, before, change(before))
    }

    // ---- Self-test with tape ----

    fun hasTape() = marks.values.any { page -> page.strokes.any { it.kind == Kind.TAPE } }

    /** Covers every tape again and asks about them one at a time. */
    fun startQuiz(missesOnly: Boolean = false) {
        val session = open?.session ?: return
        finishTyping()
        val quiz = TapeQuiz.of(marks, missesOnly)
        if (quiz.cards.isEmpty()) {
            message = "Cover an answer with tape first: Highlighter, then Tape." to "غطِّ إجابة بالشريط أولاً: قلم التمييز ثم الشريط."
            return
        }
        if (session.quiz == null) session.toolBeforeQuiz = settings.tool
        // A finger moves the page during a test instead of drawing on it.
        settings.tool = Tool.READ
        session.revealed = emptySet()
        session.inkView = 0
        session.clearPicks()
        calculator = false
        session.quiz = quiz
    }

    fun revealCard() {
        val session = open?.session ?: return
        val quiz = session.quiz ?: return
        val card = quiz.card ?: return
        card.find(marksOf(card.page))?.let { session.revealed = session.revealed + it }
        session.quiz = quiz.reveal()
    }

    /** A tape lifted by tapping it counts as asking for the answer. */
    fun quizPeeked(tape: Stroke) {
        val session = open?.session ?: return
        val quiz = session.quiz ?: return
        if (quiz.card?.points === tape.points) session.quiz = quiz.reveal()
    }

    /** Turns the tape green or red, covers it again and moves on. */
    fun markCard(knew: Boolean) {
        val session = open?.session ?: return
        val quiz = session.quiz ?: return
        val card = quiz.card ?: return
        val tape = card.find(marksOf(card.page))
        if (tape != null) {
            session.revealed = session.revealed - tape
            val grade = if (knew) KNEW else MISSED
            if (tape.grade != grade) edit(card.page) { marks ->
                marks.copy(strokes = marks.strokes.map { if (it === tape) tape.graded(grade) else it })
            }
        }
        session.quiz = quiz.answer(knew)
    }

    /** Puts every tested tape back in its own colour. */
    fun clearGrades() {
        open?.session?.revealed = emptySet()
        marks.keys.toList().forEach { page ->
            if (marksOf(page).strokes.any { it.grade != UNTESTED }) edit(page) { marks ->
                marks.copy(strokes = marks.strokes.map { if (it.grade != UNTESTED) it.graded(UNTESTED) else it })
            }
        }
    }

    fun endQuiz(session: Session? = open?.session) {
        if (session?.quiz == null) return
        session.quiz = null
        session.revealed = emptySet()
        session.toolBeforeQuiz?.let { settings.tool = it }
    }

    /** Shows [which] if it never has been and no other hint is up; returns whether it did. */
    fun offerHint(which: Hint): Boolean {
        val seen = settings.hintsSeen.split(',')
        if (hint != null || which.name in seen) return false
        settings.hintsSeen = (seen + which.name).filter { it.isNotEmpty() }.joinToString(",")
        hint = which
        return true
    }

    fun closeHint() {
        hint = null
    }

    fun undo(): Int? = finishTyping().let { history.undo() }?.let { restore(it.page, it.before) }
    fun redo(): Int? = history.redo()?.let { restore(it.page, it.after) }

    private fun restore(pageIndex: Int, value: PageMarks): Int {
        open?.session?.clearPicks()
        marks[pageIndex] = value
        refreshHistory()
        save(pageIndex, value)
        keepOnPhone()
        return pageIndex
    }

    private fun refreshHistory() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    /** Ink is saved into PDFs that came from somewhere; a book of your own has no other file. */
    private fun savesInk(current: OpenBook): Boolean {
        val source = current.book.source
        if (current.book.isNote || current.locked) return false
        if (!source.startsWith("content:") && !source.startsWith("file:")) return false
        return settings.inkIntoFile || !isOnPhone(source)
    }

    /** Saves now rather than in a moment, as the tools are leaving this book. */
    private fun copyOnLeaving(current: OpenBook) {
        keepJob?.cancel()
        val generation = ++keepGeneration
        if (keepDirty && savesInk(current)) {
            val copy = marks.toMap()
            viewModelScope.launch { copyToPhone(current, copy, generation) }
        }
        // Dirty state belongs to this book only; never carry it into the next one.
        keepDirty = false
        toldAboutCopy.remove(current.book.id)
    }

    private var keepJob: Job? = null
    private var keepDirty = false
    private var keepGeneration = 0L
    private val keepCopyMutex = Mutex()
    private val toldAboutCopy = mutableSetOf<String>()

    /**
     * A few seconds after you stop writing, and again when you close the book, the ink is saved into
     * the PDF itself under its own name. Where that file cannot be written, the same name goes to
     * Documents/JoyfulNotes instead.
     */
    private fun keepOnPhone() {
        val current = open ?: return
        if (!savesInk(current)) return
        keepDirty = true
        val generation = ++keepGeneration
        keepJob?.cancel()
        val copy = marks.toMap()
        keepJob = viewModelScope.launch {
            delay(4000)
            copyToPhone(current, copy, generation)
        }
    }

    /**
     * Serializes writes and ignores stale completions. A slow older export must never overwrite
     * a newer snapshot or mark the document clean while a newer save is still pending.
     */
    private suspend fun copyToPhone(
        current: OpenBook,
        copy: Map<Int, PageMarks>,
        generation: Long,
    ) = keepCopyMutex.withLock {
        if (generation != keepGeneration) return@withLock
        val app = getApplication<Application>()
        val id = current.book.id
        // True: into the file itself. False: beside it, in Documents. Null: not saved.
        val inPlace = withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                val temp = File.createTempFile("keep", ".pdf", app.cacheDir)
                try {
                    if (!makeExport(current, copy, false, temp)) return@runCatching null
                    if (generation != keepGeneration) return@runCatching null
                    // Filled forms and moved pages would change the original for good, so they go beside it.
                    val onlyInk = current.book.plan.isEmpty() && !library.filled(id).exists()
                    if (settings.inkIntoFile && onlyInk && library.writeIntoOriginal(id, current.book.source, temp)) {
                        return@runCatching true
                    }
                    val base = current.book.name.replace(Regex("(?i)\\.pdf$"), "").replace('/', '-').replace('\\', '-')
                        .take(100).ifBlank { "document" }
                    PhoneCopy.write(app, id, "$base.pdf", temp) ?: return@runCatching null
                    library.noteSavedAs(id, temp)
                    false
                } finally {
                    temp.delete()
                }
            }.getOrNull()
        }
        if (inPlace != null && generation == keepGeneration) {
            keepDirty = false
            if (toldAboutCopy.add(id)) {
                if (inPlace) saved("Saved into your file", "حُفظ داخل ملفك", current.book.name)
                else saved("Saved on your phone", "حُفظ على هاتفك", PhoneCopy.location(app) + " · " + current.book.name)
            }
        }
    }

    private fun save(pageIndex: Int, value: PageMarks) {
        val id = open?.book?.id ?: return
        library.savePage(id, pageIndex, value)
    }

    /** Remembers where you are; used when leaving the book or the app. */
    /** Opens typed writing on the page itself. */
    var lastFont = 0 // new writing starts in the typeface used last

    fun startTyping(page: Int, start: Note) {
        finishTyping()
        val note = if (start.text.isEmpty()) start.copy(font = lastFont) else start
        val session = open?.session ?: return
        session.inkView = 0
        session.clearPicks()
        session.composing = Composing(page, note)
    }

    /** Puts what was typed on its page as one step that can be undone. */
    fun finishTyping(delete: Boolean = false) {
        val session = open?.session ?: return
        val composing = session.composing ?: return
        session.composing = null
        val note = composing.note
        val before = marksOf(composing.page)
        val keep = !delete && note.text.isNotBlank()
        val old = before.notes.firstOrNull { it.id == note.id }
        val notes = when {
            !keep -> before.notes.filterNot { it.id == note.id }
            old == null -> before.notes + note
            else -> before.notes.map { if (it.id == note.id) note else it }
        }
        if (notes != before.notes) commit(composing.page, before, before.copy(notes = notes))
    }

    /** Swaps the text being typed for a signature or a voice note at the same place. */
    fun otherNote(type: NoteType) {
        val session = open?.session ?: return
        val composing = session.composing ?: return
        finishTyping()
        val note = composing.note.copy(id = System.currentTimeMillis(), type = type, text = "", runs = emptyList(), w = 0.4f)
        session.draft = Draft(composing.page, note, true)
    }

    fun flush() {
        table?.let { printTable(it) }
        finishTyping()
        val current = open ?: return
        library.savePosition(current.book.id, page, rtl, settings.swipe, settings.fitPage)
    }

    /** Writes the exported PDF into [target]; false if there was nothing to write. */
    private fun makeExport(current: OpenBook, copy: Map<Int, PageMarks>, onlyMarked: Boolean, target: File): Boolean {
        val written = exportWithInk(library.current(current.book.id, current.book.plan), copy, target, onlyMarked)
        return written > 0
    }

    fun export(target: Uri, onlyMarked: Boolean = false) {
        finishTyping()
        val current = open ?: return
        if (current.locked) {
            message = "Locked PDFs cannot be exported." to "لا يمكن تصدير ملفات محمية بكلمة مرور."
            return
        }
        val copy = marks.toMap()
        busy = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val temp = File.createTempFile("export", ".pdf", app.cacheDir)
                    try {
                        val any = makeExport(current, copy, onlyMarked, temp)
                        if (any) {
                            app.contentResolver.openOutputStream(target, "wt")!!.use { out ->
                                temp.inputStream().use { copy(it, out, temp.length()) }
                            }
                            if (!onlyMarked) library.noteSavedAs(current.book.id, temp)
                        }
                        any
                    } finally {
                        temp.delete()
                    }
                }
                if (ok) saved("PDF saved", "تم حفظ الملف", current.book.name)
                else message = "No page has ink or notes yet." to "لا توجد صفحة عليها رسم أو ملاحظات بعد."
            } catch (e: Throwable) { // includes running out of memory on very large files
                message = "Export failed. Encrypted or damaged PDFs cannot be exported." to
                    "فشل التصدير. لا يمكن تصدير ملفات PDF المشفرة أو التالفة."
            }
            busy = false
        }
    }

    /** Makes the exported PDF where other apps can be allowed to read it, for the share sheet. */
    fun shareExport(onlyMarked: Boolean, use: (Uri, String) -> Unit) {
        finishTyping()
        val current = open ?: return
        if (current.locked) {
            message = "Locked PDFs cannot be exported." to "لا يمكن تصدير ملفات محمية بكلمة مرور."
            return
        }
        val copy = marks.toMap()
        val context = getApplication<Application>()
        busy = true
        viewModelScope.launch {
            try {
                val made = withContext(Dispatchers.IO) {
                    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
                    folder.listFiles()?.forEach { it.delete() }
                    val name = current.book.name.removeSuffix(".pdf").replace(Regex("[^\\p{L}\\p{N} ._-]"), "").ifBlank { "document" } + ".pdf"
                    val file = File(folder, name)
                    if (makeExport(current, copy, onlyMarked, file)) {
                        FileProvider.getUriForFile(context, context.packageName + ".shared", file) to name
                    } else null
                }
                if (made != null) use(made.first, made.second)
                else message = "No page has ink or notes yet." to "لا توجد صفحة عليها رسم أو ملاحظات بعد."
            } catch (e: Throwable) {
                message = "Export failed. Encrypted or damaged PDFs cannot be exported." to
                    "فشل التصدير. لا يمكن تصدير ملفات PDF المشفرة أو التالفة."
            }
            busy = false
        }
    }

    /** Fills one form field and reopens the filled copy. The original file is kept as it was. */
    fun setField(field: FormField, value: String) {
        val current = open ?: return
        val id = current.book.id
        busy = true
        viewModelScope.launch {
            try {
                val doc = withContext(Dispatchers.IO) {
                    val values = library.formValues(id) + (field.name to value)
                    writeFilled(id, current.book.plan, values)
                    library.saveFormValues(id, values)
                    PdfDoc.open(getApplication<Application>(), library.filled(id))
                }
                current.session.text.doc = doc
                current.session.fields = withContext(Dispatchers.IO) { fieldsOf(id, current.book.plan) }
                open = OpenBook(current.book, doc, current.session)
                current.doc.close()
            } catch (e: Exception) {
                message = "Could not fill in that field." to "تعذّر ملء هذا الحقل."
            }
            busy = false
        }
    }

    /** Fields come from the untouched original, with the saved values on top. */
    private fun fieldsOf(id: String, plan: String): List<FormField> {
        val values = library.formValues(id)
        return readFields(library.base(id, plan)).map { it.copy(value = values[it.name] ?: it.value) }
    }

    private fun writeFilled(id: String, plan: String, values: Map<String, String>) {
        val temp = File(library.filled(id).path + ".tmp")
        fillForm(library.base(id, plan), values, temp)
        check(temp.renameTo(library.filled(id)))
    }

    fun search(query: String) {
        val current = open ?: return
        val session = current.session
        searchJob?.cancel()
        session.query = query
        session.hits = emptyList()
        session.hit = 0
        session.searched = 0
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(350)
            for (i in 0 until current.doc.pageCount) {
                val text = session.text.page(i)
                val found = withContext(Dispatchers.Default) { text.find(query) }
                if (found.isNotEmpty()) session.hits = session.hits + found.map { Hit(i, it) }
                session.searched = i + 1
            }
        }
    }

    fun endSearch() {
        searchJob?.cancel()
        open?.session?.apply {
            finding = false
            query = ""
            hits = emptyList()
            listHits = false
        }
    }

    /** Reads page after page, telling the screen which page to show. */
    fun speakFrom(start: Int, show: (Int) -> Unit) {
        val current = open ?: return
        current.session.speaking = true
        viewModelScope.launch {
            var index = start
            while (index < current.doc.pageCount && current.session.speaking) {
                val words = current.session.text.page(index)
                if (!words.isEmpty) {
                    if (!current.session.speaking || open?.session !== current.session) return@launch
                    show(index)
                    speaker.speak(words.text(), ::noVoice) { if (current.session.speaking) speakFrom(index + 1, show) }
                    return@launch
                }
                index++
            }
            current.session.speaking = false
            if (index >= current.doc.pageCount && start == 0) {
                message = "No selectable text to read." to "لا يوجد نص للقراءة."
            }
        }
    }

    fun speak(text: String) {
        val session = open?.session ?: return
        session.speaking = true
        speaker.speak(text, ::noVoice) { session.speaking = false }
    }

    private fun noVoice() {
        open?.session?.speaking = false
        message = "No offline voice for this language. Add one in the phone's text-to-speech settings." to
            "لا يوجد صوت يعمل دون اتصال لهذه اللغة. أضف صوتاً من إعدادات تحويل النص إلى كلام."
    }

    fun stopSpeaking() {
        val session = open?.session ?: return
        if (session.speaking) speaker.stop()
        session.speaking = false
    }

    /** A picture of part of a page, with its marks, for copying or pinning. */
    fun capture(pageIndex: Int, area: Area, use: (Bitmap) -> Unit) {
        val current = open ?: return
        val pageWidth = (1000f / area.width.coerceAtLeast(0.05f)).coerceIn(1200f, 3000f)
        val w = (area.width * pageWidth).toInt()
        val h = (area.height * pageWidth).toInt()
        if (w < 4 || h < 4) return
        val drawn = marksOf(pageIndex)
        viewModelScope.launch {
            val bitmap = current.doc.renderPart(pageIndex, pageWidth, area.left * pageWidth, area.top * pageWidth, w, h)
            if (bitmap == null) {
                message = "Could not make the image" to "تعذر إنشاء الصورة"
                return@launch
            }
            val canvas = android.graphics.Canvas(bitmap)
            canvas.translate(-area.left * pageWidth, -area.top * pageWidth)
            Painter.marks(canvas, drawn, pageWidth)
            use(bitmap)
        }
    }

    /** Writes a picture where other apps can be allowed to read it. */
    fun shareable(bitmap: Bitmap, use: (Uri) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
                    folder.listFiles()?.forEach { it.delete() }
                    val file = File(folder, "JoyfulNotes-${System.currentTimeMillis()}.png")
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(context, context.packageName + ".shared", file)
                }.getOrNull()
            }
            if (uri != null) use(uri) else message = "Could not make the image" to "تعذر إنشاء الصورة"
        }
    }

    fun jumped(from: Int, to: Int, context: String) {
        val name = open?.book?.name ?: return
        viewModelScope.launch(Dispatchers.IO) { jumpLog.add(Jump(System.currentTimeMillis(), name, from, to, context)) }
    }

    fun jumps() = jumpLog.all()
    fun clearJumps() = jumpLog.clear()

    fun saveImage(bitmap: Bitmap, target: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(target, "wt")!!.use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }.isSuccess
            }
            if (ok) saved("Picture saved", "تم حفظ الصورة") else message = "Could not make the image" to "تعذر إنشاء الصورة"
        }
    }

    override fun onCleared() {
        voice.release()
        if (speech.isInitialized()) speaker.release()
    }
}
