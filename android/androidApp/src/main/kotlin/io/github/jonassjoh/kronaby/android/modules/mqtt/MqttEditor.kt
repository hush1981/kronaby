package io.github.jonassjoh.kronaby.android.modules.mqtt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.RequestFeedback
import io.github.jonassjoh.kronaby.core.mqtt.MqttQos

private val SettingsSaver = listSaver<MqttSettings, String>(
    save = { settings ->
        val r = settings.request
        listOf(
            r.host,
            r.port.toString(),
            r.tls.toString(),
            r.username,
            r.password,
            r.clientId,
            r.topic,
            r.payload,
            r.qos.level.toString(),
            r.retain.toString(),
            r.feedback.start.toString(),
            r.feedback.success.toString(),
            r.feedback.error.toString(),
        )
    },
    restore = { v ->
        MqttSettings(
            MqttRequest(
                host = v[0],
                port = v[1].toInt(),
                tls = v[2].toBoolean(),
                username = v[3],
                password = v[4],
                clientId = v[5],
                topic = v[6],
                payload = v[7],
                qos = MqttQos.fromLevel(v[8].toInt()),
                retain = v[9].toBoolean(),
                feedback = RequestFeedback(v[10].toInt(), v[11].toInt(), v[12].toInt()),
            ),
        )
    },
)

@Composable
fun rememberMqttEditor(
    settings: MqttSettings,
    saved: (MqttSettings) -> Unit,
    test: () -> Unit,
    working: Boolean,
    result: String,
    namespace: String = MqttSettings.NAMESPACE,
): ModuleEditor {
    var draft by rememberSaveable(stateSaver = SettingsSaver) { mutableStateOf(settings) }
    val request = draft.request
    fun update(value: MqttRequest) {
        draft = MqttSettings(value)
    }
    return object : ModuleEditor {
        override val dirty = draft != settings
        override val valid = request.valid
        override val validationError = request.problem?.message ?: R.string.module_invalid_settings
        override val configuration = draft.configuration(namespace)
        override fun saved() = saved(draft)

        @Composable
        override fun Settings(editable: Boolean) {
            MqttFields(request, ::update, editable)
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
                stringResource(R.string.mqtt_test),
                enabled = editable && !dirty && !working && valid,
                onClick = test,
            )
            if (result.isNotEmpty()) Text(result)
        }

        @Composable
        override fun Guide() {
            Text(stringResource(R.string.mqtt_guide))
        }
    }
}

private val MqttProblem.message: Int get() = when (this) {
    MqttProblem.HOST -> R.string.mqtt_invalid_host
    MqttProblem.PORT -> R.string.mqtt_invalid_port
    MqttProblem.TOPIC -> R.string.mqtt_invalid_topic
    MqttProblem.PAYLOAD -> R.string.mqtt_invalid_payload
    MqttProblem.CLIENT_ID -> R.string.mqtt_invalid_client_id
    MqttProblem.USERNAME -> R.string.mqtt_invalid_username
    MqttProblem.PASSWORD -> R.string.mqtt_invalid_password
}

@Composable
private fun MqttFields(request: MqttRequest, update: (MqttRequest) -> Unit, editable: Boolean) {
    OutlinedTextField(
        request.host,
        { update(request.copy(host = it.trim())) },
        label = { Text(stringResource(R.string.mqtt_host)) },
        enabled = editable,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
    )
    // Validated on Save like other fields; an empty or out-of-range port is kept as 0 until then.
    OutlinedTextField(
        if (request.port == 0) "" else request.port.toString(),
        { text -> update(request.copy(port = text.filter(Char::isDigit).take(5).toIntOrNull() ?: 0)) },
        label = { Text(stringResource(R.string.mqtt_port)) },
        enabled = editable,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    CompanionSwitchRow(
        stringResource(R.string.mqtt_tls),
        stringResource(R.string.mqtt_tls_description),
        request.tls,
        enabled = editable,
    ) { update(request.withTls(it)) }
    OutlinedTextField(
        request.username,
        { update(request.copy(username = it)) },
        label = { Text(stringResource(R.string.mqtt_username)) },
        enabled = editable,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        request.password,
        { update(request.copy(password = it)) },
        label = { Text(stringResource(R.string.mqtt_password)) },
        enabled = editable,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        request.clientId,
        { update(request.copy(clientId = it.trim())) },
        label = { Text(stringResource(R.string.mqtt_client_id)) },
        enabled = editable,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        request.topic,
        { update(request.copy(topic = it)) },
        label = { Text(stringResource(R.string.mqtt_topic)) },
        enabled = editable,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        request.payload,
        { update(request.copy(payload = it)) },
        label = { Text(stringResource(R.string.mqtt_payload)) },
        enabled = editable,
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 8,
    )
    QosSetting(request.qos, editable) { update(request.copy(qos = it)) }
    CompanionSwitchRow(
        stringResource(R.string.mqtt_retain),
        stringResource(R.string.mqtt_retain_description),
        request.retain,
        enabled = editable,
    ) { update(request.copy(retain = it)) }
}

@Composable
private fun QosSetting(qos: MqttQos, editable: Boolean, onSelect: (MqttQos) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        CompanionRow(
            stringResource(R.string.mqtt_qos),
            subtitle = stringResource(qos.label),
            enabled = editable,
            onClick = { expanded = true },
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
        )
        DropdownMenu(expanded = expanded && editable, onDismissRequest = { expanded = false }) {
            MqttQos.entries.forEach { option ->
                DropdownMenuItem(text = { Text(stringResource(option.label)) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}

private val MqttQos.label: Int get() = when (this) {
    MqttQos.AT_MOST_ONCE -> R.string.mqtt_qos_0
    MqttQos.AT_LEAST_ONCE -> R.string.mqtt_qos_1
}
