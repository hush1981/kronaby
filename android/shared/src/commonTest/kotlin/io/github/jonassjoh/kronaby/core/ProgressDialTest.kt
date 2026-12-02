package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialRequirement
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.WeatherSnapshot
import io.github.jonassjoh.kronaby.core.dial.dayProgressPercent
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.dial.forecastHours
import io.github.jonassjoh.kronaby.core.dial.moonCyclePercent
import io.github.jonassjoh.kronaby.core.dial.moonPhaseIndex
import io.github.jonassjoh.kronaby.core.dial.returnToContent
import io.github.jonassjoh.kronaby.core.dial.yearProgressPercent
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressDialTest {
    @Test
    fun dayAndYearProgressRunFromZeroToAHundred() {
        assertEquals(0.0, dayProgressPercent(0))
        assertEquals(50.0, dayProgressPercent(12 * 60))
        assertEquals(0.0, yearProgressPercent(1, 365, 0))
        assertEquals(50.0, yearProgressPercent(184, 366, 0))
        assertTrue(yearProgressPercent(365, 365, 23 * 60 + 59) in 99.9..100.0)
    }

    @Test
    fun moonCycleMatchesKnownPhases() {
        // The reference new moon, then the full moon of 2026-11-24 14:53 UTC and the last quarter of 2026-12-01.
        assertEquals(0.0, moonCyclePercent(947_182_440))
        assertTrue(abs(moonCyclePercent(1_795_531_980) - 50) < 2)
        assertTrue(abs(moonCyclePercent(1_796_105_340) - 75) < 3)
        assertEquals(listOf(0, 0, 2, 4, 6, 7, 0), listOf(0.0, 6.0, 25.0, 50.0, 75.0, 90.0, 99.0).map(::moonPhaseIndex))
    }

    @Test
    fun percentagesUseThePrintedHundredScaleAndUnknownValuesAreNotShown() {
        val settings = DialSettings(content = DialContent.DAY_PROGRESS)
        val day = dialFeature(DialContent.DAY_PROGRESS)
        assertEquals(DialRequirement.PERCENT, day.requirement)
        assertEquals(HandAngles(150, 150), day.render(settings, DialInput(dayPercent = 50.0)))
        assertEquals(HandAngles(300, 300), day.render(settings, DialInput(dayPercent = 100.0)))
        assertNull(day.render(settings, DialInput()))
        assertNull(day.render(settings, DialInput(dayPercent = 101.0)))
        assertEquals(
            HandAngles(75, 75),
            dialFeature(DialContent.YEAR_PROGRESS).render(settings, DialInput(yearPercent = 25.0)),
        )
        assertEquals(
            HandAngles(216, 216),
            dialFeature(DialContent.MOON_PHASE).render(settings, DialInput(moonPercent = 72.3)),
        )
        // Worked out on the phone, so nothing for a face the phone no longer updates.
        assertFalse(returnToContent(DialContent.MOON_PHASE))
    }

    @Test
    fun openEndedValuesStopAtTheEndOfTheScale() {
        val settings = DialSettings()
        assertEquals(
            HandAngles(300, 300),
            dialFeature(DialContent.WIND).render(settings, DialInput(windKmh = 140.0)),
        )
        assertEquals(
            HandAngles(135, 135),
            dialFeature(DialContent.AIR_QUALITY).render(settings, DialInput(airQualityIndex = 45.0)),
        )
        assertNull(dialFeature(DialContent.HUMIDITY).render(settings, DialInput(humidityPercent = 140.0)))
        assertTrue(dialFeature(DialContent.HUMIDITY).usesWeather)
        assertFalse(dialFeature(DialContent.MOON_PHASE).usesWeather)
    }

    @Test
    fun aTimeOfDayIsShownAsClockHandsOrAsOneTurnPerDay() {
        val alarm = dialFeature(DialContent.NEXT_ALARM)
        val input = DialInput(alarmMinuteOfDay = 6 * 60 + 30)
        assertEquals(HandAngles(195, 180), alarm.render(DialSettings(), input))
        assertEquals(HandAngles(97, 97), alarm.render(DialSettings(twentyFourHour = true), input))
        assertNull(alarm.render(DialSettings(), DialInput()))
        assertNull(dialFeature(DialContent.NEXT_EVENT).render(DialSettings(), input))
    }

    @Test
    fun airQualityBelongsToItsHourAndExpiresWithTheForecast() {
        val hours = forecastHours(listOf(0, 3600), listOf(null, null), listOf(null, null), listOf(null, null))
        val snapshot = WeatherSnapshot(3500, hours, emptyList(), airQuality = mapOf(0L to 30.0, 3600L to 55.0))
        assertEquals(30.0, snapshot.airQuality(3550))
        assertEquals(55.0, snapshot.airQuality(3600))
        // An hour without a value, and a forecast that is too old.
        assertNull(WeatherSnapshot(3500, hours, emptyList(), airQuality = mapOf(0L to 30.0)).airQuality(3700))
        assertNull(snapshot.airQuality(3500 + WeatherSnapshot.MAX_AGE_SECONDS))
    }
}
