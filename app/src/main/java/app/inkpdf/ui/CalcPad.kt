package app.inkpdf.ui

import androidx.compose.ui.text.font.FontWeight
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Written whole by one key, and taken back whole. */
private val WORDS = listOf("sqrt(", "√(", "sin(", "cos(", "tan(", "abs(", "log(", "ln(")

private val ARTS = mapOf("^" to "power", "^2" to "square", "√" to "root", "|x|" to "abs", "⌫" to "delete", "◀" to "left", "▶" to "right", "✓" to "check")

/** Which box the calculator's own keys are writing into, and where in it. */
internal class Typist {
    var chosen by mutableStateOf<String?>(null)
    var cursor by mutableStateOf(0)
    /** A box just picked, holding a ready value that the first digit replaces. */
    var fresh = false

    fun pick(name: String, text: String, replace: Boolean = false) {
        chosen = name
        cursor = text.length
        fresh = replace
    }

    /** What a key makes of [text]. */
    fun press(key: String, text: String): String {
        val at = cursor.coerceIn(0, text.length)
        val replacing = fresh
        fresh = false
        return when (key) {
            "AC" -> "".also { cursor = 0 }
            "⌫" -> {
                val before = text.substring(0, at)
                val word = WORDS.firstOrNull { before.endsWith(it) }?.length ?: 1
                val kept = before.dropLast(word)
                cursor = kept.length
                kept + text.substring(at)
            }
            "◀" -> {
                val before = text.substring(0, at)
                cursor = at - (WORDS.firstOrNull { before.endsWith(it) }?.length ?: if (at > 0) 1 else 0)
                text
            }
            "▶" -> {
                val after = text.substring(at)
                cursor = at + (WORDS.firstOrNull { after.startsWith(it) }?.length ?: if (after.isEmpty()) 0 else 1)
                text
            }
            else -> if (replacing && (key.first().isDigit() || key == ".")) {
                cursor = key.length
                key
            } else {
                cursor = at + key.length
                text.substring(0, at) + key + text.substring(at)
            }
        }
    }
}

/** A box the calculator's keys write into, so the phone's keyboard stays away. */
@Composable
internal fun KeyField(
    typist: Typist, name: String, label: String, value: String, modifier: Modifier = Modifier,
    wrong: Boolean = false, replace: Boolean = false, lines: Int = 1,
) {
    val colors = MaterialTheme.colorScheme
    val on = typist.chosen == name
    val edge = when { wrong -> colors.error; on -> colors.primary; else -> colors.outline }
    val at = typist.cursor.coerceIn(0, value.length)
    val across = rememberScrollState()
    LaunchedEffect(value, across.maxValue) { if (on && at == value.length) across.scrollTo(across.maxValue) }
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).border(if (on) 2.dp else 1.dp, edge, RoundedCornerShape(10.dp))
            .clickable { typist.pick(name, value, replace) }
            .semantics { contentDescription = label }
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 11.sp, color = if (on) colors.primary else colors.onSurfaceVariant, maxLines = 1)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                if (on) value.substring(0, at) + "|" + value.substring(at) else value,
                // A list of values wraps onto more lines; anything else slides sideways.
                if (lines == 1) Modifier.fillMaxWidth().horizontalScroll(across) else Modifier.fillMaxWidth(),
                fontSize = 17.sp, maxLines = lines, softWrap = lines > 1,
            )
        }
    }
}

/** The calculator's keys under a page that asks for numbers. [done] puts them away. */
@Composable
internal fun MiniKeys(rows: List<List<String>>, height: Dp, press: (String) -> Unit) {
    val view = LocalView.current
    val density = LocalDensity.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth().height(height)) {
                    row.forEach { key ->
                        val face = when {
                            key == "AC" || key == "⌫" -> CLEAR
                            key == "✓" -> MaterialTheme.colorScheme.primary
                            key.length == 1 && (key[0].isDigit() || key in ".+−×÷") -> DIGIT
                            else -> KEY
                        }
                        val name = when (key) {
                            "⌫" -> tr("Erase", "مسح")
                            "✓" -> tr("Put the keys away", "إخفاء الأزرار")
                            "◀" -> tr("Cursor left", "المؤشر يساراً")
                            "▶" -> tr("Cursor right", "المؤشر يميناً")
                            else -> "Pad $key"
                        }
                        Box(
                            Modifier.weight(1f).height(height).padding(2.5.dp).clip(RoundedCornerShape(11.dp)).background(face)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    press(key)
                                }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            val letters = with(density) { (height * 0.4f).coerceIn(9.dp, 18.dp).toSp() }
                            // Keys that write a shape show it, as the calculator's own do.
                            val art = ARTS[key]
                            if (art != null) Box(Modifier.clearAndSetSemantics {}) { KeyArt(art, Color.White, (height / 36.dp).coerceIn(0.65f, 1.1f)) }
                            else Text(key, fontSize = letters, color = Color.White, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private val NUMBER_KEYS = listOf(
    listOf("7", "8", "9", "÷", "⌫", "AC"),
    listOf("4", "5", "6", "×", "(", ")"),
    listOf("1", "2", "3", "−", "√", "^"),
    listOf("0", ".", "+", "◀", "▶", "✓"),
)

/** Lists of values need the comma that keeps them apart. */
internal val LIST_KEYS = NUMBER_KEYS.map { row -> row.map { if (it == "^") "," else it } }

/** A page whose boxes are all filled with the calculator's own keys, which wait under it. */
@Composable
internal fun Keyed(
    typist: Typist, read: (String) -> String, write: (String, String) -> Unit,
    keys: List<List<String>> = NUMBER_KEYS, content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = (maxHeight * 0.48f / keys.size).coerceIn(24.dp, 42.dp)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { content() }
            typist.chosen?.let { name ->
                MiniKeys(keys, height) { key ->
                    if (key == "✓") typist.chosen = null
                    else write(name, typist.press(if (key == "√") "√(" else key, read(name)))
                }
            }
        }
    }
}
