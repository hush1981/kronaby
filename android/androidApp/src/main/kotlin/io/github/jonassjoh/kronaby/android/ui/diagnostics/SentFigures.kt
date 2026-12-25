package io.github.jonassjoh.kronaby.android.ui.diagnostics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.dial.clockModeHands
import io.github.jonassjoh.kronaby.android.ui.watch.DialWeight
import io.github.jonassjoh.kronaby.android.ui.watch.dialHands
import io.github.jonassjoh.kronaby.android.ui.watch.dialMarks
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.clockHands
import io.github.jonassjoh.kronaby.core.history.PulseSpan
import io.github.jonassjoh.kronaby.core.history.SentEntry
import io.github.jonassjoh.kronaby.core.history.SentFaces
import io.github.jonassjoh.kronaby.core.history.SentSubject
import java.time.Instant
import java.time.ZoneId

/** The watch the drawings show: its number of faces, which of them have a 24-hour scale, and its clock's zone. */
internal data class DrawnWatch(val faces: Int, val twentyFourHourDials: Set<Int>, val zone: ZoneId)

/**
 * Where all hands were at [atMillis]: the positions sent, and for faces the watch runs itself what its clock says.
 * The main dial tells the time unless it was told otherwise; a small dial nothing is known of has no hand.
 */
internal fun SentFaces.handsAt(atMillis: Long, watch: DrawnWatch): List<HandAngles?> {
    val time = Instant.ofEpochMilli(atMillis).atZone(watch.zone)
    return List(watch.faces.coerceAtMost(DialWriter.MAX_FACES)) { index ->
        val shown = if (modes[index] == DialWriter.NATIVE_WORLD_TIME_MODE) {
            time.plusMinutes(worldMinutes.toLong())
        } else {
            time
        }
        fixed(index) ?: if (index == 0) {
            clockHands(time.hour, time.minute)
        } else {
            clockModeHands(modes[index], shown, index in watch.twentyFourHourDials)
        }
    }
}

/** What an entry sent, small enough for the start of its row. */
@Composable
internal fun SentThumbnail(entry: SentEntry, watch: DrawnWatch) {
    Box(Modifier.size(THUMBNAIL), contentAlignment = Alignment.Center) {
        when (entry.subject) {
            SentSubject.FACES -> SentDial(entry, watch, DialWeight.SMALL, Modifier.size(THUMBNAIL))

            SentSubject.CLOCK -> ClockDial(entry, watch, Modifier.size(THUMBNAIL))

            SentSubject.VIBRATION -> {
                // Several patterns in a row would shrink to a grey patch; their number is in the title.
                val whole = entry.pulseSpans
                val spans = if ((whole.lastOrNull()?.untilMillis ?: 0) <= THUMBNAIL_MILLIS) {
                    whole
                } else {
                    whole.take((entry.patterns.first().size + 1) / 2)
                }
                PulseTimeline(spans, 20.dp, Modifier.size(THUMBNAIL), millisPerDp = THUMBNAIL_MILLIS_PER_DP)
            }

            SentSubject.VIBRATION_STOP -> PulseTimeline(emptyList(), 20.dp, Modifier.size(THUMBNAIL))

            else -> DirectionArrow(toWatch = entry.subject != SentSubject.READ)
        }
    }
}

/** The faces after an entry, over the hands as they were before in a fainter tone. */
@Composable
internal fun SentDial(entry: SentEntry, watch: DrawnWatch, weight: DialWeight, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    // Both at the same moment, so a face that only follows the clock does not look moved.
    val after = remember(entry, watch) { entry.after.handsAt(entry.lastMillis, watch) }
    val before = remember(entry, watch) {
        entry.before.handsAt(entry.lastMillis, watch).mapIndexed { index, hands -> hands.takeIf { it != after[index] } }
    }
    Canvas(modifier) {
        dialMarks(watch.faces, weight, ink.copy(alpha = FAINT), grid)
        dialHands(watch.faces, weight, before, ink.copy(alpha = FAINT))
        dialHands(watch.faces, weight, after, ink)
    }
}

/** The time a clock was set to; just the dial when it cannot be read. */
@Composable
private fun ClockDial(entry: SentEntry, watch: DrawnWatch, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val second = entry.clockSecond
    Canvas(modifier) {
        dialMarks(watch.faces, DialWeight.SMALL, ink.copy(alpha = FAINT), grid)
        val hands = second?.let { clockHands(it / SECONDS_PER_HOUR, it % SECONDS_PER_HOUR / SECONDS_PER_MINUTE) }
        dialHands(watch.faces, DialWeight.SMALL, listOf(hands), ink)
    }
}

/** Pulses over time from the left; longer ones than the width holds at [millisPerDp] are drawn closer together. */
@Composable
internal fun PulseTimeline(spans: List<PulseSpan>, barHeight: Dp, modifier: Modifier, millisPerDp: Float? = null) {
    val ink = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val middle = size.height / 2
        drawLine(grid, Offset(0f, middle), Offset(size.width, middle), 1.dp.toPx())
        val total = spans.lastOrNull()?.untilMillis?.takeIf { it > 0 } ?: return@Canvas
        val fitting = size.width / total
        val scale = millisPerDp?.let { minOf(fitting, 1.dp.toPx() / it) } ?: fitting
        spans.forEach { span ->
            drawRoundRect(
                ink,
                Offset(span.fromMillis * scale, middle - barHeight.toPx() / 2),
                Size(((span.untilMillis - span.fromMillis) * scale).coerceAtLeast(1.dp.toPx()), barHeight.toPx()),
                CornerRadius(1.5.dp.toPx()),
            )
        }
    }
}

/** A setting on its way to the watch, or a value asked of it. */
@Composable
private fun DirectionArrow(toWatch: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(20.dp)) {
        fun point(x: Float, y: Float) = Offset(size.width * (if (toWatch) x else 1 - x), size.height * y)

        fun line(from: Offset, to: Offset) = drawLine(ink, from, to, 1.2.dp.toPx(), StrokeCap.Round)
        line(point(.1f, .5f), point(.9f, .5f))
        line(point(.62f, .25f), point(.9f, .5f))
        line(point(.62f, .75f), point(.9f, .5f))
    }
}

/** Which tone of the drawing is which. */
@Composable
internal fun BeforeAfterLegend() {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(stringResource(R.string.sent_before), ink.copy(alpha = FAINT))
        LegendItem(stringResource(R.string.sent_after), ink)
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(16.dp, 4.dp)) {
            drawRoundRect(color, cornerRadius = CornerRadius(size.height / 2))
        }
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private val THUMBNAIL = 48.dp

// At 20 ms per dp the usual signals keep their lengths; up to four seconds are still told apart when drawn closer.
private const val THUMBNAIL_MILLIS_PER_DP = 20f
private const val THUMBNAIL_MILLIS = 4_000L
private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_MINUTE = 60
