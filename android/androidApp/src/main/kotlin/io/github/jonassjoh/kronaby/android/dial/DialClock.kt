package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import io.github.jonassjoh.kronaby.core.dial.weekdayNumber
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

internal object DialClock {
    fun worldZone(settings: DialSettings, phoneZone: ZoneId = ZoneId.systemDefault()): ZoneId =
        if (settings.homeTime && phoneZone != ZoneId.of(settings.homeZone)) {
            ZoneId.of(settings.homeZone)
        } else {
            ZoneId.of(settings.zone)
        }

    /**
     * The zone the watch's own clock runs in. A chosen zone counts only where this app sets the clock with it:
     * Managed, and Restore only when a restore sets the time. Otherwise another app keeps the clock, on phone time.
     */
    fun watchZone(configuration: DialConfiguration, phoneZone: ZoneId = ZoneId.systemDefault()): ZoneId {
        val setsClock = configuration.mode == WatchFaceMode.MANAGED ||
            (configuration.mode == WatchFaceMode.RESTORE_ONLY && configuration.restoreSetsTime)
        return if (setsClock && !configuration.followPhone) ZoneId.of(configuration.timeZone) else phoneZone
    }

    /** Day of the month and the weekday's number, 1 being the first day of the week in [locale]. */
    fun dateAndWeekday(date: LocalDate, locale: Locale): Pair<Int, Int> =
        date.dayOfMonth to weekdayNumber(date.dayOfWeek.value, WeekFields.of(locale).firstDayOfWeek.value)

    fun fields(now: Instant, zone: ZoneId, utcOffset: Boolean): List<Int> {
        val time = now.atZone(zone)
        return listOf(
            time.year,
            time.monthValue,
            time.dayOfMonth,
            time.hour,
            time.minute,
            time.second,
            time.dayOfWeek.value - 1,
        ) + if (utcOffset) listOf(-time.offset.totalSeconds / 60) else emptyList()
    }
}
