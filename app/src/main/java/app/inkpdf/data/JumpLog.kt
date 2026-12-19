package app.inkpdf.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One long jump between pages; pages count from 0. */
data class Jump(val time: Long, val book: String, val from: Int, val to: Int, val context: String)

/** The last 80 long jumps, newest first. */
class JumpLog(context: Context) {
    private val file = File(context.filesDir, "jumps.json")

    @Synchronized
    fun all(): List<Jump> = runCatching {
        val list = JSONArray(file.readText())
        List(list.length()) {
            val j = list.getJSONObject(it)
            Jump(j.getLong("time"), j.getString("book"), j.getInt("from"), j.getInt("to"), j.getString("context"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun add(jump: Jump) {
        val list = JSONArray()
        (listOf(jump) + all()).take(80).forEach {
            list.put(
                JSONObject().put("time", it.time).put("book", it.book).put("from", it.from)
                    .put("to", it.to).put("context", it.context)
            )
        }
        runCatching { file.writeText(list.toString()) }
    }

    @Synchronized
    fun clear() {
        file.delete()
    }
}
