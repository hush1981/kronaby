package io.github.jonassjoh.kronaby.android.modules.mqtt

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.MqttFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.actions.performWithFeedback
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.mqtt.MqttOutcome
import io.github.jonassjoh.kronaby.core.mqtt.MqttQos
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** Publishes one MQTT message per gesture: connect, publish, disconnect. Same lifecycle as the webhook module. */
class MqttModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.MQTT,
    private val client: MqttClient = SocketMqttClient(),
) : WatchModule {
    override val title: Int = R.string.action_mqtt
    override val description: Int = R.string.mqtt_description
    private var trigger: MqttFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private var settings by mutableStateOf(MqttSettings.load(null))
    private var result by mutableStateOf("")
    private val task = ModuleTask(environment.scope, environment.changed)
    override val active get() = task.active
    override val working get() = task.active

    override fun load(store: WatchActionStore?) {
        settings = MqttSettings.load(store, action.base.name.lowercase())
        result = ""
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = MqttFeature(session, action)
    }
    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (trigger?.requested(event, assignment) != true) return
        publish()
    }

    private fun publish() {
        if (working || environment.busy() || environment.disconnecting()) return
        val session = target ?: return
        val request = settings.request
        if (!request.valid) {
            environment.report(context.getString(R.string.mqtt_not_configured))
            return
        }
        environment.execute(action) {
            result = ""
            task.start {
                val outcome = performWithFeedback(
                    attempt = { client.publish(request) },
                    failed = MqttOutcome.CONNECTION_FAILED,
                    successful = { it == MqttOutcome.PUBLISHED },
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
                result = context.getString(outcome.message(request.qos))
                environment.report(result)
            }
        }
    }

    override fun deactivate() = task.cancel()
    override suspend fun cleanup() = task.cleanup()
    override fun onDisconnected() = task.cancel()

    @Composable
    override fun Recovery() {
        if (active) CompanionRow(stringResource(R.string.mqtt_cancel), onClick = ::deactivate)
    }

    @Composable
    override fun rememberEditor(): ModuleEditor = rememberMqttEditor(
        settings,
        saved = {
            settings = it
            result = ""
        },
        test = ::publish,
        working = working,
        result = result,
        namespace = action.base.name.lowercase(),
    )
}

private fun MqttOutcome.message(qos: MqttQos): Int = when (this) {
    MqttOutcome.PUBLISHED -> if (qos == MqttQos.AT_LEAST_ONCE) R.string.mqtt_confirmed else R.string.mqtt_sent
    MqttOutcome.CONNECTION_FAILED -> R.string.mqtt_connection_failed
    MqttOutcome.TLS_FAILED -> R.string.mqtt_tls_failed
    MqttOutcome.TIMEOUT -> R.string.mqtt_timeout
    MqttOutcome.BAD_CREDENTIALS -> R.string.mqtt_bad_credentials
    MqttOutcome.NOT_AUTHORIZED -> R.string.mqtt_not_authorized
    MqttOutcome.IDENTIFIER_REJECTED -> R.string.mqtt_identifier_rejected
    MqttOutcome.BROKER_UNAVAILABLE -> R.string.mqtt_unavailable
    MqttOutcome.PROTOCOL_ERROR -> R.string.mqtt_protocol_error
}
