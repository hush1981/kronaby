package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.displayTemporaryDial
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TemporaryDialFeatureTest {
    @Test
    fun exactBindingMissingCommandsAndCentralDisabledFilter() {
        val watch = object : WatchCommandClient {
            var supported = true
            override fun hasCommand(command: WatchCommand) = supported
            override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) = Unit
        }
        val feature = TemporaryDialFeature(watch)
        val assignment =
            ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.TEMPORARY_DIAL)
        assertTrue(feature.requested(WatchButtonEvent(0, 1), assignment))
        assertFalse(feature.requested(WatchButtonEvent(2, 1), assignment))
        assertFalse(feature.requested(WatchButtonEvent(0, 9), assignment))
        assertFalse(feature.requested(WatchButtonEvent(0, 12), assignment))
        assertFalse(feature.requested(WatchButtonEvent(99, 99), assignment))
        assertFalse(feature.requested(WatchButtonEvent(0, 1), assignment.copy(action = WatchAction.MEDIA_PLAY)))
        watch.supported = false
        assertFalse(feature.requested(WatchButtonEvent(0, 1), assignment))
        var delegated = false
        FeatureRegistry(listOf(feature)) { false }.dispatchButtonEvent(WatchButtonEvent(0, 1)) { _, _ ->
            delegated =
                true
        }
        assertFalse(delegated)
    }

    @Test
    fun countdownStartsAfterShowAndRestoresExactlyOnce() = runTest {
        val calls = mutableListOf<Pair<String, Long>>()
        displayTemporaryDial(7, show = {
            delay(2000)
            calls += "shown" to testScheduler.currentTime
            true
        }, restore = { calls += "restored" to testScheduler.currentTime })
        assertEquals(listOf("shown" to 2000L, "restored" to 9000L), calls)
    }

    @Test
    fun cancellationDuringShowStillAwaitsRestoration() = runTest {
        val entered = CompletableDeferred<Unit>()
        var restores = 0
        val job = launch {
            displayTemporaryDial(30, show = {
                entered.complete(Unit)
                delay(5000)
                true
            }, restore = {
                delay(100)
                restores++
            })
        }
        entered.await()
        job.cancelAndJoin()
        assertEquals(1, restores)
    }

    @Test
    fun failedShowRestoresImmediatelyWithoutWaitingOrRetrying() = runTest {
        var shows = 0
        var restores = 0
        displayTemporaryDial(300, show = {
            shows++
            false
        }, restore = { restores++ })
        assertEquals(1, shows)
        assertEquals(1, restores)
        assertEquals(0L, testScheduler.currentTime)
    }
}
