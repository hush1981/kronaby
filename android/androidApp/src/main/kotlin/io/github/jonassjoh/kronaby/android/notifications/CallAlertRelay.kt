package io.github.jonassjoh.kronaby.android.notifications

import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.notifications.HandTarget
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/**
 * Phone-side pulses, and the main hands while the phone rings. Does not write call state or replace autonomous
 * watch alert assignments. The caller's name and number are held in memory only and never logged.
 */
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
    private val epochMillis: () -> Long = System::currentTimeMillis,
    private val showHands: suspend (HandAngles) -> Boolean = { false },
    private val restoreHands: suspend () -> Unit = {},
    private val callerNumber: () -> String? = { null },
    // The call rule that fits these names.
    private val callRule: (List<String>) -> String? = { settings().callRuleFor(it) },
) {
    private var ringing = false
    private var job: Job? = null
    private var generation = 0
    private var pulsing = false
    private var restoring = 0

    // The phone app's call notification and the names on it (caller, or the number for an unknown one).
    private var callerKey: String? = null
    private var caller: List<String> = emptyList()

    /** A pulse is being written or the hands are being put back; the hands shown while ringing do not count. */
    val working get() = pulsing || restoring > 0

    fun cancel() {
        generation++
        job?.cancel()
        pulsing = false
    }

    /** May come before or after the phone starts ringing; the hands follow at the next pulses. */
    fun named(key: String, names: List<String>) {
        callerKey = key
        caller = names
    }

    fun forgotten(key: String) {
        if (key != callerKey) return
        callerKey = null
        caller = emptyList()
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
        job = scope.launch(SendReason(SendSource.CALL)) {
            var shown: HandTarget? = null
            try {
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
                    pulsing = true
                    try {
                        sendWatchFeedback(
                            target,
                            settings().callPulses,
                            eligible = {
                                token == generation && watch() === target && ringingWithPermission() &&
                                    permitted() &&
                                    eligible()
                            },
                            failed = {
                                cancel()
                                failed(target)
                            },
                        )
                    } finally {
                        if (token == generation) pulsing = false
                    }
                    // After the pulses, like a notification's hands. A caller named later moves them.
                    val wanted = settings().callHandsWith(callRule(caller + listOfNotNull(callerNumber())))
                    if (wanted != null && wanted != shown && token == generation && watch() === target) {
                        // Cancelling a GATT write half way closes the link, so a stop takes effect after it.
                        withContext(NonCancellable) {
                            try {
                                if (showHands(wanted.angles())) shown = wanted
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                cancel()
                                failed(target)
                            }
                        }
                    }
                }
            } finally {
                if (shown != null) {
                    restoring++
                    try {
                        withContext(NonCancellable) { restoreHands() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed(target)
                    } finally {
                        restoring--
                    }
                }
            }
        }
    }

    private fun permitted(): Boolean {
        val now = localTime()
        return settings().permitsCalls(now.hour * 60 + now.minute, now.dayOfWeek.value, phoneDnd(), epochMillis())
    }

    companion object {
        const val MAX_ATTEMPTS = 30
        const val INTERVAL_MILLIS = 3_000L
        const val MAX_DURATION_MILLIS = MAX_ATTEMPTS * INTERVAL_MILLIS
    }
}
