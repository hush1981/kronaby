package io.github.jonassjoh.kronaby.android.ui.actions

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.GestureMark
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.diagnostics.buttonLabel
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlinx.coroutines.launch

@Composable
internal fun PushersScreen(
    state: LabState,
    modules: List<WatchModule>,
    onAssignment: (WatchButton, WatchGesture) -> Unit,
    onModule: (WatchAction) -> Unit,
) {
    val catalogue = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    PageTitle(stringResource(R.string.menu_pushers))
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
    ActionCatalogue(onModule, state, modules, Modifier.bringIntoViewRequester(catalogue))
    if (!state.hasSelectedWatch) {
        Text(
            stringResource(R.string.select_watch_to_assign),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
