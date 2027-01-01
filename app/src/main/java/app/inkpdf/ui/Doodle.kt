package app.inkpdf.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.inkpdf.model.doodle
import kotlin.math.min

/** The signature, in the order it is written. */
private val SIGNATURE = listOf(
    "M80 345C150 315 245 275 336 247", // J bar
    "M235 300C248 335 259 372 258 407C255 458 228 505 192 517C167 525 150 503 151 473C152 425 192 384 243 379C278 376 296 405 323 422C345 437 374 433 398 394", // J
    "M398 394C413 372 422 345 423 322C419 304 403 298 395 312C385 330 383 358 397 366C410 373 428 370 443 368", // o
    "M636 263C600 268 562 282 541 310C524 333 524 351 542 351C562 351 576 334 573 310C569 272 548 243 548 207C548 172 561 149 590 149C614 149 615 162 607 188", // f
    "M668 238C690 232 702 202 707 180C711 157 713 146 713 149C715 185 701 222 702 265C701 302 713 320 740 320C765 320 783 307 798 286", // l
    "M636 263C643 270 627 300 634 316C644 336 660 320 668 292C673 274 672 252 668 238", // u
    "M443 368C474 357 498 330 500 268C496 297 522 342 531 397C541 448 520 470 482 489C462 498 458 477 466 462C476 444 490 426 505 410", // y
)

// The room the whole signature takes, in its own units.
private const val LEFT = 68f
private const val TOP = 135f
private const val WIDE = 744f
private const val TALL = 394f

/** What the days in a row have written so far. It sits against the number it belongs to. */
@Composable
fun StreakDoodle(days: Int, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val strokes = remember { SIGNATURE.map { PathParser().parsePathString(it).toPath() } }
    val written = remember(days) {
        val measure = PathMeasure()
        val lengths = strokes.map { measure.setPath(it, false); measure.length }
        var left = lengths.sum() * doodle(days)
        // Whole strokes in writing order, then as much of the next as the days allow.
        strokes.indices.mapNotNull { i ->
            if (left <= 0f) return@mapNotNull null
            val part = Path()
            measure.setPath(strokes[i], false)
            measure.getSegment(0f, minOf(left, lengths[i]), part, true)
            left -= lengths[i]
            part
        }
    }
    Canvas(modifier) {
        val fit = min(size.width / WIDE, size.height / TALL)
        if (fit <= 0f) return@Canvas
        val x = if (mirrored) 0f else size.width - WIDE * fit
        val y = (size.height - TALL * fit) / 2
        withTransform({
            translate(x - LEFT * fit, y - TOP * fit)
            scale(fit, fit, Offset.Zero)
        }) {
            val pen = Stroke(1.8.dp.toPx() / fit, cap = StrokeCap.Round, join = StrokeJoin.Round)
            written.forEach { drawPath(it, ink, style = pen) }
        }
    }
}
