package app.inkpdf.pdf

import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSArray
import app.inkpdf.model.Codec
import app.inkpdf.model.Area
import android.graphics.Bitmap
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Note
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.model.isUniform
import app.inkpdf.model.simplify
import app.inkpdf.model.outline
import app.inkpdf.model.tapeBase
import app.inkpdf.model.toPdfSpace
import app.inkpdf.render.Painter
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import kotlin.math.ceil
import app.inkpdf.model.NoteType
import kotlin.math.hypot

/** How the displayed page relates to PDF user space. */
internal class Frame(page: PDPage) {
    private val box = page.cropBox
    private val rotation = ((page.rotation % 360) + 360) % 360
    private val turned = rotation == 90 || rotation == 270
    val width = if (turned) box.height else box.width
    val height = if (turned) box.width else box.height

    /** Takes page units (fractions of the displayed width). */
    fun map(x: Float, y: Float): Pt =
        toPdfSpace(x, y * width / height, box.lowerLeftX, box.lowerLeftY, box.width, box.height, rotation)
}

/**
 * Puts the marks on the original pages as annotations, one for each stroke and note, so their text
 * stays sharp and selectable and another app can erase the ink piece by piece. With [onlyMarked]
 * only the pages that have ink or notes are kept. Returns how many pages were written.
 */
fun exportWithInk(source: File, marks: Map<Int, PageMarks>, target: File, onlyMarked: Boolean = false): Int {
    PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
        // One graphics state per opacity for the whole file, however many strokes there are.
        val states = HashMap<Pair<Float, Boolean>, PDExtendedGraphicsState>()
        marks.forEach { (index, page) ->
            if (!page.isEmpty && index < doc.numberOfPages) draw(doc, doc.getPage(index), page, states)
        }
        if (onlyMarked) {
            for (i in doc.numberOfPages - 1 downTo 0) if (marks[i]?.isEmpty != false) doc.removePage(i)
        }
        val count = doc.numberOfPages
        if (count > 0) doc.save(target)
        return count
    }
}

// Where each annotation keeps what JoyfulNotes needs to take it back as ink.
private val STROKE = COSName.getPDFName("JNDataStroke")
private val NOTE = COSName.getPDFName("JNDataNote")

private fun draw(doc: PDDocument, page: PDPage, marks: PageMarks, states: MutableMap<Pair<Float, Boolean>, PDExtendedGraphicsState>) {
    val frame = Frame(page)
    val annotations = page.annotations
    marks.strokes.forEach { s ->
        if (s.points.isEmpty()) return@forEach
        val pad = s.width
        val b = s.bounds
        val area = Area(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad)
        val subtype = if (s.kind == Kind.TAPE) "Square" else "Ink"
        val made = annotation(doc, page, frame, area, subtype, STROKE, Codec.strokes(listOf(s))) { ink(it, frame, s, states) }
        if (s.kind != Kind.TAPE) {
            val line = COSArray()
            s.points.forEach { val at = frame.map(it.x, it.y); line.add(COSFloat(at.x)); line.add(COSFloat(at.y)) }
            made.cosObject.setItem(COSName.getPDFName("InkList"), COSArray().apply { add(line) })
            made.cosObject.setItem(COSName.C, COSArray().apply {
                intArrayOf(16, 8, 0).forEach { add(COSFloat((s.paint shr it and 255) / 255f)) }
            })
            made.cosObject.setItem(COSName.getPDFName("BS"), COSDictionary().apply { setFloat(COSName.W, s.width * frame.width) })
        }
        annotations.add(made)
    }
    marks.notes.forEach { n ->
        annotations.add(
            annotation(doc, page, frame, Painter.area(n), "Stamp", NOTE, Codec.notes(listOf(n))) { place(doc, it, frame, n) },
        )
    }
    page.annotations = annotations
}

