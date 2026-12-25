package io.github.jonassjoh.kronaby.android.ui.diagnostics

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.ui.actions.defaultModuleTitle
import io.github.jonassjoh.kronaby.android.ui.actions.moduleTitle
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.history.HandChange
import io.github.jonassjoh.kronaby.core.history.SentEntry
import io.github.jonassjoh.kronaby.core.history.SentFaces
import io.github.jonassjoh.kronaby.core.history.SentKind
import io.github.jonassjoh.kronaby.core.history.SentRecord
import io.github.jonassjoh.kronaby.core.history.SentSubject
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Times of day the way the phone shows them. Entries often lie seconds apart, so theirs carry the seconds. */
internal class SentTimes(context: Context) {
    val locale: Locale = context.resources.configuration.locales[0]
    private val secondsPattern =
        DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hms" else "hms")
    private val phoneTime = SimpleDateFormat(secondsPattern, locale)
    private val exactTime = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    // Times that are only a number of minutes or seconds after midnight belong to no zone.
    private val secondOfDay = SimpleDateFormat(secondsPattern, locale).apply { timeZone = UTC }
    private val minuteOfDay = DateFormat.getTimeFormat(context).apply { timeZone = UTC }

    fun time(atMillis: Long): String = phoneTime.format(Date(atMillis))

    fun exactly(atMillis: Long): String = exactTime.format(Date(atMillis))

    fun ofSecond(second: Int): String = secondOfDay.format(Date(second * MILLIS_PER_SECOND))

    fun ofMinute(minute: Int): String = minuteOfDay.format(Date(minute * SECONDS_PER_MINUTE * MILLIS_PER_SECOND))

    private companion object {
        val UTC: TimeZone = TimeZone.getTimeZone("UTC")
    }
}

@Composable
internal fun kindLabel(kind: SentKind): String = stringResource(
    when (kind) {
        SentKind.HANDS -> R.string.sent_hands
        SentKind.VIBRATION -> R.string.vibration_heading
        SentKind.OTHER -> R.string.sent_other
    },
)

/** What was sent, in a few words. */
@Composable
internal fun entryTitle(entry: SentEntry, times: SentTimes): String {
    val first = entry.records.first()
    return when (entry.subject) {
        SentSubject.FACES -> handsTitle(entry)

        SentSubject.CLOCK -> entry.clockSecond?.let { stringResource(R.string.sent_clock, times.ofSecond(it)) }
            ?: first.text

        SentSubject.CALIBRATION -> calibrationTitle(first)

        SentSubject.VIBRATION -> pluralStringResource(R.plurals.sent_pulses, entry.pulses, entry.pulses)

        SentSubject.VIBRATION_STOP -> stringResource(R.string.sent_vibration_stopped)

        SentSubject.ALERT_PATTERNS -> stringResource(R.string.sent_alert_patterns)

        SentSubject.SETTING -> settingTitle(first, times)

        SentSubject.READ -> stringResource(
            if (entry.records.all { it.command == WatchCommand.STEPS_DAY }) {
                R.string.sent_steps_read
            } else {
                R.string.sent_read
            },
        )
    }
}

@Composable
private fun handsTitle(entry: SentEntry): String = when (val change = entry.handChange) {
    is HandChange.Main -> {
        val hour = dialMark(change.hands.hour)
        val minute = dialMark(change.hands.minute)
        when {
            entry.times > 1 -> pluralStringResource(R.plurals.sent_hands_moved, entry.times, entry.times)
            hour == minute -> stringResource(R.string.sent_hands_both, hour)
            else -> stringResource(R.string.sent_hands_to, hour, minute)
        }
    }

    HandChange.Back -> stringResource(R.string.sent_back)

    is HandChange.Small -> {
        val positions = change.degrees.entries.toList()
        if (positions.size == 1) {
            stringResource(R.string.sent_small_dial, positions[0].key, "${positions[0].value}°")
        } else {
            stringResource(R.string.sent_small_dials, "${positions[0].value}°", "${positions[1].value}°")
        }
    }

    HandChange.None -> stringResource(R.string.sent_face)
}

/** A main hand's position: the hour it points to, or the angle between two hours. */
internal fun dialMark(degrees: Int): String = when {
    degrees % DEGREES_PER_HOUR != 0 -> "$degrees°"
    degrees == 0 -> "12"
    else -> "${degrees / DEGREES_PER_HOUR}"
}

