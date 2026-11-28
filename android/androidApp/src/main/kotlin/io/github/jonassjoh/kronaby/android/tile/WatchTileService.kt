package io.github.jonassjoh.kronaby.android.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.core.connection.SessionState

/**
 * Fork: Quick Settings tile. Tap = notifications to the watch on/off (for every watch); the subtitle shows how many
 * watches are connected.
 */
class WatchTileService : TileService() {
    private val app get() = application as KronabyApplication

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        val relay = app.watchRuntime.notifications
        relay.configure(relay.settings.value.copy(enabled = !relay.settings.value.enabled))
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val enabled = app.watchRuntime.notifications.settings.value.enabled
        val connected = app.runtimes.count { it.state.value.connection == SessionState.READY }
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = resources.getQuantityString(R.plurals.tile_connected, connected, connected)
        }
        tile.updateTile()
    }
}
