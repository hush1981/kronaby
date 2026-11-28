package io.github.jonassjoh.kronaby.android.ui.calibration

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.calibration.CalibrationController
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.core.calibration.CalibrationHand
import io.github.jonassjoh.kronaby.core.calibration.HandCalibration

@Composable
internal fun CalibrationScreen(controller: CalibrationController) {
    val state by controller.state.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, (state.hands.size - 1).coerceAtLeast(0))
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(controller, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) controller.finish() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.finish()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            controller.clearMessage()
        }
    }
    PageTitle(stringResource(R.string.calibration_title))
    Text(stringResource(R.string.calibration_description))
    if (!state.available) Text(stringResource(R.string.calibration_unavailable))
    if (!state.active) {
        CompanionRow(
            stringResource(R.string.calibration_start),
            enabled = state.available && !state.busy,
            onClick = {
                if (!controller.start()) {
                    Toast.makeText(context, R.string.calibration_start_busy, Toast.LENGTH_LONG).show()
                }
            },
        )
        if (state.needsRecovery) {
            CompanionRow(
                stringResource(R.string.calibration_recover),
                subtitle = stringResource(R.string.calibration_recover_description),
                enabled = state.canEnd && !state.busy,
                onClick = { controller.endWatchMode() },
            )
        }
    } else {
        if (state.hands.isNotEmpty()) {
            DialChoice(
                stringResource(R.string.calibration_hand),
                index,
                state.hands.indices.toList(),
                { handLabel(state.hands[it]) },
                !state.busy && !state.ending,
                { selected = it },
            )
            val hand = state.hands[index]
            val label = handLabel(hand)
            Row {
                HandCalibration.INCREMENTS.forEach { increment ->
                    val description = stringResource(R.string.calibration_move, label, increment)
                    TextButton(
                        onClick = { controller.move(hand, increment) },
                        enabled = !state.busy && !state.ending,
                        modifier = Modifier.semantics { contentDescription = description },
                    ) { Text(if (increment > 0) "+$increment" else increment.toString()) }
                }
            }
        }
        CompanionRow(
            stringResource(R.string.calibration_end),
            enabled = !state.ending,
            onClick = controller::finish,
        )
    }
    if (state.busy) LinearProgressIndicator()
}

@Composable
private fun handLabel(hand: CalibrationHand): String {
    val face = stringResource(
        when (hand.face) {
            0 -> R.string.calibration_main
            1 -> R.string.calibration_subdial_one
            else -> R.string.calibration_subdial_two
        },
    )
    val name = stringResource(
        when {
            !hand.paired -> R.string.calibration_single_hand
            hand.hand == 0 -> R.string.calibration_hour_hand
            else -> R.string.calibration_minute_hand
        },
    )
    return stringResource(R.string.calibration_hand_label, face, name)
}
