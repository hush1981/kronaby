package io.github.jonassjoh.kronaby.core.connection

import io.github.jonassjoh.kronaby.core.compatibility.DeviceInformation

/**
 * The radio finished an operation with an error status; the link itself is still usable.
 * Other apps sharing the watch connection can cause this, for example by changing a value during a long read.
 */
class GattStatusException(message: String) : Exception(message)

/** A single connected device. Implementations complete each operation before accepting the next. */
interface WatchTransport {
    val isConnected: Boolean
    val deviceInformation: DeviceInformation get() = DeviceInformation()

    suspend fun connect()

    suspend fun readCommand(): ByteArray

    suspend fun writeCommand(bytes: ByteArray)

    /** Must terminate pending operations. Never removes the OS bond. */
    fun close()
}
