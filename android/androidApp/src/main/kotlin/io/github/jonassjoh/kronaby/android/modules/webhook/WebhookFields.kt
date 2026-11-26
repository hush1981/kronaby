package io.github.jonassjoh.kronaby.android.modules.webhook

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.actions.SelectionRow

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
    SelectionRow(
        heading = stringResource(R.string.webhook_method),
        value = request.method,
        options = (WEBHOOK_METHODS + request.method).distinct(),
        label = { it },
        enabled = editable,
        onSelect = { update(request.copy(method = it)) },
    )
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
