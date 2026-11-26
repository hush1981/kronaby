package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.dial.DisplayOwnership
import io.github.jonassjoh.kronaby.core.dial.DisplayUpdate
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.rotatingHands
import io.github.jonassjoh.kronaby.core.dial.syncModuleDisplay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleDisplayTest {
    @Test
    fun disablingDuringMarkerPersistenceRestoresSavedFaceBeforeClearingRecovery() = runTest {
        var active = true
        var enabled = true
        var required = false
        val events = mutableListOf<String>()
        val result = syncModuleDisplay(
            active = { active },
            eligible = { enabled },
            restoreRequired = { required },
            show = { error("Disabled mode must not show stale hands") },
            restore = { events += "saved face" },
            markRestore = {
                events += "marker $it"
                required = it
                if (it) {
                    active = false
                    enabled = false
                }
            },
        )
        assertEquals(DisplayUpdate.RESTORED, result)
        assertEquals(listOf("marker true", "saved face", "marker false"), events)
        assertFalse(required)
    }

    @Test
    fun failedSavedFaceRestorationKeepsRecoveryAndDisplayOwnership() = runTest {
        val ownership = DisplayOwnership()
        ownership.claim(WatchAction.TALLY_COUNTER)
        var required = true
        assertFailsWith<IllegalStateException> {
            syncModuleDisplay(
                active = { false },
                eligible = { false },
                restoreRequired = { required },
                show = { error("Unexpected show") },
                restore = { error("Injected saved-face write failure") },
                markRestore = { required = it },
            )
        }
        assertTrue(required)
        assertFalse(ownership.claim(WatchAction.NEXT_DEPARTURE))
        assertFalse(ownership.release(WatchAction.NEXT_DEPARTURE))
        assertEquals(WatchAction.TALLY_COUNTER, ownership.owner)
    }

    @Test
    fun anotherModuleCannotClaimDisplayDuringSuspendedRestoration() = runTest {
        val ownership = DisplayOwnership()
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var required = true
        ownership.claim(WatchAction.TALLY_COUNTER)
        val restore = launch {
            syncModuleDisplay(
                active = { false },
                eligible = { false },
                restoreRequired = { required },
                show = {},
                restore = {
                    entered.complete(Unit)
                    finish.await()
                    ownership.release(WatchAction.TALLY_COUNTER)
                },
                markRestore = { required = it },
            )
        }
        entered.await()
        assertFalse(ownership.claim(WatchAction.NEXT_DEPARTURE))
        assertFalse(ownership.release(null))
        assertTrue(required)
        finish.complete(Unit)
        restore.join()
        assertFalse(required)
        assertTrue(ownership.claim(WatchAction.NEXT_DEPARTURE))
        assertFalse(ownership.release(WatchAction.TALLY_COUNTER))
        assertEquals(WatchAction.NEXT_DEPARTURE, ownership.owner)
    }

    @Test
    fun cancelledModeRemainsActiveUntilNonCancellableRestorationCompletes() = runTest {
        val entered = CompletableDeferred<Unit>()
        val restoring = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var changes = 0
        val mode = ModuleTask(this) { changes++ }
        assertTrue(
            mode.start {
                try {
                    entered.complete(Unit)
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) {
                        restoring.complete(Unit)
                        finish.await()
                    }
                }
            },
        )
        entered.await()
        mode.cancel()
        restoring.await()
        assertTrue(mode.active)
        assertFalse(mode.start { error("Must wait for restoration") })
        finish.complete(Unit)
        mode.cleanup()
        assertFalse(mode.active)
        assertEquals(2, changes)
    }

    @Test
    fun steppedRotationWrapsWithoutProducingInvalidAngles() {
        assertEquals(List(3) { HandAngles(270, 270) }, rotatingHands(3, 3))
        assertEquals(listOf(HandAngles(0, 0)), rotatingHands(4, 1))
        assertEquals(listOf(HandAngles(270, 270)), rotatingHands(Int.MAX_VALUE, 1))
        assertFailsWith<IllegalArgumentException> { rotatingHands(0, 4) }
    }
}
