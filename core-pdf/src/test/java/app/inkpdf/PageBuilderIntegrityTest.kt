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

/** Regression coverage for page-plan output: source content must remain attached to its page. */
class PageBuilderIntegrityTest {
    private fun addMarker(document: PDDocument, page: PDPage, x: Float) {
        PDPageContentStream(document, page).use { stream ->
            stream.addRect(x, 80f, 45f, 25f)
            stream.fill()
        }
    }

    private fun containsMarker(page: PDPage, x: Int): Boolean {
        val content = page.contents?.use { String(it.readBytes(), Charsets.ISO_8859_1) }.orEmpty()
        return Regex("""\b$x(?:\.0)?\s+80(?:\.0)?\s+45(?:\.0)?\s+25(?:\.0)?\s+re\b""")
            .containsMatchIn(content)
    }

    @Test
    fun importedAndOriginalPageContentStaysWithEachPageThroughReorderAndRotation() {
        val folder = Files.createTempDirectory("joyfulnote-page-integrity").toFile()
        try {
            val source = File(folder, "source.pdf")
            val imported = File(folder, "imported.pdf")
            val output = File(folder, "output.pdf")

            PDDocument().use { document ->
                listOf(300f, 320f, 340f).forEachIndexed { index, width ->
                    val page = PDPage(PDRectangle(width, 400f + index * 20))
                    document.addPage(page)
                    addMarker(document, page, (10 + index * 10).toFloat())
                }
                document.save(source)
            }
            PDDocument().use { document ->
                listOf(250f, 270f).forEachIndexed { index, width ->
                    val page = PDPage(PDRectangle(width, 350f + index * 20))
                    document.addPage(page)
                    addMarker(document, page, (40 + index * 10).toFloat())
                }
                document.save(imported)
            }

            buildPages(
                source,
                { name ->
                    assertEquals("inserted-pdf", name)
                    imported
                },
                listOf(
                    PageRef("inserted-pdf", 1, turn = 3),
                    PageRef(PageRef.ORIGINAL, 2, turn = 1),
                    PageRef(PageRef.ORIGINAL, 0),
                    PageRef("inserted-pdf", 0, turn = 2),
                    PageRef(PageRef.ORIGINAL, 1, turn = 3),
                ),
                output,
            )

            val expectedMarkers = listOf(50, 30, 10, 40, 20)
            val expectedWidths = listOf(270f, 340f, 300f, 250f, 320f)
            val expectedHeights = listOf(370f, 440f, 400f, 350f, 420f)
            PDDocument.load(output).use { result ->
                assertEquals(expectedMarkers.size, result.numberOfPages)
                result.pages.forEachIndexed { index, page ->
                    assertTrue("Marker for source page ${expectedMarkers[index]} lost or misplaced",
                        containsMarker(page, expectedMarkers[index]))
                    assertEquals(expectedWidths[index], page.mediaBox.width, 0.1f)
                    assertEquals(expectedHeights[index], page.mediaBox.height, 0.1f)
                }
                assertEquals(270, result.getPage(0).rotation)
                assertEquals(90, result.getPage(1).rotation)
                assertEquals(180, result.getPage(3).rotation)
                assertEquals(270, result.getPage(4).rotation)
            }

            PDDocument.load(source).use { untouched ->
                assertEquals(3, untouched.numberOfPages)
                assertTrue(containsMarker(untouched.getPage(0), 10))
                assertTrue(containsMarker(untouched.getPage(1), 20))
                assertTrue(containsMarker(untouched.getPage(2), 30))
            }
            PDDocument.load(imported).use { untouched ->
                assertEquals(2, untouched.numberOfPages)
                assertTrue(containsMarker(untouched.getPage(0), 40))
                assertTrue(containsMarker(untouched.getPage(1), 50))
            }
        } finally {
            folder.deleteRecursively()
        }
    }
}
