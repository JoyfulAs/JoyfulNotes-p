package app.inkpdf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.model.clock
import app.inkpdf.model.recentMinutes
import app.inkpdf.model.streak
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The last two weeks of reading, and a timer for one sitting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudySheet(model: AppViewModel, close: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val today = model.today()
    val minutes = recentMinutes(model.studySeconds, today)
    val most = maxOf(minutes.maxOrNull() ?: 0, 1)
    var picked by remember { mutableIntStateOf(minutes.lastIndex) }
    val locale = if (LocalArabic.current) Locale("ar") else Locale.ENGLISH
    val format = DateTimeFormatter.ofPattern("d MMM", locale)
    fun date(index: Int) = LocalDate.ofEpochDay(today - (minutes.lastIndex - index)).format(format)

    ModalBottomSheet(onDismissRequest = close) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(tr("Study log", "سجل المذاكرة"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            val days = streak(model.studySeconds, today)
            val total = minutes.sum()
            Text(
                tr(
                    "$total minutes in the last 14 days. Streak: $days.",
                    "$total دقيقة في آخر 14 يوماً. الأيام المتتالية: $days.",
                ),
                color = colors.onSurfaceVariant,
            )
            // Each column is the whole touch target; the bar inside it shows the minutes.
            Row(Modifier.fillMaxWidth().height(120.dp), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
                minutes.forEachIndexed { i, value ->
                    val label = date(i) + tr(": $value minutes", ": $value دقيقة")
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable { picked = i }.semantics {
                            contentDescription = label
                            selected = picked == i
                        },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height((4 + 116 * value / most).dp).clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        picked == i -> colors.primary
                                        value > 0 -> colors.primary.copy(alpha = 0.45f)
                                        else -> colors.outlineVariant
                                    }
                                )
                        )
                    }
                }
            }
            val pages = model.studyPages[today - (minutes.lastIndex - picked)] ?: 0
            Text(
                date(picked) + tr(": ${minutes[picked]} min, $pages ${if (pages == 1) "page" else "pages"}", ": ${minutes[picked]} دقيقة، $pages صفحة"),
                fontWeight = FontWeight.SemiBold,
            )
            Text(tr("Focus timer", "مؤقت التركيز"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            val left = model.focusLeft
            if (left == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 25, 45).forEach { length ->
                        OutlinedButton(onClick = { model.startFocus(length) }, Modifier.weight(1f)) {
                            Text(tr("$length min", "$length دقيقة"), maxLines = 1)
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        clock(left), Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                    )
                    Button(onClick = { model.stopFocus() }) { Text(tr("Stop timer", "إيقاف المؤقت")) }
                }
            }
            Text(
                if (model.focusDone) tr("Focus time is up. Take a short break.", "انتهى وقت التركيز. خذ استراحة قصيرة.")
                else tr("The end is announced inside the app.", "يظهر التنبيه بانتهاء الوقت داخل التطبيق."),
                fontSize = 13.sp, color = colors.onSurfaceVariant,
            )
        }
    }
}
