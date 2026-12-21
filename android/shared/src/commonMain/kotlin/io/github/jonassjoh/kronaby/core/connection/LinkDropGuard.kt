package io.github.jonassjoh.kronaby.core.connection

/**
 * Pauses the watch's phone-out-of-range alert while the connection keeps dropping (a weak watch battery, a bad
 * link), so the watch does not buzz at every drop. Paused while the last [limit] drops lie within [windowMillis].
 */
class LinkDropGuard(private val limit: Int = DROP_LIMIT, private val windowMillis: Long = WINDOW_MILLIS) {
    private val drops = ArrayDeque<Long>()

    fun dropped(nowMillis: Long) {
        drops.addLast(nowMillis)
        while (drops.size > limit) drops.removeFirst()
    }

    fun paused(nowMillis: Long): Boolean = remainingMillis(nowMillis) > 0

    /** How long the pause still lasts without another drop; 0 when not paused. */
    fun remainingMillis(nowMillis: Long): Long =
        if (drops.size < limit) 0 else (drops.first() + windowMillis - nowMillis).coerceAtLeast(0)

    fun reset() = drops.clear()

    companion object {
        const val DROP_LIMIT = 3
        const val WINDOW_MILLIS = 15 * 60_000L
    }
}
