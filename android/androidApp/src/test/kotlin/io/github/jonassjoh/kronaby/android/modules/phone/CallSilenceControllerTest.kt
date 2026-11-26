package io.github.jonassjoh.kronaby.android.modules.phone

import io.github.jonassjoh.kronaby.core.actions.CallSoundRequests
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CallSilenceControllerTest {
    @Test
    fun cancelledOldCleanupCannotReleaseANewRequest() = runTest {
        val requests = CallSoundRequests()
        val hints = mutableListOf<Boolean>()
        requests.bind(Any(), hints::add)
        val controller = CallSilenceController(
            this,
            requests,
            { true },
            { error("Unexpected failure") },
            { testScheduler.currentTime },
        )
        controller.request()
        runCurrent()
        controller.stop()
        assertTrue(controller.request())
        runCurrent()
        assertEquals(listOf(true, false, true), hints)
        controller.stop()
        runCurrent()
        assertEquals(listOf(true, false, true, false), hints)
    }

    @Test
    fun noRingingOrNoListenerNeverIssuesAHintAndEndReleasesImmediately() = runTest {
        val requests = CallSoundRequests()
        var ringing = false
        val hints = mutableListOf<Boolean>()
        val controller = CallSilenceController(
            this,
            requests,
            { ringing },
            { error("Unexpected failure") },
            { testScheduler.currentTime },
        )
        assertFalse(controller.request())
        ringing = true
        assertFalse(controller.request())
        requests.bind(Any(), hints::add)
        assertTrue(controller.request())
        assertFalse(controller.request())
        runCurrent()
        assertEquals(listOf(true), hints)
        requests.callEnded()
        assertEquals(listOf(true, false), hints)
        advanceTimeBy(CallSilenceController.POLL_MILLIS)
        runCurrent()
        assertEquals(listOf(true, false), hints)
    }

    @Test
    fun timeoutRevokedRingingAndLifecycleStopReleaseWithoutReplay() = runTest {
        val requests = CallSoundRequests()
        var ringing = true
        val hints = mutableListOf<Boolean>()
        requests.bind(Any(), hints::add)
        val controller = CallSilenceController(
            this,
            requests,
            { ringing },
            { error("Unexpected failure") },
            { testScheduler.currentTime },
        )
        controller.request()
        runCurrent()
        advanceTimeBy(CallSilenceController.POLL_MILLIS * CallSilenceController.MAX_POLL_COUNT)
        runCurrent()
        assertEquals(listOf(true, false), hints)
        controller.request()
        runCurrent()
        ringing = false
        advanceTimeBy(CallSilenceController.POLL_MILLIS)
        runCurrent()
        assertEquals(listOf(true, false, true, false), hints)
        ringing = true
        controller.request()
        runCurrent()
        assertTrue(controller.stop())
        runCurrent()
        assertEquals(listOf(true, false, true, false, true, false), hints)
    }

    @Test
    fun elapsedDeadlineIsCheckedAfterSuspensionRatherThanRestartingTheBudget() = runTest {
        var elapsed = 0L
        val hints = mutableListOf<Boolean>()
        val requests = CallSoundRequests().apply { bind(Any(), hints::add) }
        val controller = CallSilenceController(this, requests, { true }, { error("Unexpected failure") }, { elapsed })
        controller.request()
        runCurrent()
        elapsed = 100_000L
        advanceTimeBy(CallSilenceController.POLL_MILLIS)
        runCurrent()
        assertEquals(listOf(true, false), hints)
    }
}
