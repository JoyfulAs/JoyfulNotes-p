package app.inkpdf.data

import java.io.InputStream
import app.inkpdf.pdf.takeInk
import app.inkpdf.pdf.mayHoldInk
import android.content.Intent
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.inkpdf.model.Codec
import androidx.room.withTransaction
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pages
import app.inkpdf.model.PageRef
import app.inkpdf.Reminders
import app.inkpdf.model.Table
import app.inkpdf.pdf.buildPages
import app.inkpdf.pdf.pageCount
import app.inkpdf.pdf.createBlankPdf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class Book(
    val id: String,
    val name: String,
    val page: Int,
    val rtl: Boolean,
    val opened: Long,
    val pages: Int = 0,
    val starred: Boolean = false,
    val folder: String = "",
    val marked: Boolean = false, // has drawings or notes; worked out when read
    val size: Long = 0,
    val swipe: Boolean? = null,
    val fitPage: Boolean? = null,
    val plan: String = "",
    val isNote: Boolean = false,
    val source: String = "", // the address it was opened from
)

private fun BookEntity.toBook(marked: Boolean = false) =
    Book(id, name, page, rtl, opened, pages, starred, folder, marked, size, swipe, fitPage, plan, isNote, uri)

/**
 * PDFs live in the app's private storage and what you do with them in its database; nothing leaves
 * the device. All database work goes through one queue, so it happens in the order it was asked.
 */
