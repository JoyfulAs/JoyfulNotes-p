package app.inkpdf.data

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * Reads the words in a picture of a page, in Arabic and English, entirely on the phone. The language
 * files travel inside the app. All of it blocks and takes a few seconds.
 */
object Ocr {
    private val LANGUAGES = listOf("ara", "eng")

    @Synchronized
    fun read(context: Context, page: Bitmap): String {
        val folder = File(context.filesDir, "tessdata").apply { mkdirs() }
        for (language in LANGUAGES) {
            val target = File(folder, "$language.traineddata")
            if (target.exists()) continue
            // Written aside first, so a copy cut short is not mistaken for a whole file.
            val part = File(folder, "$language.part")
            context.assets.open("tessdata/$language.traineddata").use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(target)) { "The language file could not be saved." }
        }
        val engine = TessBaseAPI()
        try {
            check(engine.init(context.filesDir.path, LANGUAGES.joinToString("+"))) { "Text reading could not start." }
            engine.setImage(page)
            return engine.utF8Text.orEmpty().trim()
        } finally {
            engine.recycle()
        }
    }
}
