package io.github.jonassjoh.kronaby.android.alarm

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.service.notification.StatusBarNotification

/** What a notification change means for the phone's alarm. */
enum class PhoneAlarmChange { STARTED, ENDED }

/**
 * The phone's ringing alarm, whichever clock app owns it. With notification access the alarm is known by its
 * notification (category alarm with a full-screen intent) and is stopped or snoozed through that notification's
 * own buttons, so the clock app that rings is the one that is asked, and nothing is opened. Without notification
 * access the public clock intents are the fallback; Android then picks the clock app, and clock apps that only
 * accept the intent for a named alarm do not stop.
 *
 * Nothing about the notification is kept but its key and its buttons. Called on the main thread only.
 */
object PhoneAlarm {
    private val ringing = LinkedHashMap<String, Notification>()
    private var listening = false

    fun listenerConnected(active: List<StatusBarNotification>, ownPackage: String) {
        ringing.clear()
        active.filter { rings(it, ownPackage) }.forEach { ringing[it.key] = it.notification }
        listening = true
    }

    fun listenerDisconnected() {
        listening = false
        ringing.clear()
    }

    fun posted(sbn: StatusBarNotification, ownPackage: String): PhoneAlarmChange? {
        // A clock app may reuse the key for its "snoozed" card, which no longer rings.
        if (!rings(sbn, ownPackage)) return removed(sbn.key)
        val first = ringing.isEmpty()
        ringing.remove(sbn.key)
        ringing[sbn.key] = sbn.notification
        return PhoneAlarmChange.STARTED.takeIf { first }
    }

    fun removed(key: String): PhoneAlarmChange? =
        PhoneAlarmChange.ENDED.takeIf { ringing.remove(key) != null && ringing.isEmpty() }

    fun dismiss(context: Context): Boolean = act(context, snooze = false)

    fun snooze(context: Context): Boolean = act(context, snooze = true)

    private fun rings(sbn: StatusBarNotification, ownPackage: String): Boolean =
        sbn.packageName != ownPackage && sbn.notification.category == Notification.CATEGORY_ALARM &&
            sbn.notification.fullScreenIntent != null

    private fun act(context: Context, snooze: Boolean): Boolean {
        if (!listening) {
            val action = if (snooze) AlarmClock.ACTION_SNOOZE_ALARM else AlarmClock.ACTION_DISMISS_ALARM
            return runCatching {
                context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        }
        // Nothing rings: there is nothing to stop, and no clock app is opened for it.
        val card = ringing.values.lastOrNull() ?: return true
        val buttons = card.actions.orEmpty().map { it.actionIntent }
        val intent: PendingIntent? = alarmButton(buttons.size, snooze)?.let(buttons::get)
            ?: card.deleteIntent.takeUnless { snooze }
        return intent != null && runCatching { intent.send() }.isSuccess
    }
}

/**
 * Which button of a ringing alarm's notification stops or snoozes it. Notifications do not name the purpose of a
 * button, so this goes by the order clock apps use (AOSP/Google Clock, Fossify Clock): Snooze first, Dismiss last.
 */
internal fun alarmButton(count: Int, snooze: Boolean): Int? = when {
    snooze -> if (count >= 2) 0 else null
    count >= 1 -> count - 1
    else -> null
}
