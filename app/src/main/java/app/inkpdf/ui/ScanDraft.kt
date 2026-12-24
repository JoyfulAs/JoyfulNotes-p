package app.inkpdf.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.inkpdf.model.Crop
import app.inkpdf.model.ScanLook
import java.io.File

/** A scanned picture, how many quarter turns it has been given and where its page is. */
data class ScanPage(val file: File, val turn: Int = 0, val crop: Crop = Crop.WHOLE)

/** A scan that has not been saved as a PDF yet. */
class ScanDraft(name: String) {
    val pages = mutableStateListOf<ScanPage>()
    var look by mutableStateOf(ScanLook.ORIGINAL)
    var cards by mutableStateOf(false)
    var name by mutableStateOf(name)

    fun turn(index: Int) {
        pages[index] = pages[index].copy(turn = (pages[index].turn + 1) % 4)
    }

    fun move(from: Int, to: Int) {
        if (from in pages.indices && to in pages.indices) pages.add(to, pages.removeAt(from))
    }
}
