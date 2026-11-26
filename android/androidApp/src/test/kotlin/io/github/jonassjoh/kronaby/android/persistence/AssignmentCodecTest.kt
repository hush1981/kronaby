package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals

class AssignmentCodecTest {
    @Test
    fun quietCallOriginalAndCopiesKeepStableRoundTripIdentities() {
        val assignments = listOf(
            ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.QUIET_CALL),
            ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.QUIET_CALL.instance(2)),
        )
        val encoded = AssignmentCodec.encode(assignments)
        assertEquals(setOf("TOP|PRESS|QUIET_CALL", "BOTTOM|PRESS|QUIET_CALL#2"), encoded)
        assertEquals(assignments.toSet(), AssignmentCodec.decode(encoded).toSet())
    }

    @Test
    fun mutePhoneOriginalAndCopiesRoundTripWithExistingBindings() {
        val bindings = listOf(
            ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.MUTE_PHONE),
            ActionAssignment(
                ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS),
                WatchAction.MUTE_PHONE.instance(2),
            ),
        )
        assertEquals(bindings, AssignmentCodec.decode(AssignmentCodec.encode(bindings)))
        assertEquals("MUTE_PHONE#2", WatchAction.MUTE_PHONE.instance(2).name)
    }

    @Test
    fun habitAndPlaceCopiesRoundTripWithStableOriginalNames() {
        val bindings = listOf(
            ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.HABIT_TRACKER),
            ActionAssignment(
                ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS),
                WatchAction.LOCATION_BOOKMARK.instance(2),
            ),
        )
        assertEquals(bindings, AssignmentCodec.decode(AssignmentCodec.encode(bindings)))
    }

    @Test
    fun everyStableActionIdentityRoundTripsWithoutMigration() {
        WatchAction.entries.forEach { action ->
            val binding = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), action)
            val encoded = setOf("TOP|PRESS|${action.name}")
            assertEquals(encoded, AssignmentCodec.encode(listOf(binding)))
            assertEquals(listOf(binding), AssignmentCodec.decode(encoded))
        }
        assertEquals("MEDIA_NEXT_TRACK", WatchAction.MEDIA_NEXT_TRACK.name)
        assertEquals("TEMPORARY_DIAL", WatchAction.TEMPORARY_DIAL.name)
    }

    @Test
    fun temporaryDialBindingsRoundTripAlongsideExistingActions() {
        val tally = assignment(WatchButton.TOP, WatchGesture.PRESS)
        val temporary =
            ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.TEMPORARY_DIAL)
        val encoded = setOf("TOP|PRESS|TALLY_COUNTER", "BOTTOM|PRESS|TEMPORARY_DIAL")
        assertEquals(encoded, AssignmentCodec.encode(listOf(tally, temporary)))
        assertEquals(listOf(tally, temporary), AssignmentCodec.decode(encoded))
    }

    @Test
    fun legacyTriggerMigratesButAnExplicitlyEmptyCollectionNeverResurrectsIt() {
        val expected = listOf(assignment(WatchButton.TOP, WatchGesture.DOUBLE_PRESS))
        assertEquals(expected, AssignmentCodec.load(null, "TOP", "DOUBLE_PRESS", "TALLY_COUNTER"))
        assertEquals(emptyList(), AssignmentCodec.load(emptySet(), "TOP", "DOUBLE_PRESS", "TALLY_COUNTER"))
        assertEquals(emptyList(), AssignmentCodec.load(null, "TOP", null, "TALLY_COUNTER"))
    }

    @Test
    fun multipleButtonsAndGesturesRoundTripAndDeletionStaysEmpty() {
        val assignments = listOf(
            assignment(WatchButton.TOP, WatchGesture.PRESS),
            assignment(WatchButton.TOP, WatchGesture.DOUBLE_PRESS),
            assignment(WatchButton.BOTTOM, WatchGesture.LONG_PRESS),
        )
        assertEquals(assignments, AssignmentCodec.decode(AssignmentCodec.encode(assignments)))
        assertEquals(emptyList(), AssignmentCodec.decode(AssignmentCodec.encode(emptyList())))
    }

    @Test
    fun mediaAndTallyBindingsRoundTripTogetherWithoutChangingExistingIdentities() {
        val tally = assignment(WatchButton.TOP, WatchGesture.PRESS)
        val media = ActionAssignment(
            ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS),
            WatchAction.MEDIA_PLAY_PAUSE,
        )
        val nextTrack = ActionAssignment(
            ActionTrigger(WatchButton.BOTTOM, WatchGesture.LONG_PRESS),
            WatchAction.MEDIA_NEXT_TRACK,
        )
        val play = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.MEDIA_PLAY)
        val bindings = listOf(tally, media, nextTrack, play)
        val encoded =
            setOf(
                "TOP|PRESS|TALLY_COUNTER",
                "BOTTOM|DOUBLE_PRESS|MEDIA_PLAY_PAUSE",
                "BOTTOM|LONG_PRESS|MEDIA_NEXT_TRACK",
                "BOTTOM|PRESS|MEDIA_PLAY",
            )
        assertEquals(encoded, AssignmentCodec.encode(bindings))
        assertEquals(listOf(tally, play, nextTrack, media), AssignmentCodec.decode(encoded))
    }

    @Test
    fun malformedAndUnknownEntriesDoNotDiscardValidAssignments() {
        val valid = assignment(WatchButton.CROWN, WatchGesture.ULTRA_LONG_PRESS)
        val entries = AssignmentCodec.encode(listOf(valid)) + setOf(
            "bad",
            "TOP|PRESS|FUTURE_ACTION",
            "TOP|LONG_PRESS_RELEASE|TALLY_COUNTER",
            "FUTURE_BUTTON|PRESS|TALLY_COUNTER",
        )
        assertEquals(listOf(valid), AssignmentCodec.decode(entries))
    }

    private fun assignment(button: WatchButton, gesture: WatchGesture) =
        ActionAssignment(ActionTrigger(button, gesture), WatchAction.TALLY_COUNTER)
}
