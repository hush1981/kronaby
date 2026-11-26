package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.MediaPlayPauseFeature
import io.github.jonassjoh.kronaby.core.actions.MediaPlaybackControl
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MediaPlayPauseFeatureTest {
    private val event = WatchButtonEvent(0, 1)
    private val assignment = ActionAssignment(
        ActionTrigger(WatchButton.TOP, WatchGesture.PRESS),
        WatchAction.MEDIA_PLAY_PAUSE,
    )

    @Test
    fun onlyAnExactMediaBindingTogglesAndNoWatchWriteIsNeeded() {
        val feature = MediaPlayPauseFeature(Commands())
        var toggles = 0
        val playback = MediaPlaybackControl { toggles++ }
        feature.onEvent(event, assignment, playback)
        feature.onEvent(event, assignment, playback)
        assertEquals(2, toggles)
        feature.onEvent(event, null, playback)
        feature.onEvent(event, assignment.copy(action = WatchAction.TALLY_COUNTER), playback)
        for (ignored in listOf(WatchButtonEvent(0, 12), WatchButtonEvent(99, 1), WatchButtonEvent(0, 99))) {
            feature.onEvent(ignored, assignment, playback)
        }
        assertEquals(2, toggles)
    }

    @Test
    fun missingButtonCommandPreventsExecutionAndReportsTheReason() {
        val feature = MediaPlayPauseFeature(Commands(buttons = false))
        assertEquals(setOf(WatchCommand.BUTTON), feature.availability().missingCommands)
        feature.onEvent(event, assignment) { error("Unavailable feature must not execute") }
    }

    @Test
    fun disabledModulesAndActiveCounterModeDoNotDelegateMedia() {
        var enabled = false
        val registry =
            FeatureRegistry(listOf(MediaPlayPauseFeature(Commands()))) {
                it != WatchAction.MEDIA_PLAY_PAUSE ||
                    enabled
            }
        var toggles = 0
        fun dispatch(active: WatchAction? = null) {
            registry.dispatchButtonEvent(event, active) { feature, received ->
                if (feature is MediaPlayPauseFeature) feature.onEvent(received, assignment) { toggles++ }
            }
        }
        dispatch()
        enabled = true
        dispatch(WatchAction.TALLY_COUNTER)
        assertEquals(0, toggles)
        dispatch()
        assertEquals(1, toggles)
    }

    @Test
    fun platformFailureIsNotRetried() {
        var attempts = 0
        assertFailsWith<IllegalStateException> {
            MediaPlayPauseFeature(Commands()).onEvent(event, assignment) {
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
