package io.github.jonassjoh.kronaby.android.dial

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import io.github.jonassjoh.kronaby.core.dial.phoneBatteryPercentage

/** Read the system sticky intent on demand; no registered receiver, polling job or retained estimate. */
internal class PhoneBatterySource(private val context: Context) {
    fun percent(): Double? = try {
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (status == null || !status.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) {
            null
        } else {
            phoneBatteryPercentage(
                status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                status.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
            )
        }
    } catch (_: Exception) {
        null
    }
}
