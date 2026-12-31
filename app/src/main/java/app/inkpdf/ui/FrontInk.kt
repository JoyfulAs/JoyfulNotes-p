package app.inkpdf.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Build
import android.util.Log
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.graphics.lowlatency.CanvasFrontBufferedRenderer
import app.inkpdf.model.Stroke
import app.inkpdf.render.Painter

/** The newest piece of the line being drawn and where its page is on screen. */
class Segment(
    val stroke: Stroke, val pageWidth: Float, val pageHeight: Float, val left: Float, val top: Float,
    val night: Boolean = false,
)

/**
 * Draws the tip of a pen line straight into the buffer the screen is showing, ahead of the normal
 * frame. It is only a preview on a see-through layer; the page itself keeps the real line.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class FrontInk(private val view: SurfaceView) {
    private var said = false

    private val renderer = CanvasFrontBufferedRenderer(
        view,
        object : CanvasFrontBufferedRenderer.Callback<Segment> {
            override fun onDrawFrontBufferedLayer(canvas: Canvas, bufferWidth: Int, bufferHeight: Int, param: Segment) {
                if (!said) {
                    said = true
                    Log.i("JoyfulNotes", "front buffer drew")
                }
                canvas.save()
                canvas.clipRect(param.left, param.top, param.left + param.pageWidth, param.top + param.pageHeight)
                canvas.translate(param.left, param.top)
                if (param.night) canvas.saveLayer(null, nightAndroidPaint)
                Painter.stroke(canvas, param.stroke, param.pageWidth, cache = false)
                if (param.night) canvas.restore()
                canvas.restore()
            }

            override fun onDrawMultiBufferedLayer(
                canvas: Canvas,
                bufferWidth: Int,
                bufferHeight: Int,
                params: Collection<Segment>,
            ) {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            }
        },
    )

    private val wipe = Runnable { if (renderer.isValid()) renderer.commit() }

    /** A new line: whatever is left of the last one goes first. */
    fun begin() {
        if (view.removeCallbacks(wipe)) wipe.run()
    }

    fun draw(segment: Segment) {
        if (renderer.isValid()) renderer.renderFrontBufferedLayer(segment)
    }

    /** The line has ended; keep the preview until the page has drawn it. */
    fun finish() {
        view.removeCallbacks(wipe)
        view.postDelayed(wipe, 64)
    }

    fun release() {
        view.removeCallbacks(wipe)
        renderer.release(true)
    }
}

private fun surface(context: Context, session: Session) = SurfaceView(context).apply {
    setZOrderOnTop(true)
    holder.setFormat(PixelFormat.TRANSLUCENT)
    if (Build.VERSION.SDK_INT >= 29) session.front = runCatching { FrontInk(this) }.getOrNull()
}

/** The see-through layer the preview is drawn on. */
@Composable
fun FrontLayer(session: Session) {
    AndroidView(
        factory = { surface(it, session) },
        modifier = Modifier.fillMaxSize(),
        onRelease = {
            if (Build.VERSION.SDK_INT >= 29) session.front?.release()
            session.front = null
        },
    )
}
