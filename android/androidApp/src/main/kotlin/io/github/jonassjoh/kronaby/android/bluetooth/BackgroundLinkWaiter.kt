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
 * Waits for the watch after the app's process started, Bluetooth came on or a session ended, until one is ready.
 * Android reports presence only when a link comes up: not after a phone restart before an app asks for one, and not
 * while another app or the system still holds the link.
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
    private var openDelayMillis = OPEN_DELAY_MILLIS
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
        openDelayMillis = OPEN_DELAY_MILLIS
    }

    /** The session that was ready for [readyMillis] is over. One that ends again and again is asked for less often. */
    fun sessionEnded(readyMillis: Long) {
        arm()
        val stable = readyMillis >= BackgroundReconnectController.STABLE_CONNECTION_MILLIS
        if (!stable) openDelayMillis = UNSTABLE_DELAY_MILLIS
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
            delay(openDelayMillis)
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
        const val UNSTABLE_DELAY_MILLIS = 60_000L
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
