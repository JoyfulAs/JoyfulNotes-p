package app.inkpdf

import app.inkpdf.model.TapAction
import app.inkpdf.model.fingerTap
import app.inkpdf.model.fitSizes
import app.inkpdf.model.tapeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarTest {
    private val sizes = listOf(2f, 4f, 8f)

    @Test
    fun aSizeIsAtMostTwiceTheOneBefore() {
        assertEquals(listOf(2f, 4f, 8f), fitSizes(sizes, 1, 20f, 1f, 24f))
        assertEquals(listOf(2f, 2f, 4f), fitSizes(sizes, 1, 1f, 1f, 24f))
        assertEquals(listOf(2f, 4f, 8f), fitSizes(sizes, 2, 24f, 1f, 24f))
    }

    @Test
    fun laterSizesFollowTheFirst() {
        assertEquals(listOf(6f, 6f, 8f), fitSizes(sizes, 0, 6f, 1f, 24f))
        assertEquals(listOf(1f, 2f, 4f), fitSizes(sizes, 0, 1f, 1f, 24f))
        assertEquals(listOf(20f, 20f, 20f), fitSizes(sizes, 0, 20f, 1f, 24f))
    }

    @Test
    fun twoFingersUndoThreeRedo() {
        assertEquals(TapAction.UNDO, fingerTap(2, 120, 4f, 1f, 16f))
        assertEquals(TapAction.REDO, fingerTap(3, 200, 10f, 1.05f, 16f))
        assertNull(fingerTap(2, 500, 0f, 1f, 16f))
        assertNull(fingerTap(2, 100, 80f, 1f, 16f))
        assertNull(fingerTap(2, 100, 0f, 1.4f, 16f))
        assertNull(fingerTap(1, 100, 0f, 1f, 16f))
    }

    @Test
    fun tapeBaseIsLighter() {
        assertEquals(0xfff189, tapeBase(0xffe94a))
    }
}
