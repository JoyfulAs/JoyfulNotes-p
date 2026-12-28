package app.inkpdf.render

import java.io.File
import android.util.LruCache
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import app.inkpdf.model.Area
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.abs
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Stroke
import app.inkpdf.model.TextStyleBits
import app.inkpdf.model.isUniform
import app.inkpdf.model.outline
import app.inkpdf.model.tapeBase
import java.util.WeakHashMap

/**
 * Draws marks on an Android canvas, for the screen, copied images and pinned pieces alike.
 * Everything is laid out 1000 units to the page width and then scaled.
 */
object Painter {
    /** Where pictures cut from one file and put on another are kept. Set once, when the app starts. */
    @Volatile
    var pictures: File? = null

    private val loaded = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun picture(name: String): Bitmap? {
        // Only the names this app gives; a file from a backup must not reach outside the folder.
        if (!name.startsWith("snip-") || '/' in name) return null
        loaded.get(name)?.let { return it }
        val folder = pictures ?: return null
        return BitmapFactory.decodeFile(File(folder, name).path)?.also { loaded.put(name, it) }
    }

    private const val U = 1000f
    private val paths = WeakHashMap<Stroke, Path>()

    private fun pathOf(s: Stroke) = Path().apply {
        if (s.isUniform()) {
            moveTo(s.points[0].x * U, s.points[0].y * U)
            if (s.points.size == 1) lineTo(s.points[0].x * U + 0.01f, s.points[0].y * U)
            for (i in 1 until s.points.size) lineTo(s.points[i].x * U, s.points[i].y * U)
        } else {
            fillType = Path.FillType.WINDING
            outline(s).forEach { polygon ->
                moveTo(polygon[0].x * U, polygon[0].y * U)
                for (i in 1 until polygon.size) lineTo(polygon[i].x * U, polygon[i].y * U)
                close()
            }
        }
    }

    /**
     * Tape covers the rectangle between where the drag started and ended: the colour with light
     * diagonal stripes. Once peeled back only a dashed outline is left, so the answer shows.
     */
    private fun tape(canvas: Canvas, s: Stroke, pageWidth: Float, peeled: Boolean) {
        val a = s.points.first()
        val b = s.points.last()
        val x = minOf(a.x, b.x) * pageWidth
        val y = minOf(a.y, b.y) * pageWidth
        val w = kotlin.math.abs(b.x - a.x) * pageWidth
        val h = kotlin.math.abs(b.y - a.y) * pageWidth
        val gap = maxOf(6f, pageWidth * 0.02f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.save()
        if (peeled) {
            paint.style = Paint.Style.STROKE
            paint.color = 0xFF000000.toInt() or s.paint
            paint.alpha = 230
            paint.strokeWidth = maxOf(1f, pageWidth * 0.003f)
            paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(gap / 2, gap / 3), 0f)
            canvas.drawRect(x, y, x + w, y + h, paint)
        } else {
            paint.color = 0xFF000000.toInt() or s.paint
            canvas.drawRect(x, y, x + w, y + h, paint)
            canvas.clipRect(x, y, x + w, y + h)
            paint.color = 0x59FFFFFF
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = gap * 0.4f
            var i = x - h
            while (i < x + w) {
                canvas.drawLine(i, y + h, i + h, y, paint)
                i += gap
            }
        }
        canvas.restore()
    }

