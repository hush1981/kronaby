package io.github.jonassjoh.kronaby.android.bluetooth

import io.github.jonassjoh.kronaby.android.persistence.TestPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackgroundPreferencesTest {
    @Test
    fun backgroundIsDefaultAndExplicitChoiceSurvivesRestart() {
        val preferences = TestPreferences()
        val store = BackgroundPreferences(preferences.instance)
        assertTrue(store.enabled())
        store.save(false)
        assertEquals(false, preferences.values["enabled"])
        assertFalse(BackgroundPreferences(preferences.instance).enabled())
        preferences.failCommit = true
        assertFailsWith<IllegalStateException> { store.save(true) }
        assertFalse(store.enabled())
        preferences.failCommit = false
        store.save(true)
        assertTrue(BackgroundPreferences(preferences.instance).enabled())
        assertEquals(2, preferences.commits)
    }

    @Test
    fun companionConsentIsOfferedOncePerWatch() {
        val preferences = TestPreferences()
        val store = BackgroundPreferences(preferences.instance)
        assertFalse(store.companionOffered("AA:BB:CC:DD:EE:01"))
        store.markCompanionOffered("AA:BB:CC:DD:EE:01")
        assertTrue(BackgroundPreferences(preferences.instance).companionOffered("AA:BB:CC:DD:EE:01"))
        assertFalse(store.companionOffered("AA:BB:CC:DD:EE:02"))
    }
}
