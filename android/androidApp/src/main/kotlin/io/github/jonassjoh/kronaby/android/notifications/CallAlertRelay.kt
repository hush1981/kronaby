package io.github.jonassjoh.kronaby.android.notifications

import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** Phone-side pulses only. Does not write call state or replace autonomous watch alert assignments. */
internal class CallAlertRelay(
    private val scope: CoroutineScope,
    private val watch: () -> WatchCommandClient?,
    private val eligible: () -> Boolean,
    private val ringingWithPermission: () -> Boolean,
    private val settings: () -> NotificationSettings,
    private val localTime: () -> LocalDateTime,
    private val phoneDnd: () -> Boolean,
    private val elapsedMillis: () -> Long,
    private val failed: (WatchCommandClient) -> Unit,
) {
    private var ringing = false
    private var job: Job? = null
    private var generation = 0
    var working = false
        private set

    fun cancel() {
        generation++
        job?.cancel()
        working = false
    }

    fun changed(isRinging: Boolean) {
        if (ringing == isRinging) return
        ringing = isRinging
        cancel()
        if (!ringing) return
        val target = watch() ?: return
        if (!target.hasCommand(WatchCommand.VIBRATOR_START) || !permitted() || !ringingWithPermission()) return
        val token = generation
        val started = elapsedMillis()
        job = scope.launch {
            var nextAttempt = started
            repeat(MAX_ATTEMPTS) { attempt ->
                if (attempt > 0) {
                    delay((nextAttempt - elapsedMillis()).coerceAtLeast(0))
                }
                nextAttempt = elapsedMillis() + INTERVAL_MILLIS
                if (token != generation || watch() !== target || !ringingWithPermission() || !permitted() ||
                    elapsedMillis() - started >= MAX_DURATION_MILLIS
                ) {
                    return@launch
                }
                // Busy intervals are dropped; do not queue bursts or reserve the host during the repeat delay.
                if (!eligible()) return@repeat
                working = true
                try {
                    sendWatchFeedback(
                        target,
                        settings().callPulses,
                        eligible = {
                            token == generation && watch() === target && ringingWithPermission() && permitted() &&
                                eligible()
                        },
                        failed = {
                            cancel()
                            failed(target)
                        },
                    )
                } finally {
                    if (token == generation) working = false
                }
            }
        }
    }

    private fun permitted(): Boolean {
        val now = localTime()
        return settings().permitsCalls(now.hour * 60 + now.minute, now.dayOfWeek.value, phoneDnd())
    }

    companion object {
        const val MAX_ATTEMPTS = 30
        const val INTERVAL_MILLIS = 3_000L
        const val MAX_DURATION_MILLIS = MAX_ATTEMPTS * INTERVAL_MILLIS
    }
}
