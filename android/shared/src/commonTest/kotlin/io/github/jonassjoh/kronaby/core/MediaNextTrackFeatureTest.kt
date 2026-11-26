package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.MediaNextTrackControl
import io.github.jonassjoh.kronaby.core.actions.MediaNextTrackFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MediaNextTrackFeatureTest {
    private val event = WatchButtonEvent(0, 1)
    private val assignment = ActionAssignment(
        ActionTrigger(WatchButton.TOP, WatchGesture.PRESS),
        WatchAction.MEDIA_NEXT_TRACK,
    )

    @Test
    fun onlyAnExactMediaBindingSkipsAndNoWatchWriteIsNeeded() {
        val feature = MediaNextTrackFeature(Commands())
        var skips = 0
        val playback = MediaNextTrackControl { skips++ }
        feature.onEvent(event, assignment, playback)
        feature.onEvent(event, assignment, playback)
        assertEquals(2, skips)
        feature.onEvent(event, null, playback)
        feature.onEvent(event, assignment.copy(action = WatchAction.TALLY_COUNTER), playback)
        feature.onEvent(event, assignment.copy(action = WatchAction.MEDIA_PLAY_PAUSE), playback)
        for (ignored in listOf(
            WatchButtonEvent(0, 12),
            WatchButtonEvent(99, 1),
            WatchButtonEvent(0, 99),
            WatchButtonEvent(1, 1),
            WatchButtonEvent(0, 2),
        )) {
            feature.onEvent(ignored, assignment, playback)
        }
        assertEquals(2, skips)
    }

    @Test
    fun missingButtonCommandPreventsExecutionAndReportsTheReason() {
        val feature = MediaNextTrackFeature(Commands(buttons = false))
        assertEquals(setOf(WatchCommand.BUTTON), feature.availability().missingCommands)
        feature.onEvent(event, assignment) { error("Unavailable feature must not execute") }
    }

    @Test
    fun disabledModulesAndActiveCounterModeDoNotDelegateMedia() {
        var enabled = false
        val registry =
            FeatureRegistry(listOf(MediaNextTrackFeature(Commands()))) {
                it != WatchAction.MEDIA_NEXT_TRACK ||
                    enabled
            }
        var skips = 0
        var delegated = 0
        fun dispatch(active: WatchAction? = null) {
            registry.dispatchButtonEvent(event, active) { feature, received ->
                if (feature is MediaNextTrackFeature) {
                    delegated++
                    feature.onEvent(received, assignment) { skips++ }
                }
            }
        }
        dispatch()
        enabled = true
        dispatch(WatchAction.TALLY_COUNTER)
        assertEquals(0, skips)
        assertEquals(0, delegated)
        dispatch()
        assertEquals(1, skips)
        assertEquals(1, delegated)
    }

    @Test
    fun platformFailureIsNotRetried() {
        var attempts = 0
        assertFailsWith<IllegalStateException> {
            MediaNextTrackFeature(Commands()).onEvent(event, assignment) {
                attempts++
                error("Platform rejected dispatch")
            }
        }
        assertEquals(1, attempts)
    }

    private class Commands(private val buttons: Boolean = true) : WatchCommandClient {
        override fun hasCommand(command: WatchCommand): Boolean = buttons && command == WatchCommand.BUTTON

        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            error("Media must not write watch configuration")
        }
    }
}
