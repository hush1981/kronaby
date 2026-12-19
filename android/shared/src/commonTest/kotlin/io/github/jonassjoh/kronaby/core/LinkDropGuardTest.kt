package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.LinkDropGuard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinkDropGuardTest {
    private val minute = 60_000L

    @Test
    fun pausesAtTheThirdDropInTheWindowAndEndsWhenTheLinkStaysCalm() {
        val guard = LinkDropGuard(limit = 3, windowMillis = 15 * minute)
        guard.dropped(0)
        guard.dropped(minute)
        assertFalse(guard.paused(minute))

        guard.dropped(2 * minute)
        assertTrue(guard.paused(2 * minute))
        assertEquals(13 * minute, guard.remainingMillis(2 * minute))
        assertFalse(guard.paused(15 * minute))
    }

    @Test
    fun furtherDropsExtendThePauseAndSpreadOutDropsNeverPause() {
        val guard = LinkDropGuard(limit = 3, windowMillis = 15 * minute)
        listOf(0L, 1L, 2L, 3L).forEach { guard.dropped(it * minute) }
        assertEquals(14 * minute, guard.remainingMillis(2 * minute))

        val calm = LinkDropGuard(limit = 3, windowMillis = 15 * minute)
        listOf(0L, 10L, 20L, 30L).forEach { calm.dropped(it * minute) }
        assertFalse(calm.paused(30 * minute))
    }

    @Test
    fun resetEndsThePause() {
        val guard = LinkDropGuard(limit = 2, windowMillis = minute)
        guard.dropped(0)
        guard.dropped(1)
        guard.reset()
        assertFalse(guard.paused(2))
    }
}
