package io.github.jonassjoh.kronaby.core.connection

import io.github.jonassjoh.kronaby.core.compatibility.DeviceInformation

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
