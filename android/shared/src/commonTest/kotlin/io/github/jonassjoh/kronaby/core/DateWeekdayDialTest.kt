package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialRequirement
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.dial.dialSlotPossible
import io.github.jonassjoh.kronaby.core.dial.returnToContent
import io.github.jonassjoh.kronaby.core.dial.weekdayNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DateWeekdayDialTest {
    private val feature = dialFeature(DialContent.DATE_WEEKDAY)
    private val settings = DialSettings(content = DialContent.DATE_WEEKDAY)

    @Test
    fun minuteHandShowsTheDayAndHourHandTheWeekday() {
        // The 17th on the fourth day of the week: minute 17 and hour 4.
        assertEquals(HandAngles(120, 102), feature.render(settings, DialInput(dayOfMonth = 17, weekdayNumber = 4)))
        assertEquals(HandAngles(30, 6), feature.render(settings, DialInput(dayOfMonth = 1, weekdayNumber = 1)))
        assertEquals(HandAngles(210, 186), feature.render(settings, DialInput(dayOfMonth = 31, weekdayNumber = 7)))
    }

    @Test
    fun withoutADateTheDialFallsBackInsteadOfShowingZero() {
        assertNull(feature.render(settings, DialInput()))
        assertNull(feature.render(settings, DialInput(dayOfMonth = 17)))
        assertNull(feature.render(settings, DialInput(weekdayNumber = 4)))
        assertNull(feature.render(settings, DialInput(dayOfMonth = 0, weekdayNumber = 4)))
        assertNull(feature.render(settings, DialInput(dayOfMonth = 32, weekdayNumber = 4)))
        assertNull(feature.render(settings, DialInput(dayOfMonth = 17, weekdayNumber = 8)))
        assertNull(feature.render(settings, DialInput(dayOfMonth = 17, weekdayNumber = 0)))
    }

    @Test
    fun drawnByThePhoneOnTheMainDialOnly() {
        assertEquals(DialRequirement.MAIN_HANDS, feature.requirement)
        assertNull(feature.nativeMode)
        // Needs writes from the phone, so Restore only cannot return to it.
        assertFalse(returnToContent(DialContent.DATE_WEEKDAY))
        assertTrue(dialSlotPossible(DialContent.DATE_WEEKDAY, 0))
        assertFalse(dialSlotPossible(DialContent.DATE_WEEKDAY, 1))
        assertFalse(dialSlotPossible(DialContent.DATE_WEEKDAY, 2))
        // Everything else is decided by the watch, not by the slot alone.
        assertTrue(DialContent.entries.filter { it != DialContent.DATE_WEEKDAY }.all { dialSlotPossible(it, 2) })
    }

    @Test
    fun weekdaysAreCountedFromTheFirstDayOfTheWeek() {
        // Week starting on Monday: Monday 1 … Sunday 7.
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), (1..7).map { weekdayNumber(it, 1) })
        // Week starting on Sunday: Sunday 1, Monday 2 … Saturday 7.
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 1), (1..7).map { weekdayNumber(it, 7) })
        // Week starting on Saturday: Saturday 1, Sunday 2, Monday 3.
        assertEquals(listOf(3, 4, 5, 6, 7, 1, 2), (1..7).map { weekdayNumber(it, 6) })
        assertFails { weekdayNumber(0, 1) }
        assertFails { weekdayNumber(1, 8) }
    }
}
