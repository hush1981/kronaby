package io.github.jonassjoh.kronaby.android.ui.watch

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import java.util.Date

/** A time of day the way the phone shows it (12- or 24-hour). */
internal fun clockTime(context: Context, epochMillis: Long): String =
    DateFormat.getTimeFormat(context).format(Date(epochMillis))

/** The time of day for a moment of today, otherwise the date with it. */
internal fun dayAndTime(context: Context, epochMillis: Long): String = if (DateUtils.isToday(epochMillis)) {
    clockTime(context, epochMillis)
} else {
    DateFormat.getMediumDateFormat(context).format(Date(epochMillis)) + ", " + clockTime(context, epochMillis)
}

internal fun mediumDate(context: Context, epochMillis: Long): String =
    DateFormat.getMediumDateFormat(context).format(Date(epochMillis))
