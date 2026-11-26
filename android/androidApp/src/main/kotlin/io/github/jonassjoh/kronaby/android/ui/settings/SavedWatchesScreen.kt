package io.github.jonassjoh.kronaby.android.ui.settings

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.persistence.SavedWatch
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.core.connection.SessionState

@Composable
internal fun SavedWatchesScreen(model: WatchRuntime, state: LabState, onReconnect: () -> Unit, onAdd: () -> Unit) {
    PageTitle(stringResource(R.string.saved_watches_title))
    val editable = state.connection == SessionState.DISCONNECTED && !state.busy
    val context = LocalContext.current
    var renameAddress by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var forgetAddress by rememberSaveable { mutableStateOf<String?>(null) }
    Text(stringResource(R.string.saved_watches_help), style = MaterialTheme.typography.bodyMedium)
    if (!editable) Text(stringResource(R.string.saved_watches_disconnect), style = MaterialTheme.typography.bodySmall)
    if (state.savedWatches.isEmpty()) Text(stringResource(R.string.saved_watches_empty))
    state.savedWatches.forEach { watch ->
        val selected = state.selectedWatchAddress == watch.address
        CompanionSection(watch.name.ifEmpty { stringResource(R.string.saved_watches_unnamed) }) {
            Text(watch.address, style = MaterialTheme.typography.bodySmall)
            CompanionRow(
                stringResource(if (selected) R.string.saved_watches_selected else R.string.saved_watches_select),
                enabled = editable && !selected,
                onClick = { model.selectSavedWatch(watch.address) },
            )
            CompanionRow(stringResource(R.string.saved_watches_rename), enabled = editable, onClick = {
                name = watch.name
                renameAddress = watch.address
            })
            CompanionRow(stringResource(R.string.forget_watch), enabled = editable, onClick = {
                forgetAddress = watch.address
            })
        }
    }
    if (state.hasRememberedWatch) {
        CompanionRow(stringResource(R.string.reconnect_saved_watch), enabled = editable, onClick = onReconnect)
    }
    CompanionRow(stringResource(R.string.saved_watches_add), enabled = editable, onClick = onAdd)
    val renamed = state.savedWatches.firstOrNull { it.address == renameAddress }
    if (renamed != null && editable) {
        AlertDialog(
            onDismissRequest = { renameAddress = null },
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
                    } else if (model.renameSavedWatch(renamed.address, name)) {
                        renameAddress = null
                    }
                }) { Text(stringResource(R.string.saved_watches_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameAddress = null }) { Text(stringResource(R.string.saved_watches_cancel)) }
            },
        )
    }
    val forgotten = state.savedWatches.firstOrNull { it.address == forgetAddress }
    if (forgotten != null && editable) {
        AlertDialog(
            onDismissRequest = { forgetAddress = null },
            title = { Text(stringResource(R.string.forget_watch)) },
            text = { Text(stringResource(R.string.saved_watches_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    if (model.forgetSavedWatch(forgotten.address)) forgetAddress = null
                }) { Text(stringResource(R.string.forget_watch)) }
            },
            dismissButton = {
                TextButton(onClick = { forgetAddress = null }) { Text(stringResource(R.string.saved_watches_cancel)) }
            },
        )
    }
}