private fun annotation(
    doc: PDDocument, page: PDPage, frame: Frame, area: Area, subtype: String,
    key: COSName, data: ByteArray, paint: (PDPageContentStream) -> Unit,
): PDAnnotation {
    val corners = listOf(
        frame.map(area.left, area.top), frame.map(area.right, area.top),
        frame.map(area.left, area.bottom), frame.map(area.right, area.bottom),
    )
    val rect = PDRectangle(
        corners.minOf { it.x }, corners.minOf { it.y },
        corners.maxOf { it.x } - corners.minOf { it.x }, corners.maxOf { it.y } - corners.minOf { it.y },
    )
    // The picture is drawn in the page's own coordinates, with its box set to the same rectangle.
    val look = PDAppearanceStream(doc)
    look.bBox = rect
    look.resources = PDResources()
    PDPageContentStream(doc, look).use(paint)
    val made = PDAnnotationMarkup()
    made.cosObject.setName(COSName.SUBTYPE, subtype)
    made.rectangle = rect
    made.isPrinted = true
    made.cosObject.setString(COSName.T, "JoyfulNotes")
    made.cosObject.setItem(key, COSString(data))
    made.appearance = PDAppearanceDictionary().apply { setNormalAppearance(look) }
    return made
}

/**
 * Takes back the ink this app saved into [source]: returns the marks by page and writes the file
 * without them to [target]. Null when there is none, and nothing is written.
 */
fun takeInk(source: File, target: File): Map<Int, PageMarks>? {
    PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
        if (doc.isEncrypted) return null
        val found = HashMap<Int, PageMarks>()
        for (i in 0 until doc.numberOfPages) {
            val page = doc.getPage(i)
            val strokes = ArrayList<Stroke>()
            val notes = ArrayList<Note>()
            val others = page.annotations.filter { annotation ->
                val stroke = annotation.cosObject.getDictionaryObject(STROKE) as? COSString
                val note = annotation.cosObject.getDictionaryObject(NOTE) as? COSString
                // One that cannot be read stays on the page as it is.
                when {
                    stroke != null -> runCatching { strokes.addAll(Codec.strokes(stroke.bytes)) }.isFailure
                    // A picture whose file is not on this phone lives only in the annotation: leave it there.
                    note != null -> runCatching {
                        val read = Codec.notes(note.bytes)
                        val gone = read.any { n ->
                            n.type == NoteType.IMAGE && n.audio?.let { name -> Painter.pictures?.let { File(it, name).isFile } } != true
                        }
                        if (!gone) notes.addAll(read)
                        gone
                    }.getOrDefault(true)
                    else -> true
                }
            }
            if (strokes.isEmpty() && notes.isEmpty()) continue
            page.annotations = others
            found[i] = PageMarks(strokes, notes)
        }
        if (found.isEmpty()) return null
        doc.save(target)
        return found
    }
}

/** Leaves the page's ink on show but no longer to be taken back, as when the page is turned. */
internal fun forgetInk(page: PDPage) {
    page.annotations.forEach {
        it.cosObject.removeItem(STROKE)
        it.cosObject.removeItem(NOTE)
    }
}

/** A quick look for this app's ink, without reading the file as a PDF. */
fun mayHoldInk(file: File): Boolean {
    val wanted = "/JNData".toByteArray()
    var matched = 0
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return false
            for (i in 0 until n) {
                matched = if (buffer[i] == wanted[matched]) matched + 1 else if (buffer[i] == wanted[0]) 1 else 0
                if (matched == wanted.size) return true
            }
        }
    }
}

