package io.github.jonassjoh.kronaby.core.compatibility

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

data class DeviceInformation(val model: String? = null, val firmware: String? = null)

enum class IdentificationStatus { REPORTED, PARTIAL, MISSING_COMMANDS, INVALID_RESPONSE }

enum class WatchProfile {
    LEGACY_BT001,
    LEGACY_BT002,
    LEGACY_BT003,
    CAPABILITIES_NOT_READ,
    CAPABILITIES_DIALS_READ,
    UNKNOWN,
}

/** Reported identity is not proof that a feature works on this hardware and firmware. */
data class WatchIdentification(
    val deviceType: Int? = null,
    val firmwareVariant: Int? = null,
    val status: IdentificationStatus = IdentificationStatus.MISSING_COMMANDS,
)

enum class DiagnosticFeature(val command: WatchCommand) {
    VIBRATION(WatchCommand.VIBRATOR_START),
    STOP_VIBRATION(WatchCommand.VIBRATOR_END),
    BUTTON_EVENTS(WatchCommand.BUTTON),
}

data class CompatibilityReport(
    val information: DeviceInformation,
    val identification: WatchIdentification,
    val profile: WatchProfile,
    val availableCommands: Set<DiagnosticFeature>,
)

object WatchCompatibility {
    // Field names are resolved through map_buildinfo; their numeric IDs are not fixed.
    private const val DEVICE_TYPE = "device_type"
    private const val TARGET_ID = "target_id"

    fun fieldNames(fields: Map<Long, Any?>): Map<Long, String> {
        require(fields.values.all { it is String && it.isNotBlank() }) { "Invalid build information field names" }
        require(fields.values.toSet().size == fields.size) { "Duplicate build information field names" }
        return fields.mapValues { it.value as String }
    }

    fun identify(fields: Map<Long, Any?>, values: Map<Long, Any?>): WatchIdentification {
        fieldNames(fields)

        fun read(name: String): Int? {
            val key = fields.entries.singleOrNull { it.value == name }?.key ?: return null
            val value = values[key] ?: return null
            val number = when (value) {
                is Long -> value
                is String -> value.toLongOrNull()
                else -> null
            }
            require(number != null && number in 0..Int.MAX_VALUE.toLong()) { "Invalid identity field" }
            return number.toInt()
        }

        val type = read(DEVICE_TYPE)
        val variant = read(TARGET_ID)
        return WatchIdentification(
            deviceType = type,
            firmwareVariant = variant,
            status = if (type != null &&
                variant != null
            ) {
                IdentificationStatus.REPORTED
            } else {
                IdentificationStatus.PARTIAL
            },
        )
    }

    fun assess(
        commands: Collection<String>,
        information: DeviceInformation,
        identification: WatchIdentification,
    ): CompatibilityReport {
        val profile = when {
            WatchCommand.CAPABILITIES.wireName in commands -> WatchProfile.CAPABILITIES_NOT_READ
            identification.deviceType == 1 -> WatchProfile.LEGACY_BT001
            identification.deviceType == 2 -> WatchProfile.LEGACY_BT002
            identification.deviceType == 3 -> WatchProfile.LEGACY_BT003
            else -> WatchProfile.UNKNOWN
        }
        return CompatibilityReport(
            information,
            identification,
            profile,
            DiagnosticFeature.entries.filter { it.command.wireName in commands }.toSet(),
        )
    }
}
