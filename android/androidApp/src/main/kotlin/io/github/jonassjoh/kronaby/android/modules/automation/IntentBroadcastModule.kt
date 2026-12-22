package io.github.jonassjoh.kronaby.android.modules.automation

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.automation.AutomationContract
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.IntentBroadcastFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/**
 * Sends the button press as an implicit broadcast for Tasker & co. It carries only the button, gesture and
 * module copy number, so any app on the phone may see which button was pressed. Nothing proves where it comes from
 * either: any app can send the same broadcast.
 */
class IntentBroadcastModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.INTENT_BROADCAST,
) : WatchModule {
    override val title = R.string.action_intent_broadcast
    override val description = R.string.action_intent_broadcast_description
    private var broadcastFeature: IntentBroadcastFeature? = null
    override val feature: WatchFeature? get() = broadcastFeature

    override fun bind(session: WatchSession) {
        broadcastFeature = IntentBroadcastFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting()) return
        val target = broadcastFeature ?: return
        environment.execute(action) {
            target.onEvent(event, assignment) {
                val button = event.button ?: return@onEvent
                val gesture = event.gesture ?: return@onEvent
                context.sendBroadcast(
                    Intent(AutomationContract.EVENT_BUTTON)
                        .putExtra(AutomationContract.EXTRA_BUTTON, button.name.lowercase())
                        .putExtra(AutomationContract.EXTRA_GESTURE, gesture.name.lowercase())
                        .putExtra(AutomationContract.EXTRA_COPY, action.number),
                )
            }
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor = object : ModuleEditor {
        @Composable
        override fun Guide() {
            CompanionRow(
                stringResource(R.string.intent_broadcast_guide_title),
                subtitle = stringResource(R.string.intent_broadcast_guide, AutomationContract.EVENT_BUTTON),
            )
        }
    }
}
