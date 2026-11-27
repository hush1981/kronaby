package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.FeatureAvailability
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.TallyCounter
import io.github.jonassjoh.kronaby.core.actions.TallyCounterFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.syncModuleDisplay
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeatureRegistryTest {
    @Test
    fun disabledModulesReceiveNoEventDelegationAndHaveNoAppExecutionHandle() = runTest {
        val commands = Commands()
        var enabled = false
        val tally = TallyCounterFeature(commands)
        val registry = FeatureRegistry(listOf(tally)) { enabled }
        var delegated = 0
        val event = WatchButtonEvent(0, 1)
        registry.dispatchButtonEvent(event) { _, _ -> delegated++ }
        assertFalse(registry.execute(WatchAction.TALLY_COUNTER) { delegated++ })
        assertEquals(0, delegated)

        assertTrue(commands.writes.isEmpty())
        assertTrue(registry.availability(WatchAction.TALLY_COUNTER).available)
        enabled = true
        registry.dispatchButtonEvent(event) { feature, received ->
            delegated++
            assertTrue(feature.action in WatchAction.entries)
            assertEquals(event, received)
        }
        assertEquals(1, delegated)
        assertTrue(tally.start(TallyCounter(61)).active)
    }

    @Test
    fun disabledModuleDisplayIsSkippedButHostCleanupStillReturnsToTime() = runTest {
        val commands = Commands()
        val tally = TallyCounterFeature(commands)
        val display = DialWriter(commands) { 3 }
        val registry = FeatureRegistry(listOf(tally)) { false }
        var restoreRequired = false
        display.syncDisplay({ TallyCounter(61, true) }, { registry.execute(tally.action) {} }, { restoreRequired }) {
            restoreRequired =
                it
        }
        assertTrue(commands.writes.isEmpty())
        restoreRequired = true
        display.syncDisplay({ TallyCounter(61) }, { registry.execute(tally.action) {} }, { restoreRequired }) {
            restoreRequired =
                it
        }
        assertEquals<List<Any?>>(listOf(mapOf(200L to listOf(5L))), commands.writes)
        assertFalse(restoreRequired)
    }

    @Test
    fun disablingWhileRecoveryMarkerIsSavedDoesNotDelegateStaleDisplayWork() = runTest {
        val commands = Commands()
        var enabled = true
        var counter = TallyCounter(7, true)
        var restoreRequired = false
        val markers = mutableListOf<Boolean>()
        val tally = TallyCounterFeature(commands)
        val display = DialWriter(commands) { 3 }
        val registry = FeatureRegistry(listOf(tally)) { enabled }
        display.syncDisplay({ counter }, { registry.execute(tally.action) {} }, { restoreRequired }) {
            markers += it
            restoreRequired = it
            if (it) {
                enabled = false
                counter = counter.copy(active = false)
            }
        }
        assertEquals(listOf(true, false), markers)
        assertEquals<List<Any?>>(listOf(mapOf(200L to listOf(5L))), commands.writes)
    }

    @Test
    fun lifecycleCleanupReachesDisabledInstancesForTheNextEnabledSession() {
        var disconnected = 0
        val feature = object : WatchFeature {
            override val action = WatchAction.TALLY_COUNTER
            override fun availability() = FeatureAvailability(emptySet())
            override fun onDisconnected() {
                disconnected++
            }
        }
        FeatureRegistry(listOf(feature)) { false }.onDisconnected()
        assertEquals(1, disconnected)
    }

    private class Commands : WatchCommandClient {
        val writes = mutableListOf<Any?>()
        private val ids = mapOf(
            WatchCommand.DEFAULT_COMPLICATIONS to 200,
            WatchCommand.REMOTE_DATA to 201,
            WatchCommand.VIBRATOR_START to 202,
        )
        override fun hasCommand(command: WatchCommand) = command in ids
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            writes += MessagePack.decode(encode(ids.getValue(command)))
        }
    }

    private suspend fun DialWriter.syncDisplay(
        counter: () -> TallyCounter,
        eligible: () -> Boolean,
        restoreRequired: () -> Boolean,
        markRestore: suspend (Boolean) -> Unit,
    ) = syncModuleDisplay(
        active = { counter().active },
        eligible = eligible,
        restoreRequired = restoreRequired,
        show = { showMain(HandAngles(counter().hourDegrees, counter().minuteDegrees)) },
        restore = { returnToTime() },
        markRestore = markRestore,
    )
}
