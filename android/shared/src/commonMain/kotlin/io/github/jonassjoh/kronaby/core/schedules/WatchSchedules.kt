package io.github.jonassjoh.kronaby.core.schedules

import io.github.jonassjoh.kronaby.core.protocol.MessagePack

/** Daily firmware schedule, independent of the phone's weekday notification filter. */
data class WatchQuietHours(val enabled: Boolean = false, val startMinute: Int = 22 * 60, val endMinute: Int = 6 * 60) {
    val valid get() = startMinute in 0 until 1440 && endMinute in 0 until 1440 && startMinute != endMinute

    fun packet(commandId: Int): ByteArray {
        require(valid && commandId in 0..65535)
        return MessagePack.encode(
            mapOf(
                commandId to listOf(
                    enabled,
                    startMinute / 60,
                    startMinute % 60,
                    endMinute / 60,
                    endMinute % 60,
                ),
            ),
        )
    }
}

/** A recurring local-watch-time alarm. Weekdays use ISO bits 1–7, never bit zero. */
data class WeeklyAlarm(
    val id: Int,
    val minuteOfDay: Int,
    val weekdayMask: Int = EVERY_DAY,
    val enabled: Boolean = true,
) {
    val valid get() = id in 1..MAX_ALARMS && minuteOfDay in 0 until 1440 &&
        weekdayMask in 2..EVERY_DAY && weekdayMask and 1 == 0

    companion object {
        const val MAX_ALARMS = 8
        const val EVERY_DAY = 254
        const val WEEKDAYS = 62
    }
}

fun validAlarmSchedule(alarms: List<WeeklyAlarm>): Boolean =
    alarms.size <= WeeklyAlarm.MAX_ALARMS && alarms.all { it.valid } &&
        alarms.map { it.id }.distinct().size == alarms.size

/** Only the official preset is exposed until other stillness parameters have firmware evidence. */
data class MovingReminder(val enabled: Boolean = false) {
    fun payload(): List<Int> = if (enabled) OFFICIAL_PRESET else DISABLED

    private companion object {
        val OFFICIAL_PRESET = listOf(60, 10, 8, 19)
        val DISABLED = listOf(0, 0, 0, 0)
    }
}

/** Small versioned integer-only preference format; no alarm text or escaping rules. */
object AlarmScheduleCodec {
    fun encode(alarms: List<WeeklyAlarm>): String {
        require(validAlarmSchedule(alarms))
        return "1;" +
            alarms.joinToString(";") { "${it.id},${it.minuteOfDay},${it.weekdayMask},${if (it.enabled) 1 else 0}" }
    }

    fun decode(value: String): List<WeeklyAlarm>? = runCatching {
        require(value.startsWith("1;"))
        val body = value.removePrefix("1;")
        val alarms = if (body.isEmpty()) {
            emptyList()
        } else {
            body.split(';').map { row ->
                val fields = row.split(',').map(String::toInt)
                require(fields.size == 4 && fields[3] in 0..1)
                WeeklyAlarm(fields[0], fields[1], fields[2], fields[3] == 1)
            }
        }
        require(validAlarmSchedule(alarms))
        alarms
    }.getOrNull()
}
