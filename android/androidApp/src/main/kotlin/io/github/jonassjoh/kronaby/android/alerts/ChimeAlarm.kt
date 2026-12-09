package io.github.jonassjoh.kronaby.android.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Wakes the phone exactly on the full hour for the hourly chime. Timers inside the app stand still while the
 * phone sleeps, so a punctual chime needs an exact alarm, which Android 12 and later allow only with the user's
 * "Alarms & reminders" consent. Without it the chime falls back to the in-app timer (on time only while the phone
 * is awake).
 */
internal object ChimeAlarm {
    private const val REQUEST = 4202

    fun exactAllowed(context: Context): Boolean {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
    }

    /** Arms the alarm for the next full hour; does nothing without the consent. Safe to call again at any time. */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        if (!exactAllowed(context)) return
        val next = ZonedDateTime.now().withMinute(0).withSecond(0).withNano(0).plusHours(1)
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), intent(context))
        } catch (_: SecurityException) {
            // The consent was withdrawn between the check and the call; the in-app timer takes over.
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(intent(context))
    }

    /** True while the user wants the chime, read without creating the watch runtimes. */
    fun wanted(context: Context): Boolean =
        context.getSharedPreferences("phone-alerts", Context.MODE_PRIVATE).getBoolean("hourly_chime", false)

    private fun intent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, ChimeReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Runs on the full hour: every connected watch pulses (subject to its quiet rules), then the next hour is armed. */
class ChimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val application = context.applicationContext as KronabyApplication
        if (!ChimeAlarm.wanted(application)) return
        ChimeAlarm.schedule(application)
        // A chime in Morse code is several writes with pauses; the phone has to stay awake for all of them.
        runCatching {
            application.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KronabyUnofficial:Chime")
                ?.acquire(AWAKE_MILLIS)
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                application.runtimes.forEach { it.phoneAlerts.chime() }
                // Keep the phone awake until the Bluetooth write has gone out.
                delay(WRITE_BUDGET_MILLIS)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val WRITE_BUDGET_MILLIS = 4_000L
        const val AWAKE_MILLIS = 20_000L
    }
}
