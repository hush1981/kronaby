package io.github.jonassjoh.kronaby.android.notifications

import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.notifications.NotificationEvent
import io.github.jonassjoh.kronaby.core.notifications.NotificationPolicy
import io.github.jonassjoh.kronaby.core.notifications.NotificationSettings
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
) {
    private val policy = NotificationPolicy(ownPackage)
    private val mutableSettings = MutableStateFlow(store.load())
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
        job = scope.launch {
            sendWatchFeedback(
                target,
                pulses,
                eligible = {
                    val current = localTime()
                    watch() === target && connected.value && accessGranted() && eligible() &&
                        settings.value.apps[event.packageName] == pulses &&
                        settings.value.permits(current.hour * 60 + current.minute, current.dayOfWeek.value, phoneDnd())
                },
                failed = { failed(target) },
            )
        }
    }
}
