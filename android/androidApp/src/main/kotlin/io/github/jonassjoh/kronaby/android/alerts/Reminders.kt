package io.github.jonassjoh.kronaby.android.alerts

import android.content.Context
import android.content.SharedPreferences
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.schedules.TimedReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime

enum class ReminderKind(val key: String, val source: SendSource) {
    DRINK("drink", SendSource.DRINK_REMINDER),
    MOVE("move", SendSource.MOVE_REMINDER),
}

/**
 * Drink and move reminders, timed on the phone and shared by all watch slots. With the "Alarms & reminders"
 * consent an exact alarm wakes the phone for each one ([ReminderAlarm]). Without it only the timer in here is
 * left, which stands still while the phone sleeps; a reminder that would come more than a few minutes late is
 * left out instead.
 */
class Reminders(
    private val context: Context,
    scope: CoroutineScope,
    private val log: (String) -> Unit = {},
    private val remind: (ReminderKind, TimedReminder) -> Job?,
) {
    private val preferences = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val mutableSettings = sharedSettings
        ?: MutableStateFlow(ReminderKind.entries.associateWith { loadReminder(preferences, it) })
            .also { sharedSettings = it }
    val settings = mutableSettings.asStateFlow()

    init {
        ReminderAlarm.schedule(context)
        ReminderKind.entries.forEach { kind ->
            scope.launch {
                settings.map { it.getValue(kind) }.distinctUntilChanged().collectLatest { reminder ->
                    while (reminder.enabled) {
                        val now = LocalDateTime.now()
                        val minutes = reminder.minutesUntilNext(now.hour * 60 + now.minute) ?: break
                        val due = now.withSecond(0).withNano(0).plusMinutes(minutes.toLong())
                        delay(Duration.between(now, due).toMillis().coerceAtLeast(MINIMUM_WAIT_MILLIS))
                        val late = Duration.between(due, LocalDateTime.now()).toMillis()
                        if (ReminderAlarm.exactAllowed(context)) {
                            // The exact alarm brings this one (fire); it also arrives while the phone sleeps.
                        } else if (late in 0..TOLERANCE_MILLIS) {
                            remind(kind, reminder)
                        } else {
                            log("${kind.key} reminder skipped: the phone slept through it")
                        }
                    }
                }
            }
        }
    }

    /**
     * The exact alarm for [minuteOfDay] went off: every reminder that falls on that minute is sent. Returns the
     * jobs under way; none for a reminder that is left out.
     */
    fun fire(minuteOfDay: Int): List<Job> = settings.value.mapNotNull { (kind, reminder) ->
        if (reminder.dueAt(minuteOfDay)) remind(kind, reminder) else null
    }

    fun configure(kind: ReminderKind, value: TimedReminder) {
        preferences.edit()
            .putBoolean("${kind.key}.enabled", value.enabled)
            .putInt("${kind.key}.interval", value.intervalMinutes)
            .putInt("${kind.key}.from", value.fromHour)
            .putInt("${kind.key}.to", value.toHour)
            .putInt("${kind.key}.pulses", value.pulses)
            .putInt("${kind.key}.hour_hand", value.hourHand)
            .putInt("${kind.key}.minute_hand", value.minuteHand)
            .putInt("${kind.key}.offset", value.offsetMinutes)
            .apply()
        mutableSettings.value = settings.value + (kind to value)
        ReminderAlarm.schedule(context)
    }

    private companion object {
        const val MINIMUM_WAIT_MILLIS = 1_000L
        const val TOLERANCE_MILLIS = 5 * 60_000L
        var sharedSettings: MutableStateFlow<Map<ReminderKind, TimedReminder>>? = null
    }
}

private const val MOVE_PULSES = 3

// Stored values that no longer make a valid reminder fall back to the defaults instead of failing the start.
internal fun loadReminder(preferences: SharedPreferences, kind: ReminderKind): TimedReminder = runCatching {
    val defaults = TimedReminder()
    TimedReminder(
        preferences.getBoolean("${kind.key}.enabled", false),
        preferences.getInt("${kind.key}.interval", defaults.intervalMinutes),
        preferences.getInt("${kind.key}.from", defaults.fromHour),
        preferences.getInt("${kind.key}.to", defaults.toHour),
        preferences.getInt("${kind.key}.pulses", if (kind == ReminderKind.MOVE) MOVE_PULSES else defaults.pulses),
        preferences.getInt("${kind.key}.hour_hand", 0),
        preferences.getInt("${kind.key}.minute_hand", 0),
        preferences.getInt("${kind.key}.offset", 0),
    )
}.getOrDefault(TimedReminder())
