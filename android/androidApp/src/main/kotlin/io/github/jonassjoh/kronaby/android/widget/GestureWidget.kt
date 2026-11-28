package io.github.jonassjoh.kronaby.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import androidx.core.content.edit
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
        private const val TEXT = "text."

        /** Each watch slot publishes its own part; the widget lists all of them (fork: several watches). */
        fun publish(context: Context, slot: Int, title: String, text: String) {
            val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val content = "$title\n$text"
            // Every start and every reload of a watch publishes again; unchanged text needs no write and no redraw.
            if (preferences.getString("$TEXT$slot", null) == content) return
            preferences.edit { putString("$TEXT$slot", content) }
            refresh(context)
        }

        fun clear(context: Context, slot: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("$TEXT$slot").apply()
            refresh(context)
        }

        private fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, GestureWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun views(context: Context): RemoteViews {
            val parts = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
                .filterKeys { it.startsWith(TEXT) }
                .toSortedMap(compareBy { it.removePrefix(TEXT).toIntOrNull() ?: Int.MAX_VALUE })
                .values.mapNotNull { it as? String }
            val text = parts.joinToString("\n\n").ifEmpty { context.getString(R.string.widget_empty) }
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
