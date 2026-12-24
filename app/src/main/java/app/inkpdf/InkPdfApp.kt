package app.inkpdf

import app.inkpdf.render.Fonts
import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class InkPdfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Fonts.init(assets)
    }
}
