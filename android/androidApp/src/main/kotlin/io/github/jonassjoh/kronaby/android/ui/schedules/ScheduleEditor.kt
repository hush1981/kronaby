package io.github.jonassjoh.kronaby.android.ui.schedules

import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.schedules.ScheduleController
import io.github.jonassjoh.kronaby.android.schedules.ScheduleState
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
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
internal fun rememberAlarmEditor(controller: ScheduleController, host: LabState): PageEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var alarms by rememberSaveable(state.generation, stateSaver = AlarmDraftSaver) { mutableStateOf(state.alarms) }
    val editable = host.hasSelectedWatch && !host.busy && host.activeAction == null && !state.busy
    ScheduleFeedback(controller, state)
    return object : PageEditor {
        override val dirty = alarms != state.alarms
        override val canSend = editable && state.canSetAlarms && host.connection == SessionState.READY
        override fun save(): Boolean = controller.saveAlarms(alarms)

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.menu_alarms))
            ScheduleAvailability(host, state.canSetAlarms)
            alarms.forEach { alarm ->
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
            if (alarms.size < WeeklyAlarm.MAX_ALARMS) {
                CompanionRow(
                    stringResource(R.string.alarm_add),
                    enabled = editable,
                    onClick = {
                        val next = (1..WeeklyAlarm.MAX_ALARMS).first { id -> alarms.none { it.id == id } }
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
        }
    }
}

@Composable
internal fun rememberMovingEditor(controller: ScheduleController, host: LabState): PageEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var enabled by rememberSaveable(state.generation) { mutableStateOf(state.reminder.enabled) }
    val editable = host.hasSelectedWatch && !host.busy && host.activeAction == null && !state.busy
    ScheduleFeedback(controller, state)
    return object : PageEditor {
        override val dirty = enabled != state.reminder.enabled
        override val canSend = editable && state.canSetReminder && host.connection == SessionState.READY
        override fun save(): Boolean = controller.saveReminder(MovingReminder(enabled))

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.moving_heading))
            ScheduleAvailability(host, state.canSetReminder)
            CompanionSwitchRow(stringResource(R.string.moving_enabled), "", enabled, editable) { enabled = it }
            if (!dirty) {
                CompanionRow(
                    stringResource(if (state.reminderConfigured) R.string.moving_send_again else R.string.schedule_send),
                    enabled = canSend,
                    onClick = { save() },
                )
            }
            Text(stringResource(R.string.moving_preset))
            Text(stringResource(R.string.schedule_existing_alerts))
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
    val value = WatchQuietHours(enabled, start, end)
    val editable = host.hasSelectedWatch && !host.busy && host.activeAction == null && !state.busy
    ScheduleFeedback(controller, state)
    return object : PageEditor {
        override val dirty = value != state.quietHours
        override val canSend = editable && state.canSetQuietHours && host.connection == SessionState.READY
        override fun save() = controller.saveQuietHours(value)

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.watch_quiet_title))
            ScheduleAvailability(host, state.canSetQuietHours)
            CompanionSwitchRow(stringResource(R.string.watch_quiet_enabled), "", enabled, editable) { enabled = it }
            TimeSetting(stringResource(R.string.notification_quiet_start), start, editable) { start = it }
            TimeSetting(stringResource(R.string.notification_quiet_end), end, editable) { end = it }
            Text(stringResource(R.string.watch_quiet_description))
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
                color = if (enabled) color else color.copy(alpha = DISABLED_ALPHA),
            )
        },
    )
}

private const val DISABLED_ALPHA = 0.38f

@Composable
private fun ScheduleAvailability(host: LabState, supported: Boolean) {
    when {
        !host.hasSelectedWatch -> Text(stringResource(R.string.select_watch_to_assign))
        host.connection != SessionState.READY -> Text(stringResource(R.string.schedule_connect))
        !supported -> Text(stringResource(R.string.schedule_unsupported))
    }
}
