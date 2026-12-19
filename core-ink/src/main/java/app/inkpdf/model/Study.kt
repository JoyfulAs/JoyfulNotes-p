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
