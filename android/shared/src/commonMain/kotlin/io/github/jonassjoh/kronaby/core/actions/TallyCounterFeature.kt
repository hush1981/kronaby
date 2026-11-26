package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

data class TallyCounterSettings(val vibrateOnInput: Boolean = false)

/** Owns tally activation, button routing and main-hand display; TallyCounter owns the pure counting rules. */
class TallyCounterFeature(watch: WatchCommandClient, override val action: WatchAction = WatchAction.TALLY_COUNTER) :
    CommandWatchFeature(
        watch,
        setOf(WatchCommand.DEFAULT_COMPLICATIONS, WatchCommand.REMOTE_DATA),
    ) {
    private val display = DialWriter(watch)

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

    /** Caller serializes display updates and persists its recovery marker before calling this. */
    suspend fun show(counter: TallyCounter) {
        require(counter.active) { "Start the counter before showing its hands" }
        check(availability().available) { "Tally hand display requires comp_def and remote_data commands" }

        display.showMain(HandAngles(counter.hourDegrees, counter.minuteDegrees))
    }

    /** Selects normal main-dial time; does not claim to restore arbitrary previous overlays. */
    suspend fun returnToTime() {
        check(availability().available) { "Return to time requires comp_def and remote_data commands" }
        display.returnToTime()
    }

    override fun onDisconnected() {
        display.reset()
    }
}
