package io.github.jonassjoh.kronaby.android.modules.phone

import android.content.Context
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.alarm.PhoneAlarm
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** One gesture snoozes the ringing phone alarm; the watch's copy of it goes quiet with it. */
class SnoozeAlarmModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.SNOOZE_ALARM,
) : WatchModule {
    override val title = R.string.action_snooze_alarm
    override val description = R.string.action_snooze_alarm_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger

    override fun bind(session: WatchSession) {
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        environment.execute(action) {
            if (!PhoneAlarm.snooze(context)) environment.report(context.getString(R.string.snooze_alarm_failed))
        }
        environment.phoneAlarmEnded()
    }
}
