package io.github.jonassjoh.kronaby.android.modules.phone

/** Restore only our own volume change, preserving any intervening user adjustment. */
class AlarmVolumeOverride(
    private val read: () -> Int,
    private val maximum: () -> Int,
    private val write: (Int) -> Unit,
) {
    private var previous: Int? = null
    private var applied: Int? = null

    fun start() {
        if (previous != null) return
        val before = read()
        val target = maximum()
        write(target)
        previous = before
        applied = target
    }

    fun restore() {
        val before = previous
        val target = applied
        previous = null
        applied = null
        if (before != null && target != null && read() == target) write(before)
    }
}
