package io.github.jonassjoh.kronaby.android.modules

import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ModuleEnvironmentTest {
    @Test
    fun whatAnActionSendsNamesTheActionAndEndsWithTheSameScope() = runTest {
        val watchSlot = Job()
        val environment = environment(CoroutineScope(watchSlot + StandardTestDispatcher(testScheduler)))
        val copy = WatchAction.STOPWATCH.instance(2)
        val original = environment.forAction(WatchAction.DICE)
        val copied = environment.forAction(copy)
        val reasons = mutableListOf<SendReason?>()

        original.scope.launch { reasons += currentCoroutineContext()[SendReason] }
        copied.scope.launch { reasons += currentCoroutineContext()[SendReason] }
        runCurrent()

        assertEquals(
            listOf<SendReason?>(
                SendReason(SendSource.ACTION, WatchAction.DICE.name),
                SendReason(SendSource.ACTION, copy.name),
            ),
            reasons,
        )
        // Modules end their work with the watch slot, and all stopwatches of a watch stay one group.
        assertSame(watchSlot, original.scope.coroutineContext[Job])
        assertSame(environment.stopwatches, copied.stopwatches)
        val running = copied.scope.launch { awaitCancellation() }
        watchSlot.cancel()
        assertTrue(running.isCancelled)
    }

    private fun environment(scope: CoroutineScope) = ModuleEnvironment(
        state = MutableStateFlow(LabState()),
        scope = scope,
        busy = { false },
        disconnecting = { false },
        execute = { _, _ -> true },
        changed = {},
        report = {},
        reportResource = {},
        log = {},
        failConnection = {},
    )
}
