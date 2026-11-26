package io.github.jonassjoh.kronaby.android.modules.tally

import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.actions.TallyCounter
import io.github.jonassjoh.kronaby.core.actions.TallyCounterSettings

/** Existing keys are preserved so installed watches require no migration. */
internal class TallyPreferences(private val preferences: ModulePreferences) {
    fun settings() = TallyCounterSettings(preferences.boolean(FEEDBACK))

    fun counter() = TallyCounter(preferences.integer(COUNT).coerceIn(TallyCounter.MIN_VALUE, TallyCounter.MAX_VALUE))

    fun restoreRequired() = preferences.boolean(RESTORE)

    fun saveCounter(counter: TallyCounter) =
        preferences.edit(write = ModuleConfiguration { it.integer(COUNT, counter.value) })

    fun markRestore(required: Boolean) = preferences.edit(
        durable = true,
        write = ModuleConfiguration { it.boolean(RESTORE, required) },
    )

    companion object {
        private const val FEEDBACK = "tally.vibrate_on_input"
        private const val COUNT = "tally.value"
        private const val RESTORE = "display.restore_time"

        fun configuration(settings: TallyCounterSettings) =
            ModuleConfiguration { it.boolean(FEEDBACK, settings.vibrateOnInput) }
    }
}
