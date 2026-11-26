package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.WatchModule

@Composable
internal fun moduleTitle(module: WatchModule): String = if (module.action.number == 1) {
    stringResource(module.title)
} else {
    stringResource(R.string.module_copy_name, stringResource(module.title), module.action.number)
}
