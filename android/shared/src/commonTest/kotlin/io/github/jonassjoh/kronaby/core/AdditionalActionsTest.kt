package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.MediaPreviousTrackFeature
import io.github.jonassjoh.kronaby.core.actions.NextDepartureFeature
import io.github.jonassjoh.kronaby.core.actions.PhoneActionFeature
import io.github.jonassjoh.kronaby.core.actions.VolumeFeature
import io.github.jonassjoh.kronaby.core.actions.VolumeInput
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdditionalActionsTest {
    private val commands = Commands()
    private fun assignment(action: WatchAction, gesture: WatchGesture = WatchGesture.PRESS) =
        ActionAssignment(ActionTrigger(WatchButton.TOP, gesture), action)

    @Test
    fun previousTrackMatchesExactlyAndDoesNotRetryFailure() {
        val feature = MediaPreviousTrackFeature(commands)
        val binding = assignment(feature.action)
        var calls = 0
        feature.onEvent(WatchButtonEvent(0, 1), binding) { calls++ }
        feature.onEvent(WatchButtonEvent(0, 1), binding.copy(action = WatchAction.MEDIA_NEXT_TRACK)) { calls++ }
        listOf(WatchButtonEvent(0, 12), WatchButtonEvent(99, 1), WatchButtonEvent(0, 99), WatchButtonEvent(2, 1))
            .forEach { feature.onEvent(it, binding) { calls++ } }
        feature.onEvent(WatchButtonEvent(0, 1), null) { calls++ }
        assertEquals(1, calls)
        assertFailsWith<IllegalStateException> {
            feature.onEvent(WatchButtonEvent(0, 1), binding) {
                calls++
                error("Platform failure")
            }
        }
        assertEquals(2, calls)
        commands.available = false
        feature.onEvent(WatchButtonEvent(0, 1), binding) { calls++ }
        assertEquals(2, calls)
    }

    @Test
    fun volumeHoldOwnsMatchingReleaseAndDisconnectClearsIt() {
        for (action in listOf(WatchAction.VOLUME_UP, WatchAction.VOLUME_DOWN)) {
            val feature = VolumeFeature(commands, action)
            val binding = assignment(action, WatchGesture.LONG_PRESS)
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(0, 12), binding))
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(99, 99), binding))
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(2, 2), binding))
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(0, 2), null))
            assertEquals(VolumeInput.START_HOLD, feature.onEvent(WatchButtonEvent(0, 2), binding))
            assertTrue(feature.holding)
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(2, 12), null))
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(0, 2), binding))
            assertEquals(VolumeInput.STOP_HOLD, feature.onEvent(WatchButtonEvent(0, 12), null))
            assertFalse(feature.holding)
            assertEquals(VolumeInput.STEP, feature.onEvent(WatchButtonEvent(0, 1), assignment(action)))
            feature.onEvent(WatchButtonEvent(0, 2), binding)
            feature.onDisconnected()
            assertFalse(feature.holding)
            commands.available = false
            assertEquals(VolumeInput.NONE, feature.onEvent(WatchButtonEvent(0, 2), binding))
            commands.available = true
        }
    }

    @Test
    fun phoneAndTransitTriggersRequireExactBindingsAndCommands() {
        val phone = PhoneActionFeature(commands, WatchAction.FIND_PHONE)
        val departure = NextDepartureFeature(commands)
        for (event in listOf(WatchButtonEvent(0, 12), WatchButtonEvent(99, 99), WatchButtonEvent(2, 1))) {
            assertFalse(phone.requested(event, assignment(phone.action)))
            assertFalse(departure.requested(event, assignment(departure.action)))
        }
        assertTrue(phone.requested(WatchButtonEvent(0, 1), assignment(phone.action)))
        assertTrue(departure.requested(WatchButtonEvent(0, 1), assignment(departure.action)))
        assertFalse(phone.requested(WatchButtonEvent(0, 1), assignment(departure.action)))
        assertFalse(departure.requested(WatchButtonEvent(0, 1), assignment(phone.action)))
        commands.available = false
        assertFalse(phone.requested(WatchButtonEvent(0, 1), assignment(phone.action)))
        assertFalse(departure.requested(WatchButtonEvent(0, 1), assignment(departure.action)))
    }

    @Test
    fun disabledModulesAndConsumedReleaseCannotDelegateToOtherActions() {
        val volume = VolumeFeature(commands, WatchAction.VOLUME_UP)
        val phone = PhoneActionFeature(commands, WatchAction.FIND_PHONE)
        val previous = MediaPreviousTrackFeature(commands)
        val departure = NextDepartureFeature(commands)
        val features = listOf(volume, phone, previous, departure)
        val disabled = FeatureRegistry(features) { false }
        var calls = 0
        disabled.dispatchButtonEvent(WatchButtonEvent(0, 1)) { _, _ -> calls++ }
        assertEquals(0, calls)
        val registry = FeatureRegistry(features)
        volume.onEvent(WatchButtonEvent(0, 2), assignment(volume.action, WatchGesture.LONG_PRESS))
        registry.dispatchButtonEvent(WatchButtonEvent(0, 12), volume.action) { feature, event ->
            assertEquals(volume, feature)
            volume.onEvent(event, null)
            calls++
        }
        assertEquals(1, calls)
        assertFalse(volume.holding)
    }

    private class Commands : WatchCommandClient {
        var available = true
        override fun hasCommand(command: WatchCommand) = available
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            error("Direct actions must not write watch configuration")
        }
    }
}
