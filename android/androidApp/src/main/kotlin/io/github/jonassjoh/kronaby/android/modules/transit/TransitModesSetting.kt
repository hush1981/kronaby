package io.github.jonassjoh.kronaby.android.modules.transit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.actions.TitleSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.core.actions.TransitMode

/** One row summarising the allowed transport types; the switches live in a dialog. */
@Composable
internal fun TransitModesSetting(modes: Set<TransitMode>, editable: Boolean, onChange: (Set<TransitMode>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.transit_modes)
    CompanionRow(
        title,
        subtitle = modesSummary(modes),
        enabled = editable,
        onClick = { open = true },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
    )
    if (open && editable) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TransitMode.entries.forEach { mode ->
                        TitleSwitchRow(stringResource(modeLabel(mode)), mode in modes) { selected ->
                            onChange(if (selected) modes + mode else modes - mode)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.dial_close)) }
            },
        )
    }
}

@Composable
private fun modesSummary(modes: Set<TransitMode>): String {
    val locale = LocalConfiguration.current.locales[0]
    val labels = TransitMode.entries.filter { it in modes }.map { stringResource(modeLabel(it)) }
    return when {
        modes.containsAll(TransitMode.entries) -> stringResource(R.string.transit_modes_all)
        labels.isEmpty() -> stringResource(R.string.transit_modes_none)
        else -> (listOf(labels.first()) + labels.drop(1).map { it.lowercase(locale) }).joinToString(", ")
    }
}

private fun modeLabel(mode: TransitMode): Int = when (mode) {
    TransitMode.TRAIN -> R.string.transit_train
    TransitMode.METRO -> R.string.transit_metro
    TransitMode.TRAM -> R.string.transit_tram
    TransitMode.BUS -> R.string.transit_bus
    TransitMode.FERRY -> R.string.transit_ferry
    TransitMode.ON_DEMAND -> R.string.transit_on_demand
    TransitMode.NATIONAL_TRAIN -> R.string.transit_national_train
    TransitMode.ACCESSIBLE_BUS -> R.string.transit_accessible_bus
}
