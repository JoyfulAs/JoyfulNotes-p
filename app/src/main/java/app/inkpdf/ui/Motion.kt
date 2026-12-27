package app.inkpdf.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Fast start, soft landing. Compose already follows the phone's "remove animations" setting. */
val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Fades the far edge while there is more to scroll to, so a cut-off row is not taken for the end. */
fun Modifier.fadeEnd(state: ScrollState, sideways: Boolean): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        if (!state.canScrollForward) return@drawWithContent
        val fade = 28.dp.toPx()
        val solid = Color.Black
        val clear = Color.Transparent
        val brush = when {
            !sideways -> Brush.verticalGradient(listOf(solid, clear), size.height - fade, size.height)
            layoutDirection == LayoutDirection.Rtl -> Brush.horizontalGradient(listOf(clear, solid), 0f, fade)
            else -> Brush.horizontalGradient(listOf(solid, clear), size.width - fade, size.width)
        }
        drawRect(brush, blendMode = BlendMode.DstIn)
    }

/** Shrinks a little while held, so a press is felt before anything happens. */
@Composable
fun Modifier.pressScale(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120, easing = EaseOut), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
