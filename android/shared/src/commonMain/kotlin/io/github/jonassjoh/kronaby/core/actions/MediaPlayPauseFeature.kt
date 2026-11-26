package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** Phone integration is injected; shared code never assumes or persists playback state. */
fun interface MediaPlaybackControl {
    fun togglePlayPause()
}

class MediaPlayPauseFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.MEDIA_PLAY_PAUSE) :
    ButtonActionFeature(watch, action) {

    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?, playback: MediaPlaybackControl) {
        perform(event, assignment, playback::togglePlayPause)
    }
}
