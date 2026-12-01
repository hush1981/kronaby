package io.github.jonassjoh.kronaby.core.schedules

import io.github.jonassjoh.kronaby.core.notifications.HandTarget

/**
 * A reminder the phone sends to the watch at a fixed interval during part of the day (drink, move): a number of
 * pulses and, optionally, a position of the main hands by dial numbers 1–12 (0 = that hand is not used).
 */
data class TimedReminder(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
    val fromHour: Int = 8,
    val toHour: Int = 20,
    val pulses: Int = 2,
    val hourHand: Int = 0,
    val minuteHand: Int = 0,
) {
    init {
        require(intervalMinutes in INTERVAL_MINUTES && fromHour in 0..23 && toHour in 1..24 && fromHour < toHour)
        require(pulses in PULSES && hourHand in HAND && minuteHand in HAND)
    }

    val hands: HandTarget? get() = HandTarget.of(hourHand.takeIf { it != 0 }, minuteHand.takeIf { it != 0 })

    /**
     * Minutes from [minuteOfDay] to the next reminder. Reminders fall on every interval after the start of the
     * window, up to and including its end; after the last one the next is tomorrow's first. Null when the
     * interval is longer than the window, so there is none.
     */
    fun minutesUntilNext(minuteOfDay: Int): Int? {
        require(minuteOfDay in 0 until MINUTES_PER_DAY)
        val start = fromHour * 60
        val end = toHour * 60
        val first = start + intervalMinutes
        if (first > end) return null
        val next = if (minuteOfDay < first) {
            first
        } else {
            start + ((minuteOfDay - start) / intervalMinutes + 1) * intervalMinutes
        }
        return if (next <= end) next - minuteOfDay else MINUTES_PER_DAY - minuteOfDay + first
    }

    companion object {
        val INTERVAL_MINUTES = 15..240
        const val INTERVAL_STEP = 15
        val PULSES = 1..5
        val HAND = 0..12
        private const val MINUTES_PER_DAY = 1440
    }
}
