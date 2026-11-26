package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.actions.WatchAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TemporaryDisplayPowerTest {
    @Test
    fun selectedDurationHasBoundedCleanupAllowanceAndRepeatedFramesCannotExtendLease() {
        val timeouts = mutableListOf<Long>()
        var releases = 0
        val power = TemporaryDisplayPower(timeouts::add) { releases++ }
        val owner = WatchAction.NEXT_DEPARTURE
        assertTrue(power.hold(owner, 8))
        assertTrue(power.hold(owner, 300))
        assertEquals(listOf(128_000L), timeouts)
        power.release(owner)
        assertEquals(1, releases)
        assertTrue(power.hold(owner, 300))
        assertEquals(listOf(128_000L, 420_000L), timeouts)
        power.clear()
        assertEquals(2, releases)
    }

    @Test
    fun foreignOwnerCannotAcquireOrReleaseAndDisconnectClearIsIdempotent() {
        var releases = 0
        val power = TemporaryDisplayPower({}) { releases++ }
        val owner = WatchAction.NEXT_DEPARTURE
        val copy = WatchAction.valueOf("NEXT_DEPARTURE#2")
        assertTrue(power.hold(owner, 8))
        assertFalse(power.hold(copy, 10))
        power.release(copy)
        assertEquals(0, releases)
        power.clear()
        power.clear()
        assertEquals(1, releases)
        assertTrue(power.hold(copy, 10))
        power.release(owner)
        assertEquals(1, releases)
        power.release(copy)
        assertEquals(2, releases)
    }

    @Test
    fun failedAcquisitionCleansUpAndAllowsAnotherOwnerWithoutThrowing() {
        var fail = true
        var releases = 0
        val power = TemporaryDisplayPower(
            acquire = { if (fail) error("Wake lock unavailable") },
            release = { releases++ },
        )
        assertFalse(power.hold(WatchAction.NEXT_DEPARTURE, 8))
        assertEquals(1, releases)
        fail = false
        assertTrue(power.hold(WatchAction.TEMPORARY_DIAL, 10))
        power.release(WatchAction.TEMPORARY_DIAL)
        assertEquals(2, releases)
    }
}