@Singleton
class Library @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: InkDb,
    private val dao: InkDao,
) {
    private val books = File(context.filesDir, "books").apply { mkdirs() }
    private val extras = File(context.filesDir, "ink").apply { mkdirs() }

    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (job in queue) runCatching { job() }
        }
        queue.trySend { carryOver() }
    }

    private fun later(job: suspend () -> Unit) {
        queue.trySend(job)
    }

    private suspend fun <T> now(job: suspend () -> T): T {
        val result = CompletableDeferred<T>()
        later {
            try {
                result.complete(job())
            } catch (e: Throwable) {
                result.completeExceptionally(e)
            }
        }
        return result.await()
    }

    /** Moves the files of older versions into the database, once. The files are left as they were. */
    private suspend fun carryOver() {
        val done = File(context.filesDir, "database-ready")
        if (done.exists()) return
        var whole = true
        books.listFiles { f -> f.extension == "json" }.orEmpty().forEach { meta ->
            val id = meta.nameWithoutExtension
            runCatching {
                val old = Legacy.book(meta, file(id))
                if (old != null && file(id).exists() && dao.book(id) == null) dao.save(old)
            }.onFailure { whole = false }
        }
        extras.listFiles { f -> f.extension == "json" }.orEmpty().forEach { ink ->
            val id = ink.nameWithoutExtension
            runCatching {
                if (dao.pages(id).isEmpty()) Legacy.marks(ink).forEach { (page, marks) -> store(id, page, marks) }
            }.onFailure { whole = false }
        }
        // Try again next time if anything failed.
        if (whole) done.createNewFile()
    }

    fun shelf(): Flow<List<Book>> = flow {
        now { } // wait for older files to be carried over
        emitAll(dao.shelf().map { rows -> rows.filter { file(it.book.id).exists() }.map { it.book.toBook(it.marked) } })
    }

    fun file(id: String) = File(books, "$id.pdf")

    /**
     * A structured note keeps its records here, beside a PDF of them. To the shelf, backups and
     * older versions of the app it stays an ordinary note.
     */
    private fun tableFile(id: String) = File(books, "$id.table")

    private val unsaved = java.util.concurrent.ConcurrentHashMap<String, Table>()

    /** Whether a book is a table of records rather than pages to read. */
    fun isTable(id: String) = unsaved.containsKey(id) || tableFile(id).exists()

    /** The records of a structured note, null for any other book; throws if they are damaged. */
    suspend fun table(id: String): Table? = now {
        unsaved[id] ?: tableFile(id).takeIf { it.exists() }?.let { Table.decode(it.readBytes()) }
    }

    /** Saves in the background. Quick changes are written once, with the latest. */
    fun saveTable(id: String, table: Table) {
        unsaved[id] = table
        later {
            val latest = unsaved[id] ?: return@later
            writeTable(id, latest)
            unsaved.remove(id, latest)
        }
    }

    private fun writeTable(id: String, table: Table) {
        val target = tableFile(id)
        val temp = File(target.path + ".tmp")
        temp.writeBytes(table.encode())
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    /** Brings a structured note's PDF up to date with its records. */
    fun printTable(id: String, title: String, table: Table, arabic: Boolean) = later {
        val pages = writeTablePdf(file(id), title, table, arabic)
        cover(id).delete()
        dao.book(id)?.let { dao.save(it.copy(pages = pages, size = file(id).length())) }
    }

    suspend fun createTable(title: String, table: Table, arabic: Boolean): Book {
        val id = UUID.randomUUID().toString().replace("-", "")
        val cleanTitle = title.trim().replace(Regex("(?i)\\.pdf$"), "").replace('/', '-').replace('\\', '-')
            .take(120).ifBlank { "Table" }
        return now {
            writeTable(id, table)
            val pages = writeTablePdf(file(id), cleanTitle, table, arabic)
            val time = System.currentTimeMillis()
            val entity = BookEntity(
                id, "$cleanTitle.pdf", "created:$id", file(id).length(), time, time,
                0, pages, false, false, "", false, null, null, "", true,
            )
            dao.save(entity)
            entity.toBook()
        }
    }

    /** Copies the PDF in. The id comes from the content, so reopening a file finds its ink. */
    suspend fun import(uri: Uri, progress: (Float) -> Unit = {}): Book {
        val digest = MessageDigest.getInstance("SHA-256")
        val temp = File.createTempFile("import", ".pdf", context.cacheDir)
        try {
            val size = runCatching { context.contentResolver.openFileDescriptor(uri, "r")!!.use { it.statSize } }.getOrDefault(-1L)
            var done = 0L
            context.contentResolver.openInputStream(uri)!!.use { input ->
                temp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                        done += n
                        if (size > 0) progress(done.toFloat() / size)
                    }
                }
            }
            val seen = digest.digest().take(16).joinToString("") { "%02x".format(it) }
            var id = seen
            var ink: Map<Int, PageMarks>? = null
            // A file this app saved ink into is still the same book.
            val own = runCatching { aliasFile(seen).readText().trim() }.getOrNull()
            val known = own?.let { now { dao.book(it) } }
            // Taken off the shelf, it is rebuilt from the saved file, but not when pages were moved:
            // the saved file has them moved already.
            if (own != null && known != null && (file(own).exists() || known.plan.isEmpty())) id = own
            noteIfApart(id)
            if (!file(id).exists()) {
                // A fresh copy of the file is in step with it again.
                apartFile(id).delete()
                if (mayHoldInk(temp)) {
                    // Saved on another phone: the ink comes off the pages and can be erased again.
                    val clean = File.createTempFile("clean", ".pdf", context.cacheDir)
                    ink = runCatching { takeInk(temp, clean) }.getOrNull()
                    if (ink != null) clean.copyTo(file(id), overwrite = true)
                    clean.delete()
                }
                if (ink == null && !temp.renameTo(file(id))) temp.copyTo(file(id), overwrite = true)
            }
            writtenFile(id).writeText(seen)
            // The right to write is what lets ink go back into this same file later.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }.onFailure {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            val time = System.currentTimeMillis()
            val name = displayName(uri)
            return now {
                // Keep the name, star, folder and place chosen before.
                val book = dao.book(id)?.copy(opened = time, hidden = false, uri = uri.toString(), size = file(id).length())
                    ?: BookEntity(id, name, uri.toString(), file(id).length(), time, time, 0, 0, false, false, "", false, null, null)
                dao.save(book)
                ink?.takeIf { dao.pages(id).isEmpty() }?.forEach { (page, marks) -> store(id, page, marks) }
                book.toBook()
            }
        } finally {
            temp.delete()
        }
    }

    // Which book a saved file belongs to, and what each book's own file held when last seen.
    private fun aliasFile(hash: String) = File(extras, "$hash.alias")
    private fun writtenFile(id: String) = File(extras, "$id.written")

    /** Marks an app copy that no longer matches its file, such as a compressed one. */
    private fun apartFile(id: String) = File(extras, "$id.apart")

    private fun hashOf(input: InputStream) = SafeWrite.hash(input)

    /**
     * A copy made by an older version has no record of what its file held. Its id is that content's
     * hash, so a copy that no longer matches it was changed here, as by compressing.
     */
    private fun noteIfApart(id: String) {
        if (writtenFile(id).exists() || !file(id).exists()) return
        if (file(id).inputStream().use(::hashOf) != id) apartFile(id).createNewFile()
    }

    /** A digital signature covers the file's exact bytes, so such a file is never rewritten. */
    private fun signed(file: File): Boolean {
        val wanted = "/ByteRange".toByteArray()
        var matched = 0
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) return false
                for (i in 0 until n) {
                    matched = if (buffer[i] == wanted[matched]) matched + 1 else if (buffer[i] == wanted[0]) 1 else 0
                    if (matched == wanted.size) return true
                }
            }
        }
    }

    /** [saved] went out with this book's ink: opening it again opens this book. */
    fun noteSavedAs(id: String, saved: File) {
        runCatching { aliasFile(saved.inputStream().use(::hashOf)).writeText(id) }
    }

    /**
     * Writes [ready] into the file the book was opened from. Only when that file is still as this app
     * last saw it, so a change made elsewhere is never written over. False if it was not written.
     */
    fun writeIntoOriginal(id: String, source: String, ready: File): Boolean = runCatching {
        noteIfApart(id)
        // Writing a compressed or signed copy over the file would change it for good.
        if (apartFile(id).exists() || signed(file(id))) return false
        val uri = Uri.parse(source)
        val expected = runCatching { writtenFile(id).readText().trim() }.getOrDefault(id)
        val there = context.contentResolver.openInputStream(uri)!!.use(::hashOf)
        if (there != expected) return false
        SafeWrite.over(context, uri, ready)
        val now = ready.inputStream().use(::hashOf)
        writtenFile(id).writeText(now)
        aliasFile(now).writeText(id)
        true
    }.getOrDefault(false)

    /** Puts a scanned PDF on the shelf. It exists only here, so it counts as a note of your own. */
    suspend fun addScan(pdf: File, title: String): Book {
        val id = UUID.randomUUID().toString().replace("-", "")
        val target = file(id)
        pdf.copyTo(target, overwrite = true)
        val time = System.currentTimeMillis()
        val cleanTitle = title.trim().replace(Regex("(?i)\\.pdf$"), "").replace('/', '-').replace('\\', '-')
            .take(120).ifBlank { "Scan" }
        val entity = BookEntity(
            id, "$cleanTitle.pdf", "created:$id", target.length(), time, time,
            0, 0, false, false, "", false, null, null, "", true,
        )
        return now { dao.save(entity); entity.toBook() }
    }

    /** Creates a regular library PDF whose first page uses the selected paper template. */
    suspend fun createNote(
        title: String,
        template: String,
        backgroundArgb: Int,
        widthPt: Float,
        heightPt: Float,
    ): Book {
        require(template in PageRef.PAPERS)
        require(backgroundArgb in 0..0xFFFFFF)
        val safeWidth = widthPt.coerceIn(144f, 1440f)
        val safeHeight = heightPt.coerceIn(144f, 1440f)
        val temp = File.createTempFile("new-note", ".pdf", context.cacheDir)
        try {
            createBlankPdf(temp, safeWidth, safeHeight)
            val id = UUID.randomUUID().toString().replace("-", "")
            val target = file(id)
            temp.copyTo(target, overwrite = true)
            val time = System.currentTimeMillis()
            val cleanTitle = title.trim().replace(Regex("(?i)\\.pdf$"), "").replace('/', '-').replace('\\', '-')
                .take(120).ifBlank { "Untitled note" }
            val plan = Pages.encode(
                listOf(PageRef(template, backgroundArgb = backgroundArgb, widthPt = safeWidth, heightPt = safeHeight))
            )
            val entity = BookEntity(
                id, cleanTitle + ".pdf", "created:" + id, target.length(), time, time,
                0, 1, false, false, "", false, null, null, plan, true,
            )
            return now { dao.save(entity); entity.toBook() }
        } finally {
            temp.delete()
        }
    }
    suspend fun opened(id: String, pages: Int? = null) = now {
        dao.book(id)?.let {
            dao.save(it.copy(opened = System.currentTimeMillis(), pages = pages ?: it.pages, hidden = false))
        }
        Unit
    }

    private fun displayName(uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return name ?: uri.lastPathSegment ?: "document.pdf"
    }

    fun describe(book: Book) = later { dao.describe(book.id, book.name, book.starred, book.folder) }

    fun savePosition(id: String, page: Int, rtl: Boolean, swipe: Boolean, fitPage: Boolean) =
        later { dao.position(id, page, rtl, swipe, fitPage) }

    suspend fun book(id: String): Book? = now { dao.book(id)?.toBook() }

    /**
     * Puts a compressed copy in place of the app's own copy of the file, under the same name. The file it
     * was imported from, elsewhere on the phone, is not touched. Page order and marks stay as they are.
     */
    suspend fun replaceWithCompressed(id: String, compressed: File) {
        // Beside the target first, so that a crash or a full disk leaves the old file whole.
        val temp = File(books, "$id.compressing")
        try {
            compressed.copyTo(temp, overwrite = true)
            if (!temp.renameTo(file(id))) error("Could not replace the file.")
        } finally {
            temp.delete()
        }
        apartFile(id).createNewFile()
        // Everything made from the old file is made again when next needed.
        matching("$id.pages-").forEach { it.delete() }
        filled(id).delete()
        cover(id).delete()
        now {
            dao.book(id)?.let { dao.save(it.copy(size = file(id).length())) }
            Unit
        }
    }

    /** Puts the compressed file on the shelf as a book of its own, with the marks, bookmarks and added pages. */
    suspend fun addCompressedCopy(id: String, compressed: File, suffix: String): Book {
        val copy = UUID.randomUUID().toString().replace("-", "")
        try {
            compressed.copyTo(file(copy), overwrite = true)
            matching("$id.add-").forEach { it.copyTo(added(copy, it.name.removePrefix("$id.")), overwrite = true) }
            formValues(id).takeIf { it.isNotEmpty() }?.let { saveFormValues(copy, it) }
            return now {
                val old = checkNotNull(dao.book(id))
                val time = System.currentTimeMillis()
                val name = old.name.replace(Regex("(?i)\\.pdf$"), "") + " ($suffix).pdf"
                val entity = old.copy(
                    id = copy, name = name, uri = COPY + copy, size = file(copy).length(),
                    added = time, opened = time, hidden = false, starred = false,
                )
                database.withTransaction {
                    dao.save(entity)
                    dao.pages(id).forEach { dao.put(PageEntity(copy, it.page, it.strokes, it.notes)) }
                    dao.bookmarks(id).forEach { dao.put(BookmarkEntity(copy, it.page, it.name, it.added)) }
                }
                entity.toBook()
            }
        } catch (e: Throwable) {
            removeFiles(copy)
            matching("$copy.add-").forEach { it.delete() }
            throw e
        }
    }

    private fun matching(prefix: String) = books.listFiles { f -> f.name.startsWith(prefix) }.orEmpty()

    private fun removeFiles(id: String) {
        file(id).delete()
        filled(id).delete()
        cover(id).delete()
        tableFile(id).delete()
        matching("$id.pages-").forEach { it.delete() }
        // So that an older file is not carried over again.
        File(books, "$id.json").delete()
    }

    /**
     * Takes a book off the list. Its ink and any added pages are kept, so adding the same file again
     * brings it back.
     */
    fun remove(id: String) = later {
        val book = dao.book(id)
        // A table taken off the shelf stops reminding.
        tableFile(id).takeIf { it.exists() }?.let { file ->
            runCatching { Table.decode(file.readBytes()) }.getOrNull()?.takeIf { it.remind }
                ?.let { writeTable(id, it.copy(remind = false)) }
        }
        // A compressed copy, like a note, exists nowhere else.
        if (book?.isNote == true || book?.uri?.startsWith(COPY) == true) {
            // Removing a note from the shelf is not permanent deletion. Its PDF and inserted
            // pages are the only source copy, so keep them for a later restore/reopen.
            filled(id).delete()
            cover(id).delete()
            matching("$id.pages-").forEach { it.delete() }
        } else {
            removeFiles(id)
        }
        dao.hide(id)
    }

    /** Deletes everything about a book: the copy, the drawings, the notes and filled fields. */
    fun erase(id: String) = later {
        removeFiles(id)
        matching("$id.add-").forEach { it.delete() }
        File(extras, "$id.json").delete()
        File(extras, "$id.form").delete()
        apartFile(id).delete()
        dao.clearPages(id)
        dao.clearBookmarks(id)
        dao.delete(id)
    }

    suspend fun allBooks(): List<Book> = now { dao.allBooks().map { it.toBook() } }

    /** Reading time from another source: seconds and pages seen, by day. Never lowers what is here. */
    suspend fun importStudy(days: Map<Long, Pair<Int, Int>>) = now {
        database.withTransaction {
            days.forEach { (day, value) ->
                dao.put(StudyDay(day, maxOf(value.first, dao.seconds(day) ?: 0)))
                repeat(value.second) { dao.seen(StudyPage(day, "0".repeat(32), it)) }
            }
        }
    }

    suspend fun bookmarks(id: String): List<BookmarkEntity> = now { dao.bookmarks(id) }

    fun bookmark(entity: BookmarkEntity) = later { dao.put(entity) }

    fun unbookmark(id: String, page: Int) = later { dao.unmark(id, page) }

    /** The PDF with the edited page order, before any form filling. Built when it is missing. */
    fun base(id: String, plan: String): File {
        if (plan.isEmpty()) return file(id)
        // String.hashCode() is not collision-resistant: two different page orders could otherwise
        // reuse the wrong cached PDF. A full SHA-256 key keeps each plan's output separate.
        val key = MessageDigest.getInstance("SHA-256")
            .digest(plan.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val target = File(books, "$id.pages-$key")
        if (!target.isFile) {
            // A unique temporary file prevents stale partial output or concurrent readers from
            // colliding on one fixed .tmp path. Rename only after PDFBox has saved the whole file.
            val temp = File.createTempFile("$id.pages-", ".tmp", books)
            try {
                buildPages(file(id), { added(id, it) }, Pages.decode(plan), temp)
                if (!temp.renameTo(target) && !target.isFile) {
                    error("Could not save the edited PDF pages.")
                }
            } finally {
                temp.delete()
            }
        }
        return target
    }

    private fun added(id: String, name: String) = File(books, "$id.$name")

    /** Keeps a copy of a PDF whose pages are being added; returns its name and page count. */
    fun addPdf(id: String, uri: Uri): Pair<String, Int> {
        // Millisecond timestamps alone can collide on very fast repeated imports. Never overwrite
        // a page source that an existing page plan may still reference.
        var stamp = System.currentTimeMillis()
        while (added(id, "add-$stamp").exists()) stamp++
        val name = "add-$stamp"
        val target = added(id, name)
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
            return name to pageCount(target)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    /**
     * Stores a new page order together with the marks moved to match it, all or nothing. The new
     * PDF is made first, so a failure leaves the book as it was.
     */
    suspend fun arrange(
        id: String, plan: String, pages: Int, page: Int, marks: Map<Int, PageMarks>, bookmarks: List<BookmarkEntity>,
    ) {
        val built = base(id, plan)
        filled(id).delete()
        now {
            database.withTransaction {
                dao.clearPages(id)
                marks.forEach { (index, value) -> store(id, index, value) }
                dao.clearBookmarks(id)
                bookmarks.forEach { dao.put(it) }
                dao.arrange(id, plan, pages, page)
            }
        }
        cover(id).delete()
        // Keep one recent alternate page plan so a quick undo/redo (e.g. rotate right then left)
        // can reopen its already-built PDF instead of rebuilding the whole document. Avoid
        // retaining another huge copy of a large book.
        val previous = matching("$id.pages-").filter { it != built && !it.name.endsWith(".tmp") }
            .sortedByDescending { it.lastModified() }.firstOrNull()
        matching("$id.pages-").filter { it != built && it != previous }.forEach { it.delete() }
        if (previous != null && previous.length() > 64L * 1024 * 1024) previous.delete()
        matching("$id.pages-").filter { it.name.endsWith(".tmp") }.forEach { it.delete() }
    }

    fun study(day: Long, seconds: Int, id: String, page: Int) = later {
        dao.put(StudyDay(day, (dao.seconds(day) ?: 0) + seconds))
        dao.seen(StudyPage(day, id, page))
    }

    fun studyDays(): Flow<Map<Long, Int>> = dao.studyDays().map { days -> days.associate { it.day to it.seconds } }
    fun studyPages(): Flow<Map<Long, Int>> = dao.studyPageCounts().map { days -> days.associate { it.day to it.pages } }

    suspend fun backUp(target: Uri, settings: Map<String, Any>) {
        val bytes = packed(settings)
        context.contentResolver.openOutputStream(target, "wt")!!.use { it.write(bytes) }
    }

    private var keptInFolder: Int? = null

    /** The automatic copy; nothing is written when nothing has changed since the last one. */
    suspend fun backUpToFolder(folder: Uri, settings: Map<String, Any>) {
        val bytes = packed(settings)
        val print = 31 * folder.hashCode() + bytes.contentHashCode()
        if (print == keptInFolder) return
        FolderBackup.write(context, folder, bytes)
        keptInFolder = print
    }

    /** Sets the alarm again once the tables on disk are up to date. */
    fun refreshReminders() = later { Reminders.schedule(context) }

    private suspend fun packed(settings: Map<String, Any>): ByteArray {
        val data = now {
            val books = dao.allBooks()
            val pages = books.flatMap { dao.pages(it.id) }
            // Pictures no page holds any more are left out, so they do not fill the backup up.
            val pictures = pages.flatMapTo(HashSet()) { page -> Codec.notes(page.notes).mapNotNull { it.audio } }
            val files = Backup.filesToKeep(context.filesDir, pictures).toMutableMap()
            // Unlike imported source PDFs, notes were created inside the app and belong in its backup.
            books.filter { it.isNote }.forEach { note ->
                val source = file(note.id)
                if (source.isFile) files["books/${note.id}.pdf"] = Backup.readNotePdf(source)
            }
            BackupData(
                books, pages, dao.allDays(), dao.allStudyPages(),
                files, settings, dao.allBookmarks(),
            )
        }
        return Backup.write(data).toByteArray()
    }

    /** Puts a backup in place. Books in it get its drawings; books not in it are left alone. */
    suspend fun restore(source: Uri): Map<String, Any> {
        val data = Backup.read(context.contentResolver.openInputStream(source)!!)
        // Fail on damaged ink now rather than half way through.
        data.pages.forEach {
            Codec.strokes(it.strokes)
            Codec.notes(it.notes)
        }
        data.files.forEach { (path, content) ->
            val target = File(context.filesDir, path)
            target.parentFile?.mkdirs()
            target.writeBytes(content)
        }
        now {
            database.withTransaction {
                data.books.forEach {
                    dao.save(it)
                    dao.clearPages(it.id)
                    dao.clearBookmarks(it.id)
                }
                data.pages.forEach { dao.put(it) }
                data.bookmarks.forEach { dao.put(it) }
                data.days.forEach { dao.put(StudyDay(it.day, maxOf(it.seconds, dao.seconds(it.day) ?: 0))) }
                data.studied.forEach { dao.seen(it) }
            }
        }
        data.books.forEach {
            // Restoring can replace the source note PDF or one of its added PDFs while leaving the
            // encoded page plan unchanged. Discard generated page-order PDFs so they are rebuilt
            // from the restored files instead of showing stale content.
            matching("${it.id}.pages-").forEach { cache -> cache.delete() }
            filled(it.id).delete()
            cover(it.id).delete()
        }
        return data.settings
    }

    suspend fun loadMarks(id: String): Map<Int, PageMarks> = now {
        dao.pages(id).associate {
            it.page to PageMarks(Codec.strokes(it.strokes), Codec.notes(it.notes))
        }
    }

    /** Saves one page. Marks are immutable, so they can be packed later on the queue. */
    fun savePage(id: String, page: Int, marks: PageMarks) = later { store(id, page, marks) }

    private suspend fun store(id: String, page: Int, marks: PageMarks) {
        if (marks.isEmpty) dao.clearPage(id, page)
        else dao.put(PageEntity(id, page, Codec.strokes(marks.strokes), Codec.notes(marks.notes)))
    }

    fun cover(id: String) = File(books, "$id.png")

    // An empty file says this book, with these pages, has nothing to fill in.
    private fun noForm(id: String, plan: String) = File(extras, "$id.noform-${plan.hashCode()}")
    fun hasNoForm(id: String, plan: String) = noForm(id, plan).exists()
    fun noteNoForm(id: String, plan: String) {
        runCatching { noForm(id, plan).createNewFile() }
    }

    /** The file to show: the filled-in copy once a form has been filled. */
    fun current(id: String, plan: String) = filled(id).takeIf { it.exists() } ?: base(id, plan)
    fun filled(id: String) = File(books, "$id.filled")

    fun formValues(id: String): Map<String, String> = runCatching {
        val o = JSONObject(File(extras, "$id.form").readText())
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    /** Writes beside the target first, so a crash never leaves half a file. */
    fun saveFormValues(id: String, values: Map<String, String>) {
        val target = File(extras, "$id.form")
        val temp = File(target.path + ".tmp")
        temp.writeText(JSONObject(values).toString())
        if (!temp.renameTo(target)) {
            target.writeText(temp.readText())
            temp.delete()
        }
    }

    private companion object {
        /** How a compressed copy says where it came from: nowhere that could be read again. */
        const val COPY = "copy:"
    }
}
