package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.activity.StepsProtocol
import io.github.jonassjoh.kronaby.core.connection.GattStatusException
import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.connection.SentCommand
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.connection.WatchTransport
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SentCommandsTest {
    private val transport = Transport()
    private val sent = mutableListOf<SentCommand>()
    private val session = WatchSession(transport) {}.apply { onSent = sent::add }

    @Test
    fun everyWriteIsReportedWithThePacketAndTheReasonOfItsCoroutine() = runTest {
        val connecting = SendReason(SendSource.CONNECTION)
        withContext(connecting) { session.connect() }
        assertEquals(listOf("map_cmd", "map_cmd"), sent.map { it.name })
        assertTrue(sent.all { it.completed && it.reason == connecting })
        sent.clear()

        val notification = SendReason(SendSource.NOTIFICATION, "chat")
        launch(notification) {
            // Writes that must not be cut off run like this; the reason stays.
            withContext(NonCancellable) { session.vibrate() }
        }
        runCurrent()
        session.query(WatchCommand.STEPS_DAY, StepsProtocol::today) { _, _ -> }

        assertEquals(listOf("vibrator_start", "steps_day"), sent.map { it.name })
        assertEquals(notification, sent[0].reason)
        assertContentEquals(WatchProtocol.vibration(VIBRATOR_ID), sent[0].packet)
        assertNull(sent[1].reason)
        // Nothing goes out without being reported.
        assertEquals(2 + sent.size, transport.writes)
    }

    @Test
    fun aFailedWriteIsReportedAsNotCompletedAndStillFails() = runTest {
        session.connect()
        sent.clear()
        transport.failure = IllegalStateException("write failed")

        assertFailsWith<IllegalStateException> { session.vibrate() }
        assertEquals(listOf(false), sent.map { it.completed })
    }

    @Test
    fun aCancelledWriteIsReportedAsNotCompleted() = runTest {
        session.connect()
        sent.clear()
        transport.gate = CompletableDeferred()
        val writing = launch(SendReason(SendSource.APP)) { session.vibrate() }
        runCurrent()
        assertTrue(sent.isEmpty())

        writing.cancelAndJoin()
        assertEquals(listOf(false), sent.map { it.completed })
        assertEquals(SendSource.APP, sent.single().reason?.source)
    }

    @Test
    fun everyAttemptOfAReadIsReported() = runTest {
        transport.interruptedReads = 1
        session.connect()
        assertEquals(listOf("map_cmd", "map_cmd", "map_cmd"), sent.map { it.name })
        assertTrue(sent.all { it.completed })
    }

    @Test
    fun nothingIsReportedForACommandThatIsNotWritten() = runTest {
        session.connect()
        sent.clear()
        assertFailsWith<IllegalStateException> {
            session.send(WatchCommand.ALARMS) { WatchProtocol.alarms(it, emptyList()) }
        }
        transport.isConnected = false
        assertFailsWith<IllegalStateException> { session.vibrate() }
        assertTrue(sent.isEmpty())
    }

    private class Transport : WatchTransport {
        override var isConnected = false
        var writes = 0
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var interruptedReads = 0
        private val responses = ArrayDeque(
            listOf(
                mapOf(0 to mapOf(VIBRATOR_ID to "vibrator_start", STEPS_ID to "steps_day")),
                mapOf(0 to null),
                mapOf(STEPS_ID to listOf(1234, 25)),
            ),
        )

        override suspend fun connect() {
            isConnected = true
        }

        override suspend fun writeCommand(bytes: ByteArray) {
            gate?.await()
            failure?.let { throw it }
            writes++
        }

        override suspend fun readCommand(): ByteArray {
            if (interruptedReads > 0) {
                interruptedReads--
                throw GattStatusException("read failed")
            }
            return MessagePack.encode(responses.removeFirst())
        }

        override fun close() {
            isConnected = false
        }
    }

    private companion object {
        const val VIBRATOR_ID = 201
        const val STEPS_ID = 345
    }
}
