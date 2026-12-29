package app.inkpdf.ui

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.model.Item
import app.inkpdf.model.Row as MathRow
import app.inkpdf.model.Template

private val CURSOR = Color(0xFF6A3BD1)

/** The value Ans stands for on the line being written; earlier lines have none. */
internal val LocalAns = compositionLocalOf<String?> { null }

/** Ans with the number it stands for over it. */
@Composable
private fun AnsChip(value: String, size: Float, ink: Color) {
    Column(
        Modifier.padding(horizontal = 1.dp).background(ink.copy(alpha = 0.12f), RoundedCornerShape(5.dp)).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(if (value.length > 12) value.take(11) + "…" else value, size * 0.62f, ink)
        Glyph("Ans", size * 0.8f, ink)
    }
}

/** A row of the expression drawn as in a textbook, with the cursor when it is in this row. */
@Composable
internal fun MathLine(row: MathRow, cursor: MathRow?, index: Int, size: Float, ink: Color) {
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun caret() = Box(Modifier.width(2.dp).height((size * 1.1f).dp).background(CURSOR))
        if (row.isEmpty) {
            if (cursor === row) caret()
            // An empty place shows where something is wanted.
            if (row.owner != null) Box(Modifier.padding(horizontal = 1.dp).size((size * 0.55f).dp, (size * 0.75f).dp).border(1.dp, ink.copy(alpha = 0.5f)))
        }
        row.items.forEachIndexed { i, item ->
            if (cursor === row && index == i) caret()
            when (item) {
                is Item.Symbol -> {
                    val last = LocalAns.current
                    if (item.code == "Ans" && last != null) AnsChip(last, size, ink) else Glyph(item.shown, size, ink)
                }
                is Item.Box -> Shape(item, cursor, index, size, ink)
            }
        }
        if (!row.isEmpty && cursor === row && index == row.items.size) caret()
    }
}

@Composable
private fun Glyph(text: String, size: Float, ink: Color) {
    Text(text, fontSize = size.sp, lineHeight = (size * 1.15f).sp, color = ink, maxLines = 1, softWrap = false)
}

/** One line over another, as wide as the wider of the two. */
@Composable
internal fun Stacked(ink: Color, top: @Composable () -> Unit, bottom: @Composable () -> Unit) {
    Column(Modifier.width(IntrinsicSize.Max).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        top()
        Box(Modifier.fillMaxWidth().height(1.dp).background(ink))
        bottom()
    }
}

@Composable
private fun Shape(box: Item.Box, cursor: MathRow?, index: Int, size: Float, ink: Color) {
    val small = (size * 0.68f).coerceAtLeast(11f)
    @Composable
    fun place(i: Int, at: Float = size) = MathLine(box.rows[i], cursor, index, at, ink)

    /** A root sign drawn in one stroke, as tall and as wide as what is under it. */
    @Composable
    fun rooted(i: Int) {
        val sign = (size * 0.62f).dp
        Box(
            Modifier.drawBehind { radical(ink, sign.toPx(), 1.2.dp.toPx()) }
                .padding(start = sign + 1.dp, top = 5.dp, end = 4.dp, bottom = 1.dp),
        ) { place(i) }
    }

    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        when (box.kind) {
            Template.BASE -> place(0)
            Template.FRACTION -> Stacked(ink, { place(0, size * 0.85f) }, { place(1, size * 0.85f) })
            Template.MIXED -> {
                place(0)
                Stacked(ink, { place(1, small) }, { place(2, small) })
            }
            Template.ROOT -> rooted(0)
            Template.NROOT -> {
                Box(Modifier.padding(bottom = (size * 0.6f).dp)) { place(0, small) }
                rooted(1)
            }
            Template.POWER -> Box(Modifier.padding(bottom = (size * 0.75f).dp)) { place(0, small) }
            Template.LOG_BASE -> {
                Glyph("log", size, ink)
                Box(Modifier.padding(top = (size * 0.6f).dp)) { place(0, small) }
                Glyph("(", size, ink)
                place(1)
                Glyph(")", size, ink)
            }
            Template.ABS -> {
                Glyph("|", size, ink)
                place(0)
                Glyph("|", size, ink)
            }
            Template.DERIVATIVE -> {
                Stacked(ink, { Glyph("d", small, ink) }, { Glyph("dx", small, ink) })
                Glyph("(", size, ink)
                place(0)
                Glyph(") x=", size, ink)
                place(1, small)
            }
            Template.INTEGRAL -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    place(2, small)
                    Glyph("∫", size * 1.3f, ink)
                    place(1, small)
                }
                place(0)
                Glyph("dx", size, ink)
            }
            Template.SUM, Template.PRODUCT -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    place(2, small)
                    Glyph(if (box.kind == Template.SUM) "Σ" else "Π", size * 1.3f, ink)
                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph("x=", small, ink)
                        place(1, small)
                    }
                }
                Glyph("(", size, ink)
                place(0)
                Glyph(")", size, ink)
            }
            Template.RECURRING -> Box(
                Modifier.drawBehind { drawLine(ink, Offset(0f, 2f), Offset(this.size.width, 2f), 1.5f * density) }.padding(top = 3.dp),
            ) { place(0) }
            Template.LIMIT -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Glyph("lim", size, ink)
                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph("x→", small, ink)
                        place(1, small)
                    }
                }
                Glyph("(", size, ink)
                place(0)
                Glyph(")", size, ink)
            }
        }
    }
}

/** The radical: a short tick, down to the foot, up to the top, the bar, and its end turned down. */
internal fun DrawScope.radical(ink: Color, sign: Float, line: Float) {
    val half = line / 2
    val path = Path().apply {
        moveTo(half, size.height * 0.6f)
        lineTo(sign * 0.26f, size.height * 0.54f)
        lineTo(sign * 0.55f, size.height - line)
        lineTo(sign * 0.95f, half)
        lineTo(size.width - half, half)
        lineTo(size.width - half, half + line * 2.2f)
    }
    drawPath(path, ink, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
