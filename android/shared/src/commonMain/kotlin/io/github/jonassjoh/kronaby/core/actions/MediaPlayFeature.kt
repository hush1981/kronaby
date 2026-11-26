package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** Phone integration is injected; dispatch does not confirm that the player started playback. */
fun interface MediaPlayControl {
    fun play()
}

class MediaPlayFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.MEDIA_PLAY) :
    ButtonActionFeature(watch, action) {

    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?, playback: MediaPlayControl) {
        perform(event, assignment, playback::play)
    }
}
