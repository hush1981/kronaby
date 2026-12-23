package io.github.jonassjoh.kronaby.android.alerts

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Keeps the phone awake after an exact alarm for as long as the alerts it started are under way: the pulses, the
 * hands for some seconds and their way back. With nothing to send (no watch, quiet hours) it is let go at once.
 */
internal object AlertWakeLock {
    // Only for an alert that never ends; two reminders in a row with the longest hand time come close to it.
    private const val LIMIT_MILLIS = 150_000L

    /** [start] sends the alerts and returns their jobs. Call on the main thread. */
    fun during(context: Context, name: String, start: () -> List<Job>) {
        val lock = context.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KronabyUnofficial:$name")
            ?.apply { setReferenceCounted(false) }
        CoroutineScope(Dispatchers.Main.immediate).awakeDuring(
            acquire = { runCatching { lock?.acquire(LIMIT_MILLIS) } },
            release = { runCatching { if (lock?.isHeld == true) lock.release() } },
            start = start,
        )
    }
}

internal fun CoroutineScope.awakeDuring(acquire: () -> Unit, release: () -> Unit, start: () -> List<Job>): Job =
    launch {
        acquire()
        try {
            start().joinAll()
        } finally {
            release()
        }
    }
