package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.Countdown
import io.github.jonassjoh.kronaby.core.actions.Stopwatch
import io.github.jonassjoh.kronaby.core.actions.durationHands
import io.github.jonassjoh.kronaby.core.actions.durationHourHand
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.UvDialScale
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
        // A new run starts at zero.
        assertNull(watch.toggle(100_000))
        assertEquals(1_000, watch.elapsed(101_000))
        assertEquals(100_000, watch.reset(200_000))
        assertFalse(watch.running)
        assertEquals(0, watch.elapsed(200_000))
    }

    @Test
    fun aPausedStopwatchGoesOnFromItsTimeUntilItIsReset() {
        val watch = Stopwatch()
        assertNull(watch.toggle(1_000, resume = true))
        assertEquals(4_000, watch.toggle(5_000, resume = true))
        // The pause itself does not count.
        assertEquals(4_000, watch.elapsed(50_000))
        assertNull(watch.toggle(60_000, resume = true))
        assertEquals(6_000, watch.elapsed(62_000))
        assertEquals(7_000, watch.toggle(63_000, resume = true))
        assertNull(watch.toggle(70_000, resume = true))
        assertEquals(8_000, watch.toggle(71_000, resume = true))

        assertEquals(8_000, watch.reset(90_000))
        assertNull(watch.toggle(100_000, resume = true))
        assertEquals(500, watch.elapsed(100_500))
    }

    @Test
    fun wholeHoursFollowTheScalePrintedOnTheSmallDial() {
        fun hand(hours: Int, capabilities: DialCapabilities) =
            durationHourHand(hours * 3_600_000L + 59 * 60_000L, capabilities, 1)

        val date = DialCapabilities(faceCount = 3, uvScales = mapOf(1 to UvDialScale.THIRTY_ONE))
        assertEquals(HandAngles(0, 0), hand(0, date))
        assertEquals(HandAngles(12, 12), hand(1, date))
        assertEquals(HandAngles(300, 300), hand(25, date))
        val twelve = DialCapabilities(faceCount = 3, uvScales = mapOf(1 to UvDialScale.TWELVE))
        assertEquals(HandAngles(90, 90), hand(3, twelve))
        assertEquals(HandAngles(30, 30), hand(13, twelve))
        val twentyFour = DialCapabilities(faceCount = 3, uvScales = mapOf(1 to UvDialScale.TWENTY_FOUR))
        assertEquals(HandAngles(195, 195), hand(13, twentyFour))
        val hundred = DialCapabilities(faceCount = 3, hundredScaleDials = setOf(1))
        assertEquals(HandAngles(150, 150), hand(50, hundred))
        assertNull(hand(1, DialCapabilities(faceCount = 3)))
        assertNull(hand(1, DialCapabilities(faceCount = 1)))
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
