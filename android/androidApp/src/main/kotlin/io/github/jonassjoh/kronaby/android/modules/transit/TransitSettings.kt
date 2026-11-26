package io.github.jonassjoh.kronaby.android.modules.transit

import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.actions.DEFAULT_DEPARTURE_DISPLAY_SECONDS
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.TransitMode
import io.github.jonassjoh.kronaby.core.actions.TransitRoute
import io.github.jonassjoh.kronaby.core.actions.TransitStop

data class TransitSettings(
    val originId: String = "",
    val originName: String = "",
    val destinationId: String = "",
    val destinationName: String = "",
    val modes: Set<TransitMode> = TransitMode.entries.toSet(),
    val multipleDials: Boolean = false,
    val warnDelay: Boolean = false,
    val errorVibrations: Int = 3,
    val displaySeconds: Int = DEFAULT_DEPARTURE_DISPLAY_SECONDS,
) {
    fun route(): TransitRoute? = runCatching {
        TransitRoute(TransitStop(originId, originName), TransitStop(destinationId, destinationName), modes)
    }.getOrNull()

    fun configuration() = ModuleConfiguration { writer ->
        writer.string("transit.origin.id", originId)
        writer.string("transit.origin.name", originName)
        writer.string("transit.destination.id", destinationId)
        writer.string("transit.destination.name", destinationName)
        writer.string("transit.modes", modes.joinToString(",") { it.name })
        writer.boolean("transit.multiple_dials", multipleDials)
        writer.boolean("transit.warn_delay", warnDelay)
        writer.integer("transit.error_vibrations", errorVibrations.coerceIn(0, 5))
        writer.integer("transit.display_seconds", displaySeconds.coerceIn(TemporaryDialDuration.range))
    }

    companion object {
        fun load(preferences: ModulePreferences?) = TransitSettings(
            originId = preferences?.string("transit.origin.id").orEmpty(),
            originName = preferences?.string("transit.origin.name").orEmpty(),
            destinationId = preferences?.string("transit.destination.id").orEmpty(),
            destinationName = preferences?.string("transit.destination.name").orEmpty(),
            modes = preferences?.string("transit.modes", TransitMode.entries.joinToString(",") { it.name })
                ?.split(',')?.mapNotNull { value -> TransitMode.entries.find { it.name == value } }?.toSet()
                ?: TransitMode.entries.toSet(),
            multipleDials = preferences?.boolean("transit.multiple_dials") ?: false,
            warnDelay = preferences?.boolean("transit.warn_delay") ?: false,
            errorVibrations = preferences?.integer("transit.error_vibrations", 3)?.coerceIn(0, 5) ?: 3,
            displaySeconds = preferences?.integer("transit.display_seconds", DEFAULT_DEPARTURE_DISPLAY_SECONDS)
                ?.coerceIn(TemporaryDialDuration.range) ?: DEFAULT_DEPARTURE_DISPLAY_SECONDS,
        )
    }
}
