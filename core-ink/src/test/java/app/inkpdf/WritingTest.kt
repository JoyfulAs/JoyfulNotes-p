package app.inkpdf

import app.inkpdf.model.Codec
import app.inkpdf.model.ListKind
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.Ruler
import app.inkpdf.model.Run
import app.inkpdf.model.ScanLook
import app.inkpdf.model.Scans
import app.inkpdf.model.TextStyleBits.BOLD
import app.inkpdf.model.TextStyleBits.ITALIC
import app.inkpdf.model.Typing
import app.inkpdf.model.Writing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingTest {
    private fun at(text: String, cursor: Int = text.length, runs: List<Run> = emptyList()) =
        Writing(text, runs, cursor, cursor)

    @Test fun stylesStayWithTheirLetters() {
        val bold = Typing.toggle(Writing("one two", emptyList(), 4, 7), BOLD)
        assertEquals(listOf(Run(4, 0), Run(3, BOLD)), bold.runs)
        // Plain letters typed before the bold word leave it bold.
        val typed = Typing.restyle("one two", "one and two", bold.runs, 0, 8)
        assertEquals(listOf(Run(8, 0), Run(3, BOLD)), typed)
        // And typing with italic on styles only what was typed.
        assertEquals(listOf(Run(3, ITALIC), Run(4, 0), Run(3, BOLD)), Typing.restyle("one two", "UUUone two", bold.runs, ITALIC, 3))
    }

    @Test fun deletingARepeatedLetterKeepsTheOthers() {
        val runs = listOf(Run(1, BOLD))
        assertEquals(listOf(Run(1, BOLD)), Typing.restyle("aaa", "aa", runs, 0, 1))
    }

    @Test fun toggleTwiceIsPlainAgain() {
        val word = Writing("word", emptyList(), 0, 4)
        assertEquals(emptyList<Run>(), Typing.toggle(Typing.toggle(word, BOLD), BOLD).runs)
    }

    @Test fun listsCarryOnAndEnd() {
        val one = Typing.list(at("milk"), ListKind.NUMBER)
        assertEquals("1. milk", one.text)
        assertEquals(7, one.start)
        val two = Typing.carryOn(one, at(one.text + "\n"))
        assertEquals("1. milk\n2. ", two.text)
        assertEquals(11, two.start)
        val done = Typing.carryOn(two, at(two.text + "\n"))
        assertEquals("1. milk\n", done.text)
    }

    @Test fun checkboxesTick() {
        val box = Typing.list(at("call"), ListKind.CHECK)
        assertEquals("☐ call", box.text)
        assertEquals("☑ call", Typing.tick(box).text)
        assertEquals("call", Typing.list(box, ListKind.CHECK).text)
        assertEquals(ListKind.BULLET, Typing.listAt(Typing.list(box, ListKind.BULLET)))
    }

    @Test fun styledNotesSurviveStorage() {
        val note = Note(1, NoteType.TEXT, 0.1f, 0.2f, 0.5f, "hello", runs = listOf(Run(2, BOLD)), align = 1)
        val plain = Note(2, NoteType.TEXT, 0.1f, 0.2f, 0.5f, "old")
        assertEquals(listOf(note, plain), Codec.notes(Codec.notes(listOf(note, plain))))
        // Plain notes keep the old format, so an older version can still read them.
        assertEquals(1, Codec.notes(listOf(plain))[0].toInt())
    }

    @Test fun rulerGripsInTheMiddleAndSettles() {
        val ruler = Ruler(100f, 100f, 0f, 40f)
        assertTrue(ruler.grips(300f, 110f))
        assertFalse(ruler.grips(300f, 135f))
        val nearly = ruler.turned(Math.toRadians(16.5).toFloat()).settled()
        assertEquals(15, nearly.degrees)
        assertEquals(45, ruler.nextPreset().degrees)
        assertEquals(0, ruler.nextPreset().nextPreset().nextPreset().nextPreset().degrees)
    }

    @Test fun blackAndWhiteKeepsInkOnShadedPaper() {
        val width = 200
        val height = 60
        // Paper that darkens to the right, with a dark line across it.
        val pixels = IntArray(width * height) {
            val x = it % width
            val y = it / width
            var v = 230 - x / 2
            if (y in 29..31) v /= 4
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        for (look in listOf(ScanLook.BLACK_WHITE, ScanLook.MAGIC)) {
            val out = Scans.apply(pixels, width, height, look)
            assertTrue("$look ink", (out[30 * width + 180] and 255) < 90)
            assertTrue("$look paper", (out[10 * width + 180] and 255) > 220)
        }
    }

    @Test
    fun sharpeningPushesAnEdgeApartAndLeavesFlatPaperAlone() {
        val grey = { v: Int -> (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        // A dark half beside a light half.
        val pixels = IntArray(6 * 3) { grey(if (it % 6 < 3) 60 else 200) }
        val out = Scans.sharpened(pixels, 6, 3)
        assertTrue((out[6 + 2] and 255) < 60)
        assertTrue((out[6 + 3] and 255) > 200)
        assertEquals(grey(60), out[6 + 1])
        assertEquals(grey(200), out[6 + 4])
    }
}
