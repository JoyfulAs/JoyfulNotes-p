package app.inkpdf.ui

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import app.inkpdf.model.PageMarks
import app.inkpdf.render.Painter

/** Four pages to a row, on phones and tablets alike. */
fun pageColumns(): GridCells.Fixed = GridCells.Fixed(4)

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
