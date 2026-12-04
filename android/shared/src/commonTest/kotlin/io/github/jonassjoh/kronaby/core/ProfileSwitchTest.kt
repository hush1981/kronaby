package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.PartStep
import io.github.jonassjoh.kronaby.core.profiles.ProfileSwitch
import io.github.jonassjoh.kronaby.core.profiles.WatchProfile
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProfileSwitchTest {
    private val switcher =
        ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.SWITCH_PROFILE)
    private val light = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.FLASHLIGHT)
    private val play =
        ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.DOUBLE_PRESS), WatchAction.MEDIA_PLAY)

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
    fun aMirroredActionIsOnTheSameGestureInEveryProfile() {
        val work = ButtonProfile("Work", listOf(light, ActionAssignment(switcher.trigger, WatchAction.DICE)))
        val home = ButtonProfile("Home", listOf(switcher))
        val moved = ActionAssignment(ActionTrigger(WatchButton.CROWN, WatchGesture.PRESS), WatchAction.SWITCH_PROFILE)
        val mirrored = ProfileSwitch.mirror(listOf(work, home), listOf(light, moved), setOf(WatchAction.SWITCH_PROFILE))
        assertEquals(
            listOf(light, ActionAssignment(switcher.trigger, WatchAction.DICE), moved),
            mirrored[0].assignments,
        )
        assertEquals(listOf(moved), mirrored[1].assignments)
        // It replaces what a profile has on that gesture, and leaves every profile when it is on no gesture.
        val taken = ProfileSwitch.mirror(listOf(work), listOf(switcher), setOf(WatchAction.SWITCH_PROFILE))
        assertEquals(listOf(light, switcher), taken.single().assignments)
        assertEquals(
            listOf(),
            ProfileSwitch.mirror(listOf(home), emptyList(), setOf(WatchAction.SWITCH_PROFILE))[0].assignments,
        )
        assertEquals(listOf(work), ProfileSwitch.mirror(listOf(work), listOf(play), emptySet()))
    }

    private val dice = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.DICE)
    private val work = ButtonProfile("Work", listOf(play, light))
    private val home = ButtonProfile("Home", listOf(dice))

    @Test
    fun aProfileOnOneButtonReplacesOnlyThatButton() {
        assertEquals(listOf(play, dice), ProfileSwitch.apply(home, listOf(play, light), WatchButton.BOTTOM))
        // The gesture that switched is not carried over: the button keeps to its new profile.
        val own =
            ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.LONG_PRESS), WatchAction.SWITCH_PROFILE)
        assertEquals(listOf(play, dice), ProfileSwitch.apply(home, listOf(play, light, own), WatchButton.BOTTOM))
        // A button the profile has nothing for ends up empty.
        assertEquals(listOf(light), ProfileSwitch.apply(home, listOf(play, light), WatchButton.TOP))
        // On all buttons the profile replaces everything.
        assertEquals(listOf(play, light), ProfileSwitch.apply(work, listOf(dice)))
    }

    @Test
    fun eachButtonUsesItsOwnProfile() {
        val split = ProfileSwitch.activate(ActiveProfiles.everywhere("Home"), "Work", WatchButton.TOP)
        assertEquals("Work", split.of(WatchButton.TOP))
        assertEquals("Home", split.of(WatchButton.CROWN))
        assertNull(split.all)
        assertEquals(listOf(WatchButton.CROWN, WatchButton.BOTTOM), split.usedOn("Home"))
        assertEquals("Home", ProfileSwitch.activate(split, "Home", null).all)
        assertEquals(ActiveProfiles(mapOf(WatchButton.TOP to "Work")), split.without("Home"))
    }

    @Test
    fun olderSavesBecomeOneProfilePerButton() {
        val old = ActiveProfiles.of("Work", mapOf(WatchButton.BOTTOM to "Shift"))
        assertEquals(
            ActiveProfiles(
                mapOf(WatchButton.TOP to "Work", WatchButton.CROWN to "Work", WatchButton.BOTTOM to "Shift"),
            ),
            old,
        )
        assertEquals(ActiveProfiles(), ActiveProfiles.of(null, emptyMap()))
    }

    @Test
    fun aWatchProfileSetsOnlyThePushersItNames() {
        val away = WatchProfile("Away", mapOf(WatchButton.BOTTOM to "Home", WatchButton.TOP to "Gone"))
        val (assignments, active) = ProfileSwitch.applyWatch(
            away,
            listOf(work, home),
            listOf(play, light),
            ActiveProfiles.everywhere("Work"),
        )
        // Bottom gets Home; top names a profile that no longer exists and keeps its own, like the crown.
        assertEquals(listOf(play, dice), assignments)
        assertEquals("Home", active.of(WatchButton.BOTTOM))
        assertEquals("Work", active.of(WatchButton.TOP))
        assertEquals("Work", active.of(WatchButton.CROWN))
    }

    @Test
    fun editsAreSavedIntoTheProfileEachButtonUses() {
        val active = ActiveProfiles(
            mapOf(WatchButton.TOP to "Work", WatchButton.CROWN to "Work", WatchButton.BOTTOM to "Home"),
        )
        val volume =
            ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS), WatchAction.VOLUME_UP)
        val next = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.MEDIA_NEXT_TRACK)
        val followed = ProfileSwitch.follow(listOf(work, home), active, listOf(play, next, dice, volume))
        // Work keeps its own bottom gesture for when the bottom pusher uses it again, and takes the top edit.
        assertEquals(setOf(light, play, next), followed[0].assignments.toSet())
        assertEquals(listOf(dice, volume), followed[1].assignments)
        // A profile no button uses changes nothing.
        val sport = ButtonProfile("Sport", listOf(light))
        assertEquals(sport, ProfileSwitch.follow(listOf(sport), active, listOf(play)).single())
    }

    @Test
    fun theHourHandNamesTheButtonAndTheMinuteHandThePlaceInTheList() {
        assertEquals(HandAngles(60, 30), ProfileSwitch.hands(WatchButton.TOP, 1))
        assertEquals(HandAngles(90, 180), ProfileSwitch.hands(WatchButton.CROWN, 6))
        assertEquals(HandAngles(120, 0), ProfileSwitch.hands(WatchButton.BOTTOM, 12))
        assertEquals(HandAngles(120, 30), ProfileSwitch.hands(WatchButton.BOTTOM, 13))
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
        // Changed while the profile's own still waited to be written: the change is kept and saved.
        assertEquals(
            PartStep("Work", store = "edited"),
            ProfileSwitch.part("Work", "Home", "work", "edited", edited = true),
        )
        // Our own write arriving is not an edit: the profile now owns what it wrote.
        assertEquals(PartStep<String>("Work"), ProfileSwitch.part("Work", "Home", "work", "work", edited = true))
        // Once owned, or with nothing saved, or with no profile in use, an edit changes nothing in the rules.
        assertEquals(
            PartStep("Work", store = "edited"),
            ProfileSwitch.part("Work", "Work", "work", "edited", edited = true),
        )
        assertEquals(PartStep("Work", store = "home"), ProfileSwitch.part("Work", "Home", null, "home", edited = true))
        assertEquals(PartStep<String>(null), ProfileSwitch.part(null, "Home", "work", "home", edited = true))
        // Home owns it, a switch to Work was taken back, and Work's write lands late: Home's own is written again.
        assertEquals(
            PartStep("Home", write = "home"),
            ProfileSwitch.part("Home", "Home", "home", "work", requested = true),
        )
        // A profile with nothing saved yet keeps what lands; one that is not the owner is written as usual (the
        // owner changes once that has landed).
        assertEquals(
            PartStep("Home", store = "work"),
            ProfileSwitch.part("Home", "Home", null, "work", requested = true),
        )
        assertEquals(
            PartStep("Work", write = "home"),
            ProfileSwitch.part("Home", "Work", "home", "work", requested = true),
        )
    }
}
