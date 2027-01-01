package app.inkpdf.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import app.inkpdf.model.ColumnType
import app.inkpdf.model.Look
import app.inkpdf.model.Record
import app.inkpdf.model.Table
import app.inkpdf.model.TablePages
import app.inkpdf.model.TableView
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val MARGIN = 36
private const val PAD_X = 6f
private const val PAD_Y = 5f
private const val TOTALS = -1

/** One set of columns that share a sheet, laid out and cut into pages. */
private class Sheet(
    val widths: List<Float>,
    val names: List<StaticLayout>,
    val headHeight: Float,
    val cells: List<List<StaticLayout>>,
    val down: List<List<TablePages.Slice>>,
)

/** Points on paper for each dp of a column on screen. */
private const val SCALE = 0.75f

/**
 * Prints a table: Android's own PDF writer and text layout, so Arabic is shaped and ordered properly.
 * A sheet is turned on its side when the columns need it, further columns go on further sheets, and
 * the headings are repeated on every one. Returns the number of pages.
 */
fun writeTablePdf(
    target: File, title: String, table: Table, rtl: Boolean, look: Look = Look(),
): Int {
    val paper = if (table.letter) 612 to 792 else 595 to 842
    val natural = table.columns.map { it.width * SCALE }
    val wide = natural.sum() > paper.first - 2 * MARGIN
    val pageWidth = if (wide) paper.second else paper.first
    val pageHeight = if (wide) paper.first else paper.second
    val across = (pageWidth - 2 * MARGIN).toFloat()

    fun paint(size: Float, bold: Boolean = false, color: Int = Color.rgb(27, 31, 43)) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    val body = paint(10f)
    val head = paint(9.5f, bold = true)
    val heading = paint(17f, bold = true)
    val faint = paint(8.5f, color = Color.rgb(110, 115, 128))
    val lineHeight = StaticLayout.Builder.obtain("Ag", 0, 2, body, 100).build().height.toFloat()

    fun layout(text: String, paint: TextPaint, width: Float, number: Boolean = false): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, max(1, width.roundToInt()))
            .setTextDirection(
                when {
                    number -> TextDirectionHeuristics.LTR
                    rtl -> TextDirectionHeuristics.FIRSTSTRONG_RTL
                    else -> TextDirectionHeuristics.FIRSTSTRONG_LTR
                }
            )
            // Numbers line up at the far end of their column, whichever way the page reads.
            .setAlignment(if (number && !rtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

    val records = table.shown(look)
    val group = table.column(table.groupBy).takeIf { table.view == TableView.GROUPS || table.view == TableView.PREVIEW }
    // A line of the printout is a record, or the name of a group.
    val grouped: List<Pair<String?, Record?>> =
        if (group == null) records.map { null to it }
        else table.groups(records, group.id).flatMap { (value, held) ->
            val sums = table.columns.filter { it.summed }.mapNotNull { c ->
                table.total(c.id, held)?.let { "  ·  " + c.name + ": " + Table.written(it) }
            }.joinToString("")
            val name = group.name + ": " + value.ifEmpty { "—" } + "  (" + held.size + ")" + sums
            listOf<Pair<String?, Record?>>(name to null) + held.map { null to it }
        }
    // The totals are one more line at the end, named in the first column when that one is not summed.
    val totals = table.columns.filter { it.summed }.mapNotNull { c -> table.total(c.id, records)?.let { c.id to Table.written(it) } }.toMap()
    val sumRow = if (totals.isEmpty()) null else table.columns.first().let { first ->
        Record(TOTALS, if (first.id in totals) totals else totals + (first.id to if (rtl) "المجموع" else "Total"))
    }
    val lines: List<Pair<String?, Record?>> = if (sumRow == null) grouped else grouped + (null to sumRow)

    val sheetsAcross = TablePages.across(natural, across)
    val document = PdfDocument()
    var number = 0
    try {
        val titleBlock = layout(title, heading, across)
        val top = MARGIN + titleBlock.height + 14f
        val planned = sheetsAcross.map { columns ->
            var widths = columns.map { natural[it].coerceAtMost(across) }
            // A table narrower than the sheet is spread over it.
            val total = widths.sum()
            if (sheetsAcross.size == 1 && total < across) widths = widths.map { it * across / total }
            val names = columns.mapIndexed { i, c -> layout(table.columns[c].name, head, widths[i] - 2 * PAD_X) }
            val headHeight = (names.maxOfOrNull { it.height } ?: 0) + 2 * PAD_Y + 2
            val cells = lines.map { (name, record) ->
                if (record == null) listOf(layout(name!!, head, across - 2 * PAD_X))
                else columns.mapIndexed { i, c ->
                    val column = table.columns[c]
                    layout(
                        record[column.id], if (record.id == TOTALS) head else body, widths[i] - 2 * PAD_X,
                        column.type == ColumnType.NUMBER && Table.fits(column, record[column.id]),
                    )
                }
            }
            val heights = cells.map { row -> max(lineHeight, row.maxOf { it.height }.toFloat()) }
            val leads = lines.indices.filter { lines[it].first != null }.toSet()
            val room = pageHeight - top - headHeight - MARGIN - 14
            val down = TablePages.down(heights.map { it + 2 * PAD_Y }, room, lineHeight, leads)
            Sheet(widths, names, headHeight, cells, down)
        }
        val pages = planned.sumOf { it.down.size }
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(205, 208, 216); strokeWidth = 0.6f }
        val main = if (table.tint == 0) Color.rgb(27, 31, 43) else 0xFF000000.toInt() or table.tint
        val strong = Paint(rule).apply { color = main; strokeWidth = 1.2f }
        // A pale wash of the table's colour, so black words stay easy to read on it.
        fun pale(c: Int) = 255 - ((255 - c) * 0.14f).roundToInt()
        val tint = Paint().apply {
            color = if (table.tint == 0) Color.rgb(243, 243, 246) else Color.rgb(pale(Color.red(main)), pale(Color.green(main)), pale(Color.blue(main)))
        }

        planned.forEach { plan ->
            plan.down.forEach { slices ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++number).create())
                val canvas = page.canvas
                fun text(made: StaticLayout, x: Float, y: Float, height: Float, from: Float = 0f) {
                    canvas.save()
                    canvas.clipRect(x, y, x + made.width, y + height)
                    canvas.translate(x, y - from)
                    made.draw(canvas)
                    canvas.restore()
                }
                text(titleBlock, MARGIN.toFloat(), MARGIN.toFloat(), titleBlock.height.toFloat())
                val span = plan.widths.sum()
                val left = if (rtl) pageWidth - MARGIN - span else MARGIN.toFloat()
                // The left edge of each column; an Arabic table starts from the right.
                val edges = buildList {
                    var x = if (rtl) left + span else left
                    plan.widths.forEach { w ->
                        if (rtl) x -= w
                        add(x)
                        if (!rtl) x += w
                    }
                }
                var y = top
                canvas.drawRect(left, y, left + span, y + plan.headHeight, tint)
                plan.names.forEachIndexed { i, name -> text(name, edges[i] + PAD_X, y + PAD_Y, name.height.toFloat()) }
                y += plan.headHeight
                canvas.drawLine(left, y, left + span, y, strong)
                slices.forEach { slice ->
                    val cells = plan.cells[slice.row]
                    val start = y
                    val inner = slice.height - 2 * PAD_Y
                    if (lines[slice.row].first != null) {
                        canvas.drawRect(left, y, left + span, y + slice.height, tint)
                        val made = cells.single()
                        text(made, if (rtl) left + span - PAD_X - made.width else left + PAD_X, y + PAD_Y, inner)
                    } else {
                        if (lines[slice.row].second?.id == TOTALS) {
                            canvas.drawRect(left, y, left + span, y + slice.height, tint)
                            canvas.drawLine(left, y, left + span, y, strong)
                        }
                        // A very tall row is cut between lines; the padding is shared by its pieces.
                        cells.forEachIndexed { i, made -> text(made, edges[i] + PAD_X, start + PAD_Y, max(0f, inner), slice.from) }
                    }
                    y += slice.height
                    canvas.drawLine(left, y, left + span, y, rule)
                }
                if (records.isEmpty()) {
                    val none = layout(if (rtl) "لا توجد سجلات" else "No records", faint, span - 2 * PAD_X)
                    text(none, left + PAD_X, y + PAD_Y, none.height.toFloat())
                }
                val foot = layout("$number / $pages", faint, across)
                text(foot, MARGIN.toFloat(), pageHeight - MARGIN.toFloat() - foot.height, foot.height.toFloat())
                document.finishPage(page)
            }
        }
        val temp = File(target.path + ".tmp")
        temp.outputStream().use { document.writeTo(it) }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    } finally {
        document.close()
    }
    return number
}
