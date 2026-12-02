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
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.profiles.ButtonPresets
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One gesture switches the preset of one button: to a chosen preset, or to the next one. The main hands confirm
 * it: hour hand on the button (2 top, 3 crown, 4 bottom), minute hand on the preset number.
 */
class SwitchPresetModule(
    private val environment: ModuleEnvironment,
    private val dials: DialController,
    override val action: WatchAction = WatchAction.SWITCH_PRESET,
) : WatchModule {
    override val title = R.string.action_switch_preset
    override val description = R.string.action_switch_preset_description
    private var trigger: ButtonActionFeature? = null
    private var target: WatchSession? = null
    override val feature: WatchFeature? get() = trigger

    private var button by mutableStateOf(WatchButton.TOP)

    // 0 = the next preset.
    private var preset by mutableStateOf(NEXT)
    private var count by mutableStateOf(DEFAULT_COUNT)
    private var seconds by mutableStateOf(DEFAULT_SECONDS)

    private val display = ModuleTask(environment.scope, environment.changed)
    private val confirmations = Channel<HandAngles>(Channel.CONFLATED)
    override val working get() = display.active

    override fun load(store: WatchActionStore?) {
        button = WatchButton.entries.firstOrNull { it.name == store?.string(BUTTON) } ?: WatchButton.TOP
        preset = store?.integer(PRESET, NEXT)?.takeIf { it == NEXT || it in ButtonPresets.NUMBERS } ?: NEXT
        count = store?.integer(COUNT, DEFAULT_COUNT)?.coerceIn(COUNTS) ?: DEFAULT_COUNT
        seconds = store?.integer(SECONDS, DEFAULT_SECONDS)?.coerceIn(TemporaryDialDuration.range) ?: DEFAULT_SECONDS
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.busy() || environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        val session = target ?: return
        var accepted = false
        environment.execute(action) { accepted = true }
        if (!accepted) return

        val number = environment.switchPreset(button, preset.takeIf { it != NEXT }, count, assignment)
        if (number == null) {
            environment.reportResource(R.string.profiles_apply_failed)
            return
        }
        confirm(session, ButtonPresets.hands(button, number))
    }

    /** A further press while the hands still confirm shows its preset without going back to the time first. */
    private fun confirm(session: WatchSession, hands: HandAngles) {
        confirmations.trySend(hands)
        display.start {
            try {
                var next = confirmations.tryReceive().getOrNull()
                while (next != null && dials.showMainHands(next, action)) {
                    next = withTimeoutOrNull(seconds * MILLIS_PER_SECOND) { confirmations.receive() }
                }
            } finally {
                confirmations.tryReceive()
                withContext(NonCancellable) { if (target === session) dials.restore(action, cleanup = true) }
            }
        }
    }

    override fun deactivate() = display.cancel()

    override suspend fun cleanup() = display.cleanup()

    override fun onDisconnected() = display.cancel()

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var buttonDraft by rememberSaveable { mutableStateOf(button) }
        var presetDraft by rememberSaveable { mutableStateOf(preset) }
        var countDraft by rememberSaveable { mutableStateOf(count) }
        var secondsDraft by rememberSaveable { mutableStateOf(seconds) }
        return object : ModuleEditor {
            override val dirty =
                buttonDraft != button || presetDraft != preset || countDraft != count || secondsDraft != seconds
            override val configuration = ModuleConfiguration {
                it.string(BUTTON, buttonDraft.name)
                it.integer(PRESET, presetDraft)
                it.integer(COUNT, countDraft)
                it.integer(SECONDS, secondsDraft)
            }

            override fun saved() {
                button = buttonDraft
                preset = presetDraft
                count = countDraft
                seconds = secondsDraft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                Text(stringResource(R.string.switch_preset_button))
                BUTTON_LABELS.forEach { (choice, label) ->
                    CompanionRow(
                        stringResource(label),
                        enabled = editable,
                        onClick = { buttonDraft = choice },
                        trailing = { if (choice == buttonDraft) CompanionIcon(CompanionSymbol.CHECK) },
                    )
                }
                NumberStepper(
                    stringResource(R.string.switch_preset_number),
                    presetDraft,
                    NEXT..ButtonPresets.NUMBERS.last,
                    editable,
                ) { presetDraft = it }
                if (presetDraft == NEXT) {
                    NumberStepper(stringResource(R.string.switch_preset_count), countDraft, COUNTS, editable) {
                        countDraft = it
                    }
                }
                NumberStepper(
                    stringResource(R.string.timing_show_seconds),
                    secondsDraft,
                    TemporaryDialDuration.range,
                    editable,
                ) { secondsDraft = it }
                Text(stringResource(R.string.switch_preset_guide))
            }
        }
    }

    private companion object {
        const val BUTTON = "switch_preset.button"
        const val PRESET = "switch_preset.preset"
        const val COUNT = "switch_preset.count"
        const val SECONDS = "switch_preset.seconds"
        const val NEXT = 0
        const val DEFAULT_COUNT = 2
        const val DEFAULT_SECONDS = 3
        const val MILLIS_PER_SECOND = 1000L
        val COUNTS = 2..ButtonPresets.NUMBERS.last
        val BUTTON_LABELS = listOf(
            WatchButton.TOP to R.string.button_top,
            WatchButton.CROWN to R.string.button_crown,
            WatchButton.BOTTOM to R.string.button_bottom,
        )
    }
}
