package io.github.jonassjoh.kronaby.android.ui.diagnostics

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.core.compatibility.DiagnosticFeature
import io.github.jonassjoh.kronaby.core.connection.SessionState

@Composable
internal fun ButtonTestScreen(model: WatchRuntime, state: LabState) {
    PageTitle(stringResource(R.string.button_test))
    ButtonExplorer(
        exploration = state.buttonExploration,
        canObserve = state.connection == SessionState.READY &&
            DiagnosticFeature.BUTTON_EVENTS in state.compatibility?.availableCommands.orEmpty(),
        onClear = model::clearButtonObservations,
    )
}
