package app.inkpdf

import app.inkpdf.model.Column
import app.inkpdf.model.ColumnType
import app.inkpdf.model.Look
import app.inkpdf.model.Table
import app.inkpdf.model.TablePages
import app.inkpdf.model.TableView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TableTest {
    private fun start() = Table(
        listOf(Column(1, "Name"), Column(2, "Price", ColumnType.NUMBER)), next = 3,
    )

    private fun filled(vararg rows: Pair<String, String>): Table {
        var table = start()
        rows.forEach { (name, price) ->
            val id = table.next
            table = table.addRow().set(id, 1, name).set(id, 2, price)
        }
        return table
    }

    private fun names(rows: List<app.inkpdf.model.Record>) = rows.map { it[1] }

    @Test fun rowsAreNumberedByWhereTheyStand() {
        val table = filled("a" to "1", "b" to "2")
        assertEquals(listOf(1, 2), table.rows.map { table.number(it.id) })
        val moved = table.moveRow(table.rows[1].id, -1)
        assertEquals(1, moved.number(table.rows[1].id))
        assertEquals(0, moved.number(999))
    }

    @Test fun rowsAreAddedInsertedMovedAndRemovedWithoutDisturbingOthers() {
        var table = filled("a" to "1", "b" to "2")
        table = table.addRow(at = 1)
        assertEquals(listOf("a", "", "b"), names(table.rows))
        table = table.removeRow(table.rows[1].id).moveRow(table.rows[0].id, 1)
        assertEquals(listOf("b", "a"), names(table.rows))
        assertEquals("2", table.rows[0][2])
        table = table.duplicateRow(table.rows[0].id)
        assertEquals(listOf("b", "b", "a"), names(table.rows))
        assertEquals(3, table.rows.map { it.id }.toSet().size)
    }

    @Test fun movingAndRemovingColumnsKeepsEveryValueWithItsColumn() {
        var table = filled("a" to "1").copy(sortBy = 2, groupBy = 2).moveColumn(2, -1)
        assertEquals(listOf("Price", "Name"), table.columns.map { it.name })
        assertEquals("a", table.rows[0][1])
        table = table.removeColumn(2)
        assertNull(table.sortBy)
        assertNull(table.groupBy)
        assertEquals(mapOf(1 to "a"), table.rows[0].cells)
        assertEquals(table, table.removeColumn(1)) // the last column stays
    }

    @Test fun numbersSortByValueWithBadAndEmptyOnesLast() {
        val table = filled("ten" to "10", "none" to "", "two" to "٢", "bad" to "soon", "big" to "1,500").copy(sortBy = 2)
        assertEquals(listOf("two", "ten", "big", "none", "bad"), names(table.shown()))
        assertEquals(listOf("big", "ten", "two", "none", "bad"), names(table.copy(ascending = false).shown()))
        assertEquals(listOf("ten", "none", "two", "bad", "big"), names(table.rows)) // the saved order is untouched
    }

    @Test fun searchingAndFilteringNarrowWhatIsShown() {
        val table = filled("Apple" to "1", "banana" to "1", "Pear" to "2")
        assertEquals(listOf("Apple"), names(table.shown(Look(search = "app"))))
        assertEquals(listOf("Apple", "banana"), names(table.shown(Look(column = 2, value = "1"))))
        assertEquals(listOf("1" to 2, "2" to 1), table.groups(table.rows, 2).map { it.first to it.second.size })
    }

    @Test fun duplicatesAndIncompleteRecordsAreFound() {
        val table = filled("a" to "1", "A " to "1", "b" to "", "" to "")
        assertEquals(setOf(table.rows[0].id, table.rows[1].id), table.duplicates())
        assertEquals(setOf(table.rows[2].id, table.rows[3].id), table.incomplete())
    }

    @Test fun valuesAreCheckedAgainstTheColumnType() {
        assertTrue(Table.date("2026-12-27") != null)
        assertNull(Table.date("2026-02-30"))
        assertNull(Table.number("12a"))
        assertNull(Table.number("NaN"))
        assertEquals(3.5, Table.number("٣٫٥")!!, 0.0)
        assertTrue(!Table.fits(Column(1, "c", ColumnType.CHOICE, choices = listOf("yes")), "no"))
    }

    @Test fun aSavedTableComesBackTheSame() {
        var table = filled("مرحبا" to "1").addColumn("State", ColumnType.CHOICE, choices = listOf("new", "done"))
        table = table.copy(view = TableView.GROUPS, sortBy = 2, groupBy = 1, letter = true, checks = true)
        assertEquals(table, Table.decode(table.encode()))
    }

    @Test(expected = Exception::class) fun aDamagedFileIsRefused() {
        Table.decode(filled("a" to "1").encode().copyOf(12))
    }

    @Test fun wideTablesGoOnSheetsAcrossRepeatingTheFirstColumn() {
        assertEquals(listOf(listOf(0, 1), listOf(0, 2), listOf(0, 3)), TablePages.across(listOf(100f, 200f, 200f, 200f), 320f))
        assertEquals(listOf(listOf(0), listOf(1)), TablePages.across(listOf(900f, 100f), 320f))
    }

    @Test fun rowsMoveWholeToTheNextSheetAndOnlyVeryTallOnesAreCut() {
        val sheets = TablePages.down(listOf(40f, 40f, 40f, 250f), body = 100f, line = 10f)
        assertEquals(listOf(0, 1), sheets[0].map { it.row })
        assertEquals(listOf(2), sheets[1].map { it.row }.distinct().take(1))
        val tall = sheets.flatten().filter { it.row == 3 }
        assertEquals(250f, tall.map { it.height }.sum(), 0.01f)
        assertTrue(sheets.all { sheet -> sheet.map { it.height }.sum() <= 100.01f })
    }

    @Test fun aGroupNameIsNotLeftAtTheFootOfASheet() {
        val sheets = TablePages.down(listOf(80f, 15f, 30f), body = 100f, line = 10f, leads = setOf(1))
        assertEquals(listOf(listOf(0), listOf(1, 2)), sheets.map { sheet -> sheet.map { it.row } })
    }

    /** Reminders, a column left out of the total and a colour are each saved in the longer forms. */
    @Test
    fun theLaterSettingsAreReadBack() {
        val plain = filled("a" to "1", "b" to "2")
        val unsummed = plain.copy(columns = plain.columns.map { it.copy(sum = false) })
        for (table in listOf(plain.copy(remind = true), unsummed, plain.copy(tint = 0x0F766E), unsummed.copy(remind = true, tint = 0xB3261E))) {
            assertEquals(table, Table.decode(table.encode()))
        }
    }
}
