package io.github.jonassjoh.kronaby.android.modules.automation

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ha.HomeAssistant
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.launch

/** Fork: call a Home Assistant service (light.toggle, script.turn_on, scene.turn_on …) with a watch gesture. */
class HomeAssistantModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.HOME_ASSISTANT,
) : WatchModule {
    override val title = R.string.action_home_assistant
    override val description = R.string.action_home_assistant_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private val ha = HomeAssistant(context)
    private var service by mutableStateOf("")
    private var entity by mutableStateOf("")
    private var data by mutableStateOf("")

    override fun load(store: WatchActionStore?) {
        // Entered the wrong way round is put right here, so an action saved like that works without editing it.
        val call = orderedHaCall(store?.string(SERVICE).orEmpty(), store?.string(ENTITY).orEmpty())
        service = call.first
        entity = call.second
        data = store?.string(DATA).orEmpty()
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        val session = target ?: return
        if (!ha.configured || service.isBlank()) {
            environment.report(context.getString(R.string.ha_not_configured))
            return
        }
        var accepted = false
        environment.execute(action) { accepted = true }
        if (!accepted) return
        environment.scope.launch {
            val ok = ha.callService(service, entity, data)
            if (!ok) environment.report(context.getString(R.string.ha_call_failed))
            sendWatchFeedback(session, if (ok) 1 else 3, eligible = { target === session }, failed = {})
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var serviceDraft by rememberSaveable { mutableStateOf(service) }
        var entityDraft by rememberSaveable { mutableStateOf(entity) }
        var dataDraft by rememberSaveable { mutableStateOf(data) }
        var results by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
        val scope = rememberCoroutineScope()
        return object : ModuleEditor {
            override val dirty = serviceDraft != service || entityDraft != entity || dataDraft != data
            override val valid = serviceDraft.count { it == '.' } == 1
            override val validationError = R.string.ha_service_invalid
            private val ordered get() = orderedHaCall(serviceDraft.trim(), entityDraft.trim())
            override val configuration = ModuleConfiguration {
                it.string(SERVICE, ordered.first)
                it.string(ENTITY, ordered.second)
                it.string(DATA, dataDraft.trim())
            }

            override fun saved() {
                val call = ordered
                service = call.first
                entity = call.second
                serviceDraft = service
                entityDraft = entity
                data = dataDraft.trim()
            }

            @Composable
            override fun Settings(editable: Boolean) {
                if (!ha.configured) Text(stringResource(R.string.ha_not_configured))
                OutlinedTextField(
                    value = entityDraft,
                    onValueChange = { entityDraft = it.take(120) },
                    label = { Text(stringResource(R.string.ha_entity)) },
                    singleLine = true,
                    enabled = editable,
                    modifier = Modifier.fillMaxWidth(),
                )
                CompanionRow(stringResource(R.string.ha_search), enabled = editable && ha.configured, onClick = {
                    scope.launch { results = ha.search(entityDraft) }
                })
                results.forEach { (id, name) ->
                    CompanionRow(name, subtitle = id, onClick = {
                        entityDraft = id
                        if (serviceDraft.isBlank()) serviceDraft = defaultHaService(id)
                        results = emptyList()
                    })
                }
                OutlinedTextField(
                    value = serviceDraft,
                    onValueChange = { serviceDraft = it.take(80) },
                    label = { Text(stringResource(R.string.ha_service)) },
                    singleLine = true,
                    enabled = editable,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dataDraft,
                    onValueChange = { dataDraft = it.take(500) },
                    label = { Text(stringResource(R.string.ha_data)) },
                    enabled = editable,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.ha_action_guide))
            }
        }
    }

    private companion object {
        const val SERVICE = "ha.service"
        const val ENTITY = "ha.entity"
        const val DATA = "ha.data"
    }
}

private val HA_SERVICE_NAMES = setOf(
    "toggle", "trigger", "press", "open", "close", "lock", "unlock", "start", "stop", "pause", "reload",
    "return_to_base", "locate", "volume_up", "volume_down", "volume_mute", "play_media", "increment", "decrement",
)
private val HA_SERVICE_PREFIXES = listOf("turn_", "media_", "set_", "select_", "open_", "close_", "stop_")

private fun namesHaService(value: String): Boolean {
    val name = value.substringAfter('.', "")
    return name in HA_SERVICE_NAMES || HA_SERVICE_PREFIXES.any { name.startsWith(it) }
}

/**
 * Service and entity in that order. Both look alike ("domain.name"), so they are easily entered the wrong way
 * round; when only the entity field names a service (scene.turn_on, automation.trigger …), the two are swapped.
 */
internal fun orderedHaCall(service: String, entity: String): Pair<String, String> =
    if (namesHaService(entity) && !namesHaService(service) && service.count { it == '.' } == 1) {
        entity to service
    } else {
        service to entity
    }

/** The service an entity picked from the search most likely wants. */
internal fun defaultHaService(entityId: String): String = when (val domain = entityId.substringBefore('.')) {
    "scene", "script" -> "$domain.turn_on"
    "automation" -> "automation.trigger"
    "button", "input_button" -> "$domain.press"
    "lock" -> "lock.unlock"
    else -> "$domain.toggle"
}
