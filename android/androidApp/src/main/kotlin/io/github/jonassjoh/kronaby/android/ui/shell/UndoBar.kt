package io.github.jonassjoh.kronaby.android.ui.shell

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionStyle

/** Something just removed, with the way to bring it back. */
internal data class UndoOffer(val id: Int, val label: String, val undo: () -> Unit)

/** The one removal that can still be undone; a newer one replaces it, and it goes after [UNDO_MILLIS]. */
internal class UndoOffers {
    var current by mutableStateOf<UndoOffer?>(null)
        private set
    private var serial = 0

    fun offer(label: String, undo: () -> Unit) {
        current = UndoOffer(++serial, label, undo)
    }

    fun clear() {
        current = null
    }
}

internal val LocalUndo = staticCompositionLocalOf { UndoOffers() }

internal const val UNDO_MILLIS = 8_000L

@Composable
internal fun UndoBar(offer: UndoOffer, onDone: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = CompanionStyle.pageInset, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(offer.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                offer.undo()
                onDone()
            }) { Text(stringResource(R.string.undo)) }
        }
    }
}
