package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfileNotifications
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileCodecTest {
    private val numbers = mapOf(WatchButton.TOP to 4, WatchButton.CROWN to 1, WatchButton.BOTTOM to 12)

    @Test
    fun presetsRulesAndTheNotificationRuleSurviveARoundTrip() {
        val office = ButtonProfile(
            "Office",
            numbers,
            days = 0b0111110,
            place = ProfilePlace(49.6, 8.3, 150),
            notifications = ProfileNotifications.CALLS_ONLY,
        )
        val night = ButtonProfile("Night", WatchButton.entries.associateWith { 1 })
        assertEquals(listOf(office, night), ProfileCodec.decode(ProfileCodec.encode(listOf(office, night))))
    }

    @Test
    fun olderLinesGiveTheProfileAndItsOwnAssignments() {
        val light = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.FLASHLIGHT)
        val line = "Night\t2\t1320\t360\t\t\t\tTOP|PRESS|FLASHLIGHT"
        val night = ButtonProfile("Night", days = 2, startMinute = 22 * 60, endMinute = 6 * 60)
        // Written before profiles carried a notification rule: eight fields.
        assertEquals(listOf(night to listOf(light)), ProfileCodec.decodeLegacy(line))
        val silent = night.copy(notifications = ProfileNotifications.NONE)
        assertEquals(listOf(silent to listOf(light)), ProfileCodec.decodeLegacy("$line\tNONE"))
    }
}
