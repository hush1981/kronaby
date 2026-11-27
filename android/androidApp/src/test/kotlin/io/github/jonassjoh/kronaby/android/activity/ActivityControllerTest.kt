package io.github.jonassjoh.kronaby.android.activity

import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferenceWriter
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.activity.StepsProtocol
import io.github.jonassjoh.kronaby.core.connection.WatchQueryClient
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityControllerTest {
    private class Preferences : ModulePreferences {
        val values = mutableMapOf<String, Any>()
        var fail = false
        override fun boolean(key: String, default: Boolean) = values[key] as? Boolean ?: default
        override fun integer(key: String, default: Int) = values[key] as? Int ?: default
        override fun string(key: String, default: String) = values[key] as? String ?: default
        override fun edit(durable: Boolean, write: ModuleConfiguration) {
            assertTrue(durable)
            if (fail) error("Storage failed")
            val pending = mutableMapOf<String, Any>()
            write.writeTo(object : ModulePreferenceWriter {
                override fun boolean(key: String, value: Boolean) {
                    pending[key] = value
                }
                override fun integer(key: String, value: Int) {
                    pending[key] = value
                }
                override fun string(key: String, value: String) {
                    pending[key] = value
                }
            })
            values.putAll(pending)
        }
    }

    private class Watch : WatchQueryClient {
        val commands = mutableSetOf(WatchCommand.STEPS_DAY, WatchCommand.STEPS_TARGET)
        val packets = mutableListOf<ByteArray>()
        var response = MessagePack.encode(mapOf(345 to listOf(1234, 27)))
        var gate: CompletableDeferred<Unit>? = null
        var fail = false
        var responseForOffset: ((Int) -> ByteArray)? = null
        override fun hasCommand(command: WatchCommand) = command in commands
        override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
            val wait = gate
            withContext(NonCancellable) { wait?.await() }
            if (fail) error("Transport failed")
            packets += encode(612)
        }
        override suspend fun <T> query(
            command: WatchCommand,
            encode: (Int) -> ByteArray,
            decode: (Int, ByteArray) -> T,
        ): T {
            packets += encode(345)
            val wait = gate
            withContext(NonCancellable) { wait?.await() }
            if (fail) error("Transport failed")
            val offset = (MessagePack.decode(encode(345)) as List<*>)[1] as Long
            return decode(345, responseForOffset?.invoke(offset.toInt()) ?: response)
        }
    }

    private class Fixture(scope: TestScope) {
        val store = Preferences()
        val watch = Watch()
        var time = ZonedDateTime.parse("2026-10-27T12:00:00+01:00[Europe/Stockholm]")
        var eligible = true
        var failures = 0
        val controller = ActivityController(scope, { eligible }, { time }, { failures++ })
        init {
            // Most tests drive reads by hand; automatic collection is covered explicitly below.
            ActivityPreferences(store).saveAutomaticCollection(false)
            // Off by default (the official app usually manages it); these tests cover the opted-in behaviour.
            ActivityPreferences(store).saveManaged(true)
            controller.load(store, "first")
            controller.bind(watch)
            controller.ready()
        }
    }

    @Test
    fun connectionAndOpeningNeverSendOrClearStepsAndGoalNeedsExplicitSave() = runTest {
        val f = Fixture(this)
        advanceUntilIdle()
        assertTrue(f.watch.packets.isEmpty())
        assertNull(f.controller.state.value.goal)
        assertFalse(f.controller.saveGoal(1001))
        assertEquals(R.string.activity_invalid_goal, f.controller.state.value.message)
        f.watch.gate = CompletableDeferred()
        assertTrue(f.controller.saveGoal(12000))
        runCurrent()
        assertNull(ActivityPreferences(f.store).goal())
        assertFalse(f.controller.refresh())
        f.watch.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(12000, ActivityPreferences(f.store).goal())
        assertEquals(mapOf(612L to 12000L), MessagePack.decode(f.watch.packets.single()))
        f.controller.bind(f.watch)
        f.controller.ready()
        advanceUntilIdle()
        assertEquals(1, f.watch.packets.size)
    }

    @Test
    fun refreshStoresDatedPerWatchSnapshotAndSameDayReplacesRatherThanAdds() = runTest {
        val f = Fixture(this)
        f.store.values["unrelated"] = "keep"
        assertTrue(f.controller.refresh())
        advanceUntilIdle()
        val first = f.controller.state.value.observations.single()
        assertEquals(StepSnapshot(LocalDate.of(2026, 10, 27), 1234, f.time.toInstant(), f.time.zone.id), first)
        f.watch.response = MessagePack.encode(mapOf(345 to listOf(1200, 10, 20, 27)))
        f.controller.refresh()
        advanceUntilIdle()
        assertEquals(1200, f.controller.state.value.observations.single().count)
        assertEquals("keep", f.store.values["unrelated"])
        assertEquals(f.controller.state.value.observations, ActivityPreferences(f.store).observations())
        f.controller.load(Preferences(), "second")
        assertTrue(f.controller.state.value.observations.isEmpty())
        f.controller.load(f.store, "first")
        assertEquals(1200, f.controller.state.value.observations.single().count)
    }

    @Test
    fun malformedOrMismatchedDayNeverOverwritesReadingsAndDoesNotRetryOrDisconnect() = runTest {
        val f = Fixture(this)
        f.controller.refresh()
        advanceUntilIdle()
        val saved = f.controller.state.value.observations
        f.watch.response = MessagePack.encode(mapOf(345 to listOf(999, 26)))
        f.controller.refresh()
        advanceUntilIdle()
        assertEquals(R.string.activity_date_mismatch, f.controller.state.value.message)
        f.watch.response = MessagePack.encode(mapOf(345 to listOf(999, 0)))
        f.controller.refresh()
        advanceUntilIdle()
        assertEquals(R.string.activity_invalid_response, f.controller.state.value.message)
        assertEquals(saved, f.controller.state.value.observations)
        assertEquals(3, f.watch.packets.size)
        assertEquals(0, f.failures)
    }

    @Test
    fun midnightAndTimezoneChangesDuringReadAreRejected() = runTest {
        val f = Fixture(this)
        for (time in listOf(f.time.plusDays(1), f.time.withZoneSameInstant(java.time.ZoneId.of("UTC")))) {
            f.time = ZonedDateTime.parse("2026-10-27T12:00:00+01:00[Europe/Stockholm]")
            f.watch.gate = CompletableDeferred()
            f.controller.refresh()
            runCurrent()
            f.time = time
            f.watch.gate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(R.string.activity_date_mismatch, f.controller.state.value.message)
            assertTrue(f.controller.state.value.observations.isEmpty())
        }
    }

    @Test
    fun unsupportedDisplayMissingCommandAndBusyStatesDoNotWrite() = runTest {
        val f = Fixture(this)
        f.eligible = false
        assertFalse(f.controller.refresh())
        assertFalse(f.controller.saveGoal(10000))
        f.eligible = true
        f.watch.commands += WatchCommand.SHOW_VIEW
        f.controller.ready()
        assertFalse(f.controller.state.value.canRead)
        assertFalse(f.controller.refresh())
        assertFalse(f.controller.saveGoal(10000))
        f.watch.commands.clear()
        f.controller.ready()
        assertFalse(f.controller.refresh())
        assertTrue(f.watch.packets.isEmpty())
    }

    @Test
    fun disconnectAndWatchSwitchRejectStaleResultsAndOldCleanupCannotUnlockNewRead() = runTest {
        val f = Fixture(this)
        val oldGate = CompletableDeferred<Unit>()
        f.watch.gate = oldGate
        f.controller.refresh()
        runCurrent()
        val next = Watch().apply { gate = CompletableDeferred() }
        f.controller.bind(next)
        f.controller.ready()
        f.controller.refresh()
        runCurrent()
        oldGate.complete(Unit)
        runCurrent()
        assertTrue(f.controller.working)
        assertTrue(f.controller.state.value.observations.isEmpty())
        f.controller.load(Preferences(), "second")
        next.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(f.controller.state.value.observations.isEmpty())
        assertTrue(ActivityPreferences(f.store).observations().isEmpty())
        assertFalse(f.controller.working)
    }

    @Test
    fun transportFailureDisconnectsOnceButStorageFailureDoesNotDisconnectOrClaimSavedGoal() = runTest {
        val f = Fixture(this)
        f.watch.fail = true
        f.controller.refresh()
        advanceUntilIdle()
        assertEquals(1, f.failures)
        assertEquals(1, f.watch.packets.size)
        f.watch.fail = false
        f.store.fail = true
        f.controller.saveGoal(12000)
        advanceUntilIdle()
        assertEquals(1, f.failures)
        assertEquals(R.string.activity_storage_failed, f.controller.state.value.message)
        assertNull(f.controller.state.value.goal)
        f.controller.refresh()
        advanceUntilIdle()
        assertTrue(f.controller.state.value.observations.isEmpty())
        assertEquals(1, f.failures)
    }

    @Test
    fun automaticCollectionIsOnByDefaultAndCanBeTurnedOff() {
        assertTrue(ActivityPreferences(Preferences()).automaticCollection())
        val store = Preferences()
        ActivityPreferences(store).saveAutomaticCollection(false)
        assertFalse(ActivityPreferences(store).automaticCollection())
    }

    @Test
    fun automaticCollectionPeriodicallyReadsWithoutWritingGoals() = runTest {
        val f = Fixture(this)
        assertFalse(f.controller.state.value.automaticCollection)
        assertTrue(f.controller.setAutomaticCollection(true))
        assertTrue(ActivityPreferences(f.store).automaticCollection())
        advanceTimeBy(ActivityController.INITIAL_COLLECTION_DELAY_MILLIS)
        runCurrent()
        assertEquals(listOf(345L, 0L), MessagePack.decode(f.watch.packets.single()))
        assertEquals(1234, f.controller.state.value.observations.single().count)
        assertNull(f.controller.state.value.goal)
        advanceTimeBy(ActivityController.COLLECTION_INTERVAL_MILLIS - 1)
        runCurrent()
        assertEquals(1, f.watch.packets.size)
        f.watch.response = MessagePack.encode(mapOf(345 to listOf(1500, 27)))
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, f.watch.packets.size)
        assertEquals(1500, f.controller.state.value.observations.single().count)
        f.controller.disconnected()
        advanceUntilIdle()
        assertEquals(2, f.watch.packets.size)
        f.controller.bind(f.watch)
        f.controller.ready()
        advanceTimeBy(ActivityController.INITIAL_COLLECTION_DELAY_MILLIS)
        runCurrent()
        assertEquals(3, f.watch.packets.size)
        f.controller.setAutomaticCollection(false)
        advanceUntilIdle()
    }

    @Test
    fun collectionDefersWhileBusyAndManualReadsRemainAvailableWhenDisabled() = runTest {
        val f = Fixture(this)
        f.eligible = false
        f.controller.setAutomaticCollection(true)
        advanceTimeBy(ActivityController.INITIAL_COLLECTION_DELAY_MILLIS)
        runCurrent()
        assertTrue(f.watch.packets.isEmpty())
        f.eligible = true
        advanceTimeBy(ActivityController.BUSY_CHECK_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(1, f.watch.packets.size)
        f.controller.setAutomaticCollection(false)
        advanceTimeBy(ActivityController.COLLECTION_INTERVAL_MILLIS * 2)
        runCurrent()
        assertEquals(1, f.watch.packets.size)
        assertTrue(f.controller.refresh())
        advanceUntilIdle()
        assertEquals(2, f.watch.packets.size)
    }

    @Test
    fun disablingCollectionRejectsInFlightDataAndKeepsPerWatchPreferences() = runTest {
        val f = Fixture(this)
        f.watch.gate = CompletableDeferred()
        f.controller.setAutomaticCollection(true)
        advanceTimeBy(ActivityController.INITIAL_COLLECTION_DELAY_MILLIS)
        runCurrent()
        assertTrue(f.controller.working)
        f.controller.setAutomaticCollection(false)
        f.watch.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(f.controller.state.value.observations.isEmpty())
        assertFalse(f.controller.working)
        f.controller.load(Preferences(), "second")
        assertTrue(f.controller.state.value.automaticCollection)
        advanceUntilIdle()
        assertEquals(1, f.watch.packets.size)
        f.controller.load(f.store, "first")
        assertFalse(f.controller.state.value.automaticCollection)
    }

    @Test
    fun unmanagedActivityNeverWritesTheGoalOrCollectsAndKeepsChoices() = runTest {
        val f = Fixture(this)
        f.controller.setAutomaticCollection(true)
        assertTrue(f.controller.setManaged(false))
        assertFalse(ActivityPreferences(f.store).managed())
        assertFalse(f.controller.saveGoal(12000))
        advanceTimeBy(ActivityController.COLLECTION_INTERVAL_MILLIS * 2)
        runCurrent()
        assertTrue(f.watch.packets.isEmpty())
        assertTrue(f.controller.state.value.automaticCollection)
        f.controller.load(Preferences(), "second")
        assertFalse(f.controller.state.value.managed, "A new watch starts unmanaged")
        f.controller.load(f.store, "first")
        f.controller.bind(f.watch)
        f.controller.ready()
        assertFalse(f.controller.state.value.managed)
        assertTrue(f.controller.setManaged(true))
        advanceTimeBy(ActivityController.INITIAL_COLLECTION_DELAY_MILLIS)
        runCurrent()
        assertEquals(1, f.watch.packets.size)
        f.controller.setAutomaticCollection(false)
        advanceUntilIdle()
    }

    @Test
    fun automaticErrorsDoNotToastOrRetryImmediatelyAndTransportStopsCollection() = runTest {
        val f = Fixture(this)
        f.watch.response = MessagePack.encode(mapOf(345 to listOf(999, 0)))
        f.controller.setAutomaticCollection(true)
        advanceTimeBy(ActivityController.INITIAL_COLLECTION_DELAY_MILLIS)
        runCurrent()
        assertNull(f.controller.state.value.message)
        assertTrue(f.controller.state.value.observations.isEmpty())
        advanceTimeBy(ActivityController.COLLECTION_INTERVAL_MILLIS - 1)
        runCurrent()
        assertEquals(1, f.watch.packets.size)
        f.watch.fail = true
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, f.failures)
        advanceUntilIdle()
        assertEquals(2, f.watch.packets.size)
        assertNull(f.controller.state.value.message)
        assertFalse(f.controller.working)
    }

    @Test
    fun collectionSettingIsNotClaimedOnStorageFailureAndUnsupportedWatchNeverPolls() = runTest {
        val f = Fixture(this)
        f.store.fail = true
        assertFalse(f.controller.setAutomaticCollection(true))
        assertFalse(f.controller.state.value.automaticCollection)
        assertFalse(ActivityPreferences(f.store).automaticCollection())
        f.store.fail = false
        f.watch.commands += WatchCommand.SHOW_VIEW
        f.controller.ready()
        f.controller.setAutomaticCollection(true)
        advanceUntilIdle()
        assertTrue(f.watch.packets.isEmpty())
    }

    @Test
    fun historyImportReadsOffsetsZeroThroughSevenAndSavesTogetherAcrossYearBoundary() = runTest {
        val f = Fixture(this)
        f.time = ZonedDateTime.parse("2026-01-03T12:00:00+01:00[Europe/Stockholm]")
        f.watch.responseForOffset = { offset ->
            MessagePack.encode(
                mapOf(345 to listOf(offset * 100, f.time.toLocalDate().minusDays(offset.toLong()).dayOfMonth)),
            )
        }
        f.store.values["unrelated"] = "keep"
        assertTrue(f.controller.importHistory())
        advanceUntilIdle()
        assertEquals((0L..7L).map { listOf(345L, it) }, f.watch.packets.map(MessagePack::decode))
        assertEquals(8, f.controller.state.value.observations.size)
        assertEquals(LocalDate.of(2026, 1, 3), f.controller.state.value.observations.first().date)
        assertEquals(LocalDate.of(2025, 12, 27), f.controller.state.value.observations.last().date)
        assertEquals(700, f.controller.state.value.observations.last().count)
        assertEquals(f.controller.state.value.observations, ActivityPreferences(f.store).observations())
        assertEquals("keep", f.store.values["unrelated"])
    }

    @Test
    fun malformedHistoryMidnightAndStorageFailuresNeverPersistPartialImports() = runTest {
        for (failure in listOf("date", "malformed", "midnight", "storage")) {
            val f = Fixture(this)
            f.controller.refresh()
            advanceUntilIdle()
            val existing = f.controller.state.value.observations
            f.watch.responseForOffset = { offset ->
                if (offset == 3 && failure == "malformed") {
                    MessagePack.encode(mapOf(345 to listOf(0)))
                } else {
                    val date = f.time.toLocalDate().minusDays(offset.toLong())
                    if (offset == 3 && failure == "midnight") f.time = f.time.plusDays(1)
                    val day = if (offset == 3 && failure == "date") 1 else date.dayOfMonth
                    MessagePack.encode(mapOf(345 to listOf(2000, day)))
                }
            }
            f.store.fail = failure == "storage"
            f.controller.importHistory()
            advanceUntilIdle()
            assertEquals(existing, f.controller.state.value.observations)
            assertEquals(existing, ActivityPreferences(f.store).observations())
            assertEquals(0, f.failures)
        }
    }

    @Test
    fun historyDisconnectRejectsInFlightImportWithoutTouchingNewWatch() = runTest {
        val f = Fixture(this)
        f.watch.gate = CompletableDeferred()
        f.controller.importHistory()
        runCurrent()
        f.controller.load(Preferences(), "next")
        f.watch.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(f.controller.state.value.observations.isEmpty())
        assertTrue(ActivityPreferences(f.store).observations().isEmpty())
        assertEquals(1, f.watch.packets.size)
    }

    @Test
    fun localObservationsAreBoundedSortedAndCorruptDataIsNotShown() {
        val store = Preferences()
        val prefs = ActivityPreferences(store)
        val start = LocalDate.of(2026, 9, 1)
        repeat(40) { day -> prefs.saveObservation(StepSnapshot(start.plusDays(day.toLong()), day, Instant.EPOCH)) }
        val rows = prefs.observations()
        assertEquals(31, rows.size)
        assertEquals(start.plusDays(39), rows.first().date)
        assertEquals(start.plusDays(9), rows.last().date)
        store.values["activity.observations.v1"] = "1;2026-10-27,-1,0"
        store.values["activity.goal"] = 1001
        assertTrue(prefs.observations().isEmpty())
        assertNull(prefs.goal())
    }
}
