package io.github.jonassjoh.kronaby.android.media

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import io.github.jonassjoh.kronaby.core.actions.MediaNextTrackControl
import io.github.jonassjoh.kronaby.core.actions.MediaPlayControl
import io.github.jonassjoh.kronaby.core.actions.MediaPlaybackControl
import io.github.jonassjoh.kronaby.core.actions.MediaPreviousTrackControl

/** Android chooses the current media-key consumer; dispatch does not confirm playback changed. */
class AndroidMediaPlaybackControl(context: Context) :
    MediaPlaybackControl,
    MediaNextTrackControl,
    MediaPlayControl,
    MediaPreviousTrackControl {
    private val audio = checkNotNull(context.getSystemService(AudioManager::class.java))

    override fun togglePlayPause() = dispatchKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

    override fun nextTrack() = dispatchKey(KeyEvent.KEYCODE_MEDIA_NEXT)

    override fun previousTrack() = dispatchKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun adjustVolume(increase: Boolean) {
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (increase) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            0,
        )
    }

    override fun play() = dispatchKey(KeyEvent.KEYCODE_MEDIA_PLAY)

    private fun dispatchKey(keyCode: Int) {
        val time = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
