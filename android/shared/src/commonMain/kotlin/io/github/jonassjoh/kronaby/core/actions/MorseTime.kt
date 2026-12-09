package io.github.jonassjoh.kronaby.core.actions

/**
 * The time of day as Morse code for the watch's vibrator: four digits (hour, minute), one vibration pattern per
 * digit. A dash is three dots long, the pause inside a digit one dot (ITU-R M.1677).
 */
object MorseTime {
    const val DEFAULT_DOT_MILLIS = 120
    val DOT_MILLIS = 60..300

    // Digits are five signs: n dots then dashes for 1–5, n − 5 dashes then dots for 6–9, five dashes for 0.
    private fun signs(digit: Int): List<Boolean> = List(5) { index ->
        if (digit in 1..5) index >= digit else index < (digit + 5) % 10
    }

    /** On/off durations for one digit, starting and ending with a vibration; true in [signs] is a dash. */
    fun digit(digit: Int, dotMillis: Int = DEFAULT_DOT_MILLIS): List<Int> {
        require(digit in 0..9 && dotMillis in DOT_MILLIS)
        return signs(digit).flatMapIndexed { index, dash ->
            listOfNotNull(dotMillis.takeIf { index > 0 }, if (dash) dotMillis * 3 else dotMillis)
        }
    }

    fun patterns(hour: Int, minute: Int, dotMillis: Int = DEFAULT_DOT_MILLIS): List<List<Int>> {
        require(hour in 0..23 && minute in 0..59)
        return listOf(hour / 10, hour % 10, minute / 10, minute % 10).map { digit(it, dotMillis) }
    }

    /** The hour alone, without a leading zero: what the hourly chime plays (the minutes are always 00). */
    fun hourPatterns(hour: Int, dotMillis: Int = DEFAULT_DOT_MILLIS): List<List<Int>> {
        require(hour in 0..23)
        return listOfNotNull((hour / 10).takeIf { it > 0 }, hour % 10).map { digit(it, dotMillis) }
    }

    /** The silence between two digits: three dots, and a little more so the digits stay apart on a wrist. */
    fun digitGapMillis(dotMillis: Int = DEFAULT_DOT_MILLIS): Long = dotMillis * 5L
}
