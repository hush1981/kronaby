package io.github.jonassjoh.kronaby.android.bluetooth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.jonassjoh.kronaby.android.alerts.ChimeAlarm
import io.github.jonassjoh.kronaby.android.alerts.ReminderAlarm
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.android.persistence.RememberedWatchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Restores registration after unlocked boot/update; CDM supplies real presence and owns service binding. */
class BackgroundRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reason = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> "unlocked boot"
            Intent.ACTION_MY_PACKAGE_REPLACED -> "package replaced"
            else -> return
        }
        val application = context.applicationContext as KronabyApplication
        // Android drops alarms on a restart and on an update; the hourly chime is armed again.
        if (ChimeAlarm.wanted(application)) ChimeAlarm.schedule(application)
        ReminderAlarm.schedule(application)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(RESTORE_TIMEOUT_MILLIS) {
                    if (!BackgroundPreferences(application).enabled()) return@withTimeout
                    // Any watch slot may be the one to restore, not only the first.
                    val wanted = application.slotIds().any { slot ->
                        RememberedWatchStore(application, slot).load()?.reconnectOnOpen == true
                    }
                    if (!wanted) return@withTimeout
                    withContext(Dispatchers.Main.immediate) {
                        application.runtimes.forEach { it.restoreBackground(reason) }
                    }
                }
            } catch (_: Exception) {
                Log.w("BackgroundRestore", "Background registration could not be restored; identifiers omitted")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val RESTORE_TIMEOUT_MILLIS = 8_000L
    }
}
