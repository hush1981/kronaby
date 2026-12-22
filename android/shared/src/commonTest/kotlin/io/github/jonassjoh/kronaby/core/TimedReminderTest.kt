package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.notifications.HandTarget
import io.github.jonassjoh.kronaby.core.schedules.TimedReminder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
    fun anOffsetFixesTheMinuteOfTheFirstReminder() {
        // Hourly from 8 to 22 with 50: 8:50, 9:50, … 21:50.
        val move = TimedReminder(true, intervalMinutes = 60, fromHour = 8, toHour = 22, offsetMinutes = 50)
        assertEquals(50, move.minutesUntilNext(8 * 60))
        assertEquals(60, move.minutesUntilNext(8 * 60 + 50))
        assertEquals(1, move.minutesUntilNext(13 * 60 + 49))
        assertEquals(11 * 60, move.minutesUntilNext(21 * 60 + 50))
        assertEquals(true, move.dueAt(13 * 60 + 50))
        assertEquals(false, move.dueAt(14 * 60))
        assertEquals(false, move.dueAt(7 * 60 + 50))
        assertEquals(false, move.dueAt(22 * 60 + 50))
        assertEquals(false, move.copy(enabled = false).dueAt(13 * 60 + 50))
        // Without an offset the first one stays an interval after the start.
        val plain = TimedReminder(true, intervalMinutes = 90, fromHour = 8, toHour = 20)
        assertEquals(true, plain.dueAt(9 * 60 + 30))
        assertEquals(true, plain.dueAt(20 * 60))
        assertEquals(false, plain.dueAt(8 * 60))
        assertFailsWith<IllegalArgumentException> { TimedReminder(intervalMinutes = 15, offsetMinutes = 15) }
    }

    @Test
    fun aWindowUntilMidnightEndsWithAReminderAtMidnight() {
        val reminder = TimedReminder(true, intervalMinutes = 60, fromHour = 8, toHour = 24)
        assertEquals(1, reminder.minutesUntilNext(23 * 60 + 59))
        assertEquals(true, reminder.dueAt(0))
        assertEquals(false, reminder.dueAt(60))
        assertEquals(false, reminder.copy(enabled = false).dueAt(0))
        assertEquals(false, reminder.copy(toHour = 23).dueAt(0))
        // The last one is at 23:50 here.
        assertEquals(false, reminder.copy(offsetMinutes = 50).dueAt(0))
    }

    @Test
    fun everyReminderTheAlarmIsSetForIsDueWhenItGoesOff() {
        for (interval in listOf(15, 60, 90, 240)) {
            for (toHour in listOf(12, 23, 24)) {
                for (offset in listOf(0, 10)) {
                    val reminder = TimedReminder(true, interval, fromHour = 0, toHour = toHour, offsetMinutes = offset)
                    for (minute in 0 until 1440) {
                        val next = (minute + (reminder.minutesUntilNext(minute) ?: continue)) % 1440
                        assertEquals(true, reminder.dueAt(next), "$reminder at $next")
                    }
                }
            }
        }
    }

    @Test
    fun handsAreOptional() {
        assertNull(TimedReminder().hands)
        assertEquals(HandTarget(3, null), TimedReminder(hourHand = 3).hands)
        assertEquals(HandTarget(12, 6), TimedReminder(hourHand = 12, minuteHand = 6).hands)
    }
}
