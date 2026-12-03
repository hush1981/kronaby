package io.github.jonassjoh.kronaby.android.modules.profiles

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.launch

/**
 * One gesture switches the watch profile: to a chosen one, or to the next one in the list. The watch confirms with
 * one pulse per place in the list.
 */
class SwitchWatchProfileModule(
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.SWITCH_WATCH_PROFILE,
) : WatchModule {
    override val title = R.string.action_switch_watch_profile
    override val description = R.string.action_switch_watch_profile_description
    private var trigger: ButtonActionFeature? = null
    private var session: WatchSession? = null
    override val feature: WatchFeature? get() = trigger

    // Empty = the next watch profile in the list.
    private var target by mutableStateOf("")

    override fun load(store: WatchActionStore?) {
        target = store?.string(TARGET).orEmpty()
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

        val position = environment.switchWatchProfile(target.ifEmpty { null })
        if (position == null) {
            environment.reportResource(R.string.profiles_apply_failed)
            return
        }
        environment.scope.launch {
            sendWatchFeedback(
                watch,
                position,
                eligible = { session === watch && !environment.disconnecting() },
                failed = {},
            )
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var targetDraft by rememberSaveable { mutableStateOf(target) }
        return object : ModuleEditor {
            override val dirty = targetDraft != target
            override val configuration = ModuleConfiguration { it.string(TARGET, targetDraft) }

            override fun saved() {
                target = targetDraft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                DialChoice(
                    stringResource(R.string.switch_profile_target),
                    targetDraft,
                    listOf("") + environment.watchProfiles(),
                    { it.ifEmpty { stringResource(R.string.switch_profile_next) } },
                    editable,
                    { targetDraft = it },
                )
                Text(stringResource(R.string.switch_watch_profile_guide))
            }
        }
    }

    private companion object {
        const val TARGET = "switch_watch_profile.target"
    }
}
