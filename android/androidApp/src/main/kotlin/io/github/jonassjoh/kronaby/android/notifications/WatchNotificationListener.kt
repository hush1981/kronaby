package io.github.jonassjoh.kronaby.android.notifications

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.core.notifications.NotificationEvent

/** Never reads notification extras or logs notification metadata. Android invokes callbacks on Main (API 24+). */
class WatchNotificationListener : NotificationListenerService() {
    private var relay: NotificationRelay? = null

    override fun onListenerConnected() {
        CallSoundAccess.disconnected(this)
        val controller = (application as KronabyApplication).watchRuntime.notifications
        // Seed existing cards without forwarding them when Android rebinds the listener.
        val existing = try {
            activeNotifications?.map { notificationEvent(it, silent = true) }.orEmpty()
        } catch (_: SecurityException) {
            controller.listenerDisconnected()
            return
        }
        relay = controller
        CallSoundAccess.connected(this)
        controller.listenerConnected(existing)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val controller = relay ?: return
        if (sbn.user != Process.myUserHandle()) return
        val ranking = Ranking()
        // Missing ranking is treated as silent rather than bypassing the user's silent-notification preference.
        val silent =
            !rankingMap.getRanking(sbn.key, ranking) || ranking.importance < NotificationManager.IMPORTANCE_DEFAULT
        controller.posted(
            notificationEvent(sbn, silent).copy(
                suspended =
                Build.VERSION.SDK_INT >= 28 && ranking.isSuspended,
            ),
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        relay?.removed(sbn.key)
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        relay?.cancelPending()
    }

    override fun onListenerDisconnected() {
        CallSoundAccess.disconnected(this)
        relay?.listenerDisconnected()
        relay = null
    }

    override fun onDestroy() {
        CallSoundAccess.disconnected(this)
        relay?.listenerDisconnected()
        relay = null
        super.onDestroy()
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
