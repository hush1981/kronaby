package io.github.jonassjoh.kronaby.android.alarm

import io.github.jonassjoh.kronaby.android.app.WornWatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneAlarmTest {
    @Test
    fun dismissIsTheLastButtonAndSnoozeTheFirstOfSeveral() {
        assertEquals(1, alarmButton(2, snooze = false))
        assertEquals(0, alarmButton(2, snooze = true))
        assertEquals(0, alarmButton(1, snooze = false))
        // A single button is taken for Dismiss, never for Snooze.
        assertNull(alarmButton(1, snooze = true))
        assertNull(alarmButton(0, snooze = false))
    }

    @Test
    fun theWatchThatMovedLastIsTheWornOne() {
        var time = 1_000_000L
        val stored = mutableMapOf<Int, Long>()
        val worn = WornWatch({ stored[it] ?: 0 }, { slot, at -> stored[slot] = at }, { time })
        // No sign of movement at all: no watch loses its alarm.
        assertTrue(worn.worn(0, listOf(0, 1)))
        assertTrue(worn.worn(1, listOf(0, 1)))

        worn.moved(0)
        time += 60_000
        worn.moved(1)
        assertFalse(worn.worn(0, listOf(0, 1)))
        assertTrue(worn.worn(1, listOf(0, 1)))
        // The other watch is not connected: the remaining one rings whatever it did last.
        assertTrue(worn.worn(0, listOf(0)))

        // Kept across a restart, written at most every ten minutes.
        assertEquals(mapOf(0 to 1_000_000L, 1 to 1_060_000L), stored)
        time += 60_000
        worn.moved(1)
        assertEquals(1_060_000L, stored[1])
        val restarted = WornWatch({ stored[it] ?: 0 }, { _, _ -> }, { time })
        assertTrue(restarted.worn(1, listOf(0, 1)))
        assertFalse(restarted.worn(0, listOf(0, 1)))
    }
}
