@file:Suppress("DEPRECATION")

package io.github.jonassjoh.kronaby.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.jonassjoh.kronaby.core.connection.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Waits for the watch after the app's process started or Bluetooth came on, until a session is ready. Android reports
 * presence when a link comes up, and after a phone restart no link may come up before an app asks for one.
 *
 * It only holds Android's own pending connection. A link that comes up is evidence of presence for
 * [BackgroundReconnectController], which stays the only one that starts sessions.
 */
internal class BackgroundLinkWaiter(
    private val scope: CoroutineScope,
    private val conditions: () -> BackgroundRecoveryConditions,
    private val open: (address: String, changed: (up: Boolean) -> Unit) -> AutoCloseable?,
    private val linkChanged: (up: Boolean) -> Unit,
) {
    private var armed = false
    private var waitingFor: String? = null
    private var openJob: Job? = null
    private var link: AutoCloseable? = null
    private var generation = 0
    private var linksSeen = 0
    var linkUp = false
        private set

    fun arm() {
        armed = true
        linksSeen = 0
    }

    fun disarm() {
        armed = false
        release()
    }

    fun refresh() {
        val current = conditions()
        if (current.connection == SessionState.READY) armed = false
        // An open app connects by itself; a link that is already up stays, the session is about to use it.
        val wanted = armed && current.canObserve && current.bluetoothOn && (linkUp || !current.foreground)
        if (!wanted || current.target != waitingFor) release()
        if (!wanted || waitingFor != null) return

        val address = checkNotNull(current.target)
        val token = generation
        waitingFor = address
        openJob = scope.launch {
            delay(OPEN_DELAY_MILLIS)
            link = open(address) { up -> if (token == generation) changed(up) }
            if (link == null) disarm()
        }
    }

    private fun changed(up: Boolean) {
        if (up == linkUp) return
        linkUp = up
        // A link that keeps dropping before the session is ready must not be raised again forever.
        if (up && ++linksSeen > MAX_LINKS) disarm()
        linkChanged(linkUp)
    }

    private fun release() {
        generation++
        openJob?.cancel()
        openJob = null
        link?.close()
        link = null
        waitingFor = null
        linkUp = false
    }

    companion object {
        /** Lets an app that is just being opened connect directly first; short enough to run before a freeze. */
        const val OPEN_DELAY_MILLIS = 3_000L
        const val MAX_LINKS = 6
    }
}

/**
 * A pending connection that Android completes whenever the paired watch is in reach, without a scan by the app. Null
 * when the watch is not paired or Android refuses. Called after runtime permission checks; reports on the main looper.
 */
@SuppressLint("MissingPermission")
internal fun openPendingLink(
    context: Context,
    device: BluetoothDevice,
    changed: (up: Boolean) -> Unit,
): AutoCloseable? {
    if (device.bondState != BluetoothDevice.BOND_BONDED) return null
    val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(client: BluetoothGatt, status: Int, newState: Int) {
            changed(status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED)
        }
    }
    val client = device.connectGatt(
        context,
        true,
        callback,
        BluetoothDevice.TRANSPORT_LE,
        BluetoothDevice.PHY_LE_1M_MASK,
        Handler(Looper.getMainLooper()),
    ) ?: return null
    return AutoCloseable {
        runCatching { client.disconnect() }
        runCatching { client.close() }
    }
}
