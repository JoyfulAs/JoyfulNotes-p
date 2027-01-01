package app.inkpdf.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook

/** Puts [colour] among the colours of the pen or highlighter and takes that tool up with it. */
private fun keepColour(settings: Settings, tool: Tool, colour: Int) {
    // Kept as a choice for the pen and the highlighter alike, first on each bar so a short bar shows it.
    for (each in listOf(Tool.PEN, Tool.HIGHLIGHT)) {
        val pen = each == Tool.PEN
        val presets = if (pen) PEN_COLORS else HIGHLIGHT_COLORS
        val own = colorList(if (pen) settings.customPen else settings.customHighlight)
        if (colour !in presets && colour !in own) {
            val next = (own + colour).takeLast(24).joinToString(",")
            if (pen) settings.customPen = next else settings.customHighlight = next
        }
        val bar = barFor(settings, each)
        bar.showColors((listOf(colour) + (bar.colors - colour)).take(maxOf(6, bar.colors.size)))
    }
    barFor(settings, tool).pickColor(colour)
    settings.tool = tool
}

/**
 * The colour picker: touch the page, slide to the colour wanted, lift, and keep it for the pen or
 * the highlighter.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.Eyedropper(model: AppViewModel, open: OpenBook) {
    val session = open.session
    if (!session.picking) return
    val finger = session.pickAt
    val picked = session.picked
    if (finger != null && picked != null) Canvas(Modifier.fillMaxSize()) {
        // A ring of the colour above the finger, where the finger does not hide it.
        val centre = Offset(finger.x, finger.y - 72.dp.toPx())
        drawCircle(rgb(picked), 30.dp.toPx(), centre)
        drawCircle(Color.White, 31.dp.toPx(), centre, style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black, 33.dp.toPx(), centre, style = Stroke(1.dp.toPx()))
        drawCircle(Color.Black, 6.dp.toPx(), finger, style = Stroke(1.5.dp.toPx()))
    }
    Surface(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 12.dp).padding(bottom = if (model.settings.floatingBar && barPlace(model.settings) == "BOTTOM") FLOATING_ROOM else 0.dp),
        RoundedCornerShape(20.dp), MaterialTheme.colorScheme.background, shadowElevation = 12.dp,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).width(IntrinsicSize.Max).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            val ready = picked != null && finger == null
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ready) Box(
                    Modifier.size(40.dp).background(rgb(picked!!), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Text(
                    if (ready) "#" + Integer.toHexString(picked!!).padStart(6, '0').uppercase()
                    else tr("Touch a colour on the page", "المس لوناً على الصفحة"),
                    Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                )
                IconButton({ session.picking = false }) { Icon(InkIcons.Close, tr("Cancel", "إلغاء"), Modifier.size(20.dp)) }
            }
            if (ready) Text(
                tr("It joins the pen and the highlighter colors.", "يضاف إلى ألوان القلم والتظليل."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (ready) FlowRow(Modifier.padding(end = 10.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Tool.PEN to tr("Use as pen", "استخدمه للقلم"), Tool.HIGHLIGHT to tr("Use as highlighter", "استخدمه للتظليل")).forEach { (tool, name) ->
                    FilledTonalButton(
                        {
                            keepColour(model.settings, tool, picked!!)
                            session.picking = false
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) { Text(name, fontSize = 13.sp, maxLines = 1) }
                }
            }
        }
    }
}
