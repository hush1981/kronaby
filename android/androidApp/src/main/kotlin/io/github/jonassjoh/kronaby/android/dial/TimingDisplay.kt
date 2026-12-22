package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.WatchHandDisplay

/** What the stopwatch needs of the dials beyond the main hands. */
interface TimingDisplay : WatchHandDisplay {
    /** A dial write is under way. */
    val working: Boolean

    /** The whole hours of [millis] on small dial 1; null while that dial cannot be used and put back. */
    fun hourHand(millis: Long): HandAngles?

    /** Like [showMainHands], with the hands of the small dials after the main ones. */
    suspend fun showHands(hands: List<HandAngles>, owner: WatchAction): Boolean

    /** Keeps the phone awake until [owner]'s shown result is put back. */
    fun keepTemporaryDisplayAwake(owner: WatchAction, seconds: Int): Boolean
}
