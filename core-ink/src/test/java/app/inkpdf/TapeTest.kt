package app.inkpdf

import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.model.erasePart
import app.inkpdf.model.isHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapeTest {
    private val tape = Stroke(Kind.TAPE, 0xFFE066, 0.01f, 1f, listOf(Pt(0.2f, 0.3f), Pt(0.6f, 0.4f)), Nib.BAND)

    @Test
    fun anyPointInsideTheRectangleHitsIt() {
        assertTrue(tape.isHit(Pt(0.4f, 0.35f), 0f))
        assertTrue(tape.isHit(Pt(0.21f, 0.39f), 0f))
    }

    @Test
    fun pointsOutsideMissIt() {
        assertFalse(tape.isHit(Pt(0.1f, 0.35f), 0f))
        assertFalse(tape.isHit(Pt(0.4f, 0.5f), 0f))
    }

    @Test
    fun dragIntheOtherDirectionIsTheSameRectangle() {
        val back = Stroke(Kind.TAPE, 0xFFE066, 0.01f, 1f, listOf(Pt(0.6f, 0.4f), Pt(0.2f, 0.3f)), Nib.BAND)
        assertTrue(back.isHit(Pt(0.4f, 0.35f), 0f))
    }

    @Test
    fun eraserTakesTheWholeTape() {
        assertEquals(0, erasePart(listOf(tape), Pt(0.4f, 0.35f), 0.01f).size)
    }
}
