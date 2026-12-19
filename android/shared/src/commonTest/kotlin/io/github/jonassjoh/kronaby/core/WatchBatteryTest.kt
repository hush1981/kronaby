package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.connection.WatchTransport
import io.github.jonassjoh.kronaby.core.protocol.BatteryLevel
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchBattery
import io.github.jonassjoh.kronaby.core.protocol.WatchBatteryAlert
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchBatteryTest {
    @Test
    fun batteryAlertComesOncePerStepDownAndAgainAfterANormalLevel() {
        assertTrue(WatchBatteryAlert.due(BatteryLevel.LOW, null))
        assertFalse(WatchBatteryAlert.due(BatteryLevel.LOW, BatteryLevel.LOW))
        assertTrue(WatchBatteryAlert.due(BatteryLevel.CRITICAL, BatteryLevel.LOW))
        assertFalse(WatchBatteryAlert.due(BatteryLevel.LOW, BatteryLevel.CRITICAL))
        assertFalse(WatchBatteryAlert.due(BatteryLevel.NORMAL, null))
    }

    @Test
    fun batteryAlertLevelPrefersTheWatchWarningAndElseReadsThePercentage() {
        assertEquals(BatteryLevel.CRITICAL, WatchBatteryAlert.level(WatchBattery(80, level = BatteryLevel.CRITICAL)))
        assertEquals(BatteryLevel.LOW, WatchBatteryAlert.level(WatchBattery(15)))
        assertEquals(BatteryLevel.NORMAL, WatchBatteryAlert.level(WatchBattery(25)))
        assertNull(WatchBatteryAlert.level(WatchBattery(20)))
        assertNull(WatchBatteryAlert.level(WatchBattery(10, charging = true)))
        assertNull(WatchBatteryAlert.level(WatchBattery()))
    }

    @Test
    fun levelsNeverInventPercentAndIgnoreOtherErrors() {
        val unknown = WatchBattery()
        assertEquals(BatteryLevel.NORMAL, unknown.updated(WatchCommand.ERROR, 22L).level)
        assertEquals(BatteryLevel.LOW, unknown.updated(WatchCommand.ERROR, 6L).level)
        val critical = unknown.updated(WatchCommand.ERROR, 5L)
        assertEquals(BatteryLevel.CRITICAL, critical.level)
        assertNull(critical.percent)
        assertEquals(critical, critical.updated(WatchCommand.ERROR, 999L))
        assertEquals(unknown, unknown.updated(WatchCommand.ERROR, listOf(22L)))
    }

    @Test
    fun percentAndChargingValidateTypeRangeAndShape() {
        for (percent in listOf(0L, 48L, 100L)) {
            assertEquals(percent.toInt(), WatchBattery().updated(WatchCommand.BATTERY, listOf(0L, percent)).percent)
        }
        val current = WatchBattery(percent = 48)
        val charging = current.updated(WatchCommand.BATTERY, listOf(1L, 1L))
        assertEquals(WatchBattery(percent = 48, charging = true), charging)
        assertEquals(false, charging.updated(WatchCommand.BATTERY, listOf(1L, 0L)).charging)
        for (invalid in listOf(
            null, 48L, listOf(0L), listOf(0L, -1L), listOf(0L, 101L),
            listOf(0L, 48.0), listOf(2L, 48L), listOf(1L, 2L), listOf(0L, 48L, 1L),
        )) {
            assertEquals(current, current.updated(WatchCommand.BATTERY, invalid))
        }
    }

    @Test
    fun sessionUsesDiscoveredIdsAndClearsTelemetryOnDisconnect() = runTest {
        val responses = ArrayDeque(
            listOf(
                MessagePack.encode(mapOf(0 to mapOf(201 to "bat", 222 to "error"))),
                MessagePack.encode(mapOf(0 to null)),
            ),
        )
        val transport = object : WatchTransport {
            override var isConnected = false
            override suspend fun connect() {
                isConnected = true
            }
            override suspend fun readCommand() = responses.removeFirst()
            override suspend fun writeCommand(bytes: ByteArray) = Unit
            override fun close() {
                isConnected = false
            }
        }
        val session = WatchSession(transport) {}
        val updates = mutableListOf<WatchBattery>()
        session.onBatteryChanged = updates::add
        session.connect()
        session.onEvent(MessagePack.encode(mapOf(24 to 6, 99 to listOf(0, 12))))
        assertEquals(WatchBattery(), session.battery)
        session.onEvent(MessagePack.encode(mapOf(201 to listOf(0, 75), 222 to 22)))
        assertEquals(WatchBattery(percent = 75, level = BatteryLevel.NORMAL), session.battery)
        session.onEvent(MessagePack.encode(mapOf(201 to listOf(0, 300))))
        assertEquals(75, session.battery.percent)
        session.disconnect()
        assertEquals(WatchBattery(), updates.last())
        session.onEvent(MessagePack.encode(mapOf(201 to listOf(0, 75))))
        assertEquals(WatchBattery(), session.battery)
    }
}
