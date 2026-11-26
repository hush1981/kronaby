package io.github.jonassjoh.kronaby.core.connection

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

/** Features use the session's discovered IDs and serialized writes, never the BLE transport directly. */
interface WatchCommandClient {
    fun hasCommand(command: WatchCommand): Boolean

    suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray)
}
