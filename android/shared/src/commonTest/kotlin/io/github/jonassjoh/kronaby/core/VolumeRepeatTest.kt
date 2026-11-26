package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.repeatHeldVolume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class VolumeRepeatTest {
    @Test
    fun lostReleaseStopsAtTenSecondsAndFailureDoesNotRetry() = runTest {
        var steps = 0
        repeatHeldVolume({ true }) {
            steps++
            true
        }
        assertEquals(25, steps)
        assertEquals(10_000L, testScheduler.currentTime)
        repeatHeldVolume({ true }) {
            steps++
            false
        }
        assertEquals(26, steps)
        assertEquals(10_400L, testScheduler.currentTime)
    }

    @Test
    fun releaseEligibilityAndCancellationPreventFurtherEffects() = runTest {
        var held = true
        var steps = 0
        repeatHeldVolume({ held }) {
            steps++
            held = false
            true
        }
        assertEquals(1, steps)
        repeatHeldVolume({ false }) {
            steps++
            true
        }
        assertEquals(1, steps)
        val first = CompletableDeferred<Unit>()
        val job = launch {
            repeatHeldVolume({ true }) {
                steps++
                first.complete(Unit)
                true
            }
        }
        first.await()
        job.cancelAndJoin()
        assertEquals(2, steps)
    }
}
