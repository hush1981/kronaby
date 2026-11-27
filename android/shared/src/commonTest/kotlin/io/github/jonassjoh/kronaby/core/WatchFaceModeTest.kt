package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.DialSyncPlan
import io.github.jonassjoh.kronaby.core.dial.DialSyncTrigger
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import io.github.jonassjoh.kronaby.core.dial.returnToContent
import io.github.jonassjoh.kronaby.core.dial.syncPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchFaceModeTest {
    private val nothing = DialSyncPlan(face = false, clock = false)

    @Test
    fun managedWritesFaceAndClockForEveryTriggerOnceAFaceIsSaved() {
        val managed = DialConfiguration(configured = true, mode = WatchFaceMode.MANAGED)
        DialSyncTrigger.entries.forEach { assertEquals(DialSyncPlan(face = true, clock = true), managed.syncPlan(it)) }
        assertTrue(managed.managed)
        assertTrue(managed.temporaryDisplays)

        val unsaved = managed.copy(configured = false)
        DialSyncTrigger.entries.forEach { assertEquals(nothing, unsaved.syncPlan(it)) }
        assertFalse(unsaved.temporaryDisplays)
    }

    @Test
    fun restoreOnlyNeverWritesInTheBackgroundButWritesTemporaryDisplaysAndRestoresWithTime() {
        for (configured in listOf(false, true)) {
            val restoreOnly = DialConfiguration(configured = configured, mode = WatchFaceMode.RESTORE_ONLY)
            // Connect, save, finished actions, time broadcasts, hourly clock and the 30 s loop are all background.
            assertEquals(nothing, restoreOnly.syncPlan(DialSyncTrigger.BACKGROUND))
            assertEquals(DialSyncPlan(face = true, clock = false), restoreOnly.syncPlan(DialSyncTrigger.TEMPORARY))
            // The restore also corrects the clock unless the user turned that off.
            assertEquals(DialSyncPlan(face = true, clock = true), restoreOnly.syncPlan(DialSyncTrigger.RESTORE))
            assertEquals(
                DialSyncPlan(face = true, clock = false),
                restoreOnly.copy(restoreSetsTime = false).syncPlan(DialSyncTrigger.RESTORE),
            )
            assertFalse(restoreOnly.managed)
            assertTrue(restoreOnly.temporaryDisplays)
        }
    }

    @Test
    fun offWritesNothingAndHasNoTemporaryDisplays() {
        for (configured in listOf(false, true)) {
            val off = DialConfiguration(configured = configured, mode = WatchFaceMode.OFF)
            DialSyncTrigger.entries.forEach { assertEquals(nothing, off.syncPlan(it)) }
            assertFalse(off.temporaryDisplays)
        }
    }

    @Test
    fun aWatchWithoutASavedFaceDefaultsToRestoreOnlyWithEveryDialOnNormalTime() {
        val default = DialConfiguration()
        assertEquals(WatchFaceMode.RESTORE_ONLY, default.mode)
        assertTrue(default.writtenDials().all { it.content == DialContent.TIME })
    }

    @Test
    fun returnToFaceOnlyKeepsWatchOwnedContent() {
        assertEquals(
            setOf(DialContent.TIME, DialContent.DATE, DialContent.DAY_OF_WEEK, DialContent.STEPS),
            DialContent.entries.filter(::returnToContent).toSet(),
        )
        val dials = listOf(
            DialSettings(content = DialContent.DATE),
            DialSettings(content = DialContent.RAIN),
            DialSettings(content = DialContent.WORLD_TIME, zone = "Asia/Tokyo"),
        )
        val restoreOnly = DialConfiguration(configured = true, dials = dials, mode = WatchFaceMode.RESTORE_ONLY)
        assertEquals(
            listOf(DialContent.DATE, DialContent.TIME, DialContent.TIME),
            restoreOnly.writtenDials().map { it.content },
        )
        // Managed keeps its full choice; switching modes does not discard it.
        assertEquals(dials, restoreOnly.copy(mode = WatchFaceMode.MANAGED).writtenDials())
        assertEquals(dials, restoreOnly.dials)
    }
}
