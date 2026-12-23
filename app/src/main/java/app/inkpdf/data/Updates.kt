package app.inkpdf.data

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What the update dialog is showing. */
sealed interface UpdateState {
    object Checking : UpdateState
    class Newer(val release: Updates.Release) : UpdateState
    class Downloading(val release: Updates.Release, val done: Float) : UpdateState
    class Ready(val release: Updates.Release, val file: File) : UpdateState
    class Current(val installed: String) : UpdateState
    class Failed(val reason: String) : UpdateState
}

/**
 * Asks GitHub for the newest published release and downloads it. It runs when the person taps
 * "Check for updates", or once a day if they turned that on. Nothing about them is sent.
 */
object Updates {
    const val REPO = "JoyfulAs/JoyfulNotes-p"

    class Release(
        val version: String,
        val tag: String,
        /** Empty if the release has no APK; then only its page can be opened. */
        val apkUrl: String,
        val pageUrl: String,
        val notes: String = "",
        val size: Long = 0,
        /** As GitHub gives it, "sha256:...", or empty. */
        val digest: String = "",
    )

    /** "v0.903-b12" is version "0.903". */
    fun versionOf(tag: String): String = tag.trim().removePrefix("v").substringBefore('-')

    /** True when [latest] is a higher dotted version than [installed]: 0.910 beats 0.902, 1.0 beats 0.999. */
    fun isNewer(latest: String, installed: String): Boolean {
        val a = latest.split('.').map { it.toIntOrNull() ?: 0 }
        val b = installed.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun connect(link: String) = (URL(link).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000
        readTimeout = 20000
    }

    /** Blocking; call it off the main thread. */
    fun check(installed: String): UpdateState {
        return try {
            val connection = connect("https://api.github.com/repos/$REPO/releases/latest")
            try {
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                val code = connection.responseCode
                // 404 means nothing has been published yet, so this build is the newest there is.
                if (code == 404) return UpdateState.Current(installed)
                if (code !in 200..299) return UpdateState.Failed("GitHub answered $code")
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val tag = json.optString("tag_name")
                val version = versionOf(tag)
                if (version.isEmpty() || !isNewer(version, installed)) return UpdateState.Current(installed)
                val page = json.optString("html_url", "https://github.com/$REPO/releases/latest")
                var apk: JSONObject? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        // The release carries the normal APK and a debug one; the normal one is for updating.
                        if (name.endsWith(".apk") && !name.contains("debug", ignoreCase = true) && apk == null) apk = asset
                    }
                }
                val notes = json.optString("body").takeUnless { json.isNull("body") }.orEmpty()
                UpdateState.Newer(
                    Release(
                        version, tag, apk?.optString("browser_download_url").orEmpty(), page, notes.trim().take(2000),
                        apk?.optLong("size") ?: 0, apk?.takeUnless { it.isNull("digest") }?.optString("digest").orEmpty(),
                    )
                )
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            UpdateState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Saves the release's APK and checks it arrived whole. Blocking; throws on any failure. */
    fun download(release: Release, target: File, progress: (Float) -> Unit) {
        val connection = connect(release.apkUrl)
        try {
            require(connection.responseCode in 200..299) { "GitHub answered ${connection.responseCode}" }
            val total = if (release.size > 0) release.size else connection.contentLengthLong
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var shown = 0
            target.parentFile?.mkdirs()
            connection.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        hash.update(buffer, 0, n)
                        done += n
                        val percent = if (total > 0) (done * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            progress(percent / 100f)
                        }
                    }
                }
            }
            require(release.size <= 0 || done == release.size) { "The download was cut short" }
            val sum = "sha256:" + hash.digest().joinToString("") { "%02x".format(it) }
            require(release.digest.isEmpty() || release.digest.equals(sum, ignoreCase = true)) { "The download is damaged" }
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }
}
