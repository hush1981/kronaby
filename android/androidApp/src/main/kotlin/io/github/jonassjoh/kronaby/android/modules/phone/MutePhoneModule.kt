package io.github.jonassjoh.kronaby.android.modules.phone

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.MutePhoneFeature
import io.github.jonassjoh.kronaby.core.actions.PhoneRinger
import io.github.jonassjoh.kronaby.core.actions.PhoneRingerMode
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.CancellationException

class MutePhoneModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.MUTE_PHONE,
) : WatchModule {
    override val title = R.string.action_mute_phone
    override val description = R.string.action_mute_phone_description
    private var mute: MutePhoneFeature? = null
    override val feature: WatchFeature? get() = mute
    private val audio = context.getSystemService(AudioManager::class.java)
    private val policy = context.getSystemService(NotificationManager::class.java)
    private val ringer = object : PhoneRinger {
        override var mode: PhoneRingerMode
            get() = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> PhoneRingerMode.NORMAL
                AudioManager.RINGER_MODE_VIBRATE -> PhoneRingerMode.VIBRATE
                AudioManager.RINGER_MODE_SILENT -> PhoneRingerMode.SILENT
                else -> error("Unknown ringer mode")
            }
            set(value) {
                check(policy.isNotificationPolicyAccessGranted)
                audio.ringerMode = when (value) {
                    PhoneRingerMode.NORMAL -> AudioManager.RINGER_MODE_NORMAL
                    PhoneRingerMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
                    PhoneRingerMode.SILENT -> AudioManager.RINGER_MODE_SILENT
                }
            }
    }

    override fun bind(session: WatchSession) {
        mute = MutePhoneFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.busy() || environment.disconnecting()) return
        val target = mute ?: return
        try {
            environment.execute(action) { target.onEvent(event, assignment, ringer) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            environment.report(
                context.getString(
                    if (policy.isNotificationPolicyAccessGranted) {
                        R.string.mute_phone_failed
                    } else {
                        R.string.mute_phone_access
                    },
                ),
            )
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor = object : ModuleEditor {
        @Composable
        override fun Guide() {
            CompanionRow(stringResource(R.string.mute_phone_access), onClick = {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK,
                        ),
                    )
                } catch (_: ActivityNotFoundException) {
                    environment.report(context.getString(R.string.mute_phone_failed))
                }
            }, trailing = { CompanionIcon(CompanionSymbol.CHEVRON) })
        }
    }
}
