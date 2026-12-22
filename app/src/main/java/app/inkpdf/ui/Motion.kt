package app.inkpdf.ui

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
