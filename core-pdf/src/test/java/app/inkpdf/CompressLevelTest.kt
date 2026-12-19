package app.inkpdf.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressLevelTest {
    @Test fun smallPicturesKeepTheirSize() {
        assertArrayEquals(intArrayOf(800, 600), fitLongSide(800, 600, 1400))
        assertArrayEquals(intArrayOf(1400, 900), fitLongSide(1400, 900, 1400))
    }

    @Test fun landscapeAndPortraitShrinkByTheSameRatio() {
        assertArrayEquals(intArrayOf(1400, 933), fitLongSide(3000, 2000, 1400))
        assertArrayEquals(intArrayOf(933, 1400), fitLongSide(2000, 3000, 1400))
    }

    @Test fun anEdgeNeverShrinksToNothing() {
        val size = fitLongSide(10000, 1, 1000)
        assertEquals(1000, size[0])
        assertEquals(1, size[1])
    }

    @Test fun savingsAreReportedInWholePercents() {
        val saved = Savings(51_000_000L, 8_800_000L)
        assertEquals(42_200_000L, saved.saved)
        assertEquals(82, saved.percent)
    }

    @Test fun aBiggerResultSavesNothing() {
        val worse = Savings(100L, 120L)
        assertEquals(0L, worse.saved)
        assertEquals(0, worse.percent)
        assertEquals(0, Savings(0L, 0L).percent)
    }

    @Test fun onlyMaximumTurnsPagesIntoPictures() {
        assertTrue(CompressLevel.MAXIMUM.rasterizes)
        assertTrue(CompressLevel.entries.filter { it != CompressLevel.MAXIMUM }.none { it.rasterizes })
        assertTrue(CompressLevel.MAXIMUM.pageSide in 800..2000)
    }

    @Test fun strongerLevelsKeepFewerPixelsAndLessQuality() {
        assertTrue(CompressLevel.LIGHT.longSide > CompressLevel.RECOMMENDED.longSide)
        assertTrue(CompressLevel.RECOMMENDED.longSide > CompressLevel.SMALLEST.longSide)
        assertTrue(CompressLevel.LIGHT.quality > CompressLevel.RECOMMENDED.quality)
        assertTrue(CompressLevel.RECOMMENDED.quality > CompressLevel.SMALLEST.quality)
    }
}
