package app.inkpdf.model

/**
 * One page of an edited book: where it comes from and how far it has been turned.
 * [source] is [ORIGINAL], [BLANK], [LINED] or the name of an added file.
 */
data class PageRef(
    val source: String,
    val index: Int = 0,
    val turn: Int = 0,
    /** RGB paper color for app-created blank or lined pages. */
    val backgroundArgb: Int = 0xFFFFFF,
    /** Optional page size in PDF points; zero keeps the surrounding page size. */
    val widthPt: Float = 0f,
    val heightPt: Float = 0f,
) {
    companion object {
        const val ORIGINAL = "o"
        const val BLANK = "blank"
        const val LINED = "lined"
        const val GRID = "grid"
        const val DOTS = "dots"

        /** The pages JoyfulNotes draws itself. */
        val PAPERS = setOf(BLANK, LINED, GRID, DOTS)
    }
}

/** A change to the pages of a book. Pages count from 0. */
sealed class PageOp {
    data class Add(val at: Int, val pages: List<PageRef>) : PageOp()
    data class Delete(val page: Int) : PageOp()
    data class Move(val from: Int, val to: Int) : PageOp()
    data class Rotate(val page: Int, val right: Boolean) : PageOp()
    data class Style(val page: Int, val template: String, val backgroundArgb: Int) : PageOp()
    data class StyleAll(val template: String, val backgroundArgb: Int) : PageOp()
}

object Pages {
    fun original(count: Int) = List(count) { PageRef(PageRef.ORIGINAL, it) }

    fun encode(plan: List<PageRef>) = plan.joinToString("\n") {
        "${it.source}\t${it.index}\t${it.turn}\t${it.backgroundArgb}\t${it.widthPt}\t${it.heightPt}"
    }

    /** Reads old three-column plans as well as plans with saved paper settings. */
    fun decode(text: String): List<PageRef> = text.lines().filter { it.isNotBlank() }.map { line ->
        val fields = line.split("\t")
        require(fields.size in 3..6) { "Invalid page plan." }
        PageRef(
            source = fields[0],
            index = fields[1].toInt(),
            turn = fields[2].toInt(),
            backgroundArgb = fields.getOrNull(3)?.toInt() ?: 0xFFFFFF,
            widthPt = fields.getOrNull(4)?.toFloat() ?: 0f,
            heightPt = fields.getOrNull(5)?.toFloat() ?: 0f,
        ).also {
            // Plans can come back from a user-selected backup. Never treat an arbitrary source as
            // a filename: added PDFs are always stored as add-<timestamp> inside the books folder.
            require(
                it.source == PageRef.ORIGINAL ||
                    it.source in PageRef.PAPERS ||
                    it.source.matches(Regex("add-\\d+"))
            ) { "Invalid page source." }
            require(it.index >= 0)
            require(it.turn in 0..3)
            require(it.backgroundArgb in 0..0xFFFFFF)
            require(it.widthPt.isFinite() && it.heightPt.isFinite())
            require(it.widthPt in 0f..1440f && it.heightPt in 0f..1440f)
        }
    }.also { decoded ->
        require(decoded.isNotEmpty()) { "Page plan cannot be empty." }
        // The same source PDF page must never appear twice in a plan. Blank and lined pages may
        // repeat because each one is a separate generated page, not a source-file reference.
        val sourcePages = decoded.filter { it.source == PageRef.ORIGINAL || it.source.startsWith("add-") }
        val references = sourcePages.map { it.source to it.index }
        require(references.distinct().size == references.size) { "A source page is referenced more than once." }
    }

    fun canStyle(plan: List<PageRef>, page: Int): Boolean =
        page in plan.indices && plan[page].source in PageRef.PAPERS

    /** Only pages created inside JoyfulNotes may be deleted; source PDF pages are protected. */
    fun canDelete(plan: List<PageRef>, page: Int): Boolean =
        plan.size > 1 && page in plan.indices && plan[page].source != PageRef.ORIGINAL

