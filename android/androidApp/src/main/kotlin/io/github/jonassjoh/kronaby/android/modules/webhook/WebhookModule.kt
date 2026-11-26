package io.github.jonassjoh.kronaby.android.modules.webhook

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.ModuleMigration
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.actions.WebhookFeature
import io.github.jonassjoh.kronaby.core.actions.performNetworkRequest
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

class WebhookModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    private val client: WebhookClient = OkHttpWebhookClient(),
    override val action: WatchAction = WatchAction.WEBHOOK,
    override val title: Int = R.string.action_webhook,
    override val description: Int = R.string.webhook_description,
    private val guide: Int = R.string.webhook_guide,
    private val invalidMessage: Int = R.string.webhook_invalid,
    private val validate: (WebhookRequest) -> Boolean = { it.valid },
    private val fields: @Composable (WebhookRequest, (WebhookRequest) -> Unit, Boolean) -> Unit =
        { request, update, editable -> WebhookFields(request, update, editable) },
) : WatchModule {
    private var trigger: WebhookFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private var settings by mutableStateOf(WebhookSettings.load(null))
    private var result by mutableStateOf("")
    private val task = ModuleTask(environment.scope, environment.changed)
    override val active get() = task.active
    override val working get() = task.active

    override fun load(store: WatchActionStore?) {
        settings = WebhookSettings.load(store, action.base.name.lowercase())
        result = ""
    }
    override fun legacyMigration(store: WatchActionStore): ModuleMigration =
        WebhookSettings.legacyMigration(store, action.base.name.lowercase())

    override fun bind(session: WatchSession) {
        target = session
        trigger = WebhookFeature(session, action)
    }
    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (trigger?.requested(event, assignment) != true) return
        request()
    }

    private fun request() {
        if (working || environment.busy() || environment.disconnecting()) return
        val session = target ?: return
        val request = settings.request
        if (!validate(request)) {
            environment.report(context.getString(R.string.webhook_not_configured))
            return
        }
        environment.execute(action) {
            result = ""
            task.start {
                val outcome = performNetworkRequest(
                    request = { client.execute(request) },
                    feedback = { stage ->
                        sendWatchFeedback(
                            session,
                            request.feedback.count(stage),
                            eligible = {
                                var allowed = false
                                if (target === session && !environment.disconnecting()) {
                                    environment.execute(action) { allowed = true }
                                }
                                allowed
                            },
                            failed = environment.failConnection,
                        )
                    },
                )
                result = outcome.status?.let {
                    context.getString(
                        if (outcome.successful) R.string.webhook_success else R.string.webhook_http_error,
                        it,
                    )
                } ?: context.getString(R.string.webhook_network_error)
                environment.report(result)
            }
        }
    }

    override fun deactivate() = task.cancel()
    override suspend fun cleanup() = task.cleanup()
    override fun onDisconnected() = task.cancel()

    @Composable
    override fun Recovery() {
        if (active) CompanionRow(stringResource(R.string.webhook_cancel), onClick = ::deactivate)
    }

    @Composable
    override fun rememberEditor(): ModuleEditor = rememberWebhookEditor(
        settings,
        saved = {
            settings = it
            result = ""
        },
        test = ::request,
        working = working,
        result = result,
        namespace = action.base.name.lowercase(),
        fields = fields,
        validate = validate,
        guide = guide,
        invalidMessage = invalidMessage,
    )
}
