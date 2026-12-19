package app.inkpdf.model

/** A line from the web version. Its points are fractions of the page width and of its height. */
class WebStroke(val color: String, val width: Float, val opacity: Float, val type: String?, val points: FloatArray)

/** A note from the web version: [kind] is t (text), n (sticky), g (signature) or a (voice). */
class WebNote(val kind: String, val x: Float, val y: Float, val width: Float, val text: String, val color: String)

/** One page edit from the web version; pages count from 1. */
class WebOp(val type: String, val at: Int, val from: Int, val to: Int, val lined: Boolean)

/** Turns what the web version saved into the model of this app. */
object Web {
    fun color(hex: String, fallback: Int): Int {
        val h = hex.trim().removePrefix("#")
        if (h.length == 3) return h.map { "$it$it" }.joinToString("").toIntOrNull(16) ?: fallback
        return if (h.length == 6) h.toIntOrNull(16) ?: fallback else fallback
    }

    /** [aspect] is the page height over its width; our y axis is in widths, the web's in heights. */
    fun stroke(s: WebStroke, aspect: Float): Stroke? {
        if (s.points.size < 2) return null
        val points = List(s.points.size / 2) { Pt(s.points[2 * it], s.points[2 * it + 1] * aspect) }
        val color = color(s.color, 0x000000)
        val alpha = s.opacity.coerceIn(0.05f, 1f)
        val width = s.width.coerceIn(0.0003f, 0.2f)
        if (s.type == "tp") {
            return Stroke(Kind.TAPE, color, width, 1f, listOf(points.first(), points.last()), Nib.BAND)
        }
        val highlight = alpha < 0.9f && width >= 0.006f
        val nib = when {
            highlight -> if (s.type == "ch") Nib.CHISEL else Nib.BAND
            s.type == "br" -> Nib.BRUSH
            s.type == "ch" -> Nib.CHISEL
            s.type == "cg" -> Nib.CALLIGRAPHY
            s.type == "pc" -> Nib.PENCIL
            else -> Nib.BALL
        }
        return Stroke(if (highlight) Kind.HIGHLIGHT else Kind.PEN, color, width, alpha, points, nib)
    }

    /** Text and sticky notes come over; signatures and voice notes are pictures and sound, which do not. */
    fun note(n: WebNote, aspect: Float, id: Long): Note? {
        val sticky = n.kind == "n"
        if (!sticky && n.kind != "t") return null
        return Note(
            id, if (sticky) NoteType.STICKY else NoteType.TEXT,
            n.x.coerceIn(0f, 1f), (n.y * aspect).coerceAtLeast(0f), if (n.width > 0f) n.width else 0.3f,
            n.text, if (sticky) color(n.color, 0xFFE066) else 0x161823, 0.03f,
        )
    }

    /**
     * The page order the web version ended with, or null when the edits do not fit a book of
     * [count] pages. Added pages are blank or lined; others keep their file pages.
     */
    fun plan(count: Int, ops: List<WebOp>): List<PageRef>? {
        var plan = Pages.original(count)
        for (op in ops) {
            val size = plan.size
            plan = when (op.type) {
                "add" -> {
                    if (op.at !in 0..size) return null
                    Pages.apply(plan, PageOp.Add(op.at, listOf(PageRef(if (op.lined) PageRef.LINED else PageRef.BLANK))))
                }
                "del" -> {
                    if (op.at !in 1..size || !Pages.canDelete(plan, op.at - 1)) return null
                    Pages.apply(plan, PageOp.Delete(op.at - 1))
                }
                "mv" -> {
                    if (op.from !in 1..size || op.to !in 1..size) return null
                    Pages.apply(plan, PageOp.Move(op.from - 1, op.to - 1))
                }
                else -> return null
            }
        }
        return plan
    }
}
