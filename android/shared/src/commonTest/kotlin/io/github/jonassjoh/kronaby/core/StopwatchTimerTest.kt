package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.Countdown
import io.github.jonassjoh.kronaby.core.actions.Stopwatch
import io.github.jonassjoh.kronaby.core.actions.durationHands
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StopwatchTimerTest {
    @Test
    fun stopwatchTogglesAndKeepsLastResult() {
        val watch = Stopwatch()
        assertNull(watch.toggle(1_000))
        assertTrue(watch.running)
        assertEquals(500, watch.elapsed(1_500))
        assertEquals(65_000, watch.toggle(66_000))
        assertFalse(watch.running)
        assertEquals(65_000, watch.elapsed(99_000))
        assertNull(watch.toggle(100_000))
        watch.reset()
        assertEquals(0, watch.elapsed(200_000))
    }

    @Test
    fun countdownReportsRemainingAndNeverNegative() {
        val timer = Countdown()
        assertNull(timer.remaining(0))
        timer.start(1_000, 60_000)
        assertEquals(30_000, timer.remaining(31_000))
        assertEquals(0, timer.remaining(90_000))
        timer.cancel()
        assertFalse(timer.running)
    }

    @Test
    fun durationsShowMinutesOnHourHandAndSecondsOnMinuteHand() {
        assertEquals(HandAngles(30, 180), durationHands(5 * 60_000L + 30_000))
        assertEquals(HandAngles(30, 180), durationHands(65 * 60_000L + 30_000))
        assertEquals(HandAngles(0, 0), durationHands(-5))
    }
}

class DialCycleTest {
    @Test
    fun cyclesInOrderAndStartsAtTheFirstForForeignContent() {
        val cycle = listOf(
            io.github.jonassjoh.kronaby.core.dial.DialContent.TEMPERATURE,
            io.github.jonassjoh.kronaby.core.dial.DialContent.STEPS,
        )
        val d = io.github.jonassjoh.kronaby.core.actions.DialCycle
        assertEquals(cycle[1], d.next(cycle, cycle[0]))
        assertEquals(cycle[0], d.next(cycle, cycle[1]))
        assertEquals(cycle[0], d.next(cycle, io.github.jonassjoh.kronaby.core.dial.DialContent.TIME))
        assertNull(d.next(emptyList(), cycle[0]))
        assertEquals(cycle, d.decode(d.encode(cycle) + ",BOGUS"))
    }
}

class DiceTest {
    @Test
    fun diceResultsPointToNumbersOrMinuteMarks() {
        val d = io.github.jonassjoh.kronaby.core.actions.Dice
        assertEquals(HandAngles(90, 90), d.hands(3, 6))
        assertEquals(HandAngles(0, 0), d.hands(12, 12))
        assertEquals(HandAngles(120, 120), d.hands(20, 20))
    }
}
