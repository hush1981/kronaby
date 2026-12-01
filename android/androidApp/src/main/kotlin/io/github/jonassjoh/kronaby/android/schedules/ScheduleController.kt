package io.github.jonassjoh.kronaby.android.schedules

import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import io.github.jonassjoh.kronaby.core.schedules.MovingReminder
import io.github.jonassjoh.kronaby.core.schedules.WatchQuietHours
import io.github.jonassjoh.kronaby.core.schedules.WeeklyAlarm
import io.github.jonassjoh.kronaby.core.schedules.validAlarmSchedule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ScheduleState(
    val generation: Int = 0,
    val alarms: List<WeeklyAlarm> = emptyList(),
    val alarmsConfigured: Boolean = false,
    val reminder: MovingReminder = MovingReminder(),
    val reminderConfigured: Boolean = false,
    val canSetAlarms: Boolean = false,
    val canSetReminder: Boolean = false,
    val quietHours: WatchQuietHours = WatchQuietHours(),
    val quietConfigured: Boolean = false,
    val canSetQuietHours: Boolean = false,
    val mirrorPhoneDnd: Boolean = false,
    val mirrorPhoneAlarm: Boolean = false,
    val followWatchAlarm: Boolean = false,
    val released: Set<ManagedSchedule> = ManagedSchedule.entries.toSet(),
    val busy: Boolean = false,
    val message: Int? = null,
) {
    fun manages(setting: ManagedSchedule): Boolean = setting !in released
}

