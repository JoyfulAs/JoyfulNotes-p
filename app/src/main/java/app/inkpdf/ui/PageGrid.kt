package app.inkpdf.ui

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import app.inkpdf.model.PageMarks
import app.inkpdf.render.Painter

/** Four pages to a row on a phone; wider screens fit more. */
@Composable
fun pageColumns(): GridCells.Fixed = GridCells.Fixed(maxOf(4, LocalConfiguration.current.screenWidthDp / 150))

/** Draws what was written on a page over its small picture. */
fun Modifier.withMarks(marks: () -> PageMarks?) = drawWithContent {
    drawContent()
    val found = marks()
    if (found != null && !found.isEmpty) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.save()
            canvas.nativeCanvas.clipRect(0f, 0f, size.width, size.height)
            Painter.marks(canvas.nativeCanvas, found, size.width)
            canvas.nativeCanvas.restore()
        }
    }
}
