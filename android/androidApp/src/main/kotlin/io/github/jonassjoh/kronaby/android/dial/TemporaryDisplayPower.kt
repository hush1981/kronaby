package io.github.jonassjoh.kronaby.android.dial

import android.content.Context
import android.os.PowerManager
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.WatchAction

/** One bounded CPU lease for a displayed temporary face, confined to the display host dispatcher. */
internal class TemporaryDisplayPower(private val acquire: (Long) -> Unit, private val release: () -> Unit) {
    private var owner: WatchAction? = null

    fun hold(requester: WatchAction, seconds: Int): Boolean {
        require(seconds in TemporaryDialDuration.range)
        if (owner != null) return owner == requester
        owner = requester
        return try {
            acquire(seconds * 1000L + RESTORE_BUDGET_MILLIS)
            true
        } catch (_: Exception) {
            clear()
            false
        }
    }

    fun release(requester: WatchAction) {
        if (owner == requester) clear()
    }

    fun clear() {
        if (owner == null) return
        owner = null
        runCatching { release() }
    }

    companion object {
        // At most clock, timezone, remote data and modes, each with the transport's 30-second timeout.
        private const val RESTORE_BUDGET_MILLIS = 120_000L

        fun create(context: Context): TemporaryDisplayPower {
            val manager = context.getSystemService(PowerManager::class.java)
            val lock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KronabyUnofficial:TemporaryDisplay")
                .apply { setReferenceCounted(false) }
            return TemporaryDisplayPower(
                acquire = { timeout -> lock.acquire(timeout) },
                release = { if (lock.isHeld) lock.release() },
            )
        }
    }
}
