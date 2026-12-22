package io.github.jonassjoh.kronaby.android.notifications

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.jonassjoh.kronaby.android.alarm.PhoneAlarm
import io.github.jonassjoh.kronaby.android.alarm.PhoneAlarmChange
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.core.notifications.NotificationEvent

/**
 * Never logs notification metadata (the relay logs only why something was not forwarded, without naming it). Extras
 * are read only for apps with rules or a text filter (title, conversation title, account line and text, to match
 * them) and, while a call rule is set, for a call notification (the caller's name); nothing else. Android invokes
 * callbacks on Main (API 24+).
 */
class WatchNotificationListener : NotificationListenerService() {
    // One relay per watch slot; every connected watch gets the notification.
    private var relays: List<NotificationRelay> = emptyList()

    override fun onListenerConnected() {
        CallSoundAccess.disconnected(this)
        val controllers = (application as KronabyApplication).runtimes.map { it.notifications }
        val controller = controllers.first()
        // Seed existing cards without forwarding them when Android rebinds the listener.
        val existing = try {
            val active = activeNotifications?.toList().orEmpty()
            PhoneAlarm.listenerConnected(active.filter { it.user == Process.myUserHandle() }, packageName)
            active.map { notificationEvent(it, silent = true) }
        } catch (_: SecurityException) {
            controllers.forEach { it.listenerDisconnected() }
            return
        }
        relays = controllers
        CallSoundAccess.connected(this)
        controllers.forEach { it.listenerConnected(existing) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val controller = relays.firstOrNull() ?: return
        if (sbn.user != Process.myUserHandle()) return
        alarmChanged(PhoneAlarm.posted(sbn, packageName))
        val ranking = Ranking()
        // Missing ranking is treated as silent rather than bypassing the user's silent-notification preference.
        val silent =
            !rankingMap.getRanking(sbn.key, ranking) || ranking.importance < NotificationManager.IMPORTANCE_DEFAULT
        // The phone app names the caller on its call notification; read only while a call rule asks for it.
        if (sbn.notification.category == Notification.CATEGORY_CALL && controller.settings.value.wantsCaller) {
            val caller = senders(sbn)
            relays.forEach { it.callerNamed(sbn.key, caller) }
        }
        val senders = if (controller.settings.value.wantsSender(sbn.packageName)) senders(sbn) else emptyList()
        val text = if (controller.settings.value.wantsText(sbn.packageName)) text(sbn) else ""
        val event = notificationEvent(sbn, silent).copy(
            suspended =
            Build.VERSION.SDK_INT >= 28 && ranking.isSuspended,
            senders = senders,
            text = text,
            body = if (controller.settings.value.wantsSender(sbn.packageName)) body(sbn) else "",
        )
        relays.forEach { it.posted(event) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        alarmChanged(PhoneAlarm.removed(sbn.key))
        relays.forEach { it.removed(sbn.key) }
    }

    private fun alarmChanged(change: PhoneAlarmChange?) {
        val runtimes = (application as KronabyApplication).runtimes
        when (change) {
            PhoneAlarmChange.STARTED -> runtimes.forEach { it.phoneAlarmStarted() }
            PhoneAlarmChange.ENDED -> runtimes.forEach { it.phoneAlarmEnded() }
            null -> Unit
        }
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        relays.forEach { it.cancelPending() }
    }

    override fun onListenerDisconnected() {
        PhoneAlarm.listenerDisconnected()
        CallSoundAccess.disconnected(this)
        relays.forEach { it.listenerDisconnected() }
        relays = emptyList()
    }

    override fun onDestroy() {
        PhoneAlarm.listenerDisconnected()
        CallSoundAccess.disconnected(this)
        relays.forEach { it.listenerDisconnected() }
        relays = emptyList()
        super.onDestroy()
    }

    private fun senders(sbn: StatusBarNotification): List<String> {
        val extras = sbn.notification.extras ?: return emptyList()
        return listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE),
            // Mail apps name the account here.
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT),
        ).map { it.toString() }.filter { it.isNotBlank() }.take(MAX_SENDERS)
    }

    private fun text(sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras ?: return ""
        return listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT),
        ).joinToString("\n").take(MAX_TEXT)
    }

    private fun body(sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras ?: return ""
        val body =
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        return body?.toString().orEmpty().take(MAX_TEXT)
    }

    private companion object {
        const val MAX_SENDERS = 3
        const val MAX_TEXT = 4_000
    }

    private fun notificationEvent(sbn: StatusBarNotification, silent: Boolean): NotificationEvent = NotificationEvent(
        packageName = sbn.packageName,
        key = sbn.key,
        postedAt = sbn.postTime,
        ongoing = sbn.isOngoing,
        groupSummary = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        silent = silent,
        onlyAlertOnce = sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0,
        localOnly = sbn.notification.flags and Notification.FLAG_LOCAL_ONLY != 0,
    )
}