@Composable
private fun calibrationTitle(record: SentRecord): String {
    val numbers = record.numbers.orEmpty()
    return when {
        record.command == WatchCommand.RECALIBRATE && numbers.size == 1 ->
            stringResource(if (numbers[0] == 1) R.string.sent_calibration_started else R.string.sent_calibration_ended)

        record.command == WatchCommand.RECALIBRATE_HAND && numbers.size == 3 ->
            handMove(numbers[0], numbers[1], numbers[2])

        // Main dial's two hands, then two for every small dial.
        record.command == WatchCommand.RECALIBRATE_MOVE && numbers.size == 2 && numbers[0] >= 0 ->
            handMove(numbers[0] / 2, numbers[0] % 2, numbers[1])

        else -> record.text
    }
}

@Composable
private fun handMove(face: Int, hand: Int, steps: Int): String {
    val handName = stringResource(
        when {
            face > 0 -> R.string.calibration_single_hand
            hand == 0 -> R.string.calibration_hour_hand
            else -> R.string.calibration_minute_hand
        },
    )
    val signed = if (steps > 0) "+$steps" else "$steps"
    return stringResource(
        R.string.sent_value,
        stringResource(R.string.calibration_hand_label, faceLabel(face), handName),
        signed,
    )
}

@Composable
private fun settingTitle(record: SentRecord, times: SentTimes): String {
    val numbers = record.numbers ?: return record.text
    val off = stringResource(R.string.sent_off)

    @Composable
    fun labelled(label: Int, value: String) = stringResource(R.string.sent_value, stringResource(label), value)
    return when (record.command) {
        WatchCommand.ALARMS -> {
            val alarms = numbers.chunked(ALARM_NUMBERS).filter { it.size == ALARM_NUMBERS }
                .map { (hour, minute) -> times.ofMinute(hour * MINUTES_PER_HOUR + minute) }
            labelled(R.string.menu_alarms, alarms.distinct().joinToString().ifEmpty { off })
        }

        WatchCommand.DO_NOT_DISTURB -> labelled(
            R.string.watch_quiet_title,
            if (numbers.size == QUIET_NUMBERS && numbers[0] == 1) {
                times.ofMinute(numbers[1] * MINUTES_PER_HOUR + numbers[2]) + "–" +
                    times.ofMinute(numbers[3] * MINUTES_PER_HOUR + numbers[4])
            } else {
                off
            },
        )

        WatchCommand.STILLNESS ->
            labelled(R.string.moving_heading, if (numbers.any { it != 0 }) stringResource(R.string.sent_on) else off)

        WatchCommand.STEPS_TARGET ->
            labelled(R.string.activity_goal, numbers.joinToString { NumberFormat.getInstance(times.locale).format(it) })

        WatchCommand.ALERT_ASSIGN -> stringResource(R.string.alerts_own_heading)

        WatchCommand.TRIGGERS -> stringResource(R.string.sent_pusher_mode)

        WatchCommand.ONBOARDING_DONE -> stringResource(R.string.sent_setup_finished)

        else -> record.text
    }
}

/** What made the app send an entry; null when it is not known. */
@Composable
internal fun triggerText(reason: SendReason?, modules: List<WatchModule>, appLabels: Map<String, String>): String? {
    val detail = reason?.detail.orEmpty()
    val app = appLabels[detail] ?: detail
    val label = when (reason?.source) {
        null -> return null
        SendSource.ACTION -> return actionTitle(detail, modules)
        SendSource.NOTIFICATION -> return stringResource(R.string.sent_by_notification, app)
        SendSource.NOTIFICATION_REMINDER -> return stringResource(R.string.sent_by_reminder, app)
        SendSource.NOTIFICATION_TEST -> return stringResource(R.string.sent_by_test, app)
        SendSource.CONNECTION -> R.string.sent_by_connection
        SendSource.DISCONNECT -> R.string.sent_by_disconnect
        SendSource.WATCH_FACE -> R.string.menu_watch_face
        SendSource.APP -> R.string.sent_by_app
        SendSource.CALL -> R.string.notification_calls
        SendSource.LOW_PHONE_BATTERY -> R.string.sent_by_phone_battery
        SendSource.LOW_WATCH_BATTERY -> R.string.alerts_watch_battery
        SendSource.HOURLY_CHIME -> R.string.alerts_chime
        SendSource.DRINK_REMINDER -> R.string.reminders_drink
        SendSource.MOVE_REMINDER -> R.string.reminders_move
        SendSource.SCHEDULES -> R.string.sent_by_schedules
        SendSource.PHONE_ALARM -> R.string.sent_by_phone_alarm
        SendSource.ACTIVITY -> R.string.menu_activity
        SendSource.CALIBRATION -> R.string.calibration_title
        SendSource.FIND_WATCH -> R.string.find_watch
        SendSource.AUTOMATION -> R.string.automation_heading
    }
    return stringResource(label)
}

