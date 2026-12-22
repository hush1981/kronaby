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
    // Minutes after the start of the window at which the first reminder falls; 0 = one interval after the start.
    val offsetMinutes: Int = 0,
) {
    init {
        require(intervalMinutes in INTERVAL_MINUTES && fromHour in 0..23 && toHour in 1..24 && fromHour < toHour)
        require(pulses in PULSES && hourHand in HAND && minuteHand in HAND)
        require(offsetMinutes in OFFSET_MINUTES && offsetMinutes < intervalMinutes)
    }

    val hands: HandTarget? get() = HandTarget.of(hourHand.takeIf { it != 0 }, minuteHand.takeIf { it != 0 })

    /**
     * Minutes from [minuteOfDay] to the next reminder. Reminders fall on every interval after the first one, up
     * to and including the end of the window; after the last one the next is tomorrow's first. The first is an
     * interval after the start of the window, or [offsetMinutes] after it when set (hourly from 8 with 50 gives
     * 8:50, 9:50, …). Null when there is none inside the window.
     */
    fun minutesUntilNext(minuteOfDay: Int): Int? {
        require(minuteOfDay in 0 until MINUTES_PER_DAY)
        val end = toHour * 60
        val first = first()
        if (first > end) return null
        val next = if (minuteOfDay < first) {
            first
        } else {
            first + ((minuteOfDay - first) / intervalMinutes + 1) * intervalMinutes
        }
        return if (next <= end) next - minuteOfDay else MINUTES_PER_DAY - minuteOfDay + first
    }

    /** True when a reminder falls exactly on [minuteOfDay]. */
    fun dueAt(minuteOfDay: Int): Boolean {
        require(minuteOfDay in 0 until MINUTES_PER_DAY)
        val first = first()
        // A window that ends at 24 has its last reminder at midnight, which a clock reports as minute 0.
        val minute = if (minuteOfDay == 0 && toHour == 24) MINUTES_PER_DAY else minuteOfDay
        return enabled && minute in first..toHour * 60 && (minute - first) % intervalMinutes == 0
    }

    private fun first(): Int = fromHour * 60 + if (offsetMinutes > 0) offsetMinutes else intervalMinutes

    companion object {
        val INTERVAL_MINUTES = 15..240
        const val INTERVAL_STEP = 15
        val PULSES = 1..5
        val HAND = 0..12
        val OFFSET_MINUTES = 0..55
        const val OFFSET_STEP = 5
        private const val MINUTES_PER_DAY = 1440
    }
}
