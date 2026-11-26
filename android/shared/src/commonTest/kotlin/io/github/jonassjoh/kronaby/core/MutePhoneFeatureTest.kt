package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.MutePhoneFeature
import io.github.jonassjoh.kronaby.core.actions.PhoneRinger
import io.github.jonassjoh.kronaby.core.actions.PhoneRingerMode
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MutePhoneFeatureTest {
    private val event = WatchButtonEvent(0, 1)
    private val assignment =
        ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.MUTE_PHONE)
    private class Commands(private val supported: Boolean = true) : WatchCommandClient {
        override fun hasCommand(command: WatchCommand) = supported && command == WatchCommand.BUTTON
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) = error("No watch writes")
    }
    private class Ringer : PhoneRinger {
        override var mode = PhoneRingerMode.NORMAL
    }

    @Test
    fun matchingBindingTogglesCurrentPhoneStateAndCopiesHaveIndependentIdentity() {
        val ringer = Ringer()
        val action = WatchAction.MUTE_PHONE.instance(2)
        val feature = MutePhoneFeature(Commands(), action)
        feature.onEvent(event, assignment, ringer)
        assertEquals(PhoneRingerMode.NORMAL, ringer.mode)
        val binding = assignment.copy(action = action)
        feature.onEvent(event, binding, ringer)
        assertEquals(PhoneRingerMode.SILENT, ringer.mode)
        feature.onEvent(event, binding, ringer)
        assertEquals(PhoneRingerMode.NORMAL, ringer.mode)
        ringer.mode = PhoneRingerMode.VIBRATE
        feature.onEvent(event, binding, ringer)
        assertEquals(PhoneRingerMode.NORMAL, ringer.mode)
        for (ignored in listOf(WatchButtonEvent(0, 12), WatchButtonEvent(99, 1), WatchButtonEvent(0, 99))) {
            feature.onEvent(ignored, binding, ringer)
        }
        assertEquals(PhoneRingerMode.NORMAL, ringer.mode)
    }

    @Test
    fun missingCommandsDisabledAndActiveModePreventDispatch() {
        val ringer = Ringer()
        MutePhoneFeature(Commands(false)).onEvent(event, assignment, ringer)
        var enabled = false
        val feature = MutePhoneFeature(Commands())
        val registry = FeatureRegistry(listOf(feature)) { enabled }
        fun dispatch(active: WatchAction? = null) = registry.dispatchButtonEvent(event, active) { _, received ->
            feature.onEvent(received, assignment, ringer)
        }
        dispatch()
        enabled = true
        dispatch(WatchAction.TALLY_COUNTER)
        assertEquals(PhoneRingerMode.NORMAL, ringer.mode)
        dispatch()
        assertEquals(PhoneRingerMode.SILENT, ringer.mode)
    }

    @Test
    fun deniedPhoneOperationIsAttemptedOnce() {
        var attempts = 0
        val ringer = object : PhoneRinger {
            override var mode: PhoneRingerMode
                get() = PhoneRingerMode.NORMAL
                set(value) {
                    attempts++
                    error("Permission denied")
                }
        }
        assertFailsWith<IllegalStateException> { MutePhoneFeature(Commands()).onEvent(event, assignment, ringer) }
        assertEquals(1, attempts)
    }
}
