package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DialWriterTest {
    @Test
    fun defaultDialsUseDiscoveredIdsWithoutWritingButtonsOrFourthRemoteSlot() = runTest {
        val watch = Watch()
        DialWriter(
            watch,
        ).show(listOf(5, 10, 36), listOf(HandAngles(0, 0), HandAngles(50, 60), HandAngles(300, 300)), null)
        assertEquals<List<Any?>>(
            listOf(
                mapOf(201L to listOf(0L, 0L, 50L, 60L, 300L, 300L)),
                mapOf(200L to listOf(5L, 10L, 36L)),
            ),
            watch.packets,
        )
        assertEquals(listOf(WatchCommand.REMOTE_DATA, WatchCommand.DEFAULT_COMPLICATIONS), watch.commands)
    }

    @Test
    fun nativeWorldTimeUsesForwardOffsetAndMainOnlyDoesNotReplaceSubdials() = runTest {
        val watch = Watch()
        DialWriter(watch).show(listOf(1), null, 19 to 0)
        assertEquals<List<Any?>>(listOf(mapOf(202L to listOf(19L, 0L)), mapOf(200L to listOf(1L))), watch.packets)
    }

    @Test
    fun failedRemoteWriteIsNotRetriedAndDoesNotActivateIncompleteDisplay() = runTest {
        val watch = Watch(fail = true)
        assertFailsWith<IllegalStateException> {
            DialWriter(watch).show(listOf(3), listOf(HandAngles(50, 50)), null)
        }
        assertEquals(listOf(WatchCommand.REMOTE_DATA), watch.commands)
    }

    private class Watch(private val fail: Boolean = false) : WatchCommandClient {
        val commands = mutableListOf<WatchCommand>()
        val packets = mutableListOf<Any?>()
        override fun hasCommand(command: WatchCommand) = true
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            commands += command
            packets += MessagePack.decode(
                encode(
                    when (command) {
                        WatchCommand.DEFAULT_COMPLICATIONS -> 200
                        WatchCommand.REMOTE_DATA -> 201
                        WatchCommand.TIMEZONE -> 202
                        else -> 203
                    },
                ),
            )
            check(!fail) { "Injected failure" }
        }
    }
}
