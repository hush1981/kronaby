package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.RainDialFeature
import io.github.jonassjoh.kronaby.core.dial.RainPeriod
import io.github.jonassjoh.kronaby.core.dial.SunDialFeature
import io.github.jonassjoh.kronaby.core.dial.SunEvent
import io.github.jonassjoh.kronaby.core.dial.TemperatureDialFeature
import io.github.jonassjoh.kronaby.core.dial.TemperatureScale
import io.github.jonassjoh.kronaby.core.dial.TemperatureUnit
import io.github.jonassjoh.kronaby.core.dial.UvDialScale
import io.github.jonassjoh.kronaby.core.dial.WeatherHour
import io.github.jonassjoh.kronaby.core.dial.WeatherSnapshot
import io.github.jonassjoh.kronaby.core.dial.forecastHours
import io.github.jonassjoh.kronaby.core.dial.forwardTimeDifference
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DialFeatureTest {
    @Test
    fun precedingHourProbabilityIsShiftedToItsActualIntervalAndLastMissingBucketStaysUnknown() {
        val hours =
            forecastHours(
                listOf(0, 3600, 7200),
                listOf(10.0, 11.0, 12.0),
                listOf(null, null, null),
                listOf(99.0, 20.0, 30.0),
            )
        assertEquals(listOf(20.0, 30.0, null), hours.map { it.rain })
        assertEquals(listOf(10.0, 11.0, 12.0), hours.map { it.temperature })
        assertFailsWith<IllegalArgumentException> {
            forecastHours(listOf(0, 7200), listOf(null, null), listOf(null, null), listOf(null, null))
        }
    }

    @Test
    fun temperatureUsesOfficialMinuteAndPrintedScalesAndHandlesNegativeValues() {
        val feature = TemperatureDialFeature()
        val input = DialInput(temperatureCelsius = -10.0, apparentCelsius = -20.0)
        assertEquals(HandAngles(300, 300), feature.render(DialSettings(), input))
        assertEquals(HandAngles(240, 240), feature.render(DialSettings(feelsLike = true), input))
        assertEquals(HandAngles(330, 330), feature.render(DialSettings(scale = TemperatureScale.HUNDRED), input))
        assertEquals(
            HandAngles(192, 192),
            feature.render(DialSettings(unit = TemperatureUnit.FAHRENHEIT), DialInput(temperatureCelsius = 0.0)),
        )
        assertNull(feature.render(DialSettings(), DialInput()))
        assertNull(feature.render(DialSettings(), DialInput(temperatureCelsius = Double.NaN)))
    }

    @Test
    fun rainUsesTwoPercentPerMinuteAndDoesNotInventMissingValues() {
        val feature = RainDialFeature()
        for ((percent, degrees) in listOf(0.0 to 0, 2.0 to 6, 50.0 to 150, 100.0 to 300)) {
            assertEquals(HandAngles(degrees, degrees), feature.render(DialSettings(), DialInput(rainPercent = percent)))
        }
        assertNull(feature.render(DialSettings(), DialInput(rainPercent = 101.0)))
        assertNull(feature.render(DialSettings(), DialInput()))
    }

    @Test
    fun forecastUsesOverlappingHoursAndFutureSolarEventsWithExpiry() {
        val snapshot = WeatherSnapshot(
            4000,
            listOf(
                WeatherHour(0, 10.0, 9.0, 99.0),
                WeatherHour(3600, 11.0, 10.0, 20.0),
                WeatherHour(7200, 12.0, 11.0, 30.0),
                WeatherHour(10800, 13.0, 12.0, 80.0),
            ),
            listOf(SunEvent(3500, true), SunEvent(8000, false), SunEvent(15000, true)),
        )
        assertEquals(11.0, snapshot.hour(4000)?.temperature)
        assertEquals(30.0, snapshot.rain(4000, 14000, RainPeriod.NEXT_HOUR))
        assertEquals(80.0, snapshot.rain(4000, 14000, RainPeriod.REST_OF_DAY))
        assertEquals(30.0, snapshot.rain(4000, 10800, RainPeriod.REST_OF_DAY))
        assertEquals(SunEvent(8000, false), snapshot.nextSun(4000))
        assertNull(snapshot.nextSun(15000))
        assertTrue(snapshot.fresh(7599))
        assertFalse(snapshot.fresh(7600))
        assertFalse(snapshot.fresh(3999))
        assertNull(SunDialFeature().render(DialSettings(), DialInput()))
        assertEquals(
            HandAngles(195, 180),
            SunDialFeature().render(DialSettings(), DialInput(sunHour = 18, sunMinute = 30)),
        )
    }

    @Test
    fun capabilityFlagsAndDialCountsMustBeReportedAndValid() {
        assertEquals(DialCapabilities(), DialCapabilities.parse(emptyMap()))
        assertEquals(
            DialCapabilities(
                2,
                true,
                true,
                uvScales = mapOf(0 to UvDialScale.TWELVE, 1 to UvDialScale.TWENTY_FOUR),
                handCounts = listOf(2, 1),
                twentyFourHourDials = setOf(1),
            ),
            DialCapabilities.parse(
                mapOf(
                    21L to listOf(listOf(listOf(720L, 360L), 1L, 0L), listOf(listOf(360L), 2L, 3L)),
                    4L to true,
                    37L to true,
                ),
            ),
        )
        assertEquals(1, DialCapabilities.parse(mapOf(1L to listOf(listOf(720L, 360L)))).faceCount)
        assertFailsWith<IllegalArgumentException> {
            DialCapabilities.parse(mapOf(21L to listOf(listOf(emptyList<Long>(), 0L, 0L))))
        }
        assertFailsWith<IllegalArgumentException> { DialCapabilities.parse(mapOf(4L to 1L)) }
        // Fork: extra face slots are ignored instead of rejecting the whole layout.
        assertEquals(3, DialCapabilities.parse(mapOf(1L to List(4) { listOf(360L) })).faceCount)
    }

    @Test
    fun clockPacketsValidateCalendarAndCapabilityGatedOffset() {
        val fields = listOf(2026, 10, 25, 2, 30, 0, 6)
        WatchProtocol.clockTime(200, fields, false)
        WatchProtocol.clockTime(200, fields + -60, true)
        assertFailsWith<IllegalArgumentException> { WatchProtocol.clockTime(200, fields + -60, false) }
        assertFailsWith<IllegalArgumentException> {
            WatchProtocol.clockTime(200, listOf(2025, 2, 29, 0, 0, 0, 5), false)
        }
        assertFailsWith<IllegalArgumentException> { WatchProtocol.timezone(200, -5, 0) }
        assertEquals(19 to 0, forwardTimeDifference(600, 300))
        assertEquals(5 to 45, forwardTimeDifference(0, 345))
        assertEquals(1 to 30, forwardTimeDifference(23 * 60, 30))
    }
}
