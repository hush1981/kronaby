package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.dial.DialSettings
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class DialClockTest {
    @Test
    fun stockholmDstFallbackRecomputesOffsetEvenWhenLocalTimeRepeats() {
        val zone = ZoneId.of("Europe/Stockholm")
        assertEquals(
            listOf(2026, 10, 25, 2, 30, 0, 6, -120),
            DialClock.fields(Instant.parse("2026-10-25T00:30:00Z"), zone, true),
        )
        assertEquals(
            listOf(2026, 10, 25, 2, 30, 0, 6, -60),
            DialClock.fields(Instant.parse("2026-10-25T01:30:00Z"), zone, true),
        )
    }

    @Test
    fun springForwardAndQuarterHourZonesUsePlatformRulesAndCorrectOffsetSign() {
        assertEquals(
            listOf(2026, 3, 29, 3, 30, 0, 6, -120),
            DialClock.fields(Instant.parse("2026-03-29T01:30:00Z"), ZoneId.of("Europe/Stockholm"), true),
        )
        assertEquals(
            listOf(2026, 1, 1, 5, 45, 0, 3, -345),
            DialClock.fields(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("Asia/Kathmandu"), true),
        )
        assertEquals(7, DialClock.fields(Instant.EPOCH, ZoneId.of("UTC"), false).size)
    }

    @Test
    fun homeTimeKeepsStoredHomeWhilePhoneTravelsAndReturnsToChosenWorldZoneAtHome() {
        val settings = DialSettings(zone = "Asia/Tokyo", homeTime = true, homeZone = "Europe/Stockholm")
        assertEquals(ZoneId.of("Europe/Stockholm"), DialClock.worldZone(settings, ZoneId.of("America/New_York")))
        assertEquals(ZoneId.of("Asia/Tokyo"), DialClock.worldZone(settings, ZoneId.of("Europe/Stockholm")))
        assertEquals(ZoneId.of("Asia/Tokyo"), DialClock.worldZone(settings.copy(homeTime = false), ZoneId.of("UTC")))
    }

    @Test
    fun settingsRoundTripRetainsHomeAndRejectsCorruptZones() {
        val settings =
            DialSettings(zone = "Asia/Kathmandu", homeTime = true, homeZone = "Europe/Stockholm", feelsLike = true)
        assertEquals(settings, DialSettingsCodec.decode(DialSettingsCodec.encode(settings)))
        assertEquals(null, DialSettingsCodec.decode("WORLD_TIME|Invalid/Zone|true|UTC|false|CELSIUS|MINUTES|NEXT_HOUR"))
    }
}
