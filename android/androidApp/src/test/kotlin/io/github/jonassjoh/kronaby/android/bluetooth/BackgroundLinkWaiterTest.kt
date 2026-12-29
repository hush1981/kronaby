package io.github.jonassjoh.kronaby.android.bluetooth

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
class BackgroundLinkWaiterTest {
    @Test
    fun waitsAfterAStartWithoutPresenceAndStartsTheSessionOnceTheLinkIsUp() = runTest {
        val fixture = Fixture(this)
        fixture.start()
        advanceTimeBy(BackgroundLinkWaiter.OPEN_DELAY_MILLIS - 1)
        runCurrent()
        assertTrue(fixture.opened.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf("first"), fixture.opened)
        assertTrue(fixture.sessions.isEmpty())

        fixture.report(true)
        runCurrent()
        assertEquals(listOf("first"), fixture.sessions)
        assertEquals(0, fixture.closed)

        fixture.connection(SessionState.READY)
        assertEquals(1, fixture.closed)
        fixture.connection(SessionState.DISCONNECTED)
        advanceUntilIdle()
        assertEquals(1, fixture.opened.size)
    }

    @Test
    fun waitsAgainWithoutPresenceAfterAReadySessionEnded() = runTest {
        for ((readyMillis, delayMillis) in listOf(
            BackgroundReconnectController.STABLE_CONNECTION_MILLIS to BackgroundLinkWaiter.OPEN_DELAY_MILLIS,
            1_000L to BackgroundLinkWaiter.UNSTABLE_DELAY_MILLIS,
        )) {
            val fixture = Fixture(this)
            fixture.connection(SessionState.READY)
            fixture.waiter.sessionEnded(readyMillis)
            fixture.connection(SessionState.DISCONNECTED)
            advanceTimeBy(delayMillis - 1)
            runCurrent()
            assertTrue(fixture.opened.isEmpty())
            advanceUntilIdle()
            assertEquals(listOf("first"), fixture.opened)
            fixture.report(true)
            runCurrent()
            assertEquals(listOf("first"), fixture.sessions)
        }
    }

    @Test
    fun doesNotWaitUnlessArmedAndAllowed() = runTest {
        val unarmed = Fixture(this)
        unarmed.refresh()
        advanceUntilIdle()
        assertTrue(unarmed.opened.isEmpty())

        val allowed = started()
        for (blocked in listOf(
            allowed.copy(target = null),
            allowed.copy(enabled = false),
            allowed.copy(reconnectEnabled = false),
            allowed.copy(associated = false),
            allowed.copy(permission = false),
            allowed.copy(bluetoothOn = false),
            allowed.copy(foreground = true),
            allowed.copy(connection = SessionState.READY),
        )) {
            val fixture = Fixture(this)
            fixture.current = blocked
            fixture.start()
            advanceUntilIdle()
            assertTrue(fixture.opened.isEmpty(), blocked.toString())
        }
    }

    @Test
    fun anOpenedAppConnectsItselfAndTheWaitGoesOnWhenItLeavesWithoutAConnection() = runTest {
        val fixture = Fixture(this)
        fixture.start()
        advanceUntilIdle()
        fixture.current = fixture.current.copy(foreground = true)
        fixture.refresh()
        assertEquals(1, fixture.closed)

        fixture.current = fixture.current.copy(foreground = false)
        fixture.refresh()
        advanceUntilIdle()
        assertEquals(2, fixture.opened.size)
    }

    @Test
    fun pauseBluetoothOffAndAnotherWatchEndTheWaitAndItsLateReports() = runTest {
        for (changed in listOf(
            started().copy(reconnectEnabled = false),
            started().copy(bluetoothOn = false),
            started().copy(target = "second"),
        )) {
            val fixture = Fixture(this)
            fixture.start()
            advanceUntilIdle()
            val lateReport = fixture.report
            fixture.current = changed
            fixture.refresh()
            assertEquals(1, fixture.closed)
            lateReport(true)
            assertFalse(fixture.waiter.linkUp)
            assertTrue(fixture.sessions.isEmpty())
            fixture.waiter.disarm()
        }
    }

    @Test
    fun aLinkThatKeepsDroppingIsGivenUp() = runTest {
        val fixture = Fixture(this)
        fixture.start()
        advanceUntilIdle()
        repeat(BackgroundLinkWaiter.MAX_LINKS) {
            fixture.report(true)
            assertTrue(fixture.waiter.linkUp)
            fixture.report(false)
        }
        assertEquals(0, fixture.closed)
        fixture.report(true)
        assertFalse(fixture.waiter.linkUp)
        assertEquals(1, fixture.closed)
        fixture.refresh()
        advanceUntilIdle()
        assertEquals(1, fixture.opened.size)
    }

    @Test
    fun aRefusedConnectionIsNotAskedForAgain() = runTest {
        val fixture = Fixture(this)
        fixture.refused = true
        fixture.start()
        advanceUntilIdle()
        fixture.refresh()
        advanceUntilIdle()
        assertEquals(1, fixture.opened.size)
    }

    private class Fixture(scope: TestScope) {
        var current = started()
        var refused = false
        var closed = 0
        var report: (Boolean) -> Unit = {}
        val opened = mutableListOf<String>()
        val sessions = mutableListOf<String>()
        val waiter: BackgroundLinkWaiter = BackgroundLinkWaiter(
            scope,
            ::conditions,
            { address, changed ->
                opened += address
                report = changed
                if (refused) null else AutoCloseable { closed++ }
            },
            { refresh() },
        )
        private val controller = BackgroundReconnectController(
            scope,
            ::conditions,
            { address, _ ->
                sessions += address
                connection(SessionState.CONNECTING)
            },
            { scope.testScheduler.currentTime },
        )

        private fun conditions() = current.copy(linkUp = waiter.linkUp)

        fun start() {
            waiter.arm()
            refresh()
        }

        fun refresh() {
            waiter.refresh()
            controller.refresh()
        }

        fun connection(state: SessionState) {
            current = current.copy(connection = state)
            refresh()
        }
    }

    private companion object {
        /** The state after a phone restart: observation is registered, Android has reported nothing. */
        fun started() = BackgroundRecoveryConditions(
            "first", enabled = true, reconnectEnabled = true, associated = true, permission = true,
            bluetoothOn = true, serviceBound = false, present = false, observing = true,
            foreground = false, connection = SessionState.DISCONNECTED, busy = false,
        )
    }
}
