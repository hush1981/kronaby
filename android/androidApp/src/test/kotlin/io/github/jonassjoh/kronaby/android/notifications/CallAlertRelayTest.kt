package io.github.jonassjoh.kronaby.android.notifications

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.notifications.QuietHours
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CallAlertRelayTest {
    private class Watch : WatchCommandClient {
        val packets = mutableListOf<ByteArray>()
        var supported = true
        var fail = false
        override fun hasCommand(command: WatchCommand) = supported
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            if (fail) error("BLE failure")
            packets += encode(201)
        }
    }
    private class Fixture(scope: TestScope) {
        val watch = Watch()
        var target: Watch? = watch
        var eligible = true
        var ringing = true
        var dnd = false
        var failures = 0
        var clockJump = 0L
        var now = LocalDateTime.of(2026, 11, 10, 12, 0)
        var settings = NotificationSettings(callsEnabled = true, callPulses = 2)
        val relay = CallAlertRelay(
            scope, { target }, { eligible }, { ringing }, { settings }, { now }, { dnd },
            { scope.testScheduler.currentTime + clockJump }, { failures++ },
        )
    }

    @Test
    fun longestPulsePatternEndsBeforeTheNextRepeat() {
        val longest = WatchProtocol.feedbackDurationMillis(NotificationSettings.PULSE_RANGE.last)
        assertTrue(longest < CallAlertRelay.INTERVAL_MILLIS)
    }

    @Test
    fun ringingRepeatsAtThreeSecondsStopsOnAnswerAndDuplicateBroadcastsDoNotRestart() = runTest {
        val f = Fixture(this)
        f.relay.changed(true)
        runCurrent()
        assertTrue(f.relay.working)
        assertEquals(mapOf(201L to listOf(150L, 100L, 150L)), MessagePack.decode(f.watch.packets.single()))
        advanceTimeBy(3000)
        runCurrent()
        assertEquals(2, f.watch.packets.size)
        f.relay.changed(true)
        runCurrent()
        assertEquals(2, f.watch.packets.size)
        f.ringing = false
        f.relay.changed(false)
        advanceUntilIdle()
        assertFalse(f.relay.working)
        assertEquals(2, f.watch.packets.size)
    }

    @Test
    fun repeatBudgetIsBoundedAndHostIsFreeBetweenPulses() = runTest {
        val f = Fixture(this)
        f.relay.changed(true)
        advanceTimeBy(1000)
        runCurrent()
        assertFalse(f.relay.working)
        advanceUntilIdle()
        assertEquals(30, f.watch.packets.size)
        f.relay.changed(true)
        advanceUntilIdle()
        assertEquals(30, f.watch.packets.size)
    }

    @Test
    fun busyIntervalsAreDroppedAndDisconnectPermissionLossAndDndCancelWithoutReplay() = runTest {
        for (stop in listOf("target", "permission", "dnd", "settings", "disconnect")) {
            val f = Fixture(this)
            f.eligible = false
            f.relay.changed(true)
            runCurrent()
            assertTrue(f.watch.packets.isEmpty())
            f.eligible = true
            advanceTimeBy(3000)
            runCurrent()
            assertEquals(1, f.watch.packets.size)
            when (stop) {
                "target" -> f.target = Watch()
                "permission" -> f.ringing = false
                "dnd" -> f.dnd = true
                "settings" -> f.settings = f.settings.copy(callsEnabled = false)
                "disconnect" -> f.relay.cancel()
            }
            advanceUntilIdle()
            assertEquals(1, f.watch.packets.size)
            f.relay.changed(true)
            advanceUntilIdle()
            assertEquals(1, f.watch.packets.size)
        }
    }

    @Test
    fun optInQuietHoursMissingCommandAndFailedWritesNeverCauseRetries() = runTest {
        val f = Fixture(this)
        f.settings = NotificationSettings()
        f.relay.changed(true)
        advanceUntilIdle()
        assertTrue(f.watch.packets.isEmpty())
        f.relay.changed(false)
        f.settings = f.settings.copy(callsEnabled = true, quietHours = QuietHours(true, 60, 1200))
        f.relay.changed(true)
        advanceUntilIdle()
        assertTrue(f.watch.packets.isEmpty())
        f.relay.changed(false)
        f.settings = f.settings.copy(quietHours = QuietHours())
        f.watch.supported = false
        f.relay.changed(true)
        advanceUntilIdle()
        assertTrue(f.watch.packets.isEmpty())
        f.relay.changed(false)
        f.watch.supported = true
        f.watch.fail = true
        f.relay.changed(true)
        advanceUntilIdle()
        assertEquals(1, f.failures)
        assertFalse(f.relay.working)
    }

    @Test
    fun phoneSuspensionDoesNotProduceCatchUpBursts() = runTest {
        val f = Fixture(this)
        f.relay.changed(true)
        runCurrent()
        advanceTimeBy(1000)
        runCurrent()
        assertFalse(f.relay.working)
        f.clockJump = 20_000
        advanceTimeBy(2000)
        runCurrent()
        assertEquals(2, f.watch.packets.size)
        advanceTimeBy(1000)
        runCurrent()
        assertEquals(2, f.watch.packets.size)
        advanceTimeBy(2000)
        runCurrent()
        assertEquals(3, f.watch.packets.size)
        f.relay.cancel()
        advanceUntilIdle()
    }
}
