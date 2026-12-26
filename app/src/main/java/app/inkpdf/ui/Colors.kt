package app.inkpdf.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun colorList(saved: String): List<Int> = saved.split(",").mapNotNull { it.toIntOrNull() }

fun rgb(color: Int) = Color(0xFF000000.toInt() or color)

private val RAINBOW = listOf(
    Color(0xFFFE2C55), Color(0xFFFFD60A), Color(0xFF34C759), Color(0xFF25F4EE), Color(0xFF7C5CFF), Color(0xFFFE2C55),
)

/** One round colour; the chosen one has a ring around it. */
@Composable
fun Dot(color: Int, on: Boolean, label: String, click: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .border(2.dp, if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clickable(onClick = click).padding(if (on) 6.dp else 3.dp)
            .background(rgb(color), CircleShape)
            .semantics { contentDescription = label }
    )
}

/**
 * The ready colours, the ones you added, and a rainbow button to add more. Only your own colours
 * have a cross to remove them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Swatches(
    colors: List<Int>,
    saved: String,
    store: (String) -> Unit,
    selected: Int,
    pick: (Int) -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    val mine = colorList(saved).filterNot { it in colors }
    val name = tr("Color ", "اللون ")
    val remove = tr("Delete color ", "حذف اللون ")

    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEach { c -> Dot(c, c == selected, name + Integer.toHexString(c)) { pick(c) } }
        mine.forEach { c ->
            Box {
                Dot(c, c == selected, name + Integer.toHexString(c)) { pick(c) }
                Box(
                    Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface)
                        .clickable {
                            store((mine - c).joinToString(","))
                            if (selected == c) pick(colors.first())
                        }
                        .semantics { contentDescription = remove + Integer.toHexString(c) },
                    contentAlignment = Alignment.Center,
                ) { Icon(InkIcons.Close, null, Modifier.size(12.dp), MaterialTheme.colorScheme.surface) }
            }
        }
        val add = tr("Add a new color", "إضافة لون جديد")
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Brush.sweepGradient(RAINBOW))
                .clickable { adding = true }.semantics { contentDescription = add }
        )
    }

    if (adding) {
        AddColor(selected, { adding = false }) { c ->
            if (c !in colors) store((mine - c + c).takeLast(24).joinToString(","))
            pick(c)
            adding = false
        }
    }
}

/** Any colour at all: slide along the rainbow, then pick how light or strong. */
@Composable
fun AddColor(start: Int, dismiss: () -> Unit, title: String? = null, button: String? = null, add: (Int) -> Unit) {
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(0xFF000000.toInt() or start, it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var strength by remember { mutableFloatStateOf(first[1]) }
    var light by remember { mutableFloatStateOf(first[2]) }
    val chosen = android.graphics.Color.HSVToColor(floatArrayOf(hue, strength, light)) and 0xFFFFFF
    val field = tr("Shade", "درجة اللون")
    val bar = tr("Rainbow", "ألوان الطيف")

    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(onClick = { add(chosen) }) { Text(button ?: tr("Add this color", "إضافة هذا اللون")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "إلغاء")) } },
        title = { Text(title ?: tr("New color", "لون جديد")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(rgb(chosen)))
                Touchable(Modifier.fillMaxWidth().height(160.dp).semantics { contentDescription = field }, { x, y ->
                    strength = x
                    light = 1f - y
                }) {
                    val pure = rgb(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)) and 0xFFFFFF)
                    drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val at = Offset(strength * size.width, (1f - light) * size.height)
                    drawCircle(Color.Black, 11.dp.toPx(), at, style = Stroke(4.dp.toPx()))
                    drawCircle(Color.White, 11.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                }
                Touchable(Modifier.fillMaxWidth().height(32.dp).semantics { contentDescription = bar }, { x, _ ->
                    hue = x * 360f
                    if (strength < 0.15f) strength = 0.8f
                    if (light < 0.15f) light = 1f
                }) {
                    drawRect(Brush.horizontalGradient(RAINBOW_ORDER))
                    val x = hue / 360f * size.width
                    drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), 6.dp.toPx())
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
                }
            }
        },
    )
}

private val RAINBOW_ORDER = List(7) { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }

/** A canvas that reports where it is touched, as fractions of its size. */
@Composable
private fun Touchable(
    modifier: Modifier,
    touched: (Float, Float) -> Unit,
    draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) {
    val latest by rememberUpdatedState(touched)
    Canvas(
        modifier.clip(RoundedCornerShape(10.dp)).pointerInput(Unit) {
            awaitEachGesture {
                var change = awaitFirstDown()
                while (change.pressed) {
                    latest(
                        (change.position.x / size.width).coerceIn(0f, 1f),
                        (change.position.y / size.height).coerceIn(0f, 1f),
                    )
                    change.consume()
                    change = awaitPointerEvent().changes.first()
                }
            }
        },
        draw,
    )
}
