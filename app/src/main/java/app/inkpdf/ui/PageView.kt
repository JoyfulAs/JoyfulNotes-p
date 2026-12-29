package app.inkpdf.ui

import androidx.compose.ui.graphics.drawscope.clipPath
import app.inkpdf.model.NightPage
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.Area
import app.inkpdf.model.Box
import app.inkpdf.model.Kind
import app.inkpdf.model.PinchFilter
import app.inkpdf.model.TapAction
import app.inkpdf.model.fingerTap
import app.inkpdf.model.selectionArea
import app.inkpdf.pdf.DeviceLimits
import app.inkpdf.pdf.Priority
import app.inkpdf.render.Painter
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A sharp re-render of the visible part of a zoomed page, placed in world units. */
private class Detail(val page: Int, val area: Box, val image: ImageBitmap)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PageView(model: AppViewModel, open: OpenBook, state: ViewerState, modifier: Modifier = Modifier) {
    val settings = model.settings
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    val bitmaps = remember(open) { mutableStateMapOf<Int, ImageBitmap>() }
    var details by remember(open) { mutableStateOf(emptyList<Detail>()) }
    val spread = settings.spread
    LaunchedEffect(open, size, settings.swipe, settings.fitPage, model.rtl, spread) {
        details = emptyList()
        state.layout(open.doc.aspects, size, settings.swipe, settings.fitPage, model.rtl, 8 * density, spread)
    }
    val zoomOut = (open.session.focus || settings.fullScreen) && settings.zoomOut
    LaunchedEffect(open, zoomOut) { state.allowZoomOut(zoomOut) }
    state.zoomLock = settings.zoomLock
    // Rendering waits while a line is being drawn, so the pen never stutters.
    suspend fun penUp() = snapshotFlow { open.session.live == null }.first { it }
    LaunchedEffect(state.current) { model.onPage(state.current) }

    val wanted by remember(state) { derivedStateOf { state.nearby() } }
    val context = LocalContext.current
    val limits = remember { DeviceLimits.of(context) }
    val recent = remember(open) { ArrayList<Int>() }
    LaunchedEffect(open, wanted, state.boxes) {
        // Pages stay around after leaving the screen, up to the device's limit.
        recent.removeAll(wanted.toSet())
        recent.addAll(wanted)
        while (recent.size > max(limits.cachedPages, wanted.size)) bitmaps.remove(recent.removeAt(0))

        val nearest = wanted.sortedBy { abs(it - state.current) }
        fun widthOf(i: Int) = state.boxes.getOrNull(i)?.let { min(it.width, limits.pageWidth).roundToInt() }
        fun priorityOf(i: Int) =
            if (state.boxes.getOrNull(i)?.let(state::onScreen) == true) Priority.VISIBLE else Priority.NEARBY
        // A rough picture of every missing page first, then the sharp ones. Each rough picture is
        // finished once started, so a fast fling, which restarts this every few frames, still fills
        // the pages in instead of leaving them white until it stops.
        for (i in nearest) {
            val width = widthOf(i) ?: continue
            penUp()
            if (bitmaps[i] == null) {
                withContext(NonCancellable) {
                    open.doc.render(i, width / 4, priorityOf(i))?.let { bitmaps[i] = it.asImageBitmap() }
                }
            }
            ensureActive()
        }
        // Pages flying past while the scrub bar moves are not worth rendering sharp.
        delay(40)
        for (i in nearest) {
            val width = widthOf(i) ?: continue
            penUp()
            if (bitmaps[i]?.width != width) open.doc.render(i, width, priorityOf(i))?.let { bitmaps[i] = it.asImageBitmap() }
        }
    }
    LaunchedEffect(open, state.boxes) {
        snapshotFlow { Triple(state.scale, state.x, state.y) }.collectLatest { (scale, x, y) ->
            delay(160) // wait until the camera rests
            if (scale <= 1.15f) {
                details = emptyList()
                return@collectLatest
            }
            penUp()
            details = state.boxes.indices.filter { state.onScreen(state.boxes[it]) }.mapNotNull { i ->
                val b = state.boxes[i]
                val pageLeft = b.left * scale + x
                val pageTop = b.top * scale + y
                val left = max(0f, pageLeft)
                val top = max(0f, pageTop)
                val w = ceil(min(state.size.width.toFloat(), b.right * scale + x) - left).toInt()
                val h = ceil(min(state.size.height.toFloat(), b.bottom * scale + y) - top).toInt()
                if (w <= 0 || h <= 0) return@mapNotNull null
                val bitmap = open.doc.renderPart(i, b.width * scale, left - pageLeft, top - pageTop, w, h)
                    ?: return@mapNotNull null
                val area = Box((left - x) / scale, (top - y) / scale, w / scale, h / scale)
                Detail(i, area, bitmap.asImageBitmap())
            }
        }
    }

