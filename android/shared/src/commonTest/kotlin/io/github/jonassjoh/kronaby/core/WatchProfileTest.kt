package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.profiles.AutomaticSwitch
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.profiles.ProfileSelection
import io.github.jonassjoh.kronaby.core.profiles.WatchProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchProfileTest {
    private val weekdays = 0b0111110
    private val work = WatchProfile("Work", days = weekdays, startMinute = 8 * 60, endMinute = 17 * 60)
    private val home = WatchProfile("Home", place = ProfilePlace(49.63, 8.36, 300))

    @Test
    fun timeWindowsRespectWeekdaysAndOvernight() {
        assertTrue(work.matches(9 * 60, 1, null))
        assertFalse(work.matches(9 * 60, 6, null))
        assertFalse(work.matches(18 * 60, 2, null))
        val night = WatchProfile("Night", days = 0b0000010, startMinute = 22 * 60, endMinute = 6 * 60)
        assertTrue(night.matches(23 * 60, 1, null))
        assertTrue(night.matches(5 * 60, 2, null))
        assertFalse(night.matches(5 * 60, 1, null))
    }

    @Test
    fun placesNeedAPositionInsideTheRadius() {
        assertTrue(home.matches(0, 3, 49.631 to 8.361))
        assertFalse(home.matches(0, 3, 49.70 to 8.36))
        assertFalse(home.matches(0, 3, null))
        assertFalse(WatchProfile("Manual").matches(0, 1, null))
    }

    @Test
    fun firstMatchingProfileWins() {
        assertEquals("Work", ProfileSelection.select(listOf(work, home), 9 * 60, 1, 49.63 to 8.36)?.name)
        assertEquals("Home", ProfileSelection.select(listOf(work, home), 20 * 60, 1, 49.63 to 8.36)?.name)
        assertNull(ProfileSelection.select(listOf(work, home), 20 * 60, 1, null))
    }

    @Test
    fun aRuleResultIsPutInUseOnlyWhenItChanges() {
        val switch = AutomaticSwitch()
        // After a start, a result already in use is left as it is (pushers changed by hand stay).
        assertFalse(switch.due("Work", "Work"))
        assertFalse(switch.due("Work", "Work"))
        // The rule ends, and holds again the next day: put in use again, though it is still marked in use.
        assertFalse(switch.due(null, "Work"))
        assertTrue(switch.due("Work", "Work"))
        switch.settle("Work")
        assertFalse(switch.due("Work", "Work"))
        // A choice by hand settles the current result; it holds until the result changes.
        switch.settle("Work")
        assertFalse(switch.due("Work", "Home"))
        assertTrue(switch.due("Away", "Home"))
        // Not settled (could not be applied): tried again.
        assertTrue(switch.due("Away", "Home"))
        switch.reset()
        assertTrue(switch.due("Away", "Home"))
    }

    @Test
    fun theRuleResultSurvivesARestart() {
        val saved = mutableListOf<String?>()
        val before = AutomaticSwitch { saved += it }
        assertTrue(before.due("Work", "Home"))
        before.settle("Work")
        // A choice by hand while Work still holds settles the same result: nothing new to save.
        before.settle("Work")
        assertEquals(listOf<String?>("Work"), saved)
        // After a restart, Home chosen by hand stays while Work holds, and Away is put in use when it starts to.
        val after = AutomaticSwitch { saved += it }
        after.restore(saved.last())
        assertFalse(after.due("Work", "Home"))
        assertTrue(after.due("Away", "Home"))
        // No rule held before the restart: none holding after it changes nothing.
        after.restore(null)
        assertFalse(after.due(null, "Home"))
    }
}
