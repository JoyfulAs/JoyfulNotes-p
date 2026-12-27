package app.inkpdf.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The gestures nothing on screen shows. Each is explained once, when it first becomes useful. */
enum class Hint(val english: String, val arabic: String) {
    UNDO("Tap with two fingers to undo, with three to redo.", "انقر بإصبعين للتراجع، وبثلاثة للإعادة."),
    SNAP("Hold still at the end of a line or shape to straighten it.", "أبقِ القلم ثابتًا في نهاية الخط أو الشكل لتسويته."),
    PEN_BUTTON("Hold the button on your pen to erase.", "اضغط زر القلم باستمرار للمسح."),
    COLOUR("Hold a colour on the bar to change it.", "اضغط مطولًا على لون في الشريط لتغييره."),
}

@Composable
fun HintCard(hint: Hint, modifier: Modifier, close: () -> Unit) {
    LaunchedEffect(hint) {
        delay(8_000)
        close()
    }
    Surface(
        modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp).semantics { liveRegion = LiveRegionMode.Polite },
        RoundedCornerShape(16.dp), MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(hint.english, hint.arabic), Modifier.weight(1f, false).padding(vertical = 10.dp), fontSize = 14.sp)
            TextButton(close) { Text(tr("Got it", "حسنًا"), color = MaterialTheme.colorScheme.inversePrimary) }
        }
    }
}
