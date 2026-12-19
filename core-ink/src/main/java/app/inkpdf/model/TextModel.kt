package app.inkpdf.model

import java.text.Normalizer

data class Word(val text: String, val area: Area)

/** The words of one page, grouped into lines, in reading order. */
class PageText(val lines: List<List<Word>>) {
    val words = lines.flatten()
    val isEmpty get() = words.isEmpty()

    fun wordAt(p: Pt, slack: Float = 0.008f): Int? =
        words.indices.firstOrNull { words[it].area.grow(slack).contains(p) }

    fun text(from: Int = 0, to: Int = words.lastIndex): String {
        val range = minOf(from, to)..maxOf(from, to)
        var index = 0
        return lines.mapNotNull { line ->
            val part = line.filter { index++ in range }
            if (part.isEmpty()) null else part.joinToString(" ") { it.text }
        }.joinToString("\n")
    }

    /** Every match of [query], each as the areas to mark. */
    fun find(query: String): List<List<Area>> {
        val wanted = fold(query).trim()
        if (wanted.isEmpty()) return emptyList()
        val found = mutableListOf<List<Area>>()
        for (line in lines) {
            val joined = StringBuilder()
            val spans = line.map { word ->
                if (joined.isNotEmpty()) joined.append(' ')
                val start = joined.length
                joined.append(fold(word.text))
                Triple(word, start, joined.length)
            }
            var at = joined.indexOf(wanted)
            while (at >= 0) {
                val end = at + wanted.length
                found += spans.filter { it.second < end && it.third > at }.map { (word, start, stop) ->
                    val length = (stop - start).coerceAtLeast(1).toFloat()
                    var a = ((at - start) / length).coerceIn(0f, 1f)
                    var b = ((end - start) / length).coerceIn(0f, 1f)
                    if (isRtl(word.text)) a = (1 - b).also { b = 1 - a }
                    val box = word.area
                    Area(box.left + box.width * a, box.top, box.left + box.width * b, box.bottom)
                }
                at = joined.indexOf(wanted, end)
            }
        }
        return found
    }

    /** The part of each text line that a swipe passed over, as one band per line. */
    fun bands(points: List<Pt>): List<Area> {
        val dense = densify(points, 0.005f)
        return lines.mapNotNull { line ->
            if (line.isEmpty()) return@mapNotNull null
            val top = line.minOf { it.area.top }
            val bottom = line.maxOf { it.area.bottom }
            val left = line.minOf { it.area.left }
            val right = line.maxOf { it.area.right }
            val on = dense.filter { it.y in top..bottom && it.x in (left - 0.02f)..(right + 0.02f) }
            if (on.isEmpty()) return@mapNotNull null
            val from = on.minOf { it.x }.coerceAtLeast(left)
            val to = on.maxOf { it.x }.coerceAtMost(right)
            if (to - from < 0.004f) null else Area(from, top, to, bottom)
        }
    }
}

fun isRtl(text: String) = text.any { it in '֐'..'ࣿ' || it in 'יִ'..'ﻼ' }

/** Lower case, without Arabic vowel marks, with the alef forms made one. */
fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
    .replace(Regex("[ً-ٰٟـ]"), "")
    .replace(Regex("[آأإ]"), "ا")

/** Puts words that share a height on one line. */
fun groupLines(words: List<Word>): List<List<Word>> {
    val lines = mutableListOf<MutableList<Word>>()
    for (word in words) {
        val line = lines.lastOrNull()
        val last = line?.last()
        val middle = (word.area.top + word.area.bottom) / 2
        if (last != null && middle in last.area.top..last.area.bottom) line.add(word)
        else lines.add(mutableListOf(word))
    }
    return lines
}

/** One character and where it sits, or no area for characters that are not drawn. */
data class Glyph(val char: Char, val area: Area?)

/** Joins characters into words, breaking at spaces, new lines and wide gaps. */
fun wordsFrom(glyphs: List<Glyph>): List<Word> {
    val words = mutableListOf<Word>()
    val text = StringBuilder()
    var box: Area? = null

    fun flush() {
        val area = box
        if (text.isNotBlank() && area != null) words += Word(text.toString(), area)
        text.clear()
        box = null
    }

    for (glyph in glyphs) {
        val area = glyph.area
        if (glyph.char.isWhitespace() || glyph.char.isISOControl()) {
            flush()
            continue
        }
        val current = box
        if (area != null && current != null) {
            val middle = (area.top + area.bottom) / 2
            val gap = maxOf(0f, area.left - current.right, current.left - area.right)
            if (middle !in current.top..current.bottom || gap > current.height * 0.6f) flush()
        }
        text.append(glyph.char)
        if (area != null) {
            val old = box
            box = if (old == null) area else Area(
                minOf(old.left, area.left), minOf(old.top, area.top),
                maxOf(old.right, area.right), maxOf(old.bottom, area.bottom),
            )
        }
    }
    flush()
    return words
}
