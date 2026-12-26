package app.inkpdf.pdf

import app.inkpdf.model.PageRef
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import java.io.File

/** How many pages a PDF has; fails for damaged or locked files. */
fun pageCount(file: File): Int = PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { it.numberOfPages }

/** Creates the one-page source PDF used by a new editable paper document. */
fun createBlankPdf(target: File, widthPt: Float, heightPt: Float) {
    require(widthPt in 144f..1440f && heightPt in 144f..1440f)
    PDDocument().use { document ->
        document.addPage(PDPage(PDRectangle(widthPt, heightPt)))
        document.save(target)
    }
}

/** Memory first, as that is far quicker than the disk, which only a big file spills onto. */
private fun buffers() = MemoryUsageSetting.setupMixed(32L * 1024 * 1024)

/**
 * Writes [target] with the pages listed in [plan]. The source files are only read. The original's
 * own pages are reordered in place, so its contents list and links keep working.
 */
fun buildPages(original: File, added: (String) -> File, plan: List<PageRef>, target: File) {
    val others = HashMap<String, PDDocument>()
    try {
        PDDocument.load(original, buffers()).use { doc ->
            val own = (0 until doc.numberOfPages).map { doc.getPage(it) }
            require(own.isNotEmpty()) { "The source PDF has no pages." }
            // Things a page inherits from the page tree would be lost when it is moved.
            own.forEach { settle(it, it) }
            for (i in doc.numberOfPages - 1 downTo 0) doc.removePage(i)

            var last = own.first()
            plan.forEach { ref ->
                val page = when (ref.source) {
                    PageRef.ORIGINAL -> own.getOrNull(ref.index)?.also { doc.addPage(it) }
                        ?: error("The page plan refers to a missing original page.")
                    PageRef.BLANK, PageRef.LINED, PageRef.GRID, PageRef.DOTS -> {
                        val like = Frame(last)
                        val width = ref.widthPt.takeIf { it > 0f } ?: like.width
                        val height = ref.heightPt.takeIf { it > 0f } ?: like.height
                        PDPage(PDRectangle(width, height)).also {
                            doc.addPage(it)
                            paper(doc, it, ref.backgroundArgb, ref.source)
                        }
                    }
                    else -> {
                        val source = others.getOrPut(ref.source) {
                            PDDocument.load(added(ref.source), buffers())
                        }
                        require(ref.index in 0 until source.numberOfPages) {
                            "The page plan refers to a missing imported page."
                        }
                        val from = source.getPage(ref.index)
                        doc.importPage(from).also { settle(from, it) }
                    }
                }
                page.rotation = (((page.rotation + ref.turn * 90) % 360) + 360) % 360
                last = page
            }
            doc.save(target)
        }
    } finally {
        others.values.forEach { it.close() }
    }
}

/** Writes onto [to] the size, resources and rotation [from] has, inherited or not. */
private fun settle(from: PDPage, to: PDPage) {
    to.mediaBox = from.mediaBox
    to.cropBox = from.cropBox
    from.resources?.let { to.resources = it }
    to.rotation = from.rotation
}

private fun paper(doc: PDDocument, page: PDPage, color: Int, template: String) {
    val width = page.mediaBox.width
    val height = page.mediaBox.height
    val red = (color shr 16) and 0xFF
    val green = (color shr 8) and 0xFF
    val blue = color and 0xFF
    val brightness = 0.2126f * red + 0.7152f * green + 0.0722f * blue

    PDPageContentStream(doc, page).use { out ->
        out.setNonStrokingColor(red / 255f, green / 255f, blue / 255f)
        out.addRect(0f, 0f, width, height)
        out.fill()
        if (template == PageRef.GRID || template == PageRef.DOTS) {
            val gap = width / 24
            val tone = if (brightness < 90f) 0.34f else 0.72f
            out.setStrokingColor(tone, tone + 0.035f, tone + 0.075f)
            out.setNonStrokingColor(tone - 0.1f, tone - 0.065f, tone - 0.025f)
            val columns = (1 until 24).map { it * gap }
            val rows = generateSequence(height - gap) { it - gap }.takeWhile { it > gap / 2 }.toList()
            if (template == PageRef.GRID) {
                out.setLineWidth(width / 1200)
                columns.forEach { x -> out.moveTo(x, rows.last()); out.lineTo(x, rows.first()) }
                rows.forEach { y -> out.moveTo(columns.first(), y); out.lineTo(columns.last(), y) }
                out.stroke()
            } else {
                val dot = width / 300
                columns.forEach { x -> rows.forEach { y -> out.addRect(x - dot / 2, y - dot / 2, dot, dot) } }
                out.fill()
            }
        }
        if (template == PageRef.LINED) {
            val gap = width / 24
            val line = if (brightness < 90f) 0.34f else 0.72f
            out.setStrokingColor(line, line + 0.035f, line + 0.075f)
            out.setLineWidth(width / 900)
            var y = height - gap * 3
            while (y > gap) {
                out.moveTo(gap, y)
                out.lineTo(width - gap, y)
                y -= gap
            }
            out.stroke()
        }
    }
}
