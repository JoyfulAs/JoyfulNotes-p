package app.inkpdf

import app.inkpdf.model.parseHexColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HexColorTest {
    @Test fun acceptsSixDigits() {
        assertEquals(0xFFF3D6, parseHexColor("FFF3D6"))
        assertEquals(0x202124, parseHexColor("#202124"))
    }

    @Test fun rejectsPartialCodes() {
        // "FFF" used to be read as 0x000FFF, which is bright blue.
        listOf("", "F", "FFF", "FFFFF", "FFFFFFF", "GGGGGG").forEach { assertNull(it, parseHexColor(it)) }
    }
}
