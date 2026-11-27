package io.github.jonassjoh.kronaby.android.modules.webhook

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol

@Composable
internal fun WebhookFields(request: WebhookRequest, update: (WebhookRequest) -> Unit, editable: Boolean) {
    OutlinedTextField(
        request.url,
        { update(request.copy(url = it.trim())) },
        label = { Text(stringResource(R.string.webhook_url)) },
        enabled = editable,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    MethodSetting(request.method, editable) { update(request.copy(method = it)) }
    OutlinedTextField(
        request.headers,
        { update(request.copy(headers = it)) },
        label = { Text(stringResource(R.string.webhook_headers)) },
        placeholder = { Text(stringResource(R.string.webhook_headers_placeholder)) },
        enabled = editable,
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 6,
    )
    OutlinedTextField(
        request.body,
        { update(request.copy(body = it)) },
        label = { Text(stringResource(R.string.webhook_body)) },
        enabled = editable,
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 8,
    )
}

@Composable
private fun MethodSetting(method: String, editable: Boolean, onSelect: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        CompanionRow(
            stringResource(R.string.webhook_method),
            subtitle = method,
            enabled = editable,
            onClick = { expanded = true },
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
        )
        DropdownMenu(expanded = expanded && editable, onDismissRequest = { expanded = false }) {
            (WEBHOOK_METHODS + method).distinct().forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}
