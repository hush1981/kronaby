package io.github.jonassjoh.kronaby.android.health

import io.github.jonassjoh.kronaby.android.activity.ActivityPreferences
import io.github.jonassjoh.kronaby.android.activity.StepSnapshot
import io.github.jonassjoh.kronaby.android.modules.FeatureMemory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HealthStepsExportTest {
    private val now = ZonedDateTime.parse("2026-10-25T12:00:00+01:00[Europe/Stockholm]")
    private val snapshot = StepSnapshot(now.toLocalDate(), 1234, now.toInstant(), now.zone.id)

    @Test
    fun repeatedTotalsUseOneIdentityAndDstAwareIntervalsWithoutLeakingTheAddress() {
        val plan = HealthStepsPlan.create("AA:BB:CC:DD:EE:FF", snapshot, now)
        assertEquals(now.toLocalDate().atStartOfDay(now.zone).toInstant(), plan.start)
        assertEquals(2 * 3600, plan.startOffset.totalSeconds)
        assertEquals(3600, plan.endOffset.totalSeconds)
        assertEquals(1234L, plan.count)
        val updated = HealthStepsPlan.create("AA:BB:CC:DD:EE:FF", snapshot.copy(count = 3), now)
        assertEquals(plan.clientId, updated.clientId)
        assertFalse(plan.clientId.contains("AA:BB"))
        assertFalse(plan.toString().contains("1234"))
        assertFalse(plan.clientId == HealthStepsPlan.create("other-watch", snapshot, now).clientId)
    }

    @Test
    fun oldHistoricalFutureAndTimezoneAmbiguousReadingsAreRejected() {
        for (invalid in listOf(
            snapshot.copy(zoneId = null),
            snapshot.copy(zoneId = "UTC"),
            snapshot.copy(count = -1),
            snapshot.copy(date = snapshot.date.minusDays(1)),
            snapshot.copy(observedAt = now.plusMinutes(1).toInstant()),
            snapshot.copy(observedAt = snapshot.date.atStartOfDay(now.zone).toInstant()),
        )) {
            assertFailsWith<IllegalArgumentException> { HealthStepsPlan.create("watch", invalid, now) }
        }
        assertEquals(0L, HealthStepsPlan.create("watch", snapshot.copy(count = 0), now).count)
    }

    @Test
    fun legacyObservationsStayReadableWithoutInventingAZoneAndNewZonesSurviveReload() {
        val store = FeatureMemory()
        store.values["activity.observations.v1"] = "1;2026-10-24,12,${now.toInstant().toEpochMilli()}"
        val preferences = ActivityPreferences(store)
        assertNull(preferences.observations().single().zoneId)
        preferences.saveObservation(snapshot)
        val reloaded = ActivityPreferences(store).observations()
        assertEquals(snapshot, reloaded.first())
        assertEquals(LocalDate.parse("2026-10-24"), reloaded.last().date)
        assertNull(reloaded.last().zoneId)
        store.values["activity.observations.v1"] = "2;2026-10-25,1,1000,not-a-zone"
        assertTrue(preferences.observations().isEmpty())
    }

    @Test
    fun exportIsExplicitPermissionGatedAndDoesNotRetryFailures() = runTest {
        var permitted = false
        val writes = mutableListOf<HealthStepsPlan>()
        var fail = false
        val controller = HealthStepsExport(this, { permitted }, {
            writes += it
            if (fail) error("Rejected")
        }, { now })
        controller.load("watch")
        runCurrent()
        assertTrue(writes.isEmpty())
        assertFalse(controller.export(snapshot))
        permitted = true
        assertFalse(controller.export(snapshot.copy(zoneId = null)))
        assertTrue(controller.export(snapshot))
        assertFalse(controller.export(snapshot))
        runCurrent()
        assertEquals(1, writes.size)
        assertFalse(controller.state.value.busy)
        fail = true
        controller.export(snapshot)
        runCurrent()
        assertEquals(2, writes.size)
        assertFalse(controller.state.value.busy)
        controller.load(null)
        assertFalse(controller.export(snapshot))
    }

    @Test
    fun oldExportCompletionCannotAlterNewWatchStatus() = runTest {
        val old = CompletableDeferred<Unit>()
        val next = CompletableDeferred<Unit>()
        val records = mutableListOf<HealthStepsPlan>()
        val controller = HealthStepsExport(this, { true }, {
            records += it
            if (records.size == 1) withContext(NonCancellable) { old.await() } else next.await()
        }, { now })
        controller.load("first")
        controller.export(snapshot)
        runCurrent()
        controller.load("second")
        controller.export(snapshot)
        runCurrent()
        old.complete(Unit)
        runCurrent()
        assertTrue(controller.state.value.busy)
        assertNull(controller.state.value.message)
        assertFalse(records[0].clientId == records[1].clientId)
        next.complete(Unit)
        runCurrent()
        assertFalse(controller.state.value.busy)
    }

    @Test
    fun timedOutRequestsReleaseBusyStateWithoutRetrying() = runTest {
        var attempts = 0
        val pending = CompletableDeferred<Unit>()
        val controller = HealthStepsExport(this, { true }, {
            attempts++
            pending.await()
        }, { now })
        controller.load("watch")
        controller.export(snapshot)
        runCurrent()
        advanceTimeBy(HealthStepsExport.EXPORT_TIMEOUT_MILLIS)
        runCurrent()
        assertFalse(controller.state.value.busy)
        assertEquals(1, attempts)
        assertTrue(controller.state.value.message != null)
    }
}
