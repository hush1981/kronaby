package io.github.jonassjoh.kronaby.android.notifications

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat

object NotificationAccess {
    fun component(context: Context) = ComponentName(context, WatchNotificationListener::class.java)

    fun granted(context: Context): Boolean = if (Build.VERSION.SDK_INT >= 27) {
        context.getSystemService(
            NotificationManager::class.java,
        ).isNotificationListenerAccessGranted(component(context))
    } else {
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    }
}
