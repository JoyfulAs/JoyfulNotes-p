package app.inkpdf

import app.inkpdf.model.BarOrder
import app.inkpdf.model.MenuPins
import app.inkpdf.model.NightPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test
    fun nightSwapsLightAndDarkButKeepsColours() {
        assertTrue((NightPage.of(0xFFFFFFFF.toInt()) and 255) in 19..21)
        assertTrue((NightPage.of(0xFF000000.toInt()) and 255) in 227..229)
        val red = NightPage.of(0xFFFF0000.toInt())
        assertTrue((red shr 16 and 255) > (red shr 8 and 255) + 40)
    }

    @Test
    fun barOrderSurvivesOldAndUnknownNames() {
        assertEquals(BarOrder.DEFAULT, BarOrder.read(""))
        assertEquals("pages", BarOrder.read("pages,nothing,pages")[0])
        assertEquals(BarOrder.DEFAULT.size, BarOrder.read("pages,nothing,pages").size)
        assertEquals("pen", BarOrder.read(BarOrder.move("", "pen", -1))[0])
        assertEquals("read", BarOrder.read(BarOrder.move("", "read", -1))[0])
    }

    @Test
    fun onlyOneButtonStaysOutside() {
        assertEquals("calc", MenuPins.toggle("", "calc"))
        assertEquals("", MenuPins.toggle("calc", "calc"))
        assertEquals(listOf("a"), MenuPins.read("a,b,c"))
        assertNull(MenuPins.toggle("a", "d"))
    }
}
