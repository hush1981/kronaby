package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.HandAngles

/**
 * Phone-side stopwatch (fork). The watch's own `stopwatch` command is undocumented, so timing runs on the phone and
 * the result is shown on the main hands. Times are monotonic milliseconds supplied by the caller.
 */
class Stopwatch {
    private var startedAt: Long? = null
    var lastElapsed: Long = 0
        private set
    val running: Boolean get() = startedAt != null

    /** Starts a new run when stopped; stops and returns the elapsed time when running. */
    fun toggle(now: Long): Long? {
        val start = startedAt
        if (start == null) {
            startedAt = now
            return null
        }
        startedAt = null
        lastElapsed = (now - start).coerceAtLeast(0)
        return lastElapsed
    }

    fun elapsed(now: Long): Long = startedAt?.let { (now - it).coerceAtLeast(0) } ?: lastElapsed

    fun reset() {
        startedAt = null
        lastElapsed = 0
    }
}

/** Phone-side countdown timer (fork). */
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

private const val DEGREES_PER_MARK = 6

class StopwatchFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.STOPWATCH) :
    ButtonActionFeature(watch, action)

class TimerFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.TIMER) :
    ButtonActionFeature(watch, action)

/** Fork: a die rolled on the phone and shown on the main hands. */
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
