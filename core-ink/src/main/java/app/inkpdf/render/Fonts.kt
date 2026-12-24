package app.inkpdf.render

import android.content.res.AssetManager
import android.graphics.Typeface
import app.inkpdf.model.NoteFont

/** The typefaces packed inside the app, so they work offline. */
object Fonts {
    private var assets: AssetManager? = null
    private val loaded = HashMap<Int, Typeface>()

    fun init(from: AssetManager) {
        assets = from
    }

    @Synchronized
    fun typeface(font: Int): Typeface {
        loaded[font]?.let { return it }
        val file = NoteFont.entries.getOrNull(font)?.file ?: return Typeface.DEFAULT
        val source = assets ?: return Typeface.DEFAULT
        return Typeface.createFromAsset(source, "fonts/$file.ttf").also { loaded[font] = it }
    }
}
