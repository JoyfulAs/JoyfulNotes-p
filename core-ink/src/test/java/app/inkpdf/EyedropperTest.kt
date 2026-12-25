package app.inkpdf

import app.inkpdf.model.MathInput
import app.inkpdf.model.Calc
import app.inkpdf.model.Template
import app.inkpdf.model.colourAt
import org.junit.Assert.assertEquals
import org.junit.Test

class EyedropperTest {
    private val white = -1
    private val red = 0xFFD02030.toInt()

    private fun picture(paint: (Int, Int) -> Int) = IntArray(40 * 40) { paint(it % 40, it / 40) }

    @Test
    fun aThinLineNearTheFingerWins() {
        val page = picture { x, _ -> if (x == 24 || x == 25) red else white }
        assertEquals(0xD02030, colourAt(page, 40, 40, 20, 20, 8))
    }

    @Test
    fun barePaperGivesThePaper() {
        val page = picture { _, _ -> 0xFFFAF6ED.toInt() }
        assertEquals(0xFAF6ED, colourAt(page, 40, 40, 39, 0, 8))
    }

    @Test
    fun aBarOverDigitsMakesTheyRepeat() {
        val line = MathInput()
        "0.1".forEach { line.type(it.toString()) }
        line.template(Template.RECURRING)
        line.type("6")
        assertEquals(1.0 / 6, Calc.evaluate(line.code()).re, 1e-12)
    }
}
