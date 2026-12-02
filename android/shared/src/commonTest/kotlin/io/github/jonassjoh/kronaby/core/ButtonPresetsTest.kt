package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.profiles.ButtonPresets
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals

class ButtonPresetsTest {
    private fun on(button: WatchButton, gesture: WatchGesture, action: WatchAction) =
        ActionAssignment(ActionTrigger(button, gesture), action)

    private val light = on(WatchButton.TOP, WatchGesture.PRESS, WatchAction.FLASHLIGHT)
    private val play = on(WatchButton.TOP, WatchGesture.DOUBLE_PRESS, WatchAction.MEDIA_PLAY_PAUSE)
    private val switcher = on(WatchButton.BOTTOM, WatchGesture.PRESS, WatchAction.SWITCH_PRESET)

    @Test
    fun switchingAwayAndBackRestoresTheButtonAndLeavesTheOthersAlone() {
        val start = listOf(light, play, switcher)
        val (second, emptied) = ButtonPresets().switch(WatchButton.TOP, 2, start, switcher)
        assertEquals(listOf(switcher), emptied)
        assertEquals(2, second.active(WatchButton.TOP))
        assertEquals(1, second.active(WatchButton.BOTTOM))

        // Preset 2 gets its own gesture, then the button goes back to preset 1.
        val dice = on(WatchButton.TOP, WatchGesture.PRESS, WatchAction.DICE)
        val (first, restored) = second.switch(WatchButton.TOP, 1, emptied + dice, switcher)
        assertEquals(setOf(light, play, switcher), restored.toSet())
        val (_, again) = first.switch(WatchButton.TOP, 2, restored)
        assertEquals(listOf(dice), again.filter { it.trigger.button == WatchButton.TOP })
    }

    @Test
    fun aSwitcherOnItsOwnButtonStaysWhenThePresetLeavesItsGestureFree() {
        val own = on(WatchButton.TOP, WatchGesture.LONG_PRESS, WatchAction.SWITCH_PRESET)
        val (_, layout) = ButtonPresets().switch(WatchButton.TOP, 3, listOf(light, own), own)
        assertEquals(listOf(own), layout)
    }

    @Test
    fun nextCyclesThroughTheChosenNumberOfPresets() {
        assertEquals(2, ButtonPresets.next(1, 3))
        assertEquals(1, ButtonPresets.next(3, 3))
        assertEquals(1, ButtonPresets.next(7, 3))
        assertEquals(1, ButtonPresets.next(12, 12))
    }

    @Test
    fun theHourHandNamesTheButtonAndTheMinuteHandThePreset() {
        assertEquals(HandAngles(60, 30), ButtonPresets.hands(WatchButton.TOP, 1))
        assertEquals(HandAngles(90, 180), ButtonPresets.hands(WatchButton.CROWN, 6))
        assertEquals(HandAngles(120, 0), ButtonPresets.hands(WatchButton.BOTTOM, 12))
    }
}
