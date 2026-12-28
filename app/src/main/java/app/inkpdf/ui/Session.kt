package app.inkpdf.ui

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import app.inkpdf.model.Area
import app.inkpdf.model.Note
import app.inkpdf.model.Pt
import app.inkpdf.model.Ruler
import app.inkpdf.model.Selection
import app.inkpdf.model.Stroke
import app.inkpdf.model.TapeQuiz
import app.inkpdf.pdf.FormField
import app.inkpdf.pdf.TextLayer

data class TextSelection(val page: Int, val from: Int, val to: Int)

/** One search result: a page and the areas to mark on it. */
data class Hit(val page: Int, val areas: List<Area>)

/** A note being written; [isNew] until it is first saved. */
data class Draft(val page: Int, val note: Note, val isNew: Boolean)

class Pin(val id: Long, val image: Bitmap, val width: Float, val at: Offset) {
    var folded by mutableStateOf(false) // put away as a small tab
}

/** What a long press has hold of, and where on the screen. */
sealed class Held(val at: Offset) {
    class OfRuler(at: Offset) : Held(at)
    class OfPage(val page: Int, at: Offset) : Held(at)
}

/** Everything about the open book that is not saved. */
class Session(val text: TextLayer) {
    var live by mutableStateOf<Pair<Int, Stroke>?>(null)
    var liveWidth = 0f // on-screen width of the page [live] is on, for the ruler's reading
    var eraserCursor by mutableStateOf<Offset?>(null)
    var eraserRadius by mutableFloatStateOf(24f)
    var front: FrontInk? = null // only while low-latency drawing is on
    var selection by mutableStateOf<Selection?>(null)
    var lasso by mutableStateOf<Pair<Int, List<Pt>>?>(null)
    var box by mutableStateOf<Pair<Int, Area>?>(null)
    var textSelection by mutableStateOf<TextSelection?>(null)
    var revealed by mutableStateOf(emptySet<Stroke>())
    var quiz by mutableStateOf<TapeQuiz?>(null)
    var toolBeforeQuiz: Tool? = null
    var inkView by mutableIntStateOf(0) // 0 everything, 1 hidden, 2 highlights only
    var draft by mutableStateOf<Draft?>(null)
    var composing by mutableStateOf<Composing?>(null) // text being typed on a page
    var fields by mutableStateOf(emptyList<FormField>())
    var field by mutableStateOf<FormField?>(null)
    val pins = mutableStateListOf<Pin>()
    var imageToSave by mutableStateOf<Bitmap?>(null)
    var readingLine by mutableStateOf(false)
    var speaking by mutableStateOf(false)
    var textView by mutableStateOf(false)
    var wheel by mutableStateOf(false) // the menu under the three dots
    var picking by mutableStateOf(false) // the next touch on the page takes its colour
    var pickAt by mutableStateOf<Offset?>(null) // where that finger is
    var picked by mutableStateOf<Int?>(null) // the colour under it
    var held by mutableStateOf<Held?>(null) // something held down, offering to be deleted

    var focus by mutableStateOf(false) // every control hidden
    var ruler by mutableStateOf<Ruler?>(null)
    var rulerOn by mutableStateOf(false)
    var shared by mutableStateOf<Bitmap?>(null) // a picture waiting to be shared, copied or saved

    var finding by mutableStateOf(false)
    var query by mutableStateOf("")
    var hits by mutableStateOf(emptyList<Hit>())
    var hit by mutableIntStateOf(0)
    var searched by mutableIntStateOf(0)
    var listHits by mutableStateOf(false)

    fun clearPicks() {
        selection = null
        textSelection = null
    }
}
