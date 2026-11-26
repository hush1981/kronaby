package io.github.jonassjoh.kronaby.core.protocol

enum class BatteryLevel { NORMAL, LOW, CRITICAL }

/** Live telemetry only. A warning level does not establish a percentage or remaining lifetime. */
data class WatchBattery(val percent: Int? = null, val charging: Boolean? = null, val level: BatteryLevel? = null) {
    fun updated(command: WatchCommand, payload: Any?): WatchBattery {
        if (command == WatchCommand.ERROR) {
            val reported = when (payload) {
                22L -> BatteryLevel.NORMAL
                6L -> BatteryLevel.LOW
                5L -> BatteryLevel.CRITICAL
                else -> return this
            }
            return copy(level = reported)
        }
        if (command != WatchCommand.BATTERY) return this
        val values = payload as? List<*> ?: return this
        if (values.size != 2) return this
        val value = values[1] as? Long ?: return this
        // APK 12.14.4 DeviceEventHandler.handleEvent: bat=[0,percent] or [1,charger].
        return when (values[0]) {
            0L -> if (value in 0L..100L) copy(percent = value.toInt()) else this
            1L -> if (value in 0L..1L) copy(charging = value == 1L) else this
            else -> this
        }
    }
}
