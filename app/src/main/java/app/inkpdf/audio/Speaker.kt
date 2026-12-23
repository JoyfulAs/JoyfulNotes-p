package app.inkpdf.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import app.inkpdf.model.isRtl
import java.util.Locale

/** Reads text aloud, only with voices that work on the phone without a connection. */
class Speaker(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var waiting: (() -> Unit)? = null
    private var done: (() -> Unit)? = null
    private var turn = 0
    private val engine: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        main.post {
            if (ready) waiting?.invoke() else done?.invoke()
            waiting = null
        }
    }

    init {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                main.post { if (id == "$turn-last") done?.invoke() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                main.post { if (id == "$turn-last") done?.invoke() }
            }
        })
    }

    fun speak(text: String, onNoVoice: () -> Unit, onDone: () -> Unit) {
        done = onDone
        val say = say@{
            turn++
            val wanted = if (isRtl(text)) Locale("ar") else Locale.ENGLISH
            val voice = offlineVoice(wanted)
            // Never fall back to a voice that would send the text away to be spoken.
            if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
                onNoVoice()
                onDone()
                return@say
            }
            val parts = text.chunked(TextToSpeech.getMaxSpeechInputLength() - 1)
            parts.forEachIndexed { i, part ->
                val id = if (i == parts.lastIndex) "$turn-last" else "$turn-$i"
                engine.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id)
            }
        }
        if (ready) say() else waiting = say
    }

    private fun offlineVoice(wanted: Locale): Voice? = runCatching {
        val usable = engine.voices.orEmpty().filter {
            it.locale.language == wanted.language && !it.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }
        val usual = engine.defaultVoice?.name
        usable.firstOrNull { it.name == usual } ?: usable.maxByOrNull { it.quality }
    }.getOrNull()

    fun stop() {
        turn++
        waiting = null
        engine.stop()
    }

    fun release() {
        stop()
        engine.shutdown()
    }
}
