package io.github.jonassjoh.kronaby.android.bluetooth

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ForegroundReconnectPolicyTest {
    @Test
    fun oneAutomaticAttemptPerVisitAndNoBackgroundAttempts() {
        val policy = ForegroundReconnectPolicy()
        assertFalse(policy.claimAttempt(autoConnect = true, ready = true))
        policy.enterForeground()
        assertTrue(policy.claimAttempt(autoConnect = true, ready = true))
        policy.enterForeground()
        assertFalse(policy.claimAttempt(autoConnect = true, ready = true))
        policy.leaveForeground()
        assertFalse(policy.claimAttempt(autoConnect = true, ready = true))
        policy.enterForeground()
        assertTrue(policy.claimAttempt(autoConnect = true, ready = true))
    }

    @Test
    fun permissionOrCleanupDelayDoesNotConsumeTheAttempt() {
        val policy = ForegroundReconnectPolicy()
        policy.enterForeground()
        assertFalse(policy.claimAttempt(autoConnect = true, ready = false))
        assertTrue(policy.claimAttempt(autoConnect = true, ready = true))
    }

    @Test
    fun intentionalPauseSurvivesForegroundVisitsUntilExplicitRequest() {
        val policy = ForegroundReconnectPolicy()
        policy.enterForeground()
        policy.suppress()
        assertFalse(policy.claimAttempt(autoConnect = false, ready = true))
        policy.leaveForeground()
        policy.enterForeground()
        assertFalse(policy.claimAttempt(autoConnect = false, ready = true))
        policy.requestReconnect()
        assertFalse(policy.claimAttempt(autoConnect = false, ready = false))
        assertTrue(policy.claimAttempt(autoConnect = false, ready = true))
        assertFalse(policy.claimAttempt(autoConnect = false, ready = true))
    }

    @Test
    fun explicitRequestBeforeResumeWaitsForForeground() {
        val policy = ForegroundReconnectPolicy()
        policy.requestReconnect()
        assertFalse(policy.claimAttempt(autoConnect = false, ready = true))
        policy.enterForeground()
        assertTrue(policy.claimAttempt(autoConnect = false, ready = true))
    }
}
