package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.profiles.ProfileSelection
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ButtonProfileTest {
    private val weekdays = 0b0111110
    private val work = ButtonProfile("Work", emptyList(), days = weekdays, startMinute = 8 * 60, endMinute = 17 * 60)
    private val home = ButtonProfile("Home", emptyList(), place = ProfilePlace(49.63, 8.36, 300))

    @Test
    fun timeWindowsRespectWeekdaysAndOvernight() {
        assertTrue(work.matches(9 * 60, 1, null))
        assertFalse(work.matches(9 * 60, 6, null))
        assertFalse(work.matches(18 * 60, 2, null))
        val night = ButtonProfile("Night", emptyList(), days = 0b0000010, startMinute = 22 * 60, endMinute = 6 * 60)
        assertTrue(night.matches(23 * 60, 1, null))
        assertTrue(night.matches(5 * 60, 2, null))
        assertFalse(night.matches(5 * 60, 1, null))
    }

    @Test
    fun placesNeedAPositionInsideTheRadius() {
        assertTrue(home.matches(0, 3, 49.631 to 8.361))
        assertFalse(home.matches(0, 3, 49.70 to 8.36))
        assertFalse(home.matches(0, 3, null))
        assertFalse(ButtonProfile("Manual", emptyList()).matches(0, 1, null))
        // A one-button profile never switches in by itself.
        assertFalse(work.copy(button = WatchButton.TOP).matches(9 * 60, 1, null))
    }

    @Test
    fun firstMatchingProfileWins() {
        assertEquals("Work", ProfileSelection.select(listOf(work, home), 9 * 60, 1, 49.63 to 8.36)?.name)
        assertEquals("Home", ProfileSelection.select(listOf(work, home), 20 * 60, 1, 49.63 to 8.36)?.name)
        assertNull(ProfileSelection.select(listOf(work, home), 20 * 60, 1, null))
    }
}
