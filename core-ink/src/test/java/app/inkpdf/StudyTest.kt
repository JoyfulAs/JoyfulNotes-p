package app.inkpdf

import app.inkpdf.model.clock
import app.inkpdf.model.recentMinutes
import org.junit.Assert.assertEquals
import org.junit.Test

class StudyTest {
    @Test
    fun lastDaysEndToday() {
        val seconds = mapOf(100L to 600, 99L to 59, 87L to 120, 86L to 999)
        val minutes = recentMinutes(seconds, today = 100)
        assertEquals(14, minutes.size)
        assertEquals(10, minutes.last())
        assertEquals(0, minutes[12])
        assertEquals(2, minutes.first())
    }

    @Test
    fun countdownText() {
        assertEquals("25:00", clock(1500))
        assertEquals("0:05", clock(5))
        assertEquals("0:00", clock(-3))
    }
}
