package io.github.jonassjoh.kronaby.android.modules.phone

import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.PhoneActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class FindPhoneModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.FIND_PHONE,
) : WatchModule {
    override val title = R.string.action_find_phone
    override val description = R.string.find_phone_description
    private var trigger: PhoneActionFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var sound by mutableStateOf("")
    private var maximumVolume by mutableStateOf(false)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val volume = AlarmVolumeOverride(
        { audio.getStreamVolume(AudioManager.STREAM_ALARM) },
        { audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) },
        { audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) },
    )
    private var ringing by mutableStateOf(false)
    override val active get() = ringing
    private var ringtone: Ringtone? = null
    private var timeout: Job? = null

    override fun load(store: WatchActionStore?) {
        sound = store?.string(SOUND).orEmpty()
        maximumVolume = store?.boolean(MAXIMUM_VOLUME) ?: false
    }
    override fun bind(session: WatchSession) {
        trigger = PhoneActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (trigger?.requested(event, assignment) != true) return
        if (ringing) {
            deactivate()
            return
        }
        if (environment.busy() || environment.disconnecting()) return
        try {
            val uri = sound.takeIf(String::isNotEmpty)?.let(Uri::parse)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val tone = RingtoneManager.getRingtone(context, uri)
                ?: error("Selected sound unavailable")
            tone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            if (Build.VERSION.SDK_INT >= 28) {
                tone.isLooping = true
                tone.volume = 1f
            }
            ringtone = tone
            if (!environment.execute(action) {
                    if (maximumVolume) {
                        if (audio.isVolumeFixed) {
                            Toast.makeText(context, R.string.find_phone_volume_unavailable, Toast.LENGTH_SHORT).show()
                        } else {
                            try {
                                volume.start()
                            } catch (_: SecurityException) {
                                Toast.makeText(
                                    context,
                                    R.string.find_phone_volume_unavailable,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                    val notifications = context.getSystemService(NotificationManager::class.java)
                    if (notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
                        Toast.makeText(context, R.string.find_phone_dnd_blocked, Toast.LENGTH_SHORT).show()
                    }
                    tone.play()
                }
            ) {
                deactivate()
                return
            }
            ringing = true
            environment.changed()
            timeout = environment.scope.launch {
                delay(30_000)
                deactivate()
            }
        } catch (_: Exception) {
            deactivate()
            environment.report(context.getString(R.string.find_phone_failed))
        }
    }

    override fun deactivate() {
        timeout?.cancel()
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { volume.restore() }
        ringing = false
        environment.changed()
    }
    override suspend fun cleanup() = deactivate()
    override fun onDisconnected() = deactivate()

    @Composable
    override fun Recovery() {
        if (ringing) CompanionRow(stringResource(R.string.find_phone_stop), onClick = ::deactivate)
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var selected by rememberSaveable { mutableStateOf(sound) }
        var maxVolume by rememberSaveable { mutableStateOf(maximumVolume) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                @Suppress("DEPRECATION")
                val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (uri != null) selected = uri.toString()
            }
        }
        return object : ModuleEditor {
            override val dirty = selected != sound || maxVolume != maximumVolume
            override val configuration = ModuleConfiguration {
                it.string(SOUND, selected)
                it.boolean(MAXIMUM_VOLUME, maxVolume)
            }
            override fun saved() {
                sound = selected
                maximumVolume = maxVolume
            }

            @Composable
            override fun Settings(editable: Boolean) {
                val soundTitle = remember(selected) {
                    runCatching {
                        val uri = selected.takeIf(String::isNotEmpty)?.let(Uri::parse)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        RingtoneManager.getRingtone(context, uri)?.getTitle(context)
                    }.getOrNull()
                }
                CompanionRow(
                    stringResource(R.string.find_phone_choose_sound),
                    subtitle = soundTitle,
                    enabled = editable,
                    onClick = {
                        try {
                            picker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                                    )
                                    putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                        selected.takeIf(String::isNotEmpty)?.let(Uri::parse)
                                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                                    )
                                },
                            )
                        } catch (_: ActivityNotFoundException) {
                            environment.report(context.getString(R.string.find_phone_picker_unavailable))
                        }
                    },
                    trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
                )
                CompanionSwitchRow(
                    stringResource(R.string.find_phone_max_volume),
                    stringResource(R.string.find_phone_max_volume_description),
                    maxVolume,
                    editable,
                ) { maxVolume = it }
            }
        }
    }

    private companion object {
        const val MAXIMUM_VOLUME = "find_phone.maximum_volume"
        const val SOUND = "find_phone.sound"
    }
}
