package io.github.jonassjoh.kronaby.android.modules.dial

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.dial.DialController
import io.github.jonassjoh.kronaby.android.dial.DialSettingsCodec
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.android.ui.dial.DialSettingsEditor
import io.github.jonassjoh.kronaby.android.ui.dial.dialTitle
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.actions.displayTemporaryDial
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import java.time.ZoneId

class TemporaryDialModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    private val dials: DialController,
    override val action: WatchAction = WatchAction.TEMPORARY_DIAL,
) : WatchModule {
    override val title = R.string.action_temporary_dial
    override val description = R.string.action_temporary_dial_description
    private var trigger: TemporaryDialFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var selected by mutableStateOf(DialSettings(content = DialContent.WORLD_TIME))
    private var dialIndex by mutableStateOf(0)
    private var seconds by mutableStateOf(TemporaryDialDuration.DEFAULT_SECONDS)
    private val mode = ModuleTask(environment.scope, environment.changed)
    private val showing get() = mode.active
    override val active get() = showing
    override val working get() = mode.active
    private var target: WatchSession? = null

    override fun load(store: WatchActionStore?) {
        val zone = ZoneId.systemDefault().id
        selected = store?.string(SETTINGS)?.let(DialSettingsCodec::decode)
            ?: DialSettings(content = DialContent.WORLD_TIME, zone = zone, homeZone = zone)
        dialIndex = store?.integer(DIAL)?.coerceIn(0, 2) ?: 0
        seconds = store?.integer(SECONDS, TemporaryDialDuration.DEFAULT_SECONDS)?.coerceIn(TemporaryDialDuration.range)
            ?: TemporaryDialDuration.DEFAULT_SECONDS
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = TemporaryDialFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (showing || environment.busy() || environment.disconnecting() ||
            trigger?.requested(event, assignment) != true
        ) {
            return
        }
        val session = target ?: return
        // Fork: name the condition that is missing instead of one generic hint.
        val reason = when {
            !dials.state.value.configuration.temporaryDisplays -> R.string.temporary_reason_mode
            !dials.state.value.canSetDials -> R.string.temporary_reason_no_dials
            dialIndex !in 0 until dials.state.value.capabilities.faceCount -> R.string.temporary_reason_no_such_dial
            dials.state.value.dialLocked(dialIndex) -> R.string.temporary_reason_locked
            !dials.supports(selected.content, dialIndex) -> R.string.temporary_reason_content
            else -> null
        }
        if (reason != null) {
            environment.report(context.getString(reason))
            return
        }
        environment.execute(action) {
            mode.start {
                displayTemporaryDial(
                    seconds,
                    show = {
                        val displayed = dials.showTemporary(dialIndex, selected, action)
                        if (displayed) dials.keepTemporaryDisplayAwake(action, seconds)
                        displayed
                    },
                    restore = {
                        if (target === session) dials.restore(action, cleanup = true)
                    },
                )
            }
        }
    }

    override fun deactivate() {
        mode.cancel()
    }

    override suspend fun cleanup() {
        mode.cleanup()
    }

    override fun onDisconnected() {
        mode.cancel()
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        val dialState by dials.state.collectAsStateWithLifecycle()
        var settingsText by rememberSaveable { mutableStateOf(DialSettingsCodec.encode(selected)) }
        var index by rememberSaveable { mutableStateOf(dialIndex) }
        var duration by rememberSaveable { mutableStateOf(seconds) }
        val settings = DialSettingsCodec.decode(settingsText) ?: selected
        return object : ModuleEditor {
            override val dirty = settings != selected || index != dialIndex || duration != seconds
            override val valid = duration in TemporaryDialDuration.range
            override val configuration = ModuleConfiguration { writer ->
                writer.string(SETTINGS, settingsText)
                writer.integer(DIAL, index)
                writer.integer(SECONDS, duration)
            }

            override fun saved() {
                selected = settings
                dialIndex = index
                seconds = duration
            }

            @Composable
            override fun Settings(editable: Boolean) {
                DialChoice(
                    stringResource(R.string.dial_target),
                    index,
                    (0 until dialState.capabilities.faceCount.coerceAtLeast(1)).filterNot(dialState::dialLocked),
                    { dialTitle(it) },
                    editable,
                    { index = it },
                )
                NumberStepper(
                    stringResource(R.string.dial_duration),
                    duration,
                    TemporaryDialDuration.range,
                    editable,
                ) { duration = it }
                DialSettingsEditor(settings, editable, { dials.supports(it, index) }) {
                    settingsText = DialSettingsCodec.encode(it)
                }
                Text(stringResource(R.string.dial_temporary_prerequisite))
                if (dialState.dialLocked(0)) Text(stringResource(R.string.dial_main_locked))
            }
        }
    }

    @Composable
    override fun Recovery() {
        if (showing) CompanionRow(stringResource(R.string.dial_end_temporary), onClick = ::deactivate)
    }

    private companion object {
        const val SETTINGS = "temporary_dial.settings"
        const val DIAL = "temporary_dial.index"
        const val SECONDS = "temporary_dial.seconds"
    }
}
