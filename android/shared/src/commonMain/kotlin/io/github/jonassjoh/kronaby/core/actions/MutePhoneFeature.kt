package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

enum class PhoneRingerMode { SILENT, VIBRATE, NORMAL }

interface PhoneRinger {
    var mode: PhoneRingerMode
}

/** Reads the phone's current mode every time; no stale local mute flag or volume restoration. */
class MutePhoneFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.MUTE_PHONE) :
    ButtonActionFeature(watch, action) {
    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?, ringer: PhoneRinger) {
        perform(event, assignment) {
            ringer.mode = if (ringer.mode == PhoneRingerMode.NORMAL) PhoneRingerMode.SILENT else PhoneRingerMode.NORMAL
        }
    }
}
