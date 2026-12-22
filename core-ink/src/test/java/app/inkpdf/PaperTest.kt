package app.inkpdf

import app.inkpdf.model.PageOp
import app.inkpdf.model.PageRef
import app.inkpdf.model.Pages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperTest {
    @Test
    fun gridAndDotsSurviveSavingAndRestyling() {
        val plan = listOf(PageRef(PageRef.GRID), PageRef(PageRef.DOTS))
        assertEquals(plan, Pages.decode(Pages.encode(plan)))
        assertTrue(Pages.canStyle(plan, 0))
        assertEquals(PageRef.DOTS, Pages.apply(plan, PageOp.Style(0, PageRef.DOTS, 0xFFFFFF))[0].source)
    }
}
