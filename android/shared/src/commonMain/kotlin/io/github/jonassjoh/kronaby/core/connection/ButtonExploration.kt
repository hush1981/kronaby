package io.github.jonassjoh.kronaby.core.connection

import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

data class ButtonObservation(val event: WatchButtonEvent, val timestampMillis: Long)

/** In-memory observations for one selected connection. Counts record deliveries, not action executions. */
data class ButtonExploration(
    val recent: List<ButtonObservation> = emptyList(),
    val counts: Map<WatchButtonEvent, Long> = emptyMap(),
) {
    fun record(event: WatchButtonEvent, timestampMillis: Long): ButtonExploration {
        // Bound unknown combinations too, so an unexpected event stream cannot grow memory indefinitely.
        val updated = counts.toMutableMap()
        if (event in updated || updated.size < COMBINATION_LIMIT) {
            updated[event] = (updated[event] ?: 0L) + 1L
        }
        return ButtonExploration((recent + ButtonObservation(event, timestampMillis)).takeLast(HISTORY_LIMIT), updated)
    }

    companion object {
        const val HISTORY_LIMIT = 30
        const val COMBINATION_LIMIT = 128
    }
}
