package app.inkpdf.model

enum class NoteType { TEXT, STICKY, SIGNATURE, VOICE, IMAGE }

/**
 * Something placed on a page. [x], [y], [w] and [size] are fractions of the page width.
 * A signature keeps its lines in [lines], each inside a 1 x [ratio] box.
 * A picture cut from a file keeps its file name in [audio]; [ratio] is its height over its width.
 */
data class Note(
    val id: Long,
    val type: NoteType,
    val x: Float,
    val y: Float,
    val w: Float,
    val text: String = "",
    val color: Int = 0x161823,
    val size: Float = 0.028f,
    val lines: List<List<Pt>> = emptyList(),
    val ratio: Float = 0.4f,
    val audio: String? = null,
    /** How stretches of typed writing look; empty means all plain. */
    val runs: List<Run> = emptyList(),
    /** 0 starts at the edge the writing starts from, 1 is centred, 2 the other edge. */
    val align: Int = 0,
    /** Which typeface typed writing uses; 0 is the phone's own. See [NoteFont]. */
    val font: Int = 0,
    /** How far typed writing is turned, in degrees clockwise about the middle of its box. */
    val angle: Float = 0f,
)

/** The typefaces offered for typed writing. The order is stored, so only add at the end. */
enum class NoteFont(val title: String, val file: String?) {
    DEFAULT("Default", null),
    CAIRO("Cairo", "cairo"),
    KUFI("Kufi", "kufi"),
    EDU("Edu Hand", "edu"),
    PLAYFAIR("Playfair Display", "playfair"),
    ARVO("Arvo", "arvo"),
    GRAND_HOTEL("Grand Hotel", "grandhotel"),
    YOUNG_SERIF("Young Serif", "youngserif"),
}

data class PageMarks(val strokes: List<Stroke> = emptyList(), val notes: List<Note> = emptyList()) {
    val isEmpty get() = strokes.isEmpty() && notes.isEmpty()
}

/** Undo and redo of whole-page snapshots. Contents are immutable, so snapshots are cheap. */
class History(private val limit: Int = 100) {
    class Step(val page: Int, val before: PageMarks, val after: PageMarks)

    private val done = ArrayDeque<Step>()
    private val undone = ArrayDeque<Step>()

    val canUndo get() = done.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()

    fun push(page: Int, before: PageMarks, after: PageMarks) {
        done.addLast(Step(page, before, after))
        if (done.size > limit) done.removeFirst()
        undone.clear()
    }

    fun clear() {
        done.clear()
        undone.clear()
    }

    fun undo(): Step? = done.removeLastOrNull()?.also { undone.addLast(it) }
    fun redo(): Step? = undone.removeLastOrNull()?.also { done.addLast(it) }
}
