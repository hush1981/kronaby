package io.github.jonassjoh.kronaby.android.schedules

import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.schedules.AlarmScheduleCodec
import io.github.jonassjoh.kronaby.core.schedules.MovingReminder
import io.github.jonassjoh.kronaby.core.schedules.WatchQuietHours
import io.github.jonassjoh.kronaby.core.schedules.WeeklyAlarm

class SchedulePreferences(private val store: ModulePreferences) {
    fun alarms(): List<WeeklyAlarm>? =
        AlarmScheduleCodec.decode(store.string(ALARMS, if (alarmsConfigured()) "" else "1;"))
    fun alarmsConfigured(): Boolean = store.boolean(ALARM_CONFIGURED)
    fun reminder() = MovingReminder(store.boolean(MOVING))
    fun reminderConfigured(): Boolean = store.boolean(MOVING_CONFIGURED)
    fun quietHours(): WatchQuietHours = WatchQuietHours(
        store.boolean(QUIET_ENABLED),
        store.integer(QUIET_START, 22 * 60),
        store.integer(QUIET_END, 6 * 60),
    ).takeIf { it.valid } ?: WatchQuietHours()
    fun quietConfigured(): Boolean = store.boolean(QUIET_CONFIGURED) && WatchQuietHours(
        store.boolean(QUIET_ENABLED),
        store.integer(QUIET_START, -1),
        store.integer(QUIET_END, -1),
    ).valid

    fun saveQuietHours(value: WatchQuietHours) {
        require(value.valid)
        store.edit(durable = true) {
            it.boolean(QUIET_ENABLED, value.enabled)
            it.integer(QUIET_START, value.startMinute)
            it.integer(QUIET_END, value.endMinute)
            it.boolean(QUIET_CONFIGURED, true)
        }
    }

    fun saveAlarms(alarms: List<WeeklyAlarm>) = store.edit(
        durable = true,
        write = ModuleConfiguration {
            it.string(ALARMS, AlarmScheduleCodec.encode(alarms))
            it.boolean(ALARM_CONFIGURED, true)
        },
    )

    fun saveReminder(reminder: MovingReminder) = store.edit(
        durable = true,
        write = ModuleConfiguration {
            it.boolean(MOVING, reminder.enabled)
            it.boolean(MOVING_CONFIGURED, true)
        },
    )

    private companion object {
        const val ALARMS = "schedule.alarms.v1"
        const val ALARM_CONFIGURED = "schedule.alarms.configured"
        const val MOVING = "schedule.moving.enabled"
        const val MOVING_CONFIGURED = "schedule.moving.configured"
        const val QUIET_ENABLED = "schedule.quiet.enabled"
        const val QUIET_START = "schedule.quiet.start"
        const val QUIET_END = "schedule.quiet.end"
        const val QUIET_CONFIGURED = "schedule.quiet.configured"
    }
}
