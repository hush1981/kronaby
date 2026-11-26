package io.github.jonassjoh.kronaby.android.bluetooth

internal enum class PresenceSignal { BLE_APPEARED, BLE_DISAPPEARED, BT_CONNECTED, BT_DISCONNECTED }

/** BLE advertising can disappear while a bonded Bluetooth connection is still present. */
internal class CompanionBackgroundPolicy {
    var enabled = false
    var associated = false
    var serviceBound = false
    private var blePresent = false
    private var bluetoothConnected = false
    val present: Boolean get() = blePresent || bluetoothConnected
    val canKeepConnection: Boolean get() = enabled && associated && serviceBound && present

    /** A live GATT session must not be torn down while asynchronous companion detection catches up. */
    fun shouldKeepConnection(sessionOpen: Boolean): Boolean =
        enabled && associated && (sessionOpen || canKeepConnection)

    fun onPresence(signal: PresenceSignal) {
        when (signal) {
            PresenceSignal.BLE_APPEARED -> blePresent = true
            PresenceSignal.BLE_DISAPPEARED -> blePresent = false
            PresenceSignal.BT_CONNECTED -> bluetoothConnected = true
            PresenceSignal.BT_DISCONNECTED -> bluetoothConnected = false
        }
    }

    fun onUnbound() {
        serviceBound = false
        resetPresence()
    }

    fun resetPresence() {
        blePresent = false
        bluetoothConnected = false
    }
}
