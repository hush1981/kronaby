package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.notifications.HandTarget
import io.github.jonassjoh.kronaby.core.schedules.TimedReminder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimedReminderTest {
    @Test
    fun remindersFallOnEveryIntervalInsideTheWindow() {
        val reminder = TimedReminder(true, intervalMinutes = 90, fromHour = 8, toHour = 20)
        // Before the window: the first one is an interval after its start.
        assertEquals(9 * 60 + 30 - 7 * 60, reminder.minutesUntilNext(7 * 60))
        assertEquals(90, reminder.minutesUntilNext(8 * 60))
        assertEquals(1, reminder.minutesUntilNext(9 * 60 + 29))
        assertEquals(90, reminder.minutesUntilNext(9 * 60 + 30))
        // The last one is at 20:00; after it, tomorrow's first at 09:30.
        assertEquals(30, reminder.minutesUntilNext(19 * 60 + 30))
        assertEquals(13 * 60 + 30, reminder.minutesUntilNext(20 * 60))
        assertEquals(9 * 60 + 31, reminder.minutesUntilNext(23 * 60 + 59))
    }

    @Test
    fun anIntervalLongerThanTheWindowNeverReminds() {
        assertNull(TimedReminder(true, intervalMinutes = 240, fromHour = 9, toHour = 12).minutesUntilNext(600))
    }

    @Test
    fun handsAreOptional() {
        assertNull(TimedReminder().hands)
        assertEquals(HandTarget(3, null), TimedReminder(hourHand = 3).hands)
        assertEquals(HandTarget(12, 6), TimedReminder(hourHand = 12, minuteHand = 6).hands)
    }
}
