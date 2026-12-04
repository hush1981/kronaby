package io.github.jonassjoh.kronaby.android.ui.schedules

import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.schedules.MIRROR_ALARM_ID
import io.github.jonassjoh.kronaby.android.schedules.ManagedSchedule
import io.github.jonassjoh.kronaby.android.schedules.ScheduleController
import io.github.jonassjoh.kronaby.android.schedules.ScheduleState
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.OfficialAppSwitch
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageEditor
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.designsystem.TimeSetting
import io.github.jonassjoh.kronaby.android.ui.designsystem.WeekdaySetting
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.schedules.MovingReminder
import io.github.jonassjoh.kronaby.core.schedules.WatchQuietHours
import io.github.jonassjoh.kronaby.core.schedules.WeeklyAlarm

private val AlarmDraftSaver = listSaver<List<WeeklyAlarm>, Int>(
    save = { alarms -> alarms.flatMap { listOf(it.id, it.minuteOfDay, it.weekdayMask, if (it.enabled) 1 else 0) } },
    restore = { values ->
        if (values.size % 4 != 0) null else values.chunked(4).map { WeeklyAlarm(it[0], it[1], it[2], it[3] == 1) }
    },
)

@Composable
internal fun rememberAlarmEditor(controller: ScheduleController, host: LabState, note: String? = null): PageEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    // Started over when edits go to another watch profile (see [note]).
    // Slot 8 is the phone's while mirrored and while its copy is still being removed.
    val phoneSlot = state.mirrorPhoneAlarm || state.mirrorRemoving
    var alarms by rememberSaveable(state.generation, note, stateSaver = AlarmDraftSaver) {
        mutableStateOf(state.alarms)
    }
    // Slot 8 turning the phone's (mirroring on, or its copy being removed) takes it out of the draft, so the copy
    // is never saved as an alarm of the page; other unsaved edits stay.
    LaunchedEffect(phoneSlot) {
        if (phoneSlot) alarms = alarms.filterNot { it.id == MIRROR_ALARM_ID }
    }
    var managed by rememberSaveable(state.generation) { mutableStateOf(state.manages(ManagedSchedule.ALARMS)) }
    val editable = host.hasSelectedWatch && !host.busy && host.activeAction == null && !state.busy

    // The copy of the phone's alarm belongs to the phone's clock app: it is not listed, and a save keeps it.
    // A copy being removed is not saved again.
    fun own(all: List<WeeklyAlarm>) = if (phoneSlot) all.filterNot { it.id == MIRROR_ALARM_ID } else all
    val mirrored = state.alarms.firstOrNull { it.id == MIRROR_ALARM_ID }.takeIf { state.mirrorPhoneAlarm }
    val ownAlarms = own(alarms)
    val slots = if (phoneSlot) WeeklyAlarm.MAX_ALARMS - 1 else WeeklyAlarm.MAX_ALARMS
    ScheduleFeedback(controller, state)
    return object : PageEditor {
        override val dirty = managed != state.manages(ManagedSchedule.ALARMS) ||
            (managed && ownAlarms != own(state.alarms))
        override val canSend = if (managed) {
            editable && state.canSetAlarms && host.connection == SessionState.READY
        } else {
            canRelease(host, state)
        }
        override fun save(): Boolean = if (managed) {
            controller.saveAlarms((ownAlarms + listOfNotNull(mirrored)).sortedBy { it.id })
        } else {
            controller.release(ManagedSchedule.ALARMS)
        }

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.menu_alarms))
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            ManagedSwitch(stringResource(R.string.alarm_managed), managed, canRelease(host, state)) { managed = it }
            if (!managed) return
            ScheduleAvailability(host, state.canSetAlarms)
            ownAlarms.forEach { alarm ->
                key(alarm.id) {
                    CompanionSection(stringResource(R.string.alarm_name, alarm.id)) {
                        CompanionSwitchRow(
                            stringResource(R.string.alarm_enabled),
                            "",
                            alarm.enabled,
                            editable,
                        ) { enabled ->
                            alarms = alarms.map { if (it.id == alarm.id) it.copy(enabled = enabled) else it }
                        }
                        TimeSetting(stringResource(R.string.alarm_time), alarm.minuteOfDay, editable) { minute ->
                            alarms = alarms.map { if (it.id == alarm.id) it.copy(minuteOfDay = minute) else it }
                        }
                        WeekdaySetting(alarm.weekdayMask, editable) { mask ->
                            alarms = alarms.map { if (it.id == alarm.id) it.copy(weekdayMask = mask) else it }
                        }
                        DestructiveRow(stringResource(R.string.alarm_remove), enabled = editable) {
                            alarms = alarms.filterNot { it.id == alarm.id }
                        }
                    }
                }
            }
            if (ownAlarms.size < slots) {
                CompanionRow(
                    stringResource(R.string.alarm_add),
                    enabled = editable,
                    onClick = {
                        val next = (1..slots).first { id -> ownAlarms.none { it.id == id } }
                        alarms = alarms + WeeklyAlarm(next, 7 * 60)
                    },
                    trailing = { CompanionIcon(CompanionSymbol.PLUS) },
                )
            }
            if (!dirty) {
                CompanionRow(
                    stringResource(if (state.alarmsConfigured) R.string.alarm_send_again else R.string.schedule_send),
                    enabled = canSend,
                    onClick = { save() },
                )
            }
            Text(stringResource(R.string.alarm_replace_notice))
            CompanionSwitchRow(
                stringResource(R.string.alarm_mirror),
                stringResource(R.string.alarm_mirror_description),
                state.mirrorPhoneAlarm,
                host.hasSelectedWatch && !state.busy,
            ) { controller.setMirrorPhoneAlarm(it) }
            if (mirrored != null) {
                val time = "%02d:%02d".format(mirrored.minuteOfDay / 60, mirrored.minuteOfDay % 60)
                Text(stringResource(R.string.alarm_mirror_current, time), style = MaterialTheme.typography.bodySmall)
            }
            val application = LocalContext.current.applicationContext as? KronabyApplication
            if (application != null && application.runtimes.size > 1 && state.mirrorPhoneAlarm) {
                var wornOnly by remember { mutableStateOf(application.alarmOnWornWatchOnly) }
                CompanionSwitchRow(
                    stringResource(R.string.alarm_worn_only),
                    stringResource(R.string.alarm_worn_only_description),
                    wornOnly,
                ) {
                    application.alarmOnWornWatchOnly = it
                    wornOnly = it
                }
            }
            CompanionSwitchRow(
                stringResource(R.string.alarm_follow),
                stringResource(R.string.alarm_follow_description),
                state.followWatchAlarm,
                host.hasSelectedWatch && !state.busy,
            ) { controller.setFollowWatchAlarm(it) }
        }
    }
}

