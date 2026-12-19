package app.inkpdf.pdf

import app.inkpdf.model.PageRef
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PageBuilderTest {
    private fun marker(document: PDDocument, page: PDPage, x: Float) {
        PDPageContentStream(document, page).use { stream ->
            stream.addRect(x, 80f, 45f, 25f)
            stream.fill()
        }
    }

    private fun hasMarker(page: PDPage, x: Int): Boolean {
        val content = page.contents?.use { String(it.readBytes(), Charsets.ISO_8859_1) }.orEmpty()
        return Regex("""\b$x(?:\.0)?\s+80(?:\.0)?\s+45(?:\.0)?\s+25(?:\.0)?\s+re\b""")
            .containsMatchIn(content)
    }

    @Test
    fun reordersPagesAndImportsWithoutChangingSourcePdfs() {
        val folder = Files.createTempDirectory("joyfulnote-page-order-test").toFile()
        try {
            val source = File(folder, "source.pdf")
            val imported = File(folder, "imported.pdf")
            val output = File(folder, "output.pdf")

            PDDocument().use { document ->
                val first = PDPage(PDRectangle(300f, 400f))
                val second = PDPage(PDRectangle(500f, 600f))
                document.addPage(first)
                document.addPage(second)
                marker(document, first, 33f)
                marker(document, second, 22f)
                document.save(source)
            }
            PDDocument().use { document ->
                val page = PDPage(PDRectangle(250f, 350f))
                document.addPage(page)
                marker(document, page, 11f)
                document.save(imported)
            }

            buildPages(
                source,
                { name ->
                    assertEquals("add-123", name)
                    imported
                },
                listOf(
                    PageRef("add-123", 0),
                    PageRef(PageRef.ORIGINAL, 1, turn = 1),
                    PageRef(PageRef.ORIGINAL, 0),
                ),
                output,
            )

            PDDocument.load(output).use { document ->
                assertEquals(3, document.numberOfPages)
                assertEquals(250f, document.getPage(0).mediaBox.width, 0.1f)
                assertEquals(350f, document.getPage(0).mediaBox.height, 0.1f)
                assertEquals(500f, document.getPage(1).mediaBox.width, 0.1f)
                assertEquals(600f, document.getPage(1).mediaBox.height, 0.1f)
                assertEquals(90, document.getPage(1).rotation)
                assertEquals(300f, document.getPage(2).mediaBox.width, 0.1f)
                assertEquals(400f, document.getPage(2).mediaBox.height, 0.1f)
                // Content operators must survive imports and reordering, not just page metadata.
                assertTrue(hasMarker(document.getPage(0), 11))
                assertTrue(hasMarker(document.getPage(1), 22))
                assertTrue(hasMarker(document.getPage(2), 33))
            }

            PDDocument.load(source).use { original ->
                assertEquals(2, original.numberOfPages)
                assertEquals(300f, original.getPage(0).mediaBox.width, 0.1f)
                assertEquals(500f, original.getPage(1).mediaBox.width, 0.1f)
            }
            PDDocument.load(imported).use { original ->
                assertEquals(1, original.numberOfPages)
                assertEquals(250f, original.getPage(0).mediaBox.width, 0.1f)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun missingSourcePagesFailWithoutWritingAnOutput() {
        val folder = Files.createTempDirectory("joyfulnote-invalid-page-test").toFile()
        try {
            val source = File(folder, "source.pdf")
            val output = File(folder, "output.pdf")
            createBlankPdf(source, 595f, 842f)

            var failed = false
            try {
                buildPages(
                    source,
                    { error("No imported PDF should be requested.") },
                    listOf(PageRef(PageRef.ORIGINAL, 1)),
                    output,
                )
            } catch (_: IllegalStateException) {
                failed = true
            }

            assertTrue(failed)
            assertEquals(false, output.exists())
            PDDocument.load(source).use { original ->
                assertEquals(1, original.numberOfPages)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun createsAndBuildsAStyledOnePagePdf() {
        val folder = Files.createTempDirectory("joyfulnote-paper-test").toFile()
        try {
            val source = File(folder, "source.pdf")
            val output = File(folder, "output.pdf")
            createBlankPdf(source, 595f, 842f)

            buildPages(
                source,
                { error("No imported page is expected.") },
                listOf(
                    PageRef(
                        PageRef.LINED,
                        backgroundArgb = 0xF7F1E8,
                        widthPt = 612f,
                        heightPt = 792f,
                    )
                ),
                output,
            )

            PDDocument.load(output).use { document ->
                assertEquals(1, document.numberOfPages)
                assertEquals(612f, document.getPage(0).mediaBox.width, 0.1f)
                assertEquals(792f, document.getPage(0).mediaBox.height, 0.1f)
            }
        } finally {
            folder.deleteRecursively()
        }
    }
    @Test
    fun blankAndLinedPaperRenderTheirBackgroundAndRuleLines() {
        val folder = Files.createTempDirectory("joyfulnote-paper-content-test").toFile()
        try {
            val source = File(folder, "source.pdf")
            val output = File(folder, "output.pdf")
            createBlankPdf(source, 595f, 842f)

            buildPages(
                source,
                { error("No imported page is expected.") },
                listOf(
                    PageRef(PageRef.BLANK, backgroundArgb = 0xE7F0FA),
                    PageRef(PageRef.LINED, backgroundArgb = 0x202124),
                ),
                output,
            )

            PDDocument.load(output).use { document ->
                assertEquals(2, document.numberOfPages)
                val blank = document.getPage(0).contents.use { String(it.readBytes(), Charsets.ISO_8859_1) }
                val lined = document.getPage(1).contents.use { String(it.readBytes(), Charsets.ISO_8859_1) }
                fun assertBackground(stream: String, rgb: Int) {
                    val values = Regex("""([\d.]+)\s+([\d.]+)\s+([\d.]+)\s+rg\b""")
                        .find(stream)?.groupValues?.drop(1)?.map(String::toFloat)
                    assertTrue("Paper background color operator is missing", values != null)
                    val expected = listOf((rgb shr 16 and 0xFF), (rgb shr 8 and 0xFF), (rgb and 0xFF))
                    values!!.zip(expected).forEach { (actual, channel) ->
                        assertEquals(channel / 255f, actual, 0.002f)
                    }
                    assertTrue("Paper background must fill a rectangle", Regex("\\bre\\b").containsMatchIn(stream) && Regex("\\bf\\b").containsMatchIn(stream))
                }
                assertBackground(blank, 0xE7F0FA)
                assertBackground(lined, 0x202124)
                assertTrue("Lined paper must contain repeated rule strokes", Regex("\\s+l\\b").findAll(lined).count() > 10)
                assertEquals("Blank paper should not add rule strokes", 0, Regex("\\s+l\\b").findAll(blank).count())
            }
        } finally {
            folder.deleteRecursively()
        }
    }

}
