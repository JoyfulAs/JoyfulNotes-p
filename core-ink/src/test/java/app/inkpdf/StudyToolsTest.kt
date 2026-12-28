package app.inkpdf

import app.inkpdf.model.Codec
import app.inkpdf.model.ColumnType
import app.inkpdf.model.KNEW
import app.inkpdf.model.Kind
import app.inkpdf.model.MISSED
import app.inkpdf.model.MISSED_COLOR
import app.inkpdf.model.Nib
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.model.Table
import app.inkpdf.model.TapeQuiz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class StudyToolsTest {
    private fun tape(top: Float, grade: Int = 0) =
        Stroke(Kind.TAPE, 0xFFD60A, 0.04f, 1f, listOf(Pt(0.1f, top), Pt(0.5f, top + 0.05f)), Nib.BAND, grade)

    @Test fun aGradedTapeChangesColourAndSurvivesSaving() {
        val saved = Codec.strokes(Codec.strokes(listOf(tape(0.1f, MISSED), tape(0.2f))))
        assertEquals(listOf(MISSED, 0), saved.map { it.grade })
        assertEquals(MISSED_COLOR, saved[0].paint)
        assertEquals(0xFFD60A, saved[1].paint)
        assertEquals(0xFFD60A, saved[0].color)
    }

    @Test fun untestedInkIsWrittenAsBefore() {
        assertEquals(1, Codec.strokes(listOf(tape(0.1f)))[0].toInt())
    }

    @Test fun theTestRunsDownThePagesAndThenOverTheMisses() {
        val marks = mapOf(
            3 to PageMarks(listOf(tape(0.1f, KNEW))),
            1 to PageMarks(listOf(tape(0.6f, MISSED), tape(0.2f))),
        )
        val all = TapeQuiz.of(marks)
        assertEquals(listOf(1, 1, 3), all.cards.map { it.page })
        assertEquals(0.2f, all.card!!.points.first().y)
        val after = all.reveal().answer(true).answer(false).answer(true)
        assertTrue(after.done)
        assertEquals(2, after.knew)
        assertEquals(1, after.missed)
        assertEquals(listOf(1), TapeQuiz.of(marks, missesOnly = true).cards.map { it.page })
    }

    @Test fun numberColumnsAreAddedWithoutRoundingErrors() {
        var table = Table(emptyList()).addColumn("Amount", ColumnType.NUMBER)
        val column = table.columns[0]
        assertNull(table.total(column.id, table.rows))
        for (value in listOf("0.1", "0.2", "")) {
            table = table.addRow()
            table = table.set(table.rows.last().id, column.id, value)
        }
        assertEquals(0, BigDecimal("0.3").compareTo(table.total(column.id, table.rows)))
    }
}
