package io.github.jonassjoh.kronaby.core.connection

import io.github.jonassjoh.kronaby.core.compatibility.IdentificationStatus
import io.github.jonassjoh.kronaby.core.compatibility.WatchIdentification

/** Device key stays local; model and firmware must be freshly read before looking up metadata. */
data class WatchMetadataKey(val deviceKey: String, val model: String, val firmware: String) {
    init {
        require(deviceKey.isNotBlank() && model.isNotBlank() && firmware.isNotBlank())
    }
}

data class CachedWatchMetadata(
    val commands: Map<Int, String>,
    val buildInformationFields: Map<Long, String>? = null,
    val identification: WatchIdentification? = null,
) {
    fun validated(): CachedWatchMetadata {
        validateNames(commands.mapKeys { it.key.toLong() }, allowEmpty = false)
        buildInformationFields?.let { validateNames(it, allowEmpty = true) }
        identification?.let {
            require(buildInformationFields != null) { "Cached identity requires a field map" }
            require(it.deviceType == null || it.deviceType >= 0)
            require(it.firmwareVariant == null || it.firmwareVariant >= 0)
            val complete = it.deviceType != null && it.firmwareVariant != null
            require(
                it.status == if (complete) IdentificationStatus.REPORTED else IdentificationStatus.PARTIAL,
            ) { "Only valid complete or partial identification can be cached" }
        }
        return this
    }

    private fun validateNames(values: Map<Long, String>, allowEmpty: Boolean) {
        require((allowEmpty || values.isNotEmpty()) && values.size <= MAX_ENTRIES) { "Invalid cached map size" }
        require(values.keys.all { it in 0..65535 }) { "Invalid cached field ID" }
        require(values.values.all { it.isNotBlank() && it.length <= MAX_NAME_LENGTH }) { "Invalid cached name" }
        require(values.values.toSet().size == values.size) { "Duplicate cached names" }
    }

    private companion object {
        const val MAX_ENTRIES = 4096
        const val MAX_NAME_LENGTH = 128
    }
}

interface WatchMetadataCache {
    suspend fun load(key: WatchMetadataKey): CachedWatchMetadata?

    suspend fun save(key: WatchMetadataKey, metadata: CachedWatchMetadata)

    suspend fun clear()
}
