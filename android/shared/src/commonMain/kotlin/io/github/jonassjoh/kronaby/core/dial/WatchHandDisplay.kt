package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.actions.WatchAction

/** Module-facing display boundary; the host owns serialization, saved-face restoration and ownership. */
interface WatchHandDisplay {
    /** False when the user's dial lock keeps this app off the main dial; main-hand modes are then unavailable. */
    val mainDialWritable: Boolean

    suspend fun showMainHands(hands: HandAngles, owner: WatchAction): Boolean
    suspend fun restore(owner: WatchAction, cleanup: Boolean = false): Boolean
}
