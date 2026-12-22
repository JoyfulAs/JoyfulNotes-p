package app.inkpdf.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Random
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class PdfToolsDeviceTest {
    private lateinit var dir: File
    private lateinit var pdf: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context)
        dir = File(context.cacheDir, "pdf-tools-device-tests").apply {
            deleteRecursively()
            mkdirs()
        }
        val random = Random(7)
        val images = (0..1).map { index ->
            val width = 2400
            val height = 1600
            val pixels = IntArray(width * height) { random.nextInt() or (0xFF shl 24) }
            val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            File(dir, "page-$index.jpg").also { file ->
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
                bitmap.recycle()
            }
        }
        pdf = File(dir, "input.pdf")
        PdfTools.imagesToPdf(images, pdf)
    }

    @Test
    fun imagesToPdf() {
        PDDocument.load(pdf).use { assertEquals(2, it.numberOfPages) }
    }

    @Test
    fun pdfToImages() {
        val output = File(dir, "pages.zip")
        PdfTools.pdfToImages(pdf, output)
        ZipFile(output).use { zip ->
            assertEquals(2, zip.size())
            val image = zip.getInputStream(zip.getEntry("page-001.jpg"))
                .use { BitmapFactory.decodeStream(it) }
            assertTrue(image.width > 500)
            image.recycle()
        }
    }

    @Test
    fun extractImages() {
        val output = File(dir, "pictures.zip")
        PdfTools.extractImages(pdf, output)
        ZipFile(output).use { assertEquals(2, it.size()) }
    }

    @Test
    fun compress() {
        val output = File(dir, "compressed.pdf")
        PdfTools.compress(pdf, output)
        assertTrue(output.length() < pdf.length())
        PDDocument.load(output).use { assertEquals(2, it.numberOfPages) }
    }

    @Test
    fun maximumBeatsSmaller() {
        val smaller = File(dir, "smaller.pdf")
        val most = File(dir, "most.pdf")
        PdfTools.compress(pdf, smaller, CompressLevel.SMALLEST)
        PdfTools.compress(pdf, most, CompressLevel.MAXIMUM)
        assertTrue(most.length() < smaller.length())
        PDDocument.load(most).use { assertEquals(2, it.numberOfPages) }
    }

    /** A black-and-white scan with a little noise, the kind of page one bit per pixel suits. */
    @Test
    fun maximumShrinksScannedPages() {
        val bitmap = Bitmap.createBitmap(1700, 2400, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(250, 250, 250))
        val ink = android.graphics.Paint().apply { color = android.graphics.Color.BLACK; textSize = 34f; isAntiAlias = true }
        for (line in 0 until 50) canvas.drawText("The quick brown fox jumps over the lazy dog $line, and again.", 120f, 150f + line * 44f, ink)
        val jpg = File(dir, "scan.jpg")
        jpg.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it) }
        bitmap.recycle()
        val scan = File(dir, "scan.pdf")
        PdfTools.imagesToPdf(listOf(jpg), scan)
        val output = File(dir, "scan-small.pdf")
        val report = PdfTools.compress(scan, output, CompressLevel.MAXIMUM)
        assertTrue(output.length() < scan.length() / 3)
        assertEquals(1, report.pages)
        PdfTools.pdfToImages(output, File(dir, "scan-pages.zip"))
    }

    @Test
    fun noPicturesIsExplained() {
        val plain = File(dir, "plain.pdf")
        createBlankPdf(plain, 300f, 400f)
        try {
            PdfTools.extractImages(plain, File(dir, "empty.zip"))
            throw AssertionError("Expected a clear error when a PDF has no images.")
        } catch (_: ToolError) {
            // Expected: empty image extraction must be reported to the user.
        }
    }

    @Test
    fun scanBecomesASearchablePdf() {
        val bitmap = Bitmap.createBitmap(1000, 1400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        val picture = File(dir, "scan.jpg")
        picture.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        val words = listOf(ScanWord("zebra", 0.1f, 0.1f, 0.3f, 0.04f), ScanWord("\u062d\u0645\u0627\u0631", 0.1f, 0.2f, 0.3f, 0.04f))
        val output = File(dir, "scan.pdf")
        ScanPdf.write(listOf(ScanSheet(picture, words), ScanSheet(picture)), output)
        PDDocument.load(output).use {
            assertEquals(2, it.numberOfPages)
            assertTrue(com.tom_roush.pdfbox.text.PDFTextStripper().getText(it).contains("zebra"))
        }
        val card = File(dir, "card.pdf")
        ScanPdf.write(listOf(ScanSheet(picture), ScanSheet(picture)), card, cards = true)
        PDDocument.load(card).use { assertEquals(1, it.numberOfPages) }
    }
}
