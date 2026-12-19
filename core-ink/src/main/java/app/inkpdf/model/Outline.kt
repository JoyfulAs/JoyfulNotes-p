package app.inkpdf.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** True when a stroke can be drawn as one line of constant width. */
fun Stroke.isUniform() = kind != Kind.PEN && nib != Nib.CHISEL ||
    nib == Nib.BALL || nib == Nib.PENCIL || nib == Nib.BAND

/**
 * The area covered by a shaped pen, as polygons that all wind the same way. Filling them together
 * with the non-zero rule gives one even shape, on screen and in the exported PDF.
 */
fun outline(s: Stroke): List<List<Pt>> {
    val out = ArrayList<List<Pt>>()
    val half = s.width / 2
    val flat = s.nib == Nib.CALLIGRAPHY || s.nib == Nib.CHISEL
    val angle = if (s.nib == Nib.CHISEL) PI / 3 else PI / 4
    val nx = (cos(angle) * half).toFloat()
    val ny = (-sin(angle) * half).toFloat()

    fun add(polygon: List<Pt>) {
        var area = 0f
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            area += a.x * b.y - b.x * a.y
        }
        if (abs(area) > 1e-12f) out += if (area > 0) polygon else polygon.reversed()
    }

    fun dot(p: Pt) {
        val r = half * p.f
        add(List(10) { Pt(p.x + r * cos(it * PI / 5).toFloat(), p.y + r * sin(it * PI / 5).toFloat()) })
    }

    if (s.points.size == 1) {
        dot(s.points[0])
        return out
    }
    for (i in 1 until s.points.size) {
        val a = s.points[i - 1]
        val b = s.points[i]
        if (flat) {
            add(listOf(Pt(a.x - nx, a.y - ny), Pt(a.x + nx, a.y + ny), Pt(b.x + nx, b.y + ny), Pt(b.x - nx, b.y - ny)))
            // A thin edge so strokes along the nib angle stay visible.
        }
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len == 0f) continue
        val ux = -dy / len
        val uy = dx / len
        val ra = if (flat) half * 0.15f else half * a.f
        val rb = if (flat) half * 0.15f else half * b.f
        add(
            listOf(
                Pt(a.x + ux * ra, a.y + uy * ra), Pt(b.x + ux * rb, b.y + uy * rb),
                Pt(b.x - ux * rb, b.y - uy * rb), Pt(a.x - ux * ra, a.y - uy * ra),
            )
        )
    }
    if (!flat) s.points.forEach(::dot)
    return out
}
