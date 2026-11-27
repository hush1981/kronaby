package io.github.jonassjoh.kronaby.android.calibration

import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.core.calibration.CalibrationHand
import io.github.jonassjoh.kronaby.core.calibration.HandCalibration
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CalibrationState(
    val available: Boolean = false,
    val canEnd: Boolean = false,
    /** A calibration was started but never confirmed as ended, e.g. after a lost connection. */
    val needsRecovery: Boolean = false,
    val hands: List<CalibrationHand> = emptyList(),
    val active: Boolean = false,
    val busy: Boolean = false,
    val ending: Boolean = false,
    val message: Int? = null,
)

/** Owns an explicit calibration session. No automatic start/recovery write and no offset rollback claim. */
class CalibrationController(
    private val scope: CoroutineScope,
    private val eligible: () -> Boolean,
    private val failed: (WatchCommandClient) -> Unit,
    private val ended: () -> Unit = {},
    private val interrupted: () -> Boolean = { false },
    private val markInterrupted: (Boolean) -> Unit = {},
) {
    private val mutableState = MutableStateFlow(CalibrationState())
    val state = mutableState.asStateFlow()
    val working get() = state.value.active || state.value.busy
    private var target: WatchCommandClient? = null
    private var movement: WatchCommand? = null
    private var generation = 0
    private var job: Job? = null
    private var timeout: Job? = null

    fun bind(watch: WatchCommandClient, capabilities: DialCapabilities) {
        disconnected()
        target = watch
        movement = HandCalibration.command(watch::hasCommand)
        val hands = HandCalibration.hands(capabilities)
        mutableState.value = CalibrationState(
            available = movement != null && hands.isNotEmpty(),
            canEnd = watch.hasCommand(WatchCommand.RECALIBRATE) && !watch.hasCommand(WatchCommand.SHOW_VIEW),
            needsRecovery = interrupted(),
            hands = hands,
        )
    }

    fun disconnected() {
        generation++
        job?.cancel()
        timeout?.cancel()
        target = null
        movement = null
        mutableState.value = CalibrationState()
    }

    fun clearMessage() {
        mutableState.value = state.value.copy(message = null)
    }

    fun start(): Boolean {
        if (!state.value.available || working || !eligible()) return false
        mutableState.value = state.value.copy(active = true)
        return write(WatchCommand.RECALIBRATE, { HandCalibration.mode(it, true) }) {
            markInterrupted(true)
            armTimeout()
        }
    }

    fun move(hand: CalibrationHand, increment: Int): Boolean {
        val command = movement ?: return false
        if (!state.value.active || state.value.ending || state.value.busy || hand !in state.value.hands ||
            increment !in HandCalibration.INCREMENTS
        ) {
            return false
        }
        return write(command, { HandCalibration.move(it, command, hand, increment) }) { armTimeout() }
    }

    /** Queue one end behind an already accepted start/movement instead of abandoning its uncertain write. */
    fun finish() {
        if (!state.value.active) return
        timeout?.cancel()
        mutableState.value = state.value.copy(ending = true)
        if (!state.value.busy) sendEnd()
    }

    suspend fun cleanup() {
        finish()
        while (state.value.active) {
            val pending = job ?: break
            pending.join()
        }
    }

    /** Explicit recovery after an interrupted connection, even when this process has no active session. */
    fun endWatchMode(): Boolean {
        if (!state.value.canEnd || state.value.busy) return false
        if (!state.value.active && !eligible()) return false
        mutableState.value = state.value.copy(active = true, ending = true)
        return sendEnd()
    }

    private fun sendEnd(): Boolean = write(WatchCommand.RECALIBRATE, { HandCalibration.mode(it, false) }) {
        timeout?.cancel()
        markInterrupted(false)
        mutableState.value = state.value.copy(active = false, ending = false, needsRecovery = false)
    }

    private fun armTimeout() {
        timeout?.cancel()
        if (state.value.ending) return
        val token = generation
        timeout = scope.launch {
            delay(INACTIVITY_TIMEOUT_MILLIS)
            if (token == generation) finish()
        }
    }

    private fun write(command: WatchCommand, encode: (Int) -> ByteArray, completed: () -> Unit): Boolean {
        val watch = target ?: return false
        if (state.value.busy) return false
        val token = generation
        fun current() = token == generation && target === watch
        mutableState.value = state.value.copy(busy = true, message = null)
        job = scope.launch {
            try {
                if (!current()) return@launch
                watch.send(command, encode)
                if (current()) completed()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (current()) {
                    disconnected()
                    mutableState.value = state.value.copy(message = R.string.calibration_failed)
                    failed(watch)
                }
            } finally {
                if (current()) {
                    mutableState.value = state.value.copy(busy = false)
                    if (state.value.active && state.value.ending) {
                        sendEnd()
                    } else if (!state.value.active) {
                        ended()
                    }
                }
            }
        }
        return true
    }

    companion object {
        internal const val INACTIVITY_TIMEOUT_MILLIS = 120_000L
    }
}
