package io.github.jonassjoh.kronaby.android.bluetooth

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CompanionBackgroundPolicyTest {
    @Test
    fun liveSessionSurvivesLeavingUiBeforeCompanionBindingOrPresence() {
        val policy = CompanionBackgroundPolicy().apply {
            enabled = true
            associated = true
        }
        assertFalse(policy.canKeepConnection)
        assertTrue(policy.shouldKeepConnection(sessionOpen = true))
        assertFalse(policy.shouldKeepConnection(sessionOpen = false))
    }

    @Test
    fun companionUnbindingDoesNotProactivelyCloseALiveOptedInSession() {
        val policy = ready()
        policy.onPresence(PresenceSignal.BT_CONNECTED)
        policy.onUnbound()
        assertTrue(policy.shouldKeepConnection(sessionOpen = true))
        assertFalse(policy.shouldKeepConnection(sessionOpen = false))
    }

    @Test
    fun liveSessionStillRequiresSavedBackgroundChoiceAndAssociation() {
        val policy = CompanionBackgroundPolicy()
        assertFalse(policy.shouldKeepConnection(sessionOpen = true))
        policy.enabled = true
        assertFalse(policy.shouldKeepConnection(sessionOpen = true))
        policy.associated = true
        assertTrue(policy.shouldKeepConnection(sessionOpen = true))
        policy.enabled = false
        assertFalse(policy.shouldKeepConnection(sessionOpen = true))
    }

    @Test
    fun developmentDefaultNeverKeepsTheConnection() {
        val policy = CompanionBackgroundPolicy()
        policy.associated = true
        policy.serviceBound = true
        policy.onPresence(PresenceSignal.BT_CONNECTED)
        assertFalse(policy.canKeepConnection)
        policy.enabled = true
        assertTrue(policy.canKeepConnection)
        policy.enabled = false
        assertFalse(policy.canKeepConnection)
    }

    @Test
    fun associationAndRealSystemBindingAreRequired() {
        val policy = CompanionBackgroundPolicy()
        policy.enabled = true
        policy.onPresence(PresenceSignal.BLE_APPEARED)
        assertFalse(policy.canKeepConnection)
        policy.associated = true
        assertFalse(policy.canKeepConnection)
        policy.serviceBound = true
        assertTrue(policy.canKeepConnection)
        policy.onUnbound()
        assertFalse(policy.canKeepConnection)
    }

    @Test
    fun disappearingAdvertisementsDoNotHideAnActiveBluetoothConnection() {
        val policy = ready()
        policy.onPresence(PresenceSignal.BLE_APPEARED)
        policy.onPresence(PresenceSignal.BT_CONNECTED)
        policy.onPresence(PresenceSignal.BLE_DISAPPEARED)
        assertTrue(policy.canKeepConnection)
        policy.onPresence(PresenceSignal.BT_DISCONNECTED)
        assertFalse(policy.canKeepConnection)
    }

    @Test
    fun duplicatePresenceCallbacksDoNotInventAnAbsentToPresentTransition() {
        val policy = ready()
        policy.onPresence(PresenceSignal.BLE_APPEARED)
        assertTrue(policy.present)
        policy.onPresence(PresenceSignal.BLE_APPEARED)
        assertTrue(policy.present)
        policy.onPresence(PresenceSignal.BLE_DISAPPEARED)
        assertFalse(policy.present)
        policy.onPresence(PresenceSignal.BLE_APPEARED)
        assertTrue(policy.present)
    }

    @Test
    fun switchingTargetsDropsPresenceWithoutPretendingAndroidUnboundTheService() {
        val policy = ready()
        policy.onPresence(PresenceSignal.BT_CONNECTED)
        policy.resetPresence()
        assertTrue(policy.serviceBound)
        assertFalse(policy.present)
        assertFalse(policy.canKeepConnection)
    }

    private fun ready() = CompanionBackgroundPolicy().apply {
        enabled = true
        associated = true
        serviceBound = true
    }
}
