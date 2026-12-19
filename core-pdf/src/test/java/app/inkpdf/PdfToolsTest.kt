package app.inkpdf.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PdfToolsTest {
    private val folder = Files.createTempDirectory("joyfulnote-tools").toFile()

    @After fun clean() { folder.deleteRecursively() }

    private fun pdf(name: String, vararg widths: Int) = File(folder, name).also { file ->
        PDDocument().use { doc ->
            widths.forEach { doc.addPage(PDPage(PDRectangle(it.toFloat(), 500f))) }
            doc.save(file)
        }
    }

    private fun widths(file: File) =
        PDDocument.load(file).use { doc -> doc.pages.map { it.mediaBox.width.toInt() } }

    private fun refused(block: () -> Unit) {
        try { block(); fail("Expected a ToolError") } catch (_: ToolError) {}
    }

    @Test fun pageRanges() {
        assertEquals(listOf(0, 1, 2, 4), PdfTools.parsePages("1-3, 5", 6))
        assertEquals(listOf(3, 4, 5), PdfTools.parsePages("4-", 6))
        assertEquals(listOf(0, 1), PdfTools.parsePages("2,1,2", 6))
        listOf("", "0", "7", "3-2", "a", "1-99999999999").forEach { assertNull(it, PdfTools.parsePages(it, 6)) }
    }

    @Test fun mergeKeepsOrder() {
        val out = File(folder, "out.pdf")
        PdfTools.merge(listOf(pdf("a.pdf", 300, 310), pdf("b.pdf", 320)), out)
        assertEquals(listOf(300, 310, 320), widths(out))
        refused { PdfTools.merge(listOf(pdf("c.pdf", 300)), out) }
    }

    @Test fun extractPages() {
        val source = pdf("s.pdf", 300, 310, 320, 330)
        val before = source.readBytes()
        val out = File(folder, "out.pdf")
        PdfTools.extractPages(source, "2,4", out)
        assertEquals(listOf(310, 330), widths(out))
        assertTrue(before.contentEquals(source.readBytes()))
    }

    @Test fun removePages() {
        val source = pdf("s.pdf", 300, 310, 320, 330)
        val out = File(folder, "out.pdf")
        PdfTools.removePages(source, "2-3", out)
        assertEquals(listOf(300, 330), widths(out))
        refused { PdfTools.removePages(source, "1-4", out) }
        refused { PdfTools.removePages(source, "9", out) }
    }

    @Test fun protectThenUnlock() {
        val source = pdf("s.pdf", 300, 310)
        val locked = File(folder, "locked.pdf")
        PdfTools.protect(source, "secret", locked)
        refused { PdfTools.extractPages(locked, "1", File(folder, "no.pdf")) }
        refused { PdfTools.unlock(locked, "wrong", File(folder, "no.pdf")) }
        val open = File(folder, "open.pdf")
        PdfTools.unlock(locked, "secret", open)
        PDDocument.load(open).use { assertTrue(!it.isEncrypted) }
        assertEquals(listOf(300, 310), widths(open))
        refused { PdfTools.unlock(source, "", File(folder, "no.pdf")) }
    }
}