    /** [pageWidth] is the page's width in pixels; the canvas origin is the page's top left. */
    fun stroke(canvas: Canvas, s: Stroke, pageWidth: Float, cache: Boolean = true, faded: Boolean = false) {
        if (s.kind == Kind.TAPE && s.points.size > 1) {
            tape(canvas, s, pageWidth, faded)
            return
        }
        val path = if (cache) paths.getOrPut(s) { pathOf(s) } else pathOf(s)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF000000.toInt() or s.color
        val strength = if (s.nib == Nib.PENCIL) s.alpha * 0.7f else s.alpha
        paint.alpha = (strength * (if (faded) 0.15f else 1f) * 255).toInt().coerceIn(0, 255)
        if (s.isUniform()) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = s.width * U
            val flat = s.nib == Nib.BAND || s.kind == Kind.TAPE
            paint.strokeCap = if (flat) Paint.Cap.BUTT else Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
        }
        if (s.kind == Kind.HIGHLIGHT) {
            if (Build.VERSION.SDK_INT >= 29) paint.blendMode = BlendMode.MULTIPLY
            else paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DARKEN)
        }
        canvas.save()
        canvas.scale(pageWidth / U, pageWidth / U)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    /** The words with their bold, italic, underline, strike and highlight. */
    private fun styled(n: Note): CharSequence {
        if (n.runs.isEmpty()) return n.text
        val out = SpannableString(n.text)
        var at = 0
        for (run in n.runs) {
            val to = minOf(n.text.length, at + run.length)
            fun mark(bit: Int, span: () -> Any) {
                if (run.bits and bit != 0 && to > at) out.setSpan(span(), at, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            mark(TextStyleBits.BOLD) { StyleSpan(Typeface.BOLD) }
            mark(TextStyleBits.ITALIC) { StyleSpan(Typeface.ITALIC) }
            mark(TextStyleBits.UNDERLINE) { UnderlineSpan() }
            mark(TextStyleBits.STRIKE) { StrikethroughSpan() }
            mark(TextStyleBits.MARK) { BackgroundColorSpan(0x99FFE94A.toInt()) }
            at = to
        }
        return out
    }

    private fun layout(n: Note): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = n.size * U
        paint.typeface = Fonts.typeface(n.font)
        paint.color = if (n.type == NoteType.STICKY) 0xFF161823.toInt() else 0xFF000000.toInt() or n.color
        val width = (n.w * U - 2 * pad(n)).toInt().coerceAtLeast(20)
        return StaticLayout.Builder.obtain(styled(n), 0, n.text.length, paint, width)
            .setAlignment(
                when (n.align) {
                    1 -> Layout.Alignment.ALIGN_CENTER
                    2 -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
            ).build()
    }

    private fun pad(n: Note) = if (n.type == NoteType.STICKY) n.size * U * 0.5f else 0f

    /** The level area that covers a note, turned or not. */
    fun area(n: Note): Area {
        val a = box(n)
        if (n.angle == 0f) return a
        val radians = Math.toRadians(n.angle.toDouble())
        val c = abs(cos(radians)).toFloat()
        val s = abs(sin(radians)).toFloat()
        val halfWide = (a.width * c + a.height * s) / 2
        val halfTall = (a.width * s + a.height * c) / 2
        val x = (a.left + a.right) / 2
        val y = (a.top + a.bottom) / 2
        return Area(x - halfWide, y - halfTall, x + halfWide, y + halfTall)
    }

    /** The space a note takes before it is turned, in page units. */
    private fun box(n: Note): Area {
        val height = when (n.type) {
            NoteType.SIGNATURE, NoteType.IMAGE -> n.w * n.ratio
            NoteType.VOICE -> n.size * 2.4f
            else -> (layout(n).height + 2 * pad(n)) / U
        }
        val width = if (n.type == NoteType.VOICE) n.size * 2.4f else n.w
        return Area(n.x, n.y, n.x + width, n.y + height)
    }

    fun note(canvas: Canvas, n: Note, pageWidth: Float) {
        val a = box(n)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.save()
        canvas.scale(pageWidth / U, pageWidth / U)
        val box = RectF(a.left * U, a.top * U, a.right * U, a.bottom * U)
        if (n.angle != 0f) canvas.rotate(n.angle, box.centerX(), box.centerY())
        when (n.type) {
            NoteType.TEXT, NoteType.STICKY -> {
                if (n.type == NoteType.STICKY) {
                    paint.color = 0xFFFFE97A.toInt()
                    canvas.drawRoundRect(box, 10f, 10f, paint)
                }
                canvas.translate(box.left + pad(n), box.top + pad(n))
                layout(n).draw(canvas)
            }
            NoteType.SIGNATURE -> {
                paint.color = 0xFF000000.toInt() or n.color
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = n.w * U * 0.012f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                n.lines.forEach { line ->
                    val path = Path()
                    line.forEachIndexed { i, p ->
                        val x = box.left + p.x * box.width()
                        val y = box.top + p.y * box.width()
                        if (i == 0) path.moveTo(x, y)
                        path.lineTo(x, y)
                    }
                    canvas.drawPath(path, paint)
                }
            }
            NoteType.IMAGE -> {
                val image = n.audio?.let { picture(it) }
                paint.isFilterBitmap = true
                if (image != null) canvas.drawBitmap(image, null, box, paint)
                else {
                    // The file is gone: the space it took stays visible, to be moved or deleted.
                    paint.color = 0xFFD9DDE8.toInt()
                    canvas.drawRect(box, paint)
                }
            }
            NoteType.VOICE -> {
                paint.color = 0xFFFE2C55.toInt()
                canvas.drawOval(box, paint)
                paint.color = 0xFFFFFFFF.toInt()
                val path = Path()
                path.moveTo(box.left + box.width() * 0.38f, box.top + box.height() * 0.28f)
                path.lineTo(box.left + box.width() * 0.74f, box.centerY())
                path.lineTo(box.left + box.width() * 0.38f, box.top + box.height() * 0.72f)
                path.close()
                canvas.drawPath(path, paint)
            }
        }
        canvas.restore()
    }

    fun marks(canvas: Canvas, marks: PageMarks, pageWidth: Float) {
        marks.strokes.forEach { stroke(canvas, it, pageWidth) }
        marks.notes.forEach { note(canvas, it, pageWidth) }
    }
}
