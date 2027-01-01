package app.inkpdf.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import app.inkpdf.model.Area
import app.inkpdf.model.Box
import app.inkpdf.model.clampAxis
import app.inkpdf.model.layoutPages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

const val MAX_ZOOM = 8f
const val BACK = "back"
private const val MAX_TYPING_ZOOM = 2.5f

/** The camera over the laid-out pages: screen = world * scale + (x, y). */
class ViewerState(private val scope: CoroutineScope, startPage: Int) {
    var boxes by mutableStateOf(emptyList<Box>())
        private set
    var size by mutableStateOf(IntSize.Zero)
        private set
    var scale by mutableFloatStateOf(1f)
        private set
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set
    var current by mutableIntStateOf(startPage)
        private set
    /** Pixels at the foot of the view that a floating bar lies over; the last lines can be lifted above it. */
    var under = 0f

    var swipe = false
        private set
    var spread by mutableStateOf(false) // read by the page bar, which names both pages
        private set

    /** Pages shown side by side: 1 or 2. */
    val step get() = if (spread) 2 else 1

    /** Where the last long jump came from, offered as a way back. */
    var backTo by mutableStateOf<Int?>(null)

    /** Told about long jumps: from page, to page, and what caused them. */
    var onJump: (Int, Int, String) -> Unit = { _, _, _ -> }

    /** Keeps the zoom and the sideways position; up and down still moves. */
    var zoomLock = false

    val zoomed get() = abs(scale - 1f) > 0.01f
    private val locked get() = zoomLock && zoomed && !typing
    private var typing = false

    private var minZoom = 1f
    private var rtl = false
    private var motion: Job? = null

    fun layout(aspects: List<Float>, size: IntSize, swipe: Boolean, fitPage: Boolean, rtl: Boolean, gap: Float, spread: Boolean) {
        if (size.width == 0 || size.height == 0) return
        this.size = size
        this.swipe = swipe
        this.rtl = rtl
        this.spread = spread
        val next = layoutPages(aspects, size.width.toFloat(), size.height.toFloat(), swipe, fitPage, rtl, gap, spread)
        if (next == boxes) {
            clamp()
            return
        }
        boxes = next
        goTo(current)
    }

    fun goTo(index: Int) {
        if (boxes.isEmpty()) return
        stop()
        current = index.coerceIn(0, boxes.lastIndex)
        scale = 1f
        val target = home(current)
        x = target.x
        y = target.y
    }

    /** Zooming out past the page is only allowed where asked for. */
    fun allowZoomOut(on: Boolean) {
        minZoom = if (on) 0.5f else 1f
        if (scale < minZoom && boxes.isNotEmpty()) {
            scale = 1f
            clamp()
        }
    }

    /**
     * Zooms in on the box being written in and keeps it above the keyboard. [left], [top] and [width]
     * are in page widths; [tall] is the box height on screen now; [covered] is the formatting bar.
     */
    fun focusTyping(page: Int, left: Float, top: Float, width: Float, tall: Float, covered: Float) {
        val b = boxes.getOrNull(page) ?: return
        val view = size.height - covered
        if (view <= 0f) return
        stop()
        typing = true
        val next = (size.width * 0.92f / (width * b.width)).coerceIn(1f, MAX_TYPING_ZOOM)
        val height = if (scale > 0f) tall * next / scale else tall
        scale = next
        x = size.width / 2f - (b.left + (left + width / 2) * b.width) * scale
        x = x.coerceIn(minOf(size.width - b.right * scale, -b.left * scale), maxOf(size.width - b.right * scale, -b.left * scale))
        // Not clamped to the page: a box near the bottom edge must still clear the keyboard.
        val at = minOf(view * 0.3f, view - height - view * 0.08f)
        y = at - (b.top + top * b.width) * scale
    }

    /** Moves up when what is being written has grown down behind the keyboard. */
    fun lift(by: Float) {
        if (typing && by > 0f) y -= by
    }

    fun endTyping() {
        if (!typing) return
        typing = false
        if (boxes.isNotEmpty()) {
            val middle = (size.height / 3f - y) / scale
            scale = 1f
            y = size.height / 3f - middle
            clamp()
        }
    }

    /** [goTo] for jumps the reader may want to undo. */
    fun jump(index: Int, context: String) {
        record(index, context)
        goTo(index)
    }

    /** Remembers a move of more than two pages that has already happened or is about to. */
    fun record(index: Int, context: String, from: Int = current) {
        val to = index.coerceIn(0, maxOf(0, boxes.lastIndex))
        if (abs(to - from) <= 2) return
        backTo = if (context == BACK) null else from
        onJump(from, to, context)
    }

    /** Goes to a page and brings a place on it (in page units) into view. */
    fun show(index: Int, at: Area) {
        jump(index, "search")
        if (boxes.isEmpty()) return
        val b = boxes[current]
        y = size.height / 3f - (b.top + at.top * b.width)
        clamp(keepX = true)
    }

    fun stop() {
        motion?.cancel()
    }

    /** Page under a screen position, or null between pages. */
    fun pageAt(p: Offset): Int? {
        val wx = (p.x - x) / scale
        val wy = (p.y - y) / scale
        return boxes.indices.firstOrNull { val b = boxes[it]; wx >= b.left && wx <= b.right && wy >= b.top && wy <= b.bottom }
    }

