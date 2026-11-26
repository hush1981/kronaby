package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.runtime.saveable.listSaver
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture

internal data class ModuleDraft(val button: WatchButton?, val gesture: WatchGesture, val enabled: Boolean = true) {
    val trigger get() = button?.let { ActionTrigger(it, gesture) }

    fun isDirty(previous: ActionTrigger?, savedEnabled: Boolean = true): Boolean =
        trigger != previous || enabled != savedEnabled

    fun conflicts(assignments: List<ActionAssignment>, previous: ActionTrigger?): Boolean {
        val selected = trigger ?: return false
        return assignments.any { it.trigger == selected && it.trigger != previous }
    }
}

internal val ModuleDraftSaver = listSaver<ModuleDraft, Any>(
    save = { listOf(it.button?.name.orEmpty(), it.gesture.name, it.enabled) },
    restore = {
        ModuleDraft(
            (it[0] as String).takeIf(String::isNotEmpty)?.let(WatchButton::valueOf),
            WatchGesture.valueOf(it[1] as String),
            it[2] as Boolean,
        )
    },
)
