package app.inkpdf.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.math.BigDecimal
import java.text.Collator
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale

enum class ColumnType { TEXT, NUMBER, DATE, CHOICE }

/** How a table is shown. AUTO is the choice not yet made: a list on a phone, a grid on a tablet. */
enum class TableView { AUTO, TABLE, LIST, GROUPS, PREVIEW }

data class Column(
    val id: Int,
    val name: String,
    val type: ColumnType = ColumnType.TEXT,
    /** Width on screen in dp; print keeps the same proportions. */
    val width: Int = 140,
    val choices: List<String> = emptyList(),
    /** A number column is added up at the bottom unless this is turned off (years, ages, codes). */
    val sum: Boolean = true,
) {
    val summed get() = type == ColumnType.NUMBER && sum

    /** A yes-or-no column, shown as a box to tick. The first choice is the ticked one. */
    val tick get() = type == ColumnType.CHOICE && choices.size == 2 && choices[0].trim().lowercase() in YES

    fun ticked(value: String) = tick && value.trim() == choices[0]

    private companion object {
        val YES = setOf("yes", "نعم")
    }
}

/** Something a table says is due: the day, and the words of the record. */
data class Due(val day: LocalDate, val words: String)

/** One record. Cells are kept by column id, so moving or removing a column never shifts a value. */
data class Record(val id: Int, val cells: Map<Int, String> = emptyMap()) {
    operator fun get(column: Int) = cells[column].orEmpty()
}

/** What narrows the records on screen. It is never saved and never changes them. */
data class Look(val search: String = "", val column: Int? = null, val value: String = "") {
    val narrowed get() = search.isNotBlank() || column != null
}

/**
 * A structured note: named columns and records. Every view reads this one object, and every change
 * makes a new one, so undo is only remembering the old one.
 */
