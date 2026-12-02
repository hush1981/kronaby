package io.github.jonassjoh.kronaby.android.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import io.github.jonassjoh.kronaby.android.app.KronabyApplication

/**
 * The caller of the ringing call, for the Decline call action's SMS reply. Android only reports it to an app
 * with the call-log permission, which that action asks for. Kept in memory while the phone rings, never stored
 * or logged.
 */
object IncomingCall {
    var number: String? = null
        internal set
}

/** Reads the call state, and the ringing caller's number for [IncomingCall]; never contacts or call logs. */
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
        if (state == TelephonyManager.EXTRA_STATE_RINGING) {
            // Sent twice while ringing, once without the number.
            @Suppress("DEPRECATION")
            intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)?.let { IncomingCall.number = it }
        } else {
            IncomingCall.number = null
        }
        val runtimes = (context.applicationContext as KronabyApplication).runtimes
        if (state != TelephonyManager.EXTRA_STATE_RINGING) CallSoundAccess.requests.callEnded()
        runtimes.forEach { it.notifications.callStateChanged(state == TelephonyManager.EXTRA_STATE_RINGING) }
    }
}

internal fun phoneStateAccess(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED

/**
 * A call is in progress (also a VoIP call, or one streamed to another device). A call waiting rings while another
 * call is active, and Android's endCall then ends the active one; needs no permission.
 */
internal fun phoneInCall(context: Context): Boolean =
    context.getSystemService(AudioManager::class.java)?.mode in IN_CALL_MODES

private val IN_CALL_MODES = setOf(
    AudioManager.MODE_IN_CALL,
    AudioManager.MODE_IN_COMMUNICATION,
    AudioManager.MODE_CALL_REDIRECT,
    AudioManager.MODE_COMMUNICATION_REDIRECT,
)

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
