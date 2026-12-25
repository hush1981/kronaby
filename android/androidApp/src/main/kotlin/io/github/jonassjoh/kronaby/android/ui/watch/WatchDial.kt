package io.github.jonassjoh.kronaby.android.ui.watch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import kotlin.math.cos
import kotlin.math.sin

/** How heavy a watch dial is drawn, by the size it is shown in. [minuteMarks] off leaves the hour marks alone. */
internal enum class DialWeight(
    val margin: Dp,
    val ring: Dp,
    val hourHand: Dp,
    val minuteHand: Dp,
    val smallHand: Dp,
    val hub: Dp,
    val smallHub: Dp,
    val minuteMarks: Boolean,
) {
    LARGE(4.dp, 2.dp, 5.dp, 3.dp, 2.dp, 4.dp, 2.dp, true),
    MEDIUM(2.dp, 1.5.dp, 4.dp, 2.5.dp, 1.5.dp, 3.dp, 1.5.dp, true),
    SMALL(1.dp, 1.dp, 2.5.dp, 1.5.dp, 1.5.dp, 1.5.dp, 0.dp, false),
}

/** Ring and marks of a watch with [faces] dials, the main one included. */
internal fun DrawScope.dialMarks(faces: Int, weight: DialWeight, ink: Color, faint: Color) {
    val dial = DialGeometry(size, weight.margin.toPx(), faces)
    drawCircle(ink, dial.radius, dial.center, style = Stroke(weight.ring.toPx()))
    for (mark in 0 until MINUTE_MARKS) {
        val hour = mark % MINUTE_MARKS_PER_HOUR == 0
        if (!hour && !weight.minuteMarks) continue
        val inner = if (hour) 0.88f else 0.94f
        val bold = hour && weight.minuteMarks
        tick(dial.center, dial.radius, mark * 6.0, inner, if (hour) ink else faint, if (bold) 2f else 1f)
    }
    dial.smallCenters.forEach { center ->
        drawCircle(faint, dial.smallRadius, center, style = Stroke(1.dp.toPx()))
        if (weight.minuteMarks) {
            for (mark in 0 until HOUR_MARKS) tick(center, dial.smallRadius, mark * 30.0, 0.8f, faint, 1f)
        }
    }
}

/** The hands on top of [dialMarks], main dial first in [hands]; a dial whose position is not known has none. */
internal fun DrawScope.dialHands(
    faces: Int,
    weight: DialWeight,
    hands: List<HandAngles?>,
    ink: Color,
    small: Color = ink,
) {
    val dial = DialGeometry(size, weight.margin.toPx(), faces)
    dial.smallCenters.forEachIndexed { index, center ->
        hands.getOrNull(index + 1)?.let {
            hand(center, dial.smallRadius * 0.85f, it.hour.toDouble(), small, weight.smallHand.toPx())
        }
        drawCircle(ink, weight.smallHub.toPx(), center)
    }
    hands.getOrNull(0)?.let { main ->
        hand(dial.center, dial.radius * 0.5f, main.hour.toDouble(), ink, weight.hourHand.toPx())
        hand(dial.center, dial.radius * 0.78f, main.minute.toDouble(), ink, weight.minuteHand.toPx())
    }
    drawCircle(ink, weight.hub.toPx(), dial.center)
}

private class DialGeometry(area: Size, margin: Float, faces: Int) {
    val center = Offset(area.width / 2, area.height / 2)
    val radius = area.minDimension / 2 - margin
    val smallRadius = radius * 0.24f

    // Two small dials: face 1 right, face 2 left (Apex print), slightly below the centre. A single small dial sits
    // centred towards 6 o'clock.
    val smallCenters: List<Offset> = when {
        faces < 2 -> emptyList()

        faces == 2 -> listOf(Offset(center.x, center.y + radius * 0.45f))

        else -> listOf(
            Offset(center.x + radius * 0.4f, center.y + radius * 0.18f),
            Offset(center.x - radius * 0.4f, center.y + radius * 0.18f),
        )
    }
}

private const val MINUTE_MARKS = 60
private const val MINUTE_MARKS_PER_HOUR = 5
private const val HOUR_MARKS = 12

private fun DrawScope.tick(center: Offset, radius: Float, degrees: Double, inner: Float, color: Color, width: Float) =
    drawLine(
        color,
        onCircle(center, radius * inner, degrees),
        onCircle(center, radius, degrees),
        width * density,
    )

private fun DrawScope.hand(center: Offset, length: Float, degrees: Double, color: Color, width: Float) =
    drawLine(color, center, onCircle(center, length, degrees), width, cap = StrokeCap.Round)

/** The point [degrees] clockwise from 12 o'clock. */
private fun onCircle(center: Offset, radius: Float, degrees: Double): Offset {
    val angle = Math.toRadians(degrees - 90)
    return Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
}
