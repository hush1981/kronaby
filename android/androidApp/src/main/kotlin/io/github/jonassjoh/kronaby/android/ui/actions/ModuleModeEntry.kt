package io.github.jonassjoh.kronaby.android.ui.actions

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol

/** Shared entry affordance for modules with a separate interactive mode. */
@Composable
internal fun ModuleModeEntry(label: String, enabled: Boolean, needsSave: Boolean, onOpen: () -> Unit) {
    val context = LocalContext.current
    val saveMessage = stringResource(R.string.module_save_before_open)
    CompanionRow(
        label,
        enabled = enabled || needsSave,
        onClick = {
            if (needsSave) {
                Toast.makeText(context, saveMessage, Toast.LENGTH_SHORT).show()
            } else {
                onOpen()
            }
        },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
    )
}
