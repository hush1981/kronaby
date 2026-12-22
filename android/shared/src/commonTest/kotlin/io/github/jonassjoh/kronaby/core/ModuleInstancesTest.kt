package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.TransitStop
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WebhookFeature
import io.github.jonassjoh.kronaby.core.actions.nextModuleCopy
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DisplayOwnership
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleInstancesTest {
    @Test
    fun originalsStayCompatibleAndCopiesReuseTheFirstFreeNumber() {
        WatchAction.entries.forEach { original ->
            assertEquals(original, WatchAction.valueOf(original.name))
            assertEquals(original, original.instance(1))
            assertEquals(original.instance(2), WatchAction.valueOf("${original.name}#2"))
            assertEquals(original.instance(2), nextModuleCopy(original, listOf(original.instance(3))))
            assertEquals(
                original.instance(4),
                nextModuleCopy(original.instance(3), listOf(original.instance(2), original.instance(3))),
            )
        }
        for (name in listOf("UNKNOWN", "WEBHOOK#1", "WEBHOOK#0", "WEBHOOK#02", "WEBHOOK#-2", "WEBHOOK#2#3")) {
            assertFails { WatchAction.valueOf(name) }
        }
    }

    @Test
    fun copiesHaveIndependentDispatchAndEnabledState() {
        val watch = object : WatchCommandClient {
            override fun hasCommand(command: WatchCommand) = command != WatchCommand.REMOTE_DATA_CONFIG
            override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) = Unit
        }
        val first = WebhookFeature(watch)
        val second = WebhookFeature(watch, WatchAction.WEBHOOK.instance(2))
        val binding = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), second.action)
        val event = WatchButtonEvent(2, 1)
        val dispatched = mutableListOf<WatchAction>()
        FeatureRegistry(listOf(first, second)).dispatchButtonEvent(event) { feature, received ->
            if ((feature as WebhookFeature).requested(received, binding)) dispatched += feature.action
        }
        assertEquals(listOf(second.action), dispatched)
        dispatched.clear()
        FeatureRegistry(listOf(first, second)) { it != second.action }.dispatchButtonEvent(event) { feature, _ ->
            dispatched += feature.action
        }
        assertEquals(listOf(first.action), dispatched)
        dispatched.clear()
        FeatureRegistry(listOf(first, second)).dispatchButtonEvent(event, second.action) { feature, _ ->
            dispatched +=
                feature.action
        }
        assertEquals(listOf(second.action), dispatched)
    }

    @Test
    fun stationNamesKeepLocalityAndDoNotDuplicateIt() {
        assertEquals("Marieberg (Ekerö)", TransitStop("9091001000003138", "Marieberg", "Ekerö").displayName)
        assertEquals("Marieberg (Stockholm)", TransitStop("9091001000001273", "Marieberg", "Stockholm").displayName)
        assertEquals("Marieberg (Ekerö)", TransitStop("1", "Marieberg (Ekerö)", "Ekerö").displayName)
    }

    @Test
    fun copiedDisplayModesCannotReleaseEachOthersOwnership() {
        val owner = DisplayOwnership()
        val second = WatchAction.TALLY_COUNTER.instance(2)
        val third = WatchAction.TALLY_COUNTER.instance(3)
        assertTrue(owner.claim(second))
        assertFalse(owner.claim(third))
        assertFalse(owner.release(third))
        assertEquals(second, owner.owner)
        assertTrue(owner.release(second))
        assertTrue(owner.claim(third))
    }
}