data class Table(
    val columns: List<Column>,
    val rows: List<Record> = emptyList(),
    /** The next free id, shared by columns and records. */
    val next: Int = 1,
    val view: TableView = TableView.AUTO,
    val sortBy: Int? = null,
    val ascending: Boolean = true,
    val groupBy: Int? = null,
    val letter: Boolean = false,
    val checks: Boolean = false,
    /** Tell the person on the day something is due. */
    val remind: Boolean = false,
    /** The table's main colour as 0xRRGGBB; 0 wears the colours of the app. */
    val tint: Int = 0,
) {
    fun column(id: Int?) = columns.firstOrNull { it.id == id }
    fun row(id: Int) = rows.firstOrNull { it.id == id }

    private val numbers by lazy { HashMap<Int, Int>(rows.size * 2).also { map -> rows.forEachIndexed { i, row -> map[row.id] = i + 1 } } }

    /** Where a record stands, counted from 1; 0 if it is not here. Asked for by every cell on screen. */
    fun number(id: Int) = numbers[id] ?: 0

    fun addColumn(name: String, type: ColumnType = ColumnType.TEXT, after: Int? = null, choices: List<String> = emptyList()): Table {
        if (columns.size >= MOST_COLUMNS) return this
        val at = columns.indexOfFirst { it.id == after }.let { if (it < 0) columns.size else it + 1 }
        val column = Column(next, name, type, choices = choices)
        return copy(columns = columns.toMutableList().apply { add(at, column) }, next = next + 1)
    }

    /** Changing the type keeps every value; the ones that no longer fit are only marked. */
    fun change(column: Column) = copy(
        columns = columns.map { if (it.id == column.id) column.copy(width = column.width.coerceIn(NARROWEST, WIDEST)) else it },
    )

    /** The last column stays: a table without one could not be typed into. */
    fun removeColumn(id: Int): Table {
        if (columns.size <= 1) return this
        return copy(
            columns = columns.filter { it.id != id },
            rows = rows.map { if (id in it.cells) it.copy(cells = it.cells - id) else it },
            sortBy = sortBy.takeIf { it != id },
            groupBy = groupBy.takeIf { it != id },
        )
    }

    fun moveColumn(id: Int, by: Int) = copy(columns = columns.moved(columns.indexOfFirst { it.id == id }, by))

    /** A new empty record at [at], or at the end. Its id is the old [next]. */
    fun addRow(at: Int = rows.size): Table {
        if (rows.size >= MOST_ROWS) return this
        return copy(rows = rows.toMutableList().apply { add(at.coerceIn(0, size), Record(next)) }, next = next + 1)
    }

    fun duplicateRow(id: Int): Table {
        val at = rows.indexOfFirst { it.id == id }
        if (at < 0 || rows.size >= MOST_ROWS) return this
        return copy(rows = rows.toMutableList().apply { add(at + 1, rows[at].copy(id = next)) }, next = next + 1)
    }

    fun removeRow(id: Int) = copy(rows = rows.filter { it.id != id })

    fun moveRow(id: Int, by: Int) = copy(rows = rows.moved(rows.indexOfFirst { it.id == id }, by))

    fun set(row: Int, column: Int, value: String): Table {
        val kept = value.take(MOST_LETTERS)
        return copy(rows = rows.map {
            if (it.id != row) it
            else it.copy(cells = if (kept.isEmpty()) it.cells - column else it.cells + (column to kept))
        })
    }

    /** The records to show: searched, filtered, then sorted. The saved order is left alone. */
    fun shown(look: Look = Look()): List<Record> {
        val words = look.search.trim()
        var list = rows.filter { row ->
            (words.isEmpty() || columns.any { row[it.id].contains(words, ignoreCase = true) }) &&
                (look.column == null || row[look.column].trim() == look.value)
        }
        val by = column(sortBy) ?: return list
        // Empty cells, and ones that do not fit the type, stay at the bottom in both directions.
        val (good, rest) = list.partition { row -> row[by.id].isNotBlank() && fits(by, row[by.id]) }
        val collator = Collator.getInstance()
        val order = Comparator<Record> { a, b ->
            when (by.type) {
                ColumnType.NUMBER -> number(a[by.id])!!.compareTo(number(b[by.id])!!)
                ColumnType.DATE -> date(a[by.id])!!.compareTo(date(b[by.id])!!)
                else -> collator.compare(a[by.id].trim(), b[by.id].trim())
            }
        }
        list = good.sortedWith(if (ascending) order else order.reversed()) + rest
        return list
    }

    /** The values a column holds, for filtering: chosen ones in their listed order, others sorted. */
    fun values(column: Int): List<String> {
        val held = rows.map { it[column].trim() }.distinct()
        val listed = column(column)?.choices.orEmpty().filter { it in held }
        val collator = Collator.getInstance()
        val others = held.filter { it.isNotEmpty() && it !in listed }.sortedWith { a, b -> collator.compare(a, b) }
        return listed + others + held.filter { it.isEmpty() }
    }

    /** [records] under each value of [column], empty values last. */
    fun groups(records: List<Record>, column: Int): List<Pair<String, List<Record>>> {
        val by = records.groupBy { it[column].trim() }
        return values(column).mapNotNull { value -> by[value]?.let { value to it } }
    }

    /** Records that say exactly what another one says. Empty records are not counted. */
    fun duplicates(): Set<Int> = rows
        .groupBy { row -> columns.map { row[it.id].trim().lowercase() } }
        .filter { (cells, same) -> same.size > 1 && cells.any { it.isNotEmpty() } }
        .values.flatten().map { it.id }.toSet()

    /** What [column] adds up to over [records]; null when none of them holds a number. */
    fun total(column: Int, records: List<Record> = rows): BigDecimal? {
        var sum: BigDecimal? = null
        records.forEach { row ->
            val plain = plain(row[column]) ?: return@forEach
            sum = (sum ?: BigDecimal.ZERO) + BigDecimal(plain)
        }
        return sum
    }

    /** True once a record is ticked off in any of its yes-or-no columns. */
    fun done(row: Record) = columns.any { it.ticked(row[it.id]) }

    /** The column that names a record: the first one of words, else the first one. */
    val naming get() = columns.firstOrNull { it.type == ColumnType.TEXT } ?: columns.first()

    /** Records with a date that are not ticked off yet, by the first date column. */
    fun due(): List<Due> {
        val dates = columns.firstOrNull { it.type == ColumnType.DATE } ?: return emptyList()
        return rows.mapNotNull { row ->
            val day = date(row[dates.id]) ?: return@mapNotNull null
            if (done(row)) return@mapNotNull null
            Due(day, row[naming.id].trim().ifEmpty { dates.name })
        }
    }

    /**
     * Narrows or widens the columns so that they fill [room] together, keeping their proportions.
     * No column goes under [NARROWEST], so a table of many columns still slides sideways.
     */
    fun fitted(room: Int): Table {
        var free = room
        var open = columns
        val widths = HashMap<Int, Int>()
        // Columns that would be too narrow are held at the least width, and the rest share what is left.
        while (open.isNotEmpty()) {
            val whole = open.sumOf { it.width }
            val small = open.filter { it.width * free / whole < NARROWEST }
            if (small.isEmpty()) {
                open.forEach { widths[it.id] = (it.width * free / whole).coerceAtMost(WIDEST) }
                break
            }
            small.forEach { widths[it.id] = NARROWEST }
            free -= NARROWEST * small.size
            open = open - small.toSet()
        }
        return copy(columns = columns.map { it.copy(width = widths.getValue(it.id)) })
    }

    fun incomplete(): Set<Int> = rows.filter { row -> columns.any { row[it.id].isBlank() } }.map { it.id }.toSet()

    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            // The newer form only when it says something the first one cannot.
            val version = when {
                tint != 0 -> COLOURED
                remind || columns.any { !it.sum } -> EXTRAS
                else -> VERSION
            }
            out.writeByte(version)
            out.writeInt(next)
            out.writeUTF(view.name)
            out.writeInt(sortBy ?: 0)
            out.writeBoolean(ascending)
            out.writeInt(groupBy ?: 0)
            out.writeBoolean(letter)
            out.writeBoolean(checks)
            out.writeInt(columns.size)
            columns.forEach { c ->
                out.writeInt(c.id)
                out.writeUTF(c.name)
                out.writeUTF(c.type.name)
                out.writeInt(c.width)
                out.writeInt(c.choices.size)
                c.choices.forEach { out.writeUTF(it) }
                if (version >= EXTRAS) out.writeBoolean(c.sum)
            }
            if (version >= EXTRAS) out.writeBoolean(remind)
            if (version >= COLOURED) out.writeInt(tint)
            out.writeInt(rows.size)
            rows.forEach { r ->
                out.writeInt(r.id)
                out.writeInt(r.cells.size)
                r.cells.forEach { (column, value) -> out.writeInt(column); out.writeUTF(value) }
            }
        }
        return bytes.toByteArray()
    }

    companion object {
        private const val VERSION = 1
        /** Adds which number columns are summed, and reminders. */
        private const val EXTRAS = 2
        /** Adds the colour chosen for the table. */
        private const val COLOURED = 3
        const val MOST_COLUMNS = 30
        const val MOST_ROWS = 2000
        const val MOST_LETTERS = 4000
        const val NARROWEST = 72
        const val WIDEST = 420

        /** Throws on anything that is not a whole table, so a damaged file is never saved over. */
        fun decode(bytes: ByteArray): Table = DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val version = input.readByte().toInt()
            require(version in VERSION..COLOURED) { "A newer kind of table." }
            fun count(most: Int) = input.readInt().also { require(it in 0..most) { "Damaged table." } }
            val next = input.readInt()
            val view = TableView.valueOf(input.readUTF())
            val sortBy = input.readInt().takeIf { it != 0 }
            val ascending = input.readBoolean()
            val groupBy = input.readInt().takeIf { it != 0 }
            val letter = input.readBoolean()
            val checks = input.readBoolean()
            val columns = List(count(MOST_COLUMNS)) {
                val column = Column(
                    input.readInt(), input.readUTF(), ColumnType.valueOf(input.readUTF()), input.readInt(),
                    List(count(200)) { input.readUTF() },
                )
                if (version >= EXTRAS) column.copy(sum = input.readBoolean()) else column
            }
            // Read in the order they are written: both stand between the columns and the rows.
            val remind = version >= EXTRAS && input.readBoolean()
            val tint = if (version >= COLOURED) input.readInt() and 0xFFFFFF else 0
            val rows = List(count(MOST_ROWS)) {
                Record(input.readInt(), List(count(MOST_COLUMNS)) { input.readInt() to input.readUTF() }.toMap())
            }
            Table(columns, rows, next, view, sortBy, ascending, groupBy, letter, checks, remind, tint)
        }

        /** A number as typed, in either kind of digits; null when it is not one. */
        fun number(text: String): Double? = plain(text)?.toDoubleOrNull()?.takeIf { it.isFinite() }

        private val NUMERAL = Regex("[+-]?(\\d+(\\.\\d*)?|\\.\\d+)")

        /** The digits of a typed number without separators; null when it is not a number. */
        private fun plain(text: String): String? =
            western(text.trim()).replace(",", "").replace("٬", "").replace('٫', '.')
                .takeIf { it.length <= 40 && it.matches(NUMERAL) }

        /** A total as it is written: thousands grouped, and only the decimals it has. */
        fun written(total: BigDecimal): String =
            DecimalFormat("#,##0.######", DecimalFormatSymbols(Locale.ROOT)).format(total)

        /** A date written year-month-day. */
        fun date(text: String): LocalDate? = runCatching { LocalDate.parse(western(text.trim())) }.getOrNull()

        fun fits(column: Column, value: String): Boolean = value.isBlank() || when (column.type) {
            ColumnType.TEXT -> true
            ColumnType.NUMBER -> number(value) != null
            ColumnType.DATE -> date(value) != null
            ColumnType.CHOICE -> value.trim() in column.choices
        }

        private fun western(text: String) = buildString {
            text.forEach {
                append(
                    when (it) {
                        in '٠'..'٩' -> '0' + (it - '٠')
                        in '۰'..'۹' -> '0' + (it - '۰')
                        else -> it
                    }
                )
            }
        }

        private fun <T> List<T>.moved(from: Int, by: Int): List<T> {
            val to = (from + by).coerceIn(0, lastIndex.coerceAtLeast(0))
            if (from < 0 || to == from) return this
            return toMutableList().apply { add(to, removeAt(from)) }
        }
    }
}

