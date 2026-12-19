package app.inkpdf

import app.inkpdf.model.Flick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlickTest {
    @Test
    fun steadyMovementGivesItsSpeed() {
        val f = Flick()
        for (i in 0..10) f.add(i * 10L, 0f, -i * 10f) // 1000 px/s upwards
        val (vx, vy) = f.velocity(100)
        assertEquals(0f, vx, 1f)
        assertEquals(-1000f, vy, 60f)
    }

    @Test
    fun stoppedFingerDoesNotFling() {
        val f = Flick()
        for (i in 0..10) f.add(i * 10L, 0f, i * 40f)
        assertEquals(0f to 0f, f.velocity(300))
    }

    @Test
    fun speedIsCapped() {
        val f = Flick()
        f.add(0, 0f, 0f)
        f.add(5, 0f, 500f) // 100000 px/s
        val (_, vy) = f.velocity(5)
        assertTrue(vy <= 3500f + 1f)
        assertTrue(vy > 0)
    }

    @Test
    fun directionIsKept() {
        val f = Flick()
        for (i in 0..6) f.add(i * 16L, 0f, i * 30f)
        assertTrue(f.velocity(96).second > 0)
        val g = Flick()
        for (i in 0..6) g.add(i * 16L, 0f, -i * 30f)
        assertTrue(g.velocity(96).second < 0)
    }
}
