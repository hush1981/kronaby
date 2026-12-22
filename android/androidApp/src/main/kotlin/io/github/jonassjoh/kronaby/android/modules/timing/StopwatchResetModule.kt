package io.github.jonassjoh.kronaby.android.modules.timing

import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** Sets the stopwatch to zero from the watch. The stopwatch itself pulses and shows the time it had. */
class StopwatchResetModule(
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.STOPWATCH_RESET,
) : WatchModule {
    override val title = R.string.stopwatch_reset
    override val description = R.string.action_stopwatch_reset_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger

    override fun bind(session: WatchSession) {
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        // Like the stop press: not dropped for the write of a stopwatch's own live display.
        if ((environment.busy() && !environment.stopwatches.writing) || environment.disconnecting() ||
            trigger?.requested(event, assignment) != true
        ) {
            return
        }
        environment.execute(action) {
            val reset = environment.stopwatches.reset { stopwatch ->
                var usable = false
                environment.execute(stopwatch) { usable = true }
                usable
            }
            if (!reset) environment.log("Stopwatch not reset: the action Stopwatch is disabled")
        }
    }
}
