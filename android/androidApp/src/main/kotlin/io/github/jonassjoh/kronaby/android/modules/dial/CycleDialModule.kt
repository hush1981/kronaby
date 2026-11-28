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
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.android.ui.dial.contentLabel
import io.github.jonassjoh.kronaby.android.ui.dial.dialTitle
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.CycleDialFeature
import io.github.jonassjoh.kronaby.core.actions.DialCycle
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import io.github.jonassjoh.kronaby.core.dial.returnToContent
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.launch

/**
 * Each press switches the chosen dial to the next content of its list (wrapping) and keeps it there, e.g.
 * temperature → date → steps. The watch pulses as many times as the new content's position (fork).
 */
class CycleDialModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    private val dials: DialController,
    override val action: WatchAction = WatchAction.CYCLE_DIAL,
) : WatchModule {
    override val title = R.string.action_cycle_dial
    override val description = R.string.action_cycle_dial_description
    private var trigger: CycleDialFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private var dialIndex by mutableStateOf(1)
    private var cycle by mutableStateOf(listOf(DialContent.TEMPERATURE, DialContent.STEPS))

    override fun load(store: WatchActionStore?) {
        dialIndex = store?.integer(DIAL, 1)?.coerceIn(0, 2) ?: 1
        cycle = store?.string(CONTENTS)?.let(DialCycle::decode)?.takeIf { it.size >= 2 }
            ?: listOf(DialContent.TEMPERATURE, DialContent.STEPS)
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = CycleDialFeature(session, action)
    }

    private fun usable(content: DialContent, mode: WatchFaceMode): Boolean =
        dials.supports(content, dialIndex) && (mode != WatchFaceMode.RESTORE_ONLY || returnToContent(content))

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.busy() || environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        val session = target ?: return
        val configuration = dials.state.value.configuration
        val mode = configuration.mode
        val available = cycle.filter { usable(it, mode) }
        val dial = configuration.dials.getOrNull(dialIndex)
        if (mode == WatchFaceMode.OFF || available.isEmpty() || dial == null ||
            dials.state.value.dialLocked(dialIndex)
        ) {
            environment.report(context.getString(R.string.cycle_dial_unavailable))
            return
        }
        val next = DialCycle.next(available, dial.content) ?: return
        var saved = false
        environment.execute(action) {
            val dialsList = configuration.dials.toMutableList().apply { this[dialIndex] = dial.copy(content = next) }
            saved = dials.save(configuration.copy(dials = dialsList))
        }
        if (!saved) {
            environment.report(context.getString(R.string.cycle_dial_unavailable))
            return
        }
        environment.scope.launch {
            sendWatchFeedback(session, available.indexOf(next) + 1, eligible = { target === session }, failed = {})
            // Restore only never writes in the background; put the new choice on the watch right away.
            if (mode == WatchFaceMode.RESTORE_ONLY) dials.restore(action, cleanup = true)
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        val dialState by dials.state.collectAsStateWithLifecycle()
        var index by rememberSaveable { mutableStateOf(dialIndex) }
        var selectedText by rememberSaveable { mutableStateOf(DialCycle.encode(cycle)) }
        val selected = DialCycle.decode(selectedText)
        return object : ModuleEditor {
            override val dirty = index != dialIndex || selected != cycle
            override val valid = selected.size >= 2
            override val validationError = R.string.cycle_dial_pick_two
            override val configuration = ModuleConfiguration {
                it.integer(DIAL, index)
                it.string(CONTENTS, selectedText)
            }

            override fun saved() {
                dialIndex = index
                cycle = selected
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
                Text(stringResource(R.string.cycle_dial_contents))
                DialContent.entries.filter { it in selected || dials.supports(it, index) }.forEach { content ->
                    CompanionSwitchRow(contentLabel(content), "", content in selected, editable) { on ->
                        selectedText = DialCycle.encode(if (on) selected + content else selected - content)
                    }
                }
                Text(stringResource(R.string.cycle_dial_guide))
            }
        }
    }

    private companion object {
        const val DIAL = "cycle_dial.index"
        const val CONTENTS = "cycle_dial.contents"
    }
}
