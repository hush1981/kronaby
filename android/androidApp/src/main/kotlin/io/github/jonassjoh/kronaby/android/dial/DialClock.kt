package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.dial.DialSettings
import java.time.Instant
import java.time.ZoneId

internal object DialClock {
    fun worldZone(settings: DialSettings, phoneZone: ZoneId = ZoneId.systemDefault()): ZoneId =
        if (settings.homeTime && phoneZone != ZoneId.of(settings.homeZone)) {
            ZoneId.of(settings.homeZone)
        } else {
            ZoneId.of(settings.zone)
        }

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
