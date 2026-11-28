package io.github.jonassjoh.kronaby.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import io.github.jonassjoh.kronaby.android.R

/**
 * Fork: home-screen cheat sheet of the current button gestures. The runtime writes the text whenever buttons or
 * titles change; the widget only displays it, so it never wakes the watch connection.
 */
class GestureWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private const val PREFS = "widget"
        private const val TEXT = "text"

        fun publish(context: Context, text: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(TEXT, text).apply()
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, GestureWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun views(context: Context): RemoteViews {
            val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TEXT, null)
                ?: context.getString(R.string.widget_empty)
            return RemoteViews(context.packageName, R.layout.widget_gestures).apply {
                setTextViewText(R.id.widget_body, text)
                context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                    setOnClickPendingIntent(
                        R.id.widget_body,
                        PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE),
                    )
                }
            }
        }
    }
}
