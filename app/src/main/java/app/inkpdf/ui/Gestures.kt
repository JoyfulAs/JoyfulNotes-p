package app.inkpdf.ui

import app.inkpdf.Floating
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.Area
import app.inkpdf.model.colourAt
import app.inkpdf.model.Flick
import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pt
import app.inkpdf.model.Selection
import app.inkpdf.model.Stroke
import app.inkpdf.model.erasePart
import app.inkpdf.model.eraseWhole
import app.inkpdf.model.isHit
import app.inkpdf.model.lassoSelect
import app.inkpdf.model.recognize
import app.inkpdf.model.selectionArea
import app.inkpdf.model.smooth
import app.inkpdf.model.straighten
import app.inkpdf.model.transform
import app.inkpdf.model.turnSelection
import app.inkpdf.model.settledAngle
import app.inkpdf.pdf.Priority
import app.inkpdf.render.Painter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/** What one finger is doing. A second finger cancels it and moves the page instead. */
abstract class Drag {
    open fun move(change: PointerInputChange) {}
    open fun end(tap: Boolean, change: PointerInputChange) {}
    open fun cancel() {}

    /** True if two fingers belong to this drag rather than to zooming the page. */
    open fun twist(pan: Offset, rotation: Float): Boolean = false

    /** How long the finger must rest before [hold], or null if resting means nothing. */
    open val holdAfter: Long? = null

    /** True if [hold] only counts when the finger never moved. */
    open val holdOnlyAtStart = false
    open fun hold() {}
}

