package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.GestureMark
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.diagnostics.buttonLabel
import io.github.jonassjoh.kronaby.android.ui.diagnostics.gestureLabel
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import java.text.Collator

@Composable
internal fun ModuleScreen(
    module: WatchModule,
    editor: ModuleEditor,
    draft: ModuleDraft,
    previous: ActionTrigger?,
    state: LabState,
    onChange: (ModuleDraft) -> Unit,
    onOpenMode: () -> Unit,
    needsSave: Boolean,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit,
    onTitle: (String) -> Unit = {},
    onTest: (() -> Unit)? = null,
    // Triggers other actions already use, with the title of the action on each.
    taken: Map<ActionTrigger, String> = emptyMap(),
    // Profile names, and the one each pusher uses now.
    profiles: List<String> = emptyList(),
    inUse: (WatchButton) -> String? = { null },
) {
    val action = module.action
    val gestures = WatchGesture.entries.filter { it != WatchGesture.LONG_PRESS_RELEASE }
    val enabled = state.hasSelectedWatch && state.activeAction == null && !state.busy
    val pushers: List<WatchButton?> = listOf(null) + WatchButton.entries
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(module.title))
        module.description?.let { description ->
            Text(
                stringResource(description),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
    val savedTitle = LocalModuleTitles.current[action.name].orEmpty()
    var title by rememberSaveable(action.name) { mutableStateOf(savedTitle) }
    OutlinedTextField(
        value = title,
        onValueChange = {
            title = it.take(MAX_TITLE)
            onTitle(title)
        },
        label = { Text(stringResource(R.string.module_title)) },
        placeholder = { Text(defaultModuleTitle(module)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    editor.Entry(needsSave, onOpenMode)
    if (profiles.isNotEmpty() && !draft.mirror) {
        val current = draft.button?.let(inUse)
        SelectionRow(
            stringResource(R.string.assigned_profile),
            draft.profile ?: current ?: stringResource(R.string.profile_in_use),
            listOf<String?>(null) + profiles,
            { it ?: stringResource(R.string.profile_in_use) },
            enabled,
            { onChange(draft.copy(profile = it?.takeIf { name -> name != current })) },
        )
    }
    SelectionRow(
        stringResource(R.string.assigned_pusher),
        draft.button?.let { stringResource(R.string.pusher_name, buttonLabel(it)) }
            ?: stringResource(R.string.button_unassigned),
        pushers,
        { option ->
            option?.let { button ->
                stringResource(
                    R.string.pusher_assigned_count,
                    stringResource(R.string.pusher_name, buttonLabel(button)),
                    gestures.count { ActionTrigger(button, it) in taken },
                    gestures.size,
                )
            } ?: stringResource(R.string.button_unassigned)
        },
        enabled,
        { onChange(draft.copy(button = it)) },
    )
    SelectionRow(
        stringResource(R.string.trigger_cadence),
        gestureLabel(draft.gesture),
        gestures,
        { option ->
            draft.button?.let { button ->
                stringResource(
                    R.string.gesture_status,
                    gestureLabel(option),
                    taken[ActionTrigger(button, option)]?.let { stringResource(R.string.assignment_taken, it) }
                        ?: stringResource(R.string.assignment_free),
                )
            } ?: gestureLabel(option)
        },
        enabled,
        { onChange(draft.copy(gesture = it)) },
        draft.gesture,
    )
    if (profiles.isNotEmpty()) {
        CompanionSwitchRow(
            stringResource(R.string.mirror_profiles),
            stringResource(R.string.mirror_profiles_description),
            draft.mirror,
            enabled && draft.button != null,
        ) { onChange(draft.copy(mirror = it, profile = null)) }
    }
    if (draft.button == WatchButton.CROWN && draft.gesture == WatchGesture.ULTRA_LONG_PRESS) {
        Text(stringResource(R.string.official_app_conflict), color = MaterialTheme.colorScheme.error)
    }
    if (!state.hasSelectedWatch) Text(stringResource(R.string.select_watch_to_assign))
    if (state.activeAction != null) Text(stringResource(R.string.exit_to_edit))
    CompanionSection(stringResource(R.string.action_settings)) {
        ModuleEnabledSetting(
            checked = draft.enabled,
            editable =
            state.hasSelectedWatch && !state.busy && (state.activeAction == null || state.activeAction == action),
            onChange = { onChange(draft.copy(enabled = it)) },
        )
        editor.Settings(editable = enabled)
    }
    editor.Guide()
    if (previous != null && onTest != null) {
        CompanionRow(
            stringResource(R.string.module_test),
            enabled = enabled && !needsSave && state.connection == SessionState.READY,
            onClick = onTest,
        )
    }
    // A copy without a pusher (listed under "Not on a pusher") can be removed too.
    if (previous != null || action.number > 1) {
        CompanionRow(stringResource(R.string.module_remove), enabled = enabled, onClick = onRemove)
    }
}

@Composable
internal fun <T> SelectionRow(
    heading: String,
    value: String,
    options: List<T>,
    label: @Composable (T) -> String,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    gesture: WatchGesture? = null,
    note: @Composable (T) -> String? = { null },
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    CompanionSection(heading) {
        Box {
            CompanionRow(
                value,
                enabled = enabled,
                onClick = { expanded = true },
                trailing = {
                    gesture?.let { GestureMark(it) }
                    CompanionIcon(CompanionSymbol.CHEVRON_DOWN)
                },
            )
            DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = {
                        Column {
                            Text(label(option))
                            note(option)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }, onClick = {
                        onSelect(option)
                        expanded = false
                    })
                }
            }
        }
    }
}

@Composable
internal fun ActionCatalogue(
    onModule: (WatchAction) -> Unit,
    state: LabState,
    modules: List<WatchModule>,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val collator = remember(locale) { Collator.getInstance(locale) }
    val titles = modules.associate { it.action to stringResource(it.title) }
    val alphabetical = compareBy<WatchModule, String>(collator) { titles.getValue(it.action) }
        .thenBy { it.action.number }
    Box(modifier) {
        CompanionSection(stringResource(R.string.available_modules)) {
            modules.filter { it.action.number == 1 }.sortedWith(alphabetical)
                .forEach { ModuleCatalogueRow(it, state, onModule) }
        }
    }
}

@Composable
private fun ModuleCatalogueRow(module: WatchModule, state: LabState, onModule: (WatchAction) -> Unit) {
    CompanionRow(
        stringResource(module.title),
        onClick = { onModule(module.action) },
        trailing = { CompanionIcon(CompanionSymbol.PLUS) },
    )
}

@Composable
internal fun actionLabel(action: WatchAction, modules: List<WatchModule>): String =
    moduleTitle(modules.single { it.action == action })

private const val MAX_TITLE = 40
