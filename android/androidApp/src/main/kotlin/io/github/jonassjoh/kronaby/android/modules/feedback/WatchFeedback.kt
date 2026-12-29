package io.github.jonassjoh.kronaby.android.modules.feedback

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.VibrationPattern
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Optional feedback shared by network modules. A BLE failure is separate from the HTTP result. Returns false only
 * when the write failed.
 */
suspend fun sendWatchFeedback(
    watch: WatchCommandClient,
    count: Int,
    eligible: () -> Boolean,
    failed: () -> Unit,
): Boolean {
    val pulses = count.coerceIn(0, WatchProtocol.MAX_VIBRATION_PULSES)
    return pulses == 0 || sendWatchPulses(watch, pulses, eligible, failed)
}

/**
 * Plain pulses, also more than one write holds (an app's number goes up to 12): several patterns one after the other.
 * Returns false only when a write failed.
 */
suspend fun sendWatchPulses(
    watch: WatchCommandClient,
    count: Int,
    eligible: () -> Boolean,
    failed: () -> Unit,
): Boolean {
    if (!watch.hasCommand(WatchCommand.VIBRATOR_START)) return true
    val groups = WatchProtocol.pulseGroups(count.coerceIn(1, WatchProtocol.MAX_VIBRATION_PULSES * 2))
    groups.forEachIndexed { index, pulses ->
        if (index > 0) delay(WatchProtocol.feedbackGroupPauseMillis)
        val written = vibrate(eligible, failed, WatchProtocol.feedbackDurationMillis(pulses)) {
            watch.send(WatchCommand.VIBRATOR_START) { WatchProtocol.feedbackVibrations(it, pulses) }
        }
        if (!written) return false
    }
    return true
}

/** Plays a custom on/off pattern instead of plain pulses. Returns false only when the write failed. */
suspend fun sendWatchPattern(
    watch: WatchCommandClient,
    pattern: List<Int>,
    eligible: () -> Boolean,
    failed: () -> Unit,
): Boolean {
    if (!watch.hasCommand(WatchCommand.VIBRATOR_START)) return true
    for ((part, pauseMillis) in WatchProtocol.patternParts(pattern)) {
        val written = vibrate(eligible, failed, VibrationPattern.durationMillis(part) + pauseMillis) {
            watch.send(WatchCommand.VIBRATOR_START) { WatchProtocol.customVibration(it, part) }
        }
        if (!written) return false
    }
    return true
}

private suspend fun vibrate(
    eligible: () -> Boolean,
    failed: () -> Unit,
    durationMillis: Long,
    write: suspend () -> Unit,
): Boolean {
    coroutineContext.ensureActive()
    if (!eligible()) return true
    // Cancelling a GATT write half way closes the link, so a stop only takes effect after the write.
    val written = withContext(NonCancellable) {
        try {
            write()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }
    if (!written) {
        failed()
        return false
    }
    // Keep successive feedback stages from replacing a pattern that is still playing.
    delay(durationMillis)
    return true
}