    fun apply(plan: List<PageRef>, op: PageOp): List<PageRef> {
        val out = plan.toMutableList()
        when (op) {
            is PageOp.Add -> out.addAll(op.at.coerceIn(0, out.size), op.pages)
            is PageOp.Delete -> if (canDelete(out, op.page)) out.removeAt(op.page)
            is PageOp.Move -> if (op.from in out.indices && op.to in out.indices && op.from != op.to) {
                out.add(op.to, out.removeAt(op.from))
            }
            is PageOp.Rotate -> if (op.page in out.indices) {
                out[op.page] = out[op.page].let { it.copy(turn = (it.turn + if (op.right) 1 else 3) % 4) }
            }
            is PageOp.Style -> if (canStyle(out, op.page)) {
                require(op.template in PageRef.PAPERS)
                require(op.backgroundArgb in 0..0xFFFFFF)
                out[op.page] = out[op.page].copy(source = op.template, backgroundArgb = op.backgroundArgb)
            }
            is PageOp.StyleAll -> {
                require(op.template in PageRef.PAPERS)
                require(op.backgroundArgb in 0..0xFFFFFF)
                out.indices.filter { canStyle(out, it) }.forEach { index ->
                    out[index] = out[index].copy(source = op.template, backgroundArgb = op.backgroundArgb)
                }
            }
        }
        return out
    }

    /** Where the page that was at [page] is after [op], or null if it was deleted. */
    fun follow(page: Int, op: PageOp): Int? = when (op) {
        is PageOp.Add -> if (page >= op.at) page + op.pages.size else page
        is PageOp.Delete -> if (page == op.page) null else if (page > op.page) page - 1 else page
        is PageOp.Move -> when {
            page == op.from -> op.to
            page in (op.from + 1)..op.to -> page - 1
            page in op.to until op.from -> page + 1
            else -> page
        }
        is PageOp.Rotate, is PageOp.Style, is PageOp.StyleAll -> page
    }

    /**
     * The marks after [op]. [aspect] is height / width of a page before the change; it is needed to
     * turn ink together with its page.
     */
    fun remap(marks: Map<Int, PageMarks>, op: PageOp, aspect: (Int) -> Float): Map<Int, PageMarks> =
        buildMap {
            marks.forEach { (page, value) ->
                val to = follow(page, op) ?: return@forEach
                put(to, if (op is PageOp.Rotate && op.page == page) turn(value, aspect(page), op.right) else value)
            }
        }

    /**
     * Turns marks a quarter turn with their page. Positions are fractions of the page width, and the
     * new width is the old height. Notes stay upright; only their place moves.
     */
    fun turn(marks: PageMarks, aspect: Float, right: Boolean): PageMarks {
        fun point(x: Float, y: Float, f: Float) =
            if (right) Pt((aspect - y) / aspect, x / aspect, f) else Pt(y / aspect, (1f - x) / aspect, f)
        return PageMarks(
            marks.strokes.map { s ->
                Stroke(s.kind, s.color, s.width / aspect, s.alpha, s.points.map { point(it.x, it.y, it.f) }, s.nib, s.grade)
            },
            marks.notes.map { n ->
                val tall = if (n.type == NoteType.SIGNATURE || n.type == NoteType.IMAGE) n.w * n.ratio else n.size * 2f
                val middle = point(n.x + n.w / 2, n.y + tall / 2, 1f)
                val w = (n.w / aspect).coerceAtMost(1f)
                val size = n.size / aspect
                val h = tall / aspect
                n.copy(
                    x = (middle.x - w / 2).coerceIn(0f, 1f - w),
                    y = (middle.y - h / 2).coerceAtLeast(0f),
                    w = w,
                    size = size,
                    // Writing already turned by hand keeps its angle to the page.
                    angle = if (n.angle == 0f) 0f else settledAngle(n.angle + if (right) 90f else -90f),
                )
            },
        )
    }
}
