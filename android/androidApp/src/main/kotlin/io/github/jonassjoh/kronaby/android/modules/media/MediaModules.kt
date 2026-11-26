package io.github.jonassjoh.kronaby.android.modules.media

import android.content.Context
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.media.AndroidMediaPlaybackControl
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.MediaNextTrackFeature
import io.github.jonassjoh.kronaby.core.actions.MediaPlayFeature
import io.github.jonassjoh.kronaby.core.actions.MediaPlayPauseFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.CancellationException

/** Generic binding and Android failure handling; the factory and callback retain the concrete feature type. */
abstract class MediaModule<F : WatchFeature>(
    private val context: Context,
    private val environment: ModuleEnvironment,
    private val createFeature: (WatchSession) -> F,
    private val dispatch: (F, WatchButtonEvent, ActionAssignment?, AndroidMediaPlaybackControl) -> Unit,
) : WatchModule {
    private val playback = AndroidMediaPlaybackControl(context)
    private var player: F? = null
    final override val feature: WatchFeature? get() = player

    final override fun bind(session: WatchSession) {
        player = createFeature(session)
    }

    final override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (environment.busy()) return
        try {
            val target = player ?: return
            environment.execute(action) { dispatch(target, event, assignment, playback) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            environment.report(context.getString(R.string.media_dispatch_failed))
        }
    }
}

class MediaPlayPauseModule(
    context: Context,
    environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.MEDIA_PLAY_PAUSE,
) : MediaModule<MediaPlayPauseFeature>(context, environment, { MediaPlayPauseFeature(it, action) }, {
        feature,
        event,
        assignment,
        player,
    ->
    feature.onEvent(event, assignment, player)
}) {
    override val title = R.string.action_media
    override val description = R.string.action_media_description
}

class MediaNextTrackModule(
    context: Context,
    environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.MEDIA_NEXT_TRACK,
) : MediaModule<MediaNextTrackFeature>(context, environment, { MediaNextTrackFeature(it, action) }, {
        feature,
        event,
        assignment,
        player,
    ->
    feature.onEvent(event, assignment, player)
}) {
    override val title = R.string.action_next_track
    override val description = R.string.action_next_track_description
}

class MediaPlayModule(
    context: Context,
    environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.MEDIA_PLAY,
) : MediaModule<MediaPlayFeature>(context, environment, {
    MediaPlayFeature(it, action)
}, { feature, event, assignment, player ->
    feature.onEvent(event, assignment, player)
}) {
    override val title = R.string.action_play
    override val description = R.string.action_play_description
}
