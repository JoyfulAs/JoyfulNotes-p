package app.inkpdf

import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.NoteType
import app.inkpdf.model.PageRef
import app.inkpdf.model.Web
import app.inkpdf.model.WebNote
import app.inkpdf.model.WebOp
import app.inkpdf.model.WebStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WebTest {
    @Test
    fun penStrokeKeepsColourAndStretchesHeightToWidths() {
        val s = Web.stroke(WebStroke("#7c5cff", 0.0016f, 1f, "br", floatArrayOf(0.5f, 0.25f, 0.6f, 0.30f)), 1.4f)!!
        assertEquals(Kind.PEN, s.kind)
        assertEquals(Nib.BRUSH, s.nib)
        assertEquals(0x7c5cff, s.color)
        assertEquals(0.35f, s.points[0].y, 1e-5f)
        assertEquals(0.42f, s.points[1].y, 1e-5f)
    }

    @Test
    fun wideSeeThroughLineIsAHighlight() {
        val s = Web.stroke(WebStroke("#c9a7ff", 0.0142f, 0.3f, "ch", floatArrayOf(0.1f, 0.1f, 0.4f, 0.1f)), 1f)!!
        assertEquals(Kind.HIGHLIGHT, s.kind)
        assertEquals(Nib.CHISEL, s.nib)
        assertEquals(0.3f, s.alpha, 1e-6f)
    }

    @Test
    fun tapeKeepsItsTwoCorners() {
        val s = Web.stroke(WebStroke("#ffb347", 0.03f, 1f, "tp", floatArrayOf(0.1f, 0.1f, 0.2f, 0.15f, 0.5f, 0.2f)), 1f)!!
        assertEquals(Kind.TAPE, s.kind)
        assertEquals(2, s.points.size)
        assertEquals(0.5f, s.points[1].x, 1e-6f)
    }

    @Test
    fun signaturesAreLeftOut() {
        assertNull(Web.note(WebNote("g", 0.1f, 0.1f, 0.2f, "", ""), 1.4f, 1))
        val n = Web.note(WebNote("n", 0.1f, 0.2f, 0.28f, "hello", "#ffe066"), 1.5f, 7)!!
        assertEquals(NoteType.STICKY, n.type)
        assertEquals(0.3f, n.y, 1e-5f)
        assertNotNull(Web.note(WebNote("t", 0.1f, 0.2f, 0f, "text", ""), 1f, 8))
    }

    @Test
    fun editsReplayIntoAPlan() {
        val plan = Web.plan(
            4,
            listOf(WebOp("add", 1, 0, 0, true), WebOp("mv", 0, 2, 4, false), WebOp("del", 4, 0, 0, false)),
        )!!
        // The added lined page can be moved and then deleted; all four source pages remain.
        assertEquals(4, plan.size)
        assertEquals(listOf(0, 1, 2, 3), plan.map { it.index }.sorted())
        assertEquals(0, plan.count { it.source == PageRef.LINED })
    }

    @Test
    fun editsThatDoNotFitGiveNothing() {
        assertNull(Web.plan(3, listOf(WebOp("del", 1, 0, 0, false))))
        assertNull(Web.plan(3, listOf(WebOp("del", 9, 0, 0, false))))
        assertNull(Web.plan(3, listOf(WebOp("mv", 0, 1, 7, false))))
    }
}
