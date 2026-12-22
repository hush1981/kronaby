package io.github.jonassjoh.kronaby.android.modules.timing

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import io.github.jonassjoh.kronaby.android.alerts.ChimeAlarm
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** When the running timers of all watch slots end, in elapsed-realtime milliseconds. Confined to the main thread. */
internal class TimerEnds {
    private val ends = mutableMapOf<CompletableDeferred<Unit>, Long>()

    val next: Long? get() = ends.values.minOrNull()

    fun add(reached: CompletableDeferred<Unit>, endsAt: Long) {
        ends[reached] = endsAt
    }

    fun remove(reached: CompletableDeferred<Unit>) {
        ends.remove(reached)
    }

    /** Takes out the timers whose end has come at [now]. */
    fun takeEnded(now: Long): List<CompletableDeferred<Unit>> {
        val ended = ends.filterValues { it <= now }.keys.toList()
        ended.forEach(ends::remove)
        return ended
    }
}

/**
 * Wakes the phone for the end of a timer, like ReminderAlarm does for a reminder and with the same "Alarms &
 * reminders" consent. A wait inside the app stands still while the phone sleeps; without the consent that wait is all
 * there is, and the end comes late by as long as the phone slept.
 */
internal object TimerAlarm {
    private const val REQUEST = 4204
    private const val AWAKE_MILLIS = 45_000L
    private val ends = TimerEnds()

    /** Returns when [endsAt] (elapsed realtime) has come: woken by the alarm, or after waiting for [duration]. */
    suspend fun awaitEnd(context: Context, endsAt: Long, duration: Long) {
        val reached = CompletableDeferred<Unit>()
        ends.add(reached, endsAt)
        schedule(context)
        try {
            withTimeoutOrNull(duration) { reached.await() }
        } finally {
            ends.remove(reached)
            schedule(context)
        }
    }

    /** The alarm went off: the timers whose end has come go on, and the alarm is armed for the next end. */
    fun fired(context: Context) {
        val ended = ends.takeEnded(SystemClock.elapsedRealtime())
        schedule(context)
        if (ended.isEmpty()) return
        // The end vibrations and the hands' way back have to happen before the phone sleeps again.
        runCatching {
            context.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KronabyUnofficial:Timer")
                ?.acquire(AWAKE_MILLIS)
        }
        ended.forEach { it.complete(Unit) }
    }

    /** Arms the alarm for the earliest end, or clears it when no timer runs. Safe to repeat. */
    private fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val next = ends.next
        if (next == null || !ChimeAlarm.exactAllowed(context)) {
            manager.cancel(intent(context))
            return
        }
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, next, intent(context))
        } catch (_: SecurityException) {
            // The consent was withdrawn between the check and the call; the wait in the app takes over.
        }
    }

    private fun intent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, TimerReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Runs when the earliest timer end has come. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = TimerAlarm.fired(context.applicationContext)
}
