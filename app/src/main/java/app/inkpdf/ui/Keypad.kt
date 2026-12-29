package app.inkpdf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** A number pad for going to a page, so the keyboard stays away. */
@Composable
fun PageKeypad(pages: Int, current: Int, dismiss: () -> Unit, go: (Int) -> Unit) {
    var typed by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val chosen = typed.toIntOrNull()
    val valid = chosen != null && chosen in 1..pages

    Dialog(onDismissRequest = dismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.background) {
            Column(Modifier.width(264.dp).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr("Go to page", "اذهب إلى صفحة"), Modifier.weight(1f).padding(start = 8.dp),
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = dismiss) { Icon(InkIcons.Close, tr("Close", "إغلاق")) }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    Arrangement.Center, Alignment.Bottom,
                ) {
                    Text(
                        typed.ifEmpty { (current + 1).toString() }, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        color = when {
                            typed.isEmpty() -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                            valid -> colors.onSurface
                            else -> colors.error
                        },
                    )
                    Text(" / $pages", Modifier.padding(bottom = 6.dp), fontSize = 16.sp, color = colors.onSurfaceVariant)
                }
                // Numbers read the same way round in both languages.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("back", "0", "go"))
                            .forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { key ->
                                        val label = when (key) {
                                            "back" -> tr("Erase digit", "مسح رقم")
                                            "go" -> tr("Go", "اذهب")
                                            else -> tr("Key ", "زر ") + key
                                        }
                                        val enabled = when (key) {
                                            "go" -> valid
                                            "back" -> typed.isNotEmpty()
                                            else -> true
                                        }
                                        Box(
                                            Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (key == "go") colors.primary.copy(alpha = if (valid) 1f else 0.3f)
                                                    else colors.surfaceVariant
                                                )
                                                .clickable(enabled) {
                                                    when (key) {
                                                        "go" -> go(chosen!! - 1)
                                                        "back" -> typed = typed.dropLast(1)
                                                        else -> if (typed.length < 5) typed = (typed + key).trimStart('0')
                                                    }
                                                }
                                                .semantics { contentDescription = label },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when (key) {
                                                "back" -> Icon(LocalDeleteIcon.current, null)
                                                "go" -> Icon(InkIcons.Check, null, tint = Color.White)
                                                else -> Text(key, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                    }
                }
            }
        }
    }
}
