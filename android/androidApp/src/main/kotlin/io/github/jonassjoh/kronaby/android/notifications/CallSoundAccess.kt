package io.github.jonassjoh.kronaby.android.notifications

import android.service.notification.NotificationListenerService
import io.github.jonassjoh.kronaby.core.actions.CallSoundRequests

/** Accessed on Main by service callbacks, phone-state broadcasts and module actions. */
internal object CallSoundAccess {
    val requests = CallSoundRequests()

    fun connected(listener: NotificationListenerService) {
        requests.bind(listener) { quiet ->
            listener.requestListenerHints(
                if (quiet) NotificationListenerService.HINT_HOST_DISABLE_CALL_EFFECTS else 0,
            )
        }
    }

    fun disconnected(listener: NotificationListenerService) = requests.unbind(listener)
}
