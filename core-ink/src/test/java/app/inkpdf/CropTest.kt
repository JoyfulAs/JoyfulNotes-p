package app.inkpdf

import app.inkpdf.model.Crop
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropTest {
    private val dark = 0xFF202020.toInt()
    private val paper = 0xFFF0F0F0.toInt()

    @Test
    fun findsAPageOnADarkTable() {
        val pixels = IntArray(100 * 100) { if (it % 100 in 20..79 && it / 100 in 10..89) paper else dark }
        val crop = Crop.find(pixels, 100, 100)
        val wanted = listOf(20, 10, 79, 10, 79, 89, 20, 89)
        wanted.forEachIndexed { i, value -> assertTrue(abs(crop.points[i] - value / 99f) < 0.02f) }
    }

    @Test
    fun leavesAPlainPictureWhole() {
        assertTrue(Crop.find(IntArray(100 * 100) { paper }, 100, 100).isWhole)
    }

    @Test
    fun leavesASmallBrightThingWhole() {
        val pixels = IntArray(100 * 100) { if (it % 100 < 15 && it / 100 < 15) paper else dark }
        assertTrue(Crop.find(pixels, 100, 100).isWhole)
    }

    @Test
    fun findsATiltedPageWithWritingOnIt() {
        // Corners (30,10) (85,25) (70,90) (15,75): a page lying at an angle, with lines of text.
        val corners = listOf(30 to 10, 85 to 25, 70 to 90, 15 to 75)
        val pixels = IntArray(100 * 100) { i ->
            val x = i % 100
            val y = i / 100
            val inside = (0..3).all { s ->
                val (ax, ay) = corners[s]
                val (bx, by) = corners[(s + 1) % 4]
                (bx - ax) * (y - ay) - (by - ay) * (x - ax) >= 0
            }
            if (!inside) dark else if (y % 12 < 2 && x in 35..65) dark else paper
        }
        val crop = Crop.find(pixels, 100, 100)
        corners.forEachIndexed { i, (x, y) ->
            assertTrue(abs(crop.x(i) - x / 99f) < 0.05f)
            assertTrue(abs(crop.y(i) - y / 99f) < 0.05f)
        }
    }

    @Test
    fun turningFourTimesComesBack() {
        var point = 0.2f to 0.3f
        repeat(4) { point = Crop.turned(point.first, point.second, 1) }
        assertEquals(0.2f, point.first, 1e-5f)
        assertEquals(0.3f, point.second, 1e-5f)
    }
}
