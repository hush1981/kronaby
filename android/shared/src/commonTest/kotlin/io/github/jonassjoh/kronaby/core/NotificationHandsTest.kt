package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.notifications.HandTarget
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationHandsTest {
    private val signal = "org.thoughtcrime.securesms"
    private val settings = NotificationSettings(
        apps = mapOf(signal to 1, "mail" to 2),
        hands = mapOf(signal to HandTarget(hour = 3)),
        people = mapOf(signal to mapOf("Anna" to HandTarget(6, 9), "Anna Schmidt" to HandTarget(12, 1))),
    )

    @Test
    fun handNumbersBecomeAnglesAndUnsetHandsPointToTwelve() {
        assertEquals(HandAngles(90, 0), HandTarget(hour = 3).angles())
        assertEquals(HandAngles(0, 270), HandTarget(12, 9).angles())
        assertNull(HandTarget.of(null, null))
        assertFailsWith<IllegalArgumentException> { HandTarget(13, null) }
        assertFailsWith<IllegalArgumentException> { HandTarget(null, null) }
    }

    @Test
    fun personRulesWinExactBeforePartialThenFallBackToApp() {
        assertEquals(HandTarget(12, 1), settings.handsFor(signal, listOf("anna schmidt")))
        assertEquals(HandTarget(6, 9), settings.handsFor(signal, listOf("Anna Müller")))
        assertEquals(HandTarget(hour = 3), settings.handsFor(signal, listOf("Bob")))
        assertEquals(HandTarget(hour = 3), settings.handsFor(signal, emptyList()))
        assertNull(settings.handsFor("mail", listOf("Anna")))
        assertTrue(settings.wantsSender(signal))
        assertFalse(settings.wantsSender("mail"))
    }
}
