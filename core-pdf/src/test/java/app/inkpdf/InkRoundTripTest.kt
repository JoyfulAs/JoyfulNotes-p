package app.inkpdf

import app.inkpdf.model.Kind
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.pdf.exportWithInk
import app.inkpdf.pdf.mayHoldInk
import app.inkpdf.pdf.takeInk
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** Ink saved into a PDF can be erased elsewhere, and comes back as ink here. */
class InkRoundTripTest {
    @Test
    fun savedInkIsAnnotationsAndComesBack() {
        val folder = Files.createTempDirectory("joyfulnote-ink").toFile()
        try {
            val source = folder.resolve("source.pdf")
            PDDocument().use { it.addPage(PDPage()); it.addPage(PDPage()); it.save(source) }
            val points = listOf(Pt(0.1f, 0.1f, 1f), Pt(0.4f, 0.2f, 1f), Pt(0.6f, 0.5f, 1f))
            val stroke = Stroke(Kind.HIGHLIGHT, 0xFFD60A, 0.02f, 0.4f, points)
            val saved = folder.resolve("saved.pdf")
            assertFalse(mayHoldInk(source))
            assertNull(takeInk(source, folder.resolve("none.pdf")))

            exportWithInk(source, mapOf(1 to PageMarks(listOf(stroke, stroke))), saved)
            assertTrue(mayHoldInk(saved))
            PDDocument.load(saved).use {
                assertEquals(0, it.getPage(0).annotations.size)
                assertEquals(listOf("Ink", "Ink"), it.getPage(1).annotations.map { a -> a.subtype })
            }

            val clean = folder.resolve("clean.pdf")
            val marks = takeInk(saved, clean)!!
            assertEquals(2, marks.getValue(1).strokes.size)
            val back = marks.getValue(1).strokes.first()
            assertEquals(stroke.color, back.color)
            assertEquals(stroke.width, back.width, 0f)
            assertEquals(stroke.points.size, back.points.size)
            PDDocument.load(clean).use { assertEquals(0, it.getPage(1).annotations.size) }
        } finally {
            folder.deleteRecursively()
        }
    }
}
