package app.inkpdf

import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Calc
import app.inkpdf.model.CalcTools
import app.inkpdf.model.Complex
import app.inkpdf.model.Exact
import app.inkpdf.model.MathInput
import app.inkpdf.model.Template
import app.inkpdf.model.Values
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MathInputTest {
    private fun shows(expected: String, text: String, values: Values = Values()) =
        assertEquals(expected, Calc.format(Calc.evaluate(text, AngleUnit.DEG, values)))

    private fun answer(input: MathInput) = Calc.format(Calc.evaluate(input.code()))

    @Test
    fun buildsAFractionFromTheNumberJustTyped() {
        val input = MathInput()
        input.type("1")
        input.type("2")
        input.template(Template.FRACTION)
        input.type("4")
        input.right()
        input.type("+")
        input.type("1")
        assertEquals("((12)/(4))+1", input.code())
        assertEquals("4", answer(input))
    }

    @Test
    fun movesAndDeletesInsideTemplates() {
        val input = MathInput()
        input.template(Template.FRACTION)
        input.type("3")
        input.vertical(false)
        input.type("6")
        input.vertical(true)
        input.type("0")
        assertEquals("((30)/(6))", input.code())
        input.delete()
        input.right()
        input.right()
        input.right()
        assertEquals(0, input.row.owner?.rows?.size ?: 0)
        input.clear()
        input.template(Template.ROOT)
        input.type("9")
        input.left()
        input.delete()
        assertEquals("9", input.code())
    }

    @Test
    fun closesBracketsInsideTheirPlace() {
        val input = MathInput()
        input.template(Template.FRACTION)
        input.type("sin(", "sin(")
        input.type("3")
        input.type("0")
        input.right()
        input.type("2")
        assertEquals("0.25", answer(input))
        assertEquals("0.25", answer(input.copy()))
    }

    @Test
    fun worksOutCalculusAndTheNewKeys() {
        shows("6", "diff(x^2,3)")
        shows("9", "int(x^2,0,3)")
        shows("55", "sum(x,1,10)")
        shows("120", "prod(x,1,5)")
        shows("1", "lim(sin(x)/x*180/pi,0)")
        shows("2", "lim((2x+1)/(x-3),∞)")
        shows("10", "5nCr2")
        shows("20", "5nPr2")
        shows("2", "17 mod 5")
        shows("1.5", "1°30′")
        shows("i", "1∠90")
        shows("7", "A+B", Values(letters = mapOf("A" to Complex(3.0), "B" to Complex(4.0))))
        shows("5", "floor(5.9)")
        assertEquals("2^3×3^2×5", CalcTools.factors(360.0))
    }

    @Test
    fun writesExactAnswers() {
        assertEquals(Exact.Form(false, "3", "4"), Exact.of(0.75))
        assertEquals(Exact.Form(false, "√2", "2"), Exact.of(Math.sqrt(2.0) / 2))
        assertEquals(Exact.Form(true, "5π", "6"), Exact.of(-5 * Math.PI / 6))
        assertEquals(Exact.Form(false, "2√3", null), Exact.of(2 * Math.sqrt(3.0)))
        assertNull(Exact.of(Math.E))
        assertEquals("12.345×10^3", Exact.engineering(12345.0))
        assertEquals("1°30′0″", Exact.sexagesimal(1.5))
    }

    @Test
    fun solvesInequalities() {
        assertEquals("x < 1, x > 2" to "1 < x < 2", CalcTools.signs(listOf(1.0, -3.0, 2.0)))
        assertEquals("x ∈ ℝ" to "∅", CalcTools.signs(listOf(1.0, 0.0, 1.0)))
    }

    @Test
    fun knowsTheDistributions() {
        assertEquals(0.5, CalcTools.normal(10.0, 10.0, 2.0), 1e-9)
        assertEquals(0.841344746, CalcTools.normal(1.0, 0.0, 1.0), 1e-8)
        assertEquals(0.3125, CalcTools.binomial(2, 5, 0.5), 1e-12)
        assertEquals(Math.exp(-2.0) * 2, CalcTools.poisson(1, 2.0), 1e-12)
    }

    /** The power key with nothing before it leaves a place for the number it stands on. */
    @Test
    fun aPowerWithNothingBeforeItHasAPlaceForItsBase() {
        val typed = MathInput()
        typed.template(Template.POWER)
        typed.type("5")
        typed.right() // up into the power
        typed.type("3")
        assertEquals("(5)^(3)", typed.code())

        val squared = MathInput()
        squared.type("1")
        squared.type("+", "+")
        squared.template(Template.POWER, "2")
        squared.type("4")
        assertEquals("1+(4)^(2)", squared.code())

        val after = MathInput()
        after.type("7")
        after.template(Template.POWER, "2")
        after.type("+", "+")
        assertEquals("7^(2)+", after.code())

        val gone = MathInput()
        gone.template(Template.POWER)
        gone.delete()
        assertEquals("", gone.code())
    }
}
