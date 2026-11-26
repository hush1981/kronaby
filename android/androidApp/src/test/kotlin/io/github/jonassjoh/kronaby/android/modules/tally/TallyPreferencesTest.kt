package io.github.jonassjoh.kronaby.android.modules.tally

import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferenceWriter
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.actions.TallyCounter
import io.github.jonassjoh.kronaby.core.actions.TallyCounterSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TallyPreferencesTest {
    @Test
    fun existingKeysLoadWithoutMigrationAndCountsAreClamped() {
        val storage = MemoryPreferences()
        storage.booleans["tally.vibrate_on_input"] = true
        storage.booleans["display.restore_time"] = true
        storage.integers["tally.value"] = Int.MAX_VALUE
        val preferences = TallyPreferences(storage)
        assertEquals(TallyCounterSettings(true), preferences.settings())
        assertTrue(preferences.restoreRequired())
        assertEquals(TallyCounter.MAX_VALUE, preferences.counter().value)
        assertFalse(preferences.counter().active)
    }

    @Test
    fun settingsChangeOnlyWritesSettingsAndRecoveryUsesDurableStorage() {
        val storage = MemoryPreferences()
        val preferences = TallyPreferences(storage)
        preferences.saveCounter(TallyCounter(42))
        preferences.markRestore(true)
        assertTrue(storage.lastDurable)
        storage.edit(write = TallyPreferences.configuration(TallyCounterSettings(true)))
        assertEquals(42, preferences.counter().value)
        assertTrue(preferences.restoreRequired())
        assertTrue(preferences.settings().vibrateOnInput)
        preferences.markRestore(false)
        assertTrue(storage.lastDurable)
        assertFalse(preferences.restoreRequired())
        assertEquals(42, preferences.counter().value)
    }

    private class MemoryPreferences : ModulePreferences {
        val booleans = mutableMapOf<String, Boolean>()
        val integers = mutableMapOf<String, Int>()
        val strings = mutableMapOf<String, String>()
        override fun string(key: String, default: String): String = strings[key] ?: default
        var lastDurable = false
        override fun boolean(key: String, default: Boolean): Boolean = booleans[key] ?: default
        override fun integer(key: String, default: Int): Int = integers[key] ?: default
        override fun edit(durable: Boolean, write: ModuleConfiguration) {
            lastDurable = durable
            write.writeTo(object : ModulePreferenceWriter {
                override fun string(key: String, value: String) {
                    strings[key] = value
                }
                override fun boolean(key: String, value: Boolean) {
                    booleans[key] = value
                }
                override fun integer(key: String, value: Int) {
                    integers[key] = value
                }
            })
        }
    }
}