private fun ink(out: PDPageContentStream, frame: Frame, s: Stroke, states: MutableMap<Pair<Float, Boolean>, PDExtendedGraphicsState>) {
    out.saveGraphicsState()
    val alpha = if (s.nib == Nib.PENCIL) s.alpha * 0.7f else s.alpha
    val highlight = s.kind == Kind.HIGHLIGHT
    out.setGraphicsStateParameters(states.getOrPut(alpha to highlight) {
        PDExtendedGraphicsState().also {
            it.strokingAlphaConstant = alpha
            it.nonStrokingAlphaConstant = alpha
            if (highlight) it.cosObject.setName(COSName.BM, "Multiply")
        }
    })
    val rgb = floatArrayOf((s.paint shr 16 and 255) / 255f, (s.paint shr 8 and 255) / 255f, (s.paint and 255) / 255f)
    val color = PDColor(rgb, PDDeviceRGB.INSTANCE)
    // Points closer to the line than a twentieth of the pen width cannot be seen.
    val tolerance = s.width * 0.05f
    if (s.kind == Kind.TAPE && s.points.size > 1) {
        tape(out, frame, s, color)
    } else if (s.isUniform()) {
        out.setStrokingColor(color)
        out.setLineWidth(s.width * frame.width)
        out.setLineCapStyle(if (s.nib == Nib.BAND || s.kind == Kind.TAPE) 0 else 1)
        out.setLineJoinStyle(1)
        val points = simplify(s.points, tolerance).map { frame.map(it.x, it.y) }
        out.moveTo(points[0].x, points[0].y)
        if (points.size == 1) out.lineTo(points[0].x, points[0].y)
        else points.drop(1).forEach { out.lineTo(it.x, it.y) }
        out.stroke()
    } else {
        out.setNonStrokingColor(color)
        outline(s).forEach { polygon ->
            val points = simplify(polygon + polygon.first(), tolerance).dropLast(1).map { frame.map(it.x, it.y) }
            if (points.size < 3) return@forEach
            out.moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { out.lineTo(it.x, it.y) }
            out.closePath()
        }
        out.fill()
    }
    out.restoreGraphicsState()
}

/** A tape: the dragged rectangle in the tape colour, with light diagonal stripes. */
private fun tape(out: PDPageContentStream, frame: Frame, s: Stroke, color: PDColor) {
    val a = s.points.first()
    val b = s.points.last()
    val left = minOf(a.x, b.x)
    val right = maxOf(a.x, b.x)
    val top = minOf(a.y, b.y)
    val bottom = maxOf(a.y, b.y)
    if (right - left <= 0f || bottom - top <= 0f) return
    val corners = listOf(frame.map(left, top), frame.map(right, top), frame.map(right, bottom), frame.map(left, bottom))
    fun rectangle() {
        out.moveTo(corners[0].x, corners[0].y)
        corners.drop(1).forEach { out.lineTo(it.x, it.y) }
        out.closePath()
    }
    out.setNonStrokingColor(color)
    rectangle()
    out.fill()
    // The stripes are cut to the rectangle.
    rectangle()
    out.clip()
    val light = tapeBase(s.paint)
    val stripe = floatArrayOf((light shr 16 and 255) / 255f, (light shr 8 and 255) / 255f, (light and 255) / 255f)
    val x0 = corners.minOf { it.x }
    val x1 = corners.maxOf { it.x }
    val y0 = corners.minOf { it.y }
    val y1 = corners.maxOf { it.y }
    val gap = maxOf(frame.width * 0.02f, 6f)
    out.setStrokingColor(PDColor(stripe, PDDeviceRGB.INSTANCE))
    out.setLineWidth(gap * 0.4f)
    var x = x0 - (y1 - y0)
    while (x < x1) {
        out.moveTo(x, y0)
        out.lineTo(x + (y1 - y0), y1)
        x += gap
    }
    out.stroke()
}

/** Notes are placed as pictures, which keeps Arabic and any other script correct. */
private fun place(doc: PDDocument, out: PDPageContentStream, frame: Frame, n: Note) {
    val a = Painter.area(n)
    val pageWidth = 1600f
    val w = ceil(a.width * pageWidth).toInt().coerceIn(1, 3000)
    val h = ceil(a.height * pageWidth).toInt().coerceIn(1, 3000)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.translate(-a.left * pageWidth, -a.top * pageWidth)
    Painter.note(canvas, n, pageWidth)
    // LosslessFactory copies the bitmap into the PDF image stream; release the large pixel
    // buffer immediately afterwards instead of retaining it for the whole export.
    val image = try {
        LosslessFactory.createFromImage(doc, bitmap)
    } finally {
        bitmap.recycle()
    }
    val origin = frame.map(a.left, a.bottom)
    val right = frame.map(a.right, a.bottom)
    val up = frame.map(a.left, a.top)
    out.drawImage(
        image,
        Matrix(right.x - origin.x, right.y - origin.y, up.x - origin.x, up.y - origin.y, origin.x, origin.y),
    )
}