/** Only explicit saves write schedules. Loading, binding and reconnecting never reconcile defaults. */
class ScheduleController(
    private val scope: CoroutineScope,
    private val eligible: () -> Boolean,
    private val failed: (WatchCommandClient) -> Unit,
    private val phoneDnd: () -> Boolean = { false },
    private val nextPhoneAlarm: () -> java.time.LocalDateTime? = { null },
    private val now: () -> java.time.LocalDateTime = { java.time.LocalDateTime.now() },
) {
    private var alarmMirrorJob: Job? = null

    // The mirrored alarm that was taken off the watch while it rang, and until when it stays off.
    private var silenced: WeeklyAlarm? = null
    private var silencedUntil: java.time.LocalDateTime? = null
    private var mirrorJob: Job? = null
    private val mutableState = MutableStateFlow(ScheduleState())
    val state = mutableState.asStateFlow()
    val working get() = state.value.busy
    private var watch: WatchCommandClient? = null
    private var preferences: SchedulePreferences? = null
    private var watchKey: String? = null
    private var ready = false
    private var job: Job? = null
    private var operation = 0

    fun load(store: ModulePreferences?, deviceKey: String?) {
        if (deviceKey == watchKey && (store == null) == (preferences == null)) return
        disconnected()
        watch = null
        watchKey = deviceKey
        preferences = store?.let(::SchedulePreferences)
        val alarms = preferences?.alarms()
        mutableState.value = ScheduleState(
            generation = state.value.generation + 1,
            alarms = alarms.orEmpty(),
            alarmsConfigured = alarms != null && preferences?.alarmsConfigured() == true,
            reminder = preferences?.reminder() ?: MovingReminder(),
            reminderConfigured = preferences?.reminderConfigured() == true,
            quietHours = preferences?.quietHours() ?: WatchQuietHours(),
            quietConfigured = preferences?.quietConfigured() == true,
            mirrorPhoneDnd = preferences?.mirrorPhoneDnd() == true,
            mirrorPhoneAlarm = preferences?.mirrorPhoneAlarm() == true,
            followWatchAlarm = preferences?.followWatchAlarm() == true,
            released = preferences?.let { store ->
                ManagedSchedule.entries.filterNot(store::managed).toSet()
            } ?: ManagedSchedule.entries.toSet(),
            message = if (preferences != null && alarms == null) R.string.schedule_invalid_storage else null,
        )
    }

    fun bind(target: WatchCommandClient) {
        disconnected()
        watch = target
    }

    fun ready() {
        val target = watch ?: return
        ready = true
        mutableState.value = state.value.copy(
            canSetAlarms = supports(target, WatchCommand.ALARMS),
            canSetReminder = supports(target, WatchCommand.STILLNESS),
            canSetQuietHours = supports(target, WatchCommand.DO_NOT_DISTURB),
        )
        if (state.value.mirrorPhoneDnd) phoneDndChanged()
        if (state.value.mirrorPhoneAlarm) phoneAlarmChanged()
    }

    /**
     * The phone's next alarm (Android only exposes the next one) is copied into watch alarm slot 8 for its
     * weekday and time, and updated or removed whenever Android's next alarm changes.
     */
    fun setMirrorPhoneAlarm(enabled: Boolean) {
        val store = preferences ?: return
        runCatching { store.saveMirrorPhoneAlarm(enabled) }
        mutableState.value = state.value.copy(mirrorPhoneAlarm = enabled)
        if (enabled) phoneAlarmChanged() else applyPhoneAlarm(null)
    }

    fun setFollowWatchAlarm(enabled: Boolean) {
        val store = preferences ?: return
        runCatching { store.saveFollowWatchAlarm(enabled) }
        mutableState.value = state.value.copy(followWatchAlarm = enabled)
    }

    fun phoneAlarmChanged() {
        if (state.value.mirrorPhoneAlarm) applyPhoneAlarm(nextPhoneAlarm())
    }

    /**
     * Ends the watch's ringing copy of the phone alarm: the phone's alarm was stopped or snoozed, or another watch
     * is the one being worn. The watch has no stop command for its own alarm; replacing the alarm list is what
     * ends it. Returns whether the watch is (about to be) ringing that copy.
     */
    fun silenceMirroredAlarm(): Boolean {
        if (!state.value.mirrorPhoneAlarm || ringingUntil() == null) return false
        applyPhoneAlarm(nextPhoneAlarm(), silence = true)
        return true
    }

    private fun applyPhoneAlarm(next: java.time.LocalDateTime?, silence: Boolean = false) {
        val current = state.value.alarms.firstOrNull { it.id == MIRROR_ALARM_ID }
        val others = state.value.alarms.filterNot { it.id == MIRROR_ALARM_ID }
        val mirrored = next?.let {
            WeeklyAlarm(MIRROR_ALARM_ID, it.hour * 60 + it.minute, 1 shl it.dayOfWeek.value)
        }
        val time = now()
        val ringingUntil = ringingUntil()
        // A weekly alarm is its own successor. Written while it rings, the watch could start it again, so it is
        // left out until the ringing time has passed.
        val postponed = silence && ringingUntil != null && mirrored == current
        if (postponed) {
            silenced = current
            silencedUntil = ringingUntil
        }
        val wanted = (others + listOfNotNull(mirrored?.takeUnless { postponed })).sortedBy { it.id }
        if (wanted == state.value.alarms) return
        val offUntil = silencedUntil?.takeIf { mirrored != null && mirrored == silenced && it.isAfter(time) }
        val wait = when {
            silence -> 0L
            offUntil != null -> java.time.Duration.between(time, offUntil).toMillis()
            else -> ringingMillis(next, ringingUntil)
        }
        alarmMirrorJob?.cancel()
        alarmMirrorJob = scope.launch {
            delay(wait)
            var attempts = 0
            // Unchanged by now: an earlier report of the same end has already written it.
            while (wanted != state.value.alarms && !saveAlarms(wanted)) {
                if (!state.value.canSetAlarms || ++attempts >= MIRROR_ATTEMPTS) return@launch
                delay(MIRROR_RETRY_MILLIS)
            }
            if (postponed && ringingUntil != null) {
                delay(java.time.Duration.between(now(), ringingUntil).toMillis().coerceAtLeast(0))
                phoneAlarmChanged()
            }
        }
    }

    /**
     * The end of the time in which the watch rings its copy of the phone alarm (it gives up after about 105 s),
     * or null when it is not ringing it now.
     */
    private fun ringingUntil(): java.time.LocalDateTime? {
        val current = state.value.alarms.firstOrNull { it.id == MIRROR_ALARM_ID && it.enabled } ?: return null
        val time = now()
        if (current.weekdayMask and (1 shl time.dayOfWeek.value) == 0) return null
        val started = time.toLocalDate().atStartOfDay().plusMinutes(current.minuteOfDay.toLong())
        val until = started.plusSeconds(RING_SECONDS)
        // The watch's clock may be a little ahead of the phone's.
        return until.takeUnless { time.isBefore(started.minusSeconds(RING_LEAD_SECONDS)) || !time.isBefore(until) }
    }

    /**
     * Android reports a new next alarm at the very moment the current one goes off, which is when the watch starts
     * the copy of it. Writing the alarm list then replaces the alarm the watch is ringing, so the write waits until
     * the watch has finished, but never past the next alarm.
     */
    private fun ringingMillis(next: java.time.LocalDateTime?, until: java.time.LocalDateTime?): Long {
        if (until == null) return 0
        val latest = next?.minusSeconds(RING_LEAD_SECONDS)?.takeIf { it.isBefore(until) } ?: until
        return java.time.Duration.between(now(), latest).toMillis().coerceAtLeast(0)
    }

    /**
     * Mirror the phone's Do Not Disturb to the watch: phone DND on → watch quiet hours 00:00–23:59, phone DND off →
     * the saved quiet hours (or off). Mirror writes are transient; the saved quiet hours are never changed by them.
     */
    fun setMirrorPhoneDnd(enabled: Boolean) {
        val store = preferences ?: return
        try {
            store.saveMirrorPhoneDnd(enabled)
        } catch (_: Exception) {
            mutableState.value = state.value.copy(message = R.string.schedule_release_failed)
            return
        }
        mutableState.value = state.value.copy(mirrorPhoneDnd = enabled)
        if (state.value.manages(ManagedSchedule.QUIET_HOURS)) mirror(if (enabled) phoneDnd() else false)
    }

    fun phoneDndChanged() {
        if (state.value.mirrorPhoneDnd && state.value.manages(ManagedSchedule.QUIET_HOURS)) mirror(phoneDnd())
    }

    private fun mirror(phoneActive: Boolean) {
        val value = when {
            phoneActive -> WatchQuietHours(true, 0, ALL_DAY_END)
            state.value.quietConfigured -> state.value.quietHours
            else -> WatchQuietHours(false)
        }
        mirrorJob?.cancel()
        mirrorJob = scope.launch {
            // Another watch operation may be running; try again shortly instead of dropping the change.
            repeat(MIRROR_ATTEMPTS) {
                if (!state.value.canSetQuietHours) return@launch
                if (write(WatchCommand.DO_NOT_DISTURB, value::packet, {}, { it }, announce = false)) return@launch
                delay(MIRROR_RETRY_MILLIS)
            }
        }
    }

    fun disconnected() {
        operation++
        val wasWorking = working
        ready = false
        job?.cancel()
        mutableState.value = state.value.copy(
            busy = false,
            canSetAlarms = false,
            canSetReminder = false,
            canSetQuietHours = false,
            message = if (wasWorking) R.string.schedule_write_uncertain else state.value.message,
        )
    }

    fun clearMessage() {
        mutableState.value = state.value.copy(message = null)
    }

    fun saveAlarms(alarms: List<WeeklyAlarm>): Boolean {
        val snapshot = alarms.toList()
        if (!validAlarmSchedule(snapshot)) {
            mutableState.value = state.value.copy(message = R.string.alarm_invalid)
            return false
        }
        return write(
            WatchCommand.ALARMS,
            { WatchProtocol.alarms(it, snapshot) },
            { it.saveAlarms(snapshot) },
            { it.copy(alarms = snapshot, alarmsConfigured = true, released = it.released - ManagedSchedule.ALARMS) },
        )
    }

    fun saveReminder(reminder: MovingReminder): Boolean = write(
        WatchCommand.STILLNESS,
        { WatchProtocol.stillness(it, reminder) },
        { it.saveReminder(reminder) },
        { it.copy(reminder = reminder, reminderConfigured = true, released = it.released - ManagedSchedule.REMINDER) },
    )

    fun saveQuietHours(value: WatchQuietHours): Boolean {
        if (!value.valid) {
            mutableState.value = state.value.copy(message = R.string.notification_quiet_invalid)
            return false
        }
        return write(
            WatchCommand.DO_NOT_DISTURB,
            value::packet,
            { it.saveQuietHours(value) },
            {
                it.copy(
                    quietHours = value,
                    quietConfigured = true,
                    released = it.released - ManagedSchedule.QUIET_HOURS,
                )
            },
        )
    }

    /** Stops this app from writing the setting; the saved choices are kept for when it is managed again. */
    fun release(setting: ManagedSchedule): Boolean {
        val store = preferences ?: return false
        if (working) return false
        try {
            store.saveManaged(setting, false)
        } catch (_: Exception) {
            mutableState.value = state.value.copy(message = R.string.schedule_release_failed)
            return false
        }
        mutableState.value =
            state.value.copy(released = state.value.released + setting, message = R.string.schedule_sent)
        return true
    }

    private fun write(
        command: WatchCommand,
        encode: (Int) -> ByteArray,
        persist: (SchedulePreferences) -> Unit,
        accept: (ScheduleState) -> ScheduleState,
        announce: Boolean = true,
    ): Boolean {
        val target = watch ?: return false
        val store = preferences ?: return false
        if (!ready || working || !eligible() || !supports(target, command)) return false
        val generation = state.value.generation
        val token = ++operation
        mutableState.value = state.value.copy(busy = true, message = null)
        job = scope.launch {
            var sent = false
            try {
                if (watch !== target || token != operation || !ready || !eligible()) return@launch
                target.send(command, encode)
                sent = true
                if (watch !== target || token != operation || !ready || preferences !== store) return@launch
                persist(store)
                mutableState.value = accept(state.value).let {
                    if (announce) it.copy(message = R.string.schedule_sent) else it
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (watch === target && token == operation && state.value.generation == generation) {
                    mutableState.value = state.value.copy(
                        message = if (sent) R.string.schedule_storage_failed else R.string.schedule_write_uncertain,
                    )
                    if (!sent) failed(target)
                }
            } finally {
                if (token == operation && state.value.generation == generation) {
                    mutableState.value = state.value.copy(busy = false)
                }
            }
        }
        return true
    }

    // Watches with a display use show_view; these packets belong to the hybrid (hands-only) path.
    private fun supports(target: WatchCommandClient, command: WatchCommand): Boolean =
        target.hasCommand(command) && !target.hasCommand(WatchCommand.SHOW_VIEW)

    private companion object {
        const val ALL_DAY_END = 23 * 60 + 59
        const val MIRROR_ALARM_ID = WeeklyAlarm.MAX_ALARMS
        const val MIRROR_ATTEMPTS = 10
        const val MIRROR_RETRY_MILLIS = 1500L
        const val RING_SECONDS = 150L
        const val RING_LEAD_SECONDS = 30L
    }
}
