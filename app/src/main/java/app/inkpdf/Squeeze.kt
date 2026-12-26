package app.inkpdf

import app.inkpdf.pdf.CompressLevel
import app.inkpdf.pdf.PdfDoc
import java.io.File

/** Where "Compress file" has got to with the open book. */
sealed class Squeeze {
    /** Picking how hard to compress; [error] says why the last try gave nothing. */
    class Choosing(val error: Pair<String, String>? = null) : Squeeze()

    class Working(val level: CompressLevel) : Squeeze()

    /** Made and waiting for a decision. [before] is the file as it is, [after] the smaller one. */
    class Ready(
        val level: CompressLevel, val file: File, val before: PdfDoc, val after: PdfDoc,
        val sizeBefore: Long, val sizeAfter: Long, val pagesAsPictures: Int,
    ) : Squeeze()
}
