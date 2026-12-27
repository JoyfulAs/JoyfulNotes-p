package app.inkpdf

import app.inkpdf.model.AngleUnit
import app.inkpdf.model.Calc
import app.inkpdf.model.CalcError
import app.inkpdf.model.CalcTools
import app.inkpdf.model.Complex
import app.inkpdf.model.Values
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private fun shows(expected: String, text: String, unit: AngleUnit = AngleUnit.DEG) =
        assertEquals(expected, Calc.format(Calc.evaluate(text, unit)))

    private fun refuses(text: String) = assertTrue(
        try {
            Calc.evaluate(text)
            false
        } catch (e: CalcError) {
            true
        },
    )

    @Test
    fun followsTheOrderOfOperations() {
        shows("14", "2+3×4")
        shows("-4", "-2^2")
        shows("512", "2^3^2")
        shows("0.25", "2^-2")
        shows("20", "(2+3)(4")
        shows("6.283185307", "2π")
        shows("2.5E12", "2.5E12")
        shows("0.3", "0.1+0.2")
        shows("0.5", "50%")
    }

    @Test
    fun knowsSchoolFunctions() {
        shows("0", "sin(180)")
        shows("0.5", "cos(60)")
        shows("30", "asin(0.5)")
        shows("-1", "cos(π)", AngleUnit.RAD)
        shows("3", "log(1000)")
        shows("5", "logb(2,32)")
        shows("1", "ln(e)")
        shows("4", "√(16)")
        shows("-2", "∛(-8)")
        shows("3", "root(4,81)")
        shows("120", "5!")
        shows("10", "nCr(5,2)")
        shows("20", "nPr(5,2)")
        shows("6", "gcd(12,18)")
        shows("36", "lcm(12,18)")
    }

    @Test
    fun worksWithComplexNumbers() {
        shows("-1", "i^2")
        shows("2i", "sqrt(-4)")
        shows("5", "abs(3+4i)")
        shows("-5+10i", "(1+2i)(3+4i)")
        shows("45", "arg(1+i)")
    }

    @Test
    fun refusesWhatHasNoAnswer() {
        refuses("1/0")
        refuses("tan(90)")
        refuses("asin(2)")
        refuses("ln(0)")
        refuses("2+")
        refuses("sin()")
        refuses("hello")
        refuses("171!")
    }

    @Test
    fun remembersTheLastAnswer() {
        assertEquals(Complex(14.0), Calc.evaluate("2Ans", values = Values(answer = Complex(7.0))))
        assertEquals("3/4", Calc.fraction(0.75))
        assertEquals("-1/3", Calc.fraction(-1.0 / 3))
        assertNull(Calc.fraction(Math.PI))
    }

    @Test
    fun solvesEquations() {
        assertEquals(listOf(Complex(2.0), Complex(1.0)), CalcTools.roots(listOf(1.0, -3.0, 2.0)))
        assertEquals(listOf(Complex(0.0, 1.0), Complex(0.0, -1.0)), CalcTools.roots(listOf(1.0, 0.0, 1.0)))
        assertEquals(listOf(Complex(3.0), Complex(2.0), Complex(1.0)), CalcTools.roots(listOf(1.0, -6.0, 11.0, -6.0)))
        val answers = CalcTools.solve(listOf(listOf(2.0, 1.0, 5.0), listOf(1.0, -1.0, 1.0)))!!
        assertEquals(2.0, answers[0], 1e-9)
        assertEquals(1.0, answers[1], 1e-9)
        assertNull(CalcTools.solve(listOf(listOf(1.0, 1.0, 2.0), listOf(2.0, 2.0, 4.0))))
    }

    @Test
    fun handlesMatrices() {
        val a = listOf(listOf(2.0, 1.0), listOf(1.0, 1.0))
        assertEquals(1.0, CalcTools.determinant(a), 1e-9)
        val back = CalcTools.multiply(a, CalcTools.inverse(a)!!)
        assertEquals(1.0, back[0][0], 1e-9)
        assertEquals(0.0, back[0][1], 1e-9)
        assertEquals(listOf(0.0, 0.0, 1.0), CalcTools.cross(listOf(1.0, 0.0, 0.0), listOf(0.0, 1.0, 0.0)))
    }

    @Test
    fun differentiatesAndIntegrates() {
        val square = Calc.parse("x^2")
        assertEquals(6.0, CalcTools.slope(square, 3.0), 1e-6)
        assertEquals(9.0, CalcTools.integral(square, 0.0, 3.0), 1e-6)
    }

    @Test
    fun summarisesData() {
        val s = CalcTools.stats(listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0))!!
        assertEquals(5.0, s.mean, 1e-9)
        assertEquals(2.0, s.spread, 1e-9)
        assertEquals(4.5, s.median, 1e-9)
        val line = CalcTools.regression(listOf(1.0, 2.0, 3.0), listOf(3.0, 5.0, 7.0))!!
        assertEquals(1.0, line.a, 1e-9)
        assertEquals(2.0, line.b, 1e-9)
        assertEquals(1.0, line.r, 1e-9)
    }

    @Test
    fun findsZerosAndConverts() {
        val zeros = CalcTools.zeros(Calc.parse("x^2-4"), -10.0, 10.0)
        assertEquals(2, zeros.size)
        assertEquals(-2.0, zeros[0], 1e-9)
        assertEquals(2.0, zeros[1], 1e-9)
        assertEquals(0, CalcTools.zeros(Calc.parse("1/x"), -10.0, 10.0).size)
        val temperature = CalcTools.MEASURES.getValue("temperature")
        assertEquals(212.0, CalcTools.convert(100.0, temperature[1], temperature[2]), 1e-9)
        assertEquals(273.15, CalcTools.convert(0.0, temperature[1], temperature[0]), 1e-9)
        shows("12", "٣×٤")
    }
}
