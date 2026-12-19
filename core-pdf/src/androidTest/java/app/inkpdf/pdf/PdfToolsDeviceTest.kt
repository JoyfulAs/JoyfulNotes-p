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
}
