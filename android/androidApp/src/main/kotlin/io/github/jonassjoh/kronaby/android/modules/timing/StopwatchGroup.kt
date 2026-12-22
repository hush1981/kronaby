package io.github.jonassjoh.kronaby.android.modules.timing

import io.github.jonassjoh.kronaby.core.actions.WatchAction

/** A stopwatch as the Reset stopwatch action sees it. */
interface ResettableStopwatch {
    val action: WatchAction
    val running: Boolean

    /** The time it has now, running or stopped. */
    val elapsed: Long

    /** Its live display writes the hands right now. Such a write does not make the watch busy for a press. */
    val writing: Boolean

    /** Back to zero. With [confirm] the watch pulses three times and shows the time it had. */
    fun reset(confirm: Boolean)
}

/** The stopwatches of one watch slot, by instance: a copy loaded again takes the place of the one before. */
class StopwatchGroup {
    private val members = linkedMapOf<WatchAction, ResettableStopwatch>()

    val writing: Boolean get() = members.values.any { it.writing }

    fun add(stopwatch: ResettableStopwatch) {
        members[stopwatch.action] = stopwatch
    }

    /**
     * Resets every stopwatch [usable] lets through (enabled and still there). One of them confirms it: the running
     * one, else one with a time, else the first. False when there was none.
     */
    fun reset(usable: (WatchAction) -> Boolean): Boolean {
        val stopwatches = members.values.filter { usable(it.action) }
        val confirming = stopwatches.firstOrNull { it.running } ?: stopwatches.firstOrNull { it.elapsed > 0 }
            ?: stopwatches.firstOrNull() ?: return false
        stopwatches.forEach { it.reset(confirm = it === confirming) }
        return true
    }
}