@Composable
internal fun rememberMovingEditor(controller: ScheduleController, host: LabState): PageEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var enabled by rememberSaveable(state.generation) { mutableStateOf(state.reminder.enabled) }
    var managed by rememberSaveable(state.generation) { mutableStateOf(state.manages(ManagedSchedule.REMINDER)) }
    val editable = host.hasSelectedWatch && !host.busy && host.activeAction == null && !state.busy
    ScheduleFeedback(controller, state)
    return object : PageEditor {
        override val dirty = managed != state.manages(ManagedSchedule.REMINDER) ||
            (managed && enabled != state.reminder.enabled)
        override val canSend = if (managed) {
            editable && state.canSetReminder && host.connection == SessionState.READY
        } else {
            canRelease(host, state)
        }
        override fun save(): Boolean = if (managed) {
            controller.saveReminder(MovingReminder(enabled))
        } else {
            controller.release(ManagedSchedule.REMINDER)
        }

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.moving_heading))
            ManagedSwitch(stringResource(R.string.moving_managed), managed, canRelease(host, state)) { managed = it }
            if (!managed) return
            ScheduleAvailability(host, state.canSetReminder)
            CompanionSwitchRow(stringResource(R.string.moving_enabled), "", enabled, editable) { enabled = it }
            if (!dirty) {
                CompanionRow(
                    stringResource(
                        if (state.reminderConfigured) R.string.moving_send_again else R.string.schedule_send,
                    ),
                    enabled = canSend,
                    onClick = { save() },
                )
            }
        }
    }
}

