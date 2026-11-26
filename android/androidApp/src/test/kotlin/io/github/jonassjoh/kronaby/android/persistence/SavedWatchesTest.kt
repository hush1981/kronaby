package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.android.bluetooth.ForegroundReconnectPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedWatchesTest {
    @Test
    fun legacyTargetMigratesWithoutChangingPauseOrWritingOnRead() {
        val preferences = TestPreferences()
        preferences.values["address"] = FIRST.lowercase()
        preferences.values["reconnect_on_open"] = false
        val store = RememberedWatchStore(preferences.instance)
        assertEquals(RememberedWatch(FIRST, false), store.load())
        assertEquals(listOf(SavedWatch(FIRST)), store.watches())
        assertEquals(0, preferences.edits)
        store.rename(FIRST, "  Daily watch  ")
        val reopened = RememberedWatchStore(preferences.instance)
        assertEquals(RememberedWatch(FIRST, false), reopened.load())
        assertEquals("Daily watch", reopened.watches().single().name)
        assertEquals(1, preferences.commits)
    }

    @Test
    fun successfulConnectionsAccumulateAndPreserveUserNames() {
        val store = RememberedWatchStore(TestPreferences().instance)
        store.save(RememberedWatch(FIRST), "Sekel")
        store.save(RememberedWatch(SECOND), "Other watch")
        store.rename(FIRST, "My watch")
        store.save(RememberedWatch(FIRST), "Changed Bluetooth name")
        assertEquals(listOf(FIRST, SECOND), store.watches().map { it.address })
        assertEquals("My watch", store.watches().first().name)
        assertEquals(RememberedWatch(FIRST), store.load())
        store.save(RememberedWatch(FIRST.lowercase(), false))
        assertEquals(2, store.watches().size)
        assertFalse(checkNotNull(store.load()).reconnectOnOpen)
    }

    @Test
    fun selectionSurvivesRestartButDoesNotClaimAnAutomaticReconnect() {
        val preferences = TestPreferences()
        val store = RememberedWatchStore(preferences.instance)
        store.save(RememberedWatch(FIRST))
        store.save(RememberedWatch(SECOND))
        val target = store.select(FIRST)
        val policy = ForegroundReconnectPolicy()
        policy.enterForeground()
        assertFalse(policy.claimAttempt(target.reconnectOnOpen, ready = true))
        policy.requestReconnect()
        assertTrue(policy.claimAttempt(target.reconnectOnOpen, ready = true))
        assertFalse(policy.claimAttempt(target.reconnectOnOpen, ready = true))
        assertEquals(RememberedWatch(FIRST, false), RememberedWatchStore(preferences.instance).load())
        assertFailsWith<NoSuchElementException> { store.select(UNKNOWN) }
        assertEquals(target, store.load())
    }

    @Test
    fun forgettingInactiveOrSelectedWatchNeverSelectsAReplacement() {
        val preferences = TestPreferences()
        val store = RememberedWatchStore(preferences.instance)
        store.save(RememberedWatch(FIRST))
        store.save(RememberedWatch(SECOND))
        store.forget(FIRST)
        assertEquals(RememberedWatch(SECOND), store.load())
        assertEquals(listOf(SECOND), store.watches().map { it.address })
        store.save(RememberedWatch(FIRST))
        store.clear()
        val reopened = RememberedWatchStore(preferences.instance)
        assertNull(reopened.load())
        assertEquals(listOf(SECOND), reopened.watches().map { it.address })
        store.forget(SECOND)
        assertTrue(RememberedWatchStore(preferences.instance).watches().isEmpty())
    }

    @Test
    fun failedDurableEditsPreserveSelectionNamesAndEntries() {
        val preferences = TestPreferences()
        val store = RememberedWatchStore(preferences.instance)
        store.save(RememberedWatch(FIRST), "First")
        store.save(RememberedWatch(SECOND), "Second")
        val before = preferences.values.toMap()
        preferences.failCommit = true
        for (operation in listOf<() -> Unit>(
            { store.select(FIRST) },
            { store.rename(SECOND, "Changed") },
            { store.forget(SECOND) },
            { store.save(RememberedWatch(UNKNOWN)) },
        )) {
            assertFailsWith<IllegalStateException> { operation() }
            assertEquals(RememberedWatch(SECOND), store.load())
            assertEquals(listOf("First", "Second"), store.watches().map { it.name })
            assertEquals(before, preferences.values)
        }
    }

    @Test
    fun corruptEntriesAndNamesAreRejectedWithoutInventingASelection() {
        val preferences = TestPreferences()
        preferences.values["watches.v1"] = setOf(FIRST, FIRST.lowercase(), "not an address", SECOND)
        preferences.values["name.$FIRST"] = "x".repeat(61)
        preferences.values["name.$SECOND"] = "bad\nname"
        preferences.values["address"] = UNKNOWN
        val store = RememberedWatchStore(preferences.instance)
        assertNull(store.load())
        assertEquals(listOf(SavedWatch(FIRST), SavedWatch(SECOND)), store.watches())
        for (name in listOf("x".repeat(61), "bad\nname", "bad\u0000name")) {
            assertFailsWith<IllegalArgumentException> { store.rename(FIRST, name) }
        }
        store.rename(FIRST, "")
        assertEquals("", store.watches().first().name)
        assertFalse(store.watches().toString().contains(FIRST))
        assertFalse(RememberedWatch(FIRST).toString().contains(FIRST))
    }

    @Test
    fun catalogueEditsLeavePerWatchFeatureDataUntouched() {
        val catalogue = RememberedWatchStore(TestPreferences().instance)
        val firstData = TestPreferences()
        val secondData = TestPreferences()
        val first = WatchActionStore(firstData.instance)
        val second = WatchActionStore(secondData.instance)
        first.edit(durable = true) { it.string("history", "first") }
        second.edit(durable = true) { it.string("history", "second") }
        val before = listOf(firstData.values.toMap(), secondData.values.toMap())
        catalogue.save(RememberedWatch(FIRST))
        catalogue.save(RememberedWatch(SECOND))
        catalogue.select(FIRST)
        catalogue.rename(SECOND, "Spare")
        catalogue.forget(FIRST)
        assertEquals(before, listOf(firstData.values.toMap(), secondData.values.toMap()))
    }

    private companion object {
        const val FIRST = "AA:BB:CC:DD:EE:01"
        const val SECOND = "AA:BB:CC:DD:EE:02"
        const val UNKNOWN = "AA:BB:CC:DD:EE:03"
    }
}
