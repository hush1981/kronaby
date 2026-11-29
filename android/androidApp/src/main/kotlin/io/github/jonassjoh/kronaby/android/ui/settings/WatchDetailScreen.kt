package io.github.jonassjoh.kronaby.android.ui.settings

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.persistence.SavedWatch
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.designsystem.copyOnLongPress
import io.github.jonassjoh.kronaby.android.ui.watch.connectionLabel
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.protocol.BatteryLevel

@Composable
internal fun savedWatchName(watch: SavedWatch): String =
    watch.name.ifEmpty { stringResource(R.string.saved_watches_unnamed) }

/** Status line for a saved watch in lists: only the selected watch can be connected. */
@Composable
internal fun savedWatchStatus(watch: SavedWatch, state: LabState): String =
    if (state.selectedWatchAddress == watch.address) {
        connectionLabel(state.connection)
    } else {
        stringResource(R.string.state_disconnected)
    }

/** One saved watch: its connection, what it reports, and rename/forget. */
@Composable
internal fun WatchDetailScreen(
    model: WatchRuntime,
    state: LabState,
    address: String?,
    onReconnect: () -> Unit,
    onForgotten: () -> Unit,
) {
    val watch = state.savedWatches.firstOrNull { it.address == address } ?: return
    val selected = state.selectedWatchAddress == watch.address
    val connected = selected && state.connection == SessionState.READY
    val idle = state.connection == SessionState.DISCONNECTED && !state.busy
    val context = LocalContext.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    var forgetPending by rememberSaveable { mutableStateOf(false) }

    PageTitle(savedWatchName(watch))
    Text(savedWatchStatus(watch, state), style = MaterialTheme.typography.titleMedium)

    if (connected) {
        CompanionSection(stringResource(R.string.section_watch)) {
            state.compatibility?.information?.let { information ->
                val unknown = stringResource(R.string.identity_unknown)
                CompanionRow(
                    stringResource(R.string.identity_model, information.model ?: unknown),
                    Modifier.copyOnLongPress(information.model),
                )
                CompanionRow(
                    stringResource(R.string.identity_firmware, information.firmware ?: unknown),
                    Modifier.copyOnLongPress(information.firmware),
                )
            }
            BatteryRow(state)
            CompanionRow(stringResource(R.string.disconnect), onClick = model::disconnect)
        }
    } else if (idle) {
        CompanionRow(
            stringResource(R.string.connect_watch),
            onClick = {
                if (selected || model.selectSavedWatch(watch.address)) onReconnect()
            },
        )
    } else if (selected) {
        CompanionRow(stringResource(R.string.cancel_connection), onClick = model::disconnect)
    }

    CompanionSection(stringResource(R.string.saved_watches_manage)) {
        CompanionRow(stringResource(R.string.saved_watches_rename), enabled = !state.busy, onClick = {
            name = watch.name
            renaming = true
        }, trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) })
        CompanionRow(stringResource(R.string.forget_watch), onClick = { forgetting = true })
    }

    // Forgetting a connected watch disconnects first; the actual forget waits until the link is closed.
    LaunchedEffect(forgetPending, idle) {
        if (forgetPending && idle) {
            forgetPending = false
            if (model.forgetSavedWatch(watch.address)) {
                onForgotten()
                // A slot without saved watches is not listed any more; drop it so the list and slots stay in step.
                val app = context.applicationContext as KronabyApplication
                if (model.state.value.savedWatches.isEmpty() && app.removeSlot(model.slot)) {
                    (context as? android.app.Activity)?.recreate()
                }
            }
        }
    }

    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.saved_watches_rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.saved_watches_name)) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (!SavedWatch.validName(name.trim())) {
                        Toast.makeText(context, R.string.saved_watches_invalid_name, Toast.LENGTH_SHORT).show()
                    } else if (model.renameSavedWatch(watch.address, name)) {
                        renaming = false
                    }
                }) { Text(stringResource(R.string.saved_watches_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.saved_watches_cancel)) }
            },
        )
    }
    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text(stringResource(R.string.forget_watch)) },
            text = { Text(stringResource(R.string.saved_watches_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    forgetting = false
                    if (!idle && selected) model.disconnect()
                    forgetPending = true
                }) { Text(stringResource(R.string.forget_watch)) }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = false }) { Text(stringResource(R.string.saved_watches_cancel)) }
            },
        )
    }
}

@Composable
private fun BatteryRow(state: LabState) {
    val battery = state.battery
    val level = battery.level?.let {
        stringResource(
            when (it) {
                BatteryLevel.NORMAL -> R.string.watch_battery_normal
                BatteryLevel.LOW -> R.string.watch_battery_low
                BatteryLevel.CRITICAL -> R.string.watch_battery_critical
            },
        )
    }
    val value = listOfNotNull(
        battery.percent?.let { stringResource(R.string.watch_battery_percent, it) },
        level,
        stringResource(R.string.watch_battery_charging).takeIf { battery.charging == true },
    ).joinToString(" · ").ifEmpty { stringResource(R.string.watch_battery_unknown) }
    CompanionRow(stringResource(R.string.watch_battery_title), subtitle = value)
}
