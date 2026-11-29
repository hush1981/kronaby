package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.compatibility.DeviceInformation
import io.github.jonassjoh.kronaby.core.compatibility.IdentificationStatus
import io.github.jonassjoh.kronaby.core.connection.CachedWatchMetadata
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.connection.WatchMetadataCache
import io.github.jonassjoh.kronaby.core.connection.WatchMetadataKey
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.connection.WatchTransport
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchMetadataCacheTest {
    @Test
    fun secondConnectionSkipsCommandMapsAndIdentificationReads() = runTest {
        val cache = MemoryCache()
        val first = Transport(liveResponses())
        val liveLog = mutableListOf<String>()
        WatchSession(first, liveLog::add, cache, DEVICE).apply {
            connect()
            disconnect()
        }
        assertEquals(4, first.writes.size)
        assertEquals(1, cache.entries.size)

        val next = Transport(mutableListOf())
        val cachedLog = mutableListOf<String>()
        val session = WatchSession(next, cachedLog::add, cache, DEVICE)
        session.connect()
        assertTrue(session.usedCachedCommands)
        assertTrue(next.writes.isEmpty())
        val expectedCommands = "Commands: 1=status_buildinfo, 2=map_buildinfo, 3=vibrator_start"
        assertTrue(expectedCommands in liveLog)
        // The cached map is not written out again; it is the one in the first log.
        assertTrue(cachedLog.none { it.startsWith("Commands: ") })
        assertEquals(1, session.compatibility?.identification?.deviceType)
        session.vibrate()
        assertEquals(mapOf(3L to listOf(150L)), MessagePack.decode(next.writes.last()))
    }

    @Test
    fun existingMapOnlyCacheIsEnrichedWithoutRediscoveringMaps() = runTest {
        val cache = MemoryCache()
        WatchSession(Transport(liveResponses()), {}, cache, DEVICE).connect()
        cache.entries[KEY] = cache.entries.getValue(KEY).copy(identification = null)
        val next = Transport(mutableListOf(status))
        WatchSession(next, {}, cache, DEVICE).connect()
        assertEquals(listOf(1L, emptyList<Any?>()), MessagePack.decode(next.writes.single()))
        assertEquals(1, cache.entries.getValue(KEY).identification?.deviceType)
    }

    @Test
    fun validPartialIdentityIsReusedButMalformedStatusIsReadAgain() = runTest {
        for ((response, reusable) in listOf(hex("81 01 80") to true, hex("81 01 c0") to false)) {
            val cache = MemoryCache()
            val first = Transport(mutableListOf(commandMap, hex("81 00 c0"), response, fields))
            WatchSession(first, {}, cache, DEVICE).connect()
            val next = Transport(if (reusable) mutableListOf() else mutableListOf(status, fields))
            val session = WatchSession(next, {}, cache, DEVICE)
            session.connect()
            assertEquals(if (reusable) 0 else 2, next.writes.size)
            assertEquals(
                if (reusable) IdentificationStatus.PARTIAL else IdentificationStatus.REPORTED,
                session.compatibility?.identification?.status,
            )
        }
    }

    @Test
    fun changedFirmwareModelOrDeviceForcesFreshDiscovery() = runTest {
        val cache = MemoryCache()
        WatchSession(Transport(liveResponses()), {}, cache, DEVICE).connect()
        for ((device, information) in listOf(
            "another-watch" to INFORMATION,
            DEVICE to INFORMATION.copy(firmware = "new-version"),
            DEVICE to INFORMATION.copy(model = "another-model"),
        )) {
            val transport = Transport(liveResponses(), information)
            val session = WatchSession(transport, {}, cache, device)
            session.connect()
            assertFalse(session.usedCachedCommands)
            assertEquals(4, transport.writes.size)
        }
    }

    @Test
    fun missingFirmwareOrModelDisablesCacheRatherThanGuessing() = runTest {
        val cache = MemoryCache()
        for (information in listOf(INFORMATION.copy(firmware = null), INFORMATION.copy(model = ""))) {
            val transport = Transport(liveResponses(), information)
            val session = WatchSession(transport, {}, cache, DEVICE)
            session.connect()
            assertFalse(session.usedCachedCommands)
            assertEquals(4, transport.writes.size)
        }
        assertTrue(cache.entries.isEmpty())
    }

    @Test
    fun clearingCacheMakesNextConnectionRediscover() = runTest {
        val cache = MemoryCache()
        WatchSession(Transport(liveResponses()), {}, cache, DEVICE).connect()
        cache.clear()
        val transport = Transport(liveResponses())
        val session = WatchSession(transport, {}, cache, DEVICE)
        session.connect()
        assertFalse(session.usedCachedCommands)
        assertEquals(4, transport.writes.size)
    }

    @Test
    fun invalidCachedIdsAndDuplicateNamesFallBackToLiveDiscovery() = runTest {
        for (commands in listOf(mapOf(-1 to "future"), mapOf(1 to "same", 2 to "same"), emptyMap())) {
            val cache = MemoryCache()
            cache.entries[KEY] = CachedWatchMetadata(commands)
            val transport = Transport(liveResponses())
            val session = WatchSession(transport, {}, cache, DEVICE)
            session.connect()
            assertFalse(session.usedCachedCommands)
            assertEquals(SessionState.READY, session.state.value)
            assertEquals(4, transport.writes.size)
        }
    }

    @Test
    fun cacheReadAndWriteFailuresDoNotPreventLiveConnection() = runTest {
        val cache = MemoryCache().apply { fail = true }
        val session = WatchSession(Transport(liveResponses()), {}, cache, DEVICE)
        session.connect()
        assertEquals(SessionState.READY, session.state.value)
        assertFalse(session.usedCachedCommands)
    }

    @Test
    fun cancellationDuringCacheAccessIsNotSwallowed() = runTest {
        val cache = MemoryCache().apply { cancel = true }
        val transport = Transport(liveResponses())
        val session = WatchSession(transport, {}, cache, DEVICE)
        assertFailsWith<CancellationException> { session.connect() }
        assertFalse(transport.isConnected)
        assertTrue(transport.writes.isEmpty())
    }

    @Test
    fun fieldNameDiagnosticsDoNotExportUnknownStatusValues() = runTest {
        val logs = mutableListOf<String>()
        val session = WatchSession(Transport(liveResponses()), logs::add)
        session.connect()
        assertTrue(logs.any { "device_type" in it && "target_id" in it && "serial" in it })
        assertFalse(logs.any { "PRIVATE_SERIAL" in it })
    }

    private class MemoryCache : WatchMetadataCache {
        val entries = mutableMapOf<WatchMetadataKey, CachedWatchMetadata>()
        var fail = false
        var cancel = false

        override suspend fun load(key: WatchMetadataKey): CachedWatchMetadata? {
            if (cancel) throw CancellationException("Injected cancellation")
            check(!fail) { "Injected cache failure" }
            return entries[key]
        }

        override suspend fun save(key: WatchMetadataKey, metadata: CachedWatchMetadata) {
            check(!fail) { "Injected cache failure" }
            entries[key] = metadata
        }

        override suspend fun clear() {
            entries.clear()
        }
    }

    private class Transport(
        private val responses: MutableList<ByteArray>,
        override val deviceInformation: DeviceInformation = INFORMATION,
    ) : WatchTransport {
        override var isConnected = false
        val writes = mutableListOf<ByteArray>()

        override suspend fun connect() {
            isConnected = true
        }

        override suspend fun readCommand() = responses.removeAt(0)

        override suspend fun writeCommand(bytes: ByteArray) {
            writes += bytes
        }

        override fun close() {
            isConnected = false
        }
    }

    private fun liveResponses() = mutableListOf(commandMap, hex("81 00 c0"), status, fields)

    private fun hex(value: String) = value.split(' ').map { it.toInt(16).toByte() }.toByteArray()

    private val commandMap = hex(
        "81 00 83 01 b0 73 74 61 74 75 73 5f 62 75 69 6c 64 69 6e 66 6f " +
            "02 ad 6d 61 70 5f 62 75 69 6c 64 69 6e 66 6f " +
            "03 ae 76 69 62 72 61 74 6f 72 5f 73 74 61 72 74",
    )
    private val status = hex("81 01 83 01 01 02 04 03 ae 50 52 49 56 41 54 45 5f 53 45 52 49 41 4c")
    private val fields = hex(
        "81 02 83 01 ab 64 65 76 69 63 65 5f 74 79 70 65 " +
            "02 a9 74 61 72 67 65 74 5f 69 64 03 a6 73 65 72 69 61 6c",
    )

    private companion object {
        const val DEVICE = "watch-local-key"
        val INFORMATION = DeviceInformation("A1000-1600", "20170502.01")
        val KEY = WatchMetadataKey(DEVICE, "A1000-1600", "20170502.01")
    }
}