/** Turns a touch into the right [Drag] for the chosen tool. */
class Editor(
    private val model: AppViewModel,
    private val open: OpenBook,
    private val state: ViewerState,
    private val scope: CoroutineScope,
    private val density: Float,
) {
    private val session = open.session
    private val settings = model.settings
    private var lastTap = 0L

    /** How far the stylus leans, in radians; 0 is upright. */
    var tilt = 0f

    /** True while the button on the side of the pen is held. */
    var penButton = false

    fun begin(down: PointerInputChange): Drag {
        val tool = settings.tool
        val page = state.pageAt(down.position)
        session.held = null
        // The colour picker takes the next touch, whatever tool is in hand.
        if (session.picking) return Dropper(down.position)
        val drawing = tool == Tool.PEN || tool == Tool.HIGHLIGHT || tool == Tool.ERASE
        // The eraser end of a pen, or its side button, rubs out whichever tool is chosen.
        val rubbing = down.type == PointerType.Eraser || (down.type == PointerType.Stylus && penButton)
        if (page != null && rubbing && (drawing || tool == Tool.READ)) {
            session.inkView = 0
            return Erase(page, down.position)
        }
        if (down.type == PointerType.Stylus && (tool == Tool.PEN || tool == Tool.HIGHLIGHT)) model.offerHint(Hint.PEN_BUTTON)
        // A finger on the middle of the ruler moves it; near an edge it draws along it.
        val ruler = session.ruler
        if (session.rulerOn && ruler != null && down.type == PointerType.Touch && ruler.grips(down.position.x, down.position.y)) {
            return MoveRuler(down.position)
        }
        if (settings.penOnly && drawing && down.type == PointerType.Touch) return Pan(down, page)
        if (tool == Tool.READ || page == null) return Pan(down, page)
        if (tool == Tool.PEN || tool == Tool.HIGHLIGHT || tool == Tool.ERASE) session.inkView = 0
        return when (tool) {
            Tool.PEN, Tool.HIGHLIGHT -> Ink(page, down)
            Tool.ERASE -> Erase(page, down.position)
            Tool.NOTE -> Notes(page, down.position)
            Tool.SELECT -> select(page, down.position)
            Tool.PIN, Tool.SNIP -> Cut(page, down.position, tool)
            Tool.READ -> Pan(down, page)
        }
    }

    private fun toPage(page: Int, p: Offset): Pt {
        val b = state.boxes[page]
        val width = b.width * state.scale
        return Pt(
            ((p.x - state.x - b.left * state.scale) / width).coerceIn(0f, 1f),
            ((p.y - state.y - b.top * state.scale) / width).coerceIn(0f, b.height / b.width),
        )
    }

    /** A length in screen dp, as a fraction of the page width. */
    private fun dp(page: Int, value: Float) = value * density / (state.boxes[page].width * state.scale)

    /** Shows or hides what is under the tape at [p]. */
    private fun peel(page: Int, p: Pt): Boolean {
        val tape = model.marksOf(page).strokes.lastOrNull { it.kind == Kind.TAPE && it.isHit(p, 0f) } ?: return false
        session.revealed = if (tape in session.revealed) session.revealed - tape else session.revealed + tape
        if (tape in session.revealed) model.quizPeeked(tape)
        return true
    }

    private inner class Pan(private val down: PointerInputChange, private val page: Int?) : Drag() {
        private val tracker = Flick().apply { add(down.uptimeMillis, down.position.x, down.position.y) }
        private var selecting = false

        override val holdAfter = 450L
        override val holdOnlyAtStart = true

        override fun hold() {
            val i = page ?: return
            selecting = true
            val added = model.isAddedPage(i)
            scope.launch {
                val text = session.text.page(i)
                val word = text.wordAt(toPage(i, down.position))
                if (word != null) {
                    session.textSelection = TextSelection(i, word, word)
                    return@launch
                }
                // Nothing to select on a page added here: holding it offers to take it out.
                if (added) {
                    session.held = Held.OfPage(i, down.position)
                    return@launch
                }
                selecting = false
                if (text.isEmpty) model.message = "No selectable text on this page (it may be a scan)." to
                    "لا يوجد نص قابل للتحديد في هذه الصفحة (ربما هي صورة ممسوحة)."
            }
        }

        override fun move(change: PointerInputChange) {
            if (selecting) {
                val sel = session.textSelection ?: return
                val word = session.text.ready[sel.page]?.wordAt(toPage(sel.page, change.position), 0.02f) ?: return
                session.textSelection = sel.copy(to = word)
            } else {
                tracker.add(change.uptimeMillis, change.position.x, change.position.y)
                state.pan(change.positionChange(), mayTurn = true)
            }
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            if (selecting) return
            if (!tap) {
                val (vx, vy) = tracker.velocity(change.uptimeMillis)
                state.release(vx, vy)
                return
            }
            if (session.textSelection != null) {
                session.textSelection = null
                return
            }
            if (page != null && touched(page, toPage(page, down.position))) return
            if (change.uptimeMillis - lastTap < 300) {
                state.toggleZoom(down.position)
                lastTap = 0L
            } else {
                lastTap = change.uptimeMillis
            }
        }

        /** A tap on tape, a note or a form field. */
        private fun touched(i: Int, p: Pt): Boolean {
            if (peel(i, p)) return true
            val marks = model.marksOf(i)
            // A picture is only picture: taps go through it.
            val note = marks.notes.lastOrNull { it.type != NoteType.IMAGE && Painter.area(it).contains(p) }
            if (note != null) {
                val audio = note.audio
                when {
                    note.type == NoteType.VOICE && audio != null -> model.voice.play(audio)
                    note.type == NoteType.TEXT || note.type == NoteType.STICKY -> model.startTyping(i, note)
                    else -> session.draft = Draft(i, note, false)
                }
                return true
            }
            val field = session.fields.firstOrNull { it.page == i && it.area.contains(p) } ?: return false
            session.field = field
            return true
        }
    }

    /** One finger slides the ruler, two turn it; a finger resting on it offers to delete it. */
    private inner class MoveRuler(private val at: Offset) : Drag() {
        override val holdAfter = 500L
        override val holdOnlyAtStart = true
        override fun hold() {
            session.held = Held.OfRuler(at)
        }

        override fun move(change: PointerInputChange) = shift(change.positionChange())

        private fun shift(by: Offset) {
            val r = session.ruler ?: return
            session.ruler = r.copy(
                x = (r.x + by.x).coerceIn(0f, state.size.width.toFloat()),
                y = (r.y + by.y).coerceIn(0f, state.size.height.toFloat()),
            )
        }

        override fun twist(pan: Offset, rotation: Float): Boolean {
            shift(pan)
            session.ruler?.let { session.ruler = it.turned(Math.toRadians(rotation.toDouble()).toFloat()) }
            return true
        }

        override fun end(tap: Boolean, change: PointerInputChange) = settle()
        override fun cancel() = settle()

        private fun settle() {
            session.ruler?.let { session.ruler = it.settled() }
        }
    }

    /** Reads the colour of the page under the finger as it moves; lifting keeps it. */
    private inner class Dropper(at: Offset) : Drag() {
        private var place = at
        private var sheet: Pair<Int, Bitmap>? = null
        private var pixels = IntArray(0)
        private var done = false

        init {
            session.picked = null
            session.pickAt = at
            val page = state.pageAt(at)
            if (page != null) scope.launch {
                val drawn = open.doc.render(page, 1600, Priority.VISIBLE) ?: return@launch
                // What was written on the page can be picked too, when it is showing.
                val whole = drawn.copy(Bitmap.Config.ARGB_8888, true)
                if (session.inkView == 0) Painter.marks(Canvas(whole), model.marksOf(page), whole.width.toFloat())
                pixels = IntArray(whole.width * whole.height)
                whole.getPixels(pixels, 0, whole.width, 0, 0, whole.width, whole.height)
                sheet = page to whole
                read()
                if (done) session.pickAt = null
            } else session.pickAt = null
        }

        private fun read() {
            val (page, image) = sheet ?: return
            if (state.pageAt(place) != page) return
            val p = toPage(page, place)
            session.picked = colourAt(
                pixels, image.width, image.height, (p.x * image.width).toInt(), (p.y * image.width).toInt(),
                (dp(page, 6f) * image.width).toInt().coerceIn(2, 40),
            )
        }

        override fun move(change: PointerInputChange) {
            place = change.position
            session.pickAt = place
            read()
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            done = true
            if (sheet != null) {
                place = change.position
                read()
                session.pickAt = null
            }
        }

        override fun cancel() {
            done = true
            session.pickAt = null
            session.picked = null
        }
    }

    private inner class Ink(private val page: Int, down: PointerInputChange) : Drag() {
        private val tape = settings.tool == Tool.HIGHLIGHT && settings.highlightNib == "TAPE"
        private val highlight = settings.tool == Tool.HIGHLIGHT && !tape
        private val nib = when {
            tape -> Nib.BAND
            highlight -> Nib.valueOf(settings.highlightNib)
            else -> Nib.valueOf(settings.penNib)
        }
        // The ruler edge this line follows, if it started next to one.
        private val ruler = session.ruler?.takeIf { session.rulerOn }
        private val side = ruler?.edge(down.position.x, down.position.y, 28 * density)
        private val points = ArrayList<Pt>()
        private var time = down.uptimeMillis
        private var factor = 1f
        private var snapped: List<Pt>? = null
        private var snappedAt = down.position
        private var latest = down.position
        // Only solid pen lines are previewed early: see-through ink would double where pieces meet.
        private val front = session.front?.takeIf {
            settings.tool == Tool.PEN && settings.lowLatency && settings.penOpacity >= 100f && nib != Nib.PENCIL
        }

        init {
            points += toPage(page, ruled(down.position))
            preview { it.begin() }
            show()
            if (highlight && (settings.snapToText || settings.highlightStyle != "NORMAL")) {
                scope.launch { session.text.page(page) }
            }
        }

        private fun ruled(p: Offset): Offset {
            val r = ruler ?: return p
            val s = side ?: return p
            val (x, y) = r.onEdge(p.x, p.y, s)
            return Offset(x, y)
        }

        override val holdAfter = if (settings.holdToSnap && !tape && side == null) 550L else null

        override fun hold() {
            // A highlighter only becomes a straight line; closed shapes make no sense for it.
            val shape = recognize(points)?.takeIf { !highlight || it.size == 2 } ?: return
            snapped = shape
            snappedAt = latest
            preview { it.finish() }
            show()
        }

        private fun stroke(shape: List<Pt>) = Stroke(
            when {
                highlight -> Kind.HIGHLIGHT
                tape -> Kind.TAPE
                else -> Kind.PEN
            },
            if (highlight || tape) settings.highlightColor else settings.penColor,
            when {
                highlight -> settings.highlightWidth
                tape -> settings.tapeWidth
                else -> settings.penWidth
            } / 600f,
            when {
                highlight -> settings.highlightOpacity / 100f
                tape -> 1f
                else -> settings.penOpacity / 100f
            },
            shape,
            nib,
        )

        private fun show() {
            val shape = snapped ?: if (tape && points.size > 1) listOf(points.first(), points.last()) else line()
            session.liveWidth = state.boxes[page].width * state.scale
            session.live = page to stroke(shape)
        }

        private fun line() = smooth(ArrayList(points), if (side != null) 0 else settings.smoothing.toInt())

        private fun preview(use: (FrontInk) -> Unit) {
            if (Build.VERSION.SDK_INT >= 29) front?.let(use)
        }

        /** Faster strokes are thinner; a stylus also follows how hard it is pressed. */
        private fun add(position: Offset, at: Long, pressure: Float, type: PointerType) {
            val p = toPage(page, ruled(position))
            val last = points.last()
            val distance = hypot(p.x - last.x, p.y - last.y)
            if (distance * state.boxes[page].width * state.scale < 0.7f) return
            val speed = distance / (at - time).coerceAtLeast(1)
            var target = when (nib) {
                Nib.FOUNTAIN -> (1.35f - speed * 400).coerceIn(0.55f, 1.35f)
                Nib.BRUSH -> (1.6f - speed * 700).coerceIn(0.35f, 1.6f)
                else -> 1f
            }
            if (type == PointerType.Stylus && (nib == Nib.FOUNTAIN || nib == Nib.BRUSH)) {
                target *= (pressure * 1.6f).coerceIn(0.4f, 1.5f)
            }
            // A pencil leaning on its side draws wider.
            if (type == PointerType.Stylus && nib == Nib.PENCIL) target *= 1f + tilt.coerceIn(0f, 1.5f)
            factor = factor * 0.7f + target * 0.3f
            time = at
            points += Pt(p.x, p.y, factor)
            preview {
                val b = state.boxes[page]
                it.draw(
                    Segment(
                        stroke(listOf(last, points.last())), b.width * state.scale, b.height * state.scale,
                        b.left * state.scale + state.x, b.top * state.scale + state.y,
                        night = settings.pageTone == "NIGHT",
                    )
                )
            }
        }

        @OptIn(ExperimentalComposeUiApi::class)
        override fun move(change: PointerInputChange) {
            latest = change.position
            // Carrying on after a snap means the line was not finished: go back to drawing it.
            if (snapped != null) {
                if ((change.position - snappedAt).getDistance() < 24 * density) return
                snapped = null
            }
            change.historical.forEach { add(it.position, it.uptimeMillis, change.pressure, change.type) }
            add(change.position, change.uptimeMillis, change.pressure, change.type)
            show()
        }

        /** The lift can be further on than the last movement, on a slow device or a fast flick. */
        private fun finish(at: Offset) {
            if (snapped != null) {
                if ((at - snappedAt).getDistance() < 24 * density) return
                snapped = null
            }
            val p = toPage(page, ruled(at))
            val last = points.last()
            if (hypot(p.x - last.x, p.y - last.y) * state.boxes[page].width * state.scale < 0.7f) return
            points += Pt(p.x, p.y, factor)
            show()
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            preview { it.finish() }
            if (!tap) finish(change.position)
            // A tap on tape peeks behind it, whatever is in your hand.
            if (tap && peel(page, points.first())) {
                session.live = null
                return
            }
            if (highlight && (settings.snapToText || settings.highlightStyle != "NORMAL")) {
                val drawn = ArrayList(points)
                val style = settings.highlightStyle
                val color = settings.highlightColor
                val alpha = settings.highlightOpacity / 100f
                val plain = stroke(drawn)
                scope.launch {
                    val bands = session.text.page(page).bands(drawn)
                    val made = bands.map { band(it, style, color, alpha) }.ifEmpty { listOf(plain) }
                    model.edit(page) { it.copy(strokes = it.strokes + made) }
                    session.live = null
                }
                return
            }
            var shape = session.live?.second ?: return
            if (snapped == null && !highlight && !tape && side == null && settings.straighten && points.size > 1) {
                shape = shape.withPoints(straighten(points))
            }
            // A tap or a thin drag would leave a sliver of tape, so tape needs a real rectangle.
            val first = shape.points.first()
            val last = shape.points.last()
            val sliver = tape && (abs(last.x - first.x) < 0.01f || abs(last.y - first.y) < 0.01f)
            if (!sliver) model.edit(page) { it.copy(strokes = it.strokes + shape) }
            session.live = null
            // After a line, one thing at a time: first how to take it back, later how to straighten one.
            if (!sliver && !tape) {
                if (!(settings.fingerUndo && model.offerHint(Hint.UNDO)) && settings.holdToSnap && snapped == null) {
                    model.offerHint(Hint.SNAP)
                }
            }
        }

        private fun band(a: Area, style: String, color: Int, alpha: Float): Stroke {
            if (style == "NORMAL") {
                val y = (a.top + a.bottom) / 2
                return Stroke(Kind.HIGHLIGHT, color, a.height, alpha, listOf(Pt(a.left, y), Pt(a.right, y)), Nib.BAND)
            }
            val y = if (style == "UNDERLINE") a.bottom - a.height * 0.1f else a.top + a.height * 0.55f
            return Stroke(Kind.PEN, color, 0.003f, 1f, listOf(Pt(a.left, y), Pt(a.right, y)), Nib.BAND)
        }

        override fun cancel() {
            preview { it.finish() }
            session.live = null
        }
    }

    private inner class Erase(private val page: Int, at: Offset) : Drag() {
        private val before = model.marksOf(page)
        private var strokes = before.strokes

        init {
            session.eraserCursor = at
            session.eraserRadius = settings.eraserSize * density
            erase(at)
        }

        private fun erase(at: Offset) {
            session.eraserCursor = at
            val radius = dp(page, settings.eraserSize)
            val p = toPage(page, at)
            fun rub(list: List<Stroke>) = if (settings.erasePartOnly) erasePart(list, p, radius) else eraseWhole(list, p, radius)
            strokes = if (!settings.eraseHighlightOnly) rub(strokes) else {
                val next = strokes.flatMap { if (it.kind == Kind.HIGHLIGHT) rub(listOf(it)) else listOf(it) }
                // The same list when nothing changed, so that nothing is saved.
                if (next.size == strokes.size && next.indices.all { next[it] === strokes[it] }) strokes else next
            }
            if (strokes !== before.strokes) model.marks[page] = before.copy(strokes = strokes)
        }

        @OptIn(ExperimentalComposeUiApi::class)
        override fun move(change: PointerInputChange) {
            change.historical.forEach { erase(it.position) }
            erase(change.position)
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            session.eraserCursor = null
            if (strokes !== before.strokes) model.commit(page, before, before.copy(strokes = strokes))
        }

        override fun cancel() {
            session.eraserCursor = null
            if (strokes !== before.strokes) model.marks[page] = before
        }
    }

    private inner class Notes(private val page: Int, private val at: Offset) : Drag() {
        private val before = model.marksOf(page)
        private val start = toPage(page, at)
        private val held = before.notes.lastOrNull { Painter.area(it).contains(start) }
        private var after: PageMarks? = null
        private var moved = false

        override fun move(change: PointerInputChange) {
            val note = held ?: return
            if (!moved && (change.position - at).getDistance() < 12 * density) return
            moved = true
            val p = toPage(page, change.position)
            val shifted = note.copy(x = note.x + p.x - start.x, y = note.y + p.y - start.y)
            after = before.copy(notes = before.notes.map { if (it.id == note.id) shifted else it })
            model.marks[page] = after!!
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            val changed = after
            when {
                changed != null -> model.commit(page, before, changed)
                !tap -> Unit
                held != null && (held.type == NoteType.TEXT || held.type == NoteType.STICKY) -> model.startTyping(page, held)
                held?.type == NoteType.IMAGE -> {
                    // Picked up, to be moved, resized or deleted like any selection.
                    model.settings.tool = Tool.SELECT
                    session.selection = Selection(page, emptySet(), setOf(held.id))
                }
                held != null -> session.draft = Draft(page, held, false)
                // A tap outside the box being typed in finishes it.
                session.composing != null -> model.finishTyping()
                peel(page, start) -> Unit
                else -> model.startTyping(page, newText(start))
            }
        }

        override fun cancel() {
            if (after != null) model.marks[page] = before
        }
    }

    /** A note is paper to write across; on a PDF the box starts where the page was tapped. */
    private fun newText(at: Pt): Note {
        val paper = open.book.isNote
        val x = if (paper) 0.06f else at.x.coerceAtMost(0.65f)
        val width = if (paper) 0.88f else minOf(0.6f, 0.96f - x)
        return Note(System.currentTimeMillis(), NoteType.TEXT, x, (at.y - 0.015f).coerceAtLeast(0f), width, size = 0.032f)
    }

    private fun select(page: Int, at: Offset): Drag {
        val p = toPage(page, at)
        val marks = model.marksOf(page)
        val selection = session.selection?.takeIf { it.page == page }
        val area = selection?.let { selectionArea(marks, it, Painter::area) }
        if (selection != null && area != null) {
            val reach = dp(page, 24f)
            if (hypot(p.x - (area.left + area.right) / 2, p.y - turnHandle(area, dp(page, 1f))) < reach) {
                return Change(page, selection, area, p, false, turning = true)
            }
            if (hypot(p.x - area.right, p.y - area.bottom) < reach) return Change(page, selection, area, p, true)
            if (area.grow(dp(page, 8f)).contains(p)) return Change(page, selection, area, p, false)
        }
        return Lasso(page, p)
    }

    /** Moves or resizes what is selected. */
    private inner class Change(
        private val page: Int,
        private val selection: Selection,
        private val area: Area,
        private val start: Pt,
        private val resize: Boolean,
        private val turning: Boolean = false,
    ) : Drag() {
        private val before = model.marksOf(page)
        private var after: PageMarks? = null

        private val cx = (area.left + area.right) / 2
        private val cy = (area.top + area.bottom) / 2

        /** Set once two fingers have turned it; the finger left behind must not drag it off. */
        private var degrees: Float? = null

        private fun turn(by: Float) {
            after = turnSelection(before, selection, cx, cy, settledAngle(by), Painter::area)
            model.marks[page] = after!!
        }

        /** Two fingers turn the selection, the way they turn the ruler. */
        override fun twist(pan: Offset, rotation: Float): Boolean {
            val total = (degrees ?: 0f) + rotation
            degrees = total
            turn(total)
            return true
        }

        private fun angleOf(p: Pt) = Math.toDegrees(kotlin.math.atan2(p.y - cy, p.x - cx).toDouble()).toFloat()

        override fun move(change: PointerInputChange) {
            if (degrees != null) return
            val p = toPage(page, change.position)
            if (turning) return turn(angleOf(p) - angleOf(start))
            after = if (resize) {
                val from = hypot(start.x - area.left, start.y - area.top).coerceAtLeast(0.001f)
                val k = (hypot(p.x - area.left, p.y - area.top) / from).coerceIn(0.2f, 5f)
                transform(before, selection, area.left, area.top, k, 0f, 0f)
            } else {
                transform(before, selection, 0f, 0f, 1f, p.x - start.x, p.y - start.y)
            }
            model.marks[page] = after!!
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            after?.let { model.commit(page, before, it) }
        }

        override fun cancel() {
            if (after != null) model.marks[page] = before
        }
    }

    private inner class Lasso(private val page: Int, private val start: Pt) : Drag() {
        private val points = arrayListOf(start)

        override fun move(change: PointerInputChange) {
            points += toPage(page, change.position)
            session.lasso = page to ArrayList(points)
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            session.lasso = null
            val marks = model.marksOf(page)
            val found = if (tap) {
                val note = marks.notes.lastOrNull { Painter.area(it).contains(start) }
                val stroke = marks.strokes.indexOfLast { it.isHit(start, dp(page, 10f)) }
                Selection(
                    page,
                    if (note == null && stroke >= 0) setOf(stroke) else emptySet(),
                    setOfNotNull(note?.id),
                )
            } else {
                lassoSelect(page, marks, points, Painter::area)
            }
            session.selection = found.takeUnless { it.isEmpty }
        }

        override fun cancel() {
            session.lasso = null
        }
    }

    /** Drags a box around part of a page, to pin it or save it as a picture. */
    private inner class Cut(private val page: Int, at: Offset, private val tool: Tool) : Drag() {
        private val start = toPage(page, at)

        override fun move(change: PointerInputChange) {
            session.box = page to Area.around(start, toPage(page, change.position))
        }

        override fun end(tap: Boolean, change: PointerInputChange) {
            val area = session.box?.second
            session.box = null
            if (tap || area == null) return
            settings.tool = Tool.READ
            model.capture(page, area) { bitmap ->
                if (tool == Tool.PIN) {
                    val pin = Pin(System.currentTimeMillis(), bitmap, 220 * density, Offset(24 * density, 24 * density))
                    model.openFloating(Floating.PIN) {
                        session.pins.forEach { it.folded = true }
                        session.pins.add(pin)
                    }
                } else {
                    session.shared = bitmap
                }
            }
        }

        override fun cancel() {
            session.box = null
        }
    }
}

/** Where the turning handle sits: just above the selection, or below it at the top of a page. */
fun turnHandle(area: Area, dp: Float) = if (area.top > 40 * dp) area.top - 28 * dp else area.bottom + 28 * dp
