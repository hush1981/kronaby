package io.github.jonassjoh.kronaby.android.modules.timing

import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimerEndsTest {
    @Test
    fun theAlarmIsForTheEarliestEndAndOnlyEndedTimersAreTakenOut() {
        val ends = TimerEnds()
        val shortTimer = CompletableDeferred<Unit>()
        val longTimer = CompletableDeferred<Unit>()
        assertNull(ends.next)

        ends.add(longTimer, 600_000)
        ends.add(shortTimer, 60_000)
        assertEquals(60_000L, ends.next)
        assertEquals(emptyList(), ends.takeEnded(59_999))

        assertEquals(listOf(shortTimer), ends.takeEnded(60_000))
        assertEquals(600_000L, ends.next)
        // The phone slept past the end: still taken out, however late.
        assertEquals(listOf(longTimer), ends.takeEnded(900_000))
        assertNull(ends.next)
    }

    @Test
    fun aCancelledTimerNoLongerCounts() {
        val ends = TimerEnds()
        val cancelled = CompletableDeferred<Unit>()
        val running = CompletableDeferred<Unit>()
        ends.add(cancelled, 60_000)
        ends.add(running, 120_000)

        ends.remove(cancelled)
        assertEquals(120_000L, ends.next)
        assertEquals(listOf(running), ends.takeEnded(120_000))
        ends.remove(running)
        assertNull(ends.next)
    }
}
