package app.inkpdf

import app.inkpdf.model.Kind
import app.inkpdf.model.PinchFilter
import app.inkpdf.model.Pt
import app.inkpdf.model.Ruler
import app.inkpdf.model.Stroke
import app.inkpdf.model.isHit
import app.inkpdf.model.layoutPages
import app.inkpdf.model.smooth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GestureTest {
    @Test
    fun smallFingerDriftDoesNotZoom() {
        val filter = PinchFilter(100f)
        repeat(4) { assertEquals(1f, filter.zoom(1.01f, 10f)) }
        assertFalse(filter.zooming)
    }

    @Test
    fun aScrollNeedsAClearerPinch() {
        val filter = PinchFilter(100f)
        filter.zoom(1f, 200f)
        repeat(10) { filter.zoom(1.01f, 10f) }
        assertFalse(filter.zooming)
        repeat(10) { filter.zoom(1.02f, 0f) }
        assertTrue(filter.zooming)
    }

    @Test
    fun jumpsAreDropped() {
        val filter = PinchFilter(100f)
        filter.zoom(1.1f, 0f)
        assertTrue(filter.zooming)
        assertEquals(1f, filter.zoom(1.8f, 0f))
        assertEquals(1.05f, filter.zoom(1.05f, 0f))
    }

    @Test
    fun smoothingKeepsEndsAndCalmsZigZags() {
        val rough = List(20) { Pt(it / 100f, if (it % 2 == 0) 0f else 0.01f) }
        val calm = smooth(rough, 60)
        assertEquals(rough.size, calm.size)
        assertEquals(rough.first(), calm.first())
        assertEquals(rough.last(), calm.last())
        assertTrue(abs(calm[10].y - calm[11].y) < 0.002f)
        assertEquals(rough, smooth(rough, 0))
    }

    @Test
    fun rulerEdgesAndAngles() {
        val ruler = Ruler(100f, 100f, 0f, 20f)
        assertEquals(-1, ruler.edge(150f, 75f, 10f))
        assertNull(ruler.edge(150f, 40f, 10f))
        val (x, y) = ruler.onEdge(150f, 75f, -1)
        assertEquals(150f, x, 0.001f)
        assertEquals(80f, y, 0.001f)
        assertEquals(Math.PI.toFloat() / 4, ruler.aimedAt(200f, 198f).angle, 0.0001f)
    }

    @Test
    fun spreadPutsPagesSideBySide() {
        val ltr = layoutPages(listOf(1f, 1f, 1f), 1000f, 800f, false, false, false, 10f, spread = true)
        assertEquals(ltr[0].top, ltr[1].top)
        assertEquals(ltr[0].right, ltr[1].left) // no gap at the spine
        assertTrue(ltr[2].top > ltr[0].bottom)
        val rtl = layoutPages(listOf(1f, 1f, 1f), 1000f, 800f, true, false, true, 10f, spread = true)
        assertTrue(rtl[0].left > rtl[1].left)
        assertTrue(rtl[2].right <= rtl[1].left)
    }

    @Test
    fun strokeBoundsSkipFarPoints() {
        val line = Stroke(Kind.PEN, 0, 0.01f, 1f, listOf(Pt(0.1f, 0.1f), Pt(0.5f, 0.1f)))
        assertTrue(line.isHit(Pt(0.3f, 0.104f), 0f))
        assertFalse(line.isHit(Pt(0.3f, 0.4f), 0.01f))
        assertTrue(line.bounds.left < 0.1f)
    }
}
