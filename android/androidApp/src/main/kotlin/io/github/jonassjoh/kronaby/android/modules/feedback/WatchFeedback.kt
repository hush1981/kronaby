package io.github.jonassjoh.kronaby.android.modules.feedback

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** Optional feedback shared by network modules. A BLE failure is separate from the HTTP result. */
suspend fun sendWatchFeedback(watch: WatchCommandClient, count: Int, eligible: () -> Boolean, failed: () -> Unit) {
    val pulses = count.coerceIn(0, WatchProtocol.MAX_VIBRATION_PULSES)
    if (pulses == 0 || !watch.hasCommand(WatchCommand.VIBRATOR_START)) return
    coroutineContext.ensureActive()
    if (!eligible()) return
    try {
        watch.send(WatchCommand.VIBRATOR_START) { WatchProtocol.feedbackVibrations(it, pulses) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        failed()
        return
    }
    // Keep successive feedback stages from replacing a pattern that is still playing.
    delay(WatchProtocol.feedbackDurationMillis(pulses))
}

/** Fork: plays a custom on/off pattern instead of plain pulses. */
suspend fun sendWatchPattern(
    watch: WatchCommandClient,
    pattern: List<Int>,
    eligible: () -> Boolean,
    failed: () -> Unit,
) {
    if (!watch.hasCommand(WatchCommand.VIBRATOR_START)) return
    coroutineContext.ensureActive()
    if (!eligible()) return
    try {
        watch.send(WatchCommand.VIBRATOR_START) { WatchProtocol.customVibration(it, pattern) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        failed()
        return
    }
    delay(io.github.jonassjoh.kronaby.core.protocol.VibrationPattern.durationMillis(pattern))
}
