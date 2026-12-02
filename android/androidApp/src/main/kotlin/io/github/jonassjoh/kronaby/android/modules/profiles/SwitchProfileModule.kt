package io.github.jonassjoh.kronaby.android.modules.profiles

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.dial.DialController
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.android.ui.diagnostics.buttonLabel
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.profiles.ProfileSwitch
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One gesture switches the button profile: to a chosen one, or to the next one for all buttons or for one button.
 * A profile for all buttons is confirmed with pulses (its place in the list), a one-button profile on the main
 * hands: hour hand on the button (2 top, 3 crown, 4 bottom), minute hand on its place among that button's profiles.
 */
class SwitchProfileModule(
    private val environment: ModuleEnvironment,
    private val dials: DialController,
    override val action: WatchAction = WatchAction.SWITCH_PROFILE,
) : WatchModule {
    override val title = R.string.action_switch_profile
    override val description = R.string.action_switch_profile_description
    private var trigger: ButtonActionFeature? = null
    private var session: WatchSession? = null
    override val feature: WatchFeature? get() = trigger

    // Empty = the next profile for [button].
    private var target by mutableStateOf("")

    // Whose next profile: null = the profiles for all buttons.
    private var button by mutableStateOf<WatchButton?>(null)
    private var seconds by mutableStateOf(DEFAULT_SECONDS)

    private val display = ModuleTask(environment.scope, environment.changed)
    private val confirmations = Channel<HandAngles>(Channel.CONFLATED)
    override val working get() = display.active

    override fun load(store: WatchActionStore?) {
        target = store?.string(TARGET).orEmpty()
        button = WatchButton.entries.firstOrNull { it.name == store?.string(BUTTON) }
        seconds = store?.integer(SECONDS, DEFAULT_SECONDS)?.coerceIn(TemporaryDialDuration.range) ?: DEFAULT_SECONDS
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

        val switched = environment.switchProfile(target.ifEmpty { null }, button, assignment)
        if (switched == null) {
            environment.reportResource(R.string.profiles_apply_failed)
            return
        }
        val own = switched.button
        if (own != null) {
            confirm(watch, ProfileSwitch.hands(own, switched.position))
            return
        }
        // The profile's place in the list, so the wrist tells which one is on now.
        environment.scope.launch {
            sendWatchFeedback(
                watch,
                switched.position,
                eligible = { session === watch && !environment.disconnecting() },
                failed = {},
            )
        }
    }

    /** A further press while the hands still confirm shows its profile without going back to the time first. */
    private fun confirm(watch: WatchSession, hands: HandAngles) {
        confirmations.trySend(hands)
        display.start {
            try {
                var next = confirmations.tryReceive().getOrNull()
                while (next != null && dials.showMainHands(next, action)) {
                    next = withTimeoutOrNull(seconds * MILLIS_PER_SECOND) { confirmations.receive() }
                }
            } finally {
                confirmations.tryReceive()
                withContext(NonCancellable) { if (session === watch) dials.restore(action, cleanup = true) }
            }
        }
    }

    override fun deactivate() = display.cancel()

    override suspend fun cleanup() = display.cleanup()

    override fun onDisconnected() = display.cancel()

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var targetDraft by rememberSaveable { mutableStateOf(target) }
        var buttonDraft by rememberSaveable { mutableStateOf(button) }
        var secondsDraft by rememberSaveable { mutableStateOf(seconds) }
        return object : ModuleEditor {
            override val dirty = targetDraft != target || buttonDraft != button || secondsDraft != seconds
            override val configuration = ModuleConfiguration {
                it.string(TARGET, targetDraft)
                it.string(BUTTON, buttonDraft?.name.orEmpty())
                it.integer(SECONDS, secondsDraft)
            }

            override fun saved() {
                target = targetDraft
                button = buttonDraft
                seconds = secondsDraft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                Text(stringResource(R.string.switch_profile_target))
                (listOf<WatchButton?>(null) + WatchButton.entries).forEach { choice ->
                    CompanionRow(
                        if (choice == null) {
                            stringResource(R.string.switch_profile_next)
                        } else {
                            stringResource(R.string.switch_profile_next_button, buttonLabel(choice))
                        },
                        enabled = editable,
                        onClick = {
                            targetDraft = ""
                            buttonDraft = choice
                        },
                        trailing = {
                            if (targetDraft.isEmpty() && choice == buttonDraft) CompanionIcon(CompanionSymbol.CHECK)
                        },
                    )
                }
                environment.profiles().forEach { (name, own) ->
                    CompanionRow(
                        name,
                        subtitle = own?.let { stringResource(R.string.pusher_name, buttonLabel(it)) },
                        enabled = editable,
                        onClick = { targetDraft = name },
                        trailing = { if (name == targetDraft) CompanionIcon(CompanionSymbol.CHECK) },
                    )
                }
                NumberStepper(
                    stringResource(R.string.timing_show_seconds),
                    secondsDraft,
                    TemporaryDialDuration.range,
                    editable,
                ) { secondsDraft = it }
                Text(stringResource(R.string.switch_profile_guide))
            }
        }
    }

    private companion object {
        const val TARGET = "switch_profile.target"
        const val BUTTON = "switch_profile.button"
        const val SECONDS = "switch_profile.seconds"
        const val DEFAULT_SECONDS = 3
        const val MILLIS_PER_SECOND = 1000L
    }
}
