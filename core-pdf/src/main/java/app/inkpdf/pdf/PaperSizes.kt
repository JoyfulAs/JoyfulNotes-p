package app.inkpdf.pdf

import app.inkpdf.model.PageOp
import app.inkpdf.model.PageRef
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File

/**
 * Gives blank and lined pages that have no size of their own the size they have now (or, for pages
 * about to be added, the size of the page they follow). Without this their size is taken from
 * whichever page happens to precede them, so rotating or moving that page reshapes them under
 * their ink. [built] is the PDF for [plan] and is only opened when something needs a size.
 */
fun pinPaperSizes(plan: List<PageRef>, op: PageOp, built: () -> File): Pair<List<PageRef>, PageOp> {
    fun unsized(ref: PageRef) =
        (ref.source == PageRef.BLANK || ref.source == PageRef.LINED) && (ref.widthPt <= 0f || ref.heightPt <= 0f)
    val adding = (op as? PageOp.Add)?.pages.orEmpty().any(::unsized)
    if (plan.none(::unsized) && !adding) return plan to op

    return PDDocument.load(built(), MemoryUsageSetting.setupTempFileOnly()).use { doc ->
        fun sized(ref: PageRef, page: Int, turn: Int): PageRef {
            if (!unsized(ref) || page !in 0 until doc.numberOfPages) return ref
            val shown = Frame(doc.getPage(page))
            val (w, h) = if (turn % 2 == 0) shown.width to shown.height else shown.height to shown.width
            // Outside the range a saved plan accepts: leave it following its neighbour.
            if (w !in 1f..1440f || h !in 1f..1440f) return ref
            return ref.copy(widthPt = w, heightPt = h)
        }
        val pinned = plan.mapIndexed { i, ref -> sized(ref, i, ref.turn) }
        val next = if (op is PageOp.Add) {
            op.copy(pages = op.pages.map { sized(it, (op.at - 1).coerceIn(0, plan.lastIndex), 0) })
        } else op
        pinned to next
    }
}
