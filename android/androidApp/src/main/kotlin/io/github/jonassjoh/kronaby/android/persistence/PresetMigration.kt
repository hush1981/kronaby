package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.protocol.WatchButton

/**
 * Version 0.7.29 of this fork kept the gestures in twelve numbered presets per button and saved a profile as one
 * preset number per button. Those become profiles again: a profile for all buttons gets the gestures its numbers
 * pointed to, and a button with more than one used preset gets a one-button profile for each of them.
 */
internal object PresetMigration {
    /**
     * [numbered] are the profile lines with preset numbers (null: profiles were never saved that way, [plain] is
     * used as it is), [presets] and [activePresets] the saved presets and the active number of each button.
     */
    fun migrate(
        numbered: String?,
        plain: List<ButtonProfile>,
        presets: String,
        activePresets: String,
        activeProfile: String?,
        label: (WatchButton) -> String,
    ): Pair<List<ButtonProfile>, ActiveProfiles> {
        val saved = layouts(presets)
        val all = if (numbered == null) {
            plain
        } else {
            // The assignments field holds the numbers here, so the decoder leaves the gestures empty.
            ProfileCodec.decode(numbered).map { profile ->
                val numbers = numbers(numbered.lines().first { it.split('\t')[0] == profile.name }.split('\t')[7])
                profile.copy(assignments = WatchButton.entries.flatMap { saved[it]?.get(numbers[it] ?: 1).orEmpty() })
            }
        }
        val taken = all.map { it.name }.toMutableSet()
        val activeNumbers = numbers(activePresets)
        val activeButtons = mutableMapOf<WatchButton, String>()
        val single = WatchButton.entries.flatMap { button ->
            val used = saved[button].orEmpty().filterValues { it.isNotEmpty() }.toSortedMap()
            if (used.size < 2) return@flatMap emptyList()
            used.map { (number, layout) ->
                var name = "${label(button)} $number"
                while (!taken.add(name)) name += "'"
                if (number == (activeNumbers[button] ?: 1)) activeButtons[button] = name
                ButtonProfile(name, layout, button = button)
            }
        }
        return (all + single) to
            ActiveProfiles(activeProfile?.takeIf { name -> all.any { it.name == name } }, activeButtons)
    }

    // "button, number, assignments (";"-joined)" per line, tab-separated.
    private fun layouts(text: String): Map<WatchButton, Map<Int, List<ActionAssignment>>> = text.lines().mapNotNull {
        runCatching {
            val f = it.split('\t')
            require(f.size == 3)
            val button = WatchButton.valueOf(f[0])
            val layout = AssignmentCodec.decode(f[2].split(';').filter { entry -> entry.isNotBlank() }.toSet())
                .filter { assignment -> assignment.trigger.button == button }
            Triple(button, f[1].toInt(), layout)
        }.getOrNull()
    }.groupBy({ it.first }) { it.second to it.third }.mapValues { it.value.toMap() }

    // "button=number", comma-separated.
    private fun numbers(text: String): Map<WatchButton, Int> = text.split(',').mapNotNull { entry ->
        runCatching {
            val (button, number) = entry.split('=')
            WatchButton.valueOf(button) to number.toInt()
        }.getOrNull()
    }.toMap()
}
