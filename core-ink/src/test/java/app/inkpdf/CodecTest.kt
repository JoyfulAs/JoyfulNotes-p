package app.inkpdf

import app.inkpdf.model.Area
import app.inkpdf.model.Codec
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Selection
import app.inkpdf.model.turnSelection
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import org.junit.Assert.assertEquals
import org.junit.Test

class CodecTest {
    @Test
    fun strokesSurviveSaving() {
        val made = listOf(
            Stroke(Kind.TAPE, 0xffe94a, 0.05f, 1f, listOf(Pt(0.1f, 0.2f), Pt(0.3f, 0.2f)), Nib.BAND),
            Stroke(Kind.PEN, 0, 0.003f, 0.5f, listOf(Pt(0.5f, 0.5f, 1.3f)), Nib.FOUNTAIN),
        )
        val back = Codec.strokes(Codec.strokes(made))
        assertEquals(made.size, back.size)
        made.zip(back).forEach { (a, b) ->
            assertEquals(listOf(a.kind, a.nib, a.color, a.width, a.alpha, a.points), listOf(b.kind, b.nib, b.color, b.width, b.alpha, b.points))
        }
    }

    @Test
    fun notesSurviveSaving() {
        val made = listOf(
            Note(7L, NoteType.TEXT, 0.1f, 0.2f, 0.4f, "ملاحظة " + "x".repeat(70_000)),
            Note(8L, NoteType.SIGNATURE, 0.1f, 0.2f, 0.4f, lines = listOf(listOf(Pt(0f, 0f), Pt(1f, 0.4f)))),
            Note(9L, NoteType.VOICE, 0f, 0f, 0.1f, audio = "a.m4a"),
        )
        assertEquals(made, Codec.notes(Codec.notes(made)))
    }

    @Test
    fun turnedWritingKeepsItsAngle() {
        val made = listOf(Note(1L, NoteType.TEXT, 0.1f, 0.2f, 0.4f, "a", angle = 90f), Note(2L, NoteType.TEXT, 0f, 0f, 0.4f, "b", font = 2))
        assertEquals(made, Codec.notes(Codec.notes(made)))
    }

    @Test
    fun turningASelectionMovesItRoundItsMiddle() {
        val line = Stroke(Kind.PEN, 0, 0.003f, 1f, listOf(Pt(0.4f, 0.5f), Pt(0.6f, 0.5f)))
        val note = Note(1L, NoteType.TEXT, 0.4f, 0.45f, 0.2f, "a")
        val turned = turnSelection(PageMarks(listOf(line), listOf(note)), Selection(0, setOf(0), setOf(1L)), 0.5f, 0.5f, 90f) {
            Area(it.x, it.y, it.x + it.w, it.y + 0.1f)
        }
        assertEquals(0.5f, turned.strokes[0].points[0].x, 1e-4f)
        assertEquals(0.4f, turned.strokes[0].points[0].y, 1e-4f)
        assertEquals(90f, turned.notes[0].angle, 0f)
        assertEquals(0.4f, turned.notes[0].x, 1e-4f)
    }
}
