package io.github.jonassjoh.kronaby.android.dial

import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class DialClockTest {
    @Test
    fun aChosenZoneCountsOnlyWhereThisAppSetsTheClock() {
        val phone = ZoneId.of("Europe/Stockholm")
        val tokyo = ZoneId.of("Asia/Tokyo")
        val chosen = DialConfiguration(followPhone = false, timeZone = "Asia/Tokyo")
        assertEquals(tokyo, DialClock.watchZone(chosen.copy(mode = WatchFaceMode.MANAGED), phone))
        assertEquals(phone, DialClock.watchZone(chosen.copy(mode = WatchFaceMode.MANAGED, followPhone = true), phone))
        val restore = chosen.copy(mode = WatchFaceMode.RESTORE_ONLY)
        assertEquals(tokyo, DialClock.watchZone(restore.copy(restoreSetsTime = true), phone))
        // The zone choice is hidden then but still saved; another app keeps the clock on phone time.
        assertEquals(phone, DialClock.watchZone(restore.copy(restoreSetsTime = false), phone))
        assertEquals(phone, DialClock.watchZone(chosen.copy(mode = WatchFaceMode.OFF), phone))
    }

    @Test
    fun theWeekdayIsCountedFromTheLocalesFirstDayOfTheWeek() {
        // 2026-12-17 is a Thursday.
        val date = LocalDate.of(2026, 12, 17)
        assertEquals(17 to 4, DialClock.dateAndWeekday(date, Locale.forLanguageTag("sv-SE")))
        assertEquals(17 to 5, DialClock.dateAndWeekday(date, Locale.forLanguageTag("en-US")))
        // English with a region that starts the week on Monday.
        assertEquals(17 to 4, DialClock.dateAndWeekday(date, Locale.forLanguageTag("en-SE")))
        assertEquals(20 to 7, DialClock.dateAndWeekday(LocalDate.of(2026, 12, 20), Locale.forLanguageTag("sv-SE")))
        assertEquals(20 to 1, DialClock.dateAndWeekday(LocalDate.of(2026, 12, 20), Locale.forLanguageTag("en-US")))
    }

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
