package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.actions.WatchAction

/** Called by the serialized display host. Ownership lasts through restoration, including disabled modes. */
class DisplayOwnership {
    var owner: WatchAction? = null
        private set

    fun allows(requester: WatchAction?): Boolean = owner == null || owner == requester

    fun claim(requester: WatchAction): Boolean {
        if (!allows(requester)) return false
        owner = requester
        return true
    }

    fun release(requester: WatchAction?): Boolean {
        if (!allows(requester)) return false
        owner = null
        return true
    }

    fun disconnected() {
        owner = null
    }
}