    val session = open.session
    val scope = rememberCoroutineScope()
    val editor = remember(open) { Editor(model, open, state, scope, density) }
    val host = LocalView.current
    LaunchedEffect(settings.lowLatency) {
        // Asks for every touch sample as it happens instead of once per screen frame.
        if (Build.VERSION.SDK_INT >= 30) {
            host.requestUnbufferedDispatch(if (settings.lowLatency) InputDevice.SOURCE_CLASS_POINTER else 0)
        }
    }
    LaunchedEffect(open, settings.tool, state.current) {
        if (settings.tool == Tool.HIGHLIGHT && (settings.snapToText || settings.highlightStyle != "NORMAL")) {
            session.text.page(state.current)
        }
    }
    LaunchedEffect(settings.tool) {
        if (settings.tool != Tool.SELECT) session.selection = null
        if (settings.tool != Tool.READ) session.textSelection = null
    }

    // Under the page in this list so that touches reach the page; on screen it sits above.
    if (Build.VERSION.SDK_INT >= 29 && settings.lowLatency && settings.tool == Tool.PEN) FrontLayer(session)

    // When the pen was last near the screen or lifted from it.
    val pen = remember { PenTimes() }
    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer()
            .onSizeChanged { size = it }
            .motionEventSpy {
                editor.tilt = it.getAxisValue(MotionEvent.AXIS_TILT)
                editor.penButton = it.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY) != 0
            }
            .pointerInput(open) {
                // A pen held just above the screen.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.filter { it.type == PointerType.Stylus }.forEach {
                            if (it.pressed || it.previousPressed) pen.lifted = it.uptimeMillis
                            else pen.hovered = it.uptimeMillis
                        }
                    }
                }
            }
            .pointerInput(open) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    state.stop()
                    val guard = settings.palmGuard && settings.tool != Tool.READ
                    // The pointer that is the pen, once one has touched in this gesture.
                    var owner = down.id.takeIf { down.type == PointerType.Stylus || down.type == PointerType.Eraser }
                    var penUsed = owner != null
                    val palm = guard && down.type == PointerType.Touch && pen.near(down.uptimeMillis)
                    var drag: Drag? = if (palm) null else editor.begin(down)
                    var first = down
                    var last = down
                    var anchor = down.position
                    var restingSince = down.uptimeMillis
                    var moved = false
                    var held = false
                    var several = false
                    var fingers = 1
                    var travel = 0f
                    var zoomed = 1f
                    var ended = down.uptimeMillis
                    val tracker = VelocityTracker()
                    val pinch = PinchFilter(48 * density)

                    while (true) {
                        val current = drag
                        val wait = current?.holdAfter
                        val mayHold = wait != null && !held && !several && !(current.holdOnlyAtStart && moved)
                        val event = if (mayHold) withTimeoutOrNull(wait!!) { awaitPointerEvent() } else awaitPointerEvent()
                        if (event == null) {
                            held = true
                            current?.hold()
                            continue
                        }
                        ended = event.changes.first().uptimeMillis
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            last = event.changes.firstOrNull { it.id == first.id } ?: event.changes.first()
                            if ((last.position - first.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            break
                        }

                        // A pen arriving while the hand rests on the page takes over.
                        val stylus = pressed.firstOrNull { it.type == PointerType.Stylus && !it.previousPressed }
                        if (guard && owner == null && stylus != null) {
                            current?.cancel()
                            owner = stylus.id
                            penUsed = true
                            several = false
                            moved = false
                            held = false
                            first = stylus
                            anchor = stylus.position
                            restingSince = stylus.uptimeMillis
                            drag = editor.begin(stylus)
                        } else if (guard && penUsed) {
                            // Only the pen counts now; everything else is the hand.
                            val tip = event.changes.firstOrNull { it.id == owner }
                            if (tip != null) {
                                if (tip.pressed) {
                                    if ((tip.position - first.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if ((tip.position - anchor).getDistance() > viewConfiguration.touchSlop / 2) {
                                        anchor = tip.position
                                        restingSince = tip.uptimeMillis
                                    }
                                    drag?.move(tip)
                                    if (mayHold && !current.holdOnlyAtStart && tip.uptimeMillis - restingSince > wait!!) {
                                        held = true
                                        drag?.hold()
                                    }
                                } else {
                                    if ((tip.position - first.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    drag?.end(!moved, tip)
                                    drag = null
                                    owner = null
                                }
                            }
                        } else if (current != null) {
                            if (pressed.size >= 2 && !several && current.twist(event.calculatePan(), event.calculateRotation())) {
                                // Both fingers are on the ruler.
                            } else if (pressed.size >= 2) {
                                if (!several) {
                                    several = true
                                    current.cancel()
                                }
                                fingers = max(fingers, pressed.size)
                                tracker.resetTracking()
                                val pan = event.calculatePan()
                                val change = event.calculateZoom()
                                travel += pan.getDistance()
                                zoomed *= change
                                state.zoom(
                                    pinch.zoom(change, pan.getDistance()),
                                    event.calculateCentroid(useCurrent = false),
                                    pan * PinchFilter.FOLLOW,
                                )
                            } else {
                                val finger = pressed[0]
                                last = finger
                                if ((finger.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                if ((finger.position - anchor).getDistance() > viewConfiguration.touchSlop / 2) {
                                    anchor = finger.position
                                    restingSince = finger.uptimeMillis
                                }
                                if (several) {
                                    tracker.addPosition(finger.uptimeMillis, finger.position)
                                    state.pan(finger.positionChange(), mayTurn = false)
                                } else {
                                    current.move(finger)
                                    if (mayHold && !current.holdOnlyAtStart && finger.uptimeMillis - restingSince > wait!!) {
                                        held = true
                                        current.hold()
                                    }
                                }
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }

                    if (penUsed) pen.lifted = ended
                    if (several) {
                        val tap = fingerTap(fingers, ended - down.uptimeMillis, travel, zoomed, viewConfiguration.touchSlop)
                        if (tap != null && settings.fingerUndo) {
                            val page = if (tap == TapAction.UNDO) model.undo() else model.redo()
                            if (page != null) host.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            if (page != null && state.boxes.getOrNull(page)?.let(state::onScreen) != true) state.goTo(page)
                        } else {
                            // Two fingers move the page slowly and stop where they stop.
                            state.release(0f, 0f)
                        }
                    } else {
                        drag?.end(!moved, last)
                    }
                }
            }
    ) {
        val scale = state.scale
        val origin = Offset(state.x, state.y)
        state.boxes.forEachIndexed { i, b ->
            if (!state.onScreen(b)) return@forEachIndexed
            val topLeft = Offset(b.left * scale, b.top * scale) + origin
            val page = Size(b.width * scale, b.height * scale)
            // On a night page the paper, the writing and the guide lines swap light for dark together.
            val night = settings.pageTone == "NIGHT"
            if (night) drawContext.canvas.saveLayer(Rect(topLeft, page), nightPaint)
            drawRect(Color.White, topLeft, page)
            bitmaps[i]?.let { drawImageAt(it, topLeft, page) }
            details.filter { it.page == i }.forEach {
                drawImageAt(
                    it.image,
                    Offset(it.area.left * scale, it.area.top * scale) + origin,
                    Size(it.area.width * scale, it.area.height * scale),
                )
            }

            // The paper is tinted before any ink goes on it, so your colours stay true.
            pageTint(settings.pageTone)?.let { drawRect(it, topLeft, page, blendMode = BlendMode.Multiply) }

            fun rect(a: Area, color: Color) = drawRect(
                color,
                topLeft + Offset(a.left * page.width, a.top * page.width),
                Size(a.width * page.width, a.height * page.width),
            )

            drawGrid(settings.grid, topLeft, page)

            val marks = model.marks[i]
            // Only the part of the page that is on screen, in page units.
            val visible = Area(
                -topLeft.x / page.width, -topLeft.y / page.width,
                (this.size.width - topLeft.x) / page.width, (this.size.height - topLeft.y) / page.width,
            )
            clipRect(topLeft.x, topLeft.y, topLeft.x + page.width, topLeft.y + page.height) {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.save()
                    native.translate(topLeft.x, topLeft.y)
                    val view = session.inkView
                    marks?.strokes?.forEach {
                        if ((view == 0 || (view == 2 && it.kind != Kind.PEN)) && it.bounds.intersects(visible)) {
                            Painter.stroke(native, it, page.width, faded = it in session.revealed)
                        }
                    }
                    // The box being typed in is drawn by the text field over it.
                    val typing = session.composing?.note?.id
                    if (view == 0) marks?.notes?.forEach { if (it.id != typing) Painter.note(native, it, page.width) }
                    native.restore()
                }
            }
            if (night) drawContext.canvas.restore()

            // Picks and search hits go over the page and keep their own colours.
            clipRect(topLeft.x, topLeft.y, topLeft.x + page.width, topLeft.y + page.height) {

                // The tape being asked about.
                session.quiz?.card?.takeIf { it.page == i }?.let { card ->
                    marks?.let { card.find(it) }?.let { tape ->
                        val pad = 4 * density
                        val b = tape.bounds
                        val from = topLeft + Offset(b.left * page.width - pad, b.top * page.width - pad)
                        val extent = Size((b.right - b.left) * page.width + 2 * pad, (b.bottom - b.top) * page.width + 2 * pad)
                        drawRect(Color(0xFF3B82F6), from, extent, style = Stroke(3 * density))
                    }
                }

                if (settings.tool == Tool.READ) {
                    session.fields.filter { it.page == i }.forEach { rect(it.area, Color(0x223B82F6)) }
                }
                session.hits.forEachIndexed { n, hit ->
                    if (hit.page == i) hit.areas.forEach {
                        rect(it, if (n == session.hit) Color(0x88FE2C55) else Color(0x66FFD60A))
                    }
                }
                session.textSelection?.takeIf { it.page == i }?.let { sel ->
                    val words = session.text.ready[i]?.words.orEmpty()
                    for (w in min(sel.from, sel.to)..max(sel.from, sel.to)) {
                        words.getOrNull(w)?.let { rect(it.area, Color(0x553B82F6)) }
                    }
                }
                session.box?.takeIf { it.first == i }?.let { rect(it.second, Color(0x44FE2C55)) }
                session.lasso?.takeIf { it.first == i }?.let { (_, points) ->
                    val path = Path()
                    points.forEachIndexed { n, p ->
                        val at = topLeft + Offset(p.x * page.width, p.y * page.width)
                        if (n == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
                    }
                    drawPath(path, Color(0xFF3B82F6), style = Stroke(2 * density))
                }
                val selection = session.selection?.takeIf { it.page == i }
                if (selection != null && marks != null) {
                    selectionArea(marks, selection, Painter::area)?.let { a ->
                        val from = topLeft + Offset(a.left * page.width, a.top * page.width)
                        val extent = Size(a.width * page.width, a.height * page.width)
                        drawRect(Color(0xFF3B82F6), from, extent, style = Stroke(2 * density))
                        // The handle that turns it, on a short stem.
                        val handle = topLeft + Offset(
                            (a.left + a.right) / 2 * page.width,
                            turnHandle(a, density / page.width) * page.width,
                        )
                        val edge = if (handle.y < from.y) from.y else from.y + extent.height
                        drawLine(Color(0xFF3B82F6), Offset(handle.x, edge), handle, 2 * density)
                        drawCircle(Color(0xFF3B82F6), 11 * density, handle)
                        drawCircle(Color.White, 4 * density, handle)
                        drawCircle(Color(0xFF3B82F6), 9 * density, from + Offset(extent.width, extent.height))
                    }
                }
            }
        }

        // With two pages up, the later one rests a little over the other at the spine.
        if (settings.spread) for (first in 0 until state.boxes.lastIndex step 2) {
            val one = state.boxes[first]
            val two = state.boxes[first + 1]
            if (!state.onScreen(one) && !state.onScreen(two)) continue
            spineShadow(
                x = (if (model.rtl) one.left else two.left) * scale + origin.x,
                top = max(one.top, two.top) * scale + origin.y,
                bottom = min(one.top + one.height, two.top + two.height) * scale + origin.y,
                under = if (model.rtl) 1f else -1f,
                night = settings.pageTone == "NIGHT",
            )
        }
    }
    LiveInk(open, state, settings.pageTone == "NIGHT")
}

/** Guide lines over a page. They are only on screen, never saved or exported. */
private fun DrawScope.drawGrid(kind: String, topLeft: Offset, page: Size) {
    if (kind == "OFF") return
    val step = page.width / 20
    val color = Color(0x3D6F91B8)
    val rows = (page.height / step).toInt()
    if (kind == "DOTS") {
        for (r in 1..rows) for (c in 1..19) drawCircle(color, page.width / 500, topLeft + Offset(c * step, r * step))
        return
    }
    for (r in 1..rows) drawLine(color, topLeft + Offset(0f, r * step), topLeft + Offset(page.width, r * step))
    if (kind == "GRID") for (c in 1..19) drawLine(color, topLeft + Offset(c * step, 0f), topLeft + Offset(c * step, page.height))
}

/** The line being drawn, on its own layer so the rest of the page is not redrawn for every point. */
@Composable
private fun LiveInk(open: OpenBook, state: ViewerState, night: Boolean) {
    val pulse = rememberInfiniteTransition(label = "eraser-aoe")
    val pulseScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(620), RepeatMode.Reverse),
        label = "eraser-radius",
    )
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        open.session.live?.let { (i, stroke) ->
            val b = state.boxes.getOrNull(i)
            if (b != null) {
                val topLeft = Offset(b.left * state.scale + state.x, b.top * state.scale + state.y)
                val page = Size(b.width * state.scale, b.height * state.scale)
                clipRect(topLeft.x, topLeft.y, topLeft.x + page.width, topLeft.y + page.height) {
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        if (night) native.saveLayer(null, nightAndroidPaint) else native.save()
                        native.translate(topLeft.x, topLeft.y)
                        Painter.stroke(native, stroke, page.width, cache = false)
                        native.restore()
                    }
                }
            }
        }

        // A soft pulsing ring shows the eraser's actual touch area while it is being dragged.
        open.session.eraserCursor?.let { at ->
            val radius = open.session.eraserRadius * pulseScale
            drawCircle(Color(0x226F91B8), radius, at)
            drawCircle(Color(0xCCFFFFFF), radius, at, style = Stroke(3.dp.toPx()))
            drawCircle(Color(0xCC587FA8), radius, at, style = Stroke(1.5.dp.toPx()))
            drawLine(Color(0xAA587FA8), at - Offset(radius * 0.32f, 0f), at + Offset(radius * 0.32f, 0f), 1.dp.toPx())
            drawLine(Color(0xAA587FA8), at - Offset(0f, radius * 0.32f), at + Offset(0f, radius * 0.32f), 1.dp.toPx())
        }
    }
}

internal val nightFilter = ColorFilter.colorMatrix(ColorMatrix(NightPage.MATRIX))
private val nightPaint = androidx.compose.ui.graphics.Paint().apply { colorFilter = nightFilter }
internal val nightAndroidPaint = android.graphics.Paint().apply {
    colorFilter = android.graphics.ColorMatrixColorFilter(NightPage.MATRIX)
}

private fun pageTint(tone: String) = when (tone) {
    "SEPIA" -> Color(0xFFF4E4C4)
    "GREY" -> Color(0xFFCBCBCB)
    else -> null
}

private class PenTimes {
    var hovered = -10_000L
    var lifted = -10_000L

    /** A touch now is probably the hand holding the pen. */
    fun near(now: Long) = now - hovered < 900 || now - lifted < 350
}

private fun DrawScope.drawImageAt(image: ImageBitmap, topLeft: Offset, size: Size) {
    drawImage(
        image,
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    )
}


/**
 * The edge of one page lying on the other: it bows out a few points past the spine and drops a soft
 * shadow. Only shade is drawn, so everything on the page underneath can still be read and written on.
 * [under] is -1 when the lower page is on the left, 1 when it is on the right.
 */
private fun DrawScope.spineShadow(x: Float, top: Float, bottom: Float, under: Float, night: Boolean) {
    val bow = x + under * 4.dp.toPx()
    val height = bottom - top
    val edge = Path().apply {
        moveTo(x, top)
        cubicTo(bow, top + height * 0.25f, bow, top + height * 0.7f, x, bottom)
    }
    // Everything past the edge, on the lower page's side.
    val beyond = Path().apply {
        addPath(edge)
        lineTo(x + under * 40.dp.toPx(), bottom)
        lineTo(x + under * 40.dp.toPx(), top)
        close()
    }
    clipPath(beyond) {
        for (layer in 1..8) drawPath(edge, Color.Black.copy(alpha = 0.028f), style = Stroke(layer * 4.dp.toPx()))
    }
    drawPath(edge, if (night) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.2f), style = Stroke(1.dp.toPx()))
}
