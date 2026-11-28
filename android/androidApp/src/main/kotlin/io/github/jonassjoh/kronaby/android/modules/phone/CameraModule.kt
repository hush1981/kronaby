package io.github.jonassjoh.kronaby.android.modules.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlinx.coroutines.launch

/**
 * Fork: camera remote. The gesture opens the phone's regular camera app. Optionally (experimental) the side pushers
 * are switched into the watch's camera mode via `triggers`, so they release the shutter in any camera app themselves.
 */
class CameraModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.OPEN_CAMERA,
) : WatchModule {
    override val title = R.string.action_camera
    override val description = R.string.action_camera_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private var topShutter by mutableStateOf(false)
    private var bottomShutter by mutableStateOf(false)

    override fun load(store: WatchActionStore?) {
        topShutter = store?.boolean(TOP, false) ?: false
        bottomShutter = store?.boolean(BOTTOM, false) ?: false
    }

    override fun bind(session: WatchSession) {
        target = session
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        environment.execute(action) {
            try {
                context.startActivity(
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: ActivityNotFoundException) {
                environment.report(context.getString(R.string.camera_unavailable))
            }
        }
    }

    /** Writes both pusher modes; 1 = camera shutter, 0 = normal button events. */
    private fun applyShutterMode(top: Boolean, bottom: Boolean) {
        val session = target ?: return environment.report(context.getString(R.string.camera_connect_first))
        if (!session.hasCommand(WatchCommand.TRIGGERS)) {
            environment.report(context.getString(R.string.camera_triggers_unsupported))
            return
        }
        environment.scope.launch {
            runCatching {
                session.send(WatchCommand.TRIGGERS) {
                    WatchProtocol.triggers(it, if (top) CAMERA_MODE else 0, if (bottom) CAMERA_MODE else 0)
                }
            }.onSuccess {
                environment.log(
                    "Pusher modes written: top=${if (top) CAMERA_MODE else 0}, bottom=${if (bottom) CAMERA_MODE else 0}",
                )
                environment.report(context.getString(R.string.camera_mode_written))
            }.onFailure {
                environment.report(context.getString(R.string.camera_mode_failed))
            }
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var top by rememberSaveable { mutableStateOf(topShutter) }
        var bottom by rememberSaveable { mutableStateOf(bottomShutter) }
        return object : ModuleEditor {
            override val dirty = top != topShutter || bottom != bottomShutter
            override val configuration = ModuleConfiguration {
                it.boolean(TOP, top)
                it.boolean(BOTTOM, bottom)
            }

            override fun saved() {
                topShutter = top
                bottomShutter = bottom
                applyShutterMode(top, bottom)
            }

            @Composable
            override fun Settings(editable: Boolean) {
                Text(stringResource(R.string.camera_shutter_heading))
                CompanionSwitchRow(stringResource(R.string.camera_shutter_top), "", top, editable) { top = it }
                CompanionSwitchRow(stringResource(R.string.camera_shutter_bottom), "", bottom, editable) { bottom = it }
                Text(stringResource(R.string.camera_shutter_warning), color = MaterialTheme.colorScheme.error)
                CompanionRow(stringResource(R.string.camera_shutter_reset), enabled = editable, onClick = {
                    top = false
                    bottom = false
                    applyShutterMode(false, false)
                })
            }
        }
    }

    private companion object {
        const val TOP = "camera.top_shutter"
        const val BOTTOM = "camera.bottom_shutter"
        const val CAMERA_MODE = 1
    }
}
