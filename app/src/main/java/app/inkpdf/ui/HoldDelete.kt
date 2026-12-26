package app.inkpdf.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.PageOp
import kotlin.math.roundToInt

/**
 * The Delete button beside whatever is being held. The first tap turns it into "Confirm?" with a line
 * under it saying what will go; the second tap does it. Touching the page instead calls it off.
 */
@Composable
fun HeldMenu(model: AppViewModel, open: OpenBook) {
    val session = open.session
    val held = session.held ?: return
    key(held) {
        var armed by remember { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current.density
            val name = if (held is Held.OfRuler) tr("Delete ruler", "حذف المسطرة") else tr("Delete page", "حذف الصفحة")
            val wide = 230
            // Above the finger, and wholly on the screen.
            val x = (held.at.x - wide / 2 * density).coerceIn(0f, maxOf(0f, constraints.maxWidth - wide * density))
            val y = (held.at.y - 84 * density).coerceAtLeast(8 * density)
            Column(
                Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .width(wide.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                val colors = MaterialTheme.colorScheme
                Surface(
                    Modifier.clip(RoundedCornerShape(24.dp)).clickable {
                        if (!armed) armed = true
                        else {
                            session.held = null
                            when (held) {
                                is Held.OfRuler -> {
                                    session.rulerOn = false
                                    session.ruler = null
                                }
                                is Held.OfPage -> model.editPages(PageOp.Delete(held.page))
                            }
                        }
                    },
                    RoundedCornerShape(24.dp), if (armed) colors.error else colors.errorContainer,
                    contentColor = if (armed) colors.onError else colors.onErrorContainer,
                    shadowElevation = 8.dp,
                ) {
                    Row(Modifier.heightIn(min = 46.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(InkIcons.Trash, null, Modifier.padding(end = 8.dp).size(18.dp))
                        Text(if (armed) tr("Confirm?", "تأكيد؟") else name, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (armed) Explain(
                    if (held is Held.OfRuler) rulerGoes() else pageGoes((held as Held.OfPage).page),
                )
            }
        }
    }
}

@Composable
private fun rulerGoes() = tr(
    "The ruler goes. You can add a new one from the menu.",
    "ستُزال المسطرة. يمكنك إضافة مسطرة جديدة من القائمة.",
)

@Composable
internal fun pageGoes(page: Int) = tr(
    "Added page ${page + 1} and what you wrote on it will be removed. This cannot be undone.",
    "ستُحذف الصفحة المضافة ${page + 1} وما كتبته عليها، ولا يمكن التراجع.",
)

/** A short explanation that sits under the button it belongs to. */
@Composable
internal fun Explain(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier.widthIn(max = 320.dp), RoundedCornerShape(12.dp), MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 4.dp,
    ) {
        Text(
            text, Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
        )
    }
}
