package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow

/** Standard setting for every implemented module, independent of pusher assignment. */
@Composable
internal fun ModuleEnabledSetting(checked: Boolean, editable: Boolean, onChange: (Boolean) -> Unit) {
    TitleSwitchRow(stringResource(R.string.module_enabled), checked, editable, onChange)
}

/** A switch row whose title needs no explanation, so it has no subtitle line. */
@Composable
internal fun TitleSwitchRow(title: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    CompanionRow(
        title,
        modifier = Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        enabled = enabled,
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}
