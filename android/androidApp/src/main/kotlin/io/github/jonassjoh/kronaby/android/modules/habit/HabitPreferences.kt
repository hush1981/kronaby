package io.github.jonassjoh.kronaby.android.modules.habit

import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.actions.HabitDay
import io.github.jonassjoh.kronaby.core.actions.HabitLog

internal class HabitPreferences(private val store: ModulePreferences) {
    fun name(): String = store.string(NAME).takeIf { it.length <= 60 }.orEmpty()
    fun goal(): Int = store.integer(GOAL).takeIf { it in HabitLog.GOALS } ?: HabitLog.DEFAULT_GOAL
    fun history(): List<HabitDay> = HabitLog.decode(store.string(HISTORY, "1;")).orEmpty()

    fun record(epochDay: Long): List<HabitDay> {
        val updated = HabitLog.record(history(), epochDay)
        store.edit(durable = true) { it.string(HISTORY, HabitLog.encode(updated)) }
        return updated
    }

    companion object {
        const val NAME = "habit.name"
        const val GOAL = "habit.goal"
        const val HISTORY = "habit.history.v1"
    }
}
