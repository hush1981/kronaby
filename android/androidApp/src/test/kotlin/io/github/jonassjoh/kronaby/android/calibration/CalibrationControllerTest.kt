package io.github.jonassjoh.kronaby.android.calibration

import io.github.jonassjoh.kronaby.core.calibration.CalibrationHand
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CalibrationControllerTest {
    private class Watch : WatchCommandClient {
        val commands = mutableSetOf(WatchCommand.RECALIBRATE, WatchCommand.RECALIBRATE_HAND)
        val packets = mutableListOf<Any?>()
        var gate: CompletableDeferred<Unit>? = null
        var fail = false
        override fun hasCommand(command: WatchCommand) = command in commands
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            val wait = gate
            withContext(NonCancellable) { wait?.await() }
            if (fail) error("BLE failed")
            packets += MessagePack.decode(encode(if (command == WatchCommand.RECALIBRATE) 333 else 444))
        }
    }
    private class Fixture(scope: TestScope) {
        val watch = Watch()
        val caps = DialCapabilities(faceCount = 2, handCounts = listOf(2, 1))
        var eligible = true
        var failures = 0
        val controller = CalibrationController(scope, { eligible }, { failures++ })
        init {
            controller.bind(watch, caps)
        }
    }

    @Test
    fun openingNeverWritesAndStartMovementEndHaveExclusiveOwnership() = runTest {
        val f = Fixture(this)
        runCurrent()
        assertTrue(f.watch.packets.isEmpty())
        assertTrue(f.controller.start())
        assertTrue(f.controller.working)
        assertFalse(f.controller.start())
        assertFalse(f.controller.move(CalibrationHand(0, 0, true), 1))
        runCurrent()
        assertTrue(f.controller.move(CalibrationHand(0, 0, true), -1))
        runCurrent()
        f.controller.finish()
        advanceUntilIdle()
        assertEquals<List<Any?>>(
            listOf(mapOf(333L to true), mapOf(444L to listOf(0L, 0L, -1L)), mapOf(333L to false)),
            f.watch.packets,
        )
        assertFalse(f.controller.working)
    }

    @Test
    fun leavingDuringStartQueuesOneEndAndRetainsOwnershipThroughCleanup() = runTest {
        val f = Fixture(this)
        f.watch.gate = CompletableDeferred()
        f.controller.start()
        runCurrent()
        f.controller.finish()
        f.controller.finish()
        assertTrue(f.controller.working)
        assertFalse(f.controller.move(CalibrationHand(0, 0, true), 1))
        var cleaned = false
        launch {
            f.controller.cleanup()
            cleaned = true
        }
        runCurrent()
        assertFalse(cleaned)
        f.watch.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals<List<Any?>>(listOf(mapOf(333L to true), mapOf(333L to false)), f.watch.packets)
        assertTrue(cleaned)
        assertFalse(f.controller.working)
    }

    @Test
    fun disconnectAndNewSessionCannotReceiveStaleMovementOrEnd() = runTest {
        val f = Fixture(this)
        f.watch.gate = CompletableDeferred()
        f.controller.start()
        runCurrent()
        val next = Watch()
        f.controller.bind(next, f.caps)
        f.watch.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(next.packets.isEmpty())
        assertFalse(f.controller.working)
        assertTrue(f.controller.start())
        runCurrent()
        f.controller.finish()
        advanceUntilIdle()
        assertEquals<List<Any?>>(listOf(mapOf(333L to true), mapOf(333L to false)), next.packets)
    }

    @Test
    fun idleTimeoutEndsAndExplicitRecoveryDoesNotStartCalibration() = runTest {
        val f = Fixture(this)
        f.controller.start()
        runCurrent()
        advanceTimeBy(CalibrationController.INACTIVITY_TIMEOUT_MILLIS)
        runCurrent()
        assertFalse(f.controller.working)
        assertEquals<List<Any?>>(listOf(mapOf(333L to true), mapOf(333L to false)), f.watch.packets)
        assertTrue(f.controller.endWatchMode())
        advanceUntilIdle()
        assertEquals(mapOf(333L to false), f.watch.packets.last())
        assertEquals(3, f.watch.packets.size)
    }

    @Test
    fun failedWritesStopWithoutRetryingAndNeverClaimAnActiveSession() = runTest {
        for (failEnd in listOf(false, true)) {
            val f = Fixture(this)
            if (failEnd) {
                f.controller.start()
                runCurrent()
            }
            f.watch.fail = true
            if (failEnd) f.controller.finish() else f.controller.start()
            advanceUntilIdle()
            assertEquals(1, f.failures)
            assertFalse(f.controller.working)
            assertEquals(if (failEnd) 1 else 0, f.watch.packets.size)
        }
    }

    @Test
    fun unavailableBusyForeignAndInvalidMovementsAreRejected() = runTest {
        val f = Fixture(this)
        f.eligible = false
        assertFalse(f.controller.start())
        f.eligible = true
        f.controller.bind(f.watch, DialCapabilities(faceCount = 2))
        assertFalse(f.controller.start())
        // Ending mode remains an explicit recovery option even if hand layout is unavailable.
        assertTrue(f.controller.endWatchMode())
        advanceUntilIdle()
        f.watch.commands += WatchCommand.SHOW_VIEW
        f.controller.bind(f.watch, f.caps)
        assertFalse(f.controller.start())
        assertFalse(f.controller.endWatchMode())
        f.watch.commands -= WatchCommand.SHOW_VIEW
        f.controller.bind(f.watch, f.caps)
        f.controller.start()
        runCurrent()
        assertFalse(f.controller.move(CalibrationHand(2, 0), 1))
        assertFalse(f.controller.move(CalibrationHand(0, 0, true), 999))
        f.controller.finish()
        advanceUntilIdle()
    }
}
