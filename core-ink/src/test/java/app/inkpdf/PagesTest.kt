package app.inkpdf

import app.inkpdf.model.Kind
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.PageMarks
import app.inkpdf.model.PageOp
import app.inkpdf.model.PageRef
import app.inkpdf.model.Pages
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import app.inkpdf.model.streak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.util.Random
import org.junit.Test

class PagesTest {
    private fun mark(x: Float) = PageMarks(listOf(Stroke(Kind.PEN, 0, 0.01f, 1f, listOf(Pt(x, 0.2f), Pt(x, 0.4f)))))

    private fun xs(marks: Map<Int, PageMarks>) = marks.mapValues { it.value.strokes[0].points[0].x }.toSortedMap()

    private val marks = mapOf(0 to mark(0.1f), 2 to mark(0.3f), 4 to mark(0.5f))

    @Test
    fun onlyJoyfulNotesAddedPagesCanBeDeleted() {
        val plan = Pages.original(3) + listOf(PageRef(PageRef.BLANK), PageRef("add-123"))
        assertEquals(false, Pages.canDelete(plan, 0))
        assertEquals(false, Pages.canDelete(plan, 2))
        assertEquals(true, Pages.canDelete(plan, 3))
        assertEquals(true, Pages.canDelete(plan, 4))
        assertEquals(false, Pages.canDelete(plan, 99))
        assertEquals(plan, Pages.apply(plan, PageOp.Delete(1)))
        assertEquals(plan, Pages.apply(plan, PageOp.Delete(99)))
        assertEquals(4, Pages.apply(plan, PageOp.Delete(3)).size)
    }

    @Test
    fun largeDocumentsKeepPageOperationsConsistent() {
        var plan = Pages.original(400)
        plan = Pages.apply(plan, PageOp.Add(200, List(12) { PageRef(PageRef.BLANK) }))
        assertEquals(412, plan.size)
        repeat(100) { step ->
            val from = (step * 17) % plan.size
            val to = (step * 29 + 3) % plan.size
            plan = Pages.apply(plan, PageOp.Move(from, to))
        }
        val blank = plan.indexOfFirst { it.source == PageRef.BLANK }
        plan = Pages.apply(plan, PageOp.Rotate(blank, right = true))
        val rotatedBlank = plan.indexOfFirst { it.source == PageRef.BLANK && it.turn == 1 }
        plan = Pages.apply(plan, PageOp.Delete(rotatedBlank))
        assertEquals(411, plan.size)
        val originals = plan.filter { it.source == PageRef.ORIGINAL }.map { it.index }.sorted()
        assertEquals((0 until 400).toList(), originals)
        assertEquals(11, plan.count { it.source == PageRef.BLANK })
    }

    @Test
    fun marksFollowAddedAndDeletedPages() {
        val added = Pages.remap(marks, PageOp.Add(1, listOf(PageRef(PageRef.BLANK)))) { 1f }
        assertEquals(mapOf(0 to 0.1f, 3 to 0.3f, 5 to 0.5f), xs(added))
        val plan = Pages.apply(Pages.original(5), PageOp.Add(2, listOf(PageRef(PageRef.BLANK))))
        assertEquals(true, Pages.canDelete(plan, 2))
        val deleted = Pages.remap(marks, PageOp.Delete(2)) { 1f }
        assertEquals(mapOf(0 to 0.1f, 3 to 0.5f), xs(deleted))
        assertNull(Pages.follow(2, PageOp.Delete(2)))
    }

    @Test
    fun marksFollowMovedPagesBothWays() {
        assertEquals(mapOf(1 to 0.3f, 3 to 0.1f, 4 to 0.5f), xs(Pages.remap(marks, PageOp.Move(0, 3)) { 1f }))
        assertEquals(mapOf(0 to 0.1f, 1 to 0.5f, 3 to 0.3f), xs(Pages.remap(marks, PageOp.Move(4, 1)) { 1f }))
    }

