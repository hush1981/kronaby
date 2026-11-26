@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package io.github.jonassjoh.kronaby.android.bluetooth

import android.annotation.TargetApi
import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import io.github.jonassjoh.kronaby.android.app.KronabyApplication

/** Bound by Android's companion manager, never started as a foreground service. */
@TargetApi(31)
class WatchCompanionService : CompanionDeviceService() {
    private val runtime get() = (application as KronabyApplication).watchRuntime

    override fun onCreate() {
        super.onCreate()
        runtime.onCompanionBound()
    }

    override fun onDeviceAppeared(address: String) {
        runtime.onCompanionPresence(address, PresenceSignal.BLE_APPEARED)
    }

    override fun onDeviceDisappeared(address: String) {
        runtime.onCompanionPresence(address, PresenceSignal.BLE_DISAPPEARED)
    }

    @TargetApi(33)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        associationInfo.deviceMacAddress?.toString()?.let { onDeviceAppeared(it) }
    }

    @TargetApi(33)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        associationInfo.deviceMacAddress?.toString()?.let { onDeviceDisappeared(it) }
    }

    @TargetApi(36)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        val address = CompanionWatchManager(this).addressFor(event.associationId) ?: return
        val signal = when (event.event) {
            DevicePresenceEvent.EVENT_BLE_APPEARED -> PresenceSignal.BLE_APPEARED
            DevicePresenceEvent.EVENT_BLE_DISAPPEARED -> PresenceSignal.BLE_DISAPPEARED
            DevicePresenceEvent.EVENT_BT_CONNECTED -> PresenceSignal.BT_CONNECTED
            DevicePresenceEvent.EVENT_BT_DISCONNECTED -> PresenceSignal.BT_DISCONNECTED
            else -> return
        }
        runtime.onCompanionPresence(address, signal)
    }

    override fun onDestroy() {
        runtime.onCompanionUnbound()
        super.onDestroy()
    }
}
