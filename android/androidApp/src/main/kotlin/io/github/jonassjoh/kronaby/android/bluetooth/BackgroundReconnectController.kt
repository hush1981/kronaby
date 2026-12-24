package io.github.jonassjoh.kronaby.android.bluetooth

import io.github.jonassjoh.kronaby.core.connection.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class BackgroundRecoveryConditions(
    val target: String?,
    val enabled: Boolean,
    val reconnectEnabled: Boolean,
    val associated: Boolean,
    val permission: Boolean,
    val bluetoothOn: Boolean,
    val serviceBound: Boolean,
    val present: Boolean,
    val observing: Boolean,
    val foreground: Boolean,
    val connection: SessionState,
    val busy: Boolean,
    /** [BackgroundLinkWaiter] holds a link, whatever Android has reported. */
    val linkUp: Boolean = false,
) {
    val canObserve: Boolean get() = target != null && enabled && reconnectEnabled && associated && permission
    val canRecover: Boolean get() =
        canObserve && bluetoothOn && observing && (linkUp || (serviceBound && present))
}

internal data class BackgroundRecoveryStatus(
    val attempts: Int = 0,
    val waiting: Boolean = false,
    val exhausted: Boolean = false,
)

/** Only connects through the existing host. Delay/busy/presence never constitutes proof of a live watch. */
internal class BackgroundReconnectController(
    private val scope: CoroutineScope,
    private val conditions: () -> BackgroundRecoveryConditions,
    private val connect: (String, Int) -> Unit,
    private val elapsedMillis: () -> Long,
) {
    private val mutableState = MutableStateFlow(BackgroundRecoveryStatus())
    val state = mutableState.asStateFlow()
    private var target: String? = null
    private var generation = 0
    private var retryJob: Job? = null
    private var stableJob: Job? = null
    private var readySince: Long? = null

    fun reset() {
        cancelRetry()
        stableJob?.cancel()
        stableJob = null
        readySince = null
        mutableState.value = BackgroundRecoveryStatus()
    }

    private fun cancelRetry() {
        generation++
        retryJob?.cancel()
        retryJob = null
    }

    fun refresh() {
        val current = conditions()
        if (current.target != target) {
            reset()
            target = current.target
        }
        if (!current.canRecover) {
            reset()
            return
        }
        if (current.connection == SessionState.READY) {
            cancelRetry()
            mutableState.value = state.value.copy(waiting = false, exhausted = false)
            if (readySince == null) {
                val started = elapsedMillis()
                readySince = started
                val key = current.target
                stableJob = scope.launch {
                    delay(STABLE_CONNECTION_MILLIS)
                    val fresh = conditions()
                    if (target == key && fresh.target == key && fresh.canRecover &&
                        fresh.connection == SessionState.READY && readySince == started
                    ) {
                        mutableState.value = BackgroundRecoveryStatus()
                    }
                }
            }
            return
        }
        readySince?.let { started ->
            if (elapsedMillis() - started >= STABLE_CONNECTION_MILLIS) mutableState.value = BackgroundRecoveryStatus()
        }
        readySince = null
        stableJob?.cancel()
        stableJob = null
        if (current.foreground) {
            cancelRetry()
            mutableState.value = state.value.copy(waiting = false)
            return
        }
        if (current.connection != SessionState.DISCONNECTED || retryJob?.isActive == true) return
        val wait = RETRY_DELAYS_MILLIS.getOrNull(state.value.attempts)
        if (wait == null) {
            mutableState.value = state.value.copy(waiting = false, exhausted = true)
            return
        }
        val token = generation
        val key = checkNotNull(current.target)
        mutableState.value = state.value.copy(waiting = true, exhausted = false)
        retryJob = scope.launch(start = CoroutineStart.LAZY) {
            try {
                delay(wait)
                val cleanupStarted = elapsedMillis()
                while (true) {
                    val fresh = conditions()
                    if (token != generation || fresh.target != key || !fresh.canRecover || fresh.foreground ||
                        fresh.connection != SessionState.DISCONNECTED
                    ) {
                        return@launch
                    }
                    if (fresh.busy) {
                        if (elapsedMillis() - cleanupStarted !in 0 until MAX_CLEANUP_WAIT_MILLIS) return@launch
                        delay(CLEANUP_CHECK_MILLIS)
                        continue
                    }
                    val attempt = state.value.attempts + 1
                    mutableState.value = BackgroundRecoveryStatus(attempts = attempt)
                    connect(key, attempt)
                    return@launch
                }
            } finally {
                if (token == generation) {
                    retryJob = null
                    mutableState.value = state.value.copy(waiting = false)
                    val fresh = conditions()
                    if (fresh.target == key && fresh.canRecover && !fresh.foreground &&
                        fresh.connection == SessionState.DISCONNECTED && !fresh.busy
                    ) {
                        refresh()
                    }
                }
            }
        }
        retryJob?.start()
    }

    companion object {
        val RETRY_DELAYS_MILLIS = listOf(0L, 5_000L, 15_000L, 30_000L, 60_000L, 120_000L)
        const val STABLE_CONNECTION_MILLIS = 120_000L
        const val CLEANUP_CHECK_MILLIS = 1_000L
        const val MAX_CLEANUP_WAIT_MILLIS = 60_000L
    }
}
