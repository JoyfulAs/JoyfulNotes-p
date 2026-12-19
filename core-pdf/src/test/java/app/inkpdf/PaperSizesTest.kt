package app.inkpdf.pdf

import app.inkpdf.model.PageOp
import app.inkpdf.model.PageRef
import app.inkpdf.model.Pages
import com.tom_roush.pdfbox.pdmodel.PDDocument
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PaperSizesTest {
    private val folder = Files.createTempDirectory("joyfulnote-paper-size").toFile()
    private val source = File(folder, "source.pdf").also { createBlankPdf(it, 300f, 400f) }

    private fun build(plan: List<PageRef>) = File.createTempFile("built", ".pdf", folder).also {
        buildPages(source, { name -> error(name) }, plan, it)
    }

    private fun size(plan: List<PageRef>, page: Int) =
        PDDocument.load(build(plan)).use { it.getPage(page).mediaBox.let { b -> b.width to b.height } }

    @Test
    fun rotatingTheNeighbourDoesNotReshapeAnAddedPage() {
        try {
            val start = Pages.original(1)
            val add = PageOp.Add(1, listOf(PageRef(PageRef.BLANK)))
            val (plan, op) = pinPaperSizes(start, add) { build(start) }
            val added = Pages.apply(plan, op)
            assertEquals(300f to 400f, size(added, 1))
            assertEquals(300f to 400f, size(Pages.apply(added, PageOp.Rotate(0, true)), 1))
        } finally { folder.deleteRecursively() }
    }

    @Test
    fun anOlderPlanIsPinnedBeforeItsNextEdit() {
        try {
            val old = Pages.original(1) + PageRef(PageRef.LINED)
            val rotate = PageOp.Rotate(0, true)
            val (plan, op) = pinPaperSizes(old, rotate) { build(old) }
            assertEquals(300f to 400f, size(Pages.apply(plan, op), 1))
        } finally { folder.deleteRecursively() }
    }
}
