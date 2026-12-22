package io.github.jonassjoh.kronaby.android.modules.timing

import android.os.SystemClock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.dial.TimingDisplay
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.Stopwatch
import io.github.jonassjoh.kronaby.core.actions.StopwatchFeature
import io.github.jonassjoh.kronaby.core.actions.StopwatchPressAction
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.actions.displayTemporaryDial
import io.github.jonassjoh.kronaby.core.actions.durationHands
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Press = start or go on (one pulse) / stop or pause (two pulses). On a stop the main hands show the time for a few
 * seconds: hour hand = minutes, minute hand = seconds, and small dial 1 the whole hours where that is switched on.
 * Timing runs on the phone.
 */
class StopwatchModule(
    private val environment: ModuleEnvironment,
    private val dials: TimingDisplay,
    override val action: WatchAction = WatchAction.STOPWATCH,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : WatchModule,
    ResettableStopwatch {
    override val title = R.string.action_stopwatch
    override val description = R.string.action_stopwatch_description
    private var trigger: StopwatchFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private val stopwatch = Stopwatch()
    override var running by mutableStateOf(false)
        private set
    private var lastResult by mutableLongStateOf(0L)
    private var seconds by mutableStateOf(DEFAULT_SHOW_SECONDS)
    private var live by mutableStateOf(false)
    private var pressAction by mutableStateOf(StopwatchPressAction.STOP)
    private var hours by mutableStateOf(false)
    private val display = ModuleTask(environment.scope, environment.changed)

    // What follows the last press: pulses, then hands. The next press replaces it.
    private var reaction: Job? = null

    // While the live display runs, its own write keeps the dial busy for part of every second.
    private var liveShowing = false
    override val working get() = display.active
    override val elapsed: Long get() = stopwatch.elapsed(now())
    override val writing: Boolean get() = liveShowing && dials.working

    init {
        environment.stopwatches.add(this)
    }

    override fun load(store: WatchActionStore?) {
        seconds = store?.integer(SECONDS, DEFAULT_SHOW_SECONDS)?.coerceIn(TemporaryDialDuration.range)
            ?: DEFAULT_SHOW_SECONDS
        live = store?.boolean(LIVE, false) ?: false
        pressAction = store?.string(PRESS)
            ?.let { name -> StopwatchPressAction.entries.firstOrNull { it.name == name } } ?: StopwatchPressAction.STOP
        hours = store?.boolean(HOURS, false) ?: false
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = StopwatchFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        // The stop press must not be dropped for the live display's own write. Busy for another reason drops it as
        // before.
        if ((environment.busy() && !writing) || environment.disconnecting() ||
            trigger?.requested(event, assignment) != true
        ) {
            return
        }
        val session = target ?: return
        var result: Long? = null
        var toggled = false
        environment.execute(action) {
            result = stopwatch.toggle(now(), resume = pressAction == StopwatchPressAction.PAUSE)
            toggled = true
        }
        if (!toggled) return
        running = stopwatch.running
        val stoppedAt = result
        if (stoppedAt != null) lastResult = stoppedAt
        react {
            // Also at a start in live mode: while the result of the run before is on the hands, the live display
            // cannot begin.
            if (stoppedAt != null || live) display.cleanup()
            pulse(session, if (stoppedAt == null) 1 else 2)
            if (stoppedAt != null) {
                show(session, stoppedAt)
            } else if (live && stopwatch.running) {
                showLive(session)
            }
        }
    }

    override fun reset(confirm: Boolean) {
        val had = stopwatch.reset(now())
        running = false
        lastResult = 0
        val session = target
        react {
            display.cleanup()
            if (confirm && session != null) {
                pulse(session, RESET_PULSES)
                if (had > 0) show(session, had)
            }
        }
    }

    /** One reaction at a time: a quick second press must not find the hands of the first one in its way. */
    private fun react(block: suspend () -> Unit) {
        val previous = reaction
        reaction = environment.scope.launch {
            previous?.cancelAndJoin()
            block()
        }
    }

    private suspend fun pulse(session: WatchSession, count: Int) {
        sendWatchFeedback(session, count, eligible = { target === session }, failed = {})
    }

    /** Minutes and seconds on the main hands, the whole hours on the small dial after them where wanted. */
    private suspend fun showDuration(millis: Long): Boolean =
        dials.showHands(listOfNotNull(durationHands(millis), if (hours) dials.hourHand(millis) else null), action)

    /** Live: the hands follow the running time every second until the stopwatch stops. */
    private fun showLive(session: WatchSession) {
        display.start {
            liveShowing = true
            try {
                while (stopwatch.running) {
                    // A stop can now arrive during the write; cancelling a GATT write half way closes the link.
                    val shown = withContext(NonCancellable) { showDuration(stopwatch.elapsed(now())) }
                    if (!shown) break
                    delay(LIVE_STEP_MILLIS)
                }
            } finally {
                liveShowing = false
                withContext(NonCancellable) { if (target === session) dials.restore(action, cleanup = true) }
            }
        }
    }

    private fun show(session: WatchSession, millis: Long) {
        display.start {
            displayTemporaryDial(
                seconds,
                show = {
                    val displayed = showDuration(millis)
                    // Kept awake like other temporary results: a sleeping phone would leave the hands standing.
                    if (displayed) dials.keepTemporaryDisplayAwake(action, seconds)
                    displayed
                },
                restore = { if (target === session) dials.restore(action, cleanup = true) },
            )
        }
    }

    override fun deactivate() {
        reaction?.cancel()
        display.cancel()
    }

    override suspend fun cleanup() {
        reaction?.cancelAndJoin()
        display.cleanup()
    }

    override fun onDisconnected() {
        reaction?.cancel()
        display.cancel()
    }

    @Composable
    override fun Mode() {
        Text(
            when {
                running -> stringResource(R.string.stopwatch_running)

                pressAction == StopwatchPressAction.PAUSE && lastResult > 0 ->
                    stringResource(R.string.stopwatch_paused, formatDuration(lastResult))

                else -> stringResource(R.string.stopwatch_last, formatDuration(lastResult))
            },
        )
        CompanionRow(stringResource(R.string.stopwatch_reset), onClick = { reset(confirm = false) })
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var duration by rememberSaveable { mutableStateOf(seconds) }
        var liveDraft by rememberSaveable { mutableStateOf(live) }
        var press by rememberSaveable { mutableStateOf(pressAction) }
        var hoursDraft by rememberSaveable { mutableStateOf(hours) }
        return object : ModuleEditor {
            override val dirty =
                duration != seconds || liveDraft != live || press != pressAction || hoursDraft != hours
            override val valid = duration in TemporaryDialDuration.range
            override val configuration = ModuleConfiguration {
                it.integer(SECONDS, duration)
                it.boolean(LIVE, liveDraft)
                it.string(PRESS, press.name)
                it.boolean(HOURS, hoursDraft)
            }

            override fun saved() {
                seconds = duration
                live = liveDraft
                pressAction = press
                hours = hoursDraft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                DialChoice(
                    stringResource(R.string.stopwatch_press_while_running),
                    press,
                    StopwatchPressAction.entries,
                    {
                        stringResource(
                            when (it) {
                                StopwatchPressAction.STOP -> R.string.stopwatch_press_stop
                                StopwatchPressAction.PAUSE -> R.string.stopwatch_press_pause
                            },
                        )
                    },
                    editable,
                    { press = it },
                )
                if (press == StopwatchPressAction.PAUSE) Text(stringResource(R.string.stopwatch_pause_guide))
                CompanionSwitchRow(
                    stringResource(R.string.timing_live),
                    stringResource(R.string.timing_live_description),
                    liveDraft,
                    editable,
                ) { liveDraft = it }
                CompanionSwitchRow(
                    stringResource(R.string.stopwatch_hours),
                    stringResource(R.string.stopwatch_hours_description),
                    hoursDraft,
                    editable,
                ) { hoursDraft = it }
                NumberStepper(stringResource(R.string.timing_show_seconds), duration, SHOW_RANGE, editable) {
                    duration = it
                }
                Text(stringResource(R.string.timing_hands_guide))
            }
        }
    }

    private companion object {
        const val SECONDS = "stopwatch.show_seconds"
        const val LIVE = "stopwatch.live"
        const val PRESS = "stopwatch.press"
        const val HOURS = "stopwatch.hours"
        const val RESET_PULSES = 3
        const val LIVE_STEP_MILLIS = 1_000L
        const val DEFAULT_SHOW_SECONDS = 8
        val SHOW_RANGE = 3..60
    }
}

internal fun formatDuration(millis: Long): String {
    val total = millis / 1000
    return if (total >= 3600) {
        "%d:%02d:%02d".format(total / 3600, total / 60 % 60, total % 60)
    } else {
        "%d:%02d".format(total / 60, total % 60)
    }
}
