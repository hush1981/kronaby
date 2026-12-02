package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.profiles.ProfileSwitch
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProfileSwitchTest {
    private val switcher =
        ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.SWITCH_PROFILE)
    private val light = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.FLASHLIGHT)

    @Test
    fun nextFollowsTheListOrderAndWrapsAround() {
        val names = listOf("Work", "Home", "Sport")
        assertEquals("Home", ProfileSwitch.next(names, "Work"))
        assertEquals("Work", ProfileSwitch.next(names, "Sport"))
        // No active profile, or one that was deleted: start with the first.
        assertEquals("Work", ProfileSwitch.next(names, null))
        assertEquals("Work", ProfileSwitch.next(names, "Gone"))
    }

    @Test
    fun nextIsNothingWithoutAnotherProfile() {
        assertNull(ProfileSwitch.next(emptyList(), null))
        assertNull(ProfileSwitch.next(listOf("Work"), "Work"))
        assertEquals("Work", ProfileSwitch.next(listOf("Work"), null))
    }

    @Test
    fun theSwitchingGestureStaysOnlyWhenTheTargetLeavesItFree() {
        assertEquals(listOf(light, switcher), ProfileSwitch.layout(listOf(light), switcher))
        val taken = ActionAssignment(switcher.trigger, WatchAction.FLASHLIGHT)
        assertEquals(listOf(taken), ProfileSwitch.layout(listOf(taken), switcher))
        assertEquals(listOf(light), ProfileSwitch.layout(listOf(light), null))
    }
}
