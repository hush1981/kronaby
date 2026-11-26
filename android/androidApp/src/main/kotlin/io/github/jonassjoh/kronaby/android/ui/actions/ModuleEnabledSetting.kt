package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow

/** Standard setting for every implemented module, independent of pusher assignment. */
@Composable
internal fun ModuleEnabledSetting(checked: Boolean, editable: Boolean, onChange: (Boolean) -> Unit) {
    CompanionSwitchRow(
        stringResource(R.string.module_enabled),
        stringResource(R.string.module_enabled_description),
        checked = checked,
        enabled = editable,
        onChange = onChange,
    )
}
