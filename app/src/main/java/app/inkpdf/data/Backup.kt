package app.inkpdf.data

import android.util.Base64
import app.inkpdf.model.Pages
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Everything that goes into a backup file. */
class BackupData(
    val books: List<BookEntity>,
    val pages: List<PageEntity>,
    val days: List<StudyDay>,
    val studied: List<StudyPage>,
    /** Added PDFs, voice notes and filled fields, by their path inside the app. */
    val files: Map<String, ByteArray>,
    val settings: Map<String, Any>,
    val bookmarks: List<BookmarkEntity> = emptyList(),
)

/** One JSON file. The PDFs you opened are not in it: add them again and their ink returns. */
object Backup {
    private const val VERSION = 2
    private const val MAX_FILE_BYTES = 8L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 16L * 1024 * 1024
    private const val MAX_JSON_CHARS = 24 * 1024 * 1024
    private const val MAX_JSON_BYTES = 32L * 1024 * 1024

    /** Only these paths are ever written from a backup. */
    private val SAFE = Regex("books/[0-9a-f]{32}\\.add-\\d+|audio/voice-\\d+\\.m4a|books/[0-9a-f]{32}\\.table|ink/[0-9a-f]{32}\\.(form|alias|written|apart)|snips/snip-\\d+\\.jpg")
    private val ID = Regex("[0-9a-f]{32}")
    private val NOTE_PDF = Regex("books/([0-9a-f]{32})\\.pdf")

    fun safe(path: String) = SAFE.matches(path)

    /** Read a note PDF under the same per-file ceiling used by restore. */
    fun readNotePdf(file: File): ByteArray {
        require(file.isFile) { "A note PDF is missing." }
        require(file.length() <= MAX_FILE_BYTES) { "A note PDF is too large for a safe backup." }
        return file.inputStream().use { readBounded(it, MAX_FILE_BYTES) }
    }

    /** Page plans in a backup must refer only to files actually carried in that backup. */
    private fun validateBooks(books: List<BookEntity>, files: Map<String, ByteArray>) {
        books.forEach { book ->
            if (book.isNote && !book.hidden) {
                require(files.containsKey("books/${book.id}.pdf")) { "A note PDF is missing from the backup." }
            }
            if (book.plan.isNotEmpty()) {
                val plan = Pages.decode(book.plan)
                require(book.pages == 0 || book.pages == plan.size) {
                    "The saved page count does not match its page plan."
                }
                plan.forEach { page ->
                    if (page.source.startsWith("add-")) {
                        require(files.containsKey("books/${book.id}.${page.source}")) {
                            "An inserted PDF page source is missing from the backup."
                        }
                    }
                }
            }
        }
    }

