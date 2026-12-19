package app.inkpdf.data

import android.content.Context
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pages
import app.inkpdf.model.Web
import app.inkpdf.model.WebNote
import app.inkpdf.model.WebOp
import app.inkpdf.model.WebStroke
import app.inkpdf.pdf.PdfDoc
import app.inkpdf.pdf.pageCount
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** What a web backup held: books it could be applied to now, books waiting for their file, and global choices. */
class WebReport(val applied: Int, val waiting: Int, val days: Int, val theme: String?, val language: String?)

/**
 * Reads the backup file of the web version (keys like `inkpdf:v1:<file name>:<page>`). Its ink is
 * kept by file name, so it is set aside per name and put onto a book when the book with that name
 * is in this app: now if it already is, otherwise when you add it.
 */
@Singleton
class WebImport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: Library,
) {
    private val waiting = File(context.filesDir, "web").apply { mkdirs() }

    private fun fileFor(name: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(name.trim().lowercase().toByteArray())
        return File(waiting, hash.joinToString("") { "%02x".format(it) } + ".json")
    }

    fun looksWeb(text: String): Boolean = runCatching {
        val root = JSONObject(text)
        root.optString("app") == "inkpdf" && root.optJSONObject("data") != null
    }.getOrDefault(false)

    /** Sets the ink of each book aside by name, then puts it on the books that are already here. */
    suspend fun import(text: String): WebReport {
        val data = JSONObject(text).getJSONObject("data")
        val books = HashMap<String, JSONObject>()
        fun book(name: String) = books.getOrPut(name) { JSONObject().put("name", name).put("pages", JSONObject()) }
        for (key in data.keys()) {
            val value = data.get(key) as? String ?: continue
            when {
                key.startsWith("inkpdf:v1:") -> {
                    val cut = key.lastIndexOf(':')
                    val page = key.substring(cut + 1).toIntOrNull() ?: continue
                    val name = key.substring("inkpdf:v1:".length, cut)
                    runCatching { JSONObject(value).getJSONArray("s") }.getOrNull()?.let {
                        book(name).getJSONObject("pages").put(page.toString(), it)
                    }
                }
                key.startsWith("inkpdf:n:") -> runCatching { JSONArray(value) }.getOrNull()?.let { book(key.removePrefix("inkpdf:n:")).put("notes", it) }
                key.startsWith("inkpdf:bm:") -> runCatching { JSONArray(value) }.getOrNull()?.let { book(key.removePrefix("inkpdf:bm:")).put("bm", it) }
                key.startsWith("inkpdf:pg:") -> value.toIntOrNull()?.let { book(key.removePrefix("inkpdf:pg:")).put("pg", it) }
                key.startsWith("inkpdf:view:") -> runCatching { JSONObject(value) }.getOrNull()?.let { book(key.removePrefix("inkpdf:view:")).put("view", it) }
                key.startsWith("inkpdf:add:") -> runCatching { JSONObject(value) }.getOrNull()?.let { book(key.removePrefix("inkpdf:add:")).put("add", it) }
            }
        }
        // Only books with something to bring over are set aside.
        books.values.filter { it.getJSONObject("pages").length() > 0 || it.has("notes") && it.getJSONArray("notes").length() > 0 }
            .forEach { fileFor(it.getString("name")).writeText(it.toString()) }

        val days = study(data.optString("inkpdf:study"))
        if (days.isNotEmpty()) library.importStudy(days)

        var applied = 0
        for (book in library.allBooks()) {
            if (fileFor(book.name).exists() && library.file(book.id).exists()) {
                apply(book)
                applied++
            }
        }
        val left = waiting.listFiles().orEmpty().size
        return WebReport(
            applied, left, days.size,
            data.optString("inkpdf:theme").takeIf { it == "dark" || it == "light" },
            data.optString("inkpdf:lang").takeIf { it == "ar" || it == "en" },
        )
    }

    private fun study(text: String): Map<Long, Pair<Int, Int>> = runCatching {
        val d = JSONObject(text).getJSONObject("d")
        d.keys().asSequence().mapNotNull { day ->
            val entry = d.getJSONObject(day)
            val epoch = runCatching { LocalDate.parse(day).toEpochDay() }.getOrNull() ?: return@mapNotNull null
            epoch to (entry.optInt("s") to (entry.optJSONArray("p")?.length() ?: 0))
        }.toMap()
    }.getOrDefault(emptyMap())

    fun hasWaiting(name: String) = fileFor(name).exists()

    /** Puts the set-aside ink of this book on it, if there is any. Returns the book as it is after. */
    suspend fun apply(book: Book): Book {
        val file = fileFor(book.name)
        if (!file.exists() || !library.file(book.id).exists()) return book
        val saved = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return book
        runCatching { put(book, saved) }.onSuccess { file.delete() }
        return library.allBooks().firstOrNull { it.id == book.id } ?: book
    }

    private suspend fun put(book: Book, saved: JSONObject) {
        val id = book.id
        val have = library.loadMarks(id)
        val marked = library.bookmarks(id)
        val count = pageCount(library.file(id))

        // The web version's page edits first, so its page numbers line up.
        var plan = book.plan
        val ops = saved.optJSONObject("add")?.let { add ->
            val list = add.optJSONArray("ops") ?: JSONArray()
            List(list.length()) { i ->
                val o = list.getJSONObject(i)
                WebOp(o.optString("t"), o.optInt("at"), o.optInt("from"), o.optInt("to"), o.optInt("lined") == 1)
            }
        }
        if (plan.isEmpty() && have.isEmpty() && !ops.isNullOrEmpty()) {
            val made = Web.plan(count, ops)
            val expected = saved.getJSONObject("add").optInt("n", -1)
            if (made != null && (expected < 0 || expected == made.size)) plan = Pages.encode(made)
        }
        val marks = HashMap(have)
        var pages = count
        val doc = if (plan.isEmpty()) {
            PdfDoc.open(context, library.file(id))
        } else {
            // The edited copy is built by the same step as any page edit.
            library.arrange(id, plan, Pages.decode(plan).size, book.page, emptyMap(), emptyList())
            PdfDoc.open(context, library.base(id, plan))
        }
        try {
            pages = doc.pageCount
            var next = System.currentTimeMillis() * 1000
            val strokes = saved.getJSONObject("pages")
            for (key in strokes.keys()) {
                val index = key.toInt() - 1
                if (index !in 0 until pages || !(marks[index]?.isEmpty ?: true)) continue
                val aspect = doc.aspects[index]
                val list = strokes.getJSONArray(key)
                val converted = List(list.length()) { list.getJSONObject(it) }.mapNotNull { o ->
                    val raw = o.optJSONArray("p") ?: return@mapNotNull null
                    Web.stroke(
                        WebStroke(
                            o.optString("c"), o.optDouble("w", 0.002).toFloat(), o.optDouble("o", 1.0).toFloat(),
                            o.optString("t").ifEmpty { null }, FloatArray(raw.length()) { raw.getDouble(it).toFloat() },
                        ),
                        aspect,
                    )
                }
                if (converted.isNotEmpty()) marks[index] = PageMarks(converted)
            }
            val notes = saved.optJSONArray("notes")
            if (notes != null) {
                for (i in 0 until notes.length()) {
                    val o = notes.getJSONObject(i)
                    val index = o.optInt("p") - 1
                    if (index !in 0 until pages) continue
                    val note = Web.note(
                        WebNote(
                            o.optString("k"), o.optDouble("x").toFloat(), o.optDouble("y").toFloat(),
                            o.optDouble("w", 0.0).toFloat(), o.optString("txt"), o.optString("c"),
                        ),
                        doc.aspects[index], next++,
                    ) ?: continue
                    val page = marks[index] ?: PageMarks()
                    marks[index] = page.copy(notes = page.notes + note)
                }
            }
        } finally {
            doc.close()
        }

        val extra = saved.optJSONArray("bm")
        val bookmarks = (marked + (0 until (extra?.length() ?: 0)).mapNotNull { i ->
            val page = (extra!!.opt(i) as? Number)?.toInt()?.minus(1) ?: return@mapNotNull null
            if (page in 0 until pages && marked.none { it.page == page }) {
                BookmarkEntity(id, page, "Page ${page + 1}", System.currentTimeMillis())
            } else null
        }).sortedBy { it.page }
        val last = (saved.optInt("pg", book.page + 1) - 1).coerceIn(0, pages - 1)
        library.arrange(id, plan, pages, last, marks, bookmarks)

        val view = saved.optJSONObject("view")
        val swipe = view?.optString("mode")?.let { it == "swipe" } ?: book.swipe ?: false
        val fit = view?.optString("fit")?.let { it == "page" } ?: book.fitPage ?: false
        val rtl = view?.optBoolean("rtl", book.rtl) ?: book.rtl
        library.savePosition(id, last, rtl, swipe, fit)
    }
}
