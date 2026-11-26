package io.github.jonassjoh.kronaby.android.bluetooth

import io.github.jonassjoh.kronaby.android.persistence.RememberedWatch
import io.github.jonassjoh.kronaby.android.persistence.RememberedWatchStore
import io.github.jonassjoh.kronaby.android.persistence.TestPreferences
import io.github.jonassjoh.kronaby.core.connection.SessionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundReconnectControllerTest {
    @Test
    fun boundedBackoffDoesNotResetOrDuplicateOnRepeatedCallbacks() = runTest {
        val fixture = Fixture(this)
        fixture.controller.refresh()
        runCurrent()
        assertEquals(listOf(0L), fixture.times)
        repeat(100) { fixture.controller.refresh() }
        advanceTimeBy(4_999)
        runCurrent()
        assertEquals(1, fixture.times.size)
        advanceUntilIdle()
        assertEquals(listOf(0L, 5_000L, 20_000L, 50_000L, 110_000L, 230_000L), fixture.times)
        assertTrue(fixture.controller.state.value.exhausted)
        fixture.controller.refresh()
        advanceUntilIdle()
        assertEquals(6, fixture.times.size)
        fixture.controller.reset()
        fixture.controller.refresh()
        runCurrent()
        assertEquals(7, fixture.times.size)
        fixture.stop()
    }

    @Test
    fun everyGateIsRequiredAndNoPresenceIsInferredFromAStoredTarget() = runTest {
        val allowed = eligible()
        for (blocked in listOf(
            allowed.copy(target = null), allowed.copy(enabled = false), allowed.copy(reconnectEnabled = false),
            allowed.copy(associated = false), allowed.copy(permission = false), allowed.copy(bluetoothOn = false),
            allowed.copy(serviceBound = false), allowed.copy(present = false), allowed.copy(observing = false),
            allowed.copy(foreground = true), allowed.copy(connection = SessionState.CONNECTING),
        )) {
            val fixture = Fixture(this)
            fixture.current = blocked
            fixture.controller.refresh()
            advanceUntilIdle()
            assertTrue(fixture.times.isEmpty(), blocked.toString())
            fixture.stop()
        }
        assertTrue(allowed.copy(bluetoothOn = false, present = false, serviceBound = false).canObserve)
        assertFalse(allowed.copy(reconnectEnabled = false).canObserve)
    }

    @Test
    fun pendingAttemptsRecheckPermissionPauseAssociationAndPresenceWithoutARefreshCallback() = runTest {
        val allowed = eligible()
        for (blocked in listOf(
            allowed.copy(enabled = false), allowed.copy(reconnectEnabled = false),
            allowed.copy(associated = false), allowed.copy(permission = false), allowed.copy(present = false),
            allowed.copy(bluetoothOn = false), allowed.copy(serviceBound = false), allowed.copy(observing = false),
            allowed.copy(foreground = true),
        )) {
            val fixture = Fixture(this)
            fixture.controller.refresh()
            runCurrent()
            fixture.current = blocked
            advanceUntilIdle()
            assertEquals(1, fixture.times.size)
            assertFalse(fixture.controller.state.value.waiting)
            fixture.stop()
        }
    }

    @Test
    fun busyCleanupDefersWithoutConsumingAnAttemptAndCannotPollForever() = runTest {
        val fixture = Fixture(this)
        fixture.current = fixture.current.copy(busy = true)
        fixture.controller.refresh()
        advanceTimeBy(2_000)
        runCurrent()
        assertTrue(fixture.times.isEmpty())
        fixture.current = fixture.current.copy(busy = false)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf(3_000L), fixture.times)
        fixture.stop()
        fixture.current = eligible().copy(busy = true)
        fixture.controller.refresh()
        advanceUntilIdle()
        assertEquals(1, fixture.times.size)
        assertFalse(fixture.controller.state.value.waiting)
        fixture.current = fixture.current.copy(busy = false)
        fixture.controller.refresh()
        runCurrent()
        assertEquals(2, fixture.times.size)
        fixture.stop()
    }

    @Test
    fun foregroundSwitchAndTargetSwitchCancelOldTimers() = runTest {
        val fixture = Fixture(this)
        fixture.controller.refresh()
        runCurrent()
        fixture.current = fixture.current.copy(foreground = true)
        fixture.controller.refresh()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(1, fixture.times.size)
        fixture.current = eligible().copy(target = "second")
        fixture.controller.refresh()
        runCurrent()
        assertEquals(listOf("first", "second"), fixture.targets)
        fixture.current = fixture.current.copy(target = null)
        fixture.controller.refresh()
        advanceUntilIdle()
        assertEquals(2, fixture.times.size)
    }

    @Test
    fun inFlightConnectionCannotBeDuplicatedByReentrantStateUpdates() = runTest {
        val fixture = Fixture(this)
        fixture.effect = {
            fixture.current = fixture.current.copy(connection = SessionState.CONNECTING, busy = true)
            fixture.controller.refresh()
        }
        fixture.controller.refresh()
        runCurrent()
        repeat(100) { fixture.controller.refresh() }
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(1, fixture.times.size)
        fixture.current = fixture.current.copy(connection = SessionState.DISCONNECTED, busy = false)
        fixture.controller.refresh()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(2, fixture.times.size)
        fixture.stop()
    }

    @Test
    fun shortReadyPeriodsDoNotReplenishTheBudgetButAStableConnectionDoes() = runTest {
        val fixture = Fixture(this)
        fixture.effect = {
            fixture.current = fixture.current.copy(connection = SessionState.READY)
            fixture.controller.refresh()
        }
        fixture.controller.refresh()
        runCurrent()
        advanceTimeBy(1_000)
        fixture.current = fixture.current.copy(connection = SessionState.DISCONNECTED)
        fixture.controller.refresh()
        advanceTimeBy(4_999)
        runCurrent()
        assertEquals(1, fixture.times.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, fixture.times.size)
        assertEquals(2, fixture.controller.state.value.attempts)
        advanceTimeBy(BackgroundReconnectController.STABLE_CONNECTION_MILLIS)
        runCurrent()
        assertEquals(0, fixture.controller.state.value.attempts)
        fixture.current = fixture.current.copy(connection = SessionState.DISCONNECTED)
        fixture.controller.refresh()
        runCurrent()
        assertEquals(3, fixture.times.size)
        fixture.stop()
    }

    @Test
    fun processRestartWithPersistedManualPauseNeverConnectsOrObserves() = runTest {
        val preferences = TestPreferences()
        RememberedWatchStore(preferences.instance).save(RememberedWatch("AA:BB:CC:DD:EE:FF", false))
        val restored = checkNotNull(RememberedWatchStore(preferences.instance).load())
        val fixture = Fixture(this)
        fixture.current = eligible().copy(target = restored.address, reconnectEnabled = restored.reconnectOnOpen)
        assertFalse(fixture.current.canObserve)
        fixture.controller.refresh()
        advanceUntilIdle()
        assertTrue(fixture.times.isEmpty())
    }

    private class Fixture(val scope: TestScope) {
        var current = eligible()
        val times = mutableListOf<Long>()
        val targets = mutableListOf<String>()
        var effect: () -> Unit = {}
        val controller = BackgroundReconnectController(
            scope,
            { current },
            { target, _ ->
                times += scope.testScheduler.currentTime
                targets += target
                effect()
            },
            { scope.testScheduler.currentTime },
        )

        fun stop() {
            current = current.copy(enabled = false)
            controller.refresh()
        }
    }

    private companion object {
        fun eligible() = BackgroundRecoveryConditions(
            "first", enabled = true, reconnectEnabled = true, associated = true, permission = true,
            bluetoothOn = true, serviceBound = true, present = true, observing = true,
            foreground = false, connection = SessionState.DISCONNECTED, busy = false,
        )
    }
}
