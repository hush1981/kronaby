package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.modules.WatchModule

/** User-given action titles by action name (fork), provided by KronabyScreen. */
internal val LocalModuleTitles = compositionLocalOf<Map<String, String>> { emptyMap() }

/** Instances are told apart by their title and pusher; the internal copy number is not shown (fork). */
@Composable
internal fun defaultModuleTitle(module: WatchModule): String = stringResource(module.title)

@Composable
internal fun moduleTitle(module: WatchModule): String =
    LocalModuleTitles.current[module.action.name]?.takeIf { it.isNotBlank() } ?: defaultModuleTitle(module)
