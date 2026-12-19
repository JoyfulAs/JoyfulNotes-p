package app.inkpdf.pdf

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
 * Draws the marks on top of the original pages, so their text stays sharp and selectable. With
 * [onlyMarked] only the pages that have ink or notes are kept. Returns how many pages were written.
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

private fun draw(doc: PDDocument, page: PDPage, marks: PageMarks, states: MutableMap<Pair<Float, Boolean>, PDExtendedGraphicsState>) {
    val frame = Frame(page)
    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { out ->
        marks.strokes.forEach { ink(out, frame, it, states) }
        marks.notes.forEach { place(doc, out, frame, it) }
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
    val rgb = floatArrayOf((s.color shr 16 and 255) / 255f, (s.color shr 8 and 255) / 255f, (s.color and 255) / 255f)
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
    val light = tapeBase(s.color)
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
