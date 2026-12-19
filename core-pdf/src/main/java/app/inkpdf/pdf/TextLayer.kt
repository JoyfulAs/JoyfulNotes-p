package app.inkpdf.pdf

import app.inkpdf.model.PageText

/** Remembers the words of pages already read, for search, copying and snapping. */
class TextLayer(var doc: PdfDoc) {
    private val cache = HashMap<Int, PageText>()

    /** What has already been read, without waiting. */
    @Volatile
    var ready: Map<Int, PageText> = emptyMap()
        private set

    suspend fun page(index: Int): PageText {
        synchronized(cache) { cache[index] }?.let { return it }
        val text = doc.text(index) ?: return PageText(emptyList())
        synchronized(cache) {
            cache[index] = text
            ready = HashMap(cache)
        }
        return text
    }
}
