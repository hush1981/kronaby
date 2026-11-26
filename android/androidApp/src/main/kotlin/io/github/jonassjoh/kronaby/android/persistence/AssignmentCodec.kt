package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture

/** Only enum names are stored; unknown future entries are skipped without invalidating other assignments. */
internal object AssignmentCodec {
    fun load(
        entries: Set<String>?,
        legacyButton: String?,
        legacyGesture: String?,
        legacyAction: String?,
    ): List<ActionAssignment> {
        if (entries != null) return decode(entries)
        if (legacyButton == null || legacyGesture == null || legacyAction == null) return emptyList()
        return decode(setOf(listOf(legacyButton, legacyGesture, legacyAction).joinToString("|")))
    }

    fun encode(assignments: List<ActionAssignment>): Set<String> = assignments.map {
        listOf(it.trigger.button.name, it.trigger.gesture.name, it.action.name).joinToString("|")
    }.toSet()

    fun decode(entries: Set<String>): List<ActionAssignment> = entries.sorted().mapNotNull { entry ->
        runCatching {
            val fields = entry.split('|')
            require(fields.size == 3)
            ActionAssignment(
                ActionTrigger(WatchButton.valueOf(fields[0]), WatchGesture.valueOf(fields[1])),
                WatchAction.valueOf(fields[2]),
            )
        }.getOrNull()
    }.distinctBy { it.trigger }.sortedWith(compareBy({ it.trigger.button.wireId }, { it.trigger.gesture.wireId }))
}
