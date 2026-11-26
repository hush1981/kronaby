package io.github.jonassjoh.kronaby.android.notifications

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.notifications.QuietHours

/** Keep the existing app selections; forwarding remains opt-in after upgrading from draft-only UI. */
class NotificationSettingsStore internal constructor(
    private val apps: SharedPreferences,
    private val options: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.getSharedPreferences("notification-drafts", Context.MODE_PRIVATE),
        context.getSharedPreferences("notification-options", Context.MODE_PRIVATE),
    )

    fun load(): NotificationSettings {
        val start = options.getInt("quiet.start", 22 * 60).takeIf { it in 0 until 1440 } ?: 22 * 60
        val end = options.getInt("quiet.end", 7 * 60).takeIf { it in 0 until 1440 && it != start }
            ?: ((start + 9 * 60) % 1440)
        return NotificationSettings(
            enabled = options.getBoolean("enabled", false),
            apps = apps.all.mapNotNull { (key, value) ->
                (value as? Int)?.takeIf { key.isNotBlank() && it in NotificationSettings.PULSE_RANGE }
                    ?.let { key to it }
            }.toMap(),
            followPhoneDnd = options.getBoolean("follow_dnd", true),
            includeSilent = options.getBoolean("include_silent", false),
            callsEnabled = options.getBoolean("calls.enabled", false),
            callPulses = options.getInt("calls.pulses", 2).takeIf { it in NotificationSettings.PULSE_RANGE } ?: 2,
            quietHours = QuietHours(
                options.getBoolean("quiet.enabled", false),
                start,
                end,
                options.getInt("quiet.days", QuietHours.EVERY_DAY)
                    .takeIf { it in 0..QuietHours.EVERY_DAY && it and 1 == 0 } ?: QuietHours.EVERY_DAY,
            ),
        )
    }

    fun save(settings: NotificationSettings) {
        apps.edit {
            clear()
            settings.apps.forEach { (name, pulses) -> putInt(name, pulses) }
        }
        options.edit {
            putBoolean("enabled", settings.enabled)
            putBoolean("follow_dnd", settings.followPhoneDnd)
            putBoolean("include_silent", settings.includeSilent)
            putBoolean("calls.enabled", settings.callsEnabled)
            putInt("calls.pulses", settings.callPulses)
            putBoolean("quiet.enabled", settings.quietHours.enabled)
            putInt("quiet.start", settings.quietHours.startMinute)
            putInt("quiet.end", settings.quietHours.endMinute)
            putInt("quiet.days", settings.quietHours.weekdayMask)
        }
    }
}
