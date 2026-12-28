package app.inkpdf.model

import kotlin.math.cos
import kotlin.math.sin

/** An axis-aligned area in page units. */
data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(p: Pt) = p.x in left..right && p.y in top..bottom
    fun grow(by: Float) = Area(left - by, top - by, right + by, bottom + by)
    fun intersects(o: Area) = o.left <= right && o.right >= left && o.top <= bottom && o.bottom >= top
    val width get() = right - left
    val height get() = bottom - top

    companion object {
        fun around(a: Pt, b: Pt) = Area(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
    }
}

/** What the select tool holds: stroke positions and note ids on one page. */
data class Selection(val page: Int, val strokes: Set<Int>, val notes: Set<Long>) {
    val isEmpty get() = strokes.isEmpty() && notes.isEmpty()
}

fun inPolygon(p: Pt, polygon: List<Pt>): Boolean {
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val a = polygon[i]
        val b = polygon[j]
        if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
        j = i
    }
    return inside
}

/** Strokes with most of their points inside the lasso, and notes whose centre is inside it. */
fun lassoSelect(page: Int, marks: PageMarks, lasso: List<Pt>, noteArea: (Note) -> Area): Selection {
    val strokes = marks.strokes.indices.filter { i ->
        val points = densify(marks.strokes[i].points, 0.01f)
        points.count { inPolygon(it, lasso) } * 2 > points.size
    }.toSet()
    val notes = marks.notes.filter {
        val a = noteArea(it)
        inPolygon(Pt((a.left + a.right) / 2, (a.top + a.bottom) / 2), lasso)
    }.map { it.id }.toSet()
    return Selection(page, strokes, notes)
}

fun selectionArea(marks: PageMarks, sel: Selection, noteArea: (Note) -> Area): Area? {
    val areas = sel.strokes.mapNotNull { marks.strokes.getOrNull(it) }.map { s ->
        Area(s.points.minOf { it.x }, s.points.minOf { it.y }, s.points.maxOf { it.x }, s.points.maxOf { it.y })
            .grow(s.width / 2)
    } + marks.notes.filter { it.id in sel.notes }.map(noteArea)
    if (areas.isEmpty()) return null
    return Area(areas.minOf { it.left }, areas.minOf { it.top }, areas.maxOf { it.right }, areas.maxOf { it.bottom })
}

/** Scales the selection by [k] around ([ax], [ay]) and then moves it by ([dx], [dy]). */
fun transform(marks: PageMarks, sel: Selection, ax: Float, ay: Float, k: Float, dx: Float, dy: Float): PageMarks {
    fun x(v: Float) = ax + (v - ax) * k + dx
    fun y(v: Float) = ay + (v - ay) * k + dy
    return PageMarks(
        marks.strokes.mapIndexed { i, s ->
            if (i !in sel.strokes) s
            else Stroke(s.kind, s.color, s.width * k, s.alpha, s.points.map { Pt(x(it.x), y(it.y), it.f) }, s.nib, s.grade)
        },
        marks.notes.map { n ->
            if (n.id !in sel.notes) n else n.copy(x = x(n.x), y = y(n.y), w = n.w * k, size = n.size * k)
        },
    )
}

/** A turn within this many degrees of flat or upright settles there. */
fun settledAngle(degrees: Float): Float {
    val whole = ((degrees % 360) + 360) % 360
    val square = (whole + 45).toInt() / 90 * 90
    return if (kotlin.math.abs(whole - square) < 4f) (square % 360).toFloat() else whole
}

/**
 * Turns the selection by [degrees], clockwise on screen, around ([cx], [cy]). Tape is a rectangle
 * between two corners, so it travels with the turn but stays level.
 */
fun turnSelection(marks: PageMarks, sel: Selection, cx: Float, cy: Float, degrees: Float, noteArea: (Note) -> Area): PageMarks {
    val radians = Math.toRadians(degrees.toDouble())
    val c = cos(radians).toFloat()
    val s = sin(radians).toFloat()
    fun turned(x: Float, y: Float, f: Float = 1f) = Pt(cx + (x - cx) * c - (y - cy) * s, cy + (x - cx) * s + (y - cy) * c, f)
    return PageMarks(
        marks.strokes.mapIndexed { i, stroke ->
            when {
                i !in sel.strokes -> stroke
                stroke.kind == Kind.TAPE -> {
                    val mx = stroke.points.map { it.x }.average().toFloat()
                    val my = stroke.points.map { it.y }.average().toFloat()
                    val to = turned(mx, my)
                    stroke.withPoints(stroke.points.map { Pt(it.x + to.x - mx, it.y + to.y - my, it.f) })
                }
                else -> stroke.withPoints(stroke.points.map { turned(it.x, it.y, it.f) })
            }
        },
        marks.notes.map { n ->
            if (n.id !in sel.notes) return@map n
            val box = noteArea(n)
            val mx = (box.left + box.right) / 2
            val my = (box.top + box.bottom) / 2
            val to = turned(mx, my)
            // Only typed writing is turned itself; a signature or a voice button just moves round.
            val angle = if (n.type == NoteType.TEXT || n.type == NoteType.STICKY) settledAngle(n.angle + degrees) else n.angle
            n.copy(x = n.x + to.x - mx, y = n.y + to.y - my, angle = angle)
        },
    )
}
