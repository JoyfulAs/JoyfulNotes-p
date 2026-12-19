package app.inkpdf.data

import app.inkpdf.model.Kind
import app.inkpdf.model.Nib
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.PageMarks
import app.inkpdf.model.Pt
import app.inkpdf.model.Stroke
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Reads the JSON files that versions before 0.871 saved, so nothing is lost on update. */
object Legacy {
    fun book(meta: File, pdf: File): BookEntity? = runCatching {
        val o = JSONObject(meta.readText())
        val opened = o.optLong("opened")
        BookEntity(
            meta.nameWithoutExtension, o.getString("name"), "", pdf.length(), opened, opened, o.optInt("page"),
            o.optInt("pages"), o.optBoolean("rtl"), o.optBoolean("starred"), o.optString("folder"), false, null, null,
        )
    }.getOrNull()

    fun marks(file: File): Map<Int, PageMarks> = runCatching {
        val root = JSONObject(file.readText())
        root.keys().asSequence().associate { key ->
            // Version 0.864 stored just the list of strokes for each page.
            val entry = root.get(key)
            val page = entry as? JSONObject
            val strokes = (entry as? JSONArray ?: page?.optJSONArray("s")).objects().map { o ->
                Stroke(
                    Kind.valueOf(o.getString("k")), o.getInt("c"),
                    o.getDouble("w").toFloat(), o.getDouble("a").toFloat(),
                    if (o.has("n")) points(o.getJSONArray("p")) else pairs(o.getJSONArray("p")), Nib.valueOf(o.optString("n", "BALL")),
                )
            }
            val notes = page?.optJSONArray("n").objects().map { o ->
                val lines = o.getJSONArray("l")
                Note(
                    o.getLong("id"), NoteType.valueOf(o.getString("t")),
                    o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getDouble("w").toFloat(),
                    o.getString("s"), o.getInt("c"), o.getDouble("z").toFloat(),
                    List(lines.length()) { points(lines.getJSONArray(it)) },
                    o.getDouble("r").toFloat(), o.optString("au").ifEmpty { null },
                )
            }
            key.toInt() to PageMarks(strokes, notes)
        }
    }.getOrDefault(emptyMap())

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { getJSONObject(it) }

    /** Stored as x, y, f triples. */
    private fun points(p: JSONArray) = List(p.length() / 3) {
        Pt(p.getDouble(it * 3).toFloat(), p.getDouble(it * 3 + 1).toFloat(), p.getDouble(it * 3 + 2).toFloat())
    }

    private fun pairs(p: JSONArray) =
        List(p.length() / 2) { Pt(p.getDouble(it * 2).toFloat(), p.getDouble(it * 2 + 1).toFloat()) }
}
