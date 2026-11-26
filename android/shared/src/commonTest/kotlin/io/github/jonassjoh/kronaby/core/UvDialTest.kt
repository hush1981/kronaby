package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.UvDialScale
import io.github.jonassjoh.kronaby.core.dial.UvPeriod
import io.github.jonassjoh.kronaby.core.dial.WeatherDay
import io.github.jonassjoh.kronaby.core.dial.WeatherHour
import io.github.jonassjoh.kronaby.core.dial.WeatherSnapshot
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.dial.forecastDays
import io.github.jonassjoh.kronaby.core.dial.forecastHours
import io.github.jonassjoh.kronaby.core.dial.uvDialScale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UvDialTest {
    @Test
    fun hourlyUvMeanIsShiftedToTheIntervalItDescribesAndMissingStaysUnknown() {
        val times = listOf(0L, 3600L, 7200L)
        val empty = List<Double?>(3) { null }
        val hours = forecastHours(times, empty, empty, empty, listOf(9.0, 2.5, 4.0))
        assertEquals(listOf(2.5, 4.0, null), hours.map { it.uvIndex })
        assertEquals(listOf(null, null, null), forecastHours(times, empty, empty, empty).map { it.uvIndex })
        assertEquals(
            listOf(null, null, null),
            forecastHours(times, empty, empty, empty, listOf(0.0, -1.0, Double.NaN)).map { it.uvIndex },
        )
        assertFailsWith<IllegalArgumentException> { forecastHours(times, empty, empty, empty, listOf(1.0)) }
    }

    @Test
    fun dailyUvUsesProviderDateAndRejectsInvalidOrIncompleteArrays() {
        for (offset in listOf(-8 * 3600, 3600, 2 * 3600, 5 * 3600 + 45 * 60)) {
            val times = listOf(10L * 86400 - offset, 11L * 86400 - offset)
            assertEquals(
                listOf(WeatherDay(10, 0.0), WeatherDay(11, 7.5)),
                forecastDays(times, listOf(0.0, 7.5), offset),
            )
        }
        assertEquals(
            listOf(WeatherDay(10, null), WeatherDay(11, null), WeatherDay(12, null)),
            forecastDays(listOf(864000L, 950400L, 1036800L), listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY), 0),
        )
        assertFailsWith<IllegalArgumentException> { forecastDays(listOf(864000L), emptyList(), 0) }
        assertFailsWith<IllegalArgumentException> { forecastDays(listOf(864001L), listOf(1.0), 0) }
        assertFailsWith<IllegalArgumentException> { forecastDays(listOf(864000L, 864000L), listOf(1.0, 2.0), 0) }
        assertFailsWith<IllegalArgumentException> { forecastDays(listOf(864000L), listOf(1.0), 19 * 3600) }
    }

    @Test
    fun dailyPeakUsesWholeCityDayIncludingPastPeakAndNeverSubstitutesAnHourlyValue() {
        val snapshot = WeatherSnapshot(
            fetchedAt = 864000L,
            hours = listOf(WeatherHour(864000L, null, null, null, 1.5)),
            sunEvents = emptyList(),
            days = listOf(WeatherDay(10, 8.0), WeatherDay(11, 2.0)),
        )
        assertEquals(1.5, snapshot.uv(864100L, 10, UvPeriod.CURRENT_HOUR))
        assertEquals(8.0, snapshot.uv(864100L, 10, UvPeriod.DAILY_MAXIMUM))
        // The caller supplies the selected city's calendar date, independent of the phone's date.
        assertEquals(2.0, snapshot.uv(864100L, 11, UvPeriod.DAILY_MAXIMUM))
        assertNull(snapshot.uv(864100L, 12, UvPeriod.DAILY_MAXIMUM))
        assertNull(snapshot.copy(days = emptyList()).uv(864100L, 10, UvPeriod.DAILY_MAXIMUM))
        assertEquals(8.0, snapshot.copy(hours = emptyList()).uv(864100L, 10, UvPeriod.DAILY_MAXIMUM))
        assertNull(snapshot.uv(867600L, 10, UvPeriod.DAILY_MAXIMUM))
        assertNull(snapshot.uv(863999L, 10, UvPeriod.DAILY_MAXIMUM))
        assertEquals(
            0.0,
            snapshot.copy(days = listOf(WeatherDay(10, 0.0))).uv(864100L, 10, UvPeriod.DAILY_MAXIMUM),
        )
        assertNull(
            snapshot.copy(days = listOf(WeatherDay(10, 8.0), WeatherDay(10, 9.0)))
                .uv(864100L, 10, UvPeriod.DAILY_MAXIMUM),
        )
    }

    @Test
    fun officialScalesTruncateFractionalAnglesAndCapWithoutWrapping() {
        val feature = dialFeature(DialContent.UV_INDEX)
        assertTrue(feature.usesWeather)
        val settings = DialSettings(content = DialContent.UV_INDEX)
        fun render(value: Double?, scale: UvDialScale?) =
            feature.render(settings, DialInput(uvIndex = value, uvScale = scale))
        assertEquals(HandAngles(0, 0), render(0.0, UvDialScale.TWELVE))
        assertEquals(HandAngles(75, 75), render(2.5, UvDialScale.TWELVE))
        assertEquals(HandAngles(330, 330), render(20.0, UvDialScale.TWELVE))
        assertEquals(HandAngles(345, 345), render(100.0, UvDialScale.TWENTY_FOUR))
        assertEquals(HandAngles(348, 348), render(100.0, UvDialScale.THIRTY_ONE))
        assertEquals(HandAngles(16, 16), render(1.1, UvDialScale.TWENTY_FOUR))
        assertNull(render(null, UvDialScale.TWELVE))
        assertNull(render(1.0, null))
        listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { assertNull(render(it, UvDialScale.TWELVE)) }
    }

    @Test
    fun reportedScaleOrderAndLegacyFallbackMatchOfficialSelection() {
        fun caps(mask: Long) = DialCapabilities.parse(
            mapOf(21L to listOf(listOf(listOf(720L, 360L), 0L, 0L), listOf(listOf(360L), mask, 0L))),
        )
        assertEquals(UvDialScale.TWELVE, uvDialScale(caps(0), 0))
        assertNull(uvDialScale(caps(8), 1))
        assertEquals(UvDialScale.TWELVE, uvDialScale(caps(1), 1))
        assertEquals(UvDialScale.TWENTY_FOUR, uvDialScale(caps(6), 1))
        assertEquals(UvDialScale.TWELVE, uvDialScale(caps(4), 1))
        assertEquals(UvDialScale.THIRTY_ONE, uvDialScale(caps(16), 1))
        assertNull(uvDialScale(caps(32), 1))
        assertNull(uvDialScale(caps(16), -1))
        assertNull(uvDialScale(caps(16), 2))
        assertNull(uvDialScale(DialCapabilities(), 0))
        val legacy = DialCapabilities.parse(mapOf(1L to listOf(listOf(720L, 360L), listOf(360L))))
        assertEquals(UvDialScale.TWELVE, uvDialScale(legacy, 1))
    }
}
