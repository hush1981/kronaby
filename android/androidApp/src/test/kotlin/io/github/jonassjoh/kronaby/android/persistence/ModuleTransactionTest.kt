package io.github.jonassjoh.kronaby.android.persistence

import android.content.SharedPreferences
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.ModuleEnablement
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleTransactionTest {
    @Test
    fun moduleSettingsAssignmentsAndEnabledShareOneEditAndPreserveOtherData() {
        val preferences = TestPreferences()
        preferences.values["another.module.value"] = 42
        preferences.values["trigger.button"] = "TOP"
        val store = WatchActionStore(preferences.instance)
        val assignment = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), WatchAction.MEDIA_PLAY)
        store.saveModuleConfiguration(
            listOf(assignment),
            ModuleEnablement().withEnabled(assignment.action, false),
            ModuleConfiguration {
                it.boolean("example.setting", true)
                it.string("example.zone", "Europe/Stockholm")
            },
        )
        assertEquals(1, preferences.edits)
        assertEquals(1, preferences.applies)
        assertEquals(listOf(assignment), store.assignments())
        assertFalse(store.moduleEnablement().isEnabled(assignment.action))
        assertTrue(store.boolean("example.setting"))
        assertEquals("Europe/Stockholm", store.string("example.zone"))
        assertEquals(42, store.integer("another.module.value"))
        assertFalse(preferences.values.containsKey("trigger.button"))
        store.saveModuleConfiguration(emptyList(), ModuleEnablement())
        assertTrue(store.assignments().isEmpty())
        assertTrue(store.boolean("example.setting"))
        assertEquals(42, store.integer("another.module.value"))
    }

    @Test
    fun durableModuleWriteCommitsInsteadOfApplying() {
        val preferences = TestPreferences()
        val store = WatchActionStore(preferences.instance)
        store.edit(durable = true, write = ModuleConfiguration { it.boolean("example.recovery", true) })
        assertEquals(1, preferences.commits)
        assertEquals(0, preferences.applies)
        assertTrue(store.boolean("example.recovery"))
    }
}
