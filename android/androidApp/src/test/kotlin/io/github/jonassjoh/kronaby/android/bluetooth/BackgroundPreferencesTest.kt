package io.github.jonassjoh.kronaby.android.bluetooth

import io.github.jonassjoh.kronaby.android.persistence.TestPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackgroundPreferencesTest {
    @Test
    fun legacyChoiceSurvivesRestartAndFailuresDoNotClaimASavedChange() {
        val preferences = TestPreferences()
        val store = BackgroundPreferences(preferences.instance)
        assertFalse(store.enabled())
        store.save(true)
        assertEquals(true, preferences.values["enabled"])
        assertTrue(BackgroundPreferences(preferences.instance).enabled())
        preferences.failCommit = true
        assertFailsWith<IllegalStateException> { store.save(false) }
        assertTrue(store.enabled())
        preferences.failCommit = false
        store.save(false)
        assertFalse(BackgroundPreferences(preferences.instance).enabled())
        assertEquals(2, preferences.commits)
    }
}