    fun filesToKeep(root: File, pictures: Set<String>? = null): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        var total = 0L
        for (folder in listOf("books", "audio", "ink", "snips")) {
            for (file in File(root, folder).listFiles().orEmpty()) {
                val path = "$folder/${file.name}"
                if (!safe(path) || !file.isFile) continue
                if (folder == "snips" && pictures != null && file.name !in pictures) continue
                require(file.length() <= MAX_FILE_BYTES) {
                    "An attachment is too large for a safe backup."
                }
                val content = file.inputStream().use { readBounded(it, MAX_FILE_BYTES) }
                total += content.size
                require(total <= MAX_TOTAL_BYTES) {
                    "Attachments exceed the safe backup limit. Back up fewer items at a time."
                }
                result[path] = content
            }
        }
        return result
    }

    private fun readBounded(input: InputStream, limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size().toLong() + count <= limit) { "Backup exceeds the safe size limit." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun validatePayload(files: Map<String, ByteArray>) {
        require(files.values.sumOf { it.size.toLong() } <= MAX_TOTAL_BYTES) {
            "Backup attachments exceed the safe size limit."
        }
        require(files.values.all { it.size <= MAX_FILE_BYTES }) {
            "A backup attachment exceeds the per-file size limit."
        }
    }

    private fun text(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun bytes(text: String) = Base64.decode(text, Base64.NO_WRAP)

    fun write(data: BackupData): String {
        validatePayload(data.files)
        validateBooks(data.books, data.files)
        val books = JSONArray()
        data.books.forEach {
            books.put(
                JSONObject().put("id", it.id).put("name", it.name).put("uri", it.uri).put("size", it.size)
                    .put("added", it.added).put("opened", it.opened).put("page", it.page).put("pages", it.pages)
                    .put("rtl", it.rtl).put("starred", it.starred).put("folder", it.folder).put("hidden", it.hidden)
                    .put("swipe", it.swipe ?: JSONObject.NULL).put("fitPage", it.fitPage ?: JSONObject.NULL)
                    .put("plan", it.plan).put("isNote", it.isNote)
            )
        }
        val pages = JSONArray()
        data.pages.forEach {
            pages.put(JSONObject().put("b", it.bookId).put("p", it.page).put("s", text(it.strokes)).put("n", text(it.notes)))
        }
        val days = JSONArray()
        data.days.forEach { days.put(JSONArray().put(it.day).put(it.seconds)) }
        val studied = JSONArray()
        data.studied.forEach { studied.put(JSONArray().put(it.day).put(it.bookId).put(it.page)) }
        val marked = JSONArray()
        data.bookmarks.forEach { marked.put(JSONArray().put(it.bookId).put(it.page).put(it.name).put(it.added)) }
        val files = JSONObject()
        data.files.forEach { (path, content) -> files.put(path, text(content)) }
        val settings = JSONObject()
        data.settings.forEach { (key, value) ->
            val type = when (value) {
                is Boolean -> "b"
                is Int -> "i"
                is Float -> "f"
                else -> "s"
            }
            settings.put(key, JSONArray().put(type).put(if (value is Float) value.toDouble() else value))
        }
        return JSONObject().put("app", "inkpdf").put("version", VERSION).put("books", books).put("pages", pages)
            .put("days", days).put("studied", studied).put("bookmarks", marked).put("files", files).put("settings", settings)
            .toString().also { require(it.length <= MAX_JSON_CHARS) { "Backup is too large to assemble safely." } }
    }

    /** Reads the whole file before anything is changed; throws if it is not a backup. */
    fun read(input: InputStream): BackupData =
        read(input.use { readBounded(it, MAX_JSON_BYTES).toString(Charsets.UTF_8) })

    fun read(json: String): BackupData {
        require(json.length <= MAX_JSON_CHARS) { "Backup is too large to restore safely." }
        val root = JSONObject(json)
        require(root.getString("app") == "inkpdf" && root.getInt("version") in 1..VERSION)
        fun JSONArray.objects() = List(length()) { getJSONObject(it) }
        fun JSONArray.lists() = List(length()) { getJSONArray(it) }
        val books = root.getJSONArray("books").objects().map {
            BookEntity(
                it.getString("id"), it.getString("name"), it.optString("uri"), it.optLong("size"), it.optLong("added"),
                it.optLong("opened"), it.optInt("page"), it.optInt("pages"), it.optBoolean("rtl"),
                it.optBoolean("starred"), it.optString("folder"), it.optBoolean("hidden"),
                if (it.isNull("swipe")) null else it.getBoolean("swipe"),
                if (it.isNull("fitPage")) null else it.getBoolean("fitPage"),
                it.optString("plan"), it.optBoolean("isNote"),
            )
        }.filter { ID.matches(it.id) }
        val pages = root.getJSONArray("pages").objects().map {
            PageEntity(it.getString("b"), it.getInt("p"), bytes(it.getString("s")), bytes(it.getString("n")))
        }.filter { ID.matches(it.bookId) }
        val days = root.getJSONArray("days").lists().map { StudyDay(it.getLong(0), it.getInt(1)) }
        val studied = root.getJSONArray("studied").lists().map { StudyPage(it.getLong(0), it.getString(1), it.getInt(2)) }
        val marked = (root.optJSONArray("bookmarks") ?: JSONArray()).lists()
            .map { BookmarkEntity(it.getString(0), it.getInt(1), it.getString(2), it.getLong(3)) }
            .filter { ID.matches(it.bookId) }
        val files = root.getJSONObject("files")
        val settings = root.getJSONObject("settings")
        val noteIds = books.filter { it.isNote }.map { it.id }.toSet()
        val decodedFiles = files.keys().asSequence().filter { path ->
            safe(path) || NOTE_PDF.matchEntire(path)?.groupValues?.get(1)?.let { it in noteIds } == true
        }.associateWith { bytes(files.getString(it)) }
        validatePayload(decodedFiles)
        validateBooks(books, decodedFiles)
        return BackupData(
            books, pages, days, studied,
            decodedFiles,
            settings.keys().asSequence().associateWith { key ->
                val pair = settings.getJSONArray(key)
                when (pair.getString(0)) {
                    "b" -> pair.getBoolean(1)
                    "i" -> pair.getInt(1)
                    "f" -> pair.getDouble(1).toFloat()
                    else -> pair.getString(1)
                }
            },
            marked,
        )
    }
}
