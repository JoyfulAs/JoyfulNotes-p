package app.inkpdf.pdf

import android.content.Context
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import app.inkpdf.model.Area
import app.inkpdf.model.Glyph
import app.inkpdf.model.PageText
import app.inkpdf.model.groupLines
import app.inkpdf.model.wordsFrom
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One line of the contents list. */
class TocEntry(val title: String, val page: Int, val depth: Int)

/** The file needs a password; [wrong] if one was tried. */
class PasswordRequired(val wrong: Boolean) : Exception()

/** An open PDF, rendered and read with pdfium. All calls go through one priority lock. */
class PdfDoc private constructor(
    private val document: PdfDocument,
    private val widths: List<Int>,
    private val heights: List<Int>,
) {
    private val lock = PriorityLock()
    private var closed = false

    val aspects: List<Float> = widths.indices.map { heights[it].toFloat() / widths[it] }
    val pageCount get() = widths.size

    /** A page's width and height in points, as it is shown. */
    fun size(page: Int): Pair<Float, Float>? =
        if (page in widths.indices) widths[page].toFloat() to heights[page].toFloat() else null

    /** The whole page at [width] pixels. */
    suspend fun render(page: Int, width: Int, priority: Priority = Priority.VISIBLE): Bitmap? {
        val w = width.coerceAtLeast(1)
        val h = (w * aspects[page]).roundToInt().coerceAtLeast(1)
        return draw(page, w, h, 0, 0, w, h, priority)
    }

    /**
     * Part of a page: the page is [pageWidth] pixels wide, and the bitmap starts at ([left], [top])
     * inside it. Used to stay sharp when zoomed in.
     */
    suspend fun renderPart(page: Int, pageWidth: Float, left: Float, top: Float, w: Int, h: Int): Bitmap? =
        draw(
            page, w, h, -left.roundToInt(), -top.roundToInt(),
            pageWidth.roundToInt(), (pageWidth * aspects[page]).roundToInt(), Priority.VISIBLE,
        )

    private suspend fun draw(
        page: Int, w: Int, h: Int, x: Int, y: Int, drawW: Int, drawH: Int, priority: Priority,
    ): Bitmap? = withContext(Dispatchers.IO) {
        lock.withLock(priority) {
            if (closed) return@withLock null
            try {
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                val opened = document.openPage(page) ?: return@withLock null
                opened.use { it.renderPageBitmap(bitmap, x, y, drawW, drawH, true) }
                bitmap
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
    }

    /** The contents list of the file, flattened in reading order; empty if it has none. */
    suspend fun contents(): List<TocEntry> = withContext(Dispatchers.IO) {
        lock.withLock(Priority.NEARBY) {
            if (closed) return@withLock emptyList()
            val out = ArrayList<TocEntry>()
            fun walk(list: List<PdfDocument.Bookmark>, depth: Int) {
                for (b in list) {
                    val page = b.pageIdx.toInt()
                    if (page in 0 until pageCount) out += TocEntry(b.title.toString().trim(), page, depth)
                    walk(b.children, depth + 1)
                }
            }
            runCatching { walk(document.getTableOfContents(), 0) }
            out
        }
    }

    /** The words of a page, or null if the file is already closed. */
    suspend fun text(page: Int): PageText? = withContext(Dispatchers.IO) {
        lock.withLock(Priority.NEARBY) {
            if (closed) return@withLock null
            runCatching { read(page) }.getOrDefault(PageText(emptyList()))
        }
    }

    private fun read(index: Int): PageText {
        val glyphs = ArrayList<Glyph>()
        // A large imaginary screen keeps precision; pdfium applies rotation and crop for us.
        val w = widths[index] * 8
        val h = heights[index] * 8
        val opened = document.openPage(index) ?: return PageText(emptyList())
        opened.use { page ->
            val textPage = page.openTextPage() ?: return PageText(emptyList())
            textPage.use { text ->
                val count = text.textPageCountChars()
                val all = if (count > 0) text.textPageGetText(0, count).orEmpty() else ""
                for (i in 0 until min(count, all.length)) {
                    val box = text.textPageGetCharBox(i)
                    val area = box?.let {
                        val r = page.mapRectToDevice(0, 0, w, h, 0, it)
                        val x0 = r.left.toFloat() / w
                        val x1 = r.right.toFloat() / w
                        val y0 = r.top.toFloat() / w
                        val y1 = r.bottom.toFloat() / w
                        Area(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
                    }
                    glyphs += Glyph(all[i], area)
                }
            }
        }
        return PageText(groupLines(wordsFrom(glyphs)))
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        lock.withLock(Priority.VISIBLE) {
            if (!closed) {
                closed = true
                runCatching { document.close() }
            }
        }
    }

    companion object {
        fun open(context: Context, file: File, password: String? = null): PdfDoc {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val document = try {
                PdfiumCore(context).newDocument(descriptor, password)
            } catch (e: Exception) {
                descriptor.close()
                val locked = (e.message.orEmpty() + e.javaClass.name).contains("password", ignoreCase = true)
                if (locked) throw PasswordRequired(password != null)
                throw e
            }
            val count = document.getPageCount()
            require(count > 0) { "No pages" }
            // Asking pdfium for a page's size reads the whole page, so it is done once per file.
            val kept = PageSizes(File(context.cacheDir, "page-sizes"), file)
            kept.read(count)?.let { (widths, heights) -> return PdfDoc(document, widths, heights) }
            val widths = ArrayList<Int>(count)
            val heights = ArrayList<Int>(count)
            for (i in 0 until count) {
                val page = document.openPage(i)
                widths += (page?.getPageWidthPoint() ?: 0).coerceAtLeast(1)
                heights += (page?.getPageHeightPoint() ?: 0).coerceAtLeast(1)
                page?.close()
            }
            kept.write(widths, heights)
            return PdfDoc(document, widths, heights)
        }
    }
}
