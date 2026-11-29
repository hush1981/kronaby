package io.github.jonassjoh.kronaby.android.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.jonassjoh.kronaby.android.dial.DialState
import io.github.jonassjoh.kronaby.android.dial.previewHands
import io.github.jonassjoh.kronaby.android.ui.dial.contentLabel
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fork: a digital twin of the watch on the home screen. Main hands follow the time; subdials show what this app
 * last wrote (remote hands, kept per watch) or what the watch computes itself (weekday, date, time, world time).
 */
@Composable
internal fun WatchPreview(face: DialState, title: String, status: String) {
    var now by remember { mutableStateOf(Instant.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Only while the screen is in front, and exactly on each full minute, when the watch's own hands move.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = Instant.now()
                delay(MILLIS_PER_MINUTE - now.toEpochMilli() % MILLIS_PER_MINUTE + TICK_MARGIN_MILLIS)
            }
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.outline
    val faces = face.shown.faces.takeIf { it > 0 } ?: DEFAULT_FACES
    val dials = face.configuration.dials
    Column(Modifier.widthIn(max = 280.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension / 2 - 4.dp.toPx()
            drawCircle(ink, radius, center, style = Stroke(2.dp.toPx()))
            for (mark in 0 until 60) {
                val long = mark % 5 == 0
                tick(
                    center,
                    radius,
                    mark * 6.0,
                    if (long) 0.88f else 0.94f,
                    if (long) ink else faint,
                    if (long) 2f else 1f,
                )
            }
            // Two subdials: face 1 right, face 2 left (Apex print), slightly below the centre. A single subdial sits
            // centred towards 6 o'clock.
            val subRadius = radius * 0.24f
            val subCenters = if (faces == 2) {
                listOf(Offset(center.x, center.y + radius * 0.45f))
            } else {
                listOf(
                    Offset(center.x + radius * 0.4f, center.y + radius * 0.18f),
                    Offset(center.x - radius * 0.4f, center.y + radius * 0.18f),
                )
            }
            for (index in 1 until faces.coerceAtMost(DEFAULT_FACES)) {
                val c = subCenters[index - 1]
                drawCircle(faint, subRadius, c, style = Stroke(1.dp.toPx()))
                for (mark in 0 until 12) tick(c, subRadius, mark * 30.0, 0.8f, faint, 1f)
                face.previewHands(index, now)?.let {
                    hand(c, subRadius * 0.85f, it.hour.toDouble(), accent, 2.dp.toPx())
                }
                drawCircle(ink, 2.dp.toPx(), c)
            }
            face.previewHands(0, now)?.let { main ->
                hand(center, radius * 0.5f, main.hour.toDouble(), ink, 5.dp.toPx())
                hand(center, radius * 0.78f, main.minute.toDouble(), ink, 3.dp.toPx())
            }
            drawCircle(ink, 4.dp.toPx(), center)
        }
        Spacer(Modifier.height(8.dp))
        if (faces > 1) {
            Row(Modifier.fillMaxWidth()) {
                listOf(2, 1).filter { it < faces }.forEach { index ->
                    val label = dials.getOrNull(index)?.content?.let { contentLabel(it) }.orEmpty()
                    val preview = face.previews.getOrNull(index)?.let { " · $it" }.orEmpty()
                    Text(
                        label + preview,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(status, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

// Main dial plus two subdials; assumed until the watch has reported its own layout once.
private const val DEFAULT_FACES = 3
private const val MILLIS_PER_MINUTE = 60_000L
private const val TICK_MARGIN_MILLIS = 50L

private fun DrawScope.tick(c: Offset, r: Float, degrees: Double, inner: Float, color: Color, width: Float) {
    val a = Math.toRadians(degrees - 90)
    drawLine(
        color,
        Offset(c.x + r * inner * cos(a).toFloat(), c.y + r * inner * sin(a).toFloat()),
        Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()),
        width * density,
    )
}

private fun DrawScope.hand(c: Offset, length: Float, degrees: Double, color: Color, width: Float) {
    val a = Math.toRadians(degrees - 90)
    drawLine(
        color,
        c,
        Offset(c.x + length * cos(a).toFloat(), c.y + length * sin(a).toFloat()),
        width,
        cap = StrokeCap.Round,
    )
}
