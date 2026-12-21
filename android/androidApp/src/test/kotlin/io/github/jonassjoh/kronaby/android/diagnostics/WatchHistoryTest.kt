package io.github.jonassjoh.kronaby.android.diagnostics

import io.github.jonassjoh.kronaby.android.persistence.TestPreferences
import io.github.jonassjoh.kronaby.core.protocol.BatteryLevel
import io.github.jonassjoh.kronaby.core.protocol.WatchBattery
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class WatchHistoryTest {
    private val zone = ZoneOffset.UTC
    private val day = 86_400_000L

    @Test
    fun onlyNewBatteryReadingsAreKeptAndAFreshBatterySetsItsDay() {
        var history = BatteryHistory()
        assertSame(history, history.with(WatchBattery(), 1))
        history = history.with(WatchBattery(level = BatteryLevel.NORMAL), 10)
        // The watch reports its level again on every connection.
        assertSame(history, history.with(WatchBattery(level = BatteryLevel.NORMAL), 20))
        assertNull(history.replacedAtMillis)
        history = history.with(WatchBattery(level = BatteryLevel.LOW), 30)
        history = history.with(WatchBattery(level = BatteryLevel.CRITICAL), 40)
        assertNull(history.replacedAtMillis)
        history = history.with(WatchBattery(level = BatteryLevel.NORMAL), 5 * day)
        assertEquals(5 * day, history.replacedAtMillis)
        assertEquals(listOf(10L, 30L, 40L, 5 * day), history.samples.map { it.atMillis })
        assertEquals(0, history.daysSinceReplaced(5 * day + 1, zone))
        assertEquals(3, history.daysSinceReplaced(8 * day, zone))
        assertNull(history.daysSinceReplaced(day, zone))
        assertNull(BatteryHistory().daysSinceReplaced(day, zone))
    }

    @Test
    fun aChargedWatchIsNotTakenForAFreshBatteryAndPercentagesMoveInSteps() {
        var history = BatteryHistory().with(WatchBattery(percent = 10, charging = false, level = BatteryLevel.LOW), 1)
        history = history.with(WatchBattery(percent = 12, charging = true, level = BatteryLevel.LOW), 2)
        assertEquals(1, history.samples.size)
        history = history.with(WatchBattery(percent = 60, charging = true, level = BatteryLevel.NORMAL), 3)
        assertEquals(listOf(10, 60), history.samples.map { it.percent })
        assertNull(history.replacedAtMillis)
    }

    @Test
    fun batteryHistoryIsBoundedAndSurvivesStorage() {
        var history = BatteryHistory()
        repeat(BatteryHistory.SAMPLE_LIMIT + 5) { index ->
            val level = if (index % 2 == 0) BatteryLevel.LOW else BatteryLevel.CRITICAL
            history = history.with(WatchBattery(level = level), index.toLong())
        }
        assertEquals(BatteryHistory.SAMPLE_LIMIT, history.samples.size)
        assertEquals(5L, history.samples.first().atMillis)

        val store = WatchHistoryStore(TestPreferences().instance)
        val saved = BatteryHistory(
            listOf(BatterySample(1, BatteryLevel.LOW, null), BatterySample(2, null, 40)),
            replacedAtMillis = 99,
        )
        store.saveBattery("AA:BB:CC:DD:EE:FF", saved)
        assertEquals(saved, store.battery("aa:bb:cc:dd:ee:ff"))
        assertEquals(BatteryHistory(), store.battery("11:22:33:44:55:66"))
        assertEquals(BatteryHistory(), BatteryHistory.decode("x,LOW,\n1,,\n\n2,NOPE,101", 0))
    }

    @Test
    fun lossesAreCountedPerDayWithTheirMostCommonStatus() {
        var links = LinkHistory()
        listOf(
            LinkEvent(1 * day + 10, ready = true),
            LinkEvent(1 * day + 20, ready = false, status = 8),
            LinkEvent(2 * day + 10, ready = true),
            LinkEvent(2 * day + 20, ready = false, status = 147),
            LinkEvent(2 * day + 30, ready = true),
            LinkEvent(2 * day + 40, ready = false, status = 147),
            LinkEvent(2 * day + 50, ready = false, status = 8),
        ).forEach { links = links.with(it) }
        val now = 2 * day + 60
        val days = links.days(now, zone)
        assertEquals(LinkHistory.SHOWN_DAYS, days.size)
        assertEquals(LinkDay(LocalDate.ofEpochDay(2), losses = 3, connections = 2), days[0])
        assertEquals(LinkDay(LocalDate.ofEpochDay(1), losses = 1, connections = 1), days[1])
        assertEquals(LinkDay(LocalDate.ofEpochDay(0), losses = 0, connections = 0), days[2])
        // Equally often: the lower status, so the answer does not change from one look to the next.
        assertEquals(8 to 2, links.commonStatus(now, zone))
        assertEquals(147 to 2, links.commonStatus(now, zone, days = 1))
        assertNull(LinkHistory().commonStatus(now, zone))
    }

    @Test
    fun oldConnectionEventsAreDroppedAndTheRestSurvivesStorage() {
        var links = LinkHistory().with(LinkEvent(0, ready = true)).with(LinkEvent(day, ready = false, status = 19))
        links = links.with(LinkEvent(LinkHistory.KEEP_DAYS * day, ready = true))
        assertEquals(listOf(day, LinkHistory.KEEP_DAYS * day), links.events.map { it.atMillis })

        val store = WatchHistoryStore(TestPreferences().instance)
        store.saveLinks("AA:BB:CC:DD:EE:FF", links)
        assertEquals(links, store.links("AA:BB:CC:DD:EE:FF"))
        assertNull(store.lastSeen("AA:BB:CC:DD:EE:FF"))
        store.saveLastSeen("AA:BB:CC:DD:EE:FF", 42)
        assertEquals(42, store.lastSeen("AA:BB:CC:DD:EE:FF"))
        assertEquals(LinkHistory(), LinkHistory.decode("a,1,\n5,1\n"))
    }
}
