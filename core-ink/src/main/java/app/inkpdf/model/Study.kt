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

/**
 * How much of the signature the streak has written, from 0 to 1. Each day adds the same small length,
 * about a dot's worth on the first, and the hundredth finishes it. The y is written last.
 */
fun doodle(days: Int): Float = days.coerceIn(0, 100) / 100f

/** A book named in Arabic is read from right to left until its reader says otherwise. */
fun namedInArabic(name: String): Boolean =
    name.any { it.isLetter() && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
