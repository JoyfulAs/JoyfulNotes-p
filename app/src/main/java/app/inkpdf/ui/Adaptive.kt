package app.inkpdf.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Widest a page of forms or file rows gets. On a tablet the rest is calm margin, not stretched rows. */
val READABLE_WIDTH = 720.dp

/** Widest a page of tiles or cards gets. */
val BROWSE_WIDTH = 960.dp

/** Widest the pages pop-ups get on a tablet. */
val PAGES_WIDTH = 840.dp

/**
 * Keeps [content] no wider than [maxWidth] and centres it. On a phone nothing changes, because the
 * screen is already narrower; on a tablet the page stops stretching edge to edge.
 */
@Composable
fun Centered(maxWidth: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidth).fillMaxSize(), content = content)
    }
}
