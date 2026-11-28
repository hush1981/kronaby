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
import io.github.jonassjoh.kronaby.android.dial.DialState
import io.github.jonassjoh.kronaby.android.ui.dial.contentLabel
import io.github.jonassjoh.kronaby.core.dial.DialContent
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fork: a digital twin of the watch on the home screen. Main hands follow the time; subdials show what this app
 * last wrote (remote hands) or what the watch computes itself (weekday, date, 24-hour world time).
 */
@Composable
internal fun WatchPreview(face: DialState, title: String, status: String) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = LocalDateTime.now()
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.outline
    val faces = face.capabilities.faceCount.takeIf { it > 0 } ?: 3
    val modes = face.shownModes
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
            // Subdials: face 1 right, face 2 left (Apex print), slightly below the centre.
            val subRadius = radius * 0.24f
            val subCenters = listOf(
                Offset(center.x + radius * 0.4f, center.y + radius * 0.18f),
                Offset(center.x - radius * 0.4f, center.y + radius * 0.18f),
            )
            for (index in 1 until faces.coerceAtMost(3)) {
                val c = subCenters[index - 1]
                drawCircle(faint, subRadius, c, style = Stroke(1.dp.toPx()))
                for (mark in 0 until 12) tick(c, subRadius, mark * 30.0, 0.8f, faint, 1f)
                subdialAngle(index, modes.getOrNull(index), face, dials.getOrNull(index)?.content, now)?.let {
                    hand(c, subRadius * 0.85f, it.toDouble(), accent, 2.dp.toPx())
                }
                drawCircle(ink, 2.dp.toPx(), c)
            }
            val remoteMain = face.shownHands.getOrNull(0)?.takeIf { modes.getOrNull(0) == REMOTE_MAIN }
            val hourAngle = remoteMain?.hour?.toDouble() ?: ((now.hour % 12) * 30 + now.minute / 2.0)
            val minuteAngle = remoteMain?.minute?.toDouble() ?: (now.minute * 6.0)
            hand(center, radius * 0.5f, hourAngle, ink, 5.dp.toPx())
            hand(center, radius * 0.78f, minuteAngle, ink, 3.dp.toPx())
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

private const val REMOTE_MAIN = 3
private const val MODE_DATE = 0
private const val MODE_WORLD = 1
private const val MODE_WEEKDAY = 28

private fun subdialAngle(index: Int, mode: Int?, face: DialState, content: DialContent?, now: LocalDateTime): Int? {
    face.shownHands.getOrNull(index)?.let { return it.hour }
    val effective = mode ?: when (content) {
        DialContent.DAY_OF_WEEK -> MODE_WEEKDAY
        DialContent.DATE -> MODE_DATE
        else -> null
    }
    return when (effective) {
        // SUN at the top, then MON … SAT clockwise.
        MODE_WEEKDAY -> now.dayOfWeek.value % 7 * 360 / 7
        MODE_DATE -> (now.dayOfMonth - 1) * 360 / 31
        MODE_WORLD -> if (index in face.capabilities.twentyFourHourDials) {
            (now.hour * 60 + now.minute) / 4
        } else {
            (now.hour % 12) * 30 + now.minute / 2
        }
        else -> null
    }
}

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
