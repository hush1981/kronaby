package io.github.jonassjoh.kronaby.android.ui.diagnostics

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.history.SentEntry
import io.github.jonassjoh.kronaby.core.history.SentKind
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone
import kotlin.math.abs

/** A day from midnight to midnight as a line from 0 to 1. Twice a year it has 23 or 25 hours. */
internal class DaySpan(private val date: LocalDate, private val zone: ZoneId) {
    private val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
    private val length = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - start

    fun position(atMillis: Long): Float = ((atMillis - start).toDouble() / length).coerceIn(0.0, 1.0).toFloat()

    fun moment(position: Float): Long = start + (length * position.coerceIn(0f, 1f).toDouble()).toLong()

    /** When the clock says [hour]; 24 is the end of the day. */
    fun hour(hour: Int): Long = date.plusDays(hour / 24L).atTime(hour % 24, 0).atZone(zone).toInstant().toEpochMilli()
}

/** Upkeep of the watch face, sent every half minute: shown fainter than what somebody or something caused. */
internal val SentEntry.isUpkeep: Boolean get() = reason?.source == SendSource.WATCH_FACE

/**
 * The entry a tap at [atMillis] means. A fingertip covers a good part of a day, so what was caused by something and
 * lies within [reachMillis] goes before the upkeep around it.
 */
internal fun entryNear(entries: List<SentEntry>, atMillis: Long, reachMillis: Long): SentEntry? {
    fun distance(entry: SentEntry): Long = if (atMillis in entry.atMillis..entry.lastMillis) {
        0
    } else {
        minOf(abs(atMillis - entry.atMillis), abs(atMillis - entry.lastMillis))
    }
    return entries.filter { !it.isUpkeep && distance(it) <= reachMillis }.minByOrNull(::distance)
        ?: entries.minByOrNull(::distance)
}

/** The whole day at a glance, one lane for each kind. A tap on a lane asks for the entry sent around that time. */
@Composable
internal fun SentDayStrip(
    day: SentDay,
    zone: ZoneId,
    nowMillis: Long,
    onPick: (kind: SentKind, atMillis: Long, reachMillis: Long) -> Unit,
) {
    val span = remember(day.date, zone) { DaySpan(day.date, zone) }
    val overview = stringResource(
        R.string.sent_overview,
        day.entries(SentKind.HANDS).size,
        day.entries(SentKind.VIBRATION).size,
        day.entries(SentKind.OTHER).size,
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp).clearAndSetSemantics { contentDescription = overview }) {
        SentKind.entries.forEach { kind ->
            Lane(kind, day.entries(kind), span, nowMillis) { position, reach ->
                onPick(kind, span.moment(position), span.moment(reach) - span.moment(0f))
            }
        }
        HourAxis(span, zone)
    }
}

@Composable
private fun Lane(
    kind: SentKind,
    entries: List<SentEntry>,
    span: DaySpan,
    nowMillis: Long,
    onTap: (position: Float, reach: Float) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val currentTap by rememberUpdatedState(onTap)
    Column(
        Modifier.fillMaxWidth().pointerInput(Unit) {
            detectTapGestures { tap -> currentTap(tap.x / size.width, TAP_REACH.toPx() / size.width) }
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(kindLabel(kind), style = MaterialTheme.typography.bodySmall)
            Text(entries.size.toString(), style = MaterialTheme.typography.bodySmall)
        }
        Canvas(Modifier.fillMaxWidth().height(LANE_HEIGHT)) {
            AXIS_HOURS.forEach { hour ->
                val x = gridLine(span.position(span.hour(hour)))
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            // Only as far as the day has come.
            val baseline = Offset(size.width * span.position(nowMillis), size.height / 2)
            drawLine(grid, Offset(0f, size.height / 2), baseline, 1.dp.toPx())
            entries.filter { it.isUpkeep }.forEach { mark(it, span, ink.copy(alpha = FAINT), 1.dp, UPKEEP_HEIGHT) }
            entries.filterNot { it.isUpkeep }.forEach { mark(it, span, ink, 2.dp, MARK_HEIGHT) }
        }
    }
}

/** A bar for as long as the entry went on, at least [minimum] wide so a single command can be seen. */
private fun DrawScope.mark(entry: SentEntry, span: DaySpan, color: Color, minimum: Dp, height: Dp) {
    val from = size.width * span.position(entry.atMillis)
    val width = (size.width * span.position(entry.lastMillis) - from).coerceAtLeast(minimum.toPx())
    drawRoundRect(
        color,
        Offset(from.coerceAtMost(size.width - width), (size.height - height.toPx()) / 2),
        Size(width, height.toPx()),
        CornerRadius(1.dp.toPx()),
    )
}

/** Keeps the lines at both ends of the day inside the drawing. */
private fun DrawScope.gridLine(position: Float): Float {
    val half = 0.5.dp.toPx()
    return (size.width * position).coerceIn(half, size.width - half)
}

@Composable
private fun HourAxis(span: DaySpan, zone: ZoneId) {
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(span, zone, context, locale) {
        val twelveHours = SimpleDateFormat("h a", locale).apply { timeZone = TimeZone.getTimeZone(zone) }
        AXIS_HOURS.associateWith { hour ->
            if (DateFormat.is24HourFormat(context)) "$hour" else twelveHours.format(Date(span.hour(hour)))
        }
    }
    Canvas(Modifier.fillMaxWidth().height(AXIS_HEIGHT)) {
        labels.forEach { (hour, label) ->
            val text = measurer.measure(label, style, maxLines = 1)
            val x = size.width * span.position(span.hour(hour)) - text.size.width / 2f
            drawText(text, topLeft = Offset(x.coerceIn(0f, size.width - text.size.width), 2.dp.toPx()))
        }
    }
}

/** How much of the ink is left for what only surrounds the marks that matter. */
internal const val FAINT = 0.45f
private val AXIS_HOURS = listOf(0, 6, 12, 18, 24)
private val LANE_HEIGHT = 24.dp
private val MARK_HEIGHT = 16.dp
private val UPKEEP_HEIGHT = 4.dp
private val AXIS_HEIGHT = 20.dp

// Half a fingertip.
private val TAP_REACH = 12.dp
