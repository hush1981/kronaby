package io.github.jonassjoh.kronaby.android.modules.automation

import android.content.Context
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.presentation.PresentationRemote
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ButtonActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent

/** Fork: next / previous slide through the phone's presentation keyboard (Settings → Presentation remote). */
class SlideModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    private val remote: PresentationRemote,
    private val next: Boolean,
    override val action: WatchAction,
) : WatchModule {
    override val title = if (next) R.string.action_slide_next else R.string.action_slide_previous
    override val description = R.string.action_slide_description
    private var trigger: ButtonActionFeature? = null
    override val feature: WatchFeature? get() = trigger

    override fun bind(session: WatchSession) {
        trigger = ButtonActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.disconnecting() || trigger?.requested(event, assignment) != true) return
        environment.execute(action) {
            if (!remote.slide(next)) environment.report(context.getString(R.string.presentation_not_connected))
        }
    }
}
