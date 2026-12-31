package app.inkpdf.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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

private val Bright = Brush.linearGradient(listOf(Color(0xFF00E676), Color(0xFF64FFDA), Color(0xFFFFEE58)))
private val Deep = Color(0xFF00291A)

/**
 * A large, bright card that drops in from the top: a file has been saved. Dark words on a light, loud
 * colour, so it stands out on every theme. A tap puts it away.
 */
@Composable
fun SavedPop(done: Done?, modifier: Modifier = Modifier, dismiss: () -> Unit) {
    // Kept while it leaves, so the words do not vanish before the card does.
    var last by remember { mutableStateOf<Done?>(null) }
    if (done != null) last = done
    val tick = remember { Animatable(1f) }
    LaunchedEffect(done) {
        if (done != null) {
            // The check lands just after the card does.
            tick.snapTo(0.4f)
            delay(120)
            tick.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
            delay(3800)
            dismiss()
        }
    }
    AnimatedVisibility(
        done != null, modifier,
        enter = slideInVertically(spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)) { -it } +
            fadeIn(tween(160)),
        exit = slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(160)),
    ) {
        val said = last ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(24.dp)
        Row(
            Modifier.padding(16.dp).widthIn(min = 300.dp, max = 460.dp).shadow(20.dp, shape).clip(shape)
                .background(Bright).border(3.dp, Color.White, shape).clickable { dismiss() }
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).graphicsLayer { scaleX = tick.value; scaleY = tick.value }
                    .clip(CircleShape).background(Deep),
                Alignment.Center,
            ) { Icon(InkIcons.Check, null, Modifier.size(32.dp), tint = Color(0xFF69F0AE)) }
            Column {
                Text(tr(said.title.first, said.title.second), color = Deep, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                if (said.detail.isNotEmpty()) Text(
                    said.detail, color = Deep, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