    @Test
    fun thePlanMovesWithTheSameRules() {
        var plan = Pages.apply(Pages.original(5), PageOp.Add(2, listOf(PageRef(PageRef.BLANK))))
        for (op in listOf(PageOp.Move(0, 3), PageOp.Move(4, 1), PageOp.Delete(2))) {
            val before = plan
            val out = Pages.apply(before, op)
            before.indices.forEach { i -> Pages.follow(i, op)?.let { assertEquals(before[i], out[it]) } }
            plan = out
        }
        assertEquals(5, plan.size)
        assertEquals(1, Pages.apply(Pages.original(1), PageOp.Delete(0)).size)
        assertEquals(plan, Pages.decode(Pages.encode(plan)))
    }

    @Test
    fun turningRightThenLeftComesBack() {
        val aspect = 1.4f
        val start = PageMarks(
            listOf(Stroke(Kind.PEN, 0, 0.01f, 1f, listOf(Pt(0.2f, 0.3f), Pt(0.9f, 1.2f)))),
            listOf(Note(1, NoteType.TEXT, 0.3f, 0.5f, 0.2f)),
        )
        val turned = Pages.turn(start, aspect, right = true)
        // The top left corner of the page goes to the top right.
        assertEquals((aspect - 0.3f) / aspect, turned.strokes[0].points[0].x, 1e-5f)
        assertEquals(0.2f / aspect, turned.strokes[0].points[0].y, 1e-5f)
        val back = Pages.turn(turned, 1f / aspect, right = false)
        back.strokes[0].points.zip(start.strokes[0].points).forEach { (a, b) ->
            assertEquals(b.x, a.x, 1e-5f)
            assertEquals(b.y, a.y, 1e-5f)
        }
        assertEquals(start.strokes[0].width, back.strokes[0].width, 1e-6f)
        assertEquals(start.notes[0].x, back.notes[0].x, 1e-4f)
        assertEquals(start.notes[0].y, back.notes[0].y, 1e-4f)
    }


    @Test
    fun legacyThreeColumnPagePlansStillDecode() {
        assertEquals(
            listOf(PageRef(PageRef.ORIGINAL, 0), PageRef(PageRef.LINED, 0)),
            Pages.decode("o\t0\t0\nlined\t0\t0"),
        )
    }

    @Test
    fun paperStyleSurvivesEncodingAndCanChangeTemplate() {
        val original = Pages.original(1) + PageRef(
            PageRef.BLANK, backgroundArgb = 0xFFF2CC, widthPt = 595f, heightPt = 842f
        )
        val decoded = Pages.decode(Pages.encode(original))
        assertEquals(original, decoded)
        val styled = Pages.apply(decoded, PageOp.Style(1, PageRef.LINED, 0x242424))
        assertEquals(PageRef.LINED, styled[1].source)
        assertEquals(0x242424, styled[1].backgroundArgb)
        assertEquals(595f, styled[1].widthPt)
        assertEquals(842f, styled[1].heightPt)
        assertEquals(decoded, Pages.apply(decoded, PageOp.Style(0, PageRef.LINED, 0x242424)))
    }

    @Test
    fun applyPaperStyleToAllGeneratedPagesOnly() {
        val plan = Pages.original(2) + listOf(
            PageRef(PageRef.BLANK, backgroundArgb = 0xFFFFFF),
            PageRef(PageRef.LINED, backgroundArgb = 0xF7F1E8),
            PageRef("added.pdf", 0),
        )
        val changed = Pages.apply(plan, PageOp.StyleAll(PageRef.LINED, 0x202124))
        assertEquals(PageRef.ORIGINAL, changed[0].source)
        assertEquals(PageRef.ORIGINAL, changed[1].source)
        assertEquals(PageRef.LINED, changed[2].source)
        assertEquals(0x202124, changed[2].backgroundArgb)
        assertEquals(PageRef.LINED, changed[3].source)
        assertEquals(0x202124, changed[3].backgroundArgb)
        assertEquals("added.pdf", changed[4].source)
    }

