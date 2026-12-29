package app.inkpdf.model

/** A day counts towards the streak after this much reading. */
const val STREAK_SECONDS = 300

/**
 * Days in a row with enough reading, ending today. [seconds] maps a day number to time read.
 * Today not being there yet does not break the run.
 */
fun streak(seconds: Map<Long, Int>, today: Long): Int {
    fun counts(day: Long) = (seconds[day] ?: 0) >= STREAK_SECONDS
    var day = if (counts(today)) today else today - 1
    var run = 0
    while (counts(day)) {
        run++
        day--
    }
    return run
}

/** Whole minutes read on each of the last [count] days, oldest first and ending today. */
fun recentMinutes(seconds: Map<Long, Int>, today: Long, count: Int = 14): List<Int> =
    (count - 1 downTo 0).map { (seconds[today - it] ?: 0) / 60 }

/** A countdown such as 24:05. Never below zero. */
fun clock(seconds: Int): String {
    val left = seconds.coerceAtLeast(0)
    return "${left / 60}:${(left % 60).toString().padStart(2, '0')}"
}

/** What the streak has drawn so far: a dot for each early day, then pen strokes of the signature. */
data class Doodle(val dots: Int, val strokes: Int)

/** The days at which each further stroke is written. The last one, the y, waits for day 100. */
private val STROKE_DAYS = listOf(14, 21, 30, 45, 60, 80, 100)

fun doodle(days: Int): Doodle {
    val strokes = STROKE_DAYS.count { days >= it }
    return Doodle(if (strokes > 0) 0 else days.coerceIn(0, 7), strokes)
}

/** A book named in Arabic is read from right to left until its reader says otherwise. */
fun namedInArabic(name: String): Boolean =
    name.any { it.isLetter() && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
