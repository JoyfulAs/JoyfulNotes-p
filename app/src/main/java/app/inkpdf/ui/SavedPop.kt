package app.inkpdf.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.Done
import kotlinx.coroutines.delay

private val Bright = Brush.linearGradient(listOf(Color(0xFF00A152), Color(0xFF00875F)))

/** A large green card near the top, clear of where you write: something has been saved. A tap puts it away. */
@Composable
fun SavedPop(done: Done?, modifier: Modifier = Modifier, dismiss: () -> Unit) {
    // Kept while it leaves, so the words do not vanish before the card does.
    var last by remember { mutableStateOf<Done?>(null) }
    if (done != null) last = done
    LaunchedEffect(done) {
        if (done != null) {
            delay(3200)
            dismiss()
        }
    }
    AnimatedVisibility(
        done != null, modifier,
        enter = scaleIn(tween(220, easing = EaseOut), initialScale = 0.9f) + fadeIn(tween(160)),
        exit = scaleOut(tween(150), targetScale = 0.95f) + fadeOut(tween(150)),
    ) {
        val said = last ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(24.dp)
        Row(
            Modifier.padding(16.dp).widthIn(min = 260.dp, max = 420.dp).shadow(16.dp, shape).clip(shape)
                .background(Bright).clickable { dismiss() }.padding(horizontal = 20.dp, vertical = 18.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White), Alignment.Center) {
                Icon(InkIcons.Check, null, Modifier.size(28.dp), tint = Color(0xFF00875F))
            }
            Column {
                Text(tr(said.title.first, said.title.second), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (said.detail.isNotEmpty()) Text(
                    said.detail, color = Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
