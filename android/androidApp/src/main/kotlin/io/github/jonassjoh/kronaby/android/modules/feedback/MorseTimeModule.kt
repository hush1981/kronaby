package io.github.jonassjoh.kronaby.android.modules.feedback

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
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.MorseTime
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    private var dotMillis by mutableIntStateOf(MorseTime.DEFAULT_DOT_MILLIS)
    private val playback = ModuleTask(environment.scope, environment.changed)

    // Working, not active: notifications and background writes wait, other pushers and macros still run.
    override val working get() = playback.active

    override fun load(store: WatchActionStore?) {
        dotMillis = (store?.integer(DOT, MorseTime.DEFAULT_DOT_MILLIS) ?: MorseTime.DEFAULT_DOT_MILLIS)
            .coerceIn(MorseTime.DOT_MILLIS)
    }

    override fun bind(session: WatchSession) {
        playback.cancel()
        target = session
        trigger = ButtonActionFeature(session, action)
    }

    override fun onDisconnected() {
        playback.cancel()
        trigger?.onDisconnected()
    }

    override fun deactivate() = playback.cancel()

    override suspend fun cleanup() = playback.cleanup()

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        val session = target ?: return
        if (playback.active) {
            playback.cancel()
            return
        }
        var accepted = false
        environment.execute(action) { accepted = true }
        if (!accepted) return
        val time = now()
        val dot = dotMillis
        playback.start {
            try {
                for (pattern in MorseTime.patterns(time.hour, time.minute, dot)) {
                    // A skipped digit would read as a different time.
                    val failed = { if (target === session) environment.failConnection() }
                    if (!sendWatchPattern(session, pattern, { target === session }, failed)) break
                    delay(MorseTime.digitGapMillis(dot))
                }
            } catch (stopped: CancellationException) {
                // Stopped: end the digit that is still vibrating.
                withContext(NonCancellable) {
                    if (target === session && session.hasCommand(WatchCommand.VIBRATOR_END)) {
                        runCatching { session.send(WatchCommand.VIBRATOR_END, WatchProtocol::stopVibration) }
                    }
                }
                throw stopped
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
