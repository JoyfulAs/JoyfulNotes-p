package app.inkpdf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook

/** The books being worked on, when tabs are switched on. Shown once there are two. */
@Composable
fun TabStrip(model: AppViewModel, open: OpenBook) {
    if (!model.settings.multiTabs) return
    val tabs = model.tabs()
    if (tabs.size < 2) return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        tabs.forEach { book ->
            val on = book.id == open.book.id
            Row(
                Modifier.height(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) colors.primary.copy(alpha = 0.18f) else colors.surfaceVariant)
                    .clickable(role = Role.Tab) { if (!on) model.openTab(book) }.semantics { selected = on },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    book.name.removeSuffix(".pdf"), Modifier.padding(start = 12.dp).widthIn(max = 140.dp),
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                )
                IconButton(onClick = { model.closeTab(book) }, Modifier.size(40.dp)) {
                    Icon(InkIcons.Close, tr("Close tab", "إغلاق التبويب"), Modifier.size(14.dp), colors.onSurfaceVariant)
                }
            }
        }
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { model.close() }, contentAlignment = Alignment.Center) {
            Icon(InkIcons.Add, tr("Open another book", "فتح كتاب آخر"), Modifier.size(20.dp), colors.onSurfaceVariant)
        }
    }
}
