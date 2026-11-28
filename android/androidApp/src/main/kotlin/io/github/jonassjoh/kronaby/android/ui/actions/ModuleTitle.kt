package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.WatchModule

/** User-given action titles by action name (fork), provided by KronabyScreen. */
internal val LocalModuleTitles = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
internal fun defaultModuleTitle(module: WatchModule): String = if (module.action.number == 1) {
    stringResource(module.title)
} else {
    stringResource(R.string.module_copy_name, stringResource(module.title), module.action.number)
}

@Composable
internal fun moduleTitle(module: WatchModule): String =
    LocalModuleTitles.current[module.action.name]?.takeIf { it.isNotBlank() } ?: defaultModuleTitle(module)
