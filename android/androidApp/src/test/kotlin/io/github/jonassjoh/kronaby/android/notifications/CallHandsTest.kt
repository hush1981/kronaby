package io.github.jonassjoh.kronaby.android.notifications

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.notifications.HandTarget
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CompletableDeferred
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
class CallHandsTest {
    private class Watch : WatchCommandClient {
        var writes = 0
        override fun hasCommand(command: WatchCommand) = command != WatchCommand.REMOTE_DATA_CONFIG
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            writes++
        }
    }

    private class Fixture(scope: TestScope) {
        val watch = Watch()
        var ringing = true
        var clock = 1_000L
        var number: String? = null
        var accepts = true
        var showGate: CompletableDeferred<Unit>? = null
        var showFails = false
        var restoreFails = false
        var failures = 0
        val shown = mutableListOf<HandAngles>()
        var restored = 0
        var settings = NotificationSettings(
            callsEnabled = true,
            callPulses = 2,
            callHourHand = 12,
            callMinuteHand = 6,
            callRules = mapOf("anna" to 2, """^\+49171""" to 3),
            callRegexRules = setOf("""^\+49171"""),
        )
        val relay = CallAlertRelay(
            scope, { watch }, { true }, { ringing }, { settings }, { LocalDateTime.of(2026, 12, 20, 12, 0) },
            { false }, { scope.testScheduler.currentTime }, { failures++ },
            epochMillis = { clock },
            showHands = { angles ->
                showGate?.await()
                if (showFails) error("BLE failure")
                if (accepts) shown += angles
                accepts
            },
            restoreHands = {
                if (restoreFails) error("BLE failure")
                restored++
            },
            callerNumber = { number },
        )
    }

    @Test
    fun handsShowWhileRingingFollowTheCallerAndGoBackAfterwards() = runTest {
        val f = Fixture(this)
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertEquals(listOf(HandTarget(12, 6).angles()), f.shown)

        // The phone app names the caller a moment later; the hands move with the next pulses, once.
        f.relay.named("call", listOf("Anna Schmidt"))
        advanceTimeBy(CallAlertRelay.INTERVAL_MILLIS)
        advanceTimeBy(CallAlertRelay.INTERVAL_MILLIS)
        assertEquals(listOf(HandTarget(12, 6).angles(), HandTarget(12, 2).angles()), f.shown)
        assertEquals(0, f.restored)

        f.ringing = false
        f.relay.changed(false)
        advanceUntilIdle()
        assertEquals(1, f.restored)
        assertFalse(f.relay.working)
    }

    @Test
    fun aCallerKnownBeforeRingingCountsAndIsForgottenWithItsNotification() = runTest {
        val f = Fixture(this)
        f.relay.named("call", listOf("Anna"))
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertEquals(listOf(HandTarget(12, 2).angles()), f.shown)
        f.ringing = false
        f.relay.changed(false)
        advanceUntilIdle()

        f.relay.forgotten("other")
        f.relay.forgotten("call")
        f.number = "+491711234567"
        f.ringing = true
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertEquals(HandTarget(12, 3).angles(), f.shown.last())
        f.relay.cancel()
        advanceUntilIdle()
        assertEquals(2, f.restored)
    }

    @Test
    fun aFailedHandsWriteEndsTheConnectionAndThePulses() = runTest {
        val f = Fixture(this)
        f.showFails = true
        f.relay.changed(true)
        advanceUntilIdle()
        assertEquals(1, f.failures)
        assertEquals(1, f.watch.writes)
        assertEquals(0, f.restored)
        assertFalse(f.relay.working)
        f.relay.changed(false)

        // The same when the dial is put back.
        f.showFails = false
        f.restoreFails = true
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertEquals(1, f.shown.size)
        f.ringing = false
        f.relay.changed(false)
        advanceUntilIdle()
        assertEquals(2, f.failures)
        assertFalse(f.relay.working)
    }

    @Test
    fun aCallAnsweredDuringTheHandsWriteLetsItFinishAndPutsTheDialBack() = runTest {
        val f = Fixture(this)
        f.showGate = CompletableDeferred()
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertTrue(f.shown.isEmpty())
        f.ringing = false
        f.relay.changed(false)
        runCurrent()
        f.showGate?.complete(Unit)
        advanceUntilIdle()
        // Cancelled half way, the write would have closed the link.
        assertEquals(1, f.shown.size)
        assertEquals(1, f.restored)
        assertEquals(0, f.failures)
        assertFalse(f.relay.working)
    }

    @Test
    fun noHandsWithoutAPositionDuringAPauseOrWhenTheDisplayIsTaken() = runTest {
        val f = Fixture(this)
        f.settings = f.settings.copy(callHourHand = 0, callMinuteHand = 0, callRules = emptyMap())
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertTrue(f.watch.writes > 0)
        assertTrue(f.shown.isEmpty())
        f.relay.changed(false)
        advanceUntilIdle()
        assertEquals(0, f.restored)

        // Paused: neither pulses nor hands.
        val written = f.watch.writes
        f.settings = f.settings.copy(callHourHand = 12, pausedUntil = 5_000)
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertEquals(written, f.watch.writes)
        assertTrue(f.shown.isEmpty())
        f.relay.changed(false)

        // Another display owner: pulses go on, and nothing is put back that was never shown.
        f.clock = 10_000
        f.accepts = false
        f.relay.changed(true)
        advanceTimeBy(1_000)
        assertTrue(f.watch.writes > written)
        f.relay.changed(false)
        advanceUntilIdle()
        assertEquals(0, f.restored)
    }
}
