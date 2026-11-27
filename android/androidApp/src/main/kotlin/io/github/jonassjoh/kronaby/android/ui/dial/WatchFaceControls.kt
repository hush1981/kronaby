package io.github.jonassjoh.kronaby.android.ui.dial

import androidx.compose.foundation.layout.Column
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
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.OfficialAppConfirmation
import io.github.jonassjoh.kronaby.core.dial.DialAccess
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode

/** Selector row whose dialog lists each choice with a one-line description. */
@Composable
private fun <T> DescribedChoice(
    title: String,
    subtitle: String,
    options: List<T>,
    label: @Composable (T) -> String,
    description: @Composable (T) -> String,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    CompanionRow(
        title,
        subtitle = subtitle,
        enabled = enabled,
        onClick = { open = true },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
    )
    if (open && enabled) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEach { option ->
                        CompanionRow(label(option), subtitle = description(option), onClick = {
                            open = false
                            onSelect(option)
                        })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.saved_watches_cancel)) }
            },
        )
    }
}

@Composable
internal fun WatchFaceModeSetting(mode: WatchFaceMode, enabled: Boolean, onChange: (WatchFaceMode) -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    DescribedChoice(
        stringResource(R.string.dial_mode),
        modeLabel(mode),
        WatchFaceMode.entries,
        { modeLabel(it) },
        { modeDescription(it) },
        enabled,
    ) { selected ->
        // Managed competes with the official app for the face and clock, so it asks first.
        if (selected == WatchFaceMode.MANAGED && mode != WatchFaceMode.MANAGED) {
            confirming = true
        } else {
            onChange(selected)
        }
    }
    if (confirming) {
        OfficialAppConfirmation(onDismiss = { confirming = false }) {
            confirming = false
            onChange(WatchFaceMode.MANAGED)
        }
    }
}

@Composable
internal fun DialAccessSetting(access: DialAccess, faceCount: Int, enabled: Boolean, onChange: (DialAccess) -> Unit) {
    // Before the watch reports its faces, every choice is offered.
    val options = if (faceCount > 0) DialAccess.options(faceCount) else DialAccess.entries
    val shown = if (access in options) access else DialAccess.ALL
    DescribedChoice(
        stringResource(R.string.dial_access),
        stringResource(R.string.dial_choice_summary, accessLabel(shown), accessDescription(shown)),
        options,
        { accessLabel(it) },
        { accessDescription(it) },
        enabled,
        onChange,
    )
}

@Composable
private fun modeLabel(mode: WatchFaceMode): String = stringResource(
    when (mode) {
        WatchFaceMode.MANAGED -> R.string.dial_mode_managed
        WatchFaceMode.RESTORE_ONLY -> R.string.dial_mode_restore_only
        WatchFaceMode.OFF -> R.string.dial_mode_off
    },
)

@Composable
private fun modeDescription(mode: WatchFaceMode): String = stringResource(
    when (mode) {
        WatchFaceMode.MANAGED -> R.string.dial_mode_managed_description
        WatchFaceMode.RESTORE_ONLY -> R.string.dial_mode_restore_only_description
        WatchFaceMode.OFF -> R.string.dial_mode_off_description
    },
)

@Composable
private fun accessLabel(access: DialAccess): String = stringResource(
    when (access) {
        DialAccess.ALL -> R.string.dial_access_all
        DialAccess.MAIN -> R.string.dial_access_main
        DialAccess.NONE -> R.string.dial_access_none
    },
)

@Composable
private fun accessDescription(access: DialAccess): String = stringResource(
    when (access) {
        DialAccess.ALL -> R.string.dial_access_all_description
        DialAccess.MAIN -> R.string.dial_access_main_description
        DialAccess.NONE -> R.string.dial_access_none_description
    },
)
