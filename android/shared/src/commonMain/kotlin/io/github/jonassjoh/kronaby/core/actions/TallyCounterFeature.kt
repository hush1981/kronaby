package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

data class TallyCounterSettings(val vibrateOnInput: Boolean = false)

/**
 * Owns tally activation and button routing; TallyCounter owns the pure counting rules. The main-hand display goes
 * through the host's WatchHandDisplay, so the dial lock and ownership apply.
 */
class TallyCounterFeature(watch: WatchCommandClient, override val action: WatchAction = WatchAction.TALLY_COUNTER) :
    CommandWatchFeature(
        watch,
        setOf(WatchCommand.DEFAULT_COMPLICATIONS, WatchCommand.REMOTE_DATA),
    ) {
    fun start(counter: TallyCounter): TallyCounter = counter.copy(active = true)

    fun exit(counter: TallyCounter): TallyCounter = counter.copy(active = false)

    fun reset(counter: TallyCounter): TallyCounter = counter.copy(value = 0)

    fun adjust(counter: TallyCounter, delta: Int): TallyCounter = counter.adjust(delta)

    fun onEvent(counter: TallyCounter, event: WatchButtonEvent, assignment: ActionAssignment?): TallyCounter {
        if (counter.active) return counter.onEvent(event)
        if (!matches(event, assignment)) return counter

        // The start gesture is consumed here; it must not also increment or exit the new mode.
        return start(counter)
    }

    fun wantsFeedback(
        counter: TallyCounter,
        event: WatchButtonEvent,
        assignment: ActionAssignment?,
        settings: TallyCounterSettings,
    ): Boolean = settings.vibrateOnInput && watch.hasCommand(WatchCommand.VIBRATOR_START) &&
        (
            counter.handles(event) ||
                (!counter.active && matches(event, assignment))
            )

    suspend fun vibrateFeedback() {
        watch.send(WatchCommand.VIBRATOR_START, WatchProtocol::vibration)
    }
}
