package io.github.jonassjoh.kronaby.android.dial

import android.content.Context
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.TemperatureUnit
import io.github.jonassjoh.kronaby.core.dial.UvPeriod
import io.github.jonassjoh.kronaby.core.dial.moonPhaseIndex
import io.github.jonassjoh.kronaby.core.dial.temperatureValue
import kotlin.math.roundToInt

/** Content-specific text stays alongside its adapter, outside display ownership and BLE synchronization. */
private interface DialPresentation {
    val content: DialContent
    fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?): String
}

private object TimePresentation : DialPresentation {
    override val content = DialContent.TIME
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) = ""
}

private object DayOfWeekPresentation : DialPresentation {
    override val content = DialContent.DAY_OF_WEEK
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(R.string.dial_day_of_week_native)
}

private object UvIndexPresentation : DialPresentation {
    override val content = DialContent.UV_INDEX
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(
            if (settings.uvPeriod ==
                UvPeriod.DAILY_MAXIMUM
            ) {
                R.string.dial_uv_peak_preview
            } else {
                R.string.dial_uv_preview
            },
            input.uvIndex,
        )
}

private object DatePresentation : DialPresentation {
    override val content = DialContent.DATE
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(R.string.dial_date_native)
}

private object DateWeekdayPresentation : DialPresentation {
    override val content = DialContent.DATE_WEEKDAY
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(R.string.dial_date_weekday_preview, input.dayOfMonth, input.weekdayNumber)
}

private object StepsPresentation : DialPresentation {
    override val content = DialContent.STEPS
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(R.string.dial_steps_native)
}

private object PhoneBatteryPresentation : DialPresentation {
    override val content = DialContent.PHONE_BATTERY
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(R.string.dial_phone_battery_preview, input.phoneBatteryPercent?.roundToInt())
}

private object WorldTimePresentation : DialPresentation {
    override val content = DialContent.WORLD_TIME
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        "%02d:%02d · %s".format(input.hour, input.minute, DialClock.worldZone(settings).id)
}

private object SunPresentation : DialPresentation {
    override val content = DialContent.SUN
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(
            if (sunrise == true) R.string.dial_next_sunrise else R.string.dial_next_sunset,
            "%02d:%02d".format(input.sunHour, input.sunMinute),
        )
}

private object RainPresentation : DialPresentation {
    override val content = DialContent.RAIN
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        "${input.rainPercent?.toInt()}%"
}

private object TemperaturePresentation : DialPresentation {
    override val content = DialContent.TEMPERATURE
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        "%.0f °%s".format(
            temperatureValue(settings, input),
            if (settings.unit ==
                TemperatureUnit.FAHRENHEIT
            ) {
                "F"
            } else {
                "C"
            },
        )
}

private class PercentPresentation(
    override val content: DialContent,
    private val text: Int,
    private val value: (DialInput) -> Double?,
) : DialPresentation {
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?) =
        context.getString(text, value(input)?.toInt())
}

private class TimeOfDayPresentation(
    override val content: DialContent,
    private val text: Int,
    private val minuteOfDay: (DialInput) -> Int?,
) : DialPresentation {
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?): String {
        val minute = minuteOfDay(input) ?: return ""
        return context.getString(text, "%02d:%02d".format(minute / 60, minute % 60))
    }
}

private object MoonPhasePresentation : DialPresentation {
    override val content = DialContent.MOON_PHASE
    private val names = listOf(
        R.string.dial_moon_new,
        R.string.dial_moon_waxing_crescent,
        R.string.dial_moon_first_quarter,
        R.string.dial_moon_waxing_gibbous,
        R.string.dial_moon_full,
        R.string.dial_moon_waning_gibbous,
        R.string.dial_moon_last_quarter,
        R.string.dial_moon_waning_crescent,
    )
    override fun preview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?): String {
        val percent = input.moonPercent ?: return ""
        return context.getString(
            R.string.dial_moon_preview,
            context.getString(names[moonPhaseIndex(percent)]),
            percent.toInt(),
        )
    }
}

private val presentations = listOf(
    TimePresentation,
    StepsPresentation,
    DatePresentation,
    DayOfWeekPresentation,
    DateWeekdayPresentation,
    UvIndexPresentation,
    PhoneBatteryPresentation,
    WorldTimePresentation,
    SunPresentation,
    RainPresentation,
    TemperaturePresentation,
    PercentPresentation(DialContent.DAY_PROGRESS, R.string.dial_day_progress_preview) { it.dayPercent },
    PercentPresentation(DialContent.YEAR_PROGRESS, R.string.dial_year_progress_preview) { it.yearPercent },
    MoonPhasePresentation,
    PercentPresentation(DialContent.HUMIDITY, R.string.dial_humidity_preview) { it.humidityPercent },
    PercentPresentation(DialContent.WIND, R.string.dial_wind_preview) { it.windKmh },
    PercentPresentation(DialContent.AIR_QUALITY, R.string.dial_air_quality_preview) { it.airQualityIndex },
    TimeOfDayPresentation(DialContent.NEXT_ALARM, R.string.dial_next_alarm_preview) { it.alarmMinuteOfDay },
    TimeOfDayPresentation(DialContent.NEXT_EVENT, R.string.dial_next_event_preview) { it.eventMinuteOfDay },
).associateBy { it.content }

internal fun dialPreview(context: Context, settings: DialSettings, input: DialInput, sunrise: Boolean?): String =
    // Content without a text of its own (a Home Assistant sensor) shows none.
    presentations[settings.content]?.preview(context, settings, input, sunrise).orEmpty()
