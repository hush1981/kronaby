package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.profiles.ButtonPresets
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals

class PresetCodecTest {
    @Test
    fun presetsAndTheActiveOnesSurviveARoundTrip() {
        val light = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.FLASHLIGHT)
        val dice = ActionAssignment(ActionTrigger(WatchButton.CROWN, WatchGesture.PRESS), WatchAction.DICE)
        val presets = ButtonPresets(
            saved = mapOf(WatchButton.TOP to mapOf(1 to listOf(light)), WatchButton.CROWN to mapOf(12 to listOf(dice))),
            active = mapOf(WatchButton.TOP to 1, WatchButton.CROWN to 12, WatchButton.BOTTOM to 3),
        )
        val decoded = PresetCodec.decode(PresetCodec.encode(presets), PresetCodec.encodeActive(presets))
        assertEquals(presets, decoded)
    }

    @Test
    fun brokenOrEmptyTextMeansNoPresetsAndPresetOne() {
        val decoded = PresetCodec.decode("TOP\t13\tx\nnonsense", "TOP=99,,BOTTOM")
        assertEquals(ButtonPresets(), decoded)
        assertEquals(1, PresetCodec.decode("", "").active(WatchButton.TOP))
    }
}
