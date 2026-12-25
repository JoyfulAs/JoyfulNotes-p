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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.PageOp
import kotlin.math.roundToInt

/** The Delete button beside whatever is being held, and the question it asks before doing it. */
@Composable
fun HeldMenu(model: AppViewModel, open: OpenBook) {
    val session = open.session
    var asking by remember(session) { mutableStateOf<Held?>(null) }
    session.held?.let { held ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current.density
            val name = if (held is Held.OfRuler) tr("Delete ruler", "حذف المسطرة") else tr("Delete page", "حذف الصفحة")
            // Above the finger, and wholly on the screen.
            val x = (held.at.x - 70 * density).coerceIn(0f, maxOf(0f, constraints.maxWidth - 160 * density))
            val y = (held.at.y - 72 * density).coerceAtLeast(8 * density)
            Surface(
                Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .clip(RoundedCornerShape(24.dp)).clickable {
                        asking = held
                        session.held = null
                    },
                RoundedCornerShape(24.dp), MaterialTheme.colorScheme.errorContainer, shadowElevation = 8.dp,
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(InkIcons.Trash, null, Modifier.padding(end = 8.dp).size(18.dp))
                    Text(name)
                }
            }
        }
    }
    when (val held = asking) {
        null -> Unit
        is Held.OfRuler -> AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(tr("Delete the ruler?", "حذف المسطرة؟")) },
            text = { Text(tr("You can add a new one from the menu.", "يمكنك إضافة مسطرة جديدة من القائمة.")) },
            confirmButton = {
                TextButton({
                    asking = null
                    session.rulerOn = false
                    session.ruler = null
                }) { Text(tr("Delete", "حذف")) }
            },
            dismissButton = { TextButton({ asking = null }) { Text(tr("Cancel", "إلغاء")) } },
        )
        is Held.OfPage -> ConfirmDeletePage(held.page, { asking = null }) { model.editPages(PageOp.Delete(held.page)) }
    }
}

@Composable
fun ConfirmDeletePage(page: Int, dismiss: () -> Unit, delete: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Delete added page ${page + 1}?", "حذف الصفحة المضافة ${page + 1}؟")) },
        text = { Text(tr("The page and what you wrote on it will be removed. This cannot be undone.", "ستُحذف الصفحة وما كتبته عليها، ولا يمكن التراجع.")) },
        confirmButton = {
            TextButton({
                dismiss()
                delete()
            }) { Text(tr("Delete page", "حذف الصفحة")) }
        },
        dismissButton = { TextButton(dismiss) { Text(tr("Cancel", "إلغاء")) } },
    )
}
