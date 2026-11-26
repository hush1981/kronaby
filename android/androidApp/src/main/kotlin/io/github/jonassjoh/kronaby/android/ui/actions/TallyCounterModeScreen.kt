package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.modules.tally.TallyCounterModule
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.core.actions.TallyCounter
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun TallyCounterModeScreen(model: TallyCounterModule, hostState: StateFlow<LabState>) {
    val module by model.state.collectAsStateWithLifecycle()
    val state by hostState.collectAsStateWithLifecycle()
    PageTitle(stringResource(R.string.action_counter))
    Text(
        module.counter.value.toString(),
        style = MaterialTheme.typography.displayLarge,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(stringResource(if (module.counter.active) R.string.tally_active else R.string.tally_idle))
    val moduleEnabled = state.moduleEnablement.isEnabled(WatchAction.TALLY_COUNTER)
    val enabled = moduleEnabled && module.counter.active && model.canDisplay && !state.busy
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        val decrease = stringResource(R.string.counter_decrement_by, 1)
        OutlinedButton(
            onClick = { model.adjust(-1) },
            enabled = enabled && module.counter.value > TallyCounter.MIN_VALUE,
            modifier = Modifier.weight(1f).semantics { contentDescription = decrease },
        ) { Text("−", style = MaterialTheme.typography.headlineMedium) }
        val increase = stringResource(R.string.counter_increment_by, 1)
        OutlinedButton(
            onClick = { model.adjust(1) },
            enabled = enabled && module.counter.value < TallyCounter.MAX_VALUE,
            modifier = Modifier.weight(1f).semantics { contentDescription = increase },
        ) { Text("+", style = MaterialTheme.typography.headlineMedium) }
    }
    if (module.counter.active) {
        Button(onClick = model::deactivate, enabled = !state.busy) { Text(stringResource(R.string.stop_counter)) }
        OutlinedButton(onClick = model::reset, enabled = enabled) { Text(stringResource(R.string.tally_reset)) }
    } else {
        Button(
            onClick = { model.start() },
            enabled = moduleEnabled && model.canDisplay && !state.busy && !module.restoreRequired,
        ) { Text(stringResource(R.string.tally_start)) }
    }
    if (!model.canDisplay) Text(stringResource(R.string.tally_unavailable))
    if (module.restoreRequired && !module.counter.active) {
        Text(stringResource(R.string.tally_recovery))
        OutlinedButton(onClick = model::returnToTime, enabled = model.canDisplay && !state.busy) {
            Text(stringResource(R.string.return_to_time))
        }
    }
}
