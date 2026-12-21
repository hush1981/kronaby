package io.github.jonassjoh.kronaby.android.diagnostics

import android.content.Context
import android.content.SharedPreferences
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.core.protocol.BatteryLevel
import io.github.jonassjoh.kronaby.core.protocol.WatchBattery
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** One reading of the watch's battery: its warning level, a percentage, or both. */
data class BatterySample(val atMillis: Long, val level: BatteryLevel?, val percent: Int?)

/** The battery readings of one watch, oldest first, and when its battery was last replaced. */
data class BatteryHistory(val samples: List<BatterySample> = emptyList(), val replacedAtMillis: Long? = null) {
    /**
     * A reading is kept when it says something new: another warning level, or a percentage that moved by
     * [PERCENT_STEP]. Normal again after a low or critical level on a watch that never reported charging is a
     * fresh battery, and sets the day it was replaced.
     */
    fun with(battery: WatchBattery, atMillis: Long): BatteryHistory {
        if (battery.level == null && battery.percent == null) return this
        val last = samples.lastOrNull()
        val percent = battery.percent
        val percentMoved = percent != null && (last?.percent == null || abs(percent - last.percent) >= PERCENT_STEP)
        if (last != null && battery.level == last.level && !percentMoved) return this
        val fresh = battery.charging == null && battery.level == BatteryLevel.NORMAL &&
            last?.level in setOf(BatteryLevel.LOW, BatteryLevel.CRITICAL)
        return BatteryHistory(
            (samples + BatterySample(atMillis, battery.level, percent)).takeLast(SAMPLE_LIMIT),
            if (fresh) atMillis else replacedAtMillis,
        )
    }

    /** Whole days since the battery was replaced; null when that day is not known or lies ahead. */
    fun daysSinceReplaced(nowMillis: Long, zone: ZoneId): Long? = replacedAtMillis?.let { replaced ->
        (day(nowMillis, zone).toEpochDay() - day(replaced, zone).toEpochDay()).takeIf { it >= 0 }
    }

    fun encode(): String = samples.joinToString("\n") {
        "${it.atMillis},${it.level?.name.orEmpty()},${it.percent ?: ""}"
    }

    companion object {
        const val SAMPLE_LIMIT = 60
        const val PERCENT_STEP = 5

        fun decode(text: String?, replacedAtMillis: Long?): BatteryHistory = BatteryHistory(
            text.orEmpty().lines().mapNotNull { row ->
                val parts = row.split(',')
                if (parts.size != 3) return@mapNotNull null
                val at = parts[0].toLongOrNull() ?: return@mapNotNull null
                val level = BatteryLevel.entries.firstOrNull { it.name == parts[1] }
                val percent = parts[2].toIntOrNull()?.takeIf { it in 0..100 }
                if (level == null && percent == null) null else BatterySample(at, level, percent)
            }.takeLast(SAMPLE_LIMIT),
            replacedAtMillis?.takeIf { it > 0 },
        )
    }
}

/** The watch became ready, or Bluetooth reported the loss of a ready connection with this GATT status. */
data class LinkEvent(val atMillis: Long, val ready: Boolean, val status: Int? = null)

/** Losses of one day and how often the connection was ready. */
data class LinkDay(val day: LocalDate, val losses: Int, val connections: Int)

/** Connections and losses of one watch over the last [KEEP_DAYS] days, oldest first. */
data class LinkHistory(val events: List<LinkEvent> = emptyList()) {
    fun with(event: LinkEvent): LinkHistory = LinkHistory(
        (events + event).filter { event.atMillis - it.atMillis < KEEP_DAYS * MILLIS_PER_DAY }.takeLast(EVENT_LIMIT),
    )

    /** The last [days] days, today first; days without any event are listed with zeros. */
    fun days(nowMillis: Long, zone: ZoneId, days: Int = SHOWN_DAYS): List<LinkDay> {
        val today = day(nowMillis, zone)
        val byDay = events.groupBy { day(it.atMillis, zone) }
        return (0 until days).map { back ->
            val date = today.minusDays(back.toLong())
            val ofDay = byDay[date].orEmpty()
            LinkDay(date, ofDay.count { !it.ready }, ofDay.count { it.ready })
        }
    }

    /** The GATT status most losses of the last [days] days carried, with how many; null without a loss. */
    fun commonStatus(nowMillis: Long, zone: ZoneId, days: Int = SHOWN_DAYS): Pair<Int, Int>? {
        val first = day(nowMillis, zone).minusDays(days - 1L)
        return events.filter { !it.ready && it.status != null && !day(it.atMillis, zone).isBefore(first) }
            .groupingBy { it.status ?: 0 }.eachCount().maxWithOrNull(compareBy({ it.value }, { -it.key }))
            ?.let { it.key to it.value }
    }

    fun encode(): String = events.joinToString("\n") { "${it.atMillis},${if (it.ready) 1 else 0},${it.status ?: ""}" }

    companion object {
        const val KEEP_DAYS = 14L
        const val SHOWN_DAYS = 7
        const val EVENT_LIMIT = 600
        private const val MILLIS_PER_DAY = 86_400_000L

        fun decode(text: String?): LinkHistory = LinkHistory(
            text.orEmpty().lines().mapNotNull { row ->
                val parts = row.split(',')
                if (parts.size != 3) return@mapNotNull null
                val at = parts[0].toLongOrNull() ?: return@mapNotNull null
                LinkEvent(at, parts[1] == "1", parts[2].toIntOrNull())
            }.takeLast(EVENT_LIMIT),
        )
    }
}

private fun day(epochMillis: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

/**
 * What the app has seen of each watch over time: battery readings, connections and losses, and when it was last
 * connected. Kept under a digest of the watch's address, like its settings; never part of the log.
 */
class WatchHistoryStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("watch-history", Context.MODE_PRIVATE))

    fun battery(address: String): BatteryHistory = BatteryHistory.decode(
        preferences.getString(BATTERY + key(address), null),
        preferences.getLong(REPLACED + key(address), 0),
    )

    fun saveBattery(address: String, history: BatteryHistory) = preferences.edit()
        .putString(BATTERY + key(address), history.encode())
        .putLong(REPLACED + key(address), history.replacedAtMillis ?: 0)
        .apply()

    fun links(address: String): LinkHistory = LinkHistory.decode(preferences.getString(LINKS + key(address), null))

    fun saveLinks(address: String, history: LinkHistory) =
        preferences.edit().putString(LINKS + key(address), history.encode()).apply()

    /** When the watch was last connected and ready; null when it never was. */
    fun lastSeen(address: String): Long? = preferences.getLong(SEEN + key(address), 0).takeIf { it > 0 }

    fun saveLastSeen(address: String, atMillis: Long) =
        preferences.edit().putLong(SEEN + key(address), atMillis).apply()

    private fun key(address: String): String = WatchActionStore.digest(address.uppercase())

    private companion object {
        const val BATTERY = "battery."
        const val REPLACED = "battery.replaced."
        const val LINKS = "links."
        const val SEEN = "seen."
    }
}
