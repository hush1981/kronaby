package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R

/**
 * Switch for a watch setting the official Kronaby app can also write. Turning it on asks first, because two apps
 * managing the same setting overwrite each other. Turning it off needs no confirmation.
 */
@Composable
internal fun OfficialAppSwitch(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    CompanionSwitchRow(title, description, checked, enabled) { on ->
        if (on) confirming = true else onChange(false)
    }
    if (confirming) {
        OfficialAppConfirmation(onDismiss = { confirming = false }) {
            confirming = false
            onChange(true)
        }
    }
}

/** Asks before this app takes over a setting the official Kronaby app may also manage. */
@Composable
internal fun OfficialAppConfirmation(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.official_app_conflict_title)) },
        text = { Text(stringResource(R.string.official_app_conflict_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.official_app_conflict_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.saved_watches_cancel)) }
        },
    )
}
