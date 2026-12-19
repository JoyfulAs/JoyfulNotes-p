package app.inkpdf

import app.inkpdf.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InkTest {
    private val line = Stroke(Kind.PEN, 0, 0.01f, 1f, listOf(Pt(0f, 0.5f), Pt(1f, 0.5f)))

    @Test fun wholeEraserRemovesTouchedLineOnly() {
        assertTrue(eraseWhole(listOf(line), Pt(0.5f, 0.5f), 0.02f).isEmpty())
        assertEquals(1, eraseWhole(listOf(line), Pt(0.5f, 0.8f), 0.02f).size)
    }

    @Test fun partEraserSplitsALine() {
        val parts = erasePart(listOf(line), Pt(0.5f, 0.5f), 0.05f)
        assertEquals(2, parts.size)
        assertTrue(parts[0].points.last().x < 0.5f)
        assertTrue(parts[1].points.first().x > 0.5f)
    }

    @Test fun undoThenRedo() {
        val h = History()
        h.push(0, PageMarks(), PageMarks(listOf(line)))
        assertEquals(0, h.undo()!!.before.strokes.size)
        assertNull(h.undo())
        assertEquals(1, h.redo()!!.after.strokes.size)
    }

    @Test fun rtlSwipePutsSecondPageOnTheLeft() {
        val boxes = layoutPages(listOf(1.4f, 1.4f), 100f, 200f, swipe = true, fitPage = true, rtl = true, gap = 8f)
        assertTrue(boxes[1].left < boxes[0].left)
    }

    @Test fun clampCentresSmallContentAndBoundsLargeContent() {
        assertEquals(25f, clampAxis(999f, 1f, 0f, 50f, 100f), 0.001f)
        assertEquals(0f, clampAxis(999f, 1f, 0f, 500f, 100f), 0.001f)
        assertEquals(-400f, clampAxis(-999f, 1f, 0f, 500f, 100f), 0.001f)
    }

    @Test fun rotatedPagesMapCorners() {
        // Top left of the displayed page for each rotation of a 200 x 300 page.
        assertEquals(Pt(0f, 300f), toPdfSpace(0f, 0f, 0f, 0f, 200f, 300f, 0))
        assertEquals(Pt(0f, 0f), toPdfSpace(0f, 0f, 0f, 0f, 200f, 300f, 90))
        assertEquals(Pt(200f, 0f), toPdfSpace(0f, 0f, 0f, 0f, 200f, 300f, 180))
        assertEquals(Pt(200f, 300f), toPdfSpace(0f, 0f, 0f, 0f, 200f, 300f, 270))
    }

    @Test fun straightensAndRecognisesShapes() {
        assertEquals(listOf(Pt(0f, 0f), Pt(1f, 0f)), straighten(listOf(Pt(0f, 0f), Pt(0.5f, 0.1f), Pt(1f, 0.02f))))
        val square = listOf(Pt(0f, 0f), Pt(0.5f, 0f), Pt(0.5f, 0.5f), Pt(0f, 0.5f), Pt(0f, 0.01f))
        assertEquals(5, recognize(densify(square, 0.02f))!!.size)
        val circle = List(60) { Pt(0.5f + 0.2f * kotlin.math.cos(it / 9.55f), 0.5f + 0.2f * kotlin.math.sin(it / 9.55f)) }
        assertEquals(49, recognize(circle)!!.size)
    }

    @Test fun lassoPicksAndTransformMoves() {
        val marks = PageMarks(listOf(line))
        val all = listOf(Pt(-1f, -1f), Pt(2f, -1f), Pt(2f, 2f), Pt(-1f, 2f))
        val picked = lassoSelect(0, marks, all) { Area(0f, 0f, 0f, 0f) }
        assertEquals(setOf(0), picked.strokes)
        assertEquals(0.6f, transform(marks, picked, 0f, 0f, 1f, 0f, 0.1f).strokes[0].points[0].y, 0.001f)
    }

    @Test fun findsAndSnapsText() {
        val text = PageText(groupLines(listOf(
            Word("Hello", Area(0.1f, 0.1f, 0.3f, 0.13f)),
            Word("world", Area(0.32f, 0.1f, 0.5f, 0.13f)),
        )))
        assertEquals(2, text.find("lo wor").single().size)
        assertEquals("Hello world", text.text())
        assertEquals(1, text.bands(listOf(Pt(0.15f, 0.115f), Pt(0.4f, 0.115f))).size)
    }

    @Test fun shapedPenMakesPolygons() {
        assertTrue(outline(Stroke(Kind.PEN, 0, 0.01f, 1f, listOf(Pt(0f, 0f), Pt(0.2f, 0.1f)), Nib.CALLIGRAPHY)).isNotEmpty())
    }

    @Test fun glyphsBecomeWords() {
        fun at(x: Float) = Area(x, 0f, x + 0.01f, 0.02f)
        val glyphs = listOf(
            Glyph('H', at(0.1f)), Glyph('i', at(0.11f)), Glyph(' ', null),
            Glyph('y', at(0.14f)), Glyph('o', at(0.15f)), Glyph('u', at(0.4f)),
        )
        assertEquals(listOf("Hi", "yo", "u"), wordsFrom(glyphs).map { it.text })
    }
}
