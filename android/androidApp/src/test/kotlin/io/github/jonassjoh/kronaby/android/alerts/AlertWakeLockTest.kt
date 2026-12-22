package io.github.jonassjoh.kronaby.android.alerts

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AlertWakeLockTest {
    private val events = mutableListOf<String>()

    @Test
    fun withNothingToSendThePhoneMaySleepAtOnce() = runTest(UnconfinedTestDispatcher()) {
        awakeDuring({ events += "awake" }, { events += "asleep" }) { emptyList() }
        assertEquals(listOf("awake", "asleep"), events)
    }

    @Test
    fun thePhoneStaysAwakeUntilTheLastAlertEndedAlsoWhenOneIsCancelled() = runTest(UnconfinedTestDispatcher()) {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        awakeDuring({ events += "awake" }, { events += "asleep" }) {
            assertEquals(listOf("awake"), events)
            listOf(first, second)
        }
        first.cancel()
        assertEquals(listOf("awake"), events)
        second.complete(Unit)
        assertEquals(listOf("awake", "asleep"), events)
    }
}
