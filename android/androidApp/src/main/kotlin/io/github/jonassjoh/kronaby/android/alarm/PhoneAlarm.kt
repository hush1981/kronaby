package io.github.jonassjoh.kronaby.android.alarm

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/**
 * Fork: dismiss or snooze the phone's ringing alarm through the clock app's public intents. Without search extras
 * the clock app acts on the alarm that is ringing now.
 */
object PhoneAlarm {
    fun dismiss(context: Context): Boolean = send(context, AlarmClock.ACTION_DISMISS_ALARM)

    fun snooze(context: Context): Boolean = send(context, AlarmClock.ACTION_SNOOZE_ALARM)

    private fun send(context: Context, action: String): Boolean = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