    /** Pages on screen plus the neighbours of the current one. */
    fun nearby(): List<Int> {
        if (boxes.isEmpty()) return emptyList()
        val visible = boxes.indices.filter { onScreen(boxes[it]) }
        return (visible + listOf(current - 1, current, current + 1)).filter { it in boxes.indices }.distinct().sorted()
    }

    fun onScreen(b: Box) = b.right * scale + x > 0 && b.left * scale + x < size.width &&
        b.bottom * scale + y > 0 && b.top * scale + y < size.height

    fun pan(delta: Offset, mayTurn: Boolean) {
        if (boxes.isEmpty()) return
        @Suppress("NAME_SHADOWING")
        val mayTurn = mayTurn && !locked
        var dx = if (locked) 0f else delta.x
        // Resist dragging past the first or last page.
        if (swipe && mayTurn) {
            val over = x + dx - clampedX(x + dx)
            if (over != 0f && neighbour(over) !in boxes.indices) dx /= 3
        }
        x += dx
        y += delta.y
        clamp(keepX = swipe && mayTurn)
    }

    fun zoom(factor: Float, centre: Offset, pan: Offset) {
        if (boxes.isEmpty()) return
        if (locked) {
            y += pan.y
            clamp()
            return
        }
        val next = (scale * factor).coerceIn(minZoom, MAX_ZOOM)
        val f = next / scale
        x = centre.x - (centre.x - x) * f + pan.x
        y = centre.y - (centre.y - y) * f + pan.y
        scale = next
        clamp()
    }

    fun toggleZoom(at: Offset) {
        if (boxes.isEmpty() || locked) return
        stop()
        val from = scale
        val to = if (scale > 1.05f || scale < 0.95f) 1f else 2.5f
        val wx = (at.x - x) / from
        val wy = (at.y - y) / from
        motion = scope.launch {
            animate(0f, 1f, animationSpec = tween(200)) { t, _ ->
                scale = from + (to - from) * t
                x = at.x - wx * scale
                y = at.y - wy * scale
                clamp()
            }
        }
    }

    /** Finger lifted: turn the page, or keep gliding. */
    fun release(vx: Float, vy: Float) {
        if (boxes.isEmpty()) return
        stop()
        @Suppress("NAME_SHADOWING")
        val vx = if (locked) 0f else vx
        if (swipe && !locked) {
            val over = x - clampedX(x)
            if (abs(over) > 0.5f) {
                val next = neighbour(over)
                val turn = next in boxes.indices && (abs(over) > size.width * 0.2f || (vx * over > 0 && abs(vx) > 800f))
                if (turn) {
                    current = next
                    animateTo(home(next), 1f)
                } else {
                    animateTo(Offset(clampedX(x), y), scale)
                }
                return
            }
        }
        motion = scope.launch {
            Animatable(Offset(x, y), Offset.VectorConverter)
                .animateDecay(Offset(vx, vy), exponentialDecay(frictionMultiplier = 2.2f)) {
                    x = value.x
                    y = value.y
                    clamp()
                }
        }
    }

    private fun animateTo(target: Offset, targetScale: Float) {
        val fromX = x
        val fromY = y
        val fromScale = scale
        motion = scope.launch {
            animate(0f, 1f, animationSpec = tween(220)) { t, _ ->
                x = fromX + (target.x - fromX) * t
                y = fromY + (target.y - fromY) * t
                scale = fromScale + (targetScale - fromScale) * t
            }
        }
    }

    private fun slot(i: Int) = (if (rtl) -(i / step) else i / step) * size.width.toFloat()

    /** The page revealed by dragging past an edge: positive means the one on the left. */
    private fun neighbour(over: Float): Int {
        val first = current - current % step
        val left = if (rtl) first + step else first - step
        val right = if (rtl) first - step else first + step
        return if (over > 0) left else right
    }

    private fun clampedX(value: Float): Float {
        val start = if (swipe) slot(current) else 0f
        return clampAxis(value, scale, start, start + size.width, size.width.toFloat())
    }

    /** Top and bottom of everything shown in the same slot as page [i]. */
    private fun row(i: Int): Pair<Float, Float> {
        val first = i - i % step
        val pages = boxes.subList(first, minOf(first + step, boxes.size))
        return pages.minOf { it.top } to pages.maxOf { it.bottom }
    }

    /** Camera position that shows page [i] from its top at zoom 1. */
    private fun home(i: Int): Offset {
        val (top, bottom) = row(i)
        val view = size.height.toFloat()
        return if (swipe) {
            Offset(-slot(i), clampAxis(-top, 1f, top, bottom + under, view))
        } else {
            Offset(0f, clampAxis(-top, 1f, 0f, row(boxes.lastIndex).second + under, view))
        }
    }

    private fun clamp(keepX: Boolean = false) {
        if (!keepX) x = clampedX(x)
        val view = size.height.toFloat()
        if (swipe) {
            val (top, bottom) = row(current)
            y = clampAxis(y, scale, top, bottom + under / scale, view)
        } else {
            y = clampAxis(y, scale, 0f, row(boxes.lastIndex).second + under / scale, view)
            val middle = (view / 2 - y) / scale
            val at = boxes.indexOfFirst { it.bottom >= middle }
            if (at >= 0) current = at
        }
    }
}
