package app.inkpdf

import java.io.File
import app.inkpdf.render.Painter
import app.inkpdf.render.Fonts
import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class JoyfulNotesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Fonts.init(assets)
        Painter.pictures = File(filesDir, "snips")
    }
}
