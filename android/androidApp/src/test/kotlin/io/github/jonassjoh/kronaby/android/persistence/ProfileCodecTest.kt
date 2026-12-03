package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfileNotifications
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import io.github.jonassjoh.kronaby.core.schedules.WeeklyAlarm
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileCodecTest {
    private val light = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.FLASHLIGHT)
    private val dice = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), WatchAction.DICE)

    @Test
    fun rulesNotificationsAndTheButtonSurviveARoundTripAndOlderLinesKeepWorking() {
        val office = ButtonProfile(
            "Office",
            listOf(light, dice),
            days = 0b0111110,
            place = ProfilePlace(49.6, 8.3, 150),
            notifications = ProfileNotifications.CALLS_ONLY,
        )
        val shift = ButtonProfile("Shift", listOf(dice), button = WatchButton.BOTTOM)
        val text = ProfileCodec.encode(listOf(office, shift))
        assertEquals(listOf(office, shift), ProfileCodec.decode(text))

        // Written before profiles could be for one button: nine fields. Before the notification rule: eight.
        val nine = ProfileCodec.encode(listOf(office)).split('\t').take(9).joinToString("\t")
        assertEquals(listOf(office), ProfileCodec.decode(nine))
        val eight = nine.substringBeforeLast('\t')
        assertEquals(listOf(office.copy(notifications = ProfileNotifications.ALL)), ProfileCodec.decode(eight))
    }

    @Test
    fun aOneButtonProfileOnlyHoldsItsOwnButton() {
        val mixed = ProfileCodec.encode(
            listOf(ButtonProfile("Shift", listOf(light, dice), button = WatchButton.BOTTOM)),
        )
        assertEquals(listOf(dice), ProfileCodec.decode(mixed).single().assignments)
    }

    @Test
    fun theOneButtonProfilesInUseSurviveARoundTrip() {
        val active = ActiveProfiles("Office", mapOf(WatchButton.BOTTOM to "Shift", WatchButton.TOP to "Top A"))
        assertEquals(active.buttons, ProfileCodec.decodeActiveButtons(ProfileCodec.encodeActiveButtons(active)))
        assertEquals(emptyMap(), ProfileCodec.decodeActiveButtons("nonsense\nTOP\t"))
    }

    @Test
    fun watchFaceAndAlarmsSurviveARoundTripForAProfileForAllButtons() {
        val face =
            listOf(DialSettings(), DialSettings(content = DialContent.DATE), DialSettings(content = DialContent.SUN))
        val office = ButtonProfile("Office", listOf(light), face = face, alarms = listOf(WeeklyAlarm(1, 7 * 60)))
        val none = ButtonProfile("Plain", listOf(light), alarms = emptyList())
        assertEquals(listOf(office, none), ProfileCodec.decode(ProfileCodec.encode(listOf(office, none))))
        // Written before profiles could hold them: ten fields.
        val ten = ProfileCodec.encode(listOf(office)).split('\t').take(10).joinToString("\t")
        assertEquals(listOf(office.copy(face = null, alarms = null)), ProfileCodec.decode(ten))
    }
}
