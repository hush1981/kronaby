package io.github.jonassjoh.kronaby.android.ui.shell

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionActionButton
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionStyle
import kotlinx.coroutines.delay

/** When saving is not possible, [blockedReason] explains why instead of a silently greyed-out button. */
internal data class PageSaveAction(val enabled: Boolean, val onSave: () -> Unit, val blockedReason: Int? = null)

private val HEADER_SPACE = 32.dp

/**
 * Shared page header spacing, a bottom Save bar for unsaved changes and above it the offer to undo a removal; there
 * is deliberately no navigation bar.
 */
@Composable
internal fun CompanionShell(
    saveAction: PageSaveAction? = null,
    undo: UndoOffers? = null,
    content: @Composable (header: @Composable () -> Unit) -> Unit,
) {
    // Keep the last action while the bar slides out so its label does not disappear mid-animation.
    var shownAction by remember { mutableStateOf(saveAction) }
    if (saveAction != null) shownAction = saveAction
    val offer = undo?.current
    var shownOffer by remember { mutableStateOf(offer) }
    if (offer != null) shownOffer = offer
    LaunchedEffect(offer?.id) {
        if (offer != null) {
            delay(UNDO_MILLIS)
            undo.clear()
        }
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(Modifier.weight(1f)) { content { Spacer(Modifier.height(HEADER_SPACE)) } }
            AnimatedVisibility(
                visible = offer != null,
                enter = slideInVertically { it } + expandVertically(expandFrom = Alignment.Top),
                exit = slideOutVertically { it } + shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                shownOffer?.let { shown -> UndoBar(shown) { undo?.clear() } }
            }
            AnimatedVisibility(
                visible = saveAction != null,
                // Animate the reserved height together with the slide, so content above never jumps.
                enter = slideInVertically { it } + expandVertically(expandFrom = Alignment.Top),
                exit = slideOutVertically { it } + shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                shownAction?.let { SaveBar(it) }
            }
        }
    }
}

@Composable
private fun SaveBar(action: PageSaveAction) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = CompanionStyle.pageInset, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.unsaved_changes),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            val context = LocalContext.current
            CompanionActionButton(
                label = stringResource(R.string.save_changes),
                onClick = {
                    if (action.enabled) {
                        action.onSave()
                    } else {
                        Toast.makeText(context, action.blockedReason ?: R.string.save_blocked_busy, Toast.LENGTH_LONG)
                            .show()
                    }
                },
                enabled = true,
            )
        }
    }
}
