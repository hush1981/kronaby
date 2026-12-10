package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.notifications.NotificationEvent
import io.github.jonassjoh.kronaby.core.notifications.NotificationPolicy
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.notifications.NotificationSkip
import io.github.jonassjoh.kronaby.core.notifications.QuietHours
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationPolicyTest {
    private val settings = NotificationSettings(enabled = true, apps = mapOf("chat" to 2, "self" to 1))
    private fun event(key: String = "one", time: Long = 1) = NotificationEvent("chat", key, time)
    private fun NotificationPolicy.accept(
        event: NotificationEvent = event(),
        config: NotificationSettings = settings,
        elapsed: Long = 0,
        ready: Boolean = true,
        minute: Int = 12 * 60,
        dnd: Boolean = false,
        inUse: Boolean = false,
    ) = select(event, config, elapsed, minute, 1, dnd, ready, inUse)

    @Test
    fun quietHoursHandleMidnightAndExclusiveEnd() {
        val night = QuietHours(true)
        assertFalse(night.contains(21 * 60 + 59, 1))
        assertTrue(night.contains(22 * 60, 1))
        assertTrue(night.contains(0, 1))
        assertTrue(night.contains(7 * 60 - 1, 1))
        assertFalse(night.contains(7 * 60, 1))
        val day = QuietHours(true, 9 * 60, 17 * 60)
        assertTrue(day.contains(9 * 60, 1))
        assertFalse(day.contains(17 * 60, 1))
        assertFalse(day.contains(0, 1))
        assertFalse(night.copy(enabled = false).contains(0, 1))
        assertFails { QuietHours(true, 0, 0) }
        assertFails { QuietHours(true, -1, 50) }
    }

    @Test
    fun selectedStartDaysCarryOverMidnightAndWrapFromSundayToMonday() {
        val friday = QuietHours(true, weekdayMask = 1 shl 5)
        assertFalse(friday.contains(22 * 60 - 1, 5))
        assertTrue(friday.contains(22 * 60, 5))
        assertTrue(friday.contains(6 * 60 + 59, 6))
        assertFalse(friday.contains(7 * 60, 6))
        assertFalse(friday.contains(23 * 60, 6))
        assertFalse(friday.contains(6 * 60, 5))
        val sunday = friday.copy(weekdayMask = 1 shl 7)
        assertTrue(sunday.contains(0, 1))
        assertFalse(sunday.contains(7 * 60, 1))
        val daytime = friday.copy(startMinute = 9 * 60, endMinute = 17 * 60)
        assertTrue(daytime.contains(9 * 60, 5))
        assertFalse(daytime.contains(9 * 60, 6))
        assertFalse(daytime.contains(17 * 60, 5))
        assertFalse(friday.copy(weekdayMask = 0).contains(23 * 60, 5))
        assertFalse(friday.copy(enabled = false).contains(23 * 60, 5))
        assertFails { friday.copy(weekdayMask = 1) }
        assertFails { friday.copy(weekdayMask = 256) }
        assertFails { friday.contains(0, 0) }
        assertFails { friday.contains(0, 8) }
    }

    @Test
    fun selectedAppsUseTheirConfiguredPulsesAndDoNotRetryDuplicates() {
        val policy = NotificationPolicy("self")
        assertEquals(2, policy.accept())
        assertNull(policy.accept(elapsed = 10_000))
        assertEquals(2, policy.accept(event(time = 2), elapsed = 10_000))
        assertNull(policy.accept(event(time = 1), elapsed = 20_000))
        assertNull(policy.accept(event(time = 2), elapsed = 20_000))
        assertNull(policy.accept(event(time = 3).copy(onlyAlertOnce = true), elapsed = 20_000))
        policy.removed("one")
        assertEquals(2, policy.accept(event(time = 3).copy(onlyAlertOnce = true), elapsed = 20_000))
    }

    @Test
    fun ownUnselectedOngoingAndSummaryEventsDoNotConsumeFloodBudget() {
        val policy = NotificationPolicy("self")
        assertNull(policy.accept(event().copy(packageName = "self")))
        assertNull(policy.accept(event("other").copy(packageName = "unselected")))
        assertNull(policy.accept(event("ongoing").copy(ongoing = true)))
        assertNull(policy.accept(event("group").copy(groupSummary = true)))
        assertNull(policy.accept(event("local").copy(localOnly = true)))
        assertNull(policy.accept(event("suspended").copy(suspended = true)))
        assertEquals(2, policy.accept(event("message")))
    }

    @Test
    fun forwardingIsOptInAndSilenceCanBeOverriddenExplicitly() {
        val policy = NotificationPolicy("self")
        assertNull(policy.accept(config = settings.copy(enabled = false)))
        assertNull(policy.accept(event("silent").copy(silent = true)))
        assertEquals(2, policy.accept(event("chosen").copy(silent = true), settings.copy(includeSilent = true)))
    }

    @Test
    fun dndAndDailyScheduleAreIndependentSuppressionRules() {
        val policy = NotificationPolicy("self")
        assertNull(policy.accept(dnd = true))
        assertNull(policy.accept(event("night"), settings.copy(quietHours = QuietHours(true)), minute = 23 * 60))
        assertEquals(2, policy.accept(event("allowed"), settings.copy(followPhoneDnd = false), dnd = true))
        assertNull(
            policy.accept(
                event("still-night"),
                settings.copy(followPhoneDnd = false, quietHours = QuietHours(true)),
                elapsed = 10_000,
                minute = 0,
                dnd = true,
            ),
        )
    }

    @Test
    fun floodSuppressionDropsRatherThanQueuesOrReplays() {
        val policy = NotificationPolicy("self")
        assertEquals(2, policy.accept())
        assertNull(policy.accept(event("too-soon"), elapsed = 4999))
        assertNull(policy.accept(event("too-soon"), elapsed = 5000))
        assertEquals(2, policy.accept(event("next"), elapsed = 5000))
        assertNull(policy.accept(event("next-other"), elapsed = 9999))
    }

    @Test
    fun onlyExpectedNotificationsCarryAReasonWhenTurnedDown() {
        val policy = NotificationPolicy("self")
        assertNull(policy.accept(ready = false))
        assertEquals(NotificationSkip.NOT_READY, policy.skipped)
        assertNull(policy.accept(event("dnd"), dnd = true))
        assertEquals(NotificationSkip.PHONE_DND, policy.skipped)
        assertNull(policy.accept(event("in-use"), settings.copy(skipWhilePhoneInUse = true), inUse = true))
        assertEquals(NotificationSkip.PHONE_IN_USE, policy.skipped)
        assertEquals(2, policy.accept(event("sent")))
        assertNull(policy.skipped)
        assertNull(policy.accept(event("soon"), elapsed = 100))
        assertEquals(NotificationSkip.TOO_SOON, policy.skipped)
        // A repeat of a card already seen is nothing the user waits for.
        assertNull(policy.accept(event("sent"), elapsed = 10_000))
        assertNull(policy.skipped)
    }

    @Test
    fun disconnectedAndSeededCardsAreNeverReplayed() {
        val policy = NotificationPolicy("self")
        policy.remember(event("existing"))
        assertNull(policy.accept(event("existing")))
        assertNull(policy.accept(ready = false))
        assertNull(policy.accept(elapsed = 10_000))
        assertEquals(2, policy.accept(event("new")))
        policy.reset()
        assertEquals(2, policy.accept(event("after-reset")))
    }

    @Test
    fun settingsRejectInvalidRulesAndEventRenderingIsRedacted() {
        assertFails { settings.copy(apps = mapOf("" to 1)) }
        assertFails { settings.copy(apps = mapOf("chat" to 0)) }
        assertFails { settings.copy(apps = mapOf("chat" to 13)) }
        assertFails { settings.copy(callPulses = 10) }
        assertEquals(12, settings.copy(apps = mapOf("chat" to 12), callPulses = 9).apps.getValue("chat"))
        assertEquals("NotificationEvent(redacted)", event("private-tag").toString())
    }
}
