package app.inkpdf.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageEditTest {
    @Test fun uncutPictureKeepsEverything() {
        assertArrayEquals(intArrayOf(0, 0, 200, 100), cropPixels(200, 100, ImageEdit()))
        assertFalse(ImageEdit().cut)
    }

    @Test fun cutKeepsTheChosenPart() {
        val edit = ImageEdit(left = 0.25f, top = 0.1f, right = 0.75f, bottom = 0.6f)
        assertArrayEquals(intArrayOf(50, 10, 100, 50), cropPixels(200, 100, edit))
        assertTrue(edit.cut)
    }

    @Test fun edgesOutsideThePictureAreClamped() {
        assertArrayEquals(intArrayOf(0, 0, 200, 100), cropPixels(200, 100, ImageEdit(-1f, -1f, 2f, 2f)))
    }

    @Test fun nothingLeftGivesNull() {
        assertNull(cropPixels(200, 100, ImageEdit(left = 0.5f, right = 0.5f)))
        assertNull(cropPixels(200, 100, ImageEdit(top = 0.9f, bottom = 0.2f)))
        assertNull(cropPixels(0, 100, ImageEdit()))
    }

    @Test fun aSliverIsAtLeastOnePixel() {
        val box = cropPixels(100, 100, ImageEdit(left = 0.999f, right = 1f))!!
        assertEquals(1, box[2])
    }

    @Test fun turningRotatesTheCropBoxWithThePicture() {
        val turned = ImageEdit(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.9f).turnedClockwise()
        assertEquals(0.1f, turned.left, 0.0001f)
        assertEquals(0.1f, turned.top, 0.0001f)
        assertEquals(0.8f, turned.right, 0.0001f)
        assertEquals(0.8f, turned.bottom, 0.0001f)
        assertEquals(1, turned.turns)
    }

    @Test fun fourTurnsRestoreTheOriginalCropBox() {
        val original = ImageEdit(left = 0.12f, top = 0.2f, right = 0.82f, bottom = 0.91f)
        val turned = (0 until 4).fold(original) { current, _ -> current.turnedClockwise() }
        assertEquals(original.left, turned.left, 0.0001f)
        assertEquals(original.top, turned.top, 0.0001f)
        assertEquals(original.right, turned.right, 0.0001f)
        assertEquals(original.bottom, turned.bottom, 0.0001f)
        assertEquals(0, turned.turns)
    }
}
