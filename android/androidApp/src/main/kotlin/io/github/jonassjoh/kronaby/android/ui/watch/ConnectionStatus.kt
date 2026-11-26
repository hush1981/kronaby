package io.github.jonassjoh.kronaby.android.ui.watch

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.core.connection.SessionState

@Composable
internal fun connectionLabel(state: SessionState): String = stringResource(
    when (state) {
        SessionState.DISCONNECTED -> R.string.state_disconnected
        SessionState.CONNECTING -> R.string.state_connecting
        SessionState.DISCOVERING_COMMANDS -> R.string.state_discovering
        SessionState.READING_IDENTIFICATION -> R.string.state_identifying
        SessionState.READY -> R.string.state_ready
    },
)
