package io.github.jonassjoh.kronaby.android.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Wakes the phone for the next drink or move reminder, like [ChimeAlarm] does for the hourly chime and with the
 * same "Alarms & reminders" consent. Without the consent the timer in [Reminders] is all there is.
 */
internal object ReminderAlarm {
    private const val REQUEST = 4203
    const val EXTRA_DUE = "due"

    fun exactAllowed(context: Context): Boolean = ChimeAlarm.exactAllowed(context)

    private fun next(context: Context, now: LocalDateTime): LocalDateTime? {
        val preferences = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        return ReminderKind.entries.map { loadReminder(preferences, it) }.filter { it.enabled }
            .mapNotNull { it.minutesUntilNext(now.hour * 60 + now.minute) }.minOrNull()
            ?.let { now.withSecond(0).withNano(0).plusMinutes(it.toLong()) }
    }

    /** Arms the alarm for the next reminder of either kind, or clears it when there is none. Safe to repeat. */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val due = next(context, LocalDateTime.now())?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        if (due == null || !exactAllowed(context)) {
            manager.cancel(intent(context, 0))
            return
        }
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, intent(context, due))
        } catch (_: SecurityException) {
            // The consent was withdrawn between the check and the call; the in-app timer takes over.
        }
    }

    private fun intent(context: Context, due: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_DUE, due),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Runs when a reminder is due: every watch gets it (subject to its quiet rules), then the next one is armed. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val application = context.applicationContext as KronabyApplication
        val due = intent.getLongExtra(ReminderAlarm.EXTRA_DUE, 0)
        ReminderAlarm.schedule(application)
        if (System.currentTimeMillis() - due !in 0..TOLERANCE_MILLIS) return
        // Pulses, the hands for some seconds and their way back all have to happen before the phone sleeps again.
        runCatching {
            application.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KronabyUnofficial:Reminder")
                ?.acquire(AWAKE_MILLIS)
        }
        val time = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault())
        application.runtimes.forEach { it.reminders.fire(time.hour * 60 + time.minute) }
    }

    private companion object {
        const val TOLERANCE_MILLIS = 5 * 60_000L
        const val AWAKE_MILLIS = 90_000L
    }
}
