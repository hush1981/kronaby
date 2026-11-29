package io.github.jonassjoh.kronaby.android.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import io.github.jonassjoh.kronaby.android.app.KronabyApplication

/** Reads state only; never accesses incoming-number extras, contacts or call logs. */
class PhoneCallStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (state !in listOf(
                TelephonyManager.EXTRA_STATE_RINGING,
                TelephonyManager.EXTRA_STATE_IDLE,
                TelephonyManager.EXTRA_STATE_OFFHOOK,
            )
        ) {
            return
        }
        val runtimes = (context.applicationContext as KronabyApplication).runtimes
        if (state != TelephonyManager.EXTRA_STATE_RINGING) CallSoundAccess.requests.callEnded()
        runtimes.forEach { it.notifications.callStateChanged(state == TelephonyManager.EXTRA_STATE_RINGING) }
    }
}

internal fun phoneStateAccess(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED

@Suppress("DEPRECATION")
@SuppressLint("MissingPermission") // Runtime READ_PHONE_STATE guard immediately precedes the platform call.
internal fun phoneIsRinging(context: Context): Boolean {
    if (!phoneStateAccess(context)) return false
    return try {
        context.getSystemService(TelephonyManager::class.java)?.callState == TelephonyManager.CALL_STATE_RINGING
    } catch (_: SecurityException) {
        false
    }
}
