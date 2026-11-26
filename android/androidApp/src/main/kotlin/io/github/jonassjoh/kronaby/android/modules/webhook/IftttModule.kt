package io.github.jonassjoh.kronaby.android.modules.webhook

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class IftttModule(context: Context, environment: ModuleEnvironment, action: WatchAction = WatchAction.IFTTT) :
    WatchModule by WebhookModule(
        context,
        environment,
        client = IftttWebhookClient(),
        action = action,
        title = R.string.action_ifttt,
        description = R.string.ifttt_description,
        guide = R.string.ifttt_guide,
        invalidMessage = R.string.ifttt_invalid,
        validate = ::validIftttRequest,
        fields = { request, update, editable -> IftttFields(request, update, editable) },
    )

class IftttWebhookClient(private val delegate: WebhookClient = OkHttpWebhookClient()) : WebhookClient {
    override suspend fun execute(request: WebhookRequest): Int {
        require(validIftttRequest(request)) { "Invalid IFTTT configuration" }
        return delegate.execute(request.copy(body = request.body.ifBlank { "{}" }))
    }
}

fun iftttRequest(event: String, key: String, previous: WebhookRequest): WebhookRequest = previous.copy(
    url = if (event.isBlank() && key.isBlank()) {
        ""
    } else {
        "https://maker.ifttt.com/".toHttpUrl().newBuilder()
            .addPathSegment("trigger").addPathSegment(event).addPathSegment("json")
            .addPathSegment("with").addPathSegment("key").addPathSegment(key).build().toString()
    },
    method = "POST",
    headers = "Content-Type: application/json",
)

fun validIftttRequest(request: WebhookRequest): Boolean {
    val url = request.url.toHttpUrlOrNull() ?: return false
    val parts = url.pathSegments
    return request.valid && url.isHttps && url.host == "maker.ifttt.com" && url.port == 443 &&
        url.query == null && parts.size == 6 && parts[0] == "trigger" &&
        parts[1].matches(Regex("[A-Za-z0-9_]+")) && parts[2] == "json" && parts[3] == "with" &&
        parts[4] == "key" && parts[5].isNotBlank() && request.method == "POST"
}

@Composable
private fun IftttFields(request: WebhookRequest, update: (WebhookRequest) -> Unit, editable: Boolean) {
    val parts = request.url.toHttpUrlOrNull()?.pathSegments.orEmpty()
    val event = parts.getOrNull(1).orEmpty()
    val key = parts.getOrNull(5).orEmpty()
    OutlinedTextField(
        event,
        { update(iftttRequest(it.trim(), key, request)) },
        label = { Text(stringResource(R.string.ifttt_event)) },
        enabled = editable,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        key,
        { update(iftttRequest(event, it.trim(), request)) },
        label = { Text(stringResource(R.string.ifttt_key)) },
        enabled = editable,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        request.body,
        { update(request.copy(body = it)) },
        label = { Text(stringResource(R.string.ifttt_body)) },
        enabled = editable,
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 8,
    )
}
