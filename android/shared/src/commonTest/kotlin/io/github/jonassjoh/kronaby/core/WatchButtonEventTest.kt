package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.ButtonExploration
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.connection.WatchTransport
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchButtonEventTest {
    @Test
    fun expectedTopDoublePressAndUnknownCodesRemainDistinct() {
        val event = WatchButtonEvent.decode(MessagePack.decode(byteArrayOf(0x92.toByte(), 0, 3)))
        assertEquals(WatchButton.TOP, event.button)
        assertEquals(WatchGesture.DOUBLE_PRESS, event.gesture)
        val unknown = WatchButtonEvent.decode(listOf(99L, 100L))
        assertNull(unknown.button)
        assertNull(unknown.gesture)
        assertEquals(WatchButtonEvent(99, 100), unknown)
        assertEquals(WatchGesture.LONG_PRESS_RELEASE, WatchButtonEvent.decode(listOf(1L, 12L)).gesture)
    }

    @Test
    fun invalidShapesAndNonIntegerIdsAreRejected() {
        for (payload in listOf(
            null,
            1L,
            listOf(0L),
            listOf(0L, 1L, 2L),
            listOf("0", 1L),
            listOf(-1L, 1L),
            listOf(0L, Int.MAX_VALUE.toLong() + 1),
            listOf(0L, true),
        )) {
            assertFails { WatchButtonEvent.decode(payload) }
        }
    }

    @Test
    fun boundedHistoryRetainsCountsAndTreatsReleaseSeparately() {
        val press = WatchButtonEvent(1, 2)
        val release = WatchButtonEvent(1, 12)
        var exploration = ButtonExploration()
        repeat(45) { exploration = exploration.record(press, it.toLong()) }
        exploration = exploration.record(release, 50L)
        assertEquals(ButtonExploration.HISTORY_LIMIT, exploration.recent.size)
        assertEquals(45L, exploration.counts[press])
        assertEquals(1L, exploration.counts[release])
        assertEquals(50L, exploration.recent.last().timestampMillis)
        assertTrue(ButtonExploration().counts.isEmpty())
    }

    @Test
    fun unknownCombinationCountIsBounded() {
        var exploration = ButtonExploration()
        repeat(200) { exploration = exploration.record(WatchButtonEvent(it, 99), it.toLong()) }
        assertEquals(ButtonExploration.COMBINATION_LIMIT, exploration.counts.size)
        assertEquals(199, exploration.recent.last().event.buttonId)
    }

    @Test
    fun sessionUsesDiscoveredButtonIdAndMalformedEventsStayNonfatal() = runTest {
        val writes = mutableListOf<ByteArray>()
        val pages = mutableListOf(
            MessagePack.encode(mapOf(0 to mapOf(200 to "button"))),
            MessagePack.encode(mapOf(0 to null)),
        )
        val transport = object : WatchTransport {
            override var isConnected = false
            override suspend fun connect() {
                isConnected = true
            }
            override suspend fun writeCommand(bytes: ByteArray) {
                writes += bytes
            }
            override suspend fun readCommand(): ByteArray = pages.removeAt(0)
            override fun close() {
                isConnected = false
            }
        }
        val received = mutableListOf<WatchButtonEvent>()
        val logs = mutableListOf<String>()
        val session = WatchSession(transport, logs::add)
        session.onButtonEvent = received::add
        session.connect()
        session.onEvent(MessagePack.encode(mapOf(6 to listOf(0, 3))))
        session.onEvent(MessagePack.encode(mapOf(200 to listOf(0, 3))))
        session.onEvent(MessagePack.encode(mapOf(200 to listOf(99, 100))))
        session.onEvent(MessagePack.encode(mapOf(200 to listOf(0))))
        assertEquals(listOf(WatchButtonEvent(0, 3), WatchButtonEvent(99, 100)), received)
        assertEquals(SessionState.READY, session.state.value)
        assertEquals(2, writes.size)
        assertTrue(logs.any { it.contains("Invalid button event") })
        session.disconnect()
        session.onEvent(MessagePack.encode(mapOf(200 to listOf(0, 3))))
        assertEquals(2, received.size)
    }
}
