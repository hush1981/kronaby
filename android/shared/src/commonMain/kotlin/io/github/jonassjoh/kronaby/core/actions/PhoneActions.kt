package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture

fun interface MediaPreviousTrackControl {
    fun previousTrack()
}

class MediaPreviousTrackFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.MEDIA_PREVIOUS_TRACK) :
    ButtonActionFeature(watch, action) {
    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?, playback: MediaPreviousTrackControl) {
        perform(event, assignment, playback::previousTrack)
    }
}

/** One-shot trigger for phone actions, with platform effects injected by the module. */
class PhoneActionFeature(watch: WatchCommandClient, action: WatchAction) : ButtonActionFeature(watch, action)

enum class VolumeInput { NONE, STEP, START_HOLD, STOP_HOLD }

/** Release is a continuation owned by the starting volume module, never a new assignment. */
class VolumeFeature(watch: WatchCommandClient, override val action: WatchAction) :
    CommandWatchFeature(watch, setOf(WatchCommand.BUTTON)) {
    init {
        require(action.base == WatchAction.VOLUME_UP || action.base == WatchAction.VOLUME_DOWN)
    }
    private var heldButton: WatchButton? = null
    val holding get() = heldButton != null

    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?): VolumeInput {
        if (holding) {
            if (event.button == heldButton && event.gesture == WatchGesture.LONG_PRESS_RELEASE) {
                stop()
                return VolumeInput.STOP_HOLD
            }
            return VolumeInput.NONE
        }
        if (!availability().available || !matches(event, assignment)) return VolumeInput.NONE
        return if (event.gesture in HOLD_GESTURES) {
            heldButton = event.button
            VolumeInput.START_HOLD
        } else {
            VolumeInput.STEP
        }
    }

    fun stop() {
        heldButton = null
    }
    override fun onDisconnected() = stop()

    private companion object {
        val HOLD_GESTURES = setOf(
            WatchGesture.LONG_PRESS,
            WatchGesture.DOUBLE_LONG_PRESS,
            WatchGesture.TRIPLE_LONG_PRESS,
            WatchGesture.QUADRUPLE_LONG_PRESS,
        )
    }
}
