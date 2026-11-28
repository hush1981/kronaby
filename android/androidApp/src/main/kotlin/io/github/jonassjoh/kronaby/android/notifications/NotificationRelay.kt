package io.github.jonassjoh.kronaby.android.notifications

import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchPattern
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.notifications.NotificationEvent
import io.github.jonassjoh.kronaby.core.notifications.NotificationPolicy
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.protocol.VibrationPattern
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** Captured notifications are ephemeral; this controller never connects a watch or queues a backlog. */
class NotificationRelay(
    private val store: NotificationSettingsStore,
    ownPackage: String,
    private val scope: CoroutineScope,
    private val watch: () -> WatchCommandClient?,
    private val eligible: () -> Boolean,
    private val accessGranted: () -> Boolean,
    private val elapsedMillis: () -> Long,
    private val localTime: () -> LocalDateTime,
    private val phoneDnd: () -> Boolean,
    private val failed: (WatchCommandClient) -> Unit,
    ringingWithPermission: () -> Boolean = { false },
    private val showHands: suspend (HandAngles) -> Boolean = { false },
    private val restoreHands: suspend () -> Unit = {},
) {
    private val policy = NotificationPolicy(ownPackage)

    // Shared by all watch slots (fork): the settings file is the same, so one edit applies to every watch.
    private val mutableSettings = sharedSettings ?: MutableStateFlow(store.load()).also { sharedSettings = it }
    val settings = mutableSettings.asStateFlow()
    private val mutableConnected = MutableStateFlow(false)
    val connected = mutableConnected.asStateFlow()
    private var job: Job? = null
    private val calls = CallAlertRelay(
        scope, watch, { eligible() && job?.isActive != true }, ringingWithPermission,
        { settings.value }, localTime, phoneDnd, elapsedMillis, failed,
    )
    val working get() = job?.isActive == true || calls.working

    fun callStateChanged(ringing: Boolean) = calls.changed(ringing)

    fun configure(settings: NotificationSettings) {
        store.save(settings)
        mutableSettings.value = settings
        cancelPending()
    }

    fun listenerConnected(existing: List<NotificationEvent>) {
        cancelPending()
        policy.reset()
        existing.forEach(policy::remember)
        mutableConnected.value = true
    }

    fun listenerDisconnected() {
        mutableConnected.value = false
        cancelPending()
        policy.reset()
    }

    fun removed(key: String) = policy.removed(key)

    fun cancelPending() {
        job?.cancel()
        calls.cancel()
    }

    fun posted(event: NotificationEvent) {
        val target = watch()
        val now = localTime()
        val pulses = policy.select(
            event,
            settings.value,
            elapsedMillis(),
            now.hour * 60 + now.minute,
            now.dayOfWeek.value,
            phoneDnd(),
            target != null && target.hasCommand(WatchCommand.VIBRATOR_START) &&
                connected.value && accessGranted() && eligible() && !working,
        ) ?: return
        if (target == null) return
        val hands = settings.value.handsFor(event.packageName, event.senders)
        val seconds = settings.value.handSeconds
        val pattern = settings.value.patterns[event.packageName]?.let(VibrationPattern::parse)
        job = scope.launch {
            if (pattern != null) {
                sendWatchPattern(
                    target,
                    pattern,
                    eligible = { watch() === target && connected.value && accessGranted() && eligible() },
                    failed = { failed(target) },
                )
            } else {
                sendWatchFeedback(
                    target,
                    pulses,
                    eligible = {
                        val current = localTime()
                        watch() === target && connected.value && accessGranted() && eligible() &&
                            settings.value.apps[event.packageName] == pulses &&
                            settings.value.permits(
                                current.hour * 60 + current.minute,
                                current.dayOfWeek.value,
                                phoneDnd(),
                            )
                    },
                    failed = { failed(target) },
                )
            }
            if (hands == null || watch() !== target || !connected.value) return@launch
            var shown = false
            try {
                shown = showHands(hands.angles())
                if (shown) delay(seconds * MILLIS_PER_SECOND)
            } finally {
                if (shown) withContext(NonCancellable) { restoreHands() }
            }
        }
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
        var sharedSettings: MutableStateFlow<NotificationSettings>? = null
    }
}
