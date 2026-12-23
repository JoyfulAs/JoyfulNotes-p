package app.inkpdf.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayInputStream
import java.io.File

/** A word read off a scanned page; the sizes are fractions of the picture's width and height. */
data class ScanWord(val text: String, val left: Float, val top: Float, val width: Float, val height: Float)

/** One cleaned-up picture of a page and the words found on it. */
class ScanSheet(val picture: File, val words: List<ScanWord> = emptyList(), val blackAndWhite: Boolean = false)

/** Makes a PDF of scanned pages. Found words are written invisibly, so the file can be searched. */
object ScanPdf {
    private class Placed(val sheet: ScanSheet, val x: Float, val y: Float, val w: Float, val h: Float)

    /**
     * One page per picture. With [cards], two pictures share an A4 page, one above the other,
     * as for the two sides of an identity card.
     */
    fun write(sheets: List<ScanSheet>, target: File, cards: Boolean = false) {
        require(sheets.isNotEmpty())
        PDDocument().use { doc ->
            if (cards) {
                sheets.chunked(2).forEach { pair ->
                    val a4 = PDRectangle.A4
                    // Larger than a real card, so the small print stays readable.
                    val width = 340f
                    val placed = pair.mapIndexed { i, sheet ->
                        val (w, h) = size(sheet.picture)
                        val tall = minOf(width * h / w, a4.height / 2 - 60f)
                        val wide = tall * w / h
                        val middle = a4.height * (if (i == 0) 0.73f else 0.3f)
                        Placed(sheet, (a4.width - wide) / 2, middle - tall / 2, wide, tall)
                    }
                    page(doc, a4, placed)
                }
            } else {
                sheets.forEach { sheet ->
                    val (w, h) = size(sheet.picture)
                    // A4 wide, keeping the shape of the picture.
                    val box = PDRectangle(595f, (595f * h / w).coerceIn(100f, 3000f))
                    page(doc, box, listOf(Placed(sheet, 0f, 0f, box.width, box.height)))
                }
            }
            doc.save(target)
        }
    }

    private fun size(file: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not a picture" }
        return bounds.outWidth to bounds.outHeight
    }

    private fun page(doc: PDDocument, box: PDRectangle, placed: List<Placed>) {
        val page = PDPage(box)
        doc.addPage(page)
        PDPageContentStream(doc, page).use { out ->
            placed.forEach { p ->
                out.drawImage(picture(doc, p.sheet), p.x, p.y, p.w, p.h)
                words(out, p)
            }
        }
    }

    /**
     * Pages made black and white are stored at one bit per pixel. Everything else stays JPEG, so
     * faint pencil and small photographs are never thresholded away.
     */
    private fun picture(doc: PDDocument, sheet: ScanSheet): PDImageXObject {
        val file = sheet.picture
        val bitmap: Bitmap? = if (sheet.blackAndWhite) BitmapFactory.decodeFile(file.path) else null
        val bits = bitmap?.let { PdfTools.oneBit(it) }
        if (bitmap != null && bits != null) {
            val image = PDImageXObject(
                doc, ByteArrayInputStream(bits), COSName.FLATE_DECODE, bitmap.width, bitmap.height, 1, PDDeviceGray.INSTANCE,
            )
            bitmap.recycle()
            return image
        }
        bitmap?.recycle()
        return JPEGFactory.createFromStream(doc, ByteArrayInputStream(file.readBytes()))
    }

    @Suppress("DEPRECATION")
    private fun words(out: PDPageContentStream, p: Placed) {
        val font = PDType1Font.HELVETICA
        p.sheet.words.forEach { word ->
            // The built-in font covers Latin letters only; anything else is left out.
            val units = runCatching { font.getStringWidth(word.text) / 1000f }.getOrNull()
            if (units == null || units <= 0f) return@forEach
            val height = word.height * p.h
            val size = minOf(height, word.width * p.w / units).coerceAtLeast(1f)
            out.beginText()
            out.appendRawCommands("3 Tr\n") // neither filled nor outlined: there, but unseen
            out.setFont(font, size)
            out.newLineAtOffset(p.x + word.left * p.w, p.y + p.h - (word.top + word.height) * p.h + height * 0.2f)
            out.showText(word.text)
            out.endText()
        }
    }
}