/** The action's own title. One that was removed meanwhile still has the name of its kind. */
@Composable
private fun actionTitle(name: String, modules: List<WatchModule>): String {
    modules.firstOrNull { it.action.name == name }?.let { return moduleTitle(it) }
    val kind = runCatching { WatchAction.valueOf(name).base }.getOrNull()
    return modules.firstOrNull { it.action == kind }?.let { defaultModuleTitle(it) } ?: name
}

/** One line per dial that changed, "old → new"; with nothing changed, what every known dial was told to show. */
@Composable
internal fun faceLines(entry: SentEntry, watch: DrawnWatch): List<String> {
    val faces = 0 until watch.faces.coerceAtMost(entry.after.modes.size)
    val changed = faces.filter {
        entry.before.modes[it] != entry.after.modes[it] || entry.before.fixed(it) != entry.after.fixed(it)
    }
    if (changed.isEmpty()) {
        return faces.filter { entry.after.modes[it] != null }.map { index ->
            stringResource(R.string.sent_value, faceLabel(index), faceContent(entry.after, index))
        }
    }
    return changed.map { index ->
        stringResource(
            R.string.sent_change,
            faceLabel(index),
            faceContent(entry.before, index),
            faceContent(entry.after, index),
        )
    }
}

@Composable
private fun faceLabel(face: Int): String = stringResource(
    when (face) {
        0 -> R.string.dial_main
        1 -> R.string.dial_sub_one
        else -> R.string.dial_sub_two
    },
)

/** The position a dial was given, or what the watch shows on it by itself. */
@Composable
private fun faceContent(faces: SentFaces, index: Int): String {
    val fixed = faces.fixed(index)
    if (fixed != null && index == 0) {
        return "${stringResource(R.string.calibration_hour_hand)} ${fixed.hour}°, " +
            "${stringResource(R.string.calibration_minute_hand)} ${fixed.minute}°"
    }
    if (fixed != null) return "${fixed.hour}°"
    return when (val mode = faces.modes[index]) {
        null -> stringResource(R.string.sent_unknown)
        DATE_MODE -> stringResource(R.string.dial_date)
        WORLD_TIME_MODE -> stringResource(R.string.dial_world_time)
        STEPS_MODE -> stringResource(R.string.dial_steps)
        TIME_MODE -> stringResource(R.string.dial_time)
        WEEKDAY_MODE -> stringResource(R.string.dial_day_of_week)
        else -> "comp_def $mode"
    }
}

/** Commands word for word. Of more than [limit], the first ones, how many are left out, and the last. */
internal fun rawLines(
    commands: List<SentRecord>,
    limit: Int,
    notConfirmed: String,
    time: (Long) -> String,
): List<String> {
    fun line(record: SentRecord) = "${time(record.atMillis)} ${record.text}" +
        if (record.sent.completed) "" else " · $notConfirmed"
    if (commands.size <= limit) return commands.map(::line)
    return commands.take(limit - 1).map(::line) + "… +${commands.size - limit}" + line(commands.last())
}

/** "45 s" or "2 min 10 s". */
internal fun durationText(millis: Long): String {
    val seconds = (millis + MILLIS_PER_SECOND / 2) / MILLIS_PER_SECOND
    val minutes = seconds / SECONDS_PER_MINUTE
    return if (minutes == 0L) "$seconds s" else "$minutes min ${seconds % SECONDS_PER_MINUTE} s"
}

/** The second of the day the watch's clock was set to; null when the entry sets no clock or cannot be read. */
internal val SentEntry.clockSecond: Int? get() {
    val numbers = records.first().numbers?.takeIf { subject == SentSubject.CLOCK && it.size >= CLOCK_NUMBERS }
    val (hour, minute, second) = numbers?.subList(CLOCK_NUMBERS - 3, CLOCK_NUMBERS) ?: return null
    if (hour !in 0 until HOURS_PER_DAY || minute !in 0 until MINUTES_PER_HOUR || second !in 0 until MINUTES_PER_HOUR) {
        return null
    }
    return (hour * MINUTES_PER_HOUR + minute) * SECONDS_PER_MINUTE.toInt() + second
}

// `comp_def` modes the watch runs by itself (docs/features/watch-face.md).
private const val DATE_MODE = 0
private const val WORLD_TIME_MODE = 1
private const val STEPS_MODE = 4
private const val TIME_MODE = 5
private const val WEEKDAY_MODE = 28

private const val DEGREES_PER_HOUR = 30
private const val HOURS_PER_DAY = 24
private const val MINUTES_PER_HOUR = 60
private const val SECONDS_PER_MINUTE = 60L
private const val MILLIS_PER_SECOND = 1000L

// Year, month, day, hour, minute, second; more may follow.
private const val CLOCK_NUMBERS = 6

// Hour, minute, weekdays.
private const val ALARM_NUMBERS = 3

// On or off, then hour and minute of the start and of the end.
private const val QUIET_NUMBERS = 5
