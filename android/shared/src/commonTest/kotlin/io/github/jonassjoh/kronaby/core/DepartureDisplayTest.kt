package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.TransitDeparture
import io.github.jonassjoh.kronaby.core.actions.departureHands
import io.github.jonassjoh.kronaby.core.actions.displayDepartures
import io.github.jonassjoh.kronaby.core.actions.upcomingDepartures
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DepartureDisplayTest {
    private fun departure(time: Long) = TransitDeparture(time, true, "18", "Origin")

    @Test
    fun excludesCancelledPastAndDuplicateDeparturesThenSortsAndLimits() {
        val input = listOf(
            departure(130),
            departure(110).copy(cancelled = true),
            departure(90),
            departure(150),
            departure(120),
            departure(120),
            departure(160),
        )
        assertEquals(listOf(120L, 130L, 150L), upcomingDepartures(input, 100).map { it.epochSeconds })
        assertEquals(HandAngles(330, 0), departureHands(23, 0))
        assertEquals(HandAngles(0, 0), departureHands(0, 0))
        assertEquals(HandAngles(29, 354), departureHands(12, 59))
    }

    @Test
    fun loadingStopsBeforeResultsAndCountdownStartsAfterFetch() = runTest {
        val events = mutableListOf<String>()
        displayDepartures(
            fetch = {
                delay(1600)
                listOf(departure(200))
            },
            loading = { events += "loading" },
            show = {
                events += "show"
                true
            },
            restore = { events += "restore" },
        )
        assertEquals(listOf("loading", "loading", "loading", "show", "restore"), events)
        assertEquals(16_600L, testScheduler.currentTime)
    }

    @Test
    fun selectedDurationStartsAfterFetchAndCompletedResultWrite() = runTest {
        val events = mutableListOf<Pair<String, Long>>()
        displayDepartures(
            seconds = 10,
            fetch = {
                delay(1600)
                listOf(departure(200))
            },
            loading = {},
            show = {
                delay(200)
                events += "shown" to testScheduler.currentTime
                true
            },
            restore = { events += "restored" to testScheduler.currentTime },
        )
        assertEquals(listOf("shown" to 1800L, "restored" to 11800L), events)
    }

    @Test
    fun resultDuringGattWriteWaitsForFrameWithoutClosingTransportThenRestoresAfterFifteenSeconds() = runTest {
        val watch = SuspendedWatch()
        val writer = DialWriter(watch) { 3 }
        var resultShownAt: Long? = null
        var restoredAt: Long? = null
        val job = launch {
            displayDepartures(
                fetch = {
                    watch.started.await()
                    listOf(departure(200))
                },
                loading = { writer.show(listOf(3), listOf(HandAngles(0, 0)), null) },
                show = {
                    writer.show(listOf(3), listOf(departureHands(19, 11)), null)
                    resultShownAt = testScheduler.currentTime
                    true
                },
                restore = {
                    writer.returnToTime()
                    restoredAt = testScheduler.currentTime
                },
            )
        }
        runCurrent()
        assertFalse(watch.closed)
        assertEquals(null, resultShownAt)
        assertEquals(listOf(WatchCommand.REMOTE_DATA), watch.commands)
        delay(200)
        watch.finish.complete(Unit)
        job.join()
        assertFalse(watch.closed)
        assertEquals(200L, resultShownAt)
        assertEquals(15_200L, restoredAt)
        assertEquals(
            listOf(
                WatchCommand.REMOTE_DATA,
                WatchCommand.DEFAULT_COMPLICATIONS,
                WatchCommand.REMOTE_DATA,
                WatchCommand.DEFAULT_COMPLICATIONS,
                WatchCommand.DEFAULT_COMPLICATIONS,
            ),
            watch.commands,
        )
    }

    @Test
    fun cancellingDuringGattWriteFinishesFrameBeforeRestorationWithoutShowingResult() = runTest {
        val watch = SuspendedWatch()
        val writer = DialWriter(watch) { 3 }
        var restored = false
        val job = launch {
            displayDepartures(
                fetch = {
                    delay(100_000)
                    emptyList()
                },
                loading = { writer.show(listOf(3), listOf(HandAngles(0, 0)), null) },
                show = { error("Cancelled mode must not show results") },
                restore = {
                    writer.returnToTime()
                    restored = true
                },
            )
        }
        watch.started.await()
        job.cancel()
        runCurrent()
        assertFalse(watch.closed)
        assertFalse(restored)
        assertFalse(job.isCompleted)
        watch.finish.complete(Unit)
        job.join()
        assertTrue(restored)
        assertFalse(watch.closed)
        assertEquals(WatchCommand.DEFAULT_COMPLICATIONS, watch.commands.last())
    }

    @Test
    fun failureRestoresWithoutRetryAndCancellationAwaitsRestore() = runTest {
        var attempts = 0
        var restores = 0
        assertFailsWith<IllegalStateException> {
            displayDepartures(
                fetch = {
                    attempts++
                    delay(800)
                    error("Network unavailable")
                },
                loading = {},
                show = { error("No result expected") },
                restore = { restores++ },
            )
        }
        assertEquals(1, attempts)
        assertEquals(1, restores)
        val started = CompletableDeferred<Unit>()
        val job = launch {
            displayDepartures(
                fetch = {
                    started.complete(Unit)
                    delay(100_000)
                    emptyList()
                },
                loading = {},
                show = { false },
                restore = {
                    delay(200)
                    restores++
                },
            )
        }
        started.await()
        job.cancelAndJoin()
        assertEquals(2, restores)
        assertTrue(job.isCancelled)
    }

    /** Mirrors AndroidWatchTransport: interrupting a submitted write invalidates the connection. */
    private class SuspendedWatch : WatchCommandClient {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val commands = mutableListOf<WatchCommand>()
        var closed = false
        override fun hasCommand(command: WatchCommand) = command != WatchCommand.REMOTE_DATA_CONFIG
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            check(!closed)
            encode(200)
            commands += command
            if (commands.size == 1) {
                started.complete(Unit)
                try {
                    finish.await()
                } catch (cancelled: CancellationException) {
                    closed = true
                    throw cancelled
                }
            }
        }
    }
}
