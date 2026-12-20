package app.inkpdf.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** What the "Check for updates" dialog is showing. */
sealed interface UpdateState {
    object Checking : UpdateState
    class Newer(val release: Updates.Release) : UpdateState
    class Current(val installed: String) : UpdateState
    class Failed(val reason: String) : UpdateState
}

/**
 * Asks GitHub for the newest published release. This is the only thing in the app that uses the
 * internet, and it runs only when the person taps "Check for updates". Nothing about them is sent.
 */
object Updates {
    const val REPO = "JoyfulAs/JoyfulNotes-p"

    class Release(val version: String, val tag: String, val apkUrl: String, val pageUrl: String)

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

    /** Blocking; call it off the main thread. */
    fun check(installed: String): UpdateState {
        return try {
            val connection = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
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
                var apk = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        val link = asset.optString("browser_download_url")
                        // The release carries the normal APK and a debug one; the normal one is for updating.
                        if (name.endsWith(".apk") && !name.contains("debug", ignoreCase = true) && apk.isEmpty()) apk = link
                    }
                }
                UpdateState.Newer(Release(version, tag, apk.ifEmpty { page }, page))
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            UpdateState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}
