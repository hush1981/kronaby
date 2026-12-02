package io.github.jonassjoh.kronaby.android.modules.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.notifications.IncomingCall
import io.github.jonassjoh.kronaby.android.notifications.phoneInCall
import io.github.jonassjoh.kronaby.android.notifications.phoneIsRinging
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/**
 * Declines the ringing call (`TelecomManager.endCall`, Android 9+). Optionally the caller gets an SMS with a
 * stored text; the number is the one Android reports for the ringing call and is never stored.
 */
class DeclineCallModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.DECLINE_CALL,
) : WatchModule {
    override val title = R.string.action_decline_call
    override val description = R.string.action_decline_call_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var reply by mutableStateOf(false)
    private var message by mutableStateOf("")

    override fun load(store: WatchActionStore?) {
        reply = store?.boolean(REPLY) == true
        message = store?.string(MESSAGE).orEmpty()
    }

    override fun bind(session: WatchSession) {
        trigger = ButtonActionFeature(session, action)
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (!granted(Manifest.permission.ANSWER_PHONE_CALLS) || !granted(Manifest.permission.READ_PHONE_STATE)) {
            environment.report(context.getString(R.string.decline_call_permission))
            return
        }
        // endCall also hangs up a call in progress; only a ringing one is declined.
        if (!phoneIsRinging(context)) {
            environment.report(context.getString(R.string.decline_call_none))
            return
        }
        // With a call waiting, endCall would hang up the call in progress instead.
        if (phoneInCall(context)) {
            environment.report(context.getString(R.string.decline_call_busy))
            return
        }
        // Not through environment.execute: this only acts on the phone, so a watch busy with the call's own
        // vibration must not swallow the press. Pushers, Test now and macros check that the action is enabled.
        // Read before the call ends: the number is forgotten as soon as the phone stops ringing.
        val caller = IncomingCall.number
        if (!endCall()) {
            environment.report(context.getString(R.string.decline_call_none))
        } else if (reply && !sendReply(caller)) {
            environment.report(context.getString(R.string.decline_call_no_reply))
        }
    }

    @Suppress("DEPRECATION") // endCall has no replacement for apps that are not the default dialer.
    @SuppressLint("MissingPermission", "NewApi") // Both are checked in onEvent before this runs.
    private fun endCall(): Boolean =
        runCatching { context.getSystemService(TelecomManager::class.java).endCall() }.getOrDefault(false)

    private fun sendReply(caller: String?): Boolean {
        if (caller.isNullOrBlank() || !granted(Manifest.permission.SEND_SMS)) return false
        return runCatching {
            val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val text = message.ifBlank { context.getString(R.string.decline_call_default_message) }
            sms.sendMultipartTextMessage(caller, null, sms.divideMessage(text), null, null)
        }.isSuccess
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var replyDraft by rememberSaveable { mutableStateOf(reply) }
        var messageDraft by rememberSaveable { mutableStateOf(message) }
        val activity = LocalActivity.current
        // Bumped to re-read the permissions after the request and when returning from Android settings.
        var checks by remember { mutableIntStateOf(0) }
        var asked by rememberSaveable { mutableStateOf(emptyList<String>()) }
        var blocked by rememberSaveable { mutableStateOf(emptyList<String>()) }
        val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            checks++
            // Refused again without a rationale: Android no longer shows its dialog for it. A dismissed first
            // dialog also has no rationale, so only a repeated request counts.
            val refused = it.filterValues { granted -> !granted }.keys
            blocked = (
                blocked + refused.filter { permission ->
                    permission in asked && activity != null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                }
                ).distinct()
            asked = (asked + it.keys).distinct()
        }
        LifecycleResumeEffect(Unit) {
            checks++
            onPauseOrDispose { }
        }
        return object : ModuleEditor {
            override val dirty = replyDraft != reply || messageDraft != message
            override val configuration = ModuleConfiguration {
                it.boolean(REPLY, replyDraft)
                it.string(MESSAGE, messageDraft)
            }

            override fun saved() {
                reply = replyDraft
                message = messageDraft
            }

            @Composable
            override fun Settings(editable: Boolean) {
                CompanionSwitchRow(
                    stringResource(R.string.decline_call_reply),
                    stringResource(R.string.decline_call_reply_description),
                    replyDraft,
                    editable,
                ) { replyDraft = it }
                if (replyDraft) {
                    OutlinedTextField(
                        value = messageDraft,
                        onValueChange = { messageDraft = it.take(MAX_MESSAGE) },
                        label = { Text(stringResource(R.string.decline_call_message)) },
                        placeholder = { Text(stringResource(R.string.decline_call_default_message)) },
                        enabled = editable,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    Text(stringResource(R.string.decline_call_guide))
                    return
                }
                val needed = if (replyDraft) {
                    listOf(
                        Manifest.permission.ANSWER_PHONE_CALLS,
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CALL_LOG,
                        Manifest.permission.SEND_SMS,
                    )
                } else {
                    listOf(Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE)
                }
                val missing = remember(checks, replyDraft) { needed.filterNot(::granted) }
                val askable = missing.filterNot { it in blocked }
                if (askable.isNotEmpty()) {
                    CompanionRow(stringResource(R.string.decline_call_allow), onClick = {
                        permissions.launch(askable.toTypedArray())
                    })
                } else if (missing.isNotEmpty()) {
                    CompanionRow(
                        stringResource(R.string.decline_call_app_settings),
                        onClick = { openAppSettings(context) },
                        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
                    )
                }
            }
        }
    }

    private fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private companion object {
        const val REPLY = "decline_call.reply"
        const val MESSAGE = "decline_call.message"
        const val MAX_MESSAGE = 300
    }
}
