package io.github.jonassjoh.kronaby.android.modules.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.MorseTime
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Vibrates the phone's time of day as four Morse digits (24-hour), so it can be read without looking. A second
 * press while it plays stops it.
 */
class MorseTimeModule(
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.MORSE_TIME,
    private val now: () -> LocalTime = LocalTime::now,
) : WatchModule {
    override val title = R.string.action_morse_time
    override val description = R.string.action_morse_time_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private var job: Job? = null
    private var dotMillis by mutableIntStateOf(MorseTime.DEFAULT_DOT_MILLIS)
    private var playing by mutableStateOf(false)

    // Active while playing, so notifications and other actions don't vibrate between the digits.
    override val active get() = playing

    override fun load(store: WatchActionStore?) {
        dotMillis = (store?.integer(DOT, MorseTime.DEFAULT_DOT_MILLIS) ?: MorseTime.DEFAULT_DOT_MILLIS)
            .coerceIn(MorseTime.DOT_MILLIS)
    }

    override fun bind(session: WatchSession) {
        job?.cancel()
        target = session
        trigger = ButtonActionFeature(session, action)
    }

    override fun onDisconnected() {
        job?.cancel()
        trigger?.onDisconnected()
    }

    override fun deactivate() {
        job?.cancel()
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        val session = target ?: return
        if (job?.isActive == true) {
            job?.cancel()
            return
        }
        var accepted = false
        environment.execute(action) { accepted = true }
        if (!accepted) return
        val time = now()
        val dot = dotMillis
        playing = true
        environment.changed()
        job = environment.scope.launch {
            try {
                for (pattern in MorseTime.patterns(time.hour, time.minute, dot)) {
                    sendWatchPattern(session, pattern, eligible = { target === session }, failed = {})
                    delay(MorseTime.digitGapMillis(dot))
                }
            } finally {
                playing = false
                environment.changed()
            }
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var dotDraft by rememberSaveable { mutableIntStateOf(dotMillis) }
        return object : ModuleEditor {
            override val dirty = dotDraft != dotMillis
            override val configuration = ModuleConfiguration { it.integer(DOT, dotDraft) }

            override fun saved() {
                dotMillis = dotDraft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                NumberStepper(
                    stringResource(R.string.morse_time_dot),
                    dotDraft,
                    MorseTime.DOT_MILLIS,
                    editable,
                    step = DOT_STEP,
                ) { dotDraft = it }
            }

            @Composable
            override fun Guide() {
                androidx.compose.material3.Text(stringResource(R.string.morse_time_guide))
            }
        }
    }

    private companion object {
        const val DOT = "morse_time.dot_millis"
        const val DOT_STEP = 20
    }
}
