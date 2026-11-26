package io.github.jonassjoh.kronaby.core.actions

/** Per-watch module choices, independent of assignments and supported commands. */
data class ModuleEnablement(val disabled: Set<WatchAction> = emptySet()) {
    fun isEnabled(action: WatchAction): Boolean = action !in disabled

    fun withEnabled(action: WatchAction, enabled: Boolean): ModuleEnablement =
        copy(disabled = if (enabled) disabled - action else disabled + action)
}

fun updateActionAssignment(
    current: List<ActionAssignment>,
    action: WatchAction,
    previous: ActionTrigger?,
    next: ActionTrigger?,
): List<ActionAssignment> {
    require(next == null || current.none { it.trigger == next && !(it.trigger == previous && it.action == action) }) {
        "The requested trigger already has an assignment"
    }
    val retained = current.filterNot { it.action == action && it.trigger == previous }
    return if (next == null) retained else retained + ActionAssignment(next, action)
}
