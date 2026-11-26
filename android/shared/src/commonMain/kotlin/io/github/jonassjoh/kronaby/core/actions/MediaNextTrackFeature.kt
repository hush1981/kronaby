package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** Phone integration is injected; dispatch does not confirm that the player skipped a track. */
fun interface MediaNextTrackControl {
    fun nextTrack()
}

class MediaNextTrackFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.MEDIA_NEXT_TRACK) :
    ButtonActionFeature(watch, action) {

    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?, playback: MediaNextTrackControl) {
        perform(event, assignment, playback::nextTrack)
    }
}
