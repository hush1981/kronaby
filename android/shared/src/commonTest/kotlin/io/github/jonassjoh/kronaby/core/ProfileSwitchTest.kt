package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.PartStep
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

    private val play =
        ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.DOUBLE_PRESS), WatchAction.MEDIA_PLAY)
    private val dice = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.DICE)
    private val work = ButtonProfile("Work", listOf(play, light))
    private val shift = ButtonProfile("Shift", listOf(dice), button = WatchButton.BOTTOM)

    @Test
    fun aOneButtonProfileReplacesOnlyItsButton() {
        assertEquals(listOf(play, dice), ProfileSwitch.apply(shift, listOf(play, light)))
        // The switching gesture is only carried over on the profile's own button.
        assertEquals(listOf(play, switcher, dice), ProfileSwitch.apply(shift, listOf(play, switcher, light), switcher))
        val own =
            ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.LONG_PRESS), WatchAction.SWITCH_PROFILE)
        assertEquals(listOf(play, dice, own), ProfileSwitch.apply(shift, listOf(play, light, own), own))
        // A profile for all buttons replaces everything.
        assertEquals(listOf(play, light), ProfileSwitch.apply(work, listOf(dice)))
    }

    @Test
    fun aProfileForAllButtonsEndsTheOneButtonProfiles() {
        val both = ProfileSwitch.activate(ActiveProfiles("Work"), shift)
        assertEquals(ActiveProfiles("Work", mapOf(WatchButton.BOTTOM to "Shift")), both)
        assertEquals("Shift", both.of(WatchButton.BOTTOM))
        assertNull(both.of(WatchButton.TOP))
        assertEquals(ActiveProfiles("Home"), ProfileSwitch.activate(both, ButtonProfile("Home", emptyList())))
    }

    @Test
    fun editsAreSavedIntoTheProfileThatOwnsTheButton() {
        val active = ActiveProfiles("Work", mapOf(WatchButton.BOTTOM to "Shift"))
        val volume =
            ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS), WatchAction.VOLUME_UP)
        val next = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.MEDIA_NEXT_TRACK)
        val followed = ProfileSwitch.follow(listOf(work, shift), active, listOf(play, next, dice, volume))
        // Work keeps its own bottom gesture for when Shift is left again, and takes the top edit.
        assertEquals(setOf(light, play, next), followed[0].assignments.toSet())
        assertEquals(listOf(dice, volume), followed[1].assignments)
        // Profiles that are not in use, and a one-button profile that no longer exists, change nothing.
        val gone = ActiveProfiles("Work", mapOf(WatchButton.BOTTOM to "Gone"))
        assertEquals(
            listOf(work.copy(assignments = listOf(play, dice)), shift),
            ProfileSwitch.follow(
                listOf(work, shift),
                gone,
                listOf(play, dice),
            ),
        )
    }

    @Test
    fun theHourHandNamesTheButtonAndTheMinuteHandThePlaceInTheList() {
        assertEquals(HandAngles(60, 30), ProfileSwitch.hands(WatchButton.TOP, 1))
        assertEquals(HandAngles(90, 180), ProfileSwitch.hands(WatchButton.CROWN, 6))
        assertEquals(HandAngles(120, 0), ProfileSwitch.hands(WatchButton.BOTTOM, 12))
        assertEquals(HandAngles(120, 30), ProfileSwitch.hands(WatchButton.BOTTOM, 13))
    }

    @Test
    fun aButtonSharedByAllProfilesKeepsItsGesturesAndItsOwnProfile() {
        val shared = setOf(WatchButton.BOTTOM)
        assertEquals(listOf(play, dice), ProfileSwitch.apply(work, listOf(dice), shared = shared))
        val both = ActiveProfiles("Home", mapOf(WatchButton.BOTTOM to "Shift", WatchButton.TOP to "Top"))
        assertEquals(
            ActiveProfiles("Work", mapOf(WatchButton.BOTTOM to "Shift")),
            ProfileSwitch.activate(both, work, shared),
        )
    }

    @Test
    fun aPartThatIsNotSharedFollowsTheProfileInUse() {
        // Another profile's face is on the watch: this profile's is written, and nothing is saved meanwhile.
        assertEquals(PartStep("Home", write = "work"), ProfileSwitch.part("Work", "Home", "work", "home"))
        // Once it is there the profile owns it, and later edits are saved into the profile.
        assertEquals(PartStep<String>("Work"), ProfileSwitch.part("Work", "Home", "work", "work"))
        assertEquals(PartStep("Work", store = "edited"), ProfileSwitch.part("Work", "Work", "work", "edited"))
        assertEquals(PartStep<String>("Work"), ProfileSwitch.part("Work", "Work", "work", "work"))
        // A profile without one takes over what the watch has; without a profile nothing is touched.
        assertEquals(PartStep("Work", store = "home"), ProfileSwitch.part("Work", "Home", null, "home"))
        assertEquals(PartStep<String>(null), ProfileSwitch.part(null, "Home", null, "home"))
    }
}
