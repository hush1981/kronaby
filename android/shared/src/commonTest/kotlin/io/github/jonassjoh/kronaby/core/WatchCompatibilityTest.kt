package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.compatibility.DeviceInformation
import io.github.jonassjoh.kronaby.core.compatibility.DiagnosticFeature
import io.github.jonassjoh.kronaby.core.compatibility.IdentificationStatus
import io.github.jonassjoh.kronaby.core.compatibility.WatchCompatibility
import io.github.jonassjoh.kronaby.core.compatibility.WatchIdentification
import io.github.jonassjoh.kronaby.core.compatibility.WatchProfile
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.connection.WatchTransport
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchCompatibilityTest {
    @Test
    fun readRequestsAndResponseKeysUseDiscoveredIds() {
        assertContentEquals(hex("92 cc c8 90"), WatchProtocol.informationRequest(200))
        assertEquals(listOf(200L, emptyList<Any?>()), MessagePack.decode(WatchProtocol.informationRequest(200)))
        assertFails { WatchProtocol.informationResponse(200, hex("81 cc c9 80")) }
        assertFails { WatchProtocol.informationResponse(200, hex("81 cc c8 c0")) }
        assertFails { WatchProtocol.informationResponse(200, hex("82 cc c8 80 01 80")) }
    }

    @Test
    fun dynamicFieldsSeparateHardwareTypeFromFirmwareVariant() {
        val fields = mapOf(51L to "target_id", 93L to "device_type", 94L to "future")
        val identity = WatchCompatibility.identify(fields, mapOf(51L to "4", 93L to 1L, 94L to listOf(true)))
        assertEquals(1, identity.deviceType)
        assertEquals(4, identity.firmwareVariant)
        assertEquals(IdentificationStatus.REPORTED, identity.status)
        assertEquals(WatchProfile.LEGACY_BT001, report(identity).profile)
        assertEquals(WatchProfile.LEGACY_BT002, report(identity.copy(deviceType = 2)).profile)
        assertEquals(WatchProfile.LEGACY_BT003, report(identity.copy(deviceType = 3)).profile)
    }

    @Test
    fun unknownHardwareIsRetainedAndModelNameDoesNotSelectAProfile() {
        assertEquals(WatchProfile.UNKNOWN, report(WatchIdentification(deviceType = 999)).profile)
        assertEquals(WatchProfile.UNKNOWN, report(WatchIdentification()).profile)
        val partial = WatchCompatibility.identify(mapOf(1L to "device_type"), mapOf(1L to 999L))
        assertEquals(999, partial.deviceType)
        assertEquals(IdentificationStatus.PARTIAL, partial.status)
        assertNull(partial.firmwareVariant)
    }

    @Test
    fun capabilityCommandPreventsLegacyFallbackEvenForKnownType() {
        val report = WatchCompatibility.assess(
            listOf(WatchCommand.CAPABILITIES.wireName),
            DeviceInformation(),
            WatchIdentification(deviceType = 1),
        )
        assertEquals(WatchProfile.CAPABILITIES_NOT_READ, report.profile)
    }

    @Test
    fun malformedIdentityFieldsAreRejectedRatherThanCoerced() {
        for (value in listOf(-1L, "garbo", true, 1.5, Long.MAX_VALUE, emptyList<Int>())) {
            assertFails { WatchCompatibility.identify(mapOf(1L to "device_type"), mapOf(1L to value)) }
        }
        assertFails { WatchCompatibility.identify(mapOf(1L to "device_type", 2L to "device_type"), emptyMap()) }
        assertFails { WatchCompatibility.identify(mapOf(1L to 99L), emptyMap()) }
    }

    @Test
    fun diagnosticAvailabilityDependsOnCommandsEvenForUnknownHardware() {
        val report = WatchCompatibility.assess(
            listOf(WatchCommand.VIBRATOR_START.wireName, "future"),
            DeviceInformation(),
            WatchIdentification(deviceType = 999),
        )
        assertEquals(setOf(DiagnosticFeature.VIBRATION), report.availableCommands)
    }

    @Test
    fun sessionReadsIdentityWithoutSettingsWritesAndClearsItOnDisconnect() = runTest {
        val transport = IdentificationTransport(mutableListOf(commandMap, terminator, status, fields))
        val logs = mutableListOf<String>()
        val session = WatchSession(transport, logs::add)
        session.connect()

        assertEquals(SessionState.READY, session.state.value)
        assertEquals(WatchProfile.LEGACY_BT001, session.compatibility?.profile)
        assertEquals("20170502.01", session.compatibility?.information?.firmware)
        assertEquals(4, transport.writes.size)
        assertContentEquals(hex("92 cc c8 90"), transport.writes[2])
        assertContentEquals(hex("92 cc c9 90"), transport.writes[3])
        assertFalse(logs.any { "PRIVATE_SERIAL" in it })
        assertEquals(setOf(DiagnosticFeature.VIBRATION), session.compatibility?.availableCommands)

        session.disconnect()
        assertNull(session.compatibility)
    }

    @Test
    fun invalidOptionalResponseLeavesDiagnosticsReadyWithUnknownIdentity() = runTest {
        val session = WatchSession(IdentificationTransport(mutableListOf(commandMap, terminator, hex("c1"), fields))) {}
        session.connect()
        assertEquals(SessionState.READY, session.state.value)
        assertEquals(IdentificationStatus.INVALID_RESPONSE, session.compatibility?.identification?.status)
        assertEquals(WatchProfile.UNKNOWN, session.compatibility?.profile)
    }

    @Test
    fun missingCommandsSkipInformationReadsWithoutGuessingHardware() = runTest {
        val transport = IdentificationTransport(mutableListOf(hex("81 00 81 01 a1 78"), terminator))
        val session = WatchSession(transport) {}
        session.connect()
        assertEquals(2, transport.writes.size)
        assertEquals(IdentificationStatus.MISSING_COMMANDS, session.compatibility?.identification?.status)
        assertEquals(WatchProfile.UNKNOWN, session.compatibility?.profile)
    }

    @Test
    fun informationTransportFailureIsNotSwallowedOrRetried() = runTest {
        val transport = IdentificationTransport(mutableListOf(commandMap, terminator))
        val session = WatchSession(transport) {}
        assertFailsWith<IllegalStateException> { session.connect() }
        assertEquals(3, transport.writes.size)
        assertEquals(SessionState.DISCONNECTED, session.state.value)
        assertFalse(transport.isConnected)
        assertNull(session.compatibility)
    }

    private fun report(identity: WatchIdentification) = WatchCompatibility.assess(
        emptyList(),
        DeviceInformation("A1000-1600", "20170502.01"),
        identity,
    )

    private class IdentificationTransport(private val responses: MutableList<ByteArray>) : WatchTransport {
        override var isConnected = false
        override val deviceInformation = DeviceInformation("A1000-1600", "20170502.01")
        val writes = mutableListOf<ByteArray>()

        override suspend fun connect() {
            isConnected = true
        }

        override suspend fun readCommand(): ByteArray {
            check(responses.isNotEmpty()) { "Injected transport failure" }
            return responses.removeAt(0)
        }

        override suspend fun writeCommand(bytes: ByteArray) {
            writes += bytes.copyOf()
        }

        override fun close() {
            isConnected = false
        }
    }

    private fun hex(value: String): ByteArray = value.split(' ').map { it.toInt(16).toByte() }.toByteArray()

    // Synthetic fixtures move command IDs to 200/201 and identity field IDs to 51/93.
    private val commandMap = hex(
        "81 00 83 cc c8 b0 73 74 61 74 75 73 5f 62 75 69 6c 64 69 6e 66 6f " +
            "cc c9 ad 6d 61 70 5f 62 75 69 6c 64 69 6e 66 6f " +
            "48 ae 76 69 62 72 61 74 6f 72 5f 73 74 61 72 74",
    )
    private val terminator = hex("81 00 c0")
    private val status = hex(
        "81 cc c8 83 33 a1 34 5d 01 5e ae 50 52 49 56 41 54 45 5f 53 45 52 49 41 4c",
    )
    private val fields = hex(
        "81 cc c9 83 33 a9 74 61 72 67 65 74 5f 69 64 " +
            "5d ab 64 65 76 69 63 65 5f 74 79 70 65 " +
            "5e a6 73 65 72 69 61 6c",
    )
}
