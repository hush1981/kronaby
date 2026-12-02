package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals

class PresetMigrationTest {
    private val light = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.FLASHLIGHT)
    private val play = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.MEDIA_PLAY)
    private val dice = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.DICE)
    private val presets =
        "TOP\t1\tTOP|PRESS|FLASHLIGHT\nBOTTOM\t1\tBOTTOM|PRESS|MEDIA_PLAY\nBOTTOM\t3\tBOTTOM|PRESS|DICE"
    private val label = { button: WatchButton -> button.name.lowercase() }

    @Test
    fun numberedProfilesGetTheirGesturesBackAndUsedPresetsBecomeOneButtonProfiles() {
        val numbered = "Work\t2\t480\t1020\t\t\t\tTOP=1,CROWN=1,BOTTOM=1\tCALLS_ONLY\n" +
            "Sport\t0\t480\t1020\t\t\t\tTOP=2,CROWN=1,BOTTOM=3\tALL"
        val (profiles, active) =
            PresetMigration.migrate(numbered, emptyList(), presets, "TOP=1,CROWN=1,BOTTOM=3", "Work", label)
        assertEquals(listOf("Work", "Sport", "bottom 1", "bottom 3"), profiles.map { it.name })
        assertEquals(listOf(light, play), profiles[0].assignments)
        assertEquals(2, profiles[0].days)
        // Top preset 2 was never used, so Sport has no top gestures.
        assertEquals(listOf(dice), profiles[1].assignments)
        // The top button only ever had one layout: no profile of its own.
        assertEquals(ButtonProfile("bottom 1", listOf(play), button = WatchButton.BOTTOM), profiles[2])
        assertEquals(ButtonProfile("bottom 3", listOf(dice), button = WatchButton.BOTTOM), profiles[3])
        assertEquals(ActiveProfiles("Work", mapOf(WatchButton.BOTTOM to "bottom 3")), active)
    }

    @Test
    fun plainProfilesStayAndANameThatIsTakenIsNotReused() {
        val taken = ButtonProfile("bottom 1", listOf(light))
        val (profiles, active) = PresetMigration.migrate(null, listOf(taken), presets, "", "Gone", label)
        assertEquals(listOf("bottom 1", "bottom 1'", "bottom 3"), profiles.map { it.name })
        assertEquals(taken, profiles[0])
        assertEquals(ActiveProfiles(null, mapOf(WatchButton.BOTTOM to "bottom 1'")), active)
    }
}
