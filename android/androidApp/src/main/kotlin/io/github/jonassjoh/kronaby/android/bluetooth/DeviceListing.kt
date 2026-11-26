package io.github.jonassjoh.kronaby.android.bluetooth

import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

data class DeviceListing(
    val id: String,
    val name: String? = null,
    val signal: Int? = null,
    val paired: Boolean = false,
    val connectedToPhone: Boolean = false,
    val watchCandidate: Boolean = false,
)

/** Hints for ordering only. The GATT service and protocol still need verification after selection. */
object WatchDiscovery {
    // Manufacturer IDs the official app scans for; used only to list likely watches first.
    private val manufacturerIds = setOf(719, 1298, 3358)

    fun isCandidate(name: String?, advertisedManufacturers: Set<Int>, serviceUuids: Set<String>): Boolean =
        name?.contains("Kronaby", ignoreCase = true) == true ||
            advertisedManufacturers.any { it in manufacturerIds } ||
            serviceUuids.any { it.equals(WatchProtocol.SERVICE, ignoreCase = true) }
}

/** Keep one selectable row when a device is both known to Android and seen in a scan. */
fun mergeDeviceListings(current: List<DeviceListing>, incoming: List<DeviceListing>): List<DeviceListing> {
    val merged = current.associateBy { it.id }.toMutableMap()
    for (device in incoming) {
        val previous = merged[device.id]
        merged[device.id] = device.copy(
            name = device.name?.takeIf { it.isNotBlank() } ?: previous?.name,
            signal = device.signal ?: previous?.signal,
            paired = device.paired || previous?.paired == true,
            connectedToPhone = device.connectedToPhone || previous?.connectedToPhone == true,
            watchCandidate = device.watchCandidate || previous?.watchCandidate == true,
        )
    }

    return merged.values.sortedWith(
        compareByDescending<DeviceListing> { it.watchCandidate }
            .thenByDescending { it.paired || it.connectedToPhone }
            .thenByDescending { it.signal ?: Int.MIN_VALUE }
            .thenBy { it.name.orEmpty().lowercase() }
            .thenBy { it.id },
    )
}