/** Where the pieces of a table fall on paper. Nothing is ever shrunk to make it fit. */
object TablePages {
    /**
     * Which columns go on each sheet across. The first column, which names the record, is repeated on
     * the following sheets when there is room beside it.
     */
    fun across(widths: List<Float>, page: Float): List<List<Int>> {
        if (widths.isEmpty()) return emptyList()
        val sheets = mutableListOf<List<Int>>()
        var i = 0
        while (i < widths.size) {
            val sheet = mutableListOf<Int>()
            var used = 0f
            if (i > 0 && widths[0].coerceAtMost(page) + widths[i].coerceAtMost(page) <= page) {
                sheet += 0
                used = widths[0].coerceAtMost(page)
            }
            val start = i
            while (i < widths.size && (i == start || used + widths[i].coerceAtMost(page) <= page)) {
                used += widths[i].coerceAtMost(page)
                sheet += i++
            }
            sheets += sheet
        }
        return sheets
    }

    /** Part of a row on one sheet: [from] points down its text, [height] points of it. */
    data class Slice(val row: Int, val from: Float, val height: Float)

    /**
     * Fills sheets of [body] points with rows of the given heights. A row moves whole to the next
     * sheet; only one taller than a sheet is cut, between lines. A row in [leads] (a group's name)
     * is never left at the foot of a sheet.
     */
    fun down(heights: List<Float>, body: Float, line: Float, leads: Set<Int> = emptySet()): List<List<Slice>> {
        val sheets = mutableListOf<MutableList<Slice>>(mutableListOf())
        var used = 0f
        fun turn() {
            sheets += mutableListOf<Slice>()
            used = 0f
        }
        heights.forEachIndexed { row, height ->
            val after = if (row in leads) heights.getOrElse(row + 1) { 0f }.coerceAtMost(body - height) else 0f
            if (used > 0f && used + height + after > body && height <= body) turn()
            var from = 0f
            while (height - from > body - used + 0.01f) {
                val room = ((body - used) / line).toInt() * line
                if (room <= 0f) { turn(); continue }
                sheets.last() += Slice(row, from, room)
                from += room
                turn()
            }
            sheets.last() += Slice(row, from, height - from)
            used += height - from
        }
        return sheets
    }
}
