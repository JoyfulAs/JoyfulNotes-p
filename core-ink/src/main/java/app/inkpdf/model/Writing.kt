package app.inkpdf.model

/** Character styles of typed writing, combined as bits. */
object TextStyleBits {
    const val BOLD = 1
    const val ITALIC = 2
    const val UNDERLINE = 4
    const val STRIKE = 8
    const val MARK = 16
}

/** The kind of list a typed line belongs to. It is written at the start of the line itself. */
enum class ListKind { NONE, BULLET, NUMBER, CHECK }

/** A stretch of characters that look the same. */
data class Run(val length: Int, val bits: Int)

/** Typed writing while it is being edited: the words, how each stretch looks and where the cursor is. */
data class Writing(val text: String, val runs: List<Run>, val start: Int, val end: Int)

object Typing {
    const val BULLET = "• "
    const val UNCHECKED = "☐ "
    const val CHECKED = "☑ "
    private val number = Regex("^(\\d{1,4})\\. ")

    /** One entry of bits for every character. */
    fun spread(runs: List<Run>, length: Int): IntArray {
        val out = IntArray(length)
        var at = 0
        for (run in runs) {
            val to = minOf(length, at + run.length)
            if (to > at) out.fill(run.bits, at, to)
            at = to
        }
        return out
    }

    /** Plain stretches at the end are left out, so unstyled writing stores nothing. */
    fun pack(bits: IntArray): List<Run> {
        val out = ArrayList<Run>()
        var from = 0
        for (i in 1..bits.size) {
            if (i == bits.size || bits[i] != bits[from]) {
                out += Run(i - from, bits[from])
                from = i
            }
        }
        if (out.lastOrNull()?.bits == 0) out.removeAt(out.lastIndex)
        return out
    }

    /**
     * Carries the styles across one edit of the text. What was typed takes [typing]; everything
     * before and after it keeps its own look. [cursor] says where the edit ended, which settles
     * the cases where the same letter is typed next to itself.
     */
    fun restyle(old: String, new: String, runs: List<Run>, typing: Int, cursor: Int = new.length): List<Run> {
        if (old == new) return runs
        var tail = 0
        val maxTail = minOf(old.length, new.length - cursor.coerceIn(0, new.length))
        while (tail < maxTail && old[old.length - 1 - tail] == new[new.length - 1 - tail]) tail++
        var head = 0
        val maxHead = minOf(old.length, new.length) - tail
        while (head < maxHead && old[head] == new[head]) head++
        val before = spread(runs, old.length)
        val after = IntArray(new.length) { typing }
        before.copyInto(after, 0, 0, head)
        before.copyInto(after, new.length - tail, old.length - tail, old.length)
        return pack(after)
    }

    /** Turns [bit] on for the selection, or off when all of it already has it. */
    fun toggle(w: Writing, bit: Int): Writing {
        val from = minOf(w.start, w.end).coerceIn(0, w.text.length)
        val to = maxOf(w.start, w.end).coerceIn(0, w.text.length)
        if (from == to) return w
        val bits = spread(w.runs, w.text.length)
        val on = (from until to).all { bits[it] and bit != 0 }
        for (i in from until to) bits[i] = if (on) bits[i] and bit.inv() else bits[i] or bit
        return w.copy(runs = pack(bits))
    }

    /** The style the next typed letter should take: that of the letter before the cursor. */
    fun styleAt(w: Writing): Int {
        val at = minOf(w.start, w.end)
        if (at <= 0 || at > w.text.length || w.text.getOrNull(at - 1) == '\n') return 0
        return spread(w.runs, w.text.length)[at - 1]
    }

    private fun lineStart(text: String, at: Int) = text.lastIndexOf('\n', at - 1).let { if (at <= 0) 0 else it + 1 }

    private fun markerOf(line: String): String = when {
        line.startsWith(BULLET) -> BULLET
        line.startsWith(UNCHECKED) -> UNCHECKED
        line.startsWith(CHECKED) -> CHECKED
        else -> number.find(line)?.value.orEmpty()
    }

    fun kindOf(marker: String) = when (marker) {
        "" -> ListKind.NONE
        BULLET -> ListKind.BULLET
        UNCHECKED, CHECKED -> ListKind.CHECK
        else -> ListKind.NUMBER
    }

    /** The list the cursor's line is in. */
    fun listAt(w: Writing): ListKind {
        val from = lineStart(w.text, w.start.coerceIn(0, w.text.length))
        return kindOf(markerOf(w.text.substring(from)))
    }

    private fun replace(w: Writing, from: Int, to: Int, with: String): Writing {
        val text = w.text.substring(0, from) + with + w.text.substring(to)
        val bits = spread(w.runs, w.text.length)
        val next = IntArray(text.length)
        bits.copyInto(next, 0, 0, from)
        bits.copyInto(next, from + with.length, to, w.text.length)
        fun move(at: Int) = when {
            at < from -> at
            at >= to -> at - (to - from) + with.length
            else -> from + with.length
        }
        return Writing(text, pack(next), move(w.start), move(w.end))
    }

    /** Puts the cursor's line in a list of [kind], or takes it out if it is in one already. */
    fun list(w: Writing, kind: ListKind): Writing {
        val from = lineStart(w.text, w.start.coerceIn(0, w.text.length))
        val old = markerOf(w.text.substring(from))
        val marker = if (kindOf(old) == kind) "" else when (kind) {
            ListKind.NONE -> ""
            ListKind.BULLET -> BULLET
            ListKind.CHECK -> UNCHECKED
            ListKind.NUMBER -> {
                val above = if (from > 0) markerOf(w.text.substring(lineStart(w.text, from - 1), from - 1)) else ""
                val last = number.find(above)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                "${last + 1}. "
            }
        }
        return replace(w, from, from + old.length, marker)
    }

    /** Ticks or unticks the box of the cursor's line. */
    fun tick(w: Writing): Writing {
        val from = lineStart(w.text, w.start.coerceIn(0, w.text.length))
        return when (markerOf(w.text.substring(from))) {
            UNCHECKED -> replace(w, from, from + UNCHECKED.length, CHECKED)
            CHECKED -> replace(w, from, from + CHECKED.length, UNCHECKED)
            else -> w
        }
    }

    /** After Enter a list carries on; Enter on an empty item ends it. */
    fun carryOn(old: Writing, new: Writing): Writing {
        val at = new.start
        if (new.start != new.end || new.text.length != old.text.length + 1) return new
        if (at <= 0 || new.text.getOrNull(at - 1) != '\n') return new
        val from = lineStart(new.text, at - 1)
        val line = new.text.substring(from, at - 1)
        val marker = markerOf(line)
        if (marker.isEmpty()) return new
        if (line.length == marker.length) return replace(new, from, at, "")
        val next = when (kindOf(marker)) {
            ListKind.BULLET -> BULLET
            ListKind.CHECK -> UNCHECKED
            else -> "${(number.find(marker)?.groupValues?.get(1)?.toIntOrNull() ?: 0) + 1}. "
        }
        return replace(new, at, at, next).copy(start = at + next.length, end = at + next.length)
    }
}
