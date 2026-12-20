package io.github.jonassjoh.kronaby.android.modules.phone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.launch

/**
 * Pauses the forwarding of notifications and calls for a set time; a press during a pause ends it.
 * One pulse = now paused, two pulses = forwarding again.
 */
class PauseNotificationsModule(
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.PAUSE_NOTIFICATIONS,
) : WatchModule {
    override val title = R.string.action_pause_notifications
    override val description = R.string.action_pause_notifications_description
    private var trigger: ButtonActionFeature? = null
    private var session: WatchSession? = null
    override val feature: WatchFeature? get() = trigger
    private var minutes by mutableIntStateOf(DEFAULT_MINUTES)

    override fun load(store: WatchActionStore?) {
        minutes = (store?.integer(MINUTES, DEFAULT_MINUTES) ?: DEFAULT_MINUTES).coerceIn(MINUTES_RANGE)
    }

    override fun bind(session: WatchSession) {
        this.session = session
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.busy() || environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        val watch = session ?: return
        var accepted = false
        environment.execute(action) { accepted = true }
        if (!accepted) return
        val pausing = !environment.notificationsPaused()
        environment.pauseNotifications(minutes.takeIf { pausing })
        environment.scope.launch {
            sendWatchFeedback(
                watch,
                if (pausing) 1 else 2,
                eligible = { session === watch && !environment.disconnecting() },
                failed = {},
            )
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var draft by rememberSaveable { mutableIntStateOf(minutes) }
        return object : ModuleEditor {
            override val dirty = draft != minutes
            override val configuration = ModuleConfiguration { it.integer(MINUTES, draft) }

            override fun saved() {
                minutes = draft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                NumberStepper(
                    stringResource(R.string.pause_notifications_minutes),
                    draft,
                    MINUTES_RANGE,
                    editable,
                    step = MINUTES_STEP,
                ) { draft = it }
            }
        }
    }

    private companion object {
        const val MINUTES = "pause_notifications.minutes"
        const val DEFAULT_MINUTES = 60
        const val MINUTES_STEP = 15
        val MINUTES_RANGE = 15..720
    }
}
