package io.github.jonassjoh.kronaby.core.connection

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

/** A request and its response stay inside the session's serialized operation queue. */
interface WatchQueryClient : WatchCommandClient {
    suspend fun <T> query(command: WatchCommand, encode: (Int) -> ByteArray, decode: (Int, ByteArray) -> T): T
}
