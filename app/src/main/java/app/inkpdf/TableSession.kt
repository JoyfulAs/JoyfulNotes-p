package app.inkpdf

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.inkpdf.data.Book
import app.inkpdf.model.Table

/** A structured note while it is open. */
class TableSession(book: Book, table: Table, private val save: (Table) -> Unit) {
    val id = book.id
    var name by mutableStateOf(book.name)
    var table by mutableStateOf(table)
        private set
    val title get() = name.removeSuffix(".pdf")

    /** True once the PDF of it no longer says what the records say. */
    var stale = false

    private val before = ArrayDeque<Table>()
    var canUndo by mutableStateOf(false)
        private set
    private var last: Any? = null

    /**
     * Every change to the records goes through here. Changes with the same [typing] mark, such as the
     * letters of one cell, are undone together.
     */
    fun change(next: Table, typing: Any? = null) {
        if (next == table) return
        if (typing == null || typing != last) {
            before.addLast(table)
            if (before.size > 60) before.removeFirst()
            canUndo = true
        }
        last = typing
        keep(next)
    }

    /** How the table is looked at: saved, but not something to undo. */
    fun arrange(next: Table) {
        if (next != table) keep(next)
    }

    fun undo() {
        val previous = before.removeLastOrNull() ?: return
        canUndo = before.isNotEmpty()
        last = null
        // The view in front of the reader stays as it is.
        keep(previous.copy(view = table.view))
    }

    private fun keep(next: Table) {
        table = next
        stale = true
        save(next)
    }
}