@Composable
private fun ScheduleFeedback(controller: ScheduleController, state: ScheduleState) {
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            controller.clearMessage()
        }
    }
}

@Composable
internal fun rememberWatchQuietEditor(controller: ScheduleController, host: LabState): PageEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var enabled by rememberSaveable(state.generation) { mutableStateOf(state.quietHours.enabled) }
    var start by rememberSaveable(state.generation) { mutableStateOf(state.quietHours.startMinute) }
    var end by rememberSaveable(state.generation) { mutableStateOf(state.quietHours.endMinute) }
    var managed by rememberSaveable(state.generation) { mutableStateOf(state.manages(ManagedSchedule.QUIET_HOURS)) }
    val value = WatchQuietHours(enabled, start, end)
    val editable = host.hasSelectedWatch && !host.busy && host.activeAction == null && !state.busy
    ScheduleFeedback(controller, state)
    return object : PageEditor {
        override val dirty = managed != state.manages(ManagedSchedule.QUIET_HOURS) ||
            (managed && value != state.quietHours)
        override val canSend = if (managed) {
            editable && state.canSetQuietHours && host.connection == SessionState.READY
        } else {
            canRelease(host, state)
        }
        override fun save() =
            if (managed) controller.saveQuietHours(value) else controller.release(ManagedSchedule.QUIET_HOURS)

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.watch_quiet_title))
            ManagedSwitch(stringResource(R.string.watch_quiet_managed), managed, canRelease(host, state)) {
                managed = it
            }
            if (!managed) return
            ScheduleAvailability(host, state.canSetQuietHours)
            CompanionSwitchRow(stringResource(R.string.watch_quiet_enabled), "", enabled, editable) { enabled = it }
            TimeSetting(stringResource(R.string.notification_quiet_start), start, editable) { start = it }
            TimeSetting(stringResource(R.string.notification_quiet_end), end, editable) { end = it }
            Text(stringResource(R.string.watch_quiet_description))
            CompanionSwitchRow(
                stringResource(R.string.watch_quiet_mirror),
                stringResource(R.string.watch_quiet_mirror_description),
                state.mirrorPhoneDnd,
                host.hasSelectedWatch && !state.busy,
            ) { controller.setMirrorPhoneDnd(it) }
            if (!dirty) {
                CompanionRow(
                    stringResource(if (state.quietConfigured) R.string.watch_quiet_resend else R.string.schedule_send),
                    enabled = canSend,
                    onClick = { save() },
                )
            }
        }
    }
}

/** Off leaves the setting to another app, such as the official one: this app then never writes it to the watch. */
@Composable
private fun ManagedSwitch(title: String, managed: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    OfficialAppSwitch(title, stringResource(R.string.managed_description), managed, enabled, onChange)
}

// Turning management off only stores a local choice, so it needs no connection.
private fun canRelease(host: LabState, state: ScheduleState): Boolean =
    host.hasSelectedWatch && !host.busy && !state.busy

/** A standard row whose label uses the error colour, for actions that remove something. */
@Composable
private fun DestructiveRow(title: String, enabled: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.error
    CompanionRow(
        title = "",
        enabled = enabled,
        onClick = onClick,
        leading = {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) color else MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

@Composable
private fun ScheduleAvailability(host: LabState, supported: Boolean) {
    when {
        !host.hasSelectedWatch -> Text(stringResource(R.string.select_watch_to_assign))
        host.connection != SessionState.READY -> Text(stringResource(R.string.schedule_connect))
        !supported -> Text(stringResource(R.string.schedule_unsupported))
    }
}
