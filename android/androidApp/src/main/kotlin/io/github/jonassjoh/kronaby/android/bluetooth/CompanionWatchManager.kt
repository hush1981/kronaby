@file:Suppress("DEPRECATION")

package io.github.jonassjoh.kronaby.android.bluetooth

import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal class CompanionWatchManager(private val context: Context) {
    private val manager get() = context.getSystemService(CompanionDeviceManager::class.java)
    val supported: Boolean get() = Build.VERSION.SDK_INT >= 31 &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    fun associated(address: String): Boolean {
        if (!supported) return false
        return if (Build.VERSION.SDK_INT >= 33) {
            manager?.myAssociations?.any { it.deviceMacAddress?.toString().equals(address, ignoreCase = true) } == true
        } else {
            manager?.associations?.any { it.equals(address, ignoreCase = true) } == true
        }
    }

    fun request(address: String): AssociationRequest = AssociationRequest.Builder()
        .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
        .setSingleDevice(true).build()

    fun addressFor(associationId: Int): String? = if (Build.VERSION.SDK_INT >= 33) {
        manager?.myAssociations?.firstOrNull { it.id == associationId }?.deviceMacAddress?.toString()
    } else {
        null
    }

    fun observe(address: String, enable: Boolean) {
        if (Build.VERSION.SDK_INT < 31) error("Companion presence requires Android 12")
        check(supported && associated(address)) { "Companion association is unavailable" }
        val deviceManager = checkNotNull(manager)
        if (Build.VERSION.SDK_INT >= 36) {
            val id = deviceManager.myAssociations.single { it.deviceMacAddress?.toString().equals(address, true) }.id
            val request = ObservingDevicePresenceRequest.Builder().setAssociationId(id).build()
            if (enable) {
                deviceManager.startObservingDevicePresence(request)
            } else {
                deviceManager.stopObservingDevicePresence(request)
            }
        } else {
            if (enable) {
                deviceManager.startObservingDevicePresence(address)
            } else {
                deviceManager.stopObservingDevicePresence(address)
            }
        }
    }
}
