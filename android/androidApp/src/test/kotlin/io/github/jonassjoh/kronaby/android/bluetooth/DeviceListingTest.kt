package io.github.jonassjoh.kronaby.android.bluetooth

import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceListingTest {
    @Test
    fun pairedWatchIsSelectableWithoutAdvertising() {
        val devices = mergeDeviceListings(emptyList(), listOf(DeviceListing("watch", "Kronaby", paired = true)))

        assertEquals(1, devices.size)
        assertTrue(devices.single().paired)
        assertEquals(null, devices.single().signal)
    }

    @Test
    fun scanResultMergesWithPairedEntryWithoutLosingItsNameOrBond() {
        val paired = DeviceListing("watch", "Kronaby", paired = true, connectedToPhone = true)
        val scanned = DeviceListing("watch", signal = -60, watchCandidate = true)
        val result = mergeDeviceListings(listOf(paired), listOf(scanned)).single()

        assertEquals("Kronaby", result.name)
        assertEquals(-60, result.signal)
        assertTrue(result.paired)
        assertTrue(result.connectedToPhone)
        assertTrue(result.watchCandidate)
    }

    @Test
    fun connectedUnbondedDeviceIsListedWithoutClaimingItIsPaired() {
        val connected = DeviceListing("watch", connectedToPhone = true)
        val result = mergeDeviceListings(emptyList(), listOf(connected)).single()

        assertTrue(result.connectedToPhone)
        assertFalse(result.paired)
    }

    @Test
    fun candidateHintsWorkWithoutAnAdvertisedName() {
        for (manufacturer in listOf(719, 1298, 3358)) {
            assertTrue(WatchDiscovery.isCandidate(null, setOf(manufacturer), emptySet()))
        }
        assertTrue(WatchDiscovery.isCandidate(null, emptySet(), setOf(WatchProtocol.SERVICE)))
        assertTrue(WatchDiscovery.isCandidate("kronaby", emptySet(), emptySet()))
        assertFalse(WatchDiscovery.isCandidate(null, setOf(12345), emptySet()))
    }

    @Test
    fun candidateOrderingDoesNotDiscardUnknownDevices() {
        val unknown = DeviceListing("unknown", signal = -30)
        val candidate = DeviceListing("watch", signal = -80, watchCandidate = true)
        val result = mergeDeviceListings(listOf(unknown), listOf(candidate))

        assertEquals(listOf("watch", "unknown"), result.map { it.id })
    }
}
