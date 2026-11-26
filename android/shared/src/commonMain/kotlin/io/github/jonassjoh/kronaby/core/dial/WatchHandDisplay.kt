package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.actions.WatchAction

/** Module-facing display boundary; the host owns serialization, saved-face restoration and ownership. */
interface WatchHandDisplay {
    suspend fun showMainHands(hands: HandAngles, owner: WatchAction): Boolean
    suspend fun restore(owner: WatchAction, cleanup: Boolean = false): Boolean
}
