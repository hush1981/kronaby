package io.github.jonassjoh.kronaby.android.modules.habit

import io.github.jonassjoh.kronaby.android.modules.FeatureMemory
import io.github.jonassjoh.kronaby.android.persistence.TestPreferences
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.core.actions.HabitDay
import io.github.jonassjoh.kronaby.core.actions.HabitLog
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HabitPreferencesTest {
    @Test
    fun recordingCommitsBeforeReturningAndFailurePreservesHistoryAndSettings() {
        val store = FeatureMemory()
        store.values[HabitPreferences.NAME] = "Water"
        store.values[HabitPreferences.GOAL] = 10
        store.values["unrelated"] = "keep"
        val preferences = HabitPreferences(store)
        assertEquals(listOf(HabitDay(20000, 1)), preferences.record(20000))
        store.fail = true
        assertFailsWith<IllegalStateException> { preferences.record(20000) }
        assertEquals(listOf(HabitDay(20000, 1)), preferences.history())
        assertEquals("Water", preferences.name())
        assertEquals(10, preferences.goal())
        assertEquals("keep", store.values["unrelated"])
        assertEquals(1, store.writes)
        store.values[HabitPreferences.HISTORY] = "corrupt"
        store.values[HabitPreferences.GOAL] = -1
        assertTrue(preferences.history().isEmpty())
        assertEquals(HabitLog.DEFAULT_GOAL, preferences.goal())
    }

    @Test
    fun originalAndCopyKeepSeparateGoalsNamesAndDatedCounts() {
        val root = WatchActionStore(TestPreferences().instance)
        val original = root.forModule(WatchAction.HABIT_TRACKER)
        val copy = root.forModule(WatchAction.HABIT_TRACKER.instance(2))
        original.edit(durable = true) { it.integer(HabitPreferences.GOAL, 8) }
        copy.edit(durable = true) { it.integer(HabitPreferences.GOAL, 2) }
        HabitPreferences(original).record(20000)
        HabitPreferences(copy).record(20001)
        assertEquals(8, HabitPreferences(original).goal())
        assertEquals(2, HabitPreferences(copy).goal())
        assertEquals(listOf(HabitDay(20000, 1)), HabitPreferences(original).history())
        assertEquals(listOf(HabitDay(20001, 1)), HabitPreferences(copy).history())
    }
}
