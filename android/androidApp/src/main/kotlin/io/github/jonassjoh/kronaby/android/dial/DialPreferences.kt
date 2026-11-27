package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.dial.DialAccess
import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.RainPeriod
import io.github.jonassjoh.kronaby.core.dial.TemperatureScale
import io.github.jonassjoh.kronaby.core.dial.TemperatureUnit
import io.github.jonassjoh.kronaby.core.dial.UvPeriod
import java.time.ZoneId

internal object DialSettingsCodec {
    fun encode(value: DialSettings): String = listOf(
        value.content.name,
        value.zone,
        value.homeTime,
        value.homeZone,
        value.feelsLike,
        value.unit.name,
        value.scale.name,
        value.rainPeriod.name,
        value.uvPeriod.name,
    ).joinToString("|")

    fun decode(text: String): DialSettings? = runCatching {
        val parts = text.split('|')
        require(parts.size in 8..9)
        DialSettings(
            DialContent.valueOf(parts[0]),
            ZoneId.of(parts[1]).id,
            parts[2].toBooleanStrict(),
            ZoneId.of(parts[3]).id,
            parts[4].toBooleanStrict(),
            TemperatureUnit.valueOf(parts[5]),
            TemperatureScale.valueOf(parts[6]),
            RainPeriod.valueOf(parts[7]),
            parts.getOrNull(8)?.let(UvPeriod::valueOf) ?: UvPeriod.CURRENT_HOUR,
        )
    }.getOrNull()
}

internal class DialPreferences(private val store: ModulePreferences) {
    fun load(): DialConfiguration {
        val zone = ZoneId.systemDefault().id
        val dials = (0..2).map { DialSettingsCodec.decode(store.string("dial.$it")) }
        val selectedZone = runCatching { ZoneId.of(store.string("dial.timezone", zone)).id }.getOrDefault(zone)
        return DialConfiguration(
            configured = store.boolean("dial.configured") && dials.all { it != null },
            followPhone = store.boolean("dial.follow_phone", true),
            timeZone = selectedZone,
            dials = dials.map { it ?: DialSettings(zone = zone, homeZone = zone) },
            controlled = store.boolean("dial.controlled", true),
            access = DialAccess.entries.firstOrNull { it.name == store.string(ACCESS) } ?: DialAccess.ALL,
        )
    }

    fun save(value: DialConfiguration) = store.edit(
        durable = true,
        write = ModuleConfiguration { writer ->
            writer.boolean("dial.configured", value.configured)
            writer.boolean("dial.follow_phone", value.followPhone)
            writer.boolean("dial.controlled", value.controlled)
            writer.string("dial.timezone", value.timeZone)
            writer.string(ACCESS, value.access.name)
            value.dials.forEachIndexed { index, dial -> writer.string("dial.$index", DialSettingsCodec.encode(dial)) }
        },
    )

    fun location(): WeatherLocation? = runCatching {
        val latitude = store.string("dial.weather.latitude").toDouble()
        val longitude = store.string("dial.weather.longitude").toDouble()
        WeatherLocation(store.string("dial.weather.name"), latitude, longitude, store.string("dial.weather.zone"))
    }.getOrNull()

    fun saveLocation(location: WeatherLocation) = store.edit(
        durable = true,
        write = ModuleConfiguration { writer ->
            writer.string("dial.weather.name", location.name)
            writer.string("dial.weather.latitude", location.latitude.toString())
            writer.string("dial.weather.longitude", location.longitude.toString())
            writer.string("dial.weather.zone", location.zone)
        },
    )

    private companion object {
        const val ACCESS = "dial.access"
    }
}
