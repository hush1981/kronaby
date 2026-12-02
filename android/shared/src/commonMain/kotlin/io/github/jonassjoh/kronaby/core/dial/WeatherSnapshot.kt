package io.github.jonassjoh.kronaby.core.dial

data class WeatherHour(
    val epochSeconds: Long,
    val temperature: Double?,
    val apparent: Double?,
    val rain: Double?,
    val uvIndex: Double? = null,
    val humidity: Double? = null,
    val windKmh: Double? = null,
)
data class SunEvent(val epochSeconds: Long, val sunrise: Boolean)

/** Calendar date in the selected city's forecast, represented as days since 1970-01-01. */
data class WeatherDay(val localEpochDay: Long, val uvMaximum: Double?)

/** Open-Meteo daily boundaries use the response's fixed UTC offset, including across DST changes. */
fun forecastDays(times: List<Long>, uvMaximum: List<Double?>, utcOffsetSeconds: Int): List<WeatherDay> {
    require(times.size in 1..16 && times.size == uvMaximum.size)
    require(utcOffsetSeconds in -18 * 3600..18 * 3600)
    require(times.all { it in 0..253_402_300_799L && (it + utcOffsetSeconds) % 86400L == 0L })
    require(times.zipWithNext().all { (a, b) -> b - a == 86400L })
    return times.mapIndexed { index, time ->
        WeatherDay(
            (time + utcOffsetSeconds).floorDiv(86400L),
            uvMaximum[index]?.takeIf { it.isFinite() && it >= 0 },
        )
    }
}

/** Normalize Open-Meteo's preceding-hour probability/UV mean to the interval beginning at each timestamp. */
fun forecastHours(
    times: List<Long>,
    temperatures: List<Double?>,
    apparent: List<Double?>,
    precedingRain: List<Double?>,
    precedingUv: List<Double?> = List(times.size) { null },
    // Humidity and wind are values at the timestamp itself, not means over the preceding hour.
    humidity: List<Double?> = List(times.size) { null },
    windKmh: List<Double?> = List(times.size) { null },
): List<WeatherHour> {
    require(
        times.size in 1..100 && listOf(temperatures, apparent, precedingRain, precedingUv, humidity, windKmh).all {
            it.size == times.size
        },
    )
    require(times.all { it in 0..253_402_300_799L }) { "Invalid forecast timestamp" }
    require(times.zipWithNext().all { (a, b) -> b - a == 3600L })
    return times.mapIndexed { index, time ->
        WeatherHour(
            time,
            temperatures[index],
            apparent[index],
            precedingRain.getOrNull(index + 1),
            precedingUv.getOrNull(index + 1)?.takeIf { it.isFinite() && it >= 0 },
            humidity[index]?.takeIf { it.isFinite() && it in 0.0..100.0 },
            windKmh[index]?.takeIf { it.isFinite() && it >= 0 },
        )
    }
}

data class WeatherSnapshot(
    val fetchedAt: Long,
    val hours: List<WeatherHour>,
    val sunEvents: List<SunEvent>,
    val days: List<WeatherDay> = emptyList(),
    // European air quality index by the start of its hour (epoch seconds); null when not asked for, empty when
    // that service failed.
    val airQuality: Map<Long, Double>? = null,
) {
    fun fresh(now: Long): Boolean = now >= fetchedAt && now - fetchedAt < MAX_AGE_SECONDS

    fun hour(now: Long): WeatherHour? = hours.lastOrNull { it.epochSeconds <= now && now < it.epochSeconds + 3600 }

    fun uv(now: Long, localEpochDay: Long, period: UvPeriod): Double? {
        if (!fresh(now)) return null
        val value = when (period) {
            UvPeriod.CURRENT_HOUR -> hour(now)?.uvIndex
            UvPeriod.DAILY_MAXIMUM -> days.singleOrNull { it.localEpochDay == localEpochDay }?.uvMaximum
        }
        return value?.takeIf { it.isFinite() && it >= 0 }
    }

    fun rain(now: Long, endOfDay: Long, period: RainPeriod): Double? {
        val end = if (period == RainPeriod.NEXT_HOUR) now + 3600 else endOfDay
        // Include the overlapping hourly buckets, not the elapsed hours of today.
        val relevant = hours.filter { it.epochSeconds + 3600 > now && it.epochSeconds < end }
        if (relevant.isEmpty() || relevant.any { it.rain == null }) return null
        return relevant.mapNotNull { it.rain }.maxOrNull()
    }

    fun airQuality(now: Long): Double? {
        if (!fresh(now)) return null
        return airQuality?.entries?.lastOrNull { it.key <= now && now < it.key + 3600 }?.value
            ?.takeIf { it.isFinite() && it >= 0 }
    }

    fun nextSun(now: Long): SunEvent? = sunEvents.filter { it.epochSeconds > now }.minByOrNull { it.epochSeconds }

    companion object {
        const val MAX_AGE_SECONDS = 3600L
    }
}
