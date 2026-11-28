package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

/** Fork: a button that switches one dial through a list of contents, one step per press, and keeps it there. */
class CycleDialFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.CYCLE_DIAL) :
    ButtonActionFeature(watch, action, setOf(WatchCommand.BUTTON, WatchCommand.DEFAULT_COMPLICATIONS))

object DialCycle {
    /** The content after [current] in [cycle], wrapping; the first one when [current] is not in the cycle. */
    fun next(cycle: List<DialContent>, current: DialContent): DialContent? {
        if (cycle.isEmpty()) return null
        val index = cycle.indexOf(current)
        return cycle[(index + 1) % cycle.size]
    }

    fun encode(cycle: List<DialContent>): String = cycle.joinToString(",") { it.name }

    fun decode(text: String): List<DialContent> =
        text.split(',').mapNotNull { name -> DialContent.entries.firstOrNull { it.name == name.trim() } }.distinct()
}
