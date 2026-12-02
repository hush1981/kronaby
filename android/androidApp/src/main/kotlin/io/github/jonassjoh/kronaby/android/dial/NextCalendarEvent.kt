package io.github.jonassjoh.kronaby.android.dial

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Start of the next calendar event that is not an all-day entry, within the next 24 hours. Only the start time
 * is read; titles, places and guests are not. Asked for at most once a minute.
 */
class NextCalendarEvent(private val context: Context) {
    private var cachedAt = 0L
    private var cached: Long? = null

    fun permitted(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

    /** Epoch seconds of the next start after [nowSeconds], or null without one or without the permission. */
    suspend fun next(nowSeconds: Long): Long? {
        if (!permitted()) return null
        if (nowSeconds - cachedAt in 0 until CACHE_SECONDS) return cached?.takeIf { it > nowSeconds }
        cachedAt = nowSeconds
        // The calendar provider is another process with its own database; keep it off the main thread.
        cached = withContext(Dispatchers.IO) { runCatching { query(nowSeconds) }.getOrNull() }
        return cached
    }

    private fun query(nowSeconds: Long): Long? {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let {
            ContentUris.appendId(it, nowSeconds * MILLIS)
            ContentUris.appendId(it, (nowSeconds + WINDOW_SECONDS) * MILLIS)
            it.build()
        }
        return context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.BEGIN),
            "${CalendarContract.Instances.ALL_DAY} = 0 AND ${CalendarContract.Instances.BEGIN} > ?",
            arrayOf((nowSeconds * MILLIS).toString()),
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) / MILLIS else null }
    }

    private companion object {
        const val CACHE_SECONDS = 60L
        const val WINDOW_SECONDS = 24 * 3600L
        const val MILLIS = 1000L
    }
}
