package io.github.jonassjoh.kronaby.android.app

/**
 * Which of several connected watches is being worn: the one that moved last (a pusher press or counted steps).
 * The watches have no wear sensor, so this is the best available sign. Without any sign every watch counts as
 * worn, so an alarm is never lost to a guess.
 */
class WornWatch(
    private val load: (slot: Int) -> Long,
    private val save: (slot: Int, at: Long) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val moved = mutableMapOf<Int, Long>()
    private val saved = mutableMapOf<Int, Long>()

    fun moved(slot: Int) {
        val at = now()
        moved[slot] = at
        // Kept across a restart of the app, but a walk must not write the settings file with every step report.
        if (at - (saved[slot] ?: load(slot)) >= SAVE_INTERVAL_MILLIS) {
            saved[slot] = at
            save(slot, at)
        }
    }

    fun forget(slot: Int) {
        moved.remove(slot)
        saved.remove(slot)
    }

    /** Whether [slot] is the worn watch among the [connected] slots. */
    fun worn(slot: Int, connected: Collection<Int>): Boolean {
        val latest = connected.associateWith(::last).filterValues { it > 0 }.maxByOrNull { it.value } ?: return true
        return slot !in connected || latest.key == slot
    }

    private fun last(slot: Int): Long = moved[slot] ?: load(slot)

    private companion object {
        const val SAVE_INTERVAL_MILLIS = 10 * 60_000L
    }
}
