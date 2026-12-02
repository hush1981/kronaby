package io.github.jonassjoh.kronaby.android.ui.actions

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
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
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlinx.coroutines.launch

// The design choice lives in the same file ("appearance").
/** How the Pushers page shows the gestures: all three buttons in one grid, or one list per button. */
internal object PushersView {
    private const val FILE = "appearance"
    private const val KEY = "pushers_grid"
    private const val DEFAULT = true

    fun grid(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, DEFAULT)

    fun set(context: Context, grid: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY, grid) }
    }
}

@Composable
internal fun PushersScreen(
    state: LabState,
    modules: List<WatchModule>,
    onAssignment: (WatchButton, WatchGesture) -> Unit,
    onModule: (WatchAction) -> Unit,
    onCopy: (WatchAction) -> Unit = {},
    profiles: List<ButtonProfile> = emptyList(),
    activeProfiles: ActiveProfiles = ActiveProfiles(),
    onProfile: (String) -> Boolean = { false },
) {
    val catalogue = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    PageTitle(stringResource(R.string.menu_pushers))
    // Chosen under Settings → Design.
    val context = LocalContext.current
    ProfilePicker(profiles, activeProfiles) {
        if (!onProfile(it)) Toast.makeText(context, R.string.profiles_apply_failed, Toast.LENGTH_SHORT).show()
    }
    val grid = remember(context) { PushersView.grid(context) }
    if (grid) GestureGrid(state, modules, onAssignment)
    if (!grid) {
        WatchButton.entries.forEach { button ->
            CompanionSection(stringResource(R.string.pusher_name, buttonLabel(button))) {
                val assigned = state.assignments.filter {
                    it.trigger.button == button
                }.sortedBy { it.trigger.gesture.wireId }
                if (assigned.isEmpty()) {
                    CompanionRow(
                        stringResource(R.string.button_unassigned),
                        muted = true,
                        onClick = { scope.launch { catalogue.bringIntoView() } },
                    )
                } else {
                    assigned.forEach { assignment ->
                        CompanionRow(
                            actionLabel(assignment.action, modules),
                            subtitle = if (state.moduleEnablement.isEnabled(assignment.action)) {
                                null
                            } else {
                                stringResource(R.string.module_disabled)
                            },
                            onClick = { onAssignment(button, assignment.trigger.gesture) },
                            trailing = {
                                GestureMark(assignment.trigger.gesture)
                                CompanionIcon(CompanionSymbol.CHEVRON)
                            },
                        )
                    }
                }
            }
        }
    }
    ActionCatalogue(onModule, state, modules, Modifier.bringIntoViewRequester(catalogue))
    // Saved copies without a pusher (removed from one, replaced, or from an older version) keep their settings.
    val assigned = state.assignments.map { it.action }.toSet()
    val loose = modules.filter { it.action.number > 1 && it.action !in assigned }
    if (loose.isNotEmpty()) {
        CompanionSection(stringResource(R.string.modules_unassigned)) {
            loose.forEach { module ->
                CompanionRow(
                    moduleTitle(module),
                    onClick = { onCopy(module.action) },
                    trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
                )
            }
        }
    }
    if (!state.hasSelectedWatch) {
        Text(
            stringResource(R.string.select_watch_to_assign),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Which profile the buttons show: one for all buttons and, for each button that has profiles of its own, one of
 * those. Choosing one applies it; edits below are saved into the profiles chosen here.
 */
@Composable
private fun ProfilePicker(profiles: List<ButtonProfile>, active: ActiveProfiles, onProfile: (String) -> Unit) {
    if (profiles.isEmpty()) return
    CompanionSection(stringResource(R.string.profiles_title)) {
        (listOf<WatchButton?>(null) + WatchButton.entries).forEach { button ->
            val names = profiles.filter { it.button == button }.map { it.name }
            if (names.isNotEmpty()) {
                DialChoice(
                    if (button == null) {
                        stringResource(R.string.profiles_scope_all)
                    } else {
                        stringResource(R.string.pusher_name, buttonLabel(button))
                    },
                    active.of(button)?.takeIf { it in names },
                    names,
                    { it ?: stringResource(R.string.profiles_none) },
                    true,
                    { name -> name?.let(onProfile) },
                )
            }
        }
    }
}

/** All gestures × all three buttons at a glance. Tapping an assigned cell opens its action. */
@Composable
private fun GestureGrid(
    state: LabState,
    modules: List<WatchModule>,
    onAssignment: (WatchButton, WatchGesture) -> Unit,
) {
    val gestures = WatchGesture.entries.filter { it != WatchGesture.LONG_PRESS_RELEASE }
    val cell = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.explorer_gesture),
                Modifier.weight(1.3f).then(cell),
                style = MaterialTheme.typography.labelMedium,
            )
            WatchButton.entries.forEach {
                Text(buttonLabel(it), Modifier.weight(1f).then(cell), style = MaterialTheme.typography.labelMedium)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        gestures.forEach { gesture ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    gestureLabel(gesture),
                    Modifier.weight(1.3f).then(cell),
                    style = MaterialTheme.typography.bodySmall,
                )
                WatchButton.entries.forEach { button ->
                    val assignment = state.assignments.firstOrNull {
                        it.trigger.button == button && it.trigger.gesture == gesture
                    }
                    Text(
                        assignment?.let { actionLabel(it.action, modules) } ?: "—",
                        Modifier.weight(1f)
                            .then(
                                if (assignment !=
                                    null
                                ) {
                                    Modifier.clickable { onAssignment(button, gesture) }
                                } else {
                                    Modifier
                                },
                            )
                            .then(cell),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (assignment != null) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
