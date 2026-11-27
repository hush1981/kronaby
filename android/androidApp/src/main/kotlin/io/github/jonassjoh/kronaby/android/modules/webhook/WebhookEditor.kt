package io.github.jonassjoh.kronaby.android.modules.webhook

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.RequestFeedback

private val SettingsSaver = listSaver<WebhookSettings, String>(
    save = { settings ->
        val r = settings.request
        listOf(
            r.url,
            r.method,
            r.headers,
            r.body,
            r.feedback.start.toString(),
            r.feedback.success.toString(),
            r.feedback.error.toString(),
        )
    },
    restore = { v ->
        WebhookSettings(
            WebhookRequest(
                v[0],
                v[1],
                v[2],
                v[3],
                RequestFeedback(v[4].toInt(), v[5].toInt(), v[6].toInt()),
            ),
        )
    },
)

@Composable
fun rememberWebhookEditor(
    settings: WebhookSettings,
    saved: (WebhookSettings) -> Unit,
    test: () -> Unit,
    working: Boolean,
    result: String,
    namespace: String = "webhook",
    fields: @Composable (WebhookRequest, (WebhookRequest) -> Unit, Boolean) -> Unit =
        { request, update, editable -> WebhookFields(request, update, editable) },
    validate: (WebhookRequest) -> Boolean = { it.valid },
    guide: Int = R.string.webhook_guide,
    invalidMessage: Int = R.string.webhook_invalid,
): ModuleEditor {
    var draft by rememberSaveable(stateSaver = SettingsSaver) { mutableStateOf(settings) }
    val request = draft.request
    fun update(value: WebhookRequest) {
        draft = WebhookSettings(value)
    }
    return object : ModuleEditor {
        override val dirty = draft != settings
        override val valid = validate(request)
        override val validationError = invalidMessage
        override val configuration = draft.configuration(namespace)
        override fun saved() = saved(draft)

        @Composable
        override fun Settings(editable: Boolean) {
            fields(request, ::update, editable)
            CompanionSection(stringResource(R.string.webhook_vibrate)) {
                NumberStepper(stringResource(R.string.webhook_feedback_start), request.feedback.start, 0..5, editable) {
                    update(request.copy(feedback = request.feedback.copy(start = it)))
                }
                NumberStepper(
                    stringResource(R.string.webhook_feedback_success),
                    request.feedback.success,
                    0..5,
                    editable,
                ) {
                    update(request.copy(feedback = request.feedback.copy(success = it)))
                }
                NumberStepper(stringResource(R.string.webhook_feedback_error), request.feedback.error, 0..5, editable) {
                    update(request.copy(feedback = request.feedback.copy(error = it)))
                }
            }
            CompanionRow(
                stringResource(R.string.webhook_test),
                enabled = editable && !dirty && !working && valid,
                onClick = test,
            )
            if (result.isNotEmpty()) Text(result)
        }

        @Composable
        override fun Guide() {
            Text(stringResource(guide))
        }
    }
}
