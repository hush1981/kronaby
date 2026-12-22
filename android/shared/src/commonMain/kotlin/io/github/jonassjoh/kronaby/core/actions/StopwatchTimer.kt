package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.uvDialScale

/**
 * Phone-side stopwatch. The watch's own `stopwatch` command is undocumented, so timing runs on the phone and
 * the result is shown on the main hands. Times are monotonic milliseconds supplied by the caller.
 */
class Stopwatch {
    private var startedAt: Long? = null

    // What a resumed run had before its pause.
    private var before = 0L
    var lastElapsed: Long = 0
        private set
    val running: Boolean get() = startedAt != null

    /**
     * Starts when stopped: from zero, or with [resume] from the time it was stopped at. Stops and returns the
     * elapsed time when running.
     */
    fun toggle(now: Long, resume: Boolean = false): Long? {
        if (!running) {
            before = if (resume) lastElapsed else 0
            startedAt = now
            return null
        }
        lastElapsed = elapsed(now)
        startedAt = null
        return lastElapsed
    }

    fun elapsed(now: Long): Long = startedAt?.let { before + (now - it).coerceAtLeast(0) } ?: lastElapsed

    /** Stops at zero and returns the time it had. */
    fun reset(now: Long): Long {
        val elapsed = elapsed(now)
        startedAt = null
        before = 0
        lastElapsed = 0
        return elapsed
    }
}

/** What a press does while the stopwatch runs. After a pause the next press goes on, after a stop it starts anew. */
enum class StopwatchPressAction { STOP, PAUSE }

/** Phone-side countdown timer. */
class Countdown {
    var endsAt: Long? = null
        private set
    val running: Boolean get() = endsAt != null

    fun start(now: Long, durationMillis: Long) {
        require(durationMillis > 0)
        endsAt = now + durationMillis
    }

    fun remaining(now: Long): Long? = endsAt?.let { (it - now).coerceAtLeast(0) }

    fun cancel() {
        endsAt = null
    }
}

enum class TimerPressAction { SHOW_REMAINING, CANCEL }

object TimerDuration {
    const val DEFAULT_MINUTES = 5
    val minutes = 1..180
}

/**
 * A duration on the main hands: the hour hand points to the minutes (as minute marks, 0–59) and the minute hand to
 * the seconds. Whole hours wrap, so 1:05:30 shows like 5:30.
 */
fun durationHands(millis: Long): HandAngles {
    val total = millis.coerceAtLeast(0) / 1000
    val minutes = (total / 60 % 60).toInt()
    val seconds = (total % 60).toInt()
    return HandAngles(minutes * DEGREES_PER_MARK, seconds * DEGREES_PER_MARK)
}

/**
 * The whole hours of a duration on small dial [index], by the scale printed there: 0–12, 0–24, 0–30 (the date
 * scale) or 0–100. Null where the watch reports none of them.
 */
fun durationHourHand(millis: Long, capabilities: DialCapabilities, index: Int): HandAngles? {
    val hours = millis.coerceAtLeast(0) / MILLIS_PER_HOUR
    val scale = uvDialScale(capabilities, index)
    val degrees = when {
        scale != null -> hours % scale.divisor.toInt() * (360 / scale.divisor.toInt())

        // 100 is at minute 50.
        index in capabilities.hundredScaleDials -> hours % 100 * 3

        else -> return null
    }.toInt()
    return HandAngles(degrees, degrees)
}

private const val DEGREES_PER_MARK = 6
private const val MILLIS_PER_HOUR = 3_600_000L

class StopwatchFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.STOPWATCH) :
    ButtonActionFeature(watch, action)

class TimerFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.TIMER) :
    ButtonActionFeature(watch, action)

/** A die rolled on the phone and shown on the main hands. */
object Dice {
    val SIDES = listOf(2, 4, 6, 8, 10, 12, 20)
    const val DEFAULT_SIDES = 6

    /** Up to 12: both hands on the dial number. Above 12 (d20): both hands on the minute mark. */
    fun hands(result: Int, sides: Int): HandAngles {
        require(sides in SIDES && result in 1..sides)
        val degrees = if (sides <= 12) result % 12 * 30 else result * DEGREES_PER_MARK
        return HandAngles(degrees, degrees)
    }
}

class DiceFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.DICE) :
    ButtonActionFeature(watch, action)
