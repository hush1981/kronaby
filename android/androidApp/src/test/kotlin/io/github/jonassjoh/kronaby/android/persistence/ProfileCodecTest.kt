package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfileNotifications
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileCodecTest {
    @Test
    fun notificationRuleSurvivesARoundTripAndOlderLinesMeanEverything() {
        val office = ButtonProfile(
            "Office",
            emptyList(),
            days = 0b0111110,
            place = ProfilePlace(49.6, 8.3, 150),
            notifications = ProfileNotifications.CALLS_ONLY,
        )
        val night = ButtonProfile("Night", emptyList(), notifications = ProfileNotifications.NONE)
        assertEquals(listOf(office, night), ProfileCodec.decode(ProfileCodec.encode(listOf(office, night))))

        // Written before profiles carried a notification rule: eight fields.
        val old = ProfileCodec.encode(listOf(night)).substringBeforeLast('\t')
        assertEquals(listOf(night.copy(notifications = ProfileNotifications.ALL)), ProfileCodec.decode(old))
    }
}