    @Test
    fun malformedOrUnsafeSavedPlansAreRejected() {
        fun rejected(plan: String) {
            var failed = false
            try {
                Pages.decode(plan)
            } catch (_: IllegalArgumentException) {
                failed = true
            }
            assertTrue("Expected invalid plan to be rejected: $plan", failed)
        }

        rejected("../private-file\t0\t0")
        rejected("o\t-1\t0")
        rejected("o\t0\t4")
        rejected("blank\t0\t0\t-1")
        rejected("o\t0\t0\no\t0\t0")
        rejected("\n")
    }

    @Test
    fun randomizedPageChangesKeepOrderAndInkConsistent() {
        val random = Random(731)
        var plan = Pages.original(24)
        var marks = (0 until 24 step 3).associateWith { mark(it / 24f) }

        repeat(1_500) {
            val op = when (random.nextInt(6)) {
                0 -> PageOp.Add(
                    random.nextInt(plan.size + 1),
                    List(1 + random.nextInt(3)) { PageRef(if (random.nextBoolean()) PageRef.BLANK else PageRef.LINED) },
                )
                1 -> PageOp.Move(random.nextInt(plan.size), random.nextInt(plan.size))
                2 -> {
                    val deletable = plan.indices.filter { Pages.canDelete(plan, it) }
                    if (deletable.isEmpty()) PageOp.Add(plan.size, listOf(PageRef(PageRef.BLANK)))
                    else PageOp.Delete(deletable[random.nextInt(deletable.size)])
                }
                3 -> PageOp.Rotate(random.nextInt(plan.size), random.nextBoolean())
                4 -> {
                    val styleable = plan.indices.filter { Pages.canStyle(plan, it) }
                    if (styleable.isEmpty()) PageOp.Add(plan.size, listOf(PageRef(PageRef.BLANK)))
                    else PageOp.Style(
                        styleable[random.nextInt(styleable.size)],
                        if (random.nextBoolean()) PageRef.BLANK else PageRef.LINED,
                        random.nextInt(0x1000000),
                    )
                }
                else -> PageOp.StyleAll(
                    if (random.nextBoolean()) PageRef.BLANK else PageRef.LINED,
                    random.nextInt(0x1000000),
                )
            }

            val before = plan
            val movedMarks = Pages.remap(marks, op) { 1f }
            val after = Pages.apply(before, op)

            before.indices.forEach { oldIndex ->
                Pages.follow(oldIndex, op)?.let { newIndex ->
                    val oldRef = before[oldIndex]
                    val expected = when (op) {
                        is PageOp.Rotate -> if (op.page == oldIndex) {
                            oldRef.copy(turn = (oldRef.turn + if (op.right) 1 else 3) % 4)
                        } else oldRef
                        is PageOp.Style -> if (op.page == oldIndex && Pages.canStyle(before, oldIndex)) {
                            oldRef.copy(source = op.template, backgroundArgb = op.backgroundArgb)
                        } else oldRef
                        is PageOp.StyleAll -> if (Pages.canStyle(before, oldIndex)) {
                            oldRef.copy(source = op.template, backgroundArgb = op.backgroundArgb)
                        } else oldRef
                        else -> oldRef
                    }
                    assertEquals(expected, after[newIndex])
                }
            }
            assertEquals((0 until 24).toList(), after.filter { it.source == PageRef.ORIGINAL }.map { it.index }.sorted())
            assertTrue(after.isNotEmpty())
            assertTrue(movedMarks.keys.all { it in after.indices })
            assertEquals(after, Pages.decode(Pages.encode(after)))

            plan = after
            marks = movedMarks
        }
    }

    @Test
    fun streakCountsBackFromToday() {
        val read = mapOf(10L to 400, 9L to 300, 8L to 100, 7L to 900)
        assertEquals(2, streak(read, 10))
        assertEquals(2, streak(read, 11))
        assertEquals(0, streak(read, 13))
    }
}
