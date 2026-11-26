package io.github.jonassjoh.kronaby.android.modules.phone

import io.github.jonassjoh.kronaby.core.actions.CallSoundRequests
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class CallSilenceController(
    private val scope: CoroutineScope,
    private val requests: CallSoundRequests,
    private val ringing: () -> Boolean,
    private val failed: () -> Unit,
    private val elapsedMillis: () -> Long,
) {
    private var owner: Any? = null
    private var job: Job? = null

    fun request(): Boolean {
        if (!ringing() || job?.isActive == true) return false
        if (!stop()) return false
        val lease = Any()
        owner = lease
        if (!requests.acquire(lease)) return false
        val generation = requests.generation
        val started = elapsedMillis()
        job = scope.launch {
            try {
                repeat(MAX_POLL_COUNT) {
                    val elapsed = elapsedMillis() - started
                    if (requests.generation != generation || !ringing() || elapsed !in 0 until MAX_DURATION_MILLIS) {
                        return@launch
                    }
                    delay(POLL_MILLIS)
                }
            } finally {
                if (!requests.release(lease)) {
                    failed()
                } else if (owner === lease) {
                    owner = null
                }
            }
        }
        return true
    }

    fun stop(): Boolean {
        job?.cancel()
        val lease = owner ?: return true
        return requests.release(lease).also {
            if (!it) {
                failed()
            } else if (owner === lease) {
                owner = null
            }
        }
    }

    companion object {
        const val POLL_MILLIS = 250L
        const val MAX_POLL_COUNT = 360
        const val MAX_DURATION_MILLIS = POLL_MILLIS * MAX_POLL_COUNT
    }
}
