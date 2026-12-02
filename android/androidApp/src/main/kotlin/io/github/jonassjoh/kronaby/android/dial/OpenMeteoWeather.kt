package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.dial.SunEvent
import io.github.jonassjoh.kronaby.core.dial.WeatherSnapshot
import io.github.jonassjoh.kronaby.core.dial.forecastDays
import io.github.jonassjoh.kronaby.core.dial.forecastHours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId

data class WeatherLocation(val name: String, val latitude: Double, val longitude: Double, val zone: String) {
    init {
        require(name.isNotBlank() && name.length <= 256)
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        ZoneId.of(zone)
    }
}

/** Explicit city selection; does not request GPS or collect the phone's location. */
class OpenMeteoWeather {
    suspend fun search(query: String): List<WeatherLocation> = withContext(Dispatchers.IO) {
        require(query.trim().length in 2..120)
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val result = get("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json")
            .optJSONArray("results") ?: return@withContext emptyList()
        (0 until result.length()).mapNotNull { index ->
            runCatching {
                val row = result.getJSONObject(index)
                WeatherLocation(
                    listOf(row.getString("name"), row.optString("admin1"), row.optString("country"))
                        .filter(String::isNotBlank).distinct().joinToString(", "),
                    row.getDouble("latitude"),
                    row.getDouble("longitude"),
                    row.getString("timezone"),
                )
            }.getOrNull()
        }
    }

    suspend fun fetch(location: WeatherLocation, includeAir: Boolean): WeatherSnapshot = withContext(Dispatchers.IO) {
        val zone = URLEncoder.encode(location.zone, "UTF-8")
        val response = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}" +
                "&hourly=temperature_2m,apparent_temperature,precipitation_probability,uv_index" +
                ",relative_humidity_2m,wind_speed_10m&wind_speed_unit=kmh" +
                "&daily=sunrise,sunset,uv_index_max&forecast_days=3&timeformat=unixtime&timezone=$zone&temperature_unit=celsius",
        )
        val hourly = response.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val temperature = hourly.getJSONArray("temperature_2m")
        val apparent = hourly.getJSONArray("apparent_temperature")
        val rain = hourly.getJSONArray("precipitation_probability")
        require(times.length() in 1..100 && listOf(temperature, apparent, rain).all { it.length() == times.length() })
        fun numbers(array: org.json.JSONArray, range: ClosedFloatingPointRange<Double>): List<Double?> =
            (0 until array.length()).map { index -> array.optDouble(index).takeIf { it.isFinite() && it in range } }
        val hours = forecastHours(
            (0 until times.length()).map(times::getLong),
            numbers(temperature, -150.0..150.0),
            numbers(apparent, -150.0..150.0),
            numbers(rain, 0.0..100.0),
            hourly.optJSONArray("uv_index")?.takeIf { it.length() == times.length() }
                ?.let { numbers(it, 0.0..Double.MAX_VALUE) } ?: List(times.length()) { null },
            // Optional like UV: a missing array must not disable the other weather content.
            hourly.optJSONArray("relative_humidity_2m")?.takeIf { it.length() == times.length() }
                ?.let { numbers(it, 0.0..100.0) } ?: List(times.length()) { null },
            hourly.optJSONArray("wind_speed_10m")?.takeIf { it.length() == times.length() }
                ?.let { numbers(it, 0.0..Double.MAX_VALUE) } ?: List(times.length()) { null },
        )
        val daily = response.getJSONObject("daily")
        // Daily UV is optional: a malformed array must not disable hourly UV or other weather content.
        val days = runCatching {
            val dates = daily.getJSONArray("time")
            forecastDays(
                (0 until dates.length()).map(dates::getLong),
                numbers(daily.getJSONArray("uv_index_max"), 0.0..Double.MAX_VALUE),
                response.getInt("utc_offset_seconds"),
            )
        }.getOrDefault(emptyList())
        val events = listOf("sunrise" to true, "sunset" to false).flatMap { (key, rise) ->
            val values = daily.getJSONArray(key)
            (0 until values.length()).mapNotNull { index ->
                values.optLong(index).takeIf {
                    it > 0 && it in (hours.first().epochSeconds - 86400)..(hours.last().epochSeconds + 86400)
                }?.let { SunEvent(it, rise) }
            }
        }
        WeatherSnapshot(Instant.now().epochSecond, hours, events, days, if (includeAir) airQuality(location) else null)
    }

    /** A separate service, asked only for an air quality dial. Empty if it fails; the forecast still works. */
    suspend fun airQuality(location: WeatherLocation): Map<Long, Double> = withContext(Dispatchers.IO) {
        try {
            airQualityHours(location)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun airQualityHours(location: WeatherLocation): Map<Long, Double> {
        val zone = URLEncoder.encode(location.zone, "UTF-8")
        val hourly = get(
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${location.latitude}" +
                "&longitude=${location.longitude}&hourly=european_aqi&forecast_days=2&timeformat=unixtime&timezone=$zone",
        ).getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val values = hourly.getJSONArray("european_aqi")
        require(times.length() in 1..100 && values.length() == times.length())
        return (0 until times.length()).mapNotNull { index ->
            values.optDouble(index).takeIf { it.isFinite() && it >= 0 }?.let { times.getLong(index) to it }
        }.toMap()
    }

    private fun get(url: String): JSONObject {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            require(connection.responseCode == 200) { "Weather service unavailable" }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (output.size() <= MAX_RESPONSE_BYTES) {
                    val count = input.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_BYTES + 1 - output.size()))
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(bytes.size <= MAX_RESPONSE_BYTES) { "Weather response too large" }
            return JSONObject(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val MAX_RESPONSE_BYTES = 256 * 1024
    }
}
