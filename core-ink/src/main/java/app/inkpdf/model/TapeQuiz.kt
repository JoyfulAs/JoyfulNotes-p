package app.inkpdf.model

/** One strip of tape to be asked about. Its points stay the same list however it is graded. */
class TapeCard(val page: Int, val points: List<Pt>) {
    fun find(marks: PageMarks): Stroke? = marks.strokes.firstOrNull { it.kind == Kind.TAPE && it.points === points }
}

/** A run through the tapes of a book: where it is and how it has gone. */
data class TapeQuiz(
    val cards: List<TapeCard>,
    val missesOnly: Boolean = false,
    val at: Int = 0,
    val shown: Boolean = false,
    val knew: Int = 0,
    val missed: Int = 0,
) {
    val card: TapeCard? get() = cards.getOrNull(at)
    val done: Boolean get() = at >= cards.size

    fun reveal() = copy(shown = true)

    fun answer(known: Boolean) = if (done) this else copy(
        at = at + 1, shown = false,
        knew = knew + if (known) 1 else 0,
        missed = missed + if (known) 0 else 1,
    )

    companion object {
        /** Page by page, then down and across each one. */
        fun of(marks: Map<Int, PageMarks>, missesOnly: Boolean = false) = TapeQuiz(
            marks.keys.sorted().flatMap { page ->
                marks.getValue(page).strokes
                    .filter { it.kind == Kind.TAPE && (!missesOnly || it.grade == MISSED) }
                    .sortedWith(compareBy<Stroke> { it.bounds.top }.thenBy { it.bounds.left })
                    .map { TapeCard(page, it.points) }
            },
            missesOnly,
        )
    }
}
