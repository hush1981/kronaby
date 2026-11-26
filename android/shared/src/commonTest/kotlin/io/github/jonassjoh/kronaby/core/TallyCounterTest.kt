package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.TallyCounter
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TallyCounterTest {
    @Test
    fun phoneAdjustmentsRequireActiveModeAndClampWithoutIntegerOverflow() {
        assertEquals(TallyCounter(7), TallyCounter(7).adjust(1))
        assertEquals(TallyCounter(8, true), TallyCounter(7, true).adjust(1))
        assertEquals(TallyCounter(6, true), TallyCounter(7, true).adjust(-1))
        assertEquals(TallyCounter(0, true), TallyCounter(0, true).adjust(-1))
        assertEquals(TallyCounter(3599, true), TallyCounter(3599, true).adjust(1))
        assertEquals(TallyCounter(3599, true), TallyCounter(7, true).adjust(Int.MAX_VALUE))
        assertEquals(TallyCounter(0, true), TallyCounter(7, true).adjust(Int.MIN_VALUE))
    }

    @Test
    fun sideButtonsApplyEachPressSizeInBothDirections() {
        val steps = mapOf(
            WatchGesture.PRESS to 1,
            WatchGesture.DOUBLE_PRESS to 2,
            WatchGesture.TRIPLE_PRESS to 3,
            WatchGesture.QUADRUPLE_PRESS to 4,
            WatchGesture.LONG_PRESS to 10,
            WatchGesture.DOUBLE_LONG_PRESS to 10,
            WatchGesture.TRIPLE_LONG_PRESS to 10,
            WatchGesture.QUADRUPLE_LONG_PRESS to 10,
        )
        for ((gesture, step) in steps) {
            val initial = TallyCounter(100, active = true)
            assertEquals(100 + step, initial.onEvent(event(WatchButton.TOP, gesture)).value)
            assertEquals(100 - step, initial.onEvent(event(WatchButton.BOTTOM, gesture)).value)
        }
    }

    @Test
    fun boundsClampInsteadOfWrapping() {
        assertEquals(0, TallyCounter(3, true).onEvent(event(WatchButton.BOTTOM, WatchGesture.LONG_PRESS)).value)
        assertEquals(3599, TallyCounter(3595, true).onEvent(event(WatchButton.TOP, WatchGesture.LONG_PRESS)).value)
        assertEquals(720, TallyCounter(719, true).onEvent(event(WatchButton.TOP, WatchGesture.PRESS)).value)
        assertFailsWith<IllegalArgumentException> { TallyCounter(-1) }
        assertFailsWith<IllegalArgumentException> { TallyCounter(3600) }
    }

    @Test
    fun crownSingleExitsOtherPressesResetAndReleaseDoesNothing() {
        val initial = TallyCounter(61, true)
        val exited = initial.onEvent(event(WatchButton.CROWN, WatchGesture.PRESS))
        assertFalse(exited.active)
        assertEquals(61, exited.value)
        for (gesture in WatchGesture.entries.filter {
            it != WatchGesture.PRESS && it != WatchGesture.LONG_PRESS_RELEASE
        }) {
            val reset = initial.onEvent(event(WatchButton.CROWN, gesture))
            assertTrue(reset.active)
            assertEquals(0, reset.value)
        }
        assertEquals(initial, initial.onEvent(event(WatchButton.CROWN, WatchGesture.LONG_PRESS_RELEASE)))
    }

    @Test
    fun inactiveUnknownAndReleaseEventsNeverChangeTheCounter() {
        val inactive = TallyCounter(20)
        assertEquals(inactive, inactive.onEvent(event(WatchButton.TOP, WatchGesture.PRESS)))
        val active = inactive.copy(active = true)
        for (event in listOf(
            WatchButtonEvent(99, 1),
            WatchButtonEvent(0, 99),
            event(WatchButton.TOP, WatchGesture.LONG_PRESS_RELEASE),
            event(WatchButton.BOTTOM, WatchGesture.ULTRA_LONG_PRESS),
        )) {
            assertEquals(active, active.onEvent(event))
        }
    }

    @Test
    fun handsCarryAtSixtyAndRepresentMaximumWithoutContinuousHourDrift() {
        for ((value, angles) in mapOf(
            0 to (0 to 0),
            1 to (0 to 6),
            59 to (0 to 354),
            60 to (6 to 0),
            61 to (6 to 6),
            120 to (12 to 0),
            719 to (66 to 354),
            720 to (72 to 0),
            3599 to (354 to 354),
        )) {
            val counter = TallyCounter(value)
            assertEquals(angles, counter.hourDegrees to counter.minuteDegrees)
        }
    }

    @Test
    fun genericStartTriggerMatchesOnlySelectedCombinationAndRejectsRelease() {
        val trigger = ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS)
        assertTrue(trigger.matches(event(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS)))
        assertFalse(trigger.matches(event(WatchButton.TOP, WatchGesture.DOUBLE_PRESS)))
        assertFalse(trigger.matches(event(WatchButton.BOTTOM, WatchGesture.PRESS)))
        assertFailsWith<IllegalArgumentException> { ActionTrigger(WatchButton.CROWN, WatchGesture.LONG_PRESS_RELEASE) }
    }

    private fun event(button: WatchButton, gesture: WatchGesture) = WatchButtonEvent(button.wireId, gesture.wireId)
}
