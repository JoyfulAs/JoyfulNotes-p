package app.inkpdf

import app.inkpdf.model.Sharpness
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharpnessTest {
    private val side = 200

    /** Dark squares on light paper, then smeared by a box blur of [radius]. */
    private fun picture(radius: Int, sideways: Boolean = true, downwards: Boolean = true): IntArray {
        var v = IntArray(side * side) { if ((it % side / 20 + it / side / 20) % 2 == 0) 40 else 220 }
        fun smear(step: Int) = IntArray(v.size) { i ->
            var sum = 0
            for (k in -radius..radius) sum += v[(i + k * step).coerceIn(0, v.size - 1)]
            sum / (radius * 2 + 1)
        }
        if (sideways) v = smear(1)
        if (downwards) v = smear(side)
        return v
    }

    @Test fun sharpPictureIsKept() = assertTrue(Sharpness.of(picture(0), side, side)!! > Sharpness.BLURRED)

    @Test fun blurredPictureIsRefused() = assertTrue(Sharpness.of(picture(3), side, side)!! < Sharpness.BLURRED)

    @Test fun shakeInOneDirectionIsRefused() =
        assertTrue(Sharpness.of(picture(4, downwards = false), side, side)!! < Sharpness.BLURRED)

    @Test fun emptyPaperCannotBeJudged() = assertNull(Sharpness.of(IntArray(side * side) { 230 }, side, side))
}
