package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.notifications.HandTarget
import io.github.jonassjoh.kronaby.core.notifications.NotificationEvent
import io.github.jonassjoh.kronaby.core.notifications.NotificationPolicy
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.notifications.NotificationSkip
import io.github.jonassjoh.kronaby.core.notifications.RuleScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationPauseAndCallsTest {
    private val settings = NotificationSettings(enabled = true, apps = mapOf("chat" to 2), callsEnabled = true)
    private fun event(key: String) = NotificationEvent("chat", key, 1)

    @Test
    fun aPauseHoldsBackNotificationsAndCallsUntilItsEnd() {
        val paused = settings.copy(pausedUntil = 1_000)
        assertTrue(paused.paused(999))
        assertFalse(paused.paused(1_000))
        assertFalse(settings.paused(0))
        assertFalse(paused.permits(720, 1, phoneDnd = false, nowMillis = 999))
        assertTrue(paused.permits(720, 1, phoneDnd = false, nowMillis = 1_000))
        assertFalse(paused.permitsCalls(720, 1, phoneDnd = false, nowMillis = 999))
        assertTrue(paused.permitsCalls(720, 1, phoneDnd = false, nowMillis = 1_000))
        // Without a clock a pause is not looked at.
        assertTrue(paused.permits(720, 1, phoneDnd = false))
        assertFails { settings.copy(pausedUntil = -1) }
    }

    @Test
    fun pausedAndSwitchedOffForwardingCarryTheirReason() {
        val policy = NotificationPolicy("self")
        assertNull(policy.select(event("paused"), settings, 0, 720, 1, false, true, paused = true))
        assertEquals(NotificationSkip.PAUSED, policy.skipped)
        assertNull(policy.select(event("off"), settings.copy(enabled = false), 0, 720, 1, false, true))
        assertEquals(NotificationSkip.FORWARDING_OFF, policy.skipped)
        // Neither used up the flood limit.
        assertEquals(2, policy.select(event("sent"), settings, 0, 720, 1, false, true))
        assertNull(policy.skipped)
    }

    @Test
    fun theRuleThatMovesTheMinuteHandCanBeAskedFor() {
        val rules = settings.copy(
            people = mapOf("chat" to mapOf("anna" to HandTarget(2, 3), "urgent|asap" to HandTarget(2, 5))),
            ruleScopes = mapOf("chat" to mapOf("urgent|asap" to RuleScope.TEXT)),
            regexRules = mapOf("chat" to setOf("urgent|asap")),
        )
        assertEquals("anna", rules.ruleFor("chat", listOf("Anna Schmidt"), "hello"))
        assertEquals("urgent|asap", rules.ruleFor("chat", listOf("Bob"), "this is URGENT"))
        assertNull(rules.ruleFor("chat", listOf("urgent"), "hello"))
        assertNull(rules.ruleFor("other", listOf("Anna"), "urgent"))
        assertEquals(HandTarget(2, 5), rules.handsFor("chat", listOf("Bob"), "asap"))
    }

    @Test
    fun callHandsComeFromTheFirstRuleThatFitsTheCaller() {
        val calls = settings.copy(
            callHourHand = 12,
            callMinuteHand = 6,
            callRules = mapOf("schmidt" to 4, "Anna Schmidt" to 2, """^\+49171""" to 3, "(" to 9, "a.c" to 10),
            callRegexRules = setOf("""^\+49171""", "("),
        )
        // Plain text is taken as written, and without the regular expressions only plain-text rules are tried.
        assertEquals("a.c", calls.callRuleFor(listOf("a.c corp")))
        assertNull(calls.callRuleFor(listOf("abc corp")))
        assertNull(calls.callRuleFor(listOf("+491711234567"), regex = false))
        assertTrue(calls.hasCallRegexRules)
        assertFalse(calls.copy(callRegexRules = emptySet()).hasCallRegexRules)
        assertTrue(calls.wantsCaller)
        assertFalse(calls.copy(callsEnabled = false).wantsCaller)
        assertFalse(settings.wantsCaller)
        // A rule equal to the name wins over one that is only found in it.
        assertEquals("Anna Schmidt", calls.callRuleFor(listOf("anna schmidt")))
        assertEquals(HandTarget(12, 2), calls.callHands(listOf("anna schmidt")))
        assertEquals(HandTarget(12, 4), calls.callHands(listOf("Peter Schmidt")))
        assertEquals(HandTarget(12, 3), calls.callHands(listOf("Unknown", "+491711234567")))
        // Nobody named, or no rule fits: the call's own minute hand. An invalid rule never fits.
        assertEquals(HandTarget(12, 6), calls.callHands(emptyList()))
        assertEquals(HandTarget(12, 6), calls.callHands(listOf("Bob (")))
        assertNull(settings.callHands(listOf("Anna Schmidt")))
        assertEquals(HandTarget(null, 4), calls.copy(callHourHand = 0).callHands(listOf("Schmidt")))
        assertEquals(1, NotificationSettings.freeCallMinute(calls.callRules, 6))
        assertEquals(5, NotificationSettings.freeCallMinute(mapOf("a" to 1, "b" to 2, "c" to 3, "d" to 4), 6))
        assertFails { settings.copy(callRules = mapOf("x" to 0)) }
        assertFails { settings.copy(callHourHand = 13) }
    }
}
