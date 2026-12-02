package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.profiles.ButtonPresets
import io.github.jonassjoh.kronaby.core.protocol.WatchButton

/**
 * Presets: one line per used preset, "button, number, assignments (";"-joined)", tab-separated.
 * Active presets: "button=number", comma-separated.
 */
internal object PresetCodec {
    fun encode(presets: ButtonPresets): String = presets.saved.flatMap { (button, numbers) ->
        numbers.filterValues { it.isNotEmpty() }.map { (number, assignments) ->
            listOf(button.name, number.toString(), AssignmentCodec.encode(assignments).sorted().joinToString(";"))
                .joinToString("\t")
        }
    }.sorted().joinToString("\n")

    fun encodeActive(presets: ButtonPresets): String =
        WatchButton.entries.joinToString(",") { "${it.name}=${presets.active(it)}" }

    fun decode(text: String, active: String): ButtonPresets {
        val saved = text.lines().mapNotNull { line ->
            runCatching {
                val f = line.split('\t')
                require(f.size == 3 && f[1].toInt() in ButtonPresets.NUMBERS)
                val button = WatchButton.valueOf(f[0])
                // A preset only holds gestures of its own button.
                val assignments = AssignmentCodec.decode(f[2].split(';').filter { it.isNotBlank() }.toSet())
                    .filter { it.trigger.button == button }
                Triple(button, f[1].toInt(), assignments)
            }.getOrNull()
        }.groupBy({ it.first }) { it.second to it.third }.mapValues { it.value.toMap() }
        val numbers = active.split(',').mapNotNull { entry ->
            runCatching {
                val (button, number) = entry.split('=')
                WatchButton.valueOf(button) to number.toInt().also { require(it in ButtonPresets.NUMBERS) }
            }.getOrNull()
        }.toMap()
        return ButtonPresets(saved, numbers)
    }
}
