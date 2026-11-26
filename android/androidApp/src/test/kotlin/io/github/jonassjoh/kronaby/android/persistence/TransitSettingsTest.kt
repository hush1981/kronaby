package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.android.modules.transit.TransitSettings
import io.github.jonassjoh.kronaby.core.actions.TransitMode
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransitSettingsTest {
    @Test
    fun routeModesAndFeedbackRoundTripAndKeepUnrelatedSettings() {
        val preferences = MemoryPreferences()
        preferences.edit(write = ModuleConfiguration { it.string("find_phone.sound", "content://example/1") })
        val expected = TransitSettings(
            "9091001000009182",
            "Origin",
            "9091001000009192",
            "Destination",
            setOf(TransitMode.BUS, TransitMode.TRAIN),
            multipleDials = true,
            warnDelay = true,
            errorVibrations = 5,
            displaySeconds = 10,
        )
        preferences.edit(write = expected.configuration())
        assertEquals(expected, TransitSettings.load(preferences))
        assertEquals(expected.modes, TransitSettings.load(preferences).route()?.modes)
        assertEquals("content://example/1", preferences.string("find_phone.sound"))
        assertTrue(TransitSettings.load(null).modes.contains(TransitMode.METRO))
        assertNull(TransitSettings().route())
        assertNull(expected.copy(destinationId = expected.originId).route())
        assertNull(expected.copy(modes = emptySet()).route())
    }

    @Test
    fun durationDefaultsPreserveOldSettingsAndClampStoredValues() {
        val preferences = MemoryPreferences()
        assertEquals(15, TransitSettings.load(null).displaySeconds)
        assertEquals(15, TransitSettings.load(preferences).displaySeconds)
        for ((stored, expected) in listOf(0 to 1, 1 to 1, 10 to 10, 300 to 300, 301 to 300)) {
            preferences.edit(write = ModuleConfiguration { it.integer("transit.display_seconds", stored) })
            assertEquals(expected, TransitSettings.load(preferences).displaySeconds)
        }
    }

    @Test
    fun durationIsIndependentAcrossCopiesAndWatchesAndSavedWithAssignments() {
        val firstWatch = WatchActionStore(TestPreferences().instance)
        val secondWatch = WatchActionStore(TestPreferences().instance)
        val action = WatchAction.NEXT_DEPARTURE
        val copy = firstWatch.addCopy(action, TransitSettings(displaySeconds = 25).configuration())
        firstWatch.saveModuleConfiguration(
            firstWatch.assignments(),
            firstWatch.moduleEnablement(),
            TransitSettings(displaySeconds = 10).configuration(),
            action,
        )
        assertEquals(10, TransitSettings.load(firstWatch.forModule(action)).displaySeconds)
        assertEquals(25, TransitSettings.load(firstWatch.forModule(copy)).displaySeconds)
        assertEquals(15, TransitSettings.load(secondWatch.forModule(action)).displaySeconds)
    }

    private class MemoryPreferences : ModulePreferences {
        private val values = mutableMapOf<String, Any>()
        override fun boolean(key: String, default: Boolean) = values[key] as? Boolean ?: default
        override fun integer(key: String, default: Int) = values[key] as? Int ?: default
        override fun string(key: String, default: String) = values[key] as? String ?: default
        override fun edit(durable: Boolean, write: ModuleConfiguration) {
            write.writeTo(object : ModulePreferenceWriter {
                override fun boolean(key: String, value: Boolean) {
                    values[key] = value
                }
                override fun integer(key: String, value: Int) {
                    values[key] = value
                }
                override fun string(key: String, value: String) {
                    values[key] = value
                }
            })
        }
    }
}
