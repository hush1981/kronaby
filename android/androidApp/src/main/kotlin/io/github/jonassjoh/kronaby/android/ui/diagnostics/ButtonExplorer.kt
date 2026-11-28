package io.github.jonassjoh.kronaby.android.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.core.connection.ButtonExploration
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun ButtonExplorer(exploration: ButtonExploration, canObserve: Boolean, onClear: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.explorer_help))
        if (!canObserve) Text(stringResource(R.string.explorer_unavailable))

        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.explorer_gesture), Modifier.weight(2f))
            WatchButton.entries.forEach { Text(buttonLabel(it), Modifier.weight(1f)) }
        }
        HorizontalDivider()
        WatchGesture.entries.forEach { gesture ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(gestureLabel(gesture), Modifier.weight(2f), style = MaterialTheme.typography.bodySmall)
                WatchButton.entries.forEach { button ->
                    val count = exploration.counts[WatchButtonEvent(button.wireId, gesture.wireId)]
                    Text(
                        if (count == null) stringResource(R.string.explorer_unobserved) else count.toString(),
                        Modifier.weight(1f),
                    )
                }
            }
        }
        Text(stringResource(R.string.explorer_matrix_help), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.explorer_recent), style = MaterialTheme.typography.titleMedium)
        if (exploration.recent.isEmpty()) Text(stringResource(R.string.explorer_empty))
        val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
        exploration.recent.asReversed().forEach { observation ->
            val event = observation.event
            Text(
                stringResource(
                    R.string.explorer_event,
                    timeFormat.format(Instant.ofEpochMilli(observation.timestampMillis)),
                    buttonLabel(event.button),
                    event.buttonId,
                    gestureLabel(event.gesture),
                    event.gestureId,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedButton(onClick = onClear, enabled = exploration.recent.isNotEmpty()) {
            Text(stringResource(R.string.explorer_clear))
        }
    }
}

@Composable
internal fun buttonLabel(button: WatchButton?): String = stringResource(buttonLabelRes(button))

internal fun buttonLabelRes(button: WatchButton?): Int = (
    when (button) {
        WatchButton.TOP -> R.string.button_top
        WatchButton.CROWN -> R.string.button_crown
        WatchButton.BOTTOM -> R.string.button_bottom
        null -> R.string.identity_unknown
    }
    )

@Composable
internal fun gestureLabel(gesture: WatchGesture?): String = stringResource(gestureLabelRes(gesture))

internal fun gestureLabelRes(gesture: WatchGesture?): Int = (
    when (gesture) {
        WatchGesture.PRESS -> R.string.gesture_press
        WatchGesture.LONG_PRESS -> R.string.gesture_long
        WatchGesture.DOUBLE_PRESS -> R.string.gesture_double
        WatchGesture.TRIPLE_PRESS -> R.string.gesture_triple
        WatchGesture.QUADRUPLE_PRESS -> R.string.gesture_quadruple
        WatchGesture.DOUBLE_LONG_PRESS -> R.string.gesture_double_long
        WatchGesture.TRIPLE_LONG_PRESS -> R.string.gesture_triple_long
        WatchGesture.QUADRUPLE_LONG_PRESS -> R.string.gesture_quadruple_long
        WatchGesture.ULTRA_LONG_PRESS -> R.string.gesture_ultra_long
        WatchGesture.LONG_PRESS_RELEASE -> R.string.gesture_release
        null -> R.string.identity_unknown
    }
    )
