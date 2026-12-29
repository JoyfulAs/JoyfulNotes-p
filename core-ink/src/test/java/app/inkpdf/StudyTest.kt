package app.inkpdf

import app.inkpdf.model.Doodle
import app.inkpdf.model.clock
import app.inkpdf.model.doodle
import app.inkpdf.model.namedInArabic
import app.inkpdf.model.recentMinutes
import org.junit.Assert.assertEquals
import org.junit.Test

class StudyTest {
    @Test
    fun doodleGrowsWithTheStreakAndFinishesAtAHundred() {
        assertEquals(Doodle(0, 0), doodle(0))
        assertEquals(Doodle(1, 0), doodle(1))
        assertEquals(Doodle(7, 0), doodle(13))
        assertEquals(Doodle(0, 1), doodle(14))
        assertEquals(Doodle(0, 6), doodle(99))
        assertEquals(Doodle(0, 7), doodle(100))
        assertEquals(Doodle(0, 7), doodle(400))
    }

    @Test
    fun arabicNamesAreToldApart() {
        assertEquals(true, namedInArabic("الفيزياء.pdf"))
        assertEquals(true, namedInArabic("Unit 2 مراجعة"))
        assertEquals(false, namedInArabic("Physics ١٢"))
        assertEquals(false, namedInArabic("Physics 12"))
    }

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
