package app.inkpdf.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Records and plays voice notes kept in the app's private storage. */
class Voice(private val context: Context) {
    private val folder = File(context.filesDir, "audio").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var name: String? = null

    fun start(): Boolean = runCatching {
        stopPlaying()
        val file = "voice-${System.currentTimeMillis()}.m4a"
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        recorder = r
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setOutputFile(File(folder, file).path)
        r.prepare()
        r.start()
        name = file
    }.onFailure { stop() }.isSuccess

    /** Ends a recording and returns its file name, or null if nothing usable was recorded. */
    fun stop(): String? {
        val r = recorder ?: return null
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        return name.takeIf { ok }
    }

    fun play(file: String) {
        stopPlaying()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(File(folder, file).path)
                prepare()
                start()
            }
        }
    }

    fun stopPlaying() {
        player?.release()
        player = null
    }

    fun release() {
        stop()
        stopPlaying()
    }
}
